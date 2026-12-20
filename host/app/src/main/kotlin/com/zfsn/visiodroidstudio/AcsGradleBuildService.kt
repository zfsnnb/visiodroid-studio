package com.zfsn.visiodroidstudio

import android.content.Context
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.InterruptedIOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipFile
import kotlin.concurrent.thread

object AcsGradleBuildService {
    private const val BUILD_TIMEOUT_MINUTES = 30L
    private const val MAX_FAILURE_OUTPUT_CHARS = 18_000
    private const val MAX_RETAINED_OUTPUT_CHARS = 6_000_000
    private const val RETAINED_OUTPUT_TAIL_CHARS = 3_000_000
    private val processLock = Any()
    private val managedAapt2PreparationLock = Any()
    @Volatile private var activeProcess: Process? = null

    fun cancelActiveBuild() {
        val process = synchronized(processLock) {
            activeProcess.also { activeProcess = null }
        }
        process?.let { runningProcess ->
            runCatching { runningProcess.destroy() }
            runCatching { runningProcess.destroyForcibly() }
        }
    }

    private fun setActiveProcess(process: Process) {
        synchronized(processLock) { activeProcess = process }
    }

    private fun clearActiveProcess(process: Process) {
        synchronized(processLock) {
            if (activeProcess === process) activeProcess = null
        }
    }

