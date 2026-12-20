package com.zfsn.visiodroidstudio

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob

class TerminalEnvironmentInstallState {
    var installing = mutableStateOf(false)
    var lastResult = mutableStateOf<AcsEnvironmentInstallResult?>(null)
    var progress = mutableStateOf(0)
    var currentStep = mutableStateOf("等待安装")
    var notice = mutableStateOf<String?>(null)
    var noticeAllowed = mutableStateOf(false)
    val logs = mutableStateListOf<EnvironmentInstallLog>()
}

internal object TerminalEnvironmentInstallCoordinator {
    val state = TerminalEnvironmentInstallState()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var job: Job? = null
    var generation = 0L
        private set
    private var cancelledGeneration: Long? = null

    fun beginGeneration(): Long {
        generation += 1
        cancelledGeneration = null
        return generation
    }

    fun cancelCurrentGeneration() {
        cancelledGeneration = generation
    }

    fun isCurrent(generation: Long): Boolean = this.generation == generation

    fun wasCancelled(generation: Long): Boolean = cancelledGeneration == generation
}

fun estimateEnvironmentInstallProgress(message: String, current: Int): Int {
    val target = when {
        message.contains("bash", ignoreCase = true) -> 10
        message.contains("JDK", ignoreCase = true) || message.contains("openjdk", ignoreCase = true) -> 26
        message.contains("Commandline", ignoreCase = true) || message.contains("SDK", ignoreCase = true) -> 48
        message.contains("Gradle", ignoreCase = true) -> 68
        message.contains("NDK", ignoreCase = true) -> 82
        message.contains("CMake", ignoreCase = true) -> 90
        message.contains("AAPT2", ignoreCase = true) -> 94
        message.contains("完成") || message.contains("已就绪") -> 100
        message.contains("失败") || message.contains("error", ignoreCase = true) -> current
        else -> (current + 1).coerceAtMost(96)
    }
    return maxOf(current, target)
}

data class EnvironmentInstallLog(
    val level: EnvironmentInstallLogLevel,
    val message: String,
)

enum class EnvironmentInstallLogLevel { STEP, INFO, SUCCESS, ERROR }

fun formatEnvironmentInstallLog(raw: String): EnvironmentInstallLog {
    val message = raw.trim().ifBlank { "等待输出" }
    val level = when {
        message.contains("失败") || message.contains("error", ignoreCase = true) || message.contains("Exception") -> EnvironmentInstallLogLevel.ERROR
        message.contains("完成") || message.contains("success", ignoreCase = true) || message.contains("已就绪") -> EnvironmentInstallLogLevel.SUCCESS
        message.startsWith("开始") || message.startsWith("使用") || message.contains("下载") || message.contains("安装") -> EnvironmentInstallLogLevel.STEP
        else -> EnvironmentInstallLogLevel.INFO
    }
    return EnvironmentInstallLog(level, message)
}
