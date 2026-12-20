package com.zfsn.visiodroidstudio.ui.tools

import java.io.ByteArrayInputStream
import java.util.Base64
import java.net.URI
import java.net.IDN
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.KeyFactory
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.zip.Adler32
import java.util.zip.CRC32
import javax.crypto.Mac
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import java.security.interfaces.RSAKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import org.xml.sax.InputSource
import java.io.StringReader
import java.io.StringWriter
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.time.ZonedDateTime
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
private const val BASE58_ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
private const val CROCKFORD_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
private const val NANO_ID_ALPHABET = "_-0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"

sealed interface ToolTransformResult {
    data class Success(val value: String) : ToolTransformResult
    data class Error(val message: String) : ToolTransformResult
}

fun encodeBase32(input: String): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    val bytes = input.toByteArray(Charsets.UTF_8)
    val output = StringBuilder()
    var buffer = 0
    var bits = 0
    bytes.forEach { byte ->
        buffer = (buffer shl 8) or (byte.toInt() and 0xff)
        bits += 8
        while (bits >= 5) {
            output.append(BASE32_ALPHABET[(buffer shr (bits - 5)) and 31])
            bits -= 5
        }
    }
    if (bits > 0) output.append(BASE32_ALPHABET[(buffer shl (5 - bits)) and 31])
    while (output.length % 8 != 0) output.append('=')
    return ToolTransformResult.Success(output.toString())
}

fun decodeBase32(input: String): ToolTransformResult {
    val value = input.trim().uppercase().trimEnd('=')
    if (value.isEmpty() || value.any { it !in BASE32_ALPHABET }) return ToolTransformResult.Error("Base32 内容格式无效")
    return runCatching {
        val output = ArrayList<Byte>()
        var buffer = 0
        var bits = 0
        value.forEach { char ->
            buffer = (buffer shl 5) or BASE32_ALPHABET.indexOf(char)
            bits += 5
            if (bits >= 8) {
                output += ((buffer shr (bits - 8)) and 0xff).toByte()
                bits -= 8
            }
        }
        decodeStrictUtf8(output.toByteArray())
    }.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("Base32 内容格式无效") })
}

fun encodeBase58(input: String): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    val bytes = input.toByteArray(Charsets.UTF_8)
    val leadingZeroes = bytes.takeWhile { it == 0.toByte() }.size
    var number = BigInteger(1, bytes)
    val encoded = StringBuilder()
    val radix = BigInteger.valueOf(58)
    while (number > BigInteger.ZERO) {
        val division = number.divideAndRemainder(radix)
        encoded.append(BASE58_ALPHABET[division[1].toInt()])
        number = division[0]
    }
    repeat(leadingZeroes) { encoded.append('1') }
    return ToolTransformResult.Success(encoded.reverse().toString())
}

fun decodeBase58(input: String): ToolTransformResult {
    val value = input.trim()
    if (value.isEmpty() || value.any { it !in BASE58_ALPHABET }) return ToolTransformResult.Error("Base58 内容格式无效")
    return runCatching {
        var number = BigInteger.ZERO
        value.forEach { number = number.multiply(BigInteger.valueOf(58)).add(BigInteger.valueOf(BASE58_ALPHABET.indexOf(it).toLong())) }
        val raw = if (number == BigInteger.ZERO) ByteArray(0) else number.toByteArray().let {
            if (it.size > 1 && it[0] == 0.toByte()) it.copyOfRange(1, it.size) else it
        }
        val bytes = ByteArray(value.takeWhile { it == '1' }.length) + raw
        decodeStrictUtf8(bytes)
    }.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("Base58 解码结果不是有效 UTF-8") })
}

fun generateUlids(count: Int): ToolTransformResult {
    if (count !in 1..100) return ToolTransformResult.Error("生成数量范围为 1-100")
    val random = SecureRandom()
    val start = System.currentTimeMillis()
    return ToolTransformResult.Success((0 until count).joinToString("\n") { index ->
        val bytes = ByteArray(16)
        val timestamp = start + index
        for (position in 0 until 6) bytes[position] = (timestamp shr (8 * (5 - position))).toByte()
        ByteArray(10).also(random::nextBytes).copyInto(bytes, 6)
        encodeCrockford128(bytes)
    })
}

fun generateNanoIds(count: Int, length: Int = 21): ToolTransformResult {
    if (count !in 1..100) return ToolTransformResult.Error("生成数量范围为 1-100")
    if (length !in 1..128) return ToolTransformResult.Error("ID 长度范围为 1-128")
    val random = SecureRandom()
    return ToolTransformResult.Success((0 until count).joinToString("\n") {
        buildString(length) { repeat(length) { append(NANO_ID_ALPHABET[random.nextInt(NANO_ID_ALPHABET.length)]) } }
    })
}

fun analyzeIpv6(input: String): ToolTransformResult {
    val value = input.trim()
    if (!value.contains(':') || !value.matches(Regex("[0-9a-fA-F:]+")) || value.contains(":::")) {
        return ToolTransformResult.Error("请输入有效 IPv6 地址")
    }
    return runCatching {
        val address = InetAddress.getByName(value) as? Inet6Address ?: error("请输入 IPv6 地址")
        val groups = address.address.asList().chunked(2).map { ((it[0].toInt() and 0xff) shl 8) or (it[1].toInt() and 0xff) }
        val expanded = groups.joinToString(":") { "%04x".format(it) }
        val compressed = compressIpv6Groups(groups)
        val category = when {
            address.isLoopbackAddress -> "回环地址"
            groups[0] == 0x2001 && groups[1] == 0x0db8 -> "文档地址"
            (groups[0] and 0xfe00) == 0xfc00 -> "唯一本地地址"
            (groups[0] and 0xffc0) == 0xfe80 -> "链路本地地址"
            address.isMulticastAddress -> "组播地址"
            else -> "全局单播地址"
        }
        "压缩: $compressed\n展开: $expanded\n分类: $category"
    }.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("请输入有效 IPv6 地址") })
}

fun convertTimeZone(input: String, sourceZone: String, targetZone: String): ToolTransformResult = runCatching {
    val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    val source = ZoneId.of(sourceZone)
    val target = ZoneId.of(targetZone)
    ZonedDateTime.of(LocalDateTime.parse(input.trim(), formatter), source).withZoneSameInstant(target).format(formatter)
}.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("日期时间或时区格式无效") })

fun formatSqlBasic(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入 SQL")
    val tokens = tokenizeSql(input.trim()) ?: return ToolTransformResult.Error("SQL 字符串未闭合")
    val clauses = setOf("SELECT", "FROM", "WHERE", "AND", "OR", "ORDER BY", "GROUP BY", "HAVING", "LIMIT", "VALUES", "SET")
    val normalized = tokens.joinToString(" ")
        .replace(Regex("\\s*,\\s*"), ", ")
        .replace(Regex("\\s*=\\s*"), " = ")
        .replace(Regex("\\s+([;)])"), "$1")
        .replace(Regex("([(])\\s+"), "$1")
        .replace(Regex("\\s+([(])"), "$1")
        .trim()
    var output = normalized
    output = output.replace(Regex("(?i)\\s+values(?=\\()"), "\nVALUES ")
    clauses.sortedByDescending(String::length).forEach { clause ->
        output = output.replace(Regex("(?i)\\s+${Regex.escape(clause)}\\s+")) { "\n$clause " }
    }
    output = output.replace(Regex("(?i)^insert into "), "INSERT INTO ")
        .replace(Regex("(?i)^select "), "SELECT ")
    return ToolTransformResult.Success(output)
}

