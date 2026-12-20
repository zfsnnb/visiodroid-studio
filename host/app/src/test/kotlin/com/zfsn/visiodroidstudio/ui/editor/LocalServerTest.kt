package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalServerTest {
    @Test
    fun dynamicAndUnfingerprintedAssetsAvoidStalePreviewCaches() {
        val root = Files.createTempDirectory("vds-local-server").toFile()
        File(root, "index.html").writeText("<html></html>")
        File(root, "app.js").writeText("window.ready = true")
        File(root, "style.css").writeText("body {}")
        File(root, "logo.svg").writeText("<svg></svg>")
        File(root, "photo.png").writeBytes(byteArrayOf(1, 2, 3))
        File(root, "app.a1b2c3d4.png").writeBytes(byteArrayOf(4, 5, 6))
        val server = LocalServer(root)
        try {
            server.start()
            listOf("index.html", "app.js", "style.css").forEach { path ->
                assertTrue(path, cacheControl(server.actualPort, path).contains("no-cache, no-store"))
            }
            listOf("logo.svg", "photo.png").forEach { path ->
                assertTrue(path, cacheControl(server.actualPort, path).contains("max-age=0"))
            }
            assertTrue(cacheControl(server.actualPort, "app.a1b2c3d4.png").contains("max-age=31536000"))
        } finally {
            server.javaClass.getDeclaredMethod("stopInternal").apply { isAccessible = true }.invoke(server)
        }
    }

    private fun cacheControl(port: Int, path: String): String {
        val connection = URL("http://127.0.0.1:$port/$path").openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 1_000
            connection.readTimeout = 1_000
            connection.responseCode
            connection.getHeaderField("Cache-Control").orEmpty()
        } finally {
            connection.disconnect()
        }
    }
}
