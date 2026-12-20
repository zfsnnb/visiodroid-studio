package com.rk.lsp.servers

import android.content.Context
import com.rk.file.BuiltinFileType
import com.rk.file.child
import com.rk.file.localBinDir
import com.rk.file.sandboxHomeDir
import com.rk.lsp.LspConnectionConfig
import com.rk.lsp.ScriptedLspServer
import io.github.z4kn4fein.semver.toVersion
import io.github.z4kn4fein.semver.toVersionOrNull

object XML : ScriptedLspServer() {
    override val id = "xml"
    override val languageName = "XML 文档"
    override val serverName = "lemminx"
    override val supportedExtensions = BuiltinFileType.XML.extensions
    override val icon = BuiltinFileType.XML.icon

    override val installScript = localBinDir().child("lsp/xml")
    override val installId = "XML 语言服务器"

    // Has to be manually updated when a new version is released (Don't forgot to also update xml.sh)
    const val LATEST_VERSION = "0.31.0"

    override suspend fun isInstalled(context: Context): Boolean {
        return sandboxHomeDir().child(".lsp/lemminx/server.jar").exists()
    }

    override suspend fun hasUpdate(context: Context): Boolean {
        val versionFile = sandboxHomeDir().child(".lsp/lemminx/version.txt")
        val currentVersionText = runCatching { versionFile.readText().trim() }.getOrNull()
        val currentVersion = currentVersionText?.toVersionOrNull() ?: return false
        return currentVersion < LATEST_VERSION.toVersion()
    }

    override fun getConnectionConfig(): LspConnectionConfig {
        return LspConnectionConfig.Process(arrayOf("java", "-jar", "/home/.lsp/lemminx/server.jar"))
    }
}
