package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewInteractionSourceTest {
    private val root = File(System.getProperty("user.dir"), "src/main/kotlin/com/zfsn/visiodroidstudio")

    @Test
    fun snippetEditorKeepsImeCompositionLocalAndAvoidsGlobalWritesPerCharacter() {
        val source = root.resolve("ui/editor/PreviewConsole.kt").readText()
        val snippet = source.substringAfter("private fun SnippetTab(").substringBefore("// 监控标签")
        assertTrue(snippet.contains("TextFieldValue"))
        assertTrue(snippet.contains("rememberSaveable(stateSaver = TextFieldValue.Saver)"))
        assertTrue(snippet.contains("Modifier.imePadding()"))
        assertTrue(snippet.contains("editorValue.composition == null"))
        assertTrue(snippet.contains("delay(300)"))
        assertTrue(snippet.contains("bringIntoViewRequester"))
        assertTrue(snippet.contains("bringIntoView()"))
        assertTrue(snippet.contains("state.snippetText = editorValue.text"))
        assertFalse(snippet.contains("onValueChange = { state.snippetText = it }"))
    }

    @Test
    fun consoleCommandsRenderResetAndClearAsSeparateButtons() {
        val source = root.resolve("ui/editor/PreviewConsole.kt").readText()
        val settings = source.substringAfter("private fun SettingsTab(").substringBefore("// 辅助 Composable")
        assertTrue(settings.contains("Text(\"重置\")"))
        assertTrue(settings.contains("Text(\"清空全部数据\""))
        assertTrue(settings.split("OutlinedButton(").size - 1 >= 2)
        assertFalse(settings.contains("重置并重载"))
        assertFalse(settings.contains("快速排障"))
        assertFalse(settings.contains("能力矩阵"))
    }

    @Test
    fun previewPortDialogUsesStandardAlertDialogLayout() {
        val source = root.resolve("ui/editor/PreviewScreen.kt").readText()
        val dialog = source.substringAfter("private fun PreviewPortDialog(").substringBefore("private fun formatDownloadSize")
        assertTrue(dialog.contains("AlertDialog("))
        assertTrue(dialog.contains("confirmButton ="))
        assertTrue(dialog.contains("dismissButton ="))
        assertFalse(dialog.contains("usePlatformDefaultWidth = false"))
        assertFalse(dialog.contains("textAlign = TextAlign.Center"))
    }

    @Test
    fun runtimePreviewRefreshReusesListeningServiceBeforeFullPreparation() {
        val source = root.resolve("ui/editor/PreviewScreen.kt").readText()
        val refresh = source.substringAfter("val cacheClearOperations").substringBefore("val clearSvgCache")

        assertTrue(refresh.contains("if (!force)"))
        assertTrue(refresh.contains("webView.reload()"))
        assertTrue(refresh.contains("clearCache(true)"))
        assertTrue(refresh.contains("WebStorage.getInstance().deleteAllData()"))
        assertTrue(refresh.contains("CookieManager.getInstance().removeAllCookies"))
        assertTrue(refresh.contains("caches.keys()"))
        assertTrue(refresh.contains("cacheClearOperations.begin"))
        assertTrue(refresh.contains("evaluateJavascript"))
        assertTrue(refresh.contains("javascriptCompleted(operation.token"))
        assertTrue(refresh.contains("cookieCompleted(operation.token"))
        assertFalse(refresh.contains("addJavascriptInterface"))
        assertFalse(refresh.contains("VDSCacheClear"))
        assertTrue(refresh.contains("webViewGeneration++"))
        assertTrue(refresh.contains("forceRefreshKey++"))
        assertTrue(refresh.indexOf("webViewGeneration++") < refresh.indexOf("forceRefreshKey++"))
        assertTrue(refresh.indexOf("forceRefreshKey++") < refresh.indexOf("预览缓存已清除"))
        assertFalse(refresh.contains("onRefresh()"))
    }

    @Test
    fun forcedCacheClearHasBoundedTimeoutAndRebuildFallback() {
        val source = root.resolve("ui/editor/PreviewScreen.kt").readText()
        val timeout = source.substringAfter("val cacheClearOperations")
            .substringBefore("val nodeController")

        assertTrue(timeout.contains("delay(PREVIEW_CACHE_CLEAR_TIMEOUT_MILLIS)"))
        assertTrue(timeout.contains("cacheClearOperations.timeout"))
        assertTrue(timeout.contains("webViewGeneration++"))
        assertTrue(timeout.contains("loadKey = completion.operation.loadKey + 1"))
    }

    @Test
    fun previewTimeoutStopsNavigationAndCancelsPendingAcquire() {
        val source = root.resolve("ui/editor/PreviewScreen.kt").readText()
        val timeout = source.substringAfter("LaunchedEffect(loadingState.currentToken").substringBefore("val consoleSnapshotNeeded")

        assertTrue(timeout.contains("webViewRef?.stopLoading()"))
        assertTrue(timeout.contains("DatabaseSessionCoordinator.cancelPhpOnlyAcquire"))
        assertTrue(timeout.contains("nodeServerHelper.cancelAcquire()"))
    }
}
