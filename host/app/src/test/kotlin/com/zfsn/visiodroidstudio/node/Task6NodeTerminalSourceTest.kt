package com.zfsn.visiodroidstudio.node

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Task6NodeTerminalSourceTest {
    private fun source(path: String) = File("src/main/$path").readText()

    @Test
    fun nativeRuntimeCapturesBothStandardStreams() {
        val runtime = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/EmbeddedNodeRuntime.kt")
        val native = source("cpp/vds_node_embed.cpp")
        val process = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeProcess.kt")
        val helper = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeServerHelper.kt")

        assertTrue(runtime.contains("stdoutFd: Int") && runtime.contains("stderrFd: Int"))
        assertTrue(native.contains("posix_openpt"))
        assertTrue(native.contains("dup2(terminalSlave, STDIN_FILENO)"))
        assertFalse(native.contains("writeTerminalInput"))
        assertFalse(runtime.contains("resizeTerminal"))
        assertTrue(process.contains("node_sessions/${'$'}sessionId"))
        assertTrue(process.contains("stdoutFile") && process.contains("stderrFile"))
        assertTrue(helper.contains("decodeCompleteUtf8"))
    }

    @Test
    fun scriptModeUsesMaterialOutputAndKeepsHttpPreviewInWebView() {
        val preview = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val helper = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeServerHelper.kt")
        val terminal = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeScriptTerminal.kt")

        assertTrue(preview.contains("NodeScriptTerminal("))
        assertTrue(preview.contains("nodeRunScriptMode"))
        assertTrue(terminal.contains("onStop") && terminal.contains("onRestart") && terminal.contains("onClear"))
        assertTrue(terminal.contains("onPauseToggle"))
        assertTrue(terminal.contains("脚本输出") && terminal.contains("LazyColumn"))
        assertFalse(terminal.contains("verticalScroll"))
        assertTrue(terminal.contains("FontFamily.Monospace"))
        assertTrue(terminal.contains("Surface("))
        assertFalse(terminal.contains("WebView"))
        assertFalse(terminal.contains("xterm"))
        assertFalse(terminal.contains("addJavascriptInterface"))
        assertFalse(terminal.contains("onInput") || terminal.contains("onResize"))
        assertFalse(helper.contains("buildScriptResultHtml"))
    }

    @Test
    fun outputPauseIsSessionStateAndTerminalUsesAReachableBottomActionBar() {
        val preview = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val terminal = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeScriptTerminal.kt")

        assertTrue(preview.contains("NodeOutputPresentationState"))
        assertTrue(preview.contains("rememberSaveable(request.projectPath"))
        assertTrue(preview.contains("nodeOutputState.appendVisible"))
        assertFalse(preview.contains("encodeNodeEvents"))
        assertFalse(preview.contains("decodeNodeEvents"))
        assertTrue(preview.contains("nodeOutputState.pause(nodeSnapshot)"))
        assertTrue(preview.contains("nodeOutputState.resume()"))
        assertTrue(preview.contains("request.contentType != PreviewContentType.NODEJS || !nodeRunScriptMode"))
        assertFalse(preview.contains("正在刷新预览"))
        assertTrue(preview.contains("正在重启脚本"))
        assertTrue(terminal.contains("BottomAppBar"))
        assertTrue(terminal.contains("height(64.dp)"))
        assertTrue(terminal.contains("contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)"))
        assertTrue(terminal.contains("rememberLazyListState"))
        assertTrue(terminal.contains("autoFollow"))
        assertTrue(terminal.contains("NodeEventType.STDOUT"))
        assertTrue(terminal.contains("NodeEventType.STDERR"))
        assertTrue(terminal.contains("NodeEventType.STATUS"))
        assertTrue(terminal.contains("NodeEventType.ERROR"))
        assertTrue(terminal.contains("未读"))
    }

    @Test
    fun terminalHeaderUsesChineseStatusWithoutAStaticRefreshStatusIcon() {
        val terminal = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeScriptTerminal.kt")
        val header = terminal.substringAfter("private fun NodeTerminalHeader").substringBefore("private fun NodeTerminalOutput")

        assertFalse(header.contains("脚本输出"))
        assertFalse(header.contains("statusLabel"))
        assertFalse(header.contains("Icons.Default.Refresh"))
        assertFalse(terminal.contains("snapshot.status.name"))
    }

    @Test
    fun scriptSessionPreparationIsSideEffectFreeAndStartupIsExplicit() {
        val helper = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeServerHelper.kt")
        val prepare = helper.substringAfter("fun prepareScriptSession(").substringBefore("fun startScript(")
        val start = helper.substringAfter("fun startScript(").substringBefore("fun isScriptReady(")

        assertTrue(prepare.contains("UUID.randomUUID()"))
        assertTrue(prepare.contains("NodeScriptSession("))
        assertFalse(prepare.contains("startService"))
        assertFalse(prepare.contains("stopServer"))
        assertFalse(prepare.contains("clearPreviousError"))
        assertTrue(start.contains("context.startService("))
        assertTrue(start.contains("NodeProcess.MODE_SCRIPT"))
        assertFalse(start.contains("stopServerAndWait("))
        assertFalse(start.contains("Thread.sleep("))
        assertTrue(helper.contains("fun isScriptReady(session: NodeScriptSession)"))
        assertTrue(helper.contains("fun stopScript(session: NodeScriptSession)"))
        assertTrue(helper.contains("fun ensureServerReady("))
    }

    @Test
    fun nodePackagingExplainsHttpServiceRequirement() {
        val config = source("kotlin/com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")
        assertTrue(config.contains("入口脚本启动 HTTP 服务并提供页面内容"))
        assertTrue(config.contains("未提供服务时预览会超时"))
    }

    @Test
    fun commandRunnerDrainsStdoutAndStderrConcurrently() {
        val runner = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/ProjectCommandRunner.kt")
        assertTrue(runner.contains("Executors.newFixedThreadPool(2)"))
        assertTrue(runner.contains("process.inputStream") && runner.contains("process.errorStream"))
        assertTrue(runner.indexOf("executor.submit") < runner.indexOf("process.waitFor"))
    }

    @Test
    fun scriptPollingStopsBeforeProcessStopAndWaitsForConfirmation() {
        val preview = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val stop = preview.substringAfter("onStop = {").substringBefore("onRestart = {")

        assertTrue(stop.contains("nodePollingEnabled = false"))
        assertTrue(stop.indexOf("stopScript") < stop.indexOf("nodeScriptSession = null"))
        assertTrue(stop.contains("nodeController.stop()"))
        assertTrue(stop.contains("nodeController.stopped"))
        assertTrue(stop.contains("nodeController.stopFailed"))
        assertFalse(stop.contains("nodeController.stopped(nodeSnapshot.sessionId.orEmpty())"))
    }

    @Test
    fun scriptOutputUsesIncrementalObservedOrderAndDesktopModeDoesNotRestartIt() {
        val preview = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val helper = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeServerHelper.kt")
        val effectKey = preview.substringAfter("LaunchedEffect(previewDocumentState.loadKey").substringBefore(") {")

        assertFalse(effectKey.contains("desktopMode"))
        assertTrue(helper.contains("NodeIncrementalOutputReader"))
        assertTrue(helper.contains("observedAtMillis"))
        assertTrue(helper.contains("lastModified()"))
        assertFalse(helper.substringAfter("fun readScriptOutput").substringBefore("private fun clearPreviousError").contains("readBytes()"))
    }

    @Test
    fun restartInvalidatesOldPollingAndStartupFailureUpdatesController() {
        val preview = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val restart = preview.substringAfter("onRestart = {").substringBefore("onPauseToggle = {")
        val startup = preview.substringAfter("if (nodeRunScriptMode) {").substringBefore("val nodeReady = try")

        assertTrue(restart.contains("nodePollingEnabled = false"))
        assertTrue(restart.contains("if (stopped)"))
        assertTrue(restart.contains("nodeController.stopFailed"))
        assertTrue(restart.indexOf("if (stopped)") < restart.indexOf("nodeRestartKey++"))
        assertTrue(startup.contains("nodeController.restart(session.sessionId)"))
        assertTrue(startup.contains("nodeController.error(session.sessionId"))
        assertTrue(startup.indexOf("nodeController.restart(session.sessionId)") < startup.indexOf("nodeServerHelper.startScript"))
    }

    @Test
    fun naturalExitRestartAndStopPerformFinalFlushBeforeClearingSession() {
        val helper = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeServerHelper.kt")
        val preview = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val stopScript = helper.substringAfter("fun stopScript(").substringBefore("fun stopServer")
        val stop = preview.substringAfter("onStop = {").substringBefore("onRestart = {")

        assertTrue(stopScript.indexOf("exitFile.isFile") < stopScript.indexOf("stopServer()"))
        assertTrue(stop.contains("nodePollingEnabled = false"))
        assertTrue(stop.contains("readFinalScriptOutput(session, cursor"))
        assertTrue(stop.contains("appendNodeOutput"))
        assertTrue(stop.indexOf("readFinalScriptOutput(session, cursor") < stop.indexOf("nodeScriptSession = null"))
        assertTrue(stop.indexOf("nodeController.stop()") < stop.indexOf("nodeController.stopped"))
    }

    @Test
    fun pauseUsesSessionSpoolAndSaverRemainsLightweight() {
        val preview = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val model = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeSessionModel.kt")

        assertTrue(preview.contains("NodePauseSpool"))
        assertFalse(preview.contains("stdoutPauseOffset"))
        assertFalse(preview.contains("stderrPauseOffset"))
        assertFalse(preview.contains("encodeNodeEvents"))
        assertFalse(preview.contains("decodeNodeEvents"))
        assertFalse(model.contains("pendingEvents"))
        assertFalse(model.contains("backlogCapacity"))
        assertFalse(model.contains("distinctBy"))
        assertTrue(model.contains("VISIBLE_EVENT_LIMIT"))
    }

    @Test
    fun exitMarkerUsesFirstWriterAndStopWaitHasStableAck() {
        val process = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeProcess.kt")
        val helper = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeServerHelper.kt")

        assertTrue(process.contains("writeNodeExitMarkerIfAbsent"))
        assertFalse(process.contains("activeExitFile?.writeText"))
        assertTrue(helper.contains("waitForStableOutput"))
        assertTrue(helper.contains("SCRIPT_STOP_STABLE_SAMPLES"))
    }

    @Test
    fun startupFailureMarkerIsWrittenBeforeServiceDestroy() {
        val process = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeProcess.kt")
        val worker = process.substringAfter("Thread({").substringBefore("}, \"VisioDroid-NodeProcess\")")
        val validation = worker.substringBefore("val workDir")
        val finalizer = worker.substringAfter("finally {")

        assertFalse(validation.contains("stopSelf()"))
        assertTrue(finalizer.indexOf("writeNodeExitMarkerIfAbsent") < finalizer.indexOf("stopSelf()"))
    }

    @Test
    fun pausedStoppedSessionKeepsFinalOutputInSessionSpool() {
        val preview = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val resume = preview.substringAfter("if (nodeOutputState.isPaused) {").substringBefore("} else {")

        assertTrue(resume.contains("pauseSpool?.readAll()"))
        assertTrue(resume.contains("pauseSpool?.clear()"))
    }

    @Test
    fun pollingHasOneCursorOwnerAndStopJoinsBeforeFinalDrain() {
        val preview = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val stop = preview.substringAfter("onStop = {").substringBefore("onRestart = {")

        assertTrue(preview.contains("var nodePollingJob by remember"))
        assertTrue(preview.contains("Mutex()"))
        assertTrue(preview.contains("nodeOutputMutex.withLock"))
        assertTrue(stop.contains("nodePollingJob?.cancelAndJoin()"))
        assertTrue(stop.indexOf("nodePollingJob?.cancelAndJoin()") < stop.indexOf("stopScript(session)"))
        assertTrue(stop.indexOf("stopScript(session)") < stop.indexOf("readFinalScriptOutput(session, cursor)"))
        assertFalse(preview.contains("replayCursor"))
        assertFalse(preview.contains("stdoutPauseOffset"))
    }

    @Test
    fun pausedEventsAreSpooledAndResumedInOneSerializedBoundary() {
        val preview = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val append = preview.substringAfter("suspend fun appendNodeOutput").substringBefore("fun startNodePolling")
        val toggle = preview.substringAfter("suspend fun toggleNodePause").substringBefore("fun startNodePolling")
        val pause = preview.substringAfter("onPauseToggle = {").substringBefore("onClear = {")

        assertTrue(append.contains("nodeOutputMutex.withLock"))
        assertTrue(append.contains("pauseSpool.append"))
        assertTrue(append.contains("appendObserved"))
        assertTrue(toggle.contains("nodeOutputMutex.withLock"))
        assertTrue(toggle.contains("if (nodeOutputState.isPaused)"))
        assertTrue(toggle.contains("pauseSpool?.readAll()"))
        assertTrue(toggle.contains("pauseSpool?.clear()"))
        assertTrue(pause.contains("toggleNodePause()"))
        assertFalse(pause.contains("if (nodeOutputState.isPaused)"))
    }

    @Test
    fun terminalPreservesInterleavedStreamsWithoutRedundantHeaderCopy() {
        val terminal = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeScriptTerminal.kt")
        assertTrue(terminal.contains("NodeEventType.STDOUT"))
        assertTrue(terminal.contains("NodeEventType.STDERR"))
        assertFalse(terminal.contains("stdout/stderr 按应用观察顺序显示"))
    }

    @Test
    fun naturalExitDrainsSameCursorBeforeTerminalStatus() {
        val preview = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val polling = preview.substringAfter("fun startNodePolling").substringBefore("DisposableEffect(nodeServerHelper)")

        assertTrue(polling.contains("readFinalScriptOutput(session, cursor)"))
        assertTrue(polling.indexOf("readFinalScriptOutput(session, cursor)") < polling.indexOf("nodeController.exited"))
        assertTrue(polling.indexOf("readFinalScriptOutput(session, cursor)") < polling.indexOf("nodeController.error"))
    }

    @Test
    fun spoolTransactionsRunOnIoAndHandleFailuresWithoutStoppingPolling() {
        val preview = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val append = preview.substringAfter("suspend fun appendNodeOutput").substringBefore("suspend fun toggleNodePause")
        val toggle = preview.substringAfter("suspend fun toggleNodePause").substringBefore("fun startNodePolling")

        assertTrue(append.contains("withContext(Dispatchers.IO)"))
        assertTrue(append.contains("if (!appendResult.success)"))
        assertTrue(append.contains("spoolRead.validEvents"))
        assertTrue(append.contains("nodeOutputState.resume()"))
        assertTrue(append.contains("Node 输出暂停存储失败"))
        assertTrue(toggle.contains("if (!clearResult.success)"))
        assertTrue(toggle.contains("return@withLock"))
        assertTrue(toggle.indexOf("pauseSpool.clear()") < toggle.indexOf("appendVisible"))
        assertTrue(toggle.contains("暂停输出恢复失败"))
        assertFalse(append.contains("nodePollingEnabled = false"))
    }

    @Test
    fun markerAtomicMoveFailureIsDiagnosed() {
        val process = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeProcess.kt")
        val marker = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/node/NodeExitMarker.kt")
        assertTrue(marker.contains("AtomicMoveNotSupportedException"))
        assertTrue(marker.contains("Node exit marker atomic move unsupported"))
        assertTrue(process.contains("Exit marker commit failed"))
    }

    @Test
    fun spoolReadErrorsNeverClearHistoricalPausedEvents() {
        val preview = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val append = preview.substringAfter("suspend fun appendNodeOutput").substringBefore("suspend fun toggleNodePause")
        val toggle = preview.substringAfter("suspend fun toggleNodePause").substringBefore("fun startNodePolling")

        assertTrue(append.contains("if (spoolRead.error != null)"))
        assertTrue(append.contains("暂停历史读取失败"))
        val appendAfterReadError = append.substringAfter("if (spoolRead.error != null)")
        assertTrue(appendAfterReadError.indexOf("return@withLock") < appendAfterReadError.indexOf("pauseSpool.clear()"))

        assertTrue(toggle.contains("if (spoolRead.error != null)"))
        assertTrue(toggle.contains("暂停输出读取失败"))
        val toggleErrorBranch = toggle.substringAfter("if (spoolRead.error != null)").substringBefore("val clearResult")
        assertFalse(toggleErrorBranch.contains("pauseSpool?.clear()"))
        assertTrue(toggleErrorBranch.contains("return@withLock"))
    }

    @Test
    fun newScriptSessionIsPresentedBeforeStartedAndVisibleEventsAreAppended() {
        val preview = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val startup = preview.substringAfter("val session = nodeServerHelper.prepareScriptSession()")
            .substringBefore("val nodeReady = try")
        val polling = preview.substringAfter("fun startNodePolling").substringBefore("DisposableEffect(nodeServerHelper)")

        assertTrue(startup.indexOf("nodeController.restart(session.sessionId)") < startup.indexOf("nodeOutputState = nodeOutputState.sync(nodeSnapshot)"))
        assertTrue(startup.indexOf("nodeOutputState = nodeOutputState.sync(nodeSnapshot)") < startup.indexOf("nodeServerHelper.startScript"))
        assertTrue(polling.indexOf("nodeController.started(session.sessionId)") < polling.indexOf("nodeOutputState = nodeOutputState.sync(nodeSnapshot)"))
        assertTrue(polling.indexOf("nodeOutputState = nodeOutputState.sync(nodeSnapshot)") < polling.indexOf("appendNodeOutput(output, session.sessionId)"))
    }

    @Test
    fun clearSerializesControllerPresentationAndPausedSpoolWithFailureFeedback() {
        val preview = source("kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt")
        val clear = preview.substringAfter("onClear = {").substringBefore("}\n                )")

        assertTrue(clear.contains("nodeOutputMutex.withLock"))
        assertTrue(clear.contains("withContext(Dispatchers.IO)"))
        assertTrue(clear.contains("pauseSpool?.clear()"))
        assertTrue(clear.contains("if (!clearResult.success)"))
        assertTrue(clear.contains("return@withLock"))
        assertTrue(clear.indexOf("if (!clearResult.success)") < clear.indexOf("nodeController.clear()"))
        assertTrue(clear.indexOf("nodeController.clear()") < clear.indexOf("nodeOutputState = nodeOutputState.clear(nodeSnapshot)"))
        assertTrue(clear.contains("输出清空失败"))
        assertTrue(clear.contains("输出已清空"))
    }
}
