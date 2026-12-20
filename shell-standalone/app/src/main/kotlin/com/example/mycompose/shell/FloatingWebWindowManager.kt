package com.example.mycompose.shell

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
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.io.File
import kotlin.math.max

class FloatingWebWindowManager(private val context: Context, private val projectDir: File) {
    private val appContext = context.applicationContext
    private val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var container: FrameLayout? = null
    private var webView: WebView? = null
    private var toolbar: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var minimized = false
    private var toolBarHidden = false
    private var focusable = false
    private var draggable = true
    private var normalHeight = 0
    private var title = "悬浮窗"

    fun hasPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(appContext)

    fun openPermissionSettings(): Boolean = runCatching {
        appContext.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
            data = Uri.parse("package:${appContext.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }.isSuccess

    @SuppressLint("SetJavaScriptEnabled")
    fun start(sourceUrl: String, baseUrl: String, widthDp: Int, heightDp: Int, hideToolbar: Boolean, xDp: Int, yDp: Int): JSONObject {
        if (!hasPermission()) return error("悬浮窗权限未开启")
        close()
        val width = dp(widthDp.coerceAtLeast(120))
        val height = dp(heightDp.coerceAtLeast(120))
        normalHeight = height
        toolBarHidden = hideToolbar
        minimized = false
        val resolvedUrl = resolveUrl(sourceUrl, baseUrl)
        val root = FrameLayout(appContext).apply { background = roundedBackground(0xF0202228.toInt(), dp(14).toFloat(), 0x553A4250) }
        val column = LinearLayout(appContext).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val bar = buildToolbar()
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
                val scheme = request?.url?.scheme?.lowercase().orEmpty()
                if (scheme == "http" || scheme == "https" || scheme == "file") return false
                return runCatching { appContext.startActivity(Intent(Intent.ACTION_VIEW, request?.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) { bridge.onPageUrl(url.orEmpty()) }
        }
        if (!hideToolbar) column.addView(bar)
        column.addView(floatingWebView)
        root.addView(column)
        params = WindowManager.LayoutParams(width, height, if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE, windowFlags(), PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(xDp.coerceAtLeast(0))
            y = dp(yDp.coerceAtLeast(0))
        }
        installDrag(if (!hideToolbar) bar else root)
        windowManager.addView(root, params)
        container = root
        webView = floatingWebView
        toolbar = bar
        floatingWebView.loadUrl(resolvedUrl)
        return stateJson().apply { put("success", true); put("url", resolvedUrl) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun startConfig(configJson: String, baseUrl: String): JSONObject {
        val config = runCatching { JSONObject(configJson.ifBlank { "{}" }) }.getOrElse { return error("悬浮窗配置解析失败：${it.message ?: it.javaClass.simpleName}") }
        val toolbarConfig = config.optJSONObject("toolbar") ?: JSONObject()
        val style = config.optJSONObject("style") ?: JSONObject()
        draggable = config.optBoolean("draggable", toolbarConfig.optBoolean("draggable", true))
        title = toolbarConfig.optString("title", style.optString("title", title))
        return start(
            sourceUrl = config.optString("url", "index.html"),
            baseUrl = baseUrl,
            widthDp = config.optInt("width", 400),
            heightDp = config.optInt("height", 600),
            hideToolbar = toolbarConfig.optBoolean("hidden", config.optBoolean("hideToolbar", false)),
            xDp = config.optInt("x", 100),
            yDp = config.optInt("y", 200)
        ).apply {
            if (optBoolean("success", false)) setStyle(style.toString())
        }
    }

    fun close(): JSONObject {
        webView?.destroy()
        container?.let { runCatching { windowManager.removeView(it) } }
        container = null
        webView = null
        toolbar = null
        params = null
        minimized = false
        return ok()
    }

    fun minimize(): JSONObject {
        val p = params ?: return error("悬浮窗未启动")
        if (minimized) { p.height = normalHeight.coerceAtLeast(dp(120)); webView?.visibility = View.VISIBLE; minimized = false }
        else { normalHeight = p.height; p.height = dp(44); webView?.visibility = View.GONE; minimized = true }
        container?.let { windowManager.updateViewLayout(it, p) }
        return stateJson().apply { put("success", true) }
    }

    fun setSize(widthDp: Int, heightDp: Int): JSONObject {
        val p = params ?: return error("悬浮窗未启动")
        p.width = dp(widthDp.coerceAtLeast(120)); p.height = dp(heightDp.coerceAtLeast(120)); normalHeight = p.height; minimized = false; webView?.visibility = View.VISIBLE
        container?.let { windowManager.updateViewLayout(it, p) }
        return stateJson().apply { put("success", true) }
    }

    fun setPosition(xDp: Int, yDp: Int): JSONObject {
        val p = params ?: return error("悬浮窗未启动")
        p.x = dp(xDp.coerceAtLeast(0)); p.y = dp(yDp.coerceAtLeast(0))
        container?.let { windowManager.updateViewLayout(it, p) }
        return stateJson().apply { put("success", true) }
    }

    fun setFocusable(enabled: Boolean): JSONObject { val p = params ?: return error("悬浮窗未启动"); focusable = enabled; p.flags = windowFlags(); container?.let { windowManager.updateViewLayout(it, p) }; return stateJson().apply { put("success", true) } }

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
        draggable = style.optBoolean("draggable", draggable)
        title = style.optString("title", title)
        container?.background = roundedBackground(bg, dp(style.optInt("cornerRadius", 14)).toFloat(), border)
        (toolbar?.getChildAt(0) as? TextView)?.text = title
        stateJson().apply { put("success", true) }
    }.getOrElse { error("样式参数解析失败：${it.message ?: it.javaClass.simpleName}") }

    fun stateJson(): JSONObject = JSONObject().apply { val p = params; put("visible", container != null); put("minimized", minimized); put("toolbarHidden", toolBarHidden); put("focusable", focusable); put("draggable", draggable); put("x", p?.x ?: 0); put("y", p?.y ?: 0); put("width", p?.width ?: 0); put("height", p?.height ?: 0) }

    private fun buildToolbar(): LinearLayout = LinearLayout(appContext).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), 0, dp(8), 0); background = roundedBackground(0xEE2A2D34.toInt(), dp(14).toFloat(), 0x003A4250); layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)); addView(TextView(appContext).apply { text = title; setTextColor(0xFFE8EAED.toInt()); textSize = 14f; layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f) }); addView(toolbarButton("一") { minimize() }); addView(toolbarButton("×") { close() }) }
    private fun toolbarButton(label: String, action: () -> Unit): TextView = TextView(appContext).apply { text = label; textSize = 18f; gravity = Gravity.CENTER; setTextColor(0xFFE8EAED.toInt()); layoutParams = LinearLayout.LayoutParams(dp(40), ViewGroup.LayoutParams.MATCH_PARENT); setOnClickListener { action() } }
    @SuppressLint("ClickableViewAccessibility") private fun installDrag(view: View) { var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; view.setOnTouchListener { _, event -> if (!draggable) return@setOnTouchListener false; val p = params ?: return@setOnTouchListener false; when (event.actionMasked) { MotionEvent.ACTION_DOWN -> { downX = event.rawX; downY = event.rawY; startX = p.x; startY = p.y; true }; MotionEvent.ACTION_MOVE -> { p.x = max(0, startX + (event.rawX - downX).toInt()); p.y = max(0, startY + (event.rawY - downY).toInt()); container?.let { windowManager.updateViewLayout(it, p) }; true }; else -> false } } }
    private fun resolveUrl(url: String, baseUrl: String): String { val trimmed = url.trim(); if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("file://")) return trimmed; val base = baseUrl.takeIf { it.startsWith("http://") || it.startsWith("https://") } ?: "http://127.0.0.1/"; return Uri.parse(base).buildUpon().encodedPath(trimmed.trimStart('/')).build().toString() }
    private fun windowFlags(): Int { var flags = WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS; if (!focusable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE; return flags }
    private fun roundedBackground(color: Int, radius: Float, borderColor: Int): GradientDrawable = GradientDrawable().apply { setColor(color); cornerRadius = radius; setStroke(dp(1), borderColor) }
    private fun parseColor(value: String, fallback: Int): Int = runCatching { Color.parseColor(value) }.getOrDefault(fallback)
    private fun dp(value: Int): Int = (value * appContext.resources.displayMetrics.density).toInt()
    private fun ok(): JSONObject = JSONObject().put("success", true)
    private fun error(message: String): JSONObject = JSONObject().put("success", false).put("error", message)
}
