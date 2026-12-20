package com.rk.commands

import com.rk.extension.api.XedExtensionPoint
import com.rk.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * 工具栏命令配置。
 *
 * 原封搬迁自 Xed-Editor `core/main/.../commands/ToolbarConfiguration.kt`。
 * [editorCommands] 按 [Settings.action_items] 的顺序解析出编辑器顶栏命令，
 * [globalCommands] 维护全局工具栏（新建文件、设置，以及终端插件注册进来的项）。
 *
 * 与上游的唯一差异：上游的 `_globalCommands` 在对象初始化时直接读
 * `CommandProvider.NewFileCommand`（`lateinit`），要求 `buildCommands()` 必须先执行。
 * 这里改为首次访问时惰性填充，避免初始化顺序不同导致的
 * `UninitializedPropertyAccessException`。
 */
object ToolbarConfiguration {
    /**
     * 默认编辑器顶栏命令。
     *
     * 上游默认值是
     * `editor.undo|editor.redo|editor.save|editor.run|global.new_file|editor.editable|editor.search|editor.refresh|global.terminal|global.settings`。
     * VDS 的顶栏已经有固定的「终端 / 撤销 / 重做 / 预览 / 保存」五个按钮
     * （见 `EditorScreen.kt` 的 `actions`），因此默认值去掉这些重复项，
     * 只保留 VDS 顶栏没有的能力，两边互补。用户仍可通过
     * [addEditorToolbarCommand] 把任意命令加回来。
     */
    const val DEFAULT_EDITOR_TOOLBAR_COMMANDS =
        "editor.editable|editor.search|editor.replace|editor.format_document|editor.refresh|editor.jump_to_line|editor.syntax_highlighting"

    val editorCommands: List<Command>
        get() = Settings.action_items.split("|").mapNotNull { CommandProvider.getForId(it) }

    @XedExtensionPoint
    fun addEditorToolbarCommand(commandId: String, index: Int? = null) {
        val items = Settings.action_items.split("|").toMutableList()

        if (commandId in items) {
            if (index == null) return

            items.remove(commandId)
            items.add(index.coerceIn(0, items.size), commandId)
            Settings.action_items = items.joinToString("|")
            return
        }

        if (index != null) {
            items.add(index.coerceIn(0, items.size), commandId)
        } else {
            items.add(commandId)
        }

        Settings.action_items = items.joinToString("|")
    }

    @XedExtensionPoint
    fun addEditorToolbarCommand(command: Command, index: Int? = null) {
        addEditorToolbarCommand(command.id, index)
    }

    @XedExtensionPoint
    fun removeEditorToolbarCommand(commandId: String) {
        val items = Settings.action_items.split("|").toMutableList()

        if (!items.remove(commandId)) {
            return
        }

        Settings.action_items = items.joinToString("|")
    }

    @XedExtensionPoint
    fun removeEditorToolbarCommand(command: Command) {
        removeEditorToolbarCommand(command.id)
    }

    private val _globalCommands = MutableStateFlow<List<Command>>(emptyList())

    private var defaultsSeeded = false

    /** 惰性填充上游的默认全局工具栏项（新建文件、设置）。 */
    private fun seedDefaults() {
        if (defaultsSeeded) return
        val defaults = listOfNotNull(
            CommandProvider.getForId("global.new_file"),
            CommandProvider.getForId("global.settings"),
        )
        if (defaults.isEmpty()) return
        defaultsSeeded = true
        _globalCommands.update { current -> defaults.filterNot { it in current } + current }
    }

    val globalCommands: StateFlow<List<Command>>
        get() {
            seedDefaults()
            return _globalCommands.asStateFlow()
        }

    @XedExtensionPoint
    fun addGlobalToolbarCommand(command: Command, index: Int? = null) {
        seedDefaults()
        _globalCommands.update { current ->
            val existingIndex = current.indexOf(command)

            val list = if (existingIndex != -1) {
                current.toMutableList().apply {
                    removeAt(existingIndex)
                }
            } else {
                current.toMutableList()
            }

            val insertIndex = when {
                index != null -> index.coerceIn(0, list.size)
                existingIndex != -1 -> existingIndex.coerceIn(0, list.size)
                else -> list.size
            }

            list.add(insertIndex, command)
            list
        }
    }

    @XedExtensionPoint
    fun addGlobalToolbarCommand(commandId: String, index: Int? = null) {
        val command = CommandProvider.getForId(commandId) ?: return
        addGlobalToolbarCommand(command, index)
    }

    @XedExtensionPoint
    fun removeGlobalToolbarCommand(command: Command) {
        _globalCommands.update { it - command }
    }

    @XedExtensionPoint
    fun removeGlobalToolbarCommand(commandId: String) {
        val command = CommandProvider.getForId(commandId) ?: return
        removeGlobalToolbarCommand(command)
    }
}
