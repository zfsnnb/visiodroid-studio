package com.zfsn.visiodroidstudio.ui.editor.database

import java.util.concurrent.TimeUnit

interface TerminableProcess {
    val isAlive: Boolean
    fun destroy()
    fun destroyForcibly()
    fun waitFor(timeout: Long, unit: TimeUnit): Boolean
}

object ProcessTermination {
    fun terminate(
        process: TerminableProcess,
        destroyTimeoutMs: Long,
        forceTimeoutMs: Long,
    ): Boolean {
        if (!process.isAlive) return true
        runCatching { process.destroy() }
        runCatching { process.waitFor(destroyTimeoutMs, TimeUnit.MILLISECONDS) }
        if (!process.isAlive) return true
        runCatching { process.destroyForcibly() }
        runCatching { process.waitFor(forceTimeoutMs, TimeUnit.MILLISECONDS) }
        return !process.isAlive
    }

    fun terminate(process: Process, destroyTimeoutMs: Long, forceTimeoutMs: Long): Boolean = terminate(
        process = object : TerminableProcess {
            override val isAlive: Boolean get() = process.isAlive
            override fun destroy() = process.destroy()
            override fun destroyForcibly() {
                process.destroyForcibly()
            }
            override fun waitFor(timeout: Long, unit: TimeUnit): Boolean = process.waitFor(timeout, unit)
        },
        destroyTimeoutMs = destroyTimeoutMs,
        forceTimeoutMs = forceTimeoutMs,
    )
}
