package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 下载线路回归测试。
 *
 * 背景：安装流程从 Kotlin 迁移到终端脚本时，下载地址被私自改动：
 *   - ACS 清单的 4 个候选被砍成 1 个
 *   - Termux 的 3 个国内镜像被砍成 1 个
 *   - Node 的 yuju 镜像被换成 GitHub 直连
 *   - 官方线路本应「不加速」却仍然走了加速
 *
 * 本测试把脚本里的每个地址钉死为旧版 Kotlin 中的原值，
 * 并校验「国内/国外/自定义」三条线路的候选顺序。
 */
class DownloadSourceParityTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val install = File(
        appRoot,
        "src/main/assets/acs-env/scripts/vds-env-install.sh"
    ).readText()
    private val kotlinInstaller = File(
        appRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/AcsSelfHostedEnvironmentInstaller.kt"
    ).readText()
    private val scriptInstaller = File(
        appRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/ScriptEnvironmentInstaller.kt"
    ).readText()
    private val nodeManager = File(
        appRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/node/NodeRuntimeManager.kt"
    ).readText()

    /** 提取顶层函数体：从 `name() {` 到同层的下一个 `}`。 */
    private fun fn(name: String): String {
        val start = install.indexOf("$name() {")
        require(start >= 0) { "脚本中找不到函数 $name" }
        var depth = 0
        var i = install.indexOf('{', start)
        while (i < install.length) {
            when (install[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return install.substring(start, i + 1)
                }
            }
            i++
        }
        error("函数 $name 未闭合")
    }

    // ── 地址必须与旧版 Kotlin 完全一致 ──────────────────────────────────────

    @Test
    fun acsManifestCandidatesMatchLegacy() {
        val body = fn("acs_manifest_candidates")
        // 旧版 downloadSources() 的 domestic 分支有 4 个候选。
        listOf(
            "https://fastly.jsdelivr.net/gh/AndroidCSOfficial/acs-build-system@main/acs-manifest.json",
            "https://gh-proxy.com/https://raw.githubusercontent.com/AndroidCSOfficial/acs-build-system/main/acs-manifest.json",
            "https://gh-proxy.org/https://raw.githubusercontent.com/AndroidCSOfficial/acs-build-system/main/acs-manifest.json",
            "https://raw.githubusercontent.com/AndroidCSOfficial/acs-build-system/main/acs-manifest.json"
        ).forEach { url ->
            assertTrue("清单候选缺失：$url", install.contains(url))
        }
        assertTrue("国内线路应列出全部 4 个候选", body.contains("DOMESTIC_ACS_MANIFEST_PRIMARY"))
        assertTrue(body.contains("DOMESTIC_ACS_MANIFEST_SECONDARY"))
        assertTrue(body.contains("DOMESTIC_ACS_MANIFEST_JSDELIVR"))
        assertTrue(body.contains("OFFICIAL_ACS_MANIFEST"))
    }

    @Test
    fun termuxMirrorsMatchLegacy() {
        // 旧版 DOMESTIC_TERMUX_BASE_URLS：中科大 → 清华 → 腾讯，顺序不能变。
        val ustc = "https://mirrors.ustc.edu.cn/termux/apt/termux-main"
        val tuna = "https://mirrors.tuna.tsinghua.edu.cn/termux/apt/termux-main"
        val tencent = "https://mirrors.cloud.tencent.com/termux/apt/termux-main"
        listOf(ustc, tuna, tencent).forEach {
            assertTrue("Termux 镜像缺失：$it", install.contains(it))
        }
        assertEquals(
            "Termux 镜像顺序必须为中科大 → 清华 → 腾讯",
            true,
            install.indexOf(ustc) < install.indexOf(tuna) &&
                install.indexOf(tuna) < install.indexOf(tencent)
        )
        // 官方线路只有一个源。
        assertTrue(install.contains("https://packages.termux.dev/apt/termux-main"))
    }

    @Test
    fun commandlineToolsAndGradleMatchLegacy() {
        val expanded = install
            .replace("\${CMDLINE_TOOLS_VERSION}", "13114758")
            .replace("\${GRADLE_VERSION}", "8.10.2")
        listOf(
            "https://mirrors.cloud.tencent.com/AndroidSDK/commandlinetools-linux-13114758_latest.zip",
            "https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip",
            "https://mirrors.huaweicloud.com/gradle/gradle-8.10.2-bin.zip",
            "https://services.gradle.org/distributions/gradle-8.10.2-bin.zip"
        ).forEach { assertTrue("地址缺失：$it", expanded.contains(it)) }
    }

    @Test
    fun nodePrefersYujuMirrorThenGithub() {
        val yuju = "https://yuju.99kpk.top:81/pan/609/nodejs-mobile-v18.20.4-android.zip"
        val github = "https://github.com/nodejs-mobile/nodejs-mobile/releases/download/v18.20.4/nodejs-mobile-v18.20.4-android.zip"
        // 旧版 NodeRuntimeManager 的 yuju 优先、GitHub 兜底。
        assertTrue(nodeManager.contains(yuju))
        assertTrue(nodeManager.contains(github))
        assertTrue("脚本缺少 yuju 镜像", install.contains(yuju))
        assertTrue("脚本缺少 GitHub 兜底", install.contains(github))
        assertTrue(
            "镜像必须先于 GitHub 尝试",
            install.indexOf(yuju) < install.indexOf(github)
        )
        // GitHub 兜底要走加速逻辑，不能裸下载。
        assertTrue(install.contains("vds_download_github \"\$NODE_GITHUB_URL\""))
    }

    // ── 三条线路的语义 ──────────────────────────────────────────────────────

    @Test
    fun officialModeDisablesGithubAccelerator() {
        val body = fn("github_accelerator_candidates")
        // 旧版 official 分支：githubAcceleratorPrefix = null
        assertTrue(
            "official 模式必须返回空加速列表",
            body.contains("elif [ \"\$VDS_MIRROR\" = \"official\" ]; then")
        )
        assertTrue("official 分支应直接 return 0", body.contains("return 0"))
    }

    @Test
    fun domesticModeUsesGhProxyThenGhfast() {
        val body = fn("github_accelerator_candidates")
        assertTrue(body.contains("DOMESTIC_GITHUB_ACCELERATORS"))
        // gh-proxy 是旧版唯一前缀，必须排在前面；ghfast.top 作第二兜底。
        assertTrue(install.contains("https://gh-proxy.com/"))
        assertTrue(install.contains("https://ghfast.top/"))
        assertTrue(install.indexOf("https://gh-proxy.com/") < install.indexOf("https://ghfast.top/"))
    }

    @Test
    fun customValuesArePrependNotReplace() {
        // 旧版 custom 分支：自定义地址 + 内置候选兜底。
        // 关键是不能「输出自定义值后立刻返回」，那样兜底就丢了。
        val termux = fn("termux_base_candidates")
        val termuxCustomAt = termux.indexOf("VDS_TERMUX_BASE")
        assertTrue("未引用自定义 Termux 源", termuxCustomAt >= 0)
        val afterCustom = termux.substring(termuxCustomAt)
        val firstReturn = afterCustom.indexOf("return")
        val domesticAt = afterCustom.indexOf("DOMESTIC_TERMUX_BASES")
        assertTrue("自定义分支之后必须继续输出内置列表", domesticAt >= 0)
        assertTrue(
            "自定义 Termux 源输出后不得提前 return（否则兜底失效）",
            firstReturn < 0 || firstReturn > domesticAt
        )

        val manifest = fn("acs_manifest_candidates")
        val manifestCustomAt = manifest.indexOf("VDS_CUSTOM_ACS_MANIFEST_URL")
        assertTrue("未引用自定义清单", manifestCustomAt >= 0)
        val manifestAfter = manifest.substring(manifestCustomAt)
        val manifestReturn = manifestAfter.indexOf("return")
        val manifestDomestic = manifestAfter.indexOf("DOMESTIC_ACS_MANIFEST_PRIMARY")
        assertTrue("自定义清单之后必须继续输出内置候选", manifestDomestic >= 0)
        assertTrue(
            "自定义清单输出后不得提前 return",
            manifestReturn < 0 || manifestReturn > manifestDomestic
        )
    }

    // ── 应用层必须把自定义值传给脚本 ────────────────────────────────────────

    @Test
    fun appPassesCustomManifestAndAcceleratorToScript() {
        // 少传这两个变量，用户在设置里填的值会被静默忽略。
        assertTrue(
            "未透传 VDS_CUSTOM_ACS_MANIFEST_URL",
            scriptInstaller.contains("\"VDS_CUSTOM_ACS_MANIFEST_URL\"")
        )
        assertTrue(
            "未透传 VDS_CUSTOM_GITHUB_ACCELERATOR",
            scriptInstaller.contains("\"VDS_CUSTOM_GITHUB_ACCELERATOR\"")
        )
        assertTrue(
            "未给 VDS_CUSTOM_ACS_MANIFEST_URL 赋值",
            scriptInstaller.contains("env[\"VDS_CUSTOM_ACS_MANIFEST_URL\"]")
        )
        assertTrue(
            "未给 VDS_CUSTOM_GITHUB_ACCELERATOR 赋值",
            scriptInstaller.contains("env[\"VDS_CUSTOM_GITHUB_ACCELERATOR\"]")
        )
    }

    @Test
    fun domesticModeLeavesTermuxBaseEmptySoScriptUsesAllMirrors() {
        // 关键回归：若国内线路也塞一个 VDS_TERMUX_BASE，
        // 脚本只会试这一个源，三个镜像永远轮不到。
        val start = scriptInstaller.indexOf("private fun termuxBaseUrl(")
        require(start >= 0) { "找不到 termuxBaseUrl" }
        val body = scriptInstaller.substring(start).substringBefore("\n    private fun termuxArch")
        assertTrue(
            "非自定义线路应返回空串，让脚本走完整候选列表",
            body.contains("if (mirrorMode(context) != \"custom\") return \"\"")
        )
    }

    // ── 故障隔离：单个组件失败不能带走其余组件 ──────────────────────────────

    @Test
    fun stageFailureDoesNotAbortRemainingComponents() {
        // vds_fail 会 exit 1。若组件函数里直接调用它，
        // 「各组件独立安装，单个失败不影响其余组件」就是空话——
        // 第一个失败会让后面所有组件根本不被执行。
        val stages = fn("vds_install_stages")
        assertTrue("汇总函数应逐个执行并收集失败", stages.contains("for stage in"))
        assertTrue("单个失败应记为失败而非中断", stages.contains("failed_stages"))

        // 组件函数体内不得出现 vds_fail（那会 exit 整个脚本）。
        for (name in listOf("install_jdk", "install_gradle", "install_node", "install_php")) {
            val body = fn(name)
            assertFalse(
                "$name 内直接调用 vds_fail 会 exit 整个脚本，应改用 vds_err + return 1",
                Regex("(?m)^\\s*vds_fail\\b").containsMatchIn(body)
            )
        }
    }

    @Test
    fun sha256MismatchDeletesCacheToAvoidPermanentFailure() {
        // 如果校验失败但保留坏包，下次仍会 [ -s "$zip" ] 命中缓存复用坏包，
        // 用户重试多少次都卡在同一处，且看不到「重新下载」。
        val bodies = listOf(
            fn("install_acs_native"),
            fn("install_php"),
            fn("install_node")
        )
        bodies.forEach { body ->
            assertTrue(
                "校验失败必须删除缓存文件",
                body.contains("vds_verify_sha256") && body.contains("rm -f")
            )
        }
    }

    @Test
    fun verifyFailureIsSubshellIsolated() {
        // vds_verify_sha256 失败会 vds_fail(exit 1)。
        // 必须放进子 shell，才能在删缓存后正常返回 1 并继续装其它组件。
        val body = fn("install_acs_native")
        assertTrue(
            "校验调用必须用子 shell 隔离",
            body.contains("( vds_verify_sha256")
        )
    }

    @Test
    fun downloadFailuresAreSubshellIsolated() {
        // vds_download 失败会 vds_fail(exit 1)，同理必须隔离。
        val body = fn("vds_download_any")
        assertTrue("候选下载循环必须用子 shell 隔离", body.contains("( vds_download"))
    }

    // ── 加密包必须被跳过 ────────────────────────────────────────────────────

    @Test
    fun encryptedAcsPackagesAreRejected() {
        // 清单里 encrypted=true 的是加密封装，直接 xz 解包必然失败。
        // Kotlin 侧 findAcsPackage 用 !it.encrypted 过滤，脚本必须一致。
        val body = fn("install_acs_native")
        assertTrue("未解析 encrypted 字段", body.contains("encrypted"))
        assertTrue("未在 encrypted=true 时拒绝", body.contains("加密包"))
        // awk 必须把 encrypted 作为第 4 行输出。
        val awks = install.substringAfter("acs_pkg_info() {").substringBefore("install_acs_native() {")
        assertTrue("awk 未输出 encrypted", awks.contains("\"encrypted\""))
    }

    @Test
    fun customUrlFallsBackToDomesticMirror() {
        // 旧版 downloadIfNeeded(urls) 会逐个尝试；
        // 自定义地址失效时必须还能回退到国内镜像。
        val body = fn("pick_url_candidates")
        assertTrue("自定义地址应先输出", body.contains("custom"))
        assertTrue("随后输出国内镜像", body.contains("domestic"))
        assertTrue("再回退官方源", body.contains("official"))
        // 新增的多源下载器
        assertTrue("缺少多源下载器", install.contains("vds_download_any()"))
    }
}
