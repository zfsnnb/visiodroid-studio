package com.zfsn.visiodroidstudio.mcp

import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class McpToolRegistryTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun exposesExactlyApprovedToolsAndRequiredFields() {
        val server = Server(
            serverInfo = Implementation("registry-test", "1.0.0"),
            options = ServerOptions(
                capabilities = ServerCapabilities(tools = ServerCapabilities.Tools(listChanged = false))
            )
        )
        val workspace = McpProjectWorkspace(temp.newFolder("project"))

        McpToolRegistry.register(server, workspace)

        assertEquals(
            setOf(
                "project_info",
                "list_files",
                "read_file",
                "write_file",
                "create_directory",
                "move_path",
                "search_text",
                "file_info",
                "apply_patch",
                "list_project_diagnostics",
                "list_directory",
                "search_paths",
                "read_files",
                "file_hash",
                "text_stats",
                "directory_tree",
                "project_config_summary",
                "copy_file",
                "batch_patch",
                "create_directories",
                "write_template",
                "read_file_head_tail",
                "read_file_range",
                "compare_files",
                "list_recent_files",
                "search_definitions",
                "read_json",
                "write_json",
                "batch_read_ranges",
                "project_dependency_summary",
                "replace_text",
                "delete_path"
            ),
            McpToolRegistry.toolNames
        )
        assertEquals(setOf("path"), McpToolRegistry.requiredFields.getValue("read_file"))
        assertEquals(setOf("path", "content"), McpToolRegistry.requiredFields.getValue("write_file"))
        assertEquals(
            setOf("path", "context", "replacement", "expectedVersion"),
            McpToolRegistry.requiredFields.getValue("apply_patch")
        )
        assertEquals(setOf("source", "destination"), McpToolRegistry.requiredFields.getValue("move_path"))
        assertTrue(McpToolRegistry.inputFields.getValue("list_files").containsAll(setOf("path", "depth", "maxResults")))
        assertTrue(McpToolRegistry.inputFields.getValue("read_file").containsAll(setOf("path", "startLine", "endLine")))
        assertTrue(McpToolRegistry.inputFields.getValue("search_text").containsAll(setOf("query", "path", "glob", "maxResults")))
        assertEquals(32, McpToolRegistry.toolNames.size)
        assertEquals(setOf("paths"), McpToolRegistry.requiredFields.getValue("read_files"))
        assertEquals(setOf("source", "destination"), McpToolRegistry.requiredFields.getValue("copy_file"))
        assertEquals(setOf("patches"), McpToolRegistry.requiredFields.getValue("batch_patch"))
        assertEquals(setOf("paths"), McpToolRegistry.requiredFields.getValue("create_directories"))
        assertEquals(setOf("path", "template", "variables"), McpToolRegistry.requiredFields.getValue("write_template"))
        assertEquals(setOf("path", "headLines", "tailLines"), McpToolRegistry.requiredFields.getValue("read_file_head_tail"))
        assertEquals(setOf("path", "startLine", "endLine"), McpToolRegistry.requiredFields.getValue("read_file_range"))
        assertEquals(setOf("leftPath", "rightPath"), McpToolRegistry.requiredFields.getValue("compare_files"))
        assertEquals(setOf("path", "value"), McpToolRegistry.requiredFields.getValue("write_json"))
        assertEquals(setOf("ranges"), McpToolRegistry.requiredFields.getValue("batch_read_ranges"))
        assertEquals(setOf("path"), McpToolRegistry.requiredFields.getValue("delete_path"))
        assertTrue(McpToolRegistry.inputFields.getValue("delete_path").containsAll(setOf("path", "recursive", "expectedVersion")))
        assertEquals(setOf("path", "oldText", "newText", "expectedVersion"), McpToolRegistry.requiredFields.getValue("replace_text"))
    }

    @Test
    fun sanitizesUnexpectedIoFailuresAndPropagatesCancellation() {
        val leakedPath = temp.newFolder("private-root").absolutePath

        val result = McpToolRegistry.toolCall {
            throw IOException("failed at $leakedPath")
        }
        val error = Json.parseToJsonElement((result.content.single() as TextContent).text).jsonObject

        assertEquals(true, result.isError)
        assertEquals("internal_error", error.getValue("code").jsonPrimitive.content)
        assertEquals("操作失败", error.getValue("message").jsonPrimitive.content)
        assertFalse((result.content.single() as TextContent).text.contains(leakedPath))
        assertThrows(CancellationException::class.java) {
            McpToolRegistry.toolCall { throw CancellationException("cancelled") }
        }
    }
}
