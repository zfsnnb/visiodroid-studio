package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * 轻量级本地 HTTP 服务器
 *
 * 将指定目录映射为 http://127.0.0.1:<port>/，用于在 WebView 预览中替代
 * file:// 协议，从而完整支持：
 *   - AJAX / fetch 请求
 *   - ES 模块化 JS (import / export)
 *   - 跨文件相对路径资源引用（CSS、图片、字体等）
 *
 * ⚡ 优化点：
 *   - 全局单例（companion object）：服务器在 App 生命周期内只启动一次，
 *     切换 PreviewScreen 无需重新绑定端口，彻底消除每次进入预览时的启动延迟。
 *   - 固定端口（5500，冲突时自动顺延），浏览器可稳定访问
 *   - start() 幂等：已运行时直接返回，不重建 Socket
 *   - rootDir 可在运行中切换（updateRootDir），无需重启服务器
 *   - 虚拟文件覆盖（内存内容优先于磁盘文件，用于实时预览编辑器内容）
 *   - 回退目录搜索（兼容 src/, public/, assets/, dist/ 等常见前端目录结构）
 *   - 线程池复用（CachedThreadPool 替代 per-connection 裸线程，减少开销）
 *   - 静态资源（图片/字体/媒体）允许浏览器缓存 1 小时，避免重复读盘
 *   - 响应输出使用 BufferedOutputStream，减少系统调用次数
 *
 * 🔒 安全：ServerSocket 仅绑定到本地回环地址 127.0.0.1，
 *    局域网及其他网络接口均无法访问本服务，防止外部设备越权调用。
 */
class LocalServer(rootDir: File) {

    // ── rootDir 可在运行中热切换，无需重启服务器 ───────────────────────────
    @Volatile
    var rootDir: File = rootDir
        private set

    fun updateRootDir(newDir: File) {
        this.rootDir = newDir
    }

    private var serverSocket: ServerSocket? = null

    /**
     * ⚡ 线程池：复用线程，避免每次请求都创建/销毁线程的开销。
     * CachedThreadPool 空闲 60s 后自动回收，适合请求量不稳定的场景。
     */
    private val executor = Executors.newCachedThreadPool { r ->
        Thread(r).apply {
            isDaemon = true
            name = "LocalServer-Worker"
        }
    }

    /**
     * 虚拟文件表：key = 相对路径（不含前导 /），value = (字节内容, MIME类型)
     * 虚拟文件优先于磁盘上的同名文件返回。
     */
    private val virtualFiles = ConcurrentHashMap<String, Pair<ByteArray, String>>()

    /** 当前实时预览页面占用的虚拟路径，用于切换文件时清理旧页面。 */
    @Volatile
    private var previewDocumentPath: String? = null

    /**
     * 实际绑定的端口号。固定端口策略：优先 5500，冲突时顺延至 5504，
     * 全部冲突则回退为系统随机端口。
     */
    var actualPort: Int = 0
        private set

    /**
     * 🔒 安全：仅绑定本地回环地址，拒绝来自局域网或外网的连接。
     */
    private val loopbackAddress: InetAddress = InetAddress.getByName("127.0.0.1")

    /**
     * 常见前端项目目录回退列表，用于找不到文件时自动搜索子目录。
     */
    private val fallbackDirectories = listOf(
        "",                  // 根目录
        "src",               // 常见源码目录
        "public",            // 常见静态资源目录
        "assets",            // 资源目录
        "dist",              // 构建输出目录
        "build",             // 构建目录
        "www",               // Cordova/Ionic 目录
        "src/main/assets",   // Android 结构
        "static"             // Vue/Nuxt 静态目录
    )

    // ──────────────────────────────────────────────────────────────────────────
    // 单例管理：全 App 生命周期复用监听实例，通过切换根目录服务当前预览项目。
    // ──────────────────────────────────────────────────────────────────────────

