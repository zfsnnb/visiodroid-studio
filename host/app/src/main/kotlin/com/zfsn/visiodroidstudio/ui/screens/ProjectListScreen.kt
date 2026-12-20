@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
package com.zfsn.visiodroidstudio.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.BackHandler
import com.zfsn.visiodroidstudio.ui.expressive.Toast
import java.io.IOException
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.rk.icons.Icon as XedResourceIcon
import com.rk.icons.XedIcon
import com.rk.resources.drawables
import com.zfsn.visiodroidstudio.ProjectType
import com.zfsn.visiodroidstudio.ProjectTypeResourceIcon
import com.zfsn.visiodroidstudio.R
import com.zfsn.visiodroidstudio.AtomicProjectFiles
import com.zfsn.visiodroidstudio.ads.AdsRuntime
import com.zfsn.visiodroidstudio.utils.Logger
import com.zfsn.visiodroidstudio.UserAuthManager
import com.zfsn.visiodroidstudio.mcp.McpConnectionState
import com.zfsn.visiodroidstudio.mcp.McpFeatureSettings
import com.zfsn.visiodroidstudio.mcp.McpServerController
import com.zfsn.visiodroidstudio.ui.components.PhpBuildSettingsDialog
import com.zfsn.visiodroidstudio.ui.components.isAllowedShellPhpPort
import com.zfsn.visiodroidstudio.node.NodeRuntimeManager
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveLoadingIndicator
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import com.zfsn.visiodroidstudio.manager.ProjectListItem
import com.zfsn.visiodroidstudio.ui.editor.VisualConfigScreen
import com.zfsn.visiodroidstudio.ui.screens.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

// ==================== 侧边栏 & AI配置所需导入 ====================
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.DrawerState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
// ===============================================================

// ── 沉浸式状态栏（侧边栏专用）所需导入 ──────────────────────────────────
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.app.Activity
import android.widget.FrameLayout
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

enum class SortOrder(val label: String) {
    LAST_OPENED("最近使用"),
    CREATED_DESC("最新创建"),
    CREATED_ASC("最早创建"),
    NAME_ASC("名称 A→Z"),
    NAME_DESC("名称 Z→A"),
    TYPE("按类型");
    companion object {
        private const val DEFAULT_KEY = "LAST_OPENED"
        fun fromKey(key: String?): SortOrder =
            entries.firstOrNull { it.name == key } ?: LAST_OPENED
    }
}

enum class ProjectLayoutMode(val label: String) {
    LIST("标准列表"),
    CARD("四宫格");
    companion object {
        fun fromKey(key: String?): ProjectLayoutMode = entries.firstOrNull { it.name == key } ?: LIST
    }
}

data class ProjectLayoutAnchor(val path: String?, val fallbackIndex: Int)

fun captureProjectLayoutAnchor(paths: List<String>, firstVisibleIndex: Int): ProjectLayoutAnchor {
    if (paths.isEmpty()) return ProjectLayoutAnchor(path = null, fallbackIndex = 0)
    val legalIndex = firstVisibleIndex.coerceIn(paths.indices)
    return ProjectLayoutAnchor(path = paths[legalIndex], fallbackIndex = legalIndex)
}

fun resolveProjectLayoutAnchorIndex(paths: List<String>, anchor: ProjectLayoutAnchor): Int? {
    if (paths.isEmpty()) return null
    val anchoredIndex = anchor.path?.let(paths::indexOf) ?: -1
    return anchoredIndex.takeIf { it >= 0 } ?: anchor.fallbackIndex.coerceIn(paths.indices)
}

fun canApplyProjectLayoutRestore(
    requestGeneration: Long,
    currentGeneration: Long,
    targetMode: String,
    currentMode: String
): Boolean = requestGeneration == currentGeneration && targetMode == currentMode

private const val PREFS_PROJECT = "VisioDroid_Project_Prefs"
private const val PREFS_SETTINGS = "VisioDroid_Settings_Prefs"
private const val PREFS_FAB = "VisioDroid_FAB_Prefs"
private const val KEY_PINNED_PROJECTS = "pinned_projects"
private const val KEY_SORT_ORDER = "sort_order"
private const val KEY_PROJECT_LAYOUT_MODE = "project_layout_mode"
private const val KEY_FAB_OFFSET_X = "fab_offset_x"
private const val KEY_FAB_OFFSET_Y = "fab_offset_y"
private const val KEY_SHOW_LAST_MODIFIED = "show_last_modified"
private const val KEY_SHOW_TYPE_TAG = "show_type_tag"
private const val KEY_SHOW_PROJECT_COLOR_BAR = "show_project_color_bar"
private const val KEY_DELETE_CONFIRM = "delete_confirm"
private const val KEY_HAPTIC_FEEDBACK = "haptic_feedback"
private const val KEY_HAPTIC_STRENGTH = "haptic_strength"
private const val KEY_SIDEBAR_BACKGROUND_URI = "sidebar_background_uri"

/** ★ 会话级默认背景种子：预加载与侧边栏共用同一 URL，进入主页即可预热缓存 */
internal object SidebarBackgroundSession {
    var defaultSeed: Long = System.currentTimeMillis()
    fun defaultUrl(): String = "https://picsum.photos/seed/visiodroid-sidebar-$defaultSeed/700/320"
}

data class ProjectIconFile(
    val file: File,
    val memoryCacheKey: String
)

internal fun projectIconStableCacheKey(projectPath: String, iconFile: File): String {
    // 缓存键统一使用 '/' 分隔，避免同一图标在不同平台/入口下生成不同键。
    val normalizedProject = projectPath.replace(File.separatorChar, '/')
    val normalizedIcon = iconFile.path.replace(File.separatorChar, '/')
    return "project-icon:$normalizedProject:$normalizedIcon:${iconFile.lastModified()}:${iconFile.length()}"
}

/**
 * Returns only the project rows whose icon is not already in the session cache.
 * A project-list update is normally an incremental publish after creation; resolving
 * every existing icon again makes that update compete with the first list frame.
 */
internal fun pathsNeedingProjectIconResolution(
    projects: List<ProjectListItem>,
    cachedIcons: Map<String, ProjectIconFile>,
    forceRefresh: Boolean
): List<ProjectListItem> = if (forceRefresh) {
    projects
} else {
    projects.filterNot { cachedIcons.containsKey(it.path) }
}

private object ProjectIconModelStore {
    private val icons = mutableMapOf<String, ProjectIconFile>()

    fun snapshot(projectPaths: Set<String>): Map<String, ProjectIconFile> =
        icons.filterKeys(projectPaths::contains)

    fun update(resolvedIcons: Map<String, ProjectIconFile>) {
        icons.putAll(resolvedIcons)
    }

    fun remove(projectPaths: Set<String>) {
        projectPaths.forEach(icons::remove)
    }
}

internal fun projectIconContentDigest(input: InputStream): String =
    projectIconContentDigest(input) { Thread.currentThread().isInterrupted }

