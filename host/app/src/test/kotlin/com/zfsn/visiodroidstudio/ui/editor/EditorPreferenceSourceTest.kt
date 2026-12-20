package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorPreferenceSourceTest {
    private val root = File(System.getProperty("user.dir"), "src/main/kotlin/com/zfsn/visiodroidstudio")

    @Test
    fun autoOpenPreferenceUsesOneStoreAcrossSettingsAndCreation() {
        val store = root.resolve("ui/editor/EditorPreferenceStore.kt").readText()
        val dialogs = root.resolve("ui/editor/EditorDialogs.kt").readText()
        val editor = root.resolve("ui/editor/EditorScreen.kt").readText()
        val settings = root.resolve("ui/screens/SettingsScreen.kt").readText()

        assertTrue(store.contains("KEY_AUTO_OPEN_AFTER_CREATE"))
        assertTrue(dialogs.contains("EditorPreferenceStore.isAutoOpenAfterCreate(context)"))
        assertTrue(editor.contains("EditorPreferenceStore.setAutoOpenAfterCreate"))
        assertTrue(settings.contains("EditorPreferenceStore.setAutoOpenAfterCreate"))
        assertFalse(dialogs.contains("saveAutoOpenFile"))
        assertFalse(dialogs.contains("text = \"创建后自动打开\""))
    }

    @Test
    fun editorPreferencesExposeSaveAndDisplayControlsInBothSurfaces() {
        val editor = root.resolve("ui/editor/EditorScreen.kt").readText()
        val settings = root.resolve("ui/screens/SettingsScreen.kt").readText()

        listOf(
            "pref_auto_save",
            "pref_auto_save_delay",
            "pref_save_success_tip",
            "pref_indent_guides",
            "pref_minimap"
        ).forEach { key ->
            assertTrue("Editor is missing $key", editor.contains(key))
            assertTrue("Settings is missing $key", settings.contains(key))
        }
        assertTrue(editor.contains("valueRange = 1f..10f"))
        assertTrue(settings.contains("valueRange = 1f..10f"))
        assertTrue(editor.contains("saveFile(file, showToast = saveSuccessTipEnabled)"))
    }

    @Test
    fun editorBindsSupportedSoraDisplayPreferencesAndRemovesImeToolbarPreference() {
        val editor = root.resolve("ui/editor/EditorScreen.kt").readText()
        val settings = root.resolve("ui/screens/SettingsScreen.kt").readText()
        val defaults = root.resolve("ui/screens/SettingsDefaults.kt").readText()

        assertTrue(editor.contains("editor.setBlockLineEnabled(snapshot.indentGuides)"))
        assertTrue(editor.contains("editor.props.showMinimap = snapshot.showMinimap"))
        assertTrue(editor.contains("EditorColorScheme.MINIMAP_BACKGROUND"))
        assertTrue(editor.contains("EditorColorScheme.MINIMAP_VIEWPORT"))
        assertTrue(editor.contains("EditorColorScheme.MINIMAP_VIEWPORT_BORDER"))
        assertFalse(editor.contains("editor.setBlockLineEnabled(true)"))
        assertFalse(editor.contains("pref_hide_toolbar_on_ime"))
        assertFalse(settings.contains("pref_hide_toolbar_on_ime"))
        assertFalse(defaults.contains("pref_hide_toolbar_on_ime"))
        assertFalse(editor.contains("WindowInsets.isImeVisible"))
        assertFalse(editor.contains("editorInstance?.hasFocus()"))
    }

    @Test
    fun editorPreferencesAreResettableAndBundledFontsAreDefaults() {
        val defaults = root.resolve("ui/screens/SettingsDefaults.kt").readText()

        listOf(
            "pref_auto_save",
            "pref_auto_save_delay",
            "pref_save_success_tip",
            "pref_indent_guides",
            "pref_minimap"
        ).forEach { key -> assertTrue("Defaults is missing $key", defaults.contains("\"$key\" to")) }
        assertTrue(defaults.contains("EDITOR_FONT_KEY = \"assets:fonts/Outfit-Regular.ttf\""))
        assertTrue(defaults.contains("GLOBAL_FONT_KEY = \"assets:fonts/Outfit-Regular.ttf\""))
        val theme = root.resolve("ui/theme/Theme.kt").readText()
        assertTrue(theme.contains("globalFontKey  by mutableStateOf(SettingsDefaults.GLOBAL_FONT_KEY)"))
        assertTrue(theme.contains("globalFontKey = SettingsDefaults.GLOBAL_FONT_KEY"))
    }
}
