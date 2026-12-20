package com.zfsn.visiodroidstudio.ui.editor.node

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NodePreviewLeaseStateTest {
    @Test
    fun staleIdentityCancelAndReleaseCannotStopReplacement() {
        val state = NodePreviewLeaseState()
        val oldIdentity = NodePreviewIdentity("/projects/old", 5520)
        val newIdentity = NodePreviewIdentity("/projects/new", 5520)

        val oldLease = state.acquire(oldIdentity, "old-owner")
        assertTrue(state.publish(oldLease) { true })
        val newLease = state.acquire(newIdentity, "new-owner")
        assertTrue(state.publish(newLease) { true })

        assertFalse(state.cancel(oldLease).shouldStop)
        assertFalse(state.release(oldLease).shouldStop)
        assertEquals(newLease.target, state.activeTarget())
        assertNotEquals(oldLease.target.generation, newLease.target.generation)
    }

    @Test
    fun sameIdentityConcurrentOwnersShareGenerationAndReleaseIndependently() {
        val state = NodePreviewLeaseState()
        val identity = NodePreviewIdentity("/projects/shared", 5520)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val first = executor.submit<NodePreviewLease> {
                start.await()
                state.acquire(identity, "owner-a")
            }
            val second = executor.submit<NodePreviewLease> {
                start.await()
                state.acquire(identity, "owner-b")
            }
            start.countDown()
            val firstLease = first.get()
            val secondLease = second.get()

            assertEquals(firstLease.target, secondLease.target)
            assertTrue(state.publish(firstLease) { true })
            assertFalse(state.release(firstLease).shouldStop)
            assertTrue(state.release(secondLease).shouldStop)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun cancelledAcquireCannotPublishActiveIdentityAndReleasesItsLease() {
        val state = NodePreviewLeaseState()
        val lease = state.acquire(NodePreviewIdentity("/projects/cancelled", 5520), "owner")

        assertFalse(state.publish(lease) { false })
        val cancelled = state.cancel(lease)

        assertTrue(cancelled.released)
        assertTrue(cancelled.shouldStop)
        assertEquals(null, state.activeTarget())
    }

    @Test
    fun repeatedAcquireBySameOwnerSharesOneLease() {
        val state = NodePreviewLeaseState()
        val identity = NodePreviewIdentity("/projects/shared-owner", 5520)

        val first = state.acquire(identity, "owner")
        val second = state.acquire(identity, "owner")

        assertEquals(first, second)
        assertTrue(state.release(first).shouldStop)
        assertFalse(state.release(second).released)
    }

    @Test
    fun sameOwnerChangingIdentityGetsNewGenerationAndOldReleaseIsStale() {
        val state = NodePreviewLeaseState()
        val first = state.acquire(NodePreviewIdentity("/projects/owner", 5520), "owner")
        val second = state.acquire(NodePreviewIdentity("/projects/owner", 5521), "owner")

        assertNotEquals(first.target, second.target)
        assertFalse(state.release(first).released)
        assertTrue(state.publish(second) { true })
    }

    @Test
    fun unhealthyActiveTargetRenewsToSuccessorGeneration() {
        val state = NodePreviewLeaseState()
        val identity = NodePreviewIdentity("/projects/restart", 5520)
        val first = state.acquire(identity, "owner")

        val successor = state.renew(first)

        assertTrue(successor != null)
        assertTrue(successor!!.target.generation > first.target.generation)
        assertFalse(state.publish(first) { true })
        assertTrue(state.publish(successor) { true })
    }

    @Test
    fun renewalPreservesAllOwnersAndSuccessorLeasesReleaseIndependently() {
        val state = NodePreviewLeaseState()
        val identity = NodePreviewIdentity("/projects/shared-restart", 5520)
        val firstOwner = state.acquire(identity, "owner-a")
        val secondOwner = state.acquire(identity, "owner-b")

        val successor = state.renew(firstOwner)!!
        val secondSuccessor = state.adoptSuccessor(secondOwner)!!

        assertEquals(successor.target, secondSuccessor.target)
        assertFalse(state.release(successor).shouldStop)
        assertTrue(state.release(secondSuccessor).shouldStop)
    }

    @Test
    fun waitingOwnerAdoptsItsSuccessorLeaseAfterAnotherOwnerRenews() {
        val state = NodePreviewLeaseState(generationAllocator = sequenceOf(101L, 102L).iterator()::next)
        val identity = NodePreviewIdentity("/projects/shared-renewal", 5520)
        val renewingOwner = state.acquire(identity, "owner-a")
        val waitingOwner = state.acquire(identity, "owner-b")

        val renewingSuccessor = state.renew(renewingOwner)!!
        val waitingSuccessor = state.adoptSuccessor(waitingOwner)

        assertTrue(waitingSuccessor != null)
        assertEquals(renewingSuccessor.target, waitingSuccessor!!.target)
        assertEquals(waitingOwner.owner, waitingSuccessor.owner)
        assertTrue(state.publish(waitingSuccessor) { true })
        assertFalse(state.cancel(waitingOwner).released)
        assertTrue(state.publish(waitingSuccessor) { true })
    }
}
