package com.zfsn.visiodroidstudio.terminal

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.zfsn.visiodroidstudio.MainActivity
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TerminalEnvironmentOperationState(
    val phase: Phase = Phase.IDLE,
    val progress: Int = 0,
    val message: String = "等待环境操作",
    val detail: String = "",
) {
    enum class Phase { IDLE, BACKING_UP, IMPORTING, VERIFYING, RESTORING, UNINSTALLING, SUCCEEDED, FAILED, CANCELLED }
    val running get() = phase in setOf(Phase.BACKING_UP, Phase.IMPORTING, Phase.VERIFYING, Phase.RESTORING, Phase.UNINSTALLING)
}

class TerminalEnvironmentManagementService : Service() {
    private val binder = LocalBinder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow(TerminalEnvironmentOperationState())
    private var operationJob: Job? = null
    private var reconciliationJob: Job? = null
    private var generation = 0L
    private lateinit var paths: TerminalPaths
    private lateinit var settingsStore: AndroidTerminalEnvironmentSettingsStore

    override fun onCreate() {
        super.onCreate()
        paths = TerminalPaths(filesDir)
        settingsStore = AndroidTerminalEnvironmentSettingsStore(this)
        ensureNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder = binder
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, notification(mutableState.value))
        if (operationJob?.isActive != true && reconciliationJob?.isActive != true) {
            val reconciliationGeneration = generation
            reconciliationJob = scope.launch {
                try {
                    TerminalEnvironmentOperationCoordinator.withOperation { reconcileAll() }
                } finally {
                    if (generation == reconciliationGeneration && operationJob?.isActive != true) finishStartedWork(startId)
                }
            }
        }
        return START_NOT_STICKY
    }
    override fun onDestroy() {
        generation++
        operationJob?.cancel()
        scope.cancel()
        reconciliationJob?.cancel()
        super.onDestroy()
    }
    override fun onTimeout(startId: Int, fgsType: Int) {
        generation++
        operationJob?.cancel()
        reconciliationJob?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    inner class LocalBinder : Binder() {
        fun state(): StateFlow<TerminalEnvironmentOperationState> = mutableState.asStateFlow()
        fun backup(uri: Uri, includeFonts: Boolean = true) = launchOperation(TerminalEnvironmentOperationState.Phase.BACKING_UP) {
            quiesceSessions()
            val operationContext = currentCoroutineContext()
            TerminalRootfsInstaller(paths).recoverIfNeeded { operationContext.ensureActive() }
            TerminalEnvironmentRestorer(paths, settingsStore = settingsStore, healthCheck = ::healthyWithoutNative).reconcile()
            TerminalHealthCheck(paths, File(applicationInfo.nativeLibraryDir)).requireInstalled()
            TerminalEnvironmentLock(paths).withLock {
                TerminalEnvironmentBackupSnapshot(paths) { operationContext.ensureActive() }
                    .create(settingsStore.read(), includeFonts).use { snapshot ->
                        paths.backupExportTemp.outputStream().buffered().use { output -> TerminalEnvironmentArchive(paths).writeSnapshot(output, snapshot) }
                    }
            }
            validateExportTemp()
            copyExportToSaf(uri)
        }

        fun restore(uri: Uri) = launchOperation(TerminalEnvironmentOperationState.Phase.IMPORTING) {
            quiesceSessions()
            val operationContext = currentCoroutineContext()
            paths.downloads.mkdirs()
            copyImport(uri)
            var newSettings = ""
            TerminalEnvironmentLock(paths).withLock {
                update(TerminalEnvironmentOperationState.Phase.VERIFYING, 45, "正在校验备份")
                paths.importTemp.inputStream().buffered().use { input ->
                    TerminalEnvironmentArchive(paths, checkCancelled = { operationContext.ensureActive() }).extract(input, paths.restoreStaging)
                }
                newSettings = paths.restoreStaging.resolve("settings.json").readText()
                TerminalSettingsJsonCodec.decode(newSettings)
                update(TerminalEnvironmentOperationState.Phase.RESTORING, 75, "正在原子恢复")
            }
            withContext(NonCancellable) {
                TerminalEnvironmentRestorer(paths, settingsStore = settingsStore, healthCheck = ::healthyWithoutNative)
                    .commit(newSettingsJson = newSettings)
            }
        }

        fun uninstall(clearSessionRecords: Boolean) = launchOperation(TerminalEnvironmentOperationState.Phase.UNINSTALLING) {
            quiesceSessions()
            TerminalEnvironmentUninstaller(paths, settingsStore) { TerminalRootfsSourceStorage(this@TerminalEnvironmentManagementService).restoreDefault() }
                .uninstall(clearSessionRecords)
        }
        fun cancel() { operationJob?.cancel() }
    }

    private fun launchOperation(phase: TerminalEnvironmentOperationState.Phase, block: suspend () -> Unit) {
        if (operationJob?.isActive == true) return
        startForeground(NOTIFICATION_ID, notification(mutableState.value))
        val operationGeneration = ++generation
        operationJob = scope.launch {
            TerminalEnvironmentOperationCoordinator.withOperation {
                update(phase, 5, when (phase) {
                    TerminalEnvironmentOperationState.Phase.BACKING_UP -> "正在导出终端环境"
                    TerminalEnvironmentOperationState.Phase.IMPORTING -> "正在导入终端环境"
                    TerminalEnvironmentOperationState.Phase.UNINSTALLING -> "正在卸载终端环境"
                    else -> "正在处理终端环境"
                })
                var quiesced = false
                try {
                    quiesced = true
                    block()
                    if (generation == operationGeneration) update(TerminalEnvironmentOperationState.Phase.SUCCEEDED, 100, "终端环境操作完成")
                } catch (cancelled: CancellationException) {
                    withContext(NonCancellable) { reconcileAll() }
                    if (generation == operationGeneration) update(TerminalEnvironmentOperationState.Phase.CANCELLED, 0, "操作已取消")
                } catch (failure: Throwable) {
                    withContext(NonCancellable) { runCatching { reconcileAll() } }
                    Log.e(TAG, "Terminal environment operation failed", failure)
                    if (generation == operationGeneration) {
                        val partial = if (phase == TerminalEnvironmentOperationState.Phase.BACKING_UP) "，目标文档可能不完整" else ""
                        mutableState.value = TerminalEnvironmentOperationState(TerminalEnvironmentOperationState.Phase.FAILED, message = "操作失败，可重试$partial", detail = failure.message.orEmpty())
                    }
                } finally {
                    cleanupTemporaryFiles()
                    if (quiesced) resumeSessions()
                    if (reconciliationJob?.isActive != true) finishStartedWork()
                }
            }
        }
    }

    private suspend fun quiesceSessions() {
        TerminalSessionService.prepareInstanceAwait()
        startService(Intent(this, TerminalSessionService::class.java))
        val result = TerminalSessionService.quiesceForEnvironmentOperation()
        if (!result.success) error("终端 runtime 关闭失败：${result.residualIds} ${result.error.orEmpty()}")
    }

    private fun validateExportTemp() {
        if (paths.backupValidationStaging.exists()) safeDeleteTree(paths.backupValidationStaging, paths.terminalRoot)
        paths.backupExportTemp.inputStream().buffered().use { TerminalEnvironmentArchive(paths).extract(it, paths.backupValidationStaging) }
        safeDeleteTree(paths.backupValidationStaging, paths.terminalRoot)
    }

    private suspend fun copyImport(uri: Uri) {
        Files.deleteIfExists(paths.importTemp.toPath())
        contentResolver.openInputStream(uri)?.buffered()?.use { input -> paths.importTemp.outputStream().buffered().use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE); var total = 0L
            while (true) { currentCoroutineContext().ensureActive(); val count = input.read(buffer); if (count < 0) break; total += count; if (total > TerminalArchiveLimits.DEFAULT.maxContainerBytes) error("导入文件超过大小限制"); output.write(buffer, 0, count) }
        } } ?: error("无法打开导入文件")
    }

    private suspend fun copyExportToSaf(uri: Uri) {
        val total = paths.backupExportTemp.length().coerceAtLeast(1L)
        contentResolver.openOutputStream(uri, "w")?.buffered()?.use { output ->
            paths.backupExportTemp.inputStream().buffered().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var copied = 0L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    copied += count
                    update(TerminalEnvironmentOperationState.Phase.BACKING_UP, (80 + copied * 19 / total).toInt().coerceIn(80, 99), "正在写入目标文档")
                }
            }
        } ?: error("无法打开导出位置，目标文档可能不完整")
    }

    private fun reconcileAll() {
        TerminalEnvironmentRestorer(paths, settingsStore = settingsStore, healthCheck = ::healthyWithoutNative).reconcile()
        TerminalRootfsInstaller(paths).recoverIfNeeded()
    }
    private fun healthyWithoutNative(): Boolean = TerminalRestoredEnvironmentValidator(paths).isHealthy()
    private fun cleanupTemporaryFiles() {
        listOf(paths.importTemp, paths.backupExportTemp).forEach { Files.deleteIfExists(it.toPath()) }
        listOf(paths.backupStaging, paths.backupValidationStaging).forEach { if (it.exists()) safeDeleteTree(it, paths.terminalRoot) }
    }
    private suspend fun resumeSessions() {
        val resumed = runCatching { TerminalSessionService.resumeAfterEnvironmentOperation() }.getOrDefault(false)
        if (!resumed) startService(Intent(this, TerminalSessionService::class.java).setAction(TerminalSessionService.ACTION_RETRY_INITIALIZATION))
    }
    private fun finishStartedWork(startId: Int? = null) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (startId == null) stopSelf() else stopSelf(startId)
    }
    private fun update(phase: TerminalEnvironmentOperationState.Phase, progress: Int, message: String) {
        mutableState.value = TerminalEnvironmentOperationState(phase, progress, message)
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(mutableState.value))
    }
    private fun notification(state: TerminalEnvironmentOperationState) = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(applicationInfo.icon).setContentTitle("终端环境维护").setContentText(state.message)
        .setProgress(100, state.progress, state.running && state.progress == 0).setOngoing(state.running)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()
    private fun ensureNotificationChannel() { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL_ID, "终端环境维护", NotificationManager.IMPORTANCE_LOW)) }
    companion object { private const val TAG = "TerminalEnvManagement"; private const val CHANNEL_ID = "terminal_environment_management"; private const val NOTIFICATION_ID = 7209 }
}

internal class AndroidTerminalEnvironmentSettingsStore(context: android.content.Context) : TerminalEnvironmentSettingsStore {
    private val storage = SharedPreferencesTerminalSettingsStorage(context)
    override fun read(): String = TerminalSettingsJsonCodec.encode(TerminalSettingsRepository(storage).current)
    override fun write(serialized: String) { TerminalSettingsRepository(storage).save(TerminalSettingsJsonCodec.decode(serialized)) }
    override fun reset() { TerminalSettingsRepository(storage).save(TerminalSettings()) }
}
