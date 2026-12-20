package com.rk.tabs.editor

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import com.rk.color.ColorFormat
import com.rk.color.parseUnknownColor
import com.rk.editor.Editor
import com.rk.editor.Formatters
import com.rk.editor.intelligent.IntelligentFeature
import com.rk.editor.intelligent.IntelligentFeatureRegistry
import com.rk.file.FileObject
import com.rk.resources.strings
import com.rk.utils.toast
import io.github.rosemoe.sora.event.ContentChangeEvent
import io.github.rosemoe.sora.event.EditorFormatEvent
import io.github.rosemoe.sora.event.EditorKeyEvent
import io.github.rosemoe.sora.event.InlayHintClickEvent
import io.github.rosemoe.sora.event.LayoutStateChangeEvent
import io.github.rosemoe.sora.event.PublishDiagnosticsEvent
import io.github.rosemoe.sora.lang.format.FormatterProvider
import io.github.rosemoe.sora.lang.styling.inlayHint.ColorInlayHint
import io.github.rosemoe.sora.text.CharPosition
import io.github.rosemoe.sora.text.TextRange
import io.github.rosemoe.sora.widget.subscribeAlways

/**
 * 编辑器事件订阅与格式化器注册。
 *
 * 对应 Xed-Editor `core/main/.../tabs/editor/CodeEditorCompose.kt` 的
 * `registerXedFormatter()` 与 `registerXedEvents()`。上游在 `CodeEditor` 这个
 * Composable 的 `factory` 里调用它们；VDS 的编辑器实例由 `EditorScreen` 创建，
 * 因此改由 [VdsEditorTabRegistry.attach] 统一调用。
 *
 * 与上游的差异：
 *
 * - 上游 `registerXedEvents` 里的 `KeyBindingEvent` 分支做三件事：转发给智能特性、
 *   拦截 sora 对 Ctrl+字母的默认处理、把事件交给 `KeybindingsManager`。VDS 的第三件
 *   由 [com.rk.commands.subscribeCommandKeyBindings] 单独订阅完成，因此这里只做
 *   前两件，避免同一按键触发两次命令。
 * - 上游诊断事件会调 `fileTreeViewModel.diagnoseNode()` 在文件树上打错误标记；
 *   VDS 的文件树（`EditorFileTree.kt`）没有这套标记能力，改为把最高严重级别
 *   记录到 [DiagnosticsRegistry]，供后续接入文件树或状态栏时读取。
 */
fun Editor.registerXedFormatter(editorTab: EditorTab) {
    editorTab.file?.let { file ->
        val formatter = Formatters.getPreferredSourceForNonLspFile(file)
        formatterProvider = FormatterProvider {
            runCatching { formatter?.provider?.getFormatter(it, file) }.getOrNull()
        }
    }
}

/**
 * 各文件的最高诊断严重级别。
 *
 * 对应上游 `FileTreeViewModel._diagnosedNodes`：上游用 `MutableStateFlow<Map<FileObject, Int>>`
 * 存储，由 `getUnderlineColor()` 读取后在文件树节点上画错误波浪线。
 * VDS 的文件树不是 ViewModel 驱动的，这里用 Compose 可观察的
 * [SnapshotStateMap] 承担同一职责，键为文件绝对路径，
 * 值为 `DiagnosticRegion.severity`（1=Typo，2=Warning，3=Error）。
 *
 * 消费方：`EditorFileTree.FileTreeItem` 通过 [severityOf] 取值，
 * 用 `Modifier.drawErrorUnderline()` 在文件名下画波浪线。
 */
object DiagnosticsRegistry {
    private val severities = mutableStateMapOf<String, Int>()

    /** 对应上游 `diagnoseNode()`。 */
    fun diagnose(path: String, severity: Int) {
        severities[path] = severity
    }

    /** 对应上游 `undiagnoseNode()`。 */
    fun undiagnose(path: String) {
        severities.remove(path)
    }

