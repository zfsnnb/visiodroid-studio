package com.zfsn.visiodroidstudio.mcp

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.zfsn.visiodroidstudio.utils.Constants
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class McpServiceState {
    DISPATCHING,
    ENGINE_CREATING,
    BINDING,
    READY,
    FAILED,
    STOPPING
}

data class McpConnectionState(
    val sessionId: String,
    val projectPath: String,
    val port: Int,
    val endpoint: String,
    val running: Boolean,
    val error: String? = null,
    val state: McpServiceState = if (running) McpServiceState.READY else McpServiceState.DISPATCHING,
    val stage: String? = null,
    val diagnosticCode: String? = null
) {
    val isStarting: Boolean
        get() = state == McpServiceState.DISPATCHING ||
            state == McpServiceState.ENGINE_CREATING ||
            state == McpServiceState.BINDING
}

object McpServerController {
    private val mutableState = MutableStateFlow<McpConnectionState?>(null)
    val state: StateFlow<McpConnectionState?> = mutableState.asStateFlow()

    fun start(context: Context, projectPath: String): McpConnectionState {
        val port = McpFeatureSettings.getPort(context)
        return start(projectPath, port, File(Constants.DEFAULT_PROJECTS_DIR)) { connection ->
            ContextCompat.startForegroundService(
                context,
                Intent(context, McpServerService::class.java).apply {
                    action = McpServerService.ACTION_START
                    putExtra(McpServerService.EXTRA_PROJECT_PATH, connection.projectPath)
                    putExtra(McpServerService.EXTRA_PORT, connection.port)
                    putExtra(McpServerService.EXTRA_SESSION_ID, connection.sessionId)
                }
            )
        }
    }

    internal fun start(
        projectPath: String,
        port: Int,
        projectsDirectory: File,
        dispatch: (McpConnectionState) -> Unit
    ): McpConnectionState {
        val authorizedPath = McpAuthorizedProject.authorize(projectPath, projectsDirectory).root.path
        val current = mutableState.value
        if (current?.state == McpServiceState.READY &&
            current.projectPath == authorizedPath &&
            current.port == port
        ) return current
        val sessionId = UUID.randomUUID().toString()
        val connection = McpConnectionState(
            sessionId = sessionId,
            projectPath = authorizedPath,
            port = port,
            endpoint = "http://127.0.0.1:$port/mcp",
            running = false,
            state = McpServiceState.DISPATCHING
        )
        mutableState.value = connection
        try {
            dispatch(connection)
        } catch (error: Throwable) {
            if (mutableState.value?.sessionId == sessionId) mutableState.value = current
            throw error
        }
        return connection
    }

    fun stop(context: Context) {
        val sessionId = mutableState.value?.sessionId
        if (sessionId != null) markStopping(sessionId)
        context.startService(
            Intent(context, McpServerService::class.java).setAction(McpServerService.ACTION_STOP)
        )
    }

    internal fun markRunning(sessionId: String, port: Int) {
        mutableState.value = mutableState.value?.takeIf { it.sessionId == sessionId }
            ?.copy(
                endpoint = "http://127.0.0.1:$port/mcp",
                running = true,
                state = McpServiceState.READY,
                stage = null,
                error = null,
                diagnosticCode = null
            )
    }

    internal fun markStage(sessionId: String, stage: String) {
        val nextState = when (stage) {
            "engine_creating" -> McpServiceState.ENGINE_CREATING
            "binding" -> McpServiceState.BINDING
            "stopping" -> McpServiceState.STOPPING
            else -> null
        }
        mutableState.value = mutableState.value?.takeIf { it.sessionId == sessionId }
            ?.let { current -> current.copy(stage = stage, state = nextState ?: current.state) }
    }

    internal fun markFailed(
        sessionId: String,
        startId: Int,
        stage: String,
        diagnosticCode: String,
        message: String
    ) {
        mutableState.value = mutableState.value?.takeIf { it.sessionId == sessionId }
            ?.copy(
                running = false,
                state = McpServiceState.FAILED,
                error = message,
                diagnosticCode = diagnosticCode,
                stage = stage
            )
    }

    internal fun markStopping(sessionId: String) {
        mutableState.value = mutableState.value?.takeIf { it.sessionId == sessionId }
            ?.copy(state = McpServiceState.STOPPING, stage = "stopping")
    }

    internal fun markStopped(sessionId: String?) {
        val current = mutableState.value ?: return
        if (sessionId == null || current.sessionId == sessionId) mutableState.value = null
    }

    internal fun resetForTest() {
        mutableState.value = null
    }
}
