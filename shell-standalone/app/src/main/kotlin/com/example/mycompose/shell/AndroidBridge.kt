package com.example.mycompose.shell

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.webkit.WebView
import android.widget.Toast
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Future
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import androidx.javascriptengine.JavaScriptSandbox
import org.thymeleaf.context.Context as ThymeleafContext

private const val COMMAND_OUTPUT_LIMIT = 64 * 1024
private const val COMMAND_TIMEOUT_SECONDS = 10L

/**
 * AndroidBridge — JavaScript ↔ Android 原生能力桥接层（Shell 宿主版）
 *
 * JS 端调用前缀：VDS（VisioDroid Studio 缩写）
 * 注入方式（Kotlin 端）：
 *   webView.addJavascriptInterface(AndroidBridge(ctx, webView, wwwDir), "VDS")
 *
 * 安全：所有 @JavascriptInterface 方法均校验调用方来源，
 *   仅允许来自 http://127.0.0.1 的页面调用。
 *
 * ★ Shell 版与编辑器版的主要差异：
 *   - projectDir 指向提取到内部存储的 www 目录，而非 Android 项目目录
 *   - resolveFile() 仅解析相对路径和绝对路径（不处理 assets/ 前缀映射）
 *   - getAppConfig() 返回壳启动时解密后的脱敏配置
 *   - loadLocalPage() 优先从 LocalServer 加载，保持 VDS 安全域
 */
