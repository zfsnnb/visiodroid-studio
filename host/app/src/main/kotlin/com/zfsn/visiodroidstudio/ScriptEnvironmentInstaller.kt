package com.zfsn.visiodroidstudio

import android.content.Context
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 构建环境脚本执行器。
 *
 * 设计说明：
 *  - 安装逻辑主体已迁移到 assets/acs-env/scripts/vds-env-install.sh；
 *  - 本类只负责：准备脚本目录、注入环境变量、调用 App 私有 Termux bash、
 *    流式回传输出、透传取消信号；
 *  - 之所以用 App 私有 Termux bash 而不是 proot Ubuntu：构建工具链是
 *    Android(bionic) 二进制，在 glibc 的 proot 里执行会 Exec format error。
 *
 * 引导工具（curl/xz/ar/unzip/tar）仍由 Kotlin 侧一次性补齐，因为解包 .deb
 * 本身就需要 ar 与 xz，存在先有鸡还是先有蛋的问题。
 */
object ScriptEnvironmentInstaller {

    /** 脚本依赖的最小引导工具集（Termux 包名）。 */
    val BOOTSTRAP_PACKAGES = listOf(
        "coreutils",
        "curl",
        "xz-utils",
        "unzip",
        "tar",
        "gawk",
        "findutils",
        "grep",
        "sed"
    )

    data class Result(
        val success: Boolean,
        val exitCode: Int,
        /** 面向用户的一句话结论。 */
        val message: String,
        /** 完整诊断信息：失败阶段、退出码、脚本输出尾部、关键路径。 */
        val detail: String = ""
    )

    private const val SCRIPTS_ASSET_DIR = "acs-env/scripts"
    private const val CERTS_ASSET_DIR = "acs-env/certs"

    /**
     * 生成可在终端中直接执行的安装命令。
     *
     * 这条命令由 Terminal Activity 在非沙箱会话中直接执行（sandbox=false），
     * 因此能运行 Android(bionic) 的 Termux bash；脚本自身的彩色输出会
     * 原样出现在终端里，用户看到的是标准安装过程而不是 App 内被截断的日志。
     */
    fun terminalCommand(context: Context, action: String): Triple<String, Array<String>, Array<String>> {
        val bash = AcsEnvironmentManager.bashExecutable(context)
        val scripts = materializeScripts(context)
        val script = File(scripts, "vds-env-install.sh")
        val env = buildEnvironment(context)
        // 只透传脚本需要的最小变量集，避免污染终端会话的其它设置。
        val keys = listOf(
            "VDS_SCRIPT_DIR", "VDS_PREFIX", "VDS_HOME", "VDS_DOWNLOAD_DIR", "VDS_TMP",
            "TMPDIR", "VDS_JAVA_HOME", "VDS_JAVA_EXE", "VDS_SDK_DIR", "VDS_NODE_DIR",
            "VDS_PHP_DIR", "VDS_NODE_DEPS_DIR", "VDS_ARCH", "VDS_ABI", "VDS_MIRROR", "VDS_TERMUX_BASE",
            "VDS_CUSTOM_CMDLINE_URL", "VDS_CUSTOM_SDK_REPO_URL", "VDS_CUSTOM_GRADLE_URL", "VDS_CUSTOM_NODE_URL",
            "VDS_CUSTOM_PHP_URL", "VDS_CUSTOM_ACS_MANIFEST_URL", "VDS_CUSTOM_GITHUB_ACCELERATOR",
            "PATH", "LD_LIBRARY_PATH", "HOME", "JAVA_HOME",
            "ANDROID_HOME", "ANDROID_SDK_ROOT", "ANDROID_NDK_HOME", "ANDROID_USER_HOME",
            "GRADLE_USER_HOME", "TERM", "CLICOLOR_FORCE", "LANG"
        )
        val envArray = keys.mapNotNull { key ->
            env[key]?.let { "$key=$it" }
        }.toTypedArray()
        // 会话在 sandbox=false 时执行 `execvp(exe, [exe, "-c", args[0]])`。
        //
        // 这里不直接拼一条命令字符串交给 -c，而是生成一个启动脚本再执行它，
        // 原因是 -c 的字符串在跨进程传递时会被再次解析，路径里的引号/空格
        // 以及参数个数都可能被改变，最终表现为「明明存在却 No such file」。
        // 启动脚本把真实命令固定下来，-c 只需要一个固定路径，不再有歧义。
        val launcher = File(scripts, ".vds-launch-$action.sh")
        runCatching {
            launcher.writeText(
                buildString {
                    appendLine("# generated launcher, do not edit")
                    // 调试信息只在脚本缺失时才输出，正常安装过程不显示内部路径。
                    appendLine("if [ ! -f ${shellQuote(script.absolutePath)} ]; then")
                    appendLine("  echo '[vds] ERROR: 安装脚本不存在：${script.absolutePath}' >&2")
                    appendLine("  echo '[vds] bash: ${bash.absolutePath}' >&2")
                    appendLine("  echo '[vds] 目录内容：' >&2")
                    appendLine("  ls -la ${shellQuote(scripts.absolutePath)} >&2 || true")
                    appendLine("  exit 66")
                    appendLine("fi")
                    appendLine("exec ${shellQuote(bash.absolutePath)} ${shellQuote(script.absolutePath)} ${shellQuote(action)}")
                }
            )
            launcher.setExecutable(true, false)
        }
        // 有启动脚本就走脚本；写入失败时退回直接命令，保证功能可用。
        val commandLine = if (launcher.isFile) {
            shellQuote(bash.absolutePath) + " " + shellQuote(launcher.absolutePath)
        } else {
            shellQuote(bash.absolutePath) + " " +
                shellQuote(script.absolutePath) + " " + shellQuote(action)
        }
        return Triple(bash.absolutePath, arrayOf(commandLine), envArray)
    }

