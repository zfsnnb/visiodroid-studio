package com.example.mycompose.shell

import android.webkit.JavascriptInterface
import org.json.JSONObject

class NativeModuleBridge(private val enabled: Boolean) {
    @Volatile private var currentUrl: String = ""
    @Volatile private var guardStarted: Boolean = false

    fun onPageUrl(url: String) {
        currentUrl = url
    }

    /**
     * 启动打包产物侧原生安全守护（幂等）：反调试/反注入/完整性守护线程。
     * 在 WebView 初始化后调用一次即可。
     */
    fun startSecurityGuard() {
        if (!enabled) return
        if (guardStarted) return
        guardStarted = true
        NativeModuleRuntime.startGuard()
    }

    /**
     * 控制 Root 检测开关（默认关闭，兼容 Root 用户）。
     * 由打包配置（rootDetect）决定；调试/注入检测始终开启。
     */
    fun setRootDetectionEnabled(enabled: Boolean) {
        if (!this.enabled) return
        NativeModuleRuntime.setDetectRootEnabled(enabled)
    }

    @JavascriptInterface
    fun call(request: String): String {
        if (!enabled) return error("NATIVE_MODULE_UNAVAILABLE", "原生桥接仅支持编译打包 APK")
        if (!currentUrl.startsWith("http://127.0.0.1")) return error("NATIVE_MODULE_ORIGIN_DENIED", "页面来源未获授权")
        if (request.toByteArray(Charsets.UTF_8).size > MAX_REQUEST_BYTES) return error("NATIVE_MODULE_REQUEST_TOO_LARGE", "请求超过 64 KiB")
        if (runCatching { JSONObject(request) }.isFailure) return error("NATIVE_MODULE_INVALID_REQUEST", "请求必须是 JSON 对象")
        // 调用时序护栏：防止攻击者绕过守护线程启动直接高频调用
        if (!guardStarted) return error("NATIVE_MODULE_GUARD_NOT_READY", "安全守护未就绪")
        return runCatching {
            val response = NativeModuleRuntime.call(request)
            require(response.toByteArray(Charsets.UTF_8).size <= MAX_RESPONSE_BYTES) { "响应超过 256 KiB" }
            JSONObject(response)
            response
        }.getOrElse { error("NATIVE_MODULE_CALL_FAILED", it.message ?: "原生模块调用失败") }
    }

    private fun error(code: String, message: String): String = JSONObject().apply {
        put("ok", false)
        put("error", JSONObject().apply {
            put("code", code)
            put("message", message)
        })
    }.toString()

    private companion object {
        const val MAX_REQUEST_BYTES = 64 * 1024
        const val MAX_RESPONSE_BYTES = 256 * 1024
    }
}

private object NativeModuleRuntime {
    private val loadFailure = runCatching { System.loadLibrary("vdsuser") }.exceptionOrNull()

    /**
     * 启动打包产物侧原生安全守护线程（幂等）。
     * 检测到调试/注入/完整性破坏后，后续原生调用返回安全拦截错误。
     */
    fun startGuard() {
        if (loadFailure != null) return
        runCatching { nativeStartGuard() }
    }

    /**
     * 控制打包产物侧 Root 检测开关（默认关闭，兼容 Root 用户）。
     */
    fun setDetectRootEnabled(enabled: Boolean) {
        if (loadFailure != null) return
        runCatching { nativeSetDetectRootEnabled(enabled) }
    }

    /** 原生完整性自检：true=未篡改。 */
    fun integritySelfCheck(): Boolean {
        if (loadFailure != null) return false
        return runCatching { nativeIntegritySelfCheck() }.getOrDefault(false)
    }

    /** 原生高危环境检测。 */
    fun threatDetected(): Boolean {
        if (loadFailure != null) return true
        return runCatching { nativeThreatDetected() }.getOrDefault(true)
    }

    fun call(request: String): String {
        check(loadFailure == null) { loadFailure?.message ?: "libvdsuser.so 无法加载" }
        if (!integritySelfCheck()) throw SecurityException("安全防护检测到风险环境")
        return callNative(request)
    }

    private external fun callNative(request: String): String
    private external fun nativeStartGuard()
    private external fun nativeSetDetectRootEnabled(enabled: Boolean)
    private external fun nativeIntegritySelfCheck(): Boolean
    private external fun nativeThreatDetected(): Boolean
}
