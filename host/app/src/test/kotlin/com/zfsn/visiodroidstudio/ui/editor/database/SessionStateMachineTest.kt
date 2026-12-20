package com.zfsn.visiodroidstudio.ui.editor.database

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionStateMachineTest {
    @Test
    fun stopCancelsBlockedStartBeforeWaitingForStartGate() {
        val operations = FakeOperations().apply { blockPrepare = true }
        val machine = SessionStateMachine(operations)
        val startFailure = AtomicReference<Throwable?>()
        val starter = Thread {
            runCatching { machine.start(Identity("A", 3306), startPhp = true) }
                .onFailure(startFailure::set)
        }.also { it.start() }
        assertTrue(operations.prepareEntered.await(1, TimeUnit.SECONDS))

        val stopResult = AtomicReference<SessionStopResult>()
        val stopper = Thread { stopResult.set(machine.stop()) }.also { it.start() }

        assertTrue(operations.firstStopCalled.await(1, TimeUnit.SECONDS))
        assertTrue(stopper.isAlive)
        operations.releasePrepare.countDown()
        starter.join(2_000L)
        stopper.join(2_000L)

        assertTrue(startFailure.get() is SessionStartCancelledException)
        assertTrue(stopResult.get().stopped)
        assertEquals(2, operations.stopCalls)
        assertNull(machine.snapshot().activeIdentity)
        assertNull(machine.snapshot().startingIdentity)
    }

    @Test
    fun stopCancelsStartThatEntersAfterFirstStopBegins() {
        val operations = FakeOperations().apply { blockFirstStop = true }
        val machine = SessionStateMachine(operations)
        val stopResult = AtomicReference<SessionStopResult>()
        val startFailure = AtomicReference<Throwable?>()
        val stopper = Thread { stopResult.set(machine.stop()) }.also { it.start() }
        assertTrue(operations.firstStopCalled.await(1, TimeUnit.SECONDS))

        val starter = Thread {
            runCatching { machine.start(Identity("late-start", 3306), startPhp = true) }
                .onFailure(startFailure::set)
        }.also { it.start() }
        starter.join(2_000L)

        operations.releaseFirstStop.countDown()
        stopper.join(2_000L)

        assertTrue(startFailure.get() is SessionStartCancelledException)
        assertTrue(stopResult.get().stopped)
        assertEquals(2, operations.stopCalls)
        assertNull(machine.snapshot().activeIdentity)
        assertNull(machine.snapshot().startingIdentity)
    }

    @Test
    fun newestOfQueuedAtoBtoCStartsAndOlderAttemptsStayCancelled() {
        val operations = FakeOperations().apply { blockPrepare = true }
        val machine = SessionStateMachine(operations)
        val a = Thread { runCatching { machine.start(Identity("A", 3306), true) } }.also { it.start() }
        assertTrue(operations.prepareEntered.await(1, TimeUnit.SECONDS))

        val b = Thread { runCatching { machine.start(Identity("B", 3306), true) } }.also { it.start() }
        awaitStarting(machine, Identity("B", 3306))
        val c = Thread { runCatching { machine.start(Identity("C", 3306), true) } }.also { it.start() }
        awaitStarting(machine, Identity("C", 3306))

        operations.releasePrepare.countDown()
        listOf(a, b, c).forEach { it.join(2_000L) }

        assertEquals(listOf(Identity("C", 3306)), operations.databaseStarts)
        assertEquals(Identity("C", 3306), machine.snapshot().activeIdentity)
        assertNull(machine.snapshot().startingIdentity)
    }

    @Test
    fun sameProjectWithChangedPortStopsPreviousIdentity() {
        val operations = FakeOperations()
        val machine = SessionStateMachine(operations)

        machine.start(Identity("same-project", 3306), true)
        machine.start(Identity("same-project", 3307), true)

        assertEquals(1, operations.stopCalls)
        assertEquals(listOf(Identity("same-project", 3306), Identity("same-project", 3307)), operations.databaseStarts)
        assertEquals(Identity("same-project", 3307), machine.snapshot().activeIdentity)
    }

    @Test
    fun stopReportsTimeoutWhenProcessesRemainPendingAfterGateDrain() {
        val operations = FakeOperations().apply {
            stopResults += SessionStopResult(false, false)
            stopResults += SessionStopResult(true, true)
            pending = true
        }
        val machine = SessionStateMachine(operations)

        val result = machine.stop()

        assertFalse(result.stopped)
        assertTrue(result.pendingOrStarting)
        assertEquals(2, operations.stopCalls)
    }

    @Test
    fun failedStopBlocksAnotherStartUntilALaterStopSucceeds() {
        val operations = FakeOperations().apply {
            stopResults += SessionStopResult(false, false)
            stopResults += SessionStopResult(false, false)
            pending = true
        }
        val machine = SessionStateMachine(operations)

        val firstStop = machine.stop()
        val blockedStart = runCatching { machine.start(Identity("B", 3306), startPhp = true) }.exceptionOrNull()

        assertFalse(firstStop.stopped)
        assertTrue(blockedStart is SessionStartBlockedException)
        assertTrue(blockedStart?.message.orEmpty().contains(firstStop.detail))
        assertEquals(0, operations.prepareCalls)
        assertTrue(operations.databaseStarts.isEmpty())
        assertTrue(operations.phpStarts.isEmpty())

        operations.pending = false
        val secondStop = machine.stop()
        assertTrue(secondStop.stopped)

        machine.start(Identity("B", 3306), startPhp = true)
        assertEquals(1, operations.prepareCalls)
        assertEquals(listOf(Identity("B", 3306)), operations.databaseStarts)
        assertEquals(listOf(Identity("B", 3306)), operations.phpStarts)
    }

    @Test
    fun failedReplacementStopBlocksCurrentAndLaterStartsUntilExplicitStopSucceeds() {
        val operations = FakeOperations()
        val machine = SessionStateMachine(operations)
        machine.start(Identity("A", 3306), startPhp = true)
        operations.stopResults += SessionStopResult(false, true)

        val bFailure = runCatching { machine.start(Identity("B", 3306), startPhp = true) }.exceptionOrNull()
        val cFailure = runCatching { machine.start(Identity("C", 3306), startPhp = true) }.exceptionOrNull()

        assertTrue(bFailure is SessionStartBlockedException)
        assertTrue(cFailure is SessionStartBlockedException)
        assertEquals(listOf(Identity("A", 3306)), operations.databaseStarts)
        assertEquals(1, operations.prepareCalls)

        val stopResult = machine.stop()
        assertTrue(stopResult.stopped)

        machine.start(Identity("C", 3306), startPhp = true)
        assertEquals(listOf(Identity("A", 3306), Identity("C", 3306)), operations.databaseStarts)
        assertEquals(2, operations.prepareCalls)
    }

    @Test
    fun failedCleanupAfterStartErrorBlocksLaterStartsUntilExplicitStopSucceeds() {
        val operations = FakeOperations().apply {
            databaseFailure = IllegalStateException("database failed")
            stopResults += SessionStopResult(false, true)
        }
        val machine = SessionStateMachine(operations)

        val startFailure = runCatching { machine.start(Identity("A", 3306), startPhp = true) }.exceptionOrNull()
        operations.databaseFailure = null
        val blockedStart = runCatching { machine.start(Identity("B", 3306), startPhp = true) }.exceptionOrNull()

        assertEquals("database failed", startFailure?.message)
        assertTrue(blockedStart is SessionStartBlockedException)
        assertTrue(blockedStart?.message.orEmpty().contains("PHP 进程停止超时"))
        assertEquals(1, operations.prepareCalls)

        assertTrue(machine.stop().stopped)
        machine.start(Identity("B", 3306), startPhp = true)
        assertEquals(listOf(Identity("B", 3306)), operations.databaseStarts)
    }

    @Test
    fun cancelledStartCannotPublishAfterDatabaseCreationReturnsLate() {
        val operations = FakeOperations().apply { blockDatabaseStart = true }
        val machine = SessionStateMachine(operations)
        val failure = AtomicReference<Throwable?>()
        val starter = Thread {
            runCatching { machine.start(Identity("late", 3306), true) }
                .onFailure(failure::set)
        }.also { it.start() }
        assertTrue(operations.databaseEntered.await(1, TimeUnit.SECONDS))

        val stopper = Thread { machine.stop() }.also { it.start() }
        assertTrue(operations.firstStopCalled.await(1, TimeUnit.SECONDS))
        operations.releaseDatabase.countDown()
        starter.join(2_000L)
        stopper.join(2_000L)

        assertTrue(failure.get() is SessionStartCancelledException)
        assertNull(machine.snapshot().activeIdentity)
        assertEquals(0, operations.phpStarts.size)
        assertTrue(operations.stopCalls >= 2)
    }

    @Test
    fun externalCancellationProbeReachesDatabaseReadinessLoop() {
        var current = true
        val operations = FakeOperations().apply {
            probeDatabaseCancellation = true
            beforeDatabaseProbe = { current = false }
        }
        val machine = SessionStateMachine(operations)

        val failure = runCatching {
            machine.start(Identity("preview", 3306), startPhp = true) {
                if (!current) throw SessionStartCancelledException()
            }
        }.exceptionOrNull()

        assertTrue(failure is SessionStartCancelledException)
        assertTrue(operations.externalProbeReachedDatabase)
        assertTrue(operations.phpStarts.isEmpty())
    }

    @Test
    fun concurrentSameIdentityStartsShareOnePendingAttemptAndResult() {
        val operations = FakeOperations().apply { blockDatabaseStart = true }
        val machine = SessionStateMachine(operations)
        val firstResult = AtomicReference<String?>()
        val secondResult = AtomicReference<String?>()
        val firstFailure = AtomicReference<Throwable?>()
        val secondFailure = AtomicReference<Throwable?>()
        val identity = Identity("same", 3306)

        val first = Thread {
            runCatching { machine.start(identity, startPhp = true) }
                .onSuccess(firstResult::set)
                .onFailure(firstFailure::set)
        }.also { it.start() }
        assertTrue(operations.databaseEntered.await(1, TimeUnit.SECONDS))

        val second = Thread {
            runCatching { machine.start(identity, startPhp = true) }
                .onSuccess(secondResult::set)
                .onFailure(secondFailure::set)
        }.also { it.start() }
        Thread.sleep(100L)
        assertTrue(second.isAlive)

        operations.releaseDatabase.countDown()
        first.join(2_000L)
        second.join(2_000L)

        assertNull(firstFailure.get())
        assertNull(secondFailure.get())
        assertEquals("same", firstResult.get())
        assertEquals(firstResult.get(), secondResult.get())
        assertEquals(1, operations.prepareCalls)
        assertEquals(listOf(identity), operations.databaseStarts)
        assertEquals(listOf(identity), operations.phpStarts)
        assertEquals(0, operations.stopCalls)
        assertEquals(identity, machine.snapshot().activeIdentity)
    }

    private fun awaitStarting(machine: SessionStateMachine<Identity, String>, identity: Identity) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
        while (machine.snapshot().startingIdentity != identity && System.nanoTime() < deadline) Thread.yield()
        assertEquals(identity, machine.snapshot().startingIdentity)
    }

    private data class Identity(val project: String, val port: Int)

    private class FakeOperations : SessionLifecycleOperations<Identity, String> {
        val prepareEntered = CountDownLatch(1)
        val releasePrepare = CountDownLatch(1)
        val databaseEntered = CountDownLatch(1)
        val releaseDatabase = CountDownLatch(1)
        val firstStopCalled = CountDownLatch(1)
        val releaseFirstStop = CountDownLatch(1)
        val databaseStarts = mutableListOf<Identity>()
        val phpStarts = mutableListOf<Identity>()
        val stopResults = ArrayDeque<SessionStopResult>()
        @Volatile var blockPrepare = false
        @Volatile var blockDatabaseStart = false
        @Volatile var blockFirstStop = false
        @Volatile var pending = false
        @Volatile var databaseFailure: Exception? = null
        @Volatile var probeDatabaseCancellation = false
        @Volatile var externalProbeReachedDatabase = false
        var beforeDatabaseProbe: () -> Unit = {}
        @Volatile var stopCalls = 0
        @Volatile var prepareCalls = 0

        override fun stopProcesses(): SessionStopResult {
            stopCalls += 1
            firstStopCalled.countDown()
            if (blockFirstStop && stopCalls == 1) releaseFirstStop.await(2, TimeUnit.SECONDS)
            return if (stopResults.isEmpty()) SessionStopResult(true, true) else stopResults.removeFirst()
        }

        override fun hasPendingOrStarting(): Boolean = pending

        override fun prepare(identity: Identity, ensureCurrent: () -> Unit) {
            prepareCalls += 1
            if (blockPrepare) {
                prepareEntered.countDown()
                releasePrepare.await(2, TimeUnit.SECONDS)
                blockPrepare = false
            }
        }

        override fun startDatabase(identity: Identity, ensureCurrent: () -> Unit): String {
            if (probeDatabaseCancellation) {
                beforeDatabaseProbe()
                externalProbeReachedDatabase = true
                ensureCurrent()
            }
            if (blockDatabaseStart) {
                databaseEntered.countDown()
                releaseDatabase.await(2, TimeUnit.SECONDS)
                blockDatabaseStart = false
            }
            databaseFailure?.let { throw it }
            databaseStarts += identity
            return identity.project
        }

        override fun startPhp(identity: Identity, ensureCurrent: () -> Unit) {
            phpStarts += identity
        }
    }
}
