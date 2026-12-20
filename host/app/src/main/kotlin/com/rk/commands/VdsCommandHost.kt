package com.rk.commands

import android.app.Activity
import android.content.ContextWrapper
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rk.activities.main.MainViewModel
import com.rk.VdsTerminalAdapter
import com.rk.settings.Settings
import io.github.rosemoe.sora.event.KeyBindingEvent
import io.github.rosemoe.sora.widget.CodeEditor

/**
 * 命令系统与 VDS 界面之间的宿主层。
 *
 * 上游把命令面板挂在 `MainActivity` 的 Compose 树上，并在 `MainActivity.dispatchKeyEvent`
 * 与编辑器的 `KeyBindingEvent` 订阅里分发快捷键。VDS 的编辑器是
 * `EditorScreen` 这个 Composable，因此这里提供三个等价入口：
 *
 * - [CommandPaletteHost]：观察 [MainViewModel] 的面板状态并渲染上游的 [CommandPalette]
 * - [dispatchCommandKeyEvent]：全局快捷键，由 `MainActivity.dispatchKeyEvent` 调用
 *   （对应上游 `KeybindingsManager.handleGlobalEvent`）
 * - [CodeEditor.subscribeCommandKeyBindings]：编辑器内快捷键
 *   （对应上游 `KeybindingsManager.handleEditorEvent`）
 */
@Composable
fun CommandPaletteHost() {
    val viewModel = remember { MainViewModel.instance }
    val show by viewModel.showCommandPalette.collectAsStateWithLifecycle()
    val childCommands by viewModel.commandPaletteChildCommands.collectAsStateWithLifecycle()
    val placeholder by viewModel.commandPalettePlaceholder.collectAsStateWithLifecycle()
    val commands by CommandProvider.commandList.collectAsStateWithLifecycle()

    if (!show) return

    val lastUsedCommand = remember(commands, Settings.last_used_command) {
        Settings.last_used_command.takeIf { it.isNotEmpty() }?.let(CommandProvider::getForId)
    }

    CommandPalette(
        // 上游用拖拽手势驱动 progress 做入场动画；VDS 直接显示，取终态。
        progress = 1f,
        commands = commands,
        lastUsedCommand = lastUsedCommand,
        initialChildCommands = childCommands,
        initialPlaceholder = placeholder,
        onDismissRequest = { viewModel.closeCommandPalette() },
    )
}

/**
 * 分发全局快捷键。由 `MainActivity.dispatchKeyEvent` 调用，与上游同一位置。
 *
 * 编辑器内的按键由 [CodeEditor.subscribeCommandKeyBindings] 处理，两者互不重叠
 * （[KeybindingsManager.handleGlobalEvent] 会跳过 [EditorCommand]）。
 *
 * @return `true` 表示按键已被命令消费，调用方应停止继续分发
 */
fun Activity.dispatchCommandKeyEvent(event: KeyEvent): Boolean =
    runCatching { KeybindingsManager.handleActivityEvent(event, this) }.getOrDefault(false)

/**
 * 订阅编辑器内快捷键。
 *
 * 与上游 `CodeEditorCompose` 里的 `subscribeEvent<KeyBindingEvent>` 等价：
 * 命中已注册的 [EditorCommand] 时执行并拦截事件。
 */
fun CodeEditor.subscribeCommandKeyBindings() {
    val activity = context.findActivity() ?: VdsTerminalAdapter.currentActivity() ?: return
    subscribeEvent(KeyBindingEvent::class.java) { event, _ ->
        val handled = runCatching { KeybindingsManager.handleEditorEvent(event, activity) }
            .getOrDefault(false)
        if (handled) event.intercept()
    }
}

private fun android.content.Context.findActivity(): Activity? {
    var current: android.content.Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
