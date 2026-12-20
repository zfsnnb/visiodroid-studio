package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsEditorVisualContractSourceTest {
    private val root = File(System.getProperty("user.dir"), "src/main/kotlin/com/zfsn/visiodroidstudio")

    @Test
    fun themePageUsesPlainFontListAndSharedFontRows() {
        val settings = root.resolve("ui/screens/SettingsScreen.kt").readText()

        listOf(
            "VdsThemeCombinationCard(title = \"配色方案\"",
            "VdsThemeCombinationCard(title = \"应用主题\"",
            "VdsThemePlainSection(title = \"字体\"",
            "ThemeChoiceSegment(",
            "SchemeSwatchGrid(",
            "VdsFontRow("
        ).forEach { contract -> assertTrue("Missing theme contract: $contract", settings.contains(contract)) }
        assertFalse(settings.contains("Aa 代码 123"))
        assertFalse(settings.contains("previewText ="))
        assertTrue(settings.contains("actionEnabled = !inUse"))
        val fontRow = root.resolve("ui/settings/VdsFontRow.kt").readText()
        assertTrue(fontRow.contains("enabled = actionEnabled"))
        assertFalse(fontRow.contains("val rowShape = RoundedCornerShape(12.dp)"))
        assertFalse(fontRow.contains("secondaryContainer"))
        assertTrue(fontRow.contains("containerColor = Color.Transparent"))
        assertTrue(settings.contains("pendingFontDelete = fontFile"))
        val plainFontSection = settings.substringAfter("private fun VdsThemePlainSection(")
            .substringBefore("private fun LocalBackupOverviewCard(")
        assertFalse(plainFontSection.contains("Surface("))
        assertFalse(plainFontSection.contains("BorderStroke"))
        assertFalse(plainFontSection.contains("RoundedCornerShape"))

        val themeChoices = settings.substringAfter("private fun <T> ThemeChoiceSegment(")
            .substringBefore("private fun <T> ThemeFontSelector(")
        assertTrue(themeChoices.contains("val optionShape = RoundedCornerShape(12.dp)"))
        assertTrue(themeChoices.indexOf(".clip(optionShape)") < themeChoices.indexOf(".clickable { onSelected(option) }"))
    }

    @Test
    fun backupMasterUsesTransparentContentAndSharedVisibilityMotion() {
        val settings = root.resolve("ui/screens/SettingsScreen.kt").readText()

        assertTrue(settings.contains("colors = ListItemDefaults.colors(containerColor = Color.Transparent)"))
        assertTrue(settings.contains("private val BackupExpandEnter"))
        assertTrue(settings.contains("private val BackupExpandExit"))
        assertTrue(settings.contains("enter = BackupExpandEnter"))
        assertTrue(settings.contains("exit = BackupExpandExit"))
        val overviewCard = settings.substringAfter("private fun LocalBackupOverviewCard(")
            .substringBefore("private fun LocalBackupGroupCard(")
        assertFalse(overviewCard.contains("animateContentSize"))
        val overview = settings.substringAfter("private fun LocalBackupOverviewCard(")
            .substringBefore("private fun LocalBackupGroupCard(")
        assertFalse(overview.contains("Surface("))
        assertFalse(overview.contains("RoundedCornerShape"))
        assertFalse(overview.contains("background("))
        assertFalse(overview.contains("shadowElevation"))
        assertFalse(overview.contains("BorderStroke"))
        val groupCard = settings.substringAfter("private fun LocalBackupGroupCard(")
            .substringBefore("private fun formatBackupSize(")
        assertFalse(groupCard.contains("Surface("))
        val backupPath = settings.substringAfter("\"备份路径\"").substringBefore("PreferenceGroupHeading(\"历史备份\")")
        assertTrue(backupPath.contains("enter = BackupExpandEnter"))
        assertTrue(backupPath.contains("exit = BackupExpandExit"))
    }

    @Test
    fun editorTopBarOrderAndTouchTargetsMatchContract() {
        val editor = root.resolve("ui/editor/EditorScreen.kt").readText()
        val topBar = editor.substringAfter("title = {},").substringBefore("DropdownMenu(")

        val orderedDescriptions = listOf("菜单", "终端", "撤销", "重做", "预览", "保存", "更多")
        val positions = orderedDescriptions.map { description ->
            topBar.indexOf("contentDescription = \"$description\"").also {
                assertTrue("Missing top action: $description", it >= 0)
            }
        }
        assertTrue("Top actions are out of order", positions.zipWithNext().all { (left, right) -> left < right })
        assertFalse(topBar.contains("Modifier.size(40.dp)"))
        assertTrue(topBar.contains("Modifier.size(48.dp)"))
        assertTrue(topBar.contains("Modifier.size(24.dp)"))
    }

    @Test
    fun editorFontSizeMatchesSoraRangeAndPersistsAfterGestureEnd() {
        val defaults = root.resolve("ui/screens/SettingsDefaults.kt").readText()
        val editor = root.resolve("ui/editor/EditorScreen.kt").readText()

        assertTrue(defaults.contains("EDITOR_FONT_SIZE_MIN = 6f"))
        assertTrue(defaults.contains("EDITOR_FONT_SIZE_MAX = 26f"))
        assertTrue(editor.contains("setScaleTextSizes("))
        assertTrue(editor.contains("setOnTouchListener"))
        assertTrue(editor.contains("MotionEvent.ACTION_UP"))
        assertTrue(editor.contains("syncEditorFontSizeFromInstance"))
    }
}
