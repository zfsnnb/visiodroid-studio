package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SDK 安装必须真的装成。
 *
 * 真实故障（用户反馈）：菜单选 1 全部安装，终端一路无报错，但 App 仍报
 *   Platform Tools 缺失 / Android 36 android.jar 缺失 / Build Tools 36 缺失
 * 三个根因：
 *   1. sdkmanager 的 stdin 接到 /dev/null。它靠交互式 y/N 确认许可证，
 *      读到 EOF 后按默认 N 处理，退出码仍是 0，实际一个包都没装。
 *   2. JDK 未就绪时 `return 0` 静默跳过，终端看起来「成功」。
 *   3. 退出码 0 就当成功，没有按 App 的判定口径核对产物。
 */
class SdkInstallContractTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val install = File(appRoot, "src/main/assets/acs-env/scripts/vds-env-install.sh").readText()

    private fun sdkFn(): String =
        install.substringAfter("install_sdk() {").substringBefore("install_gradle() {")

    @Test
    fun sdkManagerIsNotFedDevNull() {
        val fn = sdkFn()
        // stdin 绝不能被接到 /dev/null：许可提示读到 EOF 会按 N 处理，
        // 包全部跳过且退出码仍为 0。这是历史上「无报错却仍缺失」的直接原因。
        assertFalse(
            "sdkmanager 不得把 stdin 接到 /dev/null",
            fn.contains("< /dev/null")
        )
    }

    @Test
    fun licensesArePreWrittenSoNoInputIsNeeded() {
        val fn = sdkFn()
        // 方案：安装前把许可摘要写进 $sdk_root/licenses，sdkmanager 全程零提示。
        // 用户安装本 App 并使用内置 SDK 即表示接受 Google 许可协议，与
        // Android Studio 首次启动自动接受一致，因此不需要任何手动输入。
        assertTrue("必须预写许可文件", fn.contains("sdk_write_licenses"))
        assertTrue("许可必须写到 \$sdk_root/licenses", fn.contains("\$sdk_root/licenses"))
        // 8 份许可要一次性写全，否则换版本或加组件时会再次提问。
        assertTrue("必须写 android-sdk-license", fn.contains("android-sdk-license"))
        assertTrue("必须写 preview 许可", fn.contains("android-sdk-preview-license"))
        assertTrue("必须写 googletv 许可", fn.contains("android-googletv-license"))
        assertTrue("必须写 arm-dbt 许可", fn.contains("android-sdk-arm-dbt-license"))
        // 再也不要出现交互应答逻辑
        assertFalse("不得自动灌 y", fn.contains("yes_input") || fn.contains("vds-sdkmanager-yes.txt"))
        assertFalse("不得把 stdin 接到 /dev/null", fn.contains("< /dev/null"))
    }

    @Test
    fun noLicensesSubcommandIsInvoked() {
        val fn = sdkFn()
        // --licenses 子命令会逐条交互询问 "Accept? (y/N)"。
        // 许可已预写，安装阶段不会再问，所以这一步必须删掉：
        // 留着它只会带来「无终端时等不到输入而挂死」的风险。
        //
        // 注意：不能用 fn.contains("--licenses") —— 注释里解释「为什么不再调用」
        // 也会包含这个词，导致断言误报（这里踩过）。只匹配真正的命令调用。
        val codeOnly = fn.lineSequence()
            .map { line ->
                val t = line.trim()
                if (t.startsWith("#")) "" else line.substringBefore(" #")
            }
            .joinToString("\n")
        assertFalse(
            "不得再调用 --licenses：它会触发交互询问，与免交互方案冲突",
            Regex("""sdk_run[^\n]*--licenses""").containsMatchIn(codeOnly)
        )
        // 也不该再出现任何依赖终端的判断，两套逻辑已合并为一套
        assertFalse("不应再有 [ -t 0 ] 分叉", codeOnly.contains("[ -t 0 ]"))
    }

    @Test
    fun licensesAreNotWrittenToUserHome() {
        val fn = sdkFn()
        // 实测：放 ANDROID_USER_HOME/licenses 不生效，仍会提示并静默跳过所有包。
        assertFalse(
            "不应往 VDS_HOME/.android/licenses 写许可，该位置不生效",
            fn.contains(".android/licenses/")
        )
    }

    @Test
    fun singleActionBranchPropagatesFailure() {
        // 单组件分支若丢弃 install_ 后接动作名的返回码，install_sdk 明明失败，
        // 终端仍会打印「✓ 安装完成」并以 0 退出——正是「无报错却仍缺失」。
        val branch = install.substringAfter("jdk|sdk|ndk|cmake|gradle|node|php)")
            .substringBefore(";;")
        assertTrue("单组件分支必须判断 install_ 的结果", branch.contains("if install_\$ACTION"))
        assertTrue("失败时必须以非零码退出", branch.contains("exit 1"))
    }

    @Test
    fun sdkInstallWritesLicensesBeforeInstalling() {
        val fn = sdkFn()
        // 许可必须在安装之前写好，否则安装阶段会因「许可未接受」静默跳过所有包。
        val writeAt = fn.indexOf("sdk_write_licenses")
        val installAt = fn.indexOf("platforms;android-36")
        assertTrue("必须先调用 sdk_write_licenses", writeAt >= 0)
        assertTrue("必须真的发起安装", installAt >= 0)
        assertTrue("许可预写必须早于安装", writeAt < installAt)
    }

    @Test
    fun sdkInstallRequiresJdkAndDoesNotSilentlySkip() {
        val fn = sdkFn()
        // JDK 未就绪必须显式失败，而不是 return 0 假装成功。
        assertFalse(
            "JDK 未就绪时不能静默返回成功，否则用户看到「安装完成」但组件仍缺失",
            fn.contains("跳过 SDK 组件下载")
        )
        assertTrue("必须重新解析 JDK（App 注入的路径可能已过时）", fn.contains("vds_resolve_java"))
        assertTrue("JDK 缺失时应返回失败", fn.contains("JDK 未就绪，无法安装 SDK 组件"))
    }

    @Test
    fun sdkInstallVerifiesArtifactsRatherThanTrustingExitCode() {
        val fn = sdkFn()
        // 退出码 0 不等于装好，必须按 App 的口径核对三个产物。
        assertTrue("必须核对 platform-tools", fn.contains("platform-tools"))
        assertTrue("必须核对 android.jar", fn.contains("platforms/android-36/android.jar"))
        assertTrue("必须核对 build-tools", fn.contains("build-tools/36.0.0"))
        assertTrue("产物缺失时必须报错", fn.contains("SDK 组件仍然缺失"))
    }

    @Test
    fun sdkRepositoriesCfgPointsAtRealRepositoryUrl() {
        val fn = sdkFn()
        // src00=android 会被当成包名，实际仍回落官方源。
        assertTrue("必须写入完整的 repository2-1.xml 地址", fn.contains("repository2-1.xml"))
        assertTrue("必须按线路选择镜像", fn.contains("sdk_repo_url"))
    }

    @Test
    fun emptyInputNeverReinstallsEverything() {
        // 空回车 = 退出。若解释成「全部安装」，每次回车都会重跑整轮，
        // 表现为「装完又循环装几遍」。
        assertFalse(
            "空回车不得解释为全部安装：会导致装完后无限重装",
            install.contains("&& choice=1")
        )
        assertTrue("空回车应退出菜单", install.contains("未输入选项，退出安装菜单"))
    }

    @Test
    fun allActionExitsNonZeroWhenAnyStageFails() {
        // 有阶段失败却以 0 退出，App 会误判为安装成功。
        val all = install.substringAfter("    all)")
            .substringBefore("    menu)")
        assertTrue("所有阶段成功才打印完成", all.contains("vds_run_finished"))
        assertTrue("有阶段失败必须非零退出", all.contains("exit 1"))
    }
}