    fun executeTasks(
        context: Context,
        projectDir: File,
        tasks: List<String>,
        onOutput: (String) -> Unit
    ): AcsGradleExecutionResult {
        val wrapperError = checkGradleWrapper(projectDir)
        if (wrapperError != null) return AcsGradleExecutionResult(false, wrapperError)
        val aapt2 = prepareManagedAapt2(context).getOrElse { error ->
            return AcsGradleExecutionResult(false, error.message ?: buildAapt2MissingMessage(context))
        }
        val envStatus = AcsEnvironmentManager.status(context)
        if (!envStatus.hasRequiredBuildTools) {
            return AcsGradleExecutionResult(
                false,
                    "构建环境未安装完整。请先进入 设置 > 编译环境，安装自托管构建环境。\n" +
                        "JDK: ${if (envStatus.javaReady) "已安装" else "缺失"} (${envStatus.javaHome.absolutePath})\n" +
                    "Bash: ${if (envStatus.bashReady) "已安装" else "缺失"} (${AcsEnvironmentManager.bashExecutable(context).absolutePath})\n" +
                    "Android SDK: ${if (envStatus.androidSdkReady) "已安装" else "缺失"} (${envStatus.androidSdk.absolutePath})\n" +
                    "Android NDK: ${if (envStatus.ndkReady) "已安装" else "缺失"} (${envStatus.androidNdk.absolutePath})\n" +
                    "Android CMake: ${if (envStatus.cmakeReady) "已安装" else "缺失"} (${envStatus.androidCmake.absolutePath})\n" +
                    "内置 AAPT2: ${if (envStatus.aapt2?.canExecute() == true) "已安装" else "缺失"} (${AcsEnvironmentManager.aapt2Executable(context).absolutePath})"
            )
        }

        val gradlew = File(projectDir, "gradlew")
        gradlew.setExecutable(true, false)
        val androidSdk = AcsEnvironmentManager.androidSdkDir(context)
        AcsEnvironmentManager.ensureAndroidSdkLicenses(androidSdk)
        AcsEnvironmentManager.repairAndroidSdkPermissions(androidSdk)
        // 信任库为空会让 wrapper 下载发行版、Gradle 拉取依赖全部 SSL 失败，
        // 每次构建前自愈，已装好的老环境不必重装。
        val trustStoreRepaired = AcsEnvironmentManager.ensureJavaTrustStore(context)
        validateAndroidPlatform(context, 36)?.let { return AcsGradleExecutionResult(false, it) }
        BuildResourceVerifier.verifyAapt2ReadsAndroidJar(context, 36).takeUnless { it.ok }?.let { item ->
            return AcsGradleExecutionResult(false, aapt2ProbeFailureMessage(item))
        }

        val buildOptions = GradleBuildOptions.load(context)
        // 刚补好信任库时强制本次不用 daemon：旧 daemon 的 JVM 可能已经把
        // 空的默认信任锚初始化过了，继续复用会再次报 trustAnchors non-empty。
        val command = buildGradleCommand(
            gradlew,
            tasks,
            aapt2,
            if (trustStoreRepaired) buildOptions.copy(daemon = false) else buildOptions
        )

        val processBuilder = ProcessBuilder(command)
            .directory(projectDir)
            .redirectErrorStream(true)
        applyBuildEnvironment(context, processBuilder, projectDir)
        processBuilder.environment()["VDS_AAPT2_OVERRIDE"] = aapt2.absolutePath
        val commandText = command.joinToString(" ")
        val diagnosticHeader = buildDiagnosticHeader(commandText, processBuilder.environment())
        onOutput("执行命令：$commandText")

        val output = StringBuilder()
        return try {
            val process = processBuilder.start()
            setActiveProcess(process)
            val outputReader = thread(start = true, name = "acs-gradle-output-reader") {
                try {
                    BufferedReader(InputStreamReader(process.inputStream)).useLines { lines ->
                        lines.forEach { line ->
                            // 长构建的日志可达数十 MB，无上限累积会拖垮宿主进程（ART 堆），
                            // 这里只保留尾部窗口，失败根因与堆栈都在尾部。
                            synchronized(output) {
                                output.appendLine(line)
                                if (output.length > MAX_RETAINED_OUTPUT_CHARS) {
                                    output.delete(0, output.length - RETAINED_OUTPUT_TAIL_CHARS)
                                }
                            }
                            onOutput(line)
                        }
                    }
                } catch (e: InterruptedIOException) {
                    // 构建进程被系统回收、构建被取消时，输出流会在读线程阻塞期间被关闭。
                    // 这是结果而不是缺陷：真实原因由退出码与内存诊断给出。
                    synchronized(output) {
                        output.appendLine("Gradle 输出流已关闭（构建进程结束或被取消）：${e.message ?: e.javaClass.simpleName}")
                    }
                } catch (e: Exception) {
                    val message = e.message.orEmpty()
                    if (message.contains("closed", ignoreCase = true) || message.contains("interrupted", ignoreCase = true)) {
                        synchronized(output) { output.appendLine("Gradle 输出流已关闭（构建进程结束或被取消）：${message.ifBlank { e.javaClass.simpleName }}") }
                    } else {
                        synchronized(output) { output.appendLine("Gradle 输出读取异常：${e.message ?: e.javaClass.simpleName}") }
                    }
                }
            }

            val finished = process.waitFor(BUILD_TIMEOUT_MINUTES, TimeUnit.MINUTES)
            if (!finished) {
                runCatching { process.destroy() }
                runCatching { process.destroyForcibly() }
                clearActiveProcess(process)
                outputReader.join(2_000)
                val rawOutput = synchronized(output) { output.toString() }
                return AcsGradleExecutionResult(
                    false,
                    diagnosticHeader + "\nGradle 编译超时。\n\n" + summarizeFailureOutput(rawOutput),
                    fullOutput = diagnosticHeader + "\nGradle 编译超时。\n\n" + rawOutput
                )
            }
            outputReader.join(5_000)
            clearActiveProcess(process)

            val rawOutput = synchronized(output) { output.toString() }
            val exitCode = process.exitValue()
            val diagnosis = if (exitCode == 0) null else buildMemoryDiagnosis(context, exitCode, rawOutput)
            val diagnosisSuffix = diagnosis?.let { "\n\n$it" }.orEmpty()
            val header = diagnosticHeader + "\nGradle 退出码：$exitCode\n"
            AcsGradleExecutionResult(
                success = exitCode == 0,
                output = if (exitCode == 0) rawOutput else header + summarizeFailureOutput(rawOutput) + diagnosisSuffix,
                fullOutput = header + rawOutput + diagnosisSuffix
            )
        } catch (e: Exception) {
            val rawOutput = synchronized(output) { output.toString() }
            AcsGradleExecutionResult(
                false,
                diagnosticHeader + "\nGradle 进程启动失败：${e.message ?: e.javaClass.simpleName}\n\n" + summarizeFailureOutput(rawOutput),
                fullOutput = diagnosticHeader + "\nGradle 进程启动失败：${e.message ?: e.javaClass.simpleName}\n\n" + rawOutput + "\n" + e.stackTraceToString()
            )
        }
    }

