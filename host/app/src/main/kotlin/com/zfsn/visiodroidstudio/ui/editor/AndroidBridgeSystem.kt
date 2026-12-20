package com.zfsn.visiodroidstudio.ui.editor

import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.StatFs
import android.provider.Settings
import android.view.Display
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.lang.Runtime

/**
 * AndroidBridgeSystem — 系统信息 / 权限检查 / 通知 / 电池 / 存储 原生能力扩展
 *
 * 挂载方式：
 *   webView.addJavascriptInterface(AndroidBridgeSystem(ctx, webView, projectDir), "VDSSys")
 *
 * JS 调用示例：
 *   var battery = JSON.parse(VDSSys.getBatteryInfo());
 *   var storage = JSON.parse(VDSSys.getStorageInfo());
 *   VDSSys.sendNotification("标题", "内容", "ch_001", 1001);
 *   var perm = JSON.parse(VDSSys.checkPermission("android.permission.CAMERA"));
 *
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * ★ 通知权限说明（Android 13+ 必读）★
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 *
 * Android 13+（targetSdk >= 33）需要在以下两处同时处理 POST_NOTIFICATIONS：
 *
 * 1. AndroidManifest.xml 中声明：
 *    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
 *
 * 2. 宿主 Activity 中运行时请求（仅需一次，建议在启动时或首次发送通知前）：
 *    val notifPermLauncher = rememberLauncherForActivityResult(
 *        ActivityResultContracts.RequestPermission()
 *    ) { granted -> /* 处理结果 */ }
 *
 *    if (Build.VERSION.SDK_INT >= 33 &&
 *        ContextCompat.checkSelfPermission(ctx, "android.permission.POST_NOTIFICATIONS")
 *            != PackageManager.PERMISSION_GRANTED) {
 *        notifPermLauncher.launch("android.permission.POST_NOTIFICATIONS")
 *    }
 *
 * 3. JS 层建议在调用 sendNotification 前先检查：
 *    var r = JSON.parse(VDSSys.areNotificationsEnabled());
 *    if (!r.enabled) {
 *      // 引导用户去设置页授权
 *      VDSSys.openNotificationSettings();
 *    }
 *
 * ⚠ 所有方法均校验来源为 127.0.0.1。
 */
