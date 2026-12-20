package com.zfsn.visiodroidstudio.ui.editor.database

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhpSessionStateTest {
    @Test
    fun twoProjectsOnSamePortOnlyPublishNewestIdentity() {
        val state = PhpSessionState()
        val firstCreated = CountDownLatch(1)
        val allowSecond = CountDownLatch(1)
        val secondCreated = CountDownLatch(1)
        val firstRef = AtomicReference<PhpAcquireRequest>()
        val secondRef = AtomicReference<PhpAcquireRequest>()

        val firstThread = thread {
            firstRef.set(state.begin(PhpIdentity("/project/a", 5510), PhpOwner("preview-a")))
            firstCreated.countDown()
            allowSecond.await(1, TimeUnit.SECONDS)
            secondCreated.await(1, TimeUnit.SECONDS)
        }
        val secondThread = thread {
            firstCreated.await(1, TimeUnit.SECONDS)
            allowSecond.countDown()
            secondRef.set(state.begin(PhpIdentity("/project/b", 5510), PhpOwner("preview-b")))
            secondCreated.countDown()
        }
        firstThread.join(1_000)
        secondThread.join(1_000)
        val first = firstRef.get()
        val second = secondRef.get()

        assertNotEquals(first.generation, second.generation)
        assertFalse(state.isCurrent(first))
        assertNull(state.publish(first))
        assertTrue(state.isCurrent(second))
        assertTrue(state.publish(second) != null)
    }

    @Test
    fun staleLeaseCannotReleaseNewOwnersService() {
        val state = PhpSessionState()
        val first = state.begin(PhpIdentity("/project/a", 5510), PhpOwner("preview-a"))
        val firstLease = state.publish(first)!!
        val second = state.begin(PhpIdentity("/project/b", 5510), PhpOwner("preview-b"))
        val secondLease = state.publish(second)!!

        assertFalse(state.release(firstLease).released)
        assertTrue(state.activeLease() == secondLease)
        assertTrue(state.release(secondLease).shouldStop)
        assertNull(state.activeLease())
    }

    @Test
    fun sameIdentityOwnersShareServiceAndOnlyLastTemporaryOwnerStopsIt() {
        val state = PhpSessionState()
        val identity = PhpIdentity("/project/a", 5510)
        val first = state.begin(identity, PhpOwner("preview-a"))
        val firstLease = state.publish(first)!!
        val second = state.begin(identity, PhpOwner("preview-b"))
        val secondLease = state.publish(second)!!

        assertEquals(first.serviceGeneration, second.serviceGeneration)
        assertFalse(state.release(firstLease).shouldStop)
        assertTrue(state.release(secondLease).shouldStop)
    }

    @Test
    fun concurrentSameIdentityRequestsCanBothPublishOwnerLeases() {
        val state = PhpSessionState()
        val identity = PhpIdentity("/project/a", 5510)
        val first = state.begin(identity, PhpOwner("preview-a"))
        val second = state.begin(identity, PhpOwner("preview-b"))

        val firstLease = state.publish(first)
        val secondLease = state.publish(second)

        assertTrue(firstLease != null)
        assertTrue(secondLease != null)
        assertNotEquals(firstLease!!.token, secondLease!!.token)
        assertEquals(firstLease.serviceGeneration, secondLease.serviceGeneration)
    }

    @Test
    fun persistentLastOwnerKeepsSharedServiceRunning() {
        val state = PhpSessionState()
        val identity = PhpIdentity("/project/a", 5510)
        val request = state.begin(identity, PhpOwner("database", persistent = true))
        val lease = state.publish(request)!!

        val release = state.release(lease)

        assertTrue(release.released)
        assertFalse(release.shouldStop)
    }

    @Test
    fun oldIdentityOwnerCannotAffectNewIdentityOwners() {
        val state = PhpSessionState()
        val oldLease = state.publish(state.begin(PhpIdentity("/project/a", 5510), PhpOwner("old")))!!
        val newLease = state.publish(state.begin(PhpIdentity("/project/b", 5510), PhpOwner("new")))!!

        assertFalse(state.release(oldLease).released)
        assertTrue(state.activeLease() == newLease)
    }

    @Test
    fun reacquireAfterLastTemporaryReleaseUsesNewServiceGeneration() {
        val state = PhpSessionState()
        val identity = PhpIdentity("/project/a", 5510)
        val oldLease = state.publish(state.begin(identity, PhpOwner("old")))!!

        assertTrue(state.release(oldLease).shouldStop)
        val newRequest = state.begin(identity, PhpOwner("new"))

        assertNotEquals(oldLease.serviceGeneration, newRequest.serviceGeneration)
    }
}
