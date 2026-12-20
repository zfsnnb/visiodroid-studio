package com.zfsn.visiodroidstudio.ui.editor

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.Activity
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
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.webkit.WebView
import com.zfsn.visiodroidstudio.ui.expressive.Toast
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
import androidx.core.content.ContextCompat
import org.thymeleaf.context.Context as ThymeleafContext

private const val COMMAND_OUTPUT_LIMIT = 64 * 1024
private const val COMMAND_TIMEOUT_SECONDS = 10L

/**
 * AndroidBridge — JavaScript ↔ Android 原生能力桥接层
 *
 * ⚠ JS 端调用前缀为 VDS（VisioDroid Studio 缩写）
 *
 * 注入方式（Kotlin 端）：
 *   webView.addJavascriptInterface(AndroidBridge(ctx, webView, projectDir), "VDS")
 *
 * 基础示例：
 *   VDS.showToast("Hello!");
 *   VDS.vibrate(100);
 *   const info = JSON.parse(VDS.getDeviceInfo());
 *   const name = VDS.getAppName();
 *
 * 所有方法均通过 @JavascriptInterface 注解暴露，调用线程为 WebView 的 JS 线程。
 * UI 操作通过 webView.post { } 切换到主线程执行。
 *
 * ⚠ 安全：所有 @JavascriptInterface 方法在执行前均校验调用方来源，
 *   仅允许 http://127.0.0.1 或 https://127.0.0.1 的页面调用。
 *
 * ── 优化说明 ────────────────────────────────────────────────────────────────
 *  1. runJavaAsync / runLuaAsync / runRhinoAsync 不再创建裸 Thread，改用有界线程池
 *     （core=2, max=6），避免恶意/失误调用导致线程无限增长。
 *  2. runJava / runJavaAsync / runLua / runLuaAsync / runRhino / runRhinoAsync
 *     均受 SCRIPT_TIMEOUT_SECONDS（默认 30s）超时保护，超时后强制中断并返回错误。
 *  3. bshSessions / luaSessions / rhinoSessions 增加 MAX_SESSIONS（默认 16）上限。
 *  4. 新增 destroyScriptEngine() / destroyLuaEngine() / destroyRhinoEngine() /
 *     destroyV8Engine()，供宿主在 Activity/Fragment 销毁时主动释放所有资源。
 *  5. AndroidJSEngine（V8）：谷歌官方沙盒，C++ 层独立进程，支持 ES2020+ 现代语法。
 * ───────────────────────────────────────────────────────────────────────────
 */
