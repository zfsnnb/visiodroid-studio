package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewCacheClearBarrierTest {
    @Test
    fun completionWaitsForJavascriptAndCookieCallbacksExactlyOnce() {
        var completions = 0
        val barrier = PreviewCacheClearBarrier { completions++ }

        barrier.javascriptCompleted()
        assertEquals(0, completions)
        barrier.cookieCompleted()
        barrier.cookieCompleted()
        barrier.javascriptCompleted()

        assertEquals(1, completions)
    }

    @Test
    fun callbackOrderDoesNotChangeCompletionBoundary() {
        val events = mutableListOf<String>()
        val barrier = PreviewCacheClearBarrier { events += "complete" }

        barrier.cookieCompleted()
        events += "cookie"
        barrier.javascriptCompleted()
        events += "javascript"

        assertEquals(listOf("cookie", "complete", "javascript"), events)
    }

    @Test
    fun staleCallbacksCannotAdvanceConsecutiveCacheClearOperation() {
        val state = PreviewCacheClearOperationState()
        val first = state.begin(webViewGeneration = 1, previewIdentity = "preview-a", loadKey = 7)
        val second = state.begin(webViewGeneration = 1, previewIdentity = "preview-a", loadKey = 7)

        assertNull(state.javascriptCompleted(first.token, "ok"))
        assertNull(state.cookieCompleted(first.token))
        assertNull(state.javascriptCompleted(second.token, "ok"))

        val completion = state.cookieCompleted(second.token)
        assertEquals(second, completion?.operation)
        assertTrue(completion?.success == true)
    }

    @Test
    fun callbackRequiresOriginalWebViewPreviewAndLoadIdentity() {
        val state = PreviewCacheClearOperationState()
        val operation = state.begin(webViewGeneration = 3, previewIdentity = "preview-a", loadKey = 9)

        assertFalse(state.owns(operation.token, 4, "preview-a", 9))
        assertFalse(state.owns(operation.token, 3, "preview-b", 9))
        assertFalse(state.owns(operation.token, 3, "preview-a", 10))
        assertTrue(state.owns(operation.token, 3, "preview-a", 9))
    }

    @Test
    fun timeoutCompletesOnceAndRequestsWebViewRebuild() {
        val state = PreviewCacheClearOperationState()
        val operation = state.begin(webViewGeneration = 5, previewIdentity = "preview-a", loadKey = 12)

        val completion = state.timeout(operation.token)

        assertEquals(operation, completion?.operation)
        assertFalse(completion?.success == true)
        assertTrue(completion?.rebuildWebView == true)
        assertNull(state.timeout(operation.token))
        assertNull(state.cookieCompleted(operation.token))
    }
}
