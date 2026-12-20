package com.rk.lsp.servers

import android.content.Context
import com.rk.file.BuiltinFileType
import com.rk.file.child
import com.rk.file.localBinDir
import com.rk.file.sandboxDir
import com.rk.lsp.LspConnectionConfig
import com.rk.lsp.ScriptedLspServer
import java.io.File

object Lua : ScriptedLspServer() {
    override val id = "lua-extension"
    override val languageName = "Lua"
    override val serverName = "emmy-ls"
    override val supportedExtensions = BuiltinFileType.LUA.extensions
    override val icon = BuiltinFileType.LUA.icon
    override val installScript = localBinDir().child("lsp/lua")
    override val installId = "Lua 语言服务器"
    override suspend fun isInstalled(context: Context) = sandboxDir().child("/opt/lua-language-server/emmylua_ls").exists()
    override suspend fun hasUpdate(context: Context) = false
    override fun getConnectionConfig(): LspConnectionConfig {
        val linker = if (File("/system/bin/linker64").exists()) "/system/bin/linker64" else "/system/bin/linker"
        return LspConnectionConfig.Process(arrayOf(linker, "/opt/lua-language-server/emmylua_ls"))
    }
}
