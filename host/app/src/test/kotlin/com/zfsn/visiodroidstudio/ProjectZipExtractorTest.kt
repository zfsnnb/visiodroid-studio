package com.zfsn.visiodroidstudio

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectZipExtractorTest {
    @Test
    fun normalZipExtractsSuccessfully() {
        val destination = Files.createTempDirectory("vds-zip-normal").toFile()

        val result = ProjectZipExtractor.extract(
            ByteArrayInputStream(zipOf("src/index.html" to "ok")),
            destination,
            ZipImportLimits(maxEntryBytes = 16, maxTotalBytes = 32, maxEntries = 4, maxDepth = 3)
        )

        assertTrue(result.success)
        assertEquals("ok", File(destination, "src/index.html").readText())
    }

    @Test
    fun rejectsEntryTotalCountAndDepthLimits() {
        val cases = listOf(
            zipOf("large.txt" to "12345") to ZipImportLimits(4, 20, 4, 3),
            zipOf("one.txt" to "123", "two.txt" to "456") to ZipImportLimits(4, 5, 4, 3),
            zipOf("one.txt" to "1", "two.txt" to "2") to ZipImportLimits(4, 20, 1, 3),
            zipOf("a/b/c/file.txt" to "1") to ZipImportLimits(4, 20, 4, 3)
        )

        cases.forEachIndexed { index, (archive, limits) ->
            val destination = Files.createTempDirectory("vds-zip-limit-$index").toFile()
            val result = ProjectZipExtractor.extract(ByteArrayInputStream(archive), destination, limits)

            assertFalse("case $index", result.success)
            assertTrue("case $index", result.message.contains("ZIP_LIMIT_EXCEEDED"))
        }
    }

    @Test
    fun rejectsDuplicateFileEntries() {
        val destination = Files.createTempDirectory("vds-zip-duplicate").toFile()
        File(destination, "same.txt").writeText("existing")
        val result = ProjectZipExtractor.extract(
            ByteArrayInputStream(zipOf("same.txt" to "replacement")),
            destination,
            ZipImportLimits(32, 64, 4, 3)
        )

        assertFalse(result.success)
        assertTrue(result.message.contains("重复文件"))
        assertEquals("existing", File(destination, "same.txt").readText())
    }

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray = ByteArrayOutputStream().use { bytes ->
        ZipOutputStream(bytes).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        bytes.toByteArray()
    }
}
