package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NDK / CMake 安装回归测试。
 *
 * 背景：安装流程从 Kotlin 原生实现迁移到终端脚本时，只迁移了 5 个组件，
 * 漏掉 NDK 和 CMake，导致 UI 一直显示「缺失」却没有安装入口。
 *
 * 关键约束：
 *   - 不能用 sdkmanager：官方仓库里的 NDK/CMake 是 linux-x86_64 宿主工具，
 *     arm64 安卓无法执行，必须用 ACS 按设备 ABI 编译的原生包。
 *   - NDK 真实入口是 build/ndk-build，根目录需要生成启动器。
 *   - source.properties 的 Pkg.Revision 必须严格等于目录名。
 */
class NativeToolchainInstallTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val install = File(
        appRoot,
        "src/main/assets/acs-env/scripts/vds-env-install.sh"
    ).readText()
    private val manager = File(
        appRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/AcsEnvironmentManager.kt"
    ).readText()

    // ── 版本号必须与 ACS 清单一致 ───────────────────────────────────────────

    @Test
    fun ndkVersionMatchesAcsManifest() {
        // ACS 清单里 arm64 存在 29.0.14033849；旧的 29.0.14206865 不存在，
        // 会让 findAcsPackage 精确匹配失败。
        assertTrue(manager.contains("NDK_VERSION = \"29.0.14033849\""))
        // 常量定义处不得再使用旧版本号（注释里说明历史可以）。
        assertFalse(
            Regex("""const val NDK_VERSION = "29\.0\.14206865"""").containsMatchIn(manager)
        )
        assertTrue(install.contains("NDK_VERSION=\"29.0.14033849\""))
    }

    @Test
    fun cmakeVersionMatchesAcsManifest() {
        assertTrue(manager.contains("CMAKE_VERSION = \"4.1.2\""))
        assertFalse(
            Regex("""const val CMAKE_VERSION = "4\.3\.0"""").containsMatchIn(manager)
        )
        assertTrue(install.contains("CMAKE_VERSION=\"4.1.2\""))
    }

    @Test
    fun versionsStayInSyncBetweenKotlinAndScript() {
        fun value(text: String, pattern: String): String? =
            Regex(pattern).find(text)?.groupValues?.get(1)
        val kotlinNdk = value(manager, """NDK_VERSION = "([^"]+)"""")
        val scriptNdk = value(install, """NDK_VERSION="([^"]+)"""")
        assertEquals("NDK 版本在两侧必须一致", kotlinNdk, scriptNdk)

        val kotlinCmake = value(manager, """CMAKE_VERSION = "([^"]+)"""")
        val scriptCmake = value(install, """CMAKE_VERSION="([^"]+)"""")
        assertEquals("CMake 版本在两侧必须一致", kotlinCmake, scriptCmake)
    }

    // ── 安装实现 ────────────────────────────────────────────────────────────

    @Test
    fun installsFromAcsManifestNotSdkManager() {
        val fn = install.substringAfter("install_acs_native() {")
            .substringBefore("install_ndk() {")
        // 必须走 ACS 清单 + 按 ABI 下载，而不是 sdkmanager。
        assertTrue(fn.contains("acs_pkg_info"))
        assertTrue(fn.contains("\$VDS_ABI"))
        assertFalse("不得用 sdkmanager 装 NDK/CMake", fn.contains("sdkmanager"))
        // 必须有完整性校验。
        assertTrue(fn.contains("vds_verify_sha256"))
    }

    @Test
    fun githubDownloadsUseAcceleratorWithSubshellIsolation() {
        val fn = install.substringAfter("vds_download_github() {")
            .substringBefore("# ══")
        // 198MB 的 NDK 直连 github.com 在国内常超时，必须走加速源。
        assertTrue(fn.contains("github_accelerator_candidates"))
        assertTrue(fn.contains("https://github.com/*"))
        // 关键：vds_download 失败会 vds_fail（内部 exit 1），
        // 必须用子 shell 隔离，否则第一个源失败就整脚本退出，后面源永远试不到。
        assertTrue(
            "必须用子 shell 隔离 vds_download",
            install.contains("( vds_download \"\$full_url\"") ||
                fn.contains("( vds_download")
        )
    }

    @Test
    fun onlyTarXzPackagesAreAccepted() {
        val fn = install.substringAfter("install_acs_native() {")
            .substringBefore("install_ndk() {")
        // 清单里 armeabi-v7a / x86_64 是 *-bundle，不是 tar.xz，解包会失败。
        assertTrue("必须校验包格式", fn.contains("*.tar.xz"))
        assertTrue(fn.contains("不受支持"))
    }

    @Test
    fun acsManifestUrlIsConfigurableWithMirror() {
        assertTrue(install.contains("ACS_MANIFEST_URL"))
        assertTrue(install.contains("jsdelivr"))
        // 允许用户自定义（与 Kotlin 侧的 PREF_ENV_CUSTOM_ACS_MANIFEST_URL 对应）。
        assertTrue(install.contains("VDS_CUSTOM_ACS_MANIFEST_URL"))
    }

    @Test
    fun ndkLauncherIsCreatedAtRoot() {
        val fn = install.substringAfter("install_acs_native() {")
            .substringBefore("install_ndk() {")
        // NDK 真实入口在 build/ndk-build，根目录要生成启动器。
        assertTrue(fn.contains("build/ndk-build"))
        assertTrue(fn.contains("\$final_dir/ndk-build"))
        // 启动器必须用 bash 执行（Android 没有 /bin/sh 环境）。
        assertTrue(fn.contains("VDS_BASH"))
    }

    @Test
    fun ndkRevisionIsForcedToDirectoryName() {
        val fn = install.substringAfter("install_acs_native() {")
            .substringBefore("install_ndk() {")
        // isUsableNdkDir 要求 revision == dir.name，必须强制改写。
        assertTrue(fn.contains("Pkg.Revision"))
        assertTrue(fn.contains("dir_name"))
        assertTrue(fn.contains("basename"))
    }

    @Test
    fun extractedDirectoryIsLocatedRobustly() {
        val fn = install.substringAfter("install_acs_native() {")
            .substringBefore("install_ndk() {")
        // 包内顶层目录名可能变化，需按前缀匹配并回退到第一个目录。
        assertTrue(fn.contains("dir_prefix"))
        assertTrue(fn.contains("mv "))
        // 跨文件系统 mv 会失败，必须有 cp -R 兜底。
        assertTrue(fn.contains("cp -R"))
    }

    // ── 菜单与入口 ──────────────────────────────────────────────────────────

    @Test
    fun menuExposesNdkAndCmake() {
        val menu = install.substringAfter("vds_show_menu() {")
            .substringBefore("vds_run_choice() {")
        assertTrue(menu.contains("Android NDK"))
        assertTrue(menu.contains("Android CMake"))
        assertTrue(menu.contains("8)"))
        // 输入提示在主循环里（vds_show_menu 之后）。
        assertTrue(install.contains("[0-8]"))
    }

    @Test
    fun choicesMapToNdkAndCmake() {
        val fn = install.substringAfter("vds_run_choice() {")
            .substringBefore("vds_install_stages() {")
        assertTrue(fn.contains("4) vds_progress_setup 1; install_ndk"))
        assertTrue(fn.contains("5) vds_progress_setup 1; install_cmake"))
    }

    @Test
    fun allInstallsNativeToolchain() {
        val body = install.substringAfter("    all)")
            .substringBefore("    menu)")
        // 全部安装必须包含 ndk 与 cmake，且顺序在 sdk 之后。
        assertTrue(body.contains("vds_install_stages jdk sdk ndk cmake gradle node php"))
        assertTrue(body.contains("vds_progress_setup 7"))
    }

    @Test
    fun singleActionAcceptsNdkAndCmake() {
        val body = install.substringAfter("case \"\$ACTION\" in")
            .substringBefore("    all)")
        assertTrue(body.contains("jdk|sdk|ndk|cmake|gradle|node|php"))
    }
}
