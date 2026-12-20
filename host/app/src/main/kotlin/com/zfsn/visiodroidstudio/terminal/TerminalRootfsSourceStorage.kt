package com.zfsn.visiodroidstudio.terminal

import android.content.Context
import org.json.JSONObject

class TerminalRootfsSourceStorage(context: Context) {
    private val preferences = context.getSharedPreferences(ROOTFS_SETTINGS_NAMESPACE, Context.MODE_PRIVATE)

    fun load(): TerminalRootfsSource {
        val raw = preferences.getString(TerminalRootfsSource.SETTINGS_KEY, null) ?: return TerminalRootfsSource.DEFAULT
        return runCatching {
            val json = JSONObject(raw)
            TerminalRootfsSource.custom(json.getString("url"), json.getString("sha256"), json.getLong("expectedSize"), json.getLong("maxSize"), json.getString("version"))
        }.getOrDefault(TerminalRootfsSource.DEFAULT)
    }

    fun save(source: TerminalRootfsSource) {
        if (source.trustedDefault) return restoreDefault()
        val json = JSONObject().put("url", source.url).put("sha256", source.sha256)
            .put("expectedSize", source.expectedSize).put("maxSize", source.maxSize).put("version", source.version)
        check(preferences.edit().putString(TerminalRootfsSource.SETTINGS_KEY, json.toString()).commit()) { "Unable to save RootFS source" }
    }

    fun restoreDefault() {
        check(preferences.edit().remove(TerminalRootfsSource.SETTINGS_KEY).commit()) { "Unable to restore the default RootFS source" }
    }

    companion object { const val ROOTFS_SETTINGS_NAMESPACE = "xed_terminal_rootfs_settings" }
}
