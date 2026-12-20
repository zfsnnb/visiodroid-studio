package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNoException
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class EditorSessionSkeletonTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun validPersistedCurrentFileIsSelectedAndFirstTab() {
        val projectDir = temp.newFolder("project")
        val startFile = File(projectDir, "index.html").apply { writeText("start") }
        val restoredFile = File(projectDir, "src/app.js").apply {
            parentFile?.mkdirs()
            writeText("restored")
        }

        val skeleton = restoreEditorSessionSkeleton(
            projectDir = projectDir,
            startFile = startFile,
            restoredPath = restoredFile.absolutePath,
            persistedPaths = listOf(startFile.absolutePath, restoredFile.absolutePath)
        )

        assertEquals(restoredFile.canonicalFile, skeleton.currentFile)
        assertEquals(listOf(restoredFile.canonicalFile, startFile.canonicalFile), skeleton.tabs)
        assertFalse(skeleton.sessionReady)
    }

    @Test
    fun missingPersistedFilesAreExcluded() {
        val projectDir = temp.newFolder("project")
        val startFile = File(projectDir, "index.html").apply { writeText("start") }
        val existingTab = File(projectDir, "styles.css").apply { writeText("body {}") }

        val skeleton = restoreEditorSessionSkeleton(
            projectDir = projectDir,
            startFile = startFile,
            restoredPath = startFile.absolutePath,
            persistedPaths = listOf(
                File(projectDir, "missing.js").absolutePath,
                existingTab.absolutePath
            )
        )

        assertEquals(listOf(startFile.canonicalFile, existingTab.canonicalFile), skeleton.tabs)
    }

    @Test
    fun duplicateCanonicalTabPathsKeepOneStableIdentity() {
        val projectDir = temp.newFolder("project")
        val startFile = File(projectDir, "index.html").apply { writeText("start") }
        val sourceDir = File(projectDir, "src").apply { mkdirs() }
        val tab = File(sourceDir, "app.js").apply { writeText("app") }
        val duplicatePath = File(sourceDir, "../src/app.js").path

        val skeleton = restoreEditorSessionSkeleton(
            projectDir = projectDir,
            startFile = startFile,
            restoredPath = startFile.absolutePath,
            persistedPaths = listOf(tab.absolutePath, duplicatePath, tab.absolutePath)
        )

        assertEquals(listOf(startFile.canonicalFile, tab.canonicalFile), skeleton.tabs)
    }

    @Test
    fun missingPersistedCurrentFallsBackToStartFile() {
        val projectDir = temp.newFolder("project")
        val startFile = File(projectDir, "index.html").apply { writeText("start") }
        val otherTab = File(projectDir, "app.js").apply { writeText("app") }

        val skeleton = restoreEditorSessionSkeleton(
            projectDir = projectDir,
            startFile = startFile,
            restoredPath = File(projectDir, "removed.js").absolutePath,
            persistedPaths = listOf(otherTab.absolutePath)
        )

        assertEquals(startFile.canonicalFile, skeleton.currentFile)
        assertEquals(listOf(startFile.canonicalFile, otherTab.canonicalFile), skeleton.tabs)
    }

    @Test
    fun missingStartFileFallsBackToPreferredProjectEntry() {
        val projectDir = temp.newFolder("project")
        val preferred = File(projectDir, "index.html").apply { writeText("preferred") }

        val skeleton = restoreEditorSessionSkeleton(
            projectDir = projectDir,
            startFile = File(projectDir, "removed.html"),
            restoredPath = File(projectDir, "also-removed.html").absolutePath,
            persistedPaths = emptyList()
        )

        assertEquals(preferred.canonicalFile, skeleton.currentFile)
        assertEquals(listOf(preferred.canonicalFile), skeleton.tabs)
    }

    @Test
    fun outsideStartFileFallsBackToFirstLegalProjectFile() {
        val projectDir = temp.newFolder("project")
        val source = File(projectDir, "src/main.kt").apply {
            parentFile?.mkdirs()
            writeText("fun main() = Unit")
        }
        val outside = temp.newFile("outside.kt")

        val skeleton = restoreEditorSessionSkeleton(
            projectDir = projectDir,
            startFile = outside,
            restoredPath = outside.absolutePath,
            persistedPaths = emptyList()
        )

        assertEquals(source.canonicalFile, skeleton.currentFile)
        assertEquals(listOf(source.canonicalFile), skeleton.tabs)
    }

    @Test
    fun persistedPathsAreBoundedToThirtyTwoTabsIncludingCurrent() {
        val projectDir = temp.newFolder("project")
        val startFile = File(projectDir, "current.txt").apply { writeText("current") }
        val persisted = (1..40).map { index ->
            File(projectDir, "tab-$index.txt").apply { writeText(index.toString()) }.absolutePath
        }

        val skeleton = restoreEditorSessionSkeleton(
            projectDir = projectDir,
            startFile = startFile,
            restoredPath = startFile.absolutePath,
            persistedPaths = persisted
        )

        assertEquals(MAX_RESTORED_EDITOR_TABS, skeleton.tabs.size)
        assertEquals(startFile.canonicalFile, skeleton.tabs.first())
        assertEquals(File(projectDir, "tab-31.txt").canonicalFile, skeleton.tabs.last())
    }

    @Test
    fun preferredSymlinkOutsideProjectIsRejectedAfterCanonicalization() {
        val projectDir = temp.newFolder("project")
        val outside = temp.newFile("outside.html")
        val internal = File(projectDir, "src/main.kt").apply {
            parentFile?.mkdirs()
            writeText("internal")
        }
        try {
            Files.createSymbolicLink(File(projectDir, "index.html").toPath(), outside.toPath())
        } catch (error: Exception) {
            assumeNoException(error)
        }

        val skeleton = restoreEditorSessionSkeleton(
            projectDir = projectDir,
            startFile = File(projectDir, "missing.kt"),
            restoredPath = "",
            persistedPaths = emptyList()
        )

        assertEquals(internal.canonicalFile, skeleton.currentFile)
        assertTrue(skeleton.tabs.all { isCanonicalSamePathOrDescendant(it, projectDir.canonicalFile) })
    }

    @Test
    fun scanSymlinkOutsideProjectCannotBecomeFallback() {
        val projectDir = temp.newFolder("project")
        val outside = temp.newFile("outside.txt")
        try {
            Files.createSymbolicLink(File(projectDir, "linked.txt").toPath(), outside.toPath())
        } catch (error: Exception) {
            assumeNoException(error)
        }

        val skeleton = restoreEditorSessionSkeleton(
            projectDir = projectDir,
            startFile = File(projectDir, "missing.txt"),
            restoredPath = "",
            persistedPaths = emptyList()
        )

        assertTrue(skeleton.isEmpty)
        assertTrue(skeleton.tabs.isEmpty())
    }

    @Test
    fun projectWithoutLegalFilesReturnsReadyEmptySkeleton() {
        val projectDir = temp.newFolder("empty-project")

        val skeleton = restoreEditorSessionSkeleton(
            projectDir = projectDir,
            startFile = File(projectDir, "missing.txt"),
            restoredPath = "",
            persistedPaths = emptyList()
        )

        assertTrue(skeleton.isEmpty)
        assertTrue(skeleton.sessionReady)
        assertTrue(skeleton.tabs.isEmpty())
        assertFalse(skeleton.currentFile.exists())
        assertTrue(isCanonicalSamePathOrDescendant(skeleton.currentFile, projectDir.canonicalFile))
    }

    @Test
    fun preferredInitialFileUsesAbsoluteInitialWhenNamedEntriesAreMissing() {
        val projectDir = temp.newFolder("project")
        File(projectDir, "decoy.txt").writeText("decoy")
        val initialFile = File(projectDir, "a/b/c/d/e/f/g/main.kt").apply {
            parentFile?.mkdirs()
            writeText("initial")
        }

        val preferred = preferredInitialFile(projectDir.absolutePath, initialFile.absolutePath)

        assertEquals(initialFile.canonicalFile, preferred)
    }
}
