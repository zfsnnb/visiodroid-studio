package com.zfsn.visiodroidstudio

import android.content.Context
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.zfsn.visiodroidstudio.ads.AdsRuntime

object BackgroundBuildManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeJob: kotlinx.coroutines.Job? = null
    @Volatile private var sessionId = 0
    private var notificationContext: Context? = null

    val state = BackgroundBuildState()

    fun start(request: BackgroundBuildRequest) {
        if (state.isBuilding.value) return
        val nativeBuildError = validateNativeBuildMode(request.effectiveConfig, request.packagingMode)
        if (nativeBuildError != null) {
            state.resultMessage.value = nativeBuildError
            state.success.value = false
            state.done.value = true
            return
        }
        val appContext = request.context.applicationContext
        notificationContext = appContext
        val currentSession = ++sessionId
        val buildId = "${request.projectDir.absolutePath}:${request.packagingMode}:$currentSession:${request.effectiveConfig.versionCode}"
        activeJob = scope.launch {
            state.reset(request.projectDir.absolutePath, request.packagingMode)
            state.isBuilding.value = true
            state.stepText.value = "${backgroundPackagingModeLabel(request.packagingMode)}准备开始…"
            state.startedAt.longValue = System.currentTimeMillis()
            BackgroundBuildNotifier.showProgress(appContext, request.packagingMode, 0, "准备开始")
            state.logs.add("开始${backgroundPackagingModeLabel(request.packagingMode)}")
            state.logs.add("包名：${request.effectiveConfig.packageName}")
            state.logs.add("版本：${request.effectiveConfig.versionName} (${request.effectiveConfig.versionCode})")
            if (request.packagingMode == ApkPackagingMode.COMPILE) {
                state.logs.add("任务：${request.buildVariant.task}")
                state.logs.add("提示：首次编译会初始化 Gradle 缓存，可能较慢；完成一次后会明显变快。")
            }
            state.logs.add("资源模式：${backgroundResourceModeLabel(request.effectiveConfig.resourceMode)}")

            val elapsedJob = launch {
                while (state.isBuilding.value && currentSession == sessionId) {
                    state.elapsed.longValue = System.currentTimeMillis() - state.startedAt.longValue
                    delay(1000)
                }
            }

            val result = withContext(Dispatchers.IO) {
                runCatching {
                    if (request.packagingMode == ApkPackagingMode.COMPILE) {
                        GradleProjectBuilder.buildApk(
                            context = appContext,
                            projectDir = request.projectDir,
                            config = request.effectiveConfig,
                            outputDir = request.outputDir,
                            task = request.buildVariant.task,
                            phpOptions = request.phpOptions,
                            signingScheme = request.signingScheme,
                            progressCallback = { step, pct -> updateProgress(currentSession, step, pct) },
                            isCancelled = { currentSession != sessionId || state.cancelled.value },
                        )
                    } else {
                        ApkBuilder.build(
                            context = appContext,
                            projectDir = request.projectDir,
                            config = request.effectiveConfig,
                            outputDir = request.outputDir,
                            signingScheme = request.signingScheme,
                            phpOptions = request.phpOptions,
                            progressCallback = { step, pct -> updateProgress(currentSession, step, pct) },
                            isCancelled = { currentSession != sessionId }
                        )
                    }
                }.getOrElse { error ->
                    BuildResult(
                        false,
                        "后台构建执行异常：${error.message ?: error.javaClass.simpleName}",
                        null,
                        error.stackTraceToString()
                    )
                }
            }

            elapsedJob.cancel()
            if (currentSession != sessionId || state.cancelled.value) {
                state.logs.add("已忽略被中断构建的后续结果")
                state.isBuilding.value = false
                return@launch
            }

            state.elapsed.longValue = System.currentTimeMillis() - state.startedAt.longValue
            state.success.value = result.success
            state.resultMessage.value = backgroundBuildResultMessage(request.packagingMode, result)
            state.outputApk.value = result.apkFile
            state.apkExists.value = result.apkFile?.exists() == true
            state.failureLogFile.value = if (result.success) {
                null
            } else {
                runCatching {
                    BuildFailureArtifact.write(appContext, request, result, state.logs.toList())
                }.getOrNull()
            }
            state.isBuilding.value = false
            state.done.value = true
            if (result.success && result.apkFile?.let { it.isFile && it.length() > 0L } == true) {
                AdsRuntime.onBuildSucceeded(request.packagingMode == ApkPackagingMode.COMPILE)
            }
            state.progress.value = if (result.success) 100 else state.progress.value.coerceAtLeast(1)
            state.stepText.value = "${backgroundPackagingModeLabel(request.packagingMode)}${if (result.success) "完成" else "失败"}"
            state.logs.add("══════════════════════════════════")
            state.logs.add("${backgroundPackagingModeLabel(request.packagingMode)}${if (result.success) "成功" else "失败"}，耗时 ${backgroundFormatDuration(state.elapsed.longValue)}")
            result.apkFile?.let { apk ->
                state.logs.add("输出：${apk.absolutePath}")
                state.logs.add("大小：${backgroundFormatFileSize(apk.length())}")
            }
            if (!result.success) {
                result.message.split("\n").forEach { line -> if (line.isNotBlank()) state.logs.add("    $line") }
            }
            BackgroundBuildNotifier.showFinished(appContext, request.packagingMode, result.success, result.message)
            val apk = result.apkFile
            if (result.success && apk != null && apk.exists() && request.autoInstall && !state.autoInstallHandled.value) {
                state.autoInstallHandled.value = true
                state.logs.add("正在触发自动安装…")
                ApkInstallHelper.install(appContext, apk)
                if (request.autoDelete) {
                    delay(3500)
                    deleteOutput(apk)
                }
            }
        }
    }

    fun cancel() {
        if (!state.isBuilding.value) return
        sessionId++
        state.cancelled.value = true
        AcsGradleBuildService.cancelActiveBuild()
        activeJob?.cancel()
        state.isBuilding.value = false
        state.done.value = true
        state.success.value = false
        state.progress.value = state.progress.value.coerceAtLeast(1)
        val modeLabel = backgroundPackagingModeLabel(state.packagingMode.value)
        state.stepText.value = "${modeLabel}已中断"
        state.resultMessage.value = "已中断当前${modeLabel}。"
        state.logs.add("中断：用户手动停止后台构建")
        notificationContext?.let { BackgroundBuildNotifier.showCancelled(it, state.packagingMode.value) }
    }

    fun deleteOutput(apk: File): Boolean {
        val deleted = apk.delete()
        state.apkExists.value = apk.exists()
        state.logs.add(if (deleted) "安装包已删除" else "警告：安装包删除失败（可能已被移走）")
        return deleted
    }

    private fun updateProgress(session: Int, step: String, pct: Int) {
        scope.launch {
            if (session != sessionId || state.cancelled.value) return@launch
            val displayStep = "${backgroundPackagingModeLabel(state.packagingMode.value)}：$step"
            state.stepText.value = displayStep
            state.progress.value = pct.coerceIn(0, 100)
            state.logs.add(step)
            notificationContext?.let {
                BackgroundBuildNotifier.showProgress(it, state.packagingMode.value, state.progress.value, step)
            }
        }
    }
}