class AndroidBridgeSystem(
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

    // ══════════════════════════════════════════════════════════════════════════
    // 29. 电池信息
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 获取详细的电池状态信息。
     *
     * @return JSON: {success, level, scale, percent, status, health, plugged,
     *               voltage, temperature, technology, isCharging, isLow}
     *
     * JS: var b = JSON.parse(VDSSys.getBatteryInfo());
     *     console.log("电量:", b.percent + "%", "充电:", b.isCharging);
     */
    @JavascriptInterface
    fun getBatteryInfo(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val intent = context.registerReceiver(null,
                IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            val level  = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale  = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val health = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) ?: -1
            val plugged= intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1) ?: -1
            val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
            val tempDeci  = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
            val tech = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: ""
            val percent = if (level >= 0 && scale > 0) (level * 100f / scale).toInt() else -1
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                             status == BatteryManager.BATTERY_STATUS_FULL
            JSONObject().apply {
                put("success",     true)
                put("level",       level)
                put("scale",       scale)
                put("percent",     percent)
                put("isCharging",  isCharging)
                put("isFull",      status == BatteryManager.BATTERY_STATUS_FULL)
                put("isLow",       percent in 0..15)
                put("status", when(status) {
                    BatteryManager.BATTERY_STATUS_CHARGING    -> "charging"
                    BatteryManager.BATTERY_STATUS_DISCHARGING -> "discharging"
                    BatteryManager.BATTERY_STATUS_FULL        -> "full"
                    BatteryManager.BATTERY_STATUS_NOT_CHARGING-> "not_charging"
                    else -> "unknown"
                })
                put("health", when(health) {
                    BatteryManager.BATTERY_HEALTH_GOOD     -> "good"
                    BatteryManager.BATTERY_HEALTH_OVERHEAT -> "overheat"
                    BatteryManager.BATTERY_HEALTH_DEAD     -> "dead"
                    BatteryManager.BATTERY_HEALTH_COLD     -> "cold"
                    else -> "unknown"
                })
                put("plugged", when(plugged) {
                    BatteryManager.BATTERY_PLUGGED_AC  -> "ac"
                    BatteryManager.BATTERY_PLUGGED_USB -> "usb"
                    BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wireless"
                    else -> "none"
                })
                put("voltageMv",   voltageMv)
                put("temperatureC", tempDeci / 10.0)
                put("technology",  tech)
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "获取电池信息失败")
        }
    }

    /**
     * 检查屏幕是否处于常亮状态（PowerManager.isInteractive）。
     *
     * @return JSON: {success, interactive, screenOn}
     *
     * JS: var r = JSON.parse(VDSSys.getScreenState());
     */
    @JavascriptInterface
    fun getScreenState(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val on = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH)
                pm.isInteractive else @Suppress("DEPRECATION") pm.isScreenOn
            JSONObject().apply {
                put("success",     true)
                put("interactive", on)
                put("screenOn",    on)
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "获取屏幕状态失败")
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 30. 存储信息
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 获取内部存储和外部存储的使用情况。
     *
     * @return JSON: {success, internal: {total, free, used, usedPercent},
     *               external: {available, total, free, used}}
     *
     * JS: var s = JSON.parse(VDSSys.getStorageInfo());
     *     console.log("内存剩余:", (s.internal.freeMB/1024).toFixed(2), "GB");
     */
    @JavascriptInterface
    fun getStorageInfo(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            fun statOf(path: File): JSONObject {
                val stat = StatFs(path.absolutePath)
                val blockSize = stat.blockSizeLong
                val total = stat.blockCountLong * blockSize
                val free  = stat.availableBlocksLong * blockSize
                val used  = total - free
                return JSONObject().apply {
                    put("totalBytes",  total)
                    put("freeBytes",   free)
                    put("usedBytes",   used)
                    put("totalMB",     total / 1024 / 1024)
                    put("freeMB",      free  / 1024 / 1024)
                    put("usedMB",      used  / 1024 / 1024)
                    put("usedPercent", if (total > 0) (used * 100.0 / total).toInt() else 0)
                }
            }
            JSONObject().apply {
                put("success",  true)
                put("internal", statOf(context.filesDir))
                val extDir = context.getExternalFilesDir(null)
                if (extDir != null) put("external", statOf(extDir))
                else put("external", JSONObject().apply { put("available", false) })
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "获取存储信息失败")
        }
    }

    /**
     * 获取 JVM / 应用内存使用情况（堆内存 + 系统 RAM）。
     *
     * @return JSON: {success, heapTotalMB, heapFreeMB, heapUsedMB, heapMaxMB,
     *               ramTotalMB, ramAvailMB, ramUsedMB, lowMemory}
     *
     * JS: var mem = JSON.parse(VDSSys.getMemoryInfo());
     */
    @JavascriptInterface
    fun getMemoryInfo(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val rt = Runtime.getRuntime()
            val mb = 1024 * 1024L
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            JSONObject().apply {
                put("success",      true)
                put("heapTotalMB",  rt.totalMemory()  / mb)
                put("heapFreeMB",   rt.freeMemory()   / mb)
                put("heapUsedMB",   (rt.totalMemory() - rt.freeMemory()) / mb)
                put("heapMaxMB",    rt.maxMemory()    / mb)
                put("ramTotalMB",   mi.totalMem / mb)
                put("ramAvailMB",   mi.availMem / mb)
                put("ramUsedMB",    (mi.totalMem - mi.availMem) / mb)
                put("lowMemory",    mi.lowMemory)
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "获取内存信息失败")
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 31. 权限检查
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 检查应用是否已获得指定权限。
     *
     * @param permission 权限全名（如 "android.permission.CAMERA"）
     * @return JSON: {success, permission, granted}
     *
     * JS: var r = JSON.parse(VDSSys.checkPermission("android.permission.CAMERA"));
     *     if (!r.granted) console.log("相机权限未授予");
     */
    @JavascriptInterface
    fun checkPermission(permission: String): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val granted = ContextCompat.checkSelfPermission(context, permission) ==
                PackageManager.PERMISSION_GRANTED
        return JSONObject().apply {
            put("success",    true)
            put("permission", permission)
            put("granted",    granted)
        }.toString()
    }

    /**
     * 批量检查多个权限状态。
     *
     * @param permissionsJson 权限名称 JSON 数组字符串
     * @return JSON: {success, results: [{permission, granted}]}
     *
     * JS: var r = JSON.parse(VDSSys.checkPermissions(
     *       JSON.stringify(["android.permission.CAMERA","android.permission.POST_NOTIFICATIONS"])
     *     ));
     */
    @JavascriptInterface
    fun checkPermissions(permissionsJson: String): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val arr = JSONArray(permissionsJson)
            val results = JSONArray()
            for (i in 0 until arr.length()) {
                val perm = arr.getString(i)
                val granted = ContextCompat.checkSelfPermission(context, perm) ==
                        PackageManager.PERMISSION_GRANTED
                results.put(JSONObject().apply {
                    put("permission", perm)
                    put("granted",    granted)
                })
            }
            JSONObject().apply {
                put("success", true)
                put("results", results)
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "权限检查失败")
        }
    }

    /**
     * 跳转到应用权限设置页面。
     *
     * JS: VDSSys.openAppPermissionSettings();
     */
    @JavascriptInterface
    fun openAppPermissionSettings() {
        if (!isCallerTrusted()) return
        runOnMain {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 32. 通知
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 发送本地通知。
     *
     * ⚠ Android 13+（API 33+）必须先授予 POST_NOTIFICATIONS 运行时权限，
     *   否则此方法返回 {success:false, error:"通知权限未授予..."}。
     *   建议在 JS 中先调用 areNotificationsEnabled() 检查，未授权时调用
     *   openNotificationSettings() 引导用户前往系统设置授权。
     *
     *   AndroidManifest.xml 必须声明：
     *   <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
     *
     * @param title       通知标题
     * @param content     通知内容
     * @param channelId   通知渠道 ID（Android 8.0+ 必须，首次使用时自动创建）
     * @param notifId     通知 ID（相同 ID 会覆盖旧通知）
     * @param channelName 渠道名称，默认与 channelId 相同
     * @return JSON: {success, notifId, error}
     *
     * JS 推荐用法：
     *   var check = JSON.parse(VDSSys.areNotificationsEnabled());
     *   if (!check.enabled) {
     *     VDSSys.openNotificationSettings();  // 引导授权
     *   } else {
     *     var r = JSON.parse(VDSSys.sendNotification("提醒", "您有新消息", "vds_default", 1001));
     *     if (!r.success) console.error(r.error);
     *   }
     */
    @JavascriptInterface
    fun sendNotification(
        title: String,
        content: String,
        channelId: String = "vds_default",
        notifId: Int = 1001,
        channelName: String = channelId
    ): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            // ★ FIX: Android 13+（API 33+）POST_NOTIFICATIONS 运行时权限检查
            // 即使用户在系统设置里开启了通知，若 Manifest 未声明或运行时未授权，
            // nm.notify() 会静默失败。这里提前检测并返回明确错误。
            if (Build.VERSION.SDK_INT >= 33) {
                val granted = ContextCompat.checkSelfPermission(
                    context, "android.permission.POST_NOTIFICATIONS"
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    return buildErrorJson(
                        "通知权限未授予（Android 13+ 需要 POST_NOTIFICATIONS 运行时权限）。" +
                        "请在 AndroidManifest.xml 中声明该权限，并在宿主 Activity 中" +
                        "通过 ActivityResultContracts.RequestPermission() 请求授权，" +
                        "或调用 VDSSys.openNotificationSettings() 引导用户手动开启。"
                    )
                }
            }

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // ★ 二次校验：系统级通知开关（用户在设置里整体关闭了 App 通知）
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !nm.areNotificationsEnabled()) {
                return buildErrorJson(
                    "系统通知已关闭。请调用 VDSSys.openNotificationSettings() 引导用户" +
                    "在系统设置中为本应用开启通知权限。"
                )
            }

            // 创建/更新 NotificationChannel（Android 8.0+）
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    channelId,
                    channelName,
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                nm.createNotificationChannel(channel)
            }

            val builder = NotificationCompat.Builder(context, channelId)
                .setContentTitle(title)
                .setContentText(content)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)

            nm.notify(notifId, builder.build())

            JSONObject().apply {
                put("success", true)
                put("notifId", notifId)
            }.toString()
        } catch (e: SecurityException) {
            // 捕获 SecurityException（POST_NOTIFICATIONS 被拒绝但未被 checkSelfPermission 捕获的边缘情况）
            buildErrorJson("发送通知被系统拒绝（SecurityException）：${e.message}。" +
                "请确认 POST_NOTIFICATIONS 权限已在 Manifest 声明并已获得用户授权。")
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "发送通知失败")
        }
    }

    /**
     * 取消指定 ID 的通知。
     *
     * @param notifId 通知 ID
     * @return JSON: {success, notifId}
     *
     * JS: VDSSys.cancelNotification(1001);
     */
    @JavascriptInterface
    fun cancelNotification(notifId: Int): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(notifId)
        return JSONObject().apply { put("success", true); put("notifId", notifId) }.toString()
    }

    /**
     * 取消所有通知。
     *
     * JS: VDSSys.cancelAllNotifications();
     */
    @JavascriptInterface
    fun cancelAllNotifications(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancelAll()
        return JSONObject().apply { put("success", true) }.toString()
    }

    /**
     * 检查是否允许发送通知。
     *
     * Android 13+ 会同时检查 POST_NOTIFICATIONS 运行时权限和系统通知开关。
     *
     * @return JSON: {success, enabled, reason}
     *   reason 字段说明：
     *     "ok"                  — 可以正常发送
     *     "permission_denied"   — Android 13+ POST_NOTIFICATIONS 权限未授予
     *     "notifications_off"   — 用户在系统设置中关闭了该 App 的通知
     *
     * JS 示例：
     *   var r = JSON.parse(VDSSys.areNotificationsEnabled());
     *   if (!r.enabled) {
     *     if (r.reason === "permission_denied") {
     *       // 需要运行时授权（仅宿主 Activity 能发起，JS 无法直接请求）
     *       VDSSys.openNotificationSettings();
     *     } else {
     *       VDSSys.openNotificationSettings();  // 引导用户去设置页开启
     *     }
     *   }
     */
    @JavascriptInterface
    fun areNotificationsEnabled(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        // Android 13+ POST_NOTIFICATIONS 运行时权限检查
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                context, "android.permission.POST_NOTIFICATIONS"
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                return JSONObject().apply {
                    put("success", true)
                    put("enabled", false)
                    put("reason",  "permission_denied")
                    put("hint",    "Android 13+ 需要 POST_NOTIFICATIONS 运行时权限，" +
                        "请在宿主 Activity 中通过 ActivityResultContracts.RequestPermission() 请求。")
                }.toString()
            }
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val enabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
            nm.areNotificationsEnabled() else true
        return JSONObject().apply {
            put("success", true)
            put("enabled", enabled)
            put("reason",  if (enabled) "ok" else "notifications_off")
        }.toString()
    }

    /**
     * 跳转到本应用的系统通知设置页面。
     *
     * 适用场景：
     *   - areNotificationsEnabled() 返回 enabled=false 时，引导用户去开启通知。
     *   - Android 13+ 运行时权限被拒绝后，引导用户在设置中手动授权。
     *
     * @return JSON: {success, error}
     *
     * JS: VDSSys.openNotificationSettings();
     */
    @JavascriptInterface
    fun openNotificationSettings(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            } else {
                // Android 7 及以下 fallback
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null))
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            JSONObject().apply { put("success", true) }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "打开通知设置失败")
        }
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 33. 系统其他
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 获取系统亮度（0-255）。
     *
     * @return JSON: {success, brightness, brightnessPercent, autoBrightness}
     *
     * JS: var r = JSON.parse(VDSSys.getScreenBrightness());
     */
    @JavascriptInterface
    fun getScreenBrightness(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val brightness = Settings.System.getInt(
                context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, -1)
            val autoMode = Settings.System.getInt(
                context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            JSONObject().apply {
                put("success",          true)
                put("brightness",       brightness)
                put("brightnessPercent", if (brightness >= 0) (brightness * 100 / 255) else -1)
                put("autoBrightness",   autoMode == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "获取亮度失败")
        }
    }

    /**
     * 获取 Android 系统版本和设备信息。
     *
     * @return JSON: {success, androidVersion, sdkInt, securityPatch, kernelVersion,
     *               buildNumber, codename, manufacturer, model, brand, hardware,
     *               fingerprint, cpuAbi, cpuAbis}
     *
     * JS: var sys = JSON.parse(VDSSys.getSystemInfo());
     */
    @JavascriptInterface
    fun getSystemInfo(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return JSONObject().apply {
            put("success",         true)
            put("androidVersion",  Build.VERSION.RELEASE)
            put("sdkInt",         Build.VERSION.SDK_INT)
            put("securityPatch",  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                Build.VERSION.SECURITY_PATCH else "")
            put("kernelVersion",  System.getProperty("os.version") ?: "")
            put("buildNumber",    Build.DISPLAY)
            put("codename",       Build.VERSION.CODENAME)
            put("manufacturer",   Build.MANUFACTURER)
            put("brand",          Build.BRAND)
            put("model",          Build.MODEL)
            put("hardware",       Build.HARDWARE)
            put("fingerprint",    Build.FINGERPRINT.take(60))
            put("cpuAbi",         Build.SUPPORTED_ABIS.firstOrNull() ?: "")
            put("cpuAbis",        JSONArray(Build.SUPPORTED_ABIS.toList()))
        }.toString()
    }

    /**
     * 打开系统设置页面。
     *
     * @param settingsAction 设置页常量：
     *   "wifi" / "bluetooth" / "location" / "display" / "sound" /
     *   "application" / "developer" / "accessibility" / "date" /
     *   "language" / "network" / "battery"
     * @return JSON: {success, action}
     *
     * JS: VDSSys.openSystemSettings("wifi");
     */
    @JavascriptInterface
    fun openSystemSettings(settingsAction: String = "main"): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val action = when (settingsAction.lowercase()) {
            "wifi"          -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth"     -> Settings.ACTION_BLUETOOTH_SETTINGS
            "location"      -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "display"       -> Settings.ACTION_DISPLAY_SETTINGS
            "sound"         -> Settings.ACTION_SOUND_SETTINGS
            "application"   -> Settings.ACTION_APPLICATION_SETTINGS
            "developer"     -> Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "date"          -> Settings.ACTION_DATE_SETTINGS
            "language"      -> Settings.ACTION_LOCALE_SETTINGS
            "network"       -> Settings.ACTION_WIRELESS_SETTINGS
            "battery"       -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1)
                Settings.ACTION_BATTERY_SAVER_SETTINGS else Settings.ACTION_SETTINGS
            else            -> Settings.ACTION_SETTINGS
        }
        return try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            JSONObject().apply { put("success", true); put("action", action) }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "打开设置失败")
        }
    }

    /**
     * 列出所有系统接口。
     *
     * JS: var apis = JSON.parse(VDSSys.listSystemApis());
     */
    @JavascriptInterface
    fun listSystemApis(): String {
        if (!isCallerTrusted()) return "[]"
        return JSONArray(listOf(
            "getBatteryInfo", "getScreenState",
            "getStorageInfo", "getMemoryInfo",
            "checkPermission", "checkPermissions", "openAppPermissionSettings",
            "sendNotification", "cancelNotification", "cancelAllNotifications",
            "areNotificationsEnabled", "openNotificationSettings",
            "getScreenBrightness", "getSystemInfo", "openSystemSettings",
            "listSystemApis"
        )).toString()
    }
}
