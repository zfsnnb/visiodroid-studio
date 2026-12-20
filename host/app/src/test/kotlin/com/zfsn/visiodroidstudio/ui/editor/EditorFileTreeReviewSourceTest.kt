package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorFileTreeReviewSourceTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val fileTree = source("EditorFileTree.kt")
    private val safety = source("FileTreeSafety.kt")
    private val editorScreen = source("EditorScreen.kt")
    private val editorDialogs = source("EditorDialogs.kt")

    private fun source(name: String) = File(
        appRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/$name"
    ).readText()

    @Test
    fun treeSnapshotHasCanonicalDeduplicationAndNodeBudget() {
        assertTrue(safety.contains("MAX_TREE_COMPOSED_NODES"))
        assertTrue(safety.contains("class TreeNodeCompositionBudget"))
        assertTrue(safety.contains("visitedCanonicalDirectories"))
        assertTrue(safety.contains("canonicalFile"))
        assertTrue(safety.contains("budget.tryAcquire()"))
        assertTrue(fileTree.contains("scanBoundedFileTree("))
    }

    @Test
    fun treeMetadataUsesOneVersionedIoSnapshot() {
        assertTrue(fileTree.contains("data class FileTreeSnapshot"))
        assertTrue(fileTree.contains("buildFileTreeSnapshot"))
        assertTrue(fileTree.contains("latestTreeRefreshKey"))
        assertTrue(fileTree.contains("shouldPublishFileTreeSnapshot(snapshot.version, latestTreeRefreshKey)"))
        assertTrue(fileTree.contains("withContext(Dispatchers.IO) {\n            buildFileTreeSnapshot"))
        assertFalse(fileTree.contains("withContext(Dispatchers.IO) { collectAllDirPaths(rootFile) }"))
        assertFalse(fileTree.contains("withContext(Dispatchers.IO) { computeTreeContentWidthDp(rootFile) }"))
        assertFalse(fileTree.contains("withContext(Dispatchers.IO) { collectSelectableFilePaths(rootFile) }"))
    }

    @Test
    fun writesUseCanonicalProjectBoundariesAndSaveableImportParent() {
        assertTrue(editorScreen.contains("isCanonicalSamePathOrDescendant"))
        assertTrue(safety.contains("file.canonicalFile.path"))
        assertTrue(editorScreen.contains("rememberSaveable(projectPath)"))
        assertTrue(editorScreen.contains("pendingImportParentRelativePath"))
        assertFalse(editorScreen.contains("var pendingImportParent by remember"))
    }

    @Test
    fun directoryImportReportsCountsAndRejectsZeroFileSuccess() {
        assertTrue(editorScreen.contains("data class DirectoryImportResult"))
        assertTrue(editorScreen.contains("copiedFiles"))
        assertTrue(editorScreen.contains("errors"))
        assertTrue(editorScreen.contains("if (result.copiedFiles > 0)"))
        assertFalse(editorScreen.contains("if (error == null) {\n                    revealTreeTarget(targetParent)"))
    }

    @Test
    fun editorDialogDirectoryReadsRunOnIo() {
        val fileInfo = editorDialogs.substringAfter("fun FileInfoDialog(").substringBefore("fun MoveToDialog(")
        val moveDialog = editorDialogs.substringAfter("fun MoveToDialog(")
        assertTrue(fileInfo.contains("produceState"))
        assertTrue(fileInfo.contains("withContext(Dispatchers.IO)"))
        assertTrue(moveDialog.contains("produceState"))
        assertTrue(moveDialog.contains("withContext(Dispatchers.IO)"))
        assertFalse(moveDialog.contains("val subDirs = remember(currentDir)"))
        assertTrue(moveDialog.contains("canonicalProjectRoot"))
        assertTrue(moveDialog.contains("remember(projectRoot.absolutePath)"))
    }

    @Test
    fun deletionFallbackUsesTheBoundedCanonicalTreeScan() {
        assertTrue(editorScreen.contains("firstBoundedProjectFile"))
        assertFalse(editorScreen.contains("projectDir.walkTopDown()"))
    }

    @Test
    fun multiSelectShareTraversalIsCanonicalAndBounded() {
        val zipFiles = editorScreen.substringAfter("private suspend fun zipFilesToCache")
            .substringBefore("private fun String.sanitizeArchiveName")
        assertTrue(zipFiles.contains("TreeNodeCompositionBudget"))
        assertTrue(zipFiles.contains("visitedCanonicalDirectories"))
        assertTrue(zipFiles.contains("canonicalFile"))
        assertTrue(zipFiles.contains("MAX_TREE_SCAN_DEPTH"))
    }

    @Test
    fun treeRowsUseReferenceExpansionAndDensitySizedCoilRequests() {
        assertTrue(fileTree.contains("expandVertically"))
        assertTrue(fileTree.contains("shrinkVertically"))
        assertTrue(fileTree.contains("LocalDensity.current"))
        assertTrue(fileTree.contains("22.dp.roundToPx()"))
        assertTrue(fileTree.contains(".size(thumbnailSizePx)"))
        assertFalse(fileTree.contains(".size(22)"))
    }

    @Test
    fun retainedTaskOneBehaviorsRemainPresent() {
        assertTrue(fileTree.contains("horizontalScroll(horizontalScrollState)"))
        assertFalse(fileTree.contains("onCopySelectedPaths"))
        assertTrue(fileTree.contains("if (level > 0) onToggleSelect?.invoke(file)"))
        assertTrue(fileTree.contains("onFileLongClick(file)"))
        assertTrue(editorScreen.contains("isProjectRoot = file.absolutePath == projectDir.absolutePath"))
        assertFalse(fileTree.contains("compactPackage"))
    }

    @Test
    fun editorScreenHasNoDuplicateImports() {
        val imports = editorScreen.lineSequence().filter { it.startsWith("import ") }.toList()
        assertTrue(imports.size == imports.distinct().size)
    }
}
