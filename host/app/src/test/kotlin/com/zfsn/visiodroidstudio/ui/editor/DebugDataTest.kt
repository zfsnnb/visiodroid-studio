package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugDataTest {
    @Test
    fun diagnosticSummaryReportsPendingErrorsAndSensitiveFields() {
        val summary = summarizeDebugHealth(
            network = listOf(
                DebugNetworkExchange(
                    requestId = "pending",
                    request = DebugNetworkRequest("GET", "https://example.test?a=1", mapOf("Authorization" to "Bearer x"), 10L)
                ),
                DebugNetworkExchange(
                    requestId = "failed",
                    request = DebugNetworkRequest("POST", "https://example.test", emptyMap(), 20L, "password=secret"),
                    response = DebugNetworkResponse(500, emptyMap(), 30L)
                )
            ),
            metadata = mapOf("Cookie" to "session=secret", "title" to "Demo")
        )

        assertEquals(1, summary.pendingRequests)
        assertEquals(1, summary.failedRequests)
        assertEquals(3, summary.sensitiveFieldMatches)
        assertEquals("需要关注", summary.status)
    }

    @Test
    fun networkEventsAreCorrelatedByRequestId() {
        val request = DebugNetworkEvent.request("req-7", "POST", "https://example.test/api", mapOf("Authorization" to "Bearer secret"), 100)
        val response = DebugNetworkEvent.response("req-7", 201, mapOf("content-type" to "application/json"), 160)
        val timing = DebugNetworkEvent.timing("req-7", durationMillis = 60)

        val exchange = correlateNetworkEvents(listOf(request, response, timing)).single()
        assertEquals("req-7", exchange.requestId)
        assertEquals(201, exchange.response?.status)
        assertEquals(60L, exchange.timing?.durationMillis)
    }

    @Test
    fun elementInspectionCarriesComputedStyleBoxAndAttributes() {
        val inspection = DebugElementInspection(
            selector = "#submit",
            computedStyle = mapOf("display" to "flex"),
            box = DebugBoxModel(1.0, 2.0, 120.0, 36.0),
            attributes = mapOf("id" to "submit", "type" to "button")
        )
        assertEquals("flex", inspection.computedStyle["display"])
        assertEquals(120.0, inspection.box.width, 0.0)
        assertEquals("button", inspection.attributes["type"])
    }

    @Test
    fun structuredObjectTreeHasBoundedDepthAndChildren() {
        val tree = DebugObjectNode.from(
            name = "root",
            value = mapOf("user" to mapOf("name" to "Ada")),
            maxDepth = 2
        )
        assertEquals("object", tree.type)
        assertEquals("user", tree.children.single().name)
        assertEquals("Ada", tree.children.single().children.single().value)
    }

    @Test
    fun diagnosticExportRedactsSensitiveHeadersAndTokens() {
        val export = buildDiagnosticExport(
            network = listOf(
                DebugNetworkExchange(
                    requestId = "r1",
                    request = DebugNetworkRequest("GET", "/me", mapOf("Cookie" to "sid=abc", "Authorization" to "Bearer xyz"), 1)
                )
            ),
            metadata = mapOf("access_token" to "plain-token", "mode" to "debug")
        )
        assertTrue(export.contains("[REDACTED]"))
        assertTrue(export.contains("debug"))
        assertFalse(export.contains("sid=abc"))
        assertFalse(export.contains("Bearer xyz"))
        assertFalse(export.contains("plain-token"))
    }

    @Test
    fun representativeXhrPayloadParsesHeadersAndBodies() {
        val payload = mapOf<String, Any?>(
            "kind" to "network",
            "requestId" to "xhr-1",
            "phase" to "response",
            "ts" to 200L,
            "name" to "https://example.test/api?token=query-secret",
            "method" to "POST",
            "status" to "200",
            "type" to "xhr",
            "time" to "25ms",
            "requestHeaders" to mapOf("content-type" to "application/json"),
            "responseHeaders" to mapOf("x-request-id" to "trace-1", "set-cookie" to "sid=secret"),
            "requestBody" to "{\"token\":\"request-secret\",\"name\":\"Ada\"}",
            "responseBody" to "{\"access_token\":\"response-secret\",\"ok\":true}"
        )

        val update = DebugPayloadParser.parse(payload) as DebugPayloadUpdate.Network
        assertEquals("trace-1", update.entry.responseHeaders["x-request-id"])
        assertTrue(update.entry.requestBody.contains("request-secret"))
        assertTrue(update.entry.responseBody.contains("response-secret"))
    }

    @Test
    fun lateRequestBodyDoesNotReplaceCompletedResponse() {
        val response = DebugParsedNetworkEntry(
            "fetch-1", "response", 2, "/api", "POST", "200", "fetch", "12", "20ms", "",
            emptyMap(), mapOf("content-type" to "application/json"), "", "{\"ok\":true}", ""
        )
        val lateRequest = DebugParsedNetworkEntry(
            "fetch-1", "request", 1, "/api", "POST", "pending", "fetch", "-", "-", "",
            mapOf("content-type" to "application/json"), emptyMap(), "{\"name\":\"Ada\"}", "", ""
        )

        val merged = mergeDebugNetworkEntry(response, lateRequest)
        assertEquals("200", merged.status)
        assertTrue(merged.requestBody.contains("Ada"))
        assertTrue(merged.responseBody.contains("true"))
    }

    @Test
    fun snapshotPayloadParsesBoundedStorageAndWindowObjects() {
        val payload = mapOf<String, Any?>(
            "kind" to "snapshot",
            "objects" to listOf(
                mapOf("name" to "localStorage", "value" to mapOf("draft" to "saved")),
                mapOf("name" to "sessionStorage", "value" to mapOf("tab" to 2)),
                mapOf("name" to "window.__VDS_DEBUG_OBJECTS__", "value" to mapOf("app" to mapOf("ready" to true)))
            )
        )

        val update = DebugPayloadParser.parse(payload) as DebugPayloadUpdate.Snapshot
        assertEquals(listOf("localStorage", "sessionStorage", "window.__VDS_DEBUG_OBJECTS__"), update.objects.map { it.name })
        assertEquals("saved", update.objects.first().children.single().value)
        assertEquals("true", update.objects.last().children.single().children.single().value)
    }

    @Test
    fun exportRedactsJsonQueryBodiesAndAllInspectableFields() {
        val export = buildDiagnosticExport(
            network = listOf(
                DebugNetworkExchange(
                    requestId = "r1",
                    request = DebugNetworkRequest(
                        "POST",
                        "https://example.test/api?api_key=query-secret",
                        mapOf("X-Meta" to "{\"password\":\"header-secret\"}"),
                        1,
                        "{\"token\":\"request-secret\"}"
                    ),
                    response = DebugNetworkResponse(
                        200,
                        mapOf("Set-Cookie" to "sid=cookie-secret"),
                        2,
                        "{\"access_token\":\"response-secret\"}"
                    ),
                    error = DebugNetworkError("Authorization: Bearer error-secret", 2)
                )
            ),
            metadata = emptyMap(),
            elements = listOf(
                DebugElementInspection(
                    selector = "[data-token='selector-secret']",
                    computedStyle = mapOf("background-image" to "url(?token=style-secret)"),
                    box = DebugBoxModel(0.0, 0.0, 1.0, 1.0),
                    attributes = mapOf("data-config" to "{\"secret\":\"attribute-secret\"}")
                )
            )
        )
        listOf("query-secret", "header-secret", "cookie-secret", "request-secret", "response-secret", "error-secret", "selector-secret", "style-secret", "attribute-secret").forEach {
            assertFalse("泄漏敏感值: $it", export.contains(it))
        }
        assertTrue(export.contains("requestBody="))
        assertTrue(export.contains("responseBody="))
    }

    @Test
    fun parserAndExportEnforceFieldTreeAndTotalLimits() {
        val huge = "x".repeat(20_000)
        val children = (0 until 500).associate { "key$it" to huge }
        val snapshot = DebugPayloadParser.parse(
            mapOf("kind" to "snapshot", "objects" to listOf(mapOf("name" to huge, "value" to children)))
        ) as DebugPayloadUpdate.Snapshot
        assertTrue(snapshot.objects.single().name.length <= DEBUG_FIELD_LIMIT)
        assertTrue(snapshot.objects.single().children.size <= DEBUG_CHILD_LIMIT)
        assertTrue(snapshot.objects.single().children.first().value!!.length <= DEBUG_FIELD_LIMIT)

        val export = buildDiagnosticExport(
            network = (0 until 500).map {
                DebugNetworkExchange("r$it", request = DebugNetworkRequest("POST", huge, emptyMap(), 1, huge))
            },
            metadata = children.mapValues { huge }
        )
        assertTrue(export.length <= DEBUG_EXPORT_LIMIT)
        assertTrue(export.endsWith("[TRUNCATED]"))
    }
}
