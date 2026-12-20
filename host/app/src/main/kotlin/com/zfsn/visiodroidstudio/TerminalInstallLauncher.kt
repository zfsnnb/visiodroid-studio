package com.zfsn.visiodroidstudio

import android.app.Activity
import android.content.Context
import android.widget.Toast
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.rk.TerminalLauncher
import com.rk.VdsTerminalAdapter

/**
 * 统一的「在终端中安装」入口。
 *
 * 所有安装动作（JDK/SDK/Gradle/Node/PHP）都通过它拉起一个真实终端页面，
 * 安装脚本直接在终端会话中执行，用户看到的是完整、正式的命令行安装过程。
 *
 * 为什么不复用 App 内日志：终端会话是 Android(bionic) 环境，脚本能直接执行
 * Termux 工具链，并且输出不经二次加工，进度与错误都保持原样。
 */
object TerminalInstallLauncher {

    enum class Target(val action: String, val title: String) {
        MENU("menu", "选择要安装的组件"),
        ALL("all", "完整构建环境"),
        JDK("jdk", "JDK 17"),
        SDK("sdk", "Android SDK"),
        GRADLE("gradle", "Gradle"),
        NODE("node", "Node.js runtime"),
        PHP("php", "PHP runtime")
    }

    /**
     * 打开终端并开始安装。
     *
     * 若内置 bash 或引导工具尚未就绪，会先由 Kotlin 安装器补齐（这一步不能
     * 放进终端：终端脚本本身就是用 bash 跑的，空环境下会直接 127）。
     *
     * @return true 表示已成功拉起终端；false 表示需要先安装终端或环境不可用。
     */
    /** 引导环境是否已就绪（bash + 下载解包工具齐全）。与安装侧共用同一判定。 */
    fun isBootstrapReady(context: Context): Boolean =
        ScriptEnvironmentInstaller.missingBootstrapCommands(context).isEmpty()

    /**
     * 引导初始化互斥锁。
     *
     * 必须在协程层面串行化：`AcsSelfHostedEnvironmentInstaller` 内部用的是
     * 原子布尔锁，抢不到会立刻返回失败。用户快速连点、或弹窗关闭后重新触发时，
     * 第二个调用必然撞锁并弹出「已有安装任务正在运行」——这正是之前报错的来源。
     *
     * 这里用 Mutex 让第二个调用**排队等待**而不是直接失败；拿到锁后再判断一次
     * 环境是否已经就绪，就绪则直接成功返回，避免重复安装。
     */
    private val bootstrapMutex = Mutex()

    /**
     * 初始化引导环境。耗时约 1 分钟，必须在后台线程调用。
     * 只装 bash 与下载/解包工具，不装 JDK/SDK 等业务组件。
     *
     * 该函数可安全并发调用：内部串行化，重复调用会复用第一次的结果。
     */
    suspend fun prepareBootstrap(
        context: Context,
        onProgress: (String) -> Unit = {}
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (isBootstrapReady(appContext)) return@withContext Result.success(Unit)

        bootstrapMutex.withLock {
            // 排队期间可能已被上一次调用装好，再判一次，避免重复安装。
            if (isBootstrapReady(appContext)) return@withLock Result.success(Unit)

            val outcome = runCatching {
                AcsSelfHostedEnvironmentInstaller.ensureBootstrapEnvironment(appContext, onProgress)
            }

            val missing = ScriptEnvironmentInstaller.missingBootstrapCommands(appContext)
            if (missing.isEmpty()) {
                return@withLock Result.success(Unit)
            }

            // 走到这里说明确实没装成。失败原因要区分三种情况，
            // 不能把「已就绪」之类的成功文案当成错误抛给用户。
            val failure = outcome.exceptionOrNull()
            val installerMessage = outcome.getOrNull()?.message
            Result.failure(
                BootstrapException(
                    summary = when {
                        installerMessage != null && installerMessage.contains("已有安装任务正在运行") ->
                            "另一个安装任务仍在占用安装器"
                        installerMessage != null -> "引导工具安装未完成"
                        else -> "引导环境准备异常：${failure?.javaClass?.simpleName ?: "未知错误"}"
                    },
                    detail = buildString {
                        appendLine("缺少的可执行文件：${missing.joinToString()}")
                        appendLine()
                        if (installerMessage != null) {
                            appendLine("安装器返回：$installerMessage")
                        }
                        if (failure != null) {
                            appendLine("异常类型：${failure.javaClass.name}")
                            appendLine("异常消息：${failure.message}")
                        }
                        val bin = AcsEnvironmentManager.binDir(appContext)
                        appendLine()
                        appendLine("bin 目录：${bin.absolutePath}（存在=${bin.isDirectory}）")
                        val entries = bin.listFiles()?.map { it.name }?.sorted().orEmpty()
                        appendLine("现有条目（前 40 个）：")
                        if (entries.isEmpty()) appendLine("  （空）") else entries.take(40).forEach { appendLine("  $it") }
                        if (failure != null) {
                            appendLine()
                            appendLine("---- 异常堆栈 ----")
                            failure.stackTraceToString().lineSequence().take(30).forEach { appendLine(it) }
                        }
                    }
                )
            )
        }
    }

    /** 引导失败时携带可直接展示给用户的完整诊断。 */
    class BootstrapException(
        val summary: String,
        val detail: String,
        cause: Throwable? = null
    ) : IllegalStateException(summary, cause)

    /** 拉起终端安装的结果。区分「终端缺失」与「其他失败」，避免误导用户。 */
    sealed interface InstallOutcome {
        data object Launched : InstallOutcome
        data class TerminalRequired(val message: String) : InstallOutcome
        data class Failed(val title: String, val detail: String) : InstallOutcome
    }

