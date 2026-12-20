package com.zfsn.visiodroidstudio.mcp

internal enum class McpServiceTerminalState {
    USER_STOPPED,
    DESTROYED,
    STARTUP_FAILED
}

internal data class McpServiceDestruction(
    val sessionId: String?,
    val terminalState: McpServiceTerminalState
) {
    val clearPublishedState: Boolean
        get() = terminalState != McpServiceTerminalState.STARTUP_FAILED
}

internal class McpServiceSessionCoordinator {
    private data class ActiveSession(
        val sessionId: String,
        val startId: Int,
        val generation: McpSessionGeneration,
        val startupFailed: Boolean = false
    )

    private var active: ActiveSession? = null
    private var pendingDestruction: McpServiceDestruction? = null

    @Synchronized
    fun activate(sessionId: String, startId: Int) {
        active = ActiveSession(sessionId, startId, McpSessionGeneration(sessionId))
        pendingDestruction = null
    }

    @Synchronized
    fun isCurrent(sessionId: String, startId: Int): Boolean =
        active?.let { it.generation.isCurrent(sessionId) && it.startId == startId } == true

    @Synchronized
    fun failureStopStartId(sessionId: String, startId: Int): Int? {
        val current = active?.takeIf { it.generation.isCurrent(sessionId) && it.startId == startId } ?: return null
        active = current.copy(startupFailed = true)
        return startId
    }

    @Synchronized
    fun failureStopRejected(sessionId: String, startId: Int) {
        val current = active?.takeIf { it.generation.isCurrent(sessionId) && it.startId == startId } ?: return
        active = current.copy(startupFailed = false)
    }

    @Synchronized
    fun deactivate(): String? {
        val sessionId = active?.sessionId
        active = null
        pendingDestruction = McpServiceDestruction(sessionId, McpServiceTerminalState.USER_STOPPED)
        return sessionId
    }

    @Synchronized
    fun finishForDestroy(): McpServiceDestruction {
        pendingDestruction?.let {
            pendingDestruction = null
            return it
        }
        val current = active
        active = null
        return McpServiceDestruction(
            sessionId = current?.sessionId,
            terminalState = if (current?.startupFailed == true) {
                McpServiceTerminalState.STARTUP_FAILED
            } else {
                McpServiceTerminalState.DESTROYED
            }
        )
    }
}