    private fun checkGradleWrapper(projectDir: File): String? {
        val missing = listOf(
            "gradlew" to File(projectDir, "gradlew"),
            "gradle/wrapper/gradle-wrapper.jar" to File(projectDir, "gradle/wrapper/gradle-wrapper.jar"),
            "gradle/wrapper/gradle-wrapper.properties" to File(projectDir, "gradle/wrapper/gradle-wrapper.properties")
        ).filter { !it.second.isFile }.map { it.first }
        return if (missing.isEmpty()) null else "Gradle Wrapper 不完整，检查目录：${projectDir.absolutePath}，缺少：${missing.joinToString()}"
    }

    private fun applyBuildEnvironment(context: Context, processBuilder: ProcessBuilder, projectDir: File) {
        val env = processBuilder.environment()
        AcsEnvironmentManager.applyEnvironment(context, env)
        env.putIfAbsent("GRADLE_USER_HOME", File(projectDir, ".gradle-user-home").absolutePath)
        val buildOptions = GradleBuildOptions.load(context)
        env["GRADLE_OPTS"] = appendGradleOption(
            env["GRADLE_OPTS"],
            "-Xmx${buildOptions.memoryMb}m"
        )
    }

    private fun appendGradleOption(existing: String?, option: String): String = listOfNotNull(
        existing?.takeIf { it.isNotBlank() },
        option
    ).joinToString(" ")

    private fun buildGradleCommand(
        gradlew: File,
        tasks: List<String>,
        aapt2: File,
        buildOptions: GradleBuildOptions
    ): List<String> = buildList {
        add("sh")
        add(gradlew.absolutePath)
        addAll(tasks)
        add("-Pandroid.aapt2FromMavenOverride=${aapt2.absolutePath}")
        add(if (buildOptions.buildCache) "--build-cache" else "--no-build-cache")
        add(if (buildOptions.parallel) "--parallel" else "--no-parallel")
        if (buildOptions.configurationCache) add("--configuration-cache")
        if (buildOptions.offline) add("--offline")
        add(if (buildOptions.daemon) "--daemon" else "--no-daemon")
        add("-Dorg.gradle.jvmargs=-Xmx${buildOptions.memoryMb}m -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8")
        add("--stacktrace")
    }

    internal fun buildGradleCommandForTest(
        gradlew: File,
        tasks: List<String>,
        aapt2: File,
        buildOptions: AcsGradleBuildOptionsForTest
    ): List<String> = buildGradleCommand(
        gradlew,
        tasks,
        aapt2,
        GradleBuildOptions(
            buildCache = buildOptions.buildCache,
            parallel = buildOptions.parallel,
            configurationCache = buildOptions.configurationCache,
            daemon = buildOptions.daemon,
            offline = buildOptions.offline,
            memoryMb = buildOptions.memoryMb
        )
    )

    private fun validateAndroidPlatform(context: Context, apiLevel: Int): String? {
        val androidJar = File(AcsEnvironmentManager.androidSdkDir(context), "platforms/android-$apiLevel/android.jar")
        if (!androidJar.isFile || androidJar.length() < 10_000_000L) {
            return "Android SDK Platform $apiLevel 未完整安装，缺少或损坏：${androidJar.absolutePath}\n请进入编译环境重新安装构建环境，确保 sdkmanager 安装 platforms;android-$apiLevel。"
        }
        return runCatching {
            ZipFile(androidJar).use { zip ->
                if (zip.getEntry("resources.arsc") == null) {
                    "Android SDK Platform $apiLevel 损坏：android.jar 缺少 resources.arsc。\n请重新安装构建环境，确保 platforms;android-$apiLevel 完整下载。"
                } else null
            }
        }.getOrElse { error ->
            "Android SDK Platform $apiLevel 损坏：无法读取 ${androidJar.absolutePath}。\n${error.message ?: error.javaClass.simpleName}\n请重新安装构建环境，确保 platforms;android-$apiLevel 完整下载。"
        }
    }

