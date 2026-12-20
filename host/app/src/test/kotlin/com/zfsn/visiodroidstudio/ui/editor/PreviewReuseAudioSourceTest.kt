package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewReuseAudioSourceTest {
    private fun source(path: String): String = File("src/main/kotlin/$path").readText()

    @Test
    fun localServerServesCommonAudioTypes() {
        val server = source("com/zfsn/visiodroidstudio/ui/editor/LocalServer.kt")
        assertTrue(server.contains("\"mp3\"                  -> \"audio/mpeg\""))
        assertTrue(server.contains("\"m4a\"                  -> \"audio/mp4\""))
        assertTrue(server.contains("\"flac\"                 -> \"audio/flac\""))
    }

    @Test
    fun phpReleaseUsesBoundedStopWait() {
        val coordinator = source("com/zfsn/visiodroidstudio/ui/editor/database/DatabaseSessionCoordinator.kt")
        assertTrue(coordinator.contains("awaitStopped(2_500L)"))
        assertTrue(coordinator.contains("private const val STOP_TIMEOUT_MS = 4_000L"))
    }
}
