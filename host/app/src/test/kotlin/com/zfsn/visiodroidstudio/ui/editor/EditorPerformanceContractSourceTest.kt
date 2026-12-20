package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EditorPerformanceContractSourceTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    private fun source(name: String) = File(
        appRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/$name"
    ).readText()

    private val editor = source("ui/editor/EditorScreen.kt")
    private val sessionSkeleton = source("ui/editor/EditorSessionSkeleton.kt")
    private val snapshotCoordinator = source("ui/editor/EditorSnapshotCoordinator.kt")
    private val fileTree = source("ui/editor/EditorFileTree.kt")
    private val previewConsole = source("ui/editor/PreviewConsole.kt")
    private val previewScreen = source("ui/editor/PreviewScreen.kt")
    private val search = source("ui/editor/EditorSearchBar.kt")
    private val languageManager = source("ui/editor/EditorLanguageManager.kt")
    private val application = source("VisioDroidStudioApp.kt")

    @Test
    fun coldStartKeepsSkeletonChromeUntilCompleteHighlightedSessionIsPublished() {
        assertTrue(editor.contains("restoreEditorSessionSkeleton("))
        assertTrue(editor.contains("val sessionSkeleton = remember("))
        assertTrue(editor.contains("val preferredStartFile = remember(projectPath, initialFilePath)"))
        assertTrue(editor.contains("preferredInitialFile(projectPath, initialFilePath) ?: File(initialFilePath)"))
        assertTrue(editor.contains("startFile = preferredStartFile"))
        assertTrue(editor.contains("mutableStateOf(sessionSkeleton.currentFile)"))
        assertTrue(editor.contains("mutableStateOf(sessionSkeleton.sessionReady)"))
        assertTrue(editor.contains("sessionSkeleton.tabs.associate"))
        assertTrue(editor.contains("val editorLanguageReadiness = remember(projectPath)"))
        assertTrue(editor.contains("editorTextCanBeRevealed("))
        assertTrue(editor.contains("editor.visibility = if (textCanBeRevealed) View.VISIBLE else View.INVISIBLE"))
        assertTrue(editor.contains("pooled.visibility = if (textCanBeRevealed) View.VISIBLE else View.INVISIBLE"))
        assertTrue(editor.contains("if (!textCanBeRevealed)"))
        assertTrue(editor.contains("EditorLanguageStatus.PENDING"))
        assertTrue(editor.contains("EditorLanguageStatus.HIGHLIGHTED"))
        assertTrue(editor.contains("EditorLanguageStatus.PLAIN_TEXT"))
        assertTrue(sessionSkeleton.contains("canonicalFile"))
        assertTrue(sessionSkeleton.contains("MAX_RESTORED_EDITOR_TABS"))
        assertTrue(sessionSkeleton.contains("internal fun preferredInitialFile(projectPath: String, initialFilePath: String): File?"))
        assertFalse(sessionSkeleton.contains("readText("))
        assertTrue(editor.contains("data class LoadedEditorSession"))
        assertTrue(editor.contains("loadEditorSession("))
        assertTrue(editor.contains("Snapshot.withMutableSnapshot"))
        assertTrue(editor.contains("projectType = session.projectType"))
        assertTrue(editor.contains("loadEditorSessionOrFallback("))
        assertTrue(editor.contains("val languageRuntimeAvailable = try"))
        assertTrue(editor.contains("catch (cancelled: CancellationException)"))
        assertTrue(editor.contains("languageRuntimeReady = languageRuntimeAvailable"))
        assertFalse(editor.contains("restorePersistedOpenTabs("))
        assertFalse(editor.contains("tabsInitialized"))
        assertTrue(editor.contains("var sessionReady"))
        assertFalse(editor.contains("if (!sessionReady) {\n        Box(modifier = Modifier.fillMaxSize()"))
        assertTrue(editor.contains("if (!sessionReady || !openedTabs.containsKey(currentFile.absolutePath))"))
        assertTrue(editor.contains("val generation = ++sessionGeneration"))
        assertTrue(editor.contains("if (generation != sessionGeneration) return@LaunchedEffect"))
        val openFileBody = editor.substringAfter("fun openFile(target: File, addToHistory: Boolean = true) {")
            .substringBefore("\n    fun openByHistory")
        assertTrue(openFileBody.indexOf("loadInitialEditorState(") < openFileBody.indexOf("val generation = ++sessionGeneration"))
        assertFalse(openFileBody.substringBefore("if (!loaded.exists)").contains("sessionGeneration++"))
        assertTrue(openFileBody.contains("generation != sessionGeneration"))
        assertTrue(editor.contains("tabListState.scrollToItem(activeTabIndex)"))
        assertTrue(editor.contains("sessionSkeleton.isEmpty && openedTabs.isEmpty()"))
        assertTrue(editor.contains("项目中暂无可编辑文件"))
        assertTrue(editor.contains("if (sessionSkeleton.isEmpty)"))
        assertTrue(editor.contains("minOf(array.length(), MAX_RESTORED_EDITOR_TABS)"))
    }

    @Test
    fun emptySessionPlaceholderDoesNotExposeRealFileActions() {
        assertTrue(editor.contains("val hasRealCurrentFile = openedTabs.containsKey(currentFile.absolutePath)"))
        assertTrue(editor.contains("val isEditableTextFile = hasRealCurrentFile && currentFileViewType == FileViewType.TEXT"))
        assertTrue(editor.contains("if (uiShowFilenameInBar && hasRealCurrentFile)"))
        assertTrue(editor.contains("EditorTopActionId.RUN -> IconButton(onClick = { runProject() }, enabled = hasRealCurrentFile)"))
        assertTrue(editor.contains("onLocateCurrentFile = if (hasRealCurrentFile)"))
        assertTrue(editor.contains("text = { Text(\"全部保存\") },\n                                              enabled = hasOpenTabs"))
        assertTrue(editor.contains("text = { Text(\"复制当前文件路径\") },\n                                              enabled = hasRealCurrentFile"))
        assertTrue(editor.contains("text = { Text(\"设为默认启动文件\") },\n                                              enabled = hasRealCurrentFile"))
        assertTrue(editor.contains("visible = showSearchBar && hasRealCurrentFile"))
        assertTrue(editor.contains("if (showJumpLineDialog && hasRealCurrentFile)"))
    }

    @Test
    fun firstRealTextOpenRecoversLanguageRuntimeWithoutStalePublication() {
        val openFileBody = editor.substringAfter("fun openFile(target: File, addToHistory: Boolean = true) {")
            .substringBefore("\n    fun openByHistory")

        assertTrue(openFileBody.contains("val generation = ++sessionGeneration"))
        assertTrue(openFileBody.contains("loaded.viewType == FileViewType.TEXT"))
        assertTrue(openFileBody.contains("languageRuntimeReady == false"))
        assertTrue(openFileBody.contains("openedTabs.values.none"))
        assertTrue(openFileBody.contains("EditorLanguageManager.awaitInitialized(context)"))
        assertTrue(openFileBody.contains("catch (cancelled: CancellationException)"))
        assertTrue(openFileBody.contains("throw cancelled"))
        assertTrue(openFileBody.contains("requestId != openFileRequestId || generation != sessionGeneration"))
        assertTrue(openFileBody.contains("languageRuntimeReady = recoveredLanguageRuntime"))
        assertTrue(openFileBody.contains("EditorLanguageManager.applyTheme(editorDark)"))
        assertTrue(
            openFileBody.indexOf("languageRuntimeReady = recoveredLanguageRuntime") <
                openFileBody.indexOf("currentFile = target")
        )
        assertTrue(editor.contains("EditorLanguageStatus.HIGHLIGHTED"))
        assertTrue(editor.contains("EditorLanguageStatus.PLAIN_TEXT"))
    }

    @Test
    fun languageInitializationIsRetryableAndEditorJobsAreIdentitySafeLatestWins() {
        val plainTextFallbackBody = editor.substringAfter("fun publishPlainText() {")
            .substringBefore("\n        runCatching")

        assertTrue(application.contains("EditorLanguageManager.prewarm(this)"))
        assertTrue(languageManager.contains("fun prewarm(context: Context)"))
        assertTrue(languageManager.contains("suspend fun awaitInitialized"))
        assertTrue(languageManager.contains("ConcurrentHashMap<CodeEditor, Job>"))
        assertTrue(languageManager.contains("start = CoroutineStart.LAZY"))
        assertTrue(languageManager.contains("pendingJobs.put(editor, job)?.cancel()"))
        assertTrue(languageManager.contains("pendingJobs.remove(editor, job)"))
        assertTrue(languageManager.contains("fun release(editor: CodeEditor)"))
        assertTrue(languageManager.contains("loadedGrammarCount > 0"))
        assertTrue(languageManager.contains("optJSONArray(\"languages\")?.length()"))
        assertTrue(languageManager.contains("tryLoadGrammars(context, languagesJsonPath)"))
        assertFalse(languageManager.contains("tryLoadGrammars(languagesJsonPath)) {\n                1"))
        assertTrue(languageManager.contains("if (!darkThemeRegistered || !lightThemeRegistered)"))
        assertTrue(languageManager.contains("onFailure: (() -> Unit)?"))
        assertTrue(languageManager.contains("onPlainText: (() -> Unit)?"))
        assertTrue(languageManager.contains("runCatching { onPlainText?.invoke() }"))
        assertTrue(languageManager.contains("pendingJobs[editor] === job"))
        assertFalse(languageManager.contains("identityHashCode"))
        assertFalse(plainTextFallbackBody.contains("appliedEditorAppearance.remove(editor)"))
    }

    @Test
    fun fileIoTypeDetectionAndPreviewFallbackStayOffMain() {
        assertTrue(editor.contains("val fileViewTypes = remember"))
        assertTrue(editor.contains("suspend fun writeEditorFile"))
        assertTrue(editor.contains("suspend fun capturePreviewRequest"))
        assertTrue(editor.contains("suspend fun saveFile"))
        assertTrue(editor.contains("suspend fun reloadFileFromDisk"))
        assertTrue(editor.contains("val fileIoMutexes = remember"))
        assertTrue(editor.contains("fileIoMutex.withLock"))
        assertTrue(editor.contains("stillMatchesSavedContent"))
        assertTrue(editor.contains("stillMatchesLoadedContent"))
        assertFalse(editor.contains("fileReloadMutexes"))
        assertFalse(editor.contains("fileSaveMutexes"))
        assertTrue(editor.contains("if (viewType != FileViewType.TEXT) return@withLock false"))
    }

    @Test
    fun androidViewUpdateUsesPerEditorAppearanceAndToolbarSnapshots() {
        assertTrue(editor.contains("data class EditorAppearanceSnapshot"))
        assertTrue(editor.contains("appliedEditorAppearance[editor] == snapshot"))
        assertTrue(editor.contains("data class TextActionToolbarSnapshot"))
        assertTrue(editor.contains("appliedTextActionToolbars[editor] == snapshot"))
        assertTrue(editor.contains("lastAppliedFontSizes[editor]"))
        assertFalse(editor.contains("lastAppliedFontSizeRef"))
    }

    @Test
    fun editorLifecycleReleasesLanguageJobsAndUsesEventsInsteadOfPolling() {
        assertTrue(editor.contains("EditorLanguageManager.release(editor)"))
        assertTrue(editor.contains("ContentChangeEvent"))
        assertTrue(editor.contains("SelectionChangeEvent"))
        assertTrue(editor.contains("WeakHashMap<CodeEditor, String>"))
        assertTrue(editor.contains("editorPaths[editor]"))
        assertTrue(editor.contains("editorPaths.remove(editor)"))
        assertFalse(editor.contains("delay(800)"))
    }

    @Test
    fun searchSubscribesOnlyWhenVisibleAndTreatsPlainQueriesLiterally() {
        assertTrue(search.contains("if (visible && query.isNotBlank())"))
        assertTrue(search.contains("SearchContentEffect("))
        assertTrue(search.contains("Pattern.quote(text)"))
        assertTrue(search.contains("withContext(Dispatchers.Default)"))
        assertTrue(editor.contains("contentVersion = if (showSearchBar) editorContentVersion else 0"))
        assertFalse(search.contains("LaunchedEffect(query, caseSensitive, useRegex, wholeWord, contentVersion)"))
    }

    @Test
    fun contentChangesKeepSoraOwnershipAndDebounceStringSnapshots() {
        val contentChangedBody = editor
            .substringAfter("fun onEditorContentChanged(editor: CodeEditor) {")
            .substringBefore("\n    fun onEditorSelectionChanged")

        assertTrue(editor.contains("val snapshotCoordinator = remember(scope, projectPath)"))
        assertTrue(editor.contains("val editorInstances = remember(projectPath)"))
        assertTrue(editor.contains("val editorPaths = remember(projectPath)"))
        assertTrue(editor.contains("val pendingFocusRunnables = remember(projectPath)"))
        assertTrue(editor.contains("val lastPersistedDrafts = remember(projectPath)"))
        assertTrue(editor.contains("val draftWriteJobs = remember(projectPath)"))
        assertTrue(editor.contains("val draftIoMutexes = remember(projectPath)"))
        assertTrue(editor.contains("DisposableEffect(projectPath, snapshotCoordinator, draftPersistenceJob)"))
        assertTrue(editor.contains("val projectEditorInstances = editorInstances"))
        assertTrue(editor.contains("val projectEditorPaths = editorPaths"))
        assertFalse(editor.contains("DisposableEffect(Unit)"))
        assertTrue(contentChangedBody.contains("if (showSearchBar) editorContentVersion++"))
        assertTrue(contentChangedBody.contains("snapshotCoordinator.submit("))
        assertTrue(contentChangedBody.contains("snapshot = { editor.text.toString() }"))
        assertTrue(contentChangedBody.contains("publish = publish@ { text ->"))
        assertFalse(contentChangedBody.substringBefore("snapshotCoordinator.submit(").contains("toString()"))
        assertTrue(
            editor.lineSequence()
                .filter { it.contains("editorContentVersion++") }
                .all { it.contains("if (showSearchBar)") }
        )
        assertFalse(editor.contains("contentSnapshotJobs"))
        assertTrue(editor.contains("snapshotCoordinator.cancel(path)"))
        assertTrue(editor.contains("snapshotCoordinator.flush(key)"))
        assertTrue(editor.contains("snapshotCoordinator.flushAll()"))
        assertTrue(editor.contains("oldDraft.copyTo(newDraft, overwrite = true)"))
        assertTrue(editor.contains("addAll(openedTabs.keys)"))
        assertTrue(editor.contains("addAll(editorInstances.keys)"))
        assertTrue(editor.contains("addAll(draftWriteJobs.keys)"))
        assertTrue(editor.contains("addAll(lastPersistedDrafts.keys)"))
        assertTrue(editor.contains("addAll(draftIoMutexes.keys)"))
        assertTrue(editor.contains("draftPersistenceJob.complete()"))
        assertFalse(editor.contains("runBlocking"))
        assertFalse(editor.contains("draftPersistenceScope.cancel()"))
        assertTrue(snapshotCoordinator.contains("@MainThread"))
        assertTrue(snapshotCoordinator.contains("val snapshot: () -> String"))
        assertTrue(snapshotCoordinator.contains("val publish: (String) -> Unit"))
        assertTrue(snapshotCoordinator.contains("currentCoroutineContext().isActive"))
        assertTrue(snapshotCoordinator.contains("delay(200)"))
        assertTrue(snapshotCoordinator.contains("pendingByPath.remove(path)?.job?.cancel()"))
        assertFalse(snapshotCoordinator.contains("runBlocking"))
    }

    @Test
    fun fileTreeRefreshPublishesOneBoundedSnapshotAndRowsDoNoFileScanningOrRevealEffects() {
        assertTrue(fileTree.contains("withContext(Dispatchers.IO) {\n            buildFileTreeSnapshot"))
        assertTrue(fileTree.contains("childrenByDirectory"))
        assertTrue(fileTree.contains("allDirPaths"))
        assertTrue(fileTree.contains("selectablePaths"))
        assertTrue(fileTree.contains("contentWidthDp"))
        assertTrue(fileTree.contains("Snapshot.withMutableSnapshot"))
        assertTrue(fileTree.contains("treeSnapshot?.truncated == true"))
        assertFalse(fileTree.contains("listFiles("))
        assertFalse(fileTree.contains("LaunchedEffect(revealTrigger, currentFilePath)"))
    }

    @Test
    fun consoleBridgeParsesOnBoundedSerialQueueAndPublishesMainThreadBatches() {
        assertTrue(previewConsole.contains("Executors.newSingleThreadExecutor"))
        assertTrue(previewConsole.contains("DEBUG_BRIDGE_QUEUED_BYTES_LIMIT"))
        assertTrue(previewConsole.contains("generation.incrementAndGet()"))
        assertTrue(previewConsole.contains("Snapshot.withMutableSnapshot"))
        assertTrue(previewConsole.contains("MAX_BRIDGE_APPLY_BATCH"))
        assertTrue(previewConsole.contains("fun clearLogs()"))
        assertTrue(previewConsole.contains("fun clearAll()"))
        assertFalse(previewConsole.contains("mainHandler.post {\n            try {\n                parseAndApply(payload)"))
        assertFalse(previewConsole.contains("LaunchedEffect(prefsReady, state.buttonOffset"))
        assertTrue(previewConsole.contains("onDragEnd = ::persistButtonPosition"))
        assertTrue(previewConsole.contains("onDragCancel = ::persistButtonPosition"))
    }

    @Test
    fun consoleSamplingAndSnapshotsFollowNativeAndPageVisibilityLifecycle() {
        assertTrue(previewConsole.contains("visibilitychange"))
        assertTrue(previewConsole.contains("window.__vds_console_configure__"))
        assertTrue(previewConsole.contains("document.hidden"))
        assertTrue(previewConsole.contains("stopPerfTimer"))
        assertTrue(previewConsole.contains("scheduleSnapshot"))
        assertTrue(previewScreen.contains("buildConsoleRuntimeConfigScript"))
        assertTrue(previewScreen.contains("consoleState.expanded"))
        assertTrue(previewScreen.contains("consoleState.currentTab"))
    }

    @Test
    fun previewForwardsMemoryAndPerformancePanelExplainsEveryMetric() {
        val monitor = source("performance/PerformanceMonitor.kt")
        val overlay = source("performance/PerformanceOverlayWindowManager.kt")

        assertTrue(previewScreen.contains("memoryMb = sample.memoryMb.takeIf { it > 0f }"))
        assertTrue(previewScreen.contains("performanceMonitor.closeAll()"))
        assertTrue(previewScreen.contains("DisposableEffect(consoleBridge)"))
        assertTrue(previewScreen.contains("onDispose { consoleBridge.close() }"))
        assertTrue(previewScreen.contains("DisposableEffect(performanceMonitor)"))
        assertTrue(previewScreen.contains("onDispose { performanceMonitor.closeAll() }"))
        assertFalse(previewScreen.contains("consoleBridge.close(); performanceMonitor.closeAll()"))
        assertTrue(previewScreen.contains("LaunchedEffect(consoleState.perf.lastOrNull()?.timestamp, performanceMonitor)"))
        assertTrue(previewScreen.contains("DisposableEffect(lifecycleOwner, performanceMonitor)"))
        assertTrue(monitor.contains("memoryMb: Float? = null"))
        assertTrue(overlay.contains("JS 堆"))
        assertTrue(overlay.contains("MetricTile"))
        assertTrue(overlay.contains("等待采样"))
        assertTrue(overlay.contains("性能趋势"))
        assertTrue(overlay.contains("FPS · 帧间隔 ms"))
        assertTrue(overlay.contains("buildPerformanceChartSeries(samples)"))
        assertTrue(overlay.contains("series(x = series.frameTimeX, y = series.frameTimeY)"))
        assertFalse(overlay.contains("series(samples.map(PerformanceSample::frameTimeMs))"))
    }

    @Test
    fun previewReloadUsesAppliedPortsAndRejectsStaleFinishedSessions() {
        assertTrue(previewScreen.contains("appliedPhpPreviewPort"))
        assertTrue(previewScreen.contains("appliedNodePreviewPort"))
        assertTrue(previewScreen.contains("val isCurrentNavigation"))
        assertTrue(previewScreen.contains("navigationSession.callback.identity == currentPreviewIdentity"))
        assertTrue(previewScreen.contains("navigationSession.callback.loadKey == currentPreviewLoadKey"))
        assertFalse(previewScreen.contains("LaunchedEffect(previewDocumentState.loadKey, desktopMode, consoleEnabled"))
    }

    @Test
    fun previewBridgesUseExactOriginsAndFixedCompatibilityInterfaces() {
        assertFalse(previewScreen.contains("BridgeSecurityGuard"))
        assertFalse(previewScreen.contains("addDocumentStartJavaScript"))
        assertFalse(previewScreen.contains("buildPreviewBridgeProxyScript"))
        assertFalse(previewScreen.contains("callbackPrefix"))
        assertFalse(previewScreen.contains("bridgeToken"))
        assertTrue(previewScreen.contains("removePreviewJavascriptInterfaces"))
        assertTrue(previewScreen.contains("attachPreviewJavascriptInterfaces"))
        assertTrue(previewScreen.contains("isCurrentPermissionSession"))
        assertTrue(previewScreen.contains("origin == currentTopOrigin && origin in allowedOrigins"))
        assertTrue(previewScreen.contains("callback.identity == currentPreviewIdentity"))
        assertTrue(previewScreen.contains("view?.removePreviewJavascriptInterfaces()"))
        assertTrue(previewScreen.contains("previewSessionTracker.claimCompletion(navigationSession)"))
        assertTrue(previewScreen.contains("fileChooserRequests.cancelCurrent().forEach { it.androidCallback?.onReceiveValue(null) }"))
        assertTrue(previewScreen.contains("permissionRequests.cancelCurrent().forEach { pending ->"))
        assertTrue(previewScreen.contains("if (androidCallback == null && callbackName == null) return"))
        assertTrue(previewScreen.contains("cameraRequests.cancelCurrent().forEach(AndroidBridgeMedia::cancelPendingCallbacks)"))
        assertTrue(previewScreen.contains("cameraPermissionRequests.cancelCurrent().forEach(AndroidBridgeMedia::cancelPendingCallbacks)"))
        assertTrue(previewScreen.contains("imagePickerRequests.cancelCurrent().forEach { it.bridge.cancelPendingCallbacks() }"))
        assertTrue(previewScreen.contains("addJavascriptInterface(bridge, \"VDS\")"))
        assertTrue(previewScreen.contains("addJavascriptInterface(bridge, \"Shell\")"))
        assertTrue(previewScreen.contains("addJavascriptInterface(consoleBridge, \"VDSConsole\")"))
        assertFalse(previewScreen.contains("url.startsWith(\"http://127.0.0.1:"))
        listOf(
            "AndroidBridge.kt", "AndroidBridgeMedia.kt", "AndroidBridgeNetwork.kt",
            "AndroidBridgeSensor.kt", "AndroidBridgeSystem.kt", "AndroidBridgeUI.kt"
        ).forEach { fileName ->
            val bridge = source("ui/editor/$fileName")
            assertTrue(bridge.contains("isTrustedPreviewTopLevelUrl(_currentPageUrl)"))
            assertTrue(bridge.contains("if (!isTrustedPreviewTopLevelUrl(_currentPageUrl)) return@runOnMain"))
            assertFalse(bridge.contains("BridgeSecurityGuard"))
            assertFalse(bridge.contains("authorizeBridgeCall"))
            assertFalse(bridge.contains("startsWith(\"http://127.0.0.1\")"))
        }
        assertTrue(source("ui/editor/AndroidBridgeMedia.kt").contains("internal fun cancelPendingCallbacks()"))
    }

    @Test
    fun consoleListenersAndControlQueueHaveDeterministicCleanupAndAccounting() {
        assertTrue(previewConsole.contains("window.addEventListener('error', onWindowError)"))
        assertTrue(previewConsole.contains("window.removeEventListener('error', onWindowError)"))
        assertTrue(previewConsole.contains("window.addEventListener('unhandledrejection', onUnhandledRejection)"))
        assertTrue(previewConsole.contains("window.removeEventListener('unhandledrejection', onUnhandledRejection)"))
        assertTrue(previewConsole.contains("var knownTrackedEventTypes"))
        assertTrue(previewConsole.contains("var maxTrackedListenerKeys"))
        assertTrue(previewConsole.contains("delete trackedListeners[key]"))
        assertTrue(previewConsole.contains("submitControl"))
        assertTrue(previewConsole.contains("generation.incrementAndGet()"))
        assertTrue(previewConsole.contains("runCatching { pending.mutation?.invoke(state) }"))
        assertTrue(previewConsole.contains("finally"))
    }

    @Test
    fun fileTreeHasBoundedDirectedRevealFallback() {
        assertTrue(fileTree.contains("scanBoundedPathToTarget"))
        assertTrue(fileTree.contains("mergeFileTreeSnapshot"))
        assertTrue(fileTree.contains("targetedReveal"))
        assertTrue(fileTree.contains("revealTargetPath: String?"))
        assertTrue(fileTree.contains("onRevealConsumed: ((String) -> Unit)?"))
        assertTrue(fileTree.contains("target = File(targetPath)"))
        assertTrue(editor.contains("var pendingRevealPath"))
        assertTrue(editor.contains("revealPath: String = parent.absolutePath"))
        assertTrue(editor.contains("pendingRevealPath = revealPath"))
        assertTrue(editor.contains("revealTargetPath = pendingRevealPath"))
        assertTrue(editor.contains("revealTreeTarget(it, currentFile.absolutePath)"))
    }
}
