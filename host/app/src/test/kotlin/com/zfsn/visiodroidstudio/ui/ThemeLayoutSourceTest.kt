package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeLayoutSourceTest {
    private val root = File(System.getProperty("user.dir"), "src/main/kotlin/com/zfsn/visiodroidstudio")

    @Test
    fun themePickerUsesSixEditorSchemesAndBalancedThreeColumnRows() {
        val colors = File(root, "ui/theme/Color.kt").readText()
        val settings = File(root, "ui/screens/SettingsScreen.kt").readText()

        assertFalse(colors.contains("key = \"solarized\""))
        assertTrue(settings.contains("schemes.chunked(3).forEach"))
        assertTrue(settings.contains("Modifier.weight(1f)"))
        assertFalse(
            settings.substringAfter("private fun SchemeSwatchGrid")
                .substringBefore("用户自定义配色 数据结构")
                .contains("FlowRow(")
        )
    }

    @Test
    fun sidebarHidesRuntimeSettingsEntry() {
        val sidebar = File(root, "ui/screens/ProjectListScreen.kt").readText()
        val sidebarMenu = sidebar.substringAfter("功能菜单列表").substringBefore("底部版本信息")

        assertFalse(sidebarMenu.contains("运行时设置"))
        assertFalse(sidebarMenu.contains("SidebarSectionHeader(title = \"运行时\")"))
    }
}
