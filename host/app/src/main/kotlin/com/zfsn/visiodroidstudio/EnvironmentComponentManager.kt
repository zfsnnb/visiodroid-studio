package com.zfsn.visiodroidstudio

import android.content.Context
import com.zfsn.visiodroidstudio.node.NodeRuntimeManager
import java.io.File

object EnvironmentComponentManager {
    enum class InstallAction { FULL_ENVIRONMENT, NODE_RUNTIME }

    data class Component(
        val id: String,
        val name: String,
        val installed: Boolean,
        val path: String,
        val installAction: InstallAction,
        val deleteTargets: List<File>
    )

    fun components(
        context: Context,
        status: AcsEnvironmentStatus,
        nodeStatus: NodeRuntimeManager.MultiStatus
    ): List<Component> {
        val sdk = AcsEnvironmentManager.androidSdkDir(context)
        val prefix = AcsEnvironmentManager.prefixDir(context)
        val nodeRoot = File(context.filesDir, "runtimes/node")
        val nodeDependenciesRoot = File(context.filesDir, "runtimes/node-deps")
        return listOf(
            Component("jdk", "JDK 17", AcsEnvironmentManager.javaExecutable(context).canExecute(), AcsEnvironmentManager.javaHomeDir(context).absolutePath, InstallAction.FULL_ENVIRONMENT, listOf(AcsEnvironmentManager.javaHomeDir(context))),
            Component("bash", "Bash", AcsEnvironmentManager.bashExecutable(context).canExecute(), AcsEnvironmentManager.bashExecutable(context).absolutePath, InstallAction.FULL_ENVIRONMENT, listOf(AcsEnvironmentManager.bashExecutable(context))),
            Component("gradle", "Gradle", status.gradle?.canExecute() == true, File(prefix, "share/gradle").absolutePath, InstallAction.FULL_ENVIRONMENT, listOf(File(prefix, "share/gradle"), File(AcsEnvironmentManager.binDir(context), "gradle"))),
            Component("cmdline-tools", "Android commandline-tools", File(sdk, "cmdline-tools/latest/bin/sdkmanager").isFile, File(sdk, "cmdline-tools/latest").absolutePath, InstallAction.FULL_ENVIRONMENT, listOf(File(sdk, "cmdline-tools"))),
            Component("platform-36", "Android SDK Platform 36", BuildResourceVerifier.isAndroidJarComplete(File(sdk, "platforms/android-36/android.jar")), File(sdk, "platforms/android-36").absolutePath, InstallAction.FULL_ENVIRONMENT, listOf(File(sdk, "platforms/android-36"))),
            Component("build-tools-36", "Build Tools 36", File(sdk, "build-tools/36.0.0").isDirectory, File(sdk, "build-tools/36.0.0").absolutePath, InstallAction.FULL_ENVIRONMENT, listOf(File(sdk, "build-tools/36.0.0"))),
            Component("aapt2", "内置 AAPT2", AcsEnvironmentManager.aapt2Executable(context).canExecute(), AcsEnvironmentManager.aapt2Executable(context).absolutePath, InstallAction.FULL_ENVIRONMENT, listOf(AcsEnvironmentManager.aapt2Executable(context))),
            Component("ndk", "Android NDK", AcsEnvironmentManager.isAndroidNdkHealthy(context), AcsEnvironmentManager.androidNdkDir(context).absolutePath, InstallAction.FULL_ENVIRONMENT, listOf(AcsEnvironmentManager.androidNdkDir(context))),
            Component("cmake", "Android CMake", File(AcsEnvironmentManager.androidCmakeDir(context), "bin/cmake").canExecute(), AcsEnvironmentManager.androidCmakeDir(context).absolutePath, InstallAction.FULL_ENVIRONMENT, listOf(AcsEnvironmentManager.androidCmakeDir(context))),
            Component(
                "node",
                "Node runtime",
                nodeStatus.installed.isNotEmpty(),
                nodeRoot.absolutePath,
                InstallAction.NODE_RUNTIME,
                listOf(nodeRoot, nodeDependenciesRoot)
            )
        )
    }

    fun fullEnvironmentCleanupTargets(context: Context): List<File> = fullEnvironmentCleanupTargets(
        filesDir = context.filesDir,
        externalFilesDir = context.getExternalFilesDir(null) ?: context.filesDir
    )

    fun clearFullEnvironment(context: Context): String {
        val targets = fullEnvironmentCleanupTargets(context)
        val deleted = targets.mapNotNull { target ->
            when {
                !target.exists() -> null
                target.isDirectory -> if (target.deleteRecursively()) target.absolutePath else error("清理失败：${target.absolutePath}")
                target.delete() -> target.absolutePath
                else -> error("清理失败：${target.absolutePath}")
            }
        }
        AcsEnvironmentManager.ensureBaseDirs(context)
        return if (deleted.isEmpty()) "环境目录已经是干净状态" else "已清理环境目录：${deleted.joinToString()}"
    }

    fun delete(component: Component): String {
        val deleted = component.deleteTargets.mapNotNull { target ->
            when {
                !target.exists() -> null
                target.isDirectory -> if (target.deleteRecursively()) target.absolutePath else error("删除失败：${target.absolutePath}")
                target.delete() -> target.absolutePath
                else -> error("删除失败：${target.absolutePath}")
            }
        }
        return if (deleted.isEmpty()) "${component.name} 已经不存在" else "${component.name} 已删除：${deleted.joinToString()}"
    }

    private fun fullEnvironmentCleanupTargets(filesDir: File, externalFilesDir: File): List<File> = listOf(
        File(filesDir, "usr"),
        File(filesDir, "build-env"),
        File(filesDir, "runtimes/node"),
        File(filesDir, "runtimes/node-deps"),
        File(externalFilesDir, "build-env")
    )

    internal fun fullEnvironmentCleanupTargetsForTest(filesDir: File, externalFilesDir: File): List<File> =
        fullEnvironmentCleanupTargets(filesDir, externalFilesDir)
}
