package com.zfsn.visiodroidstudio.ui.editor.node

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NodePreviewLifecycleSourceTest {
    private val root = File(System.getProperty("user.dir"), "src/main/kotlin/com/zfsn/visiodroidstudio")

    @Test
    fun nodeReadinessUsesHttpAndBindsTheRunningProjectIdentity() {
        val source = root.resolve("ui/editor/node/NodeServerHelper.kt").readText()

        assertTrue(source.contains("fun isHttpReady(target: NodePreviewTarget, port: Int"))
        assertTrue(source.contains("HttpURLConnection"))
        assertTrue(source.contains("activeServerTarget"))
        assertTrue(source.contains("logicalProjectDir.canonicalPath"))
        assertTrue(source.contains("runtimeProjectDir.canonicalPath"))
        assertFalse(source.contains("if (port == targetPort && isReachable()) return true"))
    }

    @Test
    fun previewDisposalDoesNotStopReusableNodeServer() {
        val source = root.resolve("ui/editor/PreviewScreen.kt").readText()

        assertFalse(source.contains("onDispose { nodeServerHelper.stopServer() }"))
        assertTrue(source.contains("nodeServerHelper.releasePreviewLease()"))
    }

    @Test
    fun nodeStartupAndCancellationAreGenerationSafeAndCooperative() {
        val helper = root.resolve("ui/editor/node/NodeServerHelper.kt").readText()
        val preview = root.resolve("ui/editor/PreviewScreen.kt").readText()

        assertTrue(helper.contains("while (ownsLease() && !locked)"))
        assertTrue(helper.contains("serverOperationLock.tryLock(100L, TimeUnit.MILLISECONDS)"))
        assertTrue(helper.contains("activeServerTarget == lease.target"))
        assertTrue(helper.contains("shouldContinue: () -> Boolean"))
        assertTrue(helper.contains("leaseState.publish(lease, shouldContinue)"))
        assertTrue(helper.contains("previewLease?.takeIf { it.target.identity == serverIdentity }"))
        assertTrue(preview.contains("val preparationJob = currentCoroutineContext()[Job]"))
        assertTrue(preview.contains("shouldContinue = { preparationJob?.isActive == true && ownsPreparation() }"))
        assertTrue(helper.contains("MessageDigest.getInstance(\"SHA-256\")"))
        assertTrue(helper.contains("digest.take(16)"))
        assertTrue(helper.contains("NodeHttpReadinessProbe.expectedBody(target.identity, target.generation)"))
        val cancellation = preview.substringAfter("nodeServerHelper.ensureServerReady(")
            .substringAfter("catch (cancelled: kotlinx.coroutines.CancellationException)")
            .substringBefore("catch (error: Exception)")
        assertTrue(cancellation.contains("nodeServerHelper.cancelAcquire()"))
    }

    @Test
    fun nodeServiceOwnsFinalGenerationValidationAndHelperUsesTargetedStopIntent() {
        val helper = root.resolve("ui/editor/node/NodeServerHelper.kt").readText()
        val service = root.resolve("ui/editor/node/NodeProcess.kt").readText()

        assertTrue(service.contains("NodeProcessTargetState"))
        assertTrue(service.contains("ACTION_STOP_GENERATION"))
        assertTrue(service.contains("processTargets.retire(target)"))
        assertTrue(service.contains("processTargets.publish(target)"))
        assertTrue(helper.contains("setAction(NodeProcess.ACTION_STOP_GENERATION)"))
        assertTrue(helper.contains("putExtra(NodeProcess.EXTRA_GENERATION"))
        assertFalse(helper.contains("context.stopService(Intent(context, NodeProcess::class.java))"))
    }

    @Test
    fun successorPreviewCanStopTheStillListeningPreviousGeneration() {
        val helper = root.resolve("ui/editor/node/NodeServerHelper.kt").readText()
        val stop = helper.substringAfter("private fun stopServer(expectedTarget: NodePreviewTarget?)")
            .substringBefore("fun releasePreviewLease()")

        assertFalse(stop.contains("currentTarget != expectedTarget"))
        assertTrue(stop.contains("activeServerTarget != expectedTarget"))
        assertTrue(stop.contains("NodeProcess.ACTION_STOP_GENERATION"))
    }

    @Test
    fun leavingNodeContentActivelyReleasesLeaseForDelayedCleanup() {
        val preview = root.resolve("ui/editor/PreviewScreen.kt").readText()
        val releaseEffect = preview.substringAfter("LaunchedEffect(request.contentType, nodeRunScriptMode, nodeServerHelper)")
            .substringBefore("val instanceAlreadyRunning")

        assertTrue(releaseEffect.contains("request.contentType != PreviewContentType.NODEJS || nodeRunScriptMode"))
        assertTrue(releaseEffect.contains("nodeServerHelper.releasePreviewLease()"))
        assertTrue(root.resolve("ui/editor/node/NodeServerHelper.kt").readText().contains("SERVER_REUSE_MILLIS = 30_000L"))
    }

    @Test
    fun nodeProcessDoesNotRunGlobalSnapshotRecovery() {
        val service = root.resolve("ui/editor/node/NodeProcess.kt").readText()

        assertFalse(service.contains("PreviewSnapshotCoordinator"))
        assertFalse(service.contains(".recover(cacheDir"))
        assertTrue(service.contains("targetStore = NodeTargetStore(filesDir)"))
        assertTrue(service.contains("targetStore.markStarting(target)"))
        assertTrue(service.contains("targetStore.heartbeat(generation)"))
    }

    @Test
    fun mainProcessRecoveryPublishesPersistedNodeTargetAsExternalOwner() {
        val application = root.resolve("VisioDroidStudioApp.kt").readText()

        assertTrue(application.contains("listOfNotNull(activeSnapshot).toSet()"))
        assertTrue(application.contains("PreviewSnapshotCoordinator.recover(cacheDir, activeGenerations)"))
    }

    @Test
    fun everyEditorSnapshotPreparePublishesCurrentActiveNodeGeneration() {
        val editor = root.resolve("ui/editor/EditorScreen.kt").readText()
        val prepare = editor.substringBefore("PreviewWorkspaceSnapshot.prepare").takeLast(800) +
            editor.substringAfter("PreviewWorkspaceSnapshot.prepare").take(400)

        assertTrue(prepare.contains("NodeTargetStore(context.filesDir)"))
        assertTrue(prepare.contains(".read().activeTarget()?.identity?.snapshotGeneration"))
        assertTrue(prepare.contains("listOfNotNull(activeNodeSnapshot).toSet()"))
    }
}
