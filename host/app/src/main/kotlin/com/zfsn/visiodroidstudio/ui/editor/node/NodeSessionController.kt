package com.zfsn.visiodroidstudio.ui.editor.node

import java.util.ArrayDeque
import java.util.UUID

class NodeSessionController(private val capacity: Int = DEFAULT_CAPACITY) {
    private var sequence = 0L
    private var activeSessionId: String? = null
    private var currentStatus = NodeSessionStatus.IDLE
    private val buffer = ArrayDeque<NodeSessionEvent>()

    val snapshot: NodeSessionSnapshot
        @Synchronized get() = NodeSessionSnapshot(activeSessionId, currentStatus, buffer.toList())

    @Synchronized
    fun start(sessionId: String = UUID.randomUUID().toString()): String {
        require(sessionId.isNotBlank())
        activeSessionId = sessionId
        currentStatus = NodeSessionStatus.STARTING
        buffer.clear()
        append(sessionId, NodeEventType.STATUS, status = currentStatus)
        return sessionId
    }

    @Synchronized fun restart(sessionId: String = UUID.randomUUID().toString()): String = start(sessionId)

    @Synchronized fun started(sessionId: String) = updateStatus(sessionId, NodeSessionStatus.RUNNING)
    @Synchronized fun stdout(sessionId: String, text: String, observedAtMillis: Long = 0L) =
        appendCurrent(sessionId, NodeEventType.STDOUT, text, observedAtMillis)
    @Synchronized fun stderr(sessionId: String, text: String, observedAtMillis: Long = 0L) =
        appendCurrent(sessionId, NodeEventType.STDERR, text, observedAtMillis)

    @Synchronized
    fun appendObserved(sessionId: String, events: List<NodeObservedOutput>): List<NodeSessionEvent> {
        if (sessionId != activeSessionId) return emptyList()
        return events.map { event ->
            NodeSessionEvent(
                sessionId = sessionId,
                sequence = ++sequence,
                type = event.type,
                text = event.text,
                observedAtMillis = event.observedAtMillis
            ).also { appended ->
                buffer.addLast(appended)
                while (buffer.size > capacity.coerceAtLeast(1)) buffer.removeFirst()
            }
        }
    }

    @Synchronized
    fun appendSystemError(sessionId: String, text: String): NodeSessionEvent? {
        if (sessionId != activeSessionId) return null
        return NodeSessionEvent(
            sessionId = sessionId,
            sequence = ++sequence,
            type = NodeEventType.ERROR,
            text = text,
            observedAtMillis = System.currentTimeMillis()
        ).also { event ->
            buffer.addLast(event)
            while (buffer.size > capacity.coerceAtLeast(1)) buffer.removeFirst()
        }
    }

    @Synchronized
    fun exited(sessionId: String, exitCode: Int) {
        if (sessionId != activeSessionId) return
        if (currentStatus == NodeSessionStatus.EXITED || currentStatus == NodeSessionStatus.FAILED) return
        currentStatus = NodeSessionStatus.EXITED
        append(sessionId, NodeEventType.EXIT, status = currentStatus, exitCode = exitCode)
    }

    @Synchronized
    fun stopped(sessionId: String) {
        if (sessionId != activeSessionId || currentStatus != NodeSessionStatus.STOPPING) return
        currentStatus = NodeSessionStatus.EXITED
        append(sessionId, NodeEventType.EXIT, status = currentStatus)
    }

    @Synchronized
    fun error(sessionId: String, text: String) {
        if (sessionId != activeSessionId) return
        if (currentStatus == NodeSessionStatus.EXITED || currentStatus == NodeSessionStatus.FAILED) return
        currentStatus = NodeSessionStatus.FAILED
        append(sessionId, NodeEventType.ERROR, text, currentStatus)
    }

    @Synchronized
    fun stopFailed(sessionId: String, text: String) {
        if (sessionId != activeSessionId || currentStatus != NodeSessionStatus.STOPPING) return
        currentStatus = NodeSessionStatus.FAILED
        append(sessionId, NodeEventType.ERROR, text, currentStatus)
    }

    @Synchronized
    fun stop(): Boolean {
        val sessionId = activeSessionId ?: return false
        if (currentStatus == NodeSessionStatus.STOPPING || currentStatus == NodeSessionStatus.EXITED || currentStatus == NodeSessionStatus.FAILED) return false
        currentStatus = NodeSessionStatus.STOPPING
        append(sessionId, NodeEventType.STATUS, status = currentStatus)
        return true
    }

    @Synchronized fun clear() = buffer.clear()

    private fun updateStatus(sessionId: String, status: NodeSessionStatus) {
        if (sessionId != activeSessionId) return
        currentStatus = status
        append(sessionId, NodeEventType.STATUS, status = status)
    }

    private fun appendCurrent(sessionId: String, type: NodeEventType, text: String, observedAtMillis: Long) {
        if (sessionId == activeSessionId && text.isNotEmpty()) {
            append(sessionId, type, text, observedAtMillis = observedAtMillis)
        }
    }

    private fun append(
        sessionId: String,
        type: NodeEventType,
        text: String = "",
        status: NodeSessionStatus? = null,
        exitCode: Int? = null,
        observedAtMillis: Long = 0L
    ) {
        buffer.addLast(NodeSessionEvent(sessionId, ++sequence, type, text, status, exitCode, observedAtMillis))
        while (buffer.size > capacity.coerceAtLeast(1)) buffer.removeFirst()
    }

    companion object { const val DEFAULT_CAPACITY = 1_000 }
}