private fun decodeStrictUtf8(bytes: ByteArray): String = Charsets.UTF_8.newDecoder()
    .onMalformedInput(CodingErrorAction.REPORT)
    .onUnmappableCharacter(CodingErrorAction.REPORT)
    .decode(ByteBuffer.wrap(bytes)).toString()

private fun encodeCrockford128(bytes: ByteArray): String {
    var value = BigInteger(1, bytes)
    val chars = CharArray(26)
    for (index in 25 downTo 0) {
        val division = value.divideAndRemainder(BigInteger.valueOf(32))
        chars[index] = CROCKFORD_ALPHABET[division[1].toInt()]
        value = division[0]
    }
    return String(chars)
}

private fun compressIpv6Groups(groups: List<Int>): String {
    var bestStart = -1
    var bestLength = 0
    var index = 0
    while (index < groups.size) {
        if (groups[index] != 0) { index++; continue }
        val start = index
        while (index < groups.size && groups[index] == 0) index++
        if (index - start > bestLength && index - start >= 2) { bestStart = start; bestLength = index - start }
    }
    if (bestStart < 0) return groups.joinToString(":") { it.toString(16) }
    val left = groups.take(bestStart).joinToString(":") { it.toString(16) }
    val right = groups.drop(bestStart + bestLength).joinToString(":") { it.toString(16) }
    return when { left.isEmpty() && right.isEmpty() -> "::"; left.isEmpty() -> "::$right"; right.isEmpty() -> "$left::"; else -> "$left::$right" }
}

private fun tokenizeSql(input: String): List<String>? {
    val tokens = mutableListOf<String>()
    val current = StringBuilder()
    var quote: Char? = null
    input.forEach { char ->
        if (quote != null) {
            current.append(char)
            if (char == quote) quote = null
        } else when {
            char == '\'' || char == '"' -> { quote = char; current.append(char) }
            char.isWhitespace() -> if (current.isNotEmpty()) { tokens += current.toString(); current.clear() }
            char in ",=();" -> { if (current.isNotEmpty()) { tokens += current.toString(); current.clear() }; tokens += char.toString() }
            else -> current.append(char)
        }
    }
    if (quote != null) return null
    if (current.isNotEmpty()) tokens += current.toString()
    val merged = mutableListOf<String>()
    var i = 0
    while (i < tokens.size) {
        val pair = tokens.getOrNull(i)?.uppercase() + " " + tokens.getOrNull(i + 1)?.uppercase()
        if (pair == "ORDER BY" || pair == "GROUP BY" || pair == "INSERT INTO") { merged += pair; i += 2 } else { merged += tokens[i]; i++ }
    }
    return merged
}

private val jsonParser = Json { prettyPrint = false }
private val prettyJson = Json { prettyPrint = true; prettyPrintIndent = "  " }

fun formatJson(input: String): ToolTransformResult = transformJson(input) { prettyJson.encodeToString(JsonElement.serializer(), it) }

fun minifyJson(input: String): ToolTransformResult = transformJson(input) { jsonParser.encodeToString(JsonElement.serializer(), it) }

fun utf8ToHex(input: String): ToolTransformResult =
    if (input.isEmpty()) ToolTransformResult.Error("请输入内容")
    else ToolTransformResult.Success(input.toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it) })

fun hexToUtf8(input: String): ToolTransformResult {
    val value = input.trim().replace(" ", "")
    if (value.isEmpty() || value.length % 2 != 0 || !value.matches(Regex("[0-9a-fA-F]+"))) {
        return ToolTransformResult.Error("HEX 内容格式无效")
    }
    return runCatching {
        String(ByteArray(value.length / 2) { value.substring(it * 2, it * 2 + 2).toInt(16).toByte() }, Charsets.UTF_8)
    }.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("HEX 内容格式无效") })
}

fun parseJsonLines(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入 JSON Lines")
    val values = mutableListOf<String>()
    input.lineSequence().forEachIndexed { index, line ->
        if (line.isBlank()) return@forEachIndexed
        runCatching { jsonParser.parseToJsonElement(line) }.fold(
            { values += prettyJson.encodeToString(JsonElement.serializer(), it) },
            { return ToolTransformResult.Error("第 ${index + 1} 行 JSON 无效") }
        )
    }
    return ToolTransformResult.Success(values.joinToString("\n"))
}

fun queryJsonPath(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入 JSONPath 与 JSON，格式：路径\nJSON")
    val parts = input.split("\n", limit = 2)
    if (parts.size < 2) return ToolTransformResult.Error("请用第一行输入 JSONPath，第二行输入 JSON")
    return runCatching {
        var current: JsonElement = jsonParser.parseToJsonElement(parts[1])
        parts[0].trim().removePrefix("$").trimStart('.').split('.').filter(String::isNotBlank).forEach { token ->
            current = when (current) {
                is JsonObject -> current[token] ?: error("路径不存在：$token")
                is JsonArray -> current[token.toIntOrNull() ?: error("数组索引无效：$token")]
                else -> error("无法继续读取：$token")
            }
        }
        prettyJson.encodeToString(JsonElement.serializer(), current)
    }.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error(it.message ?: "JSONPath 查询失败") })
}

fun parseQueryString(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入 Query String")
    val value = input.trim().removePrefix("?").split('&').filter(String::isNotBlank).joinToString("\n") { pair ->
        val parts = pair.split('=', limit = 2)
        "${URLDecoder.decode(parts[0], "UTF-8")}=${URLDecoder.decode(parts.getOrElse(1) { "" }, "UTF-8")}"
    }
    return ToolTransformResult.Success(value)
}

fun buildQueryString(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入 key=value，每行一项")
    return ToolTransformResult.Success(input.lines().filter(String::isNotBlank).joinToString("&") { line ->
        val parts = line.split('=', limit = 2)
        "${URLEncoder.encode(parts[0].trim(), "UTF-8")}=${URLEncoder.encode(parts.getOrElse(1) { "" }.trim(), "UTF-8")}"
    })
}

fun lookupHttpStatus(input: String): ToolTransformResult {
    val statuses = mapOf(200 to "OK 请求成功", 201 to "Created 已创建", 204 to "No Content 无内容", 301 to "Moved Permanently 永久重定向", 302 to "Found 临时重定向", 400 to "Bad Request 请求错误", 401 to "Unauthorized 未授权", 403 to "Forbidden 禁止访问", 404 to "Not Found 未找到", 429 to "Too Many Requests 请求过多", 500 to "Internal Server Error 服务端错误", 502 to "Bad Gateway 网关错误", 503 to "Service Unavailable 服务不可用")
    val code = input.trim().toIntOrNull() ?: return ToolTransformResult.Error("请输入 HTTP 状态码")
    return statuses[code]?.let { ToolTransformResult.Success("$code $it") } ?: ToolTransformResult.Error("未收录状态码：$code")
}

fun lookupMimeType(input: String): ToolTransformResult {
    val types = mapOf("html" to "text/html", "css" to "text/css", "js" to "text/javascript", "json" to "application/json", "xml" to "application/xml", "png" to "image/png", "jpg" to "image/jpeg", "svg" to "image/svg+xml", "mp3" to "audio/mpeg", "mp4" to "video/mp4", "pdf" to "application/pdf", "zip" to "application/zip")
    val key = input.trim().lowercase().removePrefix(".")
    return types[key]?.let { ToolTransformResult.Success(".$key -> $it") }
        ?: types.entries.firstOrNull { it.value == key }?.let { ToolTransformResult.Success("${it.key} -> ${it.value}") }
        ?: ToolTransformResult.Error("未收录 MIME 类型：$input")
}

private inline fun transformJson(input: String, output: (JsonElement) -> String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入内容")
    return runCatching { output(jsonParser.parseToJsonElement(input)) }
        .fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error(it.message ?: "JSON 格式无效") })
}

