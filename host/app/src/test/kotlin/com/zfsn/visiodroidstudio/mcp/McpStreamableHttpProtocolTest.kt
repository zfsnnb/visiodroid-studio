package com.zfsn.visiodroidstudio.mcp

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO as ClientCIO
import io.ktor.client.plugins.sse.SSE
import io.ktor.client.request.accept
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.cio.CIO as ServerCIO
import io.ktor.server.engine.embeddedServer
import io.modelcontextprotocol.kotlin.sdk.client.Client
import io.modelcontextprotocol.kotlin.sdk.client.StreamableHttpClientTransport
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.mcpStreamableHttp
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.time.Duration.Companion.seconds

class McpStreamableHttpProtocolTest {
    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun officialClientCompletesStreamableHttpLifecycle() = runBlocking {
        withTimeout(30.seconds) {
        val mcpServer = Server(
            serverInfo = Implementation("protocol-test-server", "1.0.0"),
            options = ServerOptions(
                capabilities = ServerCapabilities(
                    tools = ServerCapabilities.Tools(listChanged = false)
                )
            )
        ).apply {
            addTool(name = "project_info", description = "Returns the authorized project") {
                CallToolResult(content = listOf(TextContent("authorized-project")))
            }
        }
        val engine = embeddedServer(ServerCIO, host = "127.0.0.1", port = 0) {
            installStrictMcpToolSchemas()
            mcpStreamableHttp(path = "/mcp") { mcpServer }
        }
        val httpClient = HttpClient(ClientCIO) { install(SSE) }
        val client = Client(Implementation("protocol-test-client", "1.0.0"))
        var transport: StreamableHttpClientTransport? = null

        try {
            engine.start(wait = false)
            val port = engine.engine.resolvedConnectors().single().port
            transport = StreamableHttpClientTransport(
                httpClient,
                "http://127.0.0.1:$port/mcp"
            )

            client.connect(transport)

            assertNotNull(transport.sessionId)
            assertEquals("protocol-test-server", client.serverVersion?.name)
            assertEquals(setOf("project_info"), client.listTools().tools.map { it.name }.toSet())
            val result = client.callTool("project_info", emptyMap())
            assertEquals("authorized-project", (result.content.single() as TextContent).text)
            val terminatedSessionId = requireNotNull(transport.sessionId)
            transport.terminateSession()
            assertEquals(null, transport.sessionId)

            val staleSessionResponse = httpClient.post("http://127.0.0.1:$port/mcp") {
                header("Mcp-Session-Id", terminatedSessionId)
                accept(ContentType.Application.Json)
                contentType(ContentType.Application.Json)
                setBody("""{"jsonrpc":"2.0","id":2,"method":"ping"}""")
            }
            assertEquals(HttpStatusCode.NotFound, staleSessionResponse.status)
        } finally {
            runCatching { client.close() }
            runCatching { transport?.close() }
            runCatching { httpClient.close() }
            runCatching { engine.stop(500, 1_500) }
        }
        }
    }

