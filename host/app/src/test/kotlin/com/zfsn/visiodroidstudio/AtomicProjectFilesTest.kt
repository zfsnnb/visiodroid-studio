package com.zfsn.visiodroidstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AtomicProjectFilesTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun writePairPublishesBothFiles() {
        val first = temp.newFile("project_config.json").apply { writeText("old-config") }
        val second = temp.newFile("project.json").apply { writeText("old-project") }

        AtomicProjectFiles.writePair(mapOf(first to "new-config", second to "new-project"))

        assertEquals("new-config", first.readText())
        assertEquals("new-project", second.readText())
    }

    @Test
    fun writePairRestoresBothFilesWhenSecondCommitFails() {
        val first = temp.newFile("rollback-config.json").apply { writeText("old-config") }
        val second = File(temp.root, "rollback-project.json")
        var commits = 0

        val error = runCatching {
            AtomicProjectFiles.writePair(mapOf(first to "new-config", second to "new-project")) { source, target ->
                commits++
                if (commits == 2) error("simulated commit failure")
                AtomicProjectFiles.atomicReplace(source, target)
            }
        }.exceptionOrNull()

        assertEquals("simulated commit failure", error?.message)
        assertEquals("old-config", first.readText())
        assertFalse(second.exists())
    }
}
