package com.zfsn.visiodroidstudio.ui

import com.zfsn.visiodroidstudio.ui.theme.ThemeMode
import com.zfsn.visiodroidstudio.ui.theme.effectiveAppDark
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.zfsn.visiodroidstudio.TestLayout

class ThemePolicyDonateContractTest {
    private val moduleRoot = File(System.getProperty("user.dir") ?: ".").let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val repositoryRoot = moduleRoot.parentFile!!.parentFile!!.parentFile!!

    private fun mainSource(path: String) = File(moduleRoot, "src/main/kotlin/$path").readText()

    @Test
    fun appThemeModesResolveAgainstSystemMode() {
        assertEquals(false, ThemeMode.SYSTEM.effectiveAppDark(false))
        assertEquals(true, ThemeMode.SYSTEM.effectiveAppDark(true))
        assertEquals(false, ThemeMode.LIGHT.effectiveAppDark(true))
        assertEquals(true, ThemeMode.DARK.effectiveAppDark(false))
    }

    @Test
    fun privacyPolicyUsesThirdEditionAndRestoredSectionOrder() {
        val source = mainSource("com/zfsn/visiodroidstudio/PrivacyPolicyScreen.kt")

        assertTrue(source.contains("版本 3.0"))
        assertFalse(source.contains("版本 12 -> 13"))
        assertFalse(source.contains("版本 13"))
        assertTrue(source.indexOf("十二、AI 协作开发与劳动价值") < source.indexOf("十三、联系我们与反馈渠道"))
        assertTrue(source.contains("广告 SDK"))
        assertTrue(source.contains("广告展示"))
        assertFalse(mainSource("com/zfsn/visiodroidstudio/ui/screens/DonateScreen.kt").contains("无广告"))
    }

    @Test
    fun appAndEditorThemesExposeThreeModesAndLegacyMigration() {
        val theme = mainSource("com/zfsn/visiodroidstudio/ui/theme/Theme.kt")
        val main = mainSource("com/zfsn/visiodroidstudio/MainActivity.kt")
        val defaults = mainSource("com/zfsn/visiodroidstudio/ui/screens/SettingsDefaults.kt")
        val settings = mainSource("com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt")
        val editor = mainSource("com/zfsn/visiodroidstudio/ui/editor/EditorScreen.kt")

        listOf("SYSTEM", "LIGHT", "DARK", "effectiveAppDark").forEach { assertTrue(theme.contains(it)) }
        assertTrue(main.contains("force_dark_mode"))
        assertTrue(main.contains("app_theme_mode"))
        assertTrue(main.contains("ThemeMode.DARK"))
        assertTrue(defaults.contains("APP_THEME_MODE = ThemeMode.SYSTEM"))
        assertTrue(defaults.contains("EDITOR_THEME = \"FOLLOW_APP\""))
        assertTrue(main.contains("\"Default\" -> \"FOLLOW_APP\""))
        assertTrue(main.contains("\"Darcula\" -> \"DARCULA\""))
        listOf("跟随系统", "浅色", "深色").forEach { assertTrue(settings.contains(it)) }
        listOf("FOLLOW_APP", "LIGHT", "DARCULA").forEach {
            assertTrue(settings.contains(it))
            assertTrue(editor.contains(it))
        }
        assertTrue(editor.contains("effectiveAppDark"))
    }

    @Test
    fun allThemeBridgesReturnNewFieldsAndKeepLegacyFields() {
        val bridgePaths = listOf(
            File(moduleRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/AndroidBridgeUI.kt"),
            File(moduleRoot, "src/main/assets/shell-source/app/src/main/kotlin/com/example/mycompose/shell/AndroidBridgeUI.kt"),
            TestLayout.resolve("standalone-shell/shell-source-standalone/shell/app/src/main/kotlin/com/example/mycompose/shell/AndroidBridgeUI.kt")
        )

        bridgePaths.forEach { file ->
            val source = file.readText()
            listOf("systemMode", "appMode", "effectiveMode", "isDarkMode", "uiMode").forEach {
                assertTrue("${file.path} missing $it", source.contains(it))
            }
        }
    }

    @Test
    fun donateListIncludesXining() {
        val source = mainSource("com/zfsn/visiodroidstudio/ui/screens/DonateScreen.kt")

        listOf("熙宁", "1348013605", "🈚️", "¥10", "2026-07-22").forEach {
            assertTrue("missing donor field: $it", source.contains(it))
        }
    }
}
