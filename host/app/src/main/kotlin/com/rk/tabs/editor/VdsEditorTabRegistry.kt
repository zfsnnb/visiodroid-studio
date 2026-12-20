package com.rk.tabs.editor

import com.rk.activities.main.MainViewModel
import com.rk.commands.CurrentEditorTabHolder
import com.rk.drawer.DrawerViewModel
import com.rk.editor.Editor
import com.rk.file.FileWrapper
import com.rk.lsp.createLspTextActions
import com.zfsn.visiodroidstudio.ui.editor.EditorLanguageManager
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.component.TextActionItem
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * VDS 编辑器实例池与 LSP [EditorTab] 模型之间的桥接。
 *
 * `EditorScreen.kt` 用 `mutableStateMapOf<String, CodeEditor>` 维护 editor-per-tab 实例池，
 * 而搬迁过来的 LSP 代码建立在 [EditorTab] 对象模型上。本注册表按文件绝对路径维护
 * 一一对应的 [EditorTab]，负责：
 *
 * - 打开文件时创建 tab 并连接语言服务器
 * - 切换 tab 时上报当前 tab（LSP 命令的 `isSupported` / `isEnabled` 依赖它）
 * - 关闭 tab 时断开连接并释放
 * - 保存文件时通知服务器（`textDocument/didSave`）
 *
 * 只有 [Editor]（`CodeEditor` 的子类）实例才能连接 LSP —— LSP 层需要
 * `registerTextAction` / `getSelectedText` 等 Xed 侧扩展方法。
 */
object VdsEditorTabRegistry {
    private val tabs = ConcurrentHashMap<String, EditorTab>()

    /**
     * 文件动作桥接。
     *
     * 搬迁过来的命令 `editor.save` / `editor.save_as` / `editor.refresh` 调用
     * [EditorTab.save] / [EditorTab.saveAs] / [EditorTab.refresh]，而实际落盘、
     * 导出与重新加载在 `EditorScreen` 的 `saveFile()` / `saveAsLauncher` /
     * `reloadFileFromDisk()` 里。`EditorScreen` 挂载时调用 [bindFileActions] 注入实现，
     * 卸载时调用 [unbindFileActions]，[attach] 会把已注册的实现写到每个新建的 tab 上。
     */
    class FileActions(
        val save: suspend (File) -> Unit,
        val saveAs: (File) -> Unit,
        val refresh: (File) -> Unit,
        /**
         * 运行 / 预览。桥接到 VDS 自有预览入口（`EditorScreen.runProject()`），
         * 供 `editor.run` 命令使用；上游走 `features/runner` 模块，VDS 不移植该模块。
         */
        val run: ((File) -> Unit)? = null,
    )

    @Volatile
    private var fileActions: FileActions? = null

    fun bindFileActions(actions: FileActions) {
        fileActions = actions
        tabs.values.forEach(::applyFileActions)
    }

    fun unbindFileActions() {
        fileActions = null
        tabs.values.forEach { tab ->
            tab.saveHandler = null
            tab.saveAsHandler = null
            tab.refreshHandler = null
            tab.runHandler = null
        }
    }

    private fun applyFileActions(tab: EditorTab) {
        val actions = fileActions ?: return
        tab.saveHandler = { target -> target.file?.getAbsolutePath()?.let { actions.save(File(it)) } }
        tab.saveAsHandler = { target -> target.file?.getAbsolutePath()?.let { actions.saveAs(File(it)) } }
        tab.refreshHandler = { target -> target.file?.getAbsolutePath()?.let { actions.refresh(File(it)) } }
        tab.runHandler =
            actions.run?.let { runAction ->
                { target: EditorTab -> target.file?.getAbsolutePath()?.let { runAction(File(it)) } }
            }
    }

