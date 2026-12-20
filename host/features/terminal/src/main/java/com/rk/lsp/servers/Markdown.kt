package com.rk.lsp.servers

import android.content.Context
import com.rk.exec.NpmUtils
import com.rk.file.BuiltinFileType
import com.rk.file.child
import com.rk.file.localBinDir
import com.rk.file.sandboxDir
import com.rk.lsp.LspConnectionConfig
import com.rk.lsp.ScriptedLspServer

object Markdown : ScriptedLspServer() {
    override val id: String = "markdown"
    override val languageName: String = "Markdown 文档"
    override val serverName = "vscode-markdown-language-server"
    override val supportedExtensions = BuiltinFileType.MARKDOWN.extensions
    override val icon = BuiltinFileType.MARKDOWN.icon

    override val installScript = localBinDir().child("lsp/markdown")
    override val installId = "Markdown 语言服务器"

    override suspend fun isInstalled(context: Context): Boolean {
        return sandboxDir().child("/usr/bin/$serverName").exists()
    }

    override suspend fun hasUpdate(context: Context): Boolean {
        return NpmUtils.hasUpdate("vscode-langservers-extracted")
    }

    override fun getConnectionConfig(): LspConnectionConfig {
        return LspConnectionConfig.Process(arrayOf("/usr/bin/node", "/usr/bin/$serverName", "--stdio"))
    }
}
