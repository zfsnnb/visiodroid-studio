package com.zfsn.visiodroidstudio.ui.editor.php

internal object PhpStartupTransaction {
    fun run(
        shouldContinue: () -> Boolean,
        prepareRuntime: () -> Unit,
        prepareRuntimeCancellable: (((() -> Boolean) -> Unit))? = null,
        prepareIni: () -> Unit,
        stopPrevious: () -> Boolean,
        dispatch: () -> Unit,
        awaitReady: () -> Boolean,
        cancelDispatched: () -> Unit,
        rollbackPrevious: () -> Unit = {},
    ): Boolean {
        var dispatched = false
        var previousStopped = false
        var ready = false
        try {
            if (!shouldContinue()) return false
            if (prepareRuntimeCancellable != null) prepareRuntimeCancellable(shouldContinue) else prepareRuntime()
            if (!shouldContinue()) return false
            prepareIni()
            if (!shouldContinue()) return false
            if (!stopPrevious()) return false
            previousStopped = true
            if (!shouldContinue()) return false
            dispatch()
            dispatched = true
            if (!shouldContinue()) return false
            ready = awaitReady() && shouldContinue()
            return ready
        } finally {
            if (dispatched && !ready) cancelDispatched()
            if (previousStopped && !ready) rollbackPrevious()
        }
    }
}
