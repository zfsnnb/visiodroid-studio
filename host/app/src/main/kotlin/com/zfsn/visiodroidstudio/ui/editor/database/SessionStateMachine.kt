package com.zfsn.visiodroidstudio.ui.editor.database

internal data class SessionStopResult(
    val phpStopped: Boolean,
    val databaseStopped: Boolean,
    val pendingOrStarting: Boolean = false,
) {
    val stopped: Boolean = phpStopped && databaseStopped && !pendingOrStarting
    val detail: String = when {
        stopped -> "PHP 与 MariaDB 已停止"
        pendingOrStarting -> "PHP 或 MariaDB 仍有待处理启动"
        !phpStopped && !databaseStopped -> "PHP 与 MariaDB 进程停止超时"
        !phpStopped -> "PHP 进程停止超时"
        else -> "MariaDB 进程停止超时"
    }
}

internal interface SessionLifecycleOperations<I, R> {
    fun stopProcesses(): SessionStopResult
    fun hasPendingOrStarting(): Boolean
    fun prepare(identity: I, ensureCurrent: () -> Unit)
    fun startDatabase(identity: I, ensureCurrent: () -> Unit): R
    fun startPhp(identity: I, ensureCurrent: () -> Unit)
}

internal class SessionStartCancelledException : IllegalStateException("数据库会话启动已取消")
internal class SessionStartBlockedException(detail: String) :
    IllegalStateException("上次停止未完成，数据库会话暂时无法启动：$detail")

internal class SessionStateMachine<I, R>(
    private val operations: SessionLifecycleOperations<I, R>,
) {
    private val stateLock = Any()
    private val startGate = Any()
    private var generation = 0L
    private var activeIdentity: I? = null
    private var startingIdentity: I? = null
    private var activeResult: R? = null
    private var stopping = false
    private var stoppingFailed: SessionStopResult? = null

    data class Snapshot<I>(
        val activeIdentity: I?,
        val startingIdentity: I?,
    )

    private data class StartAttempt<I>(
        val generation: Long,
        val identity: I,
        val stopPrevious: Boolean,
        val reuseExisting: Boolean,
    )

    fun start(identity: I, startPhp: Boolean, ensureExternalCurrent: () -> Unit = {}): R {
        val attempt = beginStart(identity)
        val ensureStartCurrent = {
            ensureExternalCurrent()
            ensureCurrent(attempt)
        }
        return synchronized(startGate) {
            try {
                ensureStartCurrent()
                if (attempt.reuseExisting) {
                    return@synchronized synchronized(stateLock) {
                        if (activeIdentity != identity) throw SessionStartCancelledException()
                        @Suppress("UNCHECKED_CAST")
                        activeResult as R
                    }
                }
                if (attempt.stopPrevious) {
                    val stopResult = operations.stopProcesses()
                    recordStopResult(stopResult)
                    if (!stopResult.stopped) throw SessionStartBlockedException(stopResult.detail)
                    ensureStartCurrent()
                }
                ensureStartCurrent()
                operations.prepare(identity, ensureStartCurrent)
                ensureStartCurrent()
                val database = operations.startDatabase(identity, ensureStartCurrent)
                ensureStartCurrent()
                if (startPhp) {
                    operations.startPhp(identity, ensureStartCurrent)
                    ensureStartCurrent()
                }
                publishStarted(attempt, database)
                database
            } catch (error: Exception) {
                if (
                    error !is SessionStartCancelledException &&
                    error !is java.util.concurrent.CancellationException &&
                    error !is SessionStartBlockedException &&
                    isCurrent(attempt)
                ) recordStopResult(operations.stopProcesses())
                throw error
            } finally {
                finishStart(attempt)
            }
        }
    }

    fun stop(): SessionStopResult {
        synchronized(stateLock) {
            stopping = true
            generation += 1
            startingIdentity = null
            activeIdentity = null
            activeResult = null
        }
        operations.stopProcesses()
        return synchronized(startGate) {
            val drained = operations.stopProcesses()
            val pending = operations.hasPendingOrStarting()
            val result = SessionStopResult(
                phpStopped = drained.phpStopped,
                databaseStopped = drained.databaseStopped,
                pendingOrStarting = pending,
            )
            synchronized(stateLock) {
                generation += 1
                startingIdentity = null
                activeIdentity = null
                activeResult = null
            }
            recordStopResult(result)
            result
        }
    }

    fun snapshot(): Snapshot<I> = synchronized(stateLock) {
        Snapshot(activeIdentity, startingIdentity)
    }

    private fun beginStart(identity: I): StartAttempt<I> = synchronized(stateLock) {
        stoppingFailed?.let { throw SessionStartBlockedException(it.detail) }
        if (stopping) throw SessionStartCancelledException()
        if (startingIdentity == identity) {
            return@synchronized StartAttempt(generation, identity, stopPrevious = false, reuseExisting = true)
        }
        generation += 1
        val stopPrevious = activeIdentity?.let { it != identity } == true ||
            startingIdentity?.let { it != identity } == true
        startingIdentity = identity
        if (stopPrevious) activeIdentity = null
        StartAttempt(generation, identity, stopPrevious, reuseExisting = false)
    }

    private fun ensureCurrent(attempt: StartAttempt<I>) {
        synchronized(stateLock) {
            if (generation != attempt.generation) throw SessionStartCancelledException()
        }
    }

    private fun isCurrent(attempt: StartAttempt<I>): Boolean = synchronized(stateLock) {
        generation == attempt.generation
    }

    private fun recordStopResult(result: SessionStopResult) = synchronized(stateLock) {
        stopping = !result.stopped
        stoppingFailed = result.takeUnless { it.stopped }
    }

    private fun publishStarted(attempt: StartAttempt<I>, result: R) = synchronized(stateLock) {
        if (generation != attempt.generation) throw SessionStartCancelledException()
        activeIdentity = attempt.identity
        activeResult = result
        startingIdentity = null
    }

    private fun finishStart(attempt: StartAttempt<I>) = synchronized(stateLock) {
        if (generation == attempt.generation && startingIdentity == attempt.identity) startingIdentity = null
    }
}
