package com.zfsn.visiodroidstudio

import android.content.Context
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

object PhpRuntimeBackgroundInstaller {
    data class State(
        val installing: Boolean = false,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long? = null,
        val ready: Boolean = false,
        val message: String = "",
        val lastError: String = ""
    ) {
        val progress: Float? get() = totalBytes?.takeIf { it > 0L }?.let { downloadedBytes.toFloat() / it.toFloat() }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow(State())
    private var cancellation = AtomicBoolean(false)
    private var repository: PhpRuntimeRepository? = null
    val state: StateFlow<State> = mutableState

    fun refresh(context: Context) {
        if (mutableState.value.installing) return
        val ready = PhpRuntimeRepository.forContext(context.applicationContext).cachedRuntimeOrNull() != null
        mutableState.value = State(ready = ready, message = if (ready) "PHP runtime 已缓存" else "PHP runtime 待下载")
    }

    @Synchronized
    fun start(context: Context) {
        if (mutableState.value.installing) return
        cancellation = AtomicBoolean(false)
        mutableState.value = State(installing = true, message = "准备下载 PHP runtime")
        val appContext = context.applicationContext
        repository = PhpRuntimeRepository.forContext(appContext)
        scope.launch {
            runCatching {
                // 优先走脚本安装：下载 + SHA-256 校验 + 解包全在 shell 中完成。
                val scriptResult = ScriptEnvironmentInstaller.run(
                    context = appContext,
                    action = "php",
                    onOutput = { line ->
                        val clean = line.replace(Regex("\\u001B\\[[;\\d]*m"), "").trim()
                        if (clean.isNotEmpty()) {
                            mutableState.value = State(installing = true, message = clean)
                        }
                    },
                    isCancelled = cancellation::get
                )
                if (scriptResult.success) {
                    return@runCatching
                }
                // 脚本失败时保留完整诊断；若内置下载器也失败，两边的错误一并呈现。
                val scriptFailure = "脚本安装失败：${scriptResult.message}\n${scriptResult.detail}"
                mutableState.value = State(installing = true, message = "脚本安装失败，尝试内置下载器…")
                runCatching {
                    repository!!.prepare(
                        onProgress = { downloaded, total ->
                            mutableState.value = State(true, downloaded, total, message = "正在下载 PHP runtime")
                        },
                        isCancelled = cancellation::get
                    )
                }.onFailure { fallbackError ->
                    if (fallbackError !is PhpRuntimeRepository.DownloadCancelledException) {
                        throw IllegalStateException(
                            "$scriptFailure\n\n内置下载器同样失败：${fallbackError.message ?: fallbackError.javaClass.simpleName}",
                            fallbackError
                        )
                    }
                    throw fallbackError
                }
            }.onSuccess {
                mutableState.value = State(ready = true, message = "PHP runtime 下载完成")
            }.onFailure { error ->
                if (error is PhpRuntimeRepository.DownloadCancelledException) {
                    mutableState.value = State(message = "PHP runtime 下载已取消")
                } else {
                    mutableState.value = State(lastError = error.message ?: error.javaClass.simpleName)
                }
            }
        }
    }

    fun cancel() {
        cancellation.set(true)
        repository?.cancel()
    }
}
