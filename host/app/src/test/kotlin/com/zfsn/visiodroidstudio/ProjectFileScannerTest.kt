package com.zfsn.visiodroidstudio

import com.zfsn.visiodroidstudio.manager.ProjectFileScanner
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProjectFileScannerTest {
    @Test
    fun stopsAtNodeLimit() {
        val root = Files.createTempDirectory("bounded-project-scan").toFile().apply { deleteOnExit() }
        repeat(5) { index -> root.resolve("$index-dir").mkdirs() }
        root.resolve("z-file.txt").writeText("late")

        assertNull(ProjectFileScanner(maxNodes = 3).findFirstFile(root))
    }

    @Test
    fun reusesValidCachedFile() {
        val root = Files.createTempDirectory("cached-project-scan").toFile().apply { deleteOnExit() }
        val first = root.resolve("first.txt").apply { writeText("first") }
        val scanner = ProjectFileScanner(maxNodes = 10)

        assertEquals(first.canonicalPath, scanner.findFirstFile(root)?.canonicalPath)
        root.resolve("earlier.txt").writeText("earlier")
        assertEquals(first.canonicalPath, scanner.findFirstFile(root)?.canonicalPath)
    }
}
