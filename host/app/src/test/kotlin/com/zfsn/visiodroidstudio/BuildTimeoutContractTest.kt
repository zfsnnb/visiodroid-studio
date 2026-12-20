package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 构建与 SDK 安装都必须能在卡死时自行退出。
 *
 * 真实痛点：打包或安装一旦卡住，界面一直显示进度，用户只能杀进程，
 * 且无法判断卡在哪一步。这里锁住两条约定：
 *   1. ApkBuilder 每个阶段都有看门狗，超时报出阶段名。
 *   2. sdkmanager 不再裸 waitFor()，长时间无输出即判定卡死。
 */
class BuildTimeoutContractTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    private val apkBuilder = File(
        appRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/ApkBuilder.kt"
    ).readText()

    private val acsInstaller = File(
        appRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/AcsSelfHostedEnvironmentInstaller.kt"
    ).readText()

    /** 剥掉注释，避免把说明文字当成代码判定（此前多次踩过）。 */
    private fun codeOf(src: String): String = src.lineSequence()
        .map { line ->
            val t = line.trim()
            when {
                t.startsWith("//") || t.startsWith("*") || t.startsWith("/*") -> ""
                else -> line.substringBefore(" //")
            }
        }
        .joinToString("\n")

    @Test
    fun everyBuildStageIsGuardedByWatchdog() {
        val code = codeOf(apkBuilder)
        // 每个 progressCallback 阶段之前都应有 watchdog.enter(...)，
        // 否则该阶段卡住时无法定位，也无法触发超时。
        val stages = Regex("""progressCallback\?\.invoke\("([^"]+)"\s*,\s*(\d+)\)""")
            .findAll(code)
            .map { it.groupValues[1] to it.groupValues[2].toInt() }
            .filter { it.second < 100 }   // 最后一档是完成提示，无后续工作
            .toList()

        assertTrue("应能识别出构建阶段", stages.size >= 8)
        stages.forEach { (label, _) ->
            // 阶段中文名与 watchdog.enter 的参数去掉了「正在」「…」，
            // 只要该阶段附近存在 enter 调用即认为已接入。
            val idx = code.indexOf("progressCallback?.invoke(\"$label\"")
            val before = code.substring((idx - 200).coerceAtLeast(0), idx)
            assertTrue(
                "阶段「$label」缺少 watchdog.enter 保护",
                before.contains("watchdog.enter(")
            )
        }
    }

    @Test
    fun buildTimeoutErrorCarriesStageNameAndAdvice() {
        val code = codeOf(apkBuilder)
        assertTrue("必须定义阶段超时异常", code.contains("class BuildStageTimeoutException"))
        assertTrue("超时消息必须含阶段名", code.contains("构建在「"))
        assertTrue("超时消息必须给出处理建议", code.contains("常见原因"))
        // 超时必须单独分支处理，否则会被通用 catch 拼成类名+堆栈，重点被淹没。
        assertTrue(
            "超时异常必须有独立 catch 分支",
            code.contains("catch (e: BuildStageTimeoutException)")
        )
        // 必须仍能与用户主动取消区分开
        assertTrue("必须保留取消异常", code.contains("class BuildCancelledException"))
    }

    @Test
    fun sdkManagerWaitIsNotUnbounded() {
        val code = codeOf(acsInstaller)
        val fn = code.substringAfter("private fun runSdkManagerStage(")
            .substringBefore("private fun ensureAndroidPlatform36(")

        // 裸 waitFor() 在子进程卡住时永不返回，必须换成带超时的轮询。
        assertFalse(
            "runSdkManagerStage 不得使用无超时的 waitFor()",
            Regex("""process\.waitFor\(\s*\)""").containsMatchIn(fn)
        )
        assertTrue(
            "必须使用带超时的 waitFor",
            fn.contains("process.waitFor(SDKMANAGER_POLL_INTERVAL_MS")
        )
        assertTrue("必须检测无输出时长", fn.contains("lastOutputAt"))
        assertTrue("卡死时必须强制回收子进程", fn.contains("destroyForcibly"))
        assertTrue("卡死消息必须说明阶段", fn.contains("阶段已"))
        assertTrue("卡死消息必须给出处理建议", fn.contains("常见原因与处理"))
    }

    @Test
    fun sdkManagerStallTimeoutIsNotATotalLimit() {
        // 关键设计：只在「完全没有输出」时判定卡死，不限制总时长。
        // 若改成总时长限制，慢速网络下正常的大包下载会被误杀。
        val code = codeOf(acsInstaller)
        val fn = code.substringAfter("private fun runSdkManagerStage(")
            .substringBefore("private fun ensureAndroidPlatform36(")
        assertTrue("必须记录最后输出时间", fn.contains("lastOutputAt.set(System.currentTimeMillis())"))
        // 超时阈值应当足够大，避免正常安装被误判
        val m = Regex("""SDKMANAGER_STALL_TIMEOUT_MS\s*=\s*(\d+)\s*\*\s*60\s*\*\s*1000L""")
            .find(code)
        assertTrue("应定义无输出阈值", m != null)
        val minutes = m!!.groupValues[1].toInt()
        assertTrue("无输出阈值不应小于 5 分钟（当前 $minutes）", minutes >= 5)
    }
}
