package com.zfsn.visiodroidstudio.ui.editor.database

internal object PhpAcquireCompletion {
    fun isSuccessful(
        request: PhpAcquireRequest,
        ready: Boolean,
        ensureCurrent: () -> Unit,
    ): Boolean {
        if (request.cancelled || !ready) return false
        ensureCurrent()
        return !request.cancelled
    }
}
