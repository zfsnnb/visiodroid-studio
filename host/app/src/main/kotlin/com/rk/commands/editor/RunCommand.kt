package com.rk.commands.editor

import android.view.KeyEvent
import com.rk.commands.EditorActionContext
import com.rk.commands.EditorCommand
import com.rk.commands.EditorNonActionContext
import com.rk.commands.KeyCombination
import com.rk.icons.Icon
import com.rk.resources.drawables
import com.rk.resources.getString
import com.rk.resources.strings

/**
 * 运行 / 预览当前文件（F5）。
 *
 * 上游同名命令位于 `features/runner` 模块，依赖该模块的 `RunnerManager` 在
 * HtmlRunner / MarkdownRunner / XedProjectRunner / ShellBasedRunner 之间挑选，
 * 并在多个候选时弹 `RunnerSheet` 让用户选。
 *
 * VDS 不移植 runner 模块：VDS 已有自己的预览体系（`EditorScreen.runProject()`，
 * 走 PreviewWorkspaceSnapshot 快照 + PHP / Node / 静态预览），两者职责重复。
 * 这里改为桥接：命令只负责触发 [com.rk.tabs.editor.EditorTab.run]，
 * 后者由 `VdsEditorTabRegistry.bindFileActions()` 注入 VDS 的预览入口，
 * 因此 F5、命令面板的「Run」与顶栏预览按钮走完全相同的链路，
 * VDS 现有预览行为不受影响。
 *
 * 与上游的其他差异：
 * - 上游长按可强制弹出 Runner 选择列表；VDS 只有一条预览链路，不需要选择，
 *   因此不重写 `onLongClick`。
 * - 上游 `isSupported()` 查 `RunnerManager.isRunnable()`；这里查预览入口是否已注入。
 */
class RunCommand : EditorCommand() {
    override val id: String = "editor.run"

    override fun getLabel(): String = strings.run.getString()

    override fun action(context: EditorActionContext) {
        context.editorTab.run()
    }

    override fun isSupported(context: EditorNonActionContext): Boolean = context.editorTab.canRun()

    override fun isEnabled(context: EditorNonActionContext): Boolean = context.editorTab.file != null

    override fun getIcon(): Icon = Icon.ResourceIcon(drawables.run)

    override val defaultKeybinds: KeyCombination = KeyCombination(keyCode = KeyEvent.KEYCODE_F5)
}
