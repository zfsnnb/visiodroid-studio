package com.zfsn.visiodroidstudio

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Process
import android.system.Os
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import org.json.JSONObject
import org.apache.commons.compress.archivers.ArchiveStreamFactory
import org.apache.commons.compress.archivers.ar.ArArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream

object AcsSelfHostedEnvironmentInstaller {
    private const val CONNECT_TIMEOUT_MS = 30_000
    private const val READ_TIMEOUT_MS = 60_000
    private const val PREFS_SETTINGS = "VisioDroid_Settings_Prefs"
    private const val PREF_ENV_MIRROR_MODE = "acs_env_mirror_mode"
    private const val PREF_ENV_CUSTOM_CMDLINE_URL = "acs_env_custom_cmdline_url"
    private const val PREF_ENV_CUSTOM_SDK_REPO_URL = "acs_env_custom_sdk_repo_url"
    private const val PREF_ENV_CUSTOM_GRADLE_URL = "acs_env_custom_gradle_url"
    private const val PREF_ENV_CUSTOM_TERMUX_BASE_URL = "acs_env_custom_termux_base_url"
    private const val PREF_ENV_CUSTOM_ACS_MANIFEST_URL = "acs_env_custom_acs_manifest_url"
    private const val PREF_ENV_CUSTOM_GITHUB_ACCELERATOR = "acs_env_custom_github_accelerator"
    private const val CMDLINE_TOOLS_VERSION = "13114758"
    private val DOMESTIC_ANDROID_CMDLINE_TOOLS_URLS = listOf(
        "https://mirrors.cloud.tencent.com/AndroidSDK/commandlinetools-linux-${CMDLINE_TOOLS_VERSION}_latest.zip"
    )
    private const val DOMESTIC_ANDROID_SDK_REPOSITORY_URL = "https://mirrors.cloud.tencent.com/AndroidSDK/"
    private const val OFFICIAL_ANDROID_SDK_REPOSITORY_URL = "https://dl.google.com/android/repository/"
    private val OFFICIAL_ANDROID_CMDLINE_TOOLS_URLS = listOf(
        "https://dl.google.com/android/repository/commandlinetools-linux-${CMDLINE_TOOLS_VERSION}_latest.zip"
    )
    private val DOMESTIC_GRADLE_URLS = listOf(
        "https://mirrors.huaweicloud.com/gradle/gradle-8.10.2-bin.zip"
    )
    private val OFFICIAL_GRADLE_URLS = listOf(
        "https://services.gradle.org/distributions/gradle-8.10.2-bin.zip"
    )
    private const val DOMESTIC_ACS_MANIFEST_PRIMARY_URL =
        "https://fastly.jsdelivr.net/gh/AndroidCSOfficial/acs-build-system@main/acs-manifest.json"
    private const val DOMESTIC_ACS_MANIFEST_SECONDARY_URL =
        "https://gh-proxy.com/https://raw.githubusercontent.com/AndroidCSOfficial/acs-build-system/main/acs-manifest.json"
    private const val DOMESTIC_ACS_MANIFEST_JSDELIVR_URL =
        "https://gh-proxy.org/https://raw.githubusercontent.com/AndroidCSOfficial/acs-build-system/main/acs-manifest.json"
    private const val OFFICIAL_ACS_MANIFEST_URL =
        "https://raw.githubusercontent.com/AndroidCSOfficial/acs-build-system/main/acs-manifest.json"
    private const val GITHUB_ACCELERATOR_PREFIX = "https://gh-proxy.com/"
    private const val GITHUB_ACCELERATOR_FALLBACK_PREFIX = "https://gh-proxy.com/"
    private const val GITHUB_ACCELERATOR_JSDELIVR_PREFIX = "https://fastly.jsdelivr.net/gh/"
    // 腾讯线路在部分移动网络会直接超时或被重置，优先使用可访问的教育网镜像。
    private val DOMESTIC_TERMUX_BASE_URLS = listOf(
        "https://mirrors.ustc.edu.cn/termux/apt/termux-main",
        "https://mirrors.tuna.tsinghua.edu.cn/termux/apt/termux-main",
        "https://mirrors.cloud.tencent.com/termux/apt/termux-main"
    )
    private val OFFICIAL_TERMUX_BASE_URLS = listOf(
        "https://packages.termux.dev/apt/termux-main"
    )
    private const val TERMUX_PREFIX_IN_PACKAGE = "data/data/com.termux/files/usr/"
    private val OPTIONAL_JDK_DEPENDENCIES = setOf("alsa-plugins")
    private val TERMUX_DEPENDENCY_ALIASES = mapOf(
        "zlib" to listOf("zlib", "libzlib", "zlib-ng"),
        "libz" to listOf("zlib", "libzlib", "zlib-ng")
    )
    private val processLock = Any()
    private val installRunning = AtomicBoolean(false)
    @Volatile private var activeProcess: java.lang.Process? = null
    @Volatile private var cancelRequested = false
    @Volatile private var currentGithubAcceleratorPrefix: String? = GITHUB_ACCELERATOR_PREFIX

    fun prepareInstall(): Boolean {
        if (!installRunning.compareAndSet(false, true)) return false
        cancelRequested = false
        return true
    }

    fun isInstallRunning(): Boolean = installRunning.get()

    fun cancelInstall() {
        cancelRequested = true
        val process = synchronized(processLock) {
            activeProcess.also { activeProcess = null }
        }
        process?.let { runningProcess ->
            runCatching { runningProcess.destroy() }
            runCatching { runningProcess.destroyForcibly() }
        }
    }

    private fun ensureNotCancelled() {
        if (cancelRequested) throw InterruptedException("用户已中断自托管构建环境安装")
    }

    private fun setActiveProcess(process: java.lang.Process) {
        synchronized(processLock) { activeProcess = process }
    }

    private fun clearActiveProcess(process: java.lang.Process) {
        synchronized(processLock) {
            if (activeProcess === process) activeProcess = null
        }
    }

    fun install(context: Context, onOutput: (String) -> Unit): AcsEnvironmentInstallResult {
        return try {
            ensureNotCancelled()
            AcsEnvironmentManager.ensureBaseDirs(context)
            fixBaseDirectoryPermissions(context)
            val downloadsDir = File(AcsEnvironmentManager.homeDir(context), ".downloads").apply { mkdirs() }
            onOutput("使用当前编辑器包名安装环境：${context.packageName}")
            onOutput("PREFIX: ${AcsEnvironmentManager.prefixDir(context).absolutePath}")
            onOutput("HOME: ${AcsEnvironmentManager.homeDir(context).absolutePath}")
            val sources = downloadSources(context)
            currentGithubAcceleratorPrefix = sources.githubAcceleratorPrefix
            onOutput("下载线路：${sources.label}")
            ensureNotCancelled()
            installTermuxPackages(context, downloadsDir, "bash", onOutput)
            onOutput("AAPT2 使用 APK 内置 Android 原生版，跳过 Termux aapt2 包安装。")
            ensureNotCancelled()

            // 脚本层依赖 curl/xz/ar/unzip/tar 等引导工具；这些包必须先由
            // Kotlin 原生安装器补齐，否则脚本无法自行下载与解包（先有鸡先有蛋）。
            onOutput("准备脚本运行所需的引导工具…")
            ScriptEnvironmentInstaller.BOOTSTRAP_PACKAGES.forEach { pkg ->
                ensureNotCancelled()
                runCatching {
                    installTermuxPackages(context, downloadsDir, pkg, onOutput)
                }.onFailure { error ->
                    onOutput("引导工具 $pkg 安装失败（可能已存在）：${error.message ?: error.javaClass.simpleName}")
                }
            }

            // 主体安装改为脚本驱动：JDK、命令行工具、Gradle、Node、PHP。
            // NDK/CMake 仍由 Kotlin 安装器处理，因为 ACS 发布包是加密 bundle。
            runScriptStage(context, "jdk", onOutput) { installJdk(context, downloadsDir, onOutput) }
            ensureNotCancelled()
            runScriptStage(context, "sdk", onOutput) { installAndroidCommandlineTools(context, downloadsDir, onOutput) }
            ensureNotCancelled()
            runScriptStage(context, "gradle", onOutput) { installGradle(context, downloadsDir, onOutput) }
            ensureNotCancelled()
            // 许可文件供 Gradle 侧读取；SDK 组件本身改为直连镜像解压，
            // 不再依赖 sdkmanager 的交互确认（见 installSdkPackagesIfPossible）。
            AcsEnvironmentManager.ensureAndroidSdkLicenses(AcsEnvironmentManager.androidSdkDir(context))
            onOutput("已写入 Android SDK 许可文件，避免 Gradle 重复请求 license。")
            installSdkPackagesIfPossible(context, onOutput)
            ensureNotCancelled()
            installAcsNativeBuildTools(context, downloadsDir, onOutput)
            AcsEnvironmentManager.repairAndroidSdkPermissions(AcsEnvironmentManager.androidSdkDir(context))
            onOutput("已修复 Android SDK 目录权限，确保 AAPT2 可读取 platform android.jar。")
            val aapt2Preparation = AcsGradleBuildService.prepareManagedAapt2(context)
            val aapt2Error = aapt2Preparation.exceptionOrNull()
            if (aapt2Error != null) {
                return AcsEnvironmentInstallResult(false, aapt2Error.message ?: "AAPT2 物化失败")
            }
            val status = AcsEnvironmentManager.status(context)
            AcsEnvironmentInstallResult(
                success = status.hasRequiredBuildTools,
                message = buildString {
                    appendLine("自托管构建环境安装流程完成。")
                    appendLine("JDK: ${if (status.javaReady) "已安装" else "缺失"} (${status.javaHome.absolutePath})")
                    appendLine("Bash: ${if (status.bashReady) "已安装" else "缺失"} (${AcsEnvironmentManager.bashExecutable(context).absolutePath})")
                    appendLine("Android SDK: ${if (status.androidSdkReady) "已安装" else "缺失"} (${status.androidSdk.absolutePath})")
                    appendLine("Android NDK: ${if (status.ndkReady) "已安装" else "缺失"} (${status.androidNdk.absolutePath})")
                    appendLine("Android CMake: ${if (status.cmakeReady) "已安装" else "缺失"} (${status.androidCmake.absolutePath})")
                    appendLine("Gradle: ${if (status.gradleReady) "已安装" else "缺失"} (${status.gradle?.absolutePath ?: "未找到"})")
                    appendLine("AAPT2: ${if (status.aapt2 != null) "已安装" else "缺失"} (${status.aapt2?.absolutePath ?: "未找到"})")
                    appendLine("AAPT2 native: ${AcsEnvironmentManager.bundledAapt2Library(context).absolutePath}")
                    if (!status.javaReady) appendLine("JDK 自动安装未完成，请查看安装日志中的包下载或解包错误。")
                }.trim()
            )
        } catch (e: InterruptedException) {
            AcsEnvironmentInstallResult(false, "自托管环境安装已中断。")
        } catch (e: Exception) {
            AcsEnvironmentInstallResult(false, "自托管环境安装失败：${e.message ?: e.javaClass.simpleName}")
        } finally {
            installRunning.set(false)
        }
    }