    private fun aapt2ProbeFailureMessage(item: BuildResourceVerifier.Item): String = buildString {
        appendLine("内置 AAPT2 无法读取 Android 36 android.jar，已在 Gradle 构建前停止。")
        appendLine("路径：${item.path}")
        appendLine("诊断：${item.detail}")
        appendLine("请进入 设置 > 编译环境，先点击“校验构建资源”查看同一项结果，再修复内置 AAPT2 或 Android SDK Platform 36。")
    }

    internal fun aapt2ProbeFailureMessageForTest(item: BuildResourceVerifier.Item): String = aapt2ProbeFailureMessage(item)

    private fun buildDiagnosticHeader(commandText: String, env: Map<String, String>): String = buildString {
        appendLine("Gradle 执行诊断：")
        appendLine("command=$commandText")
        appendLine("JAVA_HOME=${env["JAVA_HOME"].orEmpty()}")
        appendLine("ANDROID_HOME=${env["ANDROID_HOME"].orEmpty()}")
        appendLine("ANDROID_SDK_ROOT=${env["ANDROID_SDK_ROOT"].orEmpty()}")
        appendLine("ANDROID_NDK_HOME=${env["ANDROID_NDK_HOME"].orEmpty()}")
        appendLine("ANDROID_NDK_ROOT=${env["ANDROID_NDK_ROOT"].orEmpty()}")
        appendLine("BASH=${env["PREFIX"].orEmpty()}/bin/bash")
        appendLine("GRADLE_USER_HOME=${env["GRADLE_USER_HOME"].orEmpty()}")
        appendLine("TMPDIR=${env["TMPDIR"].orEmpty()}")
        appendLine("JAVA_TOOL_OPTIONS=${env["JAVA_TOOL_OPTIONS"].orEmpty()}")
        appendLine("GRADLE_OPTS=${env["GRADLE_OPTS"].orEmpty()}")
        appendLine("AAPT2_OVERRIDE=${env["VDS_AAPT2_OVERRIDE"].orEmpty()}")
        appendLine("PATH=${env["PATH"].orEmpty()}")
    }

    fun prepareManagedAapt2(context: Context): Result<File> = runCatching {
        synchronized(managedAapt2PreparationLock) {
            val target = AcsEnvironmentManager.aapt2Executable(context)
            val sourceFile = AcsEnvironmentManager.bundledAapt2Library(context)
            val marker = File(target.parentFile, "${target.name}.source-marker")
            val source = resolveAapt2Source(
                sourceFile.parentFile ?: File(context.applicationInfo.nativeLibraryDir),
                buildList {
                    add(File(context.applicationInfo.sourceDir))
                    context.applicationInfo.splitSourceDirs.orEmpty().mapTo(this, ::File)
                },
            )
            if (source == null && target.canExecute()) return@synchronized target

            try {
                checkNotNull(source) { "APK 内置 AAPT2 不存在" }
                val targetDirectory = checkNotNull(target.parentFile) { "目标目录不存在" }
                check(targetDirectory.isDirectory || targetDirectory.mkdirs()) { "无法创建目标目录" }
                val sourceState = source.fileState()
                val targetState = target.managedAapt2FileState()
                val sourceMarker = marker.takeIf { it.isFile }?.readText()?.let(ManagedAapt2Marker::parse)
                if (managedAapt2UpdateDecision(sourceState, targetState, sourceMarker) == ManagedAapt2UpdateDecision.COPY) {
                    val temp = File.createTempFile("aapt2-", ".tmp", target.parentFile)
                    try {
                        source.copyTo(temp)
                        check(temp.length() == sourceState.length && temp.sha256() == sourceState.sha256) {
                            "临时文件内容校验失败"
                        }
                        check(temp.setExecutable(true, false) || temp.canExecute()) { "无法设置临时文件执行权限" }
                        moveManagedAapt2IntoPlace(temp, target)
                        val targetSha256 = target.sha256()
                        check(targetSha256 == sourceState.sha256) { "目标文件内容校验失败" }
                        marker.writeText(ManagedAapt2Marker(sourceState.sha256, targetSha256).serialize())
                    } finally {
                        runCatching { Files.deleteIfExists(temp.toPath()) }
                    }
                }
                check(target.setExecutable(true, false) || target.canExecute()) { "无法设置执行权限" }
                check(target.isFile && target.canExecute()) { "物化后文件缺失或不可执行" }
            } catch (error: Exception) {
                throw IllegalStateException(
                    "AAPT2 物化失败。源路径：${source?.displayPath ?: sourceFile.absolutePath}；目标路径：${target.absolutePath}；诊断：${error.message ?: error.javaClass.simpleName}",
                    error
                )
            }
            target
        }
    }

