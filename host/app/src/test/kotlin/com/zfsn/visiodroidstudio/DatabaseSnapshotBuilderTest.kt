package com.zfsn.visiodroidstudio

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DatabaseSnapshotBuilderTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun snapshotIncludesCurrentDataAndExcludesRuntimeFilesAndCredentials() {
        val project = folder.newFolder("project")
        File(project, ".vds/database/data/app/table.frm").apply { parentFile.mkdirs(); writeText("table") }
        File(project, ".vds/database/logs/mariadb.log").apply { parentFile.mkdirs(); writeText("log") }
        File(project, ".vds/database/run/mariadb.pid").apply { parentFile.mkdirs(); writeText("1") }
        File(project, ".vds/database/database.config.php").apply { writeText("password") }
        val result = DatabaseSnapshotBuilder.create(project, File(folder.root, "database.zip"))
        ZipFile(result.archive).use { zip ->
            assertTrue(zip.getEntry("data/app/table.frm") != null)
            assertFalse(zip.getEntry("logs/mariadb.log") != null)
            assertFalse(zip.getEntry("run/mariadb.pid") != null)
            assertFalse(zip.getEntry("database.config.php") != null)
        }
        assertTrue(result.sha256.length == 64)
        assertEquals(result.sha256, sha256(result.archive))
        DatabaseSnapshotBuilder.verify(result.archive, result.sha256, result.size)
    }

    @Test
    fun snapshotRejectsSourceDataOverConfiguredLimit() {
        val project = folder.newFolder("oversized-project")
        File(project, ".vds/database/data/large.ibd").apply {
            parentFile.mkdirs()
            writeBytes(ByteArray(33))
        }

        val error = assertThrows(IllegalArgumentException::class.java) {
            DatabaseSnapshotBuilder.create(project, File(folder.root, "oversized.zip"), maxSourceBytes = 32L)
        }

        assertTrue(error.message.orEmpty().contains("上限"))
    }

    @Test
    fun verificationReopensArchiveAndRejectsUnreadableOrMismatchedOutput() {
        val project = folder.newFolder("verified-project")
        File(project, ".vds/database/data/app/table.frm").apply { parentFile.mkdirs(); writeText("table") }
        val result = DatabaseSnapshotBuilder.create(project, File(folder.root, "verified.zip"))

        assertThrows(IllegalArgumentException::class.java) {
            DatabaseSnapshotBuilder.verify(result.archive, "0".repeat(64), result.size)
        }
        result.archive.writeText("not-a-zip")
        assertThrows(IOException::class.java) {
            DatabaseSnapshotBuilder.verify(result.archive, sha256(result.archive), result.archive.length())
        }
    }

    @Test
    fun cancellationDuringCopyDoesNotPublishPartialArchive() {
        val project = folder.newFolder("cancelled-project")
        File(project, ".vds/database/data/app/table.ibd").apply {
            parentFile.mkdirs()
            writeBytes(ByteArray(DEFAULT_BUFFER_SIZE * 3) { 7 })
        }
        val output = File(folder.root, "cancelled.zip")
        var checks = 0

        assertThrows(DatabaseSnapshotCancelledException::class.java) {
            DatabaseSnapshotBuilder.create(project, output) { ++checks < 4 }
        }

        assertFalse(output.exists())
        assertTrue(checks >= 4)
    }

    private fun sha256(file: File): String = MessageDigest.getInstance("SHA-256").let { digest ->
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }
}
