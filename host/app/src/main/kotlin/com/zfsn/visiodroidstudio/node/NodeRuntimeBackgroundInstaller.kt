package com.zfsn.visiodroidstudio.node

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

object NodeRuntimeBackgroundInstaller {
    data class State(
        val installing: Boolean = false,
        val message: String = "",
        val lastError: String = ""
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableState = MutableStateFlow(State())
    val state: StateFlow<State> = mutableState

    @Synchronized
    fun start(context: Context, sourceMode: String, sourceUrl: String, targetAbis: List<String> = listOf(NodeRuntimeManager.abi())) {
        if (mutableState.value.installing) return
        mutableState.value = State(installing = true, message = "准备安装 Node.js runtime")
        val appContext = context.applicationContext
        scope.launch {
            runCatching {
                // 优先走脚本安装：下载/解压统一在真实 shell 中完成，输出可回传终端。
                val scriptResult = com.zfsn.visiodroidstudio.ScriptEnvironmentInstaller.run(
                    context = appContext,
                    action = "node",
                    onOutput = { line ->
                        val clean = line.replace(Regex("\\u001B\\[[;\\d]*m"), "").trim()
                        if (clean.isNotEmpty()) {
                            mutableState.value = State(installing = true, message = clean)
                        }
                    }
                )
                if (scriptResult.success) {
                    return@runCatching
                }
                // 脚本失败时保留其完整诊断，再尝试原生安装器；
                // 若原生也失败，两边的错误都要呈现，避免只看到一句笼统提示。
                val scriptFailure = "脚本安装失败：${scriptResult.message}\n${scriptResult.detail}"
                mutableState.value = State(installing = true, message = "脚本安装失败，尝试内置下载器…")
                runCatching {
                    NodeRuntimeManager.installAll(appContext, sourceMode, sourceUrl, targetAbis) { step ->
                        mutableState.value = State(installing = true, message = step)
                    }
                }.onFailure { fallbackError ->
                    throw IllegalStateException(
                        "$scriptFailure\n\n内置安装器同样失败：${fallbackError.message ?: fallbackError.javaClass.simpleName}",
                        fallbackError
                    )
                }
            }.onSuccess {
                mutableState.value = State(installing = false, message = "Node.js runtime 安装完成")
            }.onFailure { error ->
                mutableState.value = State(
                    installing = false,
                    lastError = error.message ?: error.javaClass.simpleName
                )
            }
        }
    }
}
