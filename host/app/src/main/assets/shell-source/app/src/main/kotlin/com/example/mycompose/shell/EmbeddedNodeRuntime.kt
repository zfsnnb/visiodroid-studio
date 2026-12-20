package com.example.mycompose.shell

object EmbeddedNodeRuntime {
    private val loadFailure: Throwable?

    init {
        loadFailure = runCatching { System.loadLibrary("vdsnode") }.exceptionOrNull()
    }

    fun start(libnodePath: String, entryPath: String, workDir: String, port: Int, host: String, stdoutFd: Int, stderrFd: Int): Int {
        check(loadFailure == null) {
            "Embedded Node JNI wrapper failed to load for ${android.os.Build.SUPPORTED_ABIS.joinToString()}: " +
                loadFailure?.let { it.message ?: it.javaClass.name }.orEmpty()
        }
        return startNode(libnodePath, entryPath, workDir, port.toString(), host, stdoutFd, stderrFd)
    }

    fun lastError(): String = runCatching { lastNativeError() }.getOrDefault("")

    private external fun startNode(libnodePath: String, entryPath: String, workDir: String, port: String, host: String, stdoutFd: Int, stderrFd: Int): Int
    private external fun lastNativeError(): String
}
