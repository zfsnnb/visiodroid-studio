package com.example.mycompose.shell

import android.util.Base64
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.crypto.spec.SecretKeySpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.SecretKeyFactory
import javax.crypto.Cipher
import java.security.MessageDigest
import kotlin.concurrent.thread
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.Mac

/**
 * 壳端资源解密器
 *
 * 负责：
 * 1. 读取 vds_config.json 中的 protection 字段
 * 2. 对 .enc 资源进行 AES 解密
 * 3. 兼容 KEY_DERIVATION（packageName + salt）
 */
/**
 * 壳端资源解密器 v2
 *
 * 支持 ProtectionProcessor v2 输出的多种加密格式：
 *   0x01 = AES-256-GCM（推荐）
 *   0x02 = AES-256-CBC + HMAC-SHA256
 *   0x03 = ChaCha20-Poly1305（API 28+，回退 AES-GCM）
 *
 * 加密文件格式（.enc）：
 *   [可选垃圾头: 0xDE,0xAD...] [1:algoId] [IV/Nonce] [密文(含Tag/HMAC)]
 *
 * vds_config.json 的 protection 块字段说明：
 *   enabled       : Boolean  — 是否启用保护
 *   algoId        : Int      — 算法 ID（默认 1）
 *   saltOrKey     : String   — 密钥Base64 或 PBKDF2盐Base64
 *   keyDerivation : Boolean  — true=saltOrKey为盐，false=为密钥
 *   junkInjection : Boolean  — 是否有垃圾数据包装
 */
/**
 * 开源版：资源解密器占位实现。
 *
 * 打包端已不再加密资源，这里不包含任何解密、密钥派生或反混淆算法，
 * 保留同名类仅为兼容既有调用点（`LocalServer`、`MainActivity`）。
 */
class AssetDecryptor(
    private val packageName: String,
    private val enabled: Boolean,
    private val algoId: Int,
    private val saltOrKeyBase64: String,
    private val keyDerivation: Boolean,
    private val envelopeVersion: Int = 0,
    private val buildId: String = "",
    private val junkInjection: Boolean,
    val memoryOnly: Boolean = false,
    private val sigWrapped: Boolean = false,
    private val sigFingerprint: String = "",
    private val resourceMap: Map<String, String> = emptyMap()
) {
    fun destroy() {}

    fun canDecrypt(file: File): Boolean = false

    fun mappedPath(relativePath: String): String? = resourceMap[relativePath.trimStart('/')]

    fun decrypt(file: File, relPath: String? = null): ByteArray? = null

    fun plainName(file: File): String = file.name.removeSuffix(".enc")

    fun plainMimeExt(file: File): String = plainName(file).substringAfterLast('.', "").lowercase()
}

