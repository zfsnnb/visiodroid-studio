package com.example.mycompose.shell

import android.content.Context
import android.content.Intent
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

class NodeServerHelper(private val context: Context, private val projectDir: File, private val preferredPort: Int = NodeProcess.DEFAULT_PORT, private val entryFile: String = "server.js") {
    var port: Int = preferredPort.coerceIn(1024, 65535)
        private set
    val baseUrl: String get() = "http://127.0.0.1:$port/"

    fun ensureServerReady(): Boolean {
        if (isReachable()) return true
        val abi = try {
            prepareRuntime()
        } catch (e: Exception) {
            val errorFile = File(context.filesDir, NodeProcess.NODE_ERROR_FILE)
            val bundledAbis = context.assets.list("node-runtime").orEmpty().filter { it.isNotBlank() }.joinToString().ifBlank { "无" }
            errorFile.writeText(
                "当前 APK 未包含此设备 ABI 的 Node.js runtime。\n" +
                    "设备 ABI：${android.os.Build.SUPPORTED_ABIS.joinToString()}\n" +
                    "APK 内 ABI：$bundledAbis\n" +
                    "解决方式：回到 VisioDroidStudio > 编译环境，补齐 Node.js runtime ABI 后重新打包。\n\n" +
                    e.stackTraceToString()
            )
            return false
        }
        if (isReachable()) return true
        stopServer()
        clearPreviousError()
        port = findAvailablePort()
        context.startService(Intent(context, NodeProcess::class.java).apply {
            putExtra(NodeProcess.EXTRA_PORT, port)
            putExtra(NodeProcess.EXTRA_PROJECT_PATH, projectDir.absolutePath)
            putExtra(NodeProcess.EXTRA_ENTRY_FILE, entryFile)
            putExtra(NodeProcess.EXTRA_ABI, abi)
        })
        return waitUntilReady()
    }

    fun stopServer() {
        runCatching { context.stopService(Intent(context, NodeProcess::class.java)) }
    }

    fun startupErrorText(): String = buildString {
        append(errorText().orEmpty().ifBlank { "Node.js server did not become ready on $baseUrl." })
        val log = runtimeLogText()
        if (log.isNotBlank()) {
            appendLine()
            appendLine()
            appendLine("---- Runtime Log ----")
            append(log)
        }
    }

    private fun prepareRuntime(): String {
        val target = File(context.filesDir, "node-runtime")
        val abi = selectPackagedNodeAbi()
        val ready = File(target, ".vds-node-runtime-ready")
        if (ready.isFile && ready.readText() == abi) return abi
        if (target.exists()) target.deleteRecursively()
        target.mkdirs()
        copyAssetDir("node-runtime/$abi", target)
        ready.writeText(abi)
        return abi
    }

    private fun selectPackagedNodeAbi(): String {
        val packaged = context.assets.list("node-runtime").orEmpty().toSet()
        return android.os.Build.SUPPORTED_ABIS.firstOrNull { it in packaged }
            ?: error("APK 内 Node.js runtime ABI 与设备不兼容：${packaged.joinToString().ifBlank { "无" }}")
    }

    private fun copyAssetDir(assetPath: String, target: File) {
        val children = context.assets.list(assetPath).orEmpty()
        if (children.isEmpty()) {
            target.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input -> target.outputStream().use { input.copyTo(it) } }
            return
        }
        target.mkdirs()
        children.forEach { child -> copyAssetDir("$assetPath/$child", File(target, child)) }
    }

    private fun waitUntilReady(timeoutMs: Long = 8_000L, intervalMs: Long = 250L): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (isReachable()) return true
            if (errorText() != null) return false
            Thread.sleep(intervalMs)
        }
        return isReachable()
    }

    private fun isReachable(): Boolean = runCatching {
        Socket().use { socket -> socket.connect(InetSocketAddress("127.0.0.1", port), 300) }
        true
    }.getOrDefault(false)

    private fun errorText(): String? = runCatching { File(context.filesDir, NodeProcess.NODE_ERROR_FILE).takeIf { it.isFile && it.length() > 0L }?.readText() }.getOrNull()
    private fun runtimeLogText(): String = runCatching { File(context.filesDir, NodeProcess.NODE_LOG_FILE).takeIf { it.isFile }?.readText().orEmpty() }.getOrDefault("")
    private fun clearPreviousError() {
        runCatching { File(context.filesDir, NodeProcess.NODE_ERROR_FILE).delete() }
        runCatching { File(context.filesDir, NodeProcess.NODE_LOG_FILE).writeText("") }
    }
    private fun findAvailablePort(): Int {
        for (candidate in preferredPort.coerceIn(1024, 65535)..(preferredPort.coerceIn(1024, 65535) + 79).coerceAtMost(65535)) {
            if (runCatching { ServerSocket(candidate).use { true } }.getOrDefault(false)) return candidate
        }
        return preferredPort.coerceIn(1024, 65535)
    }
}
