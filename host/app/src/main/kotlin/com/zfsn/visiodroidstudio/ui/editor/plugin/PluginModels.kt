package com.zfsn.visiodroidstudio.ui.editor.plugin

data class PluginManifest(
    val id: String,
    val name: String,
    val version: String = "1.0.0",
    val author: String = "",
    val description: String = "",
    val main: String = "main.js",
    val permissions: List<String> = emptyList()
)

/**
 * 插件作用域：全局插件在任意项目都可用，项目插件只在安装它的项目里生效。
 * 安装时默认写入全局目录；已安装的插件可以在插件中心里随时切换。
 */
enum class PluginScope(val label: String) {
    GLOBAL("全局"),
    PROJECT("本项目")
}

data class PluginLoadedState(
    val manifest: PluginManifest,
    val enabled: Boolean = true,
    val error: String? = null,
    val scope: PluginScope = PluginScope.PROJECT,
    val installDir: java.io.File? = null
)

data class PluginRuntimeCommand(
    val pluginId: String,
    val pluginName: String,
    val id: String,
    val title: String,
    val icon: String? = null,
    val callbackName: String? = null,
    val enabled: Boolean = true
)

data class PluginRuntimeSidebar(
    val pluginId: String,
    val pluginName: String,
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val position: String = "right",
    val callbackName: String? = null,
    val enabled: Boolean = true
)

data class PluginTopBarAction(
    val pluginId: String,
    val pluginName: String,
    val id: String,
    val title: String,
    val icon: String? = null,
    val callbackName: String? = null,
    val enabled: Boolean = true
)

data class PluginOverflowMenuItem(
    val pluginId: String,
    val pluginName: String,
    val id: String,
    val title: String,
    val icon: String? = null,
    val callbackName: String? = null,
    val enabled: Boolean = true
)

data class PluginEditorBanner(
    val pluginId: String,
    val pluginName: String,
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val actionLabel: String? = null,
    val callbackName: String? = null,
    val icon: String? = null,
    val enabled: Boolean = true
)

/** 底部状态栏（编辑器底部信息条）注入项 */
data class PluginStatusBarItem(
    val pluginId: String,
    val pluginName: String,
    val id: String,
    val label: String,
    val icon: String? = null,
    val callbackName: String? = null,
    val enabled: Boolean = true
)

/** 符号栏快捷键注入（追加到 SymbolPanel 之前） */
data class PluginSymbolKey(
    val pluginId: String,
    val pluginName: String,
    val id: String,
    val symbol: String,
    val displayLabel: String? = null,
    val enabled: Boolean = true
)

/** 浮动动作按钮（FAB）注入 */
data class PluginFabAction(
    val pluginId: String,
    val pluginName: String,
    val id: String,
    val title: String,
    val icon: String? = null,
    val callbackName: String? = null,
    val enabled: Boolean = true
)

/** 面包屑栏下方的信息注入 */
data class PluginBreadcrumbBadge(
    val pluginId: String,
    val pluginName: String,
    val id: String,
    val text: String,
    val color: String? = null,   // "primary" | "error" | "warning" | default
    val callbackName: String? = null,
    val enabled: Boolean = true
)


/** 通用 UI 插槽：可注入到编辑器壳层的多个锚点。 */
data class PluginUiSlot(
    val pluginId: String,
    val pluginName: String,
    val id: String,
    val anchor: String,
    val kind: String = "card",
    val title: String = "",
    val subtitle: String? = null,
    val text: String? = null,
    val icon: String? = null,
    val actionLabel: String? = null,
    val color: String? = null,
    val callbackName: String? = null,
    val enabled: Boolean = true,
    val priority: Int = 0
)

data class PluginEditorNotice(
    val pluginId: String,
    val pluginName: String,
    val id: String,
    val title: String,
    val message: String? = null,
    val level: String = "info",
    val callbackName: String? = null,
    val enabled: Boolean = true
)

data class PluginContextAction(
    val pluginId: String,
    val pluginName: String,
    val id: String,
    val title: String,
    val icon: String? = null,
    val callbackName: String? = null,
    val enabled: Boolean = true
)

data class PluginQuickTask(
    val pluginId: String,
    val pluginName: String,
    val id: String,
    val title: String,
    val description: String? = null,
    val icon: String? = null,
    val callbackName: String? = null,
    val enabled: Boolean = true
)

enum class PluginContributionPlacement(val key: String) {
    TOOLBAR("toolbar"),
    OVERFLOW_MENU("overflow_menu"),
    FILE_CONTEXT("file_context"),
    STATUS_BAR("status_bar"),
    SIDEBAR("sidebar"),
    TAB_ACTION("tab_action"),
    CONSOLE_ACTION("console_action");

    companion object {
        fun fromKey(value: String): PluginContributionPlacement = entries.firstOrNull {
            it.key == value.trim().lowercase().replace('-', '_') || it.name.equals(value, ignoreCase = true)
        } ?: OVERFLOW_MENU
    }
}

data class PluginContribution(
    val pluginId: String,
    val pluginName: String,
    val id: String,
    val placement: PluginContributionPlacement,
    val title: String,
    val icon: String? = null,
    val colorRole: String = "primary",
    val order: Int = 0,
    val visibleWhen: String? = null,
    val enabledWhen: String? = null,
    val callbackName: String? = null,
    val visible: Boolean = true,
    val enabled: Boolean = true
)