    /**
     * 执行一个脚本安装阶段；脚本失败时回退到 Kotlin 原生安装实现，
     * 保证老设备或网络受限场景仍能完成安装。
     */
    private fun runScriptStage(
        context: Context,
        action: String,
        onOutput: (String) -> Unit,
        fallback: () -> Unit
    ) {
        ensureNotCancelled()
        onOutput("（脚本）开始安装：$action")
        val result = ScriptEnvironmentInstaller.run(
            context = context,
            action = action,
            onOutput = onOutput,
            isCancelled = { cancelRequested }
        )
        when {
            result.success -> onOutput("（脚本）$action 安装完成")
            cancelRequested -> throw InterruptedException("用户取消")
            else -> {
                onOutput("（脚本）$action 失败，回退到内置安装器：${result.message}")
                // 脚本失败说明环境可能已损坏（缺工具/权限/网络）。
                // 回退失败不能只打印一行日志就继续：上层会把整个流程当作成功，
                // 用户最终只看到「Android SDK 缺失」而没有任何可操作线索。
                runCatching { fallback() }
                    .onFailure { error ->
                        val detail = error.message ?: error.javaClass.simpleName
                        onOutput("内置安装器同样失败：$detail")
                        throw IllegalStateException(
                            "$action 安装失败（脚本与内置安装器均未成功）：$detail",
                            error
                        )
                    }
            }
        }
    }

    private fun installJdk(context: Context, downloadsDir: File, onOutput: (String) -> Unit) {
        val java = AcsEnvironmentManager.javaExecutable(context)
        restoreJavaElf(java)
        logExecutionDiagnostics(context, java, onOutput)
        if (isJavaRunnable(context, java, onOutput)) {
            onOutput("JDK 已存在：${java.absolutePath}")
            // java -version 不联网，能跑不代表信任库可用；老环境在这里
            // 直接 return 会让后续 sdkmanager/wrapper 继续报 trustAnchors。
            AcsEnvironmentManager.ensureJavaTrustStore(context)
            return
        }

        runCatching {
            val forceReinstallJdk = !isJavaRunnable(context, java, onOutput)
            if (forceReinstallJdk) {
                onOutput("JDK 自检失败，重新解包 openjdk-17 覆盖可能损坏的 ELF 文件。")
                resetBrokenJdkDirectory(context, onOutput)
            }
            installTermuxPackages(context, downloadsDir, "openjdk-17", onOutput, forceExtractRoot = forceReinstallJdk)
            restoreJavaElf(java)
            fixJdkPermissions(AcsEnvironmentManager.javaHomeDir(context))
            logExecutionDiagnostics(context, java, onOutput)
        }.onFailure { error ->
            onOutput("Termux JDK 包安装失败，尝试内置 JDK 兜底：${error.message ?: error.javaClass.simpleName}")
        }

        if (isJavaRunnable(context, java, onOutput)) {
            AcsEnvironmentManager.ensureJavaTrustStore(context)
            onOutput("JDK 安装完成：${java.absolutePath}")
            return
        }

        val target = File(AcsEnvironmentManager.prefixDir(context), "lib/jvm/java-17-openjdk")
        val assetPath = "acs-env/jdk/java-17-openjdk.zip"
        val hasAsset = runCatching { context.assets.open(assetPath).close() }.isSuccess
        if (!hasAsset) {
            onOutput("JDK 安装包未内置，跳过 JDK 解压：$assetPath")
            return
        }
        onOutput("解压内置 JDK：$assetPath")
        context.assets.open(assetPath).use { input -> unzip(input.buffered(), target.parentFile ?: target, stripFirstDir = false) }
        restoreJavaElf(java)
        fixJdkPermissions(target)
        AcsEnvironmentManager.ensureJavaTrustStore(context)
    }

    private fun resetBrokenJdkDirectory(context: Context, onOutput: (String) -> Unit) {
        val javaHome = AcsEnvironmentManager.javaHomeDir(context)
        if (!javaHome.exists()) return
        val backup = File(javaHome.parentFile, "${javaHome.name}.broken-${System.currentTimeMillis()}")
        if (javaHome.renameTo(backup)) {
            onOutput("已隔离损坏 JDK 目录：${backup.absolutePath}")
        } else {
            onOutput("损坏 JDK 目录隔离失败，将尝试原地覆盖：${javaHome.absolutePath}")
        }
    }

    private fun isJavaRunnable(context: Context, java: File, onOutput: (String) -> Unit): Boolean {
        if (!java.isFile) return false
        restoreJavaElf(java)
        chmodExecutable(java)
        val processBuilder = ProcessBuilder(java.absolutePath, "-version").redirectErrorStream(true)
        AcsEnvironmentManager.applyEnvironment(context, processBuilder.environment())
        return runCatching {
            val process = processBuilder.start()
            val outputBuffer = StringBuilder()
            val outputThread = Thread {
                runCatching {
                    process.inputStream.bufferedReader().useLines { lines ->
                        lines.forEach { line ->
                            if (outputBuffer.length < 600) outputBuffer.appendLine(line)
                        }
                    }
                }
            }.apply { start() }
            val finished = process.waitFor(10, TimeUnit.SECONDS)
            outputThread.join(1_000)
            val output = outputBuffer.toString().take(600).trim()
            if (!finished) {
                process.destroyForcibly()
                onOutput("JDK 自检超时：${java.absolutePath}")
                false
            } else if (process.exitValue() == 0) {
                if (output.isNotBlank()) onOutput(output)
                true
            } else {
                onOutput("JDK 自检失败：${output.ifBlank { "退出码 ${process.exitValue()}" }}")
                false
            }
        }.getOrElse { error ->
            onOutput("JDK 自检无法启动：${error.javaClass.simpleName}: ${error.message ?: "无错误信息"}")
            false
        }
    }

