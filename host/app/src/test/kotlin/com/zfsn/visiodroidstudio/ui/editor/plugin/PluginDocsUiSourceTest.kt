package com.zfsn.visiodroidstudio.ui.editor.plugin

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginDocsUiSourceTest {
    private val appRoot = com.zfsn.visiodroidstudio.TestLayout.appModule

    @Test
    fun pluginCenterUsesNonCardLayoutAndActionRail() {
        val ui = File(
            appRoot,
            "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/plugin/PluginUi.kt",
        ).readText()

        assertFalse(ui.contains("PluginHeroCard("))
        assertTrue(ui.contains("PluginPageHeader("))
        assertTrue(ui.contains("PluginActionRail("))
        assertTrue(ui.contains("items(filteredPlugins"))
        assertTrue(ui.contains("heightIn(min = 48.dp)"))
        // 顶部不再有渐变装饰条
        assertFalse(ui.contains("horizontalGradient("))
    }

    @Test
    fun developerDocsUseMarkdownRendererAndExportShareFlow() {
        val screen = File(
            appRoot,
            "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/plugin/PluginMarkdownDocs.kt",
        ).readText()
        val markdown = File(
            appRoot,
            "src/main/assets/docs/plugin-development.md",
        )

        assertTrue(markdown.isFile)
        assertTrue(markdown.readText().contains("## 4. UI 贡献 API"))
        assertTrue(screen.contains("Markwon.builder"))
        assertTrue(screen.contains("ActivityResultContracts.CreateDocument(\"text/markdown\")"))
        assertTrue(screen.contains("Intent.ACTION_SEND"))
        assertTrue(screen.contains("markwon.setMarkdown"))
        // 打开本地文档与复制原文入口已移除
        assertFalse(screen.contains("ActivityResultContracts.OpenDocument()"))
        assertFalse(screen.contains("ContentCopy"))
        assertFalse(screen.contains("复制原文"))
        // 顶部导航固定为不透明表面，滚动时不透出正文
        assertTrue(screen.contains("Surface("))
        assertTrue(screen.contains("color = MaterialTheme.colorScheme.surface"))
    }

    @Test
    fun versionIsAdvancedForFeatureRelease() {
        val build = File(appRoot, "build.gradle.kts").readText()

        assertTrue(build.contains("versionCode = 50"))
        assertTrue(build.contains("versionName = \"1.0.52\""))
        assertTrue(build.contains("io.noties.markwon:core:4.6.2"))
        assertTrue(build.contains("io.noties.markwon:ext-tables:4.6.2"))
    }
}
