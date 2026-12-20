package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Task2SvgPreviewSourceTest {
    private val appRoot = File(System.getProperty("user.dir"))
    private val editor = appRoot.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/EditorScreen.kt").readText()
    private val preview = appRoot.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt").readText()

    private fun balancedBlockFrom(source: String, marker: String): String {
        val markerIndex = source.indexOf(marker)
        assertTrue("Missing marker: $marker", markerIndex >= 0)
        val start = source.indexOf('{', markerIndex)
        var depth = 0
        for (index in start until source.length) {
            when (source[index]) {
                '{' -> depth++
                '}' -> if (--depth == 0) return source.substring(start, index + 1)
            }
        }
        throw AssertionError("Unbalanced block: $marker")
    }

    private fun assertOrdered(source: String, first: String, second: String) {
        val firstIndex = source.indexOf(first)
        val secondIndex = source.indexOf(second)
        assertTrue("Expected '$first' before '$second'", firstIndex >= 0 && secondIndex > firstIndex)
    }

    @Test
    fun svgCanvasUsesCoilSvgDecoderWithoutWebViewFileAccess() {
        val canvas = editor.substring(editor.indexOf("private fun SvgPreviewCanvas("), editor.indexOf("private fun SvgModeToggle("))

        assertTrue(canvas.contains("AsyncImage("))
        assertTrue(canvas.contains("SvgDecoder.Factory()"))
        assertTrue(canvas.contains("memoryCacheKey(svgCacheKey)"))
        assertTrue(canvas.contains("diskCacheKey(svgCacheKey)"))
        assertTrue(canvas.contains("onDoubleTap"))
        assertTrue(canvas.contains("onError ="))
        assertTrue(canvas.contains("SVG 预览加载失败"))
        assertFalse(canvas.contains("WebView"))
        assertFalse(canvas.contains("allowFileAccess"))
        assertFalse(canvas.contains("loadDataWithBaseURL"))
    }

    @Test
    fun previewSeparatesStableIdentityFromContentRevisionAndHasSingleRefreshEntry() {
        assertTrue(preview.contains("val previewIdentity = remember("))
        assertTrue(preview.contains("val contentRevision = request.contentRevision"))
        val identityBlock = preview.substring(preview.indexOf("val previewIdentity = remember("), preview.indexOf("var previewDocumentState"))
        assertFalse(identityBlock.contains("sourceContent"))
        assertFalse(identityBlock.contains("hashCode"))

        val refreshIcon = preview.indexOf("Icon(Icons.Default.Refresh, contentDescription = \"刷新预览\")")
        val refreshButton = preview.lastIndexOf("IconButton(onClick = {", refreshIcon)
        assertTrue(refreshIcon >= 0)
        assertTrue(refreshButton >= 0)
        val refreshBlock = preview.substring(refreshButton, refreshIcon)
        assertTrue(refreshBlock.contains("refreshPreview(force = false)"))
        assertFalse(refreshBlock.contains("reload()"))
        assertFalse(refreshBlock.contains("manualReloadCount++"))
        val refreshCondition = preview.lastIndexOf("if (request.contentType != PreviewContentType.NODEJS || !nodeRunScriptMode)", refreshButton)
        val refreshEntry = preview.substring(refreshCondition, preview.indexOf("Box {", refreshIcon))
        assertTrue(refreshEntry.contains("request.contentType != PreviewContentType.NODEJS || !nodeRunScriptMode"))
    }

    @Test
    fun webViewClientUsesStartedNavigationSessionForFinishAndAsyncTitle() {
        val client = preview.substring(
            preview.indexOf("webViewClient = object : WebViewClient()"),
            preview.indexOf("webChromeClient = object : WebChromeClient()")
        )

        assertTrue(client.contains("previewSessionTracker.onPageStarted(url, loadCallback)"))
        assertTrue(client.contains("val navigationSession = previewSessionTracker.resolveCurrent(url)"))
        assertTrue(client.contains("previewSessionTracker.isLatest(navigationSession)"))
        assertTrue(client.contains("previewSessionTracker.isLatest(navigationSession)"))
        val pageStarted = client.substringAfter("override fun onPageStarted").substringBefore("override fun onPageFinished")
        assertTrue(pageStarted.indexOf("if (navigationSession == null) return") < pageStarted.indexOf("invalidatePendingDocumentCallbacks()"))
        assertFalse(client.contains("val latestSession = view.tag"))
        assertFalse(client.contains("val titleSession = view?.tag"))
    }

    @Test
    fun portDialogUsesNaturalTextAlignmentAndCompactStatusChip() {
        val dialog = preview.substringAfter("private fun PreviewPortDialog(").substringBefore("private fun formatDownloadSize")
        assertTrue(dialog.contains("AlertDialog("))
        assertFalse(dialog.contains("textAlign = TextAlign.Center"))
        val portChip = preview.substringAfter("if (request.contentType == PreviewContentType.NODEJS || request.contentType == PreviewContentType.PHP) {")
            .substringBefore("IconButton(onClick = {")
        assertTrue(portChip.contains(".wrapContentWidth()"))
        assertTrue(portChip.contains(".widthIn("))
        assertTrue(portChip.contains(".height(32.dp)"))
        assertFalse(portChip.contains(".clickable"))
        assertTrue(portChip.contains("padding(horizontal = 12.dp"))
        assertTrue(preview.contains("textAlign = TextAlign.Center"))
        assertFalse(portChip.contains(".width(previewStatusWidth)"))
    }

    @Test
    fun loadingUsesThemeSurfaceAndFinishesWithNavigation() {
        assertTrue(preview.contains("val previewSurfaceColor = MaterialTheme.colorScheme.surface"))
        assertTrue(preview.contains("previewSurfaceColor.toArgb()"))
        assertTrue(preview.contains(".background(MaterialTheme.colorScheme.surface)"))
        assertTrue(preview.contains("loadingState = loadingState.settled(navigationSession)"))
        assertFalse(preview.contains("hideAtMillis"))
        assertFalse(preview.contains("settlingNavigation"))
        assertFalse(preview.contains("+ 300L"))
        assertTrue(preview.contains("webViewRef === this"))
        assertTrue(preview.contains("PreviewLoadingOverlay(isLoading = loadingState.isLoading, isFirstLoad = isFirstLoad)"))
        assertFalse(preview.contains("isFirstLoad && loadingState.isLoading"))
    }

    @Test
    fun previewKeepsExplicitEmptyContentAndRestoresWebViewBeforeLoading() {
        assertFalse(preview.contains("request.sourceContent.ifBlank { request.sourceFile.safeReadText() }"))
        assertTrue(preview.contains("restoredWebViewState by remember"))
        assertTrue(preview.contains("restoreState(webViewState) != null"))
        assertTrue(preview.contains("if (!restoredWebViewState)"))
        val release = preview.substringAfter("onRelease = { webView ->").substringBefore("runCatching { webView.destroy() }")
        assertTrue(release.contains("webView.saveState(webViewState)"))
        val downloadListener = balancedBlockFrom(preview, "setDownloadListener {")
        assertFalse(downloadListener.contains("restoreState("))
        val factory = balancedBlockFrom(preview, "WebView(ctx).apply {")
        assertTrue(factory.indexOf("setDownloadListener {") < factory.indexOf("restoreState(webViewState)"))
    }

    @Test
    fun preparationTimeoutAndRuntimeFailuresEndOwnedLoadingWithFeedback() {
        assertTrue(preview.contains("LaunchedEffect(loadingState.currentToken, loadingState.preparationDeadlineMillis)"))
        assertTrue(preview.contains("loadingState.preparationTimedOut(preparationToken)"))
        assertTrue(preview.contains("withTimeout(PREVIEW_PREPARATION_TIMEOUT_MILLIS)"))
        assertTrue(preview.contains("if (serverPort <= 0)"))
        assertTrue(preview.contains("snackbarHostState.showSnackbar"))
        assertTrue(preview.contains("loadingState.runtimeFailed(preparationToken)"))
        assertTrue(preview.contains("loadingState.ownsPreparation(preparationToken)"))
        assertTrue(preview.contains("withTimeout(PREVIEW_PREPARATION_TIMEOUT_MILLIS) {\n                        withContext(Dispatchers.IO) { nodeServerHelper.buildStartupErrorHtml() }"))
        assertTrue(preview.contains("withTimeout(PREVIEW_PREPARATION_TIMEOUT_MILLIS) {\n                        withContext(Dispatchers.IO) { phpServerHelper.buildStartupErrorHtml() }"))

        val runtimeEffect = balancedBlockFrom(preview, "LaunchedEffect(previewDocumentState.loadKey, phpRecoveryCount, nodeRestartKey, forceRefreshKey)")
        val timeoutCatch = "catch (timeout: TimeoutCancellationException)"
        val cancellationCatch = "catch (cancelled: kotlinx.coroutines.CancellationException)"
        assertOrdered(runtimeEffect, timeoutCatch, cancellationCatch)
        assertTrue(runtimeEffect.contains("启动超时"))
        assertTrue(runtimeEffect.contains("渲染超时"))
    }

    @Test
    fun nodeScriptPreparationIsTimedAndOwnedBeforeTerminalSideEffects() {
        val nodeScript = balancedBlockFrom(preview, "if (nodeRunScriptMode) {")
        assertTrue(nodeScript.contains("nodeServerHelper.prepareScriptSession("))
        assertFalse(nodeScript.contains("nodeServerHelper.runScript("))
        assertOrdered(nodeScript, "if (!ownsPreparation()) return@LaunchedEffect", "nodeServerHelper.startScript(session,")
        assertOrdered(nodeScript, "nodeServerHelper.startScript(session,", "withTimeout(PREVIEW_PREPARATION_TIMEOUT_MILLIS)")
        assertTrue(nodeScript.contains("while (!nodeServerHelper.isScriptReady(session))"))
        assertTrue(nodeScript.contains("delay(NODE_SCRIPT_READY_POLL_MILLIS)"))
        assertOrdered(nodeScript, "catch (timeout: TimeoutCancellationException)", "catch (cancelled: kotlinx.coroutines.CancellationException)")
        assertTrue(nodeScript.contains("Node.js 脚本启动超时"))
        val timeoutCatch = nodeScript.substringAfter("catch (timeout: TimeoutCancellationException)")
            .substringBefore("catch (cancelled: kotlinx.coroutines.CancellationException)")
        assertTrue(timeoutCatch.contains("nodeServerHelper.stopScript(session)"))
        assertTrue(nodeScript.contains("loadingState.runtimeFailed(preparationToken)"))
        assertFalse(nodeScript.contains("loadingState.runtimeFailed()"))
        val afterReady = nodeScript.substringAfter("while (!nodeServerHelper.isScriptReady(session))")
        assertOrdered(afterReady, "if (!ownsPreparation())", "startNodePolling(session)")
        assertOrdered(afterReady, "if (!ownsPreparation())", "nodeScriptSession = session")
        assertOrdered(afterReady, "if (!ownsPreparation())", "renderedResult = PreviewRenderResult")
        val polling = balancedBlockFrom(preview, "fun startNodePolling(session: NodeScriptSession)")
        assertTrue(polling.contains("nodeController.started(session.sessionId)"))
    }

    @Test
    fun phpRelativeUrlIsTimedAndOwnedBeforeBridgeAndLoadSideEffects() {
        val php = preview.substringAfter("if (request.contentType == PreviewContentType.PHP) {")
            .substringBefore("val result = try {")
        assertOrdered(php, "withTimeout(PREVIEW_PREPARATION_TIMEOUT_MILLIS)", "PHPServerHelper.relativeUrl(")
        assertTrue(php.contains("PHP 预览地址生成超时"))
        val relativeUrlIndex = php.indexOf("PHPServerHelper.relativeUrl(")
        val afterRelativeUrl = php.substring(relativeUrlIndex)
        assertOrdered(afterRelativeUrl, "if (!ownsPreparation()) return@LaunchedEffect", "val wv = webViewRef")
        assertOrdered(afterRelativeUrl, "if (!ownsPreparation()) return@LaunchedEffect", "installBridgeSession(wv, titleSession)")
        assertOrdered(afterRelativeUrl, "if (!ownsPreparation()) return@LaunchedEffect", "wv.tag = titleSession")
        assertOrdered(afterRelativeUrl, "if (!ownsPreparation()) return@LaunchedEffect", "wv.loadUrl(titleSession.url ?: phpUrl)")
    }

    @Test
    fun allWebViewCallbacksUseOwnershipGuard() {
        val client = preview.substring(
            preview.indexOf("webViewClient = object : WebViewClient()"),
            preview.indexOf("webChromeClient = object : WebChromeClient()")
        )
        listOf(
            "override fun onPageStarted",
            "override fun onPageFinished",
            "override fun onReceivedError(view: WebView?, request:",
            "override fun onReceivedHttpError"
        ).forEach { marker ->
            assertTrue(balancedBlockFrom(client, marker).contains("ownsCurrentPreviewCallback("))
        }
        assertTrue(preview.contains("catch (cancelled: kotlinx.coroutines.CancellationException)"))
        assertTrue(preview.contains("throw cancelled"))
        assertFalse(preview.contains("postVisualStateCallback"))
    }

    @Test
    fun navigationCompletionEndsLoadingWithoutFixedDelay() {
        val pageFinished = balancedBlockFrom(preview, "override fun onPageFinished")
        assertTrue(pageFinished.contains("loadingState = loadingState.settled(navigationSession)"))
        assertFalse(pageFinished.contains("delay("))
    }

    @Test
    fun navigationTimeoutReportsAndCannotBeReversedByLateCompletion() {
        val timeoutEffect = balancedBlockFrom(preview, "LaunchedEffect(loadingState.activeNavigation)")
        assertTrue(timeoutEffect.contains("consoleState.addSystemLog("))
        assertTrue(timeoutEffect.contains("预览页面加载超时"))
        assertTrue(timeoutEffect.contains("snackbarHostState.showSnackbar("))
        val pageFinished = balancedBlockFrom(preview, "override fun onPageFinished")
        assertTrue(pageFinished.contains("previewSessionTracker.claimCompletion(navigationSession)"))
    }

    @Test
    fun sessionSideEffectCallbacksRequireCurrentOwner() {
        val client = preview.substring(
            preview.indexOf("webViewClient = object : WebViewClient()"),
            preview.indexOf("webChromeClient = object : WebChromeClient()")
        )
        assertTrue(balancedBlockFrom(client, "override fun shouldOverrideUrlLoading").contains("ownsCurrentWebView("))

        val chrome = preview.substringAfter("val chromeOwner = this").substringBefore("setDownloadListener {")
        listOf(
            "override fun onJsAlert",
            "override fun onJsConfirm",
            "override fun onJsPrompt",
            "override fun onJsBeforeUnload",
            "override fun onCreateWindow",
            "override fun onPermissionRequest",
            "override fun onPermissionRequestCanceled",
            "override fun onGeolocationPermissionsShowPrompt",
            "override fun onGeolocationPermissionsHidePrompt",
            "override fun onShowFileChooser"
        ).forEach { marker ->
            assertTrue("Missing owner guard in $marker", balancedBlockFrom(chrome, marker).contains("ownsCurrentWebView("))
        }
    }

    @Test
    fun navigationHistoryAndLoadingFollowGenerationContracts() {
        assertFalse(preview.contains("request.hasGesture()"))
        assertFalse(preview.contains("userDocumentHistoryDepth"))
        assertFalse(preview.contains("var isLoading"))
        assertFalse(preview.contains("var awaitingFinalPage"))
        assertTrue(preview.contains("copyBackForwardList()"))
        assertTrue(preview.contains("recordRoot("))
        assertTrue(preview.contains("hasUserDocumentHistory("))
        assertTrue(preview.contains("fun navigateBackOrExit()"))
        assertTrue(preview.contains("navigationIcon = {\n                        IconButton(onClick = ::navigateBackOrExit)"))
        assertTrue(preview.contains("loadingState.activeNavigation"))
        assertTrue(preview.contains("delay((navigation.deadlineMillis - System.currentTimeMillis()).coerceAtLeast(0L))"))
    }

    @Test
    fun activityResultsAndJsDialogsAreGenerationScoped() {
        assertTrue(preview.contains("PreviewActivityRequestTracker"))
        assertTrue(preview.contains("advanceGeneration(currentPreviewLoadKey)"))
        assertTrue(preview.contains("ticket.requestId"))
        assertTrue(preview.contains("ticket.generation"))
        assertTrue(preview.contains("tracker.complete(ticket.requestId, ticket.generation)"))
        assertTrue(preview.contains("activityResultLaunchers.remove(requestKey)?.unregister()"))
        assertFalse(preview.contains("rememberLauncherForActivityResult"))
        listOf(
            "single-file",
            "multiple-file",
            "permission",
            "geolocation",
            "camera",
            "camera-permission",
            "image-picker"
        ).forEach { channel -> assertTrue(preview.contains("\"$channel\"")) }
        assertFalse(preview.contains("FileTickets"))
        assertFalse(preview.contains("permissionTickets"))
        assertFalse(preview.contains("geoTickets"))
        assertFalse(preview.contains("cameraTickets"))
        assertFalse(preview.contains("imagePickerTickets"))
        assertTrue(preview.contains("fun cancelPendingJsResults()"))
        val generationEffect = preview.substringAfter("LaunchedEffect(previewDocumentState.loadKey)").substringBefore("LaunchedEffect(loadingState.activeNavigation)")
        assertTrue(generationEffect.contains("cancelPendingJsResults()"))
        val release = preview.substringAfter("onRelease = { webView ->").substringBefore("runCatching { webView.destroy() }")
        assertTrue(release.contains("cancelPendingJsResults()"))
    }

    @Test
    fun moveInvalidatesOpenTransactionAndRevealsConcreteDestination() {
        val move = editor.substringAfter("fileToMove?.let { file ->").substringBefore("if (showCreateDialog)")
        assertTrue(move.contains("openFileRequestId++"))
        assertTrue(move.contains("revealTreeTarget(canonicalDestDir, dest.absolutePath)"))
    }
}
