package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewSecurityTest {
    private val localOrigin = PreviewOrigin("http", "127.0.0.1", 8080)
    private val appAssetsOrigin = PreviewOrigin("https", "appassets.androidplatform.net", 443)

    @Test
    fun trustedOriginsRequireExactSchemeHostAndPort() {
        assertTrue(parsePreviewOrigin("http://127.0.0.1:8080/page") == localOrigin)
        assertTrue(parsePreviewOrigin("https://appassets.androidplatform.net/assets/index.html") == appAssetsOrigin)
        assertFalse(parsePreviewOrigin("http://127.0.0.1.evil:8080/page") == localOrigin)
        assertFalse(parsePreviewOrigin("http://127.0.0.1:9090/page") == localOrigin)
        assertNull(parsePreviewOrigin("javascript:alert(1)"))
        val allowed = buildPreviewAllowedOrigins(8080)
        assertTrue(PreviewOrigin("http", "localhost", 8080) in allowed)
        assertTrue(appAssetsOrigin in allowed)
        assertFalse(PreviewOrigin("http", "127.0.0.1", 8081) in allowed)
    }

    @Test
    fun trustedTopLevelUrlRejectsLookalikeAndRemoteHosts() {
        assertTrue(isTrustedPreviewTopLevelUrl("http://127.0.0.1:8080/page"))
        assertTrue(isTrustedPreviewTopLevelUrl("http://localhost:8080/page"))
        assertTrue(isTrustedPreviewTopLevelUrl("https://127.0.0.1:8443/page"))
        assertTrue(isTrustedPreviewTopLevelUrl("https://appassets.androidplatform.net/assets/index.html"))
        assertFalse(isTrustedPreviewTopLevelUrl("http://127.0.0.1.evil:8080/page"))
        assertFalse(isTrustedPreviewTopLevelUrl("http://example.com/"))
        assertFalse(isTrustedPreviewTopLevelUrl("javascript:alert(1)"))
    }

    @Test
    fun sameOriginComparisonIncludesNormalizedPort() {
        assertTrue(hasSamePreviewOrigin("http://127.0.0.1:8080/a", "http://127.0.0.1:8080/b"))
        assertFalse(hasSamePreviewOrigin("http://127.0.0.1:8080/a", "http://127.0.0.1:8081/b"))
        assertFalse(hasSamePreviewOrigin("http://127.0.0.1.evil:8080/a", "http://127.0.0.1:8080/b"))
    }
}
