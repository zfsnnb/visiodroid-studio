package com.zfsn.visiodroidstudio.ui.settings

internal data class SettingEntry(
    val id: String,
    val title: String,
    val description: String,
    val keywords: List<String>,
    val category: String,
    val destination: SettingDestination
)

internal object SettingSearchIndex {
    val entries = listOf(
        SettingEntry("theme", "主题", "明暗、配色与字体", listOf("深色", "浅色", "颜色", "字体"), "外观", SettingDestination.SettingsRoute("all_theme")),
        SettingEntry("appearance", "外观与交互", "显示、动画与操作反馈", listOf("动画", "触感", "界面"), "外观", SettingDestination.SettingsRoute("all_appearance")),
        SettingEntry("editor", "编辑器", "字体、换行、行号、折叠和文本操作栏", listOf("代码折叠", "查找引用", "转到定义", "行号"), "编辑器", SettingDestination.SettingsRoute("all_editor")),
        SettingEntry("prettier", "代码格式化", "Prettier 运行检测和格式化选项", listOf("格式化", "prettier", "缩进", "tabWidth", "行宽", "分号", "单引号", "尾随逗号", "保存时格式化"), "编辑器", SettingDestination.SettingsRoute("all_prettier")),
        SettingEntry("editor_fold", "代码折叠", "编辑器代码折叠和折叠箭头", listOf("折叠", "展开", "代码区域"), "编辑器", SettingDestination.SettingsRoute("all_editor")),
        SettingEntry("editor_text_actions", "文本操作栏", "全选、复制、粘贴、查找引用和定义", listOf("全选", "复制", "粘贴", "剪切", "查找引用", "定义"), "编辑器", SettingDestination.SettingsRoute("all_editor")),
        SettingEntry("editor_format_on_save", "保存时格式化", "保存文件时自动运行代码格式化", listOf("自动格式化", "保存格式化", "format on save"), "编辑器", SettingDestination.SettingsRoute("all_prettier")),
        SettingEntry("lsp_download", "语言服务器安装", "下载、更新和管理语言服务器", listOf("安装语言服务器", "下载源", "镜像", "LSP 安装"), "编辑器", SettingDestination.SettingsRoute("all_lsp")),
        SettingEntry("lsp_completion", "代码补全", "语言服务器提供的补全、诊断和语法高亮", listOf("补全", "诊断", "语法高亮", "智能提示"), "编辑器", SettingDestination.SettingsRoute("all_lsp")),
        SettingEntry("lsp", "语言服务器 (LSP)", "安装、管理语言服务器与代码智能", listOf("补全", "诊断", "html", "typescript"), "编辑器", SettingDestination.SettingsRoute("all_lsp")),
        SettingEntry("mcp", "MCP 管理器", "管理服务、端口、项目授权与 Endpoint", listOf("模型上下文", "端口", "endpoint"), "工具", SettingDestination.Mcp),
        SettingEntry("environment", "编译环境", "SDK、JDK 与构建工具", listOf("构建", "node", "npm", "php", "java", "python", "编译器", "环境变量"), "开发环境", SettingDestination.Environment),
        SettingEntry("terminal", "终端", "偏好、RootFS、健康检查与环境维护", listOf("shell", "命令行", "bash", "zsh", "终端字体", "终端主题"), "开发环境", SettingDestination.Terminal),
        SettingEntry("background", "后台与保活", "后台任务、电池与系统权限", listOf("保活", "电池", "悬浮窗"), "系统", SettingDestination.Background),
        SettingEntry("cloud_backup", "备份与维护", "云端备份、自动备份和恢复", listOf("云端", "同步", "恢复", "备份项目", "导入备份"), "备份与维护", SettingDestination.CloudBackup),
        SettingEntry("debug_logs", "调试与日志", "查看运行日志、崩溃报告和诊断信息", listOf("日志", "崩溃", "诊断", "调试"), "系统", SettingDestination.SettingsRoute("all_debug")),
        SettingEntry("privacy", "隐私政策", "隐私、权限和服务协议", listOf("协议", "安全"), "关于", SettingDestination.Privacy),
        SettingEntry("about", "关于我们", "版本与应用信息", listOf("版本", "应用"), "关于", SettingDestination.SettingsRoute("about")),
        SettingEntry("update", "检查更新", "更新应用和查看版本", listOf("升级", "版本"), "关于", SettingDestination.Update),
        SettingEntry("donate", "支持开发", "捐赠和支持项目", listOf("赞助", "捐赠"), "关于", SettingDestination.Donate),
    )

    fun search(query: String): List<SettingEntry> {
        val normalized = normalize(query)
        if (normalized.isEmpty()) return emptyList()
        return entries.mapNotNull { entry -> score(entry, normalized)?.let { it to entry } }
            .sortedWith(compareBy<Pair<Int, SettingEntry>> { it.first }.thenBy { entries.indexOf(it.second) })
            .map(Pair<Int, SettingEntry>::second)
    }

    private fun score(entry: SettingEntry, query: String): Int? {
        val title = normalize(entry.title)
        return when {
            title.startsWith(query) -> 0
            title.contains(query) -> 1
            entry.keywords.any { normalize(it).contains(query) } -> 2
            normalize(entry.description).contains(query) -> 3
            normalize(entry.category).contains(query) -> 4
            else -> null
        }
    }

    private fun normalize(value: String): String = value.trim().lowercase().replace(Regex("\\s+"), " ")
}
