package com.rk.theme

import android.content.Context
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import java.util.Properties
import com.zfsn.visiodroidstudio.ui.theme.ComposeEmptyActivityTheme
import com.zfsn.visiodroidstudio.ui.theme.AppThemeState
import com.zfsn.visiodroidstudio.ui.theme.ThemeMode
import com.zfsn.visiodroidstudio.ui.screens.SettingsDefaults

data class ThemeHolder(val lightTerminalColors: Properties = Properties(), val darkTerminalColors: Properties = Properties())
val LocalThemeHolder = staticCompositionLocalOf { ThemeHolder() }
@Composable
fun XedTheme(content: @Composable () -> Unit) = ComposeEmptyActivityTheme(content = content)

fun syncVdsTerminalTheme(context: Context) {
    val preferences = context.getSharedPreferences(SettingsDefaults.PREFERENCES_NAME, Context.MODE_PRIVATE)
    AppThemeState.themeMode = preferences.getString("app_theme_mode", null)
        ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
        ?: if (preferences.getBoolean("force_dark_mode", false)) ThemeMode.DARK else SettingsDefaults.APP_THEME_MODE
    if (preferences.getBoolean("color_scheme_enabled", false)) {
        AppThemeState.colorSchemeKey = preferences.getString("color_scheme_key", SettingsDefaults.COLOR_SCHEME_KEY)
            ?: SettingsDefaults.COLOR_SCHEME_KEY
        AppThemeState.customPrimary = preferences.getLong("custom_color_primary", 0L)
        AppThemeState.customSecondary = preferences.getLong("custom_color_secondary", 0L)
        AppThemeState.customTertiary = preferences.getLong("custom_color_tertiary", 0L)
    } else {
        AppThemeState.colorSchemeKey = "system_default"
        AppThemeState.clearCustomColors()
    }
}
