package com.rk.tabs.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.setValue
import com.rk.DefaultScope
import com.rk.activities.main.MainViewModel
import com.rk.editor.Editor
import com.rk.extension.api.XedExtensionPoint
import com.rk.file.FileObject
import com.rk.lsp.LspConnector
import com.rk.lsp.formatDocumentSuspend
import com.rk.settings.Settings
import com.rk.tabs.base.Tab
import java.lang.ref.WeakReference
import java.nio.charset.Charset
import java.nio.file.Paths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.ec4j.core.Cache.Caches
import org.ec4j.core.EditorConfigLoader
import org.ec4j.core.Resource
import org.ec4j.core.ResourcePath
import org.ec4j.core.ResourcePropertiesService

/**
 * 编辑器标签页。
 *
 * Xed-Editor 的编辑器界面建立在 Tab 对象模型上；VDS 的 `EditorScreen.kt` 用
 * `mutableStateMapOf<String, CodeEditor>` 维护 editor-per-tab 实例池。为了让搬迁过来的
 * LSP 代码零改动运行，这里把 VDS 的每个打开文件桥接为一个 EditorTab 实例，
 * 由 [VdsEditorTabRegistry] 统一管理生命周期。
 *
 * 保留 LSP 层依赖的全部成员，语义与上游一致：
 *
 * | 成员 | 用途 |
 * | --- | --- |
 * | [file] | 当前文件，`isSupported` / URI 计算 |
 * | [projectRoot] | LspProject 的根目录，缺失则不连接 |
 * | [editorState] | 编辑器实例与对话框状态 |
 * | [lspConnector] | 本 tab 的 LSP 连接器 |
 * | [scope] | LSP 异步动作的协程作用域 |
 * | [registerTask] / [unregisterTask] | 顶部进度指示（连接中 / 格式化中） |
 * | [fileExt] | 服务器扩展名匹配 |
 */