fun queryJsonPointer(input: String): ToolTransformResult {
    val parts = input.split("\n", limit = 2)
    if (parts.size < 2) return ToolTransformResult.Error("请用第一行输入 JSON Pointer，第二行输入 JSON")
    val pointer = parts[0]
    if (pointer.isNotEmpty() && !pointer.startsWith('/')) return ToolTransformResult.Error("JSON Pointer 必须为空或以 / 开头")
    return runCatching {
        var current = jsonParser.parseToJsonElement(parts[1])
        if (pointer.isEmpty()) return@runCatching jsonParser.encodeToString(JsonElement.serializer(), current)
        pointer.drop(1).split('/').forEach { encodedToken ->
            if (Regex("~(?:[^01]|$)").containsMatchIn(encodedToken)) error("JSON Pointer 转义无效")
            val token = encodedToken.replace("~1", "/").replace("~0", "~")
            current = when (current) {
                is JsonObject -> current[token] ?: error("路径不存在：$token")
                is JsonArray -> {
                    if (!token.matches(Regex("0|[1-9]\\d*"))) error("数组索引无效：$token")
                    val index = token.toIntOrNull() ?: error("数组索引超出范围：$token")
                    if (index !in current.indices) error("数组索引超出范围：$token")
                    current[index]
                }
                else -> error("无法继续读取：$token")
            }
        }
        jsonParser.encodeToString(JsonElement.serializer(), current)
    }.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error(it.message ?: "JSON Pointer 查询失败") })
}

fun sortJsonKeys(input: String): ToolTransformResult = transformJson(input) { element ->
    fun sorted(value: JsonElement): JsonElement = when (value) {
        is JsonObject -> JsonObject(value.keys.sorted().associateWith { sorted(value.getValue(it)) })
        is JsonArray -> JsonArray(value.map(::sorted))
        else -> value
    }
    prettyJson.encodeToString(JsonElement.serializer(), sorted(element))
}

enum class LineEnding(val separator: String) { LF("\n"), CRLF("\r\n"), CR("\r") }

fun detectLineEndings(input: String): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    val crlf = Regex("\\r\\n").findAll(input).count()
    val lf = Regex("(?<!\\r)\\n").findAll(input).count()
    val cr = Regex("\\r(?!\\n)").findAll(input).count()
    val kinds = listOf(crlf, lf, cr).count { it > 0 }
    if (kinds == 0) return ToolTransformResult.Error("未检测到换行符")
    val type = if (kinds > 1) "混合" else when {
        crlf > 0 -> "CRLF"
        lf > 0 -> "LF"
        else -> "CR"
    }
    return ToolTransformResult.Success("LF: $lf\nCRLF: $crlf\nCR: $cr\n类型: $type")
}

fun convertLineEndings(input: String, target: LineEnding): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    return ToolTransformResult.Success(input.replace("\r\n", "\n").replace('\r', '\n').replace("\n", target.separator))
}

fun visualizeWhitespace(input: String): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    val output = buildString {
        input.forEach { character ->
            append(when (character) {
                '·', '→', '␍', '␊', '\\' -> "\\$character"
                ' ' -> "·"
                '\t' -> "→"
                '\r' -> "␍"
                '\n' -> "␊\n"
                else -> character
            })
        }
    }
    return ToolTransformResult.Success(output)
}

enum class ChunkMode { CHARACTERS, UTF8_BYTES, LINES }

fun chunkText(input: String, mode: ChunkMode, size: Int): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    if (size <= 0 || size > 100_000) return ToolTransformResult.Error("分块大小应在 1 到 100000 之间")
    val chunks = when (mode) {
        ChunkMode.CHARACTERS -> input.codePoints().toArray().asList().chunked(size)
            .map { points -> String(points.toIntArray(), 0, points.size) }
        ChunkMode.LINES -> input.split('\n').chunked(size).map { it.joinToString("\n") }
        ChunkMode.UTF8_BYTES -> {
            val result = mutableListOf<String>()
            var current = StringBuilder()
            var currentBytes = 0
            val points = input.codePoints().toArray()
            for (point in points) {
                val text = String(Character.toChars(point))
                val bytes = text.toByteArray(Charsets.UTF_8).size
                if (bytes > size) return ToolTransformResult.Error("分块大小不足以容纳单个 UTF-8 字符")
                if (currentBytes + bytes > size) {
                    result += current.toString()
                    current = StringBuilder()
                    currentBytes = 0
                }
                current.append(text)
                currentBytes += bytes
            }
            if (current.isNotEmpty()) result += current.toString()
            result
        }
    }
    return ToolTransformResult.Success(chunks.joinToString("\n---\n"))
}

private fun checksum(input: String, update: (ByteArray) -> Long): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    return ToolTransformResult.Success("%08x".format(update(input.toByteArray(Charsets.UTF_8))))
}

fun calculateCrc32(input: String): ToolTransformResult = checksum(input) { bytes -> CRC32().run { update(bytes); value } }

fun calculateAdler32(input: String): ToolTransformResult = checksum(input) { bytes -> Adler32().run { update(bytes); value } }

fun encodeBase64UrlSafe(input: String): ToolTransformResult = if (input.isEmpty()) {
    ToolTransformResult.Error("请输入内容")
} else {
    ToolTransformResult.Success(Base64.getUrlEncoder().withoutPadding().encodeToString(input.toByteArray(Charsets.UTF_8)))
}

fun decodeBase64UrlSafe(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入内容")
    val value = input.trim()
    if (value.length % 4 == 1 || !value.matches(Regex("[A-Za-z0-9_-]*={0,2}"))) {
        return ToolTransformResult.Error("Base64 URL-safe 内容格式无效")
    }
    val unpadded = value.trimEnd('=')
    val padded = unpadded + "=".repeat((4 - unpadded.length % 4) % 4)
    return runCatching {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(Base64.getUrlDecoder().decode(padded)))
            .toString()
    }
        .fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("Base64 URL-safe 内容格式无效") })
}

fun escapeMarkdown(input: String): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    val special = "\\`*_{}[]<>()#+-.!|>"
    val output = buildString {
        var index = 0
        while (index < input.length) {
            val character = input[index]
            if (character == '\\' && index + 1 < input.length && input[index + 1] in special) {
                append(character).append(input[index + 1])
                index += 2
            } else {
                if (character in special) append('\\')
                append(character)
                index++
            }
        }
    }
    return ToolTransformResult.Success(output)
}

fun composeUrl(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入 URL 组成项")
    return runCatching {
        val components = linkedMapOf<String, String>()
        input.lines().filter(String::isNotBlank).forEach { line ->
            val pair = line.split('=', limit = 2)
            if (pair.size != 2 || pair[0].trim() !in setOf("scheme", "host", "port", "path", "query", "fragment")) {
                error("每行应为 scheme、host、port、path、query 或 fragment=value")
            }
            val key = pair[0].trim()
            if (components.containsKey(key)) error("组成项重复：$key")
            components[key] = pair[1].trim()
        }
        val scheme = components["scheme"]?.lowercase().orEmpty()
        val rawHost = components["host"].orEmpty()
        if (!scheme.matches(Regex("[a-z][a-z0-9+.-]*"))) error("scheme 格式无效")
        if (rawHost.isBlank()) error("host 不能为空")
        val host = if (rawHost.contains(':')) rawHost.removePrefix("[").removeSuffix("]") else IDN.toASCII(rawHost)
        val port = components["port"]?.takeIf(String::isNotBlank)?.toIntOrNull() ?: -1
        if (components["port"].orEmpty().isNotBlank() && port !in 1..65535) error("port 应在 1 到 65535 之间")
        val path = components["path"].orEmpty().let { if (it.isBlank()) "/" else if (it.startsWith('/')) it else "/$it" }
        URI(scheme, null, host, port, path, components["query"]?.takeIf(String::isNotBlank), components["fragment"]?.takeIf(String::isNotBlank)).toASCIIString()
    }.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error(it.message ?: "URL 组成失败") })
}