    /** 把脚本释放到私有目录，返回脚本根目录。 */
    fun materializeScripts(context: Context): File {
        val root = File(context.filesDir, "build-env/scripts")
        val stamp = File(root, ".stamp")
        val marker = assetStamp(context).toString()
        if (root.isDirectory && stamp.isFile && stamp.readTextOrNull() == marker) {
            return root
        }
        root.deleteRecursively()
        root.mkdirs()
        copyAssetTree(context, SCRIPTS_ASSET_DIR, root)
        // 内置 CA 包必须与 scripts 同级释放（build-env/certs），
        // 脚本在 build-env/scripts/../certs/cert.pem 处查找它。
        val certs = File(root.parentFile, "certs")
        certs.deleteRecursively()
        copyAssetTree(context, CERTS_ASSET_DIR, certs)
        stamp.writeText(marker)
        return root
    }

    private fun assetStamp(context: Context): Long {
        // 把所有脚本内容与构建包路径一起参与哈希：
        // 只算主脚本时，改动 lib/common.sh 不会触发重新释放，
        // 用户会继续跑旧脚本。加入 APK 路径可保证每次重装都重新释放。
        var acc = (context.applicationInfo?.sourceDir?.hashCode() ?: 0).toLong()
        val all = listOf(
            "$SCRIPTS_ASSET_DIR/vds-env-install.sh",
            "$SCRIPTS_ASSET_DIR/bootstrap.sh",
            "$SCRIPTS_ASSET_DIR/lib/common.sh",
            // 内置 CA 包也参与哈希：更新证书后必须重新释放，否则用户会继续用旧证书。
            "$CERTS_ASSET_DIR/cert.pem",
            // 信任库同理：新增后必须重新释放，安装脚本才会把它补进 JDK。
            "$CERTS_ASSET_DIR/cacerts.p12"
        )
        for (name in all) {
            val bytes = runCatching {
                context.assets.open(name).use { it.readBytes() }
            }.getOrDefault(ByteArray(0))
            acc = acc * 31 + bytes.size
            for (byte in bytes) {
                acc = acc * 31 + byte.toLong()
            }
        }
        return acc
    }

