package com.zfsn.visiodroidstudio.ui.screens

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchSectionSourceTest {
    private val source = File("src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/SettingsScreen.kt").readText()

    @Test
    fun settingsSearchUiAndNavigationAreConnected() {
        listOf(
            "contentDescription = \"搜索设置\"",
            "showSettingsSearch",
            "settingsSearchQuery",
            "SettingSearchIndex",
            "all_prettier",
            "highlightRequested",
            "prettier"
        ).forEach { requiredToken ->
            assertTrue("SettingsScreen misses $requiredToken", source.contains(requiredToken))
        }
    }

    @Test
    fun retainedSettingsSectionsKeepTheirOrderAndDirectNavigation() {
        val sectionTitles = listOf("主题", "外观与交互", "编辑器", "代码格式化", "语言服务器 (LSP)")
        val positions = sectionTitles.map { title ->
            source.indexOf("title = \"$title\"").also { position ->
                assertTrue("Missing settings section: $title", position >= 0)
            }
        }

        assertTrue("Settings sections changed order", positions.zipWithNext().all { (first, second) -> first < second })
        assertTrue(source.contains("onClick = onOpenMcp"))
        assertTrue(source.contains("onClick = onOpenAboutUs"))
        assertTrue(source.contains("onClick = onOpenDonate"))
        assertTrue(source.contains("onClick = { settingsRoute = \"all_prettier\" }"))
    }
}
