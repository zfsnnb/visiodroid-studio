package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Task5SettingsMenuSourceTest {
    private val root = File(System.getProperty("user.dir"), "src/main/kotlin/com/zfsn/visiodroidstudio")
    private val projectRoot = requireNotNull(File(".").canonicalFile.parentFile)

    private fun source(path: String) = root.resolve(path).readText()

    private fun block(text: String, start: String, end: String): String =
        text.substringAfter(start).substringBefore(end)

    @Test
    fun settingsHomeUsesFlatBlueIconsAndDirectPrimaryDestinations() {
        val settings = source("ui/screens/SettingsScreen.kt")
        val preferences = source("ui/settings/XedPreferences.kt")
        val home = block(settings, "else -> com.zfsn.visiodroidstudio.ui.settings.PreferenceLayout(", "// 私有通用组件")

        listOf("主题", "外观与交互", "编辑器", "编译环境", "终端", "后台与保活", "MCP", "本地备份").forEach {
            assertTrue("首页缺少分类：$it", home.contains("title = \"$it\""))
        }
        assertTrue(home.contains("description = \"明暗、配色与字体\""))
        assertTrue(home.contains("description = \"代码与编辑习惯\""))
        assertTrue(home.contains("onClick = onOpenTerminalSettings"))
        assertTrue(home.contains("onClick = onOpenBackground"))
        assertFalse(home.contains("title = \"构建与运行时\""))
        assertFalse(settings.contains("\"all_build\" ->"))
        assertFalse(preferences.contains("KeyboardArrowRight"))
        assertFalse(preferences.contains("endWidget ="))
        assertTrue(preferences.contains("icon,\n                    contentDescription = null,\n                    tint = MaterialTheme.colorScheme.primary"))
    }

    @Test
    fun terminalAndBuildEnvironmentAreIndependentDestinations() {
        val main = source("MainActivity.kt")
        val buildEnvironment = source("ui/screens/TerminalEnvironmentScreen.kt")
        val terminal = File(
            projectRoot,
            "features/terminal/src/main/java/com/rk/settings/terminal/SettingsTerminalScreen.kt",
        ).readText()

        assertTrue(main.contains("AppScreen.TERMINAL_SETTINGS"))
        assertTrue(main.contains("SettingsTerminalScreen(onBack = { currentScreen = AppScreen.SETTINGS })"))
        assertTrue(terminal.contains("fun SettingsTerminalScreen("))
        assertTrue(terminal.contains("onBack: (() -> Unit)? = null"))
        listOf("RootFS", "TerminalRootfs", "终端环境备份与维护").forEach {
            assertTrue("编译环境缺少基线终端维护入口：$it", buildEnvironment.contains(it))
        }
    }

    @Test
    fun externalSettingsDestinationsUseSharedFadeMotion() {
        val main = source("MainActivity.kt")
        assertTrue(main.contains("targetState = currentScreen,\n                transitionSpec = { VdsMotion.fadeContent }"))
        assertFalse(main.contains("VdsMotion.settingsRouteContent("))
    }

    @Test
    fun themeOwnsFontsWhileAppearanceAndEditorDoNotDuplicateThem() {
        val settings = source("ui/screens/SettingsScreen.kt")
        val theme = block(settings, "\"all_theme\" ->", "\"all_appearance\" ->")
        val appearance = block(settings, "\"all_appearance\" ->", "\"all_editor\" ->")
        val editor = block(settings, "\"all_editor\" ->", "\"all_mcp\" ->")

        listOf("应用主题", "ColorSchemeSection(", "字体", "导入字体", "应用范围").forEach {
            assertTrue("主题页缺少：$it", theme.contains(it))
        }
        listOf("ThemeModeSelector(", "ColorSchemeSection(", "VdsFontRow(", "ThemeFontScopeSelector(").forEach {
            assertTrue("主题页缺少专用选择层级：$it", theme.contains(it))
        }
        assertTrue(theme.contains("SettingsDefaults.GLOBAL_FONT_KEY"))
        assertFalse(appearance.contains("ColorSchemeSection("))
        assertFalse(appearance.contains("字体"))
        assertFalse(editor.contains("字体设置"))
        assertFalse(editor.contains("导入字体"))
        assertTrue(editor.contains("编辑器主题"))
        assertTrue(editor.contains("字体大小"))
        assertFalse(settings.contains("SimpleSettingsDetailPage("))
        assertFalse(settings.contains("SettingsEntryPage("))
    }

    @Test
    fun sharedSliderLayoutAndFontBoundsAreUsedEverywhere() {
        val defaults = source("ui/screens/SettingsDefaults.kt")
        val settings = source("ui/screens/SettingsScreen.kt")
        val editor = source("ui/editor/EditorScreen.kt")
        val preferences = source("ui/settings/XedPreferences.kt")

        assertTrue(defaults.contains("EDITOR_FONT_SIZE_MIN = 6f"))
        assertTrue(defaults.contains("EDITOR_FONT_SIZE_MAX = 26f"))
        assertTrue(preferences.contains("fun PreferenceSlider("))
        assertTrue(preferences.contains("modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp)"))
        assertTrue(settings.contains("PreferenceSlider("))
        assertTrue(editor.contains("PreferenceSlider("))
        assertTrue(settings.contains("enabled = editorAutoSave"))
        assertTrue(editor.contains("enabled = autoSaveEnabled"))
        assertTrue(settings.contains("SettingsDefaults.EDITOR_FONT_SIZE_MIN..SettingsDefaults.EDITOR_FONT_SIZE_MAX"))
        assertTrue(editor.contains("SettingsDefaults.EDITOR_FONT_SIZE_MIN..SettingsDefaults.EDITOR_FONT_SIZE_MAX"))
    }

    @Test
    fun localBackupFileTreeAndMcpUseTask5Structures() {
        val settings = source("ui/screens/SettingsScreen.kt")
        val fileTree = source("ui/editor/EditorFileTree.kt")
        val mcp = source("mcp/McpManagerScreen.kt")
        val sheet = block(fileTree, "private fun FileTreeSettingsSheet(", "// ── 多选批量删除确认对话框")

        assertTrue(settings.contains("LocalBackupOverviewCard("))
        assertTrue(settings.contains("LocalBackupGroupCard("))
        assertTrue(settings.contains(".navigationBarsPadding()"))
        assertTrue(settings.contains(".padding(bottom = 24.dp)"))
        assertEquals(1, Regex("\\bSurface\\(").findAll(sheet).count())
        assertTrue(sheet.contains("HorizontalDivider("))
        assertFalse(mcp.contains("仅监听 127.0.0.1"))
        assertTrue(mcp.contains(".navigationBarsPadding()"))
        assertTrue(mcp.contains(".padding(bottom = 24.dp)"))
    }

    @Test
    fun editorAndStartupUseOutfitDefaultsAndSharedFontBounds() {
        val editor = source("ui/editor/EditorScreen.kt")
        val main = source("MainActivity.kt")

        assertTrue(editor.contains("prefs.getString(\"pref_editor_font\", SettingsDefaults.EDITOR_FONT_KEY)"))
        assertTrue(editor.contains("loadTypefaceForKey(context, snapshot.selectedFont)"))
        assertTrue(main.contains("SettingsDefaults.EDITOR_FONT_SIZE_MIN"))
        assertTrue(main.contains("SettingsDefaults.EDITOR_FONT_SIZE_MAX"))
        assertFalse(main.contains("AppThemeState.editorFontSize  = settingsPrefs.getFloat(\"pref_font_size\", SettingsDefaults.EDITOR_FONT_SIZE)\n"))
    }

    @Test
    fun correctedAppearanceRemovesPreviewWidthAndRestoresHapticStrength() {
        val settings = source("ui/screens/SettingsScreen.kt")
        val defaults = source("ui/screens/SettingsDefaults.kt")
        val preview = source("ui/editor/PreviewScreen.kt")

        listOf(settings, defaults, preview).forEach { assertFalse(it.contains("pref_preview_status_width_dp")) }
        assertTrue(settings.contains("valueRange = 0.1f..1f"))
        assertTrue(settings.contains("saveFloat(\"haptic_strength\""))
        assertTrue(settings.contains("Outfit Regular（默认）"))
        assertTrue(settings.contains("目录展开与收起动画"))
    }

    @Test
    fun backupRestoresEventControlsHistoryAndSingleLayerSections() {
        val settings = source("ui/screens/SettingsScreen.kt")
        val backup = block(settings, "\"all_backup\" ->", "else -> com.zfsn.visiodroidstudio.ui.settings.PreferenceLayout(")

        listOf(
            "BackupManager.isBackupOnCreateEnabled(context)",
            "BackupManager.setBackupOnCreateEnabled(context",
            "BackupManager.isBackupOnRenameEnabled(context)",
            "BackupManager.setBackupOnRenameEnabled(context",
            "BackupManager.listBackups(context)",
            "BackupManager.deleteBackup(",
            "刷新备份列表",
            "删除备份？",
        ).forEach { assertTrue("备份页缺少：$it", settings.contains(it)) }
        assertFalse(backup.contains("PreferenceGroup(heading = \"备份概览\")"))
        assertTrue(backup.contains("PreferenceGroupHeading(\"备份概览\")"))
    }

    @Test
    fun cloudBackupReturnPreservesSaveableBackupRoute() {
        val settings = source("ui/screens/SettingsScreen.kt")
        val main = source("MainActivity.kt")

        assertTrue(main.contains("var settingsRoute by rememberSaveable"))
        assertTrue(main.contains("var currentScreen by rememberSaveable"))
        assertTrue(main.contains("var cloudBackupReturnScreen by rememberSaveable"))
        assertTrue(main.contains("val settingsBackupScrollState = rememberScrollState()"))
        assertTrue(main.contains("backupScrollState = settingsBackupScrollState"))
        assertTrue(main.contains("settingsRoute = \"all_backup\""))
        assertTrue(main.contains("initialRoute = settingsRoute"))
        assertTrue(main.contains("onRouteChange = { settingsRoute = it }"))
        assertTrue(settings.contains("initialRoute: String"))
        assertTrue(settings.contains("onRouteChange: (String) -> Unit"))
        assertTrue(settings.contains("if (route == \"all_backup\") backupScrollState else rememberScrollState()"))
        assertFalse(settings.contains("var settingsRoute by remember { mutableStateOf(\"all\") }"))
    }

    @Test
    fun fileTreeCompactAndLoadAnimationAreWiredAndPersisted() {
        val editor = source("ui/editor/EditorScreen.kt")
        val tree = source("ui/editor/EditorFileTree.kt")

        listOf("pref_tree_compact_folders", "pref_tree_load_animation").forEach { key ->
            assertTrue("编辑器缺少读取：$key", editor.contains("prefs.getBoolean(\"$key\""))
            assertTrue("编辑器缺少保存：$key", editor.contains("saveBoolean(\"$key\""))
        }
        assertTrue(editor.contains("treeCompactFolders = treeCompactFolders"))
        assertTrue(editor.contains("treeLoadAnimation = treeLoadAnimation"))
        assertTrue(tree.contains("treeLoadAnimation: Boolean"))
        assertTrue(tree.contains("loadAnimation = treeLoadAnimation"))
    }

    @Test
    fun themeFontScopeControlsOnlySelectedPreference() {
        val settings = source("ui/screens/SettingsScreen.kt")
        val theme = block(settings, "\"all_theme\" ->", "\"all_appearance\" ->")

        assertTrue(theme.contains("options = listOf(\"editor\", \"global\", \"all\")"))
        assertTrue(theme.contains("selected = fontScope"))
        assertTrue(settings.contains("if (fontScope == \"global\") \"pref_global_font\" else \"pref_editor_font\""))
        assertTrue(theme.contains("when (fontScope)"))
        assertTrue(theme.contains("\"editor\" -> saveString(\"pref_editor_font\", key)"))
        assertTrue(theme.contains("\"global\" ->"))
        assertTrue(theme.contains("\"all\" ->"))
    }

    @Test
    fun fontImportReportsOnlyValidatedNonEmptyCopies() {
        val settings = source("ui/screens/SettingsScreen.kt")

        assertTrue(settings.contains("openInputStream(uri) ?: error("))
        assertTrue(settings.contains("dest.length() > 0L"))
        assertTrue(settings.contains("dest.delete()"))
        assertTrue(settings.indexOf("dest.length() > 0L") < settings.indexOf("已导入："))
    }

    @Test
    fun unreachableSettingsRoutesAndDuplicateCardsAreRemoved() {
        val settings = source("ui/screens/SettingsScreen.kt")

        assertFalse(settings.contains("\"background\" ->"))
        assertEquals(1, Regex("private fun SettingsCategoryCard\\(").findAll(settings).count())
        assertFalse(settings.contains("private fun OverviewSettingsItem("))
    }

    @Test
    fun adSupportKeepsSupportStatsWithoutPointsReward() {
        val settings = source("ui/screens/SettingsScreen.kt")

        assertTrue(settings.contains("观看广告可增加"))
        assertFalse(settings.contains("观看广告可获得积分"))
        assertFalse(settings.contains("redeemAdRewardChallenge"))
        assertTrue(settings.contains("感谢支持，本次已计入支持统计"))
    }
}