    /**
     * 拉起终端执行安装。调用前必须已通过 [prepareBootstrap]。
     */
    fun install(context: Context, target: Target): InstallOutcome {
        val activity = context as? Activity
            ?: VdsTerminalAdapter.currentActivity()
            ?: return InstallOutcome.Failed(
                "无法打开终端",
                "拿不到当前 Activity，终端页面无法启动。请返回上一页后重试。\n目标动作：${target.action}"
            )

        val terminalReady = runCatching { com.rk.exec.isTerminalInstalled() }.getOrDefault(false)
        if (!terminalReady) {
            return InstallOutcome.TerminalRequired("请先安装终端环境，再安装编译环境")
        }

        // 与 prepareBootstrap 使用同一判定，保证两处结论一致。
        // 刚引导结束时新写入的可执行文件可能还未刷新权限/可见性，
        // 短时间内重试几次，避免成功引导后被误判为「未就绪」。
        var missing = ScriptEnvironmentInstaller.missingBootstrapCommands(context)
        var waited = 0L
        while (missing.isNotEmpty() && waited < 3000L) {
            Thread.sleep(250L)
            waited += 250L
            missing = ScriptEnvironmentInstaller.missingBootstrapCommands(context)
        }
        if (missing.isNotEmpty()) {
            val bin = AcsEnvironmentManager.binDir(context)
            return InstallOutcome.Failed(
                "引导环境未就绪",
                buildString {
                    appendLine("目标动作：${target.action}")
                    appendLine("缺少可执行文件：${missing.joinToString()}")
                    appendLine("bin：${bin.absolutePath}")
                    val entries = bin.listFiles()?.map { it.name }?.sorted().orEmpty()
                    appendLine("现有条目（前 40 个）：")
                    if (entries.isEmpty()) appendLine("  （空）") else entries.take(40).forEach { appendLine("  $it") }
                    appendLine()
                    appendLine("建议：先点击「初始化引导环境」。")
                }
            )
        }

        val bash = AcsEnvironmentManager.bashExecutable(context)
        if (!bash.canExecute()) {
            return InstallOutcome.Failed(
                "内置 bash 不可执行",
                buildString {
                    appendLine("目标动作：${target.action}")
                    appendLine("bash：${bash.absolutePath}")
                    appendLine("存在：${bash.isFile}，可执行：${bash.canExecute()}")
                    appendLine()
                    appendLine("建议：重新安装终端环境。")
                }
            )
        }

        // 拉起终端前真正跑一次 bash。终端里 127「No such file or directory」
        // 的本质是 exec 失败，光看权限位发现不了，必须先自检。
        val (bashOk, bashDetail) = ScriptEnvironmentInstaller.verifyBashRunnable(context)
        if (!bashOk) {
            val prefix = AcsEnvironmentManager.prefixDir(context)
            return InstallOutcome.Failed(
                "内置 bash 无法启动",
                buildString {
                    appendLine("目标动作：${target.action}")
                    appendLine(bashDetail)
                    appendLine()
                    appendLine("prefix：${prefix.absolutePath}")
                    appendLine("lib：${AcsEnvironmentManager.prefixDir(context)}/lib")
                    appendLine("TMPDIR：${AcsEnvironmentManager.tmpDir(context).absolutePath}")
                    appendLine()
                    appendLine("常见原因：")
                    appendLine("  1. 引导工具解包不完整，bash 依赖的动态库缺失")
                    appendLine("  2. 系统 linker 不可用，或文件被截断")
                    appendLine("  3. 安装过程被中断后残留了半个文件")
                    appendLine("建议：在编译环境页执行「环境残留清理」后重新初始化引导环境。")
                }
            )
        }

        val exe: String
        val args: Array<String>
        val env: Array<String>
        try {
            val command = ScriptEnvironmentInstaller.terminalCommand(context, target.action)
            exe = command.component1()
            args = command.component2()
            env = command.component3()
        } catch (error: Exception) {
            return InstallOutcome.Failed(
                "准备安装脚本失败",
                buildString {
                    appendLine("目标动作：${target.action}")
                    appendLine("异常：${error.javaClass.name}: ${error.message}")
                    error.stackTraceToString().lineSequence().take(20).forEach { appendLine(it) }
                }
            )
        }

        // sandbox = false：直接在 Android 侧执行 Termux bash，
        // 这样才能运行 bionic 工具链（proot 内无法执行 Android 二进制）。
        val launched = runCatching {
            TerminalLauncher.launch(
                activity = activity,
                sandbox = false,
                exe = exe,
                args = args,
                id = "vds-install-${target.action}",
                terminatePreviousSession = false,
                workingDir = AcsEnvironmentManager.homeDir(context).absolutePath,
                env = env
            )
        }.getOrElse { error ->
            return InstallOutcome.Failed(
                "终端启动异常",
                buildString {
                    appendLine("目标动作：${target.action}")
                    appendLine("exe：$exe")
                    appendLine("args：${args.joinToString(" ")}")
                    appendLine("异常：${error.javaClass.name}: ${error.message}")
                    error.stackTraceToString().lineSequence().take(20).forEach { appendLine(it) }
                }
            )
        }
        if (!launched) {
            return InstallOutcome.Failed(
                "终端组件未就绪",
                buildString {
                    appendLine("目标动作：${target.action}")
                    appendLine("exe：$exe")
                    appendLine("args：${args.joinToString(" ")}")
                    appendLine("工作目录：${AcsEnvironmentManager.homeDir(context).absolutePath}")
                    appendLine()
                    appendLine("TerminalLauncher.launch 返回 false，通常是终端服务未连接。请重试或重启应用。")
                }
            )
        }
        return InstallOutcome.Launched
    }
}