class AndroidBridge(
    private val context: Context,
    private val webView: WebView,
    private val projectDir: File,
    private val permissionRequester: ((Array<String>, String?) -> Unit)? = null,
    private val floatingWindowManager: FloatingWebWindowManager? = null
) {

    // ── 下载控制开关（可由 JS 端动态修改）────────────────────────────────────
    /** 是否启用下载功能，默认 true。false 时所有下载请求将被静默忽略。 */
    @Volatile var downloadEnabled: Boolean = true
        private set

    /** 是否显示下载确认弹窗，默认 true。false 时直接触发下载，不弹框。 */
    @Volatile var downloadPromptEnabled: Boolean = true
        private set
    @Volatile var downloadPromptTitle: String = "确认下载"
        private set
    @Volatile var downloadPromptMessage: String = "确定要下载此文件吗？"
        private set
    @Volatile var downloadPromptExtraInfo: String = ""
        private set
    @Volatile var onDownloadFile: ((url: String, fileName: String, mimeType: String) -> Unit)? = null

    // ── 安全：缓存当前页面 URL，由 WebViewClient.onPageStarted 更新 ──────────
    /**
     * 当前 WebView 页面的 URL，由外部（PreviewScreen）在 onPageStarted 时写入。
     * 使用 @Volatile 保证 JS 线程与主线程之间的可见性。
     */
    @Volatile private var _currentPageUrl: String = ""

    /**
     * 由 PreviewScreen 的 WebViewClient.onPageStarted 调用，更新当前页面 URL。
     * 必须在每次页面开始加载时调用，以保证来源校验的准确性。
     */
    internal fun onPageUrl(url: String) {
        _currentPageUrl = url
    }

    /**
     * 来源校验：仅允许 http://127.0.0.1 或 https://127.0.0.1 的页面调用原生方法。
     * 非信任来源直接返回 false，调用方应立即 return，不执行任何逻辑。
     */
    private fun isCallerTrusted(): Boolean {
        return isTrustedPreviewTopLevelUrl(_currentPageUrl)
    }

    // ── 内部工具 ─────────────────────────────────────────────────────────────

    /** 在主线程运行 UI 操作 */
    private fun runOnMain(block: () -> Unit) = webView.post(block)

    private fun <T> runOnMainSync(fallback: T, block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return runCatching { block() }.getOrDefault(fallback)
        val latch = CountDownLatch(1)
        var result = fallback
        webView.post {
            result = runCatching { block() }.getOrDefault(fallback)
            latch.countDown()
        }
        latch.await(3, TimeUnit.SECONDS)
        return result
    }

    /** 将 JS 回调函数名 + 参数组合成可执行的 JS 代码 */
    private fun buildCallback(callbackName: String?, vararg args: String): String {
        if (callbackName.isNullOrBlank()) return ""
        val joined = args.joinToString(",")
        return "(function(){try{if(typeof window[${JSONObject.quote(callbackName)}]==='function')" +
                "{window[${JSONObject.quote(callbackName)}]($joined);}}catch(e){console.error(e);}})();"
    }

    private fun evalJs(script: String) {
        runOnMain {
            if (!isTrustedPreviewTopLevelUrl(_currentPageUrl)) return@runOnMain
            webView.evaluateJavascript(script, null)
        }
    }

    private fun findActivity(): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return null
    }

    private fun resolveFile(path: String): File = when {
        path.startsWith("/")       -> File(path)
        path.startsWith("assets/") -> File(projectDir, "src/main/assets/" + path.substring(7))
        else                       -> File(projectDir, path)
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

    private fun buildSuccessJson(block: JSONObject.() -> Unit = {}): String =
        JSONObject().apply {
            put("success", true)
            block()
        }.toString()

    // ══════════════════════════════════════════════════════════════════════════
    // 1. UI / 提示
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 显示 Toast 消息。
     * @param message 提示文字
     * @param duration "short"（默认）或 "long"
     *
     * JS: VDS.showToast("Hello!");
     */
    @JavascriptInterface
    fun showToast(message: String, duration: String = "short") {
        if (!isCallerTrusted()) return
        val len = if (duration.equals("long", ignoreCase = true))
            Toast.LENGTH_LONG else Toast.LENGTH_SHORT
        runOnMain { Toast.makeText(context, message, len).show() }
    }

    /**
     * 弹出系统 Alert 对话框，点击确认后可触发 JS 回调。
     * @param title       对话框标题
     * @param message     对话框内容
     * @param callbackFn  可选，用户点击"确定"后调用的 JS 函数名
     *
     * JS: VDS.showAlert("提示", "操作成功", "onAlertClosed")
     */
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

    /**
     * 弹出系统 Confirm 对话框。
     * @param title      标题
     * @param message    内容
     * @param callbackFn 用户点击后调用的 JS 函数名，参数为 true/false
     *
     * JS: VDS.showConfirm("确认", "是否删除？", "onConfirmResult")
     *     function onConfirmResult(ok) { if (ok) doDelete(); }
     */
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
    fun hasFloatingWindowPermission(): Boolean {
        if (!isCallerTrusted()) return false
        return floatingWindowManager?.hasPermission() ?: false
    }

    @JavascriptInterface
    fun openFloatingWindowPermission(): Boolean {
        if (!isCallerTrusted()) return false
        return floatingWindowManager?.openPermissionSettings() ?: false
    }

    @JavascriptInterface
    fun startFloatingWindow(url: String, width: Int = 400, height: Int = 600, hideToolbar: Boolean = false, x: Int = 100, y: Int = 200): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗")
        return runOnMainSync(buildErrorJson("悬浮窗启动失败")) {
            manager.start(url, _currentPageUrl, width, height, hideToolbar, x, y).toString()
        }
    }

    @JavascriptInterface
    fun startFloatingWindowConfig(configJson: String): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗")
        return runOnMainSync(buildErrorJson("悬浮窗启动失败")) {
            manager.startConfig(configJson, _currentPageUrl).toString()
        }
    }

    @JavascriptInterface
    fun closeFloatingWindow(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗")
        return runOnMainSync(buildErrorJson("悬浮窗关闭失败")) { manager.close().toString() }
    }

    @JavascriptInterface
    fun minimizeFloatingWindow(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗")
        return runOnMainSync(buildErrorJson("悬浮窗最小化失败")) { manager.minimize().toString() }
    }

    @JavascriptInterface
    fun setFloatingWindowSize(width: Int, height: Int): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗")
        return runOnMainSync(buildErrorJson("悬浮窗大小设置失败")) { manager.setSize(width, height).toString() }
    }

    @JavascriptInterface
    fun setFloatingWindowPosition(x: Int, y: Int): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗")
        return runOnMainSync(buildErrorJson("悬浮窗位置设置失败")) { manager.setPosition(x, y).toString() }
    }

    @JavascriptInterface
    fun setFloatingWindowFocusable(enabled: Boolean): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗")
        return runOnMainSync(buildErrorJson("悬浮窗焦点设置失败")) { manager.setFocusable(enabled).toString() }
    }

    @JavascriptInterface
    fun setFloatingWindowToolbarHidden(hidden: Boolean): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗")
        return runOnMainSync(buildErrorJson("悬浮窗工具条设置失败")) { manager.setToolbarHidden(hidden).toString() }
    }

    @JavascriptInterface
    fun setFloatingWindowStyle(styleJson: String): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗")
        return runOnMainSync(buildErrorJson("悬浮窗样式设置失败")) { manager.setStyle(styleJson).toString() }
    }

    @JavascriptInterface
    fun getFloatingWindowState(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val manager = floatingWindowManager ?: return buildErrorJson("当前宿主不支持悬浮窗")
        return runOnMainSync(buildErrorJson("悬浮窗状态读取失败")) { buildSuccessJson {
            put("state", manager.stateJson())
        } }
    }

    fun destroyFloatingWindow() {
        floatingWindowManager?.close()
    }

    /**
     * 弹出输入对话框。
     * @param title        标题
     * @param hint         输入框提示文字
     * @param defaultValue 默认值
     * @param callbackFn   JS 函数名，参数为输入的字符串（取消为 null）
     *
     * JS: VDS.showPrompt("命名", "请输入文件名", "untitled.html", "onPromptResult")
     */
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
                .setNegativeButton("取消") { _, _ ->
                    evalJs(buildCallback(callbackFn, "null"))
                }
                .setOnCancelListener {
                    evalJs(buildCallback(callbackFn, "null"))
                }
                .show()
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 2. 振动
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 触发振动。
     * @param durationMs 振动时长（毫秒），默认 100ms
     *
     * JS: VDS.vibrate(200)
     */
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

    /**
     * 将文本复制到剪贴板。
     * @param text 要复制���文本
     * @return true 表示成功
     *
     * JS: var ok = VDS.copyToClipboard("Hello!")
     */
    @JavascriptInterface
    fun copyToClipboard(text: String): Boolean {
        if (!isCallerTrusted()) return false
        return try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("text", text))
            true
        } catch (_: Exception) { false }
    }

    /**
     * 读取剪贴板文本内容。
     * @return 剪贴板文本，失败返回空字符串
     *
     * JS: var text = VDS.getClipboardText()
     */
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

    /**
     * 调用系统分享面板分享文本内容。
     * @param text    分享正文
     * @param subject 可选的标题（邮件等场景使用）
     *
     * JS: VDS.shareText("看这个网站：https://example.com", "推荐给你")
     */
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

    /**
     * 在系统浏览器中打开指定 URL。
     * @param url 要打开的地址
     *
     * JS: VDS.openUrl("https://developer.android.com")
     */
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

    // ══════════════════════════════════════════════════════════════════════════
    // 6. 设备信息
    // ════════════════════════════════════��═════════════════════════════════════

    /**
     * 获取设备基本信息（JSON 字符串）。
     * JS: var info = JSON.parse(VDS.getDeviceInfo())
     */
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

    /**
     * 获取屏幕尺寸（px）。
     * @return JSON: {"width": 1080, "height": 2400, "density": 2.625}
     *
     * JS: var scr = JSON.parse(VDS.getScreenInfo())
     */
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

    /**
     * 获取当前设备的唯一 ID（Android ID）。
     * JS: var id = VDS.getDeviceId()
     */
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
        val dm = context.resources.displayMetrics
        val batteryIntent = runCatching { context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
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
        if (!hasPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) && !hasPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)) {
            return buildErrorJson("缺少定位权限")
        }
        return runCatching {
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val providers = manager.getProviders(true)
            val best: Location? = providers.mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
                .maxByOrNull { it.time }
            if (best == null) buildErrorJson("没有缓存位置") else JSONObject().apply {
                put("success", true)
                put("latitude", best.latitude)
                put("longitude", best.longitude)
                put("accuracy", best.accuracy)
                put("provider", best.provider)
                put("time", best.time)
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

    /**
     * 获取当前网络状态。
     * @return JSON: {"connected": true, "type": "wifi"}
     *
     * JS: var net = JSON.parse(VDS.getNetworkStatus())
     */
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
    // 8. 轻量级 Key-Value 存储（SharedPreferences）
    // ══════════════════════════════════════════════════════════════════════════

    private val prefs by lazy {
        context.getSharedPreferences("visiodroid_js_prefs", Context.MODE_PRIVATE)
    }

    /**
     * 读取持久化键值。
     * JS: var val = VDS.getPreference("theme", "dark")
     */
    @JavascriptInterface
    fun getPreference(key: String, defaultValue: String = ""): String {
        if (!isCallerTrusted()) return ""
        return prefs.getString(key, defaultValue) ?: defaultValue
    }

    /**
     * 写入持久化键值。
     * JS: VDS.setPreference("theme", "light")
     */
    @JavascriptInterface
    fun setPreference(key: String, value: String): Boolean {
        if (!isCallerTrusted()) return false
        return try { prefs.edit().putString(key, value).apply(); true } catch (_: Exception) { false }
    }

    /**
     * 删除持久化键。
     * JS: VDS.removePreference("theme")
     */
    @JavascriptInterface
    fun removePreference(key: String): Boolean {
        if (!isCallerTrusted()) return false
        return try { prefs.edit().remove(key).apply(); true } catch (_: Exception) { false }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 9. 文件系统（项目目录）
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 读取文件内容（文本）。
     * JS: var html = VDS.readFile("index.html")
     */
    @JavascriptInterface
    fun readFile(path: String): String {
        if (!isCallerTrusted()) return ""
        return try {
            val f = resolveFile(path)
            if (f.exists() && f.canRead()) f.readText() else ""
        } catch (_: Exception) { "" }
    }

    /**
     * 将文本内容写入文件（自动创建父目录）。
     * JS: VDS.writeFile("data/config.json", '{"theme":"dark"}')
     */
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

    /**
     * 检查文件/目录是否存在。
     * JS: var exists = VDS.fileExists("index.html")
     */
    @JavascriptInterface
    fun fileExists(path: String): Boolean {
        if (!isCallerTrusted()) return false
        return resolveFile(path).exists()
    }

    /**
     * 删除文件。
     * JS: var ok = VDS.deleteFile("temp.txt")
     */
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

    /**
     * 列出目录内容（JSON 数组）。
     * JS: var files = JSON.parse(VDS.listFiles("src"))
     */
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
                        put("name", f.name)
                        put("path", f.absolutePath)
                        put("isDirectory", f.isDirectory)
                        put("size", f.length())
                        put("lastModified", f.lastModified())
                        put("extension", if (f.isFile) f.extension else "")
                    })
                }
            arr.toString()
        } catch (_: Exception) { "[]" }
    }

    /**
     * 创建目录（包含所有必要的父目录）。
     * JS: VDS.mkdirs("src/styles")
     */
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

    /**
     * 获取文件基本信息（JSON）。
     * JS: var info = JSON.parse(VDS.getFileInfo("src/index.html"))
     */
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
        if (permissions.isEmpty()) {
            deliverPermissionResult(callbackFn, success = false, granted = false, permissions = emptyMap(), error = "permissionsJson must be a non-empty JSON array")
            return
        }
        val requester = permissionRequester
        if (requester == null) {
            deliverPermissionResult(callbackFn, success = false, granted = false, permissions = permissions.associateWith { false }, error = "Permission requester is not available in this host")
            return
        }
        requester.invoke(permissions, callbackFn)
    }

    @JavascriptInterface
    fun requestStoragePermission(callbackFn: String = "") {
        if (!isCallerTrusted()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !hasAllFilesAccessInternal()) {
            val opened = openAllFilesAccessSettingsInternal()
            deliverPermissionResult(
                callbackFn,
                success = opened,
                granted = false,
                permissions = mapOf(android.Manifest.permission.MANAGE_EXTERNAL_STORAGE to false),
                error = "请在系统设置中授予所有文件访问权限，然后返回页面重试"
            )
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
            deliverPermissionResult(callbackFn, success = true, granted = true, permissions = emptyMap())
        } else {
            val requester = permissionRequester
            if (requester == null) {
                deliverPermissionResult(callbackFn, success = false, granted = false, permissions = permissions.associateWith { false }, error = "Permission requester is not available in this host")
            } else {
                requester.invoke(permissions, callbackFn)
            }
        }
    }

    private fun deliverPermissionResult(
        callbackFn: String,
        success: Boolean,
        granted: Boolean,
        permissions: Map<String, Boolean>,
        error: String = ""
    ) {
        if (callbackFn.isBlank()) return
        val permissionsJson = JSONObject().apply { permissions.forEach { (permission, isGranted) -> put(permission, isGranted) } }
        val resultJson = JSONObject().apply {
            put("success", success)
            put("granted", granted)
            put("permissions", permissionsJson)
            if (error.isNotBlank()) put("error", error)
        }.toString()
        evalJs(buildCallback(callbackFn, JSONObject.quote(resultJson)))
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 10. 项目配置
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 读取项目根目录下的 webapp.json 配置文件。
     * JS: var cfg = JSON.parse(VDS.getAppConfig())
     */
    @JavascriptInterface
    fun getAppConfig(): String {
        if (!isCallerTrusted()) return "{}"
        return try {
            File(projectDir, "webapp.json").readText()
        } catch (_: Exception) { "{}" }
    }

    /**
     * 获取项目根目录的绝对路径。
     * JS: var root = VDS.getProjectRoot()
     */
    @JavascriptInterface
    fun getProjectRoot(): String {
        if (!isCallerTrusted()) return ""
        return projectDir.absolutePath
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 11. WebView 控制
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 获取当前 WebView 加载的 URL。
     * JS: var url = VDS.getCurrentUrl()
     */
    @JavascriptInterface
    fun getCurrentUrl(): String {
        if (!isCallerTrusted()) return ""
        return _currentPageUrl
    }

    /**
     * 在 WebView 中执行任意 JavaScript（由 Kotlin 侧主动注入，不暴露给 JS）。
     */
    fun evalScript(script: String) = runOnMain {
        webView.evaluateJavascript(script, null)
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 12. 版本 / 能力查询
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 返回 Bridge 版本号，供 JS 端做能力检测。
     * JS: var ver = VDS.getBridgeVersion()
     */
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
            put("host", "preview")
            put("namespace", "VDS")
            put("shellAlias", true)
            put("trustedOrigin", true)
            put("apiCount", apis.length())
            put("permissionRequester", permissionRequester != null)
        }.toString()
    }

    @JavascriptInterface
    fun getRuntimeInfo(): String = if (!isCallerTrusted()) "{}" else JSONObject().apply {
        put("success", true); put("host", "preview"); put("protocolVersion", "2.5.0")
        put("namespaces", JSONArray(listOf("VDS", "Shell", "VDSMedia", "VDSSensor", "VDSNet", "VDSSys", "VDSUI", "VDSConsole")))
    }.toString()

    @JavascriptInterface fun validateJson(value: String): Boolean = isCallerTrusted() && runCatching { org.json.JSONTokener(value).nextValue() }.isSuccess
    @JavascriptInterface fun sha256Text(value: String): String = if (!isCallerTrusted()) "" else java.security.MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
    @JavascriptInterface fun guessMimeType(fileName: String): String = if (!isCallerTrusted()) "" else android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(fileName.substringAfterLast('.', "").lowercase()).orEmpty()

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

    /**
     * 返回 Bridge 支持的所有接口名列表（JSON 数组字符串）。
     * JS: var apis = JSON.parse(VDS.listApis())
     */
    @JavascriptInterface
    fun listApis(): String {
        if (!isCallerTrusted()) return "[]"
        return JSONArray(listOf(
            // UI/提示
            "showToast", "showAlert", "showConfirm", "showPrompt", "executeCommand",
            // 振动
            "vibrate",
            // 剪贴板
            "copyToClipboard", "getClipboardText",
            // 分享
            "shareText",
            // URL
            "openUrl", "openInBrowser", "loadLocalPage",
            // 设备信息
            "getDeviceInfo", "getScreenInfo", "getDeviceId", "getSystemInfo", "getLastKnownLocation", "isLocationEnabled",
            // APP 信息
            "getAppName", "getPackageName", "getBasePackageName",
            "getAppVersionName", "getAppVersionCode", "getAppMd5",
            // 网络
            "getNetworkStatus",
            // 存储
            "getPreference", "setPreference", "removePreference",
            // 文件系统
            "readFile", "writeFile", "saveFile", "writeFileInfo", "fileExists", "deleteFile", "deleteFileInfo",
            "listFiles", "mkdirs", "mkdirsInfo", "getFileInfo", "getResolvedPath", "getExternalStorageRoot",
            // 权限
            "hasPermission", "hasAllFilesAccess", "openAllFilesAccessSettings", "requestPermissions", "requestStoragePermission",
            // 悬浮窗
            "hasFloatingWindowPermission", "openFloatingWindowPermission", "startFloatingWindow", "startFloatingWindowConfig",
            "closeFloatingWindow", "minimizeFloatingWindow", "setFloatingWindowSize",
            "setFloatingWindowPosition", "setFloatingWindowFocusable", "setFloatingWindowToolbarHidden",
            "setFloatingWindowStyle", "getFloatingWindowState",
            // APP 管理
            "launchApp", "launchActivity", "isAppInstalled", "uninstallApp", "openQQGroup", "openQQContact", "setScreenOrientation",
            // WebView 控制
            "getAppConfig", "getProjectRoot",
            "getCurrentUrl", "clearHistory",
            // 下载控制
            "setDownloadEnabled", "isDownloadEnabled",
            "setDownloadPromptEnabled", "isDownloadPromptEnabled",
            "setDownloadPromptInfo", "getDownloadPromptInfo",
            "downloadFile",
            // BeanShell Java 脚本执行引擎
            "runJava", "runJavaAsync",
            "createSession", "evalSession", "closeSession",
            "getScriptEngineInfo",
            // Janino 3.1.12 动态 Java 编译执行引擎
            "runJanino", "runJaninoAsync", "getJaninoEngineInfo",
            // LuaJ Lua 脚本执行引擎
            "runLua", "runLuaAsync", "runLuaScript", "runProjectCommand", "runExternalCommand",
            "createLuaSession", "evalLuaSession", "closeLuaSession",
            "getLuaEngineInfo",
            // Rhino JavaScript 脚本执行引擎
            "runRhino", "runRhinoAsync",
            "createRhinoSession", "evalRhinoSession", "closeRhinoSession",
            "getRhinoEngineInfo",
            // AndroidJSEngine（Google V8 沙盒）脚本执行引擎
            "isV8Available",
            "runV8", "runV8Async",
            "createV8Session", "evalV8Session", "closeV8Session",
            "getV8EngineInfo",
            // mXparser 数学表达式解析引擎
            "evalMath", "evalMathAsync", "evalMathWithArgs", "getMxParserInfo",
            // Apache Commons JEXL3 脚本执行引擎
            "runJexl", "runJexlAsync",
            "createJexlSession", "evalJexlSession", "closeJexlSession",
            "getJexlEngineInfo",
            // JUEL（Java Unified EL）表达式引擎
            "runJuel", "runJuelAsync",
            "createJuelSession", "evalJuelSession", "closeJuelSession",
            "getJuelEngineInfo",
            // Thymeleaf 模板引擎
            "runThymeleaf", "runThymeleafAsync",
            "createThymeleafSession", "renderThymeleafSession", "closeThymeleafSession",
            "getThymeleafEngineInfo",
            // Liqp Liquid 模板引擎
            "runLiquid", "runLiquidAsync",
            "createLiquidSession", "renderLiquidSession", "closeLiquidSession",
            "getLiquidEngineInfo",
            // Apache FreeMarker 模板引擎
            "runFreemarker", "runFreemarkerAsync",
            "createFreemarkerSession", "renderFreemarkerSession", "closeFreemarkerSession",
            "getFreemarkerEngineInfo",
            // 版本
            "getBridgeVersion", "getBridgeHealth", "getRuntimeInfo", "validateJson", "sha256Text", "guessMimeType", "listApis"
        )).toString()
    }

    // ══════════════════════════════���═══════════════════════════════════════════
    // 13. APP 信息
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 获取当前 APP 的名称（应用标签）。
     * JS: var name = VDS.getAppName()
     */
    @JavascriptInterface
    fun getAppName(): String {
        if (!isCallerTrusted()) return ""
        return try {
            val pm = context.packageManager
            val ai = pm.getApplicationInfo(context.packageName, 0)
            pm.getApplicationLabel(ai).toString()
        } catch (_: Exception) { "" }
    }

    /**
     * 获取当前 APP 的完整包名（applicationId）。
     * JS: var pkg = VDS.getPackageName()
     */
    @JavascriptInterface
    fun getPackageName(): String {
        if (!isCallerTrusted()) return ""
        return context.packageName
    }

    /**
     * 获取当前 APP 的根包名（去除构建类型后缀）。
     * JS: var base = VDS.getBasePackageName()
     */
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

    /**
     * 获取当前 APP 的版本名称（versionName）。
     * JS: var ver = VDS.getAppVersionName()
     */
    @JavascriptInterface
    fun getAppVersionName(): String {
        if (!isCallerTrusted()) return ""
        return try {
            context.packageManager
                .getPackageInfo(context.packageName, 0)
                .versionName ?: ""
        } catch (_: Exception) { "" }
    }

    /**
     * 获取当前 APP 的版本号（versionCode）。
     * JS: var code = VDS.getAppVersionCode()
     */
    @JavascriptInterface
    fun getAppVersionCode(): Long {
        if (!isCallerTrusted()) return -1L
        return try {
            val pi = context.packageManager.getPackageInfo(context.packageName, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pi.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pi.versionCode.toLong()
            }
        } catch (_: Exception) { -1L }
    }

    /**
     * 获取当前 APP 签名证书的 MD5 哈希值。
     * JS: var md5 = VDS.getAppMd5()
     */
    @JavascriptInterface
    @Suppress("DEPRECATION")
    fun getAppMd5(): String {
        if (!isCallerTrusted()) return ""
        return try {
            val pm = context.packageManager
            val sig = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                ).signingInfo?.apkContentsSigners?.firstOrNull()
            } else {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                ).signatures?.firstOrNull()
            } ?: return ""

            val digest = MessageDigest.getInstance("MD5").digest(sig.toByteArray())
            digest.joinToString(":") { "%02x".format(it) }
        } catch (_: Exception) { "" }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 14. APP 管理
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 通过包名启动另一个 APP。
     * JS: var ok = VDS.launchApp("com.android.settings")
     */
    @JavascriptInterface
    fun launchApp(packageName: String): Boolean {
        if (!isCallerTrusted()) return false
        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
                ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) { false }
    }

    /**
     * 通过包名和 Activity 类名启动某个 Activity。
     * JS: VDS.launchActivity("com.android.settings", "com.android.settings.wifi.WifiSettings")
     */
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

    /**
     * 判断指定包名的 APP 是否已安装。
     * JS: var installed = VDS.isAppInstalled("com.tencent.mm")
     */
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
        val uris = listOf(
            "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=$uin&card_type=group&source=external&jump_from=webapi",
            "mqqapi://group/join_troop?src_type=internal&version=1&troop_uin=$uin&subsource_id=1030&is_need_jump_aio=1",
            "mqqwpa://im/chat?chat_type=group&uin=$uin&version=1&src_type=web",
            "mqq://im/chat?chat_type=group&uin=$uin&version=1&src_type=web"
        )
        return openFirstUri(uris)
    }

    @JavascriptInterface
    fun openQQContact(qqNumber: String): Boolean {
        if (!isCallerTrusted()) return false
        val uin = qqNumber.filter { it.isDigit() }.take(12)
        if (uin.isBlank()) return false
        val uris = listOf(
            "mqqwpa://im/chat?chat_type=wpa&uin=$uin&version=1&src_type=web",
            "mqq://im/chat?chat_type=wpa&uin=$uin&version=1&src_type=web",
            "mqqapi://card/show_pslcard?src_type=internal&source=sharecard&version=1&uin=$uin"
        )
        return openFirstUri(uris)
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

    private fun openFirstUri(uris: List<String>): Boolean {
        return uris.any { uri ->
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
        }
    }

    /**
     * 通过包名请求卸载指定 APP（需用户在系统界面确认）。
     * JS: VDS.uninstallApp("com.example.myapp")
     */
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
    // 15. WebView 页面导航
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 使用 file:// 协议加载本地文件页面。
     * JS: VDS.loadLocalPage("pages/about.html")
     */
    @JavascriptInterface
    fun loadLocalPage(filePath: String) {
        if (!isCallerTrusted()) return
        runOnMain {
            val file = if (filePath.startsWith("/")) File(filePath) else File(projectDir, filePath)
            webView.loadUrl("file://${file.absolutePath}")
        }
    }

    /**
     * 调用系统外部浏览器打开指定 URL。
     * JS: VDS.openInBrowser("https://example.com")
     */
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
     * 清空 WebView 的浏览历史记录。
     * JS: VDS.clearHistory()
     */
    @JavascriptInterface
    fun clearHistory() {
        if (!isCallerTrusted()) return
        runOnMain { webView.clearHistory() }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 16. 下载控制
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 设置是否开启下载功能。
     * JS: VDS.setDownloadEnabled(false)
     */
    @JavascriptInterface
    fun setDownloadEnabled(enabled: Boolean) {
        if (!isCallerTrusted()) return
        downloadEnabled = enabled
    }

    /**
     * 获取当前下载功能是否开启。
     * JS: var ok = VDS.isDownloadEnabled()
     */
    @JavascriptInterface
    fun isDownloadEnabled(): Boolean {
        if (!isCallerTrusted()) return false
        return downloadEnabled
    }

    /**
     * 设置是否显示下载确认提示框。
     * JS: VDS.setDownloadPromptEnabled(false)
     */
    @JavascriptInterface
    fun setDownloadPromptEnabled(enabled: Boolean) {
        if (!isCallerTrusted()) return
        downloadPromptEnabled = enabled
    }

    /**
     * 获取当前是否开启下载确认提示框。
     * JS: var prompt = VDS.isDownloadPromptEnabled()
     */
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
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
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
    // 17. ★ BeanShell Java 脚本执行引擎
    // ══════════════════════════════════════════════════════════════════════════
    //
    //  ⚠ 语法说明（重要）：
    //    - BeanShell 支持完整 Java 语法：循环、条件、对象创建、调用 Android API 等
    //    - 不支持 Kotlin 专有语法（val/var/fun/data class/扩展函数/协程等）
    //    - 脚本内可直接使用预注入变量：context（Android Context）、bridge（本类实例）
    //
    //  预注入变量表：
    //    context  → android.content.Context（当前 App 的 Context）
    //    bridge   → AndroidBridge（本类实例，可调用桥接方法）
    //    TAG      → "BshScript"（日志标签）
    //
    //  ── 优化点 ──────────────────────────────────────────────────────────────
    //    1. runJavaAsync 使用有界线程池（core=2, max=6, queue=16），不再每次
    //       创建裸 Thread，避免线程数无限增长。
    //    2. runJava / runJavaAsync 均受 SCRIPT_TIMEOUT_SECONDS（30s）超时保护，
    //       防止无限循环阻塞系统。
    //    3. createSession 增加 MAX_SESSIONS（16）上限，超出时返回错误。
    //    4. 新增 destroyScriptEngine() 方法，供宿主在生命周期结束时调用。
    // ══════════════════════════════════════════════════════════════════════════

    /** 脚本执行超时时间（秒），超时后强制中断并返回错误 */
    private val SCRIPT_TIMEOUT_SECONDS = 30L

    /** 单个 Bridge 实例允许同时存在的最大会话数量 */
    private val MAX_SESSIONS = 16

    /** 持久化会话存储，sessionId → BshSession */
    private val bshSessions = ConcurrentHashMap<String, BshSession>()

    /**
     * 后台脚本线程池：core=2、max=6、队列容量=16。
     * 拒绝策略为 CallerRunsPolicy：队列满时在调用方线程直接执行，不丢弃任务。
     */
    private val scriptExecutor = ThreadPoolExecutor(
        2, 6,
        60L, TimeUnit.SECONDS,
        LinkedBlockingQueue(16),
        { r -> Thread(r, "BshExec").also { it.isDaemon = true } },
        ThreadPoolExecutor.CallerRunsPolicy()
    ).also { it.allowCoreThreadTimeOut(true) }

    /**
     * 构造预注入变量 Map，每次执行脚本时自动提供 context / bridge / TAG。
     */
    private fun buildScriptVariables(): Map<String, Any?> = mapOf(
        "context" to context,
        "bridge"  to this,
        "TAG"     to "BshScript"
    )

    /**
     * 同步执行 Java 脚本（在后台线程运行并等待，受 30s 超时保护）。
     * 注意：此方法会阻塞 WebView JS 线程，建议仅用于轻量、快速的脚本。
     *
     * @param code       Java 风格的脚本代码
     * @param callbackFn JS 回调函数名（可选），参数为 JSON 字符串：
     *                   { "success": bool, "output": string, "returnValue": string, "error": string|null }
     * @return JSON 字符串（同上），同时也通过 callbackFn 异步回调
     *
     * JS: var result = JSON.parse(VDS.runJava('print("hi"); 1+1;', "onResult"));
     */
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
            ScriptResult(success = false, output = "", error = "执行调度异常: ${rootCauseMessage(e)}")
        }

        val json = result.toJson()
        if (callbackFn.isNotBlank()) {
            evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
        return json
    }

    /**
     * 异步执行 Java 脚本（在后台线程运行，不阻塞 JS，适合耗时操作）。
     * 使用有界线程池，受 30s 超时保护，完成/超时后通过 callbackFn 回调。
     *
     * @param code       Java 风格的脚本代码
     * @param callbackFn JS 回调函数名（必填），执行完成后回调
     *
     * JS: VDS.runJavaAsync(`Thread.sleep(500); print("异步完成");`, "onAsyncResult");
     */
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
                ScriptResult(success = false, output = "", error = "执行调度异常: ${rootCauseMessage(e)}")
            }
            val json = result.toJson()
            if (callbackFn.isNotBlank()) {
                evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
            }
        }
    }

    /**
     * 创建一个持久化 BeanShell 会话（变量在多次调用间共享）。
     *
     * @param sessionId 自定义会话 ID（字符串），用于后续 evalSession / closeSession
     * @return true 表示创建成功；false 表示该 ID 已存在或已达到最大会话数
     *
     * JS: VDS.createSession("mySession");
     */
    @JavascriptInterface
    fun createSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        if (bshSessions.containsKey(sessionId)) return false
        if (bshSessions.size >= MAX_SESSIONS) return false
        val session = BshSession(buildScriptVariables())
        bshSessions[sessionId] = session
        return true
    }

    /**
     * 在已有会话中执行脚本（变量跨调用保留）。
     *
     * @param sessionId  已创建的会话 ID
     * @param code       Java 风格脚本代码
     * @param callbackFn JS 回调函数名（可选）
     * @return JSON 结果字符串
     *
     * JS: VDS.evalSession("mySession", "x = x + 5; print(x);", "onResult");
     */
    @JavascriptInterface
    fun evalSession(sessionId: String, code: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val session = bshSessions[sessionId]
            ?: return buildErrorJson("会话 '$sessionId' 不存在，请先调用 createSession()")
        val result = session.eval(code)
        val json   = result.toJson()
        if (callbackFn.isNotBlank()) {
            evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
        return json
    }

    /**
     * 关闭并销毁指定会话，释放资源。
     *
     * @param sessionId 要关闭的会话 ID
     * @return true 表示成功关闭，false 表示该会话不存在
     *
     * JS: VDS.closeSession("mySession");
     */
    @JavascriptInterface
    fun closeSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        val session = bshSessions.remove(sessionId) ?: return false
        session.close()
        return true
    }

    /**
     * 获取 BeanShell 脚本引擎基本信息（版本、语法类型、预注入变量等）。
     *
     * JS: var info = JSON.parse(VDS.getScriptEngineInfo());
     */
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

    /**
     * 销毁 BeanShell 脚本引擎：关闭所有 BeanShell 会话 + 关闭线程池。
     * 应在宿主 Activity/Fragment 的 onDestroy() 中调用，防止资源泄漏。
     * ⚠ Lua 引擎请另行调用 destroyLuaEngine()；Rhino 引擎请另行调用 destroyRhinoEngine()。
     *
     * Kotlin 端示例：
     *   override fun onDestroy() {
     *       super.onDestroy()
     *       bridge.destroyScriptEngine()
     *       bridge.destroyLuaEngine()
     *       bridge.destroyRhinoEngine()
     *   }
     */
    fun destroyScriptEngine() {
        bshSessions.values.forEach { it.close() }
        bshSessions.clear()
        scriptExecutor.shutdownNow()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 17b. ★ Janino 3.1.12 动态 Java 编译执行引擎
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

    // ═══════════════════════════════════════════════════════════════════════════
    // 18. ★ LuaJ Lua 脚本执行引擎
    // ══════════════════════════════════════════════════════════════════════════
    //
    //  ⚠ 语法说明（重要）：
    //    - 使用标准 Lua 5.2 语法（LuaJ 实现）
    //    - 支持 Lua 标准库：string / table / math / io / os 等
    //    - 不支持 LuaJC（运行时字节码编译），Android 不允许运行时生成 DEX
    //    - 脚本内可直接使用预注入变量：context（Android Context）、bridge（本类实例）
    //    - 访问 Java 对象方法时使用冒号语法：context:getPackageName()
    //    - 使用 luajava.newInstance / luajava.bindClass 访问任意 Java 类
    //
    //  预注入变量表：
    //    context  → android.content.Context（当前 App 的 Context）
    //    bridge   → AndroidBridge（本类实例，可调用桥接方法）
    //    TAG      → "LuaScript"（日志标签）
    //
    //  示例脚本：
    //    -- 打印设备包名
    //    local pkg = context:getPackageName()
    //    print("包名: " .. pkg)
    //    return pkg
    //
    //  ── 优化点 ──────────────────────────────────────────────────────────────
    //    1. runLuaAsync 复用共享 luaExecutor 线程池（core=2, max=6, queue=16）。
    //    2. runLua / runLuaAsync 均受 SCRIPT_TIMEOUT_SECONDS（30s）超时保护。
    //    3. createLuaSession 共用 MAX_SESSIONS（16）上限防止滥用。
    //    4. 新增 destroyLuaEngine() 方法，供宿主生命周期结束时调用。
    // ══════════════════════════════════════════════════════════════════════════

    /** Lua 持久化会话存储，sessionId → LuaSession */
    private val luaSessions = ConcurrentHashMap<String, LuaSession>()

    /**
     * Lua 后台线程池：core=2、max=6、队列容量=16。
     * 与 BeanShell 引擎独立，互不干扰。
     */
    private val luaExecutor = ThreadPoolExecutor(
        2, 6,
        60L, TimeUnit.SECONDS,
        LinkedBlockingQueue(16),
        { r -> Thread(r, "LuaExec").also { it.isDaemon = true } },
        ThreadPoolExecutor.CallerRunsPolicy()
    ).also { it.allowCoreThreadTimeOut(true) }

    /**
     * 构造 Lua 预注入变量 Map（context / bridge / TAG）。
     */
    private fun buildLuaVariables(): Map<String, Any?> = mapOf(
        "context" to context,
        "bridge"  to this,
        "TAG"     to "LuaScript"
    )

    /**
     * 同步执行 Lua 脚本（在后台线程运行并等待，受 30s 超时保护）。
     * 注意：此方法会阻塞 WebView JS 线程，建议仅用于轻量、快速的脚本。
     *
     * @param code       Lua 脚本代码
     * @param callbackFn JS 回调函数名（可选），参数为 JSON 字符串：
     *                   { "success": bool, "output": string, "returnValue": string, "error": string|null }
     * @return JSON 字符串（同上），同时也通过 callbackFn 异步回调
     *
     * JS 示例：
     *   var r = JSON.parse(VDS.runLua('print("hello") return 42', "onResult"));
     *   // r.success → true, r.output → "hello\n", r.returnValue → "42"
     */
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
            ScriptResult(success = false, output = "", error = "执行调度异常: ${rootCauseMessage(e)}")
        }

        val json = result.toJson()
        if (callbackFn.isNotBlank()) {
            evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
        return json
    }

    /**
     * 异步执行 Lua 脚本（在后台线程运行，不阻塞 JS，适合耗时操作）。
     * 使用有界线程池，受 30s 超时保护，完成/超时后通过 callbackFn 回调。
     *
     * @param code       Lua 脚本代码
     * @param callbackFn JS 回调函数名（必填），执行完成后回调
     *
     * JS 示例：
     *   VDS.runLuaAsync(`
     *     local sum = 0
     *     for i = 1, 1000000 do sum = sum + i end
     *     return tostring(sum)
     *   `, "onLuaResult");
     *
     *   function onLuaResult(jsonStr) {
     *     var r = JSON.parse(jsonStr);
     *     console.log("Lua 结果:", r.returnValue);
     *   }
     */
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
            if (callbackFn.isNotBlank()) {
                evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
            }
        }
    }

    /**
     * 创建一个持久化 Lua 会话（变量在多次调用间共享）。
     * 同一会话内的 Lua globals 保持不变，适合需要跨多次调用保留状态的场景。
     *
     * @param sessionId 自定义会话 ID（字符串），用于后续 evalLuaSession / closeLuaSession
     * @return true 表示创建成功；false 表示该 ID 已存在或已达到最大会话数（16）
     *
     * JS 示例：
     *   VDS.createLuaSession("luaGame");
     *   VDS.evalLuaSession("luaGame", "score = 0", "");
     *   VDS.evalLuaSession("luaGame", "score = score + 10  return tostring(score)", "onScore");
     */
    @JavascriptInterface
    fun createLuaSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        if (luaSessions.containsKey(sessionId)) return false
        if (luaSessions.size >= MAX_SESSIONS) return false
        val session = LuaSession(buildLuaVariables())
        luaSessions[sessionId] = session
        return true
    }

    /**
     * 在已有 Lua 会话中执行脚本（Lua globals 跨调用保留）。
     *
     * @param sessionId  已创建的 Lua 会话 ID
     * @param code       Lua 脚本代码
     * @param callbackFn JS 回调函数名（可选）
     * @return JSON 结果字符串
     *
     * JS 示例：
     *   VDS.evalLuaSession("luaGame", "score = score + 1  return tostring(score)", "onScore");
     *   function onScore(jsonStr) {
     *     var r = JSON.parse(jsonStr);
     *     document.getElementById("score").textContent = r.returnValue;
     *   }
     */
    @JavascriptInterface
    fun evalLuaSession(sessionId: String, code: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val session = luaSessions[sessionId]
            ?: return buildErrorJson("Lua 会话 '$sessionId' 不存在，请先调用 createLuaSession()")
        val result = session.eval(code)
        val json   = result.toJson()
        if (callbackFn.isNotBlank()) {
            evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
        return json
    }

    /**
     * 关闭并销毁指定 Lua 会话，释放 Globals 资源。
     *
     * @param sessionId 要关闭的 Lua 会话 ID
     * @return true 表示成功关闭，false 表示该会话不存在
     *
     * JS: VDS.closeLuaSession("luaGame");
     */
    @JavascriptInterface
    fun closeLuaSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        val session = luaSessions.remove(sessionId) ?: return false
        session.close()
        return true
    }

    /**
     * 获取 LuaJ 脚本引擎基本信息（版本、语法类型、预注入变量、当前会话列表等）。
     *
     * JS 示例：
     *   var info = JSON.parse(VDS.getLuaEngineInfo());
     *   console.log("Lua 引擎:", info.engine, info.version);
     */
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
            put("poolCoreSize", 2)
            put("poolMaxSize",  6)
            put("note",         "不支持 LuaJC，Android 禁止运行时 JVM 字节码生成")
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

    /**
     * 销毁 Lua 脚本引擎：关闭所有 Lua 会话 + 关闭 Lua 线程池。
     * 应在宿主 Activity/Fragment 的 onDestroy() 中与 destroyScriptEngine()、
     * destroyRhinoEngine() 一起调用。
     *
     * Kotlin 端示例：
     *   override fun onDestroy() {
     *       super.onDestroy()
     *       bridge.destroyScriptEngine()  // BeanShell
     *       bridge.destroyLuaEngine()     // LuaJ
     *       bridge.destroyRhinoEngine()   // Rhino
     *   }
     */
    fun destroyLuaEngine() {
        luaSessions.values.forEach { it.close() }
        luaSessions.clear()
        luaExecutor.shutdownNow()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 19. ★ Rhino JavaScript 脚本执行引擎
    // ══════════════════════════════════════════════════════════════════════════
    //
    //  ⚠ 语法说明（重要）：
    //    - 使用 Mozilla Rhino，支持 ECMAScript 5.1（ES5）语法
    //    - 支持：函数、闭包、原型链、JSON、RegExp、try/catch 等
    //    - 运行在解释模式（optimizationLevel=-1），Android 不允许运行时生成 DEX
    //    - 脚本内可直接使用预注入变量：context（Android Context）、bridge（本类实例）
    //    - 访问 Java 对象使用点语法：context.getPackageName()
    //    - print() / println() 内置可用，输出捕获到 output 字段
    //
    //  预注入变量表：
    //    context  → android.content.Context（当前 App 的 Context）
    //    bridge   → AndroidBridge（本类实��，可调用桥接方法）
    //    TAG      → "RhinoScript"（日志标签）
    //
    //  示例脚本（JS 端调用）：
    //    VDS.runRhino(`
    //      var pkg = context.getPackageName();
    //      print("包名: " + pkg);
    //      pkg;
    //    `, "onResult");
    //
    //    function onResult(jsonStr) {
    //      var r = JSON.parse(jsonStr);
    //      console.log("成功:", r.success, "返回值:", r.returnValue);
    //    }
    //
    //  ── 优化点 ──────────────────────────────────────────────────────────────
    //    1. runRhinoAsync 使用有界线程池（core=2, max=6, queue=16），避免线程数无限增长。
    //    2. runRhino / runRhinoAsync 均受 SCRIPT_TIMEOUT_SECONDS（30s）超时保护。
    //    3. createRhinoSession 共用 MAX_SESSIONS（16）上限防止滥用。
    //    4. destroyRhinoEngine() 供宿主在生命周期结束时主动释放资源。
    //    5. Rhino Context 每次调用均 enter/exit，Scope 持久化保留变量状态。
    // ══════════════════════════════════════════════════════════════════════════

    /** Rhino 持久化会话存储，sessionId → RhinoSession */
    private val rhinoSessions = ConcurrentHashMap<String, RhinoSession>()

    /**
     * Rhino 后台线程池：core=2、max=6、队列容量=16。
     * 与 BeanShell / LuaJ 引擎完全独立，互不干扰。
     */
    private val rhinoExecutor = ThreadPoolExecutor(
        2, 6,
        60L, TimeUnit.SECONDS,
        LinkedBlockingQueue(16),
        { r -> Thread(r, "RhinoExec").also { it.isDaemon = true } },
        ThreadPoolExecutor.CallerRunsPolicy()
    ).also { it.allowCoreThreadTimeOut(true) }

    /**
     * 构造 Rhino 预注入变量 Map（context / bridge / TAG）。
     */
    private fun buildRhinoVariables(): Map<String, Any?> = mapOf(
        "context" to context,
        "bridge"  to this,
        "TAG"     to "RhinoScript"
    )

    /**
     * 同步执行 JavaScript（ES5）脚本（在后台线程运行并等待，受 30s 超时保护）。
     * 注意：此方法会阻塞 WebView JS 线程，建议仅用于轻量、快速的脚本。
     *
     * @param code       JavaScript 脚本代码（ES5）
     * @param callbackFn JS 回调函数名（可选），参数为 JSON 字符串：
     *                   { "success": bool, "output": string, "returnValue": string, "error": string|null }
     * @return JSON 字符串（同上），同时也通过 callbackFn 异步回调
     *
     * JS 示例：
     *   var r = JSON.parse(VDS.runRhino(`
     *     var arr = [1, 2, 3];
     *     var sum = arr.reduce(function(a, b) { return a + b; }, 0);
     *     print("总和: " + sum);
     *     sum;
     *   `, "onRhinoResult"));
     *   // r.success → true, r.output → "总和: 6\n", r.returnValue → "6"
     */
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
        if (callbackFn.isNotBlank()) {
            evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
        return json
    }

    /**
     * 异步执行 JavaScript（ES5）脚本（在后台线程运行，不阻塞 JS，适合耗时操作）。
     * 使用有界线程池，受 30s 超时保护，完成/超时后通过 callbackFn 回调。
     *
     * @param code       JavaScript 脚本代码（ES5）
     * @param callbackFn JS 回调函数名（必填），执行完成后回调
     *
     * JS 示例：
     *   VDS.runRhinoAsync(`
     *     var result = "";
     *     for (var i = 0; i < 1000000; i++) { result = i; }
     *     print("完成，最终值: " + result);
     *     result;
     *   `, "onRhinoAsyncResult");
     *
     *   function onRhinoAsyncResult(jsonStr) {
     *     var r = JSON.parse(jsonStr);
     *     console.log("Rhino 异步结果:", r.returnValue);
     *   }
     */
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
            if (callbackFn.isNotBlank()) {
                evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
            }
        }
    }

    /**
     * 创建一个持久化 Rhino 会话（变量在多次调用间共享）。
     * 同一会话内的 Rhino Scope 保持不变，适合需要跨多次调用保留状态的场景。
     *
     * @param sessionId 自定义会话 ID（字符串），用于后续 evalRhinoSession / closeRhinoSession
     * @return true 表示创建成功；false 表示该 ID 已存在或已达到最大会话数（16）
     *
     * JS 示例：
     *   VDS.createRhinoSession("jsState");
     *   VDS.evalRhinoSession("jsState", "var count = 0;", "");
     *   VDS.evalRhinoSession("jsState", "count++; count;", "onCount");
     *   VDS.evalRhinoSession("jsState", "count++; count;", "onCount");
     *   // 两次回调分别返回 1 和 2
     */
    @JavascriptInterface
    fun createRhinoSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        if (rhinoSessions.containsKey(sessionId)) return false
        if (rhinoSessions.size >= MAX_SESSIONS) return false
        val session = RhinoSession(buildRhinoVariables())
        rhinoSessions[sessionId] = session
        return true
    }

    /**
     * 在已有 Rhino 会话中执行脚本（Scope 变量跨调用保留）。
     *
     * @param sessionId  已创建的 Rhino 会话 ID
     * @param code       JavaScript 脚本代码（ES5）
     * @param callbackFn JS 回调函数名（可选）
     * @return JSON 结果字符串
     *
     * JS 示例：
     *   VDS.evalRhinoSession("jsState", "count += 10; count;", "onCount");
     *   function onCount(jsonStr) {
     *     var r = JSON.parse(jsonStr);
     *     document.getElementById("count").textContent = r.returnValue;
     *   }
     */
    @JavascriptInterface
    fun evalRhinoSession(sessionId: String, code: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val session = rhinoSessions[sessionId]
            ?: return buildErrorJson("Rhino 会话 '$sessionId' 不存在，请先调用 createRhinoSession()")
        val result = session.eval(code)
        val json   = result.toJson()
        if (callbackFn.isNotBlank()) {
            evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
        return json
    }

    /**
     * 关闭并销毁指定 Rhino 会话，释放 Scope 资源。
     *
     * @param sessionId 要关闭的 Rhino 会话 ID
     * @return true 表示成功关闭，false 表示该会话不存在
     *
     * JS: VDS.closeRhinoSession("jsState");
     */
    @JavascriptInterface
    fun closeRhinoSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        val session = rhinoSessions.remove(sessionId) ?: return false
        session.close()
        return true
    }

    /**
     * 获取 Rhino 脚本引擎基本信息（版本、语法类型、预注入变量、当前会话列表等）。
     *
     * JS 示例：
     *   var info = JSON.parse(VDS.getRhinoEngineInfo());
     *   console.log("Rhino 引擎:", info.engine, info.version);
     */
    @JavascriptInterface
    fun getRhinoEngineInfo(): String {
        if (!isCallerTrusted()) return "{}"
        return JSONObject().apply {
            put("engine",         "Mozilla Rhino")
            put("version",        "1.7.15")
            put("ecmaVersion",    "ES5（ECMAScript 5.1）")
            put("syntax",         "标准 JS ES5 语法，访问 Java 方法：obj.method()")
            put("variables",      JSONArray(listOf("context", "bridge", "TAG")))
            put("builtins",       JSONArray(listOf("print", "println")))
            put("sessions",       JSONArray(rhinoSessions.keys.toList()))
            put("maxSessions",    MAX_SESSIONS)
            put("timeoutSecs",    SCRIPT_TIMEOUT_SECONDS)
            put("poolCoreSize",   2)
            put("poolMaxSize",    6)
            put("optimizeLevel",  -1)
            put("note",           "解释模式运行（optimizationLevel=-1），Android 禁止运行时 JVM 字节码生成")
        }.toString()
    }

    /**
     * 销毁 Rhino 脚本引擎：关闭所有 Rhino 会话 + 关闭 Rhino 线程池。
     * 应在宿主 Activity/Fragment 的 onDestroy() 中与 destroyScriptEngine()、
     * destroyLuaEngine() 一起调用。
     *
     * Kotlin 端示例：
     *   override fun onDestroy() {
     *       super.onDestroy()
     *       bridge.destroyScriptEngine()  // BeanShell
     *       bridge.destroyLuaEngine()     // LuaJ
     *       bridge.destroyRhinoEngine()   // Rhino
     *   }
     */
    fun destroyRhinoEngine() {
        rhinoSessions.values.forEach { it.close() }
        rhinoSessions.clear()
        rhinoExecutor.shutdownNow()
    }


    // ══════════════════════════════════════════════════════════════════════════
    //
    //  ★ Android JavaScriptEngine（Google 官方 V8 沙盒）
    //
    //  原理：谷歌官方基于 Chrome V8 抽离的原生沙盒引擎，C++ 层独立进程运行，
    //        无视 ART 限制，与 App 内存完全隔离。
    //
    //  语法支持（完整现代 JavaScript）：
    //    - ES2020+：async/await、箭头函数、解构赋值、可选链（?.）、空值合并（??）
    //    - 模板字符串、Symbol、Promise、Map/Set、WeakRef 等
    //    - ⚠ 不支持 DOM / BOM（纯 JS 计算引擎，无浏览器环境）
    //    - ⚠ 不可直接访问 Android Java 对象（沙盒隔离）
    //
    //  内置函数：
    //    - print(...args)      → 输出捕获到 output 字段
    //    - console.log/warn/error/info → 同上
    //
    //  设备要求：
    //    - 需要系统 WebView >= 110（Android 10+ 设备通常已内置或可更新）
    //    - 低版本设备 isV8Available() 返回 false，所有调用返回错误说明
    //
    //  预注入变量：无（沙盒隔离，无 Java 对象访问）
    //
    //  示例（JS 端调用）：
    //    if (VDS.isV8Available()) {
    //      var r = JSON.parse(VDS.runV8(`
    //        const arr = [1, 2, 3, 4, 5];
    //        const sum = arr.reduce((a, b) => a + b, 0);
    //        print(\`总和: \${sum}\`);
    //        sum;
    //      `, "onV8Result"));
    //    }
    //
    //  ── 优化点 ──────────────────────────────────────────────────────────────
    //    1. JavaScriptSandbox 全局单例，避免重复创建 C++ 进程开销。
    //    2. runV8Async 使用有界线程池（core=2, max=4, queue=8）。
    //    3. runV8 / runV8Async 受 SCRIPT_TIMEOUT_SECONDS（30s）超时保护。
    //    4. createV8Session 共用 MAX_SESSIONS（16）上限。
    //    5. destroyV8Engine() 供宿主生命周期结束时释放沙盒和所有会话。
    // ══════════════════════════════════════════════════════════════════════════

    /** V8 持久化会话存储，sessionId → V8Session */
    private val v8Sessions = ConcurrentHashMap<String, V8Session>()

    /**
     * V8 后台线程池：core=2、max=4、队列容量=8。
     * 独立于其他引擎线程池，互不干扰。
     */
    private val v8Executor = ThreadPoolExecutor(
        2, 4,
        60L, TimeUnit.SECONDS,
        LinkedBlockingQueue(8),
        { r -> Thread(r, "V8Exec").also { it.isDaemon = true } },
        ThreadPoolExecutor.CallerRunsPolicy()
    ).also { it.allowCoreThreadTimeOut(true) }

    /**
     * 检查当前设备是否支持 Android JavaScriptEngine（V8 沙盒）。
     * 在调用 runV8 / createV8Session 之前建议先检查此方法。
     *
     * @return true 表示支持；false 表示设备不支持（系统 WebView 过旧）
     *
     * JS: if (VDS.isV8Available()) { ... }
     */
    @JavascriptInterface
    fun isV8Available(): Boolean {
        if (!isCallerTrusted()) return false
        return V8ScriptEngine.isAvailable()
    }

    /**
     * 同步执行 JavaScript（ES2020+）脚本（在后台线程运行并等待，受 30s 超时保护）。
     *
     * 基于谷歌官方 V8 沙盒引擎，C++ 层独立进程运行，支持完整现代 JS 语法。
     * print() / console.log() 输出均被捕获到 output 字段。
     *
     * @param code       JavaScript 脚本代码（ES2020+）
     * @param callbackFn JS 回调函数名（可选），参数为 JSON 字符串：
     *                   { "success": bool, "output": string, "returnValue": string, "error": string|null }
     * @return JSON 字符串（同上）
     *
     * JS 示例：
     *   var r = JSON.parse(VDS.runV8(`
     *     const nums = [1, 2, 3, 4, 5];
     *     const doubled = nums.map(n => n * 2);
     *     print('doubled:', doubled.join(', '));
     *     doubled.reduce((a, b) => a + b, 0);
     *   `, "onV8Result"));
     *   // r.success → true, r.output → "doubled: 2, 4, 6, 8, 10\n", r.returnValue → "30"
     */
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
        if (callbackFn.isNotBlank()) {
            evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
        return json
    }

    /**
     * 异步执行 JavaScript（ES2020+）脚本（不阻塞 JS 线程，适合耗时操作）。
     *
     * @param code       JavaScript 脚本代码（ES2020+）
     * @param callbackFn JS 回调函数名（必填），执行完成后回调
     *
     * JS 示例：
     *   VDS.runV8Async(`
     *     // 模拟耗时计算
     *     let result = 0;
     *     for (let i = 0; i < 10000000; i++) result += i;
     *     print('计算完成:', result);
     *     result;
     *   `, "onV8AsyncResult");
     *
     *   function onV8AsyncResult(jsonStr) {
     *     const r = JSON.parse(jsonStr);
     *     console.log('V8 异步结果:', r.returnValue);
     *   }
     */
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
            if (callbackFn.isNotBlank()) {
                evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
            }
        }
    }

    /**
     * 创建一个持久化 V8 会话（Isolate 内全局变量跨调用共享）。
     *
     * @param sessionId 自定义会话 ID，用于后续 evalV8Session / closeV8Session
     * @return true 表示创建成功；false 表示该 ID 已存在或已达到最大会话数（16）
     *
     * JS 示例：
     *   VDS.createV8Session("v8State");
     *   VDS.evalV8Session("v8State", "var count = 0;", "");
     *   VDS.evalV8Session("v8State", "count++; count;", "onCount");
     *   VDS.evalV8Session("v8State", "count++; count;", "onCount");
     *   // 两次回调分别返回 1 和 2
     */
    @JavascriptInterface
    fun createV8Session(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        if (v8Sessions.containsKey(sessionId)) return false
        if (v8Sessions.size >= MAX_SESSIONS) return false
        if (!V8ScriptEngine.isAvailable()) return false
        val session = V8Session(context, SCRIPT_TIMEOUT_SECONDS * 1000)
        v8Sessions[sessionId] = session
        return true
    }

    /**
     * 在已有 V8 会话中执行脚本（Isolate 全局变量跨调用保留）。
     *
     * @param sessionId  已创建的 V8 会话 ID
     * @param code       JavaScript 脚本代码（ES2020+）
     * @param callbackFn JS 回调函数名（可选）
     * @return JSON 结果字符串
     *
     * JS 示例：
     *   VDS.evalV8Session("v8State", "count += 10; count;", "onCount");
     *   function onCount(jsonStr) {
     *     const r = JSON.parse(jsonStr);
     *     document.getElementById("count").textContent = r.returnValue;
     *   }
     */
    @JavascriptInterface
    fun evalV8Session(sessionId: String, code: String, callbackFn: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val session = v8Sessions[sessionId]
            ?: return buildErrorJson("V8 会话 '$sessionId' 不存在，请先调用 createV8Session()")
        val result = session.eval(code)
        val json   = result.toJson()
        if (callbackFn.isNotBlank()) {
            evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }
        return json
    }

    /**
     * 关闭并销毁指定 V8 会话，释放 Isolate 资源。
     *
     * @param sessionId 要关闭的 V8 会话 ID
     * @return true 表示成功关闭，false 表示该会话不存在
     *
     * JS: VDS.closeV8Session("v8State");
     */
    @JavascriptInterface
    fun closeV8Session(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        val session = v8Sessions.remove(sessionId) ?: return false
        session.close()
        return true
    }

    /**
     * 获取 V8 引擎基本信息（版本、语法支持、当前会话列表等）。
     *
     * JS 示例：
     *   var info = JSON.parse(VDS.getV8EngineInfo());
     *   console.log("V8 可用:", info.available, "ES版本:", info.ecmaVersion);
     */
    @JavascriptInterface
    fun getV8EngineInfo(): String {
        if (!isCallerTrusted()) return "{}"
        return JSONObject().apply {
            put("engine",        "Android JavaScriptEngine (Google V8)")
            put("available",     V8ScriptEngine.isAvailable())
            put("ecmaVersion",   "ES2020+（现代 JavaScript，含 async/await、箭头函数、解构等）")
            put("runtime",       "C++ 层独立沙盒进程，无视 ART 限制，内存完全隔离")
            put("syntax",        "完整现代 JS 语法，不支持 DOM/BOM，不可访问 Android Java 对象")
            put("variables",     JSONArray(listOf<String>())  )
            put("builtins",      JSONArray(listOf("print", "console.log", "console.warn", "console.error", "console.info")))
            put("sessions",      JSONArray(v8Sessions.keys.toList()))
            put("maxSessions",   MAX_SESSIONS)
            put("timeoutSecs",   SCRIPT_TIMEOUT_SECONDS)
            put("poolCoreSize",  2)
            put("poolMaxSize",   4)
            put("note",          "设备需要系统 WebView >= 110，低版本 available=false")
        }.toString()
    }

    /**
     * 销毁 V8 引擎：关闭所有 V8 会话 + 关闭线程池 + 释放全局沙盒进程。
     * 应在宿主 Activity/Fragment 的 onDestroy() 中与其他引擎 destroy 方法一起调用。
     *
     * Kotlin 端示例：
     *   override fun onDestroy() {
     *       super.onDestroy()
     *       bridge.destroyScriptEngine()  // BeanShell
     *       bridge.destroyLuaEngine()     // LuaJ
     *       bridge.destroyRhinoEngine()   // Rhino
     *       bridge.destroyV8Engine()      // V8
     *   }
     */
    fun destroyV8Engine() {
        v8Sessions.values.forEach { it.close() }
        v8Sessions.clear()
        v8Executor.shutdownNow()
        V8ScriptEngine.destroySandbox()
    }

    // ═════════════════════════════════════════════════════════════════���════════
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

    // ══════════════════════════════════════════════════════════════════════════
    // 21. ★ Apache Commons JEXL3 脚本引擎
    // 原理：基于 AST 抽象语法树纯解释执行，语法极像 JS（ES5 子集）
    // 依赖：org.apache.commons:commons-jexl3:3.3
    // ══════════════════════════════════════════════════════════════════════════

    private val jexlSessions = ConcurrentHashMap<String, JexlSession>()

    private val jexlExecutor = ThreadPoolExecutor(
        2, 6, 60L, TimeUnit.SECONDS,
        LinkedBlockingQueue(16),
        { r -> Thread(r, "JexlExec").also { it.isDaemon = true } },
        ThreadPoolExecutor.AbortPolicy()
    ).also { it.allowCoreThreadTimeOut(true) }
    @Volatile private var lastJexlInitializationError = ""

    /**
     * 同步执行一段 JEXL3 脚本。
     *
     * @param code       JEXL3 脚本代码字符串
     * @param callbackFn 可选 JS 回调函数名
     * @param varsJson   可选变量 JSON 对象字符串，例如 "{\"x\":10,\"name\":\"Alice\"}"
     * @return JSON 字符串：{success, output, returnValue, error}
     *
     * JS 示例：
     *   var r = JSON.parse(VDS.runJexl("var n = 6 * 7; n", "onResult", ""));
     *   console.log(r.returnValue); // "42"
     *
     *   var r2 = JSON.parse(VDS.runJexl("greeting + ' ' + name", "",
     *       JSON.stringify({greeting:"Hello", name:"World"})));
     *   console.log(r2.returnValue); // "Hello World"
     */
    @JavascriptInterface
    fun runJexl(code: String, callbackFn: String = "", varsJson: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val vars = parseVarsJson(varsJson)
        val future: Future<ScriptResult> = jexlExecutor.submit<ScriptResult> {
            JexlScriptEngine.execute(code, vars)
        }
        val result = try {
            future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: java.util.concurrent.TimeoutException) {
            future.cancel(true)
            ScriptResult(success = false, output = "", error = "JEXL 脚本执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${rootCauseMessage(e)}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    /**
     * 异步执行一段 JEXL3 脚本，结果通过 JS 回调返回。
     *
     * JS 示例：
     *   VDS.runJexlAsync(`
     *     var sum = 0;
     *     for (var i = 1; i <= 100; i++) { sum = sum + i; }
     *     sum
     *   `, "onJexlResult");
     */
    @JavascriptInterface
    fun runJexlAsync(code: String, callbackFn: String, varsJson: String = "") {
        if (!isCallerTrusted()) return
        val vars = parseVarsJson(varsJson)
        val future = try {
            jexlExecutor.submit<ScriptResult> { JexlScriptEngine.execute(code, vars) }
        } catch (error: java.util.concurrent.RejectedExecutionException) {
            val json = ScriptResult(success = false, output = "", error = "JEXL 执行队列已满，请稍后重试").toJson()
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
            return
        }
        Thread({
            val result = try {
                future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            } catch (e: java.util.concurrent.TimeoutException) {
                future.cancel(true)
                ScriptResult(success = false, output = "", error = "JEXL 脚本执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
            } catch (e: Exception) {
                ScriptResult(success = false, output = "", error = "执行调度异常: ${rootCauseMessage(e)}")
            }
            val json = result.toJson()
            if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        }, "JexlResultWaiter").also { it.isDaemon = true }.start()
    }

    /**
     * 创建一个持久化 JEXL3 会话，多次 evalJexlSession 共享变量空间。
     *
     * @param sessionId  自定义会话 ID
     * @param varsJson   初始变量 JSON 对象字符串（可为空字符串）
     * @return true=创建成功，false=已存在或超出上限
     *
     * JS 示例：
     *   VDS.createJexlSession("jexlState", JSON.stringify({count: 0}));
     *   VDS.evalJexlSession("jexlState", "count = count + 1; count", "onCount");
     */
    @JavascriptInterface
    fun createJexlSession(sessionId: String, varsJson: String = ""): Boolean {
        if (!isCallerTrusted()) return false
        if (jexlSessions.containsKey(sessionId)) return false
        if (jexlSessions.size >= MAX_SESSIONS) return false
        val vars = parseVarsJson(varsJson)
        val session = try {
            JexlSession(vars).also { lastJexlInitializationError = "" }
        } catch (error: LinkageError) {
            lastJexlInitializationError = rootCauseMessage(error)
            Log.e("AndroidBridge", "JEXL Session 初始化失败: $lastJexlInitializationError", error)
            return false
        } catch (error: Exception) {
            lastJexlInitializationError = rootCauseMessage(error)
            Log.e("AndroidBridge", "JEXL Session 初始化失败: $lastJexlInitializationError", error)
            return false
        }
        jexlSessions[sessionId] = session
        return true
    }

    /**
     * 在指定 JEXL3 会话中执行脚本，共享会话变量。
     *
     * JS 示例：
     *   VDS.evalJexlSession("jexlState", "count = count + 10; count", "onCount");
     */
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
        } catch (e: java.util.concurrent.TimeoutException) {
            ScriptResult(success = false, output = "", error = "JEXL 会话脚本执行超时（超过 ${SCRIPT_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            ScriptResult(success = false, output = "", error = "执行调度异常: ${rootCauseMessage(e)}")
        }
        val json = result.toJson()
        if (callbackFn.isNotBlank()) evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
        return json
    }

    /**
     * 关闭并销毁指定 JEXL3 会话。
     *
     * JS 示例：
     *   VDS.closeJexlSession("jexlState");
     */
    @JavascriptInterface
    fun closeJexlSession(sessionId: String): Boolean {
        if (!isCallerTrusted()) return false
        val session = jexlSessions.remove(sessionId) ?: return false
        session.close()
        return true
    }

    /**
     * 返回 JEXL3 引擎信息。
     *
     * JS 示例：
     *   var info = JSON.parse(VDS.getJexlEngineInfo());
     *   console.log(info.version); // "3.3"
     */
    @JavascriptInterface
    fun getJexlEngineInfo(): String {
        if (!isCallerTrusted()) return "{}"
        return JSONObject().apply {
            put("engine",      "Apache Commons JEXL3")
            put("version",     "3.3")
            put("syntax",      "类 JavaScript（ES5 子集）：变量、函数、条件、循环、运算符、字符串操作等")
            put("principle",   "纯 AST 抽象语法树解释执行，零字节码生成，完全兼容 Android ART")
            put("print",       "内置 print(x) / println(x) 辅助函数，输出收录于 output 字段")
            put("sessions",    org.json.JSONArray(jexlSessions.keys.toList()))
            put("maxSessions", MAX_SESSIONS)
            put("timeoutSecs", SCRIPT_TIMEOUT_SECONDS)
            put("initializationError", lastJexlInitializationError)
        }.toString()
    }

    /**
     * 销毁 JEXL3 引擎，关闭所有会话并停止线程池。
     * 应在宿主 Activity/Fragment 的 onDestroy() 中调用。
     */
    fun destroyJexlEngine() {
        jexlSessions.values.forEach { it.close() }
        jexlSessions.clear()
        jexlExecutor.shutdownNow()
    }

    // ── 私有辅助：解析 varsJson 为 Map ──────────────────────────────────────

    private fun parseVarsJson(varsJson: String): Map<String, Any?> {
        if (varsJson.isBlank()) return emptyMap()
        return try {
            val jo = JSONObject(varsJson)
            jo.keys().asSequence().associate { k -> k to convertJsonValue(jo.get(k)) }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun rootCauseMessage(error: Throwable): String {
        var cause = error
        while (cause.cause != null && cause.cause !== cause) cause = cause.cause!!
        return "${cause.javaClass.name}: ${cause.message ?: "无详细消息"}"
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
    // 语法：${var}  <#if>…</#if>  <#list items as i>…</#list>  <#assign>  ?内建函数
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
    }    // ══════════════════════════════════════════════════════════════════════════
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

    /**
     * 同步执行一条 JUEL EL 表达式。
     *
     * @param expression EL 表达式字符串（支持 ${...}、#{...} 或裸表达式）
     * @param callbackFn 可选回调函数名
     * @param varsJson   可选 JSON 字符串，键值对注入为表达式变量
     *
     * 示例：
     *   var r = JSON.parse(VDS.runJuel("${6 * 7}", "onResult", ""));
     *   var r2 = JSON.parse(VDS.runJuel("score >= 60 ? '及格' : '不及格'", "",
     *       JSON.stringify({ score: 85 })));
     */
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

    /**
     * 异步执行一条 JUEL EL 表达式，结果通过 JS 回调返回。
     *
     * 示例：
     *   VDS.runJuelAsync("${items.size()}", "onCount",
     *       JSON.stringify({ items: [1,2,3] }));
     */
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

    /**
     * 创建一个持久化 JUEL 会话，多次 evalJuelSession 共享 SimpleContext 变量空间。
     * 最多同时存在 MAX_SESSIONS（16）个会话。
     *
     * 示例：
     *   VDS.createJuelSession("myJuel", JSON.stringify({ a: 3, b: 4 }));
     *   VDS.evalJuelSession("myJuel", "${a + b}", "onResult");
     */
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
            ?: return buildErrorJson("JUEL 会话 '$sessionId' 不存在，请先调用 createJuelSession()")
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
            put("sessions",    JSONArray(juelSessions.keys.toList()))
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
