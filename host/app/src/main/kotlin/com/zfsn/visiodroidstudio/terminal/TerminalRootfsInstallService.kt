package com.zfsn.visiodroidstudio.terminal

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.zfsn.visiodroidstudio.MainActivity
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TerminalRootfsInstallState(val phase: Phase = Phase.IDLE, val progress: Int = 0, val message: String = "等待 RootFS 安装", val resumable: Boolean = false) {
    enum class Phase { IDLE, DOWNLOADING, VERIFYING, EXTRACTING, INSTALLING, INSTALLED, FAILED, CANCELLED }
    val running get() = phase in setOf(Phase.DOWNLOADING, Phase.VERIFYING, Phase.EXTRACTING, Phase.INSTALLING)
}

class TerminalRootfsInstallService : Service() {
    private val binder = LocalBinder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow(TerminalRootfsInstallState())
    private val stateCoordinator = TerminalRootfsStateCoordinator()
    private val jobLock = Any()
    private var installationJob: Job? = null
    private var reconciliationJob: Job? = null
    private var transactionBarrierJob: Job? = null
    private lateinit var paths: TerminalPaths

    override fun onCreate() {
        super.onCreate()
        paths = TerminalPaths(filesDir)
        ensureNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()
        startForeground(NOTIFICATION_ID, notification(mutableState.value))
        if (installationJob?.isActive != true && reconciliationJob?.isActive != true) startReconciliation(stopWhenDone = true, startId = startId)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stateCoordinator.nextGeneration()
        synchronized(jobLock) {
            installationJob?.cancel()
            reconciliationJob?.cancel()
            installationJob = null
            reconciliationJob = null
            transactionBarrierJob = null
        }
        scope.cancel()
        super.onDestroy()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        cancelAndReconcile(startId)
    }

    inner class LocalBinder : Binder() {
        fun state(): StateFlow<TerminalRootfsInstallState> = mutableState.asStateFlow()
        fun snapshot(): TerminalRootfsInstallState = mutableState.value
        fun start(healthOnly: Boolean = false) {
            ContextCompat.startForegroundService(this@TerminalRootfsInstallService, Intent(this@TerminalRootfsInstallService, TerminalRootfsInstallService::class.java))
            if (healthOnly) startReconciliation(stopWhenDone = true) else startInstall()
        }
        fun cancel() = cancelAndReconcile()
    }

