package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.zfsn.visiodroidstudio.TestLayout

class UsabilityRuntimeRegressionSourceTest {
    private val root = File(System.getProperty("user.dir") ?: ".").let { if (File(it, "src/main/kotlin").exists()) it else File(it, "app") }
    private fun source(path: String) = File(root, "src/main/kotlin/$path").readText()

    @Test
    fun cropViewportClipsImageAndKeepsContentInsideSquare() {
        val cropper = source("com/zfsn/visiodroidstudio/BrandingImageCropper.kt")
        assertTrue(cropper.contains("clipToBounds()"))
        assertTrue(cropper.contains("clampCropOffset"))
    }

    @Test
    fun performanceChartSkipsVicoTransactionForEmptySamples() {
        val chart = source("com/zfsn/visiodroidstudio/ui/editor/PerformanceChart.kt")
        assertTrue(chart.contains("visible.isEmpty()"))
        assertTrue(chart.indexOf("visible.isEmpty()") < chart.indexOf("modelProducer.runTransaction"))
    }

    @Test
    fun packageProtectionIsDisabledOutsideBundledAssetsInBothEditors() {
        val creator = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        val visual = source("com/zfsn/visiodroidstudio/ui/editor/VisualConfigScreen.kt")
        assertTrue(creator.contains("resourceMode == WebResourceMode.BUNDLED_ASSETS"))
        assertTrue(visual.contains("resourceMode == WebResourceMode.BUNDLED_ASSETS"))
        assertFalse(creator.contains("isProtectionSupported() = capabilities.supportsPackaging"))
    }

    @Test
    fun visualConfigUsesCompactCardsWithoutIntroBanner() {
        val visual = source("com/zfsn/visiodroidstudio/ui/editor/VisualConfigScreen.kt")

        assertFalse(visual.contains("TypeBanner("))
        assertFalse(visual.contains("管理 APK 项目的显示、保护与打包参数"))
        assertTrue(visual.contains("shape = RoundedCornerShape(24.dp)"))
        assertTrue(visual.contains("VdsMotion.fadeEnter"))
        listOf("基本信息", "品牌资源", "项目权限", "打包目录与入口文件").forEach {
            assertTrue("Missing visual config section: $it", visual.contains("title = \"$it\""))
        }
    }

    @Test
    fun phpRuntimeMetadataIsNotWrittenIntoPackagedAssets() {
        val builder = source("com/zfsn/visiodroidstudio/ApkBuilder.kt")
        val generator = source("com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt")
        assertFalse(builder.contains("PHP_RUNTIME_METADATA_OUTPUT"))
        assertFalse(generator.contains("File(assetsDir, \"runtime.json\").writeText"))
    }

    @Test
    fun performanceOverlayIsNativeAndSamplingDoesNotRequireOpenPanel() {
        val monitor = source("com/zfsn/visiodroidstudio/performance/PerformanceMonitor.kt")
        val console = source("com/zfsn/visiodroidstudio/ui/editor/PreviewConsole.kt")
        assertTrue(monitor.contains("PerformanceOverlayWindowManager"))
        assertFalse(monitor.contains("FloatingWebWindowManager"))
        assertTrue(console.contains("function performanceSamplingActive()"))
        assertFalse(console.contains("if (!runtimeActive() || perfTimerId) return"))
    }

    @Test
    fun nodeScriptOutputUsesNativeMaterialUiWithoutTerminalInput() {
        val output = source("com/zfsn/visiodroidstudio/ui/editor/node/NodeScriptTerminal.kt")
        val helper = source("com/zfsn/visiodroidstudio/ui/editor/node/NodeServerHelper.kt")
        val process = source("com/zfsn/visiodroidstudio/ui/editor/node/NodeProcess.kt")
        assertTrue(output.contains("MaterialTheme") && output.contains("脚本输出"))
        assertFalse(output.contains("WebView") || output.contains("xterm"))
        assertFalse(helper.contains("ACTION_TERMINAL_INPUT"))
        assertFalse(process.contains("EmbeddedNodeRuntime.input"))
    }

    @Test
    fun buildCancellationAndLogsUseConciseText() {
        val screen = source("com/zfsn/visiodroidstudio/ApkBuildScreen.kt")
        val manager = source("com/zfsn/visiodroidstudio/BackgroundBuildManager.kt")
        assertTrue(screen.contains("buildCancelled -> \"打包已中断\""))
        assertTrue(manager.contains("state.logs.add(step)"))
    }

    @Test
    fun newDonorsArePresent() {
        val donate = source("com/zfsn/visiodroidstudio/ui/screens/DonateScreen.kt")
        assertTrue(donate.contains("晨启") && donate.contains("3031028793"))
        assertTrue(donate.contains("愿") && donate.contains("2254826774"))
    }

    @Test
    fun dexAndSoResourcesRequireSignatureAndIntegrityVerification() {
        val generator = source("com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt")
        assertTrue(generator.contains("val encryptedResourceMode = config.resourceMode == WebResourceMode.DEX_ENCRYPTED ||"))
        assertTrue(generator.contains("put(\"signatureVerify\", encryptedResourceMode)"))
        assertTrue(generator.contains("buildGeneratedIntegrityManifest(assetsWeb, required = encryptedResourceMode)"))
    }

    @Test
    fun commandExecutionApiHasTheSameBoundariesAcrossAllThreeHosts() {
        val bridges = listOf(
            source("com/zfsn/visiodroidstudio/ui/editor/AndroidBridge.kt"),
            File(root, "src/main/assets/shell-source/app/src/main/kotlin/com/example/mycompose/shell/AndroidBridge.kt").readText(),
            TestLayout.resolve("../../../standalone-shell/shell-source-standalone/shell/app/src/main/kotlin/com/example/mycompose/shell/AndroidBridge.kt").canonicalFile.readText()
        )
        bridges.forEach { bridge ->
            assertTrue(bridge.contains("fun executeCommand(argvJson: String, callbackFn: String)"))
            assertTrue(bridge.contains("ProcessBuilder(argv)"))
            assertTrue(bridge.contains("COMMAND_OUTPUT_LIMIT"))
            assertFalse(bridge.contains("ProcessBuilder(\"/system/bin/sh\", \"-c\""))
            assertTrue(bridge.contains("\"executeCommand\""))
        }
    }
}
