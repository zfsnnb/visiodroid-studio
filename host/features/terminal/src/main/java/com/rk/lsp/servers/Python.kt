package com.rk.lsp.servers

import android.content.Context
import com.rk.exec.NpmUtils
import com.rk.file.BuiltinFileType
import com.rk.file.child
import com.rk.file.localBinDir
import com.rk.file.sandboxDir
import com.rk.lsp.LspConnectionConfig
import com.rk.lsp.ScriptedLspServer

object Python : ScriptedLspServer() {
    override val id = "python-extension"
    override val languageName = "Python"
    override val serverName = "pyright-langserver"
    override val supportedExtensions = BuiltinFileType.PYTHON.extensions
    override val icon = BuiltinFileType.PYTHON.icon
    override val installScript = localBinDir().child("lsp/python")
    override val installId = "Python 语言服务器"
    override suspend fun isInstalled(context: Context) = sandboxDir().child("/usr/bin/$serverName").exists()
    override suspend fun hasUpdate(context: Context) = NpmUtils.hasUpdate("pyright")
    override fun getConnectionConfig() = LspConnectionConfig.Process(arrayOf("/usr/bin/node", "/usr/bin/$serverName", "--stdio"))
}
