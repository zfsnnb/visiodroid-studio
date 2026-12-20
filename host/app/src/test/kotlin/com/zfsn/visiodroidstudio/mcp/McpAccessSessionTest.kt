package com.zfsn.visiodroidstudio.mcp

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Test

class McpAccessSessionTest {
    private val root = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    @Test
    fun legacyAccessSessionContainsNoCredentialOrTimeGate() {
        val source = File(
            root,
            "src/main/kotlin/com/zfsn/visiodroidstudio/mcp/McpAccessSession.kt"
        ).readText()

        assertFalse(source.contains("token", ignoreCase = true))
        assertFalse(source.contains("Authorization"))
        assertFalse(source.contains("Bearer"))
        assertFalse(source.contains("expires", ignoreCase = true))
    }
}
