package com.zfsn.visiodroidstudio.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Task7Task8SourceTest {
    private val root = File(System.getProperty("user.dir") ?: ".").let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    private fun source(relativePath: String) = File(root, "src/main/kotlin/$relativePath").readText()

    @Test
    fun performancePanelUsesStructuredRendererAndKeepsSamplingOutsidePanel() {
        val source = source("com/zfsn/visiodroidstudio/performance/PerformanceMonitor.kt")
        val overlay = source("com/zfsn/visiodroidstudio/performance/PerformanceOverlayWindowManager.kt")
        val chart = source("com/zfsn/visiodroidstudio/ui/editor/PerformanceChart.kt")
        val console = source("com/zfsn/visiodroidstudio/ui/editor/PreviewConsole.kt")
        assertTrue(source.contains("PerformanceSampleRepository"))
        assertTrue(chart.contains("CartesianChartHost"))
        assertTrue(chart.contains("rememberLineCartesianLayer"))
        assertTrue(source.contains("PerformanceOverlayWindowManager"))
        assertFalse(source.contains("FloatingWebWindowManager"))
        assertTrue(source.contains("OverlayKeepAliveService"))
        assertTrue(source.contains("openPermissionSettings"))
        assertTrue(source.contains("ON_RESUME"))
        assertTrue(overlay.contains("FPS"))
        assertTrue(source.contains("manager.showCapsule()"))
        assertTrue(source.contains("openCapsule"))
        assertTrue(console.contains("function performanceSamplingActive()"))
        assertTrue(console.contains("return options.enabled && !document.hidden"))
        assertTrue(console.contains("FPS 胶囊") && console.contains("悬浮性能图"))
    }

    @Test
    fun performanceOverlayPropagatesComposeViewOwnersAndCleansViewModels() {
        val overlay = source("com/zfsn/visiodroidstudio/performance/PerformanceOverlayWindowManager.kt")
        assertTrue(overlay.contains("SavedStateRegistryOwner"))
        assertTrue(overlay.contains("ViewModelStoreOwner"))
        assertTrue(overlay.contains("SavedStateRegistryController.create(this)"))
        assertTrue(overlay.contains("performAttach()"))
        assertTrue(overlay.contains("performRestore(null)"))
        assertTrue(overlay.contains("setViewTreeLifecycleOwner(owner)"))
        assertTrue(overlay.contains("setViewTreeSavedStateRegistryOwner(owner)"))
        assertTrue(overlay.contains("setViewTreeViewModelStoreOwner(owner)"))
        assertTrue(overlay.contains("viewModelStore.clear()"))
    }

    @Test
    fun performanceOverlayUsesRealCompactWindowMetricsAndMaterialIcons() {
        val monitor = source("com/zfsn/visiodroidstudio/performance/PerformanceMonitor.kt")
        val overlay = source("com/zfsn/visiodroidstudio/performance/PerformanceOverlayWindowManager.kt")
        val keepAlive = source("com/zfsn/visiodroidstudio/KeepAliveHelper.kt")

        assertTrue(monitor.contains("val memoryMb: Float? = null"))
        assertTrue(monitor.contains("val frameTimeMs: Float?"))
        assertTrue(monitor.contains("fun closeAll()"))
        assertFalse(monitor.contains("fun closeChart() { runCatching { chartWindow?.close() }; runCatching { capsuleWindow?.close() } }"))
        assertTrue(overlay.contains("WindowManager.LayoutParams.WRAP_CONTENT"))
        assertFalse(overlay.contains("show(widthDp = 148"))
        assertFalse(overlay.contains("Arrangement.SpaceBetween"))
        assertTrue(overlay.contains("FontFamily.Monospace"))
        assertTrue(overlay.contains("Spacer(Modifier.width(6.dp))"))
        assertTrue(overlay.contains("Spacer(Modifier.width(8.dp))"))
        assertTrue(overlay.contains("expandedBounds = WindowBounds"))
        assertTrue(overlay.contains("width = dp(MINIMIZED_SIZE_DP)"))
        assertTrue(overlay.contains("height = dp(MINIMIZED_SIZE_DP)"))
        assertTrue(overlay.contains("Icons.Default.MonitorHeart"))
        assertTrue(overlay.contains("Icons.Default.OpenInFull"))
        assertFalse(overlay.contains("Text(\"↘\")"))
        assertTrue(overlay.contains(".size(48.dp)"))
        assertTrue(overlay.contains("constrainToScreen()"))
        assertTrue(overlay.contains("onSizeChanged"))
        assertTrue(overlay.contains("measuredWindowWidth"))
        assertFalse(overlay.contains("?: dp(48)"))
        assertTrue(overlay.contains("fun showCapsule(): Result<Unit>"))
        assertTrue(overlay.contains("windowManager.addView(view, params)"))
        assertTrue(overlay.contains("owner.destroy()"))
        assertTrue(overlay.contains("runOnMain"))
        assertTrue(overlay.contains("MAIN_DISPATCH_TIMEOUT_MS"))
        assertTrue(overlay.contains("if (!handler.post(task))"))
        assertTrue(overlay.contains("handler.removeCallbacks(task)"))
        assertTrue(overlay.contains("MainDispatchCancellationToken"))
        assertTrue(overlay.contains("token.cancel()"))
        assertTrue(overlay.contains("token.ensureActive()"))
        assertTrue(overlay.contains("token.runIfActive"))
        assertTrue(overlay.contains("windowManager.addView(view, params)"))
        assertTrue(overlay.contains("if (token.isCancelled)"))
        assertTrue(overlay.contains("windowManager.removeView(view)"))
        assertTrue(overlay.contains("owner.destroy()"))
        assertTrue(overlay.contains("onClosed()"))
        assertTrue(overlay.contains("Thread.currentThread().interrupt()"))
        assertFalse(overlay.contains("completed.await()"))
        assertTrue(overlay.contains("closeNow(notify = true)"))
        assertTrue(monitor.contains("System.currentTimeMillis()"))
        assertTrue(monitor.contains("@Synchronized"))
        assertTrue(monitor.contains("pendingMode = null"))
        assertTrue(monitor.contains("KeepAliveScope.release(appContext)"))
        assertTrue(keepAlive.contains("PerformanceKeepAliveOwnership.shared.runIfGlobalDisableCanStop"))
        assertTrue(monitor.contains("PerformanceWindowOwnershipState"))
        assertTrue(monitor.contains("windowOwnership.opened(PerformanceWindowMode.CAPSULE)"))
        assertTrue(monitor.contains("windowOwnership.opened(PerformanceWindowMode.CHART)"))
    }

    @Test
    fun toolboxAndPrivacyContractsArePresent() {
        val toolbox = source("com/zfsn/visiodroidstudio/ui/tools/DeveloperToolboxScreen.kt")
        val main = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/MainActivity.kt").readText()
        val privacy = source("com/zfsn/visiodroidstudio/PrivacyPolicyScreen.kt")
        val about = source("com/zfsn/visiodroidstudio/AboutUsScreen.kt")
        assertTrue(toolbox.contains("HEX / UTF-8"))
        assertTrue(toolbox.contains("JSON Lines"))
        assertTrue(main.contains("HEX_UTF8_TOOL"))
        assertTrue(main.contains("JSON_LINES_TOOL"))
        assertTrue(privacy.contains("版本 3.0"))
        assertTrue(privacy.indexOf("十二、AI 协作开发与劳动价值") < privacy.indexOf("十三、联系我们与反馈渠道"))
        assertFalse(about.contains("APK加固器"))
        listOf("权属", "隐私", "稳定访问", "真实描述", "联系人", "互链", "违规移除").forEach {
            assertTrue("missing application rule: $it", about.contains(it))
        }
        val standalone = File(projectRoot(), "standalone-shell/shell-source-standalone/shell/app/src/main/kotlin/com/example/mycompose/shell/PerformanceMonitorContract.kt").readText()
        assertTrue(standalone.contains("FloatingWebWindowManager"))
        assertTrue(standalone.contains("OverlayKeepAliveService"))
    }

    private fun projectRoot(): File = root.parentFile!!.parentFile!!.parentFile!!
}
