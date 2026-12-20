package com.example.mycompose.shell

object NativeWebResources {
    /** 具体加载失败原因；加载成功时为 null。 */
    val loadError: String? = try {
        System.loadLibrary("vdswebres")
        null
    } catch (t: Throwable) {
        "${t.javaClass.simpleName}: ${t.message}"
    }

    private val loaded: Boolean = loadError == null

    /** enabled() 的实际返回值；未加载时为 null。 */
    val enabledFlag: Boolean? = if (loaded) runCatching { enabled() }.getOrNull() else null

    /** enabled() 抛出的异常信息；未抛出时为 null。 */
    val enabledError: String? = if (loaded && enabledFlag == null) {
        runCatching { enabled() }.exceptionOrNull()?.let { "${it.javaClass.simpleName}: ${it.message}" }
    } else null

    /**
     * 逐个探测 JNI 方法是否都已注册。
     * 只要有一个方法缺失（例如 .so 与 Java 声明不同步），这里就会给出具体方法名，
     * 避免只看到笼统的“容器不可用”。
     */
    val apiError: String? = if (loaded) probeApi() else null

    private fun probeApi(): String? {
        val failures = mutableListOf<String>()
        runCatching { enabled() }.onFailure { failures += "enabled(${it.javaClass.simpleName})" }
        runCatching { entries() }.onFailure { failures += "entries(${it.javaClass.simpleName})" }
        runCatching { decrypt("__vds_api_probe__") }.onFailure { failures += "decrypt(${it.javaClass.simpleName})" }
        return failures.takeIf { it.isNotEmpty() }?.joinToString("; ")
    }

    fun isReady(): Boolean = loaded && enabledFlag == true && apiError == null

    /** 供错误弹窗展示的具体诊断信息。 */
    fun diagnostics(): String = buildString {
        append("loaded=").append(loaded)
        append(", enabled=").append(enabledFlag)
        loadError?.let { append(", loadError=").append(it) }
        enabledError?.let { append(", enabledError=").append(it) }
        apiError?.let { append(", apiError=").append(it) }
        append(", abis=").append(android.os.Build.SUPPORTED_ABIS.joinToString(","))
    }

    /** Resource keys and ciphertext remain inside libvdswebres.so. */
    external fun decrypt(path: String): ByteArray?
    external fun entries(): String
    external fun enabled(): Boolean
}
