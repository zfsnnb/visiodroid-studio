package com.zfsn.visiodroidstudio.mcp

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class McpAuthorizedProjectTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun acceptsOnlyVisibleDirectChildAndReturnsCanonicalRoot() {
        val projectsRoot = temp.newFolder("Projects")
        val project = File(projectsRoot, "sample").apply {
            mkdir()
            File(this, "build.gradle.kts").writeText("plugins {}")
        }

        val authorized = McpAuthorizedProject.authorize(project.path, projectsRoot)

        assertEquals(project.canonicalFile, authorized.root)
    }

    @Test
    fun rejectsCollectionRootNestedExternalAndInvisibleDirectories() {
        val projectsRoot = temp.newFolder("Projects")
        val project = File(projectsRoot, "sample").apply {
            mkdir()
            File(this, "build.gradle.kts").writeText("plugins {}")
        }
        val nested = File(project, "nested").apply { mkdir() }
        val external = temp.newFolder("external")
        val invisible = File(projectsRoot, ".hidden").apply { mkdir() }

        listOf(projectsRoot, nested, external, invisible).forEach { candidate ->
            val error = assertThrows(McpWorkspaceException::class.java) {
                McpAuthorizedProject.authorize(candidate.path, projectsRoot)
            }
            assertEquals("project_not_authorized", error.code)
            assertFalse(error.message.orEmpty().contains(candidate.absolutePath))
        }
    }

    @Test
    fun rejectsSymbolicProjectRoot() {
        val projectsRoot = temp.newFolder("Projects")
        val external = temp.newFolder("external-project").apply {
            File(this, "build.gradle.kts").writeText("plugins {}")
        }
        val linked = File(projectsRoot, "linked")
        Files.createSymbolicLink(linked.toPath(), external.toPath())

        val error = assertThrows(McpWorkspaceException::class.java) {
            McpAuthorizedProject.authorize(linked.path, projectsRoot)
        }

        assertEquals("symbolic_link", error.code)
    }

    @Test
    fun rejectsSymbolicProjectsCollectionRoot() {
        val actualProjectsRoot = temp.newFolder("actual-projects")
        val project = File(actualProjectsRoot, "sample").apply {
            mkdir()
            File(this, "build.gradle.kts").writeText("plugins {}")
        }
        val linkedProjectsRoot = File(temp.root, "linked-projects")
        Files.createSymbolicLink(linkedProjectsRoot.toPath(), actualProjectsRoot.toPath())

        val error = assertThrows(McpWorkspaceException::class.java) {
            McpAuthorizedProject.authorize(File(linkedProjectsRoot, project.name).path, linkedProjectsRoot)
        }

        assertEquals("symbolic_link", error.code)
    }
}
