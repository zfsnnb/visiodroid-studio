package com.zfsn.visiodroidstudio.ui.screens

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectListLayoutStateTest {
    private val root = File(requireNotNull(System.getProperty("user.dir"))).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    @Test
    fun layoutAnchorFollowsStablePathAndFallsBackToNearestLegalIndex() {
        val anchor = captureProjectLayoutAnchor(listOf("a", "b", "c", "d"), firstVisibleIndex = 2)

        assertEquals(ProjectLayoutAnchor(path = "c", fallbackIndex = 2), anchor)
        assertEquals(0, resolveProjectLayoutAnchorIndex(listOf("c", "a", "d"), anchor))
        assertEquals(1, resolveProjectLayoutAnchorIndex(listOf("a", "b"), anchor))
        assertEquals(0, resolveProjectLayoutAnchorIndex(listOf("a"), anchor))
        assertNull(resolveProjectLayoutAnchorIndex(emptyList(), anchor))
    }

    @Test
    fun layoutAnchorIsSafeForEmptyAndOutOfRangeSources() {
        assertEquals(ProjectLayoutAnchor(path = null, fallbackIndex = 0), captureProjectLayoutAnchor(emptyList(), 5))
        assertEquals(ProjectLayoutAnchor(path = "b", fallbackIndex = 1), captureProjectLayoutAnchor(listOf("a", "b"), 20))
    }

    @Test
    fun onlyLatestRestoreForCurrentModeMayScroll() {
        assertTrue(canApplyProjectLayoutRestore(4L, 4L, "CARD", "CARD"))
        assertFalse(canApplyProjectLayoutRestore(3L, 4L, "CARD", "CARD"))
        assertFalse(canApplyProjectLayoutRestore(4L, 4L, "CARD", "LIST"))
    }

    @Test
    fun projectContentUsesOneLazyContainerAtATimeAndKeepsRefreshAndItemContracts() {
        val source = File(
            root,
            "src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/ProjectListScreen.kt"
        ).readText()
        val projectContent = source.substringAfter("displayedProjects.isNotEmpty() -> {")
            .substringBefore("displayedProjects.isEmpty() -> {")

        assertTrue(projectContent.contains("AnimatedContent("))
        assertTrue(projectContent.contains("targetState = projectLayoutMode"))
        assertTrue(projectContent.contains("when (layoutMode)"))
        assertTrue(projectContent.contains("key = { project -> project.path }"))
        assertTrue(projectContent.contains("Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)"))
        assertTrue(source.contains("PullToRefreshBox("))
        assertTrue(source.contains("onRefresh = onRefreshProjects"))
        assertTrue(source.contains("canApplyProjectLayoutRestore("))
    }
}
