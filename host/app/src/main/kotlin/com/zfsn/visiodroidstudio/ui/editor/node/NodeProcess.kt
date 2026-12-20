package com.zfsn.visiodroidstudio.ui.editor.node

import android.app.Service
import android.content.Intent
import android.os.Handler
import android.os.Process
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import com.zfsn.visiodroidstudio.node.NodeRuntimeManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

class NodeProcess : Service() {
    @Volatile private var stopping = false
    @Volatile private var preserveRecoverableOnDestroy = false
    @Volatile private var activeExitFile: File? = null
    @Volatile private var activeLogFile: File? = null
    private lateinit var processTargets: NodeProcessTargetState
    private lateinit var targetStore: NodeTargetStore

    override fun onCreate() {
        super.onCreate()
        targetStore = NodeTargetStore(filesDir)
        val snapshot = targetStore.read()
        val recoverableTarget = snapshot.activeTarget()
        if (recoverableTarget == null && snapshot.recoverableTarget != null) {
            targetStore.reclaimExpired(expectedGeneration = snapshot.recoverableTarget.generation)
        }
        processTargets = NodeProcessTargetState(
            initialHighestGeneration = snapshot.highestGeneration,
            recoverableTarget = recoverableTarget,
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val recovered = intent == null
        val target = if (recovered) {
            processTargets.recover()
        } else {
            val generation = intent.getLongExtra(EXTRA_GENERATION, 0L)
            val projectPath = intent.getStringExtra(EXTRA_PROJECT_PATH).orEmpty()
            val runtimeProjectPath = intent.getStringExtra(EXTRA_RUNTIME_PROJECT_PATH).orEmpty().ifBlank { projectPath }
            if (generation <= 0L || projectPath.isBlank()) null else NodeProcessTarget(
                generation = generation,
                identity = NodePreviewIdentity(
                    File(projectPath).canonicalPath,
                    intent.getIntExtra(EXTRA_PORT, DEFAULT_PORT),
                    File(runtimeProjectPath).canonicalPath,
                    intent.getLongExtra(EXTRA_SNAPSHOT_GENERATION, 0L),
                ),
                owner = intent.getStringExtra(EXTRA_OWNER).orEmpty(),
                runMode = intent.getStringExtra(EXTRA_RUN_MODE).orEmpty().ifBlank { MODE_SERVER },
                sessionId = intent.getStringExtra(EXTRA_SESSION_ID).orEmpty().ifBlank { "legacy" },
                entryFile = intent.getStringExtra(EXTRA_ENTRY_FILE).orEmpty().ifBlank { "server.js" },
            )
        }
        if (target == null) {
            stopSelfResult(startId)
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP_GENERATION) {
            if (processTargets.retire(target)) {
                targetStore.markInactive(target.generation)
                stopping = true
                stopSelfResult(startId)
            } else if (processTargets.isIdle()) {
                stopSelfResult(startId)
            }
            return START_NOT_STICKY
        }
        val previousTarget = if (recovered) null else processTargets.current()
        if (!recovered && !processTargets.accept(target)) return START_STICKY
        targetStore.markStarting(target)
        if (previousTarget != null) {
            // The embedded runtime is process-bound. Redelivery starts the accepted replacement in a fresh node process.
            preserveRecoverableOnDestroy = true
            Handler(Looper.getMainLooper()).post {
                Process.killProcess(Process.myPid())
            }
            return START_REDELIVER_INTENT
        }
        stopping = false
        val port = target.identity.port
        val projectPath = target.identity.runtimeProjectPath
        val entryFile = target.entryFile
        val runMode = target.runMode
        val sessionId = target.sessionId
        val generation = target.generation
        val owner = target.owner
        val projectDir = File(projectPath)
        val installedLibnode = NodeRuntimeManager.libnodeFile(this)
        val installedLibcxx = NodeRuntimeManager.bundledLibcxxShared(this)
        val libnode = installedLibnode
        val errorFile = File(filesDir, NODE_ERROR_FILE)
        val logFile = File(filesDir, NODE_LOG_FILE)
        activeLogFile = logFile
        val sessionDir = File(filesDir, "node_sessions/$sessionId").apply { mkdirs() }
        val stdoutFile = File(sessionDir, "stdout")
        val stderrFile = File(sessionDir, "stderr")
        val exitFile = File(sessionDir, "exit")
        activeExitFile = exitFile

        runCatching { errorFile.writeText("") }
        runCatching { errorFile.delete() }
        runCatching { logFile.writeText("") }
        runCatching { exitFile.delete() }
        runCatching { stdoutFile.writeText("") }
        runCatching { stderrFile.writeText("") }

        val worker = Thread({
            var heartbeat: ScheduledFuture<*>? = null
            try {
                logFile.appendNodeLog("Node service starting, mode=$runMode, generation=$generation, owner=$owner")
                logFile.appendNodeLog("Project directory=${projectDir.absolutePath}, exists=${projectDir.exists()}, isDirectory=${projectDir.isDirectory}")
                logFile.appendNodeLog("Installed libnode=${installedLibnode.absolutePath}, exists=${installedLibnode.exists()}, length=${installedLibnode.length()}")
                logFile.appendNodeLog("Installed libc++_shared=${installedLibcxx.absolutePath}, exists=${installedLibcxx.exists()}, length=${installedLibcxx.length()}")
                logFile.appendNodeLog("Selected libnode=${libnode.absolutePath}, exists=${libnode.exists()}, length=${libnode.length()}")

                if (!projectDir.isDirectory) {
                    writeFailure(errorFile, logFile, "Project directory does not exist: ${projectDir.absolutePath}")
                    return@Thread
                }
                if (!NodeRuntimeManager.status(this).installed) {
                    writeFailure(errorFile, logFile, "Node.js mobile runtime not installed for ${NodeRuntimeManager.abi()}: ${libnode.absolutePath}")
                    return@Thread
                }
                if (!installedLibcxx.isFile || installedLibcxx.length() <= 1024L) {
                    writeFailure(errorFile, logFile, "Node.js mobile runtime dependency missing for ${NodeRuntimeManager.abi()}: ${installedLibcxx.absolutePath}")
                    return@Thread
                }
                val entry = File(projectDir, entryFile)
                if (!entry.isFile) {
                    writeFailure(errorFile, logFile, "Node.js entry file does not exist: ${entry.absolutePath}")
                    return@Thread
                }

                val workDir = entry.parentFile?.takeIf { it.isDirectory } ?: projectDir
                val runtimeEntry = if (runMode == MODE_SERVER) createServerWrapper(entry, target) else entry
                if (!processTargets.publish(target)) return@Thread
                logFile.appendNodeLog("Working directory=${workDir.absolutePath}")
                val dependencyLoadError = EmbeddedNodeRuntime.loadDependency(installedLibcxx.absolutePath)
                if (dependencyLoadError.isNotBlank()) {
                    writeFailure(errorFile, logFile, "Failed to load libc++_shared.so: $dependencyLoadError")
                    return@Thread
                }
                logFile.appendNodeLog("Starting embedded nodejs-mobile runtime")
                val stdoutFd = ParcelFileDescriptor.open(
                    stdoutFile,
                    ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_APPEND
                ).detachFd()
                val stderrFd = ParcelFileDescriptor.open(
                    stderrFile,
                    ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_APPEND
                ).detachFd()
                if (!processTargets.publish(target)) return@Thread
                targetStore.markRunning(target)
                heartbeat = heartbeatExecutor.scheduleWithFixedDelay(
                    { runCatching { targetStore.heartbeat(generation) } },
                    HEARTBEAT_INTERVAL_MILLIS,
                    HEARTBEAT_INTERVAL_MILLIS,
                    TimeUnit.MILLISECONDS,
                )
                val exitCode = EmbeddedNodeRuntime.start(
                    libnode.absolutePath,
                    runtimeEntry.absolutePath,
                    workDir.absolutePath,
                    port,
                    "127.0.0.1",
                    "development",
                    stdoutFd,
                    stderrFd
                )
                val current = processTargets.publish(target)
                logFile.appendNodeLog("Embedded Node runtime exited with code=$exitCode, current=$current")
                runCatching { writeNodeExitMarkerIfAbsent(exitFile, exitCode) }
                    .onFailure { logFile.appendNodeLog("Exit marker commit failed: ${it.message}") }
                if (current && exitCode != 0) {
                    val nativeError = EmbeddedNodeRuntime.lastError().ifBlank { "No native dlerror detail." }
                    writeFailure(errorFile, logFile, "Embedded Node runtime exited with code=$exitCode\nNative error: $nativeError")
                } else if (current && runMode == MODE_SERVER) {
                    logFile.appendNodeLog("Node server process exited before preview endpoint became ready")
                }
            } catch (e: Exception) {
                if (processTargets.publish(target)) writeFailure(errorFile, logFile, e.stackTraceToString())
            } finally {
                heartbeat?.cancel(false)
                runCatching { targetStore.markInactive(target.generation) }
                    .onFailure { logFile.appendNodeLog("Active target cleanup failed: ${it.message}") }
                val current = processTargets.publish(target)
                runCatching {
                    writeNodeExitMarkerIfAbsent(
                        exitFile,
                        if (!current) STOPPED_EXIT_CODE else STARTUP_FAILURE_EXIT_CODE
                    )
                }.onFailure { logFile.appendNodeLog("Exit marker commit failed: ${it.message}") }
                activeExitFile = null
                activeLogFile = null
                if (processTargets.finish(target)) stopSelfResult(startId)
            }
        }, "VisioDroid-NodeProcess")
        try {
            worker.start()
        } catch (error: Throwable) {
            targetStore.markInactive(target.generation)
            processTargets.finish(target)
            throw error
        }

        return START_STICKY
    }

    override fun onDestroy() {
        stopping = true
        if (!preserveRecoverableOnDestroy) {
            processTargets.current()?.let { targetStore.markInactive(it.generation) }
        }
        processTargets.invalidate()
        runCatching { activeExitFile?.let { writeNodeExitMarkerIfAbsent(it, STOPPED_EXIT_CODE) } }
            .onFailure { activeLogFile?.appendNodeLog("Exit marker commit failed: ${it.message}") }
        super.onDestroy()
        Process.killProcess(Process.myPid())
    }

    private fun writeFailure(errorFile: File, logFile: File, message: String) {
        logFile.appendNodeLog("ERROR: $message")
        errorFile.writeText(buildString {
            appendLine(message)
            appendLine()
            appendLine("---- Full Node Runtime Log ----")
            append(runCatching { logFile.readText() }.getOrDefault("Unable to read Node log."))
        })
    }

    private fun createServerWrapper(entry: File, target: NodeProcessTarget): File {
        val wrapper = File(filesDir, "node_wrapper/${target.generation}.js")
        wrapper.parentFile?.mkdirs()
        val expected = NodeHttpReadinessProbe.expectedBody(target.identity, target.generation)
        val healthPath = "/.vds/health/node"
        wrapper.writeText(
            """
            const http = require('http');
            const originalEmit = http.Server.prototype.emit;
            http.Server.prototype.emit = function(event, req, res) {
              if (event === 'request' && req.url && req.url.split('?')[0] === ${jsString(healthPath)}) {
                res.writeHead(200, {'Content-Type': 'text/plain', 'Cache-Control': 'no-store'});
                res.end(${jsString(expected)});
                return true;
              }
              return originalEmit.apply(this, arguments);
            };
            require(${jsString(entry.canonicalPath)});
            """.trimIndent(),
        )
        return wrapper
    }

    private fun jsString(value: String): String = buildString {
        append('"')
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(ch)
            }
        }
        append('"')
    }

    private fun File.appendNodeLog(message: String) {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        appendText("[$time] $message\n")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_PORT = "port"
        const val EXTRA_PROJECT_PATH = "projectPath"
        const val EXTRA_RUNTIME_PROJECT_PATH = "runtimeProjectPath"
        const val EXTRA_SNAPSHOT_GENERATION = "snapshotGeneration"
        const val EXTRA_ENTRY_FILE = "entryFile"
        const val EXTRA_RUN_MODE = "runMode"
        const val EXTRA_SESSION_ID = "sessionId"
        const val EXTRA_GENERATION = "generation"
        const val EXTRA_OWNER = "owner"
        const val ACTION_STOP_GENERATION = "com.zfsn.visiodroidstudio.action.STOP_NODE_GENERATION"
        const val MODE_SERVER = "server"
        const val MODE_SCRIPT = "script"
        const val DEFAULT_PORT = 5520
        const val NODE_ERROR_FILE = "node_error"
        const val NODE_LOG_FILE = "node_runtime.log"
        const val NODE_EXIT_FILE = "node_exit"
        const val STOPPED_EXIT_CODE = -1
        const val STARTUP_FAILURE_EXIT_CODE = 1
        private const val HEARTBEAT_INTERVAL_MILLIS = 10_000L
        private val heartbeatExecutor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "VisioDroid-NodeHeartbeat").apply { isDaemon = true }
        }
    }
}
