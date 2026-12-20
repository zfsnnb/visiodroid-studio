package com.zfsn.visiodroidstudio.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StartupUpdateGateStateTest {
    private fun update(force: Boolean = false, url: String = "https://example.test/app.apk") = RemoteUpdateInfo(
        version = "2.0.0",
        versionCode = 2,
        downloadUrl = url,
        changelog = "",
        releaseDate = "",
        md5 = "",
        isForce = force,
    )

    @Test
    fun newGenerationClearsOrdinaryOldUpdate() {
        val previous = StartupUpdateGateState(generation = 3, pendingUpdate = update(), showDialog = true)

        val started = beginStartupUpdateCheck(previous, generation = 4)

        assertEquals(4, started.generation)
        assertNull(started.pendingUpdate)
        assertNull(started.blockingError)
        assertTrue(!started.showDialog)
    }

    @Test
    fun failedGenerationRetainsPreviouslyConfirmedForceBlock() {
        val previous = StartupUpdateGateState(generation = 3, pendingUpdate = update(force = true), showDialog = true)

        val started = beginStartupUpdateCheck(previous, generation = 4)
        val failed = failStartupUpdateCheck(started, generation = 4)

        assertTrue(failed.pendingUpdate?.isForce == true)
        assertTrue(failed.showDialog)
    }

    @Test
    fun explicitCurrentResponseReleasesPreviousBlock() {
        val previous = StartupUpdateGateState(generation = 3, blockingError = "blocked")
        val started = beginStartupUpdateCheck(previous, generation = 4)

        val completed = completeStartupUpdateCheck(started, generation = 4, update = null, isBeta = false, hasAnnouncement = false)

        assertNull(completed.pendingUpdate)
        assertNull(completed.blockingError)
    }

    @Test
    fun staleGenerationCannotOverwriteCurrentState() {
        val current = StartupUpdateGateState(generation = 5, blockingError = "confirmed block")

        val stale = completeStartupUpdateCheck(current, generation = 4, update = update(), isBeta = false, hasAnnouncement = false)

        assertEquals(current, stale)
    }
}
