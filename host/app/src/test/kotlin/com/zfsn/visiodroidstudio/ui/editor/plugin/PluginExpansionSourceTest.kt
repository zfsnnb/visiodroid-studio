package com.zfsn.visiodroidstudio.ui.editor.plugin

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginExpansionSourceTest {
    private val root = File(System.getProperty("user.dir"), "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/plugin")

    @Test
    fun pluginRuntimeSupportsNoticesContextActionsAndQuickTasks() {
        val models = root.resolve("PluginModels.kt").readText()
        val api = root.resolve("PluginAPI.kt").readText()
        val manager = root.resolve("PluginManager.kt").readText()
        listOf("PluginEditorNotice", "PluginContextAction", "PluginQuickTask").forEach { assertTrue(models.contains(it)) }
        listOf("registerEditorNotice", "registerContextAction", "registerQuickTask").forEach { assertTrue(api.contains(it)) }
        listOf("editorNotices", "contextActions", "quickTasks").forEach { assertTrue(manager.contains(it)) }
    }

    @Test
    fun pluginManagerUsesStandardContributionsWithoutCapabilityPlayground() {
        val models = root.resolve("PluginModels.kt").readText()
        val api = root.resolve("PluginAPI.kt").readText()
        val manager = root.resolve("PluginManager.kt").readText()
        val ui = root.resolve("PluginUi.kt").readText()
        val renderer = root.resolve("PluginUIRenderer.kt").readText()
        val editor = root.parentFile.resolve("EditorScreen.kt").readText()
        val console = root.parentFile.resolve("PreviewConsole.kt").readText()

        assertFalse(ui.contains("插件能力游乐场"))
        assertTrue(models.contains("data class PluginContribution"))
        listOf("TOOLBAR", "OVERFLOW_MENU", "FILE_CONTEXT", "STATUS_BAR", "SIDEBAR", "TAB_ACTION", "CONSOLE_ACTION")
            .forEach { assertTrue("Missing placement $it", models.contains(it)) }
        listOf("colorRole", "order", "visibleWhen", "enabledWhen").forEach {
            assertTrue("Missing contribution field $it", models.contains(it))
        }
        assertTrue(api.contains("fun registerContribution"))
        assertTrue(manager.contains("val contributions"))
        assertTrue(manager.contains("invokeContribution"))
        assertTrue(renderer.contains("PluginContributionIconActions"))
        assertTrue(renderer.contains("PluginContributionMenuItems"))
        assertTrue(renderer.contains("PluginContributionBar"))
        listOf("TOOLBAR", "OVERFLOW_MENU", "FILE_CONTEXT", "STATUS_BAR", "SIDEBAR", "TAB_ACTION")
            .forEach { assertTrue("Editor missing placement $it", editor.contains("PluginContributionPlacement.$it")) }
        assertTrue(console.contains("PluginContributionPlacement.CONSOLE_ACTION"))
        assertTrue(ui.contains("PluginAPI.registerContribution(spec)"))
        listOf("toolbar", "overflow_menu", "file_context", "status_bar", "sidebar", "tab_action", "console_action")
            .forEach { assertTrue("Plugin documentation missing placement $it", ui.contains(it)) }
    }
}