    private fun logExecutionDiagnostics(context: Context, java: File, onOutput: (String) -> Unit) {
        runCatching {
            val appInfo = context.applicationInfo
            val targetSdk = appInfo.targetSdkVersion
            val debuggable = (appInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            onOutput("执行诊断：targetSdk=$targetSdk, debuggable=$debuggable, nativeLibraryDir=${appInfo.nativeLibraryDir}")
            onOutput("执行诊断：java.exists=${java.exists()}, java.canExecute=${java.canExecute()}, java.length=${java.length()}")
            onOutput("执行诊断：filesDir.canExecute=${context.filesDir.canExecute()}, prefix.canExecute=${AcsEnvironmentManager.prefixDir(context).canExecute()}, javaHome.canExecute=${AcsEnvironmentManager.javaHomeDir(context).canExecute()}")
            val header = if (java.isFile) java.readHeaderBytes(5) else byteArrayOf()
            if (header.isNotEmpty()) {
                onOutput("执行诊断：java.header=${header.joinToString(" ") { byte -> "%02x".format(byte) }}")
            }
        }.onFailure { error ->
            onOutput("执行诊断失败：${error.javaClass.simpleName}: ${error.message ?: "无错误信息"}")
        }
    }

    /**
     * 仅准备脚本运行所需的引导环境（bash + 下载/解包工具），不安装业务组件。
     *
     * 终端安装入口在拉起终端前调用：终端脚本要求 bash、curl、xz、ar 等
     * 已存在，而这些本身无法由终端脚本安装（先有鸡先有蛋）。
     */
    fun ensureBootstrapEnvironment(context: Context, onOutput: (String) -> Unit): AcsEnvironmentInstallResult {
        // 必须自己持锁并在 finally 中释放：prepareInstall() 加的锁若无人释放，
        // 后续每次安装都会立刻报“已有安装任务正在运行”。
        if (!installRunning.compareAndSet(false, true)) {
            return AcsEnvironmentInstallResult(false, "已有安装任务正在运行，请稍后再试")
        }
        cancelRequested = false
        return try {
            AcsEnvironmentManager.ensureBaseDirs(context)
            fixBaseDirectoryPermissions(context)
            val downloadsDir = File(AcsEnvironmentManager.homeDir(context), ".downloads").apply { mkdirs() }
            onOutput("安装 bash 运行环境")
            installTermuxPackages(context, downloadsDir, "bash", onOutput)
            // bash 是后续一切的前提：装完必须立刻确认它真的能跑，
            // 否则要等到终端里 exec 失败才暴露，用户只会看到 code 127。
            val bashCheck = ScriptEnvironmentInstaller.verifyBashRunnable(context)
            if (!bashCheck.first) {
                onOutput("bash 自检失败：${bashCheck.second}")
                return AcsEnvironmentInstallResult(false, "bash 无法运行：${bashCheck.second}")
            }
            onOutput("bash 自检通过")
            ScriptEnvironmentInstaller.BOOTSTRAP_PACKAGES.forEach { pkg ->
                runCatching {
                    installTermuxPackages(context, downloadsDir, pkg, onOutput)
                }.onFailure { error ->
                    onOutput("$pkg 跳过：${error.message ?: error.javaClass.simpleName}")
                }
            }
            // 以实际文件为准判定结果，而不是靠“没有抛异常”。
            val missing = ScriptEnvironmentInstaller.missingBootstrapCommands(context)
            if (missing.isEmpty()) {
                AcsEnvironmentInstallResult(true, "引导环境已就绪")
            } else {
                AcsEnvironmentInstallResult(false, "引导工具缺失：${missing.joinToString()}")
            }
        } catch (error: Exception) {
            AcsEnvironmentInstallResult(false, error.message ?: error.javaClass.simpleName)
        } finally {
            installRunning.set(false)
        }
    }

    private fun installTermuxPackages(
        context: Context,
        downloadsDir: File,
        rootPackage: String,
        onOutput: (String) -> Unit,
        forceExtractRoot: Boolean = false
    ) {
        val arch = termuxArch()
        onOutput("检测 ABI：${Build.SUPPORTED_ABIS.joinToString()}，进程位数：${if (Process.is64Bit()) "64" else "32"}，Termux 架构：$arch")
        installTermuxPackageTree(context, downloadsDir, rootPackage, arch, onOutput, forceExtractRoot)
    }

    private fun installTermuxPackageTree(
        context: Context,
        downloadsDir: File,
        rootPackage: String,
        arch: String,
        onOutput: (String) -> Unit,
        forceExtractRoot: Boolean
    ) {
        ensureNotCancelled()
        val packageIndex = loadPackageIndex(context, downloadsDir, arch, onOutput)
        val installed = mutableSetOf<String>()

        fun installPackage(name: String) {
            val normalized = name.trim()
            if (normalized.isBlank()) return
            val metadata = resolveTermuxPackage(packageIndex, normalized)
                ?: error("未在 Termux 包索引中找到依赖：$normalized")
            if (!installed.add(metadata.name)) return
            ensureNotCancelled()
            metadata.dependencies
                .filterNot { it in OPTIONAL_JDK_DEPENDENCIES }
                .forEach(::installPackage)
            val deb = File(downloadsDir, metadata.filename.substringAfterLast('/'))
            downloadIfNeeded(downloadSources(context).termuxBaseUrls.map { "$it/${metadata.filename}" }, deb, onOutput)
            onOutput("解包 Termux 包：${metadata.name} ${metadata.version}${if (forceExtractRoot && normalized == rootPackage) "（强制覆盖）" else ""}")
            extractDebDataToPrefix(deb, AcsEnvironmentManager.prefixDir(context))
        }

        installPackage(rootPackage)
        fixExecutableBits(AcsEnvironmentManager.prefixDir(context))
        ensureShellLaunchers(context)
    }

    private fun ensureShellLaunchers(context: Context) {
        val binDir = AcsEnvironmentManager.binDir(context)
        val sh = File(binDir, "sh")
        val dash = File(binDir, "dash")
        val bash = AcsEnvironmentManager.bashExecutable(context)
        if (!sh.exists()) {
            when {
                dash.canExecute() -> runCatching { Os.symlink(dash.absolutePath, sh.absolutePath) }
                    .onFailure { sh.writeText("#!/system/bin/sh\nexec '${dash.absolutePath}' \"\$@\"\n") }
                bash.canExecute() -> sh.writeText("#!/system/bin/sh\nexec '${bash.absolutePath}' \"\$@\"\n")
            }
        }
        if (sh.exists()) chmodExecutable(sh)
    }

    private fun termuxArch(): String {
        val abis = Build.SUPPORTED_ABIS.toList()
        val is64BitProcess = Process.is64Bit()
        return when {
            is64BitProcess && abis.any { it == "arm64-v8a" } -> "aarch64"
            !is64BitProcess && abis.any { it == "armeabi-v7a" } -> "arm"
            is64BitProcess && abis.any { it == "x86_64" } -> "x86_64"
            !is64BitProcess && abis.any { it == "x86" } -> "i686"
            abis.any { it == "arm64-v8a" } -> "aarch64"
            abis.any { it == "armeabi-v7a" } -> "arm"
            abis.any { it == "x86_64" } -> "x86_64"
            abis.any { it == "x86" } -> "i686"
            else -> error("当前 CPU ABI 不受支持：${abis.joinToString()}")
        }
    }

    private fun loadPackageIndex(context: Context, downloadsDir: File, arch: String, onOutput: (String) -> Unit): Map<String, TermuxPackage> {
        val index = File(downloadsDir, "termux-packages-$arch.txt")
        refreshDownload(downloadSources(context).termuxBaseUrls.map { "$it/dists/stable/main/binary-$arch/Packages" }, index, onOutput)
        val packages = mutableMapOf<String, TermuxPackage>()
        val providedBy = mutableMapOf<String, String>()
        index.readText().split("\n\n").forEach { block ->
            val fields = parseDebianFields(block)
            val name = fields["Package"] ?: return@forEach
            val filename = fields["Filename"] ?: return@forEach
            val dependencies = parseDependencies(fields["Depends"].orEmpty())
            packages[name] = TermuxPackage(
                name = name,
                version = fields["Version"].orEmpty(),
                filename = filename,
                dependencies = dependencies
            )
            parseDependencies(fields["Provides"].orEmpty()).forEach { provided ->
                providedBy.putIfAbsent(provided, name)
            }
        }
        providedBy.forEach { (provided, actual) ->
            packages[actual]?.let { packages.putIfAbsent(provided, it) }
        }
        return packages
    }

    private fun resolveTermuxPackage(packageIndex: Map<String, TermuxPackage>, name: String): TermuxPackage? {
        packageIndex[name]?.let { return it }
        TERMUX_DEPENDENCY_ALIASES[name].orEmpty().forEach { alias ->
            packageIndex[alias]?.let { return it }
        }
        return null
    }

    private fun parseDebianFields(block: String): Map<String, String> {
        val fields = linkedMapOf<String, String>()
        var currentKey: String? = null
        block.lines().forEach { line ->
            when {
                line.isBlank() -> Unit
                line.startsWith(" ") && currentKey != null -> fields[currentKey!!] = fields[currentKey!!].orEmpty() + " " + line.trim()
                ':' in line -> {
                    val key = line.substringBefore(':')
                    fields[key] = line.substringAfter(':').trim()
                    currentKey = key
                }
            }
        }
        return fields
    }

    private fun parseDependencies(value: String): List<String> {
        if (value.isBlank()) return emptyList()
        return value.split(',')
            .map { dependency ->
                dependency.substringBefore('|')
                    .substringBefore('(')
                    .trim()
            }
            .filter { it.isNotBlank() }
            .distinct()
    }

    private fun extractDebDataToPrefix(deb: File, prefixDir: File) {
        ArArchiveInputStream(deb.inputStream().buffered()).use { ar ->
            while (true) {
                val entry = ar.nextEntry ?: break
                // ar 成员名可能带尾随空格或斜杠，先规范化再匹配。
                val name = entry.name.trim().trimEnd('/')
                if (name.startsWith("data.tar")) {
                    extractTarToPrefix(wrapCompressedTar(name, ar), prefixDir)
                    return
                }
            }
        }
        error("deb 缺少 data.tar：${deb.name}")
    }

    private fun wrapCompressedTar(name: String, input: InputStream): InputStream {
        val lowerName = name.lowercase(Locale.US)
        return when {
            lowerName.endsWith(".xz") -> XZCompressorInputStream(input)
            lowerName.endsWith(".gz") -> GzipCompressorInputStream(input)
            lowerName.endsWith(".zst") -> error("当前安装器暂不支持 data.tar.zst：$name")
            else -> ArchiveStreamFactory().createArchiveInputStream("tar", input)
        }
    }

    private fun extractTarToPrefix(input: InputStream, prefixDir: File) {
        val canonicalPrefix = prefixDir.canonicalFile
        TarArchiveInputStream(input).use { tar ->
            while (true) {
                val entry = tar.nextTarEntry ?: break
                val relative = remapTermuxEntry(entry.name) ?: continue
                val target = File(canonicalPrefix, relative).canonicalFile
                if (!target.path.startsWith(canonicalPrefix.path)) error("非法 tar 路径：${entry.name}")
                when {
                    entry.isDirectory -> target.mkdirs()
                    entry.isSymbolicLink -> createSymbolicLink(prefixDir, target, entry.linkName)
                    entry.isFile -> extractTarFile(tar, entry, target, prefixDir)
                }
            }
        }
    }

    private fun remapTermuxEntry(name: String): String? {
        val normalized = name.removePrefix("./")
        if (!normalized.startsWith(TERMUX_PREFIX_IN_PACKAGE)) return null
        return normalized.removePrefix(TERMUX_PREFIX_IN_PACKAGE).takeIf { it.isNotBlank() }
    }

    private fun extractTarFile(input: TarArchiveInputStream, entry: TarArchiveEntry, target: File, prefixDir: File) {
        target.parentFile?.mkdirs()
        target.outputStream().use { output -> input.copyTo(output) }
        rewriteTextPrefixIfNeeded(target, prefixDir)
        if (entry.mode and 0b001001001 != 0) chmodExecutable(target)
    }

    private fun createSymbolicLink(prefixDir: File, target: File, linkName: String) {
        target.parentFile?.mkdirs()
        if (target.exists()) return
        val mappedLink = linkName.replace("/data/data/com.termux/files/usr", prefixDir.absolutePath)
        runCatching { Os.symlink(mappedLink, target.absolutePath) }
    }

    private fun rewriteTextPrefixIfNeeded(file: File, prefixDir: File) {
        if (file.length() > 2L * 1024L * 1024L) return
        if (isElfFile(file)) return
        val likelyText = file.extension in setOf("sh", "pc", "la", "conf", "properties") || file.readTextHeaderLooksLikeScript()
        if (!likelyText) return
        runCatching {
            val text = file.readText()
            if ("/data/data/com.termux/files/usr" in text) {
                file.writeText(text.replace("/data/data/com.termux/files/usr", prefixDir.absolutePath))
            }
        }
    }

    private fun isElfFile(file: File): Boolean {
        val header = runCatching { file.readHeaderBytes(4) }.getOrNull() ?: return false
        return header.size >= 4 && header[0] == 0x7f.toByte() && header[1] == 'E'.code.toByte() && header[2] == 'L'.code.toByte() && header[3] == 'F'.code.toByte()
    }

    private fun File.readTextHeaderLooksLikeScript(): Boolean {
        val header = runCatching { readHeaderBytes(2) }.getOrNull() ?: return false
        return header.size >= 2 && header[0] == '#'.code.toByte() && header[1] == '!'.code.toByte()
    }

    private fun fixExecutableBits(prefixDir: File) {
        listOf(
            File(prefixDir, "bin"),
            File(prefixDir, "libexec"),
            File(prefixDir, "lib/apt/apt-helper"),
            File(prefixDir, "lib/apt/methods"),
            File(prefixDir, "lib/jvm/java-17-openjdk/bin"),
            File(prefixDir, "lib/jvm/java-17-openjdk/lib")
        ).forEach { dir ->
            dir.walkTopDown().filter { it.isFile }.forEach { file ->
                if (dir.name == "bin" || file.name in setOf("jexec", "jspawnhelper") || file.extension == "so") {
                    file.setExecutable(true, false)
                    chmodExecutable(file)
                }
            }
        }
        fixJdkPermissions(File(prefixDir, "lib/jvm/java-17-openjdk"))
    }

    private fun restoreJavaElf(java: File) {
        val javaBinDir = java.parentFile ?: return
        val realJava = File(javaBinDir, "java.real")
        if (realJava.isFile) {
            if (java.isFile) java.renameTo(File(javaBinDir, "java.launcher.bak"))
            realJava.renameTo(java)
            chmodExecutable(java)
            return
        }
        if (java.isFile) chmodExecutable(java)
    }

    private fun fixJdkPermissions(javaHome: File) {
        listOf(
            javaHome,
            File(javaHome, "bin"),
            File(javaHome, "libexec"),
            File(javaHome, "lib"),
            File(javaHome, "lib/jli")
        ).filter { it.isDirectory }.forEach { dir ->
            chmodExecutable(dir)
            dir.walkTopDown().filter { it.isFile }.forEach { file ->
                if (dir.name == "bin" || file.name in setOf("jexec", "jspawnhelper") || file.extension == "so") {
                    chmodExecutable(file)
                }
            }
        }
    }

    private fun fixBaseDirectoryPermissions(context: Context) {
        listOf(
            context.filesDir,
            AcsEnvironmentManager.prefixDir(context),
            AcsEnvironmentManager.homeDir(context),
            AcsEnvironmentManager.tmpDir(context),
            AcsEnvironmentManager.binDir(context),
            AcsEnvironmentManager.libDir(context)
        ).filter { it.isDirectory }.forEach(::chmodExecutable)
    }

    private fun installAndroidCommandlineTools(context: Context, downloadsDir: File, onOutput: (String) -> Unit) {
        val sdkDir = AcsEnvironmentManager.androidSdkDir(context).apply { mkdirs() }
        val sdkManager = File(sdkDir, "cmdline-tools/latest/bin/sdkmanager")
        val versionMarker = File(sdkDir, "cmdline-tools/.vds-version")
        if (sdkManager.isFile && versionMarker.readTextOrNull() == CMDLINE_TOOLS_VERSION) {
            repairCommandlineToolScripts(context, File(sdkDir, "cmdline-tools/latest"))
            onOutput("Android SDK commandline-tools 已存在：${sdkManager.absolutePath}")
            return
        }
        val zip = File(downloadsDir, "android-commandlinetools.zip")
        downloadIfNeeded(downloadSources(context).androidCmdlineToolsUrls, zip, onOutput)
        val temp = File(sdkDir, "cmdline-tools-tmp").apply { mkdirs() }
        temp.deleteRecursively()
        temp.mkdirs()
        onOutput("解压 Android SDK commandline-tools")
        unzip(zip.inputStream().buffered(), temp, stripFirstDir = false)
        val source = File(temp, "cmdline-tools")
        val latest = File(sdkDir, "cmdline-tools/latest")
        latest.parentFile?.mkdirs()
        if (latest.exists()) latest.deleteRecursively()
        if (source.isDirectory) source.renameTo(latest)
        chmodExecutable(File(latest, "bin/sdkmanager"))
        repairCommandlineToolScripts(context, latest)
        versionMarker.parentFile?.mkdirs()
        versionMarker.writeText(CMDLINE_TOOLS_VERSION)
        onOutput("Android SDK commandline-tools 安装到：${latest.absolutePath}")
    }

    private fun repairCommandlineToolScripts(context: Context, latest: File) {
        listOf("sdkmanager", "avdmanager", "apkanalyzer", "lint", "screenshot2").forEach { name ->
            val script = File(latest, "bin/$name")
            if (!script.isFile || script.length() > 256L * 1024L) return@forEach
            chmodExecutable(script)
            runCatching {
                val text = script.readText()
                val javaHome = AcsEnvironmentManager.javaHomeDir(context).absolutePath
                val normalizedShebang = text.replaceFirst(Regex("^#!.*(?:sh|bash)\\s*"), "#!/system/bin/sh\n")
                val patched = normalizedShebang
                    .replace("exec \"$javaHome/bin/java\" \"\$@\"", "exec \"\$JAVACMD\" \"\$@\"")
                    .replace("exec \"$javaHome/bin/java.real\" \"\$@\"", "exec \"\$JAVACMD\" \"\$@\"")
                if (patched != text) script.writeText(patched)
            }
        }
    }

    private fun downloadSources(context: Context): EnvironmentDownloadSources {
        val prefs = context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
        val mode = prefs.getString(PREF_ENV_MIRROR_MODE, "domestic") ?: "domestic"

        fun customValue(key: String): String? = prefs.getString(key, "")
            ?.trim()
            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }

        val official = EnvironmentDownloadSources(
            label = "国外官方线路",
            androidCmdlineToolsUrls = OFFICIAL_ANDROID_CMDLINE_TOOLS_URLS,
            androidSdkRepositoryUrl = OFFICIAL_ANDROID_SDK_REPOSITORY_URL,
            gradleUrls = OFFICIAL_GRADLE_URLS,
            termuxBaseUrls = OFFICIAL_TERMUX_BASE_URLS,
            acsManifestUrls = listOf(OFFICIAL_ACS_MANIFEST_URL),
            githubAcceleratorPrefix = null
        )
        val domestic = EnvironmentDownloadSources(
            label = "国内镜像线路",
            androidCmdlineToolsUrls = DOMESTIC_ANDROID_CMDLINE_TOOLS_URLS,
            androidSdkRepositoryUrl = DOMESTIC_ANDROID_SDK_REPOSITORY_URL,
            gradleUrls = DOMESTIC_GRADLE_URLS,
            termuxBaseUrls = DOMESTIC_TERMUX_BASE_URLS,
            acsManifestUrls = listOf(DOMESTIC_ACS_MANIFEST_PRIMARY_URL, DOMESTIC_ACS_MANIFEST_SECONDARY_URL, DOMESTIC_ACS_MANIFEST_JSDELIVR_URL, OFFICIAL_ACS_MANIFEST_URL),
            githubAcceleratorPrefix = GITHUB_ACCELERATOR_PREFIX
        )

        if (mode != "custom") return if (mode == "official") official else domestic

        val customCmdline = customValue(PREF_ENV_CUSTOM_CMDLINE_URL)
        val customSdkRepo = customValue(PREF_ENV_CUSTOM_SDK_REPO_URL)?.trimEnd('/')
        val customGradle = customValue(PREF_ENV_CUSTOM_GRADLE_URL)
        val customTermux = customValue(PREF_ENV_CUSTOM_TERMUX_BASE_URL)?.trimEnd('/')
        val customManifest = customValue(PREF_ENV_CUSTOM_ACS_MANIFEST_URL)
        val customAccelerator = customValue(PREF_ENV_CUSTOM_GITHUB_ACCELERATOR)?.trimEnd('/')?.plus('/')
        return EnvironmentDownloadSources(
            label = "自定义线路",
            androidCmdlineToolsUrls = listOfNotNull(customCmdline) + domestic.androidCmdlineToolsUrls,
            androidSdkRepositoryUrl = customSdkRepo ?: domestic.androidSdkRepositoryUrl,
            gradleUrls = listOfNotNull(customGradle) + domestic.gradleUrls,
            termuxBaseUrls = listOfNotNull(customTermux) + domestic.termuxBaseUrls,
            acsManifestUrls = listOfNotNull(customManifest) + domestic.acsManifestUrls,
            githubAcceleratorPrefix = customAccelerator ?: domestic.githubAcceleratorPrefix
        )
    }

