package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 三个真实故障的回归测试：
 *
 * 1. JDK 装成功了却报「找不到可执行 java」
 *    —— VDS_JAVA_EXE 由 Kotlin 在拉起脚本前注入，那时 lib/jvm 还是空的，
 *       装完后该值已过时。
 * 2. sdkmanager 退出码 126「/usr/bin/env: bad interpreter」
 *    —— Termux 脚本 shebang 是 #!/usr/bin/env sh，Android 没有这个路径。
 * 3. 用户无法自选组件
 *    —— 之前只能全装或由 App 指定单个，缺少菜单。
 */
class EnvironmentInstallRegressionTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val install = File(
        appRoot,
        "src/main/assets/acs-env/scripts/vds-env-install.sh"
    ).readText()
    private val common = File(
        appRoot,
        "src/main/assets/acs-env/scripts/lib/common.sh"
    ).readText()

    // ── 问题 1：JDK 路径 ────────────────────────────────────────────────────

    @Test
    fun jdkResolvesJavaPathAfterExtraction() {
        // 探测逻辑抽到了 vds_resolve_java（install_jdk 与子 shell 复用同一份实现），
        // 因此这里检查「函数存在 + install_jdk 调用它」，而不是把代码钉在 install_jdk 里。
        val resolver = install.substringAfter("vds_resolve_java() {")
            .substringBefore("# ══")
        // 必须自己探测真实路径，不能只信预注入的 VDS_JAVA_EXE。
        assertTrue("探测函数缺少候选路径", resolver.contains("lib/jvm/java-17-openjdk/bin/java"))
        assertTrue("探测函数缺少 openjdk-17 备选", resolver.contains("lib/jvm/openjdk-17/bin/java"))
        // 探测到后要回写，供后续 sdkmanager / gradle 使用。
        assertTrue("未回写 VDS_JAVA_EXE", resolver.contains("VDS_JAVA_EXE=\"\$resolved\""))
        assertTrue("未回写 JAVA_HOME", resolver.contains("JAVA_HOME=\"\$VDS_JAVA_HOME\""))

        val jdk = install.substringAfter("install_jdk() {")
            .substringBefore("# ══")
        assertTrue("install_jdk 未调用 vds_resolve_java", jdk.contains("vds_resolve_java"))
        // 不能再用旧的直接判断写法。
        assertFalse(jdk.contains("vds_fail \"JDK 安装后仍找不到可执行 java：\$VDS_JAVA_EXE\""))
    }

    @Test
    fun javaHomeDirChecksActualExecutable() {
        val manager = File(
            appRoot,
            "src/main/kotlin/com/zfsn/visiodroidstudio/AcsEnvironmentManager.kt"
        ).readText()
        val fn = manager.substringAfter("fun javaHomeDir(")
            .substringBefore("fun javaExecutable(")
        // 按 bin/java 是否真的存在来判断，而不是只看目录名。
        assertTrue(fn.contains("bin/java"))
        assertTrue(fn.contains("isFile"))
        assertTrue(fn.contains("openjdk-17"))
    }

    @Test
    fun jdkBinariesGetExecutableBit() {
        // java 位于 lib/jvm/<版本>/bin/，只处理顶层 bin 会导致它不可执行。
        val fn = common.substringAfter("vds_fix_exec_bits() {")
            .substringBefore("vds_have() {")
        assertTrue(fn.contains("libexec"))
        // 必须递归找到所有 bin 目录，而不只是 "$root/bin"。
        assertTrue(fn.contains("-name bin"))
    }

    // ── 问题 2：sdkmanager 的 /usr/bin/env ──────────────────────────────────

    @Test
    fun sdkManagerIsRunThroughBash() {
        val sdk = install.substringAfter("install_sdk() {")
            .substringBefore("install_gradle() {")
        // 关键：不能直接执行 "$sdkmanager"（shebang 是 /usr/bin/env）。
        assertTrue(sdk.contains("\"\$VDS_BASH\" \"\$sdkmanager\""))
        assertFalse(
            "不得直接执行 sdkmanager",
            Regex("(?m)^\\s+\"\\\$sdkmanager\"\\s").containsMatchIn(sdk)
        )        // 依赖的环境变量要显式给出。
        assertTrue(sdk.contains("JAVA_HOME=\"\$VDS_JAVA_HOME\""))
        assertTrue(sdk.contains("ANDROID_USER_HOME"))
        assertTrue(sdk.contains("PATH=\"\$VDS_JAVA_HOME/bin"))
    }

    @Test
    fun bashPathIsDiscoveredWhenNotInjected() {
        assertTrue(install.contains("VDS_BASH"))
        assertTrue(install.contains("\$VDS_PREFIX/bin/bash"))
        assertTrue(install.contains("command -v bash"))
        assertTrue(install.contains("export VDS_BASH"))
    }

    @Test
    fun exit126And127GetActionableHints() {
        val sdk = install.substringAfter("install_sdk() {")
            .substringBefore("install_gradle() {")
        assertTrue(sdk.contains("126)"))
        assertTrue(sdk.contains("127)"))
        assertTrue(sdk.contains("usr/bin/env"))
    }

    // ── 问题 3：自选组件菜单 ────────────────────────────────────────────────

    @Test
    fun menuListsEveryComponent() {
        val menu = install.substringAfter("vds_show_menu() {")
            .substringBefore("vds_run_choice() {")
        // 1=全装，2~6 单装，0=退出
        assertTrue(menu.contains("1)"))
        assertTrue(menu.contains("6)"))
        assertTrue(menu.contains("0)"))
        assertTrue(menu.contains("JDK"))
        assertTrue(menu.contains("SDK"))
        assertTrue(menu.contains("Gradle"))
        assertTrue(menu.contains("Node"))
        assertTrue(menu.contains("PHP"))
        assertTrue(menu.contains("全部安装"))
    }

    @Test
    fun menuLoopsSoUserCanInstallMore() {
        val body = install.substringAfter("    menu)")
            .substringBefore("    *)")
        // 装完一项后必须回到菜单，而不是直接退出。
        assertTrue(body.contains("while true"))
        assertTrue(body.contains("vds_show_menu"))
        assertTrue(body.contains("vds_run_choice"))
        assertTrue(body.contains("read -r"))
        // 输入 0 才退出
        assertTrue(install.contains("0) return 1"))
    }

    @Test
    fun eachChoiceInstallsOnlyWhatWasSelected() {
        val fn = install.substringAfter("vds_run_choice() {")
            .substringBefore("vds_install_stages() {")
        // 数字键必须映射到单个阶段，不能全都触发全装。
        assertTrue(fn.contains("install_jdk"))
        assertTrue(fn.contains("install_sdk"))
        assertTrue(fn.contains("install_gradle"))
        assertTrue(fn.contains("install_node"))
        assertTrue(fn.contains("install_php"))
        // 选项 1 走批量安装，其余选项只装一个组件。
        // 不写死组件总数，避免以后增删组件时误报。
        assertTrue(Regex("""1\) vds_progress_setup \d+; vds_install_stages""").containsMatchIn(fn))
        assertTrue(fn.contains("2) vds_progress_setup 1; install_jdk"))
    }

    @Test
    fun defaultActionOpensMenu() {
        assertTrue(install.contains("ACTION=\"\${1:-menu}\""))
    }

    @Test
    fun appLaunchesMenuByDefault() {
        val launcher = File(
            appRoot,
            "src/main/kotlin/com/zfsn/visiodroidstudio/TerminalInstallLauncher.kt"
        ).readText()
        assertTrue(launcher.contains("MENU(\"menu\""))
        val screen = File(
            appRoot,
            "src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt"
        ).readText()
        // 主按钮应打开菜单，而不是直接全装。
        assertTrue(screen.contains("launchTerminalInstall(TerminalInstallLauncher.Target.MENU)"))
    }
}