    private fun moveManagedAapt2IntoPlace(temp: File, target: File) {
        try {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (error: AtomicMoveNotSupportedException) {
            throw IllegalStateException("原子发布不受支持", error)
        }
    }

    private fun buildAapt2MissingMessage(context: Context): String = buildString {
        appendLine("内置 Android 版 AAPT2 缺失，无法生成 ${AcsEnvironmentManager.aapt2Executable(context).absolutePath}。")
        appendLine("已检查已安装应用的 nativeLibraryDir 和 APK 内 lib/arm64-v8a/libaapt2.so。")
        appendLine("请确认安装的是包含 libaapt2.so 的新版 APK。")
    }.trim()

    private fun resolveAapt2Source(nativeLibraryDir: File, installedApks: List<File> = emptyList()): Aapt2Source? {
        File(nativeLibraryDir, AcsEnvironmentManager.BUNDLED_AAPT2_LIBRARY_NAME).takeIf { it.isFile }?.let {
            return Aapt2Source.FileSource(it)
        }
        installedApks.firstOrNull { apk ->
            if (!apk.isFile) return@firstOrNull false
            ZipFile(apk).use { zip ->
                zip.getEntry(Aapt2Source.APK_ENTRY_PATH) != null
            }
        }?.let { apk ->
            return Aapt2Source.ZipEntrySource(apk, Aapt2Source.APK_ENTRY_PATH)
        }
        return null
    }

    internal fun resolveAapt2SourceForTest(nativeLibraryDir: File, installedApk: File): Aapt2Source? =
        resolveAapt2Source(nativeLibraryDir, listOf(installedApk))

    internal fun resolveAapt2SourceForTest(nativeLibraryDir: File, installedApks: List<File>): Aapt2Source? =
        resolveAapt2Source(nativeLibraryDir, installedApks)

    /**
     * 构建失败时按退出码与日志特征判断是否属于内存问题，并给出「当前值 / 建议值」。
     * 仅在确有内存不足或进程被系统回收的迹象时输出，避免无关失败被误导。
     */
    private fun buildMemoryDiagnosis(context: Context, exitCode: Int, rawOutput: String): String? {
        val memorySignals = listOf(
            "java.lang.OutOfMemoryError",
            "Java heap space",
            "GC overhead limit exceeded",
            "insufficient memory",
            "Could not reserve enough space",
            "There is insufficient memory for the Java Runtime Environment",
            "read interrupted by close()",
            "输出流已关闭",
            "Killed"
        )
        val hitSignal = memorySignals.firstOrNull { rawOutput.contains(it, ignoreCase = true) }
        val killedBySystem = exitCode == 137 || exitCode == 152
        if (!killedBySystem && hitSignal == null) return null

        val currentMb = BuildHeapAdvisor.loadHeapMb(context)
        val totalRamMb = BuildHeapAdvisor.deviceTotalRamMb(context)
        val recommendedMb = BuildHeapAdvisor.recommendedHeapMbForRam(totalRamMb)
        val maxMb = BuildHeapAdvisor.maxAllowedHeapMb(totalRamMb)
        val suggestedMb = when {
            currentMb < recommendedMb -> recommendedMb
            currentMb < maxMb -> minOf(maxMb, currentMb + 512)
            else -> currentMb
        }
        return buildString {
            appendLine("—— 构建内存诊断 ——")
            appendLine("当前构建堆：-Xmx${currentMb}m")
            appendLine("本机内存：${if (totalRamMb > 0) "$totalRamMb MB" else "未知"}")
            appendLine("建议构建堆：-Xmx${suggestedMb}m（本机允许上限 -Xmx${maxMb}m）")
            if (killedBySystem) {
                appendLine("退出码 $exitCode 表示构建进程被系统强制结束，常见原因是堆内存不足触发低内存回收（LMK）。")
            } else if (hitSignal != null) {
                appendLine("日志出现内存不足特征（$hitSignal），说明构建 JVM 堆不足以完成当前阶段。")
            }
            appendLine("输出读取中断（read interrupted by close()）只是进程被关闭后的连带现象，并非日志读取缺陷。")
            appendLine("处理顺序：")
            appendLine("1. 构建设置 > 构建速度优化，把 Gradle JVM 内存改为 -Xmx${suggestedMb}m 后重新构建；")
            appendLine("2. 仍失败时关闭“并行构建”，清理项目 .gradle 缓存后重试；")
            appendLine("3. Release/R8 阶段内存需求最高，可先用 Debug 构建确认环境本身正常。")
        }.trimEnd()
    }

    private fun summarizeFailureOutput(output: String): String {
        if (output.isBlank()) return "Gradle 未输出任何日志。"
        if (output.length <= MAX_FAILURE_OUTPUT_CHARS) return output

        val lines = output.lines()
        val interestingIndex = lines.indexOfFirst { line ->
            line.contains("FAILURE:") ||
                line.contains("* What went wrong:") ||
                line.contains("Caused by:") ||
                line.contains("Exception", ignoreCase = true) ||
                line.contains("Could not", ignoreCase = true) ||
                line.contains("failed", ignoreCase = true)
        }.takeIf { it >= 0 }

        val rootCauseWindow = interestingIndex
            ?.let { index -> lines.subList(maxOf(0, index - 30), minOf(lines.size, index + 180)) }
            ?.joinToString("\n")
            .orEmpty()
        val tail = output.takeLast(8_000)

        return buildString {
            appendLine("Gradle 输出过长，已保留失败根因附近内容和尾部堆栈。完整内容可从构建日志复制。")
            if (rootCauseWindow.isNotBlank()) {
                appendLine()
                appendLine("---- root cause context ----")
                appendLine(rootCauseWindow)
            }
            appendLine()
            appendLine("---- output tail ----")
            append(tail)
        }.take(MAX_FAILURE_OUTPUT_CHARS)
    }
}

internal sealed class Aapt2Source(val kind: String, val displayPath: String) {
    abstract fun copyTo(target: File)
    abstract fun fileState(): ManagedAapt2FileState

