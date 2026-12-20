package com.zfsn.visiodroidstudio.ui.editor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * AndroidBridgeSensor — 传感器 / 位置 / 运动 原生能力扩展
 *
 * 挂载方式：
 *   webView.addJavascriptInterface(AndroidBridgeSensor(ctx, webView, projectDir), "VDSSensor")
 *
 * JS 调用示例：
 *   var s = JSON.parse(VDSSensor.getSensorList());
 *   VDSSensor.startAccelerometer("onAccel", 100);
 *   VDSSensor.stopAccelerometer();
 *   var loc = JSON.parse(VDSSensor.getLastKnownLocation());
 *
 * ⚠ 所有方法均校验来源为 http://127.0.0.1 或 https://127.0.0.1。
 */
class AndroidBridgeSensor(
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

    private val sensorManager by lazy { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }

    // 传感器监听器存储
    private val listeners = ConcurrentHashMap<String, SensorEventListener>()

    // ══════════════════════════════════════════════════════════════════════════
    // 22. 传感器列表 / 查询
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 获取设备上所有可用传感器的列表。
     *
     * @return JSON: {success, count, sensors: [{name, type, vendor, version, maxRange, resolution, power}]}
     *
     * JS: var s = JSON.parse(VDSSensor.getSensorList());
     *     console.log("传感器数量:", s.count);
     *     s.sensors.forEach(s => console.log(s.name, s.type));
     */
    @JavascriptInterface
    fun getSensorList(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val list = sensorManager.getSensorList(Sensor.TYPE_ALL)
            val arr = JSONArray()
            list.forEach { sensor ->
                arr.put(JSONObject().apply {
                    put("name",       sensor.name)
                    put("type",       sensor.type)
                    put("vendor",     sensor.vendor)
                    put("version",    sensor.version)
                    put("maxRange",   sensor.maximumRange)
                    put("resolution", sensor.resolution)
                    put("power",      sensor.power)
                    put("minDelay",   sensor.minDelay)
                })
            }
            JSONObject().apply {
                put("success", true)
                put("count", list.size)
                put("sensors", arr)
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "获取传感器列表失败")
        }
    }

    /**
     * 检查设备是否支持指定类型的传感器。
     *
     * @param sensorType 传感器类型常量（如 1=加速度计, 2=磁场, 4=陀螺仪, 5=光线, 8=距离）
     * @return JSON: {success, available, sensorName}
     *
     * JS: var r = JSON.parse(VDSSensor.hasSensor(1)); // 检查加速度计
     */
    @JavascriptInterface
    fun hasSensor(sensorType: Int): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val sensor = sensorManager.getDefaultSensor(sensorType)
        return JSONObject().apply {
            put("success", true)
            put("available", sensor != null)
            put("sensorName", sensor?.name ?: "")
            put("sensorType", sensorType)
        }.toString()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 23. 加速度计
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 开始监听加速度计，数据变化时触发 JS 回调。
     *
     * @param callbackFn  JS 函数名，参数为 {x, y, z, accuracy, timestamp}
     * @param intervalMs  采样间隔毫秒（近似值，实际取决于硬件），默认 100ms
     * @return JSON: {success, error}
     *
     * JS: VDSSensor.startAccelerometer("onAccel", 100);
     *     function onAccel(jsonStr) {
     *       var d = JSON.parse(jsonStr);
     *       console.log("加速度 x=", d.x, "y=", d.y, "z=", d.z);
     *     }
     */
    @JavascriptInterface
    fun startAccelerometer(callbackFn: String, intervalMs: Int = 100): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ?: return buildErrorJson("设备不支持加速度计")
        stopSensor("accelerometer")
        val delay = when {
            intervalMs <= 20  -> SensorManager.SENSOR_DELAY_FASTEST
            intervalMs <= 60  -> SensorManager.SENSOR_DELAY_GAME
            intervalMs <= 200 -> SensorManager.SENSOR_DELAY_UI
            else              -> SensorManager.SENSOR_DELAY_NORMAL
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val json = JSONObject().apply {
                    put("x",         event.values[0])
                    put("y",         event.values[1])
                    put("z",         event.values[2])
                    put("accuracy",  event.accuracy)
                    put("timestamp", event.timestamp)
                }.toString()
                evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
            }
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
        }
        listeners["accelerometer"] = listener
        sensorManager.registerListener(listener, sensor, delay)
        return JSONObject().apply { put("success", true) }.toString()
    }

    /**
     * 停止加速度计监听，释放资源。
     *
     * JS: VDSSensor.stopAccelerometer();
     */
    @JavascriptInterface
    fun stopAccelerometer(): Boolean {
        if (!isCallerTrusted()) return false
        return stopSensor("accelerometer")
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 24. 陀螺仪
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 开始监听陀螺仪（角速度）。
     *
     * @param callbackFn JS 函数名，参数为 {x, y, z, timestamp}（单位：rad/s）
     * @param intervalMs 采样间隔毫秒，默认 100
     * @return JSON: {success, error}
     *
     * JS: VDSSensor.startGyroscope("onGyro", 50);
     */
    @JavascriptInterface
    fun startGyroscope(callbackFn: String, intervalMs: Int = 100): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
            ?: return buildErrorJson("设备不支持陀螺仪")
        stopSensor("gyroscope")
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val json = JSONObject().apply {
                    put("x", event.values[0])
                    put("y", event.values[1])
                    put("z", event.values[2])
                    put("timestamp", event.timestamp)
                }.toString()
                evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
            }
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
        }
        listeners["gyroscope"] = listener
        sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        return JSONObject().apply { put("success", true) }.toString()
    }

    /**
     * 停止陀螺仪监听。
     *
     * JS: VDSSensor.stopGyroscope();
     */
    @JavascriptInterface
    fun stopGyroscope(): Boolean {
        if (!isCallerTrusted()) return false
        return stopSensor("gyroscope")
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 25. 光线传感器 / 距离传感器
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 读取当前环境光强度（单位：lux）。
     * 读取一次后自动停止监听。
     *
     * @param callbackFn JS 回调函数名，参数为 {lux, accuracy}
     * @return JSON: {success, error}
     *
     * JS: VDSSensor.getLightLevel("onLight");
     *     function onLight(jsonStr) { var d = JSON.parse(jsonStr); console.log("lux:", d.lux); }
     */
    @JavascriptInterface
    fun getLightLevel(callbackFn: String): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)
            ?: return buildErrorJson("设备不支持光线传感器")
        val fired = AtomicBoolean(false)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (!fired.compareAndSet(false, true)) return
                sensorManager.unregisterListener(this)
                val json = JSONObject().apply {
                    put("success",  true)
                    put("lux",      event.values[0])
                    put("accuracy", event.accuracy)
                }.toString()
                evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
            }
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
        }
        sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        return JSONObject().apply { put("success", true) }.toString()
    }

    /**
     * 读取距离传感器当前值（通常用于检测是否贴近耳朵）。
     * 读取一次后自动停止监听。
     *
     * @param callbackFn JS 回调，参数为 {distance, near, maxRange}
     * @return JSON: {success, error}
     *
     * JS: VDSSensor.getProximity("onProx");
     */
    @JavascriptInterface
    fun getProximity(callbackFn: String): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
            ?: return buildErrorJson("设备不支持距离传感器")
        val fired = AtomicBoolean(false)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (!fired.compareAndSet(false, true)) return
                sensorManager.unregisterListener(this)
                val distance = event.values[0]
                val maxRange = sensor.maximumRange
                val json = JSONObject().apply {
                    put("success",  true)
                    put("distance", distance)
                    put("near",     distance < maxRange)
                    put("maxRange", maxRange)
                }.toString()
                evalJs(buildCallback(callbackFn, JSONObject.quote(json)))
            }
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
        }
        sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        return JSONObject().apply { put("success", true) }.toString()
    }

    // ══════════════════════════════════════════════════════════════════════════
    // 26. 位置 / GPS
    // ══════════════════════════════════════════════════════════════════════════

    /**
     * 获取设备最后已知位置（不需要权限的缓存位置，精度较低）。
     * 注意：Android 10+ 访问精确位置需要 ACCESS_FINE_LOCATION 权限。
     *
     * @return JSON: {success, latitude, longitude, accuracy, altitude, provider, time, error}
     *
     * JS: var loc = JSON.parse(VDSSensor.getLastKnownLocation());
     *     console.log("纬度:", loc.latitude, "经度:", loc.longitude);
     */
    @JavascriptInterface
    fun getLastKnownLocation(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            var best: Location? = null
            for (p in providers) {
                try {
                    val loc = lm.getLastKnownLocation(p) ?: continue
                    if (best == null || loc.accuracy < best.accuracy) best = loc
                } catch (_: SecurityException) {}
            }
            if (best == null) {
                return buildErrorJson("无可用位置缓存，请确保已授予位置权限且曾使用过位置服务")
            }
            JSONObject().apply {
                put("success",   true)
                put("latitude",  best.latitude)
                put("longitude", best.longitude)
                put("accuracy",  best.accuracy)
                put("altitude",  best.altitude)
                put("speed",     best.speed)
                put("bearing",   best.bearing)
                put("provider",  best.provider ?: "")
                put("time",      best.time)
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "获取位置失败")
        }
    }

    /**
     * 检查 GPS 和网络定位是否已启用。
     *
     * @return JSON: {success, gpsEnabled, networkEnabled, anyEnabled}
     *
     * JS: var r = JSON.parse(VDSSensor.getLocationStatus());
     */
    @JavascriptInterface
    fun getLocationStatus(): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val gps = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
            val net = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            JSONObject().apply {
                put("success",        true)
                put("gpsEnabled",     gps)
                put("networkEnabled", net)
                put("anyEnabled",     gps || net)
            }.toString()
        } catch (e: Exception) {
            buildErrorJson(e.message ?: "获取定位状态失败")
        }
    }

    /**
     * 计算两个地理坐标之间的距离（米）。
     *
     * @param lat1 起点纬度
     * @param lon1 起点经度
     * @param lat2 终点纬度
     * @param lon2 终点经度
     * @return JSON: {success, distanceMeters, distanceKm}
     *
     * JS: var r = JSON.parse(VDSSensor.calcDistance(39.9042, 116.4074, 31.2304, 121.4737));
     *     console.log("北京→上海:", r.distanceKm.toFixed(1), "km");
     */
    @JavascriptInterface
    fun calcDistance(lat1: Double, lon1: Double, lat2: Double, lon2: Double): String {
        if (!isCallerTrusted()) return buildErrorJson("来源校验失败")
        val results = FloatArray(1)
        Location.distanceBetween(lat1, lon1, lat2, lon2, results)
        val meters = results[0].toDouble()
        return JSONObject().apply {
            put("success",       true)
            put("distanceMeters", meters)
            put("distanceKm",    meters / 1000.0)
        }.toString()
    }

    // ── 内部工具：停止指定传感器监听 ─────────────────────────────────────────
    private fun stopSensor(key: String): Boolean {
        val listener = listeners.remove(key) ?: return false
        sensorManager.unregisterListener(listener)
        return true
    }

    /**
     * 停止所有传感器监听（应在 onDestroy 时调用）。
     *
     * Kotlin: bridge.stopAllSensors()
     */
    fun stopAllSensors() {
        listeners.values.forEach { sensorManager.unregisterListener(it) }
        listeners.clear()
    }

    /**
     * 列出所有传感器接口。
     *
     * JS: var apis = JSON.parse(VDSSensor.listSensorApis());
     */
    @JavascriptInterface
    fun listSensorApis(): String {
        if (!isCallerTrusted()) return "[]"
        return JSONArray(listOf(
            "getSensorList", "hasSensor",
            "startAccelerometer", "stopAccelerometer",
            "startGyroscope", "stopGyroscope",
            "getLightLevel", "getProximity",
            "getLastKnownLocation", "getLocationStatus", "calcDistance",
            "listSensorApis"
        )).toString()
    }
}