class BackgroundBuildState {
    val projectPath = mutableStateOf<String?>(null)
    val isBuilding = mutableStateOf(false)
    val done = mutableStateOf(false)
    val success = mutableStateOf(false)
    val cancelled = mutableStateOf(false)
    val packagingMode = mutableStateOf(ApkPackagingMode.COMPILE)
    val progress = mutableStateOf(0)
    val stepText = mutableStateOf("等待开始…")
    val resultMessage = mutableStateOf("")
    val outputApk = mutableStateOf<File?>(null)
    val apkExists = mutableStateOf(false)
    val failureLogFile = mutableStateOf<File?>(null)
    val autoInstallHandled = mutableStateOf(false)
    val startedAt = mutableLongStateOf(0L)
    val elapsed = mutableLongStateOf(0L)
    val logs = mutableStateListOf<String>()

    fun reset(nextProjectPath: String, nextPackagingMode: ApkPackagingMode) {
        projectPath.value = nextProjectPath
        packagingMode.value = nextPackagingMode
        isBuilding.value = false
        done.value = false
        success.value = false
        cancelled.value = false
        progress.value = 0
        stepText.value = "等待开始…"
        resultMessage.value = ""
        outputApk.value = null
        apkExists.value = false
        failureLogFile.value = null
        autoInstallHandled.value = false
        startedAt.longValue = 0L
        elapsed.longValue = 0L
        logs.clear()
    }
}

data class BackgroundBuildRequest(
    val context: Context,
    val projectDir: File,
    val outputDir: File,
    val effectiveConfig: ProjectConfigData,
    val packagingMode: ApkPackagingMode,
    val buildVariant: BuildVariant,
    val phpOptions: PhpBuildOptions,
    val signingScheme: ApkSigningScheme,
    val autoInstall: Boolean = false,
    val autoDelete: Boolean = false
)

internal fun backgroundPackagingModeLabel(mode: ApkPackagingMode): String = when (mode) {
    ApkPackagingMode.SHELL -> "普通套壳打包"
    ApkPackagingMode.COMPILE -> "编译打包"
}

internal fun backgroundBuildResultMessage(mode: ApkPackagingMode, result: BuildResult): String =
    if (result.success) result.message
    else "${backgroundPackagingModeLabel(mode)}失败：${result.message}"

private fun backgroundResourceModeLabel(mode: WebResourceMode): String = when (mode) {
    WebResourceMode.BUNDLED_ASSETS -> "编译进 APK assets"
    WebResourceMode.DEX_ENCRYPTED -> "加密写入 dex"
    WebResourceMode.SO_ENCRYPTED -> "加密写入 so"
}

private fun backgroundFormatDuration(ms: Long): String = when {
    ms >= 60_000 -> "%d 分 %02d 秒".format(ms / 60_000, (ms % 60_000) / 1_000)
    ms >= 1_000 -> "%.1f 秒".format(ms / 1_000.0)
    else -> "${ms} ms"
}

private fun backgroundFormatFileSize(bytes: Long): String = when {
    bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1_024 -> "%.1f KB".format(bytes / 1_024.0)
    else -> "$bytes B"
}
