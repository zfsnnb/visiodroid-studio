package com.zfsn.visiodroidstudio.terminal

class TerminalServiceAvailabilityState {
    var active: Boolean = false
        private set
    var destroyed: Boolean = false
        private set
    var environmentQuiesced: Boolean = false
        private set

    val available: Boolean get() = active && !destroyed && !environmentQuiesced

    fun markActive() {
        check(!destroyed) { "Terminal session service has been destroyed" }
        check(!environmentQuiesced) { "Terminal environment is quiesced" }
        active = true
    }

    fun markInactive() { active = false }

    fun quiesce() {
        check(!destroyed) { "Terminal session service has been destroyed" }
        active = false
        environmentQuiesced = true
    }

    fun resume() {
        check(!destroyed) { "Terminal session service has been destroyed" }
        environmentQuiesced = false
        active = false
    }

    fun destroy() {
        active = false
        environmentQuiesced = false
        destroyed = true
    }
}
