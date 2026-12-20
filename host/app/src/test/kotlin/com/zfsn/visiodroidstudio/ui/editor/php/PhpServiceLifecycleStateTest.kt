package com.zfsn.visiodroidstudio.ui.editor.php

import kotlin.concurrent.thread
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhpServiceLifecycleStateTest {
    @Test
    fun awaitStoppedTracksPendingServiceWorkerAndChildProcess() {
        val state = PhpServiceLifecycleState()
        state.startRequested()
        assertFalse(state.awaitStopped(1))

        state.serviceStarted()
        state.workerStarted()
        state.processStarted()
        state.serviceStopped()
        assertFalse(state.awaitStopped(1))

        state.processStopped()
        assertFalse(state.awaitStopped(1))

        state.workerStopped()
        assertTrue(state.awaitStopped(100))
    }

    @Test
    fun awaitStoppedUnblocksWhenActualWorkerFinishes() {
        val state = PhpServiceLifecycleState()
        state.startRequested()
        state.serviceStarted()
        state.workerStarted()
        state.serviceStopped()

        val finisher = thread {
            Thread.sleep(30)
            state.workerStopped()
        }

        assertTrue(state.awaitStopped(500))
        finisher.join(500)
    }
}