    private fun copyAssetTree(context: Context, assetPath: String, target: File) {
        val children = context.assets.list(assetPath).orEmpty()
        if (children.isEmpty()) {
            target.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            target.setExecutable(true, false)
            return
        }
        target.mkdirs()
        children.forEach { child ->
            copyAssetTree(context, "$assetPath/$child", File(target, child))
        }
    }

    /** 构造脚本执行环境，路径均由 AcsEnvironmentManager 统一给出。 */
    fun buildEnvironment(context: Context): MutableMap<String, String> {
        val env = mutableMapOf<String, String>()
        AcsEnvironmentManager.applyEnvironment(context, env)
        val scripts = materializeScripts(context)
        val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        env["VDS_SCRIPT_DIR"] = scripts.absolutePath
        env["VDS_PREFIX"] = AcsEnvironmentManager.prefixDir(context).absolutePath
        env["VDS_HOME"] = AcsEnvironmentManager.homeDir(context).absolutePath
        env["VDS_DOWNLOAD_DIR"] = File(AcsEnvironmentManager.homeDir(context), ".downloads").absolutePath
        env["VDS_TMP"] = AcsEnvironmentManager.tmpDir(context).absolutePath
        env["TMPDIR"] = AcsEnvironmentManager.tmpDir(context).absolutePath
        env["VDS_JAVA_HOME"] = AcsEnvironmentManager.javaHomeDir(context).absolutePath
        env["VDS_JAVA_EXE"] = AcsEnvironmentManager.javaExecutable(context).absolutePath
        env["VDS_SDK_DIR"] = AcsEnvironmentManager.androidSdkDir(context).absolutePath
        // 路径必须与 App 运行期读取位置完全一致，否则安装完成后仍显示"未安装"。
        env["VDS_NODE_DIR"] = File(context.filesDir, "runtimes/node").absolutePath
        env["VDS_NODE_DEPS_DIR"] = File(context.filesDir, "runtimes/node-deps").absolutePath
        env["VDS_PHP_DIR"] = File(context.filesDir, "runtimes/php").absolutePath
        env["VDS_ARCH"] = termuxArch(abi)
        env["VDS_ABI"] = abi
        env["VDS_MIRROR"] = mirrorMode(context)
        env["VDS_CUSTOM_CMDLINE_URL"] = pref(context, "acs_env_custom_cmdline_url")
        env["VDS_CUSTOM_SDK_REPO_URL"] = pref(context, "acs_env_custom_sdk_repo_url")
        env["VDS_CUSTOM_GRADLE_URL"] = pref(context, "acs_env_custom_gradle_url")
        env["VDS_CUSTOM_NODE_URL"] = pref(context, "acs_env_custom_node_url")
        env["VDS_CUSTOM_PHP_URL"] = prefs(context).getString("acs_env_custom_php_url", "").orEmpty()
        // 用户在「设置 → 下载线路 → 自定义」填的清单与加速器，必须透传给脚本，
        // 否则脚本会忽略自定义值，回退到内置候选列表。
        env["VDS_CUSTOM_ACS_MANIFEST_URL"] = pref(context, "acs_env_custom_acs_manifest_url")
        env["VDS_CUSTOM_GITHUB_ACCELERATOR"] = pref(context, "acs_env_custom_github_accelerator")
        env["VDS_TERMUX_BASE"] = termuxBaseUrl(context)
        return env
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences("VisioDroid_Settings_Prefs", Context.MODE_PRIVATE)

    private fun pref(context: Context, key: String): String =
        prefs(context).getString(key, "").orEmpty().trim()

    private fun mirrorMode(context: Context): String =
        prefs(context).getString("acs_env_mirror_mode", "domestic") ?: "domestic"

    /**
     * 仅「自定义线路」下才把用户填的 Termux 源透传给脚本。
     *
     * 旧版 downloadSources() 的 custom 分支是
     * `listOfNotNull(customTermux) + domestic.termuxBaseUrls`，
     * 即自定义地址排在前面、国内三镜像仍作兜底。
     * 因此这里不能在国内线路返回单个地址，否则脚本只会试一个源。
     */
    private fun termuxBaseUrl(context: Context): String {
        if (mirrorMode(context) != "custom") return ""
        val custom = pref(context, "acs_env_custom_termux_base_url")
        return if (custom.startsWith("http")) custom.trimEnd('/') else ""
    }

    private fun termuxArch(abi: String): String = when {
        abi.startsWith("arm64") -> "aarch64"
        abi.startsWith("armeabi") -> "arm"
        abi.startsWith("x86_64") -> "x86_64"
        abi.startsWith("x86") -> "i686"
        else -> "aarch64"
    }

    /**
     * 执行脚本。
     *
     * @param action jdk|sdk|gradle|node|php|all|bootstrap
     * @param onOutput 逐行回调（脚本自身的 ANSI 颜色会被保留，由终端视图渲染）
     * @param isCancelled 取消判定，命中时强杀进程
     */
    fun run(
        context: Context,
        action: String,
        onOutput: (String) -> Unit,
        isCancelled: () -> Boolean = { false }
    ): Result {
        val bash = AcsEnvironmentManager.bashExecutable(context)
        if (!bash.canExecute()) {
            val prefix = AcsEnvironmentManager.prefixDir(context)
            return Result(
                false,
                -1,
                "内置 bash 不可执行（退出码 -1）",
                buildString {
                    appendLine("动作：$action")
                    appendLine("bash：${bash.absolutePath}（存在=${bash.isFile}，可执行=${bash.canExecute()}）")
                    appendLine("prefix：${prefix.absolutePath}（存在=${prefix.isDirectory}）")
                    appendLine("bin 目录内容：")
                    val bin = AcsEnvironmentManager.binDir(context)
                    val entries = bin.listFiles()?.map { it.name }?.sorted().orEmpty()
                    if (entries.isEmpty()) appendLine("  （空或不存在）") else entries.take(40).forEach { appendLine("  $it") }
                    appendLine()
                    appendLine("建议：回到编译环境页重新执行引导初始化，或整体重装构建环境。")
                }
            )
        }
        // 脚本依赖 curl/xz/ar 等引导工具；缺失时给出明确指引而不是静默失败。
        val missing = missingBootstrapCommands(context)
        if (missing.isNotEmpty()) {
            val bin = AcsEnvironmentManager.binDir(context)
            return Result(
                false,
                -1,
                "引导工具缺失：${missing.joinToString()}",
                buildString {
                    appendLine("动作：$action")
                    appendLine("缺少可执行文件：${missing.joinToString()}")
                    appendLine("bin 目录：${bin.absolutePath}")
                    val entries = bin.listFiles()?.map { it.name }?.sorted().orEmpty()
                    appendLine("现有条目（前 40 个）：")
                    if (entries.isEmpty()) appendLine("  （空）") else entries.take(40).forEach { appendLine("  $it") }
                    appendLine()
                    appendLine("建议：重新执行引导初始化以补齐工具。")
                }
            )
        }
        val scripts = materializeScripts(context)
        val script = File(scripts, "vds-env-install.sh")
        if (!script.isFile) {
            return Result(false, -1, "安装脚本缺失：${script.absolutePath}")
        }
        val env = buildEnvironment(context)
        val command = listOf(bash.absolutePath, script.absolutePath, action)
        val builder = ProcessBuilder(command)
            .directory(AcsEnvironmentManager.homeDir(context))
            .redirectErrorStream(true)
        builder.environment().putAll(env)
        // 强制行缓冲，确保输出实时可见而不是等进程结束。
        builder.environment()["TERM"] = "xterm-256color"
        builder.environment()["CLICOLOR_FORCE"] = "1"

        val process = try {
            builder.start()
        } catch (error: IOException) {
            return Result(
                false,
                -1,
                "无法启动脚本：${error.message}",
                buildString {
                    appendLine("动作：$action")
                    appendLine("bash：${bash.absolutePath}")
                    appendLine("脚本：${script.absolutePath}")
                    appendLine("工作目录：${AcsEnvironmentManager.homeDir(context)}")
                    appendLine("异常：${error.javaClass.name}: ${error.message}")
                }
            )
        }

        // 立即关闭子进程的 stdin。
        //
        // 这是后台执行的脚本（ProcessBuilder，无终端）。若不关闭，stdin 是一条
        // 父子之间永不断开的管道：脚本里任何 `read`（交互菜单、sdkmanager 的
        // "Accept? (y/N)"）都既读不到数据、也等不到 EOF，会无限阻塞，
        // 表现为安装卡在某个步骤直到用户手动取消。
        // 关闭后 read 立刻得到 EOF，脚本按既有逻辑走「非交互」分支。
        //
        // 注意：终端路径（TerminalLauncher.launch）不会经过这里，那条路径
        // 由终端自己持有 TTY，用户可以正常输入。
        runCatching { process.outputStream.close() }

        val output = StringBuilder()
        val reader = Thread {
            runCatching {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        output.appendLine(line)
                        onOutput(line)
                    }
                }
            }
        }.apply { isDaemon = true; start() }

