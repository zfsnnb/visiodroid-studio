package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EditorPersistenceSourceTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val editorScreen = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/EditorScreen.kt").readText()
    private val fileTree = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/EditorFileTree.kt").readText()
    private val fileTreeSafety = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/FileTreeSafety.kt").readText()
    private val svgModeStore = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/SvgModeStore.kt").readText()

    @Test
    fun projectRootRenameMigratesPersistedEditorState() {
        assertTrue(
            "Root rename should migrate opened tabs and tree state to the new project path",
            editorScreen.contains("migratePersistedEditorPaths(prefs, projectPath, newPath, oldPath, newPath)") &&
                editorScreen.contains("migratePathState(oldPath, newPath)") &&
                editorScreen.contains("if (oldPath == projectDir.absolutePath)") &&
                editorScreen.contains("SvgModeStore.migrateProjectPath(prefs, projectPath, newPath)")
        )
    }

    @Test
    fun projectRootRenamePlansDraftsIntoNewProjectDirectory() {
        val filesDir = File("/data/user/0/app/files")
        val oldProject = "/workspace/old-project"
        val newProject = "/workspace/new-project"
        val paths = listOf(
            oldProject,
            "$oldProject/index.html",
            "$oldProject/src/app.js",
            "/workspace/unrelated.txt"
        )

        val migrations = planEditorDraftMigrations(
            candidatePaths = paths,
            oldPath = oldProject,
            newPath = newProject,
            oldDraftDir = editorDraftDirectory(filesDir, oldProject),
            newDraftDir = editorDraftDirectory(filesDir, newProject)
        )

        assertEquals(3, migrations.size)
        assertTrue(migrations.all { it.sourceDraft.parentFile == editorDraftDirectory(filesDir, oldProject) })
        assertTrue(migrations.all { it.targetDraft.parentFile == editorDraftDirectory(filesDir, newProject) })
        assertEquals(
            listOf(newProject, "$newProject/index.html", "$newProject/src/app.js"),
            migrations.map { it.newPath }
        )
    }

    @Test
    fun pathMigrationFlushesSnapshotsAndMovesEditorIdentityBeforeSuspending() {
        val migration = editorScreen
            .substringAfter("suspend fun migratePathState(oldPath: String, newPath: String)")
            .substringBefore("fun removeHistoryPath")
        val firstSuspension = listOf(".join()", "withContext(")
            .map { migration.indexOf(it) }
            .filter { it >= 0 }
            .let { indexes -> if (indexes.isEmpty()) error("migratePathState should contain a suspension point") else indexes.min()!! }

        listOf(
            "snapshotCoordinator.flush(key)",
            "editorInstances.remove(key)",
            "editorLanguageReadiness.remove(key)",
            "editorPaths[editor] = migrateKey(path)",
            "draftFileOverrides[migration.newPath] = migration.targetDraft",
            "draftIoMutexes.putIfAbsent(migration.newPath, mutex)"
        ).forEach { operation ->
            val index = migration.indexOf(operation)
            assertTrue("$operation must run before migratePathState suspends", index in 0 until firstSuspension)
        }
    }

    @Test
    fun editorRestoreAndDraftIoRunsOffMainThread() {
        assertTrue(editorScreen.contains("withContext(Dispatchers.IO)"))
        assertTrue(editorScreen.contains("loadInitialEditorState"))
        assertTrue(editorScreen.contains("loadEditorSession"))
        assertTrue(editorScreen.contains("writeDraftSnapshot"))
    }

    @Test
    fun fileTreeScansAsynchronouslyAndVersionsAllThumbnailCaches() {
        assertTrue(fileTree.contains("produceState"))
        assertTrue(fileTree.contains("withContext(Dispatchers.IO)"))
        assertTrue(fileTree.contains("buildFileTreeSnapshot"))
        assertTrue(fileTree.contains("\"${'$'}{file.absolutePath}:${'$'}{metadata.lastModified}:${'$'}{metadata.length}:22\""))
        assertTrue(fileTree.contains("memoryCacheKey(cacheKey)"))
        assertTrue(fileTree.contains("diskCacheKey(cacheKey)"))
    }

    @Test
    fun treeExpansionStatePersistsAfterAppExit() {
        assertTrue(
            "Tree expansion changes should be written to SharedPreferences, not only kept in memory",
            editorScreen.contains("expandedPathsPersistenceKey") &&
                editorScreen.contains("LaunchedEffect(expandedPathsPersistenceKey, settingRestoreTreeState)")
        )
    }

    @Test
    fun svgPreviewModePersistsByProjectRelativePath() {
        assertTrue(
            "SVG preview/edit mode should persist by project-relative path across projects and process restore",
            editorScreen.contains("SvgModeStore.relativePath(currentFile.absolutePath, projectPath)") &&
                editorScreen.contains("SvgModeStore.read(prefs, projectPath, svgRelativePath)") &&
                editorScreen.contains("SvgModeStore.write(prefs, projectPath, svgRelativePath, svgPreviewMode)") &&
                svgModeStore.contains("projectPath") &&
                svgModeStore.contains("relativePath")
        )
        assertFalse(editorScreen.contains("persistedSvgPreviewModeKey"))
        assertFalse(editorScreen.contains("projectRelativePath("))
        assertFalse(editorScreen.contains("var svgPreviewMode by remember(currentFile.absolutePath) { mutableStateOf(isSvgFile) }"))
    }

    @Test
    fun multiSelectToolbarOffersShareWithoutCopyPaths() {
        assertTrue(
            "File tree multi-select toolbar should include share actions",
            fileTree.contains("onShareSelected") && fileTree.contains("Icons.Default.Share")
        )
        assertFalse(fileTree.contains("onCopySelectedPaths"))
        assertFalse(fileTree.contains("Icons.Default.ContentCopy"))
        assertFalse(editorScreen.contains("ClipData.newPlainText(\"selected_paths\""))
    }

    @Test
    fun fileMutationsExpandRefreshAndRevealTheirTargetParent() {
        assertTrue(editorScreen.contains("fun revealTreeTarget(parent: File, revealPath: String = parent.absolutePath)"))
        assertTrue(editorScreen.contains("pendingRevealPath = revealPath"))
        assertTrue(editorScreen.contains("treeExpandedPaths[parent.absolutePath] = true"))
        assertTrue(editorScreen.contains("treeRefreshKey++"))
        assertTrue(editorScreen.contains("revealTrigger++"))
        assertTrue(editorScreen.contains("revealTreeTarget(targetParent)"))
        assertTrue(editorScreen.contains("revealTreeTarget(canonicalDestDir, dest.absolutePath)"))
    }

    @Test
    fun fileTreePathChecksUseSeparatorBoundaries() {
        assertTrue(fileTree.contains("isSamePathOrDescendant"))
        assertTrue(fileTreeSafety.contains("parentPath + File.separator"))
        assertFalse(fileTree.contains("currentFilePath.startsWith(file.absolutePath)"))
    }
}
