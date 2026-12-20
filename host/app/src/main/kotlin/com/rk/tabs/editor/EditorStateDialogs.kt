package com.rk.tabs.editor

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.rk.color.ColorPicker
import com.rk.components.SingleInputDialog
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.search.FindingsDialog

/**
 * [CodeEditorState] 对话框宿主。
 *
 * 上游把这些对话框写在 `tabs/editor/EditorTab.kt` 的 `content()` Composable 里
 * （`EditorTab.kt:455-612`）；VDS 的 `EditorTab` 是纯数据桥接类，UI 在
 * `EditorScreen`，因此把四个对话框集中到这里，由 `EditorScreen` 挂载一次。
 *
 * 承接的状态与对应触发方：
 *
 * | 状态 | 触发方 |
 * | --- | --- |
 * | `showFindingsDialog` | `LspActions` 跳转定义 / 查找引用命中多个结果 |
 * | `showRenameDialog` | `RenameSymbolCommand`（LSP 重命名符号） |
 * | `showJumpToLineDialog` | `JumpToLineCommand`（Ctrl+G） |
 * | `showColorPicker` | 点击 inlay 颜色预览（`CodeEditorEvents` 的 InlayHintClickEvent） |
 *
 * 四段逻辑均与上游逐项对应，包含 `line:column` 的完整校验分支。
 */
@Composable
fun EditorStateDialogs(editorTab: EditorTab) {
    val editorState = editorTab.editorState

    if (editorState.showFindingsDialog) {
        FindingsDialog(
            title = editorState.findingsTitle,
            codeItems = editorState.findingsItems,
            description = editorState.findingsDescription,
            onFinish = { editorState.showFindingsDialog = false },
        )
    }

    if (editorState.showRenameDialog) {
        SingleInputDialog(
            title = stringResource(strings.rename_symbol),
            inputLabel = stringResource(strings.new_name),
            inputValue = editorState.renameValue,
            errorMessage = editorState.renameError,
            confirmEnabled = editorState.renameValue.isNotBlank(),
            onInputValueChange = {
                editorState.renameValue = it
                editorState.renameError = null
                if (editorState.renameValue.isBlank()) {
                    editorState.renameError = strings.name_empty_err.getString()
                }
            },
            onConfirm = { editorState.renameConfirm?.let { it(editorState.renameValue) } },
            onFinish = {
                editorState.renameValue = ""
                editorState.renameError = null
                editorState.renameConfirm = null
                editorState.showRenameDialog = false
            },
        )
    }

    if (editorState.showJumpToLineDialog) {
        SingleInputDialog(
            title = stringResource(strings.jump_to_line),
            inputLabel = stringResource(strings.line_number),
            inputValue = editorState.jumpToLineValue,
            errorMessage = editorState.jumpToLineError,
            confirmEnabled = editorState.jumpToLineValue.isNotBlank(),
            onInputValueChange = {
                val editor = editorState.editor.get()
                val lastLine = editor?.lineCount ?: 0

                editorState.jumpToLineValue = it
                editorState.jumpToLineError = null

                val parts = it.split(":")

                val line = parts.getOrNull(0)?.toIntOrNull()
                val column = parts.getOrNull(1)?.toIntOrNull()

                when {
                    line == null -> {
                        editorState.jumpToLineError = strings.value_invalid.getString()
                    }

                    column == null && parts.size > 1 -> {
                        editorState.jumpToLineError = strings.value_invalid.getString()
                    }

                    parts.size > 2 -> {
                        editorState.jumpToLineError = strings.value_invalid.getString()
                    }

                    line > lastLine -> {
                        editorState.jumpToLineError = strings.value_large.getString()
                    }

                    line < 1 -> {
                        editorState.jumpToLineError = strings.value_small.getString()
                    }

                    column != null && column < 1 -> {
                        editorState.jumpToLineError = strings.value_small.getString()
                    }
                }
            },
            onConfirm = {
                val editor = editorState.editor.get() ?: return@SingleInputDialog
                val parts = editorState.jumpToLineValue.split(":")
                val requestedLine = parts[0].toIntOrNull() ?: return@SingleInputDialog
                val lastLine = editor.lineCount.coerceAtLeast(1)
                // Keep the command useful even when a user enters a line beyond EOF:
                // clamp to the last real line instead of indexing past the text buffer.
                val line = (requestedLine - 1).coerceIn(0, lastLine - 1)
                val maxColumn = editor.text.getLine(line).length
                val requestedColumn = parts.getOrNull(1)?.toIntOrNull()?.minus(1) ?: 0
                val column = requestedColumn.coerceIn(0, maxColumn)

                editor.setSelection(line, column, true)
                editor.ensurePositionVisible(line, column, true)
                if (requestedLine > lastLine) {
                    com.rk.utils.toast("输入行号超出范围，已定位到最后一行（共 $lastLine 行）")
                }
            },
            onFinish = {
                editorState.jumpToLineValue = ""
                editorState.jumpToLineError = null
                editorState.showJumpToLineDialog = false
            },
        )
    }

    val showColorPicker = editorState.showColorPicker
    if (showColorPicker != null) {
        ColorPicker(
            initialColor = showColorPicker.first,
            initialFormat = showColorPicker.second,
            onApply = {
                val textRange = editorState.colorPickerRange ?: return@ColorPicker
                val editor = editorState.editor.get() ?: return@ColorPicker
                editor.text.replace(
                    textRange.start.line,
                    textRange.start.column,
                    textRange.end.line,
                    textRange.end.column,
                    it,
                )
            },
        ) {
            editorState.showColorPicker = null
        }
    }
}

/**
 * 为当前活跃标签页挂载 [EditorStateDialogs]。
 *
 * `EditorScreen` 只需调用这一个 Composable；当前 tab 由
 * [com.rk.commands.CurrentEditorTabHolder] 提供（`VdsEditorTabRegistry.setCurrent` 上报）。
 */
@Composable
fun CurrentEditorStateDialogs() {
    val tab = com.rk.commands.CurrentEditorTabHolder.currentTab ?: return
    EditorStateDialogs(tab)
}
