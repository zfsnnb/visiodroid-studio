package com.zfsn.visiodroidstudio.ui.settings

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class XedPreferenceSourceTest {
    private val root = File(requireNotNull(System.getProperty("user.dir"))).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    private fun source(relativePath: String) =
        File(root, "src/main/kotlin/$relativePath").readText()

    private fun functionBlock(source: String, anchor: String): String {
        val start = source.indexOf(anchor)
        require(start >= 0) { "Missing function anchor: $anchor" }
        val openingBrace = source.indexOf('{', start)
        require(openingBrace >= 0) { "Missing function body: $anchor" }
        var depth = 0
        for (index in openingBrace until source.length) {
            when (source[index]) {
                '{' -> depth++
                '}' -> if (--depth == 0) return source.substring(start, index + 1)
            }
        }
        error("Unclosed function body: $anchor")
    }

    @Test
    fun preferenceComponentsMatchXedStructure() {
        val preferences = source("com/zfsn/visiodroidstudio/ui/settings/XedPreferences.kt")

        listOf(
            "fun PreferenceLayout(",
            "fun PreferenceTemplate(",
            "fun PreferenceGroup(",
            "fun PreferenceGroupHeading(",
            "fun PreferenceCategory(",
            "RoundedCornerShape(24.dp)",
            "tonalElevation = 0.dp",
            "Modifier.padding(horizontal = 16.dp)",
            ".heightIn(min = 48.dp)",
            "semantics(mergeDescendants = true)",
            "HorizontalDivider("
        ).forEach { token ->
            assertTrue("Missing Xed preference contract: $token", preferences.contains(token))
        }
    }

    @Test
    fun settingsRetainsMotionSwitchesAndDirectMcpNavigation() {
        val settings = source("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")

        assertTrue(settings.contains("AnimatedContent("))
        assertTrue(settings.contains("VdsMotion.settingsRouteContent(targetState != \"all\")"))
        assertTrue(settings.contains("ExpressiveSwitch("))
        assertTrue(settings.contains("onClick = onOpenMcp"))
        assertTrue(settings.contains("PreferenceCategory("))
        assertTrue(settings.contains("PreferenceGroupHeading("))
        assertTrue(settings.contains("PreferenceTemplate("))
        assertFalse("Settings routes must use the shared Xed PreferenceLayout", settings.contains("Scaffold("))
        assertFalse("Settings routes must not keep legacy TopAppBar shells", settings.contains("TopAppBar("))
    }

    @Test
    fun mcpManagerUsesXedPreferencesAndKeepsSecurityControls() {
        val manager = source("com/zfsn/visiodroidstudio/mcp/McpManagerScreen.kt")

        assertTrue(manager.contains("PreferenceLayout("))
        assertTrue(manager.contains("McpSectionCard("))
        assertTrue(manager.contains("PreferenceTemplate("))
        assertTrue(manager.contains("ExpressiveSwitch("))
        assertTrue(manager.contains("McpFeatureSettings.setLauncherEnabled"))
        assertTrue(manager.contains("McpFeatureSettings.setProjectMenuEnabled"))
        assertFalse(manager.contains("仅监听 127.0.0.1"))
        assertTrue(manager.contains("selectedProjectPath"))
        assertTrue(manager.contains("Icons.Outlined.Build"))
        assertTrue(manager.contains("contentDescription = \"可用工具\""))
        assertTrue(manager.contains("McpToolsDialog("))
        assertTrue(manager.contains("mcpToolDescription("))
        assertFalse(manager.contains("PreferenceGroup(heading = \"安全范围\")"))
        assertFalse(manager.contains("PreferenceGroup(heading = \"可用工具\")"))
        assertFalse(manager.contains("McpSectionTitle("))
    }

    @Test
    fun settingLeafComponentsNeverOwnPreferenceGroups() {
        val settings = source("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")
        listOf(
            "private fun SettingsSwitchCard(",
            "private fun SettingsInfoCard(",
            "private fun <T> SettingsRadioCard(",
            "private fun SettingsSliderCard("
        ).forEach { anchor ->
            val leaf = functionBlock(settings, anchor)
            assertFalse("Leaf component owns a PreferenceGroup: $anchor", leaf.contains("PreferenceGroup"))
            assertTrue(
                "Leaf component must render a shared preference primitive: $anchor",
                leaf.contains("PreferenceTemplate(") || leaf.contains("PreferenceSlider(")
            )
        }

        val switchLeaf = functionBlock(settings, "private fun SettingsSwitchCard(")
        assertTrue(switchLeaf.contains("ExpressiveSwitch(checked = checked, onCheckedChange = null, enabled = enabled)"))
        assertTrue(switchLeaf.contains("if (enabled) Modifier.clickable { onCheckedChange(!checked) } else Modifier"))
    }

    @Test
    fun settingsHomeUsesDirectRoundedEntriesAndPreservesRouteScrollState() {
        val settings = source("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")
        val preferences = source("com/zfsn/visiodroidstudio/ui/settings/XedPreferences.kt")

        assertTrue(preferences.contains("RoundedCornerShape(24.dp)"))
        assertFalse(preferences.contains("KeyboardArrowRight"))
        assertTrue(preferences.contains("maxLines = 1"))
        assertTrue(settings.contains("rememberSaveableStateHolder()"))
        assertTrue(settings.contains("SaveableStateProvider(route)"))
        assertTrue(settings.contains("if (route == \"all_backup\") backupScrollState else rememberScrollState()"))
        assertTrue(settings.contains("scrollState: LazyListState = rememberLazyListState()"))
        assertTrue(settings.contains("onClick = onOpenMcp"))
        assertTrue(settings.contains("onClick = onOpenAboutUs"))
        assertTrue(settings.contains("onClick = onOpenDonate"))
        assertFalse(settings.contains("title = \"项目与存储\""))
    }

    @Test
    fun keepAliveCannotBeEnabledWithoutOverlayPermission() {
        val settings = source("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")
        val page = functionBlock(settings, "private fun BackgroundKeepAliveSettingsPage(")

        assertTrue(page.contains("enabled = overlayAllowed"))
        assertTrue(settings.contains("if (overlayAllowed) it else false"))
    }

    @Test
    fun mcpLeafComponentsNeverOwnPreferenceGroups() {
        val manager = source("com/zfsn/visiodroidstudio/mcp/McpManagerScreen.kt")
        listOf(
            "private fun McpProjectOption(",
            "private fun McpConnectionCard(",
            "private fun McpStatusCard(",
            "private fun McpNoticeCard(",
            "private fun McpPreferenceRow("
        ).forEach { anchor ->
            val leaf = functionBlock(manager, anchor)
            assertFalse("MCP leaf owns a PreferenceGroup: $anchor", leaf.contains("PreferenceGroup"))
        }

        val preferenceLeaf = functionBlock(manager, "private fun McpPreferenceRow(")
        assertTrue(preferenceLeaf.contains("ExpressiveSwitch(checked = checked, onCheckedChange = null)"))
        assertTrue(manager.contains("PreferenceDivider()"))
        listOf("服务与项目", "入口设置").forEach { heading ->
            assertTrue(manager.contains("McpSectionCard(title = \"$heading\")"))
        }
    }
}
