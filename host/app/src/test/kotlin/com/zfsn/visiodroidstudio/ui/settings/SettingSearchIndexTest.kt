package com.zfsn.visiodroidstudio.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingSearchIndexTest {
    @Test
    fun codeFormattingSearchOpensDedicatedPrettierPage() {
        val result = SettingSearchIndex.search("代码格式化").first()
        assertEquals("prettier", result.id)
        assertEquals(SettingDestination.SettingsRoute("all_prettier"), result.destination)
    }

    @Test
    fun keywordsAndEnglishNamesAreSearchable() {
        assertEquals("prettier", SettingSearchIndex.search("tabWidth").first().id)
        assertEquals("lsp", SettingSearchIndex.search("typescript").first().id)
        assertEquals("mcp", SettingSearchIndex.search("endpoint").first().id)
        assertTrue(SettingSearchIndex.search("不存在的功能").isEmpty())
    }
}
