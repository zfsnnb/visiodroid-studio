package com.zfsn.visiodroidstudio.ui.editor

import java.net.URI
import java.util.Locale

data class PreviewOrigin(
    val scheme: String,
    val host: String,
    val port: Int
)

fun buildPreviewAllowedOrigins(vararg localPorts: Int): Set<PreviewOrigin> = mutableSetOf<PreviewOrigin>().apply {
    localPorts.filter { it in 1..65535 }.forEach { port ->
        add(PreviewOrigin("http", "127.0.0.1", port))
        add(PreviewOrigin("http", "localhost", port))
    }
    add(PreviewOrigin("https", "appassets.androidplatform.net", 443))
}

fun parsePreviewOrigin(url: String?): PreviewOrigin? = runCatching {
    if (url.isNullOrBlank()) return null
    val uri = URI(url)
    if (uri.isOpaque || uri.rawUserInfo != null) return null
    val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
    if (scheme != "http" && scheme != "https") return null
    val host = uri.host?.lowercase(Locale.ROOT)?.takeIf(String::isNotBlank) ?: return null
    val port = when {
        uri.port >= 0 -> uri.port
        scheme == "http" -> 80
        else -> 443
    }
    PreviewOrigin(scheme, host, port)
}.getOrNull()

fun hasSamePreviewOrigin(left: String?, right: String?): Boolean {
    val leftOrigin = parsePreviewOrigin(left) ?: return false
    return leftOrigin == parsePreviewOrigin(right)
}

fun isTrustedPreviewTopLevelUrl(url: String?): Boolean {
    val origin = parsePreviewOrigin(url) ?: return false
    return when {
        (origin.scheme == "http" || origin.scheme == "https") &&
            (origin.host == "127.0.0.1" || origin.host == "localhost") -> true
        origin.scheme == "https" && origin.host == "appassets.androidplatform.net" && origin.port == 443 -> true
        else -> false
    }
}
