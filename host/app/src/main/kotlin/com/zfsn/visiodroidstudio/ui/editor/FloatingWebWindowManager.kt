package com.zfsn.visiodroidstudio.ui.editor

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.max

class FloatingWebWindowManager(
    private val context: Context,
    private val projectDir: File
) {
    private val appContext = context.applicationContext
    private val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var container: FrameLayout? = null
    private var webView: WebView? = null
    private var toolbar: LinearLayout? = null
    private var minimizedIconView: TextView? = null
    private var fpsView: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var minimized = false
    private var toolBarHidden = false
    private var focusable = false
    private var draggable = true
    private var normalHeight = 0
    private var normalWidth = 0
    private var title = "悬浮窗"
    private var minimizedMode = "bar"
    private var lastFocusUpdateAt = 0L
    private var dragSensitivity = 1f
    private var dragMinX: Int? = null
    private var dragMaxX: Int? = null
    private var dragMinY: Int? = null
    private var dragMaxY: Int? = null

    fun hasPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(appContext)

    fun openPermissionSettings(): Boolean = runCatching {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
            data = Uri.parse("package:${appContext.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        appContext.startActivity(intent)
    }.isSuccess

    @SuppressLint("SetJavaScriptEnabled")
    fun start(
        sourceUrl: String,
        baseUrl: String,
        widthDp: Int,
        heightDp: Int,
        hideToolbar: Boolean,
        xDp: Int,
        yDp: Int
    ): JSONObject {
        return startConfig(JSONObject().apply {
            put("url", sourceUrl)
            put("width", widthDp)
            put("height", heightDp)
            put("toolbar", JSONObject().put("hidden", hideToolbar))
            put("x", xDp)
            put("y", yDp)
        }.toString(), baseUrl)
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun startConfig(configJson: String, baseUrl: String): JSONObject {
        if (!hasPermission()) return error("悬浮窗权限未开启")
        close()

        val config = runCatching { JSONObject(configJson.ifBlank { "{}" }) }.getOrElse { return error("悬浮窗配置解析失败：${it.message ?: it.javaClass.simpleName}") }
        val toolbarConfig = config.optJSONObject("toolbar") ?: JSONObject()
        val resizeConfig = config.optJSONObject("resize") ?: JSONObject()
        val style = config.optJSONObject("style") ?: JSONObject()
        val minimizedConfig = config.optJSONObject("minimized") ?: JSONObject()
        val dragConfig = config.optJSONObject("drag") ?: JSONObject()

        val width = dp(config.optInt("width", 400).coerceAtLeast(96))
        val height = dp(config.optInt("height", 600).coerceAtLeast(96))
        normalHeight = height
        normalWidth = width
        toolBarHidden = toolbarConfig.optBoolean("hidden", config.optBoolean("hideToolbar", false))
        minimized = false
        minimizedMode = config.optString("minimizedMode", "bar")
        draggable = config.optBoolean("draggable", toolbarConfig.optBoolean("draggable", true))
        dragSensitivity = dragConfig.optDouble("sensitivity", 1.0).toFloat().coerceIn(0.1f, 3f)
        dragMinX = dragConfig.optNullableInt("minX")?.let { dp(it) }
        dragMaxX = dragConfig.optNullableInt("maxX")?.let { dp(it) }
        dragMinY = dragConfig.optNullableInt("minY")?.let { dp(it) }
        dragMaxY = dragConfig.optNullableInt("maxY")?.let { dp(it) }
        title = toolbarConfig.optString("title", style.optString("title", title))
        val resolvedUrl = resolveUrl(config.optString("url", "index.html"), baseUrl)
        val bg = parseColor(style.optString("backgroundColor", "#202228"), 0xF0202228.toInt())
        val border = parseColor(style.optString("borderColor", "#553A4250"), 0x553A4250)
        val radius = dp(style.optInt("cornerRadius", 14)).toFloat()

        val root = FrameLayout(appContext).apply {
            background = roundedBackground(bg, radius, border)
            clipToOutline = true
        }
        val column = LinearLayout(appContext).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val bar = buildToolbar(toolbarConfig)
        val floatingWebView = WebView(appContext).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setBackgroundColor(Color.TRANSPARENT)
            settings.apply {
                javaScriptEnabled = true
                javaScriptCanOpenWindowsAutomatically = true
                domStorageEnabled = true
                databaseEnabled = true
                allowFileAccess = true
                allowContentAccess = true
                useWideViewPort = true
                loadWithOverviewMode = true
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                mediaPlaybackRequiresUserGesture = false
            }
        }
        val bridge = AndroidBridge(appContext, floatingWebView, projectDir, floatingWindowManager = this)
        floatingWebView.addJavascriptInterface(bridge, "VDS")
        floatingWebView.addJavascriptInterface(bridge, "Shell")
        floatingWebView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString().orEmpty()
                val scheme = request?.url?.scheme?.lowercase().orEmpty()
                if (scheme == "http" || scheme == "https" || scheme == "file") return false
                return runCatching {
                    appContext.startActivity(Intent(Intent.ACTION_VIEW, request?.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.isSuccess
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                bridge.onPageUrl(url.orEmpty())
            }
        }

        if (!toolBarHidden) column.addView(bar)
        column.addView(floatingWebView)
        root.addView(column)
        val iconView = buildMinimizedIcon(minimizedConfig).apply { visibility = View.GONE }
        root.addView(iconView)
        installResizeHandles(root, resizeConfig)
        params = WindowManager.LayoutParams(
            width,
            height,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            windowFlags(),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(config.optInt("x", 100))
            y = dp(config.optInt("y", 200))
        }
        installDrag(if (!toolBarHidden) bar else root)
        windowManager.addView(root, params)
        container = root
        webView = floatingWebView
        toolbar = bar
        minimizedIconView = iconView
        fpsView = bar.findViewWithTag("fps_capsule")
        floatingWebView.loadUrl(resolvedUrl)
        return stateJson().apply { put("success", true); put("url", resolvedUrl) }
    }

    fun close(): JSONObject {
        webView?.destroy()
        container?.let { runCatching { windowManager.removeView(it) } }
        container = null
        webView = null
        toolbar = null
        minimizedIconView = null
        fpsView = null
        params = null
        minimized = false
        return ok()
    }

    fun setFps(fps: Float): JSONObject {
        fpsView?.post { fpsView?.text = "FPS %.1f".format(fps.coerceAtLeast(0f)) }
        return stateJson().apply { put("success", true); put("fps", fps) }
    }

    fun evaluateScript(script: String) {
        webView?.post { webView?.evaluateJavascript(script, null) }
    }

    fun minimize(): JSONObject {
        val p = params ?: return error("悬浮窗未启动")
        val barHeight = if (minimizedMode == "circle") dp(56) else dp(44)
        if (minimized) {
            p.width = normalWidth.coerceAtLeast(dp(96))
            p.height = normalHeight.coerceAtLeast(dp(120))
            webView?.visibility = View.VISIBLE
            toolbar?.visibility = if (toolBarHidden) View.GONE else View.VISIBLE
            minimizedIconView?.visibility = View.GONE
            minimized = false
        } else {
            normalHeight = p.height
            normalWidth = p.width
            if (minimizedMode == "circle") p.width = barHeight
            p.height = barHeight
            webView?.visibility = View.GONE
            toolbar?.visibility = if (minimizedMode == "circle") View.GONE else View.VISIBLE
            minimizedIconView?.visibility = if (minimizedMode == "circle") View.VISIBLE else View.GONE
            minimized = true
        }
        container?.let { windowManager.updateViewLayout(it, p) }
        return stateJson().apply { put("success", true) }
    }

    fun setSize(widthDp: Int, heightDp: Int): JSONObject {
        val p = params ?: return error("悬浮窗未启动")
        p.width = dp(widthDp.coerceAtLeast(120))
        p.height = dp(heightDp.coerceAtLeast(120))
        normalWidth = p.width
        normalHeight = p.height
        minimized = false
        webView?.visibility = View.VISIBLE
        container?.let { windowManager.updateViewLayout(it, p) }
        return stateJson().apply { put("success", true) }
    }

    fun setPosition(xDp: Int, yDp: Int): JSONObject {
        val p = params ?: return error("悬浮窗未启动")
        p.x = dp(xDp)
        p.y = dp(yDp)
        container?.let { windowManager.updateViewLayout(it, p) }
        return stateJson().apply { put("success", true) }
    }

    fun setFocusable(enabled: Boolean): JSONObject {
        val p = params ?: return error("悬浮窗未启动")
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastFocusUpdateAt < 250L) return stateJson().apply { put("success", true); put("throttled", true) }
        lastFocusUpdateAt = now
        focusable = enabled
        p.flags = windowFlags()
        container?.let { root ->
            if (enabled) {
                root.isFocusableInTouchMode = true
                root.requestFocus()
                webView?.requestFocus()
            } else {
                val imm = appContext.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(root.windowToken, 0)
                root.clearFocus()
                webView?.clearFocus()
            }
            windowManager.updateViewLayout(root, p)
        }
        return stateJson().apply { put("success", true) }
    }

    fun setToolbarHidden(hidden: Boolean): JSONObject {
        val root = container ?: return error("悬浮窗未启动")
        val column = root.getChildAt(0) as? LinearLayout ?: return error("悬浮窗布局异常")
        val bar = toolbar ?: return error("悬浮窗工具条异常")
        toolBarHidden = hidden
        if (hidden && bar.parent != null) column.removeView(bar)
        if (!hidden && bar.parent == null) column.addView(bar, 0)
        return stateJson().apply { put("success", true) }
    }

    fun setStyle(styleJson: String): JSONObject = runCatching {
        val style = JSONObject(styleJson.ifBlank { "{}" })
        val bg = parseColor(style.optString("backgroundColor", "#202228"), 0xF0202228.toInt())
        val border = parseColor(style.optString("borderColor", "#553A4250"), 0x553A4250)
        val radius = dp(style.optInt("cornerRadius", 14)).toFloat()
        draggable = style.optBoolean("draggable", draggable)
        title = style.optString("title", title)
        container?.background = roundedBackground(bg, radius, border)
        (toolbar?.getChildAt(0) as? TextView)?.text = title
        stateJson().apply { put("success", true) }
    }.getOrElse { error("样式参数解析失败：${it.message ?: it.javaClass.simpleName}") }

    fun stateJson(): JSONObject = JSONObject().apply {
        val p = params
        put("visible", container != null)
        put("minimized", minimized)
        put("toolbarHidden", toolBarHidden)
        put("focusable", focusable)
        put("draggable", draggable)
        put("dragSensitivity", dragSensitivity)
        put("x", p?.x ?: 0)
        put("y", p?.y ?: 0)
        put("width", p?.width ?: 0)
        put("height", p?.height ?: 0)
    }

    private fun buildToolbar(config: JSONObject = JSONObject()): LinearLayout = LinearLayout(appContext).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(config.optInt("paddingStart", 12)), 0, dp(config.optInt("paddingEnd", 8)), 0)
        background = roundedBackground(parseColor(config.optString("backgroundColor", "#EE2A2D34"), 0xEE2A2D34.toInt()), dp(config.optInt("cornerRadius", 14)).toFloat(), 0x003A4250)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(config.optInt("height", 44).coerceAtLeast(28)))
        addView(TextView(appContext).apply {
            text = config.optString("title", title)
            setTextColor(0xFFE8EAED.toInt())
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        addView(TextView(appContext).apply {
            tag = "fps_capsule"
            text = "FPS --"
            setTextColor(0xFF9BE7FF.toInt())
            textSize = 12f
            setPadding(dp(8), dp(4), dp(8), dp(4))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        })
        val actions = config.optJSONArray("actions") ?: JSONArray().apply {
            put(JSONObject().put("label", "一").put("action", "minimize"))
            put(JSONObject().put("label", "×").put("action", "close"))
        }
        for (i in 0 until actions.length()) {
            val action = actions.optJSONObject(i) ?: continue
            val actionName = action.optString("action", action.optString("label", ""))
            addView(toolbarButton(action.optString("label", actionName)) {
                when (actionName) {
                    "close" -> close()
                    "minimize" -> minimize()
                    "focus" -> setFocusable(true)
                    "blur" -> setFocusable(false)
                    else -> webView?.evaluateJavascript("window.dispatchEvent(new CustomEvent('vds-floating-action',{detail:${JSONObject.quote(actionName)}}))", null)
                }
            })
        }
    }

    private fun toolbarButton(label: String, action: () -> Unit): TextView = TextView(appContext).apply {
        text = label
        textSize = 18f
        gravity = Gravity.CENTER
        setTextColor(0xFFE8EAED.toInt())
        layoutParams = LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT)
        setOnClickListener { action() }
    }

    private fun buildMinimizedIcon(config: JSONObject): TextView = TextView(appContext).apply {
        text = config.optString("label", "V")
        textSize = config.optDouble("textSize", 18.0).toFloat()
        gravity = Gravity.CENTER
        setTextColor(parseColor(config.optString("textColor", "#FFFFFFFF"), Color.WHITE))
        background = roundedBackground(
            parseColor(config.optString("backgroundColor", "#DD2563EB"), 0xDD2563EB.toInt()),
            dp(config.optInt("cornerRadius", 999)).toFloat(),
            parseColor(config.optString("borderColor", "#66FFFFFF"), 0x66FFFFFF)
        )
        val size = dp(config.optInt("size", 56).coerceAtLeast(36))
        layoutParams = FrameLayout.LayoutParams(size, size, Gravity.CENTER)
        setOnClickListener { minimize() }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun installDrag(view: View) {
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        view.setOnTouchListener { _, event ->
            if (!draggable) return@setOnTouchListener false
            val p = params ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = p.x
                    startY = p.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    p.x = clamp(startX + ((event.rawX - downX) * dragSensitivity).toInt(), dragMinX, dragMaxX)
                    p.y = clamp(startY + ((event.rawY - downY) * dragSensitivity).toInt(), dragMinY, dragMaxY)
                    container?.let { windowManager.updateViewLayout(it, p) }
                    true
                }
                else -> false
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun installResizeHandles(root: FrameLayout, config: JSONObject) {
        val enabled = config.optBoolean("enabled", false)
        if (!enabled) return
        val size = dp(config.optInt("size", 28).coerceAtLeast(12))
        val visible = config.optBoolean("visible", false)
        val color = parseColor(config.optString("color", "#668EA7FF"), 0x668EA7FF)
        val sensitivity = config.optDouble("sensitivity", 1.0).toFloat().coerceIn(0.1f, 3f)
        fun addHandle(name: String, gravity: Int, left: Boolean, top: Boolean) {
            if (!config.optBoolean(name, true)) return
            val handle = View(appContext).apply {
                background = if (visible) roundedBackground(color, dp(config.optInt("cornerRadius", 12)).toFloat(), 0) else null
                layoutParams = FrameLayout.LayoutParams(size, size, gravity)
            }
            var downX = 0f
            var downY = 0f
            var startX = 0
            var startY = 0
            var startW = 0
            var startH = 0
            handle.setOnTouchListener { _, event ->
                val p = params ?: return@setOnTouchListener false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX; downY = event.rawY; startX = p.x; startY = p.y; startW = p.width; startH = p.height; true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = ((event.rawX - downX) * sensitivity).toInt()
                        val dy = ((event.rawY - downY) * sensitivity).toInt()
                        if (left) { p.x = startX + dx; p.width = (startW - dx).coerceAtLeast(dp(96)) } else p.width = (startW + dx).coerceAtLeast(dp(96))
                        if (top) { p.y = startY + dy; p.height = (startH - dy).coerceAtLeast(dp(96)) } else p.height = (startH + dy).coerceAtLeast(dp(96))
                        normalWidth = p.width; normalHeight = p.height
                        container?.let { windowManager.updateViewLayout(it, p) }
                        true
                    }
                    else -> false
                }
            }
            root.addView(handle)
        }
        addHandle("topLeft", Gravity.TOP or Gravity.START, left = true, top = true)
        addHandle("topRight", Gravity.TOP or Gravity.END, left = false, top = true)
        addHandle("bottomLeft", Gravity.BOTTOM or Gravity.START, left = true, top = false)
        addHandle("bottomRight", Gravity.BOTTOM or Gravity.END, left = false, top = false)
    }

    private fun resolveUrl(url: String, baseUrl: String): String {
        val trimmed = url.trim()
        if (trimmed == "about:blank") return trimmed
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("file://")) return trimmed
        val base = baseUrl.takeIf { it.startsWith("http://") || it.startsWith("https://") } ?: "http://127.0.0.1/"
        return Uri.parse(base).buildUpon().encodedPath(trimmed.trimStart('/')).build().toString()
    }

    private fun windowFlags(): Int {
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
        if (!focusable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        if (focusable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        return flags
    }

    private fun roundedBackground(color: Int, radius: Float, borderColor: Int): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
        setStroke(dp(1), borderColor)
    }

    private fun parseColor(value: String, fallback: Int): Int = runCatching { Color.parseColor(value) }.getOrDefault(fallback)
    private fun dp(value: Int): Int = (value * appContext.resources.displayMetrics.density).toInt()
    private fun clamp(value: Int, minValue: Int?, maxValue: Int?): Int {
        val low = minValue ?: 0
        val high = maxValue
        return if (high != null) value.coerceIn(low, high) else max(low, value)
    }
    private fun JSONObject.optNullableInt(name: String): Int? = if (has(name) && !isNull(name)) optInt(name) else null
    private fun ok(): JSONObject = JSONObject().put("success", true)
    private fun error(message: String): JSONObject = JSONObject().put("success", false).put("error", message)
}
