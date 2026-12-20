package com.rk.tabs.editor

import android.app.Activity
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import com.rk.DefaultScope
import com.rk.activities.main.ui.snackbarHostStateRef
import com.rk.editor.Editor
import com.rk.editor.FormatterSource
import com.rk.editor.Formatters
import com.rk.feature.FeatureRegistry
import com.rk.file.FileObject
import com.rk.file.FileWrapper
import com.rk.lsp.LspConnectionConfig
import com.rk.lsp.LspConnector
import com.rk.lsp.LspRegistry
import com.rk.lsp.LspServer
import com.rk.resources.getFilledString
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.settings.Preference
import com.rk.utils.logInfo
import com.rk.utils.logWarn
import com.zfsn.visiodroidstudio.ui.editor.EditorLanguageManager
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 应用语法高亮并连接语言服务器。
 *
 * 原封搬迁自 Xed-Editor `core/main/.../tabs/editor/CodeEditorCompose.kt` 的
 * `applyHighlightingAndConnectLSP()` / `connectLsp()` 及其四个私有辅助函数，
 * 逻辑逐条保留：
 *
 * 1. 收集候选服务器：扩展服务器 + 内置服务器（[getExtensionServers]）+ 外部服务器
 * 2. 终端功能关闭时过滤掉 proot 进程型服务器
 * 3. content URI 文件仅在 `lsp_<id>_run_external` 开启时连接
 * 4. 为 LSP 单独创建一份不生成标识符补全的 TextMate 语言（`wrapperLanguage`）
 * 5. 无 projectRoot 则跳过
 * 6. 建立 [LspConnector] 并连接
 * 7. 若首选格式化器是 LSP 且服务器支持 formatting，清空编辑器自带 formatter
 *
 * 安装/更新提示（[promptLspInstall] / [promptLspUpdate]）与拒绝三次后不再提示的
 * 计数逻辑同样一致。
 */
fun EditorTab.applyHighlightingAndConnectLSP() {
    val editor = editorState.editor.get() ?: return

    scope.launch(Dispatchers.IO) {
        editorState.textmateScope?.let { runCatching { editor.configureLanguage(it) } }

        // 与上游同序：先应用 .editorconfig，再连接 LSP。
        // insert_final_newline / trim_trailing_whitespace 需在 applyFormattingOptions()
        // 读取前就位；tabSize / useTab 需在 configureLanguage() 建好 TextMate 语言后再覆盖。
        loadEditorConfig()

        file?.let {
            editor.connectLsp(this@applyHighlightingAndConnectLSP, it, this)
        }
    }
}

private suspend fun Editor.connectLsp(tab: EditorTab, file: FileObject, scope: CoroutineScope) {
    val activity = com.rk.VdsTerminalAdapter.currentActivity() ?: return

    val extension = file.getExtensionServers(activity, scope)
    val external = file.getExternalServers()
    var servers =
        (extension + external).ifEmpty {
            return
        }

    if (!FeatureRegistry.isEnabled("feature_terminal")) {
        servers = servers.filter { it.getConnectionConfig() !is LspConnectionConfig.Process }
    }

    // Language servers fail with content URIs
    if (file !is FileWrapper) {
        servers = servers.filter { Preference.getBoolean("lsp_${it.id}_run_external", false) }
    }

    if (servers.isEmpty()) {
        logWarn("No suitable servers available for ${file.getName()}. Skipping language server connection.")
        return
    }

    // Create another language, as created identifiers cannot be modified retroactively
    val wrapperLanguage =
        tab.editorState.textmateScope?.let { scopeName ->
            runCatching {
                EditorLanguageManager.awaitInitialized(context.applicationContext)
                TextMateLanguage.create(scopeName, GrammarRegistry.getInstance(), false).apply {
                    getTextMateLanguage()?.let {
                        useTab(it.useTab())
                        tabSize = it.tabSize
                    }
                }
            }.getOrNull()
        }

    val projectFile =
        tab.projectRoot
            ?: run {
                logWarn("File ${file.getName()} has no suitable project root. Skipping language server connection.")
                return
            }

    tab.lspConnector =
        LspConnector(
            projectFile = projectFile,
            fileObject = file,
            codeEditor = this,
            editorTab = tab,
            servers = servers,
        )

    logInfo("Trying to connect language servers...")
    tab.lspConnector?.connect(wrapperLanguage)
    logInfo("isConnected : ${tab.lspConnector?.isConnected() ?: false}")

    val formatter = Formatters.getPreferredSourceForFile(file)
    val supportsFormatting = tab.lspConnector?.isFormattingSupported() ?: false

    if (formatter is FormatterSource.LSP && supportsFormatting) {
        formatterProvider = null
    }
}