    companion object {
        const val APK_ENTRY_PATH = "lib/arm64-v8a/libaapt2.so"
    }

    class FileSource(private val file: File) : Aapt2Source("file", file.absolutePath) {
        override fun copyTo(target: File) {
            file.copyTo(target, overwrite = true)
        }

        override fun fileState(): ManagedAapt2FileState = file.managedAapt2FileState()
    }

    class ZipEntrySource(
        private val apk: File,
        private val entryPath: String,
    ) : Aapt2Source("apk-entry", "${apk.absolutePath}!/$entryPath") {
        override fun copyTo(target: File) {
            ZipFile(apk).use { zip ->
                val entry = checkNotNull(zip.getEntry(entryPath)) { "APK 内 AAPT2 条目不存在：$entryPath" }
                zip.getInputStream(entry).use { input -> target.outputStream().use(input::copyTo) }
            }
        }

        override fun fileState(): ManagedAapt2FileState {
            val digest = MessageDigest.getInstance("SHA-256")
            var length = 0L
            ZipFile(apk).use { zip ->
                val entry = checkNotNull(zip.getEntry(entryPath)) { "APK 内 AAPT2 条目不存在：$entryPath" }
                zip.getInputStream(entry).buffered().use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read > 0) {
                            digest.update(buffer, 0, read)
                            length += read
                        }
                    }
                }
            }
            return ManagedAapt2FileState(
                exists = true,
                length = length,
                lastModified = apk.lastModified(),
                sha256 = digest.digest().joinToString("") { byte -> "%02x".format(byte) },
            )
        }
    }
}

