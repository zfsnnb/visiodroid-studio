package com.rk.activities.main

import com.rk.commands.Command
import com.rk.file.FileObject
import com.rk.tabs.base.Tab
import com.rk.tabs.editor.EditorTab
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

fun List<Tab>.filterEditorTabs() = filterIsInstance<EditorTab>()

fun List<EditorTab>.filesByTab(): Map<EditorTab, FileObject> = mapNotNull { tab ->
    tab.file?.let { file -> tab to file }
}
    .toMap()

/** 原封搬迁自 Xed-Editor `core/main/.../activities/main/MainViewModel.kt`。 */
fun List<EditorTab>.filterWithFiles(predicate: (EditorTab, FileObject) -> Boolean): List<EditorTab> {
    return filesByTab()
        .filter { (tab, file) ->
            predicate(tab, file)
        }
        .map { it.key }
}

/**
 * LSP 层访问打开的标签页与文件跳转能力的门面。
 *
 * Xed-Editor 里这是一个 `androidx.lifecycle.ViewModel`，持有 `TabManager` 与 `EditorManager`。
 * VDS 的编辑器状态在 `EditorScreen.kt` 的 Composable 作用域内（`editorInstances`、`openedTabs`），
 * 因此这里退化为一个进程内单例，由 `EditorScreen` 在挂载/卸载时注册与注销桥接回调。
 *
 * 保留上游成员语义：
 * - [tabs] / [editorTabs]：当前打开的标签页
 * - [editorManager]：文件跳转（跳转定义、查找引用）
 */
class MainViewModel {
    private val registry = mutableListOf<EditorTab>()

    val editorManager = com.rk.activities.main.session.EditorManager(this)

    /**
     * 协程作用域。
     *
     * 上游 `MainViewModel` 继承 `androidx.lifecycle.ViewModel`，用它自带的
     * `viewModelScope`；VDS 的 MainViewModel 是进程内单例，这里提供同名属性，
     * 使搬迁过来的代码（如 `SearchUtils.createCodeItem` 的跳转回调）零改动可用。
     */
    val viewModelScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 由 EditorScreen 提供：把 FileObject 打开到编辑器并切到该 tab。 */
    var openFileHandler: (suspend (FileObject, FileObject?) -> Unit)? = null

    val tabs: List<Tab>
        get() = registry.toList()

    val editorTabs: List<EditorTab>
        get() = registry.toList()

    fun registerTab(tab: EditorTab) {
        if (registry.none { it === tab }) {
            registry += tab
        }
    }

    fun unregisterTab(tab: EditorTab) {
        registry.removeAll { it === tab }
    }

    fun clearTabs() {
        registry.forEach { it.dispose() }
        registry.clear()
    }

    fun findTabByPath(path: String): EditorTab? = registry.find { it.file?.getAbsolutePath() == path }

    // ── 命令面板 ───────────────────────────────────────────────────────────
    /**
     * 命令面板显隐与子命令列表。
     *
     * 上游用 `MutableStateFlow` 暴露给 `CommandPalette.kt` 这个 Composable；
     * VDS 未移植上游的命令面板 UI（它依赖 Drawer/Tab 模型与 XedDialog），
     * 因此这里保留同名 API 与状态，由 `EditorScreen` 观察后用 VDS 自己的
     * 下拉菜单渲染，命令实现（`global.command_palette`、`editor.syntax_highlighting`）
     * 无需改动即可运行。
     */
    private val _showCommandPalette = MutableStateFlow(false)
    val showCommandPalette: StateFlow<Boolean> = _showCommandPalette.asStateFlow()

    private val _commandPaletteChildCommands = MutableStateFlow<List<Command>?>(null)
    val commandPaletteChildCommands: StateFlow<List<Command>?> = _commandPaletteChildCommands.asStateFlow()

    private val _commandPalettePlaceholder = MutableStateFlow<String?>(null)
    val commandPalettePlaceholder: StateFlow<String?> = _commandPalettePlaceholder.asStateFlow()

    fun showCommandPalette() {
        _showCommandPalette.value = true
        _commandPaletteChildCommands.value = null
        _commandPalettePlaceholder.value = null
    }

    fun showCommandPaletteWithChildren(placeholder: String? = null, childCommands: List<Command>) {
        _showCommandPalette.value = true
        _commandPaletteChildCommands.value = childCommands
        _commandPalettePlaceholder.value = placeholder
    }

    fun closeCommandPalette() {
        _showCommandPalette.value = false
        _commandPaletteChildCommands.value = null
        _commandPalettePlaceholder.value = null
    }

    /** 当前活跃标签页。上游由 `TabManager` 维护，VDS 由 [com.rk.commands.CurrentEditorTabHolder] 上报。 */
    val currentTab: Tab?
        get() = com.rk.commands.CurrentEditorTabHolder.currentTab

    companion object {
        /**
         * 全局实例。
         *
         * LSP 代码通过 `MainActivity.instance!!.viewModel` 访问，为保持源码零改动，
         * 这里提供同构的单例入口。
         */
        val instance: MainViewModel by lazy { MainViewModel() }
    }
}
