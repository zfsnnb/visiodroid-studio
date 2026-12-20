package com.zfsn.visiodroidstudio.ui.screens

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Task3HomeRuntimeSourceTest {
    private val root = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    private fun source(relativePath: String) = File(root, "src/main/kotlin/$relativePath").readText()

    @Test
    fun homeHasModeBackHandlingStableTitleAndPathAnchoredLayoutSwitch() {
        val source = source("com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt")

        assertTrue(source.contains("HomeBannerAd("))
        assertTrue(source.contains(".align(Alignment.BottomCenter)"))
        assertTrue(source.contains("AdsRuntime.requestBanner(activity, container)"))
        assertTrue(source.contains(".height(64.dp)"))
        assertTrue(source.contains("key(policy.bannerEnabled, policy.bannerId)"))

        assertTrue(source.contains("BackHandler(enabled = configProject != null || isSearchActive || isSelectionMode)"))
        assertTrue(source.contains("BasicTextField("))
        val title = source.substringAfter("title = {").substringBefore("navigationIcon =")
        assertTrue(title.contains("if (isSearchActive)"))
        assertFalse(title.contains("AnimatedVisibility("))
        assertFalse(source.contains("label = \"search_bar_transition\""))
        assertFalse(source.contains("SearchBarDefaults.InputField("))
        assertTrue(source.contains("var positionJob by remember"))
        assertTrue(source.contains("var positionGeneration by remember"))
        assertTrue(source.contains("positionJob?.cancel()"))
        assertTrue(source.contains("PositionRequest.PreserveAfterSort"))
        assertTrue(source.contains("PositionRequest.RevealPath"))
        assertTrue(source.contains("PositionRequest.RestoreLayout"))
        assertTrue(source.contains("decidePosition("))
        assertTrue(source.contains("positionJob = coroutineScope.launch"))
        assertTrue(source.contains("scrollCurrentLayoutToItem(targetIndex, targetMode)"))
        assertTrue(source.contains("positionRequest = completePositionRequest(positionRequest, request)"))
        assertTrue(source.contains("enqueuePositionRequest(positionRequest, revealRequest)"))
        assertTrue(source.contains("visiblePathAt("))
        assertTrue(source.contains("scrollCurrentLayoutToItem("))
        assertTrue(Regex("scrollCurrentLayoutToItem\\(").findAll(source).count() == 2)
        assertFalse(source.contains("listState.animateScrollToItem"))
        assertFalse(source.contains("gridState.animateScrollToItem"))
        assertTrue(source.contains("Icons.Default.Apps"))
        assertTrue(source.contains("reduceHomeMode("))
        assertTrue(source.contains("val visiblePathSet = visibleSelection.pathSet"))
        assertTrue(source.contains("val allVisibleSelected = visibleSelection.allSelected"))
        assertFalse(source.contains("LaunchedEffect(selectedPaths)"))
        assertTrue(source.contains("LIST(\"标准列表\")"))
        assertTrue(source.contains("surfaceContainerLow"))
        assertTrue(source.contains("fadeIn(tween(180))"))
    }


    @Test
    fun projectSyncPublishesOnlyTheLatestGeneration() {
        val manager = source("com/zfsn/visiodroidstudio/ProjectManager.kt")

        assertTrue(manager.contains("private val syncGeneration = AtomicLong(0L)"))
        assertTrue(manager.contains("private val syncPublishLock = Any()"))
        assertTrue(manager.contains("val requestGeneration = synchronized(syncPublishLock) { syncGeneration.incrementAndGet() }"))
        assertTrue(manager.contains("canPublishProjectSync(requestGeneration, syncGeneration.get())"))
        assertTrue(manager.contains("synchronized(syncPublishLock)"))
        assertTrue(manager.indexOf("val scannedProjects = scanDisk") < manager.indexOf("canPublishProjectSync(requestGeneration"))
    }

    @Test
    fun projectCreationLetsPublicationOwnTheSingleCompletionValidation() {
        val manager = source("com/zfsn/visiodroidstudio/ProjectManager.kt")

        assertTrue(manager.contains("val publication = ProjectPublicationCoordinator.publish(activeWorkspace)"))
        assertFalse(manager.contains("isCompletedProject(File(creatorResult.projectPath))"))
    }

    @Test
    fun runtimeUsesExplicitStateIoScanAndRememberedToolCollections() {
        val source = source("com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt")

        assertTrue(source.contains("var runtimeScanState by remember { mutableStateOf<RuntimeScanState>(RuntimeScanState.Loading) }"))
        assertTrue(source.contains("scanRuntimeEnvironment"))
        assertTrue(source.contains("private object RuntimeEnvironmentScanCache"))
        assertTrue(source.contains("private val mutex = Mutex()"))
        assertTrue(source.contains("fun refreshRuntimeSnapshot(forceRefresh: Boolean"))
        assertTrue(source.contains("fun invalidateRuntimeSnapshot()"))
        assertTrue(source.contains("RuntimeEnvironmentScanCache.invalidate()"))
        assertTrue(source.contains("refreshRuntimeSnapshot(forceRefresh = true)"))
        assertTrue(source.contains("RuntimeScanState.Error"))
        assertTrue(source.contains("RuntimeScanState.Loaded"))
        assertTrue(source.contains("scanState: RuntimeScanState"))
        assertTrue(source.contains("onRetry: () -> Unit"))
        assertTrue(source.contains("RuntimeScanState.Loading ->"))
        assertTrue(source.contains("is RuntimeScanState.Error ->"))
        assertTrue(source.contains("is RuntimeScanState.Loaded ->"))
        assertTrue(source.contains("val coreComponents = remember(components)"))
        assertTrue(source.contains("val nodeComponents = remember(components)"))
        assertTrue(source.contains("snapshotFlow { installing }.collect"))
        assertTrue(source.contains("didInstallComplete(previousInstalling, currentInstalling)"))
    }
}
