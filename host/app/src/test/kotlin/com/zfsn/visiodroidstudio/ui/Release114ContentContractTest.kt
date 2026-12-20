package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Release114ContentContractTest {
    private val moduleRoot = File(System.getProperty("user.dir") ?: ".").let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    private fun source(path: String) = File(moduleRoot, "src/main/kotlin/$path").readText()

    @Test
    fun updateHistoryUsesLazyStableFullListWithDistinctStates() {
        val update = source("com/zfsn/visiodroidstudio/ui/screens/UpdateScreen.kt")
        val history = update.substringAfter("fun UpdateHistoryScreen(")
            .substringBefore("private fun HistoryVersionSkeletonCard(")

        assertTrue(history.contains("AnimatedContent("))
        assertTrue(history.contains("transitionSpec = { VdsMotion.fadeContent }"))
        assertTrue(history.contains("targetState = isLoading"))
        assertTrue(history.contains("LazyColumn("))
        assertTrue(history.contains("itemsIndexed("))
        assertTrue(history.contains("key = { _, item -> item.id }"))
        assertTrue(history.contains("historyError != null"))
        assertTrue(history.contains("historyList.isEmpty()"))
        assertTrue(history.contains("HistoryTimelineItem("))
        assertTrue(update.contains("private fun HistoryVersionSkeletonCard("))
        assertTrue(update.contains("private fun HistoryTimelineItem("))
        assertTrue(update.contains("private fun HistoryTimelineMarker("))
        assertFalse(history.contains("historyList.take("))
        assertFalse(history.contains("historyList.drop("))
        assertFalse(history.contains("historyList.last("))
        assertFalse(update.contains("normalizeHistoryDescriptionLines"))
    }

    @Test
    fun compilePackagingUsesOneAccurateShortDescription() {
        val project = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        val visual = source("com/zfsn/visiodroidstudio/ui/editor/VisualConfigScreen.kt")
        val expected = "Gradle 编译，可选 assets、DEX 或 ELF SO 资源模式"

        assertTrue(project.contains(expected))
        assertTrue(visual.contains(expected))
        assertFalse(project.contains("支持资源加密写入 dex/so"))
        assertFalse(visual.contains("支持资源加密写入 dex/so"))
    }

    @Test
    fun privacyPolicyDescribesRelease114CapabilitiesWithoutCloudClaims() {
        val policy = source("com/zfsn/visiodroidstudio/PrivacyPolicyScreen.kt")

        listOf("本地终端", "本地备份", "云备份", "MCP", "今日榜按上海业务日期").forEach {
            assertTrue("missing policy statement: $it", policy.contains(it))
        }
        assertFalse(policy.contains("适用于 1.0.14"))
        assertTrue(policy.contains("用户配置的服务地址"))
        assertFalse(policy.contains("备份内容会自动上传至官方服务器"))
    }

    @Test
    fun privacyPolicyStatesDataPurposesWithoutSecurityImplementationDetails() {
        val policy = source("com/zfsn/visiodroidstudio/PrivacyPolicyScreen.kt")

        listOf("网络与设备基础信息", "账号与服务安全", "必要、适度和透明原则").forEach {
            assertTrue("missing generalized policy statement: $it", policy.contains(it))
        }
        listOf(
            "selfReportedIp",
            "lucdn",
            "可信代理头",
            "AES-256-GCM",
            "RSA-SHA256",
            "nonce",
            "timestamp",
            "IP 历史记录",
            "设备标识摘要",
            "临时封禁"
        ).forEach {
            assertFalse("policy exposes implementation detail: $it", policy.contains(it))
        }
        listOf("访问频率控制", "服务端日志的字段", "文件路径、命令参数", "网络与设备基础信息；运营方").forEach {
            assertFalse("policy remains too operationally detailed: $it", policy.contains(it))
        }
    }

    @Test
    fun donateUsesDedicatedLicensePageForOpenSourceReferences() {
        val about = source("com/zfsn/visiodroidstudio/AboutUsScreen.kt")
        val donate = source("com/zfsn/visiodroidstudio/ui/screens/DonateScreen.kt")
        val licenses = source("com/zfsn/visiodroidstudio/ui/screens/OpenSourceLicensesScreen.kt")

        assertFalse(about.contains("主要开源引用"))
        assertFalse(about.contains("完整引用与许可证请前往“赞赏与致谢”查看"))
        assertTrue(donate.contains("onOpenSourceLicenses: () -> Unit"))
        listOf("终端模拟器", "代码编辑器内核", "网络请求客户端", "MCP Kotlin SDK").forEach {
            assertTrue("legacy attribution should move to dedicated page: $it", !donate.contains("ManualAttribution"))
        }
        listOf("Termux modules", "Thymeleaf", "FreeMarker", "uPlot").forEach {
            assertTrue("missing license entry: $it", licenses.contains(it))
        }
        listOf("VDS Native Runtime", "Custom", "Unknown", "produceLibraries").forEach {
            assertFalse("built-in or automatic item should be filtered: $it", donate.contains(it))
        }
    }
}
