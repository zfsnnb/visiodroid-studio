package com.zfsn.visiodroidstudio.ui.editor.php

import java.io.File
import java.security.MessageDigest

internal object PhpHealthProtocol {
    const val ENDPOINT_PATH = "/.vds/health/php"
    const val MAX_RESPONSE_BYTES = 256
    private const val RESPONSE_PREFIX = "vds-php-ready:"

    fun responseFor(
        projectPath: String,
        port: Int,
        snapshotGeneration: Long = 0L,
        runtimeGeneration: Long = 0L,
    ): String {
        val identity = "${File(projectPath).canonicalPath}\n$port\n$snapshotGeneration\n$runtimeGeneration"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(identity.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return RESPONSE_PREFIX + digest
    }
}
