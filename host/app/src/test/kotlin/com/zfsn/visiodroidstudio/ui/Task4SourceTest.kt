package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Task4SourceTest {
    private fun source(path: String) = File("src/main/kotlin/$path").readText()

    @Test
    fun aboutFeaturePanoramaContainsExactlyFourCurrentCapabilities() {
        val source = source("com/zfsn/visiodroidstudio/AboutUsScreen.kt")
        val panorama = source.substringAfter("SectionCard(title = \"功能全景\"").substringBefore("// 4. 商业合作")
        assertEquals(4, Regex("TechFeature\\(").findAll(panorama).count())
        listOf("Web、APK", "多标签", "WebView", "Runtime", "VDS 调试", "28 项").forEach {
            assertTrue("缺少特色文案: $it", panorama.contains(it))
        }
        assertFalse(source.contains("selectedSponsor"))
        assertFalse(source.contains("UpdateLog"))
    }

    @Test
    fun commercialCooperationHidesQqNumberAndKeepsDeveloperContactAction() {
        val source = source("com/zfsn/visiodroidstudio/AboutUsScreen.kt")
        val cooperation = source.substringAfter("// 4. 商业合作").substringBefore("// 5. 友情软件")

        assertTrue(cooperation.contains("Text(\"点击联系开发者\")"))
        assertTrue(cooperation.contains("launchQQ("))
        assertFalse(cooperation.contains("QQ:"))
        assertFalse(source.contains("🚀"))
        assertTrue(source.contains("Icon(icon, contentDescription = null"))
        assertTrue(source.contains("Icon(tech.icon, contentDescription = null"))
        assertTrue(source.contains("Icon(Icons.Rounded.AddCircleOutline, contentDescription = null"))
        assertTrue(source.contains("Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = \"返回\""))
        val partnerRuleButton = source.substringAfter("IconButton(onClick = { showPartnerRule = true }").substringBefore("// 6. 软件官网")
        assertTrue(partnerRuleButton.contains("Icons.Rounded.HelpOutline"))
        assertTrue(partnerRuleButton.contains("contentDescription = \"查看申请规则\""))
    }

    @Test
    fun consentGateOwnsPolicyContentAndRemoteEffectsStartAfterGrant() {
        val activity = source("com/zfsn/visiodroidstudio/MainActivity.kt")
        val beforeSetContent = activity.substringBefore("setContent {")
        assertFalse(beforeSetContent.contains("addStartup"))
        assertFalse(beforeSetContent.contains("bootstrap(this)"))
        assertTrue(activity.contains("if (!consentGranted) return@LaunchedEffect"))
        assertTrue(activity.contains("accepted_consent_version"))

        val policy = source("com/zfsn/visiodroidstudio/PrivacyPolicyScreen.kt")
        val gate = policy.substringAfter("fun ConsentGateScreen(").substringBefore("// 条款数据工厂")
        assertTrue(gate.contains("buildPolicySections()"))
        assertTrue(gate.contains("REQUIRED_CONSENT_READ_MILLIS"))
        assertTrue(gate.contains("Lifecycle.Event.ON_PAUSE"))
        assertTrue(gate.contains("navigationBarsPadding()"))
        assertTrue(gate.contains("ConsentPolicyContent("))
        assertTrue(policy.contains(".verticalScroll(scrollState)"))
        assertTrue(policy.contains(".onGloballyPositioned { onLayoutReady() }"))
        assertTrue(gate.contains("hasReachedPolicyBottom"))
        assertTrue(activity.contains("showConsentAfterProjectHome"))
        assertTrue(activity.contains("currentScreen == AppScreen.PROJECT_LIST"))
    }

    @Test
    fun policyExplainsAiAssistedDevelopmentWithoutTargetingPeople() {
        val policy = source("com/zfsn/visiodroidstudio/PrivacyPolicyScreen.kt")
        assertTrue(policy.contains("AI 协作开发与劳动价值"))
        assertTrue(policy.contains("需求分析、架构取舍、持续调试"))
        assertTrue(policy.contains("不针对任何个人或群体"))
    }

    @Test
    fun policyUsesFlatReadingLayoutWithOneHeaderAndSectionDividers() {
        val policy = source("com/zfsn/visiodroidstudio/PrivacyPolicyScreen.kt")
        assertTrue(policy.contains("private fun PolicyHeader("))
        assertTrue(policy.contains("private fun PolicyOverview("))
        assertTrue(policy.contains("PolicySectionDivider("))
        assertFalse(policy.contains("private fun PolicyReadingSummary("))
    }

    @Test
    fun previewConsoleIncludesCorrelatedInspectionAndRedactedExportModels() {
        val console = source("com/zfsn/visiodroidstudio/ui/editor/PreviewConsole.kt")
        assertTrue(console.contains("requestId"))
        assertTrue(console.contains("computedStyle"))
        assertTrue(console.contains("attributes"))
        assertTrue(console.contains("diagnosticExport()"))
        assertTrue(console.contains("PreviewConsoleTab.DIAGNOSTICS"))
        assertTrue(console.contains("DiagnosticsTab("))

        val model = source("com/zfsn/visiodroidstudio/ui/editor/DebugData.kt")
        listOf("cookie", "authorization", "token").forEach { assertTrue(model.lowercase().contains(it)) }
    }
}
