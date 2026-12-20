package com.zfsn.visiodroidstudio

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

data class ZipImportLimits(
    val maxEntryBytes: Long,
    val maxTotalBytes: Long,
    val maxEntries: Int,
    val maxDepth: Int
)

data class ZipExtractionResult(val success: Boolean, val message: String = "")

object ProjectZipExtractor {
    fun extract(input: InputStream, destination: File, limits: ZipImportLimits): ZipExtractionResult = try {
        var total = 0L
        var entries = 0
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entries++
                val depth = entry.name.trimEnd('/').split('/').count { it.isNotEmpty() }
                if (entries > limits.maxEntries || depth > limits.maxDepth) error("ZIP_LIMIT_EXCEEDED: entry count or depth")
                val output = File(destination, entry.name).canonicalFile
                check(output.path.startsWith(destination.canonicalFile.path + File.separator)) { "压缩包包含非法路径: ${entry.name}" }
                if (entry.isDirectory) check(output.mkdirs() || output.isDirectory) { "无法创建目录" }
                else {
                    check(!output.exists()) { "压缩包包含重复文件: ${entry.name}" }
                    output.parentFile?.mkdirs()
                    FileOutputStream(output).use { out ->
                        val buffer = ByteArray(8192)
                        var entryBytes = 0L
                        while (true) {
                            val read = zip.read(buffer)
                            if (read < 0) break
                            entryBytes += read
                            total += read
                            if (entryBytes > limits.maxEntryBytes || total > limits.maxTotalBytes) error("ZIP_LIMIT_EXCEEDED: byte budget")
                            out.write(buffer, 0, read)
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        ZipExtractionResult(true)
    } catch (error: Exception) {
        ZipExtractionResult(false, error.message ?: "ZIP_LIMIT_EXCEEDED")
    }
}
