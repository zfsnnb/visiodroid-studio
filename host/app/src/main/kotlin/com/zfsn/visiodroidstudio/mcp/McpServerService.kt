package com.zfsn.visiodroidstudio.mcp

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.zfsn.visiodroidstudio.utils.Constants
import com.zfsn.visiodroidstudio.MainActivity
import io.ktor.server.cio.CIO
import io.ktor.server.application.Application
import io.ktor.server.engine.embeddedServer
import io.ktor.server.response.ApplicationSendPipeline
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent as KtorTextContent
import io.modelcontextprotocol.kotlin.sdk.server.Server
import io.modelcontextprotocol.kotlin.sdk.server.ServerOptions
import io.modelcontextprotocol.kotlin.sdk.server.mcpStreamableHttp
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.JSONRPCResponse
import io.modelcontextprotocol.kotlin.sdk.types.ListToolsResult
import io.modelcontextprotocol.kotlin.sdk.types.McpJson
import io.modelcontextprotocol.kotlin.sdk.types.ServerCapabilities
import io.modelcontextprotocol.kotlin.sdk.types.Tool
import java.io.File
import java.net.BindException
import java.net.SocketException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

class McpServerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessionCoordinator = McpServiceSessionCoordinator()
    private val lifecycle = McpEngineLifecycle(scope, Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            val stoppedSessionId = sessionCoordinator.deactivate()
            lifecycle.stopAsync {
                if (stoppedSessionId != null) McpServerController.markStopped(stoppedSessionId)
                stopSelfResult(startId)
            }
            return START_NOT_STICKY
        }
        val sessionId = intent?.getStringExtra(EXTRA_SESSION_ID)
        val requestedProjectPath = intent?.getStringExtra(EXTRA_PROJECT_PATH)
        if (requestedProjectPath.isNullOrEmpty()) {
            reportStartupFailure(sessionId, startId, "intent", "invalid_intent", "MCP 启动参数缺失")
            return START_NOT_STICKY
        }
        val projectRoot = runCatching { authorizeProjectRoot(requestedProjectPath) }.getOrElse {
            reportStartupFailure(sessionId, startId, "authorization", "project_authorization_failed", "MCP 项目授权失败")
            return START_NOT_STICKY
        }
        val port = intent.getIntExtra(EXTRA_PORT, McpFeatureSettings.DEFAULT_PORT)
            .takeIf { it in McpFeatureSettings.MIN_PORT..McpFeatureSettings.MAX_PORT }
        if (port == null) {
            reportStartupFailure(sessionId, startId, "intent", "invalid_port", "MCP 端口无效")
            return START_NOT_STICKY
        }
        if (sessionId.isNullOrEmpty()) {
            reportStartupFailure(sessionId, startId, "intent", "invalid_session", "MCP 会话标识缺失")
            return START_NOT_STICKY
        }
        runCatching { startForeground(NOTIFICATION_ID, notification(projectRoot.name)) }.getOrElse {
            reportStartupFailure(sessionId, startId, "foreground", "foreground_start_failed", "MCP 前台服务启动失败")
            return START_NOT_STICKY
        }
        startServer(sessionId, projectRoot.path, port, startId)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        val destruction = sessionCoordinator.finishForDestroy()
        runMcpServiceCleanup(
            stop = lifecycle::stopForDestroy,
            cancelScope = scope::cancel,
            clearController = {
                if (destruction.clearPublishedState) McpServerController.markStopped(destruction.sessionId)
            },
            callSuper = { super.onDestroy() }
        )
    }

    private fun startServer(sessionId: String, projectPath: String, port: Int, startId: Int) {
        sessionCoordinator.activate(sessionId, startId)
        lifecycle.startAsync(
            sessionId = sessionId,
            factory = {
                McpServerController.markStage(sessionId, "engine_creating")
                val workspace = McpProjectWorkspace(File(projectPath))
                val mcpServer = createVdsMcpServer(workspace)
                val delegate = embeddedServer(CIO, host = "127.0.0.1", port = port) {
                    installStrictMcpToolSchemas()
                    mcpStreamableHttp(path = "/mcp") { mcpServer }
                }.asMcpEngine()
                object : McpEngine {
                    override suspend fun start(): Int {
                        McpServerController.markStage(sessionId, "binding")
                        return delegate.start()
                    }

                    override fun stop() = delegate.stop()
                }
            },
            onRunning = { running ->
                if (sessionCoordinator.isCurrent(sessionId, startId)) {
                    McpServerController.markRunning(sessionId, running.port)
                }
            },
            onFailure = failure@{ error ->
                if (error is McpStartupSupersededException) return@failure
                val failedStartId = sessionCoordinator.failureStopStartId(sessionId, startId) ?: return@failure
                val diagnostic = McpStartupError.classify(error, port)
                McpDiagnostics.logStartupFailure(error, diagnostic.stage, diagnostic.code)
                if (stopSelfResult(failedStartId)) {
                    McpServerController.markFailed(sessionId, startId, diagnostic.stage, diagnostic.code, diagnostic.message)
                } else {
                    sessionCoordinator.failureStopRejected(sessionId, startId)
                }
            }
        )
    }

    private fun reportStartupFailure(
        sessionId: String?,
        startId: Int,
        stage: String,
        code: String,
        message: String
    ) {
        if (sessionId != null) {
            McpServerController.markFailed(sessionId, startId, stage, code, message)
        }
        stopSelfResult(startId)
    }

    internal fun createVdsMcpServer(workspace: McpProjectWorkspace): Server {
        val server = Server(
            serverInfo = Implementation("vds-project", "1.0.0"),
            options = ServerOptions(
                capabilities = ServerCapabilities(tools = ServerCapabilities.Tools(listChanged = false))
            )
        )
        McpToolRegistry.register(server, workspace)
        return server
    }

    private fun notification(projectName: String): android.app.Notification {
        ensureChannel()
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, McpServerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("VDS MCP 已连接")
            .setContentText("当前授权项目：$projectName")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "停止连接", stopIntent)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "同设备 MCP 连接", NotificationManager.IMPORTANCE_LOW)
        )
    }

    companion object {
        const val ACTION_START = "com.zfsn.visiodroidstudio.action.START_MCP"
        const val ACTION_STOP = "com.zfsn.visiodroidstudio.action.STOP_MCP"
        const val EXTRA_PROJECT_PATH = "project_path"
        const val EXTRA_PORT = "port"
        const val EXTRA_SESSION_ID = "session_id"
        private const val CHANNEL_ID = "mcp_connection"
        private const val NOTIFICATION_ID = 26072701

        internal fun authorizeProjectRoot(
            projectPath: String,
            projectsDirectory: File = File(Constants.DEFAULT_PROJECTS_DIR)
        ): File = McpAuthorizedProject.authorize(projectPath, projectsDirectory).root
    }
}

