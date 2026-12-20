package com.zfsn.visiodroidstudio.ui.editor.database

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class ProjectDatabaseService : Service() {
    @Volatile private var process: Process? = null
    private val starting = AtomicBoolean(false)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val startToken = DatabaseStartToken(intent?.getLongExtra(EXTRA_START_TOKEN, 0L) ?: 0L)
        val projectPath = intent?.getStringExtra(EXTRA_PROJECT_PATH).orEmpty()
        val executablePath = intent?.getStringExtra(EXTRA_EXECUTABLE_PATH).orEmpty()
        val port = intent?.getIntExtra(EXTRA_PORT, 0) ?: 0
        val lifecycleTarget = intent?.getStringExtra(EXTRA_LIFECYCLE_TARGET).orEmpty()
        val projectDir = File(projectPath)
        val executable = File(executablePath)
        val manager = ProjectDatabaseManager(projectDir)
        val config = manager.readConfig()
        val expectedTarget = config?.let { lifecycleTarget(projectDir, it.port) }
        if (startToken.value <= 0L || !projectDir.isDirectory || !executable.isFile || config == null ||
            port != config.port || lifecycleTarget != expectedTarget
        ) {
            lifecycle.startRequestFailed(startToken)
            if (!lifecycle.isActive()) stopSelf(startId)
            return START_NOT_STICKY
        }
        if (!starting.compareAndSet(false, true)) {
            lifecycle.startRequestFailed(startToken)
            return START_STICKY
        }
        if (!lifecycle.serviceStarted(startToken, lifecycleTarget)) {
            starting.set(false)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val worker = Thread({
            val activeProject = File(filesDir, ACTIVE_PROJECT_FILE)
            var processToken: DatabaseProcessToken? = null
            runCatching {
                manager.logFile.parentFile?.mkdirs()
                val activeMarker = DatabaseActiveMarker(projectDir.canonicalPath, lifecycleTarget)
                activeProject.writeText(DatabaseActiveMarkerState.encode(activeMarker))
                val runtimeLibDir = File(filesDir, "php/lib")
                val runtimeConfig = manager.writeRuntimeServerConfig(privateRuntimeDirectory(projectDir))
                process = ProcessBuilder(
                    executable.absolutePath,
                    "--defaults-file=${runtimeConfig.absolutePath}",
                    "--skip-grant-tables",
                ).directory(manager.databaseDir)
                    .redirectErrorStream(true)
                    .apply { environment()["LD_LIBRARY_PATH"] = runtimeLibDir.absolutePath }
                    .start()
                processToken = requireNotNull(lifecycle.processStarted(lifecycleTarget)) {
                    "MariaDB process target lost ownership before publication"
                }
                process?.inputStream?.bufferedReader()?.useLines { lines ->
                    lines.forEach { manager.logFile.appendText(it + "\n") }
                }
                process?.waitFor()
            }.onFailure { manager.logFile.appendText("启动失败: ${it.message.orEmpty()}\n") }
            processToken?.let(lifecycle::processStopped)
            val marker = activeProject.takeIf(File::isFile)?.let {
                runCatching { DatabaseActiveMarkerState.decode(it.readText()) }.getOrNull()
            }
            if (marker == DatabaseActiveMarker(projectDir.canonicalPath, lifecycleTarget)) {
                activeProject.delete()
            }
            starting.set(false)
            lifecycle.workerStopped()
            stopSelf()
        }, "VDS-MariaDB")
        lifecycle.workerStarted()
        worker.start()
        return START_STICKY
    }

    override fun onDestroy() {
        process?.let { running ->
            running.destroy()
            if (!running.waitFor(1500, TimeUnit.MILLISECONDS)) running.destroyForcibly()
        }
        process = null
        starting.set(false)
        lifecycle.serviceStopped()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun privateRuntimeDirectory(projectDir: File): File = File(
        filesDir,
        "mariadb-runtime/${projectDir.canonicalPath.hashCode().toUInt().toString(16)}",
    )

    companion object {
        const val EXTRA_PROJECT_PATH = "projectPath"
        const val EXTRA_EXECUTABLE_PATH = "executablePath"
        const val EXTRA_PORT = "port"
        const val EXTRA_LIFECYCLE_TARGET = "lifecycleTarget"
        const val EXTRA_START_TOKEN = "startToken"
        const val ACTIVE_PROJECT_FILE = "mariadb-active-project"
        internal val lifecycle = DatabaseServiceLifecycleState()

        fun lifecycleTarget(projectDir: File, port: Int): String =
            DatabaseActiveMarkerState.lifecycleTarget(projectDir.canonicalPath, port)

        fun runtimeLogFile(context: Context, projectDir: File): File = File(
            context.filesDir,
            "mariadb-runtime/${projectDir.canonicalPath.hashCode().toUInt().toString(16)}/logs/mariadb.log",
        )
    }
}
