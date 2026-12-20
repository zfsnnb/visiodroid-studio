package com.zfsn.visiodroidstudio.ui.editor

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test

class RuntimeSnapshotPlumbingSourceTest {
    @Test
    fun runtimeFileUsesTheSameValidatedProjectRelativeMappingAsSnapshot() {
        val project = Files.createTempDirectory("preview-project").toFile()
        val snapshot = Files.createTempDirectory("preview-snapshot").toFile()
        val logical = project.resolve("app/server.php").apply { parentFile.mkdirs(); writeText("disk") }

        assertEquals(snapshot.resolve("app/server.php").canonicalFile, mapPreviewRuntimeFile(project, snapshot, logical))
    }

    @Test
    fun runtimeFileRejectsFilesOutsideLogicalProject() {
        val project = Files.createTempDirectory("preview-project").toFile()
        val snapshot = Files.createTempDirectory("preview-snapshot").toFile()
        val outside = Files.createTempFile("outside", ".php").toFile()

        try {
            mapPreviewRuntimeFile(project, snapshot, outside)
            fail("Expected out-of-project runtime mapping rejection")
        } catch (error: IllegalArgumentException) {
            assertFalse(error.message.orEmpty().isBlank())
        }
    }
}
