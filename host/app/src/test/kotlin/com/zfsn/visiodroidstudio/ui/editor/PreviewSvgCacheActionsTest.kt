package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewSvgCacheActionsTest {
    @Test
    fun recordSvgCacheClearedAddsSystemLog() {
        val state = PreviewConsoleState()

        recordSvgCacheCleared(state)

        assertEquals(1, state.logs.size)
        assertEquals(PreviewConsoleLevel.SYSTEM, state.logs.first().level)
        assertEquals("已清理 SVG/WebView 缓存并刷新页面", state.logs.first().text)
    }
}
