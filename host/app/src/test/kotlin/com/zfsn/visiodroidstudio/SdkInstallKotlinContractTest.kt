package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kotlin 侧 Android SDK 安装（AcsSelfHostedEnvironmentInstaller）必须真正装成。
 *
 * 真实故障（用户反馈）：流程显示完成，但 App 报
 *   Android SDK Platform 36 缺失 / Build Tools 36 缺失
 *   Android SDK: 缺失 (.../build-env/home/android-sdk)
 *
 * 三个根因：
 *   1. 应答 20 个 "y" 后立刻关闭 stdin。platform-tools + android-36 + build-tools
 *      连同依赖与许可提示远超 20 次交互，第 21 次读到 EOF 按默认 N 处理，
 *      包被静默跳过，而 sdkmanager 退出码仍是 0。
 *   2. 先安装、后写许可文件。顺序反了，sdkmanager 只能依赖交互式确认。
 *   3. 脚本阶段失败回退到内置安装器，回退也失败时只打印一行日志，
 *      流程继续往下走，最终只表现为「SDK 缺失」而没有任何可操作线索。
 */
class SdkInstallKotlinContractTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val src = File(
        appRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/AcsSelfHostedEnvironmentInstaller.kt"
    ).readText()

    private fun installFn(): String =
        src.substringAfter("private fun installSdkPackagesIfPossible(")
            .substringBefore("private fun ensureAndroidPlatform36(")

    private fun stageFn(): String =
        src.substringAfter("private fun runSdkManagerStage(")
            .substringBefore("private fun ensureAndroidPlatform36(")

    @Test
    fun stdinIsNeverAnsweredOnUsersBehalf() {
        val fn = stageFn()
        // 实测结论：许可文件预写到 $sdk_root/licenses 后，sdkmanager 不再提示
        // "Accept? (y/N)"，直接安装。因此后台路径不需要、也不应该代为回答：
        // 真的遇到提示说明许可文件没生效，应让产物核对报错，而不是悄悄灌 y。
        assertFalse(
            "不得向 sdkmanager 的 stdin 写 y 代用户同意许可",
            Regex("""out\.write\(\s*line\s*\)""").containsMatchIn(fn)
        )
        assertFalse("不得创建代答线程", fn.contains("val writer = Thread"))
        assertFalse("不得写入 y\\n 应答", fn.contains("y\\n\".toByteArray"))
    }

    @Test
    fun stdinIsAlwaysClosedSoChildCannotBlockForever() {
        val fn = stageFn()
        // 不 close 就没有 EOF。后台路径没有终端可输入，sdkmanager 一旦进入
        // 交互提示就会无限等待，process.waitFor() 永不返回，安装直接挂死。
        val closeAt = fn.indexOf("process.outputStream.close()")
        assertTrue(
            "必须显式关闭子进程 stdin，让它能读到 EOF",
            closeAt >= 0
        )
        // 关闭动作必须发生在真正的等待调用之前。
        // 注意：不能用 indexOf("process.waitFor()")——注释里也出现过这个词，
        // 会先匹配到注释，导致判断失真（这条断言自己踩过这个坑）。
        // 这里只在剥掉注释后的代码里找调用。
        val codeOnly = fn.lineSequence()
            .map { line ->
                val t = line.trim()
                when {
                    t.startsWith("//") || t.startsWith("*") || t.startsWith("/*") -> ""
                    else -> line.substringBefore("//")
                }
            }
            .joinToString("\n")
        val closeInCode = codeOnly.indexOf("process.outputStream.close()")
        // 等待方式已从裸 waitFor() 改为带超时的轮询 waitFor(timeout)，
        // 所以这里只要求「存在等待进程结束的调用」，不再锁定无参形式。
        val waitInCode = Regex("""process\.waitFor\(""")
            .find(codeOnly)?.range?.first ?: -1
        assertTrue("代码中必须等待进程结束", waitInCode >= 0)
        assertTrue("关闭 stdin 必须早于等待进程结束", closeInCode in 0 until waitInCode)
    }

    @Test
    fun scriptRunnerAlsoClosesStdin() {
        // 后台安装脚本走 ScriptEnvironmentInstaller.run（ProcessBuilder，无终端）。
        // 它的 stdin 同样必须关闭，否则脚本里的 read 会无限阻塞。
        val runner = File(
            appRoot,
            "src/main/kotlin/com/zfsn/visiodroidstudio/ScriptEnvironmentInstaller.kt"
        ).readText()
        assertTrue(
            "后台脚本执行器必须关闭子进程 stdin",
            runner.contains("process.outputStream.close()")
        )
    }

    @Test
    fun licensesAreWrittenBeforeInstallingPackages() {
        val fn = installFn()
        val licensesAt = fn.indexOf("ensureAndroidSdkLicenses")
        val installAt = fn.indexOf("args = required")
        assertTrue("安装函数内必须先写许可文件", licensesAt >= 0)
        assertTrue("必须真的发起安装", installAt >= 0)
        assertTrue("许可必须在安装之前写入", licensesAt < installAt)
    }

    @Test
    fun licensesStageIsRemovedEntirely() {
        val fn = installFn()
        // --licenses 子命令会逐条交互询问 "Accept? (y/N)"。
        // 许可已由 ensureAndroidSdkLicenses 写全，安装阶段不会再问，
        // 因此这一步必须删掉：留着只会带来「无终端时等不到输入而挂死」。
        assertFalse(
            "不得再执行 --licenses：与免交互方案冲突，且可能挂死",
            fn.contains("\"--licenses\"")
        )
        assertFalse("不得再有「接受许可」阶段", fn.contains("接受 Android SDK 许可"))
    }

    @Test
    fun installVerifiesArtifactsInsteadOfTrustingExitCode() {
        val fn = installFn()
        assertTrue("必须按 App 口径核对产物", fn.contains("sdkMissingArtifacts(sdkDir)"))
        assertTrue("产物缺失必须抛错而不是继续", fn.contains("Android SDK 组件仍然缺失"))
        val check = src.substringAfter("private fun sdkMissingArtifacts(")
            .substringBefore("private fun runSdkManagerStage(")
        assertTrue("必须核对 platform-tools", check.contains("platform-tools"))
        assertTrue("必须核对 android.jar", check.contains("platforms/android-36/android.jar"))
        assertTrue("必须核对 build-tools", check.contains("build-tools/36.0.0"))
    }

    @Test
    fun missingJdkOrSdkManagerIsAnErrorNotSilentSkip() {
        val fn = installFn()
        assertFalse(
            "JDK 缺失不能静默 return，否则上层误判为成功",
            fn.contains("JDK 未就绪，跳过 Android SDK packages 安装。")
        )
        assertFalse(
            "sdkmanager 缺失不能静默 return",
            fn.contains("sdkmanager 未就绪，跳过 Android SDK packages 安装。")
        )
        assertTrue("必须以异常暴露", fn.contains("IllegalStateException"))
    }

    @Test
    fun outputIsDrainedOnSeparateThread() {
        val fn = stageFn()
        // 主线程读输出会让子进程写满管道后阻塞，进而死锁。
        assertTrue("必须在独立线程排空输出", fn.contains("val reader = Thread"))
        assertTrue("必须 join 等待输出读完", fn.contains("reader.join"))
    }

    @Test
    fun processIsReclaimedOnFailurePath() {
        val fn = stageFn()
        // 异常路径上跑残留的 sdkmanager 会锁住 SDK 目录，下次安装读到半成品。
        assertTrue("异常时必须强制回收子进程", fn.contains("destroyForcibly"))
    }

    @Test
    fun scriptFallbackFailurePropagates() {
        val stage = src.substringAfter("private fun runScriptStage(")
            .substringBefore("private fun installJdk(")
        assertTrue(
            "回退也失败时必须向上抛出，不能只打印日志后继续",
            stage.contains("throw IllegalStateException")
        )
    }
}