fun encodeBase64(input: String): ToolTransformResult = if (input.isEmpty()) {
    ToolTransformResult.Error("请输入内容")
} else {
    ToolTransformResult.Success(Base64.getEncoder().encodeToString(input.toByteArray(Charsets.UTF_8)))
}

fun decodeBase64(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入内容")
    return runCatching { String(Base64.getDecoder().decode(input.trim()), Charsets.UTF_8) }
        .fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("Base64 内容格式无效") })
}

fun encodeUrl(input: String): ToolTransformResult = if (input.isEmpty()) {
    ToolTransformResult.Error("请输入内容")
} else {
    ToolTransformResult.Success(URLEncoder.encode(input, Charsets.UTF_8.name()))
}

fun decodeUrl(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入内容")
    return runCatching { URLDecoder.decode(input, Charsets.UTF_8.name()) }
        .fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("URL 编码格式无效") })
}

enum class HashAlgorithm(val displayName: String, val jcaName: String) {
    MD5("MD5", "MD5"),
    SHA1("SHA-1", "SHA-1"),
    SHA256("SHA-256", "SHA-256"),
    SHA512("SHA-512", "SHA-512")
}

fun generateHash(input: String, algorithm: HashAlgorithm): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    val hash = MessageDigest.getInstance(algorithm.jcaName).digest(input.toByteArray(Charsets.UTF_8))
    return ToolTransformResult.Success(hash.joinToString("") { "%02x".format(it) })
}

enum class TimestampUnit(val displayName: String) { SECONDS("秒"), MILLISECONDS("毫秒") }

private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

fun timestampToDateTime(input: String, unit: TimestampUnit, zoneId: ZoneId = ZoneId.systemDefault()): ToolTransformResult {
    val value = input.trim().toLongOrNull() ?: return ToolTransformResult.Error(if (input.isBlank()) "请输入内容" else "时间戳格式无效")
    return runCatching {
        val instant = if (unit == TimestampUnit.SECONDS) Instant.ofEpochSecond(value) else Instant.ofEpochMilli(value)
        dateTimeFormatter.format(LocalDateTime.ofInstant(instant, zoneId))
    }.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("时间戳超出支持范围") })
}

fun dateTimeToTimestamp(input: String, unit: TimestampUnit, zoneId: ZoneId = ZoneId.systemDefault()): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入内容")
    return try {
        val instant = LocalDateTime.parse(input.trim(), dateTimeFormatter).atZone(zoneId).toInstant()
        ToolTransformResult.Success(if (unit == TimestampUnit.SECONDS) instant.epochSecond.toString() else instant.toEpochMilli().toString())
    } catch (_: DateTimeParseException) {
        ToolTransformResult.Error("日期格式应为 yyyy-MM-dd HH:mm:ss")
    }
}

fun generateUuids(count: Int, uppercase: Boolean, includeHyphens: Boolean): ToolTransformResult {
    val safeCount = count.coerceIn(1, 20)
    val output = List(safeCount) {
        UUID.randomUUID().toString().let { uuid ->
            val formatted = if (includeHyphens) uuid else uuid.replace("-", "")
            if (uppercase) formatted.uppercase() else formatted
        }
    }.joinToString("\n")
    return ToolTransformResult.Success(output)
}

fun decodeJwt(input: String): ToolTransformResult {
    val parts = input.trim().split('.')
    if (parts.size < 2) return ToolTransformResult.Error("JWT 格式应包含 Header 和 Payload")
    return runCatching {
        fun decodePart(value: String): String {
            val decoded = String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
            val result = formatJson(decoded)
            return if (result is ToolTransformResult.Success) result.value else error("invalid json")
        }
        "Header\n${decodePart(parts[0])}\n\nPayload\n${decodePart(parts[1])}\n\n提示：仅解析内容，未验证签名"
    }.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("JWT 内容无法解析") })
}

fun testRegex(pattern: String, input: String, ignoreCase: Boolean): ToolTransformResult {
    if (pattern.isEmpty()) return ToolTransformResult.Error("请输入正则表达式")
    return runCatching {
        val options = if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()
        val matches = Regex(pattern, options).findAll(input).toList()
        buildString {
            append("共 ${matches.size} 个匹配")
            matches.forEachIndexed { index, match -> append("\n${index + 1}. ${match.value} [${match.range.first}..${match.range.last + 1})") }
        }
    }.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("正则表达式格式无效") })
}

fun convertColor(input: String): ToolTransformResult {
    val value = input.trim()
    val rgb = when {
        Regex("^#[0-9a-fA-F]{6}$").matches(value) -> Triple(value.substring(1, 3).toInt(16), value.substring(3, 5).toInt(16), value.substring(5, 7).toInt(16))
        Regex("^(rgb\\()?\\s*\\d{1,3}\\s*,\\s*\\d{1,3}\\s*,\\s*\\d{1,3}\\s*\\)?$", RegexOption.IGNORE_CASE).matches(value) -> {
            val numbers = Regex("\\d+").findAll(value).map { it.value.toInt() }.toList()
            if (numbers.any { it !in 0..255 }) return ToolTransformResult.Error("颜色格式无效")
            Triple(numbers[0], numbers[1], numbers[2])
        }
        else -> return ToolTransformResult.Error(if (value.isEmpty()) "请输入内容" else "颜色格式无效")
    }
    val (r, g, b) = rgb
    val rf = r / 255.0; val gf = g / 255.0; val bf = b / 255.0
    val max = maxOf(rf, gf, bf); val min = minOf(rf, gf, bf); val delta = max - min
    val lightness = (max + min) / 2
    val saturation = if (delta == 0.0) 0.0 else delta / (1 - kotlin.math.abs(2 * lightness - 1))
    val hue = when {
        delta == 0.0 -> 0.0
        max == rf -> 60 * (((gf - bf) / delta) % 6)
        max == gf -> 60 * (((bf - rf) / delta) + 2)
        else -> 60 * (((rf - gf) / delta) + 4)
    }.let { if (it < 0) it + 360 else it }
    val hex = "#%02X%02X%02X".format(r, g, b)
    return ToolTransformResult.Success("HEX: $hex\nRGB: $r, $g, $b\nHSL: ${hue.roundToInt()}°, ${(saturation * 100).roundToInt()}%, ${(lightness * 100).roundToInt()}%")
}

fun generatePassword(length: Int, uppercase: Boolean, lowercase: Boolean, digits: Boolean, symbols: Boolean): ToolTransformResult {
    val groups = buildList {
        if (uppercase) add("ABCDEFGHJKLMNPQRSTUVWXYZ")
        if (lowercase) add("abcdefghijkmnopqrstuvwxyz")
        if (digits) add("23456789")
        if (symbols) add("!@#\$%^&*()-_=+")
    }
    if (groups.isEmpty()) return ToolTransformResult.Error("请至少选择一种字符类型")
    val safeLength = length.coerceIn(groups.size, 128)
    val random = SecureRandom()
    val chars = groups.map { it[random.nextInt(it.length)] }.toMutableList()
    val pool = groups.joinToString("")
    repeat(safeLength - chars.size) { chars += pool[random.nextInt(pool.length)] }
    for (index in chars.lastIndex downTo 1) {
        val swap = random.nextInt(index + 1)
        val current = chars[index]; chars[index] = chars[swap]; chars[swap] = current
    }
    return ToolTransformResult.Success(chars.joinToString(""))
}