internal data class ManagedAapt2FileState(
    val exists: Boolean,
    val length: Long,
    val lastModified: Long,
    val sha256: String
)

internal data class ManagedAapt2Marker(val sourceSha256: String, val targetSha256: String) {
    fun serialize(): String = "sourceSha256=$sourceSha256\ntargetSha256=$targetSha256"

    companion object {
        fun parse(value: String): ManagedAapt2Marker? {
            val fields = value.lineSequence().mapNotNull { line ->
                line.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] }
            }.toMap()
            val source = fields["sourceSha256"].orEmpty()
            val target = fields["targetSha256"].orEmpty()
            return if (source.isNotBlank() && target.isNotBlank()) ManagedAapt2Marker(source, target) else null
        }
    }
}

internal enum class ManagedAapt2UpdateDecision { COPY, REUSE }

internal fun managedAapt2UpdateDecision(
    source: ManagedAapt2FileState,
    target: ManagedAapt2FileState,
    marker: ManagedAapt2Marker?
): ManagedAapt2UpdateDecision = if (
    source.exists && target.exists &&
    source.length == target.length &&
    source.sha256 == target.sha256 &&
    marker?.sourceSha256 == source.sha256 &&
    marker.targetSha256 == target.sha256
) ManagedAapt2UpdateDecision.REUSE else ManagedAapt2UpdateDecision.COPY

private fun File.managedAapt2FileState(): ManagedAapt2FileState = ManagedAapt2FileState(
    exists = isFile,
    length = if (isFile) length() else 0,
    lastModified = if (isFile) lastModified() else 0,
    sha256 = if (isFile) sha256() else ""
)

private fun File.sha256(): String = inputStream().buffered().use { input ->
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        if (read > 0) digest.update(buffer, 0, read)
    }
    digest.digest().joinToString("") { byte -> "%02x".format(byte) }
}

private data class GradleBuildOptions(
    val buildCache: Boolean,
    val parallel: Boolean,
    val configurationCache: Boolean,
    val daemon: Boolean,
    val offline: Boolean,
    val memoryMb: Int
) {
    companion object {
        private const val PREFS_BUILD = "apk_build_settings"
        private const val KEY_GRADLE_BUILD_CACHE = "gradle_build_cache"
        private const val KEY_GRADLE_PARALLEL = "gradle_parallel"
        private const val KEY_GRADLE_CONFIGURATION_CACHE = "gradle_configuration_cache"
        private const val KEY_GRADLE_DAEMON = "gradle_daemon"
        private const val KEY_GRADLE_OFFLINE = "gradle_offline"

        fun load(context: Context): GradleBuildOptions {
            val prefs = context.getSharedPreferences(PREFS_BUILD, Context.MODE_PRIVATE)
            return GradleBuildOptions(
                buildCache = prefs.getBoolean(KEY_GRADLE_BUILD_CACHE, true),
                parallel = prefs.getBoolean(KEY_GRADLE_PARALLEL, true),
                configurationCache = prefs.getBoolean(KEY_GRADLE_CONFIGURATION_CACHE, false),
                daemon = prefs.getBoolean(KEY_GRADLE_DAEMON, false),
                offline = prefs.getBoolean(KEY_GRADLE_OFFLINE, false),
                // 堆上限按整机内存自适应，并在策略升级时把旧默认 1536 抬到推荐值
                memoryMb = BuildHeapAdvisor.loadHeapMb(context)
            )
        }
    }
}

data class AcsGradleExecutionResult(
    val success: Boolean,
    val output: String,
    val fullOutput: String = output
)

internal data class AcsGradleBuildOptionsForTest(
    val buildCache: Boolean,
    val parallel: Boolean,
    val configurationCache: Boolean,
    val daemon: Boolean,
    val offline: Boolean,
    val memoryMb: Int
)