private fun LspServer.promptLspInstall(activity: Activity, scope: CoroutineScope) {
    scope.launch {
        val snackbarHost = snackbarHostStateRef.get() ?: return@launch
        val result =
            snackbarHost.showSnackbar(
                message = strings.ask_lsp_install.getFilledString(languageName, context = activity),
                actionLabel = strings.install.getString(),
                withDismissAction = true,
                duration = SnackbarDuration.Short,
            )
        if (result == SnackbarResult.ActionPerformed) {
            Preference.removeKey("lsp_install_reject_count_${id}")
            install(activity)
        } else if (result == SnackbarResult.Dismissed) {
            val rejectCount = Preference.getInt("lsp_install_reject_count_${id}", 0)
            Preference.setInt("lsp_install_reject_count_${id}", rejectCount + 1)
        }
    }
}

private fun LspServer.promptLspUpdate(activity: Activity, scope: CoroutineScope) {
    scope.launch {
        val snackbarHost = snackbarHostStateRef.get() ?: return@launch
        val result =
            snackbarHost.showSnackbar(
                message = strings.ask_lsp_update.getFilledString(languageName, context = activity),
                actionLabel = strings.update.getString(),
                duration = SnackbarDuration.Long,
            )
        if (result == SnackbarResult.ActionPerformed) {
            update(activity)
        }
    }
}

private suspend fun FileObject.getExtensionServers(activity: Activity, scope: CoroutineScope): List<LspServer> {
    val servers =
        (LspRegistry.extensionServers.value + LspRegistry.builtInServers.value).filter { server ->
            server.isSupported(this)
        }
    return servers.filterActiveLspServers(activity, scope)
}

private suspend fun List<LspServer>.filterActiveLspServers(
    activity: Activity,
    scope: CoroutineScope,
): MutableList<LspServer> {
    val matchedServers = mutableListOf<LspServer>()

    this.forEach { server ->
        if (!Preference.getBoolean("lsp_${server.id}", true)) {
            return@forEach
        }

        if (!server.isInstalled(activity)) {
            logInfo("Server ${server.id} is not installed")
            if (Preference.getInt("lsp_install_reject_count_${server.id}", 0) >= 3) {
                return@forEach
            }
            server.promptLspInstall(activity, scope)
            return@forEach
        }

        scope.launch(Dispatchers.IO) {
            if (server.hasUpdate(activity)) {
                logInfo("Server ${server.id} has updates available")
                server.promptLspUpdate(activity, scope)
            }
        }

        matchedServers.add(server)
        return@forEach
    }

    return matchedServers
}

private fun FileObject.getExternalServers(): List<LspServer> {
    return LspRegistry.externalServers.value.filter { server -> server.isSupported(this) }
}

/**
 * 断开该标签页的语言服务器连接。
 *
 * 对应上游 `EditorTab` 销毁时的 `lspConnector?.disconnect()`（`EditorTab.kt:133`）。
 */
fun EditorTab.disconnectLsp() {
    val connector = lspConnector ?: return
    lspConnector = null
    DefaultScope.launch { runCatching { connector.disconnect() } }
}

/**
 * 通知语言服务器文档已保存。
 *
 * 对应上游 `EditorTab.saveFile()` 中的 `lspConnector?.notifySave()`（`EditorTab.kt:360`）。
 */
fun EditorTab.notifyLspSave() {
    val connector = lspConnector ?: return
    scope.launch { runCatching { connector.notifySave() } }
}