internal fun projectIconContentDigest(
    input: InputStream,
    isCancelled: () -> Boolean
): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(16 * 1024)
    var consecutiveZeroReads = 0
    while (true) {
        if (isCancelled()) throw CancellationException("图标摘要读取已取消")
        val count = input.read(buffer)
        if (count < 0) break
        if (count == 0) {
            consecutiveZeroReads++
            if (consecutiveZeroReads >= 8) throw IOException("图标摘要读取连续返回 0 字节")
        } else {
            consecutiveZeroReads = 0
            digest.update(buffer, 0, count)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

private fun fileContentDigest(file: File): String? = fileContentDigest(file) { Thread.currentThread().isInterrupted }

private fun fileContentDigest(file: File, isCancelled: () -> Boolean): String? = try {
    file.inputStream().buffered().use { projectIconContentDigest(it, isCancelled) }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: IOException) {
    null
} catch (_: RuntimeException) {
    null
}

private fun resolveProjectIcon(project: ProjectListItem, isCancelled: () -> Boolean): ProjectIconFile? {
    val projectRoot = runCatching { File(project.path).canonicalFile }.getOrNull() ?: return null
    fun canonicalProjectFile(path: String): File? {
        val candidate = runCatching {
            val file = File(path)
            (if (file.isAbsolute) file else File(projectRoot, path)).canonicalFile
        }.getOrNull() ?: return null
        val isInsideProject = candidate.path == projectRoot.path ||
            candidate.path.startsWith(projectRoot.path + File.separator)
        return candidate.takeIf { isInsideProject && it.isFile }
    }

    val persistedIconPath = project.iconPath
    val fallbackPaths = buildList {
        add("assets/branding/app_icon.png")
        add("assets/branding/app_icon.jpg")
        add("assets/branding/app_icon.jpeg")
        add("assets/branding/app_icon.webp")
        File(projectRoot, "assets/icon").listFiles()
            ?.filter { it.isFile && it.extension.lowercase() in setOf("png", "jpg", "jpeg", "webp") }
            ?.sortedBy { it.name }
            ?.forEach { add(it.path) }
        add("icon.png")
        add("project_icon.png")
    }
    val file = sequenceOf(persistedIconPath)
        .filterNotNull()
        .plus(fallbackPaths.asSequence())
        .mapNotNull(::canonicalProjectFile)
        .firstOrNull() ?: return null
    return ProjectIconFile(
        file = file,
        memoryCacheKey = projectIconStableCacheKey(project.path, file)
    )
}

enum class ProjectPathDisplayMode(val label: String) {
    PACKAGE_ONLY("仅包名"),
    PATH_ONLY("仅路径"),
    BOTH("包名和路径");
    companion object {
        fun fromStorage(value: String?): ProjectPathDisplayMode =
            entries.firstOrNull { it.name == value } ?: BOTH
    }
}

private fun List<ProjectListItem>.applySortOrder(
    sort: SortOrder,
    pinnedPaths: Set<String>
): List<ProjectListItem> {
    // 同一路径可能因并发刷新/发布短暂出现两条；LazyColumn/Grid 用 path 作 key，
    // 重复会让 Compose 直接抛 "Key ... was already used" 崩溃。
    val uniqueProjects = distinctBy { it.path }
    val (pinned, normal) = uniqueProjects.partition { pinnedPaths.contains(it.path) }
    val sortedPinned = pinned.sortedByDescending { it.lastModified }
    val sortedNormal = when (sort) {
        SortOrder.LAST_OPENED   -> normal.sortedByDescending { it.lastModified }
        SortOrder.CREATED_DESC  -> normal.sortedByDescending { it.createdAt }
        SortOrder.CREATED_ASC   -> normal.sortedBy { it.createdAt }
        SortOrder.NAME_ASC      -> normal.sortedBy { it.name.lowercase() }
        SortOrder.NAME_DESC     -> normal.sortedByDescending { it.name.lowercase() }
        SortOrder.TYPE          -> normal
            .sortedWith(compareBy<ProjectListItem> { it.type.ordinal }
                .thenByDescending { it.lastModified })
    }
    return sortedPinned + sortedNormal
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class,
    ExperimentalAnimationApi::class)
@Composable
fun ProjectListScreen(
    projects: List<ProjectListItem>,
    isLoading: Boolean = false,
    isRefreshing: Boolean = false,
    onCreateProject: () -> Unit,
    onProjectClick: (ProjectListItem) -> Unit,
    onDeleteProject: (ProjectListItem) -> Unit,
    onRenameProject: (ProjectListItem) -> Unit,
    onDeleteMultiple: (Set<String>) -> Unit,
    onShareMultiple: (Set<String>) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenUpdateHistory: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenToolbox: () -> Unit,
    onOpenWorkbench: () -> Unit,
    onOpenCloudBackup: () -> Unit,
    onOpenAccount: () -> Unit = {},
    drawerState: DrawerState,
    onSilentSyncProjects: () -> Unit = {},
    onRefreshProjects: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val mcpState by McpServerController.state.collectAsState()

    val prefs = remember {
        context.getSharedPreferences(PREFS_PROJECT, Context.MODE_PRIVATE)
    }
    val settingsPrefs = remember {
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
    }
    val fabPrefs = remember {
        context.getSharedPreferences(PREFS_FAB, Context.MODE_PRIVATE)
    }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val searchFocusRequester = remember { FocusRequester() }
    var currentSort by remember {
        mutableStateOf(SortOrder.fromKey(prefs.getString(KEY_SORT_ORDER, null)))
    }
    var projectLayoutMode by remember {
        mutableStateOf(ProjectLayoutMode.fromKey(prefs.getString(KEY_PROJECT_LAYOUT_MODE, null)))
    }
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    var showSortMenu by remember { mutableStateOf(false) }
    // 社区入口弹窗：null 表示未触发，非 null 表示已检测到该包的安装状态
    var communityDialog by remember { mutableStateOf<CommunityDialogState?>(null) }
    var positionRequest by remember { mutableStateOf<PositionRequest?>(null) }
    var positionJob by remember { mutableStateOf<Job?>(null) }
    var positionGeneration by remember { mutableLongStateOf(0L) }
    var layoutRestoreAnchor by remember { mutableStateOf(ProjectLayoutAnchor(null, 0)) }
    var pinnedPaths by remember {
        mutableStateOf(prefs.getStringSet(KEY_PINNED_PROJECTS, emptySet()) ?: emptySet())
    }
    LaunchedEffect(projects) {
        val fresh = prefs.getStringSet(KEY_PINNED_PROJECTS, emptySet()) ?: emptySet()
        if (fresh != pinnedPaths) pinnedPaths = fresh
    }
    val savePinned = {
        prefs.edit().putStringSet(KEY_PINNED_PROJECTS, pinnedPaths).apply()
    }
    @Suppress("DEPRECATION")
    val vibrator = remember { context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator }
    val showLastModifiedDate = remember { settingsPrefs.getBoolean(KEY_SHOW_LAST_MODIFIED, true) }
    val showTypeTag = remember { settingsPrefs.getBoolean(KEY_SHOW_TYPE_TAG, true) }
    val showProjectColorBar = remember { settingsPrefs.getBoolean(KEY_SHOW_PROJECT_COLOR_BAR, true) }
    val enableDeleteConfirm = remember { settingsPrefs.getBoolean(KEY_DELETE_CONFIRM, true) }
    fun performHaptic() {
        if (!settingsPrefs.getBoolean(KEY_HAPTIC_FEEDBACK, true)) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val hapticStrength = settingsPrefs.getFloat(KEY_HAPTIC_STRENGTH, 0.75f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val amplitude = (255 * hapticStrength).toInt().coerceIn(1, 255)
            v.vibrate(VibrationEffect.createOneShot(40, amplitude))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(40)
        }
    }

    val sortedProjects = remember(projects, currentSort, pinnedPaths) {
        projects.applySortOrder(currentSort, pinnedPaths)
    }
    val displayedProjects = remember(sortedProjects, searchQuery) {
        if (searchQuery.isBlank()) sortedProjects else sortedProjects.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.packageName.contains(searchQuery, ignoreCase = true) ||
                it.path.contains(searchQuery, ignoreCase = true)
        }
    }
    val displayedSortKey = currentSort.name

    fun applySort(order: SortOrder) {
        val paths = displayedProjects.map { it.path }
        val visibleIndex = when (projectLayoutMode) {
            ProjectLayoutMode.LIST -> listState.firstVisibleItemIndex
            ProjectLayoutMode.CARD -> gridState.firstVisibleItemIndex
        }
        val anchorPath = visiblePathAt(paths, visibleIndex)
        currentSort = order
        positionGeneration++
        positionRequest = PositionRequest.PreserveAfterSort(positionGeneration, anchorPath, order.name)
        prefs.edit().putString(KEY_SORT_ORDER, order.name).apply()
    }

    val visibleSelection = visibleSelection(displayedProjects.map { it.path }, selectedPaths)
    val visiblePaths = visibleSelection.paths
    val visiblePathSet = visibleSelection.pathSet
    val allVisibleSelected = visibleSelection.allSelected

    suspend fun scrollCurrentLayoutToItem(index: Int, mode: ProjectLayoutMode = projectLayoutMode) {
        when (mode) {
            ProjectLayoutMode.LIST -> listState.scrollToItem(index)
            ProjectLayoutMode.CARD -> gridState.scrollToItem(index)
        }
    }

    suspend fun awaitLayoutMount(mode: ProjectLayoutMode) {
        when (mode) {
            ProjectLayoutMode.LIST -> snapshotFlow { listState.layoutInfo.totalItemsCount }
            ProjectLayoutMode.CARD -> snapshotFlow { gridState.layoutInfo.totalItemsCount }
        }.map { count -> count > 0 || displayedProjects.isEmpty() }
            .first { mounted -> mounted }
    }

    fun applyLayoutMode(mode: ProjectLayoutMode) {
        if (mode == projectLayoutMode) return
        val paths = displayedProjects.map { it.path }
        val visibleIndex = when (projectLayoutMode) {
            ProjectLayoutMode.LIST -> listState.firstVisibleItemIndex
            ProjectLayoutMode.CARD -> gridState.firstVisibleItemIndex
        }
        val anchor = captureProjectLayoutAnchor(paths, visibleIndex)
        projectLayoutMode = mode
        prefs.edit().putString(KEY_PROJECT_LAYOUT_MODE, mode.name).apply()
        positionGeneration++
        layoutRestoreAnchor = anchor
        positionRequest = PositionRequest.RestoreLayout(positionGeneration, anchor.path, mode.name)
    }

    fun applyHomeMode(action: HomeModeAction) {
        val next = reduceHomeMode(
            HomeModeState(isSearchActive, searchQuery, isSelectionMode, selectedPaths),
            action
        )
        isSearchActive = next.searchActive
        searchQuery = next.query
        isSelectionMode = next.selectionMode
        selectedPaths = next.selectedPaths
    }

    LaunchedEffect(projects) {
        val selection = reconcileSelection(
            selectedPaths,
            projects.mapTo(mutableSetOf()) { it.path },
            selectionMode = isSelectionMode
        )
        selectedPaths = selection.paths
        isSelectionMode = selection.selectionMode
    }

    val iconFiles = remember {
        mutableStateMapOf<String, ProjectIconFile>().apply {
            putAll(ProjectIconModelStore.snapshot(projects.mapTo(mutableSetOf()) { it.path }))
        }
    }
    var appliedIconRefreshKey by remember { mutableIntStateOf(-1) }
    var iconRefreshKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(projects, iconRefreshKey) {
        val forceRefresh = appliedIconRefreshKey != iconRefreshKey
        val projectsToResolve = pathsNeedingProjectIconResolution(
            projects = projects,
            cachedIcons = iconFiles,
            forceRefresh = forceRefresh
        )
        val results = withContext(Dispatchers.IO) {
            val coroutineContext = currentCoroutineContext()
            projectsToResolve.mapNotNull { project ->
                resolveProjectIcon(project) { !coroutineContext.isActive }
                    ?.let { project.path to it }
            }.toMap()
        }
        if (results.isNotEmpty()) {
            iconFiles.putAll(results)
            ProjectIconModelStore.update(results)
        }
        iconFiles.keys.retainAll(projects.mapTo(mutableSetOf()) { it.path })
        appliedIconRefreshKey = iconRefreshKey
    }

    val dateFormatter = remember { SimpleDateFormat("MM/dd", Locale.getDefault()) }
    val prevProjectPaths = remember { mutableStateOf(projects.mapTo(mutableSetOf()) { it.path }) }
    LaunchedEffect(projects) {
        val currentPaths = projects.mapTo(mutableSetOf()) { it.path }
        val added = currentPaths - prevProjectPaths.value
        // ★ 仅在增量新增单个项目（用户新建）时滚动定位到新项目；
        //   启动批量加载（prev 为空或一次新增多个）不触发，避免覆盖 saveable 恢复的滚动位置
        if (prevProjectPaths.value.isNotEmpty() && added.size == 1) {
            val newPath = added.first()
            positionGeneration++
            val revealRequest = PositionRequest.RevealPath(positionGeneration, newPath)
            positionRequest = enqueuePositionRequest(positionRequest, revealRequest)
        }
        prevProjectPaths.value = currentPaths
    }
    LaunchedEffect(displayedProjects, displayedSortKey, positionRequest) {
        val request = positionRequest ?: return@LaunchedEffect
        when (val decision = decidePosition(request, displayedProjects.map { it.path }, displayedSortKey)) {
            PositionDecision.Await -> positionJob?.cancel()
            is PositionDecision.ScrollTo -> {
                positionJob?.cancel()
                positionJob = coroutineScope.launch {
                    try {
                        val targetMode = decision.layoutKey?.let { ProjectLayoutMode.fromKey(it) } ?: projectLayoutMode
                        if (decision.awaitMount) awaitLayoutMount(targetMode)
                        val targetIndex = if (request is PositionRequest.RestoreLayout) {
                            if (!canApplyProjectLayoutRestore(
                                    request.id,
                                    positionGeneration,
                                    request.layoutKey,
                                    projectLayoutMode.name
                                )
                            ) return@launch
                            resolveProjectLayoutAnchorIndex(
                                displayedProjects.map { it.path },
                                layoutRestoreAnchor
                            ) ?: return@launch
                        } else {
                            decision.index
                        }
                        scrollCurrentLayoutToItem(targetIndex, targetMode)
                    } finally {
                        positionRequest = completePositionRequest(positionRequest, request)
                    }
                }
            }
        }
    }

    var selectedProject by remember { mutableStateOf<ProjectListItem?>(null) }
    var showSheet by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var configProject by remember { mutableStateOf<ProjectListItem?>(null) }
    var configProjectType by remember { mutableStateOf(ProjectType.WEB) }
    var showConvertConfirm by remember { mutableStateOf(false) }
    var projectToConvert by remember { mutableStateOf<ProjectListItem?>(null) }
    var showConvertToWebConfirm by remember { mutableStateOf(false) }
    var projectToConvertToWeb by remember { mutableStateOf<ProjectListItem?>(null) }
    var showMcpDialog by remember { mutableStateOf(false) }

    fun closeConfig() {
        configProject = null
        iconRefreshKey++
        onSilentSyncProjects()
    }

    fun deleteSingleProject(project: ProjectListItem) {
        if (pinnedPaths.contains(project.path)) {
            pinnedPaths = pinnedPaths - project.path
            savePinned()
        }
        onDeleteProject(project)
        if (selectedProject?.path == project.path) selectedProject = null
    }

    fun deleteSelectedProjects() {
        if (selectedPaths.isEmpty()) return
        val pathSet = selectedPaths
        val removedPinned = pinnedPaths.intersect(pathSet)
        if (removedPinned.isNotEmpty()) {
            pinnedPaths = pinnedPaths - removedPinned
            savePinned()
        }
        onDeleteMultiple(pathSet)
        isSelectionMode = false
        selectedPaths = emptySet()
    }

    fun requestDeleteSingle(project: ProjectListItem) {
        if (enableDeleteConfirm) {
            selectedProject = project
            showDeleteConfirm = true
        } else {
            deleteSingleProject(project)
        }
    }

    fun requestDeleteMultiple() {
        if (selectedPaths.isEmpty()) return
        if (enableDeleteConfirm) showDeleteConfirm = true
        else deleteSelectedProjects()
    }

    fun resolveProjectType(item: ProjectListItem): ProjectType {
        val configFile = File(item.path, "project_config.json")
        if (!configFile.exists()) return item.type
        return try {
            val typeStr = JSONObject(configFile.readText()).optString("projectType", "")
            if (typeStr.isNotBlank()) ProjectType.valueOf(typeStr) else item.type
        } catch (_: Exception) { item.type }
    }

    fun openConfig(item: ProjectListItem) {
        coroutineScope.launch {
            val type = withContext(Dispatchers.IO) { resolveProjectType(item) }
            configProjectType = type
            configProject = item
        }
    }

    fun doConvertToNative(item: ProjectListItem, targetType: ProjectType) {
        coroutineScope.launch {
            val success = withContext(Dispatchers.IO) {
                try {
                    val configFile = File(item.path, "project_config.json")
                    val configJson = if (configFile.exists()) {
                        JSONObject(configFile.readText())
                    } else {
                        JSONObject()
                    }
                    configJson.put("projectType", targetType.name)
                    configJson.put("appName", item.name)
                    val packageName = if (!configJson.has("packageName") ||
                        configJson.optString("packageName").isBlank()
                    ) {
                        "com.example.${item.name.lowercase().replace(" ", "")}".also {
                            configJson.put("packageName", it)
                        }
                    } else {
                        configJson.optString("packageName")
                    }
                    if (!configJson.has("versionName")) configJson.put("versionName", "1.0")
                    if (!configJson.has("versionCode")) configJson.put("versionCode", 1)
                    configJson.put("lastModified", System.currentTimeMillis())
                    val projectJsonFile = File(item.path, "project.json")
                    val projectJson = if (projectJsonFile.exists()) {
                        try { JSONObject(projectJsonFile.readText()) } catch (_: Exception) { JSONObject() }
                    } else {
                        JSONObject()
                    }
                    projectJson.put("projectType", targetType.name)
                    projectJson.put("appName",     item.name)
                    if (!projectJson.has("packageName") || projectJson.optString("packageName").isBlank()) {
                        projectJson.put("packageName", packageName)
                    }
                    if (!projectJson.has("versionName")) projectJson.put("versionName", "1.0")
                    if (!projectJson.has("versionCode")) projectJson.put("versionCode", 1)
                    projectJson.put("lastModified", System.currentTimeMillis())
                    AtomicProjectFiles.writePair(
                        linkedMapOf(
                            configFile to configJson.toString(2),
                            projectJsonFile to projectJson.toString(2)
                        )
                    )
                    true
                } catch (error: Exception) {
                    Logger.e("项目转换为 ${targetType.name} 失败", error)
                    false
                }
            }
            if (success) {
                onRefreshProjects()
                Toast.makeText(context, "「${item.name}」已转换为 ${targetType.displayName}", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "转换失败，请检查项目目录", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun doConvertToWeb(item: ProjectListItem) {
        coroutineScope.launch {
            val success = withContext(Dispatchers.IO) {
                try {
                    val configFile = File(item.path, "project_config.json")
                    val configJson = if (configFile.exists()) {
                        JSONObject(configFile.readText())
                    } else {
                        JSONObject()
                    }
                    configJson.put("projectType", ProjectType.WEB.name)
                    configJson.put("appName", item.name)
                    configJson.remove("packageName")
                    configJson.remove("display")
                    configJson.remove("packageProtection")
                    configJson.remove("signature")
                    configJson.put("lastModified", System.currentTimeMillis())
                    val projectJsonFile = File(item.path, "project.json")
                    val projectJson = if (projectJsonFile.exists()) {
                        try { JSONObject(projectJsonFile.readText()) } catch (_: Exception) { JSONObject() }
                    } else {
                        JSONObject()
                    }
                    projectJson.put("projectType", ProjectType.WEB.name)
                    projectJson.put("appName", item.name)
                    projectJson.remove("packageName")
                    projectJson.put("lastModified", System.currentTimeMillis())
                    AtomicProjectFiles.writePair(
                        linkedMapOf(
                            configFile to configJson.toString(2),
                            projectJsonFile to projectJson.toString(2)
                        )
                    )
                    true
                } catch (error: Exception) {
                    Logger.e("项目转换为 WEB 失败", error)
                    false
                }
            }
            if (success) {
                onRefreshProjects()
                Toast.makeText(context, "「${item.name}」已转换为 Web 项目", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "转换失败，请检查项目目录", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(isSearchActive) {
        if (isSearchActive) searchFocusRequester.requestFocus()
    }
    BackHandler(enabled = configProject != null || isSearchActive || isSelectionMode) {
        when {
            configProject != null -> closeConfig()
            else -> applyHomeMode(HomeModeAction.CloseActive)
        }
    }
    val isLoggedIn = remember { UserAuthManager.isLoggedIn(context) }

    // ── ★ 误触二级保护：回到主页时检查是否有"放弃更改"待挽回内容 ──────────
    var pendingDiscard by remember {
        mutableStateOf(com.zfsn.visiodroidstudio.ui.editor.DiscardGuardManager.pending(context))
    }
    pendingDiscard?.let { pending ->
        AlertDialog(
            onDismissRequest = { /* 强制用户明确选择，不允许点外部关闭 */ },
            icon = {
                Icon(
                    Icons.Default.Warning, null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("有未保存的更改", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "你刚才在项目「${pending.projectName}」中选择了\"放弃更改\"退出，" +
                    "共 ${pending.filePaths.size} 个文件的修改尚未保存。\n\n" +
                    "如果是误触，现在还可以挽回；确认放弃后修改将无法恢复。"
                )
            },
            confirmButton = {
                Button(onClick = {
                    val applied = com.zfsn.visiodroidstudio.ui.editor.DiscardGuardManager.applyDrafts(context, pending)
                    pendingDiscard = null
                    Toast.makeText(context, "已保存 $applied 个文件的更改", Toast.LENGTH_SHORT).show()
                }) { Text("保存更改") }
            },
            dismissButton = {
                TextButton(onClick = {
                    com.zfsn.visiodroidstudio.ui.editor.DiscardGuardManager.discardDrafts(context, pending)
                    pendingDiscard = null
                    Toast.makeText(context, "已放弃更改", Toast.LENGTH_SHORT).show()
                }) { Text("确认放弃", color = MaterialTheme.colorScheme.error) }
            }
        )
    }

    // ── ★ 预加载侧边栏背景图（进入主页即预热 Coil 缓存，打开抽屉时立即显示）──
    LaunchedEffect(Unit) {
        val settingsPrefsPreload = context.getSharedPreferences(SettingsDefaults.PREFERENCES_NAME, Context.MODE_PRIVATE)
        val savedUri = settingsPrefsPreload.getString(KEY_SIDEBAR_BACKGROUND_URI, "") ?: ""
        val preloadTarget = savedUri.ifBlank { SidebarBackgroundSession.defaultUrl() }
        runCatching {
            coil.Coil.imageLoader(context).enqueue(
                ImageRequest.Builder(context).data(preloadTarget).build()
            )
        }
    }

    // ── 侧边栏始终保持状态栏可见，不再切换沉浸式全屏 ────────────────────────
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(300.dp),
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                drawerShape = RoundedCornerShape(topEnd = 20.dp, bottomEnd = 20.dp),
                windowInsets = WindowInsets(0) // <--- 就是加了这一行，去掉侧边栏顶部的默认白边
            ) {
                AppSidebarContent(
                    onDismiss = { coroutineScope.launch { drawerState.close() } },
                    onOpenCloudBackup = onOpenCloudBackup,
                    onOpenUpdateHistory = onOpenUpdateHistory,
                    onOpenToolbox = onOpenToolbox,
                    onOpenAccount = onOpenAccount,
                    onOpenCommunity = {
                        // 先关抽屉再弹窗，避免弹窗盖在抽屉上导致焦点错乱
                        coroutineScope.launch {
                            drawerState.close()
                            communityDialog = detectCommunityState(context)
                        }
                    }
                )
            }
        },
        gesturesEnabled = !isSelectionMode && !isSearchActive
    ) {
        AnimatedContent(
            targetState = configProject,
            transitionSpec = { VdsMotion.fadeContent },
            label = "config_screen_transition"
        ) { currentConfigProject ->
            if (currentConfigProject != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    VisualConfigScreen(
                        projectDir  = File(currentConfigProject.path),
                        projectType = configProjectType,
                        onBackClick = ::closeConfig,
                        saveScope = coroutineScope,
                        onSaveSuccess = ::closeConfig
                    )
                }
            } else {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                            title = {
                                if (isSelectionMode) {
                                    Text(
                                        text = "已选择 ${selectedPaths.size} 项",
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    if (isSearchActive) {
                                        BasicTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .focusRequester(searchFocusRequester),
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontSize = 18.sp
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            decorationBox = { inner ->
                                                Box(contentAlignment = Alignment.CenterStart) {
                                                    if (searchQuery.isEmpty()) {
                                                        Text(
                                                            "搜索项目名称、包名或路径…",
                                                            style = MaterialTheme.typography.bodyLarge,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    inner()
                                                }
                                            }
                                        )
                                    }
                                }
                            },
                            navigationIcon = {
                                when {
                                    isSelectionMode -> {
                                        IconButton(onClick = {
                                            applyHomeMode(HomeModeAction.CloseActive)
                                        }) {
                                            Icon(Icons.Default.Close, contentDescription = "退出多选")
                                        }
                                    }
                                    isSearchActive -> {
                                        IconButton(onClick = {
                                            applyHomeMode(HomeModeAction.CloseActive)
                                        }) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "退出搜索")
                                        }
                                    }
                                    else -> {
                                        IconButton(
                                            onClick = {
                                                coroutineScope.launch { drawerState.open() }
                                            }
                                        ) {
                                            Icon(
                                                Icons.Default.Menu,
                                                contentDescription = "打开侧边栏",
                                                tint = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            },
                            actions = {
                                if (!isSelectionMode) {
                                    if (!isSearchActive) {
                                        IconButton(onClick = { applyHomeMode(HomeModeAction.OpenSearch) }) {
                                            Icon(Icons.Default.Search, contentDescription = "搜索")
                                        }
                                        IconButton(onClick = onOpenTerminal) {
                                            Icon(Icons.Default.Terminal, contentDescription = "终端")
                                        }
                                    } else if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Default.Close, contentDescription = "清除")
                                        }
                                    }
                                    if (!isSearchActive) {
                                        Box {
                                            IconButton(onClick = { showSortMenu = true }) {
                                                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "排序")
                                            }
                                            DropdownMenu(
                                                expanded = showSortMenu,
                                                onDismissRequest = { showSortMenu = false }
                                            ) {
                                                Text(
                                                    text = "排序方式",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                                )
                                                HorizontalDivider()
                                                SortOrder.entries.forEach { order ->
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                text = order.label,
                                                                fontWeight = if (currentSort == order) FontWeight.Bold
                                                                             else FontWeight.Normal,
                                                                color = if (currentSort == order)
                                                                    MaterialTheme.colorScheme.primary
                                                                else
                                                                    MaterialTheme.colorScheme.onSurface
                                                            )
                                                        },
                                                        onClick = {
                                                            applySort(order)
                                                            showSortMenu = false
                                                        },
                                                        leadingIcon = if (currentSort == order) {
                                                            {
                                                                Icon(
                                                                    Icons.Default.Check,
                                                                    contentDescription = null,
                                                                    tint = MaterialTheme.colorScheme.primary,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                        } else null
                                                    )
                                                }
                                                HorizontalDivider()
                                                Text(
                                                    text = "显示布局",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                                )
                                                ProjectLayoutMode.entries.forEach { mode ->
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                text = mode.label,
                                                                fontWeight = if (projectLayoutMode == mode) FontWeight.Bold else FontWeight.Normal,
                                                                color = if (projectLayoutMode == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                            )
                                                        },
                                                        onClick = {
                                                            applyLayoutMode(mode)
                                                            showSortMenu = false
                                                        },
                                                        leadingIcon = if (projectLayoutMode == mode) {
                                                            {
                                                                Icon(
                                                                    Icons.Default.Check,
                                                                    contentDescription = null,
                                                                    tint = MaterialTheme.colorScheme.primary,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                        } else null
                                                    )
                                                }
                                            }
                                        }
                                        IconButton(onClick = onOpenSettings) {
                                            Icon(Icons.Default.Settings, contentDescription = "设置")
                                        }
                                    }
                                }
                            }
                        )
                    },
                    floatingActionButton = {
                        if (isSelectionMode) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val allPinned = selectedPaths.isNotEmpty() &&
                                    selectedPaths.all { pinnedPaths.contains(it) }
                                SmallFloatingActionButton(
                                    onClick = {
                                        pinnedPaths = if (allPinned) pinnedPaths - selectedPaths
                                                      else pinnedPaths + selectedPaths
                                        savePinned()
                                    },
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Icon(
                                        Icons.Default.PushPin,
                                        contentDescription = if (allPinned) "取消置顶" else "批量置顶",
                                        tint = if (allPinned) Color.Gray
                                               else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                SmallFloatingActionButton(
                                    onClick = {
                                        selectedPaths = if (allVisibleSelected) selectedPaths - visiblePathSet else selectedPaths + visiblePathSet
                                    },
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Icon(
                                        if (allVisibleSelected)
                                            Icons.Default.Deselect else Icons.Default.SelectAll,
                                        contentDescription = "全选"
                                    )
                                }
                                SmallFloatingActionButton(
                                    onClick = {
                                        selectedPaths = invertSelection(selectedPaths, visiblePaths)
                                    },
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Icon(Icons.Default.Flip, contentDescription = "反选")
                                }
                                SmallFloatingActionButton(
                                    onClick = { onShareMultiple(selectedPaths) },
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = "分享")
                                }
                                SmallFloatingActionButton(
                                    onClick = { requestDeleteMultiple() },
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "删除所选")
                                }
                            }
                        }
                    }
                ) { padding ->
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                    ) {
                        val density = LocalDensity.current
                        val fabSizePx = with(density) { 56.dp.toPx() }
                        val fabInsetPx = with(density) { 16.dp.toPx() }
                        val maxOffsetX = 0f
                        val maxOffsetY = 0f
                        val minOffsetX = (with(density) { maxWidth.toPx() } - fabSizePx - fabInsetPx * 2)
                            .let { -it.coerceAtLeast(0f) }
                        val minOffsetY = (with(density) { maxHeight.toPx() } - fabSizePx - fabInsetPx * 2)
                            .let { -it.coerceAtLeast(0f) }
                        var fabOffsetX by remember { mutableStateOf(fabPrefs.getFloat(KEY_FAB_OFFSET_X, 0f)) }
                        var fabOffsetY by remember { mutableStateOf(fabPrefs.getFloat(KEY_FAB_OFFSET_Y, 0f)) }

                         val pullRefreshState = rememberPullToRefreshState()
                         PullToRefreshBox(
                             isRefreshing = isRefreshing,
                             onRefresh = onRefreshProjects,
                             state = pullRefreshState,
                             indicator = {
                                 PullToRefreshDefaults.Indicator(
                                     state = pullRefreshState,
                                     isRefreshing = isRefreshing,
                                     modifier = Modifier.align(Alignment.TopCenter),
                                 )
                             },
                             modifier = Modifier.fillMaxSize()
                         ) {
                         Box(modifier = Modifier.fillMaxSize()) {
                            when {
                                isLoading -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(16.dp)
                                        ) {
                                            ExpressiveLoadingIndicator(
                                                modifier = Modifier.size(48.dp),
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                            Text(
                                                text = "加载项目中…",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                displayedProjects.isNotEmpty() -> {
                                    AnimatedContent(
                                        targetState = projectLayoutMode,
                                        transitionSpec = {
                                            fadeIn(tween(180)).togetherWith(fadeOut(tween(120)))
                                        },
                                        label = "project_layout_switch"
                                    ) { layoutMode ->
                                    when (layoutMode) {
                                    ProjectLayoutMode.CARD -> {
                                        LazyVerticalGrid(
                                            state = gridState,
                                            columns = GridCells.Fixed(2),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            items(items = displayedProjects, key = { project -> project.path }) { project ->
                                                val isSelected = selectedPaths.contains(project.path)
                                                val isPinned = pinnedPaths.contains(project.path)
                                                ProjectGridCard(
                                                     modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                                                    project = project,
                                                    isSelectionMode = isSelectionMode,
                                                    isSelected = isSelected,
                                                    isPinned = isPinned,
                                                     showLastModifiedDate = showLastModifiedDate,
                                                     showTypeTag = showTypeTag,
                                                     iconFile = iconFiles[project.path],
                                                    dateFormatter = dateFormatter,
                                                    onSelectChange = { checked ->
                                                        selectedPaths = if (checked) selectedPaths + project.path else selectedPaths - project.path
                                                    },
                                                    onClick = {
                                                        if (isSelectionMode) {
                                                            selectedPaths = toggleSelection(selectedPaths, project.path)
                                                        } else {
                                                            onProjectClick(project)
                                                        }
                                                    },
                                                    onLongClick = {
                                                        performHaptic()
                                                        if (!isSelectionMode) {
                                                            selectedProject = project
                                                            showSheet = true
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    ProjectLayoutMode.LIST -> {
                                        LazyColumn(
                                            state = listState,
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            items(
                                                items = displayedProjects,
                                                key = { project -> project.path }
                                            ) { project ->
                                                val isSelected = selectedPaths.contains(project.path)
                                                val isPinned = pinnedPaths.contains(project.path)
                                                ProjectCard(
                                                     modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null),
                                                    project = project,
                                                    isSelectionMode = isSelectionMode,
                                                    isSelected = isSelected,
                                                    isPinned = isPinned,
                                                     showLastModifiedDate = showLastModifiedDate,
                                                     showTypeTag = showTypeTag,
                                                     showProjectColorBar = showProjectColorBar,
                                                     iconFile = iconFiles[project.path],
                                                    dateFormatter = dateFormatter,
                                                    onSelectChange = { checked ->
                                                        selectedPaths = if (checked) selectedPaths + project.path
                                                                        else selectedPaths - project.path
                                                    },
                                                    onClick = {
                                                        if (isSelectionMode) {
                                                            selectedPaths = toggleSelection(selectedPaths, project.path)
                                                        } else {
                                                            onProjectClick(project)
                                                        }
                                                    },
                                                    onLongClick = {
                                                        performHaptic()
                                                        if (!isSelectionMode) {
                                                            selectedProject = project
                                                            showSheet = true
                                                        }
                                                    }
                                                )
                                        }
                                    }
                                    }
                                    }
                                }
                                }
                                displayedProjects.isEmpty() -> {
                                    Column(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(88.dp)
                                                .clip(RoundedCornerShape(24.dp))
                                                .background(
                                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                if (searchQuery.isNotBlank()) Icons.Default.SearchOff
                                                else Icons.Default.FolderOpen,
                                                contentDescription = null,
                                                modifier = Modifier.size(44.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(16.dp))
                                        Text(
                                            text = if (searchQuery.isNotBlank()) "没有匹配的项目" else "暂无项目",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = if (searchQuery.isNotBlank())
                                                "尝试其他关键词搜索"
                                            else
                                                "点击右下角 + 创建第一个项目",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                    }
                                }
                            }

                            HomeBannerAd(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(start = 12.dp, end = 88.dp, bottom = 12.dp)
                            )

                            if (!isSelectionMode && !isSearchActive) {
                                FloatingActionButton(
                                    onClick = onCreateProject,
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(16.dp)
                                        .offset {
                                            IntOffset(
                                                fabOffsetX.coerceIn(minOffsetX, maxOffsetX).roundToInt(),
                                                fabOffsetY.coerceIn(minOffsetY, maxOffsetY).roundToInt()
                                            )
                                        }
                                        .pointerInput(minOffsetX, minOffsetY) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { performHaptic() },
                                                onDragEnd = {
                                                    val savedX = fabOffsetX.coerceIn(minOffsetX, maxOffsetX)
                                                    val savedY = fabOffsetY.coerceIn(minOffsetY, maxOffsetY)
                                                    fabPrefs.edit()
                                                        .putFloat(KEY_FAB_OFFSET_X, savedX)
                                                        .putFloat(KEY_FAB_OFFSET_Y, savedY)
                                                        .apply()
                                                }
                                            ) { _, dragAmount ->
                                                fabOffsetX = (fabOffsetX + dragAmount.x).coerceIn(minOffsetX, maxOffsetX)
                                                fabOffsetY = (fabOffsetY + dragAmount.y).coerceIn(minOffsetY, maxOffsetY)
                                            }
                                        }
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "新建项目")
                                }
                            }
                         }
                         }

                         // ... 以下BottomSheet等弹窗内容无需修改，完全保持原样即可 ...
                        // 项目底部操作弹窗
                        if (showSheet && selectedProject != null) {
                            val currentProject = selectedProject!!
                            val isCurrentlyPinned = pinnedPaths.contains(currentProject.path)
                            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                            ModalBottomSheet(
                                onDismissRequest = { showSheet = false },
                                sheetState = sheetState,
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                dragHandle = {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 12.dp, bottom = 4.dp)
                                            .width(32.dp)
                                            .height(4.dp)
                                            .clip(CircleShape)
                                            .background(
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                            )
                                    )
                                }
                            ) {
                                val typeColor = when (currentProject.type) {
                                    ProjectType.WEB     -> Color(0xFF2196F3)
                                    ProjectType.APK     -> Color(0xFF4CAF50)
                                    ProjectType.PHP     -> Color(0xFF777BB4)
                                    ProjectType.NODEJS -> Color(0xFF339933)
                                }
                                val typeLabel2 = when (currentProject.type) {
                                    ProjectType.WEB     -> "Web 项目"
                                    ProjectType.APK     -> "APK 项目"
                                    ProjectType.PHP     -> "PHP 项目"
                                    ProjectType.NODEJS -> "Node.js"
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 24.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(vertical = 8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(typeColor.copy(alpha = 0.08f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            val iconFile = iconFiles[currentProject.path]
                                            if (iconFile != null && iconFile.file.exists()) {
                                                val context = LocalContext.current
                                                val iconModel = remember(iconFile.memoryCacheKey) {
                                                    ImageRequest.Builder(context)
                                                        .data(iconFile.file)
                                                        .placeholderMemoryCacheKey(iconFile.memoryCacheKey)
                                                        .memoryCacheKey(iconFile.memoryCacheKey)
                                                        .diskCacheKey(iconFile.memoryCacheKey)
                                                        .crossfade(false)
                                                        .build()
                                                }
                                                AsyncImage(
                                                    model = iconModel,
                                                    contentDescription = "${currentProject.name} 项目图标",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(RoundedCornerShape(10.dp))
                                                )
                                            } else {
                                                ProjectTypeIcon(
                                                    type = currentProject.type,
                                                    contentColor = typeColor,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = currentProject.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = typeLabel2,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = typeColor
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 0.dp,
                                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            BottomSheetItem(
                                                label = if (isCurrentlyPinned) "取消置顶" else "置顶项目",
                                                icon = {
                                                    Icon(
                                                        Icons.Default.PushPin,
                                                        contentDescription = null,
                                                        tint = if (isCurrentlyPinned) MaterialTheme.colorScheme.onSurfaceVariant
                                                               else Color(0xFFFFC107),
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                },
                                                showDivider = true,
                                                onClick = {
                                                    val path = currentProject.path
                                                    pinnedPaths = if (isCurrentlyPinned) pinnedPaths - path
                                                                  else pinnedPaths + path
                                                    savePinned()
                                                    showSheet = false
                                                }
                                            )
                                            BottomSheetItem(
                                                label = "重命名",
                                                icon = {
                                                    Icon(
                                                        Icons.Default.DriveFileRenameOutline,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                },
                                                showDivider = true,
                                                onClick = {
                                                    showSheet = false
                                                    onRenameProject(currentProject)
                                                }
                                            )
                                            BottomSheetItem(
                                                label = "项目配置",
                                                sublabel = "编辑应用名称、包名、签名等",
                                                icon = {
                                                    Icon(
                                                        Icons.Default.Tune,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                },
                                                showDivider = currentProject.type == ProjectType.WEB || currentProject.type == ProjectType.APK || currentProject.type == ProjectType.PHP,
                                                onClick = {
                                                    showSheet = false
                                                    openConfig(currentProject)
                                                }
                                            )
                                            if (currentProject.type == ProjectType.WEB) {
                                                BottomSheetItem(
                                                    label = "转换为 APK 项目",
                                                    sublabel = "将 Web 项目升级为原生 APK",
                                                    icon = {
                                                        ProjectTypeIcon(
                                                            type = ProjectType.APK,
                                                            contentColor = Color(0xFF4CAF50),
                                                            modifier = Modifier.size(20.dp),
                                                        )
                                                    },
                                                    labelColor = Color(0xFF4CAF50),
                                                    showDivider = false,
                                                    onClick = {
                                                        showSheet = false
                                                        projectToConvert = currentProject.copy(type = ProjectType.APK)
                                                        showConvertConfirm = true
                                                    }
                                                )
                                                BottomSheetItem(
                                                    label = "转换为 PHP 项目",
                                                    sublabel = "启用 PHP 运行环境和 PHP 项目配置",
                                                    icon = {
                                                        ProjectTypeIcon(
                                                            type = ProjectType.PHP,
                                                            contentColor = Color(0xFF777BB4),
                                                            modifier = Modifier.size(20.dp),
                                                        )
                                                    },
                                                    labelColor = Color(0xFF777BB4),
                                                    showDivider = false,
                                                    onClick = {
                                                        showSheet = false
                                                        projectToConvert = currentProject.copy(type = ProjectType.PHP)
                                                        showConvertConfirm = true
                                                    }
                                                )
                                            }
                                            if (currentProject.type == ProjectType.APK) {
                                                BottomSheetItem(
                                                    label = "转换为 PHP 项目",
                                                    sublabel = "启用 PHP 运行环境和 PHP 项目配置",
                                                    icon = {
                                                        ProjectTypeIcon(
                                                            type = ProjectType.PHP,
                                                            contentColor = Color(0xFF777BB4),
                                                            modifier = Modifier.size(20.dp),
                                                        )
                                                    },
                                                    labelColor = Color(0xFF777BB4),
                                                    showDivider = false,
                                                    onClick = {
                                                        showSheet = false
                                                        projectToConvert = currentProject.copy(type = ProjectType.PHP)
                                                        showConvertConfirm = true
                                                    }
                                                )
                                            }
                                            if (currentProject.type == ProjectType.PHP) {
                                                BottomSheetItem(
                                                    label = "转换为 APK 项目",
                                                    sublabel = "切换为标准 APK 项目配置",
                                                    icon = {
                                                        ProjectTypeIcon(
                                                            type = ProjectType.APK,
                                                            contentColor = Color(0xFF4CAF50),
                                                            modifier = Modifier.size(20.dp),
                                                        )
                                                    },
                                                    labelColor = Color(0xFF4CAF50),
                                                    showDivider = false,
                                                    onClick = {
                                                        showSheet = false
                                                        projectToConvert = currentProject.copy(type = ProjectType.APK)
                                                        showConvertConfirm = true
                                                    }
                                                )
                                            }
                                            if (currentProject.type == ProjectType.APK || currentProject.type == ProjectType.PHP) {
                                                BottomSheetItem(
                                                    label = "转换为 Web 项目",
                                                    sublabel = "将 APK 项目降级为 Web 项目",
                                                    icon = {
                                                        ProjectTypeIcon(
                                                            type = ProjectType.WEB,
                                                            contentColor = Color(0xFF2196F3),
                                                            modifier = Modifier.size(20.dp),
                                                        )
                                                    },
                                                    labelColor = Color(0xFF2196F3),
                                                    showDivider = false,
                                                    onClick = {
                                                        showSheet = false
                                                        projectToConvertToWeb = currentProject
                                                        showConvertToWebConfirm = true
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 0.dp,
                                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    ) {
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            if (McpFeatureSettings.isProjectMenuEnabled(context)) {
                                                BottomSheetItem(
                                                    label = "启动 MCP 服务",
                                                    sublabel = "允许本机客户端访问此项目",
                                                    icon = {
                                                        Icon(
                                                            Icons.Default.Hub,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    },
                                                    showDivider = true,
                                                    onClick = {
                                                        showSheet = false
                                                        runCatching { McpServerController.start(context, currentProject.path) }
                                                            .onSuccess { showMcpDialog = true }
                                                            .onFailure {
                                                                Toast.makeText(context, "MCP 服务启动失败", Toast.LENGTH_SHORT).show()
                                                            }
                                                    }
                                                )
                                            }
                                            BottomSheetItem(
                                                label = "多选模式",
                                                icon = {
                                                    Icon(
                                                        Icons.Default.Checklist,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                },
                                                showDivider = true,
                                                onClick = {
                                                    showSheet = false
                                                    applyHomeMode(HomeModeAction.OpenSelection(setOf(currentProject.path)))
                                                }
                                            )
                                            BottomSheetItem(
                                                label = "打包分享",
                                                icon = {
                                                    Icon(
                                                        Icons.Default.Share,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                },
                                                showDivider = false,
                                                onClick = {
                                                    showSheet = false
                                                    onShareMultiple(setOf(currentProject.path))
                                                }
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f),
                                        tonalElevation = 0.dp,
                                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.2f))
                                    ) {
                                        BottomSheetItem(
                                            label = "删除项目",
                                            icon = {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            },
                                            labelColor = MaterialTheme.colorScheme.error,
                                            showDivider = false,
                                            onClick = {
                                                showSheet = false
                                                requestDeleteSingle(currentProject)
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (showMcpDialog) {
                            McpConnectionDialog(
                                state = mcpState,
                                onCopy = { value ->
                                    clipboard.setText(AnnotatedString(value))
                                    Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                                },
                                onStop = {
                                    McpServerController.stop(context)
                                    showMcpDialog = false
                                },
                                onDismiss = { showMcpDialog = false }
                            )
                        }

                        // 转换为Web项目确认弹窗
                        if (showConvertToWebConfirm && projectToConvertToWeb != null) {
                            val target = projectToConvertToWeb!!
                            val sourceTypeName = target.type.displayName
                            AlertDialog(
                                onDismissRequest = { showConvertToWebConfirm = false },
                                icon = {
                                    ProjectTypeIcon(
                                        type = ProjectType.WEB,
                                        contentColor = Color(0xFF2196F3),
                                        modifier = Modifier.size(28.dp),
                                    )
                                },
                                title = { Text("转换为 Web 项目") },
                                text = {
                                    Text(
                                        "将「${target.name}」从 ${sourceTypeName} 转换为 Web 项目类型。\n\n" +
                                        "转换后将移除包名、签名、保护等打包配置。\n\n" +
                                        "此操作仅修改配置文件，不会删除任何代码或资源。"
                                    )
                                },
                                confirmButton = {
                                    Button(
                                        onClick = {
                                            showConvertToWebConfirm = false
                                            doConvertToWeb(target)
                                            projectToConvertToWeb = null
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF2196F3)
                                        )
                                    ) { Text("确认转换") }
                                },
                                dismissButton = {
                                    TextButton(onClick = {
                                        showConvertToWebConfirm = false
                                        projectToConvertToWeb = null
                                    }) { Text("取消") }
                                }
                            )
                        }

                        // 删除确认弹窗
                        if (showDeleteConfirm) {
                            val deleteCount = if (isSelectionMode) selectedPaths.size else 1
                            AlertDialog(
                                onDismissRequest = { showDeleteConfirm = false },
                                icon = {
                                    Icon(
                                        Icons.Default.DeleteForever,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                title = { Text("确认删除") },
                                text = {
                                    Text(
                                        if (isSelectionMode)
                                            "确定要删除选中的 $deleteCount 个项目吗？此操作不可撤销。"
                                        else
                                            "确定要删除「${selectedProject?.name}」吗？此操作不可撤销。"
                                    )
                                },
                                confirmButton = {
                                    Button(
                                        onClick = {
                                            if (isSelectionMode) deleteSelectedProjects()
                                            else selectedProject?.let { deleteSingleProject(it) }
                                            showDeleteConfirm = false
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error
                                        )
                                    ) { Text("确定删除") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
                                }
                            )
                        }

                        // 转换为 APK/PHP 项目确认弹窗
                        if (showConvertConfirm && projectToConvert != null) {
                            val target = projectToConvert!!
                            val targetType = target.type.takeIf { it == ProjectType.PHP } ?: ProjectType.APK
                            val targetColor = if (targetType == ProjectType.PHP) Color(0xFF777BB4) else Color(0xFF4CAF50)
                            AlertDialog(
                                onDismissRequest = { showConvertConfirm = false },
                                icon = {
                                    ProjectTypeIcon(targetType, targetColor, Modifier.size(28.dp))
                                },
                                title = { Text("转换为 ${targetType.displayName}") },
                                text = {
                                    Text(
                                        "将「${target.name}」转换为 ${targetType.displayName}。\n\n" +
                                        "转换后可使用完整的打包功能，配置项也会相应扩展。\n\n" +
                                        "此操作仅修改配置文件，不会删除任何代码或资源。"
                                    )
                                },
                                confirmButton = {
                                    Button(
                                        onClick = {
                                            showConvertConfirm = false
                                            doConvertToNative(target, targetType)
                                            projectToConvert = null
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = targetColor
                                        )
                                    ) { Text("确认转换") }
                                },
                                dismissButton = {
                                    TextButton(onClick = {
                                        showConvertConfirm = false
                                        projectToConvert = null
                                    }) { Text("取消") }
                                }
                            )
                        }
                    }
                }
            }
        }

        communityDialog?.let { state ->
            CommunityEntryDialog(
                state = state,
                onDismiss = { communityDialog = null },
                onConfirm = {
                    communityDialog = null
                    openCommunityTarget(context, state)
                }
            )
        }
    }
}

// ==================== 应用侧边栏内容 ====================

@Composable
private fun HomeBannerAd(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = context as? Activity ?: return
    val policy by AdsRuntime.policy.collectAsState()
    if (!policy.enabled || !policy.bannerEnabled || policy.bannerId.isBlank()) return

    key(policy.bannerEnabled, policy.bannerId) {
        AndroidView(
            factory = { viewContext ->
                FrameLayout(viewContext).also { container ->
                    AdsRuntime.requestBanner(activity, container) { }
                }
            },
            modifier = modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(12.dp))
        )
        DisposableEffect(policy.bannerId) {
            onDispose { AdsRuntime.clearBanner() }
        }
    }
}

@Composable
fun AppSidebarContent(
    onDismiss: () -> Unit,
    onOpenCloudBackup: () -> Unit,
    onOpenUpdateHistory: () -> Unit,
    onOpenToolbox: () -> Unit,
    onOpenAccount: () -> Unit,
    // 默认空实现，保证既有调用方无需改动即可编译
    onOpenCommunity: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val accountLoggedIn = remember { UserAuthManager.isLoggedIn(context) }
    val settingsPrefs = remember(context) { context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE) }
    fun performSidebarHaptic() {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(30, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(30)
        }
    }
    var showPhpSettingsDialog by remember { mutableStateOf(false) }
    var phpIncludeRuntime by remember { mutableStateOf(settingsPrefs.getBoolean("php_include_runtime", true)) }
    var phpPortInput by remember { mutableStateOf(settingsPrefs.getInt("php_port", 5511).toString()) }
    var phpCustomRuntimeDir by remember { mutableStateOf(settingsPrefs.getString("php_custom_runtime_dir", "") ?: "") }
    var nodeIncludeRuntime by remember { mutableStateOf(settingsPrefs.getBoolean("node_include_runtime", true)) }
    var nodePortInput by remember { mutableStateOf(settingsPrefs.getInt("node_port", 5520).toString()) }
    val currentNodeAbi = remember { NodeRuntimeManager.abi() }
    var installedNodeAbis by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(showPhpSettingsDialog) {
        if (showPhpSettingsDialog) {
            installedNodeAbis = withContext(Dispatchers.IO) {
                NodeRuntimeManager.cachedMultiStatus(context).installed.map { it.abi }.toSet()
            }
        }
    }
    var selectedRuntimeAbis by remember {
        mutableStateOf(
            (settingsPrefs.getString("runtime_selected_abis", null)
                ?.split(',')
                ?.map { it.trim() }
                ?.filter { it in NodeRuntimeManager.SUPPORTED_ABIS }
                ?.toSet()
                ?: setOf(currentNodeAbi))
        )
    }

    var sidebarBackgroundUri by remember {
        mutableStateOf(settingsPrefs.getString(KEY_SIDEBAR_BACKGROUND_URI, "") ?: "")
    }
    var defaultBackgroundSeed by remember { mutableStateOf(SidebarBackgroundSession.defaultSeed) }
    val backgroundPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            runCatching { context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            sidebarBackgroundUri = it.toString()
            SettingsRepository.edit(context) { putString(KEY_SIDEBAR_BACKGROUND_URI, sidebarBackgroundUri) }
            Toast.makeText(context, "侧边栏背景图已更新", Toast.LENGTH_SHORT).show()
        }
    }
    var showBackgroundMenu by remember { mutableStateOf(false) }
    val sidebarBackgroundModel by remember(sidebarBackgroundUri, defaultBackgroundSeed) {
        mutableStateOf(sidebarBackgroundUri.takeIf { it.isNotBlank() } ?: "https://picsum.photos/seed/visiodroid-sidebar-$defaultBackgroundSeed/700/320")
    }
    val sidebarBackgroundRequest = remember(sidebarBackgroundModel) {
        ImageRequest.Builder(context)
            .data(sidebarBackgroundModel)
            .crossfade(true)
            .build()
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // ── 顶部封面区域：状态栏已被隐藏，直接填满顶部 ──────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { },
                    onLongClick = {
                        performSidebarHaptic()
                        showBackgroundMenu = true
                    }
                )
        ) {
            AsyncImage(
                model = sidebarBackgroundRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // 顶部深色渐变（防止状态栏图标看不清）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.45f)
                    .align(Alignment.TopStart)
                    .background(
                        brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color.Transparent
                            )
                        )
                    )
            )
            // 底部深色渐变（让文字清晰）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.55f)
                    .align(Alignment.BottomStart)
                    .background(
                        brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
            )
            // 关闭按钮（右上角，状态栏已隐藏无需额外 padding）
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp, top = 8.dp),
                contentAlignment = Alignment.TopEnd
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "关闭侧边栏",
                        tint = Color.White.copy(alpha = 0.9f)
                    )
                }
            }
            if (showBackgroundMenu) {
                ModalBottomSheet(
                    onDismissRequest = { showBackgroundMenu = false },
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("侧边栏背景", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            if (sidebarBackgroundUri.isBlank()) "当前使用默认背景，可刷新随机图或选择自定义图片。" else "当前使用自定义背景，可更换图片或恢复默认。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (sidebarBackgroundUri.isBlank()) {
                            SidebarBackgroundAction(Icons.Default.Refresh, "刷新默认背景", "重新拉取默认随机背景") {
                                showBackgroundMenu = false
                                SidebarBackgroundSession.defaultSeed = System.currentTimeMillis()
                                defaultBackgroundSeed = SidebarBackgroundSession.defaultSeed
                                Toast.makeText(context, "默认背景已刷新", Toast.LENGTH_SHORT).show()
                            }
                        }
                        SidebarBackgroundAction(Icons.Default.Image, if (sidebarBackgroundUri.isBlank()) "选择自定义背景" else "更换背景图", "从本地选择一张图片作为侧边栏封面") {
                            showBackgroundMenu = false
                            backgroundPicker.launch(arrayOf("image/*"))
                        }
                        if (sidebarBackgroundUri.isNotBlank()) {
                            SidebarBackgroundAction(Icons.Default.Restore, "恢复默认背景", "清除自定义图片并使用默认背景") {
                                showBackgroundMenu = false
                                sidebarBackgroundUri = ""
                                SidebarBackgroundSession.defaultSeed = System.currentTimeMillis()
                                defaultBackgroundSeed = SidebarBackgroundSession.defaultSeed
                                SettingsRepository.edit(context) { remove(KEY_SIDEBAR_BACKGROUND_URI) }
                                Toast.makeText(context, "已恢复默认背景图", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
            // ── App 图标（右下角）+ 名称（底部左侧）─────────────────────────
            // 软件名称和副标题放底部左侧
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "VisioDroid Studio",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    letterSpacing = 0.3.sp
                )
                Text(
                    text = "可视化安卓开发环境",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.75f),
                    letterSpacing = 0.3.sp
                )
            }
        }

        // ── 功能菜单列表 ─────────────────────────────────────────────────
        androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            // —— 账户信息 ——
            item {
                SidebarSectionHeader(title = "账户信息")
            }

            // —— 其他功能 ——
            item {
                SidebarSectionHeader(title = "更多功能")
            }
            item {
                SidebarMenuItem(
                    icon = Icons.Default.Apps,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "开发者工具箱",
                    subtitle = "打开实用开发工具集合",
                    onClick = onOpenToolbox
                )
            }
            item {
                SidebarMenuItem(
                    icon = Icons.Default.Forum,
                    iconTint = Color(0xFF2196F3),
                    title = "社区交流",
                    subtitle = "与开发者交流、反馈问题",
                    onClick = onOpenCommunity
                )
            }
            item {
                SidebarMenuItem(
                    icon = Icons.Default.CloudSync,
                    iconTint = Color(0xFF9C27B0),
                    title = "云端备份",
                    subtitle = "自备 WebDAV 或 HTTPS 存储服务",
                    onClick = onOpenCloudBackup
                )
            }
            item {
                SidebarMenuItem(
                    icon = Icons.Default.Newspaper,
                    iconTint = Color(0xFFE91E63),
                    title = "历史更新",
                    subtitle = "查看正式版历史版本与更新内容",
                    onClick = onOpenUpdateHistory
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }

        // ── 底部版本信息 ─────────────────────────────────────────────────
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            thickness = 0.5.dp
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "VisioDroid Studio · ZFSN",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        }

        if (showPhpSettingsDialog) {
            PhpBuildSettingsDialog(
                includeRuntime = phpIncludeRuntime,
                phpPortInput = phpPortInput,
                customRuntimeDir = phpCustomRuntimeDir,
                nodeIncludeRuntime = nodeIncludeRuntime,
                nodePortInput = nodePortInput,
                supportedAbis = NodeRuntimeManager.SUPPORTED_ABIS,
                installedAbis = installedNodeAbis,
                selectedAbis = selectedRuntimeAbis,
                onIncludeRuntimeChange = {
                    phpIncludeRuntime = it
                },
                onPortChange = { value ->
                    phpPortInput = value.filter(Char::isDigit).take(5)
                },
                onCustomRuntimeDirChange = {
                    phpCustomRuntimeDir = it
                },
                onNodeIncludeRuntimeChange = {
                    nodeIncludeRuntime = it
                },
                onNodePortChange = { value ->
                    nodePortInput = value.filter(Char::isDigit).take(5)
                },
                onAbiToggle = { abi ->
                    selectedRuntimeAbis = if (abi in selectedRuntimeAbis) selectedRuntimeAbis - abi else selectedRuntimeAbis + abi
                },
                onConfirm = {
                    val phpPort = phpPortInput.toIntOrNull()?.takeIf(::isAllowedShellPhpPort)
                    val nodePort = nodePortInput.toIntOrNull()?.takeIf(::isAllowedShellPhpPort)
                    SettingsRepository.edit(context) {
                        putBoolean("php_include_runtime", phpIncludeRuntime)
                        putInt("php_port", phpPort ?: settingsPrefs.getInt("php_port", 5511))
                        putString("php_custom_runtime_dir", phpCustomRuntimeDir)
                        putBoolean("node_include_runtime", nodeIncludeRuntime)
                        putInt("node_port", nodePort ?: settingsPrefs.getInt("node_port", 5520))
                        putString("runtime_selected_abis", selectedRuntimeAbis.joinToString(","))
                    }
                    showPhpSettingsDialog = false
                },
                onDismiss = {
                    phpIncludeRuntime = settingsPrefs.getBoolean("php_include_runtime", true)
                    phpPortInput = settingsPrefs.getInt("php_port", 5511).toString()
                    phpCustomRuntimeDir = settingsPrefs.getString("php_custom_runtime_dir", "") ?: ""
                    nodeIncludeRuntime = settingsPrefs.getBoolean("node_include_runtime", true)
                    nodePortInput = settingsPrefs.getInt("node_port", 5520).toString()
                    selectedRuntimeAbis = settingsPrefs.getString("runtime_selected_abis", null)
                        ?.split(',')
                        ?.map(String::trim)
                        ?.filter { it in NodeRuntimeManager.SUPPORTED_ABIS }
                        ?.toSet()
                        ?: setOf(currentNodeAbi)
                    showPhpSettingsDialog = false
                }
            )
        }
    }
}

@Composable
private fun SidebarSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
    )
}

@Composable
private fun SidebarBackgroundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.68f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SidebarMenuItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.4f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (enabled) Modifier.clickable(onClick = onClick)
                else Modifier
            )
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier
                .size(40.dp)
                .graphicsLayer { this.alpha = alpha },
            shape = RoundedCornerShape(10.dp),
            color = iconTint.copy(alpha = 0.12f)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .graphicsLayer { this.alpha = alpha }
                .padding(vertical = 10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!enabled) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = "敬请期待",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

// ==================== 以下所有组件保持不变 ====================

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProjectGridCard(
    project: ProjectListItem,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isPinned: Boolean,
    showLastModifiedDate: Boolean,
    showTypeTag: Boolean,
    iconFile: ProjectIconFile?,
    dateFormatter: SimpleDateFormat,
    onSelectChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val cardScale by animateFloatAsState(
        targetValue = if (isSelected) 0.975f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "grid_card_selection_scale"
    )
    val typeColor = getProjectIconBackground(project.type)
    val typeLabel = remember(project.type) {
        when (project.type) {
            ProjectType.APK -> "APK"
            ProjectType.PHP -> "PHP"
            ProjectType.WEB -> "WEB"
            ProjectType.NODEJS -> "Node.js"
        }
    }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .scale(cardScale)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                isPinned -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(8.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(typeColor.copy(alpha = 0.08f))
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(60.dp),
                contentAlignment = Alignment.Center
            ) {
                if (iconFile != null && iconFile.file.exists()) {
                    val context = LocalContext.current
                    val iconModel = remember(iconFile.memoryCacheKey) {
                        ImageRequest.Builder(context)
                            .data(iconFile.file)
                            .placeholderMemoryCacheKey(iconFile.memoryCacheKey)
                            .memoryCacheKey(iconFile.memoryCacheKey)
                            .diskCacheKey(iconFile.memoryCacheKey)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = iconModel,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                    )
                } else if (project.type == ProjectType.PHP) {
                    ProjectTypeIcon(
                        type = project.type,
                        contentColor = typeColor,
                        modifier = Modifier.size(44.dp)
                    )
                } else {
                    ProjectTypeIcon(type = project.type, contentColor = typeColor, modifier = Modifier.size(44.dp))
                }
            }
            if (isSelectionMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = onSelectChange,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                )
            } else if (isPinned) {
                Surface(
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                ) {
                    Icon(Icons.Default.Star, contentDescription = "已置顶", tint = Color(0xFFFFC107), modifier = Modifier.padding(5.dp).size(16.dp))
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = project.name,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                if (showTypeTag) {
                    Surface(color = typeColor.copy(alpha = 0.14f), contentColor = typeColor, shape = RoundedCornerShape(999.dp)) {
                        Text(typeLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                }
                if (showLastModifiedDate) {
                    Text(
                        text = dateFormatter.format(Date(project.lastModified)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProjectCard(
    project: ProjectListItem,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    isPinned: Boolean,
    showLastModifiedDate: Boolean,
    showTypeTag: Boolean,
    showProjectColorBar: Boolean,
    iconFile: ProjectIconFile?,
    dateFormatter: SimpleDateFormat,
    onSelectChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }

    val cardScale by animateFloatAsState(
        targetValue = if (isSelected) 0.975f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "card_selection_scale"
    )

    val typeLabel = remember(project.type) {
        when (project.type) {
            ProjectType.APK     -> "APK"
            ProjectType.PHP     -> "PHP"
            ProjectType.WEB     -> "WEB"
            ProjectType.NODEJS -> "Node.js"
        }
    }
    val typeColor = getProjectIconBackground(project.type)
    val shouldShowPackageName = remember(project.type) { project.type != ProjectType.WEB }
    val packageNameText = remember(project.packageName) { project.packageName.ifBlank { "无包名" } }
    var showDetailsDialog by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .scale(cardScale)
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                isPinned   -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                else       -> MaterialTheme.colorScheme.surface
            }
        ),
        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                 else BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState = isSelectionMode,
                transitionSpec = { VdsMotion.fadeContent },
                label = "selection_mode_leading"
            ) { selectionMode ->
                if (selectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = onSelectChange,
                        modifier = Modifier.padding(start = 4.dp, end = 8.dp)
                    )
                } else {
                    if (showProjectColorBar) {
                        Row {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(72.dp)
                                    .background(
                                        color = typeColor.copy(alpha = if (isPinned) 1f else 0.85f),
                                        shape = RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)
                                    )
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                        }
                    } else {
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(typeColor.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                if (iconFile != null && iconFile.file.exists()) {
                    val context = LocalContext.current
                    val iconModel = remember(iconFile.memoryCacheKey) {
                        coil.request.ImageRequest.Builder(context)
                            .data(iconFile.file)
                            .placeholderMemoryCacheKey(iconFile.memoryCacheKey)
                            .memoryCacheKey(iconFile.memoryCacheKey)
                            .diskCacheKey(iconFile.memoryCacheKey)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = iconModel,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (project.type == ProjectType.PHP) {
                    ProjectTypeIcon(
                        type = project.type,
                        contentColor = typeColor,
                        modifier = Modifier.size(24.dp)
                    )
                } else {
                    ProjectTypeIcon(
                        type = project.type,
                        contentColor = typeColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = project.name,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    AnimatedVisibility(
                        visible = isPinned,
                        enter = VdsMotion.fadeEnter,
                        exit  = VdsMotion.fadeExit
                    ) {
                        Icon(
                            Icons.Default.Star,
                            contentDescription = "已置顶",
                            tint = Color(0xFFFFC107),
                            modifier = Modifier
                                .padding(start = 5.dp)
                                .size(15.dp)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (showTypeTag) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = typeColor.copy(alpha = 0.15f),
                                contentColor = typeColor,
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = typeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                    }
                    if (shouldShowPackageName) {
                        Text(
                            text = packageNameText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(end = 4.dp)
            ) {
                IconButton(
                    onClick = { showDetailsDialog = true },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = "查看项目详情",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(16.dp)
                    )
                }
                if (showLastModifiedDate) {
                    Text(
                        text = dateFormatter.format(Date(project.lastModified)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }

    if (showDetailsDialog) {
        AlertDialog(
            onDismissRequest = { showDetailsDialog = false },
            icon = {
                Icon(
                    Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("项目详情") },
            text = {
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("项目名称：${project.name}")
                        if (shouldShowPackageName) {
                            Text("包名：$packageNameText")
                        }
                        Text("路径：${project.path}")
                        Text("类型：$typeLabel")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDetailsDialog = false }) { Text("关闭") }
            }
        )
    }
}

@Composable
private fun McpConnectionDialog(
    state: McpConnectionState?,
    onCopy: (String) -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Hub, contentDescription = null) },
        title = { Text("同设备 MCP 连接") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val status = when {
                    state == null -> "会话已停止"
                    state.error != null -> state.error
                    state.running -> "服务已就绪"
                    else -> "正在启动服务"
                }
                Text(status, color = if (state?.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                state?.takeIf { it.running }?.let { connection ->
                    McpConnectionValue(
                        label = "Endpoint",
                        value = connection.endpoint,
                        onCopy = onCopy
                    )
                    Text(
                        "仅监听 127.0.0.1，客户端只能访问当前授权项目。覆盖已有文件前需携带 read_file 返回的 version。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            if (state != null) {
                TextButton(onClick = onStop) { Text("停止连接") }
            } else {
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        }
    )
}

@Composable
private fun McpConnectionValue(label: String, value: String, onCopy: (String) -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                SelectionContainer {
                    Text(value, style = MaterialTheme.typography.bodySmall)
                }
            }
            IconButton(onClick = { onCopy(value) }) {
                Icon(Icons.Default.ContentCopy, contentDescription = "复制 $label")
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BottomSheetItem(
    label: String,
    sublabel: String? = null,
    icon: @Composable () -> Unit,
    labelColor: Color = Color.Unspecified,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = LocalIndication.current,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = if (sublabel != null) 10.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        icon()
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (labelColor == Color.Unspecified) MaterialTheme.colorScheme.onSurface else labelColor
            )
            if (sublabel != null) {
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    if (showDivider) {
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            modifier = Modifier.padding(start = 50.dp)
        )
    }
}

@Composable
fun getProjectIconBackground(type: ProjectType): Color = when (type) {
    ProjectType.APK     -> Color(0xFF4CAF50)
    ProjectType.PHP     -> Color(0xFF777BB4)
    ProjectType.WEB     -> Color(0xFF2196F3)
    ProjectType.NODEJS -> Color(0xFF339933)
}

// ==================== 社区入口 ====================

/** 社区配套客户端包名。 */
private const val COMMUNITY_TARGET_PACKAGE = "com.toolx.codera"

/**
 * 社区客户端下载页。
 *
 * 目前为占位地址（沿用项目既有域名），后续替换为真实下载页即可，
 * 不涉及其他改动。
 */
private const val COMMUNITY_DOWNLOAD_URL = com.zfsn.visiodroidstudio.OpenSourceConfig.HOMEPAGE

/** 弹窗里只展示域名，完整链接放按钮文案里反而更占地方。 */
private val COMMUNITY_DOWNLOAD_HOST = COMMUNITY_DOWNLOAD_URL.substringAfter("://")

/**
 * 社区入口弹窗的内容。
 *
 * [installed] 为 true 时提供「打开」，false 时提供「前往下载」。
 * 检测异常时按未安装处理——跳下载页至少能让用户拿到客户端，
 * 比静默失败或崩溃更好。
 */
private data class CommunityDialogState(
    val installed: Boolean
)

/**
 * 判断社区客户端是否已安装。
 *
 * 只捕获 Exception：查询已安装应用在不同 ROM 上可能抛
 * NameNotFoundException / SecurityException / 厂商自定义异常，
 * 任何一种都不应让点击「社区交流」直接崩溃。
 */
private fun detectCommunityState(context: Context): CommunityDialogState {
    val installed = runCatching {
        context.packageManager.getPackageInfo(COMMUNITY_TARGET_PACKAGE, 0)
        true
    }.getOrDefault(false)
    return CommunityDialogState(installed = installed)
}

/**
 * 执行弹窗确认动作：已安装则启动客户端，未安装则打开下载页。
 *
 * 两条路径都可能因 ROM 限制抛 ActivityNotFoundException，
 * 失败时用 Toast 明确告知，避免用户以为「点了没反应」。
 */
private fun openCommunityTarget(context: Context, state: CommunityDialogState) {
    val intent = if (state.installed) {
        context.packageManager.getLaunchIntentForPackage(COMMUNITY_TARGET_PACKAGE)
            ?: Intent(Intent.ACTION_VIEW, Uri.parse(COMMUNITY_DOWNLOAD_URL))
    } else {
        Intent(Intent.ACTION_VIEW, Uri.parse(COMMUNITY_DOWNLOAD_URL))
    }
    val launched = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
    if (!launched) {
        Toast.makeText(context, "没有找到可打开的应用，请手动访问 $COMMUNITY_DOWNLOAD_URL", Toast.LENGTH_LONG).show()
    }
}

/**
 * 社区入口弹窗。
 *
 * 使用客户端自身的品牌图标承托在渐变淡底圆角方块里，标题与说明居中；
 * 未安装时把下载域名收进标签块，避免长链接把正文撑散。
 * 主操作实心、次操作纯文字。
 */
@Composable
private fun CommunityEntryDialog(
    state: CommunityDialogState,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.10f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.codera_logo),
                    contentDescription = "Codera",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(46.dp)
                )
            }
        },
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Codera",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "开发者社区客户端",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (state.installed) {
                        "已检测到 Codera 客户端，可直接打开，与开发者和其他用户交流。"
                    } else {
                        "未检测到 Codera 客户端。安装后即可加入社区，与开发者和其他用户交流。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    lineHeight = 21.sp,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!state.installed) {
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = COMMUNITY_DOWNLOAD_HOST,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(
                    imageVector = if (state.installed) Icons.Default.OpenInNew
                                  else Icons.Default.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (state.installed) "打开 Codera" else "前往下载",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "以后再说",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    )
}

@Composable
private fun ProjectTypeIcon(
    type: ProjectType,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    val legacyApk = type == ProjectType.APK
    if (legacyApk) {
        Icon(
            imageVector = Icons.Default.Android,
            contentDescription = "APK 项目",
            tint = contentColor,
            modifier = modifier,
        )
    } else {
        ProjectTypeResourceIcon(type = type, tint = contentColor, modifier = modifier)
    }
}
