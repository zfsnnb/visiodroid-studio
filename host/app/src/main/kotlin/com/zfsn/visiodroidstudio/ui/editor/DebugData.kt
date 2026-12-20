package com.zfsn.visiodroidstudio.ui.editor

private const val REDACTED = "[REDACTED]"
const val DEBUG_FIELD_LIMIT = 4_096
const val DEBUG_CHILD_LIMIT = 100
const val DEBUG_DEPTH_LIMIT = 6
const val DEBUG_EXPORT_LIMIT = 1_048_576
private val sensitiveName = Regex("(?i)(cookie|authorization|token|secret|password|api[-_]?key)")

data class DebugNetworkRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val timestamp: Long,
    val body: String = ""
)

data class DebugNetworkResponse(
    val status: Int,
    val headers: Map<String, String> = emptyMap(),
    val timestamp: Long,
    val body: String = ""
)

data class DebugNetworkTiming(val durationMillis: Long)

data class DebugNetworkError(val message: String, val timestamp: Long)

data class DebugNetworkExchange(
    val requestId: String,
    val request: DebugNetworkRequest? = null,
    val response: DebugNetworkResponse? = null,
    val timing: DebugNetworkTiming? = null,
    val error: DebugNetworkError? = null
)

data class DebugHealthSummary(
    val status: String,
    val totalRequests: Int,
    val pendingRequests: Int,
    val failedRequests: Int,
    val sensitiveFieldMatches: Int
)

data class DebugNetworkIssue(
    val requestId: String,
    val method: String,
    val url: String,
    val status: String,
    val detail: String
)

data class DebugDiagnosticDetails(
    val pageTitle: String,
    val pageUrl: String,
    val recentErrors: List<String>,
    val networkIssues: List<DebugNetworkIssue>
)

fun buildDebugDiagnosticDetails(
    pageTitle: String,
    pageUrl: String,
    network: List<DebugNetworkExchange>,
    recentErrors: List<String>,
    limit: Int = 5
): DebugDiagnosticDetails {
    val boundedLimit = limit.coerceAtLeast(1)
    val issues = network.asSequence()
        .filter { exchange ->
            exchange.error != null || (exchange.response?.status ?: 0) >= 400 ||
                (exchange.request != null && exchange.response == null)
        }
        .map { exchange ->
            val responseStatus = exchange.response?.status
            val pending = exchange.request != null && exchange.response == null && exchange.error == null
            DebugNetworkIssue(
                requestId = exchange.requestId,
                method = exchange.request?.method.orEmpty().ifBlank { "GET" },
                url = exchange.request?.url.orEmpty(),
                status = if (pending) "等待" else "失败",
                detail = exchange.error?.message
                    ?: responseStatus?.let { "HTTP $it" }
                    ?: "等待响应"
            )
        }
        .take(boundedLimit)
        .toList()
    return DebugDiagnosticDetails(
        pageTitle = pageTitle.ifBlank { "未命名页面" },
        pageUrl = pageUrl.ifBlank { "未获取页面地址" },
        recentErrors = recentErrors.takeLast(boundedLimit),
        networkIssues = issues
    )
}

fun summarizeDebugHealth(
    network: List<DebugNetworkExchange>,
    metadata: Map<String, String>
): DebugHealthSummary {
    val pending = network.count { it.request != null && it.response == null && it.error == null }
    val failed = network.count { (it.response?.status ?: 0) >= 400 || it.error != null }
    val sensitiveMatches = metadata.entries.count { (key, value) ->
        sensitiveName.containsMatchIn(key) || sensitiveName.containsMatchIn(value)
    } + network.fold(0) { total, exchange ->
        total +
        listOfNotNull(
            exchange.request?.url,
            exchange.request?.body,
            exchange.response?.body,
            exchange.error?.message
        ).count(sensitiveName::containsMatchIn) +
            exchange.request?.headers.orEmpty().entries.count { (key, value) ->
                sensitiveName.containsMatchIn(key) || sensitiveName.containsMatchIn(value)
            } +
            exchange.response?.headers.orEmpty().entries.count { (key, value) ->
                sensitiveName.containsMatchIn(key) || sensitiveName.containsMatchIn(value)
            }
    }
    return DebugHealthSummary(
        status = if (pending > 0 || failed > 0 || sensitiveMatches > 0) "需要关注" else "状态良好",
        totalRequests = network.size,
        pendingRequests = pending,
        failedRequests = failed,
        sensitiveFieldMatches = sensitiveMatches
    )
}

