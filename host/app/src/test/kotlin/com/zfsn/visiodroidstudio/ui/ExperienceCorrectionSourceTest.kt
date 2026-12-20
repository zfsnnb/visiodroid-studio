package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExperienceCorrectionSourceTest {
    private val projectRoot = requireNotNull(File(".").canonicalFile.parentFile)
    private fun source(path: String) = File(projectRoot, "app/src/main/kotlin/$path").readText()

    @Test
    fun settingsRoutesUseSharedFadeContent() {
        val main = source("com/zfsn/visiodroidstudio/MainActivity.kt")
        val settings = source("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")

        assertTrue(main.contains("transitionSpec = { VdsMotion.fadeContent }"))
        assertTrue(settings.contains("transitionSpec = { VdsMotion.fadeContent }"))
        assertFalse(main.contains("VdsMotion.settingsRouteContent("))
        assertFalse(settings.contains("VdsMotion.settingsRouteContent("))
    }

    @Test
    fun editorKeepsFivePrimaryActionsVisible() {
        val editor = source("com/zfsn/visiodroidstudio/ui/editor/EditorScreen.kt")
        val actionBlock = editor.substringAfter("actions = {").substringBefore("PluginContributionIconActions(")

        listOf("撤销", "重做", "预览", "保存", "终端").forEach {
            assertTrue(actionBlock.contains("contentDescription = \"$it\""))
        }
        assertFalse(actionBlock.contains("actionId !in"))
        assertFalse(actionBlock.contains("text = { Text(\"撤销\") }"))
        assertFalse(actionBlock.contains("text = { Text(\"重做\") }"))
        assertFalse(actionBlock.contains("text = { Text(\"保存\") }"))
    }

    @Test
    fun settingsCorrectionsAreWired() {
        val settings = source("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")
        val update = source("com/zfsn/visiodroidstudio/ui/screens/UpdateScreen.kt")

        assertTrue(settings.contains("VibrationEffect.createOneShot(24, amplitude)"))
        assertTrue(settings.contains("label = \"backup_master_border_width\""))
        assertTrue(settings.contains("inUse -> \"当前正在使用\""))
        assertTrue(settings.contains("actionDescription = fontFile?.let { \"删除字体\" }"))
        assertTrue(settings.contains("fontFile.absolutePath !in fontsInUse"))
        assertTrue(settings.contains("description = \"SDK、JDK 与构建工具\""))
        assertFalse(update.contains("Text(\"当前通道\""))
    }

    @Test
    fun terminalSettingsUseLocalRoutesAndContentResolver() {
        val terminalSettings = File(
            projectRoot,
            "features/terminal/src/main/java/com/rk/settings/terminal/SettingsTerminalScreen.kt",
        ).readText()
        val terminalFont = source("com/rk/settings/editor/VdsFontAdapter.kt")

        assertTrue(terminalSettings.contains("var localRoute by remember"))
        assertTrue(terminalSettings.contains("BackHandler(enabled = localRoute != null) { localRoute = null }"))
        assertTrue(terminalSettings.contains("contentResolver.openInputStream(uri)"))
        assertTrue(terminalFont.contains("terminalFonts.forEach"))
        assertTrue(terminalFont.contains("fontPicker.launch"))
    }

    @Test
    fun terminalEntryAndExtraKeysRemainCrashSafe() {
        val main = source("com/zfsn/visiodroidstudio/MainActivity.kt")
        // LSP 迁移后 BuiltinFileType 从 VdsFileAdapter.kt 独立到 BuiltinFileType.kt，
        // 采用上游完整定义（含 title/icon/markdownNames），供 com/rk/lsp/servers/* 复用。
        val builtinFileType = source("com/rk/file/BuiltinFileType.kt")
        val terminal = File(
            projectRoot,
            "features/terminal/src/main/java/com/rk/activities/terminal/Terminal.kt",
        ).readText()
        val extraKeys = File(
            projectRoot,
            "features/terminal/src/main/java/com/rk/settings/terminal/ExtraKeys.kt",
        ).readText()

        assertTrue(terminal.contains("class Terminal : ComponentActivity()"))
        assertFalse(terminal.contains("AppCompatActivity"))
        assertTrue(main.contains("currentScreen == AppScreen.TERMINAL_SETTINGS"))
        val jsonEntry = builtinFileType.substringAfter("    JSON(").substringBefore("    MARKDOWN(")
        assertTrue(jsonEntry.contains("\"json\""))
        assertTrue(jsonEntry.contains("textmateScope = \"source.json\""))
        assertFalse(extraKeys.contains("textmateScope!!"))
    }
}
