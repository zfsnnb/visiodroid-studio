package com.zfsn.visiodroidstudio.ui.editor.database

internal object CancellableReadinessWait {
    fun await(
        timeoutMs: Long,
        intervalMs: Long,
        ensureCurrent: () -> Unit,
        canContinue: () -> Boolean = { true },
        isReady: () -> Boolean,
    ): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            ensureCurrent()
            if (isReady()) return true
            if (!canContinue()) return false
            if (intervalMs > 0L) Thread.sleep(intervalMs)
        }
        ensureCurrent()
        return isReady()
    }
}