sealed class DebugNetworkEvent(open val requestId: String) {

    data class Request(override val requestId: String, val data: DebugNetworkRequest) : DebugNetworkEvent(requestId)
    data class Response(override val requestId: String, val data: DebugNetworkResponse) : DebugNetworkEvent(requestId)
    data class Timing(override val requestId: String, val data: DebugNetworkTiming) : DebugNetworkEvent(requestId)
    data class Error(override val requestId: String, val data: DebugNetworkError) : DebugNetworkEvent(requestId)

    companion object {
        fun request(id: String, method: String, url: String, headers: Map<String, String>, timestamp: Long) =
            Request(id, DebugNetworkRequest(method, url, headers, timestamp))

        fun response(id: String, status: Int, headers: Map<String, String>, timestamp: Long) =
            Response(id, DebugNetworkResponse(status, headers, timestamp))

        fun timing(id: String, durationMillis: Long) = Timing(id, DebugNetworkTiming(durationMillis))
        fun error(id: String, message: String, timestamp: Long) = Error(id, DebugNetworkError(message, timestamp))
    }
}

fun correlateNetworkEvents(events: List<DebugNetworkEvent>): List<DebugNetworkExchange> {
    val exchanges = linkedMapOf<String, DebugNetworkExchange>()
    events.forEach { event ->
        val current = exchanges[event.requestId] ?: DebugNetworkExchange(event.requestId)
        exchanges[event.requestId] = when (event) {
            is DebugNetworkEvent.Request -> current.copy(request = event.data)
            is DebugNetworkEvent.Response -> current.copy(response = event.data)
            is DebugNetworkEvent.Timing -> current.copy(timing = event.data)
            is DebugNetworkEvent.Error -> current.copy(error = event.data)
        }
    }
    return exchanges.values.toList()
}

data class DebugBoxModel(val x: Double, val y: Double, val width: Double, val height: Double)

data class DebugElementInspection(
    val selector: String,
    val computedStyle: Map<String, String>,
    val box: DebugBoxModel,
    val attributes: Map<String, String>
)

data class DebugObjectNode(
    val name: String,
    val type: String,
    val value: String? = null,
    val children: List<DebugObjectNode> = emptyList()
) {
    companion object {
        fun from(name: String, value: Any?, maxDepth: Int = 4): DebugObjectNode =
            build(name.take(DEBUG_FIELD_LIMIT), value, 0, maxDepth.coerceIn(0, DEBUG_DEPTH_LIMIT))

        private fun build(name: String, value: Any?, depth: Int, maxDepth: Int): DebugObjectNode = when (value) {
            is Map<*, *> -> DebugObjectNode(
                name,
                "object",
                children = if (depth >= maxDepth) emptyList() else value.entries.take(DEBUG_CHILD_LIMIT).map {
                    build(it.key.toString().take(DEBUG_FIELD_LIMIT), it.value, depth + 1, maxDepth)
                }
            )
            is Iterable<*> -> DebugObjectNode(
                name,
                "array",
                children = if (depth >= maxDepth) emptyList() else value.take(DEBUG_CHILD_LIMIT).mapIndexed { index, item ->
                    build(index.toString(), item, depth + 1, maxDepth)
                }
            )
            null -> DebugObjectNode(name, "null", "null")
            else -> DebugObjectNode(name.take(DEBUG_FIELD_LIMIT), value.javaClass.simpleName.lowercase(), value.toString().take(DEBUG_FIELD_LIMIT))
        }
    }
}

data class DebugParsedNetworkEntry(
    val requestId: String,
    val phase: String,
    val timestamp: Long,
    val name: String,
    val method: String,
    val status: String,
    val type: String,
    val size: String,
    val time: String,
    val source: String,
    val requestHeaders: Map<String, String>,
    val responseHeaders: Map<String, String>,
    val requestBody: String,
    val responseBody: String,
    val error: String
)

