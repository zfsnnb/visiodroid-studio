package com.zfsn.visiodroidstudio.terminal

import java.net.IDN
import java.net.URI

class TerminalRootfsSource private constructor(
    val url: String,
    val sha256: String,
    val expectedSize: Long,
    val maxSize: Long,
    val version: String,
    val trustedDefault: Boolean,
    val trustedRedirectHosts: Set<String>,
) {
    companion object {
        const val SETTINGS_KEY = "terminal_rootfs_source_v1"
        const val DEFAULT_URL = "https://github.com/Xed-Editor/Karbon-PackagesX/releases/download/ubuntu/ubuntu-base-24.04.3-base-arm64.tar.gz"
        const val DEFAULT_SHA256 = "7b2dced6dd56ad5e4a813fa25c8de307b655fdabc6ea9213175a92c48dabb048"
        const val DEFAULT_VERSION = "ubuntu-base-24.04.3-arm64"
        const val DEFAULT_SIZE = 29_865_086L
        const val DEFAULT_MAX_SIZE = 64L * 1024 * 1024
        const val MIN_EXPECTED_SIZE = 1L * 1024 * 1024
        const val ABSOLUTE_MAX_SIZE = 2L * 1024 * 1024 * 1024

        private val DEFAULT_REDIRECT_HOSTS = setOf(
            "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com",
        )

        val DEFAULT = TerminalRootfsSource(
            DEFAULT_URL, DEFAULT_SHA256, DEFAULT_SIZE, DEFAULT_MAX_SIZE, DEFAULT_VERSION, true, DEFAULT_REDIRECT_HOSTS,
        )

        fun custom(url: String, sha256: String, expectedSize: Long, maxSize: Long, version: String): TerminalRootfsSource {
            val normalizedUrl = url.trim()
            val uri = runCatching { URI(normalizedUrl) }.getOrElse { throw IllegalArgumentException("RootFS URL is invalid") }
            require(uri.scheme.equals("https", ignoreCase = true)) { "RootFS URL must use HTTPS" }
            require(uri.rawUserInfo == null && uri.rawFragment == null) { "RootFS URL contains forbidden components" }
            val host = uri.host?.trimEnd('.') ?: throw IllegalArgumentException("RootFS URL requires a host")
            require(host.contains('.') && host.length <= 253) { "RootFS URL requires a public domain" }
            require(!host.equals("localhost", true) && !isIpLiteral(host)) { "RootFS URL requires a public domain" }
            val asciiHost = IDN.toASCII(host).lowercase()
            require(NON_PUBLIC_SUFFIXES.none(asciiHost::endsWith)) { "RootFS URL requires a public domain" }
            require(asciiHost.split('.').all { it.isNotEmpty() && it.length <= 63 && it.first() != '-' && it.last() != '-' }) {
                "RootFS URL host is invalid"
            }
            require(SHA256.matches(sha256)) { "RootFS SHA-256 must contain 64 hexadecimal characters" }
            require(expectedSize in MIN_EXPECTED_SIZE..ABSOLUTE_MAX_SIZE) { "RootFS expected size is invalid" }
            require(maxSize in expectedSize..ABSOLUTE_MAX_SIZE) { "RootFS maximum size is invalid" }
            require(VERSION.matches(version)) { "RootFS version is invalid" }
            return TerminalRootfsSource(normalizedUrl, sha256.lowercase(), expectedSize, maxSize, version, false, emptySet())
        }

        internal fun trustedForTest(url: String, sha256: String, expectedSize: Long, maxSize: Long, version: String) =
            TerminalRootfsSource(url, sha256, expectedSize, maxSize, version, true, DEFAULT_REDIRECT_HOSTS)

        internal fun validateRedirectUrl(url: String): URI {
            val uri = runCatching { URI(url) }.getOrElse { throw RootfsDownloadException("RootFS redirect URL is invalid") }
            val host = uri.host?.trimEnd('.')?.lowercase() ?: throw RootfsDownloadException("RootFS redirect host is invalid")
            if (!uri.scheme.equals("https", true) || uri.rawUserInfo != null || uri.rawFragment != null ||
                !host.contains('.') || isIpLiteral(host) || NON_PUBLIC_SUFFIXES.any(host::endsWith)
            ) throw RootfsDownloadException("RootFS redirect URL is unsafe")
            return uri
        }


        private fun isIpLiteral(host: String): Boolean = host.contains(':') || host.matches(Regex("[0-9.]+"))

        private val SHA256 = Regex("[0-9a-fA-F]{64}")
        private val VERSION = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,127}")
        private val NON_PUBLIC_SUFFIXES = listOf(".localhost", ".local", ".internal", ".lan", ".home", ".arpa")
    }

    internal fun permitsRedirect(from: URI, to: URI): Boolean {
        val sameOrigin = from.scheme.equals(to.scheme, true) && from.host.equals(to.host, true) && effectivePort(from) == effectivePort(to)
        return sameOrigin || (trustedDefault && to.host.lowercase() in trustedRedirectHosts)
    }

    private fun effectivePort(uri: URI): Int = if (uri.port >= 0) uri.port else 443
}
