package com.zfsn.visiodroidstudio.ui.editor

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.ProgressDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.ScrollView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Locale
import com.zfsn.visiodroidstudio.ui.theme.AppThemeState
import com.zfsn.visiodroidstudio.ui.theme.effectiveAppDark

/**
 * AndroidBridgeUI — UI 增强 / 系统对话框 / 主题 / 显示 原生能力扩展
 *
 * 挂载方式：
 *   webView.addJavascriptInterface(AndroidBridgeUI(ctx, webView, projectDir), "VDSUI")
 *
 * JS 调用示例：
 *   VDSUI.showDatePicker("onDate");
 *   VDSUI.showTimePicker("onTime");
 *   VDSUI.showSingleChoiceDialog("选择颜色", JSON.stringify(["红","绿","蓝"]), 0, "onChoice");
 *   var theme = JSON.parse(VDSUI.getThemeInfo());
 *
 * ⚠ 所有方法均校验来源为 127.0.0.1。
 * ⚠ 所有 UI 操作通过 webView.post { } 切换到主线程执行。
 */
class AndroidBridgeUI(
    private val context: Context,
    private val webView: WebView,
    private val projectDir: File
) {

    @Volatile private var _currentPageUrl: String = ""
    internal fun onPageUrl(url: String) { _currentPageUrl = url }

    private fun isCallerTrusted(): Boolean {
        return isTrustedPreviewTopLevelUrl(_currentPageUrl)
    }

    /** 向上遍历 ContextWrapper 链，找到宿主 Activity；找不到则返回 null。 */
    private fun Context.findActivity(): Activity? {
        var c = this
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }

    /**
     * 返回可安全用于展示 Dialog 的 Activity context。
     * DatePickerDialog / TimePickerDialog 等系统 Dialog 必须挂在 Activity 上，
     * 否则在 Android 12+ 会抛 BadTokenException 并崩溃。
     */
    private val activityContext: Context
        get() = context.findActivity() ?: context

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

    // ══════════════════════════════════════════════════════════════════════════
    // 34. 系统对话框增强
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 显示系统日期选择器。
     *
     * @param callbackFn  JS 回调函数名，参数为 {year, month, day, dateStr}（month 从 1 开始）
     * @param defaultDate 默认日期字符串，格式 "YYYY-MM-DD"，留空则用今天
     *
     * JS: VDSUI.showDatePicker("onDate");
     *     function onDate(jsonStr) {
     *       var d = JSON.parse(jsonStr);
     *       console.log("选中日期:", d.dateStr);  // "2025-06-15"
     *     }
     */
    @JavascriptInterface
    fun showDatePicker(callbackFn: String, defaultDate: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val cal = Calendar.getInstance()
        if (defaultDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
            val parts = defaultDate.split("-")
            cal.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
        }
        runOnMain {
            DatePickerDialog(activityContext, { _, year, month, day ->
                val dateStr = "%04d-%02d-%02d".format(year, month + 1, day)
                val json = JSONObject().apply {
                    put("year",    year)
                    put("month",   month + 1)
                    put("day",     day)
                    put("dateStr", dateStr)
                }.toString()
                evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
            }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
        }
        return JSONObject().apply { put("success", true) }.toString()
    }

    /**
     * 显示系统时间选择器。
     *
     * @param callbackFn JS 回调，参数为 {hour, minute, timeStr}（24小时制）
     * @param is24Hour   是否使用24小时制，默认 true
     * @param defaultTime 默认时间 "HH:MM"，留空用当前时间
     *
     * JS: VDSUI.showTimePicker("onTime", true, "09:30");
     */
    @JavascriptInterface
    fun showTimePicker(callbackFn: String, is24Hour: Boolean = true, defaultTime: String = ""): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val cal = Calendar.getInstance()
        var h = cal.get(Calendar.HOUR_OF_DAY)
        var m = cal.get(Calendar.MINUTE)
        if (defaultTime.matches(Regex("\\d{1,2}:\\d{2}"))) {
            val parts = defaultTime.split(":")
            h = parts[0].toInt().coerceIn(0, 23)
            m = parts[1].toInt().coerceIn(0, 59)
        }
        runOnMain {
            TimePickerDialog(activityContext, { _, hour, minute ->
                val timeStr = "%02d:%02d".format(hour, minute)
                val json = JSONObject().apply {
                    put("hour",    hour)
                    put("minute",  minute)
                    put("timeStr", timeStr)
                }.toString()
                evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
            }, h, m, is24Hour).show()
        }
        return JSONObject().apply { put("success", true) }.toString()
    }

    /**
     * 显示单选列表对话框。
     *
     * @param title         对话框标题
     * @param itemsJson     选项 JSON 数组字符串，如 "[\"选项A\",\"选项B\",\"选项C\"]"
     * @param checkedIndex  默认选中项索引（-1 表示无默认）
     * @param callbackFn    JS 回调，参数为 {index, item, canceled}
     *
     * JS: VDSUI.showSingleChoiceDialog("选择颜色",
     *       JSON.stringify(["红色","绿色","蓝色"]), 0, "onChoice");
     *     function onChoice(jsonStr) {
     *       var r = JSON.parse(jsonStr);
     *       if (!r.canceled) console.log("选了:", r.item, "索引:", r.index);
     *     }
     */
    @JavascriptInterface
    fun showSingleChoiceDialog(
        title: String,
        itemsJson: String,
        checkedIndex: Int = -1,
        callbackFn: String
    ): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val arr = JSONArray(itemsJson)
            val items = Array(arr.length()) { arr.getString(it) }
            var selected = checkedIndex
            runOnMain {
                AlertDialog.Builder(activityContext)
                    .setTitle(title)
                    .setSingleChoiceItems(items, checkedIndex) { _, which -> selected = which }
                    .setPositiveButton("确定") { _, _ ->
                        val json = JSONObject().apply {
                            put("canceled", false)
                            put("index", selected)
                            put("item", if (selected >= 0 && selected < items.size) items[selected] else "")
                        }.toString()
                        evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
                    }
                    .setNegativeButton("取消") { _, _ ->
                        val json = JSONObject().apply { put("canceled", true) }.toString()
                        evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
                    }
                    .setOnCancelListener {
                        val json = JSONObject().apply { put("canceled", true) }.toString()
                        evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
                    }
                    .show()
            }
            JSONObject().apply { put("success", true) }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "显示对话框失败")
        }
    }

    /**
     * 显示多选列表对话框。
     *
     * @param title       对话框标题
     * @param itemsJson   选项 JSON 数组字符串
     * @param checkedJson 初始选中状态 JSON 布尔数组，如 "[true,false,true]"
     * @param callbackFn  JS 回调，参数为 {canceled, checkedIndexes: number[], checkedItems: string[]}
     *
     * JS: VDSUI.showMultiChoiceDialog("选择权限",
     *       JSON.stringify(["相机","位置","存储"]),
     *       JSON.stringify([false,false,false]),
     *       "onMultiChoice");
     */
    @JavascriptInterface
    fun showMultiChoiceDialog(
        title: String,
        itemsJson: String,
        checkedJson: String = "[]",
        callbackFn: String
    ): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val arr = JSONArray(itemsJson)
            val items = Array(arr.length()) { arr.getString(it) }
            val checkedArr = runCatching { JSONArray(checkedJson) }.getOrDefault(JSONArray())
            val checked = BooleanArray(items.size) { i ->
                if (i < checkedArr.length()) checkedArr.optBoolean(i, false) else false
            }
            runOnMain {
                AlertDialog.Builder(activityContext)
                    .setTitle(title)
                    .setMultiChoiceItems(items, checked) { _, which, isChecked -> checked[which] = isChecked }
                    .setPositiveButton("确定") { _, _ ->
                        val indexes = JSONArray()
                        val selectedItems = JSONArray()
                        checked.forEachIndexed { i, v ->
                            if (v) { indexes.put(i); selectedItems.put(items[i]) }
                        }
                        val json = JSONObject().apply {
                            put("canceled",       false)
                            put("checkedIndexes", indexes)
                            put("checkedItems",   selectedItems)
                        }.toString()
                        evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
                    }
                    .setNegativeButton("取消") { _, _ ->
                        evalJs(buildCallback(callbackFn, JSONObject.quote(
                            JSONObject().apply { put("canceled", true) }.toString())))
                    }
                    .show()
            }
            JSONObject().apply { put("success", true) }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "显示多选对话框失败")
        }
    }

    /**
     * 显示带进度条的加载对话框（不可取消）。
     * 注意：必须调用 dismissProgress() 关闭，否则对话框会一直显示。
     *
     * @param title   标题
     * @param message 提示内容
     * @return JSON: {success, dialogId}
     *
     * JS: var r = JSON.parse(VDSUI.showProgressDialog("加载中", "请稍候..."));
     *     setTimeout(() => VDSUI.dismissProgressDialog(r.dialogId), 3000);
     */
    private var progressDialogs = mutableMapOf<String, ProgressDialog>()

    @JavascriptInterface
    fun showProgressDialog(title: String, message: String): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val dialogId = System.currentTimeMillis().toString()
        runOnMain {
            @Suppress("DEPRECATION")
            val dialog = ProgressDialog(activityContext).apply {
                setTitle(title)
                setMessage(message)
                setCancelable(false)
                show()
            }
            progressDialogs[dialogId] = dialog
        }
        return JSONObject().apply { put("success", true); put("dialogId", dialogId) }.toString()
    }

    /**
     * 关闭进度对话框。
     *
     * @param dialogId showProgressDialog 返回的 dialogId
     * @return JSON: {success, found}
     *
     * JS: VDSUI.dismissProgressDialog(dialogId);
     */
    @JavascriptInterface
    fun dismissProgressDialog(dialogId: String): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val found = progressDialogs.containsKey(dialogId)
        runOnMain {
            progressDialogs.remove(dialogId)?.dismiss()
        }
        return JSONObject().apply { put("success", true); put("found", found) }.toString()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 35. 主题 / 颜色 / 显示
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 获取当前系统主题信息（深色/浅色模式、主色调等）。
     *
     * @return JSON: {success, isDarkMode, uiMode, locale, layoutDirection}
     *
     * JS: var t = JSON.parse(VDSUI.getThemeInfo());
     *     if (t.isDarkMode) document.body.classList.add("dark");
     */
    @JavascriptInterface
    fun getThemeInfo(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val config = context.resources.configuration
        val isDark = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            config.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        } else false
        val appMode = AppThemeState.themeMode
        val effectiveDark = appMode.effectiveAppDark(isDark)
        return JSONObject().apply {
            put("success",         true)
            put("isDarkMode",      effectiveDark)
            put("uiMode",          if (effectiveDark) "dark" else "light")
            put("systemMode",      if (isDark) "dark" else "light")
            put("appMode",         appMode.name.lowercase(Locale.ROOT))
            put("effectiveMode",   if (effectiveDark) "dark" else "light")
            put("locale",          Locale.getDefault().toLanguageTag())
            put("language",        Locale.getDefault().language)
            put("country",         Locale.getDefault().country)
            put("layoutDirection", if (config.layoutDirection == android.util.LayoutDirection.RTL) "rtl" else "ltr")
            put("fontScale",       config.fontScale)
            put("screenWidthDp",   config.screenWidthDp)
            put("screenHeightDp",  config.screenHeightDp)
        }.toString()
    }

    /**
     * 解析颜色字符串，返回 ARGB 分量。
     *
     * @param colorStr 颜色字符串，支持 "#RGB" / "#RRGGBB" / "#AARRGGBB" /
     *                 "red" / "blue" 等 Android 命名颜色
     * @return JSON: {success, r, g, b, a, hex, hexFull}
     *
     * JS: var c = JSON.parse(VDSUI.parseColor("#FF5733"));
     *     console.log("R:", c.r, "G:", c.g, "B:", c.b);
     */
    @JavascriptInterface
    fun parseColor(colorStr: String): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val color = Color.parseColor(colorStr)
            JSONObject().apply {
                put("success", true)
                put("r",       Color.red(color))
                put("g",       Color.green(color))
                put("b",       Color.blue(color))
                put("a",       Color.alpha(color))
                put("argb",    color)
                put("hex",     "#%06X".format(color and 0xFFFFFF))
                put("hexFull", "#%08X".format(color))
            }.toString()
        } catch (e: Exception) {
            buildErrorJson("无法解析颜色: $colorStr")
        }
    }

    /**
     * 混合两个颜色，返回混合结果。
     *
     * @param color1  颜色1 十六进制字符串
     * @param color2  颜色2 十六进制字符串
     * @param ratio   color1 的占比，0.0-1.0，默认 0.5（各占50%）
     * @return JSON: {success, hex, r, g, b}
     *
     * JS: var blend = JSON.parse(VDSUI.blendColors("#FF0000", "#0000FF", 0.5));
     *     console.log("混合色:", blend.hex);  // "#7F007F"
     */
    @JavascriptInterface
    fun blendColors(color1: String, color2: String, ratio: Double = 0.5): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val c1 = Color.parseColor(color1)
            val c2 = Color.parseColor(color2)
            val r = ratio.coerceIn(0.0, 1.0)
            val blend = Color.rgb(
                (Color.red(c1)   * r + Color.red(c2)   * (1 - r)).toInt(),
                (Color.green(c1) * r + Color.green(c2) * (1 - r)).toInt(),
                (Color.blue(c1)  * r + Color.blue(c2)  * (1 - r)).toInt()
            )
            JSONObject().apply {
                put("success", true)
                put("hex",     "#%06X".format(blend and 0xFFFFFF))
                put("r",       Color.red(blend))
                put("g",       Color.green(blend))
                put("b",       Color.blue(blend))
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "颜色混合失败")
        }
    }

    /**
     * 将 dp 值转换为像素值（基于当前设备密度）。
     *
     * @param dp dp 值
     * @return JSON: {success, dp, px, density}
     *
     * JS: var r = JSON.parse(VDSUI.dpToPx(16));
     *     console.log("16dp =", r.px, "px");
     */
    @JavascriptInterface
    fun dpToPx(dp: Float): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val density = context.resources.displayMetrics.density
        return JSONObject().apply {
            put("success", true)
            put("dp",      dp)
            put("px",      (dp * density + 0.5f).toInt())
            put("density", density)
        }.toString()
    }

    /**
     * 将 sp 值转换为像素值（字体单位）。
     *
     * @param sp sp 值
     * @return JSON: {success, sp, px, scaledDensity}
     *
     * JS: var r = JSON.parse(VDSUI.spToPx(14));
     */
    @JavascriptInterface
    fun spToPx(sp: Float): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val scaledDensity = context.resources.displayMetrics.scaledDensity
        return JSONObject().apply {
            put("success",       true)
            put("sp",            sp)
            put("px",            (sp * scaledDensity + 0.5f).toInt())
            put("scaledDensity", scaledDensity)
        }.toString()
    }

    /**
     * 设置 WebView 页面缩放（0.5~3.0 倍）。
     *
     * @param scale 缩放比例，1.0 为原始大小
     * @return JSON: {success, scale}
     *
     * JS: VDSUI.setWebViewZoom(1.5);
     */
    @JavascriptInterface
    fun setWebViewZoom(scale: Float): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val s = scale.coerceIn(0.5f, 3.0f)
        runOnMain {
            webView.setInitialScale((s * 100).toInt())
        }
        return JSONObject().apply { put("success", true); put("scale", s) }.toString()
    }

    /**
     * 获取 WebView 当前滚动位置。
     *
     * @return JSON: {success, scrollX, scrollY, canScrollLeft, canScrollRight, canScrollUp, canScrollDown}
     *
     * JS: var pos = JSON.parse(VDSUI.getScrollPosition());
     *     console.log("Y滚动:", pos.scrollY, "px");
     */
    @JavascriptInterface
    fun getScrollPosition(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return JSONObject().apply {
            put("success",       true)
            put("scrollX",       webView.scrollX)
            put("scrollY",       webView.scrollY)
            put("canScrollLeft",  webView.canScrollHorizontally(-1))
            put("canScrollRight", webView.canScrollHorizontally(1))
            put("canScrollUp",    webView.canScrollVertically(-1))
            put("canScrollDown",  webView.canScrollVertically(1))
        }.toString()
    }

    /**
     * 获取 WebView 内容的截图（Base64）。
     * 注意：截图内容为当前可见视口（viewport）。
     *
     * @param quality JPEG 质量 0-100，默认 80
     * @return JSON: {success, base64, width, height, mimeType}
     *
     * JS: var shot = JSON.parse(VDSUI.captureScreenshot(80));
     *     document.getElementById("preview").src = "data:" + shot.mimeType + ";base64," + shot.base64;
     */
    @JavascriptInterface
    fun captureScreenshot(quality: Int = 80): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        var result = ""
        val latch = java.util.concurrent.CountDownLatch(1)
        runOnMain {
            try {
                webView.isDrawingCacheEnabled = true
                val bitmap = webView.drawingCache
                if (bitmap != null) {
                    val baos = java.io.ByteArrayOutputStream()
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG,
                        quality.coerceIn(1, 100), baos)
                    val b64 = android.util.Base64.encodeToString(baos.toByteArray(),
                        android.util.Base64.NO_WRAP)
                    result = JSONObject().apply {
                        put("success",  true)
                        put("base64",   b64)
                        put("width",    bitmap.width)
                        put("height",   bitmap.height)
                        put("mimeType", "image/jpeg")
                    }.toString()
                } else {
                    result = buildErrorJson("截图失败：绘制缓存为空")
                }
                webView.isDrawingCacheEnabled = false
            } catch (e: Exception) {
                result = buildErrorJson(e.message ?: "截图失败")
            }
            latch.countDown()
        }
        latch.await(3, java.util.concurrent.TimeUnit.SECONDS)
        return result.ifEmpty { buildErrorJson("截图超时") }
    }

    /**
     * 列出所有 UI 接口。
     *
     * JS: var apis = JSON.parse(VDSUI.listUIApis());
     */
    @JavascriptInterface
    fun listUIApis(): String {
        if (!isCallerTrusted()) return "[]"
        return JSONArray(listOf(
            "showDatePicker", "showTimePicker",
            "showSingleChoiceDialog", "showMultiChoiceDialog",
            "showProgressDialog", "dismissProgressDialog",
            "getThemeInfo", "parseColor", "blendColors",
            "dpToPx", "spToPx", "setWebViewZoom",
            "getScrollPosition", "captureScreenshot",
            "listUIApis"
        )).toString()
    }
}
