package com.zfsn.visiodroidstudio

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.StandardCopyOption

private const val MAX_BRANDING_IMAGE_BYTES = 5 * 1024 * 1024
private const val MAX_CONSECUTIVE_ZERO_READS = 8
private val BRANDING_IMAGE_DIMENSION_RANGE = 48..2048
private val SUPPORTED_BRANDING_IMAGE_TYPES = setOf("image/png", "image/jpeg", "image/webp")
private val SUPPORTED_BRANDING_IMAGE_EXTENSIONS = setOf("png", "jpg", "webp")
private val brandingImageWriteMutex = Mutex()

data class BrandingImageSnapshot(
    val bytes: ByteArray,
    val mimeType: String,
    val extension: String,
    val width: Int,
    val height: Int
)

internal data class BrandingImageReadResult(
    val image: BrandingImageSnapshot? = null,
    val error: String? = null
)

internal fun InputStream.readBrandingBytes(): ByteArray {
    val limit = MAX_BRANDING_IMAGE_BYTES + 1
    val output = ByteArrayOutputStream(16 * 1024)
    val buffer = ByteArray(16 * 1024)
    var consecutiveZeroReads = 0
    while (output.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - output.size()))
        if (read < 0) break
        if (read == 0) {
            consecutiveZeroReads++
            if (consecutiveZeroReads >= MAX_CONSECUTIVE_ZERO_READS) {
                throw IOException("图片读取连续返回 0 字节")
            }
            continue
        }
        consecutiveZeroReads = 0
        output.write(buffer, 0, read)
    }
    return output.toByteArray()
}

internal fun detectBrandingImageType(bytes: ByteArray): Pair<String, String>? = when {
    bytes.size >= 8 && bytes.copyOfRange(0, 8).contentEquals(
        byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
    ) -> "image/png" to "png"
    bytes.size >= 3 && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() && bytes[2] == 0xff.toByte() ->
        "image/jpeg" to "jpg"
    bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
        String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP" -> "image/webp" to "webp"
    else -> null
}

internal suspend fun readAndValidateBrandingImage(context: Context, uri: Uri): BrandingImageReadResult = withContext(Dispatchers.IO) {
    try {
        val resolver = context.contentResolver
        val bytes = resolver.openInputStream(uri)?.use { input ->
            input.readBrandingBytes()
        } ?: return@withContext BrandingImageReadResult(error = "无法读取图片")
        if (bytes.size > MAX_BRANDING_IMAGE_BYTES) {
            return@withContext BrandingImageReadResult(error = "图片大小需在 5MiB 以内")
        }
        val (mimeType, extension) = detectBrandingImageType(bytes)
            ?: return@withContext BrandingImageReadResult(error = "仅支持 PNG/JPEG/WebP 图片")
        if (mimeType !in SUPPORTED_BRANDING_IMAGE_TYPES) {
            return@withContext BrandingImageReadResult(error = "仅支持 PNG/JPEG/WebP 图片")
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return@withContext BrandingImageReadResult(error = "无法解码图片")
        }
        if (bounds.outWidth !in BRANDING_IMAGE_DIMENSION_RANGE || bounds.outHeight !in BRANDING_IMAGE_DIMENSION_RANGE) {
            return@withContext BrandingImageReadResult(error = "图片宽高需在 48-2048px 之间")
        }
        BrandingImageReadResult(
            image = BrandingImageSnapshot(bytes, mimeType, extension, bounds.outWidth, bounds.outHeight)
        )
    } catch (_: IOException) {
        BrandingImageReadResult(error = "无法读取图片")
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: RuntimeException) {
        BrandingImageReadResult(error = "无法读取图片")
    }
}

internal suspend fun validateBrandingImage(context: Context, uri: Uri): String? =
    readAndValidateBrandingImage(context, uri).error

internal suspend fun writeBrandingImageAtomically(
    image: BrandingImageSnapshot,
    targetDirectory: File,
    baseName: String
): String? = withContext(Dispatchers.IO) {
    if (image.bytes.size > MAX_BRANDING_IMAGE_BYTES ||
        image.mimeType !in SUPPORTED_BRANDING_IMAGE_TYPES ||
        image.extension !in SUPPORTED_BRANDING_IMAGE_EXTENSIONS ||
        detectBrandingImageType(image.bytes) != (image.mimeType to image.extension)
    ) return@withContext null
    brandingImageWriteMutex.withLock {
        var temporary: File? = null
        try {
            if (!targetDirectory.exists() && !targetDirectory.mkdirs()) return@withLock null
            val target = File(targetDirectory, "$baseName.${image.extension}")
            temporary = File(targetDirectory, ".$baseName.${image.extension}.tmp")
            FileOutputStream(temporary!!).use { output ->
                output.write(image.bytes)
                output.fd.sync()
            }
            try {
                Files.move(
                temporary!!.toPath(), target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary!!.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            clearBrandingImagesLocked(targetDirectory, baseName, image.extension)
            target.name
        } catch (_: IOException) {
            null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: RuntimeException) {
            null
        } finally {
            temporary?.delete()
        }
    }
}

internal suspend fun clearBrandingImages(targetDirectory: File, baseName: String) = withContext(Dispatchers.IO) {
    brandingImageWriteMutex.withLock {
        clearBrandingImagesLocked(targetDirectory, baseName, null)
    }
}

private fun clearBrandingImagesLocked(targetDirectory: File, baseName: String, keepExtension: String?) {
    listOf("png", "jpg", "jpeg", "webp").forEach { extension ->
        if (extension != keepExtension) {
            val file = File(targetDirectory, "$baseName.$extension")
            if (file.exists() && !file.delete()) throw IOException("无法清理旧品牌资源：${file.name}")
        }
    }
}

internal suspend fun copyBrandingImageWithLimit(
    context: Context,
    uri: Uri,
    targetDirectory: File,
    baseName: String
): String? = withContext(Dispatchers.IO) {
    val image = readAndValidateBrandingImage(context, uri).image ?: return@withContext null
    writeBrandingImageAtomically(image, targetDirectory, baseName)
}
