package com.zfsn.visiodroidstudio.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.zfsn.visiodroidstudio.ui.screens.SettingsDefaults

// ============================================================================
// 全局主题状态 — 支持设置页真实切换暗色模式 & 自定义配色
// ============================================================================
enum class ThemeMode { SYSTEM, LIGHT, DARK }

fun ThemeMode.effectiveAppDark(systemDark: Boolean): Boolean = when (this) {
    ThemeMode.SYSTEM -> systemDark
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun effectiveAppDark(): Boolean = AppThemeState.themeMode.effectiveAppDark(isSystemInDarkTheme())

object AppThemeState {
    var themeMode      by mutableStateOf(SettingsDefaults.APP_THEME_MODE)
    // 全局编辑器主题
    var editorTheme    by mutableStateOf(SettingsDefaults.EDITOR_THEME)
    // Tab 缩进宽度
    var editorTabWidth by mutableStateOf(SettingsDefaults.EDITOR_TAB_WIDTH)
    // 字体大小
    var editorFontSize by mutableStateOf(SettingsDefaults.EDITOR_FONT_SIZE)
    // 全局 UI 字体 key
    var globalFontKey  by mutableStateOf(SettingsDefaults.GLOBAL_FONT_KEY)

    // ── 配色方案 ──────────────────────────────────────────────────────────────
    // 当前选中的预设方案 key（"system_default" = Material You 动态色）
    var colorSchemeKey by mutableStateOf(SettingsDefaults.COLOR_SCHEME_KEY)

    // 用户自定义颜色（0L = 未设置，使用预设方案颜色）
    // 存储为 ARGB Long，0L 代表"跟随预设"
    var customPrimary   by mutableLongStateOf(0L)
    var customSecondary by mutableLongStateOf(0L)
    var customTertiary  by mutableLongStateOf(0L)

    /** 是否使用用户完全自定义的颜色（三个都设置时生效） */
    val hasFullCustomColor: Boolean
        get() = customPrimary != 0L && customSecondary != 0L && customTertiary != 0L

    /** 清除自定义颜色，回归预设方案 */
    fun clearCustomColors() {
        customPrimary   = 0L
        customSecondary = 0L
        customTertiary  = 0L
    }

    fun resetToDefaults() {
        themeMode = SettingsDefaults.APP_THEME_MODE
        editorTheme = SettingsDefaults.EDITOR_THEME
        editorTabWidth = SettingsDefaults.EDITOR_TAB_WIDTH
        editorFontSize = SettingsDefaults.EDITOR_FONT_SIZE
        globalFontKey = SettingsDefaults.GLOBAL_FONT_KEY
        colorSchemeKey = SettingsDefaults.COLOR_SCHEME_KEY
        clearCustomColors()
    }
}

// ── 根据当前 AppThemeState 构建 ColorScheme ───────────────────────────────────
private fun buildColorScheme(
    darkTheme: Boolean,
    schemeKey: String,
    customPrimary: Long,
    customSecondary: Long,
    customTertiary: Long,
): androidx.compose.material3.ColorScheme {
    val preset = findColorScheme(schemeKey)

    val primary   = if (customPrimary   != 0L) Color(customPrimary.toInt())   else if (darkTheme) preset.darkPrimary   else preset.lightPrimary
    val secondary = if (customSecondary != 0L) Color(customSecondary.toInt()) else if (darkTheme) preset.darkSecondary else preset.lightSecondary
    val tertiary  = if (customTertiary  != 0L) Color(customTertiary.toInt())  else if (darkTheme) preset.darkTertiary  else preset.lightTertiary

    val expressiveSurface = if (darkTheme) Color(0xFF111318) else Color(0xFFFFFBFF)
    val expressiveSurfaceContainer = if (darkTheme) Color(0xFF1D2027) else Color(0xFFF2EEF7)
    val expressiveSurfaceHigh = if (darkTheme) Color(0xFF292C34) else Color(0xFFECE6F0)
    val expressiveOutline = if (darkTheme) Color(0xFF8D919A) else Color(0xFF777680)

    return if (darkTheme) {
        darkColorScheme(
            primary = primary,
            onPrimary = readableOn(primary),
            primaryContainer = primary.copy(alpha = 0.28f).compositeOn(expressiveSurfaceHigh),
            onPrimaryContainer = readableOn(primary.copy(alpha = 0.28f).compositeOn(expressiveSurfaceHigh)),
            secondary = secondary,
            onSecondary = readableOn(secondary),
            secondaryContainer = secondary.copy(alpha = 0.25f).compositeOn(expressiveSurfaceHigh),
            onSecondaryContainer = readableOn(secondary.copy(alpha = 0.25f).compositeOn(expressiveSurfaceHigh)),
            tertiary = tertiary,
            onTertiary = readableOn(tertiary),
            tertiaryContainer = tertiary.copy(alpha = 0.24f).compositeOn(expressiveSurfaceHigh),
            onTertiaryContainer = readableOn(tertiary.copy(alpha = 0.24f).compositeOn(expressiveSurfaceHigh)),
            surface = expressiveSurface,
            surfaceContainerLow = Color(0xFF181B21),
            surfaceContainer = expressiveSurfaceContainer,
            surfaceContainerHigh = expressiveSurfaceHigh,
            surfaceContainerHighest = Color(0xFF333740),
            background = Color(0xFF0F1117),
            outline = expressiveOutline,
            outlineVariant = expressiveOutline.copy(alpha = 0.45f),
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = readableOn(primary),
            primaryContainer = primary.copy(alpha = 0.16f).compositeOn(expressiveSurfaceHigh),
            onPrimaryContainer = readableOn(primary.copy(alpha = 0.16f).compositeOn(expressiveSurfaceHigh)),
            secondary = secondary,
            onSecondary = readableOn(secondary),
            secondaryContainer = secondary.copy(alpha = 0.14f).compositeOn(expressiveSurfaceHigh),
            onSecondaryContainer = readableOn(secondary.copy(alpha = 0.14f).compositeOn(expressiveSurfaceHigh)),
            tertiary = tertiary,
            onTertiary = readableOn(tertiary),
            tertiaryContainer = tertiary.copy(alpha = 0.14f).compositeOn(expressiveSurfaceHigh),
            onTertiaryContainer = readableOn(tertiary.copy(alpha = 0.14f).compositeOn(expressiveSurfaceHigh)),
            surface = expressiveSurface,
            surfaceContainerLow = Color(0xFFF8F3FC),
            surfaceContainer = expressiveSurfaceContainer,
            surfaceContainerHigh = expressiveSurfaceHigh,
            surfaceContainerHighest = Color(0xFFE3DDE8),
            background = Color(0xFFFFFBFF),
            outline = expressiveOutline,
            outlineVariant = expressiveOutline.copy(alpha = 0.35f),
        )
    }
}

private fun readableOn(color: Color): Color = if (color.luminance() > 0.5f) Color(0xFF111318) else Color.White

private fun Color.compositeOn(background: Color): Color {
    val a = alpha
    return Color(
        red = red * a + background.red * (1f - a),
        green = green * a + background.green * (1f - a),
        blue = blue * a + background.blue * (1f - a),
        alpha = 1f,
    )
}

@Composable
fun ComposeEmptyActivityTheme(
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val darkTheme = effectiveAppDark()

    val schemeKey       = AppThemeState.colorSchemeKey
    val customPrimary   = AppThemeState.customPrimary
    val customSecondary = AppThemeState.customSecondary
    val customTertiary  = AppThemeState.customTertiary

    val colorScheme = when {
        // 仅当方案为 system_default 且无自定义颜色时才使用 Material You 动态色
        schemeKey == "system_default" &&
            customPrimary == 0L && customSecondary == 0L && customTertiary == 0L &&
            dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        else -> buildColorScheme(darkTheme, schemeKey, customPrimary, customSecondary, customTertiary)
    }

    // ── 沉浸式系统栏适配 ────────────────────────────────────────────────────
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor     = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars     = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography  = rememberAppTypography(),
        content     = content
    )
}