    /**
     * 为指定文件创建（或复用）[EditorTab] 并连接语言服务器。
     *
     * @param file 打开的文件
     * @param projectRoot 项目根目录，作为 `LspProject` 的工作区路径
     * @param editor 该文件对应的编辑器实例
     */
    fun attach(file: File, projectRoot: File?, editor: CodeEditor) {
        val typedEditor = editor as? Editor ?: return
        val path = file.absolutePath

        // 命令系统：让 global.search_file_folder / global.search_code 的可用性判定生效
        projectRoot?.let { root -> runCatching { DrawerViewModel.instance.setFileTreeRoot(FileWrapper(root)) } }

        val tab =
            tabs.getOrPut(path) {
                EditorTab(
                    file = FileWrapper(file),
                    projectRoot = projectRoot?.let(::FileWrapper),
                    viewModel = MainViewModel.instance,
                    fallbackExtension = file.extension.ifEmpty { "txt" },
                ).also { MainViewModel.instance.registerTab(it) }
            }

        tab.file = FileWrapper(file)
        tab.projectRoot = projectRoot?.let(::FileWrapper)
        tab.attachEditor(typedEditor)
        tab.editorState.textmateScope = EditorLanguageManager.scopeForFile(file)
        tab.editorState.editable = typedEditor.isEditable
        tab.editorState.updateUndoRedo()
        applyFileActions(tab)

        // 编辑器内容已由 EditorScreen 在 factory 中 setText，可直接放行等待渲染的 gate
        if (!tab.editorState.contentRendered.isCompleted) {
            tab.editorState.contentRendered.complete(Unit)
        }

        // 注册 LSP 文本动作（跳转定义 / 查找引用 / 重命名符号）
        registerLspTextActions(tab, typedEditor)

        // 注册格式化器与编辑器事件（诊断、格式化完成、布局忙、颜色 inlay、智能编辑）
        // 对应上游 CodeEditorCompose 的 registerXedFormatter() / registerXedEvents()
        registerEditorEvents(path, tab, typedEditor)

        tab.applyHighlightingAndConnectLSP()
    }

    private val eventsSubscribed = ConcurrentHashMap.newKeySet<String>()

    private fun registerEditorEvents(path: String, tab: EditorTab, editor: Editor) {
        if (!eventsSubscribed.add(path)) return
        runCatching { editor.registerXedFormatter(tab) }
        runCatching { editor.registerXedEvents(editorTab = tab, file = tab.file) }
    }

    private val registeredActions = ConcurrentHashMap<String, List<TextActionItem>>()

    /**
     * 注册 LSP 文本选择动作。
     *
     * 与 Xed-Editor `Editor.registerXedActions()`（`CodeEditorCompose.kt:153`）一致，
     * 三个动作的 `shouldShow` 会实时查询 `lspConnector` 的服务器能力，
     * 未连接或服务器不支持时自动隐藏。
     */
    private fun registerLspTextActions(tab: EditorTab, editor: Editor) {
        val path = tab.file?.getAbsolutePath() ?: return
        if (registeredActions.containsKey(path)) return

        val actions =
            createLspTextActions(
                scope = tab.scope,
                context = editor.context,
                viewModel = MainViewModel.instance,
                editorTab = tab,
            )
        actions.forEach { runCatching { editor.registerTextAction(it) } }
        registeredActions[path] = actions
    }

    /** 切换标签页时上报当前 tab，供 LSP 命令判定可用性。 */
    fun setCurrent(file: File?) {
        CurrentEditorTabHolder.currentTab = file?.let { tabs[it.absolutePath] }
    }

    /** 关闭标签页：断开语言服务器并释放资源。 */
    fun detach(file: File) {
        registeredActions.remove(file.absolutePath)
        eventsSubscribed.remove(file.absolutePath)
        DiagnosticsRegistry.undiagnose(file.absolutePath)
        val tab = tabs.remove(file.absolutePath) ?: return
        MainViewModel.instance.unregisterTab(tab)
        CurrentEditorTabHolder.currentTab?.let { if (it === tab) CurrentEditorTabHolder.currentTab = null }
        tab.dispose()
    }

    /** 保存文件后通知语言服务器。 */
    fun notifySaved(file: File) {
        tabs[file.absolutePath]?.notifyLspSave()
    }

    /**
     * 同步脏标记与撤销/重做栈状态。
     *
     * 上游由 `EditorTab` 自己在内容变化时维护；VDS 的脏标记由
     * `EditorScreen.syncDirtyState()` 计算，这里接收其结果，
     * 供 `editor.save` / `editor.undo` / `editor.redo` / `editor.refresh` 判定可用性。
     */
    fun syncEditorState(file: File, isDirty: Boolean) {
        val tab = tabs[file.absolutePath] ?: return
        tab.editorState.isDirty = isDirty
        tab.editorState.updateUndoRedo()
    }

    /** 编辑器实例被回收（例如切换文件视图类型）时解绑，但保留 tab 以便重连。 */
    fun tabFor(file: File): EditorTab? = tabs[file.absolutePath]

    /** 退出编辑器界面时清理全部 tab。 */
    fun clear() {
        tabs.values.forEach { tab ->
            MainViewModel.instance.unregisterTab(tab)
            tab.dispose()
        }
        tabs.clear()
        registeredActions.clear()
        eventsSubscribed.clear()
        DiagnosticsRegistry.clear()
        runCatching { DrawerViewModel.instance.clear() }
        CurrentEditorTabHolder.currentTab = null
    }
}
