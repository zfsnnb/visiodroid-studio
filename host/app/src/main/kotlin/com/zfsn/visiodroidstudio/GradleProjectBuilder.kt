package com.zfsn.visiodroidstudio

import android.content.Context
import com.zfsn.visiodroidstudio.nativebridge.NativePackagingLayout
import com.zfsn.visiodroidstudio.node.NodePackagingLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object GradleProjectBuilder {
    suspend fun buildApk(
        context: Context,
        projectDir: File,
        config: ProjectConfigData,
        outputDir: File,
        task: String = ":app:assembleDebug",
        phpOptions: PhpBuildOptions = PhpBuildOptions(),
        signingScheme: ApkSigningScheme = ApkSigningScheme.getRecommended(),
        progressCallback: ((String, Int) -> Unit)? = null,
        isCancelled: () -> Boolean = { false },
    ): BuildResult = withContext(Dispatchers.IO) {
        var gradleProject: File? = null
        try {
            gradleProject = ShellSourceProjectGenerator.ensureProject(context, projectDir, config, phpOptions, signingScheme, isCancelled) { step ->
                progressCallback?.invoke(step, 12)
            }
            val buildProject = gradleProject ?: return@withContext BuildResult(false, "壳端工程准备失败", null)

            progressCallback?.invoke("正在调用 Gradle 执行器：$task", 20)
            val execution = AcsGradleBuildService.executeTasks(context, buildProject, listOf(task)) { line ->
                val lower = line.lowercase()
                when {
                    "failed" in lower || "exception" in lower || "error" in lower -> {
                        progressCallback?.invoke(line.take(180), 58)
                    }
                    line.startsWith("> Task") -> progressCallback?.invoke(line.take(180), 45)
                    "BUILD SUCCESSFUL" in line -> progressCallback?.invoke("Gradle 编译成功", 88)
                }
            }

            if (!execution.success) {
                return@withContext BuildResult(
                    false,
                    "Gradle 编译失败：\n${execution.output}",
                    null,
                    execution.fullOutput
                )
            }

            progressCallback?.invoke("正在定位 APK 产物…", 92)
            val apk = findLatestApk(buildProject)
                ?: return@withContext BuildResult(false, "Gradle 编译完成，但未找到 APK 产物。", null)

            outputDir.mkdirs()
            val target = File(outputDir, apk.nameWithoutExtension + "_${System.currentTimeMillis()}.apk")
            apk.copyTo(target, overwrite = true)
            val nodeRuntimeEnabled = config.projectType == ProjectType.NODEJS && phpOptions.nodeIncludeRuntime
            val effectiveNativeAbis = ShellSourceProjectGenerator.resolveEffectiveNativeAbis(context, config, phpOptions)
            NodePackagingLayout.verifyApk(target,
                effectiveNativeAbis,
                nodeRuntimeEnabled,
                expectedNativeRoot = File(buildProject, "app/src/main/jniLibs")
            )
            NativePackagingLayout.verifyApk(target, effectiveNativeAbis, config.nativeModuleEnabled)
            progressCallback?.invoke("编译打包完成", 100)
            BuildResult(true, "Gradle 编译打包成功", target)
        } catch (e: Exception) {
            BuildResult(
                false,
                "构建执行异常：${e.message ?: e.javaClass.simpleName}",
                null,
                e.stackTraceToString()
            )
        } finally {
            ShellSourceProjectGenerator.cleanupGeneratedProject(gradleProject)
        }
    }

    private fun findLatestApk(projectDir: File): File? = projectDir
        .walkTopDown()
        .filter { it.isFile && it.extension.equals("apk", ignoreCase = true) && "outputs" in it.absolutePath }
        .maxByOrNull { it.lastModified() }
}