fun mergeDebugNetworkEntry(existing: DebugParsedNetworkEntry, incoming: DebugParsedNetworkEntry): DebugParsedNetworkEntry {
    val response = if (incoming.phase == "request" && existing.phase != "request") existing else incoming
    return response.copy(
        timestamp = minOf(existing.timestamp, incoming.timestamp),
        name = incoming.name.ifBlank { existing.name },
        method = incoming.method.ifBlank { existing.method },
        requestHeaders = incoming.requestHeaders.ifEmpty { existing.requestHeaders },
        responseHeaders = incoming.responseHeaders.ifEmpty { existing.responseHeaders },
        requestBody = incoming.requestBody.ifBlank { existing.requestBody },
        responseBody = incoming.responseBody.ifBlank { existing.responseBody },
        error = incoming.error.ifBlank { existing.error }
    )
}

sealed class DebugPayloadUpdate {
    data class Network(val entry: DebugParsedNetworkEntry) : DebugPayloadUpdate()
    data class Snapshot(val objects: List<DebugObjectNode>) : DebugPayloadUpdate()
    object Unsupported : DebugPayloadUpdate()
}

object DebugPayloadParser {
    fun parse(payload: Map<String, Any?>): DebugPayloadUpdate = when (payload.string("kind")) {
        "network" -> DebugPayloadUpdate.Network(
            DebugParsedNetworkEntry(
                requestId = payload.string("requestId").ifBlank { "legacy-${payload.long("ts")}" },
                phase = payload.string("phase").ifBlank { "response" },
                timestamp = payload.long("ts"),
                name = payload.string("name"),
                method = payload.string("method").ifBlank { "GET" },
                status = payload.string("status").ifBlank { "-" },
                type = payload.string("type"),
                size = payload.string("size").ifBlank { "-" },
                time = payload.string("time").ifBlank { "-" },
                source = payload.string("source"),
                requestHeaders = payload.stringMap("requestHeaders"),
                responseHeaders = payload.stringMap("responseHeaders"),
                requestBody = payload.string("requestBody"),
                responseBody = payload.string("responseBody"),
                error = payload.string("error")
            )
        )
        "snapshot" -> DebugPayloadUpdate.Snapshot(
            (payload["objects"] as? Iterable<*>)
                ?.take(DEBUG_CHILD_LIMIT)
                ?.mapNotNull { item ->
                    val objectMap = item as? Map<*, *> ?: return@mapNotNull null
                    DebugObjectNode.from(
                        objectMap["name"]?.toString().orEmpty(),
                        objectMap["value"],
                        DEBUG_DEPTH_LIMIT
                    )
                }
                .orEmpty()
        )
        else -> DebugPayloadUpdate.Unsupported
    }

    private fun Map<String, Any?>.string(key: String): String = get(key)?.toString().orEmpty().take(DEBUG_FIELD_LIMIT)
    private fun Map<String, Any?>.long(key: String): Long = (get(key) as? Number)?.toLong() ?: get(key)?.toString()?.toLongOrNull() ?: 0L
    private fun Map<String, Any?>.stringMap(key: String): Map<String, String> =
        (get(key) as? Map<*, *>)?.entries?.take(DEBUG_CHILD_LIMIT)?.associate {
            it.key.toString().take(DEBUG_FIELD_LIMIT) to it.value.toString().take(DEBUG_FIELD_LIMIT)
        }.orEmpty()
}