fun textStatistics(input: String): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    val words = Regex("[\\p{L}\\p{N}]+").findAll(input).count()
    return ToolTransformResult.Success(
        "字符数: ${input.length}\n单词数: $words\n行数: ${input.lines().size}\n非空白字符: ${input.count { !it.isWhitespace() }}\nUTF-8 字节数: ${input.toByteArray(Charsets.UTF_8).size}"
    )
}

fun calculateUnixPermission(owner: Int, group: Int, others: Int): ToolTransformResult {
    if (owner !in 0..7 || group !in 0..7 || others !in 0..7) return ToolTransformResult.Error("权限值必须在 0 到 7 之间")
    fun symbolic(value: Int) = buildString { append(if (value and 4 != 0) 'r' else '-'); append(if (value and 2 != 0) 'w' else '-'); append(if (value and 1 != 0) 'x' else '-') }
    return ToolTransformResult.Success("八进制: $owner$group$others\n符号: ${symbolic(owner)}${symbolic(group)}${symbolic(others)}")
}

fun generateCssGradient(startColor: String, endColor: String, angle: Int): ToolTransformResult {
    val colorPattern = Regex("^#[0-9a-fA-F]{6}$")
    if (!colorPattern.matches(startColor.trim()) || !colorPattern.matches(endColor.trim())) {
        return ToolTransformResult.Error("请输入有效的 6 位 HEX 颜色")
    }
    val start = startColor.trim().uppercase()
    val end = endColor.trim().uppercase()
    return ToolTransformResult.Success("background: linear-gradient(${angle.mod(360)}deg, $start 0%, $end 100%);")
}

enum class CssUnit(val suffix: String) { PX("px"), REM("rem"), EM("em") }

fun convertCssUnit(input: String, from: CssUnit, to: CssUnit, baseSize: Double): ToolTransformResult {
    val value = input.trim().toDoubleOrNull() ?: return ToolTransformResult.Error(if (input.isBlank()) "请输入内容" else "数值格式无效")
    if (!value.isFinite() || !baseSize.isFinite() || baseSize <= 0) return ToolTransformResult.Error("基准字号必须大于 0")
    val pixels = if (from == CssUnit.PX) value else value * baseSize
    val converted = if (to == CssUnit.PX) pixels else pixels / baseSize
    if (!pixels.isFinite() || !converted.isFinite()) return ToolTransformResult.Error("换算结果超出支持范围")
    val formatted = if (converted == converted.toLong().toDouble()) converted.toLong().toString() else "%.4f".format(converted).trimEnd('0').trimEnd('.')
    return ToolTransformResult.Success(formatted + to.suffix)
}

fun formatXml(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入内容")
    return runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            setAttribute("http://javax.xml.XMLConstants/property/accessExternalDTD", "")
            setAttribute("http://javax.xml.XMLConstants/property/accessExternalSchema", "")
        }
        val document = factory.newDocumentBuilder().parse(InputSource(StringReader(input)))
        val writer = StringWriter()
        TransformerFactory.newInstance().apply {
            setAttribute("http://javax.xml.XMLConstants/property/accessExternalDTD", "")
            setAttribute("http://javax.xml.XMLConstants/property/accessExternalStylesheet", "")
        }.newTransformer().apply {
            setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes")
            setOutputProperty(OutputKeys.INDENT, "yes")
            setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2")
        }.transform(DOMSource(document), StreamResult(writer))
        writer.toString().trim()
    }.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("XML 格式无效") })
}

enum class NumberBase(val label: String, val radix: Int) {
    BINARY("二进制", 2), OCTAL("八进制", 8), DECIMAL("十进制", 10), HEXADECIMAL("十六进制", 16)
}

fun convertRadix(input: String, from: NumberBase, to: NumberBase): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入内容")
    return runCatching { input.trim().toLong(from.radix).toString(to.radix).uppercase() }
        .fold(
            { ToolTransformResult.Success(it) },
            { ToolTransformResult.Error("输入内容不符合${from.label}格式") }
        )
}

fun escapeString(input: String): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    val escaped = buildString {
        input.forEach { char ->
            append(when (char) {
                '\\' -> "\\\\"
                '\n' -> "\\n"
                '\r' -> "\\r"
                '\t' -> "\\t"
                '"' -> "\\\""
                else -> char
            })
        }
    }
    return ToolTransformResult.Success(escaped)
}

fun unescapeString(input: String): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    return runCatching {
        buildString {
            var index = 0
            while (index < input.length) {
                if (input[index] != '\\') {
                    append(input[index++])
                    continue
                }
                require(index + 1 < input.length)
                append(when (input[index + 1]) {
                    'n' -> '\n'; 'r' -> '\r'; 't' -> '\t'; '"' -> '"'; '\\' -> '\\'
                    else -> error("unsupported escape")
                })
                index += 2
            }
        }
    }.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("转义字符串格式无效") })
}

enum class TextCase(val label: String) {
    CAMEL("camelCase"), PASCAL("PascalCase"), SNAKE("snake_case"), KEBAB("kebab-case"), KEBAB_UPPER("KEBAB-CASE")
}

fun convertTextCase(input: String, target: TextCase): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入内容")
    val words = input.trim()
        .replace(Regex("([a-z0-9])([A-Z])"), "$1 $2")
        .split(Regex("[^\\p{L}\\p{N}]+"))
        .filter(String::isNotBlank)
        .map(String::lowercase)
    if (words.isEmpty()) return ToolTransformResult.Error("请输入有效文本")
    fun title(word: String) = word.replaceFirstChar { it.titlecase() }
    val output = when (target) {
        TextCase.CAMEL -> words.first() + words.drop(1).joinToString("") { title(it) }
        TextCase.PASCAL -> words.joinToString("") { title(it) }
        TextCase.SNAKE -> words.joinToString("_")
        TextCase.KEBAB -> words.joinToString("-")
        TextCase.KEBAB_UPPER -> words.joinToString("-").uppercase()
    }
    return ToolTransformResult.Success(output)
}

fun textToUnicodeCodePoints(input: String): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    val output = input.codePoints().toArray().joinToString(" ") { codePoint ->
        "U+${codePoint.toString(16).uppercase().padStart(if (codePoint <= 0xFFFF) 4 else 5, '0')}"
    }
    return ToolTransformResult.Success(output)
}

fun unicodeCodePointsToText(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入内容")
    return runCatching {
        input.trim().split(Regex("[\\s,]+"))
            .joinToString("") { token ->
                val codePoint = token.removePrefix("U+").removePrefix("u+").toInt(16)
                require(Character.isValidCodePoint(codePoint) && codePoint !in 0xD800..0xDFFF)
                String(Character.toChars(codePoint))
            }
    }.fold(
        { ToolTransformResult.Success(it) },
        { ToolTransformResult.Error("Unicode 码点格式无效") }
    )
}

private data class SemanticVersion(
    val major: BigInteger,
    val minor: BigInteger,
    val patch: BigInteger,
    val prerelease: List<String>
)

private fun parseSemanticVersion(input: String): SemanticVersion? {
    val match = Regex("^(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?(?:\\+[0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*)?$").matchEntire(input.trim()) ?: return null
    val prerelease = match.groupValues[4].takeIf(String::isNotEmpty)?.split('.') ?: emptyList()
    if (prerelease.any { it.all(Char::isDigit) && it.length > 1 && it.startsWith('0') }) return null
    return runCatching {
        SemanticVersion(
            match.groupValues[1].toBigInteger(),
            match.groupValues[2].toBigInteger(),
            match.groupValues[3].toBigInteger(),
            prerelease
        )
    }.getOrNull()
}

