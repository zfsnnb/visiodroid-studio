package com.zfsn.visiodroidstudio

import java.io.IOException
import java.io.InputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlinx.coroutines.runBlocking

class BrandingAndPackagingPureTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun detectsImageTypeFromBytesInsteadOfProviderMime() {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
        val jpeg = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte())
        val webp = "RIFF0000WEBP".toByteArray(Charsets.US_ASCII)

        assertEquals("image/png" to "png", detectBrandingImageType(png))
        assertEquals("image/jpeg" to "jpg", detectBrandingImageType(jpeg))
        assertEquals("image/webp" to "webp", detectBrandingImageType(webp))
        assertNull(detectBrandingImageType("not-an-image".toByteArray()))
    }

    @Test(expected = IOException::class)
    fun boundedReadFailsAfterConsecutiveZeroByteReads() {
        object : InputStream() {
            override fun read(): Int = 0
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int = 0
        }.readBrandingBytes()
    }

    @Test
    fun packagingLabelsAndNotificationsDistinguishModes() {
        assertEquals("普通套壳打包", backgroundPackagingModeLabel(ApkPackagingMode.SHELL))
        assertEquals("编译打包", backgroundPackagingModeLabel(ApkPackagingMode.COMPILE))
        assertEquals(
            "普通套壳打包：完成",
            packagingNotificationText(ApkPackagingMode.SHELL, "完成")
        )
        assertEquals(
            "编译打包：完成",
            packagingNotificationText(ApkPackagingMode.COMPILE, "完成")
        )
    }

    @Test
    fun replacingBrandingImageRemovesOlderSupportedFormats() = runBlocking {
        val directory = temporaryFolder.newFolder("branding")
        File(directory, "app_icon.jpg").writeBytes(byteArrayOf(1))
        File(directory, "app_icon.jpeg").writeBytes(byteArrayOf(2))
        File(directory, "app_icon.webp").writeBytes(byteArrayOf(3))
        File(directory, "other.png").writeBytes(byteArrayOf(4))
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
        val image = BrandingImageSnapshot(pngBytes, "image/png", "png", 48, 48)

        assertEquals("app_icon.png", writeBrandingImageAtomically(image, directory, "app_icon"))
        assertTrue(File(directory, "app_icon.png").isFile)
        assertFalse(File(directory, "app_icon.jpg").exists())
        assertFalse(File(directory, "app_icon.jpeg").exists())
        assertFalse(File(directory, "app_icon.webp").exists())
        assertTrue(File(directory, "other.png").isFile)
        assertFalse(File(directory, ".app_icon.png.tmp").exists())
    }

    @Test
    fun clearingBrandingImageOnlyRemovesControlledBaseNameFormats() = runBlocking {
        val directory = temporaryFolder.newFolder("clear-branding")
        listOf("png", "jpg", "jpeg", "webp").forEach {
            File(directory, "app_icon.$it").writeBytes(byteArrayOf(1))
        }
        File(directory, "app_icon.svg").writeBytes(byteArrayOf(2))
        File(directory, "other.png").writeBytes(byteArrayOf(3))

        clearBrandingImages(directory, "app_icon")

        listOf("png", "jpg", "jpeg", "webp").forEach {
            assertFalse(File(directory, "app_icon.$it").exists())
        }
        assertTrue(File(directory, "app_icon.svg").isFile)
        assertTrue(File(directory, "other.png").isFile)
    }

    @Test
    fun backgroundBuildFailureMessagePrefixesModeAndPreservesDetails() {
        assertEquals(
            "普通套壳打包失败：签名失败\n证书已过期",
            backgroundBuildResultMessage(
                ApkPackagingMode.SHELL,
                BuildResult(false, "签名失败\n证书已过期", null)
            )
        )
        assertEquals(
            "构建完成",
            backgroundBuildResultMessage(
                ApkPackagingMode.COMPILE,
                BuildResult(true, "构建完成", null)
            )
        )
    }
}
