package com.zfsn.visiodroidstudio.ui.editor.php

internal object ReadinessWaiter {
    fun waitUntil(
        timeoutMs: Long,
        intervalMs: Long,
        shouldContinue: () -> Boolean = { true },
        probe: () -> Boolean,
        failed: () -> Boolean = { false },
    ): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (shouldContinue() && System.currentTimeMillis() < deadline) {
            if (probe()) return true
            if (failed() || !shouldContinue()) return false
            Thread.sleep(intervalMs)
        }
        return shouldContinue() && probe()
    }
}