fun compareSemanticVersions(first: String, second: String): ToolTransformResult {
    val left = parseSemanticVersion(first) ?: return ToolTransformResult.Error("第一个语义版本格式无效")
    val right = parseSemanticVersion(second) ?: return ToolTransformResult.Error("第二个语义版本格式无效")
    val core = compareValuesBy(left, right, SemanticVersion::major, SemanticVersion::minor, SemanticVersion::patch)
    val comparison = if (core != 0) core else when {
        left.prerelease.isEmpty() && right.prerelease.isEmpty() -> 0
        left.prerelease.isEmpty() -> 1
        right.prerelease.isEmpty() -> -1
        else -> {
            var result = 0
            for (index in 0 until maxOf(left.prerelease.size, right.prerelease.size)) {
                val leftPart = left.prerelease.getOrNull(index)
                val rightPart = right.prerelease.getOrNull(index)
                if (leftPart == null) { result = -1; break }
                if (rightPart == null) { result = 1; break }
                val leftNumber = leftPart.takeIf { it.all(Char::isDigit) }?.toBigInteger()
                val rightNumber = rightPart.takeIf { it.all(Char::isDigit) }?.toBigInteger()
                result = when {
                    leftNumber != null && rightNumber != null -> leftNumber.compareTo(rightNumber)
                    leftNumber != null -> -1
                    rightNumber != null -> 1
                    else -> leftPart.compareTo(rightPart)
                }
                if (result != 0) break
            }
            result
        }
    }
    val symbol = when { comparison < 0 -> "<"; comparison > 0 -> ">"; else -> "=" }
    return ToolTransformResult.Success("${first.trim()} $symbol ${second.trim()}")
}

fun calculateIpv4Cidr(input: String): ToolTransformResult {
    val parts = input.trim().split('/')
    val prefix = parts.getOrNull(1)?.toIntOrNull()
    val addressParts = parts.getOrNull(0)?.split('.')
    val octets = addressParts?.map(String::toIntOrNull)
    if (parts.size != 2 || prefix == null || prefix !in 0..32 || octets?.size != 4 || octets.any { it == null || it !in 0..255 }) {
        return ToolTransformResult.Error(if (input.isBlank()) "请输入内容" else "IPv4 CIDR 格式无效")
    }
    val address = octets.filterNotNull().fold(0L) { value, octet -> (value shl 8) or octet.toLong() }
    val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
    val network = address and mask
    val broadcast = network or (mask xor 0xFFFFFFFFL)
    fun format(value: Long) = (3 downTo 0).joinToString(".") { shift -> ((value shr (shift * 8)) and 0xFF).toString() }
    return ToolTransformResult.Success("子网掩码: ${format(mask)}\n网络地址: ${format(network)}\n广播地址: ${format(broadcast)}\n地址总数: ${1L shl (32 - prefix)}")
}

fun compareTextLines(original: String, revised: String): ToolTransformResult {
    if (original.isEmpty() && revised.isEmpty()) return ToolTransformResult.Error("请输入内容")
    val oldLines = original.lines()
    val newLines = revised.lines()
    val output = buildList {
        for (index in 0 until maxOf(oldLines.size, newLines.size)) {
            val oldLine = oldLines.getOrNull(index)
            val newLine = newLines.getOrNull(index)
            if (oldLine == newLine) continue
            oldLine?.let { add("- ${index + 1} | $it") }
            newLine?.let { add("+ ${index + 1} | $it") }
        }
    }
    return ToolTransformResult.Success(output.ifEmpty { listOf("文本内容相同") }.joinToString("\n"))
}

fun analyzeUrl(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入内容")
    return runCatching {
        val uri = URI(input.trim())
        require(!uri.scheme.isNullOrBlank() && !uri.host.isNullOrBlank())
        buildString {
            appendLine("协议: ${uri.scheme}")
            appendLine("主机: ${uri.host}")
            appendLine("端口: ${if (uri.port >= 0) uri.port else "默认"}")
            appendLine("路径: ${uri.rawPath.ifEmpty { "/" }}")
            if (!uri.rawQuery.isNullOrEmpty()) {
                appendLine("查询参数:")
                uri.rawQuery.split('&').forEach { pair ->
                    val parts = pair.split('=', limit = 2)
                    val name = URLDecoder.decode(parts[0], Charsets.UTF_8.name())
                    val value = URLDecoder.decode(parts.getOrElse(1) { "" }, Charsets.UTF_8.name())
                    appendLine("  $name = $value")
                }
            }
            if (!uri.rawFragment.isNullOrEmpty()) append("片段: ${URLDecoder.decode(uri.rawFragment, Charsets.UTF_8.name())}")
        }.trimEnd()
    }.fold(
        { ToolTransformResult.Success(it) },
        { ToolTransformResult.Error("URL 格式无效") }
    )
}

enum class HmacAlgorithm(val displayName: String, val jcaName: String) {
    SHA256("HMAC-SHA256", "HmacSHA256"),
    SHA512("HMAC-SHA512", "HmacSHA512")
}

fun generateHmac(input: String, secret: String, algorithm: HmacAlgorithm): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    if (secret.isEmpty()) return ToolTransformResult.Error("请输入密钥")
    return runCatching {
        val mac = Mac.getInstance(algorithm.jcaName)
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), algorithm.jcaName))
        mac.doFinal(input.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }.fold(
        { ToolTransformResult.Success(it) },
        { ToolTransformResult.Error("HMAC 生成失败") }
    )
}

fun sortLines(input: String, descending: Boolean): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    val sorted = input.lines().sorted().let { if (descending) it.reversed() else it }
    return ToolTransformResult.Success(sorted.joinToString("\n"))
}

fun deduplicateLines(input: String): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    return ToolTransformResult.Success(input.lines().distinct().joinToString("\n"))
}

fun removeEmptyLines(input: String): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    return ToolTransformResult.Success(input.lines().filter(String::isNotBlank).joinToString("\n"))
}

private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

fun calculateDateDifference(start: String, end: String): ToolTransformResult {
    return runCatching {
        val startDate = LocalDate.parse(start.trim(), dateFormatter)
        val endDate = LocalDate.parse(end.trim(), dateFormatter)
        "相差 ${kotlin.math.abs(ChronoUnit.DAYS.between(startDate, endDate))} 天"
    }.fold(
        { ToolTransformResult.Success(it) },
        { ToolTransformResult.Error("日期格式应为 yyyy-MM-dd") }
    )
}

fun shiftDate(input: String, days: Long): ToolTransformResult {
    return runCatching { LocalDate.parse(input.trim(), dateFormatter).plusDays(days).format(dateFormatter) }
        .fold(
            { ToolTransformResult.Success(it) },
            { ToolTransformResult.Error("日期格式应为 yyyy-MM-dd") }
        )
}

fun inspectCertificate(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入内容")
    return runCatching {
        val certificate = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(input.toByteArray(Charsets.UTF_8))) as X509Certificate
        val zone = ZoneId.systemDefault()
        buildString {
            appendLine("主题: ${certificate.subjectX500Principal.name}")
            appendLine("颁发者: ${certificate.issuerX500Principal.name}")
            appendLine("序列号: ${certificate.serialNumber.toString(16).uppercase()}")
            appendLine("生效时间: ${dateTimeFormatter.format(LocalDateTime.ofInstant(certificate.notBefore.toInstant(), zone))}")
            appendLine("失效时间: ${dateTimeFormatter.format(LocalDateTime.ofInstant(certificate.notAfter.toInstant(), zone))}")
            append("签名算法: ${certificate.sigAlgName}")
        }
    }.fold(
        { ToolTransformResult.Success(it) },
        { ToolTransformResult.Error("证书格式无效") }
    )
}

fun encodeHtmlEntities(input: String): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    return ToolTransformResult.Success(
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    )
}

