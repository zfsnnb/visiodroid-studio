package com.zfsn.visiodroidstudio

import android.content.Context
import com.zfsn.visiodroidstudio.node.NodeRuntimeManager
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile

object BuildResourceVerifier {
    data class Item(
        val name: String,
        val ok: Boolean,
        val path: String,
        val detail: String
    )

    data class Result(val items: List<Item>) {
        val okCount: Int get() = items.count { it.ok }
        val failCount: Int get() = items.size - okCount
        val allOk: Boolean get() = failCount == 0
        fun summary(): String = "通过 $okCount/${items.size} 项" + if (allOk) "，资源完整" else "，缺失 $failCount 项"
    }

    data class Aapt2ProbeResult(
        val ok: Boolean,
        val exitCode: Int?,
        val output: String
    )

    fun verify(context: Context): Result {
        val sdk = AcsEnvironmentManager.androidSdkDir(context)
        AcsEnvironmentManager.repairAndroidSdkPermissions(sdk)
        val items = listOf(
            executableItem("Java 17", AcsEnvironmentManager.javaExecutable(context)),
            executableItem("Bash", AcsEnvironmentManager.bashExecutable(context)),
            fileItem("Gradle", AcsEnvironmentManager.status(context).gradle),
            fileItem("SDK Manager", File(sdk, "cmdline-tools/latest/bin/sdkmanager")),
            directoryItem("Android SDK", sdk),
            directoryItem("Platform Tools", File(sdk, "platform-tools")),
            androidJarItem(File(sdk, "platforms/android-36/android.jar")),
            aapt2ProbeItem(context, 36),
            directoryItem("Build Tools 36", File(sdk, "build-tools/36.0.0")),
            executableItem("内置 Android AAPT2", AcsEnvironmentManager.aapt2Executable(context)),
            executableItem("NDK Build", File(AcsEnvironmentManager.androidNdkDir(context), "ndk-build").takeIf { it.canExecute() } ?: File(AcsEnvironmentManager.androidNdkDir(context), "build/ndk-build")),
            executableItem("CMake", File(AcsEnvironmentManager.androidCmakeDir(context), "bin/cmake")),
            fileItem("Node.js mobile 当前 ABI", NodeRuntimeManager.libnodeFile(context))
        )
        return Result(items)
    }

    internal fun isAndroidJarComplete(androidJar: File): Boolean {
        if (!androidJar.isFile || androidJar.length() < 10_000_000L) return false
        return runCatching {
            ZipFile(androidJar).use { zip -> zip.getEntry("resources.arsc") != null }
        }.getOrDefault(false)
    }

    fun verifyAapt2ReadsAndroidJar(context: Context, apiLevel: Int): Item = aapt2ProbeItem(context, apiLevel)

    private fun aapt2ProbeItem(context: Context, apiLevel: Int): Item {
        val sdk = AcsEnvironmentManager.androidSdkDir(context)
        val androidJar = File(sdk, "platforms/android-$apiLevel/android.jar")
        val aapt2 = AcsEnvironmentManager.aapt2Executable(context).takeIf { it.canExecute() }
        if (aapt2 == null) {
            return Item("内置 AAPT2 读取 Android $apiLevel android.jar", false, androidJar.absolutePath, "${AcsEnvironmentManager.aapt2Executable(context).absolutePath} 缺失或不可执行")
        }
        val workDir = File(AcsEnvironmentManager.tmpDir(context), "aapt2-android-jar-probe")
        val env = mutableMapOf<String, String>()
        AcsEnvironmentManager.applyEnvironment(context, env)
        return aapt2ProbeItem(
            apiLevel = apiLevel,
            androidJar = androidJar,
            result = runAapt2Probe(aapt2, androidJar, workDir, env)
        )
    }

