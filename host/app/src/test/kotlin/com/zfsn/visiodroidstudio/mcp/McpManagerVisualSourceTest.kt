package com.zfsn.visiodroidstudio.mcp

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpManagerVisualSourceTest {
    private val source = File("src/main/kotlin/com/zfsn/visiodroidstudio/mcp/McpManagerScreen.kt").readText()

    @Test
    fun toolsMoveToTopBarDialogAndVisibleLoopbackNoticeIsRemoved() {
        assertTrue(source.contains("Icons.Outlined.Build"))
        assertTrue(source.contains("contentDescription = \"可用工具\""))
        assertTrue(source.contains("McpToolsDialog("))
        assertTrue(source.contains("McpToolRegistry.toolNames"))
        assertTrue(source.contains("McpToolRegistry.toolNames.size"))
        assertTrue(source.contains("mcpToolCategory("))
        assertTrue(source.contains("mcpToolDescription("))
        assertTrue(source.contains(".groupBy(::mcpToolCategory)"))
        assertTrue(source.contains("McpToolCategorySection("))
        assertFalse(source.contains("仅监听 127.0.0.1"))
        assertTrue(source.contains("selectedProjectPath"))
        assertFalse(source.contains("PreferenceGroup(heading = \"安全范围\")"))
        assertFalse(source.contains("PreferenceGroup(heading = \"可用工具\")"))
    }

    @Test
    fun managerUsesLargeCardsAndAccessibleActions() {
        assertTrue(source.contains("McpSectionCard(title = \"服务与项目\")"))
        assertTrue(source.contains("McpSectionCard(title = \"入口设置\")"))
        assertTrue(source.contains("shape = RoundedCornerShape(24.dp)"))
        assertTrue(source.contains("Modifier.heightIn(min = 48.dp)"))
        assertTrue(source.contains("McpCopyRow(\"Endpoint\""))
    }
}
