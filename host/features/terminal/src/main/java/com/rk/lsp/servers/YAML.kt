package com.rk.lsp.servers

import android.content.Context
import com.rk.exec.NpmUtils
import com.rk.file.BuiltinFileType
import com.rk.file.child
import com.rk.file.localBinDir
import com.rk.file.sandboxDir
import com.rk.lsp.LspConnectionConfig
import com.rk.lsp.ScriptedLspServer

object YAML : ScriptedLspServer() {
    override val id = "yaml-extension"
    override val languageName = "YAML"
    override val serverName = "yaml-language-server"
    override val supportedExtensions = BuiltinFileType.YAML.extensions
    override val icon = BuiltinFileType.YAML.icon
    override val installScript = localBinDir().child("lsp/yaml")
    override val installId = "YAML 语言服务器"
    override suspend fun isInstalled(context: Context) = sandboxDir().child("/usr/bin/$serverName").exists()
    override suspend fun hasUpdate(context: Context) = NpmUtils.hasUpdate("yaml-language-server")
    override fun getConnectionConfig() = LspConnectionConfig.Process(arrayOf("/usr/bin/$serverName", "--stdio"))
}
