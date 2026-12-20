package com.zfsn.visiodroidstudio.ui.editor.node

import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeTargetStoreTest {
    @Test
    fun mainProcessReadsRecoverableIdentityAndGenerationWrittenByNodeProcess() {
        val directory = Files.createTempDirectory("node-target-store").toFile()
        val nodeProcessStore = NodeTargetStore(directory)
        val target = target(72L, "/projects/adopted")

        nodeProcessStore.persistRecoverable(target)

        val mainProcessSnapshot = NodeTargetStore(directory).read()
        assertEquals(72L, mainProcessSnapshot.highestGeneration)
        assertEquals(target, mainProcessSnapshot.recoverableTarget)
    }

    @Test
    fun generationAllocationUsesPersistentHighWatermarkWhenLocalClockFallsBehind() {
        val directory = Files.createTempDirectory("node-generation-store").toFile()
        val firstProcess = NodeTargetStore(directory)
        firstProcess.persistHighWatermark(9_000L)

        val allocated = NodeTargetStore(directory).allocateGeneration(localGeneration = 100L)

        assertEquals(9_001L, allocated)
        assertEquals(9_001L, firstProcess.read().highestGeneration)
    }

    @Test
    fun concurrentHelpersAllocateDistinctMonotonicGenerationsAcrossStoreInstances() {
        val directory = Files.createTempDirectory("node-generation-concurrent").toFile()
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val first = executor.submit<Long> {
                start.await()
                NodeTargetStore(directory).allocateGeneration(500L)
            }
            val second = executor.submit<Long> {
                start.await()
                NodeTargetStore(directory).allocateGeneration(500L)
            }
            start.countDown()

            val generations = setOf(first.get(), second.get())
            assertEquals(setOf(501L, 502L), generations)
            assertEquals(502L, NodeTargetStore(directory).read().highestGeneration)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun helperAdoptsHealthyPersistedServerTargetAfterMainProcessRecreation() {
        val directory = Files.createTempDirectory("node-target-adoption").toFile()
        val store = NodeTargetStore(directory)
        val target = target(88L, "/projects/healthy")
        store.persistRecoverable(target)
        val state = NodePreviewLeaseState(generationAllocator = { store.allocateGeneration(1L) })

        val lease = state.acquire(
            identity = target.identity,
            owner = "recreated-main",
            adoptedTarget = store.read().recoverableTarget?.toPreviewTarget(),
        )

        assertEquals(target.identity, lease.target.identity)
        assertEquals(target.generation, lease.target.generation)
        assertTrue(state.publish(lease) { true })
    }

    @Test
    fun staleProcessCannotOverwriteOrClearPersistedSuccessorTarget() {
        val directory = Files.createTempDirectory("node-target-stale-process").toFile()
        val store = NodeTargetStore(directory)
        val oldTarget = target(200L, "/projects/old")
        val successor = target(201L, "/projects/successor")
        store.persistRecoverable(oldTarget)
        store.persistRecoverable(successor)

        store.persistRecoverable(oldTarget)
        store.clearRecoverable(oldTarget.generation)

        val snapshot = store.read()
        assertEquals(201L, snapshot.highestGeneration)
        assertEquals(successor, snapshot.recoverableTarget)
    }

    @Test
    fun allocatingHighWatermarkDoesNotChangeRecoverableTargetGeneration() {
        val directory = Files.createTempDirectory("node-target-watermark-separation").toFile()
        val store = NodeTargetStore(directory)
        val running = target(300L, "/projects/running")
        store.persistRecoverable(running)

        assertEquals(301L, store.allocateGeneration(1L))

        val snapshot = store.read()
        assertEquals(301L, snapshot.highestGeneration)
        assertEquals(running, snapshot.recoverableTarget)
    }

    @Test
    fun activeScriptSurvivesMainProcessRecreationWhileHeartbeatLeaseIsFresh() {
        val directory = Files.createTempDirectory("node-script-recovery").toFile()
        val target = target(401L, "/projects/script", NodeProcess.MODE_SCRIPT)
        NodeTargetStore(directory).markStarting(target, nowMillis = 10_000L)
        NodeTargetStore(directory).markRunning(target, nowMillis = 11_000L)

        val recovered = NodeTargetStore(directory).read().activeTarget(
            nowMillis = 20_000L,
            leaseMillis = 15_000L,
        )

        assertEquals(target, recovered)
        assertEquals(7L, recovered?.identity?.snapshotGeneration)
    }

    @Test
    fun startingServerRemainsActiveWhileHttpEndpointIsTemporarilyUnavailable() {
        val directory = Files.createTempDirectory("node-server-starting").toFile()
        val target = target(402L, "/projects/server")
        val store = NodeTargetStore(directory)
        store.markStarting(target, nowMillis = 30_000L)

        val snapshot = store.read()

        assertEquals(NodeTargetActivity.STARTING, snapshot.activity?.status)
        assertEquals(target, snapshot.activeTarget(nowMillis = 35_000L, leaseMillis = 10_000L))
    }

    @Test
    fun naturalExitClearsMatchingActiveTarget() {
        val directory = Files.createTempDirectory("node-natural-exit").toFile()
        val target = target(403L, "/projects/exited", NodeProcess.MODE_SCRIPT)
        val store = NodeTargetStore(directory)
        store.markRunning(target, nowMillis = 40_000L)

        store.markInactive(target.generation)

        assertNull(store.read().recoverableTarget)
        assertNull(store.read().activity)
    }

    @Test
    fun oldGenerationExitCannotClearNewGenerationActivity() {
        val directory = Files.createTempDirectory("node-generation-exit").toFile()
        val oldTarget = target(404L, "/projects/old", NodeProcess.MODE_SCRIPT)
        val successor = target(405L, "/projects/new")
        val store = NodeTargetStore(directory)
        store.markRunning(oldTarget, nowMillis = 50_000L)
        store.markStarting(successor, nowMillis = 51_000L)

        store.markInactive(oldTarget.generation)

        val snapshot = store.read()
        assertEquals(successor, snapshot.recoverableTarget)
        assertEquals(successor.generation, snapshot.activity?.generation)
    }

    @Test
    fun expiredHeartbeatLeaseCanBeReclaimedUnlessIdentityConfirmsServer() {
        val directory = Files.createTempDirectory("node-expired-lease").toFile()
        val target = target(406L, "/projects/expired")
        val store = NodeTargetStore(directory)
        store.markRunning(target, nowMillis = 60_000L)

        val snapshot = store.read()

        assertNull(snapshot.activeTarget(nowMillis = 80_001L, leaseMillis = 20_000L))
        assertEquals(
            target,
            snapshot.activeTarget(nowMillis = 80_001L, leaseMillis = 20_000L, identityConfirmed = true),
        )
        assertTrue(store.reclaimExpired(nowMillis = 80_001L, leaseMillis = 20_000L))
        assertNull(store.read().recoverableTarget)
    }

    private fun target(
        generation: Long,
        path: String,
        runMode: String = NodeProcess.MODE_SERVER,
    ) = NodeProcessTarget(
        generation = generation,
        identity = NodePreviewIdentity(path, 5520, snapshotGeneration = 7L),
        owner = "owner-$generation",
        runMode = runMode,
        sessionId = "session-$generation",
        entryFile = "server.js",
    )
}
