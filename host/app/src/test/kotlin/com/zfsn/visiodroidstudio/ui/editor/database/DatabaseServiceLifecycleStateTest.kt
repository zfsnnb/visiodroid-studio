package com.zfsn.visiodroidstudio.ui.editor.database

import kotlin.concurrent.thread
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DatabaseServiceLifecycleStateTest {
    @Test
    fun awaitStoppedReportsTimeoutUntilWorkerAndChildActuallyExit() {
        val state = DatabaseServiceLifecycleState()
        val start = state.startRequested()
        assertTrue(state.serviceStarted(start, "target-a"))
        state.workerStarted()
        val process = state.processStarted("target-a")!!
        state.serviceStopped()

        assertFalse(state.awaitStopped(1L))
        state.processStopped(process)
        assertFalse(state.awaitStopped(1L))

        val finisher = thread {
            Thread.sleep(30L)
            state.workerStopped()
        }
        assertTrue(state.awaitStopped(500L))
        finisher.join(500L)
    }

    @Test
    fun failedStartRequestDoesNotLeavePendingLifecycle() {
        val state = DatabaseServiceLifecycleState()
        val start = state.startRequested()
        assertFalse(state.awaitStopped(1L))

        state.startRequestFailed(start)

        assertTrue(state.awaitStopped(100L))
    }

    @Test
    fun sameTargetPendingStartCanBeReused() {
        val state = DatabaseServiceLifecycleState()
        val first = state.startRequestedIfAbsent("target-a")

        assertTrue(first != null)
        assertNull(state.startRequestedIfAbsent("target-a"))
        assertTrue(state.startRequestedIfAbsent("target-b") != null)
        assertTrue(state.hasTarget("target-a"))
        assertTrue(state.hasTarget("target-b"))
    }

    @Test
    fun rejectedBDoesNotOverwriteAcceptedAAndEndingAClearsTarget() {
        val state = DatabaseServiceLifecycleState()
        val requestA = state.startRequested()
        val requestB = state.startRequested()

        assertTrue(state.serviceStarted(requestA, "target-a"))
        assertEquals("target-a", state.activeTarget())
        assertFalse(state.serviceStarted(requestB, "target-b"))
        state.startRequestFailed(requestB)
        assertEquals("target-a", state.activeTarget())

        val processA = state.processStarted("target-a")!!
        assertNull(state.processStarted("target-b"))
        state.serviceStopped()
        assertEquals("target-a", state.activeTarget())
        assertTrue(state.processStopped(processA))
        assertNull(state.activeTarget())
        assertFalse(state.processStopped(processA))
    }

    @Test
    fun dispatchFailureAndImmediateProcessExitLeaveNoLifecycleOwner() {
        val state = DatabaseServiceLifecycleState()
        try {
            DatabaseServiceStartDispatch.dispatch(state) { throw IllegalStateException("dispatch failed") }
            fail("Expected dispatch failure")
        } catch (error: IllegalStateException) {
            assertEquals("dispatch failed", error.message)
        }
        assertTrue(state.awaitStopped(100L))

        val accepted = state.startRequested()
        assertTrue(state.serviceStarted(accepted, "target-a"))
        val process = state.processStarted("target-a")!!
        state.serviceStopped()
        assertTrue(state.processStopped(process))
        assertTrue(state.awaitStopped(100L))
        assertNull(state.activeTarget())
    }
}
