package com.zfsn.visiodroidstudio.ui.editor.php

import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PhpStartupTransactionTest {
    @Test
    fun cancellationInsideRuntimePreparationPreventsLaterStartupSteps() {
        val current = AtomicBoolean(true)
        val events = mutableListOf<String>()

        val ready = PhpStartupTransaction.run(
            shouldContinue = current::get,
            prepareRuntime = {},
            prepareRuntimeCancellable = { continuePreparing ->
                events += "runtime-start"
                current.set(false)
                assertFalse(continuePreparing())
                events += "runtime-cancelled"
            },
            prepareIni = { events += "ini" },
            stopPrevious = { events += "stop"; true },
            dispatch = { events += "dispatch" },
            awaitReady = { true },
            cancelDispatched = { events += "cancel" },
        )

        assertFalse(ready)
        assertEquals(listOf("runtime-start", "runtime-cancelled"), events)
    }

    @Test
    fun cancellationDuringRuntimePreparationStopsBeforeIniAndDispatch() {
        val current = AtomicBoolean(true)
        val events = mutableListOf<String>()

        val ready = PhpStartupTransaction.run(
            shouldContinue = current::get,
            prepareRuntime = {
                events += "runtime"
                current.set(false)
            },
            prepareIni = { events += "ini" },
            stopPrevious = { events += "stop"; true },
            dispatch = { events += "dispatch" },
            awaitReady = { events += "readiness"; true },
            cancelDispatched = { events += "cleanup" },
        )

        assertFalse(ready)
        assertEquals(listOf("runtime"), events)
    }

    @Test
    fun cancellationWhileWaitingForStopNeverDispatchesOrCleansAnotherOwner() {
        val current = AtomicBoolean(true)
        val events = mutableListOf<String>()

        val ready = PhpStartupTransaction.run(
            shouldContinue = current::get,
            prepareRuntime = { events += "runtime" },
            prepareIni = { events += "ini" },
            stopPrevious = {
                events += "stop"
                current.set(false)
                true
            },
            dispatch = { events += "dispatch" },
            awaitReady = { events += "readiness"; true },
            cancelDispatched = { events += "cleanup" },
            rollbackPrevious = { events += "rollback" },
        )

        assertFalse(ready)
        assertEquals(listOf("runtime", "ini", "stop", "rollback"), events)
    }

    @Test
    fun cancellationAfterDispatchCleansOnlyTheDispatchedGeneration() {
        val current = AtomicBoolean(true)
        val events = mutableListOf<String>()

        val ready = PhpStartupTransaction.run(
            shouldContinue = current::get,
            prepareRuntime = { events += "runtime" },
            prepareIni = { events += "ini" },
            stopPrevious = { events += "stop"; true },
            dispatch = {
                events += "dispatch"
                current.set(false)
            },
            awaitReady = { events += "readiness"; true },
            cancelDispatched = { events += "cleanup" },
        )

        assertFalse(ready)
        assertEquals(listOf("runtime", "ini", "stop", "dispatch", "cleanup"), events)
    }
}
