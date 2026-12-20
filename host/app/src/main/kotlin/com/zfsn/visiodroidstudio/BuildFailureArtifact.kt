package com.zfsn.visiodroidstudio

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Persists a complete, shareable build diagnostic outside the Compose state.
 * The cache path is already exposed through the app FileProvider.
 */
object BuildFailureArtifact {
    fun write(
        context: Context,
        request: BackgroundBuildRequest,
        result: BuildResult,
        observedLog: List<String>,
    ): File {
        val directory = File(context.cacheDir, "build-logs").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date())
        val file = File(directory, "vds-build-failure-$stamp.txt")
        val fullOutput = result.fullLog.ifBlank { result.message }
        file.writeText(buildString {
            appendLine("VisioDroid Studio 构建错误报告")
            appendLine("时间：${SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSSZ", Locale.US).format(Date())}")
            appendLine("构建模式：${backgroundPackagingModeLabel(request.packagingMode)}")
            appendLine("Gradle 任务：${request.buildVariant.task}")
            appendLine("项目目录：${request.projectDir.absolutePath}")
            appendLine("应用包名：${request.effectiveConfig.packageName.orEmpty()}")
            appendLine("版本：${request.effectiveConfig.versionName.orEmpty()} (${request.effectiveConfig.versionCode})")
            appendLine("项目类型：${request.effectiveConfig.projectType}")
            appendLine("PHP Runtime：${if (request.phpOptions.includeRuntime) "已启用" else "未启用"}")
            appendLine("PHP 伪静态：${if (request.phpOptions.pseudoStaticEnabled) "已启用" else "未启用"}，入口：${request.phpOptions.routerEntryFile}")
            appendLine("编译环境目录：${AcsEnvironmentManager.homeDir(context).absolutePath}")
            appendLine()
            appendLine("==== UI 错误摘要 ====")
            appendLine(result.message)
            appendLine()
            appendLine("==== 完整执行输出 ====")
            append(fullOutput)
            if (observedLog.isNotEmpty()) {
                appendLine()
                appendLine()
                appendLine("==== 构建过程事件 ====")
                observedLog.forEach(::appendLine)
            }
        })
        return file
    }
}