internal data class McpDiagnostic(val stage: String, val code: String, val message: String)

internal object McpStartupError {
    fun classify(error: Throwable, port: Int): McpDiagnostic {
        val chain = generateSequence(error) { it.cause }
        return when {
            error is McpStartupTimeoutException ->
                McpDiagnostic("binding", "startup_timeout", "MCP 服务启动超时，请重试")
            chain.any { it is McpEngineReadinessException } ->
                McpDiagnostic("binding", "engine_readiness_failed", "MCP 引擎未就绪，请重试")
            chain.any { it is LinkageError } ->
                McpDiagnostic("engine_creating", "runtime_linkage_failed", "MCP 运行环境初始化失败，已自动重试。如果持续失败请检查应用完整性。")
            chain.any { it is BindException } ->
                McpDiagnostic("binding", "engine_bind_failed", "MCP 服务无法绑定端口 $port，请确认端口可用后重试")
            chain.any { it is SocketException } ->
                McpDiagnostic("binding", "engine_bind_failed", "MCP 服务无法绑定端口 $port，请确认端口可用后重试")
            chain.any { it is java.io.IOException } ->
                McpDiagnostic("binding", "engine_bind_failed", "MCP 服务无法绑定端口 $port，请确认端口可用后重试")
            else ->
                McpDiagnostic("engine_creating", "engine_factory_failed", "MCP 引擎创建失败")
        }
    }
}

internal object McpDiagnostics {
    private const val TAG = "MCP"
    private const val MCP_SDK_VERSION = "0.14.0"
    private const val KTOR_VERSION = "3.4.3"

    @Volatile
    var lastDiagnosticInfo: String = ""
        private set

    fun logStartupFailure(error: Throwable, stage: String, code: String) {
        val chain = generateSequence(error) { it.cause }
            .joinToString("\n") { "- ${it::class.java.name}: ${it.message.orEmpty()}" }
        val info = buildString {
            appendLine("诊断码: $code")
            appendLine("阶段: $stage")
            appendLine("错误: ${error::class.java.name}: ${error.message}")
            appendLine("原因链:")
            append(chain)
            appendLine()
            appendLine("设备: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            append("SDK版本: MCP $MCP_SDK_VERSION / Ktor $KTOR_VERSION")
        }
        lastDiagnosticInfo = info
        runCatching {
            android.util.Log.e(TAG, "启动失败\n$info", error)
        }
    }

    fun clear() {
        lastDiagnosticInfo = ""
    }
}

internal inline fun runMcpServiceCleanup(
    stop: () -> Unit,
    cancelScope: () -> Unit,
    clearController: () -> Unit,
    callSuper: () -> Unit
) {
    try {
        stop()
    } finally {
        try {
            cancelScope()
        } finally {
            try {
                clearController()
            } finally {
                callSuper()
            }
        }
    }
}

internal fun Application.installStrictMcpToolSchemas() {
    sendPipeline.intercept(ApplicationSendPipeline.Transform) { body ->
        val response = body as? JSONRPCResponse
        val result = response?.result as? ListToolsResult
        if (result == null) {
            proceed()
            return@intercept
        }
        val responseJson = McpJson.encodeToJsonElement(JSONRPCResponse.serializer(), response).jsonObject
        val strictResult = buildJsonObject {
            responseJson.getValue("result").jsonObject.forEach { (key, value) ->
                if (key != "tools") put(key, value)
            }
            put("tools", buildJsonArray {
                result.tools.forEach { tool ->
                    val toolJson = McpJson.encodeToJsonElement(Tool.serializer(), tool).jsonObject
                    add(buildJsonObject {
                        toolJson.forEach { (key, value) ->
                            if (key != "inputSchema") put(key, value)
                        }
                        put("inputSchema", buildJsonObject {
                            toolJson.getValue("inputSchema").jsonObject.forEach(::put)
                            put("additionalProperties", false)
                        })
                    })
                }
            })
        }
        val strictResponse = buildJsonObject {
            responseJson.forEach { (key, value) ->
                put(key, if (key == "result") strictResult else value)
            }
        }
        proceedWith(KtorTextContent(strictResponse.toString(), ContentType.Application.Json))
    }
}