class AndroidBridge(
    private val context: Context,
    private val webView: WebView,
    private val projectDir: File,   // Shell 中为 filesDir/www/ 目录
    private val appConfigJson: String = "{}",
    private val permissionRequester: ((Array<String>, String?) -> Unit)? = null,
    private val floatingWindowManager: FloatingWebWindowManager? = null
) {

    // ── 下载控制开关 ─────────────────────────────────────────────────────────
    @Volatile var downloadEnabled: Boolean = true
        private set
    @Volatile var downloadPromptEnabled: Boolean = true
        private set
    @Volatile var downloadPromptTitle: String = "下载文件"
        private set
    @Volatile var downloadPromptMessage: String = "确定要下载此文件吗？"
        private set
    @Volatile var downloadPromptExtraInfo: String = ""
        private set
    @Volatile var onDownloadFile: ((url: String, fileName: String, mimeType: String) -> Unit)? = null

    // ── 来源校验：缓存当前页面 URL ───────────────────────────────────────────
    @Volatile private var _currentPageUrl: String = ""

    internal fun onPageUrl(url: String) { _currentPageUrl = url }

    private fun isCallerTrusted(): Boolean {
        val url = _currentPageUrl
        return url.startsWith("http://127.0.0.1") || url.startsWith("https://127.0.0.1")
    }

    // ── 内部工具 ─────────────────────────────────────────────────────────────

    private fun runOnMain(block: () -> Unit) = webView.post(block)

    private fun <T> runOnMainSync(fallback: T, block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return runCatching { block() }.getOrDefault(fallback)
        val latch = CountDownLatch(1)
        var result = fallback
        webView.post { result = runCatching { block() }.getOrDefault(fallback); latch.countDown() }
        latch.await(3, TimeUnit.SECONDS)
        return result
    }

    private fun buildSuccessJson(block: JSONObject.() -> Unit = {}): String = JSONObject().apply { put("success", true); block() }.toString()

    private fun buildCallback(callbackName: String?, vararg args: String): String {
        if (callbackName.isNullOrBlank()) return ""
        val joined = args.joinToString(",")
        return "(function(){try{if(typeof window[${JSONObject.quote(callbackName)}]==='function')" +
                "{window[${JSONObject.quote(callbackName)}]($joined);}}catch(e){console.error(e);}})();"
    }

    private fun evalJs(script: String) {
        runOnMain { webView.evaluateJavascript(script, null) }
    }

    private fun findActivity(): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    /**
     * ★ Shell 版路径解析：
     *   - 绝对路径（以 / 开头）→ 直接使用
     *   - 其他路径             → 相对于 www 目录（projectDir）
     *
     * 注意：编辑器版的 "assets/" 前缀映射在 Shell 中不适用，因为
     * Shell 的 projectDir 本身就是 www 目录，没有 src/main/assets 层级。
     */
    private fun resolveFile(path: String): File = when {
        path.startsWith("/") -> File(path)
        else                 -> File(projectDir, path)
    }

    private fun isPublicExternalPath(path: String): Boolean =
        path.startsWith("/storage/emulated/0/") || path == "/storage/emulated/0" ||
            path.startsWith("/sdcard/") || path == "/sdcard"

    private fun hasAllFilesAccessInternal(): Boolean = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> Environment.isExternalStorageManager()
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.M ->
            hasPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) &&
                hasPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
        else -> true
    }

    private fun openAllFilesAccessSettingsInternal(): Boolean = runCatching {
        val activity = findActivity()
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        (activity ?: context).startActivity(intent)
        true
    }.recoverCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } else {
            false
        }
    }.getOrDefault(false)

    private fun fileStatusJson(path: String, file: File, success: Boolean, error: String = ""): String =
        JSONObject().apply {
            put("success", success)
            put("path", path)
            put("resolvedPath", file.absolutePath)
            put("exists", file.exists())
            put("isFile", file.isFile)
            put("isDirectory", file.isDirectory)
            put("canRead", file.canRead())
            put("canWrite", file.canWrite())
            put("parent", file.parentFile?.absolutePath ?: "")
            put("parentExists", file.parentFile?.exists() == true)
            put("parentCanWrite", file.parentFile?.canWrite() == true)
            put("publicExternalPath", isPublicExternalPath(file.absolutePath))
            put("hasAllFilesAccess", hasAllFilesAccessInternal())
            if (error.isNotBlank()) put("error", error)
        }.toString()

    @JavascriptInterface
    fun hasFloatingWindowPermission(): Boolean { if (!isCallerTrusted()) return false; return floatingWindowManager?.hasPermission() ?: false }

    @JavascriptInterface
    fun openFloatingWindowPermission(): Boolean { if (!isCallerTrusted()) return false; return floatingWindowManager?.openPermissionSettings() ?: false }

    @JavascriptInterface
    fun startFloatingWindow(url: String, width: Int = 400, height: Int = 600, hideToolbar: Boolean = false, x: Int = 100, y: Int = 200): String { if (!isCallerTrusted()) return buildErrorJson("来源校验失败"); val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗"); return runOnMainSync(buildErrorJson("悬浮窗启动失败")) { manager.start(url, _currentPageUrl, width, height, hideToolbar, x, y).toString() } }

    @JavascriptInterface
    fun startFloatingWindowConfig(configJson: String): String { if (!isCallerTrusted()) return buildErrorJson("来源校验失败"); val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗"); return runOnMainSync(buildErrorJson("悬浮窗启动失败")) { manager.startConfig(configJson, _currentPageUrl).toString() } }

    @JavascriptInterface
    fun closeFloatingWindow(): String { if (!isCallerTrusted()) return buildErrorJson("来源校验失败"); val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗"); return runOnMainSync(buildErrorJson("悬浮窗关闭失败")) { manager.close().toString() } }

    @JavascriptInterface
    fun minimizeFloatingWindow(): String { if (!isCallerTrusted()) return buildErrorJson("来源校验失败"); val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗"); return runOnMainSync(buildErrorJson("悬浮窗最小化失败")) { manager.minimize().toString() } }

    @JavascriptInterface
    fun setFloatingWindowSize(width: Int, height: Int): String { if (!isCallerTrusted()) return buildErrorJson("来源校验失败"); val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗"); return runOnMainSync(buildErrorJson("悬浮窗大小设置失败")) { manager.setSize(width, height).toString() } }

    @JavascriptInterface
    fun setFloatingWindowPosition(x: Int, y: Int): String { if (!isCallerTrusted()) return buildErrorJson("来源校验失败"); val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗"); return runOnMainSync(buildErrorJson("悬浮窗位置设置失败")) { manager.setPosition(x, y).toString() } }

    @JavascriptInterface
    fun setFloatingWindowFocusable(enabled: Boolean): String { if (!isCallerTrusted()) return buildErrorJson("来源校验失败"); val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗"); return runOnMainSync(buildErrorJson("悬浮窗焦点设置失败")) { manager.setFocusable(enabled).toString() } }

    @JavascriptInterface
    fun setFloatingWindowToolbarHidden(hidden: Boolean): String { if (!isCallerTrusted()) return buildErrorJson("来源校验失败"); val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗"); return runOnMainSync(buildErrorJson("悬浮窗工具条设置失败")) { manager.setToolbarHidden(hidden).toString() } }

    @JavascriptInterface
    fun setFloatingWindowStyle(styleJson: String): String { if (!isCallerTrusted()) return buildErrorJson("来源校验失败"); val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗"); return runOnMainSync(buildErrorJson("悬浮窗样式设置失败")) { manager.setStyle(styleJson).toString() } }

    @JavascriptInterface
    fun getFloatingWindowState(): String { if (!isCallerTrusted()) return buildErrorJson("来源校验失败"); val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗"); return runOnMainSync(buildErrorJson("悬浮窗状态读取失败")) { buildSuccessJson { put("state", manager.stateJson()) } } }

    fun destroyFloatingWindow() { floatingWindowManager?.close() }

    // ══════════════════════════════════════════════════════════════════════════
    // 1. UI / 提示
    // ══════════════════════════════════════════════════════════════════════════

    @JavascriptInterface
    fun showToast(message: String, duration: String = "short") {
        if (!isCallerTrusted()) return
        val len = if (duration.equals("long", ignoreCase = true))
            Toast.LENGTH_LONG else Toast.LENGTH_SHORT
        runOnMain { Toast.makeText(context, message, len).show() }
    }

    @JavascriptInterface
    fun showAlert(title: String, message: String, callbackFn: String = "") {
        if (!isCallerTrusted()) return
        runOnMain {
            AlertDialog.Builder(context)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("确定") { _, _ ->
                    if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn))
                }
                .show()
        }
    }

    @JavascriptInterface
    fun showConfirm(title: String, message: String, callbackFn: String) {
        if (!isCallerTrusted()) return
        runOnMain {
            AlertDialog.Builder(context)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("确定") { _, _ -> evalJs(buildCallback(callbackFn, "true")) }
                .setNegativeButton("取消") { _, _ -> evalJs(buildCallback(callbackFn, "false")) }
                .setOnCancelListener    {            evalJs(buildCallback(callbackFn, "false")) }
                .show()
        }
    }

    @JavascriptInterface
    fun showPrompt(title: String, hint: String, defaultValue: String, callbackFn: String) {
        if (!isCallerTrusted()) return
        runOnMain {
            val input = android.widget.EditText(context).apply {
                this.hint = hint
                setText(defaultValue)
            }
            AlertDialog.Builder(context)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("确定") { _, _ ->
                    evalJs(buildCallback(callbackFn, JSONObject.quote(input.text.toString())))
                }
                .setNegativeButton("取消") { _, _ -> evalJs(buildCallback(callbackFn, "null")) }
                .setOnCancelListener { evalJs(buildCallback(callbackFn, "null")) }
                .show()
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 2. 振动
    // ══════════════════════════════════════════════════════════════════════════

    @JavascriptInterface
    fun vibrate(durationMs: Long = 100L) {
        if (!isCallerTrusted()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(durationMs)
                }
            }
        } catch (_: Exception) {}
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 3. 剪贴板
    // ══════════════════════════════════════════════════════════════════════════

    @JavascriptInterface
    fun copyToClipboard(text: String): Boolean {
        if (!isCallerTrusted()) return false
        return try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("text", text))
            true
        } catch (_: Exception) { false }
    }

    @JavascriptInterface
    fun getClipboardText(): String {
        if (!isCallerTrusted()) return ""
        return try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() ?: ""
        } catch (_: Exception) { "" }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 4. 分享
    // ══════════════════════════════════════════════════════════════════════════

    @JavascriptInterface
    fun shareText(text: String, subject: String = "") {
        if (!isCallerTrusted()) return
        runOnMain {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
                if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "分享到…").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 5. URL / 跳转
    // ══════════════════════════════════════════════════════════════════════════

    @JavascriptInterface
    fun openUrl(url: String) {
        if (!isCallerTrusted()) return
        runOnMain {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(context, "无法打开链接", Toast.LENGTH_SHORT).show()
            }
        }
    }

    @JavascriptInterface
    fun openInBrowser(url: String) {
        if (!isCallerTrusted()) return
        runOnMain {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(context, "无法打开外部浏览器", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * ★ Shell 版 loadLocalPage：
     * 通过 LocalServer 加载页面，保持在 http://127.0.0.1 安全域内，
     * 确保 VDS 桥接的来源校验（isCallerTrusted）仍能通过。
     * filePath 为相对于 www 根目录的路径，如 "about.html"、"pages/settings.html"。
     */
    @JavascriptInterface
    fun loadLocalPage(filePath: String) {
        if (!isCallerTrusted()) return
        runOnMain {
            // 从当前 URL 提取端口，重新构建本地 URL
            val currentUrl = webView.url ?: ""
            val portMatch = Regex("http://127\\.0\\.0\\.1:(\\d+)").find(currentUrl)
            if (portMatch != null) {
                val port = portMatch.groupValues[1]
                val cleanPath = filePath.trimStart('/')
                webView.loadUrl("http://127.0.0.1:$port/$cleanPath")
            } else {
                // 兜底：直接用 file:// 加载（不推荐，可能导致 VDS 来源校验失败）
                val file = resolveFile(filePath)
                webView.loadUrl("file://${file.absolutePath}")
            }
        }
    }

    @JavascriptInterface
    fun clearHistory() {
        if (!isCallerTrusted()) return
        runOnMain { webView.clearHistory() }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 6. 设备信息
    // ══════════════════════════════════════════════════════════════════════════

    @JavascriptInterface
    fun getDeviceInfo(): String {
        if (!isCallerTrusted()) return ""
        val dm   = context.resources.displayMetrics
        val lang = Locale.getDefault().toLanguageTag()
        return JSONObject().apply {
            put("manufacturer", Build.MANUFACTURER)
            put("model",        Build.MODEL)
            put("sdkVersion",   Build.VERSION.SDK_INT)
            put("osVersion",    Build.VERSION.RELEASE)
            put("language",     lang)
            put("screenWidth",  dm.widthPixels)
            put("screenHeight", dm.heightPixels)
            put("density",      dm.density)
            put("cameraAvailable",
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY))
        }.toString()
    }

    @JavascriptInterface
    fun getScreenInfo(): String {
        if (!isCallerTrusted()) return ""
        val dm = context.resources.displayMetrics
        return JSONObject().apply {
            put("width",   dm.widthPixels)
            put("height",  dm.heightPixels)
            put("density", dm.density)
        }.toString()
    }

    @SuppressLint("HardwareIds")
    @JavascriptInterface
    fun getDeviceId(): String {
        if (!isCallerTrusted()) return ""
        return try {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: ""
        } catch (_: Exception) { "" }
    }

    @JavascriptInterface
    fun getSystemInfo(): String {
        if (!isCallerTrusted()) return "{}"
        val battery = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val batteryIntent = runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val dm = context.resources.displayMetrics
        return JSONObject().apply {
            put("success", true)
            put("packageName", context.packageName)
            put("manufacturer", Build.MANUFACTURER)
            put("brand", Build.BRAND)
            put("model", Build.MODEL)
            put("device", Build.DEVICE)
            put("product", Build.PRODUCT)
            put("sdkVersion", Build.VERSION.SDK_INT)
            put("osVersion", Build.VERSION.RELEASE)
            put("androidId", getDeviceId())
            put("screenWidth", dm.widthPixels)
            put("screenHeight", dm.heightPixels)
            put("density", dm.density)
            put("batteryLevel", runCatching { battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1 }.getOrDefault(-1))
            if (tempTenths != Int.MIN_VALUE) put("batteryTemperatureC", tempTenths / 10.0)
        }.toString()
    }

    @JavascriptInterface
    fun getLastKnownLocation(): String {
        if (!isCallerTrusted()) return "{}"
        if (!hasPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) && !hasPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)) return buildErrorJson("缺少定位权限")
        return runCatching {
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val best: Location? = manager.getProviders(true).mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }.maxByOrNull { it.time }
            if (best == null) buildErrorJson("没有缓存位置") else JSONObject().apply {
                put("success", true); put("latitude", best.latitude); put("longitude", best.longitude); put("accuracy", best.accuracy); put("provider", best.provider); put("time", best.time)
            }.toString()
        }.getOrElse { buildErrorJson(it.message ?: it.javaClass.simpleName) }
    }

    @JavascriptInterface
    fun isLocationEnabled(): Boolean {
        if (!isCallerTrusted()) return false
        return runCatching {
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            manager.isProviderEnabled(LocationManager.GPS_PROVIDER) || manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 7. 网络状态
    // ══════════════════════════════════════════════════════════════════════════

    @JavascriptInterface
    fun getNetworkStatus(): String {
        if (!isCallerTrusted()) return ""
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val network = cm.activeNetwork
                val caps    = cm.getNetworkCapabilities(network)
                val type = when {
                    caps == null -> "none"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)     -> "wifi"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
                    else -> "other"
                }
                JSONObject().apply {
                    put("connected", caps != null)
                    put("type", type)
                }.toString()
            } else {
                @Suppress("DEPRECATION")
                val info = cm.activeNetworkInfo
                JSONObject().apply {
                    put("connected", info?.isConnected == true)
                    put("type", when (info?.type) {
                        ConnectivityManager.TYPE_WIFI     -> "wifi"
                        ConnectivityManager.TYPE_MOBILE   -> "cellular"
                        ConnectivityManager.TYPE_ETHERNET -> "ethernet"
                        else -> "none"
                    })
                }.toString()
            }
        } catch (_: Exception) {
            JSONObject().apply { put("connected", false); put("type", "unknown") }.toString()
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 8. 轻量级 Key-Value 存储
    // ══════════════════════════════════════════════════════════════════════════

    private val prefs by lazy {
        context.getSharedPreferences("visiodroid_js_prefs", Context.MODE_PRIVATE)
    }

    @JavascriptInterface
    fun getPreference(key: String, defaultValue: String = ""): String {
        if (!isCallerTrusted()) return ""
        return prefs.getString(key, defaultValue) ?: defaultValue
    }

    @JavascriptInterface
    fun setPreference(key: String, value: String): Boolean {
        if (!isCallerTrusted()) return false
        return try { prefs.edit().putString(key, value).apply(); true } catch (_: Exception) { false }
    }

    @JavascriptInterface
    fun removePreference(key: String): Boolean {
        if (!isCallerTrusted()) return false
        return try { prefs.edit().remove(key).apply(); true } catch (_: Exception) { false }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 9. 文件系统（www 目录）
    // ══════════════════════════════════════════════════════════════════════════

    @JavascriptInterface
    fun readFile(path: String): String {
        if (!isCallerTrusted()) return ""
        return try {
            val f = resolveFile(path)
            if (f.exists() && f.canRead()) f.readText() else ""
        } catch (_: Exception) { "" }
    }

    @JavascriptInterface
    fun writeFile(path: String, content: String): Boolean {
        if (!isCallerTrusted()) return false
        return try {
            val f = resolveFile(path)
            f.parentFile?.mkdirs()
            f.writeText(content)
            true
        } catch (_: Exception) { false }
    }

    @JavascriptInterface
    fun saveFile(path: String, content: String): Boolean = writeFile(path, content)

    @JavascriptInterface
    fun fileExists(path: String): Boolean {
        if (!isCallerTrusted()) return false
        return resolveFile(path).exists()
    }

    @JavascriptInterface
    fun deleteFile(path: String): Boolean {
        if (!isCallerTrusted()) return false
        return resolveFile(path).delete()
    }

    @JavascriptInterface
    fun deleteFileInfo(path: String): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val f = resolveFile(path)
        return try {
            val ok = f.delete()
            fileStatusJson(path, f, ok, if (ok) "" else "删除失败：文件不存在、目录非空或无权限")
        } catch (e: Exception) {
            fileStatusJson(path, f, false, e.message ?: e.javaClass.simpleName)
        }
    }

    @JavascriptInterface
    fun listFiles(directory: String): String {
        if (!isCallerTrusted()) return "[]"
        return try {
            val dir = resolveFile(directory)
            if (!dir.exists() || !dir.isDirectory) return "[]"
            val arr = JSONArray()
            dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name }))
                ?.forEach { f ->
                    arr.put(JSONObject().apply {
                        put("name",         f.name)
                        put("path",         f.absolutePath)
                        put("isDirectory",  f.isDirectory)
                        put("size",         f.length())
                        put("lastModified", f.lastModified())
                        put("extension",    if (f.isFile) f.extension else "")
                    })
                }
            arr.toString()
        } catch (_: Exception) { "[]" }
    }

    @JavascriptInterface
    fun mkdirs(path: String): Boolean {
        if (!isCallerTrusted()) return false
        return try { resolveFile(path).mkdirs() } catch (_: Exception) { false }
    }

    @JavascriptInterface
    fun mkdirsInfo(path: String): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val f = resolveFile(path)
        return try {
            val ok = f.exists() && f.isDirectory || f.mkdirs()
            val error = when {
                ok -> ""
                isPublicExternalPath(f.absolutePath) && !hasAllFilesAccessInternal() -> "缺少所有文件访问权限，请先调用 openAllFilesAccessSettings() 并在系统设置中授权"
                f.exists() && !f.isDirectory -> "目标路径已存在但不是目录"
                f.parentFile?.exists() != true -> "父目录不存在且无法自动创建"
                f.parentFile?.canWrite() != true -> "父目录不可写"
                else -> "目录创建失败"
            }
            fileStatusJson(path, f, ok, error)
        } catch (e: Exception) {
            fileStatusJson(path, f, false, e.message ?: e.javaClass.simpleName)
        }
    }

    @JavascriptInterface
    fun writeFileInfo(path: String, content: String): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val f = resolveFile(path)
        return try {
            f.parentFile?.mkdirs()
            f.writeText(content)
            fileStatusJson(path, f, true)
        } catch (e: Exception) {
            val error = if (isPublicExternalPath(f.absolutePath) && !hasAllFilesAccessInternal()) {
                "缺少所有文件访问权限，请先调用 openAllFilesAccessSettings() 并在系统设置中授权"
            } else {
                e.message ?: e.javaClass.simpleName
            }
            fileStatusJson(path, f, false, error)
        }
    }

    @JavascriptInterface
    fun getFileInfo(path: String): String {
        if (!isCallerTrusted()) return ""
        val f = resolveFile(path)
        return JSONObject().apply {
            put("exists",       f.exists())
            put("isDirectory",  f.isDirectory)
            put("isFile",       f.isFile)
            put("size",         f.length())
            put("lastModified", f.lastModified())
            put("name",         f.name)
            put("path",         f.absolutePath)
            put("extension",    if (f.isFile) f.extension else "")
        }.toString()
    }

    @JavascriptInterface
    fun getResolvedPath(path: String): String {
        if (!isCallerTrusted()) return ""
        return try { resolveFile(path).absolutePath } catch (_: Exception) { "" }
    }

    @JavascriptInterface
    fun getExternalStorageRoot(): String {
        if (!isCallerTrusted()) return ""
        return Environment.getExternalStorageDirectory().absolutePath
    }

    @JavascriptInterface
    fun hasPermission(permission: String): Boolean {
        if (!isCallerTrusted()) return false
        if (permission == android.Manifest.permission.MANAGE_EXTERNAL_STORAGE) return hasAllFilesAccessInternal()
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    @JavascriptInterface
    fun hasAllFilesAccess(): Boolean {
        if (!isCallerTrusted()) return false
        return hasAllFilesAccessInternal()
    }

    @JavascriptInterface
    fun openAllFilesAccessSettings(): Boolean {
        if (!isCallerTrusted()) return false
        return openAllFilesAccessSettingsInternal()
    }

    @JavascriptInterface
    fun requestPermissions(permissionsJson: String, callbackFn: String = "") {
        if (!isCallerTrusted()) return
        val permissions = runCatching {
            val arr = JSONArray(permissionsJson)
            Array(arr.length()) { index -> arr.optString(index) }
                .filter { it.isNotBlank() }
                .distinct()
                .toTypedArray()
        }.getOrDefault(emptyArray())
        if (permissions.isNotEmpty()) permissionRequester?.invoke(permissions, callbackFn)
    }

    @JavascriptInterface
    fun requestStoragePermission(callbackFn: String = "") {
        if (!isCallerTrusted()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !hasAllFilesAccessInternal()) {
            val opened = openAllFilesAccessSettingsInternal()
            if (callbackFn.isNotBlank()) {
                val json = JSONObject().apply {
                    put("success", opened)
                    put("granted", false)
                    put("permissions", JSONObject().put(android.Manifest.permission.MANAGE_EXTERNAL_STORAGE, false))
                    put("error", "请在系统设置中授予所有文件访问权限，然后返回页面重试")
                }.toString()
                evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
            }
            return
        }
        val permissions = when {
            Build.VERSION.SDK_INT >= 33 -> arrayOf(
                android.Manifest.permission.READ_MEDIA_IMAGES,
                android.Manifest.permission.READ_MEDIA_VIDEO,
                android.Manifest.permission.READ_MEDIA_AUDIO
            )
            Build.VERSION.SDK_INT >= 23 -> arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
            else -> emptyArray()
        }
        if (permissions.isEmpty()) {
            if (callbackFn.isNotBlank()) {
                val json = JSONObject().apply {
                    put("success", true)
                    put("granted", true)
                    put("permissions", JSONObject())
                }.toString()
                evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
            }
        } else {
            permissionRequester?.invoke(permissions, callbackFn)
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 10. 项目配置
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * ★ Shell 版 getAppConfig：返回壳启动时解密后的脱敏配置。
     * 不暴露 protection.saltOrKey、resourceMap 等保护字段。
     *
     * JS 示例：
     *   var cfg = JSON.parse(VDS.getAppConfig());
     *   console.log(cfg.appName, cfg.projectType, cfg.entryFile);
     */
    @JavascriptInterface
    fun getAppConfig(): String {
        if (!isCallerTrusted()) return "{}"
        return appConfigJson
    }

    @JavascriptInterface
    fun getProjectRoot(): String {
        if (!isCallerTrusted()) return ""
        return projectDir.absolutePath
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 11. WebView 控制
    // ══════════════════════════════════════════════════════════════════════════

    @JavascriptInterface
    fun getCurrentUrl(): String {
        if (!isCallerTrusted()) return ""
        return _currentPageUrl
    }

    fun evalScript(script: String) = runOnMain {
        webView.evaluateJavascript(script, null)
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 12. 版本 / 能力查询
    // ══════════════════════════════════════════════════════════════════════════

    @JavascriptInterface
    fun getBridgeVersion(): String {
        if (!isCallerTrusted()) return ""
        return "2.5.0"
    }

    @JavascriptInterface
    fun getBridgeHealth(): String {
        if (!isCallerTrusted()) return "{}"
        val apis = JSONArray(listApis())
        return JSONObject().apply {
            put("success", true)
            put("version", "2.5.0")
            put("host", "apk")
            put("namespace", "VDS")
            put("shellAlias", true)
            put("trustedOrigin", true)
            put("apiCount", apis.length())
            put("permissionRequester", permissionRequester != null)
        }.toString()
    }

    @JavascriptInterface
    fun getRuntimeInfo(): String = if (!isCallerTrusted()) "{}" else JSONObject().apply {
        put("success", true); put("host", "apk"); put("protocolVersion", "2.5.0")
        put("namespaces", JSONArray(listOf("VDS", "Shell", "VDSMedia", "VDSSensor", "VDSNet", "VDSSys", "VDSUI")))
    }.toString()
    @JavascriptInterface fun validateJson(value: String): Boolean = isCallerTrusted() && runCatching { org.json.JSONTokener(value).nextValue() }.isSuccess
    @JavascriptInterface fun sha256Text(value: String): String = if (!isCallerTrusted()) "" else MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
    @JavascriptInterface fun guessMimeType(fileName: String): String = if (!isCallerTrusted()) "" else MimeTypeMap.getSingleton().getMimeTypeFromExtension(fileName.substringAfterLast('.', "").lowercase()).orEmpty()

    @JavascriptInterface
    fun executeCommand(argvJson: String, callbackFn: String) {
        if (!isCallerTrusted()) return
        val argv = validateCommandArgv(argvJson) ?: return evalJs(buildCallback(callbackFn, JSONObject.quote(commandResult(false, "命令参数无效"))))
        runOnMain {
            AlertDialog.Builder(webView.context)
                .setTitle("执行本地命令")
                .setMessage(argv.joinToString(" "))
                .setNegativeButton("取消") { _, _ -> evalJs(buildCallback(callbackFn, JSONObject.quote(commandResult(false, "用户已取消")))) }
                .setPositiveButton("执行") { _, _ -> runCommand(argv, callbackFn) }
                .show()
        }
    }

    private fun validateCommandArgv(value: String): MutableList<String>? = runCatching {
        val json = JSONArray(value)
        require(json.length() in 1..32)
        val argv = MutableList(json.length()) { index -> json.getString(index).also { require(it.length <= 4096 && '\u0000' !in it) } }
        val systemCommands = mapOf("pwd" to "/system/bin/pwd", "ls" to "/system/bin/ls", "id" to "/system/bin/id", "uname" to "/system/bin/uname")
        argv[0] = systemCommands[argv[0]] ?: File(argv[0]).canonicalFile.takeIf {
            it.isFile && it.canExecute() && it.path.startsWith(context.filesDir.canonicalPath + File.separator)
        }?.path ?: error("不允许的可执行文件")
        argv
    }.getOrNull()

    private fun runCommand(argv: MutableList<String>, callbackFn: String) {
        Thread({
            val result = runCatching {
                val process = ProcessBuilder(argv).directory(projectDir).redirectErrorStream(true).start()
                val output = java.io.ByteArrayOutputStream()
                val reader = Thread {
                    process.inputStream.use { input ->
                        val buffer = ByteArray(4096)
                        while (output.size() < COMMAND_OUTPUT_LIMIT) {
                            val count = input.read(buffer, 0, minOf(buffer.size, COMMAND_OUTPUT_LIMIT - output.size()))
                            if (count < 0) break
                            output.write(buffer, 0, count)
                        }
                    }
                }.apply { start() }
                val completed = process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                if (!completed) process.destroyForcibly()
                reader.join(1_000L)
                commandResult(completed && process.exitValue() == 0, String(output.toByteArray(), Charsets.UTF_8), if (completed) process.exitValue() else -1, !completed)
            }.getOrElse { commandResult(false, it.message ?: "命令执行失败") }
            evalJs(buildCallback(callbackFn, JSONObject.quote(result)))
        }, "VDS-Command").start()
    }

    private fun commandResult(success: Boolean, output: String, exitCode: Int = -1, timedOut: Boolean = false): String = JSONObject().apply {
        put("success", success); put("output", output); put("exitCode", exitCode); put("timedOut", timedOut)
    }.toString()

    @JavascriptInterface
    fun listApis(): String {
        if (!isCallerTrusted()) return "[]"
        return JSONArray(listOf(
            "showToast", "showAlert", "showConfirm", "showPrompt", "executeCommand",
            "vibrate",
            "copyToClipboard", "getClipboardText",
            "shareText",
            "openUrl", "openInBrowser", "loadLocalPage", "clearHistory",
            "getDeviceInfo", "getScreenInfo", "getDeviceId", "getSystemInfo", "getLastKnownLocation", "isLocationEnabled",
            "getAppName", "getPackageName", "getBasePackageName",
            "getAppVersionName", "getAppVersionCode", "getAppMd5",
            "getNetworkStatus",
            "getPreference", "setPreference", "removePreference",
            "readFile", "writeFile", "saveFile", "writeFileInfo", "fileExists", "deleteFile", "deleteFileInfo",
            "listFiles", "mkdirs", "mkdirsInfo", "getFileInfo", "getResolvedPath", "getExternalStorageRoot",
            "hasPermission", "hasAllFilesAccess", "openAllFilesAccessSettings", "requestPermissions", "requestStoragePermission",
            "hasFloatingWindowPermission", "openFloatingWindowPermission", "startFloatingWindow", "startFloatingWindowConfig",
            "closeFloatingWindow", "minimizeFloatingWindow", "setFloatingWindowSize", "setFloatingWindowPosition",
            "setFloatingWindowFocusable", "setFloatingWindowToolbarHidden", "setFloatingWindowStyle", "getFloatingWindowState",
            "launchApp", "launchActivity", "isAppInstalled", "uninstallApp", "openQQGroup", "openQQContact", "setScreenOrientation",
            "getAppConfig", "getProjectRoot",
            "getCurrentUrl",
            "setDownloadEnabled", "isDownloadEnabled",
            "setDownloadPromptEnabled", "isDownloadPromptEnabled",
            "setDownloadPromptInfo", "getDownloadPromptInfo",
            "downloadFile",
            "runJava", "runJavaAsync", "createSession", "evalSession", "closeSession", "getScriptEngineInfo",
            "runJanino", "runJaninoAsync", "getJaninoEngineInfo",
            "runLua",  "runLuaAsync", "runLuaScript", "runProjectCommand", "runExternalCommand", "createLuaSession",  "evalLuaSession",  "closeLuaSession",  "getLuaEngineInfo",
            "runRhino","runRhinoAsync","createRhinoSession","evalRhinoSession","closeRhinoSession","getRhinoEngineInfo",
            "isV8Available",
            "runV8","runV8Async","createV8Session","evalV8Session","closeV8Session","getV8EngineInfo",
            "evalMath", "evalMathAsync", "evalMathWithArgs", "getMxParserInfo",
            "runJexl", "runJexlAsync",
            "createJexlSession", "evalJexlSession", "closeJexlSession",
            "getJexlEngineInfo",
            "runJuel", "runJuelAsync",
            "createJuelSession", "evalJuelSession", "closeJuelSession",
            "getJuelEngineInfo",
            "runThymeleaf", "runThymeleafAsync",
            "createThymeleafSession", "renderThymeleafSession", "closeThymeleafSession",
            "getThymeleafEngineInfo",
            "runLiquid", "runLiquidAsync",
            "createLiquidSession", "renderLiquidSession", "closeLiquidSession",
            "getLiquidEngineInfo",
            "runFreemarker", "runFreemarkerAsync",
            "createFreemarkerSession", "renderFreemarkerSession", "closeFreemarkerSession",
            "getFreemarkerEngineInfo",
            "getBridgeVersion", "getBridgeHealth", "getRuntimeInfo", "validateJson", "sha256Text", "guessMimeType", "listApis"
        )).toString()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 13. APP 信息
    // ══════════════════════════════════════════════════════════════════════════

    @JavascriptInterface
    fun getAppName(): String {
        if (!isCallerTrusted()) return ""
        return try {
            val pm = context.packageManager
            val ai = pm.getApplicationInfo(context.packageName, 0)
            pm.getApplicationLabel(ai).toString()
        } catch (_: Exception) { "" }
    }

    @JavascriptInterface
    fun getPackageName(): String {
        if (!isCallerTrusted()) return ""
        return context.packageName
    }

    @JavascriptInterface
    fun getBasePackageName(): String {
        if (!isCallerTrusted()) return ""
        val pkg = context.packageName
        return when {
            pkg.endsWith(".debug")   -> pkg.removeSuffix(".debug")
            pkg.endsWith(".release") -> pkg.removeSuffix(".release")
            pkg.endsWith(".staging") -> pkg.removeSuffix(".staging")
            else -> pkg
        }
    }

    @JavascriptInterface
    fun getAppVersionName(): String {
        if (!isCallerTrusted()) return ""
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (_: Exception) { "" }
    }

    @JavascriptInterface
    fun getAppVersionCode(): Long {
        if (!isCallerTrusted()) return -1L
        return try {
            val pi = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode
            else @Suppress("DEPRECATION") pi.versionCode.toLong()
        } catch (_: Exception) { -1L }
    }

    @JavascriptInterface
    @Suppress("DEPRECATION")
    fun getAppMd5(): String {
        if (!isCallerTrusted()) return ""
        return try {
            val pm  = context.packageManager
            val sig = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                    .signingInfo?.apkContentsSigners?.firstOrNull()
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                    .signatures?.firstOrNull()
            } ?: return ""
            MessageDigest.getInstance("MD5").digest(sig.toByteArray())
                .joinToString(":") { "%02x".format(it) }
        } catch (_: Exception) { "" }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 14. APP 管理
    // ══════════════════════════════════════════════════════════════════════════

    @JavascriptInterface
    fun launchApp(packageName: String): Boolean {
        if (!isCallerTrusted()) return false
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) { false }
    }

    @JavascriptInterface
    fun launchActivity(packageName: String, activityClass: String): Boolean {
        if (!isCallerTrusted()) return false
        return try {
            val cls = if (activityClass.startsWith(".")) packageName + activityClass else activityClass
            val intent = Intent().apply {
                setClassName(packageName, cls)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) { false }
    }

    @JavascriptInterface
    fun isAppInstalled(packageName: String): Boolean {
        if (!isCallerTrusted()) return false
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) { false }
    }

    @JavascriptInterface
    fun openQQGroup(groupNumber: String): Boolean {
        if (!isCallerTrusted()) return false
        val uin = groupNumber.filter { it.isDigit() }.take(12)
        if (uin.isBlank()) return false
        return openFirstUri(listOf(
            "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=$uin&card_type=group&source=external&jump_from=webapi",
            "mqqapi://group/join_troop?src_type=internal&version=1&troop_uin=$uin&subsource_id=1030&is_need_jump_aio=1",
            "mqqwpa://im/chat?chat_type=group&uin=$uin&version=1&src_type=web",
            "mqq://im/chat?chat_type=group&uin=$uin&version=1&src_type=web"
        ))
    }

    @JavascriptInterface
    fun openQQContact(qqNumber: String): Boolean {
        if (!isCallerTrusted()) return false
        val uin = qqNumber.filter { it.isDigit() }.take(12)
        if (uin.isBlank()) return false
        return openFirstUri(listOf(
            "mqqwpa://im/chat?chat_type=wpa&uin=$uin&version=1&src_type=web",
            "mqq://im/chat?chat_type=wpa&uin=$uin&version=1&src_type=web",
            "mqqapi://card/show_pslcard?src_type=internal&source=sharecard&version=1&uin=$uin"
        ))
    }

    @JavascriptInterface
    fun setScreenOrientation(mode: String): Boolean {
        if (!isCallerTrusted()) return false
        val activity = findActivity() ?: return false
        val orientation = when (mode.lowercase(Locale.ROOT)) {
            "landscape", "sensor_landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            "portrait", "sensor_portrait" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            "locked" -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
            "unspecified", "auto", "default" -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            else -> return false
        }
        runOnMain { activity.requestedOrientation = orientation }
        return true
    }

    private fun openFirstUri(uris: List<String>): Boolean = uris.any { uri ->
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    @JavascriptInterface
    fun uninstallApp(packageName: String) {
        if (!isCallerTrusted()) return
        runOnMain {
            try {
                val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(context, "无法发起卸载请求", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 15. 下载控制
    // ══════════════════════════════════════════════════════════════════════════

    @JavascriptInterface
    fun setDownloadEnabled(enabled: Boolean) {
        if (!isCallerTrusted()) return
        downloadEnabled = enabled
    }

    @JavascriptInterface
    fun isDownloadEnabled(): Boolean {
        if (!isCallerTrusted()) return false
        return downloadEnabled
    }

    @JavascriptInterface
    fun setDownloadPromptEnabled(enabled: Boolean) {
        if (!isCallerTrusted()) return
        downloadPromptEnabled = enabled
    }

    @JavascriptInterface
    fun isDownloadPromptEnabled(): Boolean {
        if (!isCallerTrusted()) return false
        return downloadPromptEnabled
    }

    @JavascriptInterface
    fun setDownloadPromptInfo(title: String = "", message: String = "", extraInfo: String = "") {
        if (!isCallerTrusted()) return
        if (title.isNotBlank()) downloadPromptTitle = title.take(80)
        if (message.isNotBlank()) downloadPromptMessage = message.take(240)
        downloadPromptExtraInfo = extraInfo.take(500)
    }

    @JavascriptInterface
    fun getDownloadPromptInfo(): String {
        if (!isCallerTrusted()) return "{}"
        return JSONObject().apply {
            put("title", downloadPromptTitle)
            put("message", downloadPromptMessage)
            put("extraInfo", downloadPromptExtraInfo)
        }.toString()
    }

    @JavascriptInterface
    @JvmOverloads
    fun downloadFile(url: String, fileName: String = "", mimeType: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("不可信调用来源")
        return runCatching {
            val resolvedMimeType = mimeType.ifBlank { "application/octet-stream" }
            val resolvedFileName = sanitizeDownloadFileName(fileName).takeIf { it.isNotBlank() }
                ?: guessDownloadFileName(url, "", resolvedMimeType)
            onDownloadFile?.let { handler ->
                runOnMain { handler(url, resolvedFileName, resolvedMimeType) }
                return@runCatching JSONObject().apply {
                    put("success", true)
                    put("accepted", true)
                    put("fileName", resolvedFileName)
                }.toString()
            }
            runOnMain {
                val request = DownloadManager.Request(Uri.parse(url)).apply {
                    addRequestHeader("User-Agent", webView.settings.userAgentString.orEmpty())
                    setMimeType(resolvedMimeType)
                    setTitle(resolvedFileName)
                    setDescription("正在下载…")
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, resolvedFileName)
                }
                val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                manager.enqueue(request)
                Toast.makeText(context, "开始下载：$resolvedFileName", Toast.LENGTH_SHORT).show()
            }
            JSONObject().apply {
                put("success", true)
                put("accepted", true)
                put("fileName", resolvedFileName)
            }.toString()
        }.getOrElse { error -> buildErrorJson("下载失败：${error.message ?: error.javaClass.simpleName}") }
    }

    private fun guessDownloadFileName(url: String, contentDisposition: String, mimeType: String): String {
        val candidates = listOfNotNull(
            filenameFromContentDisposition(contentDisposition),
            filenameFromUrl(url),
            runCatching { URLUtil.guessFileName(url, contentDisposition, mimeType) }.getOrNull()
        ).map { sanitizeDownloadFileName(it) }.filter { it.isNotBlank() }
        val best = candidates.firstOrNull { hasUsefulExtension(it) } ?: candidates.firstOrNull().orEmpty()
        return appendMimeExtensionIfNeeded(best, mimeType).ifBlank { "download" }
    }

    private fun filenameFromContentDisposition(contentDisposition: String): String? {
        if (contentDisposition.isBlank()) return null
        Regex("filename\\*=([^;]+)", RegexOption.IGNORE_CASE).find(contentDisposition)?.groupValues?.getOrNull(1)?.let { raw ->
            val value = raw.trim().trim('"')
            val encoded = value.substringAfter("''", value)
            return runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrDefault(encoded)
        }
        Regex("filename=\\\"?([^\\\";]+)\\\"?", RegexOption.IGNORE_CASE).find(contentDisposition)?.groupValues?.getOrNull(1)?.let { raw ->
            return runCatching { URLDecoder.decode(raw.trim(), "UTF-8") }.getOrDefault(raw.trim())
        }
        return null
    }

    private fun filenameFromUrl(url: String): String? = runCatching {
        val uri = Uri.parse(url)
        listOf("filename", "file", "name", "download").firstNotNullOfOrNull { key ->
            uri.getQueryParameter(key)?.takeIf { it.contains('.') }
        } ?: uri.lastPathSegment?.takeIf { it.contains('.') }
    }.getOrNull()

    private fun sanitizeDownloadFileName(name: String): String =
        name.substringAfterLast('/').substringAfterLast('\\').trim().replace(Regex("[\\u0000-\\u001F]"), "")

    private fun hasUsefulExtension(name: String): Boolean {
        val ext = name.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.US)
        return ext.isNotBlank() && ext != "bin" && ext.length <= 12
    }

    private fun appendMimeExtensionIfNeeded(name: String, mimeType: String): String {
        if (name.isBlank() || hasUsefulExtension(name)) return name
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType.substringBefore(';').trim().lowercase(Locale.US))
        return if (!ext.isNullOrBlank() && ext != "bin") "${name.substringBeforeLast('.', name)}.$ext" else name
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 16. ★ BeanShell Java 脚本执行引擎
    // ══════════════════════════════════════════════════════════════════════════

    private val SCRIPT_TIMEOUT_SECONDS = 30L
    private val MAX_SESSIONS = 16

    private val bshSessions = ConcurrentHashMap<String, BshSession>()
    private val scriptExecutor = ThreadPoolExecutor(
        2, 6, 60L, TimeUnit.SECONDS,
        LinkedBlockingQueue(16),
        { r -> Thread(r, "BshExec").also { it.isDaemon = true } },
        ThreadPoolExecutor.CallerRunsPolicy()
    ).also { it.allowCoreThreadTimeOut(true) }

    private fun buildScriptVariables(): Map<String, Any?> = mapOf(
        "context" to context, "bridge" to this, "TAG" to "BshScript"
    )

    @JavascriptInterface
    fun runJava(code: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val vars = buildScriptVariables()
        val future: Future<ScriptResult> = scriptExecutor.submit<ScriptResult> {
            BshScriptEngine.execute(code, vars)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            future.cancel(true)
            ScriptResult(success = false, output = "", error = "脚本执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun runJavaAsync(code: String, callbackFn: String) {
        if (!isCallerTrusted()) return
        val vars = buildScriptVariables()
        scriptExecutor.execute {
            val result = try {
                val inner: Future<ScriptResult> = scriptExecutor.submit<ScriptResult> {
                    BshScriptEngine.execute(code, vars)
                }
                inner.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            } catch (e: TimeoutException) {
                ScriptResult(success = false, output = "", error = "脚本执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
            } catch (e: Exception) {
                ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
            }
            val json = result.toJson()
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
    }

    @JavascriptInterface
    fun createSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        if (bshSessions.containsKey(sessionId)) return false
        if (bshSessions.size >= MAX_SESSIONS) return false
        bshSessions[sessionId] = BshSession(buildScriptVariables())
        return true
    }

    @JavascriptInterface
    fun evalSession(sessionId: String, code: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val session = bshSessions[sessionId]
            ?: return buildErrorJson("会话 '$sessionId' 不存在，请先调用 createSession()")
        val result = session.eval(code)
        val json   = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun closeSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        val session = bshSessions.remove(sessionId) ?: return false
        session.close()
        return true
    }

    @JavascriptInterface
    fun getScriptEngineInfo(): String {
        if (!isCallerTrusted()) return "{}"
        return JSONObject().apply {
            put("engine",       "BeanShell")
            put("version",      "2.0b6")
            put("syntax",       "Java（支持完整 Java 语法，不支持 Kotlin 专有语法）")
            put("variables",    JSONArray(listOf("context", "bridge", "TAG")))
            put("sessions",     JSONArray(bshSessions.keys.toList()))
            put("maxSessions",  MAX_SESSIONS)
            put("timeoutSecs",  SCRIPT_TIMEOUT_SECONDS)
            put("poolCoreSize", 2)
            put("poolMaxSize",  6)
        }.toString()
    }

    fun destroyScriptEngine() {
        bshSessions.values.forEach { it.close() }
        bshSessions.clear()
        scriptExecutor.shutdownNow()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 16b. ★ Janino 3.1.12 动态 Java 编译执行引擎
    // ══════════════════════════════════════════════════════════════════════════
    //
    //  核心链路：用户 Java 源码 → Janino SimpleCompiler 编译 JVM class
    //           → D8 转 DEX → InMemoryDexClassLoader 加载
    //           → 反射调用固定公开类静态入口 run(Context, Object) → 结构化 JSON
    //
    //  限制：源码 256KB、编译并发 4、执行超时 30s、结果 64KB。

    /** Janino 引擎实例，由 Bridge 持有并在 onDestroy 时释放。 */
    val janinoEngine: JaninoScriptEngine = JaninoScriptEngine(context)

    @JavascriptInterface
    fun runJanino(source: String): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return janinoEngine.execute(source).toJson()
    }

    @JavascriptInterface
    fun runJaninoAsync(source: String, callbackFn: String): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val ack = JSONObject().apply { put("success", true); put("async", true) }.toString()
        janinoEngine.executeAsync(source) { result ->
            val json = result.toJson()
            evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
        return ack
    }

    @JavascriptInterface
    fun getJaninoEngineInfo(): String {
        if (!isCallerTrusted()) return "{}"
        return janinoEngine.infoJson()
    }

    /** 销毁 Janino 引擎：关闭线程池、清空缓存、释放 ClassLoader。 */
    fun destroyJaninoEngine() {
        janinoEngine.destroy()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 17. ★ LuaJ Lua 脚本执行引擎
    // ══════════════════════════════════════════════════════════════════════════

    private val luaSessions = ConcurrentHashMap<String, LuaSession>()
    private val luaExecutor = ThreadPoolExecutor(
        2, 6, 60L, TimeUnit.SECONDS,
        LinkedBlockingQueue(16),
        { r -> Thread(r, "LuaExec").also { it.isDaemon = true } },
        ThreadPoolExecutor.CallerRunsPolicy()
    ).also { it.allowCoreThreadTimeOut(true) }

    private fun buildLuaVariables(): Map<String, Any?> = mapOf(
        "context" to context, "bridge" to this, "TAG" to "LuaScript"
    )

    @JavascriptInterface
    fun runLua(code: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val vars = buildLuaVariables()
        val future: Future<ScriptResult> = luaExecutor.submit<ScriptResult> {
            LuaScriptEngine.execute(code, vars)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            future.cancel(true)
            ScriptResult(success = false, output = "", error = "Lua 脚本执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun runLuaAsync(code: String, callbackFn: String) {
        if (!isCallerTrusted()) return
        val vars = buildLuaVariables()
        luaExecutor.execute {
            val result = try {
                val inner: Future<ScriptResult> = luaExecutor.submit<ScriptResult> {
                    LuaScriptEngine.execute(code, vars)
                }
                inner.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            } catch (e: TimeoutException) {
                ScriptResult(success = false, output = "", error = "Lua 脚本执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
            } catch (e: Exception) {
                ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
            }
            val json = result.toJson()
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
    }

    @JavascriptInterface
    fun createLuaSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        if (luaSessions.containsKey(sessionId)) return false
        if (luaSessions.size >= MAX_SESSIONS) return false
        luaSessions[sessionId] = LuaSession(buildLuaVariables())
        return true
    }

    @JavascriptInterface
    fun evalLuaSession(sessionId: String, code: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val session = luaSessions[sessionId]
            ?: return buildErrorJson("Lua 会话 '$sessionId' 不存在，请先调用 createLuaSession()")
        val result = session.eval(code)
        val json   = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun closeLuaSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        val session = luaSessions.remove(sessionId) ?: return false
        session.close()
        return true
    }

    @JavascriptInterface
    fun getLuaEngineInfo(): String {
        if (!isCallerTrusted()) return "{}"
        return JSONObject().apply {
            put("engine",       "LuaJ")
            put("version",      "3.0.1")
            put("luaVersion",   "5.2")
            put("syntax",       "标准 Lua 5.2 语法，访问 Java 方法用冒号：obj:method()")
            put("variables",    JSONArray(listOf("context", "bridge", "TAG")))
            put("sessions",     JSONArray(luaSessions.keys.toList()))
            put("maxSessions",  MAX_SESSIONS)
            put("timeoutSecs",  SCRIPT_TIMEOUT_SECONDS)
        }.toString()
    }

    @JavascriptInterface
    fun runLuaScript(path: String, argsJson: String = "{}", callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return luaExecutor.submit<String> {
            val result = runCatching {
                val root = projectDir.canonicalFile
                val script = File(root, path).canonicalFile
                require(script.path.startsWith(root.path)) { "Lua 脚本路径越界" }
                require(script.isFile) { "Lua 脚本不存在" }
                val vars = mutableMapOf<String, Any?>("args" to argsJson, "projectRoot" to root.absolutePath)
                LuaScriptEngine.execute(script.readText(), vars)
            }.fold(
                onSuccess = { JSONObject().put("success", true).put("result", it).toString() },
                onFailure = { buildErrorJson(it.message ?: it.javaClass.simpleName) }
            )
            if (callbackFn.isNotBlank()) runOnMain { evalJs(buildCallback(callbackFn, JSONObject.quote(result))) }
            result
        }.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }

    @JavascriptInterface
    fun runProjectCommand(commandId: String, argsJson: String = "[]", callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return luaExecutor.submit<String> {
            val result = runCatching { ProjectCommandRunner.run(projectDir, commandId, argsJson).toString() }
                .getOrElse { buildErrorJson(it.message ?: it.javaClass.simpleName) }
            if (callbackFn.isNotBlank()) runOnMain { evalJs(buildCallback(callbackFn, JSONObject.quote(result))) }
            result
        }.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }

    @JavascriptInterface
    fun runExternalCommand(path: String, argsJson: String = "[]", callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return luaExecutor.submit<String> {
            val result = runCatching { ProjectCommandRunner.runExternal(projectDir, path, argsJson).toString() }
                .getOrElse { buildErrorJson(it.message ?: it.javaClass.simpleName) }
            if (callbackFn.isNotBlank()) runOnMain { evalJs(buildCallback(callbackFn, JSONObject.quote(result))) }
            result
        }.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }

    fun destroyLuaEngine() {
        luaSessions.values.forEach { it.close() }
        luaSessions.clear()
        luaExecutor.shutdownNow()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 18. ★ Rhino JavaScript 脚本执行引擎
    // ══════════════════════════════════════════════════════════════════════════

    private val rhinoSessions = ConcurrentHashMap<String, RhinoSession>()
    private val rhinoExecutor = ThreadPoolExecutor(
        2, 6, 60L, TimeUnit.SECONDS,
        LinkedBlockingQueue(16),
        { r -> Thread(r, "RhinoExec").also { it.isDaemon = true } },
        ThreadPoolExecutor.CallerRunsPolicy()
    ).also { it.allowCoreThreadTimeOut(true) }

    private fun buildRhinoVariables(): Map<String, Any?> = mapOf(
        "context" to context, "bridge" to this, "TAG" to "RhinoScript"
    )

    @JavascriptInterface
    fun runRhino(code: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val vars = buildRhinoVariables()
        val future: Future<ScriptResult> = rhinoExecutor.submit<ScriptResult> {
            RhinoScriptEngine.execute(code, vars)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            future.cancel(true)
            ScriptResult(success = false, output = "", error = "Rhino 脚本执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun runRhinoAsync(code: String, callbackFn: String) {
        if (!isCallerTrusted()) return
        val vars = buildRhinoVariables()
        rhinoExecutor.execute {
            val result = try {
                val inner: Future<ScriptResult> = rhinoExecutor.submit<ScriptResult> {
                    RhinoScriptEngine.execute(code, vars)
                }
                inner.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            } catch (e: TimeoutException) {
                ScriptResult(success = false, output = "", error = "Rhino 脚本执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
            } catch (e: Exception) {
                ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
            }
            val json = result.toJson()
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
    }

    @JavascriptInterface
    fun createRhinoSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        if (rhinoSessions.containsKey(sessionId)) return false
        if (rhinoSessions.size >= MAX_SESSIONS) return false
        rhinoSessions[sessionId] = RhinoSession(buildRhinoVariables())
        return true
    }

    @JavascriptInterface
    fun evalRhinoSession(sessionId: String, code: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val session = rhinoSessions[sessionId]
            ?: return buildErrorJson("Rhino 会话 '$sessionId' 不存在，请先调用 createRhinoSession()")
        val result = session.eval(code)
        val json   = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun closeRhinoSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        val session = rhinoSessions.remove(sessionId) ?: return false
        session.close()
        return true
    }

    @JavascriptInterface
    fun getRhinoEngineInfo(): String {
        if (!isCallerTrusted()) return "{}"
        return JSONObject().apply {
            put("engine",        "Mozilla Rhino")
            put("version",       "1.7.15")
            put("ecmaVersion",   "ES5（ECMAScript 5.1）")
            put("syntax",        "标准 JS ES5 语法，访问 Java 方法：obj.method()")
            put("variables",     JSONArray(listOf("context", "bridge", "TAG")))
            put("builtins",      JSONArray(listOf("print", "println")))
            put("sessions",      JSONArray(rhinoSessions.keys.toList()))
            put("maxSessions",   MAX_SESSIONS)
            put("timeoutSecs",   SCRIPT_TIMEOUT_SECONDS)
            put("optimizeLevel", -1)
        }.toString()
    }

    fun destroyRhinoEngine() {
        rhinoSessions.values.forEach { it.close() }
        rhinoSessions.clear()
        rhinoExecutor.shutdownNow()
    }


    // ══════════════════════════════════════════════════════════════════════════
    // ★ Android JavaScriptEngine（Google 官方 V8 沙盒）
    // ══════════════════════════════════════════════════════════════════════════

    private val v8Sessions = ConcurrentHashMap<String, V8Session>()

    private val v8Executor = ThreadPoolExecutor(
        2, 4,
        60L, TimeUnit.SECONDS,
        LinkedBlockingQueue(8),
        { r -> Thread(r, "V8Exec").also { it.isDaemon = true } },
        ThreadPoolExecutor.CallerRunsPolicy()
    ).also { it.allowCoreThreadTimeOut(true) }

    @JavascriptInterface
    fun isV8Available(): Boolean {
        if (!isCallerTrusted()) return false
        return V8ScriptEngine.isAvailable()
    }

    @JavascriptInterface
    fun runV8(code: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val future: Future<ScriptResult> = v8Executor.submit<ScriptResult> {
            V8ScriptEngine.execute(context, code, SCRIPT_TIMEOUT_SECONDS * 1000)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS + 5, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            future.cancel(true)
            ScriptResult(success = false, output = "", error = "V8 脚本执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun runV8Async(code: String, callbackFn: String) {
        if (!isCallerTrusted()) return
        v8Executor.execute {
            val result = try {
                val inner: Future<ScriptResult> = v8Executor.submit<ScriptResult> {
                    V8ScriptEngine.execute(context, code, SCRIPT_TIMEOUT_SECONDS * 1000)
                }
                inner.get(SCRIPT_TIMEOUT_SECONDS + 5, TimeUnit.SECONDS)
            } catch (e: TimeoutException) {
                ScriptResult(success = false, output = "", error = "V8 脚本执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
            } catch (e: Exception) {
                ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
            }
            val json = result.toJson()
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
    }

    @JavascriptInterface
    fun createV8Session(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        if (v8Sessions.containsKey(sessionId)) return false
        if (v8Sessions.size >= MAX_SESSIONS) return false
        if (!V8ScriptEngine.isAvailable()) return false
        v8Sessions[sessionId] = V8Session(context, SCRIPT_TIMEOUT_SECONDS * 1000)
        return true
    }

    @JavascriptInterface
    fun evalV8Session(sessionId: String, code: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val session = v8Sessions[sessionId]
            ?: return buildErrorJson("V8 会话 '$sessionId' 不存在，请先调用 createV8Session()")
        val result = session.eval(code)
        val json   = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun closeV8Session(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        val session = v8Sessions.remove(sessionId) ?: return false
        session.close()
        return true
    }

    @JavascriptInterface
    fun getV8EngineInfo(): String {
        if (!isCallerTrusted()) return "{}"
        return JSONObject().apply {
            put("engine",       "Android JavaScriptEngine (Google V8)")
            put("available",    V8ScriptEngine.isAvailable())
            put("ecmaVersion",  "ES2020+（现代 JavaScript）")
            put("runtime",      "C++ 层独立沙盒进程，无视 ART 限制")
            put("builtins",     JSONArray(listOf("print", "console.log", "console.warn", "console.error")))
            put("sessions",     JSONArray(v8Sessions.keys.toList()))
            put("maxSessions",  MAX_SESSIONS)
            put("timeoutSecs",  SCRIPT_TIMEOUT_SECONDS)
        }.toString()
    }

    fun destroyV8Engine() {
        v8Sessions.values.forEach { it.close() }
        v8Sessions.clear()
        v8Executor.shutdownNow()
        V8ScriptEngine.destroySandbox()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 20. ★ mXparser 数学表达式解析引擎
    // 原理：纯词法树/AST，零反射，零字节码，完全兼容 Android ART
    // ══════════════════════════════════════════════════════════════════════════

    private val mathExecutor = java.util.concurrent.ThreadPoolExecutor(
        1, 4, 60L, java.util.concurrent.TimeUnit.SECONDS,
        java.util.concurrent.LinkedBlockingQueue(16),
        { r -> Thread(r, "MxParserExec").also { it.isDaemon = true } },
        java.util.concurrent.ThreadPoolExecutor.CallerRunsPolicy()
    ).also { it.allowCoreThreadTimeOut(true) }

    /**
     * 同步计算数学表达式（无变量）。
     *
     * @param expression  数学表达式字符串，例如 "2+3*sin(pi)"、"sqrt(144)/2"
     * @param callbackFn  可选回调函数名（JS 端）；为空时仅返回 JSON 字符串
     * @return JSON 字符串：{success, output, returnValue, error}
     *
     * JS 示例：
     *   var r = JSON.parse(VDS.evalMath("sqrt(9) + log(e)"));
     *   console.log(r.returnValue); // "4"
     */
    @JavascriptInterface
    @JvmOverloads
    fun evalMath(expression: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val future: java.util.concurrent.Future<ScriptResult> = mathExecutor.submit<ScriptResult> {
            MxParserEngine.evaluate(expression)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, java.util.concurrent.TimeUnit.SECONDS)
        } catch (e: java.util.concurrent.TimeoutException) {
            future.cancel(true)
            ScriptResult(success = false, output = "", error = "数学表达式计算超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    /**
     * 异步计算数学表达式（无变量），结果通过回调返回。
     *
     * @param expression  数学表达式字符串
     * @param callbackFn  JS 回调函数名（必填）
     *
     * JS 示例：
     *   VDS.evalMathAsync("factorial(20)", "onMathResult");
     *   function onMathResult(json) { var r = JSON.parse(json); }
     */
    @JavascriptInterface
    fun evalMathAsync(expression: String, callbackFn: String) {
        if (!isCallerTrusted()) return
        mathExecutor.execute {
            val result = try {
                val inner: java.util.concurrent.Future<ScriptResult> = mathExecutor.submit<ScriptResult> {
                    MxParserEngine.evaluate(expression)
                }
                inner.get(SCRIPT_TIMEOUT_SECONDS, java.util.concurrent.TimeUnit.SECONDS)
            } catch (e: java.util.concurrent.TimeoutException) {
                ScriptResult(success = false, output = "", error = "数学表达式计算超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
            } catch (e: Exception) {
                ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
            }
            val json = result.toJson()
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
    }

    /**
     * 带自定义变量的同步数学表达式计算。
     *
     * @param expression  包含变量的表达式，例如 "x^2 + y*z"
     * @param argsJson    变量 JSON 对象字符串，例如 "{\"x\":3,\"y\":5,\"z\":2}"
     *                    所有值均视为 Double；不合法的值被忽略
     * @param callbackFn  可选回调函数名
     * @return JSON 字符串：{success, output, returnValue, error}
     *
     * JS 示例：
     *   var r = JSON.parse(VDS.evalMathWithArgs("x^2 + y", JSON.stringify({x:3, y:5})));
     *   console.log(r.returnValue); // "14"
     */
    @JavascriptInterface
    @JvmOverloads
    fun evalMathWithArgs(expression: String, argsJson: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val args: Map<String, Double> = try {
            val jo = JSONObject(argsJson)
            jo.keys().asSequence().mapNotNull { k ->
                val v = jo.opt(k)
                val d = when (v) {
                    is Number -> v.toDouble()
                    is String -> v.toDoubleOrNull()
                    else      -> null
                }
                if (d != null) k to d else null
            }.toMap()
        } catch (e: Exception) {
            return buildErrorJson("argsJson 解析失败: ${e.message}")
        }
        val future: java.util.concurrent.Future<ScriptResult> = mathExecutor.submit<ScriptResult> {
            MxParserEngine.evaluateWithArgs(expression, args)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, java.util.concurrent.TimeUnit.SECONDS)
        } catch (e: java.util.concurrent.TimeoutException) {
            future.cancel(true)
            ScriptResult(success = false, output = "", error = "数学表达式计算超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    /**
     * 返回 mXparser 引擎信息。
     *
     * JS 示例：
     *   var info = JSON.parse(VDS.getMxParserInfo());
     *   console.log(info.version); // "6.1.1"
     */
    @JavascriptInterface
    fun getMxParserInfo(): String {
        if (!isCallerTrusted()) return "{}"
        return JSONObject().apply {
            put("engine",      "mXparser")
            put("version",     "6.1.1")
            put("syntax",      "数学表达式（支持 500+ 内置函数/常量，含三角、对数、统计、矩阵等）")
            put("principle",   "纯词法树/AST，零反射，零字节码生成，完全兼容 Android ART")
            put("constants",   "pi, e, [phi], [gam], [inf], [nan] 等")
            put("functions",   "sin/cos/tan, sqrt, ln/log, abs, factorial, gcd, lcm, 等 500+")
            put("timeoutSecs", SCRIPT_TIMEOUT_SECONDS)
        }.toString()
    }

    fun destroyMathEngine() {
        mathExecutor.shutdownNow()
    }

    // ════════════════════════════════════════════════════���═════════════════════
    // ★ Apache Commons JEXL3 脚本引擎
    // 原理：基于 AST 抽象语法树纯解释执行，语法极像 JS（ES5 子集）
    // 依赖：org.apache.commons:commons-jexl3:3.3
    // ══════════════════════════════════════════════════════════════════════════

    private val jexlSessions = ConcurrentHashMap<String, JexlSession>()

    private val jexlExecutor = ThreadPoolExecutor(
        2, 6, 60L, TimeUnit.SECONDS,
        LinkedBlockingQueue(16),
        { r -> Thread(r, "JexlExec").also { it.isDaemon = true } },
        ThreadPoolExecutor.CallerRunsPolicy()
    ).also { it.allowCoreThreadTimeOut(true) }

    @JavascriptInterface
    fun runJexl(code: String, callbackFn: String = "", varsJson: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val vars = parseVarsJson(varsJson)
        val future: Future<ScriptResult> = jexlExecutor.submit<ScriptResult> {
            JexlScriptEngine.execute(code, vars)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            future.cancel(true)
            ScriptResult(success = false, output = "", error = "JEXL 脚本执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun runJexlAsync(code: String, callbackFn: String, varsJson: String = "") {
        if (!isCallerTrusted()) return
        val vars = parseVarsJson(varsJson)
        // 修复：直接在 executor 线程中执行，不再嵌套 submit。
        // 原嵌套 submit 在线程池满时（CallerRunsPolicy），外层线程阻塞于 inner.get()，
        // 而内层任务无空闲线程可用，造成死锁，JexlScriptEngine 静态初始化块
        // 中断 → ExceptionInInitializerError，后续访问则抛 NoClassDefFoundError。
        jexlExecutor.execute {
            val result = try {
                val ft = java.util.concurrent.FutureTask<ScriptResult> {
                    JexlScriptEngine.execute(code, vars)
                }
                ft.run()
                ft.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            } catch (e: TimeoutException) {
                ScriptResult(success = false, output = "", error = "JEXL 脚本执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
            } catch (e: Exception) {
                ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
            }
            val json = result.toJson()
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
    }

    @JavascriptInterface
    fun createJexlSession(sessionId: String, varsJson: String = ""): Boolean {
        if (!isCallerTrusted()) return false
        if (jexlSessions.containsKey(sessionId)) return false
        if (jexlSessions.size >= MAX_SESSIONS) return false
        val vars = parseVarsJson(varsJson)
        jexlSessions[sessionId] = JexlSession(vars)
        return true
    }

    @JavascriptInterface
    fun evalJexlSession(sessionId: String, code: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val session = jexlSessions[sessionId]
            ?: return buildErrorJson("JEXL 会话 '$sessionId' 不存在，请先调用 createJexlSession()")
        val future: Future<ScriptResult> = jexlExecutor.submit<ScriptResult> {
            session.eval(code)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            ScriptResult(success = false, output = "", error = "JEXL 会话脚本执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun closeJexlSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        val session = jexlSessions.remove(sessionId) ?: return false
        session.close()
        return true
    }

    @JavascriptInterface
    fun getJexlEngineInfo(): String {
        if (!isCallerTrusted()) return "{}"
        return JSONObject().apply {
            put("engine",      "Apache Commons JEXL3")
            put("version",     "3.3")
            put("syntax",      "类 JavaScript（ES5 子集）：变量、函数、条件、循环、运算符、字符串操作等")
            put("principle",   "纯 AST 抽象语法树解释执行，零字节码生成，完全兼容 Android ART")
            put("print",       "内置 print(x) / println(x) 辅助函数，输出收录于 output 字段")
            put("sessions",    JSONArray(jexlSessions.keys.toList()))
            put("maxSessions", MAX_SESSIONS)
            put("timeoutSecs", SCRIPT_TIMEOUT_SECONDS)
        }.toString()
    }

    fun destroyJexlEngine() {
        jexlSessions.values.forEach { it.close() }
        jexlSessions.clear()
        jexlExecutor.shutdownNow()
    }

    private fun parseVarsJson(varsJson: String): Map<String, Any?> {
        if (varsJson.isBlank()) return emptyMap()
        return try {
            val jo = JSONObject(varsJson)
            jo.keys().asSequence().associate { k -> k to convertJsonValue(jo.get(k)) }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /**
     * 递归将 org.json 类型转换为纯 Java 类型，兼容 JUEL/EL 引擎：
     *  - JSONArray  → ArrayList（EL 中可用 list[0]、list.size() 等）
     *  - JSONObject → LinkedHashMap（EL 中可用 map['key']、map.key 等）
     *  - 基础类型直接返回
     *
     * 避免 Android 上 java.beans.Introspector 缺失导致的 NoClassDefFoundError。
     */
    private fun convertJsonValue(value: Any?): Any? = when (value) {
        is JSONArray  -> {
            val list = ArrayList<Any?>(value.length())
            for (i in 0 until value.length()) list.add(convertJsonValue(value.opt(i)))
            list
        }
        is JSONObject -> {
            val map = java.util.LinkedHashMap<String, Any?>()
            value.keys().forEach { k -> map[k] = convertJsonValue(value.opt(k)) }
            map
        }
        JSONObject.NULL -> null
        else -> value
    }


    // ══════════════════════════════════════════════════════════════════════════
    // ★ Thymeleaf HTML 模板引擎
    // 依赖：org.thymeleaf:thymeleaf:3.1.3.RELEASE
    // ══════════════════════════════════════════════════════════════════════════

    private val thymeleafSessions = ConcurrentHashMap<String, ThymeleafSession>()

    private val thymeleafExecutor = ThreadPoolExecutor(
        2, 6, 60L, TimeUnit.SECONDS,
        LinkedBlockingQueue(16),
        { r -> Thread(r, "ThymeleafExec").also { it.isDaemon = true } },
        ThreadPoolExecutor.CallerRunsPolicy()
    ).also { it.allowCoreThreadTimeOut(true) }

    @JavascriptInterface
    fun runThymeleaf(template: String, callbackFn: String = "", varsJson: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val vars = parseVarsJson(varsJson)
        val future: Future<ScriptResult> = thymeleafExecutor.submit<ScriptResult> {
            ThymeleafScriptEngine.execute(template, vars)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            future.cancel(true)
            ScriptResult(success = false, output = "", error = "Thymeleaf 模板渲染超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun runThymeleafAsync(template: String, callbackFn: String, varsJson: String = "") {
        if (!isCallerTrusted()) return
        val vars = parseVarsJson(varsJson)
        thymeleafExecutor.execute {
            val result = try {
                val ft = java.util.concurrent.FutureTask<ScriptResult> {
                    ThymeleafScriptEngine.execute(template, vars)
                }
                ft.run()
                ft.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            } catch (e: TimeoutException) {
                ScriptResult(success = false, output = "", error = "Thymeleaf 渲染超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
            } catch (e: Exception) {
                ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
            }
            val json = result.toJson()
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
    }

    @JavascriptInterface
    fun createThymeleafSession(sessionId: String, varsJson: String = ""): Boolean {
        if (!isCallerTrusted()) return false
        if (thymeleafSessions.containsKey(sessionId)) return false
        if (thymeleafSessions.size >= MAX_SESSIONS) return false
        val vars = parseVarsJson(varsJson)
        thymeleafSessions[sessionId] = ThymeleafSession(vars)
        return true
    }

    @JavascriptInterface
    fun renderThymeleafSession(sessionId: String, template: String, callbackFn: String = "", extraVarsJson: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val session = thymeleafSessions[sessionId]
            ?: return buildErrorJson("Thymeleaf 会话 '$sessionId' 不存在，请先调用 createThymeleafSession()")
        val extraVars = parseVarsJson(extraVarsJson)
        val future: Future<ScriptResult> = thymeleafExecutor.submit<ScriptResult> {
            session.render(template, extraVars)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            ScriptResult(success = false, output = "", error = "Thymeleaf 会话渲染超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun closeThymeleafSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        val session = thymeleafSessions.remove(sessionId) ?: return false
        session.close()
        return true
    }

    @JavascriptInterface
    fun getThymeleafEngineInfo(): String {
        if (!isCallerTrusted()) return "{}"
        return JSONObject().apply {
            put("engine",      "Thymeleaf")
            put("version",     "3.1.3.RELEASE")
            put("syntax",      "HTML 模板方言：th:text / th:if / th:each / th:attr 等标准方言，纯字符串渲染")
            put("principle",   "纯 Java 字符串与 DOM 树解析，零字节码生成，完全兼容 Android ART")
            put("sessions",    JSONArray(thymeleafSessions.keys.toList()))
            put("maxSessions", MAX_SESSIONS)
            put("timeoutSecs", SCRIPT_TIMEOUT_SECONDS)
        }.toString()
    }

    fun destroyThymeleafEngine() {
        thymeleafSessions.values.forEach { it.close() }
        thymeleafSessions.clear()
        thymeleafExecutor.shutdownNow()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // ★ Liqp Liquid 模板引擎
    // 原理：纯 Java + ANTLR 词法/语法解析，零字节码生成，完全兼容 Android ART
    // 依赖：nl.big-o:liqp:0.9.2.3
    // ══════════════════════════════════════════════════════════════════════════

    private val liquidSessions = ConcurrentHashMap<String, LiquidSession>()

    private val liquidExecutor = ThreadPoolExecutor(
        2, 6, 60L, TimeUnit.SECONDS,
        LinkedBlockingQueue(16),
        { r -> Thread(r, "LiquidExec").also { it.isDaemon = true } },
        ThreadPoolExecutor.CallerRunsPolicy()
    ).also { it.allowCoreThreadTimeOut(true) }

    /**
     * 同步渲染一段 Liquid 模板。
     *
     * @param template   Liquid 模板字符串（支持 {{ }} 输出 / {% %} 标签 / 过滤器）
     * @param callbackFn 可选回调函数名（JS 端）；为空时仅返回 JSON 字符串
     * @param varsJson   可选 JSON 字符串，键值对作为模板变量注入
     * @return JSON 字符串：{success, output, returnValue, error}
     *
     * JS 示例：
     *   var r = JSON.parse(VDS.runLiquid("Hi {{ name }}!", "", '{"name":"tobi"}'));
     *   console.log(r.output); // "Hi tobi!"
     */
    @JavascriptInterface
    fun runLiquid(template: String, callbackFn: String = "", varsJson: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val vars = parseVarsJson(varsJson)
        val future: Future<ScriptResult> = liquidExecutor.submit<ScriptResult> {
            LiquidScriptEngine.execute(template, vars)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            future.cancel(true)
            ScriptResult(success = false, output = "", error = "Liquid 模板渲染超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    /**
     * 异步渲染一段 Liquid 模板，结果通过 JS 回调返回。
     */
    @JavascriptInterface
    fun runLiquidAsync(template: String, callbackFn: String, varsJson: String = "") {
        if (!isCallerTrusted()) return
        val vars = parseVarsJson(varsJson)
        liquidExecutor.execute {
            val result = try {
                val ft = java.util.concurrent.FutureTask<ScriptResult> {
                    LiquidScriptEngine.execute(template, vars)
                }
                ft.run()
                ft.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            } catch (e: TimeoutException) {
                ScriptResult(success = false, output = "", error = "Liquid 渲染超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
            } catch (e: Exception) {
                ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
            }
            val json = result.toJson()
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
    }

    /**
     * 创建一个持久化 Liquid 渲染会话，多次 renderLiquidSession 共享变量空间。
     */
    @JavascriptInterface
    fun createLiquidSession(sessionId: String, varsJson: String = ""): Boolean {
        if (!isCallerTrusted()) return false
        if (liquidSessions.containsKey(sessionId)) return false
        if (liquidSessions.size >= MAX_SESSIONS) return false
        val vars = parseVarsJson(varsJson)
        liquidSessions[sessionId] = LiquidSession(vars)
        return true
    }

    @JavascriptInterface
    fun renderLiquidSession(sessionId: String, template: String, callbackFn: String = "", extraVarsJson: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val session = liquidSessions[sessionId]
            ?: return buildErrorJson("Liquid 会话 '$sessionId' 不存在，请先调用 createLiquidSession()")
        val extraVars = parseVarsJson(extraVarsJson)
        val future: Future<ScriptResult> = liquidExecutor.submit<ScriptResult> {
            session.render(template, extraVars)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            ScriptResult(success = false, output = "", error = "Liquid 会话渲染超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun closeLiquidSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        val session = liquidSessions.remove(sessionId) ?: return false
        session.close()
        return true
    }

    @JavascriptInterface
    fun getLiquidEngineInfo(): String {
        if (!isCallerTrusted()) return "{}"
        return JSONObject().apply {
            put("engine",      "Liqp (Liquid)")
            put("version",     "0.9.2.3")
            put("flavor",      "LIQUID（Shopify Liquid 标准方言）")
            put("syntax",      "{{ var }} 输出、{% if %}/{% for %}/{% case %} 标签、| filter 过滤器")
            put("principle",   "纯 Java + ANTLR 词法/语法解析，零字节码生成，完全兼容 Android ART")
            put("sessions",    JSONArray(liquidSessions.keys.toList()))
            put("maxSessions", MAX_SESSIONS)
            put("timeoutSecs", SCRIPT_TIMEOUT_SECONDS)
        }.toString()
    }

    fun destroyLiquidEngine() {
        liquidSessions.values.forEach { it.close() }
        liquidSessions.clear()
        liquidExecutor.shutdownNow()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // ★ Apache FreeMarker 模板引擎
    // 原理：纯 Java FTL 解析与渲染，零依赖，零字节码生成，完全兼容 Android ART
    // 依赖：org.freemarker:freemarker:2.3.34
    // 语法：${var}  <#if>…</#if>  <#list items as i>…</#list>  <#assign>
    // ══════════════════════════════════════════════════════════════════════════

    private val freemarkerSessions = ConcurrentHashMap<String, FreemarkerSession>()

    private val freemarkerExecutor = ThreadPoolExecutor(
        2, 6, 60L, TimeUnit.SECONDS,
        LinkedBlockingQueue(16),
        { r -> Thread(r, "FreeMarkerExec").also { it.isDaemon = true } },
        ThreadPoolExecutor.CallerRunsPolicy()
    ).also { it.allowCoreThreadTimeOut(true) }

    /**
     * 同步渲染一段 FreeMarker 模板。
     *
     * @param template   FreeMarker 模板字符串（FTL 语法）
     * @param callbackFn 可选回调函数名（JS 端）；为空时仅返回 JSON 字符串
     * @param varsJson   可选 JSON 字符串，键值对作为模板数据模型注入
     * @return JSON 字符串：{success, output, returnValue, error}
     *
     * JS 示例：
     *   var r = JSON.parse(VDS.runFreemarker(
     *     'Hello, ${name}! <#if vip>VIP 用户</#if>',
     *     "", '{"name":"Alice","vip":true}'
     *   ));
     *   console.log(r.output); // "Hello, Alice! VIP 用户"
     */
    @JavascriptInterface
    fun runFreemarker(template: String, callbackFn: String = "", varsJson: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val vars = parseVarsJson(varsJson)
        val future: Future<ScriptResult> = freemarkerExecutor.submit<ScriptResult> {
            FreemarkerScriptEngine.execute(template, vars)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            future.cancel(true)
            ScriptResult(success = false, output = "", error = "FreeMarker 模板渲染超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    /**
     * 异步渲染一段 FreeMarker 模板，结果通过 JS 回调返回。
     */
    @JavascriptInterface
    fun runFreemarkerAsync(template: String, callbackFn: String, varsJson: String = "") {
        if (!isCallerTrusted()) return
        val vars = parseVarsJson(varsJson)
        freemarkerExecutor.execute {
            val result = try {
                val ft = java.util.concurrent.FutureTask<ScriptResult> {
                    FreemarkerScriptEngine.execute(template, vars)
                }
                ft.run()
                ft.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            } catch (e: TimeoutException) {
                ScriptResult(success = false, output = "", error = "FreeMarker 渲染超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
            } catch (e: Exception) {
                ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
            }
            val json = result.toJson()
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
    }

    /**
     * 创建一个持久化 FreeMarker 渲染会话，多次 renderFreemarkerSession 共享数据模型变量。
     */
    @JavascriptInterface
    fun createFreemarkerSession(sessionId: String, varsJson: String = ""): Boolean {
        if (!isCallerTrusted()) return false
        if (freemarkerSessions.containsKey(sessionId)) return false
        if (freemarkerSessions.size >= MAX_SESSIONS) return false
        val vars = parseVarsJson(varsJson)
        freemarkerSessions[sessionId] = FreemarkerSession(vars)
        return true
    }

    @JavascriptInterface
    fun renderFreemarkerSession(sessionId: String, template: String, callbackFn: String = "", extraVarsJson: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val session = freemarkerSessions[sessionId]
            ?: return buildErrorJson("FreeMarker 会话 '$sessionId' 不存在，请先调用 createFreemarkerSession()")
        val extraVars = parseVarsJson(extraVarsJson)
        val future: Future<ScriptResult> = freemarkerExecutor.submit<ScriptResult> {
            session.render(template, extraVars)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            ScriptResult(success = false, output = "", error = "FreeMarker 会话渲染超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun closeFreemarkerSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        val session = freemarkerSessions.remove(sessionId) ?: return false
        session.close()
        return true
    }

    @JavascriptInterface
    fun getFreemarkerEngineInfo(): String {
        if (!isCallerTrusted()) return "{}"
        return JSONObject().apply {
            put("engine",      "Apache FreeMarker")
            put("version",     "2.3.34")
            put("flavor",      "FTL（FreeMarker Template Language）")
            put("syntax",      "\${var} 输出、<#if>/<#list>/<#assign>/<#macro> 标签、?string/?number 内建函数、!默认值运算符")
            put("principle",   "纯 Java FTL 解析与渲染，零依赖，零字节码生成，完全兼容 Android ART")
            put("sessions",    JSONArray(freemarkerSessions.keys.toList()))
            put("maxSessions", MAX_SESSIONS)
            put("timeoutSecs", SCRIPT_TIMEOUT_SECONDS)
        }.toString()
    }

    fun destroyFreemarkerEngine() {
        freemarkerSessions.values.forEach { it.close() }
        freemarkerSessions.clear()
        freemarkerExecutor.shutdownNow()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // ★ JUEL（Java Unified EL）表达式引擎
    // 原理：标准 Java 统一表达式语言独立实现，纯 AST 树解析与反射读取，无动态编译
    // 依赖：de.odysseus.juel:juel-impl:2.2.7
    // ══════════════════════════════════════════════════════════════════════════

    private val juelSessions = ConcurrentHashMap<String, JuelSession>()

    private val juelExecutor = ThreadPoolExecutor(
        2, 6, 60L, TimeUnit.SECONDS,
        LinkedBlockingQueue(16),
        { r -> Thread(r, "JuelExec").also { it.isDaemon = true } },
        ThreadPoolExecutor.CallerRunsPolicy()
    ).also { it.allowCoreThreadTimeOut(true) }

    @JavascriptInterface
    fun runJuel(expression: String, callbackFn: String = "", varsJson: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val vars = parseVarsJson(varsJson)
        val future: Future<ScriptResult> = juelExecutor.submit<ScriptResult> {
            JuelScriptEngine.execute(expression, vars)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            future.cancel(true)
            ScriptResult(success = false, output = "", error = "JUEL 表达式执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun runJuelAsync(expression: String, callbackFn: String, varsJson: String = "") {
        if (!isCallerTrusted()) return
        val vars = parseVarsJson(varsJson)
        juelExecutor.execute {
            val result = try {
                val ft = java.util.concurrent.FutureTask<ScriptResult> {
                    JuelScriptEngine.execute(expression, vars)
                }
                ft.run()
                ft.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            } catch (e: TimeoutException) {
                ScriptResult(success = false, output = "", error = "JUEL 表达式执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
            } catch (e: Exception) {
                ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
            }
            val json = result.toJson()
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
    }

    @JavascriptInterface
    fun createJuelSession(sessionId: String, varsJson: String = ""): Boolean {
        if (!isCallerTrusted()) return false
        if (juelSessions.containsKey(sessionId)) return false
        if (juelSessions.size >= MAX_SESSIONS) return false
        val vars = parseVarsJson(varsJson)
        juelSessions[sessionId] = JuelSession(vars)
        return true
    }

    @JavascriptInterface
    fun evalJuelSession(sessionId: String, expression: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val session = juelSessions[sessionId]
            ?: return buildErrorJson("JUEL 会话 \'$sessionId\' 不存在，请先调用 createJuelSession()")
        val future: Future<ScriptResult> = juelExecutor.submit<ScriptResult> {
            session.eval(expression)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            ScriptResult(success = false, output = "", error = "JUEL 会话表达式执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${e.message}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    @JavascriptInterface
    fun closeJuelSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        val session = juelSessions.remove(sessionId) ?: return false
        session.close()
        return true
    }

    @JavascriptInterface
    fun getJuelEngineInfo(): String {
        if (!isCallerTrusted()) return "{}"
        return JSONObject().apply {
            put("engine",      "JUEL (Java Unified EL)")
            put("version",     "2.2.7")
            put("syntax",      "标准 Java EL 2.2（JSR-341）：${'$'}{expr} / #{expr}，支持算术、比较、逻辑、三元、属性访问、方法调用、empty 操作符")
            put("principle",   "纯 AST 树解析与反射读取，无动态编译，无字节码生成，完全兼容 Android ART")
            put("print",       "内置 ${'$'}{print(x)} / ${'$'}{println(x)} 辅助函数，输出收录于 output 字段")
            put("sessions",    org.json.JSONArray(juelSessions.keys.toList()))
            put("maxSessions", MAX_SESSIONS)
            put("timeoutSecs", SCRIPT_TIMEOUT_SECONDS)
        }.toString()
    }

    fun destroyJuelEngine() {
        juelSessions.values.forEach { it.close() }
        juelSessions.clear()
        juelExecutor.shutdownNow()
    }

    private fun buildErrorJson(errorMsg: String): String =
        JSONObject().apply {
            put("success",     false)
            put("output",      "")
            put("returnValue", "")
            put("error",       errorMsg)
        }.toString()
}
