package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Task5SourceTest {
    private val root = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    private fun source(relativePath: String) = File(root, "src/main/kotlin/$relativePath").readText()

    @Test
    fun pluginManagerKeepsStatusFilterAndRemovesSearchFiltering() {
        val source = source("com/zfsn/visiodroidstudio/ui/editor/plugin/PluginUi.kt")
        val manager = source.substringAfter("private fun PluginManagerContent(").substringBefore("// ─── 顶部标题栏")
        val filters = source.substringAfter("private fun PluginFilters(").substringBefore("// ─── 统计卡片")
        val emptyCard = source.substringAfter("private fun EmptyPluginsCard(").substringBefore("@OptIn(ExperimentalLayoutApi::class)")

        assertFalse(source.contains("pluginSearchQuery"))
        assertFalse(manager.contains("matchesSearch"))
        assertFalse(manager.contains("plugin.manifest.name"))
        assertFalse(manager.contains("plugin.manifest.id"))
        assertFalse(manager.contains("plugin.manifest.author"))
        assertFalse(manager.contains("plugin.manifest.description"))
        assertFalse(filters.contains("OutlinedTextField"))
        assertFalse(filters.contains("搜索插件"))
        assertFalse(filters.contains("Icons.Filled.Search"))
        assertTrue(filters.contains("PluginStatusFilter.entries.forEach"))
        assertTrue(manager.contains("when (pluginStatusFilter)"))
        assertTrue(manager.contains("matchesStatus"))
        assertTrue(emptyCard.contains("没有符合状态筛选的插件"))
        assertFalse(emptyCard.contains("调整搜索关键词"))
    }

    @Test
    fun privacyPolicyMatchesCurrentFeatureSurfaceWithoutUnverifiablePromises() {
        val source = source("com/zfsn/visiodroidstudio/PrivacyPolicyScreen.kt")

        listOf(
            "本地项目文件",
            "编辑草稿",
            "插件",
            "WebView预览",
            "Node/PHP运行时",
            "账号、排行榜、更新、公告、下载",
            "QQ头像",
            "外部链接",
            "权限",
            "备份",
            "日志",
            "数据保留",
            "用户控制"
        ).forEach { expected -> assertTrue("missing $expected", source.contains(expected)) }

        assertFalse(source.contains("零日志"))
        assertFalse(source.contains("Certificate Pinning"))
        assertFalse(source.contains("证书固定"))
        assertFalse(source.contains("绝对安全"))
        assertFalse(source.contains("卸载即彻底清空"))
        assertFalse(source.contains("不会被伪造证书劫持"))
        assertFalse(source.contains("不收集、不上传任何个人信息"))
        assertFalse(source.contains("所有功能均在用户设备本地独立运行"))
        assertFalse(source.contains("工作日 24 小时内回复"))
        assertFalse(source.contains("由用户自行承担全部使用风险与相关责任"))
        assertFalse(source.contains("用户仍需恪守剩余所有约定内容"))
        assertFalse(source.contains("用户自愿自行承担全部使用风险"))
    }

    @Test
    fun aboutScreenUsesBuildConfigVersionAndListsActualCapabilities() {
        val source = source("com/zfsn/visiodroidstudio/AboutUsScreen.kt")
        val overview = source.substringAfter("SectionCard(title = \"功能全景\"").substringBefore("// -----------------------------------------------------------\n            // 4.")

        assertTrue(source.contains("import com.zfsn.visiodroidstudio.BuildConfig"))
        assertTrue(source.contains("\"Version ${'$'}{BuildConfig.VERSION_NAME}\""))
        assertFalse(source.contains("Version 1.0.10"))

        listOf(
            "Web、APK 与服务端项目",
            "多标签编辑工作区",
            "预览与多 Runtime 构建",
            "VDS 调试与扩展能力",
            "28 项开发者工具箱"
        ).forEach { expected -> assertTrue("missing $expected", overview.contains(expected)) }

        assertFalse(overview.contains("安全级别高"))
        assertFalse(overview.contains("千万级文本"))
        assertFalse(overview.contains("远超同类产品"))
        assertFalse(overview.contains("最成熟、最稳定"))
    }

    @Test
    fun aboutScreenDoesNotOpenPlaceholderPartnerLinks() {
        val source = source("com/zfsn/visiodroidstudio/AboutUsScreen.kt")

        assertFalse(source.contains("https://example.com"))
        assertFalse(source.contains("PartnerProject(\"待添加\""))
    }
}
