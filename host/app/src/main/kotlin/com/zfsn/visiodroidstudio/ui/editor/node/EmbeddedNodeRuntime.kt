package com.zfsn.visiodroidstudio.ui.editor.node

object EmbeddedNodeRuntime {
    @Volatile
    private var wrapperLoaded = false

    @Synchronized
    private fun ensureLoaded() {
        if (wrapperLoaded) return
        System.loadLibrary("vds_node_embed")
        wrapperLoaded = true
    }

    fun start(
        libnodePath: String,
        entryPath: String,
        workDir: String,
        port: Int,
        host: String,
        nodeEnv: String,
        stdoutFd: Int,
        stderrFd: Int
    ): Int {
        ensureLoaded()
        return startNode(libnodePath, entryPath, workDir, port.toString(), host, nodeEnv, stdoutFd, stderrFd)
    }

    fun lastError(): String = runCatching {
        ensureLoaded()
        lastNativeError()
    }.getOrDefault("")

    fun loadDependency(path: String): String = runCatching { System.load(path) }.exceptionOrNull()?.message.orEmpty()

    private external fun startNode(
        libnodePath: String,
        entryPath: String,
        workDir: String,
        port: String,
        host: String,
        nodeEnv: String,
        stdoutFd: Int,
        stderrFd: Int
    ): Int

    private external fun lastNativeError(): String
}
