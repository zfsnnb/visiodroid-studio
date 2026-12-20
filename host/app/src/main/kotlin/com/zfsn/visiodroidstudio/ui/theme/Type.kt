package com.zfsn.visiodroidstudio.ui.theme

import android.content.Context
import android.graphics.Typeface
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// 根据 key 加载 Typeface，逻辑与 EditorScreen 保持一致：
//   ""                   → null（系统默认）
//   "assets:fonts/X.ttf" → assets 内置字体
//   "/absolute/X.ttf"    → 用户自定义文件字体
fun loadTypefaceForKey(context: Context, key: String): Typeface? {
    if (key.isBlank()) return null
    return if (key.startsWith("/")) {
        val file = java.io.File(key)
        if (file.exists()) runCatching { Typeface.createFromFile(file) }.getOrNull() else null
    } else if (key.startsWith("assets:")) {
        val assetPath = key.removePrefix("assets:")
        runCatching { Typeface.createFromAsset(context.assets, assetPath) }.getOrNull()
    } else {
        // 兼容旧版短名称 key
        runCatching {
            val files = context.assets.list("fonts") ?: emptyArray()
            val match = files.firstOrNull { f ->
                f.substringBeforeLast('.').replace('-', '_').equals(key, ignoreCase = true)
            }
            if (match != null) Typeface.createFromAsset(context.assets, "fonts/$match") else null
        }.getOrNull()
    }
}

// 将 android.graphics.Typeface 包装为 Compose FontFamily
fun Typeface.toFontFamily(): FontFamily = FontFamily(
    androidx.compose.ui.text.font.Typeface(this)
)

// 静态默认 Typography（全局字体为系统默认时使用）
val DefaultAppTypography = Typography(
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    )
)

// 为了向后兼容，保留 AppTypography 别名
val AppTypography get() = DefaultAppTypography

// 根据 FontFamily 构建完整 Typography（让所有文本样式统一使用该字体）
fun buildTypography(fontFamily: FontFamily): Typography {
    val base = Typography()
    return Typography(
        displayLarge    = base.displayLarge.copy(fontFamily = fontFamily),
        displayMedium   = base.displayMedium.copy(fontFamily = fontFamily),
        displaySmall    = base.displaySmall.copy(fontFamily = fontFamily),
        headlineLarge   = base.headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium  = base.headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall   = base.headlineSmall.copy(fontFamily = fontFamily),
        titleLarge      = base.titleLarge.copy(fontFamily = fontFamily),
        titleMedium     = base.titleMedium.copy(fontFamily = fontFamily),
        titleSmall      = base.titleSmall.copy(fontFamily = fontFamily),
        bodyLarge       = base.bodyLarge.copy(fontFamily = fontFamily),
        bodyMedium      = base.bodyMedium.copy(fontFamily = fontFamily),
        bodySmall       = base.bodySmall.copy(fontFamily = fontFamily),
        labelLarge      = base.labelLarge.copy(fontFamily = fontFamily),
        labelMedium     = base.labelMedium.copy(fontFamily = fontFamily),
        labelSmall      = base.labelSmall.copy(fontFamily = fontFamily),
    )
}

// Composable：根据当前 AppThemeState.globalFontKey 返回 Typography
// 每当 globalFontKey 变化时自动重组，驱动整个 MaterialTheme 重建
@Composable
fun rememberAppTypography(): Typography {
    val context = LocalContext.current
    val fontKey = AppThemeState.globalFontKey
    return remember(fontKey) {
        if (fontKey.isBlank()) {
            DefaultAppTypography
        } else {
            val typeface = loadTypefaceForKey(context, fontKey)
            if (typeface != null) buildTypography(typeface.toFontFamily())
            else DefaultAppTypography
        }
    }
}
