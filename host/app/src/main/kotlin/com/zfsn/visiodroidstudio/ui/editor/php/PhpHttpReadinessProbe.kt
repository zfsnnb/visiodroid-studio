package com.zfsn.visiodroidstudio.ui.editor.php

import java.net.HttpURLConnection
import java.net.URL
import java.io.InputStream

internal object PhpHttpReadinessProbe {
    fun isReady(
        host: String,
        port: Int,
        expectedBody: String,
        timeoutMs: Int = 500,
    ): Boolean = runCatching {
        val connection = URL("http", host, port, PhpHealthProtocol.ENDPOINT_PATH).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.instanceFollowRedirects = false
            connection.responseCode == HttpURLConnection.HTTP_OK &&
                matchesExpectedBody(connection.inputStream, expectedBody)
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(false)

    fun matchesExpectedBody(input: InputStream, expectedBody: String): Boolean = input.use {
        val bytes = ByteArray(PhpHealthProtocol.MAX_RESPONSE_BYTES + 1)
        var count = 0
        while (count < bytes.size) {
            val read = it.read(bytes, count, bytes.size - count)
            if (read < 0) break
            count += read
        }
        count <= PhpHealthProtocol.MAX_RESPONSE_BYTES &&
            bytes.copyOf(count).toString(Charsets.UTF_8) == expectedBody
    }
}
