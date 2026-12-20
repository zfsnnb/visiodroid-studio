package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileTreeSafetyTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun canonicalBoundaryAcceptsDescendantsAndRejectsSiblingPrefixes() {
        val parent = temp.newFolder("project")
        val child = File(parent, "src/main.kt").apply {
            parentFile.mkdirs()
            writeText("ok")
        }
        val siblingPrefix = temp.newFolder("project-copy")

        assertTrue(isCanonicalSamePathOrDescendant(parent, parent))
        assertTrue(isCanonicalSamePathOrDescendant(child, parent))
        assertFalse(isCanonicalSamePathOrDescendant(siblingPrefix, parent))
    }

    @Test
    fun boundedScanRejectsSymlinkEscapeWhenSupported() {
        val root = temp.newFolder("symlink-project")
        val outside = temp.newFolder("outside")
        val link = File(root, "outside-link")
        if (runCatching { Files.createSymbolicLink(link.toPath(), outside.toPath()) }.isFailure) return

        val scan = scanBoundedFileTree(root)

        assertFalse(scan.nodes.any { it.file.absolutePath == link.absolutePath })
    }

    @Test
    fun boundedScanTerminatesSymlinkDirectoryLoopWhenSupported() {
        val root = temp.newFolder("loop-project")
        val child = File(root, "child").apply { mkdirs() }
        val loop = File(child, "loop")
        if (runCatching { Files.createSymbolicLink(loop.toPath(), root.toPath()) }.isFailure) return

        val scan = scanBoundedFileTree(root, maxNodes = 32)
        val canonicalDirectories = scan.nodes.filter { it.file.isDirectory }.map { it.file.canonicalPath }

        assertTrue(scan.nodes.size <= 32)
        assertTrue(canonicalDirectories.size == canonicalDirectories.distinct().size)
    }

    @Test
    fun boundedScanTruncatesAtNodeBudget() {
        val root = temp.newFolder("budget-project")
        repeat(20) { index -> File(root, "file-$index.txt").writeText("$index") }

        val scan = scanBoundedFileTree(root, maxNodes = 5)

        assertTrue(scan.nodes.size == 5)
        assertTrue(scan.truncated)
    }

    @Test
    fun snapshotPublicationRequiresCurrentVersion() {
        assertTrue(shouldPublishFileTreeSnapshot(snapshotVersion = 7, latestVersion = 7))
        assertFalse(shouldPublishFileTreeSnapshot(snapshotVersion = 6, latestVersion = 7))
        assertFalse(shouldPublishFileTreeSnapshot(snapshotVersion = 8, latestVersion = 7))
    }

    @Test
    fun projectDatabaseDirectoryRemainsVisibleWhileOtherInternalPathsStayHidden() {
        val source = File(System.getProperty("user.dir"), "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/EditorFileTree.kt").readText()
        val predicate = source.substringAfter("private fun isHiddenInternalPath").substringBefore("private const val TREE_BASELINE")

        assertTrue(predicate.contains("file.name == \".vds\""))
        assertTrue(predicate.contains(".database-staging"))
    }

    @Test
    fun directedTargetScanRevealsAncestorChainOutsideNormalBudget() {
        val root = temp.newFolder("large-project")
        repeat(20) { index -> File(root, "dir-${index.toString().padStart(2, '0')}").mkdirs() }
        val target = File(root, "dir-19/deep/current.txt").apply {
            parentFile.mkdirs()
            writeText("target")
        }

        val initial = scanBoundedFileTree(root, maxNodes = 5)
        val directed = scanBoundedPathToTarget(root, target, maxNodes = 8)

        assertFalse(initial.nodes.any { it.file.absolutePath == target.absolutePath })
        assertTrue(directed.nodes.any { it.file.absolutePath == target.absolutePath })
        assertTrue(directed.nodes.size <= 8)
        assertTrue(directed.childrenByDirectory[root.absolutePath].orEmpty().any { it.name == "dir-19" })
        assertTrue(directed.childrenByDirectory[File(root, "dir-19").absolutePath].orEmpty().any { it.name == "deep" })
    }
}
