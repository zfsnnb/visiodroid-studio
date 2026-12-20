package com.zfsn.visiodroidstudio.ui.screens

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Task4RuntimeEnvironmentSourceTest {
    private val root = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    private fun source(relativePath: String) = File(root, "src/main/kotlin/$relativePath").readText()

    @Test
    fun runtimeRefreshKeepsSnapshotCardsAndStableLazyLayout() {
        val terminal = source("com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt")

        assertTrue(terminal.contains("var runtimeSnapshot by remember"))
        assertTrue(terminal.contains("var runtimeRefreshing by remember"))
        assertTrue(terminal.contains("LazyColumn("))
        assertTrue(terminal.contains("key = \"node-runtime\""))
        assertFalse(terminal.contains("if (showLoading) runtimeScanState = RuntimeScanState.Loading"))
        assertFalse(terminal.contains("RuntimeScanState.Loading -> Unit"))
        assertFalse(terminal.contains("title = \"Node 运行环境\""))
    }

    @Test
    fun componentMappingReusesScannedEnvironmentAndNodeStatus() {
        val terminal = source("com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt")
        val manager = source("com/zfsn/visiodroidstudio/EnvironmentComponentManager.kt")

        assertTrue(terminal.contains("EnvironmentComponentManager.components(context, status, nodeStatus)"))
        assertTrue(manager.contains("status: AcsEnvironmentStatus"))
        assertTrue(manager.contains("nodeStatus: NodeRuntimeManager.MultiStatus"))
        assertFalse(manager.substringAfter("fun components(").substringBefore("fun fullEnvironmentCleanupTargets").contains("AcsEnvironmentManager.status(context)"))
        assertFalse(manager.substringAfter("fun components(").substringBefore("fun fullEnvironmentCleanupTargets").contains("NodeRuntimeManager.statusForAbi"))
    }

    @Test
    fun logFollowingUsesImmediateScrollOnlyWhileUserIsAtBottom() {
        val terminal = source("com/zfsn/visiodroidstudio/ui/screens/TerminalEnvironmentScreen.kt")
        val console = terminal.substringAfter("private fun LogConsole(")

        assertTrue(console.contains("var followTail by remember"))
        assertTrue(console.contains("if (followTail"))
        assertTrue(console.contains("listState.scrollToItem(lastIndex)"))
        assertFalse(console.contains("animateScrollToItem"))
    }
}
