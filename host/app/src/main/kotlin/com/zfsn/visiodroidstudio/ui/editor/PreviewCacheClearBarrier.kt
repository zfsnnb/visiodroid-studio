package com.zfsn.visiodroidstudio.ui.editor

class PreviewCacheClearBarrier(private val onComplete: () -> Unit) {
    private var javascriptDone = false
    private var cookieDone = false
    private var completed = false

    @Synchronized
    fun javascriptCompleted() {
        javascriptDone = true
        completeIfReady()
    }

    @Synchronized
    fun cookieCompleted() {
        cookieDone = true
        completeIfReady()
    }

    private fun completeIfReady() {
        if (!completed && javascriptDone && cookieDone) {
            completed = true
            onComplete()
        }
    }
}

data class PreviewCacheClearOperation(
    val token: Long,
    val webViewGeneration: Int,
    val previewIdentity: Any,
    val loadKey: Int,
)

data class PreviewCacheClearCompletion(
    val operation: PreviewCacheClearOperation,
    val success: Boolean,
    val rebuildWebView: Boolean,
)

class PreviewCacheClearOperationState {
    private var nextToken = 0L
    private var active: PreviewCacheClearOperation? = null
    private var javascriptSuccess: Boolean? = null
    private var cookieDone = false

    @Synchronized
    fun begin(webViewGeneration: Int, previewIdentity: Any, loadKey: Int): PreviewCacheClearOperation {
        javascriptSuccess = null
        cookieDone = false
        return PreviewCacheClearOperation(++nextToken, webViewGeneration, previewIdentity, loadKey).also {
            active = it
        }
    }

    @Synchronized
    fun owns(token: Long, webViewGeneration: Int, previewIdentity: Any, loadKey: Int): Boolean =
        active == PreviewCacheClearOperation(token, webViewGeneration, previewIdentity, loadKey)

    @Synchronized
    fun javascriptCompleted(token: Long, result: String): PreviewCacheClearCompletion? {
        if (active?.token != token || javascriptSuccess != null) return null
        javascriptSuccess = result == "ok"
        return completeIfReady()
    }

    @Synchronized
    fun cookieCompleted(token: Long): PreviewCacheClearCompletion? {
        if (active?.token != token || cookieDone) return null
        cookieDone = true
        return completeIfReady()
    }

    @Synchronized
    fun timeout(token: Long): PreviewCacheClearCompletion? {
        val operation = active?.takeIf { it.token == token } ?: return null
        active = null
        return PreviewCacheClearCompletion(operation, success = false, rebuildWebView = true)
    }

    private fun completeIfReady(): PreviewCacheClearCompletion? {
        val operation = active ?: return null
        val jsSuccess = javascriptSuccess ?: return null
        if (!cookieDone) return null
        active = null
        return PreviewCacheClearCompletion(operation, success = jsSuccess, rebuildWebView = true)
    }
}