fun decodeHtmlEntities(input: String): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    val numericDecoded = Regex("&#([xX][0-9a-fA-F]+|[0-9]+);").replace(input) { match ->
        val token = match.groupValues[1]
        val codePoint = if (token.startsWith('x', ignoreCase = true)) {
            token.drop(1).toIntOrNull(16)
        } else {
            token.toIntOrNull()
        }
        if (codePoint != null && Character.isValidCodePoint(codePoint) && codePoint !in 0xD800..0xDFFF) {
            String(Character.toChars(codePoint))
        } else {
            match.value
        }
    }
    return ToolTransformResult.Success(
        numericDecoded.replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&amp;", "&")
    )
}

private const val MAX_SECURITY_INPUT_CHARS = 1_048_576
private const val MAX_SECURITY_PARAMETER_CHARS = 16_384

fun generateAesGcmNonce(): String = ByteArray(12).also(SecureRandom()::nextBytes).let(Base64.getEncoder()::encodeToString)

fun encryptAesGcm(input: String, keyBase64: String, nonceBase64: String): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    if (input.length > MAX_SECURITY_INPUT_CHARS) return ToolTransformResult.Error("输入内容不能超过 1048576 个字符")
    if (keyBase64.length > MAX_SECURITY_PARAMETER_CHARS || nonceBase64.length > MAX_SECURITY_PARAMETER_CHARS) return ToolTransformResult.Error("密钥或 nonce 内容过长")
    val key = decodeBase64Bytes(keyBase64) ?: return ToolTransformResult.Error("密钥 Base64 格式无效")
    val nonce = decodeBase64Bytes(nonceBase64) ?: return ToolTransformResult.Error("nonce Base64 格式无效")
    if (key.size !in setOf(16, 24, 32)) return ToolTransformResult.Error("AES 密钥必须为 16、24 或 32 字节")
    if (nonce.size != 12) return ToolTransformResult.Error("nonce 必须为 12 字节")
    return runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        Base64.getEncoder().encodeToString(cipher.doFinal(input.toByteArray(Charsets.UTF_8)))
    }.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("加密失败") })
}

fun decryptAesGcm(ciphertextBase64: String, keyBase64: String, nonceBase64: String): ToolTransformResult {
    val failure = ToolTransformResult.Error("解密失败，请检查密文、密钥和 nonce")
    if (ciphertextBase64.length > MAX_SECURITY_INPUT_CHARS || keyBase64.length > MAX_SECURITY_PARAMETER_CHARS || nonceBase64.length > MAX_SECURITY_PARAMETER_CHARS) return failure
    val ciphertext = decodeBase64Bytes(ciphertextBase64) ?: return failure
    val key = decodeBase64Bytes(keyBase64) ?: return failure
    val nonce = decodeBase64Bytes(nonceBase64) ?: return failure
    if (key.size !in setOf(16, 24, 32) || nonce.size != 12 || ciphertext.size < 16) return failure
    return runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }.fold({ ToolTransformResult.Success(it) }, { failure })
}

fun derivePbkdf2(password: String, saltBase64: String, iterations: Int, outputLengthBytes: Int): ToolTransformResult {
    if (password.isEmpty()) return ToolTransformResult.Error("请输入密码")
    if (password.length > MAX_SECURITY_PARAMETER_CHARS || saltBase64.length > MAX_SECURITY_PARAMETER_CHARS) return ToolTransformResult.Error("密码或盐值内容过长")
    val salt = decodeBase64Bytes(saltBase64) ?: return ToolTransformResult.Error("盐值 Base64 格式无效")
    if (salt.isEmpty()) return ToolTransformResult.Error("盐值不能为空")
    if (iterations !in 1..1_000_000) return ToolTransformResult.Error("迭代次数应在 1 到 1000000 之间")
    if (outputLengthBytes !in 1..64) return ToolTransformResult.Error("输出长度应在 1 到 64 字节之间")
    val chars = password.toCharArray()
    return try {
        val spec = PBEKeySpec(chars, salt, iterations, outputLengthBytes * 8)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            ToolTransformResult.Success(bytes.joinToString("") { "%02x".format(it) })
        } finally {
            spec.clearPassword()
        }
    } catch (_: Exception) {
        ToolTransformResult.Error("密钥派生失败")
    } finally {
        chars.fill('\u0000')
    }
}

fun inspectPemKey(input: String): ToolTransformResult {
    if (input.length > MAX_SECURITY_INPUT_CHARS) return ToolTransformResult.Error("PEM 内容不能超过 1048576 个字符")
    val match = Regex("^-----BEGIN (PUBLIC KEY|PRIVATE KEY)-----\\s+([A-Za-z0-9+/=\\s]+?)\\s+-----END \\1-----$").matchEntire(input.trim())
        ?: return ToolTransformResult.Error("仅支持 X.509 公钥或 PKCS#8 私钥")
    val encoded = decodeBase64Bytes(match.groupValues[2].filterNot(Char::isWhitespace))
        ?: return ToolTransformResult.Error("PEM 格式无效")
    return runCatching {
        val isPublic = match.groupValues[1] == "PUBLIC KEY"
        val key = KeyFactory.getInstance("RSA").let { factory ->
            if (isPublic) factory.generatePublic(X509EncodedKeySpec(encoded)) else factory.generatePrivate(PKCS8EncodedKeySpec(encoded))
        } as RSAKey
        buildString {
            appendLine("类型: RSA ${if (isPublic) "公钥" else "私钥"}")
            appendLine("格式: ${if (isPublic) "X.509" else "PKCS#8"}")
            append("密钥长度: ${key.modulus.bitLength()} 位")
        }
    }.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("PEM RSA 密钥格式无效") })
}

fun verifyDigest(input: String, expectedHex: String, algorithm: HashAlgorithm): ToolTransformResult {
    if (input.isEmpty()) return ToolTransformResult.Error("请输入内容")
    if (input.length > MAX_SECURITY_INPUT_CHARS) return ToolTransformResult.Error("输入内容不能超过 1048576 个字符")
    val normalized = expectedHex.trim()
    val digestLength = MessageDigest.getInstance(algorithm.jcaName).digestLength
    if (normalized.length != digestLength * 2 || !normalized.matches(Regex("[0-9a-fA-F]+"))) {
        return ToolTransformResult.Error("摘要应为 ${digestLength * 2} 位十六进制字符")
    }
    val expected = ByteArray(digestLength) { index -> normalized.substring(index * 2, index * 2 + 2).toInt(16).toByte() }
    val actual = MessageDigest.getInstance(algorithm.jcaName).digest(input.toByteArray(Charsets.UTF_8))
    return ToolTransformResult.Success(if (MessageDigest.isEqual(actual, expected)) "摘要匹配" else "摘要不匹配")
}

fun analyzeHttpHeaders(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入 HTTP Header")
    val headers = linkedMapOf<String, MutableList<String>>()
    input.lineSequence().filter { it.isNotBlank() }.forEachIndexed { index, rawLine ->
        val separator = rawLine.indexOf(':')
        if (separator <= 0) return ToolTransformResult.Error("第 ${index + 1} 行不是有效 Header")
        val rawName = rawLine.substring(0, separator).trim()
        if (!rawName.matches(Regex("[!#$%&'*+.^_`|~0-9A-Za-z-]+"))) {
            return ToolTransformResult.Error("第 ${index + 1} 行 Header 名称无效")
        }
        val name = rawName.lowercase().split('-').joinToString("-") { part ->
            part.replaceFirstChar { char -> char.uppercase() }
        }
        headers.getOrPut(name) { mutableListOf() } += rawLine.substring(separator + 1).trim()
    }
    if (headers.isEmpty()) return ToolTransformResult.Error("请输入 HTTP Header")
    val normalized = headers.entries.joinToString("\n") { (name, values) -> "$name: ${values.joinToString(", ")}" }
    return ToolTransformResult.Success("$normalized\n\n共 ${headers.size} 个 Header")
}

