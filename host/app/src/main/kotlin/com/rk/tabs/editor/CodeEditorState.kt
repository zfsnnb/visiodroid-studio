package com.rk.tabs.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.TextFieldValue
import com.rk.color.ColorFormat
import com.rk.editor.Editor
import com.rk.search.CodeItem
import io.github.rosemoe.sora.text.TextRange
import java.lang.ref.WeakReference
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex

/**
 * 单个编辑器实例的 UI 状态。
 *
 * 结构对齐 Xed-Editor `core/main/.../tabs/editor/CodeEditorState.kt`，
 * 保留 LSP 层实际读写的字段：
 *
 * - [editor]：编辑器弱引用，LSP 通过它取 `Content`、光标、语言
 * - [editable]：格式化命令的可用性判定
 * - [contentRendered]：跳转定义/引用前等待目标文件内容渲染完成
 * - [showFindingsDialog] / [findingsItems] / [findingsTitle] / [findingsDescription]：
 *   多个定义/引用时的选择列表
 * - [showRenameDialog] / [renameValue] / [renameError] / [renameConfirm]：重命名符号对话框
 * - [showColorPicker] / [colorPickerRange]：点击 inlay 颜色预览后弹出取色器
 *
 * 命令系统（`com.rk.commands.editor.*`）另外依赖：
 *
 * - [isDirty]：刷新/保存命令判断是否有未保存改动
 * - [canUndo] / [canRedo] / [updateUndoRedo]：撤销、重做命令的可用性
 * - [isSearching] / [isReplaceShown] / [searchKeyword] / [replaceKeyword] 等：查找替换命令
 * - [showJumpToLineDialog] / [jumpToLineValue] / [jumpToLineError]：跳转到行命令
 * - [formatDeferred]：格式化完成信号，`editor.save` 在 `format_on_save` 开启时等待它
 * - [updateLock]：内容批量替换期间抑制脏标记与撤销栈同步
 */
class CodeEditorState {
    var editor: WeakReference<Editor?> = WeakReference(null)

    var editable by mutableStateOf(true)

    /** 是否存在未保存改动。由 `EditorScreen` 的脏标记同步而来。 */
    var isDirty by mutableStateOf(false)

    /**
     * 内容更新锁。
     *
     * 与上游同名同语义：`refresh()` 等批量替换内容的操作持有它，
     * `ContentChangeEvent` 订阅方在其被持有时跳过脏标记与撤销栈同步，
     * 避免把程序性替换误判为用户编辑。
     */
    val updateLock = Mutex()

    /**
     * 格式化完成信号。
     *
     * `editor.format_document` 触发格式化后由 `EditorFormatEvent` 订阅方 complete；
     * `EditorTab.save()` 在 `format_on_save` 开启时先 await 它再落盘。
     */
    var formatDeferred: CompletableDeferred<Boolean>? = null

    val contentRendered = CompletableDeferred<Unit>()

    var showFindingsDialog by mutableStateOf(false)
    var findingsItems by mutableStateOf(listOf<CodeItem>())
    var findingsTitle by mutableStateOf("")
    var findingsDescription by mutableStateOf("")

    var showRenameDialog by mutableStateOf(false)
    var renameValue by mutableStateOf("")
    var renameError by mutableStateOf<String?>(null)
    var renameConfirm by mutableStateOf<((String) -> Unit)?>(null)

    var textmateScope by mutableStateOf<String?>(null)

    var showColorPicker by mutableStateOf<Pair<Color, ColorFormat>?>(null)
    var colorPickerRange by mutableStateOf<TextRange?>(null)

    // ── 查找与替换（editor.search / editor.replace 命令）─────────────────────
    var isSearching by mutableStateOf(false)
    var isReplaceShown by mutableStateOf(false)
    var ignoreCase by mutableStateOf(true)
    var searchRegex by mutableStateOf(false)
    var searchWholeWord by mutableStateOf(false)
    var showOptionsMenu by mutableStateOf(false)
    var searchKeyword by mutableStateOf(TextFieldValue(""))
    var replaceKeyword by mutableStateOf(TextFieldValue(""))

    // ── 跳转到行（editor.jump_to_line 命令）────────────────────────────────
    var showJumpToLineDialog by mutableStateOf(false)
    var jumpToLineValue by mutableStateOf("")
    var jumpToLineError by mutableStateOf<String?>(null)

    // ── 撤销与重做（editor.undo / editor.redo 命令）────────────────────────
    var canUndo by mutableStateOf(false)
    var canRedo by mutableStateOf(false)

    /** 从编辑器实例同步撤销/重做栈状态。与上游 `CodeEditorState.updateUndoRedo()` 一致。 */
    fun updateUndoRedo() {
        canUndo = editor.get()?.canUndo() ?: false
        canRedo = editor.get()?.canRedo() ?: false
    }

    private val noticeState = mutableStateOf<Map<String, @Composable (String) -> Unit>>(emptyMap())
    val notices: Map<String, @Composable (String) -> Unit>
        get() = noticeState.value

    fun addNotice(id: String, notice: @Composable (String) -> Unit) {
        noticeState.value = noticeState.value + (id to notice)
    }

    fun removeNotice(id: String) {
        noticeState.value = noticeState.value - id
    }
}
