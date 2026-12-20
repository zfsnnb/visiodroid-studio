package com.zfsn.visiodroidstudio.backend

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RealBackendIntegrationSourceTest {
    private val studioRoot = File(System.getProperty("user.dir"))
    private val sourceRoot = studioRoot.resolve("../../../backend/VisioDroidStudio").canonicalFile

    @Test
    fun leaderboardUsesConfiguredLimitAndExpiresTemporaryBans() {
        val handler = sourceRoot.resolve("leaderboard_handler.php").readText()
        val admin = sourceRoot.resolve("admin.php").readText()
        assertTrue(handler.contains("leaderboardLimit"))
        assertTrue(handler.contains("clearExpiredBanFields"))
        assertTrue(handler.contains("if (!isUserBanned(\$user)) return false"))
        assertTrue(admin.contains("name=\"leaderboard_limit\""))
        assertTrue(admin.contains("leaderboardLimit"))
    }

    @Test
    fun ipSignalCannotIndependentlySpreadBanOrRegistrationBlock() {
        val handler = sourceRoot.resolve("leaderboard_handler.php").readText()
        assertTrue(handler.contains("\$ipMatched && \$deviceMatched"))
        assertFalse(handler.contains("if (\$ipMatched) return true"))
        assertTrue(handler.contains("IP signal alone never blocks registration"))
    }

    @Test
    fun appForegroundReusesExistingOnlineActionsWithoutInventingProtocol() {
        val auth = studioRoot.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/UserAuthManager.kt").readText()
        val main = studioRoot.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/MainActivity.kt").readText()
        assertTrue(auth.contains("suspend fun notifyAppForeground"))
        assertTrue(auth.contains("\"editorPingOpen\""))
        assertTrue(auth.contains("suspend fun keepAppOnline"))
        assertTrue(auth.contains("\"editorHeartbeat\""))
        assertTrue(auth.contains("suspend fun notifyAppBackground"))
        assertTrue(auth.contains("\"editorPingClose\""))
        assertTrue(main.contains("delay(20_000L)"))
    }
}
