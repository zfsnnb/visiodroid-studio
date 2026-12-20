package com.zfsn.visiodroidstudio.ui.editor.node

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeProcessTargetStateTest {
    @Test
    fun staleStopCannotRetireReplacementGeneration() {
        val state = NodeProcessTargetState()
        val oldTarget = target(generation = 10L, path = "/projects/old")
        val replacement = target(generation = 11L, path = "/projects/new")

        assertTrue(state.accept(oldTarget))
        assertTrue(state.accept(replacement))

        assertFalse(state.retire(oldTarget))
        assertEquals(replacement, state.current())
    }

    @Test
    fun lateStartAndWorkerCannotReplaceOrPublishNewerGeneration() {
        val state = NodeProcessTargetState()
        val oldTarget = target(generation = 20L, path = "/projects/old")
        val replacement = target(generation = 21L, path = "/projects/new")

        assertTrue(state.accept(replacement))

        assertFalse(state.accept(oldTarget))
        assertFalse(state.publish(oldTarget))
        assertTrue(state.publish(replacement))
    }

    @Test
    fun duplicateStartReusesExactTargetWithoutRestartingWorker() {
        val state = NodeProcessTargetState()
        val target = target(generation = 30L, path = "/projects/shared")

        assertTrue(state.accept(target))

        assertFalse(state.accept(target))
        assertTrue(state.publish(target))
    }

    @Test
    fun persistedGenerationWatermarkRejectsOldIntentAfterServiceProcessRestart() {
        val state = NodeProcessTargetState(initialHighestGeneration = 40L)

        assertFalse(state.accept(target(generation = 40L, path = "/projects/old")))
        assertTrue(state.accept(target(generation = 41L, path = "/projects/new")))
    }

    @Test
    fun nullIntentRecoversPersistedTargetInsteadOfStoppingService() {
        val persisted = target(generation = 50L, path = "/projects/recoverable")
        val state = NodeProcessTargetState(
            initialHighestGeneration = persisted.generation,
            recoverableTarget = persisted,
        )

        assertEquals(persisted, state.recover())
        assertEquals(persisted, state.current())
        assertEquals(null, state.recover())
    }

    private fun target(generation: Long, path: String) = NodeProcessTarget(
        generation = generation,
        identity = NodePreviewIdentity(path, 5520),
        owner = "owner-$generation",
        runMode = NodeProcess.MODE_SERVER,
        sessionId = "session-$generation",
        entryFile = "server.js",
    )
}