open class EditorTab(
    override var file: FileObject?,
    var projectRoot: FileObject?,
    val viewModel: MainViewModel,
    val fallbackExtension: String = "txt",
) : Tab() {

    private val activeTasks = mutableStateSetOf<String>()

    var lspConnector: LspConnector? = null

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val editorState by mutableStateOf(CodeEditorState())

    /** 当前文件扩展名（小写）。上游同名属性由 `file?.getExtension()` 派生。 */
    val fileExt: String
        get() = file?.getExtension()?.lowercase() ?: fallbackExtension

    // ── 命令系统桥接 ───────────────────────────────────────────────────────
    /**
     * 文件是否不可写。
     *
     * 上游由 `EditorTab` 自己持有；VDS 的文件读写在 `EditorScreen` 内完成，
     * 这里直接按文件系统权限判定，语义与上游"只读文件禁用保存"一致。
     */
    val isReadOnly: Boolean
        get() = file?.let { runCatching { !it.canWrite() }.getOrDefault(false) } ?: false

    /**
     * 保存、另存为、重新加载的实际实现。
     *
     * 上游 `EditorTab` 直接持有 charset、saveMutex、searchViewModel 并自行落盘；
     * VDS 的落盘逻辑在 `EditorScreen.saveFile()` / `reloadFileFromDisk()` 里，
     * 由 [VdsEditorTabRegistry.bindFileActions] 在编辑器挂载时注入，
     * 使搬迁过来的命令（`editor.save` / `editor.save_as` / `editor.refresh`）零改动可用。
     */
    var saveHandler: (suspend (EditorTab) -> Unit)? = null
    var saveAsHandler: ((EditorTab) -> Unit)? = null
    var refreshHandler: ((EditorTab) -> Unit)? = null

    /**
     * 运行 / 预览当前文件的实际实现。
     *
     * 上游由 `features/runner` 模块的 `RunnerManager` 挑选 Runner 后执行
     * （HtmlRunner / MarkdownRunner / ShellBasedRunner 等）。VDS 有自己的预览体系
     * （`EditorScreen.runProject()`，走 PreviewWorkspaceSnapshot + PHP/Node/静态预览），
     * 因此 runner 模块整体不移植，改由 [VdsEditorTabRegistry.bindFileActions] 注入
     * VDS 的预览入口，让 `editor.run` 命令与顶栏预览按钮走同一条链路。
     */
    var runHandler: ((EditorTab) -> Unit)? = null

    /**
     * 对应上游 `EditorTab.save()`。
     *
     * 与上游一致：`format_on_save` 开启且编辑器空闲时，先触发格式化并等待
     * `EditorFormatEvent`（由 [registerXedEvents] 完成 [CodeEditorState.formatDeferred]）
     * 再落盘。
     */
    suspend fun save() {
        if (isReadOnly) return

        val editor = editorState.editor.get()
        if (Settings.format_on_save && editor != null && !editor.isFormatting()) {
            // Use the same formatter path as the menu action. Web files are
            // formatted locally even when no LSP is connected; other languages
            // still fall back to the connected LSP or sora formatter.
            runCatching {
                withTimeout(FORMAT_ON_SAVE_TIMEOUT_MS) {
                    formatDocumentSuspend(this@EditorTab)
                }
            }
        }

        saveHandler?.invoke(this)
    }

    /** 对应上游 `EditorTab.saveAs()`。 */
    fun saveAs() {
        saveAsHandler?.invoke(this)
    }

    /** 对应上游 `EditorTab.refresh()`：丢弃改动，从磁盘重新加载。 */
    fun refresh() {
        refreshHandler?.invoke(this)
    }

    /**
     * 运行 / 预览当前文件，供 `editor.run` 命令调用。
     *
     * 委托给 [runHandler]，实际实现是 VDS 自己的预览入口。
     */
    fun run() {
        runHandler?.invoke(this)
    }

    /** [runHandler] 是否已注入，供 `editor.run` 判定命令可用性。 */
    fun canRun(): Boolean = runHandler != null

    /** 对应上游 `EditorTab.showNotice()`，转发到 [editorState]。 */
    fun showNotice(id: String, notice: @Composable (String) -> Unit) {
        editorState.addNotice(id, notice)
    }

    /** 对应上游 `EditorTab.removeNotice()`，转发到 [editorState]。 */
    fun removeNotice(id: String) {
        editorState.removeNotice(id)
    }

    /**
     * 加载并应用项目内的 `.editorconfig`。
     *
     * 逻辑与上游 `EditorTab.loadEditorConfig()` 一致：从文件所在目录向上查找
     * `.editorconfig`，解析出的属性交给 [Editor.applySettings]，其中
     * `insert_final_newline` / `trim_trailing_whitespace` 最终决定 LSP
     * formatting 请求的 `FormattingOptions`。
     *
     * 与上游的差异：上游把解析结果存进 `editorState.editorConfigLoaded`
     * （`CompletableDeferred`）供 `.editorconfig` 变更通知条使用；VDS 未移植该通知条，
     * 因此直接应用，不保留 deferred。
     */
    suspend fun loadEditorConfig() {
        val target = file ?: return
        if (!Settings.enable_editorconfig) return
        val editor = editorState.editor.get() ?: return

        runCatching {
            val charset = Charset.forName(Settings.encoding)
            val props = withContext(Dispatchers.IO) {
                val propService =
                    ResourcePropertiesService.builder()
                        .apply {
                            cache(Caches.permanent())
                            loader(EditorConfigLoader.default_())
                            target.getParentFile()?.getAbsolutePath()?.let {
                                rootDirectory(ResourcePath.ResourcePaths.ofPath(Paths.get(it), charset))
                            }
                        }
                        .build()
                propService.queryProperties(
                    Resource.Resources.ofPath(Paths.get(target.getAbsolutePath()), charset)
                )
            }
            withContext(Dispatchers.Main) { editor.applySettings(props) }
        }
            .onFailure { it.printStackTrace() }
    }

    @XedExtensionPoint
    fun registerTask(id: String) {
        activeTasks.add(id)
    }

    @XedExtensionPoint
    fun unregisterTask(id: String) {
        activeTasks.remove(id)
    }

    fun isTaskInProcess() = activeTasks.isNotEmpty()

    fun isTaskInProcess(id: String) = activeTasks.contains(id)

    /** 绑定 VDS 侧创建的编辑器实例。 */
    fun attachEditor(editor: Editor) {
        editorState.editor = WeakReference(editor)
    }

    /** 关闭标签页时释放 LSP 连接与协程作用域。 */
    fun dispose() {
        val connector = lspConnector
        lspConnector = null
        if (connector != null) {
            // disconnect() 是挂起函数，交由独立作用域执行，避免被本 tab 的 scope.cancel() 打断
            DefaultScope.launch { runCatching { connector.disconnect() } }
        }
        runCatching { scope.cancel() }
    }

    companion object {
        const val FORMAT_DOCUMENT_TASK_ID = "format_document"
        const val LAYOUT_BUSY_TASK_ID = "layout_busy"
        const val LSP_CONNECTING_TASK_ID = "connecting_lsp"

        /** `format_on_save` 等待格式化回调的上限，超时后照常保存，避免卡住保存链路。 */
        private const val FORMAT_ON_SAVE_TIMEOUT_MS = 5_000L
    }
}
