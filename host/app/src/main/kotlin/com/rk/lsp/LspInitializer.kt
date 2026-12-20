package com.rk.lsp

import android.content.Context
import com.rk.DefaultScope
import com.rk.commands.CommandProvider
import com.rk.editor.CodeHighlighter
import com.rk.editor.KeywordManager
import com.rk.utils.logInfo
import kotlinx.coroutines.launch

/**
 * LSP 子系统初始化入口。
 *
 * 汇总 Xed-Editor `core/main/.../App.kt:79-84` 与
 * `features/terminal/.../TerminalFeature.kt:150-152` 中的 LSP 初始化步骤：
 *
 * 1. [LspPersistence.restoreServers]：恢复用户添加的外部服务器
 * 2. [MarkdownImageProvider.register]：hover 文档中的内嵌图片渲染
 * 3. [FileIconProvider.register]：补全列表的文件图标
 * 4. [CodeHighlighter.registerMarkdownCodeHighlighter]：hover 文档中的代码块高亮
 * 5. [CommandProvider.buildCommands]：注册全部内建命令（编辑器 / 全局 / LSP）
 *
 * 内置服务器（bash / css / html / emmet / typescript / xml）的注册由
 * `TerminalFeature.init` 负责，与上游一致。
 */
object LspInitializer {
    @Volatile
    private var initialized = false

    @Synchronized
    fun initialize(context: Context) {
        if (initialized) return

        runCatching { LspPersistence.restoreServers() }
            .onFailure { it.printStackTrace() }

        runCatching { MarkdownImageProvider.register() }
            .onFailure { it.printStackTrace() }

        runCatching { FileIconProvider.register() }
            .onFailure { it.printStackTrace() }

        runCatching { CodeHighlighter.registerMarkdownCodeHighlighter(context) }
            .onFailure { it.printStackTrace() }

        // 关键字补全表预热（上游在 App.onCreate 里 launch），失败不影响后续
        DefaultScope.launch { runCatching { KeywordManager.initKeywordRegistry(context) } }

        // 上游在 App.onCreate 里调用；VDS 统一在此处初始化命令系统与快捷键
        runCatching { CommandProvider.buildCommands() }
            .onFailure { it.printStackTrace() }

        initialized = true
        logInfo("LSP subsystem initialized")
    }
}
