package com.zfsn.visiodroidstudio.ui.screens

data class SelectionSnapshot(
    val paths: Set<String>,
    val selectionMode: Boolean
)

fun reconcileSelection(
    selectedPaths: Set<String>,
    validPaths: Set<String>,
    selectionMode: Boolean
): SelectionSnapshot {
    val retained = selectedPaths intersect validPaths
    return SelectionSnapshot(retained, selectionMode)
}

fun toggleSelection(selectedPaths: Set<String>, path: String): Set<String> =
    if (path in selectedPaths) selectedPaths - path else selectedPaths + path

fun invertSelection(selectedPaths: Set<String>, visiblePaths: List<String>): Set<String> =
    visiblePaths.toSet() - selectedPaths

fun toggleSelectAll(selectedPaths: Set<String>, visiblePaths: List<String>): Set<String> {
    val all = visiblePaths.toSet()
    return if (all.isNotEmpty() && selectedPaths.containsAll(all)) emptySet() else all
}

fun visiblePathAt(paths: List<String>, firstVisibleIndex: Int): String? =
    paths.getOrNull(firstVisibleIndex)

fun indexOfPath(paths: List<String>, path: String?): Int =
    paths.indexOf(path).takeIf { it >= 0 } ?: 0

data class HomeModeState(
    val searchActive: Boolean = false,
    val query: String = "",
    val selectionMode: Boolean = false,
    val selectedPaths: Set<String> = emptySet()
)

sealed class HomeModeAction {
    object OpenSearch : HomeModeAction()
    data class OpenSelection(val paths: Set<String>) : HomeModeAction()
    object CloseActive : HomeModeAction()
}

fun reduceHomeMode(state: HomeModeState, action: HomeModeAction): HomeModeState = when (action) {
    HomeModeAction.OpenSearch -> state.copy(
        searchActive = true,
        query = "",
        selectionMode = false,
        selectedPaths = emptySet()
    )
    is HomeModeAction.OpenSelection -> state.copy(
        searchActive = false,
        query = "",
        selectionMode = action.paths.isNotEmpty(),
        selectedPaths = action.paths
    )
    HomeModeAction.CloseActive -> state.copy(
        searchActive = false,
        query = "",
        selectionMode = false,
        selectedPaths = emptySet()
    )
}

data class VisibleSelection(
    val paths: List<String>,
    val pathSet: Set<String>,
    val allSelected: Boolean
)

fun visibleSelection(paths: List<String>, selectedPaths: Set<String>): VisibleSelection {
    val pathSet = paths.toSet()
    return VisibleSelection(
        paths = paths,
        pathSet = pathSet,
        allSelected = pathSet.isNotEmpty() && selectedPaths.containsAll(pathSet)
    )
}

sealed class PositionRequest {
    abstract val id: Long

    data class PreserveAfterSort(
        override val id: Long,
        val anchorPath: String?,
        val sortKey: String
    ) : PositionRequest()
    data class RevealPath(override val id: Long, val path: String) : PositionRequest()
    data class RestoreLayout(
        override val id: Long,
        val anchorPath: String?,
        val layoutKey: String
    ) : PositionRequest()
}

sealed class PositionDecision {
    object Await : PositionDecision()
    data class ScrollTo(
        val index: Int,
        val layoutKey: String? = null,
        val awaitMount: Boolean = false
    ) : PositionDecision()
}

fun decidePosition(
    request: PositionRequest,
    displayedPaths: List<String>,
    committedSortKey: String
): PositionDecision = when (request) {
    is PositionRequest.PreserveAfterSort -> {
        if (request.sortKey == committedSortKey) {
            PositionDecision.ScrollTo(indexOfPath(displayedPaths, request.anchorPath))
        } else {
            PositionDecision.Await
        }
    }
    is PositionRequest.RevealPath -> {
        val index = displayedPaths.indexOf(request.path)
        if (index >= 0) PositionDecision.ScrollTo(index) else PositionDecision.Await
    }
    is PositionRequest.RestoreLayout -> PositionDecision.ScrollTo(
        index = indexOfPath(displayedPaths, request.anchorPath),
        layoutKey = request.layoutKey,
        awaitMount = true
    )
}

fun completePositionRequest(
    current: PositionRequest?,
    completed: PositionRequest
): PositionRequest? = if (current?.id == completed.id) null else current

fun enqueuePositionRequest(
    current: PositionRequest?,
    incoming: PositionRequest
): PositionRequest = when {
    current is PositionRequest.PreserveAfterSort && incoming is PositionRequest.RevealPath -> current
    else -> incoming
}

fun didInstallComplete(previous: Boolean, current: Boolean): Boolean =
    previous && !current

fun nextRuntimeScanGeneration(current: Long): Long = current + 1L

fun canPublishRuntimeScan(scanGeneration: Long, currentGeneration: Long): Boolean =
    scanGeneration == currentGeneration

fun nextProjectSyncGeneration(current: Long): Long = current + 1L

fun canPublishProjectSync(requestGeneration: Long, currentGeneration: Long): Boolean =
    requestGeneration == currentGeneration

data class RuntimeComponentStatus(val id: String, val installed: Boolean)

sealed class RuntimeScanState {
    object Loading : RuntimeScanState()
    data class Loaded(
        val readyCount: Int,
        val components: List<RuntimeComponentStatus>
    ) : RuntimeScanState()
    data class Error(val message: String) : RuntimeScanState()
}

fun RuntimeScanState.componentsOrNull(): List<RuntimeComponentStatus>? =
    (this as? RuntimeScanState.Loaded)?.components

data class HomeRefreshState(
    val initialLoading: Boolean = false,
    val manualRefreshing: Boolean = false
) {
    val showInitialLoading: Boolean get() = initialLoading
    val showPullToRefresh: Boolean get() = manualRefreshing

    fun beginManualRefresh(): HomeRefreshState = copy(manualRefreshing = true)
    fun beginSilentSync(): HomeRefreshState = this
    fun completeInitialLoad(): HomeRefreshState = copy(initialLoading = false)
    fun completeManualRefresh(): HomeRefreshState = copy(manualRefreshing = false)
    fun completeSilentSync(): HomeRefreshState = this
}
