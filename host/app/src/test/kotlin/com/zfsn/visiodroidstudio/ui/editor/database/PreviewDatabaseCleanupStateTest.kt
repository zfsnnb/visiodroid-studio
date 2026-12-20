package com.zfsn.visiodroidstudio.ui.editor.database

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewDatabaseCleanupStateTest {
    private val projectA = "/project/a"
    private val projectB = "/project/b"

    @Test
    fun releasedTransientPreviewStopsDatabaseItStarted() {
        val state = PreviewDatabaseCleanupState()
        val lease = state.beginPreviewLease(projectB, startedDatabase = true, keepConnected = false)

        assertTrue(state.shouldStopAfterRelease(lease, activeDatabaseProjectPath = projectB))
    }

    @Test
    fun releasedPreviewKeepsDatabaseWhenKeepConnectedIsEnabled() {
        val state = PreviewDatabaseCleanupState()
        val lease = state.beginPreviewLease(projectB, startedDatabase = true, keepConnected = true)

        assertFalse(state.shouldStopAfterRelease(lease, activeDatabaseProjectPath = projectB))
    }

    @Test
    fun persistentSessionForDifferentProjectDoesNotProtectPreviewDatabase() {
        val state = PreviewDatabaseCleanupState()
        state.registerPersistentSession(projectA)
        val lease = state.beginPreviewLease(projectB, startedDatabase = true, keepConnected = false)

        assertTrue(state.shouldStopAfterRelease(lease, activeDatabaseProjectPath = projectB))
    }

    @Test
    fun persistentSessionForSameProjectProtectsPreviewDatabase() {
        val state = PreviewDatabaseCleanupState()
        state.registerPersistentSession(projectB)
        val lease = state.beginPreviewLease(projectB, startedDatabase = true, keepConnected = false)

        assertFalse(state.shouldStopAfterRelease(lease, activeDatabaseProjectPath = projectB))
    }

    @Test
    fun clearingOldPersistentIdentityDoesNotClearReplacementProject() {
        val state = PreviewDatabaseCleanupState()
        state.registerPersistentSession(projectA)
        state.registerPersistentSession(projectB)

        state.clearPersistentSession(projectA)
        val lease = state.beginPreviewLease(projectB, startedDatabase = true, keepConnected = false)

        assertFalse(state.shouldStopAfterRelease(lease, activeDatabaseProjectPath = projectB))
    }

    @Test
    fun releaseDoesNotStopDatabaseThatWasAlreadyRunning() {
        val state = PreviewDatabaseCleanupState()
        val lease = state.beginPreviewLease(projectB, startedDatabase = false, keepConnected = false)

        assertFalse(state.shouldStopAfterRelease(lease, activeDatabaseProjectPath = projectB))
    }

    @Test
    fun oldPreviewDoesNotStopNewProjectsDatabase() {
        val state = PreviewDatabaseCleanupState()
        val lease = state.beginPreviewLease(projectA, startedDatabase = true, keepConnected = false)

        assertFalse(state.shouldStopAfterRelease(lease, activeDatabaseProjectPath = projectB))
    }

    @Test
    fun firstReleaseWaitsForLastPreviewOwnerOfProject() {
        val state = PreviewDatabaseCleanupState()
        val first = state.beginPreviewLease(projectB, startedDatabase = true, keepConnected = false)
        val second = state.beginPreviewLease(projectB, startedDatabase = false, keepConnected = false)

        assertFalse(state.shouldStopAfterRelease(first, activeDatabaseProjectPath = projectB))
        assertTrue(state.shouldStopAfterRelease(second, activeDatabaseProjectPath = projectB))
    }

    @Test
    fun finalOwnersKeepConnectedSettingControlsCleanup() {
        val state = PreviewDatabaseCleanupState()
        val first = state.beginPreviewLease(projectB, startedDatabase = true, keepConnected = false)
        val second = state.beginPreviewLease(projectB, startedDatabase = false, keepConnected = true)

        assertFalse(state.shouldStopAfterRelease(first, activeDatabaseProjectPath = projectB))
        assertFalse(state.shouldStopAfterRelease(second, activeDatabaseProjectPath = projectB))
    }

    @Test
    fun repeatedCleanupForCancellationAndReleaseIsIdempotent() {
        val state = PreviewDatabaseCleanupState()
        val lease = state.beginPreviewLease(projectB, startedDatabase = true, keepConnected = false)

        assertTrue(state.shouldStopAfterRelease(lease, activeDatabaseProjectPath = projectB))
        assertFalse(state.shouldStopAfterRelease(lease, activeDatabaseProjectPath = projectB))
    }
}
