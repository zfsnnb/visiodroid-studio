package com.zfsn.visiodroidstudio.terminal

import java.nio.file.Files
import java.security.MessageDigest

class TerminalRestoredEnvironmentValidator(private val paths: TerminalPaths) {
    fun isHealthy(): Boolean = runCatching {
        val marker = paths.installedMarker
        val internal = paths.rootfs.resolve(TerminalHealthCheck.INTERNAL_MANIFEST)
        val bash = paths.rootfs.resolve("bin/bash")
        if (!marker.isFile || Files.isSymbolicLink(marker.toPath()) || !internal.isFile || Files.isSymbolicLink(internal.toPath()) || !bash.isFile || Files.isSymbolicLink(bash.toPath())) return@runCatching false
        val markerBytes = marker.readBytes()
        if (!markerBytes.contentEquals(internal.readBytes())) return@runCatching false
        val fields = markerBytes.toString(Charsets.UTF_8).lineSequence().filter(String::isNotBlank).associate { line ->
            val separator = line.indexOf('='); require(separator > 0); line.substring(0, separator) to line.substring(separator + 1)
        }
        val expected = fields["bashSha256"] ?: return@runCatching false
        expected.matches(Regex("[0-9a-fA-F]{64}")) && expected.equals(sha256(bash.readBytes()), true)
    }.getOrDefault(false)

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
