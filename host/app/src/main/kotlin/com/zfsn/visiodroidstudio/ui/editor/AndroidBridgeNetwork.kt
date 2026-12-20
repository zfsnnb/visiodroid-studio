package com.zfsn.visiodroidstudio.ui.editor

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * AndroidBridgeNetwork — 网络请求 / HTTP / 连通性检测 原生能力扩展
 *
 * 挂载方式：
 *   webView.addJavascriptInterface(AndroidBridgeNetwork(ctx, webView, projectDir), "VDSNet")
 *
 * JS 调用示例：
 *   VDSNet.httpGet("https://api.example.com/data", "onData");
 *   VDSNet.httpPost("https://api.example.com/post", "{\"key\":\"val\"}", "application/json", "onPost");
 *   var ping = JSON.parse(VDSNet.ping("8.8.8.8", 53, 3000));
 *
 * ⚠ 网络请求在独立线程池中执行，不阻塞 JS 线程。
 * ⚠ 所有方法均校验来源为 127.0.0.1。
 */
class AndroidBridgeNetwork(
    private val context: Context,
    private val webView: WebView,
    private val projectDir: File
) {

    @Volatile private var _currentPageUrl: String = ""
    internal fun onPageUrl(url: String) { _currentPageUrl = url }

    private fun isCallerTrusted(): Boolean {
        return isTrustedPreviewTopLevelUrl(_currentPageUrl)
    }

    private fun runOnMain(block: () -> Unit) = webView.post(block)
    private fun evalJs(script: String) { runOnMain {
        if (!isTrustedPreviewTopLevelUrl(_currentPageUrl)) return@runOnMain
        webView.evaluateJavascript(script, null)
    } }
    private fun buildCallback(callbackName: String?, vararg args: String): String {
        if (callbackName.isNullOrBlank()) return ""
        val joined = args.joinToString(",")
        return "(function(){try{if(typeof window[${JSONObject.quote(callbackName)}]==='function')" +
                "{window[${JSONObject.quote(callbackName)}]($joined);}}catch(e){console.error(e);}})();"
    }
    private fun buildErrorJson(msg: String) =
        JSONObject().apply { put("success", false); put("error", msg) }.toString()

    /** 网络请求线程池：核心2，最大8，队列100 */
    private val netExecutor = ThreadPoolExecutor(
        2, 8, 60L, TimeUnit.SECONDS, LinkedBlockingQueue(100)
    ) { r -> Thread(r).apply { isDaemon = true; name = "VDSNet-Worker" } }

    companion object {
        private const val DEFAULT_TIMEOUT_MS = 15_000
        private const val MAX_RESPONSE_SIZE  = 2 * 1024 * 1024 // 2MB
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 27. HTTP 请求
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 发送 HTTP GET 请求（异步）。
     *
     * @param urlStr      请求 URL
     * @param callbackFn  JS 回调，参数为 {success, status, body, headers, error}
     * @param timeoutMs   超时毫秒，默认 15000
     *
     * JS: VDSNet.httpGet("https://api.github.com/zen", "onGet");
     *     function onGet(jsonStr) {
     *       var r = JSON.parse(jsonStr);
     *       if (r.success) console.log("响应:", r.body);
     *     }
     */
    @JavascriptInterface
    fun httpGet(urlStr: String, callbackFn: String = "", timeoutMs: Int = DEFAULT_TIMEOUT_MS): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        netExecutor.execute {
            val result = try {
                doHttpRequest(urlStr, "GET", null, null, timeoutMs)
            } catch (e: Exception) {
                buildErrorJson(e.message ?: "请求失败")
            }
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(result)))
        }
        return JSONObject().apply { put("success", true); put("async", true) }.toString()
    }

    /**
     * 发送 HTTP POST 请求（异步）。
     *
     * @param urlStr      请求 URL
     * @param body        请求体字符串
     * @param contentType Content-Type，默认 "application/json"
     * @param callbackFn  JS 回调，参数为 {success, status, body, headers, error}
     * @param timeoutMs   超时毫秒，默认 15000
     *
     * JS: VDSNet.httpPost("https://httpbin.org/post", JSON.stringify({key:"val"}), "application/json", "onPost");
     */
    @JavascriptInterface
    fun httpPost(
        urlStr: String,
        body: String,
        contentType: String = "application/json",
        callbackFn: String = "",
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        netExecutor.execute {
            val result = try {
                doHttpRequest(urlStr, "POST", body, contentType, timeoutMs)
            } catch (e: Exception) {
                buildErrorJson(e.message ?: "请求失败")
            }
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(result)))
        }
        return JSONObject().apply { put("success", true); put("async", true) }.toString()
    }

    /**
     * 发送带自定义 Headers 的 HTTP 请求（异步）。
     *
     * @param urlStr      请求 URL
     * @param method      HTTP 方法（GET/POST/PUT/DELETE/PATCH）
     * @param body        请求体（GET/DELETE 时传空字符串 ""）
     * @param headersJson 请求头 JSON 对象字符串，如 {"Authorization":"Bearer xxx","Accept":"application/json"}
     * @param callbackFn  JS 回调
     * @param timeoutMs   超时毫秒
     *
     * JS: VDSNet.httpRequest(
     *       "https://api.example.com/v1/users",
     *       "GET", "",
     *       JSON.stringify({"Authorization": "Bearer token123"}),
     *       "onUsers"
     *     );
     */
    @JavascriptInterface
    fun httpRequest(
        urlStr: String,
        method: String = "GET",
        body: String = "",
        headersJson: String = "{}",
        callbackFn: String = "",
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val allowedMethods = setOf("GET", "POST", "PUT", "DELETE", "PATCH", "HEAD", "OPTIONS")
        val m = method.uppercase()
        if (m !in allowedMethods) return buildErrorJson("不支持的 HTTP 方法: $method")
        netExecutor.execute {
            val result = try {
                val headers = runCatching { JSONObject(headersJson) }.getOrDefault(JSONObject())
                doHttpRequestWithHeaders(urlStr, m, body.ifBlank { null }, headers, timeoutMs)
            } catch (e: Exception) {
                buildErrorJson(e.message ?: "请求失败")
            }
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(result)))
        }
        return JSONObject().apply { put("success", true); put("async", true) }.toString()
    }

    /**
     * 下载文件到指定本地路径（异步）。
     *
     * @param urlStr     下载 URL
     * @param savePath   保存绝对路径（如 "/data/data/com.xxx/files/download.zip"）
     * @param callbackFn JS 回调，参数为 {success, filePath, size, error}
     * @param timeoutMs  超时毫秒，默认 60000（下载可能较慢）
     *
     * JS: VDSNet.downloadFile(
     *       "https://example.com/file.zip",
     *       "/data/data/com.example/files/file.zip",
     *       "onDownload"
     *     );
     */
    @JavascriptInterface
    fun downloadFile(
        urlStr: String,
        savePath: String,
        callbackFn: String = "",
        timeoutMs: Int = 60_000
    ): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        netExecutor.execute {
            val result = try {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = timeoutMs
                    readTimeout    = timeoutMs
                    requestMethod  = "GET"
                    setRequestProperty("User-Agent", "VisioDroidStudio/1.0")
                }
                val file = File(savePath)
                file.parentFile?.mkdirs()
                conn.inputStream.use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                }
                conn.disconnect()
                JSONObject().apply {
                    put("success",  true)
                    put("filePath", savePath)
                    put("size",     file.length())
                }.toString()
            } catch (e: Exception) {
                buildErrorJson(e.message ?: "下载失败")
            }
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(result)))
        }
        return JSONObject().apply { put("success", true); put("async", true) }.toString()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 28. 连通性检测
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 测试到指定主机+端口的 TCP 连通性（同步，建议在小超时内调用）。
     *
     * @param host      主机名或 IP 地址
     * @param port      端口号
     * @param timeoutMs 超时毫秒，默认 3000
     * @return JSON: {success, host, port, reachable, latencyMs, error}
     *
     * JS: var r = JSON.parse(VDSNet.ping("8.8.8.8", 53, 3000));
     *     console.log("连通:", r.reachable, "延迟:", r.latencyMs, "ms");
     */
    @JavascriptInterface
    fun ping(host: String, port: Int = 80, timeoutMs: Int = 3000): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val start = System.currentTimeMillis()
            val reachable = try {
                Socket().use { it.connect(InetSocketAddress(host, port), timeoutMs); true }
            } catch (_: Exception) { false }
            val latency = System.currentTimeMillis() - start
            JSONObject().apply {
                put("success",   true)
                put("host",      host)
                put("port",      port)
                put("reachable", reachable)
                put("latencyMs", latency)
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "Ping 失败")
        }
    }

    /**
     * 获取详细的网络连通性信息（WiFi / 移动数据 / 类型 / 速度等）。
     *
     * @return JSON: {success, connected, type, wifi, cellular, vpn, downstreamBandwidthKbps, upstreamBandwidthKbps}
     *
     * JS: var net = JSON.parse(VDSNet.getDetailedNetworkInfo());
     */
    @JavascriptInterface
    fun getDetailedNetworkInfo(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val network = cm.activeNetwork
                val caps = cm.getNetworkCapabilities(network)
                JSONObject().apply {
                    put("success",   true)
                    put("connected", network != null && caps != null)
                    put("wifi",      caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ?: false)
                    put("cellular",  caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ?: false)
                    put("ethernet",  caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ?: false)
                    put("vpn",       caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ?: false)
                    put("internet",  caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ?: false)
                    put("validated", caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ?: false)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put("downstreamBandwidthKbps", caps?.linkDownstreamBandwidthKbps ?: -1)
                        put("upstreamBandwidthKbps",   caps?.linkUpstreamBandwidthKbps ?: -1)
                    }
                    put("type", when {
                        caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)     == true -> "wifi"
                        caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "cellular"
                        caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "ethernet"
                        caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN)      == true -> "vpn"
                        else -> "none"
                    })
                }.toString()
            } else {
                @Suppress("DEPRECATION")
                val info = cm.activeNetworkInfo
                JSONObject().apply {
                    put("success",   true)
                    put("connected", info?.isConnected ?: false)
                    put("type",      info?.typeName ?: "none")
                }.toString()
            }
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "获取网络信息失败")
        }
    }

    /**
     * 解析域名 IP 地址（异步）。
     *
     * @param hostname   域名（如 "www.google.com"）
     * @param callbackFn JS 回调，参数为 {success, hostname, addresses, error}
     *
     * JS: VDSNet.resolveDns("www.baidu.com", "onDns");
     */
    @JavascriptInterface
    fun resolveDns(hostname: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        netExecutor.execute {
            val result = try {
                val addresses = java.net.InetAddress.getAllByName(hostname)
                JSONObject().apply {
                    put("success",   true)
                    put("hostname",  hostname)
                    put("addresses", JSONArray(addresses.map { it.hostAddress }))
                }.toString()
            } catch (e: Exception) {
                buildErrorJson("DNS 解析失败: ${e.message}")
            }
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(result)))
        }
        return JSONObject().apply { put("success", true); put("async", true) }.toString()
    }

    // ── 内部：执行 HTTP 请求 ──────────────────────────────────────────────────

    private fun doHttpRequest(
        urlStr: String,
        method: String,
        body: String?,
        contentType: String?,
        timeoutMs: Int
    ): String = doHttpRequestWithHeaders(urlStr, method, body, JSONObject().apply {
        if (contentType != null) put("Content-Type", contentType)
    }, timeoutMs)

    private fun doHttpRequestWithHeaders(
        urlStr: String,
        method: String,
        body: String?,
        headers: JSONObject,
        timeoutMs: Int
    ): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = timeoutMs
            readTimeout    = timeoutMs
            doInput = true
            setRequestProperty("User-Agent", "VisioDroidStudio/1.0")
            headers.keys().forEach { k -> setRequestProperty(k, headers.getString(k)) }
            if (body != null && body.isNotEmpty()) {
                doOutput = true
                OutputStreamWriter(outputStream, Charsets.UTF_8).use { it.write(body) }
            }
        }
        val status = conn.responseCode
        val stream = if (status < 400) conn.inputStream else conn.errorStream
        val responseBody = stream?.let { s ->
            BufferedReader(InputStreamReader(s, Charsets.UTF_8)).use { reader ->
                val sb = StringBuilder()
                var line: String?
                var total = 0
                while (reader.readLine().also { line = it } != null) {
                    sb.appendLine(line)
                    total += (line?.length ?: 0)
                    if (total > MAX_RESPONSE_SIZE) { sb.append("[响应体过大，已截断]"); break }
                }
                sb.toString()
            }
        } ?: ""
        val responseHeaders = JSONObject()
        conn.headerFields.entries.forEach { (k, v) -> if (k != null) responseHeaders.put(k, v.joinToString(", ")) }
        conn.disconnect()
        return JSONObject().apply {
            put("success", status in 200..299)
            put("status",  status)
            put("body",    responseBody)
            put("headers", responseHeaders)
        }.toString()
    }

    /**
     * 关闭网络线程池（应在 onDestroy 时调用）。
     * Kotlin: bridge.destroyNetworkBridge()
     */
    fun destroyNetworkBridge() { netExecutor.shutdownNow() }

    /**
     * 列出所有网络接口。
     *
     * JS: var apis = JSON.parse(VDSNet.listNetworkApis());
     */
    @JavascriptInterface
    fun listNetworkApis(): String {
        if (!isCallerTrusted()) return "[]"
        return JSONArray(listOf(
            "httpGet", "httpPost", "httpRequest", "downloadFile",
            "ping", "getDetailedNetworkInfo", "resolveDns",
            "listNetworkApis"
        )).toString()
    }
}
