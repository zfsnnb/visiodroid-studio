package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class EditorFileTreeSelectionTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun collectSelectableFilePathsSkipsHiddenProjectInternals() {
        val root = temp.newFolder("project")
        root.resolve("visible.txt").writeText("ok")
        root.resolve(".secret").writeText("hidden")
        root.resolve("android-shell-source").mkdirs()
        root.resolve("android-shell-source/internal.txt").writeText("hidden")

        val paths = scanBoundedFileTree(
            root = root,
            isHidden = { file -> file.name.startsWith(".") || file.name == "android-shell-source" }
        ).nodes.drop(1).map { it.file.absolutePath.removePrefix(root.absolutePath).trimStart('/') }

        assertFalse(paths.contains(""))
        assertTrue(paths.contains("visible.txt"))
        assertFalse(paths.contains(".secret"))
        assertFalse(paths.contains("android-shell-source"))
        assertFalse(paths.contains("android-shell-source/internal.txt"))
    }

    @Test
    fun projectRootHasNoManualSelectionEntryPoint() {
        val source = File(
            appRoot,
            "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/EditorFileTree.kt"
        ).readText()

        assertTrue(source.contains("if (level > 0) onToggleSelect?.invoke(file)"))
        assertTrue(source.contains("onFileLongClick(file)"))
        assertTrue(source.contains(".clickable(enabled = level > 0) { onToggleSelect?.invoke(file) }"))
    }

    @Test
    fun deletingCurrentFilesUsesAnExistingFallbackAndClearsExpandedDescendants() {
        val source = File(
            appRoot,
            "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/EditorScreen.kt"
        ).readText()

        assertTrue(source.contains("firstBoundedProjectFile(projectDir)"))
        assertTrue(source.contains("firstOrNull { candidate -> candidate.exists() && candidate.isFile }"))
        assertTrue(source.contains("val fallback = remainingFallback"))
        assertFalse(source.contains("currentFile = fallback ?: startFile"))
        assertFalse(source.contains("fileHistory.add(startFile.absolutePath)"))
        assertTrue(source.contains("historyIndex = -1"))
        assertTrue(source.split("openFileRequestId++").size - 1 >= 2)
        assertTrue(source.contains("pendingFocusRunnables.remove(editor)"))
        assertTrue(source.contains("releaseEditor(path)"))
        assertTrue(source.contains("expandedPath.startsWith(\"${'$'}deletedRootPath${'$'}{File.separator}\")"))
    }
}