    @Test
    fun officialClientListsAllDevelopmentToolsAndGetsToolErrorsForWrongJsonTypes() = runBlocking {
        withTimeout(30.seconds) {
            val project = temp.newFolder("strict-types-project")
            File(project, "file.txt").writeText("content")
            val mcpServer = Server(
                serverInfo = Implementation("strict-types-server", "1.0.0"),
                options = ServerOptions(capabilities = ServerCapabilities(tools = ServerCapabilities.Tools(false)))
            ).also { McpToolRegistry.register(it, McpProjectWorkspace(project)) }
            val engine = embeddedServer(ServerCIO, host = "127.0.0.1", port = 0) {
                installStrictMcpToolSchemas()
                mcpStreamableHttp(path = "/mcp") { mcpServer }
            }
            val httpClient = HttpClient(ClientCIO) { install(SSE) }
            val client = Client(Implementation("strict-types-client", "1.0.0"))
            var transport: StreamableHttpClientTransport? = null

            try {
                engine.start(wait = false)
                val port = engine.engine.resolvedConnectors().single().port
                transport = StreamableHttpClientTransport(httpClient, "http://127.0.0.1:$port/mcp")
                client.connect(transport)

                val tools = client.listTools().tools
                assertEquals(32, tools.size)
                assertEquals(McpToolRegistry.toolNames, tools.map { it.name }.toSet())
                assertTrue(tools.none { tool ->
                    listOf("shell", "exec", "network", "http", "download")
                        .any { forbidden -> tool.name.contains(forbidden, ignoreCase = true) }
                })
                tools.forEach { tool ->
                    val properties = requireNotNull(tool.inputSchema.properties)
                    assertEquals(
                        "${tool.name} properties",
                        McpToolRegistry.inputFields.getValue(tool.name),
                        properties.keys
                    )
                    assertEquals(
                        "${tool.name} required",
                        McpToolRegistry.requiredFields.getValue(tool.name),
                        tool.inputSchema.required.orEmpty().toSet()
                    )
                }
                val byName = tools.associateBy { it.name }
                assertEquals(
                    2_000,
                    requireNotNull(byName.getValue("list_files").inputSchema.properties)
                        .getValue("maxResults").jsonObject.getValue("maximum").jsonPrimitive.int
                )
                assertEquals(
                    20,
                    requireNotNull(byName.getValue("read_files").inputSchema.properties)
                        .getValue("paths").jsonObject.getValue("maxItems").jsonPrimitive.int
                )
                assertEquals(
                    10,
                    requireNotNull(byName.getValue("batch_patch").inputSchema.properties)
                        .getValue("patches").jsonObject.getValue("maxItems").jsonPrimitive.int
                )
                assertEquals(
                    200,
                    requireNotNull(byName.getValue("read_file_head_tail").inputSchema.properties)
                        .getValue("headLines").jsonObject.getValue("maximum").jsonPrimitive.int
                )
                val wireTools = httpClient.post("http://127.0.0.1:$port/mcp") {
                    header("Mcp-Session-Id", requireNotNull(transport.sessionId))
                    header("Accept", "application/json, text/event-stream")
                    contentType(ContentType.Application.Json)
                    setBody("""{"jsonrpc":"2.0","id":99,"method":"tools/list"}""")
                }.bodyAsText().let(Json::parseToJsonElement).jsonObject
                    .getValue("result").jsonObject.getValue("tools").jsonArray
                assertEquals(32, wireTools.size)
                wireTools.forEach { tool ->
                    assertEquals(
                        "${tool.jsonObject.getValue("name")} schema",
                        false,
                        tool.jsonObject.getValue("inputSchema").jsonObject
                            .getValue("additionalProperties").jsonPrimitive.content.toBoolean()
                    )
                }

                val projectInfo = client.callTool("project_info", emptyMap())
                val projectInfoJson = Json.parseToJsonElement((projectInfo.content.single() as TextContent).text).jsonObject
                assertEquals(".", projectInfoJson.getValue("root").jsonPrimitive.content)
                assertFalse((projectInfo.content.single() as TextContent).text.contains(project.absolutePath))

                val outsideError = client.callTool("read_file", mapOf("path" to JsonPrimitive("../outside.txt")))
                val outsideJson = Json.parseToJsonElement((outsideError.content.single() as TextContent).text).jsonObject
                assertEquals(true, outsideError.isError)
                assertEquals("path_outside_project", outsideJson.getValue("code").jsonPrimitive.content)
                assertFalse((outsideError.content.single() as TextContent).text.contains(project.absolutePath))

                listOf(
                    client.callTool("read_file", mapOf("path" to JsonPrimitive(7))),
                    client.callTool("list_files", mapOf("depth" to JsonPrimitive("1"))),
                    client.callTool("read_files", mapOf("paths" to JsonArray(listOf(JsonPrimitive(1))))),
                    client.callTool("write_template", mapOf(
                        "path" to JsonPrimitive("generated.txt"),
                        "template" to JsonPrimitive("{{value}}"),
                        "variables" to buildJsonObject { put("value", JsonPrimitive(true)) }
                    )),
                    client.callTool("write_json", mapOf(
                        "path" to JsonPrimitive("invalid.json"),
                        "value" to JsonPrimitive("not-an-object")
                    )),
                    client.callTool("batch_read_ranges", mapOf("ranges" to JsonArray(listOf(JsonPrimitive("bad")))))
                    ,client.callTool("read_json", mapOf(
                        "path" to JsonPrimitive("file.txt"),
                        "unexpected" to JsonPrimitive(true)
                    )),
                    client.callTool("project_info", mapOf("unexpected" to JsonPrimitive(true))),
                    client.callTool("read_file", mapOf(
                        "path" to JsonPrimitive("file.txt"),
                        "unexpected" to JsonPrimitive(true)
                    ))
                ).forEach { result ->
                    assertEquals(true, result.isError)
                    assertTrue((result.content.single() as TextContent).text.contains("参数"))
                }
            } finally {
                runCatching { client.close() }
                runCatching { transport?.close() }
                runCatching { httpClient.close() }
                runCatching { engine.stop(500, 1_500) }
            }
        }
    }

    @Test
    fun officialClientWritesThroughVdsToolRegistry() = runBlocking {
        withTimeout(30.seconds) {
            val project = temp.newFolder("writable-project")
            val mcpServer = Server(
                serverInfo = Implementation("vds-write-test", "1.0.0"),
                options = ServerOptions(
                    capabilities = ServerCapabilities(
                        tools = ServerCapabilities.Tools(listChanged = false)
                    )
                )
            ).also { McpToolRegistry.register(it, McpProjectWorkspace(project)) }
            val engine = embeddedServer(ServerCIO, host = "127.0.0.1", port = 0) {
                installStrictMcpToolSchemas()
                mcpStreamableHttp(path = "/mcp") { mcpServer }
            }
            val httpClient = HttpClient(ClientCIO) { install(SSE) }
            val client = Client(Implementation("vds-write-client", "1.0.0"))
            var transport: StreamableHttpClientTransport? = null

            try {
                engine.start(wait = false)
                val port = engine.engine.resolvedConnectors().single().port
                transport = StreamableHttpClientTransport(httpClient, "http://127.0.0.1:$port/mcp")
                client.connect(transport)

                File(project, "source.json").writeText("{\"name\":\"VDS\"}")
                val readResult = client.callTool(
                    "read_json",
                    mapOf("path" to JsonPrimitive("source.json"))
                )
                assertTrue(readResult.isError != true)

                val result = client.callTool(
                    "write_json",
                    mapOf(
                        "path" to JsonPrimitive("created-by-mcp.json"),
                        "value" to buildJsonObject { put("status", "official client write succeeded") }
                    )
                )

                assertTrue(result.isError != true)
                assertTrue(project.resolve("created-by-mcp.json").readText().contains("official client write succeeded"))
            } finally {
                runCatching { client.close() }
                runCatching { transport?.close() }
                runCatching { httpClient.close() }
                runCatching { engine.stop(500, 1_500) }
            }
        }
    }
}
