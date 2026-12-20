package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewSnapshotOwnershipStateTest {
    @Test
    fun multipleRuntimeOwnersKeepSnapshotUntilLastLeaseAndProcessEnd() {
        val state = PreviewSnapshotOwnershipState()
        val request = state.createRequest(7L)
        val first = state.acquire(request, "php")!!
        val second = state.acquire(7L, "node")!!

        val process = state.processStarted(7L)!!
        assertFalse(state.release(first))
        assertFalse(state.processEnded(process))
        assertTrue(state.release(second))
    }

    @Test
    fun abandonedRequestCleansOnlyWithoutRuntimeOwner() {
        val state = PreviewSnapshotOwnershipState()
        val abandoned = state.createRequest(8L)
        assertTrue(state.abandon(abandoned))

        val active = state.createRequest(9L)
        val lease = state.acquire(active, "php")!!
        val process = state.processStarted(9L)!!
        assertFalse(state.abandon(active))
        assertFalse(state.release(lease))
        assertTrue(state.processEnded(process))
    }

    @Test
    fun processExitBeforeLeaseReleaseAndLeaseReleaseBeforeProcessExitAreSymmetric() {
        val state = PreviewSnapshotOwnershipState()
        val firstRequest = state.createRequest(10L)
        val firstLease = state.acquire(firstRequest, "first")!!
        val firstProcess = state.processStarted(10L)!!
        assertFalse(state.processEnded(firstProcess))
        assertTrue(state.release(firstLease))

        val secondRequest = state.createRequest(11L)
        val secondLease = state.acquire(secondRequest, "second")!!
        val secondProcess = state.processStarted(11L)!!
        assertFalse(state.release(secondLease))
        assertTrue(state.processEnded(secondProcess))
    }

    @Test
    fun failedBuildAndFailedAcquireReleaseRequestOwnership() {
        val state = PreviewSnapshotOwnershipState()
        assertTrue(state.fail(state.createRequest(12L)))

        val request = state.createRequest(13L)
        val lease = state.acquire(request, "php")!!
        assertTrue(state.acquire(request, "php") == null)
        assertFalse(state.fail(request))
        assertTrue(state.release(lease))
        assertFalse(state.release(lease))
    }

    @Test
    fun twoProcessesExitIndependentlyAndDuplicateCompletionIsIdempotent() {
        val state = PreviewSnapshotOwnershipState()
        val request = state.createRequest(14L)
        val lease = state.acquire(request, "preview")!!
        val first = state.processStarted(14L)!!
        val second = state.processStarted(14L)!!

        assertFalse(state.release(lease))
        assertFalse(state.processEnded(first))
        assertFalse(state.processEnded(first))
        assertTrue(state.processEnded(second))
        assertFalse(state.processEnded(second))
        assertNull(state.processStarted(14L))
    }
}