    private fun runAapt2Probe(
        aapt2: File,
        androidJar: File,
        workDir: File,
        env: Map<String, String>
    ): Aapt2ProbeResult {
        if (!androidJar.isFile) return Aapt2ProbeResult(false, null, "android.jar 缺失：${androidJar.absolutePath}")
        workDir.mkdirs()
        val manifest = File(workDir, "AndroidManifest.xml")
        val javaOut = File(workDir, "java")
        val outputApk = File(workDir, "probe.apk")
        javaOut.mkdirs()
        manifest.writeText(
            """
            <manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.zfsn.visiodroidstudio.aapt2probe">
                <application />
            </manifest>
            """.trimIndent()
        )
        val command = buildAapt2ProbeCommand(aapt2, androidJar, manifest, outputApk, javaOut)
        return runCatching {
            val processBuilder = ProcessBuilder(command)
                .directory(workDir)
                .redirectErrorStream(true)
            processBuilder.environment().putAll(env)
            val process = processBuilder.start()
            val output = StringBuilder()
            val reader = Thread {
                runCatching {
                    BufferedReader(InputStreamReader(process.inputStream)).useLines { lines ->
                        lines.forEach { line -> output.appendLine(line) }
                    }
                }
            }
            reader.start()
            val finished = process.waitFor(20, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                reader.join(1_000)
                Aapt2ProbeResult(false, null, output.appendLine("AAPT2 预检超时").toString().trim())
            } else {
                reader.join(1_000)
                val exitCode = process.exitValue()
                Aapt2ProbeResult(exitCode == 0, exitCode, output.toString().trim())
            }
        }.getOrElse { error ->
            Aapt2ProbeResult(false, null, error.message ?: error.javaClass.simpleName)
        }
    }

    private fun buildAapt2ProbeCommand(
        aapt2: File,
        androidJar: File,
        manifest: File,
        outputApk: File,
        javaOut: File
    ): List<String> = listOf(
        aapt2.absolutePath,
        "link",
        "-I",
        androidJar.absolutePath,
        "--manifest",
        manifest.absolutePath,
        "--java",
        javaOut.absolutePath,
        "-o",
        outputApk.absolutePath
    )

    private fun aapt2ProbeItem(apiLevel: Int, androidJar: File, result: Aapt2ProbeResult): Item {
        val detail = if (result.ok) {
            "AAPT2 可读取 include path"
        } else {
            val exit = result.exitCode?.let { "exitCode=$it" } ?: "未取得退出码"
            listOf(exit, result.output.ifBlank { "AAPT2 未输出诊断" }).joinToString("；")
        }
        return Item("内置 AAPT2 读取 Android $apiLevel android.jar", result.ok, androidJar.absolutePath, detail)
    }

    internal fun buildAapt2ProbeCommandForTest(
        aapt2: File,
        androidJar: File,
        manifest: File,
        outputApk: File,
        javaOut: File
    ): List<String> = buildAapt2ProbeCommand(aapt2, androidJar, manifest, outputApk, javaOut)

    internal fun aapt2ProbeItemForTest(
        apiLevel: Int,
        androidJar: File,
        result: Aapt2ProbeResult
    ): Item = aapt2ProbeItem(apiLevel, androidJar, result)

    private fun fileItem(name: String, file: File?): Item {
        val ok = file?.isFile == true
        return Item(name, ok, file?.absolutePath ?: "未找到", if (ok) "已存在" else "缺失")
    }

    private fun directoryItem(name: String, dir: File): Item {
        val ok = dir.isDirectory
        return Item(name, ok, dir.absolutePath, if (ok) "已存在" else "缺失")
    }

    private fun executableItem(name: String, file: File?): Item {
        val ok = file?.canExecute() == true
        return Item(name, ok, file?.absolutePath ?: "未找到", if (ok) "可执行" else "缺失或不可执行")
    }

    private fun androidJarItem(file: File): Item {
        val ok = isAndroidJarComplete(file)
        val detail = when {
            ok -> "完整，包含 resources.arsc"
            !file.isFile -> "缺失"
            file.length() < 10_000_000L -> "文件过小，可能下载不完整"
            else -> "无法读取 resources.arsc，可能损坏"
        }
        return Item("Android 36 android.jar", ok, file.absolutePath, detail)
    }

    private fun assetItem(context: Context, name: String, assetPath: String): Item {
        val ok = runCatching { context.assets.open(assetPath).use { it.available() >= 0 } }.getOrDefault(false)
        return Item(name, ok, "assets/$assetPath", if (ok) "已内置" else "缺失")
    }
}