fun buildDiagnosticExport(
    network: List<DebugNetworkExchange>,
    metadata: Map<String, String>,
    elements: List<DebugElementInspection> = emptyList(),
    objects: List<DebugObjectNode> = emptyList()
): String {
    val output = LimitedDebugOutput(DEBUG_EXPORT_LIMIT)
    output.append("VDS diagnostics\n")
    output.append("metadata:\n")
    metadata.entries.take(DEBUG_CHILD_LIMIT).forEach { (key, value) -> output.append("  ${bounded(key)}: ${redact(key, bounded(value))}\n") }
    output.append("network:\n")
    network.take(500).forEach { exchange ->
        output.append("  id=${redactText(bounded(exchange.requestId))}\n")
        exchange.request?.let { request ->
            output.append("    request=${bounded(request.method)} ${redactText(bounded(request.url))}\n")
            request.headers.entries.take(DEBUG_CHILD_LIMIT).forEach { (key, value) -> output.append("    requestHeader.${bounded(key)}: ${redact(key, bounded(value))}\n") }
            output.append("    requestBody=${redactText(bounded(request.body))}\n")
        }
        exchange.response?.let { response ->
            output.append("    response=${response.status}\n")
            response.headers.entries.take(DEBUG_CHILD_LIMIT).forEach { (key, value) -> output.append("    responseHeader.${bounded(key)}: ${redact(key, bounded(value))}\n") }
            output.append("    responseBody=${redactText(bounded(response.body))}\n")
        }
        exchange.timing?.let { output.append("    duration=${it.durationMillis}ms\n") }
        exchange.error?.let { output.append("    error=${redactText(bounded(it.message))}\n") }
    }
    output.append("elements:\n")
    elements.take(200).forEach { element ->
        output.append("  ${redactText(bounded(element.selector))} box=${element.box}\n")
        element.attributes.entries.take(DEBUG_CHILD_LIMIT).forEach { (key, value) -> output.append("    attr.${bounded(key)}=${redact(key, bounded(value))}\n") }
        element.computedStyle.entries.take(DEBUG_CHILD_LIMIT).forEach { (key, value) -> output.append("    style.${bounded(key)}=${redact(key, bounded(value))}\n") }
    }
    output.append("objects:\n")
    objects.take(DEBUG_CHILD_LIMIT).forEach { output.appendObjectNode(boundObjectNode(it), "  ", 0) }
    return output.finish()
}

private class LimitedDebugOutput(private val limit: Int) {
    private val value = StringBuilder()
    private var truncated = false

    fun append(text: String) {
        if (truncated) return
        val available = limit - "[TRUNCATED]".length - value.length
        if (text.length <= available) value.append(text) else {
            if (available > 0) value.append(text.take(available))
            truncated = true
        }
    }

    fun appendObjectNode(node: DebugObjectNode, indent: String, depth: Int) {
        if (depth > DEBUG_DEPTH_LIMIT) return
        append(indent + redactText(node.name) + ':' + bounded(node.type))
        node.value?.let { append("=" + redact(node.name, bounded(it))) }
        append("\n")
        node.children.take(DEBUG_CHILD_LIMIT).forEach { appendObjectNode(it, "$indent  ", depth + 1) }
    }

    fun finish(): String = if (truncated) value.append("[TRUNCATED]").toString() else value.toString()
}

private fun boundObjectNode(node: DebugObjectNode, depth: Int = 0): DebugObjectNode = DebugObjectNode(
    name = bounded(node.name),
    type = bounded(node.type),
    value = node.value?.let(::bounded),
    children = if (depth >= DEBUG_DEPTH_LIMIT) emptyList() else node.children.take(DEBUG_CHILD_LIMIT).map { boundObjectNode(it, depth + 1) }
)

private fun bounded(value: String): String = value.take(DEBUG_FIELD_LIMIT)

private fun redact(key: String, value: String): String = if (sensitiveName.containsMatchIn(key)) REDACTED else redactText(value)

private fun redactText(value: String): String = value
    .replace(Regex("(?i)bearer\\s+[A-Za-z0-9._~+/-]+"), "Bearer $REDACTED")
    .replace(Regex("(?i)(\\\"(?:cookie|authorization|token|secret|password|api[-_]?key|access[-_]?token)\\\"\\s*:\\s*)\\\"(?:\\\\.|[^\\\"])*\\\"")) { match ->
        match.groupValues[1] + "\"$REDACTED\""
    }
    .replace(Regex("(?i)(\\\"?(?:cookie|authorization|token|secret|password|api[-_]?key|access[-_]?token)\\\"?\\s*[:=]\\s*\\\"?)[^\\\"&,;\\s}]+")) { match ->
        match.groupValues[1] + REDACTED
    }
    .replace(Regex("(?i)(cookie|authorization|token|secret|password|api[-_]?key)(=|:|%3D)[^&\\s,;]+")) { match ->
        match.groupValues[1] + match.groupValues[2] + REDACTED
    }