    companion object {
        @Volatile
        private var INSTANCE: LocalServer? = null

        /**
         * 获取全局唯一的 LocalServer 实例。
         *
         * 首次调用时创建并启动服务器；后续调用直接返回已有实例并热切换 rootDir。
         * 服务器在整个 App 生命周期内只绑定一次端口，彻底消除每次打开预览时的
         * "正在连接本地服务器" 等待。
         */
        fun getInstance(rootDir: File): LocalServer {
            val existing = INSTANCE
            if (existing != null && existing.serverSocket?.isClosed == false) {
                existing.updateRootDir(rootDir)
                return existing
            }
            return synchronized(this) {
                val doubleCheck = INSTANCE
                if (doubleCheck != null && doubleCheck.serverSocket?.isClosed == false) {
                    doubleCheck.updateRootDir(rootDir)
                    doubleCheck
                } else {
                    LocalServer(rootDir).also {
                        it.start()
                        INSTANCE = it
                    }
                }
            }
        }

        /**
         * 彻底停止服务器并清除单例（仅在 App 退出时调用）。
         */
        fun destroyInstance() {
            synchronized(this) {
                INSTANCE?.stopInternal()
                INSTANCE = null
            }
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    // 虚拟文件管理
    // ──────────────────────────────────────────────────────────────────────────

    fun setVirtualFile(
        path: String,
        content: String,
        mimeType: String = "text/html; charset=utf-8"
    ) {
        virtualFiles[path.trimStart('/')] =
            Pair(content.toByteArray(Charsets.UTF_8), mimeType)
    }

    /**
     * 注册当前预览页面：路径使用项目内的真实文件相对路径，
     * 同时清除上一次预览占用的路径，避免旧虚拟文件残留。
     */
    fun setPreviewDocument(path: String, content: String) {
        val key = path.trimStart('/').ifEmpty { "index.html" }
        previewDocumentPath?.takeIf { it != key }?.let { virtualFiles.remove(it) }
        previewDocumentPath = key
        virtualFiles[key] = Pair(content.toByteArray(Charsets.UTF_8), "text/html; charset=utf-8")
    }

    fun clearVirtualFile(path: String) {
        virtualFiles.remove(path.trimStart('/'))
    }

    fun clearAllVirtualFiles() {
        virtualFiles.clear()
        previewDocumentPath = null
    }

    // ──────────────────────────────────────────────────────────────────────────
    // 生命周期
    // ──────────────────────────────────────────────────────────────────────────

    /**
     * ⚡ 幂等启动：已在运行时直接返回，不重建 Socket。
     * 端口策略：5500 → 5501 → 5502 → 5503 → 5504 → 随机（最后兜底）。
     *
     * 🔒 安全：所有 ServerSocket 均绑定到 127.0.0.1，不对外网或局域网开放。
     */
    fun start() {
        // ⭐ 关键：已运行则直接返回，不重启
        if (serverSocket?.isClosed == false) return

        val preferredPorts = listOf(5500, 5501, 5502, 5503, 5504)
        var bound = false
        for (port in preferredPorts) {
            try {
                // 🔒 绑定到 127.0.0.1；reuseAddress 必须在 bind 前设置
                val ss = ServerSocket().apply {
                    reuseAddress = true
                    bind(java.net.InetSocketAddress(loopbackAddress, port), 50)
                }
                actualPort = ss.localPort
                serverSocket = ss
                bound = true
                break
            } catch (_: Exception) {
                // 端口被占用，尝试下一个
            }
        }
        if (!bound) {
            // 全部固定端口冲突时降级为随机端口，仍然绑定到 127.0.0.1
            val ss = ServerSocket().apply {
                reuseAddress = true
                bind(java.net.InetSocketAddress(loopbackAddress, 0), 50)
            }
            actualPort = ss.localPort
            serverSocket = ss
        }

        val ss = serverSocket ?: return
        // ⚡ Accept 线程只负责接受连接，具体处理交给线程池
        thread(isDaemon = true, name = "LocalServer-Accept-$actualPort") {
            while (!ss.isClosed) {
                try {
                    val socket = ss.accept()
                    // ⚡ 线程池复用，减少线程创建销毁开销
                    executor.execute { handleRequest(socket) }
                } catch (_: Exception) {
                    break
                }
            }
        }
    }

    /**
     * 外部调用的 stop()：对单例实例，只清理虚拟文件，不真正关闭端口。
     * 真正关闭请使用 [destroyInstance]（仅在 App 退出时）。
     */
    fun stop() {
        // 单例模式下，PreviewScreen 销毁时只清理虚拟文件，不关闭 ServerSocket
        // 这样下次进入预览无需重新绑定端口
        clearAllVirtualFiles()
    }

    /**
     * 内部完整停止（只由 destroyInstance 调用）。
     */
    private fun stopInternal() {
        try { serverSocket?.close() } catch (_: Exception) {}
        executor.shutdownNow()
        serverSocket = null
        actualPort = 0
        clearAllVirtualFiles()
    }

    // ──────────────────────────────────────────────────────────────────────────
    // 请求处理
    // ──────────────────────────────────────────────────────────────────────────

    private fun handleRequest(socket: Socket) {
        try {
            socket.use { sock ->
                // ⚡ 设置 Socket 超时，防止恶意/慢速连接占用线程池资源
                sock.soTimeout = 5_000

                val reader = sock.getInputStream().bufferedReader(Charsets.ISO_8859_1)

                val requestLine = reader.readLine()?.trim() ?: return
                val tokens = requestLine.split(" ")
                if (tokens.size < 2) return
                val method = tokens[0].uppercase()

                // 消耗请求头，防止后续读取阻塞
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                }

                if (method != "GET" && method != "HEAD") {
                    sendError(sock, 405, "Method Not Allowed", method)
                    return
                }

                val rawPath  = tokens[1].substringBefore("?").substringBefore("#")
                val decoded  = try {
                    URLDecoder.decode(rawPath, "UTF-8")
                } catch (_: Exception) { rawPath }.trimStart('/')

                // ① 优先检查虚拟文件
                val virtualKey   = decoded.ifEmpty { "index.html" }
                val virtualEntry = virtualFiles[virtualKey]
                if (virtualEntry != null) {
                    val (body, mime) = virtualEntry
                    sendResponse(
                        sock, 200, "OK", mime,
                        if (method == "HEAD") ByteArray(0) else body,
                        isStaticAsset = false  // 虚拟文件（实时预览）永不缓存
                    )
                    return
                }

                // ② 智能文件查找：先精确匹配，再通过回退目录查找
                val canonicalRoot = rootDir.canonicalFile
                val targetFile    = findFileWithFallback(canonicalRoot, decoded)

                if (targetFile == null) {
                    sendError(sock, 404, "Not Found", decoded.ifEmpty { "/" })
                    return
                }

                val ext  = targetFile.extension.lowercase()
                val mime = getMimeType(ext)
                val body = if (method == "HEAD") ByteArray(0) else targetFile.readBytes()
                val cacheControl = when {
                    !isStaticAsset(ext) -> "no-cache, no-store"
                    hasContentFingerprint(targetFile.name) -> "public, max-age=31536000, immutable"
                    else -> "no-cache, max-age=0, must-revalidate"
                }
                sendResponse(sock, 200, "OK", mime, body, cacheControl = cacheControl)
            }
        } catch (_: Exception) {
            // 单个请求的异常不影响服务器继续运行
        }
    }

    /**
     * 判断是否为可缓存的静态资源（图片/字体/媒体），这类文件在预览期间不会变化。
     */
    private fun isStaticAsset(ext: String): Boolean = ext in setOf(
        // 图片
        "png", "jpg", "jpeg", "jpe", "gif", "svg", "svgz", "webp", "ico", "cur",
        "bmp", "avif", "apng", "tif", "tiff", "heif", "heic", "jxl",
        // 字体
        "woff", "woff2", "ttf", "otf", "eot",
        // 音频
        "mp3", "wav", "ogg", "oga", "aac", "flac", "opus", "m4a", "weba",
        "aiff", "aif", "mid", "midi", "amr",
        // 视频
        "mp4", "m4v", "webm", "ogv", "avi", "mov", "qt", "mkv", "flv",
        "wmv", "3gp", "3gpp", "3g2",
        // WebAssembly
        "wasm",
        // 3D / 二进制
        "glb"
    )

    private fun hasContentFingerprint(fileName: String): Boolean =
        Regex("(?:^|[._-])[0-9a-fA-F]{8,}(?=[._-]|$)").containsMatchIn(fileName)

    /**
     * 智能文件查找逻辑：
     * 1. 在各个候选目录中直接查找该相对路径
     * 2. 如果是目录，尝试返回其 index.html
     * 3. 尝试补充 .html 后缀
     * 4. 防止目录穿越攻击
     */
    private fun findFileWithFallback(canonicalRoot: File, relativePath: String): File? {
        if (relativePath.isEmpty()) {
            // 根路径：返回 index.html
            return File(canonicalRoot, "index.html").takeIf { it.isFile }
                ?: fallbackDirectories.drop(1).map { dir ->
                    File(File(canonicalRoot, dir), "index.html")
                }.firstOrNull { it.isFile }
        }

        for (dir in fallbackDirectories) {
            val base      = if (dir.isEmpty()) canonicalRoot else File(canonicalRoot, dir)
            val candidate = File(base, relativePath).canonicalFile

            // 防目录穿越
            if (!candidate.absolutePath.startsWith(canonicalRoot.absolutePath)) continue

            when {
                // 精确文件命中
                candidate.isFile -> return candidate
                // 是目录 → 找 index.html
                candidate.isDirectory -> {
                    val index = File(candidate, "index.html")
                    if (index.isFile) return index
                }
                // 尝试补 .html 后缀
                else -> {
                    val withHtml = File(base, "$relativePath.html").canonicalFile
                    if (withHtml.isFile &&
                        withHtml.absolutePath.startsWith(canonicalRoot.absolutePath)) {
                        return withHtml
                    }
                }
            }
        }
        return null
    }

    // ──────────────────────────────────────────────────────────────────────────
    // HTTP 响应工具
    // ──────────────────────────────────────────────────────────────────────────

    private fun sendResponse(
        socket: Socket,
        code: Int,
        statusText: String,
        contentType: String,
        body: ByteArray,
        isStaticAsset: Boolean = false,
        cacheControl: String = if (isStaticAsset) "public, max-age=31536000, immutable" else "no-cache, no-store"
    ) {
        val header = buildString {
            append("HTTP/1.1 $code $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            // ⚡ 静态资源复用连接，减少 TCP 握手次数；动态内容（实时预览）关闭连接
            append(if (isStaticAsset) "Connection: keep-alive\r\n" else "Connection: close\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Cache-Control: $cacheControl\r\n")
            append("\r\n")
        }

        // ⚡ BufferedOutputStream 批量写出，减少系统调用次数
        val out = socket.getOutputStream().buffered(8192)
        out.write(header.toByteArray(Charsets.US_ASCII))
        if (body.isNotEmpty()) out.write(body)
        out.flush()
    }

    private fun sendError(socket: Socket, code: Int, statusText: String, path: String) {
        val (_, title, hint) = when (code) {
            404 -> Triple(
                "", "找不到该文件",
                "请检查路径是否正确，或确认该文件已存在于项目目录中。路径区分大小写，请注意文件名拼写。"
            )
            403 -> Triple(
                "", "禁止访问",
                "无法访问该路径，请确认文件位于项目目录内，且没有目录穿越行为。"
            )
            405 -> Triple(
                "", "不支持的请求方式",
                "本地预览服务器仅支持 <code>GET</code> 和 <code>HEAD</code> 请求。"
            )
            else -> Triple(
                "", "服务器内部错误",
                "发生了未知错误，请尝试刷新页面或重启预览服务器。"
            )
        }
        val escapedPath = path
            .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

        val html = """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1"/>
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
    word-break: break-all; margin-bottom: 20px; text-align: left;
    line-height: 1.5;
  }
  .hint { font-size: 13px; color: var(--muted); line-height: 1.7; margin-bottom: 28px; text-align: left; }
  .hint code {
    background: rgba(160,124,252,.12); padding: 1px 5px;
    border-radius: 4px; font-family: monospace; color: var(--purple); font-size: 12px;
  }
  .btn {
    width: 100%; padding: 13px; border-radius: 12px;
    background: linear-gradient(135deg, rgba(107,158,255,.15), rgba(160,124,252,.15));
    border: 1px solid rgba(107,158,255,.25);
    color: var(--accent); font-size: 14px; font-weight: 600;
    cursor: pointer; -webkit-tap-highlight-color: transparent;
    transition: opacity .15s, transform .1s;
  }
  .btn:active { opacity: .65; transform: scale(.98); }
  .footer { margin-top: 20px; font-size: 11px; color: #2e3042; letter-spacing: .03em; }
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
  <button class="btn" onclick="history.length>1?history.back():window.close()">← 返回上一页</button>
  <div class="footer">VisioDroid Studio &nbsp;·&nbsp; 预览服务器 &nbsp;:$actualPort</div>
</div>
</body>
</html>""".trimIndent()

        sendResponse(
            socket, code, statusText,
            "text/html; charset=utf-8",
            html.toByteArray(Charsets.UTF_8)
        )
    }

    // ──────────────────────────────────────────────────────────────────────────
    // MIME 类型映射
    // ──────────────────────────────────────────────────────────────────────────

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
