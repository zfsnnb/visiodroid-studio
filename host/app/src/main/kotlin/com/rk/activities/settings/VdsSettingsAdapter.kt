package com.rk.activities.settings

/**
 * 设置页面路由标识。
 *
 * 结构与 Xed-Editor `core/main/.../activities/settings/SettingsRoutes.kt` 保持一致
 * （sealed class + data object），仅收窄为 VDS 实际具备的页面。LSP 的四条路由
 * 与上游同名同 route 字符串，`LspConnector` 的深链跳转（`intent.putExtra("route", ...)`）
 * 因此可原样工作。
 */
sealed class SettingsRoutes(val route: String) {
    data object TerminalSettings : SettingsRoutes("terminal_settings")

    data object TerminalExtraKeys : SettingsRoutes("terminal_extra_keys")

    data object TerminalCheck : SettingsRoutes("terminal_check")

    data object TerminalFontScreen : SettingsRoutes("terminal_font_screen")

    data object LspSettings : SettingsRoutes("lsp_settings")

    data object LspServerDetail : SettingsRoutes("lsp_server_detail")

    data object LspInitializationOptions : SettingsRoutes("lsp_initialization_options")

    data object LspServerLogs : SettingsRoutes("lsp_server_logs")

    /** 编辑器智能能力设置页（补全 / 格式化 / 智能编辑 / 调试）。 */
    data object EditorIntelligence : SettingsRoutes("editor_intelligence")
}
