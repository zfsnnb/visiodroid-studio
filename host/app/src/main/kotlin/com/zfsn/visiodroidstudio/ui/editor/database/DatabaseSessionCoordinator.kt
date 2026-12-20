package com.zfsn.visiodroidstudio.ui.editor.database

import android.content.Context
import android.content.Intent
import com.zfsn.visiodroidstudio.ui.editor.php.PHPProcess
import com.zfsn.visiodroidstudio.ui.editor.php.PHPServerHelper
import com.zfsn.visiodroidstudio.ui.editor.php.PhpProcessTarget
import com.zfsn.visiodroidstudio.ui.editor.PreviewSnapshotCoordinator
import com.zfsn.visiodroidstudio.ui.editor.PreviewSnapshotLease
import java.io.File

object DatabaseSessionCoordinator {
    private val phpOperationGate = Any()
    private val phpSessions = PhpSessionState()
    private val phpSnapshotLeases = linkedMapOf<Long, PreviewSnapshotLease>()

    data class StopResult(
        val phpStopped: Boolean,
        val databaseStopped: Boolean,
        val pendingOrStarting: Boolean = false,
    ) {
        val stopped: Boolean = phpStopped && databaseStopped && !pendingOrStarting
        val detail: String = if (stopped) "PHP 与 MariaDB 已停止" else "PHP 与 MariaDB 停止超时"
    }

    fun beginPhpOnlyAcquire(
        projectDir: File,
        preferredPort: Int,
        owner: String,
        runtimeProjectDir: File = projectDir,
        snapshotGeneration: Long = 0L,
    ): PhpAcquireRequest = synchronized(phpOperationGate) {
        val identity = PhpIdentity(
            projectDir.canonicalPath,
            preferredPort.coerceIn(1024, 65535),
            runtimeProjectDir.canonicalPath,
            snapshotGeneration,
        )
        if (phpSessions.activeLease()?.identity?.let { it != identity } == true) {
            phpSnapshotLeases.values.forEach(PreviewSnapshotCoordinator::release)
            phpSnapshotLeases.clear()
        }
        phpSessions.begin(identity, PhpOwner(owner))
    }

    fun acquirePhpOnly(
        context: Context,
        projectDir: File,
        request: PhpAcquireRequest,
        ensureCurrent: () -> Unit = {},
    ): PhpLease? {
        return synchronized(phpOperationGate) {
            if (!phpSessions.isCurrent(request)) return@synchronized null
            val php = PHPServerHelper(
                context.applicationContext,
                File(request.identity.projectPath),
                File(request.identity.runtimeProjectPath),
                request.identity.snapshotGeneration,
            )
            val target = PhpProcessTarget(request.generation, request.identity, request.owner)
            val ready = php.ensureServerReady(target) {
                if (!phpSessions.isCurrent(request)) return@ensureServerReady false
                ensureCurrent()
                phpSessions.isCurrent(request)
            }
            var lease: PhpLease? = null
            try {
                if (!PhpAcquireCompletion.isSuccessful(request, ready, ensureCurrent)) return@synchronized null
                val published = phpSessions.publish(request) ?: return@synchronized null
                lease = published
                if (published.identity.snapshotGeneration > 0L) {
                    val snapshotLease = PreviewSnapshotCoordinator.acquire(
                        published.identity.snapshotGeneration,
                        "php:${published.token}",
                    ) ?: return@synchronized null
                    phpSnapshotLeases[published.token] = snapshotLease
                }
                published
            } finally {
                val missingSnapshotLease = lease?.let {
                    it.identity.snapshotGeneration > 0L && phpSnapshotLeases[it.token] == null
                } == true
                if (lease == null || missingSnapshotLease) {
                    lease?.let(phpSessions::release)
                    php.stopServer(target)
                }
            }
        }
    }

    fun cancelPhpOnlyAcquire(request: PhpAcquireRequest) {
        phpSessions.cancel(request)
    }