class LocalServer(
    rootDir: File,
    private val decryptor: AssetDecryptor? = null,
    assetBasePath: String = ""
) {

    @Volatile
    var rootDir: File = rootDir
        private set

    fun updateRootDir(newDir: File) {
        this.rootDir = newDir
    }

    private var serverSocket: ServerSocket? = null

    /**
     * 企业级线程池：
     *   - 核心 4 线程，保持常驻以响应低流量
     *   - 最大 32 线程，应对页面资源并发加载高峰
     *   - 60 秒空闲后回收多余线程
     *   - CallerRunsPolicy：队列满时由调用线程执行，防止请求丢失
     */
    private val executor = ThreadPoolExecutor(
        4, 32, 60L, TimeUnit.SECONDS,
        SynchronousQueue(),
        ThreadPoolExecutor.CallerRunsPolicy()
    ).also { pool ->
        pool.threadFactory = ThreadFactory { r: Runnable ->
            Thread(r).apply {
                isDaemon = true
                name = "LocalServer-Worker"
            }
        }
    }

    /** 虚拟文件表：key = 相对路径（不含前导 /），value = (字节内容, MIME类型) */
    private val virtualFiles = ConcurrentHashMap<String, Pair<ByteArray, String>>()

    /** 实际绑定的端口号 */
    var actualPort: Int = 0
        private set

    private val loopbackAddress: InetAddress = InetAddress.getByName("127.0.0.1")

    private val assetBasePath = assetBasePath.trim().trim('/').takeIf { it.isNotBlank() }

    private val fallbackDirectories = (listOfNotNull("", this.assetBasePath) + listOf("src", "public", "assets", "dist", "build", "www", "static"))
        .distinct()

    // GMT 日期格式（ThreadLocal 确保线程安全，避免 synchronized 开销）
    private val gmtFormat: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial {
        SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT")
        }
    }

    // ── 虚拟文件管理 ─────────────────────────────────────────────────────────

    fun setVirtualFile(
        path: String,
        content: String,
        mimeType: String = "text/html; charset=utf-8"
    ) {
        virtualFiles[path.trimStart('/')] =
            Pair(content.toByteArray(Charsets.UTF_8), mimeType)
    }

    fun clearVirtualFile(path: String) {
        virtualFiles.remove(path.trimStart('/'))
    }

    fun clearAllVirtualFiles() {
        virtualFiles.clear()
    }

    // ── 生命周期 ─────────────────────────────────────────────────────────────

    fun start() {
        if (serverSocket?.isClosed == false) return

        val preferredPorts = listOf(5500, 5501, 5502, 5503, 5504)
        var bound = false
        for (port in preferredPorts) {
            try {
                // reuseAddress 必须在 bind 之前设置才有效，使用无参构造后手动 bind
                val ss = ServerSocket().apply {
                    reuseAddress = true
                    bind(java.net.InetSocketAddress(loopbackAddress, port), 128)
                }
                actualPort   = ss.localPort
                serverSocket = ss
                bound = true
                break
            } catch (_: Exception) {}
        }
        if (!bound) {
            val ss = ServerSocket().apply {
                reuseAddress = true
                bind(java.net.InetSocketAddress(loopbackAddress, 0), 128)
            }
            actualPort   = ss.localPort
            serverSocket = ss
        }

        val ss = serverSocket ?: return
        thread(isDaemon = true, name = "LocalServer-Accept-$actualPort") {
            while (!ss.isClosed) {
                try {
                    val socket = ss.accept()
                    executor.execute { handleConnection(socket) }
                } catch (_: Exception) {
                    break
                }
            }
        }
    }

    fun stop() {
        try { serverSocket?.close() } catch (_: Exception) {}
        executor.shutdownNow()
        serverSocket = null
        actualPort   = 0
    }

    // ── HTTP/1.1 Keep-Alive 连接管理 ─────────────────────────────────────────

    /**
     * 管理一条 TCP 长连接，循环处理多个 HTTP 请求（Keep-Alive）。
     *
     * 连接生命周期：
     *   1. 建立 TCP 连接，soTimeout = 30s（超时则视为空闲，关闭连接）
     *   2. 循环处理请求，直到：
     *      a. 客户端发送 Connection: close
     *      b. 30 秒内无新请求（SocketTimeoutException）
     *      c. 连接被对端关闭（readLine 返回 null）
     *      d. IO 异常
     */
    private fun handleConnection(socket: Socket) {
        try {
            socket.soTimeout = 30_000
            // 使用同一个 Reader 跨多次请求，避免 BufferedReader 内部缓冲混乱
            val input  = BufferedReader(
                InputStreamReader(socket.getInputStream(), Charsets.ISO_8859_1), 8192
            )
            val output = BufferedOutputStream(socket.getOutputStream(), 16_384)

            while (!socket.isClosed) {
                val keepAlive = handleRequest(input, output)
                output.flush()
                if (!keepAlive) break
            }
        } catch (_: SocketTimeoutException) {
            // Keep-Alive 空闲超时，正常关闭，无需日志
        } catch (_: Exception) {
            // 连接中断，正常关闭
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    /**
     * 处理单个 HTTP 请求。
     *
     * @return true  = 继续保持连接（Keep-Alive）
     *         false = 关闭连接
     */
    private fun handleRequest(
        reader: BufferedReader,
        output: BufferedOutputStream
    ): Boolean {

        // ── 解析请求行 ────────────────────────────────────────────────────────
        val requestLine = reader.readLine()?.trim() ?: return false
        val tokens = requestLine.split(" ")
        if (tokens.size < 2) return false

        val method      = tokens[0].uppercase()
        val httpVersion = if (tokens.size >= 3) tokens[2].uppercase() else "HTTP/1.0"
        val rawPath     = tokens[1].substringBefore("?").substringBefore("#")

        // ── 解析请求头（只提取关心的字段，其余丢弃）────────────────────────
        var connectionHeader = ""   // 显式 Connection 头
        var ifNoneMatch      = ""   // 条件请求：ETag 匹配检查

        while (true) {
            val line = reader.readLine() ?: break
            if (line.isEmpty()) break   // 空行 = 请求头结束
            val lower = line.lowercase()
            when {
                lower.startsWith("connection:")    ->
                    connectionHeader = line.substringAfter(":").trim().lowercase()
                lower.startsWith("if-none-match:") ->
                    ifNoneMatch = line.substringAfter(":").trim()
            }
        }

        // ── 判断是否维持 Keep-Alive ──────────────────────────────────────────
        // HTTP/1.1 默认 Keep-Alive；HTTP/1.0 默认 close；显式 Connection 头优先
        val keepAlive = when (connectionHeader) {
            "close"      -> false
            "keep-alive" -> true
            else         -> httpVersion == "HTTP/1.1"
        }

        // ── 只处理 GET / HEAD ─────────────────────────────────────────────────
        if (method != "GET" && method != "HEAD") {
            sendError(output, 405, "Method Not Allowed", method, keepAlive)
            return keepAlive
        }

        val decoded = try {
            URLDecoder.decode(rawPath, "UTF-8")
        } catch (_: Exception) { rawPath }.trimStart('/')

        // ── ① 虚拟文件优先（用户动态打包内容）→ no-store ─────────────────────
        val virtualKey   = decoded.ifEmpty { "index.html" }
        val virtualEntry = virtualFiles[virtualKey]
        if (virtualEntry != null) {
            val (body, mime) = virtualEntry
            sendVirtualResponse(
                output,
                code        = 200,
                statusText  = "OK",
                contentType = mime,
                body        = if (method == "HEAD") ByteArray(0) else body,
                keepAlive   = keepAlive
            )
            return keepAlive
        }

        // ── ② 磁盘文件查找 ────────────────────────────────────────────────────
        val canonicalRoot = rootDir.canonicalFile
        val targetFile    = findFileWithFallback(canonicalRoot, decoded)

        if (targetFile == null) {
            sendError(output, 404, "Not Found", decoded.ifEmpty { "/" }, keepAlive)
            return keepAlive
        }

        val mappedOriginalPath = targetFile.second
        val actualFile = targetFile.first
        val isEncrypted = actualFile.name.endsWith(".enc", ignoreCase = true) || mappedOriginalPath != null
        val mimeExt = if (isEncrypted) {
            mappedOriginalPath?.substringAfterLast('.', "")?.lowercase()
                ?: decryptor?.plainMimeExt(actualFile)
                ?: actualFile.name.removeSuffix(".enc").substringAfterLast('.', "").lowercase()
        } else {
            actualFile.extension.lowercase()
        }
        val mime = getMimeType(mimeExt)
        val lastModified = actualFile.lastModified()

        // ★ 企业级 ETag：文件大小 + 最后修改时间（APK 重装后文件时间戳变化）
        val etag = "\"${actualFile.length()}-$lastModified\""

        // ── ③ 304 Not Modified 检查（ETag 精确匹配）─────────────────────────
        //    If-None-Match 可能包含多个 ETag（逗号分隔）或通配符 *，此处精确匹配
        if (ifNoneMatch.isNotEmpty()) {
            val clientTags = ifNoneMatch.split(",").map { it.trim() }
            if (clientTags.contains(etag) || clientTags.contains("*")) {
                send304(output, etag, lastModified, keepAlive)
                return keepAlive
            }
        }

        // ── ④ 返回完整内容 ────────────────────────────────────────────────────
        val body = if (method == "HEAD") ByteArray(0) else {
            if (isEncrypted && decryptor != null) {
                // AAD 路径对齐逻辑：
                //   打包端（ProtectionProcessor）：aadPath = f.relativeTo(webDir) = "index.html"
                //                                           子目录示例 = "js/app.js"
                //   壳端 targetFile 在 filesDir/www/web/index.html.enc
                //   canonicalRoot = filesDir/www
                //   relativeTo(canonicalRoot) = "web/index.html.enc"
                //   去 .enc = "web/index.html"，再去第一段 "web/" = "index.html" ✓
                val relFromRoot = actualFile.relativeTo(canonicalRoot).path
                    .replace("\\", "/")
                    .let { if (it.endsWith(".enc")) it.removeSuffix(".enc") else it }
                // 移除第一个路径分量（"web"），与打包端 relativeTo(webDir) 对齐
                val aadRelPath = mappedOriginalPath ?: if (relFromRoot.contains('/')) {
                    relFromRoot.substringAfter('/')
                } else {
                    relFromRoot
                }
                val decrypted = decryptor.decrypt(actualFile, aadRelPath)
                if (decrypted != null) {
                    decrypted
                } else {
                    // 解密失败：不返回原始密文（避免浏览器显示乱码二进制）
                    sendError(output, 500, "Decryption Failed", relFromRoot, keepAlive)
                    return keepAlive
                }
            } else {
                actualFile.readBytes()
            }
        }
        sendAssetResponse(
            output, 200, "OK", mime, body,
            lastModified = lastModified,
            etag         = etag,
            keepAlive    = keepAlive
        )
        return keepAlive

    }

    // ── 文件查找 ─────────────────────────────────────────────────────────────

    private fun findFileWithFallback(canonicalRoot: File, relativePath: String): Pair<File, String?>? {
        mappedFileForRequest(canonicalRoot, relativePath)?.let { return it }

        if (relativePath.isEmpty()) {
            val direct = File(canonicalRoot, "index.html")
            if (direct.isFile) return direct to null
            val directEnc = File(canonicalRoot, "index.html.enc")
            if (directEnc.isFile) return directEnc to null

            fallbackDirectories.drop(1).forEach { dir ->
                val candidate = File(File(canonicalRoot, dir), "index.html")
                if (candidate.isFile) return candidate to null
                val candidateEnc = File(File(canonicalRoot, dir), "index.html.enc")
                if (candidateEnc.isFile) return candidateEnc to null
            }
            return null
        }

        for (dir in fallbackDirectories) {
            val base      = if (dir.isEmpty()) canonicalRoot else File(canonicalRoot, dir)
            val candidate = File(base, relativePath).canonicalFile

            if (!candidate.absolutePath.startsWith(canonicalRoot.absolutePath)) continue

            when {
                candidate.isFile -> return candidate to null
                File("${candidate.absolutePath}.enc").isFile -> return File("${candidate.absolutePath}.enc") to null
                candidate.isDirectory -> {
                    val index = File(candidate, "index.html")
                    if (index.isFile) return index to null
                    val indexEnc = File(candidate, "index.html.enc")
                    if (indexEnc.isFile) return indexEnc to null
                }
                else -> {
                    val withHtml = File(base, "$relativePath.html").canonicalFile
                    if (withHtml.isFile &&
                        withHtml.absolutePath.startsWith(canonicalRoot.absolutePath)) {
                        return withHtml to null
                    }
                    val withHtmlEnc = File("${withHtml.absolutePath}.enc").canonicalFile
                    if (withHtmlEnc.isFile &&
                        withHtmlEnc.absolutePath.startsWith(canonicalRoot.absolutePath)) {
                        return withHtmlEnc to null
                    }
                }
            }
        }
        return null
    }

    private fun mappedFileForRequest(canonicalRoot: File, requestPath: String): Pair<File, String?>? {
        val normalized = requestPath.trim('/').ifEmpty { "index.html" }
        val lookupKeys = buildList {
            add(normalized)
            assetBasePath?.let { base ->
                if (normalized == base) add("index.html")
                if (normalized.startsWith("$base/")) add(normalized.removePrefix("$base/"))
            }
            if (!normalized.contains('/')) add("index.html")
        }.distinct()

        for (lookup in lookupKeys) {
            val mapped = decryptor?.mappedPath(lookup) ?: continue
            val mappedFile = mappedFileForLookup(canonicalRoot, mapped) ?: continue
            return mappedFile to lookup
        }
        return null
    }

    private fun mappedFileForLookup(canonicalRoot: File, mappedPath: String): File? {
        val bases = listOfNotNull(assetBasePath, "").distinct()
        for (base in bases) {
            val candidate = if (base.isBlank()) File(canonicalRoot, mappedPath) else File(File(canonicalRoot, base), mappedPath)
            val canonical = candidate.canonicalFile
            if (canonical.isFile && canonical.absolutePath.startsWith(canonicalRoot.absolutePath)) return canonical
        }
        return null
    }

    // ── HTTP 响应构建 ─────────────────────────────────────────────────────────

    /**
     * 虚拟文件响应（用户打包内容）。
     * ★ no-store：不进入任何缓存，始终获取最新内容。
     *    配合 URL 中的时间戳参数（?_t=...）双重保障。
     */
    private fun sendVirtualResponse(
        output: BufferedOutputStream,
        code: Int,
        statusText: String,
        contentType: String,
        body: ByteArray,
        keepAlive: Boolean
    ) {
        val header = buildString {
            append("HTTP/1.1 $code $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: ${if (keepAlive) "keep-alive" else "close"}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Cache-Control: no-store\r\n")
            append("Pragma: no-cache\r\n")
            append("\r\n")
        }
        output.write(header.toByteArray(Charsets.US_ASCII))
        if (body.isNotEmpty()) output.write(body)
    }

    /**
     * 静态资源响应（来自 APK assets 的磁盘文件）。
     *
     * ★ 企业级三层缓存策略（见类注释）：
     *   • 文档类（HTML/JS/CSS）→ no-cache：每次向服务器验证，304 复用缓存体
     *   • 媒体类（图片/字体）  → public + 7天：APK 版本锁定，直接读缓存
     *   • 其他                 → no-cache：安全兜底
     *
     * ★ 用户数据安全说明：
     *   本方法仅影响 HTTP 响应缓存（HTTP Cache）。
     *   localStorage / IndexedDB / Cookie 属于 Web Storage，
     *   由浏览器独立管理，本方法完全不涉及，用户数据零风险。
     */
    private fun sendAssetResponse(
        output: BufferedOutputStream,
        code: Int,
        statusText: String,
        contentType: String,
        body: ByteArray,
        lastModified: Long = 0L,
        etag: String = "",
        keepAlive: Boolean
    ) {
        val cacheHeaders = getAssetCacheHeaders(contentType)
        val fmt = gmtFormat.get()!!

        val header = buildString {
            append("HTTP/1.1 $code $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: ${if (keepAlive) "keep-alive" else "close"}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append(cacheHeaders)
            if (etag.isNotEmpty())  append("ETag: $etag\r\n")
            if (lastModified > 0L)  append("Last-Modified: ${fmt.format(Date(lastModified))}\r\n")
            append("\r\n")
        }
        output.write(header.toByteArray(Charsets.US_ASCII))
        if (body.isNotEmpty()) output.write(body)
    }

    /**
     * 304 Not Modified（ETag 匹配，使用客户端本地缓存）。
     * 无响应体，只传输轻量响应头，极大节省带宽。
     */
    private fun send304(
        output: BufferedOutputStream,
        etag: String,
        lastModified: Long,
        keepAlive: Boolean
    ) {
        val fmt = gmtFormat.get()!!
        val header = buildString {
            append("HTTP/1.1 304 Not Modified\r\n")
            append("Connection: ${if (keepAlive) "keep-alive" else "close"}\r\n")
            append("ETag: $etag\r\n")
            if (lastModified > 0L) append("Last-Modified: ${fmt.format(Date(lastModified))}\r\n")
            append("\r\n")
        }
        output.write(header.toByteArray(Charsets.US_ASCII))
    }

    /**
     * ★ 核心方法：根据 MIME 类型返回对应的企业级缓存响应头字符串。
     *
     * 分层逻辑：
     *   1. 文档类（HTML/JS/CSS/JSON/XML/TXT）
     *      → no-cache, must-revalidate
     *      → 每次向服务器确认，内容未变则 304 节省传输
     *
     *   2. 媒体类（图片/字体/音频/视频）
     *      → public, max-age=604800, immutable
     *      → APK 版本内容固定，7天内直接使用缓存，无需任何网络请求
     *      → immutable 告知浏览器：缓存有效期内绝对不变，无需条件请求
     *      → APK 更新时入口 URL ?_v=版本号 变化，旧缓存自动失效
     *
     *   3. 其他（wasm、zip 等）
     *      → no-cache（保守兜底）
     */
    private fun getAssetCacheHeaders(mimeType: String): String {
        val base = mimeType.substringBefore(";").trim()
        return when {
            // 文档 / 脚本 / 样式 / 数据：每次向服务器验证，304 复用缓存体
            base == "text/html"                    ||
            base == "application/javascript"       ||
            base == "text/css"                     ||
            base == "application/json"             ||
            base == "application/ld+json"          ||
            base == "application/xml"              ||
            base == "text/xml"                     ||
            base == "text/plain"                   ||
            base == "text/csv"                     ||
            base == "text/yaml"                    ||
            base == "application/toml"             ||
            base == "application/graphql"          ||
            base == "text/cache-manifest"          ||
            base == "application/manifest+json"    ||
            base == "model/gltf+json"              ->
                "Cache-Control: no-cache, must-revalidate\r\n"

            // 媒体 / 字体 / 二进制：APK 版本内固定，7天内直接使用缓存
            base.startsWith("image/")  ||
            base.startsWith("font/")   ||
            base.startsWith("video/")  ||
            base.startsWith("audio/")  ||
            base == "application/vnd.ms-fontobject" ||
            base == "application/wasm"              ||
            base == "model/gltf-binary"             ||
            base == "model/obj"                     ->
                "Cache-Control: public, max-age=604800, immutable\r\n"

            // 其他（wasm 二进制、压缩包等）：保守 no-cache
            else -> "Cache-Control: no-cache\r\n"
        }
    }

    private fun sendError(
        output: BufferedOutputStream,
        code: Int,
        statusText: String,
        path: String,
        keepAlive: Boolean
    ) {
        val escapedPath = path
            .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        // ★ [FIX] 错误页加入「重试」和「返回」按钮，避免用户陷入无出路的错误页循环：
        //   1. 「重试」按钮调用 location.reload()，等同于下拉刷新
        //   2. 「返回」按钮先尝试 history.back()；若 history.length<=1（无历史可退），
        //      则通知原生 Bridge 调用 finish()
        //   这样即使原生返回键失效，用户依然可以通过页面内按钮找到出路。
        val (title, hint) = when (code) {
            404 -> Pair("找不到该文件", "请检查路径是否正确，或确认该文件已存在于应用目录中。路径区分大小写，请注意文件名拼写。")
            403 -> Pair("禁止访问", "无法访问该路径，请确认文件位于应用目录内，且没有目录穿越行为。")
            405 -> Pair("不支持的请求方式", "本地服务器仅支持 <code>GET</code> 和 <code>HEAD</code> 请求。")
            else -> Pair("服务器内部错误", "发生了未知错误，请尝试重试或重启应用。")
        }
        val html = """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no"/>
<meta name="theme-color" content="#0c0e13"/>
<title>$code · $title</title>
<style>
  *, *::before, *::after { box-sizing: border-box; margin: 0; padding: 0; }
  :root {
    --bg: #0c0e13; --surface: #13161e; --border: rgba(255,255,255,.07);
    --text: #d4d8e8; --muted: #555a6e; --accent: #6b9eff; --purple: #a07cfc;
  }
  body {
    font-family: -apple-system, BlinkMacSystemFont, "PingFang SC", "Segoe UI", sans-serif;
    background: var(--bg); color: var(--text);
    min-height: 100vh; display: flex;
    align-items: center; justify-content: center; padding: 20px;
  }
  .wrap { max-width: 420px; width: 100%; text-align: center; }
  .code-badge {
    display: inline-block;
    font-size: 11px; font-weight: 700; letter-spacing: .08em; text-transform: uppercase;
    color: var(--accent); background: rgba(107,158,255,.12);
    border: 1px solid rgba(107,158,255,.22);
    border-radius: 6px; padding: 4px 10px; margin-bottom: 20px;
  }
  .num {
    font-size: 96px; font-weight: 900; line-height: 1;
    background: linear-gradient(135deg, var(--accent) 0%, var(--purple) 100%);
    -webkit-background-clip: text; -webkit-text-fill-color: transparent;
    letter-spacing: -.04em; margin-bottom: 6px;
  }
  .title { font-size: 18px; font-weight: 600; color: #fff; margin-bottom: 24px; }
  .divider { height: 1px; background: var(--border); margin: 0 0 20px; }
  .path-label { font-size: 10px; font-weight: 600; letter-spacing: .1em; text-transform: uppercase; color: var(--muted); margin-bottom: 6px; text-align: left; }
  .path-box {
    background: var(--surface); border: 1px solid var(--border);
    border-radius: 10px; padding: 10px 14px;
    font-family: "SFMono-Regular", "Fira Code", Consolas, monospace;
    font-size: 12px; color: var(--accent);
    word-break: break-all; margin-bottom: 20px; text-align: left; line-height: 1.5;
  }
  .hint { font-size: 13px; color: var(--muted); line-height: 1.7; margin-bottom: 20px; text-align: left; }
  .hint code {
    background: rgba(160,124,252,.12); padding: 1px 5px;
    border-radius: 4px; font-family: monospace; color: var(--purple); font-size: 12px;
  }
  .btns { display: flex; gap: 10px; flex-direction: column; margin-bottom: 8px; }
  .btn {
    width: 100%; padding: 13px; border-radius: 12px; font-size: 14px; font-weight: 600;
    cursor: pointer; -webkit-tap-highlight-color: transparent;
    transition: opacity .15s, transform .1s; border: none;
  }
  .btn:active { opacity: .65; transform: scale(.98); }
  .btn-retry {
    background: linear-gradient(135deg, rgba(107,158,255,.2), rgba(160,124,252,.2));
    border: 1px solid rgba(107,158,255,.3); color: var(--accent);
  }
  .btn-back {
    background: var(--surface); border: 1px solid var(--border); color: var(--muted);
  }
  .footer { margin-top: 16px; font-size: 11px; color: #2e3042; letter-spacing: .03em; }
</style>
</head>
<body>
<div class="wrap">
  <div class="code-badge">HTTP $code</div>
  <div class="num">$code</div>
  <div class="title">$title</div>
  <div class="divider"></div>
  <div class="path-label">请求路径</div>
  <div class="path-box">/$escapedPath</div>
  <div class="hint">$hint</div>
  <div class="btns">
    <button class="btn btn-retry" onclick="location.reload()">重试</button>
    <button class="btn btn-back" onclick="goBack()">返回上一页</button>
  </div>
  <div class="footer">VisioDroid Shell &nbsp;·&nbsp; 本地服务器 &nbsp;:$actualPort</div>
</div>
<script>
function goBack() {
  if (history.length > 1) { history.back(); }
  else { var b = window.VDS || window.Shell; if (b && b.finish) b.finish(); else history.back(); }
}
</script>
</body>
</html>""".trimIndent()

        sendAssetResponse(
            output, code, statusText,
            "text/html; charset=utf-8",
            html.toByteArray(Charsets.UTF_8),
            keepAlive = keepAlive
        )
    }

    // ── MIME 类型映射 ─────────────────────────────────────────────────────────

    private fun getMimeType(ext: String): String = when (ext) {
        // ── 文档 / 标记语言 ───────────────────────────────────────────────────
        "html", "htm", "xhtml", "shtml"
                               -> "text/html; charset=utf-8"
        "css"                  -> "text/css; charset=utf-8"
        "js", "mjs", "cjs", "jsx", "ts", "tsx"
                               -> "application/javascript; charset=utf-8"
        "json", "jsonc", "json5"
                               -> "application/json; charset=utf-8"
        "json-ld", "jsonld"    -> "application/ld+json; charset=utf-8"
        "xml", "xsl", "xslt", "rss", "atom", "rdf"
                               -> "application/xml; charset=utf-8"
        "txt", "md", "markdown", "rst", "log", "ini", "conf", "cfg", "env"
                               -> "text/plain; charset=utf-8"
        "csv"                  -> "text/csv; charset=utf-8"
        "tsv"                  -> "text/tab-separated-values; charset=utf-8"
        "yaml", "yml"          -> "text/yaml; charset=utf-8"
        "toml"                 -> "application/toml; charset=utf-8"
        "graphql", "gql"       -> "application/graphql; charset=utf-8"
        "sql"                  -> "application/sql; charset=utf-8"
        "sh", "bash", "zsh", "fish", "ps1", "bat", "cmd"
                               -> "text/plain; charset=utf-8"
        "py", "rb", "php", "java", "kt", "kts", "go", "rs", "swift", "c", "cpp",
        "cc", "cxx", "h", "hpp", "cs", "dart", "lua", "r", "scala", "groovy",
        "clj", "ex", "exs", "erl", "hs", "ml", "vim", "el"
                               -> "text/plain; charset=utf-8"
        "vue", "svelte", "astro"
                               -> "text/plain; charset=utf-8"
        // ── WebAssembly ──────────────────────────────────────────────────────
        "wasm"                 -> "application/wasm"
        "wat"                  -> "text/plain; charset=utf-8"
        // ── 图片 ─────────────────────────────────────────────────────────────
        "png"                  -> "image/png"
        "jpg", "jpeg", "jpe"   -> "image/jpeg"
        "gif"                  -> "image/gif"
        "svg", "svgz"          -> "image/svg+xml"
        "webp"                 -> "image/webp"
        "ico", "cur"           -> "image/x-icon"
        "bmp"                  -> "image/bmp"
        "avif"                 -> "image/avif"
        "apng"                 -> "image/apng"
        "tif", "tiff"          -> "image/tiff"
        "heif", "heic"         -> "image/heif"
        "jxl"                  -> "image/jxl"
        "raw", "cr2", "nef", "arw"
                               -> "image/x-raw"
        // ── 字体 ─────────────────────────────────────────────────────────────
        "woff"                 -> "font/woff"
        "woff2"                -> "font/woff2"
        "ttf"                  -> "font/ttf"
        "otf"                  -> "font/otf"
        "eot"                  -> "application/vnd.ms-fontobject"
        // ── 音频 ─────────────────────────────────────────────────────────────
        "mp3"                  -> "audio/mpeg"
        "wav"                  -> "audio/wav"
        "ogg", "oga"           -> "audio/ogg"
        "aac"                  -> "audio/aac"
        "flac"                 -> "audio/flac"
        "opus"                 -> "audio/opus"
        "m4a"                  -> "audio/mp4"
        "weba"                 -> "audio/webm"
        "aiff", "aif"          -> "audio/aiff"
        "mid", "midi"          -> "audio/midi"
        "amr"                  -> "audio/amr"
        "3gp"                  -> "audio/3gpp"
        // ── 视频 ─────────────────────────────────────────────────────────────
        "mp4", "m4v"           -> "video/mp4"
        "webm"                 -> "video/webm"
        "ogv"                  -> "video/ogg"
        "avi"                  -> "video/x-msvideo"
        "mov", "qt"            -> "video/quicktime"
        "mkv"                  -> "video/x-matroska"
        "flv"                  -> "video/x-flv"
        "wmv"                  -> "video/x-ms-wmv"
        "3gpp", "3g2"          -> "video/3gpp"
        "ts", "m2ts", "mts"    -> "video/mp2t"
        "m3u8"                 -> "application/x-mpegurl"
        "mpd"                  -> "application/dash+xml"
        // ── 文档格式 ─────────────────────────────────────────────────────────
        "pdf"                  -> "application/pdf"
        "doc"                  -> "application/msword"
        "docx"                 -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls"                  -> "application/vnd.ms-excel"
        "xlsx"                 -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "ppt"                  -> "application/vnd.ms-powerpoint"
        "pptx"                 -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "odt"                  -> "application/vnd.oasis.opendocument.text"
        "ods"                  -> "application/vnd.oasis.opendocument.spreadsheet"
        "odp"                  -> "application/vnd.oasis.opendocument.presentation"
        "epub"                 -> "application/epub+zip"
        "rtf"                  -> "application/rtf"
        // ── 压缩 / 归档 ──────────────────────────────────────────────────────
        "zip"                  -> "application/zip"
        "gz", "gzip"           -> "application/gzip"
        "tar"                  -> "application/x-tar"
        "bz2"                  -> "application/x-bzip2"
        "xz"                   -> "application/x-xz"
        "7z"                   -> "application/x-7z-compressed"
        "rar"                  -> "application/x-rar-compressed"
        "zst"                  -> "application/zstd"
        // ── Android / Java ───────────────────────────────────────────────────
        "apk"                  -> "application/vnd.android.package-archive"
        "aab"                  -> "application/x-authorware-bin"
        "dex"                  -> "application/vnd.android.dex"
        "jar"                  -> "application/java-archive"
        "class"                -> "application/java-vm"
        // ── 数据 / 序列化 ─────────────────────────────────────────────────────
        "pb", "proto"          -> "application/octet-stream"
        "msgpack"              -> "application/msgpack"
        "cbor"                 -> "application/cbor"
        "parquet"              -> "application/octet-stream"
        // ── 着色器 / 3D ───────────────────────────────────────────────────────
        "glsl", "vert", "frag", "geom", "comp", "tesc", "tese"
                               -> "text/plain; charset=utf-8"
        "gltf"                 -> "model/gltf+json"
        "glb"                  -> "model/gltf-binary"
        "obj"                  -> "model/obj"
        "mtl"                  -> "model/mtl"
        "fbx", "stl", "ply", "dae"
                               -> "application/octet-stream"
        // ── 证书 / 密钥 ───────────────────────────────────────────────────────
        "pem", "crt", "cer", "key"
                               -> "application/x-pem-file"
        "p12", "pfx"           -> "application/x-pkcs12"
        // ── 其他常见格式 ─────────────────────────────────────────────────────
        "manifest"             -> "text/cache-manifest; charset=utf-8"
        "webmanifest"          -> "application/manifest+json; charset=utf-8"
        "map"                  -> "application/json; charset=utf-8"
        "htaccess"             -> "text/plain; charset=utf-8"
        "xpi"                  -> "application/x-xpinstall"
        "dmg"                  -> "application/x-apple-diskimage"
        "exe", "msi"           -> "application/x-msdownload"
        "swf"                  -> "application/x-shockwave-flash"
        else                   -> "application/octet-stream"
    }
}
