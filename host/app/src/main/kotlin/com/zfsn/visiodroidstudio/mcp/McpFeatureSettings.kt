package com.zfsn.visiodroidstudio.mcp

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.zfsn.visiodroidstudio.ui.screens.SettingsDefaults

object McpFeatureSettings {
    const val DEFAULT_PORT = 8766
    const val MIN_PORT = 1024
    const val MAX_PORT = 65535
    const val KEY_LAUNCHER_ENABLED = "mcp_launcher_enabled"
    const val KEY_PROJECT_MENU_ENABLED = "mcp_project_menu_enabled"
    const val KEY_PORT = "mcp_port"
    const val LAUNCHER_ALIAS = "com.zfsn.visiodroidstudio.McpLauncher"

    fun isLauncherEnabled(context: Context): Boolean {
        val state = context.packageManager.getComponentEnabledSetting(ComponentName(context, LAUNCHER_ALIAS))
        return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }

    fun setLauncherEnabled(context: Context, enabled: Boolean) {
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, LAUNCHER_ALIAS),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )
        preferences(context).edit().putBoolean(KEY_LAUNCHER_ENABLED, enabled).apply()
    }

    fun isProjectMenuEnabled(context: Context): Boolean =
        preferences(context).getBoolean(KEY_PROJECT_MENU_ENABLED, true)

    fun setProjectMenuEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(KEY_PROJECT_MENU_ENABLED, enabled).apply()
    }

    fun validatePort(value: String): Int? = value.trim().toIntOrNull()?.takeIf { it in MIN_PORT..MAX_PORT }

    fun getPort(context: Context): Int =
        preferences(context).getInt(KEY_PORT, DEFAULT_PORT).coerceIn(MIN_PORT, MAX_PORT)

    fun setPort(context: Context, port: Int): Boolean {
        if (port !in MIN_PORT..MAX_PORT) return false
        preferences(context).edit().putInt(KEY_PORT, port).apply()
        return true
    }

    private fun preferences(context: Context) =
        context.getSharedPreferences(SettingsDefaults.PREFERENCES_NAME, Context.MODE_PRIVATE)
}
