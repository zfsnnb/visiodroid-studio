package com.zfsn.visiodroidstudio.mcp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class McpServiceSessionCoordinatorTest {
    @Test
    fun notificationStopClearsPublishedSession() {
        val coordinator = McpServiceSessionCoordinator()
        coordinator.activate("session-a", 1)

        val stoppedSessionId = coordinator.deactivate()
        val destruction = coordinator.finishForDestroy()

        assertEquals("session-a", stoppedSessionId)
        assertEquals(McpServiceTerminalState.USER_STOPPED, destruction.terminalState)
        assertTrue(destruction.clearPublishedState)
    }

    @Test
    fun destroyMarksSessionBeforeCancellationCallback() {
        val coordinator = McpServiceSessionCoordinator()
        coordinator.activate("session-a", 2)

        val destruction = coordinator.finishForDestroy()

        assertEquals("session-a", destruction.sessionId)
        assertEquals(McpServiceTerminalState.DESTROYED, destruction.terminalState)
        assertTrue(destruction.clearPublishedState)
        assertNull(coordinator.failureStopStartId("session-a", 2))
    }

    @Test
    fun rejectedFailureStopDoesNotLeaveFailureTerminalState() {
        val coordinator = McpServiceSessionCoordinator()
        coordinator.activate("session-a", 3)
        assertEquals(3, coordinator.failureStopStartId("session-a", 3))

        coordinator.failureStopRejected("session-a", 3)
        val destruction = coordinator.finishForDestroy()

        assertEquals(McpServiceTerminalState.DESTROYED, destruction.terminalState)
        assertTrue(destruction.clearPublishedState)
    }

    @Test
    fun staleStartupFailureCannotStopNewSession() {
        val coordinator = McpServiceSessionCoordinator()

        coordinator.activate("session-a", 10)
        coordinator.activate("session-b", 11)

        assertNull(coordinator.failureStopStartId("session-a", 10))
        assertEquals(11, coordinator.failureStopStartId("session-b", 11))
    }

    @Test
    fun failedCurrentSessionKeepsPublishedErrorAcrossDestroy() {
        val coordinator = McpServiceSessionCoordinator()

        coordinator.activate("session-a", 20)
        assertEquals(20, coordinator.failureStopStartId("session-a", 20))
        val destruction = coordinator.finishForDestroy()

        assertEquals("session-a", destruction.sessionId)
        assertEquals(McpServiceTerminalState.STARTUP_FAILED, destruction.terminalState)
        assertFalse(destruction.clearPublishedState)
        assertFalse(coordinator.isCurrent("session-a", 20))
    }

    @Test
    fun cleanDestroyClearsStateAndNextActivationRecoversFromFailure() {
        val coordinator = McpServiceSessionCoordinator()

        coordinator.activate("session-a", 30)
        coordinator.failureStopStartId("session-a", 30)
        coordinator.activate("session-b", 31)

        assertTrue(coordinator.isCurrent("session-b", 31))
        val destruction = coordinator.finishForDestroy()
        assertTrue(destruction.clearPublishedState)
    }

    @Test
    fun cleanupRunsCancellationStateCleanupAndSuperWhenStopThrows() {
        val events = mutableListOf<String>()

        val failure = runCatching {
            runMcpServiceCleanup(
                stop = { events += "stop"; throw IllegalStateException("stop failed") },
                cancelScope = { events += "cancel" },
                clearController = { events += "controller" },
                callSuper = { events += "super" }
            )
        }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertEquals(listOf("stop", "cancel", "controller", "super"), events)
    }

    @Test
    fun newerActivationSupersedesOlderGenerationCallbacks() {
        val coordinator = McpServiceSessionCoordinator()

        coordinator.activate("session-a", 1)
        coordinator.activate("session-b", 2)

        assertFalse(coordinator.isCurrent("session-a", 1))
        assertTrue(coordinator.isCurrent("session-b", 2))
        assertNull(coordinator.failureStopStartId("session-a", 1))
        assertEquals(2, coordinator.failureStopStartId("session-b", 2))
    }
}