    fun releasePhpOnly(context: Context, lease: PhpLease?): Boolean {
        if (lease == null) return false
        val release = phpSessions.release(lease)
        if (!release.released) return false
        synchronized(phpOperationGate) {
            phpSnapshotLeases.remove(lease.token)?.let(PreviewSnapshotCoordinator::release)
        }
        if (release.shouldStop) {
            val helper = PHPServerHelper(
                context.applicationContext,
                File(lease.identity.projectPath),
                File(lease.identity.runtimeProjectPath),
                lease.identity.snapshotGeneration,
            )
            helper.stopServer(
                PhpProcessTarget(lease.serviceGeneration, lease.identity, lease.owner),
            )
            if (PHPProcess.lifecycle.awaitStopped(2_500L) && lease.identity.snapshotGeneration > 0L) {
                PHPServerHelper.finishSnapshotProcess(lease.identity.snapshotGeneration)
            }
        }
        return true
    }

    fun startDatabaseForProject(
        context: Context,
        projectDir: File,
        ensureCurrent: () -> Unit = {},
    ): ProjectDatabaseRuntimeStatus {
        val runtime = ProjectDatabaseRuntime(context.applicationContext, projectDir)
        val config = ProjectDatabaseManager(projectDir).readConfig()
            ?: error("请先初始化项目数据库")
        ensureCurrent()
        return runtime.status().takeIf { it.running } ?: runtime.startAndWait()
    }

    fun stopActiveSession(context: Context): StopResult {
        val phpStopped = stopPhp(context)
        val databaseStopped = stopDatabase(context)
        return StopResult(phpStopped = phpStopped, databaseStopped = databaseStopped)
    }

    fun stopPhp(context: Context): Boolean {
        val app = context.applicationContext
        phpSessions.clear()
        synchronized(phpOperationGate) {
            phpSnapshotLeases.values.forEach(PreviewSnapshotCoordinator::release)
            phpSnapshotLeases.clear()
        }
        app.stopService(Intent(app, PHPProcess::class.java))
        return PHPProcess.lifecycle.awaitStopped(STOP_TIMEOUT_MS)
    }

    fun stopDatabase(context: Context): Boolean {
        val app = context.applicationContext
        app.stopService(Intent(app, ProjectDatabaseService::class.java))
        return ProjectDatabaseService.lifecycle.awaitStopped(STOP_TIMEOUT_MS)
    }

    fun setKeepConnected(context: Context, projectDir: File, enabled: Boolean) {
        val applicationContext = context.applicationContext
        val manager = ProjectDatabaseManager(projectDir)
        val previous = manager.readConfig()?.keepConnected ?: true
        if (previous != enabled) manager.updateKeepConnected(enabled)
        try {
            if (enabled) {
                val restored = ProjectDatabaseRuntime(applicationContext, projectDir).startAndWait()
                require(restored.running) { restored.detail }
            } else {
                require(ProjectDatabaseRuntime(applicationContext, projectDir).stopAndWait()) {
                    "MariaDB 后台连接停止超时"
                }
            }
        } catch (error: Exception) {
            if (enabled) ProjectDatabaseRuntime(applicationContext, projectDir).stopAndWait()
            manager.updateKeepConnected(previous)
            if (previous) runCatching { restoreForProject(applicationContext, projectDir) }
            throw error
        }
    }

    fun isKeepConnected(context: Context, projectDir: File): Boolean =
        ProjectDatabaseManager(projectDir).readConfig()?.keepConnected ?: true

    fun restoreForProject(context: Context, projectDir: File): ProjectDatabaseRuntimeStatus? {
        if (!isKeepConnected(context, projectDir)) return null
        val manager = ProjectDatabaseManager(projectDir)
        if (!manager.isInitialized()) return null
        return startDatabaseForProject(context, projectDir)
    }

    fun <T> withStoppedDatabaseSnapshot(
        context: Context,
        projectDir: File,
        shouldContinue: () -> Boolean,
        block: () -> T,
    ): T {
        val runtime = ProjectDatabaseRuntime(context.applicationContext, projectDir)
        val wasRunning = runtime.status().running
        if (wasRunning) require(runtime.stopAndWait()) { "MariaDB 未能安全停止，已取消数据库快照" }
        try {
            check(shouldContinue()) { "数据库快照已取消" }
            return block()
        } finally {
            if (wasRunning) {
                val restored = runtime.startAndWait()
                require(restored.running) { "数据库快照完成后 MariaDB 恢复失败：${restored.detail}" }
            }
        }
    }

    private const val STOP_TIMEOUT_MS = 4_000L
}