    private fun installSdkPackagesIfPossible(context: Context, onOutput: (String) -> Unit) {
        ensureNotCancelled()
        val java = AcsEnvironmentManager.javaExecutable(context)
        if (!java.isFile) {
            // JDK 缺失时不能静默返回：上层会当成「已装好」，用户随后看到
            // 「Android SDK 缺失」却没有任何安装线索。
            throw IllegalStateException(
                "JDK 未就绪，无法安装 Android SDK 组件：${java.absolutePath}\n" +
                    "请先安装 JDK（编译环境 → 安装构建环境）后重试。"
            )
        }
        val sdkDir = AcsEnvironmentManager.androidSdkDir(context)
        val required = listOf(
            "platform-tools",
            "platforms;android-36",
            "build-tools;36.0.0"
        )
        val sources = downloadSources(context)
        onOutput("安装 Android SDK packages：${required.joinToString()}")
        onOutput("Android SDK repository：${sources.androidSdkRepositoryUrl}")

        // ── 为什么这里不再调用 sdkmanager ──────────────────────────────────
        //
        // 旧实现把镜像地址写进两个「约定」位置，期望 sdkmanager 改走国内源：
        //   1. $HOME/.android/repositories.cfg 的 src00 行
        //   2. 环境变量 SDK_TEST_BASE_URL
        //
        // 两者实测**都不生效**。验证方式：起本地 HttpListener 接管
        // http://127.0.0.1:PORT/，把上述两处分别指向它，再运行
        // cmdline-tools 13114758 的 sdkmanager --list——监听收到 0 个请求，
        // 而包列表仍从 dl.google.com 正常拉回。该版本 JAR 里也搜不到
        // "repositories.cfg" / "SDK_TEST_BASE_URL" 任何字符串。
        //
        // 于是国内用户的真实路径永远是：写了个没人读的配置 → 照样连
        // dl.google.com → 超时，报错正是
        //   Failed to download any source lists! IO exception while downloading manifest
        //   Failed to find package 'platform-tools'
        //
        // 结论：sdkmanager 的仓库地址不可配置，只能直接从镜像取官方归档解压。
        // 腾讯云 AndroidSDK 与 dl.google.com/android/repository 内容一致，
        // 包大小与 SHA1 由仓库清单给出并逐个校验。
        val mirrorBase = sources.androidSdkRepositoryUrl.trimEnd('/')
        val officialBase = OFFICIAL_ANDROID_SDK_REPOSITORY_URL.trimEnd('/')
        val downloadsDir = File(AcsEnvironmentManager.homeDir(context), ".downloads").apply { mkdirs() }

        onOutput("读取 Android SDK 仓库清单")
        val manifest = downloadTextWithFallback(
            listOf("$mirrorBase/repository2-1.xml", "$officialBase/repository2-1.xml"),
            "SDK 仓库清单",
            onOutput
        )

        val failed = mutableListOf<String>()
        sdkPackagePlan.forEach { plan ->
            ensureNotCancelled()
            val dest = File(sdkDir, plan.destPath)
            if (plan.isInstalled(dest)) {
                onOutput("${plan.packagePath} 已存在：${dest.absolutePath}")
                return@forEach
            }
            runCatching {
                val archive = parseSdkArchive(manifest, plan.packagePath)
                    ?: error("仓库清单中没有 ${plan.packagePath} 的可用归档")
                val zip = File(downloadsDir, archive.fileName)
                refreshDownload(
                    listOf("$mirrorBase/${archive.fileName}", "$officialBase/${archive.fileName}"),
                    zip,
                    onOutput
                )
                val actualSize = zip.length()
                check(actualSize == archive.size) {
                    "大小不符：期望 ${archive.size} 实际 $actualSize（${archive.fileName}）"
                }
                val actualSha1 = sha1(zip)
                check(actualSha1.equals(archive.sha1, ignoreCase = true)) {
                    "SHA1 不符：期望 ${archive.sha1} 实际 $actualSha1（${archive.fileName}）"
                }
                // 归档里的顶层目录名由上游决定（build-tools 解出 android-16/，
                // platform 解出 android-36-ext19/），必须剥掉再落到 SDK 约定目录。
                unzip(zip.inputStream().buffered(), dest, stripFirstDir = true)
                check(plan.isInstalled(dest)) { "解压后仍未就绪：${dest.absolutePath}" }
                onOutput("${plan.packagePath} 安装完成：${dest.absolutePath}")
            }.onFailure { error ->
                failed += plan.packagePath
                onOutput("${plan.packagePath} 安装失败：${error.message ?: error.javaClass.simpleName}")
            }
        }

        if (failed.isNotEmpty()) {
            throw IllegalStateException(
                "Android SDK 组件安装失败：${failed.joinToString(", ")}\n" +
                    "已尝试镜像 $mirrorBase 与官方 $officialBase。\n" +
                    "请检查网络后重试；若镜像不可达可切换「官方线路」。"
            )
        }
        AcsEnvironmentManager.repairAndroidSdkPermissions(sdkDir)
        val missing = sdkMissingArtifacts(sdkDir)
        if (missing.isNotEmpty()) {
            throw IllegalStateException(
                "Android SDK 组件仍然缺失：${missing.joinToString(", ")}\n" +
                    "请查看上方输出中的下载/校验错误。"
            )
        }
        onOutput("Android SDK packages 已就绪：${required.joinToString()}")

        ensureAndroidPlatform36(context, downloadsDir = downloadsDir, sources, onOutput)
    }

