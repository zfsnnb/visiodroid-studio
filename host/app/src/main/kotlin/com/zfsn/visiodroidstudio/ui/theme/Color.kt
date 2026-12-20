package com.zfsn.visiodroidstudio.ui.theme

import androidx.compose.ui.graphics.Color

// ── 原始默认色（保持向后兼容）────────────────────────────────────────────────
val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)

// ══════════════════════════════════════════════════════════════════════════════
// 预设配色方案定义
// ══════════════════════════════════════════════════════════════════════════════

/**
 * 一套完整的品牌配色，包含亮色与暗色各三个角色色。
 * [key]     内部唯一标识，同时持久化到 SharedPreferences
 * [label]   设置页展示名称（中文）
 * [emoji]   色系表情，帮助用户快速识别
 */
data class AppColorScheme(
    val key: String,
    val label: String,
    val emoji: String,
    // 亮色模式
    val lightPrimary: Color,
    val lightSecondary: Color,
    val lightTertiary: Color,
    // 暗色模式
    val darkPrimary: Color,
    val darkSecondary: Color,
    val darkTertiary: Color,
)

/** 所有内置方案列表，第一个为系统默认（跟随 Material You 动态色） */
val PresetColorSchemes: List<AppColorScheme> = listOf(

    // ── 系统 ──────────────────────────────────────────────────────────────────
    AppColorScheme(
        key = "system_default", label = "系统默认", emoji = "🎨",
        lightPrimary   = Purple40,      lightSecondary = PurpleGrey40,   lightTertiary  = Pink40,
        darkPrimary    = Purple80,      darkSecondary  = PurpleGrey80,   darkTertiary   = Pink80,
    ),

    // ══════════════════════════════════════════════════════════════════════════
    // 代码编辑器专属配色（写代码最舒服）
    // ══════════════════════════════════════════════════════════════════════════

    // One Dark Pro — Atom/VSCode 最流行暗色主题
    AppColorScheme(
        key = "one_dark_pro", label = "One Dark Pro", emoji = "🌑",
        lightPrimary   = Color(0xFF4078F2), lightSecondary = Color(0xFF986801), lightTertiary  = Color(0xFF50A14F),
        darkPrimary    = Color(0xFF61AFEF), darkSecondary  = Color(0xFFE5C07B), darkTertiary   = Color(0xFF98C379),
    ),

    // Dracula — 高对比紫粉，护眼经典
    AppColorScheme(
        key = "dracula", label = "Dracula", emoji = "🧛",
        lightPrimary   = Color(0xFF6272A4), lightSecondary = Color(0xFFBD93F9), lightTertiary  = Color(0xFF50FA7B),
        darkPrimary    = Color(0xFFBD93F9), darkSecondary  = Color(0xFFFF79C6), darkTertiary   = Color(0xFF50FA7B),
    ),

    // GitHub Dark — 简洁专业
    AppColorScheme(
        key = "github_dark", label = "GitHub Dark", emoji = "🐙",
        lightPrimary   = Color(0xFF0969DA), lightSecondary = Color(0xFF8250DF), lightTertiary  = Color(0xFF1A7F37),
        darkPrimary    = Color(0xFF58A6FF), darkSecondary  = Color(0xFFD2A8FF), darkTertiary   = Color(0xFF3FB950),
    ),

    // Monokai Pro — 经典代码编辑器配色
    AppColorScheme(
        key = "monokai_pro", label = "Monokai Pro", emoji = "🎯",
        lightPrimary   = Color(0xFF272822), lightSecondary = Color(0xFFF92672), lightTertiary  = Color(0xFFA6E22E),
        darkPrimary    = Color(0xFFFD971F), darkSecondary  = Color(0xFFF92672), darkTertiary   = Color(0xFFA6E22E),
    ),

    // Tokyo Night — 低饱和夜晚蓝，大受欢迎
    AppColorScheme(
        key = "tokyo_night", label = "Tokyo Night", emoji = "🌃",
        lightPrimary   = Color(0xFF343B58), lightSecondary = Color(0xFF7847BD), lightTertiary  = Color(0xFF166775),
        darkPrimary    = Color(0xFF7AA2F7), darkSecondary  = Color(0xFFBB9AF7), darkTertiary   = Color(0xFF73DACA),
    ),

    // Catppuccin Mocha — 新生代柔和暗色
    AppColorScheme(
        key = "catppuccin", label = "Catppuccin", emoji = "☕",
        lightPrimary   = Color(0xFF1E66F5), lightSecondary = Color(0xFF8839EF), lightTertiary  = Color(0xFF40A02B),
        darkPrimary    = Color(0xFF89B4FA), darkSecondary  = Color(0xFFCBA6F7), darkTertiary   = Color(0xFFA6E3A1),
    ),

    // ══════════════════════════════════════════════════════════════════════════
    // 通用 UI 配色
    // ══════════════════════════════════════════════════════════════════════════

    // 深蓝海洋
    AppColorScheme(
        key = "ocean_blue", label = "深蓝海洋", emoji = "🌊",
        lightPrimary   = Color(0xFF1565C0), lightSecondary = Color(0xFF0277BD), lightTertiary  = Color(0xFF006064),
        darkPrimary    = Color(0xFF90CAF9), darkSecondary  = Color(0xFF81D4FA), darkTertiary   = Color(0xFF80DEEA),
    ),

    // 翡翠绿
    AppColorScheme(
        key = "emerald_green", label = "翡翠绿", emoji = "🌿",
        lightPrimary   = Color(0xFF2E7D32), lightSecondary = Color(0xFF388E3C), lightTertiary  = Color(0xFF00695C),
        darkPrimary    = Color(0xFFA5D6A7), darkSecondary  = Color(0xFF80CBC4), darkTertiary   = Color(0xFF69F0AE),
    ),

    // 极光紫
    AppColorScheme(
        key = "aurora_violet", label = "极光紫", emoji = "🔮",
        lightPrimary   = Color(0xFF4527A0), lightSecondary = Color(0xFF512DA8), lightTertiary  = Color(0xFF7B1FA2),
        darkPrimary    = Color(0xFFCE93D8), darkSecondary  = Color(0xFFB39DDB), darkTertiary   = Color(0xFFEA80FC),
    ),

    // 日落橙
    AppColorScheme(
        key = "sunset_orange", label = "日落橙", emoji = "🌅",
        lightPrimary   = Color(0xFFE64A19), lightSecondary = Color(0xFFF4511E), lightTertiary  = Color(0xFFBF360C),
        darkPrimary    = Color(0xFFFFAB91), darkSecondary  = Color(0xFFFFCC80), darkTertiary   = Color(0xFFFF8A65),
    ),

    // 赤金
    AppColorScheme(
        key = "golden", label = "赤金", emoji = "✨",
        lightPrimary   = Color(0xFFF57F17), lightSecondary = Color(0xFFFF8F00), lightTertiary  = Color(0xFFE65100),
        darkPrimary    = Color(0xFFFFE082), darkSecondary  = Color(0xFFFFCC02), darkTertiary   = Color(0xFFFFAB40),
    ),

    // 玫瑰粉
    AppColorScheme(
        key = "rose_pink", label = "玫瑰粉", emoji = "🌸",
        lightPrimary   = Color(0xFFC2185B), lightSecondary = Color(0xFFAD1457), lightTertiary  = Color(0xFF880E4F),
        darkPrimary    = Color(0xFFF48FB1), darkSecondary  = Color(0xFFF06292), darkTertiary   = Color(0xFFFF80AB),
    ),
)

// 根据 key 快速查找方案（找不到则返回第一个默认方案）
fun findColorScheme(key: String): AppColorScheme =
    PresetColorSchemes.firstOrNull { it.key == key } ?: PresetColorSchemes.first()

// ── 自定义颜色（用户通过调色盘设置，存储为 ARGB Int）────────────────────────
// 将 Long ARGB 值安全转换为 Color
fun Long.toComposeColor(): Color = Color(this.toULong())
