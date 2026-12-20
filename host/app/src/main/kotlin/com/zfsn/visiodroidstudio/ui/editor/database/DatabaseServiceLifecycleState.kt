package com.zfsn.visiodroidstudio.ui.editor.database

internal data class DatabaseStartToken(val value: Long)
internal data class DatabaseProcessToken(val target: String, val value: Long)

internal object DatabaseServiceStartDispatch {
    fun <T> dispatch(
        state: DatabaseServiceLifecycleState,
        target: String = "",
        block: (DatabaseStartToken) -> T,
    ): T {
        val token = state.startRequested(target)
        return try {
            block(token)
        } catch (error: Throwable) {
            state.startRequestFailed(token)
            throw error
        }
    }

    fun <T> dispatchIfAbsent(
        state: DatabaseServiceLifecycleState,
        target: String,
        block: (DatabaseStartToken) -> T,
    ): T? {
        val token = state.startRequestedIfAbsent(target) ?: return null
        return try {
            block(token)
        } catch (error: Throwable) {
            state.startRequestFailed(token)
            throw error
        }
    }
}

internal class DatabaseServiceLifecycleState {
    private val lock = Object()
    private var nextToken = 0L
    private val pendingStarts = linkedMapOf<DatabaseStartToken, String>()
    private val processes = linkedMapOf<Long, DatabaseProcessToken>()
    private var serviceActive = false
    private var workers = 0
    private var activeTarget: String? = null

    fun startRequested(target: String = ""): DatabaseStartToken = synchronized(lock) {
        DatabaseStartToken(++nextToken).also { pendingStarts[it] = target }
    }

    fun startRequestedIfAbsent(target: String): DatabaseStartToken? = synchronized(lock) {
        if (activeTarget == target || pendingStarts.values.any { it == target }) return@synchronized null
        DatabaseStartToken(++nextToken).also { pendingStarts[it] = target }
    }

    fun startRequestFailed(token: DatabaseStartToken) = synchronized(lock) {
        pendingStarts.remove(token)
        clearTargetIfIdle()
        lock.notifyAll()
    }

    fun serviceStarted(token: DatabaseStartToken, target: String): Boolean = synchronized(lock) {
        if (pendingStarts.remove(token) == null || target.isBlank()) return@synchronized false
        val currentTarget = activeTarget
        if (currentTarget != null && currentTarget != target) {
            lock.notifyAll()
            return@synchronized false
        }
        activeTarget = target
        serviceActive = true
        lock.notifyAll()
        true
    }

    fun serviceStopped() = synchronized(lock) {
        serviceActive = false
        clearTargetIfIdle()
        lock.notifyAll()
    }

    fun workerStarted() = synchronized(lock) { workers++ }

    fun workerStopped() = synchronized(lock) {
        if (workers > 0) workers--
        clearTargetIfIdle()
        lock.notifyAll()
    }

    fun processStarted(target: String): DatabaseProcessToken? = synchronized(lock) {
        if (target != activeTarget) return@synchronized null
        DatabaseProcessToken(target, ++nextToken).also { processes[it.value] = it }
    }

    fun processStopped(token: DatabaseProcessToken): Boolean = synchronized(lock) {
        if (processes.remove(token.value) != token) return@synchronized false
        clearTargetIfIdle()
        lock.notifyAll()
        true
    }

    fun isActive(): Boolean = synchronized(lock) { hasActivity() }

    fun hasTarget(target: String): Boolean = synchronized(lock) {
        activeTarget == target || pendingStarts.values.any { it == target }
    }

    fun activeTarget(): String? = synchronized(lock) { activeTarget.takeIf { hasActivity() } }

    fun awaitStopped(timeoutMs: Long): Boolean = synchronized(lock) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (hasActivity()) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0L) return@synchronized false
            lock.wait(remaining)
        }
        true
    }

    private fun hasActivity(): Boolean =
        pendingStarts.isNotEmpty() || serviceActive || workers > 0 || processes.isNotEmpty()

    private fun clearTargetIfIdle() {
        if (!serviceActive && workers == 0 && processes.isEmpty()) activeTarget = null
    }
}
