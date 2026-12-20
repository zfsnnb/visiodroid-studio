package com.zfsn.visiodroidstudio.mcp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpSessionGenerationTest {
    @Test
    fun onlyCurrentGenerationCanPublishOrStopSession() {
        val generation = McpSessionGeneration("session-b")

        assertFalse(generation.isCurrent("session-a"))
        assertTrue(generation.isCurrent("session-b"))
    }
}
