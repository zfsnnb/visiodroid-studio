package com.zfsn.visiodroidstudio.ui.editor

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import io.github.rosemoe.sora.widget.CodeEditor
import java.io.File

@Stable
data class EditorSettings(
    var fontSize: Float = 14f,
    var wordWrap: Boolean = false,
    var lineNumbers: Boolean = true,
    var tabWidth: Int = 4,
    var theme: String = "Darcula",
    var showWhitespace: Boolean = false,
    var autoComplete: Boolean = true,
    var highlightCurrentLine: Boolean = true,
    var symbolKeys: String = """Tab { } ( ) [ ] < > ; = \" ' : , . / \\ + - * ! ? $ % & |""",
    var enableTabs: Boolean = true
)

@Composable
fun rememberEditorState(
    projectPath: String,
    initialFilePath: String
): EditorState {
    return remember(projectPath, initialFilePath) {
        EditorState(projectPath, initialFilePath)
    }
}

@Stable
class EditorState(
    val projectPath: String,
    initialFilePath: String
) {
    var currentFile by mutableStateOf(File(initialFilePath))
    var editorInstance by mutableStateOf<CodeEditor?>(null)
    val openedTabs = mutableStateListOf<File>(currentFile)
    val expandedPaths = mutableStateMapOf<String, Boolean>()
    var treeRefreshKey by mutableIntStateOf(0)
    var revealTrigger by mutableIntStateOf(0)
    var showCreateDialog by mutableStateOf(false)
    var showSettingsDialog by mutableStateOf(false)
    var showJumpLineDialog by mutableStateOf(false)
    var showPaletteDialog by mutableStateOf(false)
    var createParentDir by mutableStateOf<File?>(null)
    var fileToOperate by mutableStateOf<File?>(null)
    var fileToRename by mutableStateOf<File?>(null)
    var fileInfoToShow by mutableStateOf<File?>(null)
    var fileToDeleteConfirm by mutableStateOf<File?>(null)
    val settings = EditorSettings()

    fun openFile(file: File, saveCurrent: () -> Unit) {
        if (file.isFile) {
            try {
                saveCurrent()
                currentFile = file
                editorInstance?.setText(file.readText())
                if (!openedTabs.any { it.absolutePath == file.absolutePath }) {
                    openedTabs.add(file)
                }
            } catch (_: Exception) { }
        }
    }

    fun saveCurrentFile(): Boolean {
        return if (currentFile.exists() && currentFile.isFile) {
            try {
                currentFile.writeText(editorInstance?.text.toString())
                true
            } catch (_: Exception) {
                false
            }
        } else false
    }

    fun closeTab(file: File) {
        saveCurrentFile()
        val idx = openedTabs.indexOf(file)
        if (idx >= 0) {
            openedTabs.removeAt(idx)
            if (file.absolutePath == currentFile.absolutePath && openedTabs.isNotEmpty()) {
                val newIdx = if (idx < openedTabs.size) idx else openedTabs.size - 1
                currentFile = openedTabs[newIdx]
                editorInstance?.setText(currentFile.readText())
            }
        }
    }

    fun revealCurrentFileInTree() {
        var parent = currentFile.parentFile
        while (parent != null && parent.absolutePath.startsWith(projectPath)) {
            expandedPaths[parent.absolutePath] = true
            parent = parent.parentFile
        }
        treeRefreshKey++
        revealTrigger++
    }

    fun refreshTree() {
        treeRefreshKey++
    }

    fun renameFile(file: File, newName: String): Boolean {
        return if (newName.isNotBlank() && newName != file.name) {
            val dest = File(file.parent, newName)
            if (file.renameTo(dest)) {
                treeRefreshKey++
                if (currentFile.absolutePath == file.absolutePath) currentFile = dest
                val idx = openedTabs.indexOfFirst { it.absolutePath == file.absolutePath }
                if (idx >= 0) openedTabs[idx] = dest
                true
            } else false
        } else false
    }

    fun deleteFile(file: File): Boolean {
        return if (file.deleteRecursively()) {
            openedTabs.removeAll { it.absolutePath.startsWith(file.absolutePath) }
            treeRefreshKey++
            true
        } else false
    }

    fun createFile(parent: File, name: String, isDirectory: Boolean): Boolean {
        val f = File(parent, name)
        val success = if (isDirectory) f.mkdirs() else f.createNewFile()
        if (success) {
            expandedPaths[parent.absolutePath] = true
            treeRefreshKey++
        }
        return success
    }
}