    /** 单个 SDK 组件的安装计划：包路径 → SDK 目录布局。 */
    private class SdkPackagePlan(
        val packagePath: String,
        val destPath: String,
        val isInstalled: (File) -> Boolean
    )

    private val sdkPackagePlan = listOf(
        SdkPackagePlan("platform-tools", "platform-tools") { it.isDirectory },
        // android.jar 必须完整：半截下载也会留下同名文件，只看目录会误判。
        SdkPackagePlan("platforms;android-36", "platforms/android-36") {
            isAndroidJarComplete(File(it, "android.jar"))
        },
        SdkPackagePlan("build-tools;36.0.0", "build-tools/36.0.0") { it.isDirectory }
    )

    /** 仓库清单中的归档信息。 */
    private class SdkArchive(val fileName: String, val size: Long, val sha1: String)

    /**
     * 从 repository2-1.xml 里取指定包的归档信息。
     *
     * Android 设备一律取 host-os=linux 的归档；platforms 类包没有 host-os
     * 标签（只有一个通用包），此时取唯一一条。
     */
    private fun parseSdkArchive(manifest: String, packagePath: String): SdkArchive? {
        val pkgBlock = Regex(
            """<remotePackage\s+path="${Regex.escape(packagePath)}">(.*?)</remotePackage>""",
            RegexOption.DOT_MATCHES_ALL
        ).find(manifest)?.groupValues?.get(1) ?: return null

        val archives = Regex("""<archive>(.*?)</archive>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(pkgBlock)
            .map { it.groupValues[1] }
            .map { block ->
                val hostOs = Regex("""<host-os>([^<]+)</host-os>""").find(block)?.groupValues?.get(1)
                val size = Regex("""<size>(\d+)</size>""").find(block)?.groupValues?.get(1)?.toLongOrNull()
                val sha1 = Regex("""<checksum[^>]*>([0-9a-fA-F]+)</checksum>""").find(block)?.groupValues?.get(1)
                val url = Regex("""<url>([^<]+)</url>""").find(block)?.groupValues?.get(1)
                Triple(hostOs, url, size to sha1)
            }
            .toList()

        val chosen = archives.firstOrNull { it.first == "linux" }
            ?: archives.singleOrNull { it.first == null }
            ?: return null
        val url = chosen.second ?: return null
        val (size, sha1) = chosen.third
        if (size == null || sha1 == null) return null
        // 清单里的 url 是相对文件名，个别包可能带路径前缀，统一取末段。
        return SdkArchive(url.substringAfterLast('/'), size, sha1)
    }

    /** 按 App 的实际判定口径核对 SDK 产物，返回缺失项。 */
    private fun sdkMissingArtifacts(sdkDir: File): List<String> {
        val missing = mutableListOf<String>()
        if (!File(sdkDir, "platform-tools").isDirectory) missing += "platform-tools"
        if (!isAndroidJarComplete(File(sdkDir, "platforms/android-36/android.jar"))) missing += "platforms;android-36"
        if (!File(sdkDir, "build-tools/36.0.0").isDirectory) missing += "build-tools;36.0.0"
        return missing
    }

    private fun ensureAndroidPlatform36(
        context: Context,
        downloadsDir: File,
        sources: EnvironmentDownloadSources,
        onOutput: (String) -> Unit
    ) {
        val androidJar = File(AcsEnvironmentManager.androidSdkDir(context), "platforms/android-36/android.jar")
        if (isAndroidJarComplete(androidJar)) {
            onOutput("Android SDK Platform 36 已完整：${androidJar.absolutePath}")
            return
        }
        onOutput("Android SDK Platform 36 缺失或损坏，使用同一 SDK 仓库直接修复。")
        val sdkDir = AcsEnvironmentManager.androidSdkDir(context)
        val platformDest = File(sdkDir, "platforms/android-36")
        // 与主流程保持同一口径：包名、大小、SHA1 全部来自仓库清单。
        // 旧实现写死 platform-36_r02.zip + 固定 SHA1，镜像下架该归档后
        // 修复必然失败，反而会把已经装好的组件判成安装失败。
        val manifestUrls = listOf(
            "${sources.androidSdkRepositoryUrl.trimEnd('/')}/repository2-1.xml",
            "${OFFICIAL_ANDROID_SDK_REPOSITORY_URL.trimEnd('/')}/repository2-1.xml"
        )
        val manifest = downloadTextWithFallback(manifestUrls, "SDK 仓库清单", onOutput)
        val entry = parseSdkArchive(manifest, "platforms;android-36")
            ?: error("仓库清单中没有 platforms;android-36 的可用归档")
        val archive = File(downloadsDir, entry.fileName)
        refreshDownload(
            listOf(
                "${sources.androidSdkRepositoryUrl.trimEnd('/')}/${entry.fileName}",
                "${OFFICIAL_ANDROID_SDK_REPOSITORY_URL.trimEnd('/')}/${entry.fileName}"
            ),
            archive,
            onOutput
        )
        check(archive.length() == entry.size) {
            "大小不符：期望 ${entry.size} 实际 ${archive.length()}（${entry.fileName}）"
        }
        check(sha1(archive).equals(entry.sha1, ignoreCase = true)) {
            "SHA1 不符：期望 ${entry.sha1} 实际 ${sha1(archive)}（${entry.fileName}）"
        }
        platformDest.deleteRecursively()
        unzip(archive.inputStream().buffered(), platformDest, stripFirstDir = true)
        AcsEnvironmentManager.repairAndroidSdkPermissions(sdkDir)
        check(isAndroidJarComplete(androidJar)) { "Android SDK Platform 36 修复失败：${androidJar.absolutePath}" }
        onOutput("Android SDK Platform 36 修复完成：${androidJar.absolutePath}")
    }
    private fun isAndroidJarComplete(androidJar: File): Boolean {
        if (!androidJar.isFile || androidJar.length() < 10_000_000L) return false
        return runCatching {
            ZipFile(androidJar).use { zip -> zip.getEntry("resources.arsc") != null }
        }.getOrDefault(false)
    }

    private fun sha1(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun installAcsNativeBuildTools(context: Context, downloadsDir: File, onOutput: (String) -> Unit) {
        val abi = selectSupportedAcsAbi()
        onOutput("准备安装 ACS Android 原生构建工具，ABI：$abi")
        val manifest = fetchAcsManifest(context, onOutput)
        installAcsPackage(
            manifest = manifest,
            packageId = "android-native-kit",
            version = AcsEnvironmentManager.NDK_VERSION,
            abi = abi,
            downloadsDir = downloadsDir,
            targetDir = File(AcsEnvironmentManager.androidSdkDir(context), "ndk"),
            finalDirForPackage = { File(AcsEnvironmentManager.androidSdkDir(context), "ndk/${AcsEnvironmentManager.NDK_VERSION}") },
            finalDirReady = { dir -> AcsEnvironmentManager.isAndroidNdkHealthyDir(dir) },
            onOutput = onOutput
        ) { extractedParent, finalDir ->
            renameExtractedDirectory(extractedParent, finalDir, "android-ndk")
            updateNdkBuildLauncher(context, finalDir)
            normalizeNdkPackageMetadata(finalDir)
        }
        installAcsPackage(
            manifest = manifest,
            packageId = "android-cmake",
            version = AcsEnvironmentManager.CMAKE_VERSION,
            abi = abi,
            downloadsDir = downloadsDir,
            targetDir = File(AcsEnvironmentManager.androidSdkDir(context), "cmake"),
            finalDirForPackage = { pkg -> File(AcsEnvironmentManager.androidSdkDir(context), "cmake/${pkg.version}") },
            finalDirReady = { dir -> File(dir, "bin/cmake").canExecute() },
            onOutput = onOutput
        ) { extractedParent, finalDir ->
            renameExtractedDirectory(extractedParent, finalDir, "cmake")
        }
        chmodTreeExecutables(AcsEnvironmentManager.androidNdkDir(context))
        chmodTreeExecutables(AcsEnvironmentManager.androidCmakeDir(context))
    }

    private fun selectSupportedAcsAbi(): String {
        return Build.SUPPORTED_ABIS.firstOrNull { it in setOf("arm64-v8a", "armeabi-v7a", "x86_64") }
            ?: error("当前 CPU ABI 不支持 ACS 原生构建工具：${Build.SUPPORTED_ABIS.joinToString()}")
    }

    private fun fetchAcsManifest(context: Context, onOutput: (String) -> Unit): JSONObject {
        val text = downloadTextWithFallback(
            urls = downloadSources(context).acsManifestUrls,
            label = "ACS manifest",
            onOutput = onOutput
        )
        return JSONObject(text)
    }

    private fun installAcsPackage(
        manifest: JSONObject,
        packageId: String,
        version: String,
        abi: String,
        downloadsDir: File,
        targetDir: File,
        finalDirForPackage: (AcsPackageInfo) -> File,
        finalDirReady: (File) -> Boolean,
        onOutput: (String) -> Unit,
        afterExtract: (File, File) -> Unit
    ) {
        val pkg = findAcsPackage(manifest, packageId, version, abi, onOutput)
        val finalDir = finalDirForPackage(pkg)
        if (finalDirReady(finalDir)) {
            onOutput("$packageId 已存在：${finalDir.absolutePath}")
            return
        }
        if (finalDir.isDirectory && finalDir.walkTopDown().any { it.isFile }) {
            onOutput("$packageId 已存在但健康检查未通过，将重新覆盖安装：${finalDir.absolutePath}")
            val backup = File(finalDir.parentFile, "${finalDir.name}.broken-${System.currentTimeMillis()}")
            if (!finalDir.renameTo(backup)) error("无法隔离损坏的 $packageId 目录：${finalDir.absolutePath}")
            onOutput("已隔离损坏目录：${backup.absolutePath}")
        }
        if (pkg.encrypted) onOutput("ACS $packageId ${pkg.version} ${pkg.architecture} 标记 encrypted=true，按 ACS Provider 方式继续下载并校验。")
        val archive = File(downloadsDir, pkg.filename)
        downloadAcsPackageIfNeeded(pkg, archive, onOutput)
        requireXzArchive(pkg, archive)
        targetDir.mkdirs()
        onOutput("解压 $packageId ${pkg.version} 到：${targetDir.absolutePath}")
        XZCompressorInputStream(archive.inputStream().buffered()).use { input ->
            extractPlainTar(input, targetDir)
        }
        afterExtract(targetDir, finalDir)
        onOutput("$packageId 安装完成：${finalDir.absolutePath}")
    }

    private fun findAcsPackage(
        manifest: JSONObject,
        packageId: String,
        version: String,
        abi: String,
        onOutput: (String) -> Unit
    ): AcsPackageInfo {
        val packages = manifest.getJSONArray("packages")
        val candidates = mutableListOf<AcsPackageInfo>()
        for (index in 0 until packages.length()) {
            val item = packages.getJSONObject(index)
            if (item.optString("id") == packageId && item.optString("architecture") == abi) {
                candidates += AcsPackageInfo(
                    id = item.getString("id"),
                    version = item.getString("version"),
                    architecture = item.getString("architecture"),
                    filename = item.getString("filename"),
                    url = item.getString("url"),
                    sha256 = item.optString("sha256").takeIf { it.isNotBlank() },
                    encrypted = item.optBoolean("encrypted", false)
                )
            }
        }
        val exact = candidates.firstOrNull { it.version == version }
        if (exact != null && !exact.encrypted && exact.filename.endsWith(".tar.xz")) return exact
        if (exact != null) {
            onOutput("ACS $packageId $version $abi 不是可直接解压的 tar.xz，尝试选择同 ABI 未加密包。")
        }
        val fallback = candidates
            .filter { !it.encrypted && it.filename.endsWith(".tar.xz") }
            .maxWithOrNull(compareBy<AcsPackageInfo> { it.versionRank }.thenBy { it.version })
        if (fallback != null) {
            onOutput("使用 ACS $packageId ${fallback.version} ${fallback.architecture} 未加密包：${fallback.filename}")
            return fallback
        }
        error("ACS manifest 未找到可直接解压的 $packageId $version $abi")
    }

    private fun downloadAcsPackageIfNeeded(pkg: AcsPackageInfo, archive: File, onOutput: (String) -> Unit) {
        if (archive.isFile && archive.length() > 0) {
            if (pkg.sha256 == null || archive.matchesSha256(pkg.sha256)) {
                onOutput("已存在 ACS 下载文件：${archive.name}")
                return
            }
            onOutput("ACS 下载缓存校验失败，重新下载：${archive.name}")
            archive.delete()
        }
        downloadIfNeeded(pkg.url, archive, onOutput)
        pkg.sha256?.let { expected ->
            if (!archive.matchesSha256(expected)) {
                archive.delete()
                error("ACS ${pkg.id} ${pkg.version} ${pkg.architecture} SHA-256 校验失败：${pkg.filename}")
            }
            onOutput("ACS ${pkg.id} ${pkg.version} SHA-256 校验通过。")
        }
    }

    private fun requireXzArchive(pkg: AcsPackageInfo, archive: File) {
        val header = archive.readHeaderBytes(6)
        val isXz = header.size >= 6 &&
            header[0] == 0xfd.toByte() &&
            header[1] == '7'.code.toByte() &&
            header[2] == 'z'.code.toByte() &&
            header[3] == 'X'.code.toByte() &&
            header[4] == 'Z'.code.toByte() &&
            header[5] == 0x00.toByte()
        if (!isXz) {
            val actual = header.joinToString(" ") { "%02x".format(it.toInt() and 0xff) }
            error("ACS ${pkg.id} ${pkg.version} ${pkg.architecture} 下载文件不是 tar.xz，文件头：$actual。请使用 manifest 中 encrypted=false 的包。")
        }
    }

    private fun File.matchesSha256(expectedHex: String): Boolean {
        val expected = expectedHex.trim().lowercase(Locale.US)
        if (expected.length != 64) return false
        return sha256Hex().equals(expected, ignoreCase = true)
    }

    private fun File.sha256Hex(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun extractPlainTar(input: InputStream, targetDir: File) {
        val canonicalTarget = targetDir.canonicalFile
        TarArchiveInputStream(input).use { tar ->
            while (true) {
                val entry = tar.nextTarEntry ?: break
                val target = File(canonicalTarget, entry.name).canonicalFile
                if (!target.path.startsWith(canonicalTarget.path)) error("非法 tar 路径：${entry.name}")
                when {
                    entry.isDirectory -> target.mkdirs()
                    entry.isSymbolicLink -> {
                        target.parentFile?.mkdirs()
                        runCatching { Os.symlink(entry.linkName, target.absolutePath) }
                    }
                    entry.isFile -> {
                        target.parentFile?.mkdirs()
                        target.outputStream().use { output -> tar.copyTo(output) }
                        if (entry.mode and 0b001001001 != 0) chmodExecutable(target)
                    }
                }
            }
        }
    }

    private fun renameExtractedDirectory(parentDir: File, finalDir: File, namePrefix: String) {
        if (finalDir.isDirectory && finalDir.walkTopDown().any { it.isFile }) return
        val source = parentDir.listFiles()?.firstOrNull { it.isDirectory && it != finalDir && it.name.startsWith(namePrefix) }
            ?: parentDir.listFiles()?.singleOrNull { it.isDirectory }
            ?: return
        finalDir.parentFile?.mkdirs()
        if (source != finalDir) {
            if (finalDir.isDirectory && finalDir.listFiles().orEmpty().isEmpty()) {
                finalDir.renameTo(File(finalDir.parentFile, "${finalDir.name}.empty-${System.currentTimeMillis()}"))
            }
            source.renameTo(finalDir)
        }
    }

    private fun updateNdkBuildLauncher(context: Context, ndkDir: File) {
        val launcher = File(ndkDir, "ndk-build")
        val inner = File(ndkDir, "build/ndk-build")
        if (!inner.isFile) return
        launcher.writeText(
            """
            #!/system/bin/sh
            DIR=${'$'}(cd "${'$'}(dirname "${'$'}0")" && pwd)
            BASH="${AcsEnvironmentManager.bashExecutable(context).absolutePath}"
            if [ ! -x "${'$'}BASH" ]; then
              echo "VisioDroidStudio NDK 构建缺少 bash：${'$'}BASH" >&2
              echo "请进入 设置 > 编译环境，重新安装自托管构建环境。" >&2
              exit 127
            fi
            exec "${'$'}BASH" "${'$'}DIR/build/ndk-build" "${'$'}@"
            """.trimIndent() + "\n"
        )
        chmodExecutable(launcher)
        chmodExecutable(inner)
    }

    /**
     * 让 NDK 的包元数据与安装目录名一致。
     *
     * ACS 的 NDK 包内 package.xml 带着上游 revision（29.0.14206865），而清单里
     * 可用的版本和实际安装目录是 29.0.14033849。sdkmanager 扫描「已安装包」
     * 以 package.xml 为准，两者不一致就每次报
     *   Observed package id 'ndk;29.0.14206865' in inconsistent location ...
     * 这里把 path 与首个 revision 块改写成目录名，同 source.properties 的口径。
     */
    private fun normalizeNdkPackageMetadata(ndkDir: File) {
        val version = ndkDir.name
        val parts = version.split('.')
        if (parts.size < 3) return

        val props = File(ndkDir, "source.properties")
        val revisionLine = "Pkg.Revision=$version"
        if (props.isFile) {
            val lines = props.readLines().filterNot { it.trimStart().startsWith("Pkg.Revision") }
            props.writeText((lines + revisionLine).joinToString("\n", postfix = "\n"))
        } else {
            props.writeText("Pkg.Desc=Android NDK\n$revisionLine\n")
        }

        val packageXml = File(ndkDir, "package.xml")
        if (!packageXml.isFile) return
        val block = "<revision><major>${parts[0]}</major><minor>${parts[1]}</minor>" +
            "<micro>${parts.drop(2).joinToString(".")}</micro></revision>"
        val text = runCatching { packageXml.readText() }.getOrNull() ?: return
        val normalized = text
            .replace(Regex("path=\"ndk;[^\"]*\""), "path=\"ndk;$version\"")
            .let { Regex("<revision>.*?</revision>", RegexOption.DOT_MATCHES_ALL).replaceFirst(it, block) }
        if (normalized != text) runCatching { packageXml.writeText(normalized) }
    }
    private fun chmodTreeExecutables(dir: File) {
        if (!dir.isDirectory) return
        dir.walkTopDown().forEach { file ->
            when {
                file.isDirectory -> chmodExecutable(file)
                file.name in setOf("ndk-build", "cmake", "ninja", "clang", "clang++") -> chmodExecutable(file)
                file.parentFile?.name == "bin" -> chmodExecutable(file)
                file.extension == "so" -> chmodExecutable(file)
            }
        }
    }

    private fun setupShellCommand(context: Context, executable: File, arguments: List<String>): List<String> {
        val interpreter = detectInterpreter(context, executable)
        return buildList {
            if (interpreter != null) add(interpreter.absolutePath)
            add(executable.absolutePath)
            addAll(arguments)
        }
    }

    private fun detectInterpreter(context: Context, executable: File): File? {
        if (!executable.isFile) return null
        val buffer = runCatching { executable.readHeaderBytes(256) }.getOrNull() ?: return null
        if (buffer.size < 4) return null
        if (buffer[0] == 0x7f.toByte() && buffer[1] == 'E'.code.toByte() && buffer[2] == 'L'.code.toByte() && buffer[3] == 'F'.code.toByte()) {
            return null
        }
        if (buffer.size >= 2 && buffer[0] == '#'.code.toByte() && buffer[1] == '!'.code.toByte()) {
            val shebang = buffer.decodeToString().lineSequence().firstOrNull().orEmpty().removePrefix("#!").trim()
            val shebangExecutable = shebang.substringBefore(' ').trim()
            if (shebangExecutable.endsWith("/env") || shebangExecutable == "env") {
                val envTarget = shebang.substringAfter(' ', "").trim().substringBefore(' ').trim()
                if (envTarget.isNotBlank()) {
                    val termuxEnvTarget = File(AcsEnvironmentManager.binDir(context), envTarget)
                    if (termuxEnvTarget.canExecute()) return termuxEnvTarget
                }
                val termuxSh = File(AcsEnvironmentManager.binDir(context), "sh")
                if (termuxSh.canExecute()) return termuxSh
                val termuxBash = AcsEnvironmentManager.bashExecutable(context)
                if (termuxBash.canExecute()) return termuxBash
            }
            if (shebangExecutable.startsWith("/usr") || shebangExecutable.startsWith("/bin")) {
                val binary = shebangExecutable.substringAfterLast('/')
                val termuxInterpreter = File(AcsEnvironmentManager.binDir(context), binary)
                if (termuxInterpreter.canExecute()) return termuxInterpreter
            }
            val directInterpreter = File(shebangExecutable)
            if (directInterpreter.canExecute()) return directInterpreter
        }
        val termuxSh = File(AcsEnvironmentManager.binDir(context), "sh")
        return if (termuxSh.canExecute()) termuxSh else File("/system/bin/sh")
    }

    private fun installGradle(context: Context, downloadsDir: File, onOutput: (String) -> Unit) {
        val gradle = File(AcsEnvironmentManager.prefixDir(context), "share/gradle/bin/gradle")
        if (gradle.canExecute()) {
            onOutput("Gradle 已存在：${gradle.absolutePath}")
            return
        }
        val zip = File(downloadsDir, "gradle-bin.zip")
        downloadIfNeeded(downloadSources(context).gradleUrls, zip, onOutput)
        val shareDir = File(AcsEnvironmentManager.prefixDir(context), "share").apply { mkdirs() }
        onOutput("解压 Gradle")
        unzip(zip.inputStream().buffered(), shareDir, stripFirstDir = false)
        val gradleDir = shareDir.listFiles()?.firstOrNull { it.isDirectory && it.name.startsWith("gradle-") }
        if (gradleDir != null) {
            val target = File(shareDir, "gradle")
            if (!target.exists()) gradleDir.renameTo(target)
        }
        chmodExecutable(gradle)
        File(AcsEnvironmentManager.binDir(context), "gradle").writeText("#!/system/bin/sh\nexec '${gradle.absolutePath}' \"\$@\"\n")
        chmodExecutable(File(AcsEnvironmentManager.binDir(context), "gradle"))
        onOutput("Gradle 安装到：${gradle.absolutePath}")
    }

    private fun downloadIfNeeded(url: String, target: File, onOutput: (String) -> Unit) {
        downloadIfNeeded(listOf(url), target, onOutput)
    }

    private fun downloadIfNeeded(urls: List<String>, target: File, onOutput: (String) -> Unit) {
        ensureNotCancelled()
        if (target.isFile && target.length() > 0) {
            onOutput("已存在下载文件：${target.name}")
            return
        }
        downloadFile(urls, target, onOutput)
    }

    private fun refreshDownload(url: String, target: File, onOutput: (String) -> Unit) {
        refreshDownload(listOf(url), target, onOutput)
    }

    private fun refreshDownload(urls: List<String>, target: File, onOutput: (String) -> Unit) {
        ensureNotCancelled()
        if (target.isFile) onOutput("刷新下载文件：${target.name}")
        downloadFile(urls, target, onOutput)
    }

    private fun downloadFile(url: String, target: File, onOutput: (String) -> Unit) {
        downloadFile(listOf(url), target, onOutput)
    }

    private fun downloadFile(urls: List<String>, target: File, onOutput: (String) -> Unit) {
        var lastError: Throwable? = null
        urls.flatMap(::downloadUrlCandidates).distinct().forEach { candidate ->
            ensureNotCancelled()
            runCatching {
                onOutput("下载：$candidate")
                val connection = (URL(candidate).openConnection() as HttpURLConnection).apply {
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = true
                }
                target.parentFile?.mkdirs()
                val tmp = File(target.parentFile ?: File("."), "${target.name}.part")
                connection.inputStream.use { input ->
                    tmp.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            ensureNotCancelled()
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                        }
                    }
                }
                if (tmp.length() <= 0L) error("下载文件为空")
                tmp.renameTo(target)
                onOutput("下载完成：${target.absolutePath}")
                return
            }.onFailure { error ->
                lastError = error
                onOutput("下载失败，尝试下一个源：${error.message ?: error.javaClass.simpleName}")
            }
            ensureNotCancelled()
        }
        throw java.io.IOException("下载失败：${urls.joinToString()}", lastError)
    }

    private fun downloadTextWithFallback(urls: List<String>, label: String, onOutput: (String) -> Unit): String {
        var lastError: Throwable? = null
        urls.flatMap(::downloadUrlCandidates).distinct().forEach { candidate ->
            ensureNotCancelled()
            runCatching {
                onOutput("读取 $label：$candidate")
                val connection = (URL(candidate).openConnection() as HttpURLConnection).apply {
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = true
                }
                return connection.inputStream.bufferedReader().use { it.readText() }
            }.onFailure { error ->
                lastError = error
                onOutput("读取失败，尝试下一个源：${error.message ?: error.javaClass.simpleName}")
            }
            ensureNotCancelled()
        }
        throw java.io.IOException("读取 $label 失败", lastError)
    }

    private fun downloadUrlCandidates(url: String): List<String> {
        val normalized = url.trim()
        if (normalized.isBlank()) return emptyList()
        val jsDelivr = jsDelivrGithubUrl(normalized)
        val accelerated = accelerateGithubUrl(normalized)
        val fallback = when {
            normalized.startsWith("https://raw.githubusercontent.com/") -> listOf(
                GITHUB_ACCELERATOR_FALLBACK_PREFIX + normalized
            )
            normalized.startsWith("https://github.com/") -> listOf(GITHUB_ACCELERATOR_FALLBACK_PREFIX + normalized)
            else -> emptyList()
        }
        return (listOfNotNull(jsDelivr, accelerated) + fallback + normalized).distinct()
    }

    private fun jsDelivrGithubUrl(url: String): String? {
        val match = Regex("^https://raw\\.githubusercontent\\.com/([^/]+)/([^/]+)/([^/]+)(?:/(.*))?$")
            .matchEntire(url) ?: return null
        val (owner, repo, ref, path) = match.destructured
        return GITHUB_ACCELERATOR_JSDELIVR_PREFIX + owner + "/" + repo + "@" + ref + "/" + path
    }

    private fun accelerateGithubUrl(url: String): String? {
        val prefix = currentGithubAcceleratorPrefix ?: return null
        if (url.startsWith(prefix)) return url
        return when {
            url.startsWith("https://github.com/") -> prefix + url
            url.startsWith("https://raw.githubusercontent.com/") -> prefix + url
            else -> null
        }
    }

    private fun unzip(input: BufferedInputStream, targetDir: File, stripFirstDir: Boolean) {
        targetDir.mkdirs()
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = if (stripFirstDir) entry.name.substringAfter('/', "") else entry.name
                if (name.isBlank()) continue
                val target = File(targetDir, name).canonicalFile
                if (!target.path.startsWith(targetDir.canonicalPath)) error("非法 zip 路径：${entry.name}")
                if (entry.isDirectory) {
                    target.mkdirs()
                } else {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { output -> zip.copyTo(output) }
                    if (name.startsWith("bin/") || name.contains("/bin/")) chmodExecutable(target)
                }
                zip.closeEntry()
            }
        }
    }

    private fun chmodExecutable(file: File) {
        runCatching { Os.chmod(file.absolutePath, 448) }
            .onFailure { file.setExecutable(true, false) }
    }

    private fun File.readTextOrNull(): String? = runCatching { readText().trim() }.getOrNull()

    private fun File.readHeaderBytes(maxBytes: Int): ByteArray {
        if (maxBytes <= 0) return byteArrayOf()
        inputStream().use { input ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                return input.readNBytes(maxBytes)
            }
            val buffer = ByteArray(maxBytes)
            var offset = 0
            while (offset < maxBytes) {
                val read = input.read(buffer, offset, maxBytes - offset)
                if (read < 0) break
                offset += read
            }
            return if (offset == maxBytes) buffer else buffer.copyOf(offset)
        }
    }
}

private data class EnvironmentDownloadSources(
    val label: String,
    val androidCmdlineToolsUrls: List<String>,
    val androidSdkRepositoryUrl: String,
    val gradleUrls: List<String>,
    val termuxBaseUrls: List<String>,
    val acsManifestUrls: List<String>,
    val githubAcceleratorPrefix: String?
)

private data class TermuxPackage(
    val name: String,
    val version: String,
    val filename: String,
    val dependencies: List<String>
)

private data class AcsPackageInfo(
    val id: String,
    val version: String,
    val architecture: String,
    val filename: String,
    val url: String,
    val sha256: String?,
    val encrypted: Boolean
) {
    val versionRank: String
        get() = version.split('.').joinToString(".") { part ->
            (part.toLongOrNull() ?: 0L).toString().padStart(12, '0')
        }
}
