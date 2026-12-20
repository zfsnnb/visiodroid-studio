package com.zfsn.visiodroidstudio.terminal

class TerminalServiceRestartPolicy {
    var active: Boolean = false
        private set

    fun markActive(active: Boolean) {
        this.active = active
    }

    fun startMode(sticky: Int, notSticky: Int): Int = if (active) sticky else notSticky

    fun retryInitialization(
        initialize: () -> Boolean,
        refreshRestartPolicy: () -> Unit,
        reportRefreshFailure: (Throwable) -> Unit,
    ): Boolean {
        active = initialize()
        if (!active) return false
        try {
            refreshRestartPolicy()
        } catch (failure: Exception) {
            reportRefreshFailure(failure)
        }
        return true
    }
}