    private fun startInstall() {
        if (installationJob?.isActive == true) return
        lateinit var launchedJob: Job
        var startGeneration = 0L
        startGeneration = stateCoordinator.nextGeneration { generation ->
            startGeneration = generation
            launchedJob = scope.launch(start = CoroutineStart.LAZY) {
            val installContext = currentCoroutineContext()
            val publisherJob = installContext[Job] ?: return@launch
            val installer = TerminalRootfsInstaller(paths, checkCancelled = { installContext.ensureActive() })
            TerminalEnvironmentOperationCoordinator.withOperation {
            try {
                if (stateCoordinator.runIfCurrent(startGeneration, publisherJob) {}) {
                val source = TerminalRootfsSourceStorage(applicationContext).load()
                publishIfCurrent(startGeneration, publisherJob, TerminalRootfsInstallState(TerminalRootfsInstallState.Phase.DOWNLOADING, message = "正在下载 RootFS", resumable = TerminalRootfsDownloader(paths).isResumable(source)))
                val archive = TerminalRootfsDownloader(paths).download(source, cancelled = { !installContext.isActive }) { downloaded, total ->
                    publishIfCurrent(startGeneration, publisherJob, TerminalRootfsInstallState(TerminalRootfsInstallState.Phase.DOWNLOADING, ((downloaded * 70) / total.coerceAtLeast(1)).toInt().coerceIn(0, 70), "正在下载 RootFS", true))
                }
                publishIfCurrent(startGeneration, publisherJob, TerminalRootfsInstallState(TerminalRootfsInstallState.Phase.VERIFYING, 72, "正在校验 RootFS"))
                publishIfCurrent(startGeneration, publisherJob, TerminalRootfsInstallState(TerminalRootfsInstallState.Phase.EXTRACTING, 78, "正在安全解压 RootFS"))
                val result = installer.install(archive, source)
                finishCommittedInstall(startGeneration, publisherJob, result)
                }
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable + Dispatchers.IO) {
                    installer.clearStaging()
                    runCatching { installer.recoverIfNeeded() }
                    publishIfCurrent(startGeneration, publisherJob, TerminalRootfsInstallState(TerminalRootfsInstallState.Phase.CANCELLED, message = "安装已取消，可继续下载", resumable = paths.rootfsPart.exists()), stopWhenDone = true)
                }
            } catch (failure: Throwable) {
                installer.clearStaging()
                Log.e(TAG, "RootFS installation failed", failure)
                publishIfCurrent(startGeneration, publisherJob, TerminalRootfsInstallState(TerminalRootfsInstallState.Phase.FAILED, message = safeMessage(failure), resumable = paths.rootfsPart.exists()), stopWhenDone = true)
            } finally {
                synchronized(jobLock) {
                    if (installationJob === publisherJob) installationJob = null
                    if (transactionBarrierJob === publisherJob) transactionBarrierJob = null
                }
            }
            }
            }
            synchronized(jobLock) {
                installationJob = launchedJob
                transactionBarrierJob = launchedJob
            }
        }
        launchedJob.start()
    }

    private suspend fun finishCommittedInstall(startGeneration: Long, publisherJob: Job, result: TerminalInstallResult) {
        withContext(NonCancellable + Dispatchers.IO) {
            if (!result.committed) return@withContext
            val healthy = runCatching { TerminalHealthCheck(paths, nativeLibraryDir()).requireInstalled() }.isSuccess
            if (healthy) {
                publishIfCurrent(
                    startGeneration,
                    publisherJob,
                    TerminalRootfsInstallState(TerminalRootfsInstallState.Phase.INSTALLED, 100, "RootFS 已安装且健康"),
                    allowCommittedCancellation = true,
                    retryInitialization = true,
                    stopWhenDone = true,
                )
            } else {
                publishIfCurrent(startGeneration, publisherJob, TerminalRootfsInstallState(TerminalRootfsInstallState.Phase.FAILED, message = "RootFS 安装后健康检查失败"), allowCommittedCancellation = true, stopWhenDone = true)
            }
        }
    }

    private fun startReconciliation(stopWhenDone: Boolean, startId: Int? = null) {
        val reconciliationGeneration = stateCoordinator.nextGeneration()
        launchReconciliation(reconciliationGeneration, stopWhenDone, startId, barrierJob = null)
    }

    private fun cancelAndReconcile(startId: Int? = null) {
        stateCoordinator.nextGeneration { reconciliationGeneration ->
            val barrierJob = synchronized(jobLock) { transactionBarrierJob ?: installationJob }
            barrierJob?.cancel()
            reconciliationJob?.cancel()
            launchReconciliation(reconciliationGeneration, stopWhenDone = true, startId = startId, barrierJob = barrierJob)
        }
    }

    private fun launchReconciliation(reconciliationGeneration: Long, stopWhenDone: Boolean, startId: Int?, barrierJob: Job?) {
        lateinit var launchedJob: Job
        launchedJob = scope.launch(start = CoroutineStart.LAZY) {
            val publisherJob = currentCoroutineContext()[Job] ?: return@launch
            TerminalEnvironmentOperationCoordinator.withOperation {
            try {
                TerminalRootfsReconciliation.afterBarrier(barrierJob) { }
                if (stateCoordinator.runIfCurrent(reconciliationGeneration, publisherJob) {}) {
                val checkReconciliationCancelled = {
                    publisherJob.ensureActive()
                    if (stateCoordinator.currentGeneration() != reconciliationGeneration) {
                        throw CancellationException("RootFS reconciliation generation changed")
                    }
                }
                val healthy = TerminalRootfsReconciler(
                    recover = {
                        TerminalEnvironmentRestorer(
                            paths,
                            settingsStore = AndroidTerminalEnvironmentSettingsStore(this@TerminalRootfsInstallService),
                            healthCheck = { TerminalRestoredEnvironmentValidator(paths).isHealthy() },
                        ).reconcile()
                        TerminalRootfsInstaller(paths).recoverIfNeeded(checkReconciliationCancelled)
                    },
                    health = { runCatching { TerminalHealthCheck(paths, nativeLibraryDir()).requireInstalled() }.isSuccess },
                    checkCancelled = checkReconciliationCancelled,
                ).reconcile()
                val state = TerminalRootfsReconciliation.state(healthy, paths.rootfsPart.exists())
                publishIfCurrent(reconciliationGeneration, publisherJob, state, retryInitialization = healthy, stopWhenDone = stopWhenDone, startId = startId)
                }
            } catch (cancelled: CancellationException) {
                Log.i(TAG, "RootFS reconciliation cancelled", cancelled)
                publishIfCurrent(
                    reconciliationGeneration,
                    publisherJob,
                    TerminalRootfsInstallState(TerminalRootfsInstallState.Phase.CANCELLED, message = "RootFS 恢复已取消", resumable = paths.rootfsPart.exists()),
                    allowCommittedCancellation = true,
                    stopWhenDone = stopWhenDone,
                    startId = startId,
                )
            } catch (failure: Throwable) {
                Log.e(TAG, "RootFS reconciliation recovery failed", failure)
                publishIfCurrent(
                    reconciliationGeneration,
                    publisherJob,
                    TerminalRootfsInstallState(TerminalRootfsInstallState.Phase.FAILED, message = "RootFS 事务恢复失败，请重试", resumable = paths.rootfsPart.exists()),
                    stopWhenDone = stopWhenDone,
                    startId = startId,
                )
            } finally {
                synchronized(jobLock) {
                    if (reconciliationJob === publisherJob) reconciliationJob = null
                }
            }
            }
        }
        reconciliationJob = launchedJob
        launchedJob.start()
    }

    private fun publishIfCurrent(
        expectedGeneration: Long,
        publisherJob: Job?,
        state: TerminalRootfsInstallState,
        allowCommittedCancellation: Boolean = false,
        retryInitialization: Boolean = false,
        stopWhenDone: Boolean = false,
        startId: Int? = null,
    ): Boolean = stateCoordinator.runIfCurrent(expectedGeneration, publisherJob, allowCommittedCancellation) {
        var published = state
        if (retryInitialization) {
            runCatching {
                startService(Intent(this, TerminalSessionService::class.java).setAction(TerminalSessionService.ACTION_RETRY_INITIALIZATION))
            }.onFailure {
                Log.w(TAG, "RootFS installed but terminal retry could not be started", it)
                published = state.copy(message = "${state.message}，终端会话将在下次打开时恢复")
            }
        }
        mutableState.value = published
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(published))
        if (stopWhenDone) {
            if (startId == null) stopSelf() else stopSelf(startId)
        }
    }

    private fun notification(state: TerminalRootfsInstallState) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(applicationInfo.icon)
        .setContentTitle("RootFS 安装")
        .setContentText(state.message)
        .setProgress(100, state.progress, state.running && state.progress == 0)
        .setOngoing(state.running)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        .build()

    private fun nativeLibraryDir() = applicationInfo.nativeLibraryDir?.let(::File) ?: File(filesDir, "missing-native")
    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL_ID, "RootFS 安装", NotificationManager.IMPORTANCE_LOW))
        }
    }
    private fun safeMessage(failure: Throwable) = when (failure) {
        is RootfsHashMismatchException -> "RootFS 校验失败，请重试"
        is RootfsDownloadException -> failure.message?.take(120) ?: "RootFS 下载失败，请重试"
        is RootfsArchiveException -> "RootFS 归档不安全或已损坏"
        else -> "RootFS 安装失败，请重试"
    }
    companion object {
        private const val TAG = "TerminalRootfsInstall"
        private const val CHANNEL_ID = "terminal_rootfs_install"
        private const val NOTIFICATION_ID = 7208
    }
}

internal object TerminalRootfsReconciliation {
    suspend fun afterBarrier(barrierJob: Job?, block: suspend () -> Unit) {
        barrierJob?.join()
        block()
    }

    fun state(healthy: Boolean, resumable: Boolean): TerminalRootfsInstallState =
        if (healthy) TerminalRootfsInstallState(TerminalRootfsInstallState.Phase.INSTALLED, 100, "RootFS 已安装且健康")
        else TerminalRootfsInstallState(TerminalRootfsInstallState.Phase.CANCELLED, message = "RootFS 安装已暂停，可继续下载", resumable = resumable)
}

internal class TerminalRootfsReconciler(
    private val recover: () -> Unit,
    private val health: () -> Boolean,
    private val checkCancelled: () -> Unit = {},
) {
    suspend fun reconcile(): Boolean = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        checkCancelled()
        withContext(NonCancellable) { recover() }
        currentCoroutineContext().ensureActive()
        checkCancelled()
        health()
    }
}
