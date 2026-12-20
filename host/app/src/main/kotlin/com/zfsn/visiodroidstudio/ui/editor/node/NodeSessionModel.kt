package com.zfsn.visiodroidstudio.ui.editor.node

enum class NodeSessionStatus { IDLE, STARTING, RUNNING, STOPPING, EXITED, FAILED }

enum class NodeEventType { STDOUT, STDERR, STATUS, EXIT, ERROR }

data class NodeSessionEvent(
    val sessionId: String,
    val sequence: Long,
    val type: NodeEventType,
    val text: String = "",
    val status: NodeSessionStatus? = null,
    val exitCode: Int? = null,
    val observedAtMillis: Long = 0L
)

data class NodeSessionSnapshot(
    val sessionId: String? = null,
    val status: NodeSessionStatus = NodeSessionStatus.IDLE,
    val events: List<NodeSessionEvent> = emptyList()
)

data class NodeOutputPresentationState(
    val sessionId: String? = null,
    val isPaused: Boolean = false,
    val unreadCount: Int = 0,
    val lastObservedSequence: Long = 0L,
    val visibleEvents: List<NodeSessionEvent> = emptyList()
) {
    fun sync(snapshot: NodeSessionSnapshot): NodeOutputPresentationState {
        if (snapshot.sessionId != sessionId) {
            return NodeOutputPresentationState(
                sessionId = snapshot.sessionId,
                lastObservedSequence = snapshot.events.lastOrNull()?.sequence ?: 0L,
                visibleEvents = snapshot.events.takeLast(VISIBLE_EVENT_LIMIT)
            )
        }
        val appended = snapshot.events.filter { it.sequence > lastObservedSequence }
        if (appended.isEmpty()) return this
        return if (isPaused) {
            copy(unreadCount = unreadCount + appended.size, lastObservedSequence = appended.last().sequence)
        } else {
            copy(
                unreadCount = 0,
                lastObservedSequence = appended.last().sequence,
                visibleEvents = (visibleEvents + appended).takeLast(VISIBLE_EVENT_LIMIT)
            )
        }
    }

    fun pause(snapshot: NodeSessionSnapshot): NodeOutputPresentationState = sync(snapshot).copy(
        isPaused = true,
        unreadCount = 0,
        lastObservedSequence = snapshot.events.lastOrNull()?.sequence ?: lastObservedSequence
    )

    fun observePaused(eventCount: Int): NodeOutputPresentationState =
        if (isPaused && eventCount > 0) copy(unreadCount = unreadCount + eventCount) else this

    fun appendVisible(events: List<NodeSessionEvent>): NodeOutputPresentationState {
        if (events.isEmpty()) return this
        val existingKeys = visibleEvents.asSequence().map { it.sessionId to it.sequence }.toHashSet()
        val appended = events.filter { existingKeys.add(it.sessionId to it.sequence) }
        return copy(
            visibleEvents = (visibleEvents + appended).takeLast(VISIBLE_EVENT_LIMIT),
            lastObservedSequence = events.last().sequence
        )
    }

    fun resume(): NodeOutputPresentationState = copy(isPaused = false, unreadCount = 0)

    fun visibleEvents(snapshot: NodeSessionSnapshot): List<NodeSessionEvent> {
        if (snapshot.sessionId != sessionId) return emptyList()
        return visibleEvents
    }

    fun clear(snapshot: NodeSessionSnapshot): NodeOutputPresentationState = NodeOutputPresentationState(
        sessionId = snapshot.sessionId,
        isPaused = isPaused,
        lastObservedSequence = snapshot.events.lastOrNull()?.sequence ?: lastObservedSequence
    )

    companion object { const val VISIBLE_EVENT_LIMIT = 2_000 }
}