fun dotenvToJson(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入 .env 内容")
    val values = linkedMapOf<String, JsonElement>()
    input.lineSequence().forEachIndexed { index, rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith('#')) return@forEachIndexed
        val separator = line.indexOf('=')
        if (separator <= 0) return ToolTransformResult.Error("第 ${index + 1} 行不是有效环境变量")
        val key = line.substring(0, separator).trim()
        if (!key.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) {
            return ToolTransformResult.Error("第 ${index + 1} 行变量名无效")
        }
        val rawValue = line.substring(separator + 1).trim()
        val value = when {
            rawValue.length >= 2 && rawValue.first() == '"' && rawValue.last() == '"' ->
                rawValue.substring(1, rawValue.lastIndex).replace("\\\"", "\"").replace("\\n", "\n")
            rawValue.length >= 2 && rawValue.first() == '\'' && rawValue.last() == '\'' ->
                rawValue.substring(1, rawValue.lastIndex)
            else -> rawValue.substringBefore(" #").trimEnd()
        }
        values[key] = JsonPrimitive(value)
    }
    if (values.isEmpty()) return ToolTransformResult.Error("未找到环境变量")
    return ToolTransformResult.Success(prettyJson.encodeToString(JsonElement.serializer(), JsonObject(values)))
}

fun jsonToDotenv(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入 JSON 对象")
    val root = runCatching { jsonParser.parseToJsonElement(input) }.getOrElse {
        return ToolTransformResult.Error("JSON 格式无效")
    } as? JsonObject ?: return ToolTransformResult.Error("请输入 JSON 对象")
    if (root.isEmpty()) return ToolTransformResult.Error("JSON 对象为空")
    val lines = root.entries.map { (key, element) ->
        if (!key.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) return ToolTransformResult.Error("变量名无效：$key")
        val primitive = element as? JsonPrimitive ?: return ToolTransformResult.Error("仅支持字符串、数字和布尔值：$key")
        val value = primitive.content
        val encoded = if (value.any { it.isWhitespace() || it == '#' || it == '"' || it == '=' }) {
            "\"${value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")}\""
        } else value
        "$key=$encoded"
    }
    return ToolTransformResult.Success(lines.joinToString("\n"))
}

fun normalizeCronFields(input: String): ToolTransformResult {
    val fields = input.trim().split(Regex("\\s+")).filter(String::isNotBlank)
    if (fields.size !in 5..6) return ToolTransformResult.Error("Cron 表达式应包含 5 或 6 个字段")
    if (fields.any { it.any(Char::isISOControl) }) return ToolTransformResult.Error("Cron 字段格式无效")
    return ToolTransformResult.Success(fields.joinToString(" "))
}

fun normalizeUrlPath(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入 URL 或路径")
    return runCatching {
        val value = input.trim()
        if (!value.matches(Regex("^[A-Za-z][A-Za-z0-9+.-]*://.*"))) {
            normalizePathSegments(value)
        } else {
            val uri = URI(value)
            URI(uri.scheme, uri.rawAuthority, normalizePathSegments(uri.rawPath ?: "/"), uri.rawQuery, uri.rawFragment).toString()
        }
    }.fold({ ToolTransformResult.Success(it) }, { ToolTransformResult.Error("URL 或路径格式无效") })
}

private fun normalizePathSegments(path: String): String {
    val compactPath = path.replace(Regex("/{2,}"), "/")
    val absolute = compactPath.startsWith("/")
    val trailing = compactPath.endsWith("/")
    val segments = compactPath.split('/').fold(mutableListOf<String>()) { result, segment ->
        when (segment) {
            "", "." -> result
            ".." -> if (result.isNotEmpty()) result.removeAt(result.lastIndex)
            else -> result += segment
        }
        result
    }
    val normalized = segments.joinToString("/")
    return (if (absolute) "/" else "") + normalized + if (trailing && normalized.isNotEmpty()) "/" else ""
}

fun parseCookieHeader(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入 Cookie")
    val entries = input.split(';').map { it.trim() }.filter(String::isNotBlank)
    if (entries.isEmpty()) return ToolTransformResult.Error("未找到 Cookie")
    val output = entries.map { entry ->
        val separator = entry.indexOf('=')
        if (separator < 0) "$entry = (flag)"
        else "${entry.substring(0, separator).trim()} = ${entry.substring(separator + 1).trim()}"
    }
    return ToolTransformResult.Success(output.joinToString("\n"))
}

fun convertByteCapacity(input: String): ToolTransformResult {
    val match = Regex("^([0-9]+(?:\\.[0-9]+)?)\\s*(B|KB|MB|GB|TB|KiB|MiB|GiB|TiB)?$", RegexOption.IGNORE_CASE).matchEntire(input.trim())
        ?: return ToolTransformResult.Error("请输入字节数或容量，例如 1.5 MiB")
    val amount = match.groupValues[1].toDoubleOrNull() ?: return ToolTransformResult.Error("容量格式无效")
    val unit = match.groupValues[2].ifBlank { "B" }.lowercase()
    val multiplier = mapOf("b" to 1.0, "kb" to 1000.0, "mb" to 1_000_000.0, "gb" to 1_000_000_000.0, "tb" to 1_000_000_000_000.0, "kib" to 1024.0, "mib" to 1_048_576.0, "gib" to 1_073_741_824.0, "tib" to 1_099_511_627_776.0)[unit]
        ?: return ToolTransformResult.Error("容量单位无效")
    val bytes = amount * multiplier
    if (!bytes.isFinite() || bytes > Long.MAX_VALUE) return ToolTransformResult.Error("容量超出支持范围")
    fun format(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else "%.2f".format(value).trimEnd('0').trimEnd('.')
    return ToolTransformResult.Success(listOf(
        "字节: ${format(bytes)} B",
        "KiB: ${format(bytes / 1024)} KiB",
        "MiB: ${format(bytes / 1_048_576)} MiB",
        "GiB: ${format(bytes / 1_073_741_824)} GiB"
    ).joinToString("\n"))
}

fun summarizeUserAgent(input: String): ToolTransformResult {
    if (input.isBlank()) return ToolTransformResult.Error("请输入 User-Agent")
    val browser = Regex("(Edg|Chrome|Firefox|Version|CriOS|FxiOS)/([\\d.]+)").find(input)?.let {
        val name = when (it.groupValues[1]) { "Edg" -> "Edge"; "CriOS" -> "Chrome iOS"; "FxiOS" -> "Firefox iOS"; "Version" -> "Safari"; else -> it.groupValues[1] }
        "$name ${it.groupValues[2]}"
    } ?: "未知"
    val system = Regex("Android(?: ([\\d.]+))?|iPhone OS ([\\d_]+)|Windows NT ([\\d.]+)|Mac OS X ([\\d_]+)").find(input)?.let {
        when { it.groupValues[1].isNotBlank() -> "Android ${it.groupValues[1]}"; it.groupValues[2].isNotBlank() -> "iOS ${it.groupValues[2].replace('_', '.')}"; it.groupValues[3].isNotBlank() -> "Windows ${it.groupValues[3]}"; else -> "macOS ${it.groupValues[4].replace('_', '.')}" }
    } ?: "未知"
    return ToolTransformResult.Success("浏览器: $browser\n系统: $system\n设备: ${if (input.contains("Mobile", true) || input.contains("iPhone", true)) "移动设备" else "桌面设备"}")
}

private fun decodeBase64Bytes(value: String): ByteArray? = runCatching {
    Base64.getDecoder().decode(value.trim())
}.getOrNull()
