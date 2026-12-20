package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTerminalTextMateContractTest {
    private val projectRoot = File(requireNotNull(System.getProperty("user.dir"))).let { dir ->
        if (File(dir, "app/src/main").isDirectory) dir else requireNotNull(dir.parentFile)
    }

    private fun appSource(path: String) = File(projectRoot, "app/src/main/kotlin/$path").readText()
    private fun terminalSource(path: String) = File(projectRoot, "features/terminal/src/main/java/$path").readText()

    @Test
    fun confirmedSettingsAndTerminalPresentationIsPreserved() {
        val fontRow = appSource("com/zfsn/visiodroidstudio/ui/settings/VdsFontRow.kt")
        val settings = appSource("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")
        val environment = appSource("com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt")
        val preferenceList = appSource("com/rk/components/VdsTerminalComponents.kt")
        val terminalCheck = terminalSource("com/rk/settings/terminal/TerminalCheckScreen.kt")

        assertFalse(fontRow.contains("secondaryContainer"))
        assertTrue(fontRow.contains("RadioButton(selected = selected"))
        assertFalse(settings.contains("LocalBackupOverviewCard(enabled = backupMasterEnabled)"))
        assertFalse(environment.contains("TerminalRootfsCard()"))
        assertFalse(environment.contains("TerminalEnvironmentManagementCard()"))
        assertFalse(environment.contains("TerminalRootfsInstallService"))
        assertFalse(environment.contains("TerminalEnvironmentManagementService"))
        assertTrue(terminalCheck.contains("isExpandedScreen = true"))
        assertTrue(preferenceList.contains("LocalConfiguration.current.screenWidthDp"))
        assertTrue(preferenceList.contains("widthIn(min = dialogMinWidth, max = dialogMaxWidth)"))
        assertTrue(preferenceList.contains("padding(horizontal = 16.dp, vertical = 12.dp)"))
    }

    @Test
    fun extraKeysUsesToolbarActionsAndRealJsonTextMateLanguage() {
        val extraKeys = terminalSource("com/rk/settings/terminal/ExtraKeys.kt")
        val adapter = appSource("com/rk/editor/VdsEditorAdapter.kt")
        val manager = appSource("com/zfsn/visiodroidstudio/ui/editor/EditorLanguageManager.kt")

        assertTrue(extraKeys.contains("Icons.Outlined.Info"))
        assertTrue(extraKeys.contains("Icons.Outlined.RestartAlt"))
        assertTrue(extraKeys.contains("MaterialTheme.colorScheme.error"))
        assertTrue(extraKeys.contains("AlertDialog("))
        assertFalse(extraKeys.contains("ResetButton"))
        assertFalse(extraKeys.contains("secondaryContainer"))
        assertTrue(adapter.contains("EditorLanguageManager.applyLanguage(context, this, scope)"))
        assertFalse(adapter.contains("configureLanguage(scope: String) = Unit"))
        assertTrue(manager.contains("suspend fun applyLanguage(context: Context, editor: CodeEditor, scope: String)"))
        assertTrue(manager.contains("JSONObject(source).optString(\"scopeName\")"))
        assertTrue(manager.contains("readGrammarScopeName(file, grammarBytes)"))
        assertTrue(manager.contains("<key>\\s*scopeName\\s*</key>"))
        assertFalse(manager.contains("val scopeName = file.substringBefore(\".\")"))
    }

    @Test
    fun minimumJsonGrammarAndThemesAreBundled() {
        val assets = File(projectRoot, "app/src/main/assets/textmate")
        val languages = File(assets, "languages.json")
        val grammar = File(assets, "json/syntaxes/json.tmLanguage.json")
        val darkTheme = File(assets, "darcula.json")
        val lightTheme = File(assets, "quietlight.json")

        listOf(languages, grammar, darkTheme, lightTheme).forEach { file ->
            assertTrue("Missing TextMate asset: ${file.path}", file.isFile && file.length() > 0)
        }
        assertTrue(languages.readText().contains("source.json"))
        assertTrue(languages.readText().contains("json/syntaxes/json.tmLanguage.json"))
        assertTrue(grammar.readText().contains("\"scopeName\": \"source.json\""))
        assertTrue(grammar.readText().contains("punctuation.support.type.property-name.begin.json"))
        assertTrue(grammar.readText().contains("invalid.illegal.expected-dictionary-separator.json"))
    }
}
