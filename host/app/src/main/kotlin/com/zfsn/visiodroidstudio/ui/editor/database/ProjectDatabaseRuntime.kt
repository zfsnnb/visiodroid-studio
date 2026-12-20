package com.zfsn.visiodroidstudio.ui.editor.database

import android.content.Context
import android.content.Intent
import com.zfsn.visiodroidstudio.ui.editor.php.PHPServerHelper
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

data class ProjectDatabaseRuntimeStatus(
    val initialized: Boolean,
    val runtimeAvailable: Boolean,
    val running: Boolean,
    val detail: String,
)

class ProjectDatabaseRuntime(private val context: Context, private val projectDir: File) {
    private val manager = ProjectDatabaseManager(projectDir)
    private val runtimeRepository = MariaDbRuntimeRepository.forContext(context)
    val runtimeState = runtimeRepository.state
    var latestDiagnosticReport: DatabaseDiagnosticReport? = null
        private set

    fun status(): ProjectDatabaseRuntimeStatus {
        val config = manager.readConfig()
        val runtime = installedRuntime()
        val activeProject = recoverActiveProjectPath()
        val running = config?.let { canConnect(it.port) } == true && activeProject == projectDir.canonicalPath
        val detail = when {
            config == null -> "先初始化项目数据库目录和 PHP 连接文件"
            runtime == null -> "MariaDB 10.11.4 云端运行时尚未安装"
            running -> "MariaDB 正在 127.0.0.1:${config.port} 运行"
            else -> "MariaDB 已配置，等待启动"
        }
        return ProjectDatabaseRuntimeStatus(manager.isInitialized(), runtime != null, running, detail)
    }

    fun start(): ProjectDatabaseRuntimeStatus {
        val config = manager.readConfig() ?: return status()
        if (!manager.isInitialized()) return status()
        if (status().running) return status()
        recoverActiveProjectPath()?.takeIf { it != projectDir.canonicalPath }?.let {
            error("当前已有其他项目数据库正在运行，请先停止后再启动")
        }
        val lifecycleTarget = ProjectDatabaseService.lifecycleTarget(projectDir, config.port)
        ProjectDatabaseService.lifecycle.activeTarget()?.takeIf { it != lifecycleTarget }?.let {
            error("当前项目数据库正在使用其他端口运行，请先停止后再启动")
        }
        val executable = requireRuntime().executable
        DatabaseServiceStartDispatch.dispatchIfAbsent(ProjectDatabaseService.lifecycle, lifecycleTarget) { startToken ->
            context.startService(Intent(context, ProjectDatabaseService::class.java).apply {
                putExtra(ProjectDatabaseService.EXTRA_PROJECT_PATH, projectDir.absolutePath)
                putExtra(ProjectDatabaseService.EXTRA_EXECUTABLE_PATH, executable.absolutePath)
                putExtra(ProjectDatabaseService.EXTRA_PORT, config.port)
                putExtra(ProjectDatabaseService.EXTRA_LIFECYCLE_TARGET, lifecycleTarget)
                putExtra(ProjectDatabaseService.EXTRA_START_TOKEN, startToken.value)
            })
        }
        return status()
    }