        val interrupted = AtomicBoolean(false)
        while (!process.waitFor(200, TimeUnit.MILLISECONDS)) {
            if (isCancelled()) {
                interrupted.set(true)
                process.destroyForcibly()
                break
            }
        }
        reader.join(2_000)

        val exitCode = runCatching { process.exitValue() }.getOrDefault(-1)
        val success = !interrupted.get() && exitCode == 0
        val raw = output.toString()
        val message = when {
            interrupted.get() -> "安装已中断"
            exitCode == 0 -> "安装完成"
            else -> firstErrorLine(raw) ?: "安装失败（退出码 $exitCode）"
        }
        val detail = if (success) "" else buildDiagnostics(
            action = action,
            exitCode = exitCode,
            interrupted = interrupted.get(),
            bash = bash,
            script = script,
            scriptRoot = scripts,
            raw = raw
        )
        return Result(success, exitCode, message, detail)
    }

    /** 取第一条错误行作为结论，避免用户只看到一堆输出。 */
    private fun firstErrorLine(raw: String): String? =
        raw.lineSequence()
            .map(::stripAnsi)
            .map(String::trim)
            .lastOrNull { it.startsWith("xx") || it.contains("失败") || it.startsWith("curl:") }
            ?.takeIf { it.isNotBlank() }
            ?.take(300)

    private fun stripAnsi(value: String): String =
        value.replace(Regex("\\u001B\\[[;\\d]*[a-zA-Z]"), "")

    /**
     * 组装完整诊断信息。
     *
     * 失败时用户需要知道：哪个动作、退出码、bash 与脚本的实际路径、
     * 以及脚本的真实输出（而不是被截断的一句话）。
     */
    private fun buildDiagnostics(
        action: String,
        exitCode: Int,
        interrupted: Boolean,
        bash: File,
        script: File,
        scriptRoot: File,
        raw: String
    ): String = buildString {
        appendLine("动作：$action")
        appendLine("退出码：$exitCode${if (interrupted) "（用户中断）" else ""}")
        appendLine("bash：${bash.absolutePath}（存在=${bash.isFile}，可执行=${bash.canExecute()}）")
        appendLine("脚本：${script.absolutePath}（存在=${script.isFile}）")
        appendLine("脚本目录：${scriptRoot.absolutePath}")
        appendLine("下载目录：${File(scriptRoot.parentFile ?: scriptRoot, ".downloads").absolutePath}")
        if (exitCode == 127) {
            appendLine()
            appendLine("提示：退出码 127 通常表示命令或解释器不存在。")
            appendLine("请确认 ${bash.absolutePath} 存在且可执行；若缺失请重新执行引导初始化。")
        }
        appendLine()
        appendLine("---- 脚本输出（末尾 200 行）----")
        val lines = raw.lineSequence().map(::stripAnsi).toList()
        lines.takeLast(200).forEach { appendLine(it) }
        if (lines.isEmpty()) appendLine("（无任何输出）")
    }

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"

    /** 供外部判断引导工具是否已就绪：包名 -> 对应可执行文件名。 */
    fun bootstrapCommandFor(pkg: String): String = bootstrapCommand(pkg)

    /**
     * 返回仍然缺少的可执行文件名（空表示引导环境已就绪）。
     *
     * 这是唯一的判定入口：安装侧与调用侧共用同一逻辑，
     * 避免“安装器说已就绪、调用方判定未就绪”的自相矛盾。
     */
    fun missingBootstrapCommands(context: Context): List<String> {
        val bin = AcsEnvironmentManager.binDir(context)
        return listOf("bash").plus(BOOTSTRAP_PACKAGES.map(::bootstrapCommand))
            .distinct()
            .filterNot { name -> isCommandReady(File(bin, name)) }
    }

    /**
     * 实际执行一次 bash 自检，确认它能真正跑起来。
     *
     * 只看权限位不够：ELF 依赖的系统 linker 缺失、动态库找不到、
     * 文件被截断时 exec 都会返回 ENOENT，在终端里表现为退出码 127
     * 「No such file or directory」。这里真的起一次进程来验证。
     */
    fun verifyBashRunnable(context: Context): Pair<Boolean, String> {
        val bash = AcsEnvironmentManager.bashExecutable(context)
        if (!bash.isFile) return false to "bash 文件不存在：${bash.absolutePath}"
        if (!bash.canExecute()) return false to "bash 没有执行权限：${bash.absolutePath}"
        return runCatching {
            val env = buildEnvironment(context)
            val process = ProcessBuilder(bash.absolutePath, "-c", "exit 0")
                .redirectErrorStream(true)
                .apply {
                    environment().putAll(env)
                    directory(AcsEnvironmentManager.homeDir(context))
                }
                .start()
            val output = process.inputStream.bufferedReader().readText().trim()
            val finished = process.waitFor(8, java.util.concurrent.TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                false to "bash 自检超时"
            } else {
                val code = process.exitValue()
                if (code == 0) {
                    true to "bash 自检通过"
                } else {
                    false to buildString {
                        appendLine("bash 自检失败，退出码 $code")
                        appendLine("路径：${bash.absolutePath}")
                        if (output.isNotBlank()) appendLine("输出：$output")
                    }
                }
            }
        }.getOrElse { error ->
            false to "bash 启动异常：${error.javaClass.simpleName}: ${error.message}\n路径：${bash.absolutePath}"
        }
    }

    /**
     * 判断单个引导命令是否可用。
     *
     * 不能只看 [File.canExecute]：刚解包的文件在部分 Android 存储后端上
     * 权限位尚未生效，会出现「文件存在却判定缺失」。这里先尝试补执行位再复查。
     */
    private fun isCommandReady(file: File): Boolean {
        if (!file.isFile) return false
        if (file.canExecute()) return true
        runCatching { file.setExecutable(true, false) }
        return file.canExecute()
    }

    private fun bootstrapCommand(pkg: String): String = when (pkg) {
        "coreutils" -> "sha256sum"
        "curl" -> "curl"
        "xz-utils" -> "xz"
        "unzip" -> "unzip"
        "tar" -> "tar"
        "gawk" -> "awk"
        "findutils" -> "find"
        "grep" -> "grep"
        "sed" -> "sed"
        else -> pkg
    }

    private fun commandAvailable(context: Context, command: String): Boolean {
        val bin = File(AcsEnvironmentManager.binDir(context), command)
        return bin.canExecute()
    }

    private fun File.readTextOrNull(): String? = runCatching { readText() }.getOrNull()
}