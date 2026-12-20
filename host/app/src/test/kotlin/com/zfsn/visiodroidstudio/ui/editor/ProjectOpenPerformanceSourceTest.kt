package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectOpenPerformanceSourceTest {
    private val skeletonSource = File(
        System.getProperty("user.dir"),
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/EditorSessionSkeleton.kt",
    ).readText()

    private val editorSource = File(
        System.getProperty("user.dir"),
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/EditorScreen.kt",
    ).readText()

    @Test
    fun initialFileScanSkipsHiddenAndHeavyDirectories() {
        val scan = skeletonSource.substringAfter("preferredInitialFile(")
            .substringBefore("private fun canonicalProjectFile")

        listOf("\"node_modules\"", "\"build\"", "\".git\"", "\".gradle\"").forEach { ignored ->
            assertTrue("missing filter for $ignored", scan.contains(ignored))
        }
        assertTrue(scan.contains(".startsWith(\".\"") || scan.contains("startsWith(\".\")"))
    }

    @Test
    fun initialFileScanBoundedToShallowDepth() {
        assertTrue(skeletonSource.contains("maxDepth(MAX_INITIAL_FILE_SCAN_DEPTH)"))
        val depthMatch = Regex("MAX_INITIAL_FILE_SCAN_DEPTH = (\\d+)").find(skeletonSource)
        assertTrue("no scan depth constant", depthMatch != null)
        val depth = depthMatch!!.groupValues[1].toInt()
        assertTrue("maxDepth=$depth exceeds shallow bound", depth <= 4)
    }

    @Test
    fun tabBarStaysHiddenWhileSessionIsNotReady() {
        val tabBar = editorSource.substringAfter("AnimatedVisibility(")
            .substringBefore("Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp)")
        assertTrue(tabBar.contains("sessionReady"))
        assertTrue(tabBar.contains("settingEnableTabs"))
    }

    @Test
    fun tabScrollOnlyRunsAfterSessionIsReady() {
        val scroll = editorSource.substringAfter("LaunchedEffect(currentFile.absolutePath, visibleTabPaths)")
            .substringBefore("LazyRow(")
        assertTrue(scroll.contains("sessionReady"))
        assertTrue(scroll.contains("scrollToItem(activeTabIndex)"))
    }
}
