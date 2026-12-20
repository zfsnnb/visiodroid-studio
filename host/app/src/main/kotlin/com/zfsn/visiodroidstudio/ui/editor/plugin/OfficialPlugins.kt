package com.zfsn.visiodroidstudio.ui.editor.plugin

/**
 * 随 APK 打包的官方插件目录，仅用于插件中心的展示与一键安装。
 * 真正的插件文件位于 assets/plugins/<id>/。
 */
data class OfficialPlugin(
    val id: String,
    val name: String,
    val tagline: String,
    val description: String,
    val category: String,
    val version: String,
    val icon: String,
    val permissions: List<String>,
    val features: List<String>
)

val officialPlugins = listOf(
    OfficialPlugin(
        id = "vds.dev.json-tools",
        name = "JSON 工具箱",
        tagline = "格式化 · 压缩 · 校验",
        description = "一键整理当前 JSON 文件，语法错误会直接定位到问题位置，适合调试接口返回值。",
        category = "数据",
        version = "1.2.0",
        icon = "data_object",
        permissions = listOf("编辑当前文件", "轻提示"),
        features = listOf("2 空格缩进格式化", "压缩为单行", "语法合法性检查")
    ),
    OfficialPlugin(
        id = "vds.dev.text-cleanup",
        name = "文本清理器",
        tagline = "空格 · 空行 · 缩进",
        description = "清理行尾空格与多余空行，并在 Tab 与空格缩进之间批量转换，提交代码前很实用。",
        category = "编辑",
        version = "1.1.0",
        icon = "cleaning",
        permissions = listOf("编辑当前文件", "轻提示"),
        features = listOf("清理行尾空格", "合并连续空行", "Tab 与 2 空格互转")
    ),
    OfficialPlugin(
        id = "vds.dev.markdown-helper",
        name = "Markdown 助手",
        tagline = "目录 · 字数 · 阅读时间",
        description = "根据标题层级生成可跳转目录，并统计字数、行数与预计阅读时间，写文档更省心。",
        category = "文档",
        version = "1.0.0",
        icon = "list",
        permissions = listOf("编辑当前文件", "轻提示"),
        features = listOf("自动生成目录", "统计字数与行数", "估算阅读时间")
    ),
    OfficialPlugin(
        id = "vds.dev.project-insight",
        name = "项目体检",
        tagline = "体积 · 结构 · 大文件",
        description = "扫描项目结构与体积，统计文件类型分布并列出最大的文件，快速发现异常膨胀。",
        category = "项目",
        version = "1.0.0",
        icon = "insights",
        permissions = listOf("读取项目文件", "写入报告"),
        features = listOf("统计文件与目录数量", "按类型统计体积", "列出最大的文件")
    ),
    OfficialPlugin(
        id = "vds.dev.todo-collector",
        name = "TODO 收集器",
        tagline = "TODO · FIXME · HACK",
        description = "扫描代码注释中的待办标记，汇总成清单并写入报告文件，避免遗漏收尾工作。",
        category = "项目",
        version = "1.0.0",
        icon = "checklist",
        permissions = listOf("读取项目文件", "写入报告"),
        features = listOf("扫描 15 种代码文件", "定位到行号", "生成 Markdown 清单")
    ),
    OfficialPlugin(
        id = "vds.dev.html-tools",
        name = "HTML 工具箱",
        tagline = "标签检查 · SEO 标签",
        description = "检查 HTML 标签是否成对闭合，并一键插入移动端视口与社交分享所需的 meta 标签。",
        category = "前端",
        version = "1.0.0",
        icon = "html",
        permissions = listOf("编辑当前文件", "轻提示"),
        features = listOf("检查标签配对", "插入视口标签", "插入 SEO 与分享标签")
    ),
    OfficialPlugin(
        id = "vds.dev.color-tools",
        name = "颜色转换器",
        tagline = "HEX · RGB",
        description = "选中颜色值即可在 HEX 与 RGB 之间转换，结果自动复制到剪贴板。",
        category = "前端",
        version = "1.0.0",
        icon = "palette",
        permissions = listOf("编辑选中内容", "剪贴板", "轻提示"),
        features = listOf("HEX 转 RGB", "RGB 转 HEX", "自动复制结果")
    ),
    OfficialPlugin(
        id = "vds.dev.snippets",
        name = "代码片段库",
        tagline = "骨架 · 请求 · 重置",
        description = "在光标处插入常用代码片段，覆盖 HTML 骨架、fetch 请求、CSS 重置和 Kotlin 数据类。",
        category = "通用",
        version = "1.0.0",
        icon = "snippets",
        permissions = listOf("编辑当前文件", "轻提示"),
        features = listOf("HTML5 页面骨架", "fetch 请求模板", "CSS 重置与数据类")
    )
)

fun officialPluginById(id: String): OfficialPlugin? = officialPlugins.firstOrNull { it.id == id }