    fun startAndWait(timeoutMs: Long = 10_000L): ProjectDatabaseRuntimeStatus {
        val config = manager.readConfig() ?: return status()
        start()
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline && !canConnect(config.port)) Thread.sleep(200L)
        if (!canConnect(config.port)) {
            latestDiagnosticReport = connectionDiagnostic("MariaDB 启动失败或等待就绪超时")
            return status().copy(detail = "MariaDB 启动失败或等待就绪超时，请查看诊断详情。")
        }
        return status()
    }

    fun initialize(config: ProjectDatabaseConfig): ProjectDatabaseConfig {
        latestDiagnosticReport = null
        val initializing = initializationLocks.computeIfAbsent(projectDir.canonicalPath) { AtomicBoolean(false) }
        check(initializing.compareAndSet(false, true)) { "项目数据库正在初始化，请稍候" }
        return try {
            val installed = requireRuntime()
            manager.initializeFromRuntime(installed.bootstrapDir, config)
        } catch (error: Exception) {
            latestDiagnosticReport = connectionDiagnostic(error.message.orEmpty())
            throw error
        } finally {
            initializing.set(false)
        }
    }

    fun setKeepConnected(keepConnected: Boolean) {
        latestDiagnosticReport = null
        try {
            manager.updateKeepConnected(keepConnected)
        } catch (error: Exception) {
            latestDiagnosticReport = connectionDiagnostic(error.message.orEmpty())
            throw error
        }
    }

    fun cancelRuntimeDownload() = MariaDbRuntimeInstallCoordinator.cancel()

    fun stop() {
        context.stopService(Intent(context, ProjectDatabaseService::class.java))
    }

    fun stopAndWait(timeoutMs: Long = 4_000L): Boolean {
        stop()
        return ProjectDatabaseService.lifecycle.awaitStopped(timeoutMs) && !status().running
    }

    fun testConnection(config: ProjectDatabaseConfig): String {
        latestDiagnosticReport = null
        return try {
            testConnectionCurrent(config)
        } catch (error: Exception) {
            latestDiagnosticReport = connectionDiagnostic(error.message.orEmpty())
            throw error
        }
    }

    private fun testConnectionCurrent(config: ProjectDatabaseConfig): String {
        manager.initialize(config)
        if (!canConnect(config.port)) {
            start()
            val deadline = System.currentTimeMillis() + 10_000L
            while (System.currentTimeMillis() < deadline && !canConnect(config.port)) Thread.sleep(200L)
        }
        require(canConnect(config.port)) {
            manager.logFile.takeIf(File::isFile)?.readText().orEmpty().ifBlank { "MariaDB 未能在端口 ${config.port} 启动" }
        }
        val phpRequest = DatabaseSessionCoordinator.beginPhpOnlyAcquire(
            projectDir = projectDir,
            preferredPort = PHPServerHelper.DEFAULT_PORT,
            owner = "database-connection-test",
        )
        var phpLease: PhpLease? = null
        try {
            phpLease = DatabaseSessionCoordinator.acquirePhpOnly(context, projectDir, phpRequest)
            requireNotNull(phpLease) { "PHP 运行环境启动失败" }
            val target = File(manager.databaseDir, "php/self_test.php")
            val endpoint = PHPServerHelper.relativeUrl(projectDir, target, phpLease.identity.port)
            var lastFailure = ""
            repeat(DATABASE_TEST_MAX_ATTEMPTS) { attempt ->
                val result = runCatching {
                    val connection = java.net.URL(endpoint).openConnection() as HttpURLConnection
                    connection.connectTimeout = 3_000
                    connection.readTimeout = 8_000
                    val response = (if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream)
                        ?.bufferedReader()?.use { it.readText() }.orEmpty()
                    require(connection.responseCode in 200..299 && response.contains("\"ok\":true")) {
                        response.ifBlank { "PDO/MySQLi 连接测试失败，HTTP ${connection.responseCode}" }
                    }
                }
                if (result.isSuccess) {
                    latestDiagnosticReport = null
                    return "PDO 与 MySQLi 建表、写入、查询、删除测试通过"
                }
                lastFailure = result.exceptionOrNull()?.message.orEmpty()
                if (attempt + 1 < DATABASE_TEST_MAX_ATTEMPTS) Thread.sleep(DATABASE_TEST_RETRY_DELAY_MS)
            }
            error(lastFailure.ifBlank { "连接测试失败，请查看诊断详情。" })
        } finally {
            if (phpLease == null) DatabaseSessionCoordinator.cancelPhpOnlyAcquire(phpRequest)
            DatabaseSessionCoordinator.releasePhpOnly(context, phpLease)
        }
    }

    private fun installedRuntime(): MariaDbRuntimeInstaller.InstalledRuntime? =
        runtimeRepository.installedOrNull(runtimeInstallDir())

    private fun requireRuntime(): MariaDbRuntimeInstaller.InstalledRuntime =
        installedRuntime() ?: error("MariaDB 运行时尚未安装完成")

    private fun runtimeInstallDir(): File = File(context.filesDir, "runtimes/mariadb/10.11.4")

    private fun activeMarker(): DatabaseActiveMarker? = File(context.filesDir, ProjectDatabaseService.ACTIVE_PROJECT_FILE)
        .takeIf(File::isFile)
        ?.let { runCatching { DatabaseActiveMarkerState.decode(it.readText()) }.getOrNull() }

    private fun recoverActiveProjectPath(): String? {
        val marker = File(context.filesDir, ProjectDatabaseService.ACTIVE_PROJECT_FILE)
        val activeMarker = activeMarker() ?: run {
            runCatching { marker.delete() }
            return null
        }
        if (DatabaseActiveMarkerState.isValid(
                activeMarker,
                activeMarker.projectPath,
                ProjectDatabaseService.lifecycle.activeTarget(),
            )) return activeMarker.projectPath
        runCatching { marker.delete() }
        return null
    }

    private fun connectionDiagnostic(failure: String): DatabaseDiagnosticReport {
        val phpSnapshot = DatabaseDiagnostics.readPhpSnapshot(
            File(context.filesDir, com.zfsn.visiodroidstudio.ui.editor.php.PHPProcess.PHP_ERROR_FILE),
            File(context.filesDir, com.zfsn.visiodroidstudio.ui.editor.php.PHPProcess.PHP_LOG_FILE),
        )
        return DatabaseDiagnostics.report(
            failure = failure,
            projectMariaDbLog = DatabaseDiagnostics.readSnapshot(manager.logFile),
            privateRuntimeLog = DatabaseDiagnostics.readSnapshot(ProjectDatabaseService.runtimeLogFile(context, projectDir)),
            phpError = phpSnapshot.errorText,
            phpRuntimeLog = phpSnapshot.runtimeText,
        )
    }

    private fun canConnect(port: Int): Boolean = runCatching {
        Socket().use { socket -> socket.connect(InetSocketAddress("127.0.0.1", port), 250) }
        true
    }.getOrDefault(false)

    companion object {
        private const val DATABASE_TEST_MAX_ATTEMPTS = 8
        private const val DATABASE_TEST_RETRY_DELAY_MS = 500L
        private val initializationLocks = ConcurrentHashMap<String, AtomicBoolean>()
    }
}
