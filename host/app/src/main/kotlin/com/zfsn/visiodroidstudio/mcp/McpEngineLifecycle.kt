package com.zfsn.visiodroidstudio.mcp

import io.ktor.server.engine.ApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

internal interface McpEngine {
    suspend fun start(): Int
    fun stop()
}

internal data class McpRunningEngine(val sessionId: String, val port: Int)

internal class McpStartupTimeoutException(timeoutMs: Long) :
    RuntimeException("MCP startup timed out after ${timeoutMs}ms")

internal class McpEngineReadinessException(message: String, cause: Throwable?) :
    RuntimeException(message, cause)

internal fun <TEngine : ApplicationEngine, TConfiguration : ApplicationEngine.Configuration>
    EmbeddedServer<TEngine, TConfiguration>.asMcpEngine(): McpEngine = object : McpEngine {
    override suspend fun start(): Int {
        android.util.Log.i("MCP", "正在启动 Ktor 引擎...")
        this@asMcpEngine.start(wait = false)
        android.util.Log.i("MCP", "引擎已启动，等待端口绑定...")
        val connector = try {
            this@asMcpEngine.engine.resolvedConnectors().singleOrNull()
        } catch (error: Throwable) {
            throw McpEngineReadinessException("connector resolution failed", error)
        }
        val port = connector?.port
            ?: throw McpEngineReadinessException("no connector resolved", null)
        android.util.Log.i("MCP", "端口绑定成功: $port")
        return port
    }

    override fun stop() {
        this@asMcpEngine.stop(500, 1_500)
    }
}

internal class McpEngineLifecycle(
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher,
    private val startupTimeoutMs: Long = DEFAULT_STARTUP_TIMEOUT_MS,
    private val beforeFailurePublication: () -> Unit = {},
    private val beforePublication: () -> Unit = {}
) {
    private data class Running(val generation: Long, val sessionId: String, val engine: McpEngine, val port: Int)

    private val mutex = Mutex()
    private var generation = 0L
    private var running: Running? = null

    suspend fun start(sessionId: String, factory: () -> McpEngine): McpRunningEngine {
        val requestedGeneration = synchronized(this) { ++generation }
        return startGeneration(requestedGeneration, sessionId, factory).engine
    }

    fun startAsync(
        sessionId: String,
        factory: () -> McpEngine,
        onRunning: (McpRunningEngine) -> Unit = {},
        onFailure: (Throwable) -> Unit = {}
    ): Job {
        val requestedGeneration = synchronized(this) { ++generation }
        return scope.launch(dispatcher) {
            runCatching { startGeneration(requestedGeneration, sessionId, factory) }
                .onSuccess { started ->
                    synchronized(this@McpEngineLifecycle) {
                        if (started.generation == generation && running?.generation == started.generation) {
                            onRunning(started.engine)
                        }
                    }
                }
                .onFailure { error ->
                    when (error) {
                        is McpStartupSupersededException -> Unit
                        is CancellationException -> {
                            currentCoroutineContext().ensureActive()
                            beforeFailurePublication()
                            synchronized(this@McpEngineLifecycle) {
                                if (requestedGeneration == generation) onFailure(error)
                            }
                        }
                        else -> {
                            beforeFailurePublication()
                            synchronized(this@McpEngineLifecycle) {
                                if (requestedGeneration == generation) onFailure(error)
                            }
                        }
                    }
                }
        }
    }

    suspend fun stop() {
        synchronized(this) { generation++ }
        mutex.withLock { stopRunning() }
    }

    fun stopAsync(onStopped: () -> Unit = {}): Job {
        val requestedGeneration = synchronized(this) { ++generation }
        return scope.launch(dispatcher) {
            val stopped = mutex.withLock {
                if (synchronized(this@McpEngineLifecycle) { requestedGeneration != generation }) return@withLock false
                stopRunning()
                true
            }
            if (stopped) onStopped()
        }
    }

    fun isRunning(sessionId: String): Boolean = synchronized(this) { running?.sessionId == sessionId }

    fun stopForDestroy() {
        synchronized(this) { generation++ }
        stopRunning()
    }

    private suspend fun startGeneration(
        requestedGeneration: Long,
        sessionId: String,
        factory: () -> McpEngine
    ): Started = mutex.withLock {
        if (synchronized(this) { requestedGeneration != generation }) throw McpStartupSupersededException()
        stopRunning()
        val engine = try {
            factory()
        } catch (error: LinkageError) {
            android.util.Log.w(
                "MCP",
                "首次引擎创建遇到 LinkageError，自动重试: ${error::class.java.name}: ${error.message}"
            )
            retryLinkageError(LINKAGE_ERROR_MAX_RETRIES, LINKAGE_ERROR_RETRY_DELAY_MS) { factory() }
        }
        try {
            val port = withTimeoutOrNull(startupTimeoutMs) {
                try {
                    engine.start()
                } catch (error: LinkageError) {
                    android.util.Log.w(
                        "MCP",
                        "首次引擎启动遇到 LinkageError，自动重试: ${error::class.java.name}: ${error.message}"
                    )
                    retryLinkageError(LINKAGE_ERROR_MAX_RETRIES, LINKAGE_ERROR_RETRY_DELAY_MS) { engine.start() }
                }
            } ?: throw McpStartupTimeoutException(startupTimeoutMs)
            beforePublication()
            val published = synchronized(this) {
                if (requestedGeneration != generation) false
                else {
                    running = Running(requestedGeneration, sessionId, engine, port)
                    true
                }
            }
            if (!published) {
                engine.stop()
                throw McpStartupSupersededException()
            }
            Started(requestedGeneration, McpRunningEngine(sessionId, port))
        } catch (error: Throwable) {
            runCatching { engine.stop() }
            throw error
        }
    }

    private data class Started(val generation: Long, val engine: McpRunningEngine)

    private fun stopRunning() {
        val previous = synchronized(this) { running.also { running = null } }
        previous?.engine?.stop()
    }

    companion object {
        const val DEFAULT_STARTUP_TIMEOUT_MS = 30_000L
        const val LINKAGE_ERROR_RETRY_DELAY_MS = 500L
        const val LINKAGE_ERROR_MAX_RETRIES = 3

        private inline fun <T> retryLinkageError(maxRetries: Int, baseDelayMs: Long, block: () -> T): T {
            var lastError: Throwable? = null
            for (attempt in 1..maxRetries) {
                Thread.sleep(baseDelayMs * attempt)
                try {
                    return block()
                } catch (error: LinkageError) {
                    lastError = error
                    android.util.Log.w("MCP", "LinkageError 重试 $attempt/$maxRetries: ${error::class.java.name}: ${error.message}")
                }
            }
            throw lastError ?: LinkageError("retry exhausted")
        }
    }
}

internal class McpStartupSupersededException : RuntimeException()