    /** 对应上游 `getNodeSeverity()`，无诊断时返回 null（上游返回 -1）。 */
    fun severityOf(path: String): Int? = severities[path]

    fun clear() {
        severities.clear()
    }
}

/**
 * 订阅编辑器事件。
 *
 * @param editorTab 该编辑器绑定的标签页
 * @param file 当前文件，用于诊断归属；为 null 时跳过诊断订阅
 * @param intelligentFeatures 智能编辑特性，默认取全部已注册项
 * @param onTextChange 内容变更回调（更新锁未被持有时才触发）
 */
fun Editor.registerXedEvents(
    editorTab: EditorTab,
    file: FileObject?,
    intelligentFeatures: List<IntelligentFeature> = IntelligentFeatureRegistry.allFeatures,
    onTextChange: () -> Unit = {},
) {
    subscribeAlways(InlayHintClickEvent::class.java) { event ->
        val hint = event.inlayHint as? ColorInlayHint ?: return@subscribeAlways
        val range =
            hint.colorRange
                ?: run {
                    toast(strings.invalid_color)
                    return@subscribeAlways
                }

        val editor = event.editor
        val text = editor.text

        val start = CharPosition(range.start.line, range.start.column)
        val end = CharPosition(range.end.line, range.end.column)

        val indexedRange = TextRange(start, end)

        val colorText = text.subContent(start.line, start.column, end.line, end.column).toString()

        val colorValue = hint.color.resolve(colorScheme).let(::Color)
        val parsed = colorText.parseUnknownColor() ?: (colorValue to ColorFormat.HEX)

        editorTab.editorState.apply {
            showColorPicker = parsed
            colorPickerRange = indexedRange
        }
    }

    if (file != null) {
        val path = file.getAbsolutePath()
        subscribeAlways(PublishDiagnosticsEvent::class.java) { event ->
            val diagnostics = event.newDiagnosticsEvent
            val highestSeverity = diagnostics.maxOfOrNull { it.severity.toInt() }

            if (highestSeverity != null) {
                DiagnosticsRegistry.diagnose(path, highestSeverity)
            } else {
                DiagnosticsRegistry.undiagnose(path)
            }
        }
    }

    subscribeAlways(ContentChangeEvent::class.java) {
        intelligentFeatures.forEach { feature ->
            when (it.action) {
                ContentChangeEvent.ACTION_INSERT -> feature.handleInsert(this)
                ContentChangeEvent.ACTION_DELETE -> feature.handleDelete(this)
            }
        }

        if (it.changedText.length == 1) {
            val character = it.changedText.first()
            intelligentFeatures.forEach { feature ->
                if (feature.triggerCharacters.contains(character)) {
                    when (it.action) {
                        ContentChangeEvent.ACTION_INSERT -> feature.handleInsertChar(character, this)
                        ContentChangeEvent.ACTION_DELETE -> feature.handleDeleteChar(character, this)
                    }
                }
            }
        }

        if (!editorTab.editorState.updateLock.isLocked) {
            editorTab.editorState.updateUndoRedo()
            onTextChange.invoke()
        }
    }

    subscribeAlways(LayoutStateChangeEvent::class.java) { event ->
        if (event.isLayoutBusy) {
            editorTab.registerTask(EditorTab.LAYOUT_BUSY_TASK_ID)
        } else {
            editorTab.unregisterTask(EditorTab.LAYOUT_BUSY_TASK_ID)
        }
    }

    subscribeAlways(EditorFormatEvent::class.java) {
        editorTab.editorState.formatDeferred?.complete(it.isSuccess)
        editorTab.editorState.formatDeferred = null
        editorTab.unregisterTask(EditorTab.FORMAT_DOCUMENT_TASK_ID)
    }

    subscribeAlways(EditorKeyEvent::class.java) { event ->
        intelligentFeatures.forEach { it.handleKeyEvent(event, this) }
    }

}
