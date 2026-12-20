package com.zfsn.visiodroidstudio.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRuntimeStateTest {
    @Test
    fun selectionConvergesToCurrentProjectsAndKeepsExplicitModeWhenEmpty() {
        val retained = reconcileSelection(setOf("a", "missing"), setOf("a", "b"), selectionMode = true)
        assertEquals(setOf("a"), retained.paths)
        assertTrue(retained.selectionMode)

        val empty = reconcileSelection(retained.paths, setOf("b"), selectionMode = true)
        assertTrue(empty.paths.isEmpty())
        assertTrue(empty.selectionMode)
    }

    @Test
    fun selectionSupportsToggleInvertAndSelectAll() {
        assertEquals(setOf("b"), toggleSelection(setOf("a", "b"), "a"))
        assertEquals(setOf("a", "c"), invertSelection(setOf("b"), listOf("a", "b", "c")))
        assertEquals(setOf("a", "b"), toggleSelectAll(emptySet(), listOf("a", "b")))
        assertTrue(toggleSelectAll(setOf("a", "b"), listOf("a", "b")).isEmpty())
    }

    @Test
    fun visiblePathAnchorRestoresByIdentityAfterReorder() {
        assertEquals("b", visiblePathAt(listOf("a", "b", "c"), 1))
        assertEquals(2, indexOfPath(listOf("c", "a", "b"), "b"))
        assertEquals(0, indexOfPath(listOf("c", "a", "b"), "missing"))
        assertNull(visiblePathAt(emptyList(), 4))
    }

    @Test
    fun runtimeRowsExistOnlyAfterSuccessfulScan() {
        assertNull(RuntimeScanState.Loading.componentsOrNull())
        assertNull(RuntimeScanState.Error("scan failed").componentsOrNull())
        val loaded = RuntimeScanState.Loaded(0, listOf(RuntimeComponentStatus("node", installed = false)))
        assertEquals(listOf(RuntimeComponentStatus("node", installed = false)), loaded.componentsOrNull())
    }

    @Test
    fun homeModesAreMutuallyExclusiveAndBackClosesTheActiveMode() {
        val searching = reduceHomeMode(HomeModeState(), HomeModeAction.OpenSearch)
        assertTrue(searching.searchActive)
        assertFalse(searching.selectionMode)

        val selecting = reduceHomeMode(
            searching.copy(query = "demo"),
            HomeModeAction.OpenSelection(setOf("project"))
        )
        assertFalse(selecting.searchActive)
        assertEquals("", selecting.query)
        assertTrue(selecting.selectionMode)
        assertEquals(setOf("project"), selecting.selectedPaths)

        assertEquals(HomeModeState(), reduceHomeMode(selecting, HomeModeAction.CloseActive))
    }

    @Test
    fun visibleSelectionUsesSetIdentityForAllSelected() {
        val visible = visibleSelection(listOf("a", "b"), setOf("x", "y"))
        assertEquals(setOf("a", "b"), visible.pathSet)
        assertFalse(visible.allSelected)
        assertTrue(visibleSelection(listOf("a", "b"), setOf("a", "b", "hidden")).allSelected)
        assertFalse(visibleSelection(emptyList(), emptySet()).allSelected)
    }

    @Test
    fun positionDecisionWaitsForNewPathAndRestoresVisibleAnchorAfterSortedCommit() {
        val reveal = PositionRequest.RevealPath(id = 1L, path = "new")
        assertEquals(PositionDecision.Await, decidePosition(reveal, listOf("old"), "LAST_OPENED"))
        assertEquals(PositionDecision.ScrollTo(1), decidePosition(reveal, listOf("old", "new"), "LAST_OPENED"))

        val preserve = PositionRequest.PreserveAfterSort(id = 2L, anchorPath = "old", sortKey = "NAME_ASC")
        assertEquals(PositionDecision.Await, decidePosition(preserve, listOf("old"), "LAST_OPENED"))
        assertEquals(PositionDecision.ScrollTo(1), decidePosition(preserve, listOf("new", "old"), "NAME_ASC"))
    }

    @Test
    fun staleRuntimeScanGenerationCannotPublish() {
        assertTrue(canPublishRuntimeScan(scanGeneration = 4L, currentGeneration = 4L))
        assertFalse(canPublishRuntimeScan(scanGeneration = 4L, currentGeneration = 5L))
        assertEquals(6L, nextRuntimeScanGeneration(5L))
    }

    @Test
    fun staleProjectSyncCompletionCannotPublishOverNewerRequest() {
        assertEquals(8L, nextProjectSyncGeneration(7L))
        assertFalse(canPublishProjectSync(requestGeneration = 7L, currentGeneration = 8L))
        assertTrue(canPublishProjectSync(requestGeneration = 8L, currentGeneration = 8L))
    }

    @Test
    fun positionRequestClearsOnlyAfterTheSameRequestCompletes() {
        val completed = PositionRequest.RevealPath(id = 3L, path = "new")
        assertNull(completePositionRequest(completed, completed))
        val newer = PositionRequest.PreserveAfterSort(id = 4L, anchorPath = "old", sortKey = "NAME_ASC")
        assertEquals(newer, completePositionRequest(newer, completed))
    }

    @Test
    fun equalPositionValuesFromDifferentGenerationsAreDistinct() {
        val old = PositionRequest.RevealPath(id = 10L, path = "same")
        val current = PositionRequest.RevealPath(id = 11L, path = "same")

        assertEquals(current, completePositionRequest(current, old))
        assertNull(completePositionRequest(current, current))
    }

    @Test
    fun sortAnchorWinsWhenNewProjectArrivesDuringReorder() {
        val sorting = PositionRequest.PreserveAfterSort(
            id = 20L,
            anchorPath = "visible",
            sortKey = "NAME_ASC"
        )
        val reveal = PositionRequest.RevealPath(id = 21L, path = "new")

        assertEquals(sorting, enqueuePositionRequest(sorting, reveal))
        assertEquals(reveal, enqueuePositionRequest(null, reveal))
        assertEquals(reveal, enqueuePositionRequest(PositionRequest.RevealPath(19L, "old"), reveal))
    }

    @Test
    fun installCompletionRefreshesOnlyOnTrueToFalseTransition() {
        assertTrue(didInstallComplete(previous = true, current = false))
        assertFalse(didInstallComplete(previous = false, current = false))
        assertFalse(didInstallComplete(previous = false, current = true))
        assertFalse(didInstallComplete(previous = true, current = true))
    }

    @Test
    fun layoutRestoreUsesTheSamePositionDecisionAsSortAndReveal() {
        val request = PositionRequest.RestoreLayout(id = 30L, anchorPath = "b", layoutKey = "CARD")
        assertEquals(
            PositionDecision.ScrollTo(index = 1, layoutKey = "CARD", awaitMount = true),
            decidePosition(request, listOf("a", "b"), "LAST_OPENED")
        )
        assertEquals(
            PositionDecision.ScrollTo(index = 1),
            decidePosition(PositionRequest.PreserveAfterSort(31L, "b", "NAME_ASC"), listOf("a", "b"), "NAME_ASC")
        )
        assertEquals(
            PositionDecision.ScrollTo(index = 1),
            decidePosition(PositionRequest.RevealPath(32L, "b"), listOf("a", "b"), "LAST_OPENED")
        )
    }

    @Test
    fun initialLoadingAndManualRefreshHaveIndependentIndicators() {
        val initial = HomeRefreshState(initialLoading = true)
        assertTrue(initial.showInitialLoading)
        assertFalse(initial.showPullToRefresh)

        val refreshing = initial.beginManualRefresh()
        assertTrue(refreshing.showInitialLoading)
        assertTrue(refreshing.showPullToRefresh)

        val completed = refreshing.completeInitialLoad().completeManualRefresh()
        assertFalse(completed.showInitialLoading)
        assertFalse(completed.showPullToRefresh)
    }

    @Test
    fun silentSyncNeverEnablesPullToRefreshIndicator() {
        val idle = HomeRefreshState()
        val syncing = idle.beginSilentSync()

        assertFalse(syncing.manualRefreshing)
        assertFalse(syncing.showPullToRefresh)
        assertEquals(idle, syncing.completeSilentSync())
    }
}
