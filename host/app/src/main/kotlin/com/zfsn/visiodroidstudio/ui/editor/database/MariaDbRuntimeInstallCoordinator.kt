package com.zfsn.visiodroidstudio.ui.editor.database

import android.content.Context
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object MariaDbRuntimeInstallCoordinator {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val installMutex = Mutex()
    private val eventKeyState = MutableStateFlow(0L)
    @Volatile var installJob: Job? = null
        private set
    @Volatile private var repository: MariaDbRuntimeRepository? = null

    fun state(context: Context): StateFlow<MariaDbRuntimeRepository.State> = repository(context).state

    fun eventKey(): StateFlow<Long> = eventKeyState.asStateFlow()

    fun start(context: Context) {
        val applicationContext = context.applicationContext
        synchronized(lock) {
            val currentJob = installJob
            if (currentJob?.isActive == true && !currentJob.isCancelled) return
            val runtimeRepository = repository(applicationContext)
            if (runtimeRepository.state.value is MariaDbRuntimeRepository.State.Ready) return
            val previousJob = currentJob
            eventKeyState.value += 1L
            installJob = scope.launch {
                previousJob?.join()
                installMutex.withLock {
                    runCatching {
                        runtimeRepository.requireInstalled(runtimeInstallDir(applicationContext))
                    }
                }
            }
        }
    }

    fun cancel() {
        repository?.cancel()
        installJob?.cancel()
    }

    suspend fun requireArchiveForPackaging(
        context: Context,
        isCancelled: () -> Boolean = { false },
    ): File = installMutex.withLock {
        currentCoroutineContext().ensureActive()
        val runtimeRepository = repository(context.applicationContext)
        suspendCancellableCoroutine { continuation ->
            val worker = scope.launch(Dispatchers.IO) {
                runCatching { runtimeRepository.requireArchiveForPackagingBlocking(isCancelled) }
                    .onSuccess { if (continuation.isActive) continuation.resume(it) }
                    .onFailure { if (continuation.isActive) continuation.resumeWithException(it) }
            }
            continuation.invokeOnCancellation {
                runtimeRepository.cancel()
                worker.cancel()
            }
        }
    }

    fun progress(state: MariaDbRuntimeRepository.State): Int = when (state) {
        is MariaDbRuntimeRepository.State.Idle -> 0
        is MariaDbRuntimeRepository.State.Downloading ->
            ((state.downloadedBytes * 89L) / state.totalBytes.coerceAtLeast(1L)).toInt().coerceIn(0, 89)
        is MariaDbRuntimeRepository.State.Verifying -> 90
        is MariaDbRuntimeRepository.State.Extracting -> 94
        is MariaDbRuntimeRepository.State.Installing -> 98
        is MariaDbRuntimeRepository.State.Ready -> 100
        is MariaDbRuntimeRepository.State.Failed,
        is MariaDbRuntimeRepository.State.Cancelled -> 0
    }

    fun message(state: MariaDbRuntimeRepository.State): String = when (state) {
        is MariaDbRuntimeRepository.State.Idle -> "等待安装 MariaDB 10.11.4"
        is MariaDbRuntimeRepository.State.Downloading -> "正在下载 MariaDB 10.11.4"
        is MariaDbRuntimeRepository.State.Verifying -> "正在校验安装包"
        is MariaDbRuntimeRepository.State.Extracting -> "正在解压运行时"
        is MariaDbRuntimeRepository.State.Installing -> "正在完成安装"
        is MariaDbRuntimeRepository.State.Ready -> "MariaDB 安装完成"
        is MariaDbRuntimeRepository.State.Failed -> state.message
        is MariaDbRuntimeRepository.State.Cancelled -> "MariaDB 安装已取消"
    }

    private fun repository(context: Context): MariaDbRuntimeRepository =
        repository ?: synchronized(lock) {
            repository ?: MariaDbRuntimeRepository.forContext(context.applicationContext).also { repository = it }
        }

    private fun runtimeInstallDir(context: Context): File =
        File(context.filesDir, "runtimes/mariadb/10.11.4")
}
