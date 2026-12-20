package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewLifecycleRegressionSourceTest {
    private val root = File(System.getProperty("user.dir"), "src/main/kotlin/com/zfsn/visiodroidstudio")

    @Test
    fun editorHostRemainsComposedWhilePreviewIsVisible() {
        val source = root.resolve("ui/editor/EditorScreen.kt").readText()
        val content = source.substringAfter("Box(modifier = Modifier.fillMaxSize()) {")
            .substringBefore("if (showExitConfirmDialog)")

        assertTrue(content.contains("val editorHostVisible = !previewVisible"))
        assertTrue(content.contains("alpha = if (editorHostVisible) 1f else 0f"))
        assertTrue(content.contains("visible = previewVisible && previewRequest != null"))
        assertTrue(content.contains("AnimatedVisibility("))
        assertTrue(content.contains("enter = VdsMotion.fadeEnter"))
        assertTrue(content.contains("exit = VdsMotion.fadeExit"))
    }

    @Test
    fun runtimePreviewUsesDirtyBuffersWithoutSavingProjectFiles() {
        val source = root.resolve("ui/editor/EditorScreen.kt").readText()
        val capture = source.substringAfter("suspend fun capturePreviewRequest()")
            .substringBefore("fun openFile(")

        assertTrue(capture.contains("dirtyFiles[state.file.absolutePath] == true"))
        assertTrue(capture.contains("PreviewWorkspaceSnapshot.prepare("))
        assertFalse(capture.contains("saveDirtyFiles"))
        assertFalse(capture.contains("writeText("))
    }

    @Test
    fun previewDisposalUsesOneIdempotentRuntimeCleanup() {
        val source = root.resolve("ui/editor/PreviewScreen.kt").readText()

        assertTrue(source.contains("PreviewRuntimeCleanup"))
        assertTrue(source.contains("DisposableEffect(runtimeCleanup)"))
        assertTrue(source.contains("onDispose { runtimeCleanup.cleanupAsync() }"))
        assertTrue(source.contains("finally"))
        assertTrue(source.contains("runtimeCleanup.releaseRequestSnapshotLease()"))
    }

    @Test
    fun phpAndNodeWaitForBoundedPortReleaseBeforeRestart() {
        val php = root.resolve("ui/editor/php/PHPServerHelper.kt").readText()
        val node = root.resolve("ui/editor/node/NodeServerHelper.kt").readText()

        assertTrue(php.contains("waitForPortRelease("))
        assertTrue(php.contains("PORT_RELEASE_TIMEOUT_MILLIS"))
        assertTrue(node.contains("System.currentTimeMillis() + PORT_RELEASE_TIMEOUT_MILLIS"))
    }

    @Test
    fun normalRefreshReloadsWithoutSynchronouslyReacquiringPhpOrNodeRuntime() {
        val source = root.resolve("ui/editor/PreviewScreen.kt").readText()
        val refresh = source.substringAfter("fun refreshPreview(force: Boolean)")
            .substringBefore("LaunchedEffect(activeCacheClearOperation)")

        assertFalse(refresh.contains("runtimeHealthy"))
        assertFalse(refresh.contains("isServerHealthy()"))
        assertTrue(refresh.contains("if (!force)"))
        assertTrue(refresh.contains("webView.reload()"))
        assertFalse(refresh.contains("previewDocumentState = previewDocumentState.copy"))
    }

    @Test
    fun phpPortChangeReleasesRuntimeOffTheComposeMainThread() {
        val source = root.resolve("ui/editor/PreviewScreen.kt").readText()
        val portDialog = source.substringAfter("if (showPreviewPortDialog)")
            .substringBefore("@Composable\nprivate fun PreviewPortDialog")

        assertTrue(portDialog.contains("coroutineScope.launch(Dispatchers.IO)"))
        assertTrue(portDialog.contains("DatabaseSessionCoordinator.releasePhpOnly"))
        assertTrue(portDialog.contains("appliedPhpPreviewPort = port"))
    }
}
