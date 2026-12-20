package com.zfsn.visiodroidstudio.mcp

import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.Executors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class McpEngineLifecycleTest {
    @Test
    fun realKtorEnginesBindMultipleFixedPortsAndSystemPortOnLoopback() = runBlocking {
        val lifecycle = McpEngineLifecycle(this, Dispatchers.IO)
        val fixedPorts = List(3) { ServerSocket(0).use { it.localPort } }

        try {
            (fixedPorts + 0).forEachIndexed { index, port ->
                val running = lifecycle.start("session-$index") { ktorEngine(port) }
                assertTrue(running.port > 0)
                Socket("127.0.0.1", running.port).use { socket ->
                    assertTrue(socket.inetAddress.isLoopbackAddress)
                }
            }
        } finally {
            lifecycle.stop()
        }
    }

    @Test
    fun startupDoesNotPublishBeforeEngineReportsConnectorReady() = runBlocking {
        val startEntered = CompletableDeferred<Unit>()
        val connectorReady = CompletableDeferred<Unit>()
        val callbacks = mutableListOf<McpRunningEngine>()
        val lifecycle = McpEngineLifecycle(this, Dispatchers.IO)

        val startup = lifecycle.startAsync(
            sessionId = "waiting",
            factory = {
                object : McpEngine {
                    override suspend fun start(): Int {
                        startEntered.complete(Unit)
                        connectorReady.await()
                        return 12345
                    }

                    override fun stop() = Unit
                }
            },
            onRunning = callbacks::add
        )
        startEntered.await()

        assertTrue(callbacks.isEmpty())
        assertFalse(lifecycle.isRunning("waiting"))

        connectorReady.complete(Unit)
        withTimeout(5_000) { startup.join() }
        assertEquals(listOf(McpRunningEngine("waiting", 12345)), callbacks)
        assertTrue(lifecycle.isRunning("waiting"))
        lifecycle.stop()
    }

    @Test
    fun occupiedRealPortFailsWithoutEnteringRunningState() = runBlocking {
        ServerSocket(0).use { occupied ->
            val port = occupied.localPort
            val failures = mutableListOf<Throwable>()
            val callbacks = mutableListOf<McpRunningEngine>()
            val lifecycle = McpEngineLifecycle(this, Dispatchers.IO)

            val startup = lifecycle.startAsync(
                sessionId = "occupied",
                factory = { ktorEngine(port) },
                onRunning = callbacks::add,
                onFailure = failures::add
            )
            withTimeout(5_000) { startup.join() }

            assertTrue(callbacks.isEmpty())
            assertTrue(failures.isNotEmpty())
            assertFalse(lifecycle.isRunning("occupied"))
        }
    }

    @Test
    fun supersededSessionCannotPublishAfterCurrentSession() = runBlocking {
        val oldStartEntered = CountDownLatch(1)
        val releaseOldStart = CountDownLatch(1)
        val callbacks = mutableListOf<McpRunningEngine>()
        val lifecycle = McpEngineLifecycle(this, Dispatchers.IO)

        val old = lifecycle.startAsync(
            sessionId = "old",
            factory = {
                object : McpEngine {
                    override suspend fun start(): Int {
                        oldStartEntered.countDown()
                        releaseOldStart.await()
                        return 12344
                    }

                    override fun stop() = Unit
                }
            },
            onRunning = callbacks::add
        )
        oldStartEntered.await()
        val current = lifecycle.startAsync(
            sessionId = "current",
            factory = { recordingEngine("current", mutableListOf()) },
            onRunning = callbacks::add
        )
        releaseOldStart.countDown()

        withTimeout(5_000) {
            old.join()
            current.join()
        }
        assertEquals(listOf(McpRunningEngine("current", 12345)), callbacks)
        assertTrue(lifecycle.isRunning("current"))
        lifecycle.stop()
    }

    @Test
    fun supersededSessionPublishesNeitherRunningNorFailureWhileCurrentSessionRuns() = runBlocking {
        val oldStartEntered = CountDownLatch(1)
        val releaseOldStart = CountDownLatch(1)
        val oldRunning = mutableListOf<McpRunningEngine>()
        val oldFailures = mutableListOf<Throwable>()
        val currentRunning = mutableListOf<McpRunningEngine>()
        val lifecycle = McpEngineLifecycle(this, Dispatchers.IO)

        val old = lifecycle.startAsync(
            sessionId = "old",
            factory = {
                object : McpEngine {
                    override suspend fun start(): Int {
                        oldStartEntered.countDown()
                        releaseOldStart.await()
                        return 12344
                    }

                    override fun stop() = Unit
                }
            },
            onRunning = oldRunning::add,
            onFailure = oldFailures::add
        )
        oldStartEntered.await()
        val current = lifecycle.startAsync(
            sessionId = "current",
            factory = { recordingEngine("current", mutableListOf()) },
            onRunning = currentRunning::add
        )
        releaseOldStart.countDown()

        withTimeout(5_000) {
            old.join()
            current.join()
        }
        assertTrue(oldRunning.isEmpty())
        assertTrue(oldFailures.isEmpty())
        assertEquals(listOf(McpRunningEngine("current", 12345)), currentRunning)
        assertTrue(lifecycle.isRunning("current"))
        lifecycle.stop()
    }

    @Test
    fun newerSessionStartingAfterFailureValidationSuppressesOldFailureCallback() = runBlocking {
        val oldFailureValidated = CountDownLatch(1)
        val releaseOldFailure = CountDownLatch(1)
        val oldFailures = mutableListOf<Throwable>()
        val currentRunning = mutableListOf<McpRunningEngine>()
        val lifecycle = McpEngineLifecycle(
            scope = this,
            dispatcher = Dispatchers.IO,
            beforeFailurePublication = {
                oldFailureValidated.countDown()
                releaseOldFailure.await()
            }
        )

        val old = lifecycle.startAsync(
            sessionId = "old",
            factory = {
                object : McpEngine {
                    override suspend fun start(): Int = throw IllegalStateException("old failed")
                    override fun stop() = Unit
                }
            },
            onFailure = oldFailures::add
        )
        oldFailureValidated.await()
        val current = lifecycle.startAsync(
            sessionId = "current",
            factory = { recordingEngine("current", mutableListOf()) },
            onRunning = currentRunning::add
        )
        withTimeout(5_000) { current.join() }
        releaseOldFailure.countDown()

        withTimeout(5_000) { old.join() }
        assertTrue(oldFailures.isEmpty())
        assertEquals(listOf(McpRunningEngine("current", 12345)), currentRunning)
        assertTrue(lifecycle.isRunning("current"))
        lifecycle.stop()
    }

    @Test
    fun consecutiveStartsFullyStopOldEngineBeforeStartingNewEngine() = runBlocking {
        val events = Collections.synchronizedList(mutableListOf<String>())
        val lifecycle = McpEngineLifecycle(this, Dispatchers.IO)

        lifecycle.start("first") { recordingEngine("first", events) }
        lifecycle.start("second") { recordingEngine("second", events) }

        assertEquals(listOf("start:first", "stop:first", "start:second"), events)
        lifecycle.stop()
    }

    @Test
    fun stopDuringStartupPreventsEnginePublicationAndStopsCandidate() = runBlocking {
        val startEntered = CountDownLatch(1)
        val releaseStart = CountDownLatch(1)
        val stopped = CompletableDeferred<Unit>()
        val lifecycle = McpEngineLifecycle(this, Dispatchers.IO)

        val startup = lifecycle.startAsync("slow", factory = {
            object : McpEngine {
                override suspend fun start(): Int {
                    startEntered.countDown()
                    releaseStart.await()
                    return 12345
                }

                override fun stop() {
                    stopped.complete(Unit)
                }
            }
        })
        startEntered.await()

        val stop = lifecycle.stopAsync()
        releaseStart.countDown()

        withTimeout(5_000) {
            stop.join()
            startup.join()
            stopped.await()
        }
        assertFalse(lifecycle.isRunning("slow"))
    }

    @Test
    fun staleStartJobRunningAfterNewerJobCannotStopNewEngine() = runBlocking {
        val dispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        val blockerStarted = CountDownLatch(1)
        val releaseBlocker = CountDownLatch(1)
        val events = mutableListOf<String>()
        val lifecycle = McpEngineLifecycle(this, dispatcher)

        try {
            val blocker = launch(dispatcher) {
                blockerStarted.countDown()
                releaseBlocker.await()
            }
            blockerStarted.await()
            val stale = lifecycle.startAsync("stale", factory = { recordingEngine("stale", events) })
            lifecycle.start("current") { recordingEngine("current", events) }
            releaseBlocker.countDown()

            withTimeout(5_000) {
                blocker.join()
                stale.join()
            }
            assertEquals(listOf("start:current"), events)
            assertTrue(lifecycle.isRunning("current"))
            lifecycle.stop()
        } finally {
            releaseBlocker.countDown()
            dispatcher.close()
        }
    }

    @Test
    fun queuedStopRunningAfterNewerStartCannotStopNewEngine() = runBlocking {
        val dispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        val blockerStarted = CountDownLatch(1)
        val releaseBlocker = CountDownLatch(1)
        val events = mutableListOf<String>()
        val lifecycle = McpEngineLifecycle(this, dispatcher)

        try {
            lifecycle.start("first") { recordingEngine("first", events) }
            val blocker = launch(dispatcher) {
                blockerStarted.countDown()
                releaseBlocker.await()
            }
            blockerStarted.await()
            val staleStop = lifecycle.stopAsync()
            lifecycle.start("current") { recordingEngine("current", events) }
            releaseBlocker.countDown()

            withTimeout(5_000) {
                blocker.join()
                staleStop.join()
            }
            assertEquals(listOf("start:first", "stop:first", "start:current"), events)
            assertTrue(lifecycle.isRunning("current"))
            lifecycle.stop()
        } finally {
            releaseBlocker.countDown()
            dispatcher.close()
        }
    }

    @Test
    fun stopInsertedAfterGenerationValidationPreventsPublicationAndCallback() = runBlocking {
        val validated = CountDownLatch(1)
        val releasePublication = CountDownLatch(1)
        val callbacks = mutableListOf<McpRunningEngine>()
        val lifecycle = McpEngineLifecycle(this, Dispatchers.IO) {
            validated.countDown()
            releasePublication.await()
        }

        val startup = lifecycle.startAsync(
            sessionId = "interrupted",
            factory = { recordingEngine("interrupted", mutableListOf()) },
            onRunning = callbacks::add
        )
        validated.await()
        val stop = lifecycle.stopAsync()
        releasePublication.countDown()

        withTimeout(5_000) {
            startup.join()
            stop.join()
        }
        assertFalse(lifecycle.isRunning("interrupted"))
        assertTrue(callbacks.isEmpty())
    }

    @Test
    fun destroyStopClearsPublishedEngineEvenWhenEngineStopThrows() = runBlocking {
        val lifecycle = McpEngineLifecycle(this, Dispatchers.IO)
        lifecycle.start("throwing") {
            object : McpEngine {
                override suspend fun start(): Int = 12345
                override fun stop() = throw IllegalStateException("stop failed")
            }
        }

        val failure = runCatching { lifecycle.stopForDestroy() }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertFalse(lifecycle.isRunning("throwing"))
    }

    @Test
    fun startupTimeoutFiresWhenEngineNeverBinds() = runBlocking {
        val lifecycle = McpEngineLifecycle(this, Dispatchers.IO, startupTimeoutMs = 200L)
        val failures = mutableListOf<Throwable>()

        val startup = lifecycle.startAsync(
            sessionId = "timeout",
            factory = {
                object : McpEngine {
                    override suspend fun start(): Int {
                        delay(5_000)
                        return 12345
                    }

                    override fun stop() = Unit
                }
            },
            onFailure = failures::add
        )

        withTimeout(5_000) { startup.join() }

        assertTrue(failures.any { it is McpStartupTimeoutException })
        assertFalse(lifecycle.isRunning("timeout"))
    }

    @Test
    fun startupTimeoutReportsStageForClassification() = runBlocking {
        val lifecycle = McpEngineLifecycle(this, Dispatchers.IO, startupTimeoutMs = 100L)
        val diagnostic = mutableListOf<McpDiagnostic>()

        val startup = lifecycle.startAsync(
            sessionId = "timeout-diag",
            factory = {
                object : McpEngine {
                    override suspend fun start(): Int {
                        delay(5_000)
                        return 12345
                    }

                    override fun stop() = Unit
                }
            },
            onFailure = { error -> diagnostic += McpStartupError.classify(error, 8766) }
        )

        withTimeout(5_000) { startup.join() }

        assertEquals(1, diagnostic.size)
        assertEquals("startup_timeout", diagnostic.single().code)
        assertEquals("binding", diagnostic.single().stage)
    }

    @Test
    fun factoryLinkageErrorRetriesOnceAndSucceeds() = runBlocking {
        val events = mutableListOf<String>()
        val callbacks = mutableListOf<McpRunningEngine>()
        val lifecycle = McpEngineLifecycle(this, Dispatchers.IO)
        var factoryCalls = 0
        val startup = lifecycle.startAsync(
            sessionId = "linkage-factory",
            factory = {
                factoryCalls++
                if (factoryCalls == 1) {
                    events += "factory-throws"
                    throw NoClassDefFoundError("io.ktor.server.cio.CIO")
                }
                events += "factory-ok"
                recordingEngine("linkage-factory", events)
            },
            onRunning = callbacks::add
        )
        withTimeout(5_000) { startup.join() }
        assertEquals(2, factoryCalls)
        assertEquals(listOf("factory-throws", "factory-ok", "start:linkage-factory"), events)
        assertEquals(listOf(McpRunningEngine("linkage-factory", 12345)), callbacks)
        assertTrue(lifecycle.isRunning("linkage-factory"))
        lifecycle.stop()
    }

    @Test
    fun engineStartLinkageErrorRetriesOnceAndSucceeds() = runBlocking {
        val events = mutableListOf<String>()
        val callbacks = mutableListOf<McpRunningEngine>()
        val lifecycle = McpEngineLifecycle(this, Dispatchers.IO)
        var startCalls = 0
        val startup = lifecycle.startAsync(
            sessionId = "linkage-start",
            factory = {
                object : McpEngine {
                    override suspend fun start(): Int {
                        startCalls++
                        if (startCalls == 1) {
                            events += "start-throws"
                            throw NoClassDefFoundError("io.ktor.server.cio.CIO")
                        }
                        events += "start-ok"
                        return 12345
                    }

                    override fun stop() = Unit
                }
            },
            onRunning = callbacks::add
        )
        withTimeout(5_000) { startup.join() }
        assertEquals(2, startCalls)
        assertEquals(listOf("start-throws", "start-ok"), events)
        assertEquals(listOf(McpRunningEngine("linkage-start", 12345)), callbacks)
        assertTrue(lifecycle.isRunning("linkage-start"))
        lifecycle.stop()
    }

    @Test
    fun factoryLinkageErrorTwicePropagatesFailure() = runBlocking {
        val failures = mutableListOf<Throwable>()
        val callbacks = mutableListOf<McpRunningEngine>()
        val lifecycle = McpEngineLifecycle(this, Dispatchers.IO)
        var factoryCalls = 0
        val startup = lifecycle.startAsync(
            sessionId = "linkage-twice",
            factory = {
                factoryCalls++
                throw NoClassDefFoundError("io.ktor.server.cio.CIO")
            },
            onRunning = callbacks::add,
            onFailure = failures::add
        )
        withTimeout(10_000) { startup.join() }
        assertEquals(4, factoryCalls)
        assertTrue(failures.any { it is NoClassDefFoundError })
        assertTrue(callbacks.isEmpty())
        assertFalse(lifecycle.isRunning("linkage-twice"))
    }

    private fun ktorEngine(port: Int): McpEngine {
        val engine = embeddedServer(CIO, host = "127.0.0.1", port = port) {}
        return engine.asMcpEngine()
    }

    private fun recordingEngine(name: String, events: MutableList<String>): McpEngine = object : McpEngine {
        override suspend fun start(): Int {
            events += "start:$name"
            return 12345
        }

        override fun stop() {
            events += "stop:$name"
        }
    }

}
