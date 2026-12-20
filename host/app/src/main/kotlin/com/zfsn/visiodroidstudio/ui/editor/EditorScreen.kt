package com.zfsn.visiodroidstudio.ui.editor

import android.content.ClipData
import android.content.Intent
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.view.View
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import com.zfsn.visiodroidstudio.ui.expressive.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.abs
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.snapshots.Snapshot
import androidx.core.view.doOnLayout
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import android.widget.FrameLayout
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import com.zfsn.visiodroidstudio.ApkBuildScreen
import com.zfsn.visiodroidstudio.UserAuthManager
import com.zfsn.visiodroidstudio.PermissionSelectionDialog
import com.zfsn.visiodroidstudio.ProjectConfigData
import com.zfsn.visiodroidstudio.ProjectSigningCredentialStore
import com.zfsn.visiodroidstudio.ProjectConfigSigningSanitizer
import com.zfsn.visiodroidstudio.ProjectIdentity
import com.zfsn.visiodroidstudio.PackagingConfigCodec
import com.zfsn.visiodroidstudio.nativebridge.NativeModuleConfig
import com.zfsn.visiodroidstudio.ProjectType
import com.zfsn.visiodroidstudio.ProtectionOption
import com.zfsn.visiodroidstudio.R
import com.zfsn.visiodroidstudio.terminal.TerminalIntents
import com.zfsn.visiodroidstudio.ShellSecurityPolicy
import com.zfsn.visiodroidstudio.ShellStartupPerformanceMode
import com.zfsn.visiodroidstudio.backup.BackupManager
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import com.zfsn.visiodroidstudio.ui.theme.AppThemeState
import com.zfsn.visiodroidstudio.ui.screens.SettingsDefaults
import com.zfsn.visiodroidstudio.ui.editor.database.ProjectDatabaseScreen
import com.zfsn.visiodroidstudio.ui.settings.PreferenceSlider
import com.zfsn.visiodroidstudio.ui.theme.effectiveAppDark
import com.zfsn.visiodroidstudio.ui.screens.SettingsRepository
import io.github.rosemoe.sora.text.Content
import io.github.rosemoe.sora.event.ContentChangeEvent
import io.github.rosemoe.sora.event.SelectionChangeEvent
import io.github.rosemoe.sora.event.TextSizeChangeEvent
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rk.commands.CommandPaletteHost
import com.rk.components.GlobalDialogs
import com.rk.editor.Editor as VdsCodeEditor
import com.rk.file.FileWrapper
import com.rk.search.CodeSearchDialog
import com.rk.tabs.editor.CurrentEditorStateDialogs
import com.rk.tabs.editor.VdsEditorTabRegistry
import com.rk.lsp.formatDocumentSuspend
import com.rk.settings.Settings
import com.rk.resources.drawables
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.subscribeAlways
import io.github.rosemoe.sora.widget.component.EditorAutoCompletion
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import io.github.rosemoe.sora.widget.schemes.SchemeDarcula
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import com.zfsn.visiodroidstudio.ui.editor.plugin.PluginManager
import com.zfsn.visiodroidstudio.ui.editor.plugin.PluginEditorHost
import com.zfsn.visiodroidstudio.ui.editor.plugin.PluginUiScreen
import com.zfsn.visiodroidstudio.ui.editor.plugin.PluginContributionStrip
import com.zfsn.visiodroidstudio.ui.editor.plugin.PluginActionStrip
import com.zfsn.visiodroidstudio.ui.editor.plugin.PluginOverflowMenuIcon
import com.zfsn.visiodroidstudio.ui.editor.plugin.PluginStatusBar
import com.zfsn.visiodroidstudio.ui.editor.plugin.PluginFabRow
import com.zfsn.visiodroidstudio.ui.editor.plugin.PluginBreadcrumbBadges
import com.zfsn.visiodroidstudio.ui.editor.plugin.PluginContributionBar
import com.zfsn.visiodroidstudio.ui.editor.plugin.PluginContributionIconActions
import com.zfsn.visiodroidstudio.ui.editor.plugin.PluginContributionMenuItems
import com.zfsn.visiodroidstudio.ui.editor.plugin.PluginContributionPlacement

private typealias FileViewType = EditorFileViewType
private data class OpenFileState(
    val file: File,
    var snapshot: String,
    var dirty: Boolean = false,
    // ── 单编辑器实例 + 多 Model 方案 ──────────────────────────────────────────
    // 每个文件独立保存一份 Sora Content 对象（真正的"数据模型"），
    // 切换标签或从预览页返回时，直接 editor.setText(content) 换掉模型，
    // Content 内部已完美保存了文本内容和自带的 undo/redo 历史栈。
    var contentModel: Content? = null,
    // 光标和滚动位置在切换前同步保存，切换后同步恢复。
    var cursorLine: Int = 0,
    var cursorColumn: Int = 0,
    var scrollX: Int = 0,
    var scrollY: Int = 0
)

private data class FileStamp(
    val lastModified: Long,
    val length: Long
)

private data class LoadedEditorState(
    val file: File,
    val exists: Boolean,
    val viewType: FileViewType,
    val diskSnapshot: String,
    val draftSnapshot: String?,
    val stamp: FileStamp
)

private data class LoadedEditorSession(
    val current: LoadedEditorState,
    val tabs: List<LoadedEditorState>,
    val projectType: ProjectType
)

private data class EditorAppearanceSnapshot(
    val theme: String,
    val dark: Boolean,
    val languageAnalysisEnabled: Boolean,
    val lineSpacing: Float,
    val fileExtension: String,
    val selectedFont: String,
    val fontSize: Float,
    val wordWrap: Boolean,
    val lineNumbers: Boolean,
    val tabWidth: Int,
    val autoComplete: Boolean,
    val showWhitespace: Boolean,
    val highlightCurrentLine: Boolean,
    val highlightBrackets: Boolean,
    val pinLineNumber: Boolean,
    val pinchZoom: Boolean,
    val stickySelection: Boolean,
    val indentGuides: Boolean,
    val showMinimap: Boolean,
)

private data class TextActionToolbarSnapshot(
    val order: List<EditorTextActionId>,
    val iconColor: Int
)

private data class EditorLanguageReadiness(
    val editor: CodeEditor,
    val status: EditorLanguageStatus
)

private fun loadEditorStateBlocking(file: File, draftFile: File): LoadedEditorState {
    val exists = file.exists() && file.isFile
    val viewType = detectFileViewType(file)
    val diskSnapshot = try {
        if (viewType == FileViewType.TEXT && exists) file.readText() else ""
    } catch (_: Exception) {
        ""
    }
    val draftSnapshot = runCatching {
        if (!draftFile.exists() || !draftFile.isFile) return@runCatching null
        if (file.exists() && file.isFile && draftFile.lastModified() < file.lastModified()) {
            draftFile.delete()
            return@runCatching null
        }
        draftFile.readText()
    }.getOrNull()
    return LoadedEditorState(file, exists, viewType, diskSnapshot, draftSnapshot, fileStamp(file))
}

private suspend fun loadInitialEditorState(file: File, draftFile: File): LoadedEditorState =
    withContext(Dispatchers.IO) { loadEditorStateBlocking(file, draftFile) }

private suspend fun loadEditorSession(
    projectDir: File,
    skeleton: EditorSessionSkeleton,
    draftDir: File
): LoadedEditorSession = withContext(Dispatchers.IO) {
    val states = skeleton.tabs.mapNotNull { file ->
        if (!file.exists() || !file.isFile) return@mapNotNull null
        loadEditorStateBlocking(file, File(draftDir, "${file.absolutePath.hashCode()}.draft"))
    }
    val currentFile = skeleton.currentFile
    val current = states.firstOrNull { it.file.absolutePath == currentFile.absolutePath }
        ?: loadEditorStateBlocking(currentFile, File(draftDir, "${currentFile.absolutePath.hashCode()}.draft"))
    LoadedEditorSession(current, states.ifEmpty { listOf(current) }, detectProjectTypeBlocking(projectDir))
}

private suspend fun loadEditorSessionOrFallback(
    projectDir: File,
    skeleton: EditorSessionSkeleton,
    draftDir: File
): LoadedEditorSession = try {
    loadEditorSession(projectDir, skeleton, draftDir)
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    withContext(Dispatchers.IO) {
        val currentFile = skeleton.currentFile
        val current = runCatching {
            loadEditorStateBlocking(currentFile, File(draftDir, "${currentFile.absolutePath.hashCode()}.draft"))
        }.getOrElse {
            LoadedEditorState(
                file = currentFile,
                exists = currentFile.isFile,
                viewType = FileViewType.TEXT,
                diskSnapshot = "",
                draftSnapshot = null,
                stamp = FileStamp(0L, 0L)
            )
        }
        LoadedEditorSession(
            current = current,
            tabs = listOf(current),
            projectType = runCatching { detectProjectTypeBlocking(projectDir) }.getOrDefault(ProjectType.WEB)
        )
    }
}

private fun detectProjectTypeBlocking(projectDir: File): ProjectType {
    val configFile = File(projectDir, "project_config.json")
    val configuredType = runCatching {
        if (!configFile.isFile) return@runCatching null
        JSONObject(configFile.readText()).optString("projectType")
            .takeIf(String::isNotBlank)
            ?.let { value -> runCatching { ProjectType.valueOf(value) }.getOrNull() }
    }.getOrNull()
    if (configuredType != null) return configuredType

    val manifestPaths = listOf("AndroidManifest.xml", "src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")
    val phpIndexPaths = listOf("index.php", "app/index.php", "web/index.php", "public/index.php")
    val gradlePaths = listOf("build.gradle.kts", "build.gradle", "app/build.gradle.kts", "app/build.gradle")
    return when {
        phpIndexPaths.any { File(projectDir, it).exists() } -> ProjectType.PHP
        File(projectDir, "package.json").exists() -> ProjectType.NODEJS
        manifestPaths.any { File(projectDir, it).exists() } || gradlePaths.any { File(projectDir, it).exists() } -> ProjectType.APK
        else -> ProjectType.WEB
    }
}

private suspend fun writeEditorFile(file: File, content: String): FileStamp = withContext(Dispatchers.IO) {
    file.writeText(content)
    fileStamp(file)
}

private suspend fun readEditorDiskSnapshot(file: File): Pair<FileStamp, String>? = withContext(Dispatchers.IO) {
    if (!file.exists() || !file.isFile || detectFileViewType(file) != FileViewType.TEXT) return@withContext null
    fileStamp(file) to runCatching { file.readText() }.getOrDefault("")
}

private suspend fun writeDraftSnapshot(file: File, draftFile: File, text: String): Boolean =
    withContext(Dispatchers.IO) {
        if (detectFileViewType(file) != FileViewType.TEXT) return@withContext false
        runCatching {
            draftFile.parentFile?.mkdirs()
            draftFile.writeText(text)
        }.isSuccess
    }

private suspend fun deleteDraftSnapshot(draftFile: File) {
    withContext(Dispatchers.IO) { runCatching { draftFile.delete() } }
}

@Composable
private fun SvgPreviewCanvas(
    file: File,
    content: ByteArray?,
    contentRevision: Int,
    mediaTransformState: MediaTransformState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val transformState = rememberMediaTransformableState(mediaTransformState)
    val svgCacheKey = remember(file.absolutePath, contentRevision) { "svg:${file.absolutePath}:$contentRevision" }
    var loadError by remember(svgCacheKey) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clipToBounds()
            .pointerInput(svgCacheKey) {
                detectTapGestures(onDoubleTap = { mediaTransformState.toggleZoom() })
            }
            .transformable(state = transformState),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(content ?: file)
                .decoderFactory(SvgDecoder.Factory())
                .memoryCacheKey(svgCacheKey)
                .diskCacheKey(svgCacheKey)
                .crossfade(false)
                .build(),
            contentDescription = "SVG Preview",
            contentScale = ContentScale.Fit,
            onSuccess = { loadError = false },
            onError = { loadError = true },
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .graphicsLayer {
                    scaleX = mediaTransformState.scale
                    scaleY = mediaTransformState.scale
                    translationX = mediaTransformState.offsetX
                    translationY = mediaTransformState.offsetY
                }
        )
        if (loadError) {
            Text(
                text = "SVG 预览加载失败",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun SvgModeToggle(
    previewMode: Boolean,
    prefs: SharedPreferences,
    context: Context,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    var buttonSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    var xFraction by remember { mutableFloatStateOf(prefs.getFloat(PREF_SVG_TOGGLE_X_FRACTION, 1f).coerceIn(0f, 1f)) }
    var yFraction by remember { mutableFloatStateOf(prefs.getFloat(PREF_SVG_TOGGLE_Y_FRACTION, 0f).coerceIn(0f, 1f)) }

    BoxWithConstraints(modifier = modifier.fillMaxSize().zIndex(1f)) {
        val maxX = with(density) { maxWidth.toPx() } - buttonSize.width
        val maxY = with(density) { maxHeight.toPx() } - buttonSize.height
        var x = xFraction * maxX.coerceAtLeast(0f)
        var y = yFraction * maxY.coerceAtLeast(0f)

        Surface(
            modifier = Modifier
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .onSizeChanged { buttonSize = it }
                .pointerInput(maxX, maxY) {
                    detectDragGestures(
                        onDragEnd = {
                            SettingsRepository.edit(context) {
                                putFloat(PREF_SVG_TOGGLE_X_FRACTION, xFraction)
                                putFloat(PREF_SVG_TOGGLE_Y_FRACTION, yFraction)
                            }
                        }
                    ) { change, dragAmount ->
                        change.consume()
                        x = (x + dragAmount.x).coerceIn(0f, maxX.coerceAtLeast(0f))
                        y = (y + dragAmount.y).coerceIn(0f, maxY.coerceAtLeast(0f))
                        xFraction = if (maxX > 0f) x / maxX else 0f
                        yFraction = if (maxY > 0f) y / maxY else 0f
                    }
                }
                .zIndex(1f),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            tonalElevation = 3.dp,
            border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        ) {
            TextButton(onClick = onToggle) {
                Icon(
                    if (previewMode) Icons.Default.Code else Icons.Default.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (previewMode) "编辑 SVG" else "预览 SVG")
            }
        }
    }
}

private enum class EditorTopActionId(
    val key: String,
    val label: String,
    val icon: ImageVector
) {
    UNDO("undo", "撤销", Icons.Default.Undo),
    REDO("redo", "重做", Icons.Default.Redo),
    RUN("run", "运行/预览", Icons.Default.PlayArrow),
    SAVE("save", "保存", Icons.Default.Save),
    PLUGINS("plugins", "插件按钮", Icons.Default.Extension),
    MORE("more", "更多菜单", Icons.Default.MoreVert);

    companion object {
        val defaultOrder = listOf(UNDO, REDO, RUN, SAVE, PLUGINS, MORE)

        fun fromKey(key: String): EditorTopActionId? = entries.firstOrNull { it.key == key }

        fun normalize(raw: String?): List<EditorTopActionId> {
            val parsed = raw.orEmpty()
                .split(',')
                .mapNotNull { fromKey(it.trim()) }
                .distinct()
            return parsed + defaultOrder.filterNot { it in parsed }
        }
    }
}

internal fun isCompactEditorTopBar(screenWidthDp: Int): Boolean = screenWidthDp <= 400

private enum class EditorTextActionId(
    val key: String,
    val label: String,
    val icon: ImageVector
) {
    SELECT_ALL("select_all", "全选", Icons.Default.SelectAll),
    COPY("copy", "复制", Icons.Default.ContentCopy),
    SEARCH("search", "搜索", Icons.Default.Search),
    PASTE("paste", "粘贴", Icons.Default.ContentPaste),
    CUT("cut", "剪切", Icons.Default.ContentCut);

    companion object {
        val defaultOrder = entries.toList()

        fun normalize(raw: String?): List<EditorTextActionId> {
            val parsed = raw.orEmpty().split(',')
                .mapNotNull { key -> entries.firstOrNull { it.key == key.trim() } }
                .distinct()
            return parsed + defaultOrder.filterNot { it in parsed }
        }
    }
}

private const val PREF_EDITOR_TEXT_ACTION_ORDER = "pref_editor_text_action_order"
private const val PREF_SVG_TOGGLE_X_FRACTION = "pref_svg_toggle_x_fraction"
private const val PREF_SVG_TOGGLE_Y_FRACTION = "pref_svg_toggle_y_fraction"

private fun persistedOpenTabsKey(projectPath: String) = "opened_tabs_${projectPath.hashCode()}"
private fun persistedTreeStateKey(projectPath: String) = "tree_expanded_${projectPath.hashCode()}"
private fun readPersistedOpenTabs(prefs: SharedPreferences, projectPath: String): List<String> {
    val raw = prefs.getString(persistedOpenTabsKey(projectPath), null) ?: return emptyList()
    return runCatching {
        val array = org.json.JSONArray(raw)
        buildList {
            for (i in 0 until minOf(array.length(), MAX_RESTORED_EDITOR_TABS)) {
                val path = array.optString(i)
                if (path.isNotBlank()) add(path)
            }
        }
    }.getOrDefault(emptyList())
}

private fun persistOpenTabs(
    prefs: SharedPreferences,
    projectPath: String,
    tabPaths: List<String>
) {
    runCatching {
        val uniquePaths = tabPaths.distinct().filter { it.isNotBlank() }
        SettingsRepository.edit(prefs) {
            if (uniquePaths.isEmpty()) {
                remove(persistedOpenTabsKey(projectPath))
            } else {
                putString(persistedOpenTabsKey(projectPath), org.json.JSONArray(uniquePaths).toString())
            }
        }
    }
}

private fun migratePersistedEditorPaths(
    prefs: SharedPreferences,
    oldProjectPath: String,
    newProjectPath: String,
    oldRootPath: String,
    newRootPath: String
) {
    fun migratePath(path: String): String = when {
        path == oldRootPath -> newRootPath
        path.startsWith("$oldRootPath/") -> newRootPath + path.removePrefix(oldRootPath)
        else -> path
    }

    runCatching {
        persistOpenTabs(prefs, newProjectPath, readPersistedOpenTabs(prefs, oldProjectPath).map(::migratePath))
        val rawTree = prefs.getString(persistedTreeStateKey(oldProjectPath), null)
        if (rawTree != null) {
            val input = org.json.JSONArray(rawTree)
            val output = org.json.JSONArray()
            for (i in 0 until input.length()) {
                val path = input.optString(i)
                if (path.isNotBlank()) output.put(migratePath(path))
            }
            SettingsRepository.edit(prefs) { putString(persistedTreeStateKey(newProjectPath), output.toString()) }
        }
    }
}

private suspend fun zipFilesToCache(context: Context, files: List<File>, archiveName: String): File? =
    withContext(Dispatchers.IO) {
        try {
            val shareDir = File(context.cacheDir, "editor_shares").apply { mkdirs() }
            val zipFile = File(shareDir, archiveName.sanitizeArchiveName().ifBlank { "selected_files.zip" })
            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                val usedNames = mutableSetOf<String>()
                val budget = TreeNodeCompositionBudget(MAX_TREE_COMPOSED_NODES)
                val visitedCanonicalDirectories = mutableSetOf<String>()
                fun uniqueRootName(file: File): String {
                    val base = file.name.ifBlank { "item" }
                    var candidate = base
                    var index = 2
                    while (!usedNames.add(candidate)) {
                        candidate = "$base-$index"
                        index++
                    }
                    return candidate
                }
                fun addEntry(file: File, entryName: String, boundaryRoot: File, depth: Int) {
                    if (depth > MAX_TREE_SCAN_DEPTH || !budget.tryAcquire()) return
                    val canonicalFile = runCatching { file.canonicalFile }.getOrNull() ?: return
                    if (!isCanonicalSamePathOrDescendant(canonicalFile, boundaryRoot)) return
                    if (canonicalFile.isDirectory) {
                        if (!visitedCanonicalDirectories.add(canonicalFile.path)) return
                        val children = canonicalFile.listFiles()?.take(MAX_TREE_COMPOSED_NODES)
                        if (children.isNullOrEmpty()) {
                            zos.putNextEntry(ZipEntry("$entryName/"))
                            zos.closeEntry()
                        } else {
                            children.filterNot { it.name.startsWith(".") }.forEach { child ->
                                addEntry(child, "$entryName/${child.name}", boundaryRoot, depth + 1)
                            }
                        }
                    } else if (canonicalFile.isFile) {
                        zos.putNextEntry(ZipEntry(entryName))
                        canonicalFile.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
                files.filter { it.exists() }.take(MAX_TREE_COMPOSED_NODES).forEach { file ->
                    val canonicalRoot = runCatching { file.canonicalFile }.getOrNull() ?: return@forEach
                    addEntry(file, uniqueRootName(file), canonicalRoot, 0)
                }
            }
            zipFile
        } catch (_: Exception) {
            null
        }
    }

private fun String.sanitizeArchiveName(): String = map { ch ->
    if (ch.isLetterOrDigit() || ch == '_' || ch == '-' || ch == '.') ch else '_'
}.joinToString("")

private val PREVIEW_TEXT_EXTENSIONS = setOf(
    "txt", "md", "markdown", "json", "jsonc", "xml", "log", "csv", "toml", "ini", "yaml", "yml"
)
private val PREVIEW_HTML_EXTENSIONS = setOf("html", "htm", "xhtml")
private val PREVIEW_CSS_EXTENSIONS = setOf("css", "scss", "less")
private val PREVIEW_JS_EXTENSIONS = setOf("js", "jsx", "ts", "tsx", "mjs", "cjs")
private val PREVIEW_PHP_EXTENSIONS = setOf("php")
private val BINARY_IMAGE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
private val PREVIEW_IMAGE_EXTENSIONS = BINARY_IMAGE_EXTENSIONS + "svg"
private val PREVIEW_AUDIO_EXTENSIONS = setOf("mp3", "wav", "ogg", "oga", "aac", "flac", "opus", "m4a", "weba", "aiff", "aif", "mid", "midi", "amr")

private fun isHtmlPreviewFile(file: File): Boolean {
    return file.extension.lowercase(Locale.getDefault()) in PREVIEW_HTML_EXTENSIONS
}

private fun fileStamp(file: File): FileStamp = FileStamp(
    lastModified = runCatching { file.lastModified() }.getOrDefault(0L),
    length = runCatching { file.length() }.getOrDefault(0L)
)

private fun resolvePreviewTarget(projectPath: String, currentFile: File): File? {
    val projectDir = File(projectPath)
    val htmlFiles = collectHtmlPreviewFiles(projectDir)
    if (htmlFiles.isEmpty()) return null
    if (isHtmlPreviewFile(currentFile)) return currentFile
    val currentExt = currentFile.extension.lowercase(Locale.getDefault())
    if (currentExt in PREVIEW_CSS_EXTENSIONS || currentExt in PREVIEW_JS_EXTENSIONS) {
        return htmlFiles.firstOrNull { htmlReferencesTarget(it, currentFile, projectDir) }
    }
    return htmlFiles.firstOrNull { it.name.equals("index.html", ignoreCase = true) || it.name.equals("index.htm", ignoreCase = true) }
        ?: htmlFiles.firstOrNull()
}

private fun collectHtmlPreviewFiles(root: File): List<File> {
    if (!root.exists() || !root.isDirectory) return emptyList()
    return try {
        root.walkTopDown()
            .filter { it.isFile && it.extension.lowercase(Locale.getDefault()) in PREVIEW_HTML_EXTENSIONS }
            .sortedWith(
                // ★ 优化：将 index.html/index.htm 排到最前面，然后按路径深度和字母顺序
                compareBy(
                    { !it.name.equals("index.html", ignoreCase = true) && !it.name.equals("index.htm", ignoreCase = true) },
                    { it.absolutePath.length },
                    { it.absolutePath }
                )
            )
            .toList()
    } catch (_: Exception) {
        emptyList()
    }
}

private fun htmlReferencesTarget(htmlFile: File, targetFile: File, projectDir: File): Boolean {
    val html = readFileTextSafe(htmlFile)
    if (html.isBlank()) return false
    val relativePath = try {
        targetFile.absolutePath.removePrefix(projectDir.absolutePath).trimStart('/', '\\')
    } catch (_: Exception) {
        targetFile.name
    }.replace('\\', '/')
    val parentName = targetFile.parentFile?.name.orEmpty()
    val candidates = listOf(
        targetFile.name,
        targetFile.nameWithoutExtension,
        relativePath,
        "./$relativePath",
        "../$relativePath",
        if (parentName.isNotBlank()) "$parentName/${targetFile.name}" else null,
        if (parentName.isNotBlank()) "$parentName/${targetFile.nameWithoutExtension}" else null
    ).filterNotNull().filter { it.isNotBlank() }.distinct()
    return candidates.any { token -> html.contains(token, ignoreCase = true) }
}

private fun readFileTextSafe(file: File): String {
    return try {
        if (file.exists() && file.isFile) file.readText() else ""
    } catch (_: Exception) {
        ""
    }
}

private fun readPreviewBytes(file: File, maxBytes: Int = 8192): ByteArray {
    if (!file.exists() || !file.isFile) return ByteArray(0)
    return try {
        FileInputStream(file).use { input ->
            val buffer = ByteArray(maxBytes)
            val readCount = input.read(buffer)
            if (readCount > 0) buffer.copyOf(readCount) else ByteArray(0)
        }
    } catch (_: Exception) {
        ByteArray(0)
    }
}

private fun inferImageExtensionFromHeader(sample: ByteArray): String? {
    if (sample.size >= 8 &&
        sample[0] == 0x89.toByte() && sample[1] == 0x50.toByte() &&
        sample[2] == 0x4E.toByte() && sample[3] == 0x47.toByte()
    ) return "png"
    if (sample.size >= 3 &&
        sample[0] == 0xFF.toByte() && sample[1] == 0xD8.toByte() && sample[2] == 0xFF.toByte()
    ) return "jpg"
    if (sample.size >= 6 &&
        sample[0] == 0x47.toByte() && sample[1] == 0x49.toByte() &&
        sample[2] == 0x46.toByte() && sample[3] == 0x38.toByte() &&
        (sample[4] == 0x37.toByte() || sample[4] == 0x39.toByte()) && sample[5] == 0x61.toByte()
    ) return "gif"
    if (sample.size >= 2 && sample[0] == 0x42.toByte() && sample[1] == 0x4D.toByte()) return "bmp"
    if (sample.size >= 12 &&
        sample[0] == 0x52.toByte() && sample[1] == 0x49.toByte() &&
        sample[2] == 0x46.toByte() && sample[3] == 0x46.toByte() &&
        sample[8] == 0x57.toByte() && sample[9] == 0x45.toByte() &&
        sample[10] == 0x42.toByte() && sample[11] == 0x50.toByte()
    ) return "webp"
    return null
}

private fun detectFileViewType(file: File): FileViewType {
    val exists = file.exists() && file.isFile
    val ext = file.extension.lowercase(Locale.getDefault())
    val sample = if (exists && ext !in BINARY_IMAGE_EXTENSIONS) readPreviewBytes(file) else ByteArray(0)
    return classifyEditorFileViewType(ext, sample, exists)
}

private fun inferExtensionFromMimeType(mimeType: String?): String? = when (mimeType?.lowercase(Locale.getDefault())) {
    "text/plain" -> "txt"
    "text/html" -> "html"
    "text/css" -> "css"
    "text/javascript", "application/javascript" -> "js"
    "application/json" -> "json"
    "application/xml", "text/xml" -> "xml"
    "image/jpeg" -> "jpg"
    "image/png" -> "png"
    "image/webp" -> "webp"
    "image/gif" -> "gif"
    "image/bmp" -> "bmp"
    "font/ttf", "application/font-sfnt", "application/x-font-ttf" -> "ttf"
    "font/otf", "application/x-font-otf" -> "otf"
    else -> null
}

private fun getDocumentDisplayName(context: Context, uri: Uri): String? {
    return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
}

private fun buildImportName(context: Context, uri: Uri, fallbackPrefix: String): String {
    val rawName = getDocumentDisplayName(context, uri)?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ?: "$fallbackPrefix${System.currentTimeMillis()}"
    val safeName = rawName.substringAfterLast('/').substringAfterLast('\\')
        .takeUnless { it == "." || it == ".." }
        ?: "$fallbackPrefix${System.currentTimeMillis()}"
    if (safeName.contains('.')) return safeName
    val ext = inferExtensionFromMimeType(context.contentResolver.getType(uri))
    return if (ext.isNullOrBlank()) safeName else "$safeName.$ext"
}

private fun resolveImportTargetFile(context: Context, uri: Uri, targetParent: File, fallbackPrefix: String): File {
    val name = buildImportName(context, uri, fallbackPrefix)
    val initialTarget = File(targetParent, name)
    if (initialTarget.extension.isNotBlank()) return initialTarget
    val header = context.contentResolver.openInputStream(uri)?.use { input ->
        ByteArray(32).let { buffer ->
            val count = input.read(buffer)
            if (count > 0) buffer.copyOf(count) else ByteArray(0)
        }
    } ?: ByteArray(0)
    val headerExt = inferImageExtensionFromHeader(header)
    return if (headerExt.isNullOrBlank()) initialTarget else File(targetParent, "$name.$headerExt")
}

private fun copyUriToFile(context: Context, uri: Uri, targetParent: File, fallbackPrefix: String): File? {
    return try {
        val canonicalParent = targetParent.canonicalFile
        val target = resolveImportTargetFile(context, uri, canonicalParent, fallbackPrefix).canonicalFile
        if (!isCanonicalSamePathOrDescendant(target, canonicalParent) || target.parentFile != canonicalParent) {
            return null
        }
        target.parentFile?.mkdirs()
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        target
    } catch (_: Exception) {
        null
    }
}

private fun firstBoundedProjectFile(root: File): File? =
    collectSelectableFilePaths(root).asSequence().map(::File).firstOrNull { it.isFile }

private data class DirectoryImportResult(
    val copiedFiles: Int,
    val copiedDirectories: Int,
    val errors: List<String>
)

private class DirectoryImportTraversalState {
    var remainingEntries = MAX_TREE_COMPOSED_NODES
    var copiedFiles = 0
    var copiedDirectories = 0
    val errors = mutableListOf<String>()
    val visitedDocumentIds = mutableSetOf<String>()
}

private fun readDocumentString(context: Context, uri: Uri, column: String): String? {
    return context.contentResolver.query(uri, arrayOf(column), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
}

private fun copyDocumentTree(
    context: Context,
    treeUri: Uri,
    documentUri: Uri,
    targetParent: File,
    boundaryRoot: File
): DirectoryImportResult {
    val state = DirectoryImportTraversalState()

    fun copyNode(uri: Uri, parent: File, depth: Int) {
        if (depth > MAX_TREE_SCAN_DEPTH || state.remainingEntries-- <= 0) {
            state.errors += "目录层级或项目数量超过安全上限"
            return
        }
        val documentId = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
        if (documentId == null || !state.visitedDocumentIds.add(documentId)) return

        runCatching {
            val mimeType = readDocumentString(context, uri, DocumentsContract.Document.COLUMN_MIME_TYPE)
            val displayName = readDocumentString(context, uri, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val fallbackName = if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) "imported_folder" else "imported_file"
            val safeName = displayName?.substringAfterLast('/')?.substringAfterLast('\\')
                ?.takeIf { it.isNotBlank() && it != "." && it != ".." }
                ?: fallbackName

            if (mimeType == DocumentsContract.Document.MIME_TYPE_DIR) {
                val targetDir = File(parent, safeName).canonicalFile
                if (!isCanonicalSamePathOrDescendant(targetDir, boundaryRoot) ||
                    !isCanonicalSamePathOrDescendant(targetDir, parent)
                ) {
                    state.errors += "目录越过项目边界: $safeName"
                    return@runCatching
                }
                if (!targetDir.exists() && !targetDir.mkdirs()) {
                    state.errors += "无法创建目录: $safeName"
                    return@runCatching
                }
                state.copiedDirectories++
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
                val childIds = context.contentResolver.query(
                    childrenUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    buildList {
                        while (cursor.moveToNext() && size < state.remainingEntries.coerceAtLeast(0)) {
                            add(cursor.getString(0))
                        }
                    }
                }.orEmpty()
                childIds.forEach { childId ->
                    copyNode(DocumentsContract.buildDocumentUriUsingTree(treeUri, childId), targetDir, depth + 1)
                }
            } else {
                val targetName = if (safeName.contains('.')) safeName else "$safeName.${inferExtensionFromMimeType(mimeType) ?: "bin"}"
                val targetFile = File(parent, targetName).canonicalFile
                if (!isCanonicalSamePathOrDescendant(targetFile, boundaryRoot) || targetFile.parentFile != parent.canonicalFile) {
                    state.errors += "文件越过项目边界: $safeName"
                    return@runCatching
                }
                val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                    targetFile.outputStream().use { output -> input.copyTo(output) }
                    true
                } ?: false
                if (copied) state.copiedFiles++ else state.errors += "无法读取文件: $safeName"
            }
        }.onFailure { error ->
            state.errors += error.message ?: error.javaClass.simpleName
        }
    }

    copyNode(documentUri, targetParent.canonicalFile, 0)
    return DirectoryImportResult(state.copiedFiles, state.copiedDirectories, state.errors.toList())
}

private suspend fun extractAnyArchive(context: Context, uri: Uri, outDir: File): Boolean {
    return withContext(Dispatchers.IO) {
        try {
            val input = context.contentResolver.openInputStream(uri) ?: return@withContext false
            val buffered = BufferedInputStream(input)
            val name = getDocumentDisplayName(context, uri) ?: uri.lastPathSegment ?: "archive"
            outDir.mkdirs()
            when {
                name.endsWith(".zip", true) -> {
                    ZipInputStream(buffered).use { zip ->
                        var entryCount = 0
                        while (entryCount++ < MAX_TREE_COMPOSED_NODES) {
                            val e = zip.nextEntry ?: break
                            // ★ 安全修复：防止 Zip 路径穿越攻击（Zip Slip）
                            val file = File(outDir, e.name).canonicalFile
                            if (!isCanonicalSamePathOrDescendant(file, outDir) || file == outDir.canonicalFile) continue
                            if (!e.isDirectory) {
                                file.parentFile?.mkdirs()
                                file.outputStream().use { zip.copyTo(it) }
                            }
                        }
                    }
                }
                name.endsWith(".tar", true) -> {
                    TarArchiveInputStream(buffered).use { tar ->
                        var entryCount = 0
                        while (entryCount++ < MAX_TREE_COMPOSED_NODES) {
                            val e = tar.nextEntry ?: break
                            // ★ 安全修复：防止 Tar 路径穿越攻击
                            val file = File(outDir, e.name).canonicalFile
                            if (!isCanonicalSamePathOrDescendant(file, outDir) || file == outDir.canonicalFile) continue
                            if (!e.isDirectory) {
                                file.parentFile?.mkdirs()
                                file.outputStream().use { tar.copyTo(it) }
                            }
                        }
                    }
                }
                name.endsWith(".gz", true) || name.endsWith(".tgz", true) -> {
                    GzipCompressorInputStream(buffered).use { gz ->
                        TarArchiveInputStream(gz).use { tar ->
                            var entryCount = 0
                            while (entryCount++ < MAX_TREE_COMPOSED_NODES) {
                                val e = tar.nextEntry ?: break
                                // ★ 安全修复：防止 tar.gz 路径穿越攻击
                                val file = File(outDir, e.name).canonicalFile
                                if (!isCanonicalSamePathOrDescendant(file, outDir) || file == outDir.canonicalFile) continue
                                if (!e.isDirectory) {
                                    file.parentFile?.mkdirs()
                                    file.outputStream().use { tar.copyTo(it) }
                                }
                            }
                        }
                    }
                }
                name.endsWith(".7z", true) -> {
                    val tmpFile = File.createTempFile("tmp", ".7z", context.cacheDir)
                    try {
                        buffered.use { it.copyTo(tmpFile.outputStream()) }
                        SevenZFile(tmpFile).use { sevenZ ->
                            var entry = sevenZ.nextEntry
                            var entryCount = 0
                            while (entry != null && entryCount++ < MAX_TREE_COMPOSED_NODES) {
                                // ★ 安全修复：防止 7z 路径穿越攻击
                                val file = File(outDir, entry.name).canonicalFile
                                if (isCanonicalSamePathOrDescendant(file, outDir) && file != outDir.canonicalFile && !entry.isDirectory) {
                                    file.parentFile?.mkdirs()
                                    sevenZ.getInputStream(entry).use { it.copyTo(file.outputStream()) }
                                }
                                entry = sevenZ.nextEntry
                            }
                        }
                    } finally {
                        tmpFile.delete()
                    }
                }
                else -> return@withContext false
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}

private fun previewContentTypeOf(file: File, fileViewType: FileViewType): PreviewContentType {
    if (fileViewType == FileViewType.IMAGE) return PreviewContentType.IMAGE
    if (fileViewType == FileViewType.UNSUPPORTED_BINARY) return PreviewContentType.BINARY
    return when (file.extension.lowercase(Locale.getDefault())) {
        in PREVIEW_HTML_EXTENSIONS -> PreviewContentType.HTML
        in PREVIEW_CSS_EXTENSIONS -> PreviewContentType.CSS
        in PREVIEW_JS_EXTENSIONS -> PreviewContentType.JS
        in PREVIEW_PHP_EXTENSIONS -> PreviewContentType.PHP
        in PREVIEW_IMAGE_EXTENSIONS -> PreviewContentType.IMAGE
        in PREVIEW_AUDIO_EXTENSIONS -> PreviewContentType.AUDIO
        in PREVIEW_TEXT_EXTENSIONS -> PreviewContentType.TEXT
        else -> PreviewContentType.TEXT
    }
}

private fun parseProjectConfigDataFromJson(json: JSONObject): ProjectConfigData {
    val typeStr = json.optString("projectType", "WEB")
    val type = try { ProjectType.valueOf(typeStr) } catch (_: Exception) { ProjectType.WEB }

    val display = json.optJSONObject("display") ?: JSONObject()
    val prot    = json.optJSONObject("packageProtection") ?: JSONObject()
    val sigObj  = json.optJSONObject("signature") ?: JSONObject()
    val wv      = json.optJSONObject("webviewSettings") ?: JSONObject()
    val securityPolicy = json.optJSONObject("securityPolicy").toShellSecurityPolicy()

    val oriRaw = display.optString("selectedOrientation", "AUTO")
    val selectedOri = runCatching {
        com.zfsn.visiodroidstudio.data.Orientation.valueOf(oriRaw.uppercase())
    }.getOrElse {
        com.zfsn.visiodroidstudio.data.Orientation.entries.find {
            it.manifestValue.equals(oriRaw, ignoreCase = true)
        } ?: com.zfsn.visiodroidstudio.data.Orientation.AUTO
    }

    val protectionOptions: Set<ProtectionOption> = buildSet<ProtectionOption> {
        // 优先读取 v2 格式：options 数组存储枚举名
        val optionsArr = prot.optJSONArray("options")
        if (optionsArr != null && optionsArr.length() > 0) {
            for (i in 0 until optionsArr.length()) {
                runCatching { add(ProtectionOption.valueOf(optionsArr.getString(i))) }
            }
        } else {
            // ★ FIX：向后兼容旧版布尔字段，默认值全部改为 false，
            //        避免旧格式配置文件导致保护项意外"全部开启"
            if (prot.optBoolean("aesEncryption",   false)) add(ProtectionOption.AES_256_GCM)
            if (prot.optBoolean("keyTransform",    false)) add(ProtectionOption.KEY_DERIVATION)
            if (prot.optBoolean("memoryOnly",      false)) add(ProtectionOption.MEMORY_ONLY)
            if (prot.optBoolean("antiDebug",       false)) add(ProtectionOption.ANTI_DEBUG)
            if (prot.optBoolean("filenameHash",    false)) add(ProtectionOption.FILENAME_HASH)
            if (prot.optBoolean("junkInjection",   false)) add(ProtectionOption.JUNK_INJECTION)
            if (prot.optBoolean("configObfuscate", false)) add(ProtectionOption.CONFIG_OBFUSCATE)
            if (prot.optBoolean("signatureVerify", false)) add(ProtectionOption.SIGNATURE_VERIFY)
            if (prot.optBoolean("rootDetect",      false)) add(ProtectionOption.ROOT_DETECT)
            if (prot.optBoolean("emulatorDetect",  false)) add(ProtectionOption.EMULATOR_DETECT)
            if (prot.optBoolean("hookDetect",      false)) add(ProtectionOption.HOOK_DETECT)
            // x5Kernel 旧字段映射到 ANTI_DEBUG（避免重复添加）
            if (prot.optBoolean("x5Kernel",        false) && ProtectionOption.ANTI_DEBUG !in this) {
                add(ProtectionOption.ANTI_DEBUG)
            }
        }
    }

    val packaging = PackagingConfigCodec.readFrom(json)
    val packagingMode = packaging.packagingMode
    val resourceMode = packaging.resourceMode
    val defaultSourcePath = if (type == ProjectType.APK || type == ProjectType.PHP) "app" else "web"
    val selectedPermissions = buildList {
        val arr = json.optJSONArray("selectedPermissions")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val permission = arr.optString(i, "").trim()
                if (permission.isNotBlank()) add(permission)
            }
        }
    }

    return ProjectConfigData(
        appName     = json.optString("appName", "MyApp"),
        packageName = json.optString("packageName", ""),
        versionName = json.optString("versionName", "1.0"),
        versionCode = json.optInt("versionCode", 1),
        projectType = type,
        websiteUrl  = json.optString("websiteUrl", ""),
        iconPath = json.optString("iconPath", ""),
        splashImagePath = json.optString("splashImagePath", ""),
        webSourcePath = json.optString("webSourcePath", json.optString("webSourcePathWv", defaultSourcePath)),
        entryFileName = json.optString("entryFileName", json.optString("entryFileNameWv", "index.html")),
        packagingMode = packagingMode,
        resourceMode = if (packagingMode == com.zfsn.visiodroidstudio.ApkPackagingMode.COMPILE) resourceMode else com.zfsn.visiodroidstudio.WebResourceMode.BUNDLED_ASSETS,
        selectedPermissions = selectedPermissions,
        minSdk = json.optInt("minSdk", 26).coerceIn(26, 36),
        targetSdk = json.optInt("targetSdk", 36).coerceIn(maxOf(33, json.optInt("minSdk", 26).coerceIn(26, 36)), 36),
        compileSdk = 36,
        nativeModuleEnabled = NativeModuleConfig.readEnabled(json),
        nativeModuleAbis = NativeModuleConfig.readAbis(json),
        nativeModuleLanguage = NativeModuleConfig.readLanguage(json),
        nativeSimpleProtectionEnabled = NativeModuleConfig.readSimpleProtectionEnabled(json),
        enableFullscreenMode  = display.optBoolean("enableFullscreenMode",  false),
        enableImmersiveMode   = display.optBoolean("enableImmersiveMode",   false),
        enableKeepScreenOn    = display.optBoolean("enableKeepScreenOn",    false),
        enableOrientationLock = display.optBoolean("enableOrientationLock", false),
        enableCrashReport     = display.optBoolean("enableCrashReport", json.optBoolean("enableCrashReport", true)),
        selectedOrientation   = selectedOri,
        enablePullToRefresh     = display.optBoolean("enablePullToRefresh", false),
        enableLoadingAnimation  = display.optBoolean("enableLoadingAnimation", false),
        statusBarColor          = display.optString("statusBarColor", ""),
        statusBarAutoAdapt      = display.optBoolean("statusBarAutoAdapt", display.optString("statusBarColor", "").isBlank()),
        statusBarColorSource    = display.optString("statusBarColorSource", "auto"),
        enableFullscreenModeWv  = display.optBoolean("enableFullscreenModeWv",  display.optBoolean("enableFullscreenMode",  false)),
        enableImmersiveModeWv   = display.optBoolean("enableImmersiveModeWv",   display.optBoolean("enableImmersiveMode",   false)),
        enableKeepScreenOnWv    = display.optBoolean("enableKeepScreenOnWv",    display.optBoolean("enableKeepScreenOn",    false)),
        enableOrientationLockWv = display.optBoolean("enableOrientationLockWv", display.optBoolean("enableOrientationLock", false)),
        selectedOrientationWv   = selectedOri,
        enablePullToRefreshWv   = display.optBoolean("enablePullToRefreshWv", display.optBoolean("enablePullToRefresh", false)),
        enableLoadingAnimationWv = display.optBoolean("enableLoadingAnimationWv", display.optBoolean("enableLoadingAnimation", false)),
        statusBarColorWv        = display.optString("statusBarColorWv", display.optString("statusBarColor", "")),
        statusBarAutoAdaptWv    = display.optBoolean("statusBarAutoAdaptWv", display.optBoolean("statusBarAutoAdapt", display.optString("statusBarColor", "").isBlank())),
        statusBarColorSourceWv  = display.optString("statusBarColorSourceWv", display.optString("statusBarColorSource", "auto")),
        enablePackageProtection = packaging.enablePackageProtection,
        protectionOptions       = protectionOptions,
        securityPolicy          = securityPolicy,
        securityPolicyWv        = securityPolicy,
        startupPerformanceMode  = ShellStartupPerformanceMode.fromName(json.optString("startupPerformanceMode", "BALANCED")),
        startupPerformanceModeWv = ShellStartupPerformanceMode.fromName(json.optString("startupPerformanceMode", "BALANCED")),
        enableCustomSignature   = sigObj.optBoolean("enableCustomSignature", false),
        signingReference       = sigObj.optString("signingReference", ""),
        keystoreAlias         = sigObj.optString("keystoreAlias", ""),
        keystoreStorePwd      = sigObj.optString("keystoreStorePwd", ""),
        keystoreKeyPwd        = sigObj.optString("keystoreKeyPwd", ""),
        keystoreFileUri       = sigObj.optString("keystoreFileUri", "")
            .takeIf { it.startsWith("content:") || it.startsWith("file:") }
            ?.let(Uri::parse),
        enableJavaScript                  = wv.optBoolean("enableJavaScript",                  true),
        enableDomStorage                  = wv.optBoolean("enableDomStorage",                  true),
        enableWebViewZoom                 = wv.optBoolean("enableWebViewZoom",                 false),
        enableCache                       = wv.optBoolean("enableCache",                       true),
        enableCookies                     = wv.optBoolean("enableCookies",                     true),
        enableDatabase                    = wv.optBoolean("enableDatabase",                    false),
        enableGeolocation                 = wv.optBoolean("enableGeolocation",                 false),
        enableMixedContent                = wv.optBoolean("enableMixedContent",                true),
        enableFileAccess                  = wv.optBoolean("enableFileAccess",                  false),
        enableContentAccess               = wv.optBoolean("enableContentAccess",               true),
        enableFileAccessFromFileURLs      = wv.optBoolean("enableFileAccessFromFileURLs",      false),
        enableUniversalAccessFromFileURLs = wv.optBoolean("enableUniversalAccessFromFileURLs", false),
        selectedUserAgent                 = wv.optString("selectedUserAgent", "DEFAULT"),
        customUserAgent                   = wv.optString("customUserAgent", "")
    )
}

private fun JSONObject?.toShellSecurityPolicy(): ShellSecurityPolicy = ShellSecurityPolicy(
    disableBackup = this?.optBoolean("disableBackup", true) ?: true,
    disableWebViewDebugging = this?.optBoolean("disableWebViewDebugging", true) ?: true,
    disableProtectedFileAccess = this?.optBoolean("disableProtectedFileAccess", true) ?: true,
    blockViewSourceScheme = this?.optBoolean("blockViewSourceScheme", true) ?: true,
    openExternalLinksInBrowser = this?.optBoolean("openExternalLinksInBrowser", true) ?: true,
    noStoreProtectedResponses = this?.optBoolean("noStoreProtectedResponses", true) ?: true,
    enableSafeBrowsing = this?.optBoolean("enableSafeBrowsing", true) ?: true,
    blockCleartextNetwork = this?.optBoolean("blockCleartextNetwork", true) ?: true,
    enforceHttpsForRemote = this?.optBoolean("enforceHttpsForRemote", true) ?: true,
    blockIntentScheme = this?.optBoolean("blockIntentScheme", true) ?: true,
    blockExternalDownloads = this?.optBoolean("blockExternalDownloads", false) ?: false,
    disableGeolocation = this?.optBoolean("disableGeolocation", true) ?: true,
    blockMixedContent = this?.optBoolean("blockMixedContent", true) ?: true
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MediaPreviewSurface(file: File, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val isVideo = file.extension.lowercase(Locale.ROOT) !in PREVIEW_AUDIO_EXTENSIONS
    val mediaTransformState = rememberMediaTransformState(file.absolutePath, minScale = 1f, maxScale = 4f)
    val exoPlayer = remember(file.absolutePath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            prepare()
            playWhenReady = false
        }
    }
    DisposableEffect(file.absolutePath) {
        onDispose { exoPlayer.release() }
    }
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                object : PlayerView(ctx) {
                    private var previousCentroidX = 0f
                    private var previousCentroidY = 0f
                    private var centroidInitialized = false
                    private var gestureStartedOnController = false
                    private val scaleGestureDetector = ScaleGestureDetector(
                        ctx,
                        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                                return isVideo && !gestureStartedOnController
                            }

                            override fun onScale(detector: ScaleGestureDetector): Boolean {
                                mediaTransformState.applyTransform(
                                    zoomChange = detector.scaleFactor,
                                    panX = 0f,
                                    panY = 0f,
                                    viewportWidth = width.toFloat(),
                                    viewportHeight = height.toFloat()
                                )
                                return true
                            }
                        }
                    )
                    private val gestureDetector = GestureDetector(
                        ctx,
                        object : GestureDetector.SimpleOnGestureListener() {
                            override fun onDown(event: MotionEvent): Boolean = true

                            override fun onDoubleTap(event: MotionEvent): Boolean {
                                if (!gestureStartedOnController && isVideo) mediaTransformState.toggleZoom()
                                return isVideo && !gestureStartedOnController
                            }
                        }
                    )

                    private fun isInteractiveControllerHit(event: MotionEvent): Boolean {
                        val x = event.rawX.toInt()
                        val y = event.rawY.toInt()
                        val location = IntArray(2)
                        val root: View = this
                        var hit: View? = null
                        fun visit(view: View) {
                            if (hit != null) return
                            view.getLocationOnScreen(location)
                            val left = location[0]
                            val top = location[1]
                            val right = left + view.width
                            val bottom = top + view.height
                            if (x in left..right && y in top..bottom) {
                                val isClickable = view.isClickable
                                val isLongClickable = view.isLongClickable
                                val isTimeBar = view.javaClass.name.contains("TimeBar")
                                if (view !== root &&
                                    (isClickable || isLongClickable || isTimeBar)
                                ) {
                                    hit = view
                                    return
                                }
                                if (view is ViewGroup) {
                                    for (i in 0 until view.childCount) {
                                        visit(view.getChildAt(i))
                                        if (hit != null) return
                                    }
                                }
                            }
                        }
                        visit(root)
                        return hit != null
                    }

                    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
                        super.onSizeChanged(w, h, oldw, oldh)
                        mediaTransformState.constrainToViewport(w.toFloat(), h.toFloat())
                    }

                    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                        if (isVideo) {
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    gestureStartedOnController = isInteractiveControllerHit(event)
                                    centroidInitialized = false
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    if (event.pointerCount >= 2) {
                                        val centroidX = (event.getX(0) + event.getX(1)) / 2f
                                        val centroidY = (event.getY(0) + event.getY(1)) / 2f
                                        if (centroidInitialized) {
                                            mediaTransformState.applyPan(
                                                panX = centroidX - previousCentroidX,
                                                panY = centroidY - previousCentroidY,
                                                viewportWidth = width.toFloat(),
                                                viewportHeight = height.toFloat()
                                            )
                                        }
                                        previousCentroidX = centroidX
                                        previousCentroidY = centroidY
                                        centroidInitialized = true
                                    }
                                }
                            }
                            scaleGestureDetector.onTouchEvent(event)
                            gestureDetector.onTouchEvent(event)
                        }
                        return super.dispatchTouchEvent(event)
                    }
                }.apply {
                    player = exoPlayer
                    useController = true
                    layoutParams = FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { playerView ->
                playerView.videoSurfaceView?.apply {
                    scaleX = mediaTransformState.scale
                    scaleY = mediaTransformState.scale
                    translationX = mediaTransformState.offsetX
                    translationY = mediaTransformState.offsetY
                }
            },
            onRelease = { playerView -> playerView.player = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    projectPath: String,
    initialFilePath: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val configuration = LocalConfiguration.current
    val compactTopBar = isCompactEditorTopBar(configuration.screenWidthDp)
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val prefs: SharedPreferences = remember { context.getSharedPreferences("VisioDroid_Settings_Prefs", Context.MODE_PRIVATE) }

    val effectiveAppDark = effectiveAppDark()
    val editorCustomEnabled = remember { prefs.getBoolean("editor_enabled", true) }
    val exitUnsavedConfirmEnabled = remember { prefs.getBoolean("exit_unsaved_confirm_enabled", true) }
    // ★ 误触二级保护：放弃更改时保留草稿并在主页提示挽回（默认关闭，设置中开启）
    val discardGuardEnabled = remember { prefs.getBoolean("discard_guard_enabled", false) }
    var settingFontSize by remember {
        mutableFloatStateOf(
            (if (editorCustomEnabled) prefs.getFloat("pref_font_size", SettingsDefaults.EDITOR_FONT_SIZE) else SettingsDefaults.EDITOR_FONT_SIZE)
                .coerceIn(SettingsDefaults.EDITOR_FONT_SIZE_MIN, SettingsDefaults.EDITOR_FONT_SIZE_MAX)
        )
    }
    var settingWordWrap by remember { mutableStateOf(if (editorCustomEnabled) prefs.getBoolean("pref_word_wrap", false) else false) }
    var settingLineNumbers by remember { mutableStateOf(if (editorCustomEnabled) prefs.getBoolean("pref_line_numbers", true) else true) }
    var settingTabWidth by remember { mutableIntStateOf(if (editorCustomEnabled) prefs.getInt("pref_tab_width", 4) else 4) }
    var settingTheme by remember { mutableStateOf(AppThemeState.editorTheme) }
    val editorDark = when (settingTheme) {
        "DARCULA", "Darcula" -> true
        "LIGHT" -> false
        else -> effectiveAppDark
    }

    LaunchedEffect(AppThemeState.editorTheme) { settingTheme = AppThemeState.editorTheme }
    LaunchedEffect(AppThemeState.editorFontSize) { if (editorCustomEnabled) settingFontSize = AppThemeState.editorFontSize }
    LaunchedEffect(AppThemeState.editorTabWidth) { if (editorCustomEnabled) settingTabWidth = AppThemeState.editorTabWidth }
    LaunchedEffect(projectPath) {
        try { PluginManager.loadProject(context, File(projectPath)) } catch (t: Throwable) { android.util.Log.e("EditorScreen", "加载插件失败", t) }
    }

    var settingShowWhitespace by remember { mutableStateOf(if (editorCustomEnabled) prefs.getBoolean("pref_show_whitespace", false) else false) }
    var settingAutoComplete by remember { mutableStateOf(if (editorCustomEnabled) prefs.getBoolean("pref_auto_complete", true) else true) }
    var settingIgnoreCase by remember { mutableStateOf(if (editorCustomEnabled) prefs.getBoolean("pref_ignore_case", true) else true) }
    var settingHighlightCurrentLine by remember { mutableStateOf(if (editorCustomEnabled) prefs.getBoolean("pref_highlight_line", true) else true) }
    var settingHighlightBrackets by remember { mutableStateOf(if (editorCustomEnabled) prefs.getBoolean("pref_highlight_brackets", true) else true) }
    var settingPinLineNumber by remember { mutableStateOf(if (editorCustomEnabled) prefs.getBoolean("pref_pin_line_number", false) else false) }
    var settingPinchZoom by remember { mutableStateOf(if (editorCustomEnabled) prefs.getBoolean("pref_pinch_zoom", true) else true) }
    var settingStickySelection by remember { mutableStateOf(if (editorCustomEnabled) prefs.getBoolean("pref_sticky_selection", false) else false) }
    var settingCodeHighlight by remember { mutableStateOf(if (editorCustomEnabled) prefs.getBoolean("pref_code_highlight", true) else true) }
    var settingFoldingEnabled by remember { mutableStateOf(if (editorCustomEnabled) prefs.getBoolean("pref_folding_enabled", true) else true) }
    var settingSymbolKeys by remember {
        mutableStateOf(if (editorCustomEnabled) prefs.getString("pref_symbol_keys", """Tab { } ( ) [ ] < > ; = \" ' : , . / \\ + - * ! ? $ % & |""") ?: """Tab { } ( ) [ ] < > ; = \" ' : , . / \\ + - * ! ? $ % & |""" else """Tab { } ( ) [ ] < > ; = \" ' : , . / \\ + - * ! ? $ % & |""")
    }
    var settingEnableTabs by remember { mutableStateOf(if (editorCustomEnabled) prefs.getBoolean("pref_enable_tabs", true) else true) }
    var settingAutoOpenAfterCreate by remember { mutableStateOf(EditorPreferenceStore.isAutoOpenAfterCreate(context)) }
    var settingRestoreTreeState by remember { mutableStateOf(if (editorCustomEnabled) prefs.getBoolean("pref_restore_tree_state", true) else true) }
    val textActionOrder = remember {
        mutableStateListOf<EditorTextActionId>().apply {
            addAll(EditorTextActionId.normalize(prefs.getString(PREF_EDITOR_TEXT_ACTION_ORDER, null)))
        }
    }
    var draggingTextAction by remember { mutableStateOf<EditorTextActionId?>(null) }

    var uiTopBarStyle by remember { mutableStateOf(prefs.getString("pref_ui_topbar_style", "default") ?: "default") }
    var uiDrawerWidthFraction by remember { mutableFloatStateOf(prefs.getFloat("pref_ui_drawer_width", 0.78f).coerceIn(0.55f, 0.92f)) }
    var uiTreeFontSize by remember { mutableFloatStateOf(prefs.getFloat("pref_ui_tree_font_size", 13f).coerceIn(10f, 18f)) }
    // 文件树设置
    var treeSortMode by remember { mutableStateOf(prefs.getString("pref_tree_sort_mode", "name") ?: "name") }
    var treeFoldersFirst by remember { mutableStateOf(prefs.getBoolean("pref_tree_folders_first", true)) }
    var treeShowDetail by remember { mutableStateOf(prefs.getBoolean("pref_tree_show_detail", false)) }
    var treeShowGuide by remember { mutableStateOf(prefs.getBoolean("pref_tree_show_guide", true)) }
    var treeAlwaysSelectOpen by remember { mutableStateOf(prefs.getBoolean("pref_tree_always_select_open", false)) }
    var treeCacheEnabled by remember { mutableStateOf(prefs.getBoolean("pref_tree_cache_enabled", true)) }
    var treeCompactFolders by remember {
        mutableStateOf(prefs.getBoolean("pref_tree_compact_folders", SettingsDefaults.TREE_COMPACT_FOLDERS))
    }
    var treeLoadAnimation by remember {
        mutableStateOf(prefs.getBoolean("pref_tree_load_animation", SettingsDefaults.TREE_LOAD_ANIMATION))
    }
    var uiTabBarHeight by remember { mutableStateOf(prefs.getString("pref_ui_tab_height", "normal") ?: "normal") }
    var uiSymbolBarHeight by remember { mutableFloatStateOf(prefs.getFloat("pref_ui_symbol_height", 40f).coerceIn(32f, 56f)) }
    var uiEditorLineSpacing by remember { mutableFloatStateOf(prefs.getFloat("pref_ui_line_spacing", 1.1f).coerceIn(1.0f, 2.0f)) }
    var uiShowBreadcrumb by remember { mutableStateOf(prefs.getBoolean("pref_ui_show_breadcrumb", true)) }
    var uiTabCornerStyle by remember { mutableStateOf(prefs.getString("pref_ui_tab_corner", "medium") ?: "medium") }
    var uiShowSymbolBar by remember { mutableStateOf(prefs.getBoolean("pref_ui_show_symbol_bar", true)) }
    var autoSaveEnabled by remember { mutableStateOf(prefs.getBoolean("pref_auto_save", false)) }
    var autoSaveDelaySec by remember { mutableIntStateOf(prefs.getInt("pref_auto_save_delay", 3).coerceIn(1, 10)) }
    var saveSuccessTipEnabled by remember { mutableStateOf(prefs.getBoolean("pref_save_success_tip", true)) }
    var indentGuidesEnabled by remember { mutableStateOf(prefs.getBoolean("pref_indent_guides", true)) }
    var minimapEnabled by remember { mutableStateOf(prefs.getBoolean("pref_minimap", false)) }
    var autoSaveTrigger by remember { mutableIntStateOf(0) }
    var uiEditorPadding by remember { mutableIntStateOf(prefs.getInt("pref_ui_editor_padding", 4)) }
    val saveEditorSettings = {
        SettingsRepository.edit(context) {
            putFloat("pref_font_size", settingFontSize)
            putBoolean("pref_word_wrap", settingWordWrap)
            putBoolean("pref_line_numbers", settingLineNumbers)
            putInt("pref_tab_width", settingTabWidth)
            putString("pref_theme", settingTheme)
            putBoolean("pref_show_whitespace", settingShowWhitespace)
            putBoolean("pref_auto_complete", settingAutoComplete)
            putBoolean("pref_ignore_case", settingIgnoreCase)
            putBoolean("pref_highlight_line", settingHighlightCurrentLine)
            putBoolean("pref_highlight_brackets", settingHighlightBrackets)
            putBoolean("pref_pin_line_number", settingPinLineNumber)
            putBoolean("pref_pinch_zoom", settingPinchZoom)
            putBoolean("pref_sticky_selection", settingStickySelection)
            putBoolean("pref_code_highlight", settingCodeHighlight)
            putBoolean("pref_folding_enabled", settingFoldingEnabled)
            putString("pref_symbol_keys", settingSymbolKeys)
            putBoolean("pref_enable_tabs", settingEnableTabs)
            putBoolean("pref_restore_tree_state", settingRestoreTreeState)
            putString("pref_ui_topbar_style", uiTopBarStyle)
            putFloat("pref_ui_drawer_width", uiDrawerWidthFraction)
            putFloat("pref_ui_tree_font_size", uiTreeFontSize)
            putString("pref_tree_sort_mode", treeSortMode)
            putBoolean("pref_tree_folders_first", treeFoldersFirst)
            putBoolean("pref_tree_show_detail", treeShowDetail)
            putBoolean("pref_tree_show_guide", treeShowGuide)
            putBoolean("pref_tree_always_select_open", treeAlwaysSelectOpen)
            putBoolean("pref_tree_compact_folders", treeCompactFolders)
            putBoolean("pref_tree_load_animation", treeLoadAnimation)
            putString("pref_ui_tab_height", uiTabBarHeight)
            putFloat("pref_ui_symbol_height", uiSymbolBarHeight)
            putFloat("pref_ui_line_spacing", uiEditorLineSpacing)
            putBoolean("pref_ui_show_breadcrumb", uiShowBreadcrumb)
            putString("pref_ui_tab_corner", uiTabCornerStyle)
            putBoolean("pref_ui_show_symbol_bar", uiShowSymbolBar)
            putInt("pref_ui_editor_padding", uiEditorPadding)
            putBoolean("pref_auto_save", autoSaveEnabled)
            putInt("pref_auto_save_delay", autoSaveDelaySec)
            putBoolean("pref_save_success_tip", saveSuccessTipEnabled)
            putBoolean("pref_indent_guides", indentGuidesEnabled)
            putBoolean("pref_minimap", minimapEnabled)
            putString(PREF_EDITOR_TEXT_ACTION_ORDER, textActionOrder.joinToString(",") { it.key })
        }
    }

    // ★ 性能优化：单项设置使用独立 apply()（已是异步写，无需改动）
    // ★ 当需要同时更新多个设置时请使用 saveEditorSettings() 统一批量写入
    val saveFloat  = { key: String, v: Float   -> SettingsRepository.edit(context) { putFloat(key, v) } }
    val saveBoolean= { key: String, v: Boolean -> SettingsRepository.edit(context) { putBoolean(key, v) } }
    val saveInt    = { key: String, v: Int     -> SettingsRepository.edit(context) { putInt(key, v) } }
    val saveString = { key: String, v: String  -> SettingsRepository.edit(context) { putString(key, v) } }

    fun saveTextActionOrder() {
        SettingsRepository.edit(context) { putString(PREF_EDITOR_TEXT_ACTION_ORDER, textActionOrder.joinToString(",") { it.key }) }
    }

    fun resetTextActionOrder() {
        textActionOrder.clear()
        textActionOrder.addAll(EditorTextActionId.defaultOrder)
        saveTextActionOrder()
    }

    val lastAppliedFontSizes = remember(projectPath) { java.util.WeakHashMap<CodeEditor, Float>() }
    val appliedEditorAppearance = remember(projectPath) { java.util.WeakHashMap<CodeEditor, EditorAppearanceSnapshot>() }
    val appliedTextActionToolbars = remember(projectPath) { java.util.WeakHashMap<CodeEditor, TextActionToolbarSnapshot>() }
    val editorLanguageReadiness = remember(projectPath) { mutableStateMapOf<String, EditorLanguageReadiness>() }
    val editorPaths = remember(projectPath) { java.util.WeakHashMap<CodeEditor, String>() }
    var languageRuntimeReady by remember(projectPath) { mutableStateOf<Boolean?>(null) }

    fun currentEditorFontSizeSp(editor: CodeEditor): Float? {
        val scaledDensity = context.resources.displayMetrics.scaledDensity
        if (scaledDensity <= 0f) return null
        return runCatching { editor.getTextSizePx() / scaledDensity }.getOrNull()?.coerceIn(
            SettingsDefaults.EDITOR_FONT_SIZE_MIN,
            SettingsDefaults.EDITOR_FONT_SIZE_MAX,
        )
    }

    fun syncEditorFontSizeFromInstance(editor: CodeEditor) {
        val currentSp = currentEditorFontSizeSp(editor) ?: return
        val previous = lastAppliedFontSizes[editor] ?: return
        if (abs(currentSp - previous) > 0.15f) {
            settingFontSize = currentSp
            AppThemeState.editorFontSize = currentSp
            saveFloat("pref_font_size", currentSp)
            lastAppliedFontSizes[editor] = currentSp
        }
    }

    fun setEditorSchemeColorIfPresent(scheme: EditorColorScheme, color: Int, vararg names: String) {
        names.forEach { name ->
            runCatching {
                val key = EditorColorScheme::class.java.fields.firstOrNull { it.name == name }?.getInt(null) ?: return@runCatching
                scheme.setColor(key, color)
            }
        }
    }

    fun roundedEditorDrawable(color: Int, radiusDp: Float): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radiusDp * context.resources.displayMetrics.density
    }

    fun applyEditorScrollBarDrawables(editor: CodeEditor, resolvedDark: Boolean) {
        val thumb = if (resolvedDark) 0xFF5D6675.toInt() else 0xFFD4D8DF.toInt()
        val track = if (resolvedDark) 0x332A2F3A else 0x11000000
        editor.setVerticalScrollbarThumbDrawable(roundedEditorDrawable(thumb, 4f))
        editor.setHorizontalScrollbarThumbDrawable(roundedEditorDrawable(thumb, 4f))
        editor.setVerticalScrollbarTrackDrawable(roundedEditorDrawable(track, 4f))
        editor.setHorizontalScrollbarTrackDrawable(roundedEditorDrawable(track, 4f))
    }

    fun applyEditorChromeColors(editor: CodeEditor, resolvedDark: Boolean) {
        val scheme = editor.colorScheme ?: return
        if (resolvedDark) {
            scheme.setColor(EditorColorScheme.MINIMAP_BACKGROUND, 0xFF171A20.toInt())
            scheme.setColor(EditorColorScheme.MINIMAP_VIEWPORT, 0x335D6675)
            scheme.setColor(EditorColorScheme.MINIMAP_VIEWPORT_BORDER, 0xFF5D6675.toInt())
            scheme.setColor(EditorColorScheme.LINE_NUMBER_PANEL, 0xCC1F1F1F.toInt())
            scheme.setColor(EditorColorScheme.LINE_NUMBER_PANEL_TEXT, 0xFFF5F5F5.toInt())
            scheme.setColor(EditorColorScheme.TEXT_ACTION_WINDOW_BACKGROUND, 0xFF25272D.toInt())
            scheme.setColor(EditorColorScheme.TEXT_ACTION_WINDOW_ICON_COLOR, 0xFFE7EAF0.toInt())
            scheme.setColor(EditorColorScheme.SCROLL_BAR_THUMB, 0xFF5D6675.toInt())
            scheme.setColor(EditorColorScheme.SCROLL_BAR_THUMB_PRESSED, 0xFF8C96A8.toInt())
            scheme.setColor(EditorColorScheme.SCROLL_BAR_TRACK, 0x332A2F3A)
            scheme.setColor(EditorColorScheme.SELECTION_HANDLE, 0xFF7DA2FF.toInt())
            scheme.setColor(EditorColorScheme.SELECTION_INSERT, 0xDD7DA2FF.toInt())
            scheme.setColor(EditorColorScheme.SELECTED_TEXT_BACKGROUND, 0x553F6CEB)
            setEditorSchemeColorIfPresent(scheme, 0xFF20242D.toInt(), "COMPLETION_WND_BACKGROUND", "COMPLETION_WINDOW_BACKGROUND")
            setEditorSchemeColorIfPresent(scheme, 0xFF2F3542.toInt(), "COMPLETION_WND_ITEM_CURRENT", "COMPLETION_WINDOW_ITEM_CURRENT")
            setEditorSchemeColorIfPresent(scheme, 0xFFE8ECF5.toInt(), "COMPLETION_WND_TEXT_PRIMARY", "COMPLETION_WINDOW_TEXT_PRIMARY", "COMPLETION_WND_TEXT")
            setEditorSchemeColorIfPresent(scheme, 0xFFB8C0CC.toInt(), "COMPLETION_WND_TEXT_SECONDARY", "COMPLETION_WINDOW_TEXT_SECONDARY", "COMPLETION_WND_TEXT_GRAY")
            setEditorSchemeColorIfPresent(scheme, 0xFF9DB5FF.toInt(), "COMPLETION_WND_TEXT_TYPE", "COMPLETION_WINDOW_TEXT_TYPE")
        } else {
            scheme.setColor(EditorColorScheme.MINIMAP_BACKGROUND, 0xFFF7F8FA.toInt())
            scheme.setColor(EditorColorScheme.MINIMAP_VIEWPORT, 0x223B4658)
            scheme.setColor(EditorColorScheme.MINIMAP_VIEWPORT_BORDER, 0xFFD4D8DF.toInt())
            scheme.setColor(EditorColorScheme.LINE_NUMBER_PANEL, 0xFFEDEDED.toInt())
            scheme.setColor(EditorColorScheme.LINE_NUMBER_PANEL_TEXT, 0xFF2A2A2A.toInt())
            scheme.setColor(EditorColorScheme.TEXT_ACTION_WINDOW_BACKGROUND, 0xFFFEFEFE.toInt())
            scheme.setColor(EditorColorScheme.TEXT_ACTION_WINDOW_ICON_COLOR, 0xFF666666.toInt())
            scheme.setColor(EditorColorScheme.SCROLL_BAR_THUMB, 0xFFD4D8DF.toInt())
            scheme.setColor(EditorColorScheme.SCROLL_BAR_THUMB_PRESSED, 0xFF8E97A5.toInt())
            scheme.setColor(EditorColorScheme.SCROLL_BAR_TRACK, 0x11000000)
            setEditorSchemeColorIfPresent(scheme, 0xFFFFFFFF.toInt(), "COMPLETION_WND_BACKGROUND", "COMPLETION_WINDOW_BACKGROUND")
            setEditorSchemeColorIfPresent(scheme, 0xFFE8F0FE.toInt(), "COMPLETION_WND_ITEM_CURRENT", "COMPLETION_WINDOW_ITEM_CURRENT")
            setEditorSchemeColorIfPresent(scheme, 0xFF202124.toInt(), "COMPLETION_WND_TEXT_PRIMARY", "COMPLETION_WINDOW_TEXT_PRIMARY", "COMPLETION_WND_TEXT")
            setEditorSchemeColorIfPresent(scheme, 0xFF5F6368.toInt(), "COMPLETION_WND_TEXT_SECONDARY", "COMPLETION_WINDOW_TEXT_SECONDARY", "COMPLETION_WND_TEXT_GRAY")
            setEditorSchemeColorIfPresent(scheme, 0xFF1A73E8.toInt(), "COMPLETION_WND_TEXT_TYPE", "COMPLETION_WINDOW_TEXT_TYPE")
        }
        applyEditorScrollBarDrawables(editor, resolvedDark)
    }

    fun selectedTextForSearch(editor: CodeEditor): String {
        val cursor = editor.cursor ?: return ""
        if (!cursor.isSelected) return ""
        val content = editor.text?.toString() ?: return ""
        val left = cursor.left.coerceIn(0, content.length)
        val right = cursor.right.coerceIn(0, content.length)
        return content.substring(left.coerceAtMost(right), right.coerceAtLeast(left)).trim()
    }

    fun configureTextActionToolbar(
        editor: CodeEditor,
        order: List<EditorTextActionId> = textActionOrder.toList(),
        onSearch: (String) -> Unit
    ) {
        val actionView = runCatching { editor.getComponent(io.github.rosemoe.sora.widget.component.EditorTextActionWindow::class.java).view }.getOrNull() ?: return
        val iconColor = editor.colorScheme?.getColor(EditorColorScheme.TEXT_ACTION_WINDOW_ICON_COLOR) ?: 0xFF666666.toInt()
        val snapshot = TextActionToolbarSnapshot(order, iconColor)
        if (appliedTextActionToolbars[editor] == snapshot) return
        val scrollView = (0 until actionView.childCount)
            .mapNotNull { actionView.getChildAt(it) as? HorizontalScrollView }
            .firstOrNull() ?: return
        val row = (scrollView.getChildAt(0) as? LinearLayout) ?: return
        val existingButtons = EditorTextActionId.entries.associateWith { action ->
            val id = when (action) {
                EditorTextActionId.SELECT_ALL -> io.github.rosemoe.sora.R.id.panel_btn_select_all
                EditorTextActionId.COPY -> io.github.rosemoe.sora.R.id.panel_btn_copy
                EditorTextActionId.PASTE -> io.github.rosemoe.sora.R.id.panel_btn_paste
                EditorTextActionId.CUT -> io.github.rosemoe.sora.R.id.panel_btn_cut
                EditorTextActionId.SEARCH -> View.NO_ID
            }
            if (id == View.NO_ID) null else actionView.findViewById<ImageButton>(id)
        }
        val searchButton = actionView.findViewWithTag<ImageButton>("vds_text_action_search") ?: ImageButton(editor.context).apply {
            tag = "vds_text_action_search"
            contentDescription = "搜索"
            setImageResource(com.zfsn.visiodroidstudio.R.drawable.ic_text_action_search)
            background = null
            setPadding((12 * editor.dpUnit).toInt(), (12 * editor.dpUnit).toInt(), (12 * editor.dpUnit).toInt(), (12 * editor.dpUnit).toInt())
            layoutParams = LinearLayout.LayoutParams((45 * editor.dpUnit).toInt(), ViewGroup.LayoutParams.MATCH_PARENT)
            setOnClickListener {
                selectedTextForSearch(editor).takeIf { it.isNotBlank() }?.let(onSearch)
                runCatching { editor.getComponent(io.github.rosemoe.sora.widget.component.EditorTextActionWindow::class.java).dismiss() }
            }
        }
        val buttons = existingButtons + (EditorTextActionId.SEARCH to searchButton)
        val longSelectButton = actionView.findViewById<ImageButton>(io.github.rosemoe.sora.R.id.panel_btn_long_select)
        // ── 保留通过 registerTextAction 动态注册的按钮（LSP：跳转定义 / 查找引用 / 重命名符号）──
        // 重排内置按钮顺序时会 removeAllViews，若不先收集这些外来按钮会被一并清除。
        val knownButtons = buttons.values.filterNotNull().toMutableSet<View>().also { set ->
            longSelectButton?.let(set::add)
        }
        val registeredExtraButtons = (0 until row.childCount)
            .map(row::getChildAt)
            .filterNot(knownButtons::contains)
        row.removeAllViews()
        order.mapNotNull(buttons::get).forEach(row::addView)
        longSelectButton?.let(row::addView)
        registeredExtraButtons.forEach(row::addView)
        buttons.forEach { (action, button) ->
            button ?: return@forEach
            button.setImageResource(when (action) {
                EditorTextActionId.SELECT_ALL -> io.github.rosemoe.sora.R.drawable.round_select_all_20
                EditorTextActionId.COPY -> io.github.rosemoe.sora.R.drawable.round_content_copy_20
                EditorTextActionId.SEARCH -> com.zfsn.visiodroidstudio.R.drawable.ic_text_action_search
                EditorTextActionId.PASTE -> io.github.rosemoe.sora.R.drawable.round_content_paste_20
                EditorTextActionId.CUT -> io.github.rosemoe.sora.R.drawable.round_content_cut_20
            })
            button.colorFilter = PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_ATOP)
        }
        appliedTextActionToolbars[editor] = snapshot
    }

    fun appearanceSnapshot(targetFile: File) = EditorAppearanceSnapshot(
        theme = settingTheme.ifBlank { "Default" },
        dark = editorDark,
        languageAnalysisEnabled = settingCodeHighlight,
        lineSpacing = uiEditorLineSpacing,
        fileExtension = targetFile.extension.lowercase(Locale.getDefault()),
        selectedFont = prefs.getString("pref_editor_font", SettingsDefaults.EDITOR_FONT_KEY)
            ?: SettingsDefaults.EDITOR_FONT_KEY,
        fontSize = settingFontSize.coerceIn(SettingsDefaults.EDITOR_FONT_SIZE_MIN, SettingsDefaults.EDITOR_FONT_SIZE_MAX),
        wordWrap = settingWordWrap,
        lineNumbers = settingLineNumbers,
        tabWidth = settingTabWidth,
        autoComplete = settingAutoComplete,
        showWhitespace = settingShowWhitespace,
        highlightCurrentLine = settingHighlightCurrentLine,
        highlightBrackets = settingHighlightBrackets,
        pinLineNumber = settingPinLineNumber,
        pinchZoom = settingPinchZoom,
        stickySelection = settingStickySelection,
        indentGuides = indentGuidesEnabled,
        showMinimap = minimapEnabled,
    )

    fun applyLanguageWithChrome(editor: CodeEditor, targetFile: File, dark: Boolean) {
        val path = targetFile.absolutePath
        editorLanguageReadiness[path] = EditorLanguageReadiness(editor, EditorLanguageStatus.PENDING)

        fun publishReady(status: EditorLanguageStatus) {
            publishCurrentEditorPathState(
                states = editorLanguageReadiness,
                editorPaths = editorPaths,
                editor = editor,
                value = EditorLanguageReadiness(editor, status),
                editorOf = EditorLanguageReadiness::editor
            )
        }

        fun publishPlainText() {
            editor.colorScheme = if (dark) SchemeDarcula() else EditorColorScheme()
            applyEditorChromeColors(editor, dark)
            appliedTextActionToolbars.remove(editor)
            publishReady(EditorLanguageStatus.PLAIN_TEXT)
        }

        runCatching {
            EditorLanguageManager.applyLanguage(
                context = context,
                editor = editor,
                file = targetFile,
                onApplied = {
                    applyEditorChromeColors(editor, dark)
                    appliedTextActionToolbars.remove(editor)
                    publishReady(EditorLanguageStatus.HIGHLIGHTED)
                },
                onPlainText = ::publishPlainText,
                onFailure = ::publishPlainText
            )
        }.onFailure {
            runCatching { editor.setEditorLanguage(null) }
            publishPlainText()
        }
    }

    fun applyEditorAppearance(
        editor: CodeEditor,
        targetFile: File,
        snapshot: EditorAppearanceSnapshot = appearanceSnapshot(targetFile),
        force: Boolean = false
    ) {
        if (!force && appliedEditorAppearance[editor] == snapshot) return
        val scaledDensity = context.resources.displayMetrics.scaledDensity
        editor.setScaleTextSizes(
            SettingsDefaults.EDITOR_FONT_SIZE_MIN * scaledDensity,
            SettingsDefaults.EDITOR_FONT_SIZE_MAX * scaledDensity,
        )
        val fontSize = snapshot.fontSize
        if (force || abs(fontSize - (lastAppliedFontSizes[editor] ?: -1f)) > 0.15f) {
            editor.setTextSize(fontSize)
            lastAppliedFontSizes[editor] = fontSize
        }

        val previous = appliedEditorAppearance[editor]
        val appearanceChanged = force || previous == null ||
            previous.theme != snapshot.theme || previous.dark != snapshot.dark ||
            previous.languageAnalysisEnabled != snapshot.languageAnalysisEnabled ||
            previous.lineSpacing != snapshot.lineSpacing || previous.fileExtension != snapshot.fileExtension ||
            previous.selectedFont != snapshot.selectedFont

        if (appearanceChanged) {
            val typeface: android.graphics.Typeface? = if (snapshot.selectedFont.isBlank()) null
            else com.zfsn.visiodroidstudio.ui.theme.loadTypefaceForKey(context, snapshot.selectedFont)
            typeface?.let { runCatching { editor.typefaceText = it } }
        }

        editor.isWordwrap = snapshot.wordWrap
        editor.setLineNumberEnabled(snapshot.lineNumbers)
        editor.tabWidth = snapshot.tabWidth
        editor.getComponent(EditorAutoCompletion::class.java).apply {
            isEnabled = snapshot.autoComplete
            setEnabledAnimation(true)
            setHighlightMatchedLabel(true)
            setCompletionWndPositionMode(
                if (editor.width in 1..700) EditorAutoCompletion.WINDOW_POS_MODE_FULL_WIDTH_ALWAYS
                else EditorAutoCompletion.WINDOW_POS_MODE_AUTO
            )
        }
        editor.props.autoCompletionOnComposing = false
        editor.props.cancelCompletionNs = 120_000_000L
        editor.props.selectCompletionItemOnEnterForSoftKbd = true
        editor.nonPrintablePaintingFlags = if (snapshot.showWhitespace) {
            CodeEditor.FLAG_DRAW_WHITESPACE_LEADING or CodeEditor.FLAG_DRAW_WHITESPACE_INNER or CodeEditor.FLAG_DRAW_WHITESPACE_TRAILING
        } else 0
        editor.setHighlightCurrentLine(snapshot.highlightCurrentLine)
        editor.setHighlightBracketPair(snapshot.highlightBrackets)
        editor.setFoldingEnabled(settingFoldingEnabled)
        editor.setPinLineNumber(snapshot.pinLineNumber)
        editor.setScalable(snapshot.pinchZoom)
        editor.setStickyTextSelection(snapshot.stickySelection)
        editor.setBlockLineEnabled(snapshot.indentGuides)
        editor.props.showMinimap = snapshot.showMinimap
        runCatching { editor.lineSpacingMultiplier = snapshot.lineSpacing }

        if (appearanceChanged) {
            if (snapshot.languageAnalysisEnabled && languageRuntimeReady != false) {
                EditorLanguageManager.applyTheme(snapshot.dark)
                // ★ 性能修复：语言加载用 post 异步，避免在 update block（每次 recompose）中阻塞主线程
                // ★ 修复行号 tooltip 黑块：applyLanguage 内部可能重置 colorScheme，
                //   因此在异步加载完成后必须再次调用 applyEditorChromeColors 补回颜色。
                editor.post {
                    editor.colorScheme = if (snapshot.dark) SchemeDarcula() else EditorColorScheme()
                    applyEditorChromeColors(editor, snapshot.dark)
                    runCatching { applyLanguageWithChrome(editor, targetFile, snapshot.dark) }
                }
            } else {
                EditorLanguageManager.release(editor)
                runCatching { editor.setEditorLanguage(null) }
                editor.colorScheme = if (snapshot.dark) SchemeDarcula() else EditorColorScheme()
                applyEditorChromeColors(editor, snapshot.dark)
                editorLanguageReadiness[targetFile.absolutePath] =
                    EditorLanguageReadiness(editor, EditorLanguageStatus.PLAIN_TEXT)
            }
            appliedTextActionToolbars.remove(editor)
        }
        appliedEditorAppearance[editor] = snapshot
    }

    val projectDir = remember(projectPath) { File(projectPath) }
    val canonicalProjectRoot = remember(projectPath) {
        runCatching { projectDir.canonicalFile }.getOrDefault(projectDir.absoluteFile)
    }
    var projectType by remember(projectPath) { mutableStateOf(ProjectType.WEB) }

    val preferredStartFile = remember(projectPath, initialFilePath) {
        preferredInitialFile(projectPath, initialFilePath) ?: File(initialFilePath)
    }
    val lastOpenedKey = "last_file_${projectPath.hashCode()}"
    val restoredPath = prefs.getString(lastOpenedKey, preferredStartFile.absolutePath) ?: preferredStartFile.absolutePath
    val sessionSkeleton = remember(projectPath, initialFilePath, restoredPath) {
        restoreEditorSessionSkeleton(
            projectDir = projectDir,
            startFile = preferredStartFile,
            restoredPath = restoredPath,
            persistedPaths = readPersistedOpenTabs(prefs, projectPath)
        )
    }
    val initialCurrentPath = sessionSkeleton.currentFile.absolutePath

    var currentFile by remember(projectPath, initialFilePath) { mutableStateOf(sessionSkeleton.currentFile) }
    // ═══════════════════════════════════════════════════════════════════════
    // ★ 多实例编辑器池：每个文件路径对应一个独立的 CodeEditor 实例，
    //   切 tab 时只是把对应 View re-attach 到 AndroidView，不重建、不 setText，
    //   光标 / 滚动 / undo 历史全部天然保留（同 JetBrains / VSCode 的 editor-per-tab 架构）。
    // ═══════════════════════════════════════════════════════════════════════
    val editorInstances = remember(projectPath) { mutableStateMapOf<String, CodeEditor>() }
    // ── LSP：Snackbar 宿主，供 com.rk.lsp 侧通过全局弱引用发提示 ──
    val lspSnackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(lspSnackbarHostState) {
        com.rk.activities.main.ui.snackbarHostStateRef = java.lang.ref.WeakReference(lspSnackbarHostState)
    }
    // ★ 用于 requestFocus 防抖：存储每个 editor 实例上待执行的延迟 Runnable，
    //   切走时取消，防止快速切换后光标动画被反复重置导致闪烁过快。
    val pendingFocusRunnables = remember(projectPath) { java.util.WeakHashMap<CodeEditor, Runnable>() }


    // 向下兼容说明：Kotlin 函数体内的局部变量不支持自定义 getter，
    // 因此 editorInstance 不能写成 val editorInstance: CodeEditor? get() = ...
    // 正确做法：在每个需要读取当前 editor 的 fun / lambda 里各自声明
    //   val editorInstance = editorInstances[currentFile.absolutePath]
    // 下面这个顶层 val 供 Composable 层（LaunchedEffect / BackHandler 等直接捕获 currentFile 的地方）使用；
    // 这些地方每次 recompose 时都会重新执行，读到的始终是最新的 currentFile 对应实例。
    val editorInstance: CodeEditor? = editorInstances[currentFile.absolutePath]

    val openedTabs = remember(projectPath, initialFilePath) {
        mutableStateMapOf<String, OpenFileState>().apply {
            putAll(sessionSkeleton.tabs.associate { file ->
                file.absolutePath to OpenFileState(file = file, snapshot = "")
            })
        }
    }
    val dirtyFiles = remember { mutableStateMapOf<String, Boolean>() }
    val savedSnapshots = remember { mutableStateMapOf<String, String>() }
    val savedFileStamps = remember { mutableStateMapOf<String, FileStamp>() }
    val fileViewTypes = remember { mutableStateMapOf<String, FileViewType>() }

    // ── 插件宿主：让插件命令可以读写当前打开的文档 ──
    val pluginCurrentFile by rememberUpdatedState(currentFile)
    DisposableEffect(projectPath) {
        PluginManager.editorHost = object : PluginEditorHost {
            override fun currentFilePath(): String? = pluginCurrentFile.absolutePath

            override fun currentFileText(): String? {
                val path = pluginCurrentFile.absolutePath
                return editorInstances[path]?.text?.toString() ?: openedTabs[path]?.snapshot
            }

            override fun currentSelection(): String? {
                val editor = editorInstances[pluginCurrentFile.absolutePath] ?: return null
                val content = editor.text
                val start = editor.cursorRange.startIndex.coerceIn(0, content.length)
                val end = editor.cursorRange.endIndex.coerceIn(start, content.length)
                return content.substring(start, end)
            }

            override fun setCurrentFileText(text: String): Boolean {
                val editor = editorInstances[pluginCurrentFile.absolutePath] ?: return false
                editor.text.replace(0, editor.text.length, text)
                return true
            }

            override fun insertText(text: String): Boolean {
                val editor = editorInstances[pluginCurrentFile.absolutePath] ?: return false
                val content = editor.text
                val index = editor.cursorRange.startIndex.coerceIn(0, content.length)
                content.replace(index, index, text)
                return true
            }

            override fun replaceSelection(text: String): Boolean {
                val editor = editorInstances[pluginCurrentFile.absolutePath] ?: return false
                val content = editor.text
                val start = editor.cursorRange.startIndex.coerceIn(0, content.length)
                val end = editor.cursorRange.endIndex.coerceIn(start, content.length)
                content.replace(start, end, text)
                return true
            }
        }
        onDispose {
            PluginManager.editorHost = null
        }
    }

    // File Navigation History (Alt+Left / Right) - Used properly for switching files
    val fileHistory = remember(projectPath, initialFilePath) { mutableStateListOf(initialCurrentPath) }
    var historyIndex by remember(projectPath, initialFilePath) { mutableIntStateOf(0) }

    var treeRefreshKey by remember { mutableIntStateOf(0) }
    var revealTrigger by remember { mutableIntStateOf(0) }
    var pendingRevealPath by remember { mutableStateOf<String?>(null) }
    val treeExpandedPaths = remember { mutableStateMapOf<String, Boolean>() }
    val treeStatePrefsKey = persistedTreeStateKey(projectPath)

    var showApkBuildScreen by remember { mutableStateOf(false) }
    var projectConfigDataToBuild by remember { mutableStateOf<ProjectConfigData?>(null) }


    fun persistTabSessionState() {
        val tabPaths = openedTabs.values.map { it.file.absolutePath }
        persistOpenTabs(prefs, projectPath, tabPaths)
    }

    fun saveTreeState() {
        if (!settingRestoreTreeState) return
        // ★ 性能修复：使用 JSONArray 构建而非手动字符串拼接，更安全且避免特殊字符转义问题
        val expandedArr = org.json.JSONArray()
        treeExpandedPaths.entries.forEach { (path, expanded) ->
            if (expanded) expandedArr.put(path)
        }
        SettingsRepository.edit(prefs) { putString(treeStatePrefsKey, expandedArr.toString()) }
    }

    fun restoreTreeState() {
        val saved = prefs.getString(treeStatePrefsKey, null) ?: return
        try {
            val arr = org.json.JSONArray(saved)
            for (i in 0 until arr.length()) {
                val path = arr.getString(i)
                if (path.isNotBlank()) treeExpandedPaths[path] = true
            }
        } catch (_: Exception) {}
    }

    var showSearchBar by remember { mutableStateOf(false) }
    var searchInitialQuery by remember { mutableStateOf("") }
    var showTopRightMenu by remember { mutableStateOf(false) }
    var showTabMenuPath by remember { mutableStateOf<String?>(null) }
    var topRightMenuDismissedByOutside by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showProjectDatabaseDialog by remember { mutableStateOf(false) }
    var showPluginManagerPage by remember { mutableStateOf(false) }
    var showPermissionDialog by remember { mutableStateOf(false) }
    var showJumpLineDialog by remember { mutableStateOf(false) }
    var showPaletteDialog by remember { mutableStateOf(false) }
    var showExitConfirmDialog by remember { mutableStateOf(false) }
    var showApiDocs by remember { mutableStateOf(false) }
    var previewRequest by remember { mutableStateOf<PreviewRequest?>(null) }
    var previewVisible by remember { mutableStateOf(false) }
    var previewDesktopMode by remember { mutableStateOf(DesktopMode.AUTO) }
    var previewCustomUserAgent by remember { mutableStateOf("") }
    var previewTextZoom by remember { mutableIntStateOf(50) }
    var previewConsoleEnabled by remember { mutableStateOf(true) }
    var previewFullscreen by remember { mutableStateOf(false) }
    var createParentDir by remember { mutableStateOf<File?>(null) }
    var pendingImportParentRelativePath by rememberSaveable(projectPath) { mutableStateOf<String?>(null) }
    var fileToOperate by remember { mutableStateOf<File?>(null) }
    var fileToRename by remember { mutableStateOf<File?>(null) }
    var fileInfoToShow by remember { mutableStateOf<File?>(null) }
    var fileToDeleteConfirm by remember { mutableStateOf<File?>(null) }

    // ── 命令系统：把 GlobalDialogs 的三个开关接到 VDS 对应界面 ──
    // global.new_file -> 新建/导入对话框；global.search_code / global.search_file_folder -> 编辑器搜索栏
    val globalAddDialog by GlobalDialogs.addDialog.collectAsStateWithLifecycle()
    val globalFileSearchDialog by GlobalDialogs.fileSearchDialog.collectAsStateWithLifecycle()
    val globalCodeSearchDialog by GlobalDialogs.codeSearchDialog.collectAsStateWithLifecycle()

    LaunchedEffect(globalAddDialog) {
        if (globalAddDialog) {
            createParentDir = null
            showCreateDialog = true
            GlobalDialogs.addDialog.value = false
        }
    }
    LaunchedEffect(globalFileSearchDialog) {
        // global.search_file_folder：VDS 无独立的文件名搜索页，打开编辑器搜索栏
        if (globalFileSearchDialog) {
            searchInitialQuery = ""
            showSearchBar = true
            GlobalDialogs.fileSearchDialog.value = false
        }
    }

    // global.search_code：全项目代码搜索对话框（递归遍历 + glob 排除 + 二进制跳过）
    var showCodeSearchDialog by remember { mutableStateOf(false) }
    LaunchedEffect(globalCodeSearchDialog) {
        if (globalCodeSearchDialog) {
            showCodeSearchDialog = true
            GlobalDialogs.codeSearchDialog.value = false
        }
    }

    // ── 命令系统：editor.search / editor.replace 通过 CodeEditorState 请求打开搜索栏 ──
    // 上游用 EditorSearchPanel 直接消费 CodeEditorState；VDS 有自己的 EditorSearchBar，
    // 这里把命令写入的 isSearching / searchKeyword 桥接到它，避免两套搜索 UI 并存。
    val commandSearchState = com.rk.commands.CurrentEditorTabHolder.currentTab?.editorState
    val commandSearchRequested = commandSearchState?.isSearching == true
    LaunchedEffect(commandSearchRequested) {
        if (commandSearchRequested && commandSearchState != null) {
            searchInitialQuery = commandSearchState.searchKeyword.text
            showSearchBar = true
            commandSearchState.isSearching = false
        }
    }
    LaunchedEffect(showSearchBar) {
        // 用户手动关闭搜索栏时同步清掉命令侧状态，下次命令触发才能重新生效
        if (!showSearchBar) commandSearchState?.isSearching = false
    }
    var fileToMove by remember { mutableStateOf<File?>(null) }
    // 多选删除状态
    var multiSelectMode by remember { mutableStateOf(false) }
    val selectedFilePaths = remember { androidx.compose.runtime.mutableStateSetOf<String>() }
    var showMultiDeleteConfirm by remember { mutableStateOf(false) }
    var isSharingSelectedFiles by remember { mutableStateOf(false) }
    var canUndo by remember { mutableStateOf(false) }
    var canRedo by remember { mutableStateOf(false) }
    var editorContentVersion by remember { mutableIntStateOf(0) }
    var previewContentRevision by remember { mutableIntStateOf(0) }
    var previewRequestId by remember { mutableIntStateOf(0) }
    var openFileRequestId by remember { mutableIntStateOf(0) }
    var sessionGeneration by remember { mutableIntStateOf(0) }
    var sessionReady by remember(projectPath) { mutableStateOf(sessionSkeleton.sessionReady) }

    fun canonicalProjectDirectory(candidate: File): File? = runCatching { candidate.canonicalFile }
        .getOrNull()
        ?.takeIf { it.isDirectory && isCanonicalSamePathOrDescendant(it, canonicalProjectRoot) }

    fun savePendingImportParent(parent: File) {
        val canonicalParent = canonicalProjectDirectory(parent) ?: canonicalProjectRoot
        pendingImportParentRelativePath = runCatching {
            canonicalParent.relativeTo(canonicalProjectRoot).path.takeUnless { it == "." }
        }.getOrNull()
    }

    fun resolvePendingImportParent(): File {
        val relativePath = pendingImportParentRelativePath
        val candidate = if (relativePath.isNullOrBlank()) canonicalProjectRoot else File(canonicalProjectRoot, relativePath)
        return canonicalProjectDirectory(candidate) ?: canonicalProjectRoot
    }

    fun revealTreeTarget(parent: File, revealPath: String = parent.absolutePath) {
        if (!isCanonicalSamePathOrDescendant(parent, canonicalProjectRoot)) return
        pendingRevealPath = revealPath
        treeExpandedPaths[parent.absolutePath] = true
        var current: File? = parent.parentFile
        while (current != null && isCanonicalSamePathOrDescendant(current, canonicalProjectRoot)) {
            treeExpandedPaths[current.absolutePath] = true
            if (current.absolutePath == projectDir.absolutePath) break
            current = current.parentFile
        }
        treeRefreshKey++
        revealTrigger++
    }

    val lastPersistedDrafts = remember(projectPath) { java.util.concurrent.ConcurrentHashMap<String, String>() }
    val draftWriteJobs = remember(projectPath) { mutableMapOf<String, Job>() }
    val draftIoMutexes = remember(projectPath) { java.util.concurrent.ConcurrentHashMap<String, Mutex>() }
    val draftFileOverrides = remember(projectPath) { java.util.concurrent.ConcurrentHashMap<String, File>() }
    val draftPersistenceJob = remember(projectPath) { SupervisorJob() }
    val draftPersistenceScope = remember(projectPath, draftPersistenceJob) {
        CoroutineScope(draftPersistenceJob + Dispatchers.IO)
    }
    val snapshotCoordinator = remember(scope, projectPath) { EditorSnapshotCoordinator(scope) }
    val fileIoMutexes = remember { mutableMapOf<String, Mutex>() }
    val draftDir = remember(projectPath) { editorDraftDirectory(context.filesDir, projectPath) }

    val hasRealCurrentFile = openedTabs.containsKey(currentFile.absolutePath)
    val currentFileViewType = fileViewTypes[currentFile.absolutePath] ?: FileViewType.TEXT
    val isSvgFile = currentFile.extension.equals("svg", ignoreCase = true)
    val svgRelativePath = remember(currentFile.absolutePath, projectPath) { SvgModeStore.relativePath(currentFile.absolutePath, projectPath) }
    var svgPreviewMode by remember(projectPath, svgRelativePath) {
        mutableStateOf(if (isSvgFile) SvgModeStore.read(prefs, projectPath, svgRelativePath) else false)
    }
    LaunchedEffect(projectPath, svgRelativePath, svgPreviewMode, isSvgFile) {
        if (isSvgFile) SvgModeStore.write(prefs, projectPath, svgRelativePath, svgPreviewMode)
    }
    val isEditableTextFile = hasRealCurrentFile && currentFileViewType == FileViewType.TEXT

    fun loadSnapshot(file: File): String = try {
        if (detectFileViewType(file) != FileViewType.TEXT) ""
        else if (file.exists() && file.isFile) file.readText() else ""
    } catch (_: Exception) { "" }

    fun ensureTab(file: File, snapshot: String) {
        if (!openedTabs.containsKey(file.absolutePath)) {
            openedTabs[file.absolutePath] = OpenFileState(file = file, snapshot = snapshot, dirty = false)
            savedSnapshots[file.absolutePath] = snapshot
            savedFileStamps.putIfAbsent(file.absolutePath, FileStamp(0L, 0L))
            dirtyFiles[file.absolutePath] = false
        }
    }

    fun captureEditorViewport(file: File = currentFile) {
        val state = openedTabs[file.absolutePath] ?: return
        // ★ 从池中取对应文件的 editor，而不是只取 currentFile 的 editor
        val editor = editorInstances[file.absolutePath] ?: return
        state.cursorLine = runCatching { editor.cursor?.leftLine ?: 0 }.getOrDefault(0)
        state.cursorColumn = runCatching { editor.cursor?.leftColumn ?: 0 }.getOrDefault(0)
        state.scrollX = runCatching { editor.scrollX }.getOrDefault(0)
        state.scrollY = runCatching { editor.scrollY }.getOrDefault(0)
    }

    fun restoreEditorViewport(editor: CodeEditor, tabState: OpenFileState?) {
        if (tabState == null) return

        fun applyOnce() {
            try {
                val lineCount = editor.lineCount
                val targetLine = tabState.cursorLine.coerceIn(0, (lineCount - 1).coerceAtLeast(0))
                val lineLen = runCatching { editor.text?.getColumnCount(targetLine) ?: 0 }.getOrDefault(0)
                // ★ 修复：只调用 setSelection，让编辑器内核自动将视图滚动到光标处。
                //   不再额外调用 scrollTo(scrollX, scrollY)：那个坐标是用户上次手动拖动
                //   到的位置，切回 tab 后不应强制恢复到那个拖动位置，而应跟随光标。
                editor.setSelection(targetLine, tabState.cursorColumn.coerceIn(0, lineLen))
            } catch (_: Exception) {}
            runCatching { editor.requestLayout() }
            runCatching { editor.invalidate() }
        }

        editor.post {
            applyOnce()
            editor.postOnAnimation { applyOnce() }
        }
    }

    var cursorFrozenForPreview by remember { mutableStateOf(false) }

    fun syncDirtyState(file: File) {
        val state = openedTabs[file.absolutePath] ?: return
        if (fileViewTypes[file.absolutePath] != FileViewType.TEXT) {
            state.dirty = false
            dirtyFiles[file.absolutePath] = false
            return
        }
        // ★ 修复：直接用 editorInstances[file.absolutePath] 而非 editorInstance（后者依赖 currentFile），
        //   防止快速切换时 syncDirtyState 读到错误 editor 实例的内容。
        val fileEditor = editorInstances[file.absolutePath]
        val currentContent = fileEditor?.text?.toString() ?: state.snapshot
        if (fileEditor != null) {
            state.snapshot = currentContent
            if (!cursorFrozenForPreview) {
                val editorCurLine   = runCatching { fileEditor.cursor?.leftLine   ?: 0 }.getOrDefault(0)
                val editorCurCol    = runCatching { fileEditor.cursor?.leftColumn ?: 0 }.getOrDefault(0)
                val hasSavedPos = state.cursorLine > 0 || state.cursorColumn > 0
                val editorIsAtZero = editorCurLine == 0 && editorCurCol == 0
                if (!(hasSavedPos && editorIsAtZero)) {
                    state.cursorLine   = editorCurLine
                    state.cursorColumn = editorCurCol
                    state.scrollX = runCatching { fileEditor.scrollX }.getOrDefault(0)
                    state.scrollY = runCatching { fileEditor.scrollY }.getOrDefault(0)
                }
            }
        }
        val baseline = savedSnapshots[file.absolutePath] ?: state.snapshot
        val isDirty = currentContent != baseline
        state.dirty = isDirty
        dirtyFiles[file.absolutePath] = isDirty
        // ── 命令系统：同步脏标记与撤销/重做栈，供 editor.save / undo / redo / refresh 判定可用性 ──
        runCatching { VdsEditorTabRegistry.syncEditorState(file, isDirty) }
    }

    fun refreshDirtyStates() = openedTabs.values.forEach { syncDirtyState(it.file) }
    fun draftFileFor(path: String): File = draftFileOverrides[path] ?: File(draftDir, "${path.hashCode()}.draft")

    suspend fun persistDraftSnapshotLocked(file: File, text: String) {
        val key = file.absolutePath
        draftIoMutexes.getOrPut(key) { Mutex() }.withLock {
            if (lastPersistedDrafts[key] == text) return
            if (writeDraftSnapshot(file, draftFileFor(key), text)) {
                lastPersistedDrafts[key] = text
            }
        }
    }

    suspend fun clearDraftSnapshotLocked(file: File) {
        val key = file.absolutePath
        draftIoMutexes.getOrPut(key) { Mutex() }.withLock {
            lastPersistedDrafts.remove(key)
            deleteDraftSnapshot(draftFileFor(key))
        }
    }

    fun persistDraftSnapshot(file: File, text: String) {
        val key = file.absolutePath
        if (lastPersistedDrafts[key] == text) return
        val previousWrite = draftWriteJobs[key]
        draftWriteJobs[key] = draftPersistenceScope.launch {
            previousWrite?.join()
            persistDraftSnapshotLocked(file, text)
        }
    }

    fun clearDraftSnapshot(file: File) {
        val key = file.absolutePath
        val previousWrite = draftWriteJobs[key]
        draftWriteJobs[key] = draftPersistenceScope.launch {
            previousWrite?.join()
            clearDraftSnapshotLocked(file)
        }
    }

    fun updateUndoRedoAvailability(path: String = currentFile.absolutePath) {
        val isCurrentEditable = isEditableTextFile && path == currentFile.absolutePath
        val e = editorInstances[path]
        if (isCurrentEditable && e != null) {
            canUndo = e.canUndo()
            canRedo = e.canRedo()
        } else {
            canUndo = false
            canRedo = false
        }
    }

    fun recordTextSnapshot(file: File, text: String) {
        if (file.absolutePath == currentFile.absolutePath && !isEditableTextFile) {
            canUndo = false
            canRedo = false
            return
        }
        persistDraftSnapshot(file, text)
        updateUndoRedoAvailability(file.absolutePath)
    }

    fun editorPath(editor: CodeEditor): String? = editorPaths[editor]
        ?: editorInstances.entries.firstOrNull { it.value === editor }?.key?.also { editorPaths[editor] = it }

    fun onEditorContentChanged(editor: CodeEditor) {
        val path = editorPath(editor) ?: return
        if (showSearchBar) editorContentVersion++
        openedTabs[path]?.let { state ->
            if (!state.dirty) state.dirty = true
        }
        if (dirtyFiles[path] != true) dirtyFiles[path] = true
        snapshotCoordinator.submit(
            path = path,
            snapshot = { editor.text.toString() },
            publish = publish@ { text ->
                if (editorPath(editor) != path || editorInstances[path] !== editor) return@publish
                val state = openedTabs[path] ?: return@publish
                val isDirty = savedSnapshots[path] != text
                state.snapshot = text
                state.dirty = isDirty
                dirtyFiles[path] = isDirty
                updateUndoRedoAvailability(path)
                if (isDirty) persistDraftSnapshot(state.file, text) else clearDraftSnapshot(state.file)
                if (isDirty && autoSaveEnabled) {
                    autoSaveTrigger++
                }
            }
        )
    }

    fun onEditorSelectionChanged(editor: CodeEditor) {
        val path = editorPath(editor) ?: return
        if (!cursorFrozenForPreview) {
            openedTabs[path]?.let { state ->
                state.cursorLine = runCatching { editor.cursor?.leftLine ?: 0 }.getOrDefault(0)
                state.cursorColumn = runCatching { editor.cursor?.leftColumn ?: 0 }.getOrDefault(0)
            }
        }
        updateUndoRedoAvailability(path)
    }

    fun pushHistory(path: String) {
        if (historyIndex in 0 until fileHistory.size && fileHistory[historyIndex] == path) return
        while (fileHistory.size - 1 > historyIndex) fileHistory.removeAt(fileHistory.lastIndex)
        fileHistory.add(path)
        historyIndex = fileHistory.lastIndex
    }

    fun updateHistoryPath(oldPath: String, newPath: String) {
        fileHistory.indices.forEach { idx -> if (fileHistory[idx] == oldPath) fileHistory[idx] = newPath }
    }

    suspend fun migratePathState(oldPath: String, newPath: String) {
        fun migrateKey(path: String): String = migrateEditorPath(path, oldPath, newPath)

        val draftPathCandidates = buildSet {
            addAll(openedTabs.keys)
            addAll(editorInstances.keys)
            addAll(draftWriteJobs.keys)
            addAll(lastPersistedDrafts.keys)
            addAll(draftIoMutexes.keys)
        }
        val targetDraftDir = if (oldPath == projectDir.absolutePath) {
            editorDraftDirectory(context.filesDir, newPath)
        } else {
            draftDir
        }
        val draftMigrations = planEditorDraftMigrations(
            candidatePaths = draftPathCandidates,
            oldPath = oldPath,
            newPath = newPath,
            oldDraftDir = draftDir,
            newDraftDir = targetDraftDir
        )
        draftMigrations.forEach { migration ->
            val key = migration.oldPath
            snapshotCoordinator.flush(key)
        }

        if (currentFile.absolutePath == oldPath || currentFile.absolutePath.startsWith("$oldPath/")) {
            currentFile = File(migrateKey(currentFile.absolutePath))
        }
        openedTabs.keys.toList().forEach { key ->
            val migrated = migrateKey(key)
            if (migrated != key) {
                openedTabs.remove(key)?.let { state -> openedTabs[migrated] = state.copy(file = File(migrated)) }
            }
        }
        dirtyFiles.keys.toList().forEach { key ->
            val migrated = migrateKey(key)
            if (migrated != key) dirtyFiles.remove(key)?.let { dirtyFiles[migrated] = it }
        }
        savedSnapshots.keys.toList().forEach { key ->
            val migrated = migrateKey(key)
            if (migrated != key) savedSnapshots.remove(key)?.let { savedSnapshots[migrated] = it }
        }
        editorInstances.keys.toList().forEach { key ->
            val migrated = migrateKey(key)
            if (migrated != key) editorInstances.remove(key)?.let { editorInstances[migrated] = it }
        }
        editorLanguageReadiness.keys.toList().forEach { key ->
            val migrated = migrateKey(key)
            if (migrated != key) {
                editorLanguageReadiness.remove(key)?.let { editorLanguageReadiness[migrated] = it }
            }
        }
        editorPaths.keys.toList().forEach { editor ->
            editorPaths[editor]?.let { path -> editorPaths[editor] = migrateKey(path) }
        }
        draftMigrations.forEach { migration ->
            draftFileOverrides[migration.newPath] = migration.targetDraft
            val mutex = draftIoMutexes.getOrPut(migration.oldPath) { Mutex() }
            draftIoMutexes.putIfAbsent(migration.newPath, mutex)
        }

        draftMigrations.forEach { migration ->
            draftWriteJobs.remove(migration.oldPath)?.join()
            val migrationMutex = draftIoMutexes.getValue(migration.newPath)
            migrationMutex.withLock {
                withContext(Dispatchers.IO) {
                    val oldDraft = migration.sourceDraft
                    val newDraft = migration.targetDraft
                    if (oldDraft.exists() && !lastPersistedDrafts.containsKey(migration.newPath)) {
                        newDraft.parentFile?.mkdirs()
                        oldDraft.copyTo(newDraft, overwrite = true)
                        oldDraft.delete()
                    }
                }
                lastPersistedDrafts.remove(migration.oldPath)?.let { migratedDraft ->
                    lastPersistedDrafts.putIfAbsent(migration.newPath, migratedDraft)
                }
            }
            draftIoMutexes.remove(migration.oldPath, migrationMutex)
        }

        savedFileStamps.keys.toList().forEach { key ->
            val migrated = migrateKey(key)
            if (migrated != key) savedFileStamps.remove(key)?.let { savedFileStamps[migrated] = it }
        }
        fileViewTypes.keys.toList().forEach { key ->
            val migrated = migrateKey(key)
            if (migrated != key) fileViewTypes.remove(key)?.let { fileViewTypes[migrated] = it }
        }
        fileIoMutexes.keys.toList().forEach { key ->
            val migrated = migrateKey(key)
            if (migrated != key) fileIoMutexes.remove(key)?.let { fileIoMutexes[migrated] = it }
        }
        treeExpandedPaths.keys.toList().forEach { key ->
            val migrated = migrateKey(key)
            if (migrated != key) treeExpandedPaths.remove(key)?.let { treeExpandedPaths[migrated] = it }
        }
        selectedFilePaths.toList().forEach { key ->
            val migrated = migrateKey(key)
            if (migrated != key) {
                selectedFilePaths.remove(key)
                selectedFilePaths.add(migrated)
            }
        }
        fileHistory.indices.forEach { idx -> fileHistory[idx] = migrateKey(fileHistory[idx]) }
        persistTabSessionState()
        saveTreeState()
    }

    fun removeHistoryPath(path: String) {
        // ★ 性能优化：一次遍历计算出移除前 path 在 historyIndex 之前的出现次数，
        //   避免 indexOf + count 两次遍历
        var removedBefore = 0
        var i = 0
        while (i < fileHistory.size) {
            if (fileHistory[i] == path) {
                if (i < historyIndex) removedBefore++
                fileHistory.removeAt(i)
                // 移除后 historyIndex 需要相应调整（后面统一用 removedBefore 处理）
            } else {
                i++
            }
        }
        if (fileHistory.isEmpty()) {
            historyIndex = -1
        } else {
            historyIndex = (historyIndex - removedBefore).coerceIn(0, fileHistory.lastIndex)
        }
    }

    fun releaseEditor(path: String) {
        snapshotCoordinator.cancel(path)
        editorLanguageReadiness.remove(path)
        // ── LSP：断开该文件的语言服务器连接并释放 EditorTab ──
        runCatching { VdsEditorTabRegistry.detach(File(path)) }
        editorInstances.remove(path)?.also { editor ->
            pendingFocusRunnables.remove(editor)?.let { pendingFocus ->
                editor.removeCallbacks(pendingFocus)
            }
            EditorLanguageManager.release(editor)
            editorPaths.remove(editor)
            appliedEditorAppearance.remove(editor)
            appliedTextActionToolbars.remove(editor)
            lastAppliedFontSizes.remove(editor)
            runCatching { (editor.parent as? android.view.ViewGroup)?.removeView(editor) }
            runCatching { editor.release() }
        }
        fileViewTypes.remove(path)
    }

    suspend fun capturePreviewRequest(): PreviewRequest {
        val requestFile = currentFile
        val requestProjectType = projectType
        val requestRevision = previewContentRevision
        val inMemoryContent = editorInstances[requestFile.absolutePath]?.text?.toString()
            ?: openedTabs[requestFile.absolutePath]?.snapshot
        val (resolvedHtml, diskFallback) = withContext(Dispatchers.IO) {
            resolvePreviewTarget(projectPath, requestFile) to
                (if (inMemoryContent == null) loadSnapshot(requestFile) else null)
        }
        val currentExt = requestFile.extension.lowercase(Locale.getDefault())
        val currentContent = inMemoryContent ?: diskFallback.orEmpty()
        val previewType = when {
            requestProjectType == ProjectType.NODEJS -> PreviewContentType.NODEJS
            currentExt in PREVIEW_PHP_EXTENSIONS -> PreviewContentType.PHP
            isHtmlPreviewFile(requestFile) -> PreviewContentType.HTML
            currentExt in PREVIEW_CSS_EXTENSIONS -> if (resolvedHtml != null) PreviewContentType.CSS else PreviewContentType.MISSING_HTML
            currentExt in PREVIEW_JS_EXTENSIONS -> if (resolvedHtml != null) PreviewContentType.JS else PreviewContentType.MISSING_HTML
            resolvedHtml != null -> PreviewContentType.HTML
            else -> PreviewContentType.MISSING_HTML
        }
        val previewSourceFile = when {
            previewType == PreviewContentType.HTML && isHtmlPreviewFile(requestFile) -> requestFile
            previewType == PreviewContentType.HTML && resolvedHtml != null -> resolvedHtml
            else -> requestFile
        }
        val previewSourceContent = when {
            previewType == PreviewContentType.HTML && isHtmlPreviewFile(requestFile) -> currentContent
            previewType == PreviewContentType.HTML && resolvedHtml != null -> withContext(Dispatchers.IO) { readFileTextSafe(resolvedHtml) }
            else -> currentContent
        }
        val snapshot = if (previewType == PreviewContentType.PHP || previewType == PreviewContentType.NODEJS) {
            val overlays = openedTabs.values.filter { state -> dirtyFiles[state.file.absolutePath] == true }
                .associate { state ->
                    state.file to (editorInstances[state.file.absolutePath]?.text?.toString() ?: state.snapshot)
                }
            withContext(Dispatchers.IO) {
                val activeNodeSnapshot = com.zfsn.visiodroidstudio.ui.editor.node.NodeTargetStore(context.filesDir)
                    .read().activeTarget()?.identity?.snapshotGeneration?.takeIf { it > 0L }
                PreviewWorkspaceSnapshot.prepare(
                    context.cacheDir,
                    File(projectPath),
                    overlays,
                    listOfNotNull(activeNodeSnapshot).toSet(),
                )
            }
        } else null
        return PreviewRequest(
            projectPath = projectPath,
            sourceFile = previewSourceFile,
            sourceContent = previewSourceContent,
            contentRevision = requestRevision,
            contentType = previewType,
            previewHtmlFile = resolvedHtml,
            snapshotRoot = snapshot?.root,
            snapshotGeneration = snapshot?.generation ?: 0L,
            snapshotOwner = snapshot?.owner,
        )
    }

    fun openFile(target: File, addToHistory: Boolean = true) {
        if (target.absolutePath == currentFile.absolutePath && openedTabs.containsKey(target.absolutePath)) return
        val requestId = ++openFileRequestId
        scope.launch {
            val loaded = try {
                loadInitialEditorState(target, draftFileFor(target.absolutePath))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (requestId == openFileRequestId) {
                    Toast.makeText(context, "无法打开该文件", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }
            if (requestId != openFileRequestId) return@launch
            if (!loaded.exists) {
                Toast.makeText(context, "无法打开该文件", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val generation = ++sessionGeneration
            val shouldRecoverLanguageRuntime = loaded.viewType == FileViewType.TEXT &&
                languageRuntimeReady == false &&
                openedTabs.values.none { state ->
                    fileViewTypes[state.file.absolutePath] == FileViewType.TEXT
                }
            val recoveredLanguageRuntime = if (shouldRecoverLanguageRuntime) {
                try {
                    EditorLanguageManager.awaitInitialized(context)
                    true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    false
                }
            } else {
                languageRuntimeReady
            }
            if (requestId != openFileRequestId || generation != sessionGeneration) return@launch
            if (shouldRecoverLanguageRuntime) {
                languageRuntimeReady = recoveredLanguageRuntime
                if (recoveredLanguageRuntime == true) EditorLanguageManager.applyTheme(editorDark)
            }
            syncDirtyState(currentFile)

        // ★ 多实例池模式：离开当前文件时只需 capture 一下视口状态（供下次 fallback 用），
        //   不需要 setText / restoreEditorViewport，因为每个文件都有独立 editor 实例，
        //   切回来时那个 View 本身就保留着完整的光标/滚动/undo 历史。
        val currentState = openedTabs[currentFile.absolutePath]
        val leavingEditor = editorInstances[currentFile.absolutePath]
        if (currentState != null && fileViewTypes[currentFile.absolutePath] == FileViewType.TEXT && leavingEditor != null) {
            val text = leavingEditor.text?.toString() ?: currentState.snapshot
            currentState.snapshot = text
            currentState.dirty = savedSnapshots[currentFile.absolutePath] != text
            dirtyFiles[currentFile.absolutePath] = currentState.dirty
            currentState.contentModel = leavingEditor.text as? Content
            captureEditorViewport(currentFile)
            // ★ 离开当前 editor 时：取消还未执行的延迟 requestFocus（防止切走后仍然 focus 回来触发光标重置）
            val pendingFocus = pendingFocusRunnables[leavingEditor]
            if (pendingFocus != null) {
                leavingEditor.removeCallbacks(pendingFocus)
                pendingFocusRunnables.remove(leavingEditor)
            }
            runCatching { leavingEditor.setCursorBlinkPeriod(500) }
        }

            currentFile = target
            // ── LSP：上报当前标签页，供 LSP 命令判定可用性 ──
            runCatching { VdsEditorTabRegistry.setCurrent(target) }
            fileViewTypes[target.absolutePath] = loaded.viewType
            val viewType = loaded.viewType
            if (viewType == FileViewType.TEXT) {
            // ★ 如果目标文件已有 editor 实例（在池中），直接切换 currentFile 即可，
            //   AndroidView 的 key(currentFile.absolutePath) 会让 Compose re-attach 那个 View，
            //   无需任何 setText / scrollTo / setSelection 操作。
            val hasExistingEditor = editorInstances.containsKey(target.absolutePath)

            // 仍需确保 snapshot/savedSnapshot 数据层初始化（供新建实例时使用）
            val tabAlreadyLoaded = openedTabs.containsKey(target.absolutePath) && openedTabs[target.absolutePath]?.contentModel != null
            val diskSnapshot = if (!tabAlreadyLoaded || !savedSnapshots.containsKey(target.absolutePath)) loaded.diskSnapshot else savedSnapshots[target.absolutePath]!!
            val draftSnapshot = if (!tabAlreadyLoaded) loaded.draftSnapshot else null
            val snapshot = draftSnapshot ?: (openedTabs[target.absolutePath]?.snapshot ?: diskSnapshot)
            ensureTab(target, snapshot)
            openedTabs[target.absolutePath]?.snapshot = snapshot

            if (hasExistingEditor) {
                // ── 情形 A：目标 editor 实例已在池中 ──────────────────────────────────
                // View 本身保留着完整的光标 / 滚动 / undo 历史，re-attach 后天然正确；
                // 只需（可选地）刷新语言高亮，不做任何 setText / scroll。
                val existingEditor = editorInstances[target.absolutePath]
                if (existingEditor != null && settingCodeHighlight) {
                    existingEditor.post {
                        applyLanguageWithChrome(existingEditor, target, editorDark)
                    }
                }
            } else {
                // ── 情形 B：池中没有该文件的 editor 实例 ─────────────────────────────
                // 可能是：session 恢复后该 editor 尚未创建，或被系统 GC 后重建。
                // AndroidView factory 会新建实例；在 factory 执行前，先把数据层准备好，
                // factory 里会读取 tabState.contentModel / snapshot 并用"换 Content 模型"的方式初始化：
                //   ① 有 contentModel → editor.setText(contentModel)   （保留 undo 历史栈）
                //   ② 无 contentModel → editor.setText(snapshot string)（首次加载）
                // 之后 doOnLayout 里调用 setSelection(line, col)，
                // setSelection 内部调用 setSelectionRegion(..., makeRightVisible=true)，
                // 编辑器内核会自动将视图滚动到光标处——不需要额外的 scrollTo，
                // 也不会出现"先从顶部闪一下再跳回来"的可见过程。
                // 此处无需任何额外操作，factory 创建时会自行读取 openedTabs[target] 的状态。
            }

            savedSnapshots[target.absolutePath] = diskSnapshot
            savedFileStamps[target.absolutePath] = loaded.stamp
            dirtyFiles[target.absolutePath] = snapshot != diskSnapshot
            if (draftSnapshot != null && draftSnapshot == diskSnapshot) {
                clearDraftSnapshot(target)
            }
            recordTextSnapshot(target, snapshot)
            } else if (!openedTabs.containsKey(target.absolutePath)) {
                ensureTab(target, "")
            }
            if (addToHistory) pushHistory(target.absolutePath)
            // ★ 将 lastOpenedKey 和 tabSession 写入合并为一次 apply() 调用
            SettingsRepository.edit(prefs) { putString(lastOpenedKey, target.absolutePath) }
            persistTabSessionState()
            sessionReady = true
        }
    }

    // ── LSP：把「打开文件」能力注入 EditorManager ──
    // 跳转定义 / 查找引用命中其他文件时，LspActions 通过
    // MainViewModel.editorManager.jumpToPosition() 打开目标文件并定位光标。
    DisposableEffect(projectPath) {
        val viewModel = com.rk.activities.main.MainViewModel.instance
        viewModel.openFileHandler = handler@{ fileObject, _ ->
            val target = File(fileObject.getAbsolutePath())
            if (!target.isFile) return@handler
            openFile(target)
        }
        onDispose { viewModel.openFileHandler = null }
    }

    fun openByHistory(direction: Int) {
        val targetIndex = historyIndex + direction
        if (targetIndex !in fileHistory.indices) return
        historyIndex = targetIndex
        openFile(File(fileHistory[targetIndex]), addToHistory = false)
    }

    fun undoCurrentText() {
        val e = editorInstances[currentFile.absolutePath] ?: return
        if (!isEditableTextFile) return
        e.undo()
        if (showSearchBar) editorContentVersion++
        val currentText = e.text?.toString()
        if (currentText != null) {
            openedTabs[currentFile.absolutePath]?.snapshot = currentText
            val baseline = savedSnapshots[currentFile.absolutePath]
            val isDirty = baseline != null && currentText != baseline
            dirtyFiles[currentFile.absolutePath] = isDirty
            openedTabs[currentFile.absolutePath]?.dirty = isDirty
            openedTabs[currentFile.absolutePath]?.contentModel = e.text as? Content
        }
        updateUndoRedoAvailability()
    }

    fun redoCurrentText() {
        val e = editorInstances[currentFile.absolutePath] ?: return
        if (!isEditableTextFile) return
        e.redo()
        if (showSearchBar) editorContentVersion++
        val currentText = e.text?.toString()
        if (currentText != null) {
            openedTabs[currentFile.absolutePath]?.snapshot = currentText
            val baseline = savedSnapshots[currentFile.absolutePath]
            val isDirty = baseline != null && currentText != baseline
            dirtyFiles[currentFile.absolutePath] = isDirty
            openedTabs[currentFile.absolutePath]?.dirty = isDirty
            openedTabs[currentFile.absolutePath]?.contentModel = e.text as? Content
        }
        updateUndoRedoAvailability()
    }

    suspend fun saveFile(target: File, showToast: Boolean = true): Boolean {
        val path = target.absolutePath
        val fileIoMutex = fileIoMutexes.getOrPut(path) { Mutex() }
        return fileIoMutex.withLock {
            try {
                val fileInfo = withContext(Dispatchers.IO) {
                    if (!target.exists() || !target.isFile) return@withContext null
                    val canonical = target.canonicalFile
                    if (!isCanonicalSamePathOrDescendant(canonical, canonicalProjectRoot)) return@withContext null
                    canonical to detectFileViewType(target)
                } ?: return@withLock false
                val (canonicalTarget, viewType) = fileInfo
                if (viewType != FileViewType.TEXT) return@withLock false
                val state = openedTabs[path] ?: return@withLock false
                // Apply the user-facing "保存时格式化" option before taking
                // the snapshot that is written to disk. This covers Ctrl+S,
                // autosave, and saves initiated by the command system.
                if (Settings.format_on_save) {
                    VdsEditorTabRegistry.tabFor(target)?.let { tab ->
                        runCatching { withTimeoutOrNull(5_000L) { formatDocumentSuspend(tab) } }
                    }
                }
                if (path == currentFile.absolutePath) {
                    editorInstances[path]?.text?.toString()?.let { state.snapshot = it }
                }
                val content = state.snapshot
                val savedStamp = writeEditorFile(canonicalTarget, content)
                savedSnapshots[path] = content
                savedFileStamps[path] = savedStamp
                fileViewTypes[path] = FileViewType.TEXT
                val latestContent = editorInstances[path]?.text?.toString()
                    ?: state.contentModel?.toString()
                    ?: state.snapshot
                val stillMatchesSavedContent = latestContent == content
                state.snapshot = latestContent
                state.dirty = !stillMatchesSavedContent
                dirtyFiles[path] = !stillMatchesSavedContent
                if (stillMatchesSavedContent) clearDraftSnapshot(target) else persistDraftSnapshot(target, latestContent)
                if (path == currentFile.absolutePath) {
                    recordTextSnapshot(target, latestContent)
                    SettingsRepository.edit(prefs) { putString(lastOpenedKey, currentFile.absolutePath) }
                }
                persistTabSessionState()
                // ── LSP：通知语言服务器文档已保存（textDocument/didSave）──
                runCatching { VdsEditorTabRegistry.notifySaved(canonicalTarget) }
                scope.launch { BackupManager.maybeRunScheduledBackup(context) }
                scope.launch { UserAuthManager.recordTaskEvent(context, "file_saved") }
                if (showToast && saveSuccessTipEnabled) Toast.makeText(context, "已保存", Toast.LENGTH_SHORT).show()
                true
            } catch (_: Exception) {
                if (showToast) Toast.makeText(context, "保存失败", Toast.LENGTH_SHORT).show()
                false
            }
        }
    }

    suspend fun saveCurrentFile(): Boolean = saveFile(currentFile)

    // 自动保存：内容变化后延迟自动保存
    LaunchedEffect(autoSaveTrigger, autoSaveEnabled, autoSaveDelaySec) {
        if (autoSaveEnabled && autoSaveTrigger > 0) {
            kotlinx.coroutines.delay(autoSaveDelaySec * 1000L)
            val dirtyTargets = openedTabs.values.filter { dirtyFiles[it.file.absolutePath] == true }.map { it.file }
            dirtyTargets.forEach { file ->
                saveFile(file, showToast = saveSuccessTipEnabled)
            }
        }
    }
    suspend fun saveAllFiles(): Boolean {
        refreshDirtyStates()
        var savedCount = 0
        openedTabs.values.forEach { state ->
            if (saveFile(state.file, showToast = false)) savedCount++
        }
        Toast.makeText(context, "已保存 $savedCount 个文件", Toast.LENGTH_SHORT).show()
        return savedCount > 0
    }

    fun saveCurrentFileWithOptionalFormat() {
        scope.launch { saveCurrentFile() }
    }



    suspend fun saveDirtyFiles(showToast: Boolean = true): Boolean {
        refreshDirtyStates()
        val dirtyTargets = openedTabs.values.filter { dirtyFiles[it.file.absolutePath] == true }.map { it.file }
        if (dirtyTargets.isEmpty()) {
            if (showToast) Toast.makeText(context, "没有未保存文件", Toast.LENGTH_SHORT).show()
            return true
        }
        val success = dirtyTargets.all { saveFile(it, showToast = false) }
        if (showToast) {
            Toast.makeText(context, if (success) "已保存 ${dirtyTargets.size} 个未保存文件" else "保存失败", Toast.LENGTH_SHORT).show()
        }
        return success
    }

    suspend fun saveDirtyFilesForBuild(): Boolean {
        return saveDirtyFiles(showToast = true)
    }

    suspend fun readProjectConfigForBuild(): ProjectConfigData? {
        val configFile = File(projectDir, "project_config.json")
        if (!withContext(Dispatchers.IO) { configFile.exists() }) {
            Toast.makeText(context, "未找到 project_config.json\n请先在项目配置界面填写应用信息", Toast.LENGTH_LONG).show()
            return null
        }
        return try {
            withContext(Dispatchers.IO) {
                val projectId = ProjectIdentity.ensure(projectDir)
                val json = ProjectConfigSigningSanitizer.migrateAndSanitize(context, projectDir, JSONObject(configFile.readText()))
                var parsed = parseProjectConfigDataFromJson(json)
                if (parsed.enableCustomSignature && parsed.signingReference.isBlank() && parsed.keystoreFileUri != null) {
                    val reference = ProjectSigningCredentialStore.store(
                        context,
                        projectId,
                        parsed.keystoreFileUri,
                        parsed.keystoreAlias,
                        parsed.keystoreStorePwd,
                        parsed.keystoreKeyPwd
                    )
                    val signature = JSONObject().apply {
                        put("enableCustomSignature", true)
                        put("signingReference", reference)
                        put("hasKeystore", true)
                    }
                    json.put("signature", signature)
                    configFile.writeText(ProjectConfigSigningSanitizer.sanitize(json).toString(2))
                    parsed = parsed.copy(signingReference = reference)
                }
                ProjectSigningCredentialStore.restore(context, projectId, parsed)
            }
        } catch(e: Exception) {
            val msg = e.message ?: e.javaClass.simpleName
            Toast.makeText(context, "读取配置失败：$msg", Toast.LENGTH_LONG).show()
            null
        }
    }

    fun updateProjectPermissions(permissions: List<String>) {
        val configFile = File(projectDir, "project_config.json")
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    require(configFile.exists()) { "未找到 project_config.json" }
                    val canonicalConfigFile = configFile.canonicalFile
                    require(isCanonicalSamePathOrDescendant(canonicalConfigFile, canonicalProjectRoot)) {
                        "项目配置路径越过项目边界"
                    }
                    val json = JSONObject(canonicalConfigFile.readText())
                    val arr = org.json.JSONArray()
                    permissions.forEach { permission -> arr.put(permission) }
                    json.put("selectedPermissions", arr)
                    canonicalConfigFile.writeText(json.toString(2))
                    parseProjectConfigDataFromJson(json)
                }
            }.onSuccess {
                projectConfigDataToBuild = it
                Toast.makeText(context, "权限配置已保存", Toast.LENGTH_SHORT).show()
            }.onFailure { error ->
                Toast.makeText(context, "保存权限失败：${error.message ?: error.javaClass.simpleName}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun openBuildScreenFromEditor() {
        keyboardController?.hide()
        focusManager.clearFocus()
        scope.launch {
            if (!saveDirtyFilesForBuild()) return@launch
            readProjectConfigForBuild()?.let { config ->
                UserAuthManager.recordTaskEvent(context, "build_run")
                projectConfigDataToBuild = config
                showApkBuildScreen = true
            }
        }
    }

    fun refreshUnsavedList(): List<File> {
        refreshDirtyStates()
        return openedTabs.values.filter { it.dirty }.map { it.file }
    }

    suspend fun reloadFileFromDisk(target: File): Boolean {
        val path = target.absolutePath
        val fileIoMutex = fileIoMutexes.getOrPut(path) { Mutex() }
        return fileIoMutex.withLock {
            val state = openedTabs[path] ?: return@withLock false
            val editor = editorInstances[path]
            val contentBeforeLoad = editor?.text?.toString() ?: state.snapshot
            val dirtyBeforeLoad = dirtyFiles[path] == true
            val loaded = readEditorDiskSnapshot(target) ?: return@withLock false
            val (latestStamp, diskSnapshot) = loaded
            val knownStamp = savedFileStamps[path]
            if (knownStamp == latestStamp) return@withLock false
            if (savedSnapshots[path] == diskSnapshot && state.snapshot == diskSnapshot) {
                savedFileStamps[path] = latestStamp
                return@withLock false
            }
            val latestContent = editor?.text?.toString() ?: state.snapshot
            val stillMatchesLoadedContent = latestContent == contentBeforeLoad
            if (dirtyBeforeLoad || !stillMatchesLoadedContent || dirtyFiles[path] == true) return@withLock false
            state.snapshot = diskSnapshot
            state.contentModel = null
            state.dirty = false
            savedSnapshots[path] = diskSnapshot
            savedFileStamps[path] = latestStamp
            dirtyFiles[path] = false
            fileViewTypes[path] = FileViewType.TEXT
            clearDraftSnapshot(target)
            if (editor != null) {
                // ── 命令系统：持 updateLock 期间 ContentChangeEvent 订阅方会跳过脏标记与撤销栈同步，
                //    避免把这次程序性内容替换误判为用户编辑（与上游 EditorTab.refresh() 一致）──
                val lock = VdsEditorTabRegistry.tabFor(target)?.editorState?.updateLock
                if (lock != null) {
                    lock.withLock {
                        editor.setText(diskSnapshot)
                    }
                } else {
                    editor.setText(diskSnapshot)
                }
                runCatching { VdsEditorTabRegistry.syncEditorState(target, isDirty = false) }
                if (showSearchBar) editorContentVersion++
                runCatching { applyLanguageWithChrome(editor, target, editorDark) }
            }
            true
        }
    }

    suspend fun refreshCurrentFileFromDiskIfNeeded() {
        val target = currentFile
        if (reloadFileFromDisk(target)) treeRefreshKey++
    }

    fun closeTab(target: File) {
        val path = target.absolutePath
        if (!openedTabs.containsKey(path)) return
        if (currentFile.absolutePath == path) return

        syncDirtyState(target)

        val closingSnapshot = openedTabs[path]?.snapshot
        if (fileViewTypes[path] == FileViewType.TEXT && closingSnapshot != null) {
            // ★ Bug修复：优先使用已缓存的 savedSnapshots，避免 closeTab 在主线程做磁盘 IO
            val diskContent = savedSnapshots[path]
            if (diskContent != null && closingSnapshot != diskContent) {
                persistDraftSnapshot(target, closingSnapshot)
            } else if (diskContent == null) {
                scope.launch {
                    val diskText = withContext(Dispatchers.IO) {
                        runCatching { if (target.exists() && target.isFile) target.readText() else null }.getOrNull()
                    }
                    if (diskText != null && closingSnapshot != diskText) {
                        persistDraftSnapshot(target, closingSnapshot)
                    } else {
                        clearDraftSnapshot(target)
                    }
                }
            } else {
                clearDraftSnapshot(target)
            }
        }
        openedTabs.remove(path)?.also { it.contentModel = null }
        dirtyFiles.remove(path)
        savedSnapshots.remove(path)
        savedFileStamps.remove(path)
        removeHistoryPath(path)
        if (showTabMenuPath == path) showTabMenuPath = null
        // ★ 从编辑器池中释放对应实例，让 View 被 GC 回收
        releaseEditor(path)
        persistTabSessionState()
    }

    fun closeOtherTabs(target: File) {
        val targetPath = target.absolutePath
        if (currentFile.absolutePath != targetPath) {
            openFile(target, addToHistory = false)
        }
        val closeTargets = openedTabs.values.map { it.file }.filter { it.absolutePath != targetPath }
        closeTargets.forEach { file -> closeTab(file) }
        showTabMenuPath = null
        persistTabSessionState()
    }

    fun closeAllTabs() {
        closeOtherTabs(currentFile)
    }

    val lastSavedCursorRef = remember { intArrayOf(-1, -1) }

    fun syncCurrentDraftToTab() {
        if (fileViewTypes[currentFile.absolutePath] != FileViewType.TEXT) return
        val editor = editorInstances[currentFile.absolutePath] ?: return
        val draftText = editor.text?.toString() ?: return
        val state = openedTabs[currentFile.absolutePath] ?: return
        state.snapshot = draftText
        state.dirty = savedSnapshots[currentFile.absolutePath] != draftText
        dirtyFiles[currentFile.absolutePath] = state.dirty
        state.contentModel = editor.text as? Content
        captureEditorViewport(currentFile)
        val curLine = state.cursorLine
        val curColumn = state.cursorColumn
        lastSavedCursorRef[0] = curLine
        lastSavedCursorRef[1] = curColumn
        recordTextSnapshot(currentFile, draftText)
    }

    fun syncCurrentDraftTextOnly() {
        if (fileViewTypes[currentFile.absolutePath] != FileViewType.TEXT) return
        val editor = editorInstances[currentFile.absolutePath] ?: return
        val draftText = editor.text?.toString() ?: return
        val state = openedTabs[currentFile.absolutePath] ?: return
        state.snapshot = draftText
        state.dirty = savedSnapshots[currentFile.absolutePath] != draftText
        dirtyFiles[currentFile.absolutePath] = state.dirty
        state.contentModel = editor.text as? Content
        recordTextSnapshot(currentFile, draftText)
    }

    // ★ 性能优化：handleBack 用 remember 包裹，避免每次 recompose 时重新创建 lambda 对象
    val handleBack = remember(openedTabs, dirtyFiles) {
        {
            val unsaved = refreshUnsavedList()
            if (unsaved.isEmpty()) {
                saveTreeState()
                onBack()
            } else if (exitUnsavedConfirmEnabled) {
                showExitConfirmDialog = true
            } else {
                scope.launch {
                    saveDirtyFiles(showToast = false)
                    saveTreeState()
                    onBack()
                }
            }
        }
    }

    BackHandler {
        when {
            showMultiDeleteConfirm -> showMultiDeleteConfirm = false
            showPermissionDialog -> showPermissionDialog = false
            showProjectDatabaseDialog -> showProjectDatabaseDialog = false
            showTopRightMenu -> showTopRightMenu = false
            showApkBuildScreen -> showApkBuildScreen = false
            showSearchBar -> {
                showSearchBar = false
                searchInitialQuery = ""
            }
            multiSelectMode -> {
                multiSelectMode = false
                showMultiDeleteConfirm = false
                selectedFilePaths.clear()
            }
            previewVisible -> {
                editorInstance?.let { syncEditorFontSizeFromInstance(it) }
                syncCurrentDraftTextOnly()
                cursorFrozenForPreview = false
                previewVisible = false
                previewFullscreen = false
                editorInstance?.let { applyEditorAppearance(it, currentFile, force = true) }
                val e = editorInstance
                val tabState = openedTabs[currentFile.absolutePath]
                if (e != null && tabState != null) {
                    restoreEditorViewport(e, tabState)
                    lastSavedCursorRef[0] = tabState.cursorLine
                    lastSavedCursorRef[1] = tabState.cursorColumn
                }
            }

            showPluginManagerPage -> showPluginManagerPage = false
            showApiDocs -> showApiDocs = false
            showExitConfirmDialog -> showExitConfirmDialog = false
            else -> handleBack()
        }
    }

    val runProject = {
        editorInstance?.let { syncEditorFontSizeFromInstance(it) }
        syncCurrentDraftToTab()
        openedTabs[currentFile.absolutePath]?.let { state ->
            lastSavedCursorRef[0] = state.cursorLine
            lastSavedCursorRef[1] = state.cursorColumn
        }
        cursorFrozenForPreview = true
        previewContentRevision++
        val requestId = ++previewRequestId
        scope.launch {
            val request = runCatching { capturePreviewRequest() }.getOrElse { error ->
                if (requestId == previewRequestId) {
                    Toast.makeText(context, "预览快照准备失败：${error.message.orEmpty()}", Toast.LENGTH_LONG).show()
                }
                return@launch
            }
            if (requestId != previewRequestId) {
                request.snapshotOwner?.let(PreviewWorkspaceSnapshot::abandon)
                return@launch
            }
            previewRequest = request
            UserAuthManager.recordTaskEvent(context, "preview_started")
            previewFullscreen = false
            previewVisible = true
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val latestRefreshCurrentFileFromDiskIfNeeded by rememberUpdatedState(::refreshCurrentFileFromDiskIfNeeded)
    DisposableEffect(lifecycleOwner, projectPath) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch { latestRefreshCurrentFileFromDiskIfNeeded() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(projectPath) {
        val generation = ++sessionGeneration
        if (sessionSkeleton.isEmpty) {
            Snapshot.withMutableSnapshot {
                openedTabs.clear()
                savedSnapshots.clear()
                savedFileStamps.clear()
                dirtyFiles.clear()
                fileViewTypes.clear()
                languageRuntimeReady = false
                sessionReady = true
            }
            return@LaunchedEffect
        }
        sessionReady = false
        val session = loadEditorSessionOrFallback(projectDir, sessionSkeleton, draftDir)
        if (generation != sessionGeneration) return@LaunchedEffect
        try {
            EditorLanguageManager.awaitInitialized(context)
            EditorLanguageManager.applyTheme(editorDark)
        } catch (_: Exception) { }
        if (generation != sessionGeneration) return@LaunchedEffect
        Snapshot.withMutableSnapshot {
            currentFile = session.current.file
            projectType = session.projectType
            languageRuntimeReady = true
            openedTabs.clear()
            savedSnapshots.clear()
            savedFileStamps.clear()
            dirtyFiles.clear()
            fileViewTypes.clear()
            session.tabs.forEach { loaded ->
                val file = loaded.file
                val text = loaded.draftSnapshot ?: loaded.diskSnapshot
                openedTabs[file.absolutePath] = OpenFileState(file = file, snapshot = text, dirty = text != loaded.diskSnapshot)
                savedSnapshots[file.absolutePath] = loaded.diskSnapshot
                savedFileStamps[file.absolutePath] = loaded.stamp
                dirtyFiles[file.absolutePath] = text != loaded.diskSnapshot
                fileViewTypes[file.absolutePath] = loaded.viewType
            }
            sessionReady = true
        }
        editorInstances[currentFile.absolutePath]?.let { editor ->
            applyEditorAppearance(editor, currentFile, force = true)
        }
    }
    //   避免每次 recompose 都创建新的 List 对象导致 LaunchedEffect 反复重启
    val openedTabPathsKey by remember { derivedStateOf { openedTabs.keys.sorted().joinToString(",") } }
    LaunchedEffect(openedTabPathsKey, currentFile.absolutePath) {
        persistTabSessionState()
    }

    val expandedPathsPersistenceKey by remember {
        derivedStateOf {
            treeExpandedPaths.entries
                .filter { it.value }
                .map { it.key }
                .sorted()
                .joinToString("|")
        }
    }
    LaunchedEffect(expandedPathsPersistenceKey, settingRestoreTreeState) {
        saveTreeState()
    }

    LaunchedEffect(editorDark) {
        withContext(Dispatchers.IO) {
            EditorLanguageManager.applyTheme(editorDark)
        }
        // ★ 对池中所有 editor 实例应用新主题
        editorInstances.entries.forEach { (path, editor) ->
            val targetFile = openedTabs[path]?.file ?: File(path)
            applyEditorAppearance(editor, targetFile, force = true)
        }
    }

    // ── 命令系统：另存为（editor.save_as）──
    // 上游走 MainActivity.fileManager 的 SAF CreateDocument；VDS 在这里等价实现：
    // 命令触发 -> 记录源文件 -> 拉起系统文件创建器 -> 把编辑器当前文本写入所选 Uri。
    // 只导出副本，不改变当前 tab 绑定的文件，避免与 VDS 的 openedTabs/草稿体系产生分歧。
    var pendingSaveAsFile by remember { mutableStateOf<File?>(null) }
    val saveAsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri: Uri? ->
        val source = pendingSaveAsFile
        pendingSaveAsFile = null
        if (uri == null || source == null) return@rememberLauncherForActivityResult
        scope.launch {
            val content = editorInstances[source.absolutePath]?.text?.toString()
                ?: openedTabs[source.absolutePath]?.snapshot
                ?: withContext(Dispatchers.IO) { runCatching { source.readText() }.getOrNull() }
            if (content == null) {
                Toast.makeText(context, "另存为失败：无法读取内容", Toast.LENGTH_SHORT).show()
                return@launch
            }
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray())
                        true
                    } ?: false
                }.getOrDefault(false)
            }
            Toast.makeText(context, if (ok) "已另存为" else "另存为失败", Toast.LENGTH_SHORT).show()
        }
    }

    DisposableEffect(projectPath, snapshotCoordinator, draftPersistenceJob) {
        val projectEditorInstances = editorInstances
        val projectEditorPaths = editorPaths
        val projectPendingFocusRunnables = pendingFocusRunnables
        val projectAppliedEditorAppearance = appliedEditorAppearance
        val projectAppliedTextActionToolbars = appliedTextActionToolbars
        val projectLastAppliedFontSizes = lastAppliedFontSizes
        val projectEditorLanguageReadiness = editorLanguageReadiness
        // ── 命令系统：把 editor.save / editor.save_as / editor.refresh / editor.run 接到 VDS 实现 ──
        runCatching {
            VdsEditorTabRegistry.bindFileActions(
                VdsEditorTabRegistry.FileActions(
                    save = { target -> saveFile(target, showToast = false) },
                    saveAs = { target ->
                        pendingSaveAsFile = target
                        runCatching { saveAsLauncher.launch(target.name) }
                            .onFailure { pendingSaveAsFile = null }
                    },
                    refresh = { target -> scope.launch { reloadFileFromDisk(target) } },
                    // editor.run（F5 / 命令面板「Run」）桥接到 VDS 现有预览：
                    // 与顶栏预览按钮调用同一个 runProject()，预览行为完全不变。
                    // runProject() 始终预览当前 tab，因此只在目标就是当前文件时触发。
                    run = { target ->
                        if (target.absolutePath == currentFile.absolutePath) runProject()
                    },
                )
            )
        }
        onDispose {
            projectEditorInstances.values.firstOrNull()?.let { syncEditorFontSizeFromInstance(it) }
            persistTabSessionState()
            snapshotCoordinator.flushAll()
            draftPersistenceJob.complete()
            // ★ 退出时释放全部编辑器实例，防止内存泄漏
            projectEditorInstances.values.forEach { ed ->
                projectPendingFocusRunnables.remove(ed)?.let(ed::removeCallbacks)
                EditorLanguageManager.release(ed)
                projectEditorPaths.remove(ed)
                projectAppliedEditorAppearance.remove(ed)
                projectAppliedTextActionToolbars.remove(ed)
                projectLastAppliedFontSizes.remove(ed)
                runCatching { (ed.parent as? android.view.ViewGroup)?.removeView(ed) }
                runCatching { ed.release() }
            }
            projectEditorInstances.clear()
            projectEditorLanguageReadiness.clear()
            projectEditorPaths.clear()
            projectPendingFocusRunnables.clear()
            // ── LSP：退出编辑器界面时断开所有语言服务器连接 ──
            runCatching { VdsEditorTabRegistry.unbindFileActions() }
            runCatching { VdsEditorTabRegistry.clear() }
        }
    }

    var wasPreviewVisible by remember { mutableStateOf(previewVisible) }
    LaunchedEffect(previewVisible) {
        val prev = wasPreviewVisible
        wasPreviewVisible = previewVisible
        if (prev && !previewVisible) {
            delay(250)
            val e = editorInstance
            val tabState = openedTabs[currentFile.absolutePath]
            if (e != null && tabState != null) {
                e.post {
                    e.requestFocus()
                    restoreEditorViewport(e, tabState)
                    e.postOnAnimation { restoreEditorViewport(e, tabState) }
                }
            } else {
                editorInstance?.post { editorInstance?.requestFocus() }
            }
        }
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val importFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val targetParent = resolvePendingImportParent()
        uri?.let { selectedUri ->
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    copyUriToFile(context, selectedUri, targetParent, "imported_file")
                }
                if (imported != null) {
                    revealTreeTarget(targetParent)
                    Toast.makeText(context, "文件导入成功", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "导入失败", Toast.LENGTH_SHORT).show()
                }
            }
        }
        pendingImportParentRelativePath = null
    }
    val importImageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val targetParent = resolvePendingImportParent()
        uri?.let { selectedUri ->
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    copyUriToFile(context, selectedUri, targetParent, "imported_image")
                }
                if (imported != null) {
                    revealTreeTarget(targetParent)
                    Toast.makeText(context, "图片导入成功", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "图片导入失败", Toast.LENGTH_SHORT).show()
                }
            }
        }
        pendingImportParentRelativePath = null
    }
    val importZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        val targetParent = resolvePendingImportParent()
        uri?.let { selectedUri ->
            scope.launch {
                val name = withContext(Dispatchers.IO) {
                    getDocumentDisplayName(context, selectedUri) ?: selectedUri.lastPathSegment ?: "archive.zip"
                }
                val folderName = name.replace(Regex("\\.(zip|7z|tar|gz|tgz)$", RegexOption.IGNORE_CASE), "")
                    .substringAfterLast('/')
                    .substringAfterLast('\\')
                    .takeIf { it.isNotBlank() && it != "." && it != ".." }
                    ?: "imported_archive"
                val targetDir = runCatching { File(targetParent, folderName).canonicalFile }.getOrNull()
                if (targetDir == null || !isCanonicalSamePathOrDescendant(targetDir, canonicalProjectRoot) ||
                    targetDir.parentFile != targetParent.canonicalFile
                ) {
                    Toast.makeText(context, "压缩包目标目录越过项目边界", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                Toast.makeText(context, "正在解压…", Toast.LENGTH_SHORT).show()
                val success = extractAnyArchive(context, selectedUri, targetDir)
                if (success) {
                    revealTreeTarget(targetParent)
                    Toast.makeText(context, "解压成功", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(context, "不支持此格式或解压失败", Toast.LENGTH_LONG).show()
                }
            }
        }
        pendingImportParentRelativePath = null
    }
    val importFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        val targetParent = resolvePendingImportParent()
        uri?.let { selectedTree ->
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val rootDocumentId = DocumentsContract.getTreeDocumentId(selectedTree)
                        val rootDocumentUri = DocumentsContract.buildDocumentUriUsingTree(selectedTree, rootDocumentId)
                        copyDocumentTree(context, selectedTree, rootDocumentUri, targetParent, canonicalProjectRoot)
                    }.getOrElse { error ->
                        DirectoryImportResult(0, 0, listOf(error.message ?: error.javaClass.simpleName))
                    }
                }
                if (result.copiedFiles > 0) {
                    revealTreeTarget(targetParent)
                    val errorSuffix = if (result.errors.isEmpty()) "" else "，${result.errors.size} 项失败"
                    Toast.makeText(
                        context,
                        "已导入 ${result.copiedFiles} 个文件、${result.copiedDirectories} 个目录$errorSuffix",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    if (result.copiedDirectories > 0) revealTreeTarget(targetParent)
                    val reason = result.errors.firstOrNull()?.let { ": $it" }.orEmpty()
                    Toast.makeText(context, "未导入任何文件$reason", Toast.LENGTH_SHORT).show()
                }
            }
        }
        pendingImportParentRelativePath = null
    }
    val pluginInstallZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { selectedUri ->
            scope.launch {
                val result = PluginManager.importPluginZip(context, projectDir, selectedUri)
                Toast.makeText(context, result.message, if (result.success) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
                if (result.success) {
                    PluginManager.refreshCurrentProject()
                }
            }
        }
    }
    val pluginInstallFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        uri?.let { selectedTree ->
            scope.launch {
                val result = PluginManager.importPluginFolder(context, projectDir, selectedTree)
                Toast.makeText(context, result.message, if (result.success) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
                if (result.success) {
                    PluginManager.refreshCurrentProject()
                }
            }
        }
    }

    val disabledTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    val openedTabsList by remember { derivedStateOf { openedTabs.values.sortedBy { it.file.absolutePath } } }
    val hasOpenTabs by remember { derivedStateOf { openedTabsList.isNotEmpty() } }
    val pluginContextFlags = buildSet {
        add("always")
        if (hasRealCurrentFile) add("file_open")
        if (isEditableTextFile) add("editable")
        if (projectType == ProjectType.NODEJS) add("node")
        if (projectType == ProjectType.PHP) add("php")
        if (projectType == ProjectType.WEB) add("web")
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = drawerState.isOpen,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.width(
                    if (configuration.screenWidthDp >= 600) 360.dp else (configuration.screenWidthDp * uiDrawerWidthFraction).dp
                ),
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                drawerShape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)
            ) {
                PluginContributionBar(
                    placement = PluginContributionPlacement.SIDEBAR,
                    modifier = Modifier.fillMaxWidth(),
                    contextFlags = pluginContextFlags
                )
                FileTreePanel(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    rootFile = projectDir,
                    currentFilePath = currentFile.absolutePath,
                    treeRefreshKey = treeRefreshKey,
                    revealTrigger = revealTrigger,
                    revealTargetPath = pendingRevealPath,
                    onRevealConsumed = { consumedPath ->
                        if (pendingRevealPath == consumedPath) pendingRevealPath = null
                    },
                    expandedPaths = treeExpandedPaths,
                    drawerWidthFraction = uiDrawerWidthFraction,
                    onDrawerWidthChange = { uiDrawerWidthFraction = it; saveFloat("pref_ui_drawer_width", it) },
                    treeFoldersFirst = treeFoldersFirst,
                    onTreeFoldersFirstChange = { treeFoldersFirst = it; saveBoolean("pref_tree_folders_first", it) },
                    treeShowDetail = treeShowDetail,
                    onTreeShowDetailChange = { treeShowDetail = it; saveBoolean("pref_tree_show_detail", it) },
                    treeShowGuide = treeShowGuide,
                    onTreeShowGuideChange = { treeShowGuide = it; saveBoolean("pref_tree_show_guide", it) },
                    treeAlwaysSelectOpen = treeAlwaysSelectOpen,
                    onTreeAlwaysSelectOpenChange = { treeAlwaysSelectOpen = it; saveBoolean("pref_tree_always_select_open", it) },
                    treeCacheEnabled = treeCacheEnabled,
                    onTreeCacheEnabledChange = { treeCacheEnabled = it; saveBoolean("pref_tree_cache_enabled", it) },
                    treeCompactFolders = treeCompactFolders,
                    onTreeCompactFoldersChange = { treeCompactFolders = it; saveBoolean("pref_tree_compact_folders", it) },
                    treeLoadAnimation = treeLoadAnimation,
                    onTreeLoadAnimationChange = { treeLoadAnimation = it; saveBoolean("pref_tree_load_animation", it) },
                    onCreateNew = { createParentDir = null; showCreateDialog = true },
                    onLocateCurrentFile = if (hasRealCurrentFile) {
                        {
                            currentFile.parentFile?.let { revealTreeTarget(it, currentFile.absolutePath) }
                            Toast.makeText(context, "已定位到当前文件", Toast.LENGTH_SHORT).show()
                        }
                    } else null,
                    onExitProject = { handleBack() },
                    onFileClick = { file -> openFile(file) },
                    onFileLongClick = { file -> fileToOperate = file },
                    multiSelectMode = multiSelectMode,
                    selectedPaths = selectedFilePaths.toSet(),
                    onToggleSelect = { file ->
                        if (selectedFilePaths.contains(file.absolutePath)) {
                            selectedFilePaths.remove(file.absolutePath)
                        } else {
                            selectedFilePaths.add(file.absolutePath)
                        }
                    },
                    onExitMultiSelect = {
                        multiSelectMode = false
                        selectedFilePaths.clear()
                    },
                    onDeleteSelected = {
                        if (selectedFilePaths.isNotEmpty()) {
                            showMultiDeleteConfirm = true
                        }
                    },
                    onShareSelected = {
                        if (selectedFilePaths.isNotEmpty() && !isSharingSelectedFiles) {
                            val files = selectedFilePaths.mapNotNull { path -> File(path).takeIf { it.exists() } }
                            if (files.isEmpty()) {
                                Toast.makeText(context, "没有可分享的文件", Toast.LENGTH_SHORT).show()
                            } else {
                                isSharingSelectedFiles = true
                                scope.launch {
                                    val zip = zipFilesToCache(context, files, "${projectDir.name}-selected.zip")
                                    isSharingSelectedFiles = false
                                    if (zip == null) {
                                        Toast.makeText(context, "打包分享失败", Toast.LENGTH_SHORT).show()
                                    } else {
                                        runCatching {
                                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", zip)
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                type = "application/zip"
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(intent, "分享选中项"))
                                        }.onFailure { error ->
                                            Toast.makeText(context, "分享失败：${error.message ?: error.javaClass.simpleName}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        }
                    },
                    isSharingSelected = isSharingSelectedFiles,
                    onSelectAll = { allPaths ->
                        if (selectedFilePaths.containsAll(allPaths)) {
                            // 已全选 → 取消全选
                            selectedFilePaths.clear()
                        } else {
                            // 未全选 → 全选
                            selectedFilePaths.addAll(allPaths)
                        }
                    }
                )
            }
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
        val editorHostVisible = !previewVisible
        AnimatedVisibility(
            visible = previewVisible && previewRequest != null,
            enter = VdsMotion.fadeEnter,
            exit = VdsMotion.fadeExit,
            modifier = Modifier.fillMaxSize().zIndex(1f),
        ) {
            Box(modifier = Modifier.fillMaxSize().zIndex(1f)) {
                PreviewScreen(
                    request = previewRequest!!,
                    desktopMode = previewDesktopMode,
                    customTextZoom = previewTextZoom,
                    consoleEnabled = previewConsoleEnabled,
                    fullscreen = previewFullscreen,
                    onBack = {
                        syncCurrentDraftTextOnly()
                        captureEditorViewport(currentFile)
                        cursorFrozenForPreview = false
                        previewVisible = false
                        previewFullscreen = false
                        val e = editorInstance
                        val tabState = openedTabs[currentFile.absolutePath]
                        if (e != null && tabState != null) {
                            e.post {
                                applyEditorAppearance(e, currentFile, force = true)
                                restoreEditorViewport(e, tabState)
                                e.postOnAnimation {
                                    restoreEditorViewport(e, tabState)
                                }
                                lastSavedCursorRef[0] = tabState.cursorLine
                                lastSavedCursorRef[1] = tabState.cursorColumn
                            }
                        } else {
                            editorInstance?.let { applyEditorAppearance(it, currentFile, force = true) }
                        }
                    },

                    onRefresh = {
                        syncCurrentDraftTextOnly()
                        previewContentRevision++
                        val requestId = ++previewRequestId
                        scope.launch {
                            val request = runCatching { capturePreviewRequest() }.getOrElse { error ->
                                if (requestId == previewRequestId) {
                                    Toast.makeText(context, "预览快照准备失败：${error.message.orEmpty()}", Toast.LENGTH_LONG).show()
                                }
                                return@launch
                            }
                            if (requestId == previewRequestId) {
                                previewRequest = request
                            } else {
                                request.snapshotOwner?.let(PreviewWorkspaceSnapshot::abandon)
                            }
                        }
                    },
                    onOpenBrowser = { uri ->
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "text/html")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(Intent.createChooser(intent, "使用浏览器打开"))
                        }.onFailure {
                            Toast.makeText(context, "无法打开浏览器", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onDesktopModeChange = { previewDesktopMode = it },

                    onCustomTextZoomChange = { previewTextZoom = it },
                    onConsoleEnabledChange = { previewConsoleEnabled = it },
                    onFullscreenChange = { previewFullscreen = it }
                )
            }
        }
                Scaffold(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = if (editorHostVisible) 1f else 0f },
                    // ── LSP：承载「服务器未安装 / 有更新 / 连接失败」提示 ──
                    snackbarHost = { SnackbarHost(hostState = lspSnackbarHostState) },
                    topBar = {
                        TopAppBar(
                            title = {},
                            navigationIcon = {
                                Row {
                                    IconButton(modifier = Modifier.size(48.dp), onClick = {
                                        scope.launch {
                                            keyboardController?.hide()
                                            focusManager.clearFocus(force = true)
                                            if (drawerState.isOpen) drawerState.close() else drawerState.open()
                                        }
                                    }) {
                                        Icon(Icons.Default.Menu, contentDescription = "菜单", modifier = Modifier.size(24.dp))
                                    }
                                }
                            },
                            actions = {
                                val topActionModifier = Modifier.size(48.dp)
                                val topActionIconModifier = Modifier.size(24.dp)
                                IconButton(modifier = topActionModifier, onClick = {
                                    try {
                                        context.startActivity(TerminalIntents.create(context, projectPath))
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "无法打开终端", Toast.LENGTH_SHORT).show()
                                    }
                                }) {
                                    Icon(Icons.Default.Terminal, contentDescription = "终端", modifier = topActionIconModifier)
                                }
                                IconButton(modifier = topActionModifier, onClick = { undoCurrentText() }, enabled = hasOpenTabs && canUndo) {
                                    Icon(Icons.Default.Undo, contentDescription = "撤销", modifier = topActionIconModifier, tint = if (canUndo) MaterialTheme.colorScheme.onSurface else disabledTint)
                                }
                                IconButton(modifier = topActionModifier, onClick = { redoCurrentText() }, enabled = hasOpenTabs && canRedo) {
                                    Icon(Icons.Default.Redo, contentDescription = "重做", modifier = topActionIconModifier, tint = if (canRedo) MaterialTheme.colorScheme.onSurface else disabledTint)
                                }
                                IconButton(
                                    modifier = topActionModifier,
                                    onClick = { if (hasRealCurrentFile) runProject() },
                                    enabled = hasRealCurrentFile,
                                ) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = "预览",
                                        modifier = topActionIconModifier,
                                        tint = if (hasRealCurrentFile) Color(0xFF2E7D32) else disabledTint,
                                    )
                                }
                                IconButton(modifier = topActionModifier, onClick = { saveCurrentFileWithOptionalFormat() }, enabled = isEditableTextFile) {
                                    Icon(Icons.Default.Save, contentDescription = "保存", modifier = topActionIconModifier, tint = if (isEditableTextFile) MaterialTheme.colorScheme.onSurface else disabledTint)
                                }
                                Box {
                                            IconButton(modifier = topActionModifier, onClick = {
                                                if (topRightMenuDismissedByOutside) {
                                                    topRightMenuDismissedByOutside = false
                                                } else {
                                                    showTopRightMenu = true
                                                }
                                            }) {
                                                Icon(Icons.Default.MoreVert, contentDescription = "更多", modifier = topActionIconModifier)
                                            }
                                            DropdownMenu(
                                        expanded = showTopRightMenu,
                                        onDismissRequest = {
                                            showTopRightMenu = false
                                            topRightMenuDismissedByOutside = true
                                        },
                                        properties = PopupProperties(clippingEnabled = false)
                                            ) {
                                          if (compactTopBar) {
                                              PluginManager.topBarActions.filter { it.enabled }.forEach { action ->
                                                  DropdownMenuItem(
                                                      text = { Text(action.title) },
                                                      leadingIcon = { PluginOverflowMenuIcon(action.icon) },
                                               onClick = {
                                                          showTopRightMenu = false; scope.launch { PluginManager.invokeTopBarAction(action) }
                                                      }
                                                  )
                                              }
                                              if (PluginManager.topBarActions.any { it.enabled }) HorizontalDivider()
                                          }
                                           if (isEditableTextFile) {
                                              DropdownMenuItem(
                                                  text = { Text(if (showSearchBar) "关闭搜索/替换" else "搜索/替换") },
                                                 leadingIcon = {
                                                    Icon(
                                                        if (showSearchBar) Icons.Default.SearchOff else Icons.Default.Search,
                                                        contentDescription = null,
                                                        tint = if (showSearchBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                    )
                                                 },
                                                 onClick = { showTopRightMenu = false; searchInitialQuery = ""; showSearchBar = !showSearchBar }
                                             )
                                              DropdownMenuItem(
                                                  text = { Text("跳转到行") },
                                                  leadingIcon = {
                                                      Icon(Icons.Default.FormatListNumbered, contentDescription = null)
                                                  },
                                                  onClick = {
                                                      showTopRightMenu = false
                                                      showJumpLineDialog = true
                                                  }
                                              )
                                              DropdownMenuItem(
                                                  text = { Text("代码格式化") },
                                                  leadingIcon = {
                                                      Icon(
                                                          painter = painterResource(drawables.auto_fix),
                                                          contentDescription = null,
                                                      )
                                                  },
                                                  onClick = {
                                                      showTopRightMenu = false
                                                      val tab = VdsEditorTabRegistry.tabFor(currentFile)
                                                      if (tab == null) {
                                                          Toast.makeText(context, "当前文件暂不可格式化", Toast.LENGTH_SHORT).show()
                                                      } else {
                                                          scope.launch {
                                                              val formatted = runCatching {
                                                                  formatDocumentSuspend(tab)
                                                              }.getOrDefault(false)
                                                              Toast.makeText(
                                                                  context,
                                                                  if (formatted) "格式化已完成" else "当前文件没有可用的格式化器",
                                                                  Toast.LENGTH_SHORT,
                                                              ).show()
                                                          }
                                                      }
                                                  }
                                              )
                                               HorizontalDivider()
                                           }
                                           DropdownMenuItem(
                                              text = { Text("全部保存") },
                                              enabled = hasOpenTabs,
                                              leadingIcon = { Icon(Icons.Default.SaveAlt, contentDescription = null) },
                                              onClick = { showTopRightMenu = false; scope.launch { saveAllFiles() } }
                                          )
                                          DropdownMenuItem(
                                              text = { Text("复制当前文件路径") },
                                              enabled = hasRealCurrentFile,
                                              leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                                             onClick = {
                                                 showTopRightMenu = false
                                                 clipboard.setPrimaryClip(ClipData.newPlainText("当前文件路径", currentFile.absolutePath))
                                                 Toast.makeText(context, "已复制当前文件路径", Toast.LENGTH_SHORT).show()
                                             }
                                         )
                                          DropdownMenuItem(
                                              text = { Text("插件管理") },
                                             leadingIcon = { Icon(Icons.Default.Extension, contentDescription = null) },
                                            onClick = {
                                                showTopRightMenu = false
                                                showPluginManagerPage = true
                                            }
                                         )
                                          if (projectType == ProjectType.PHP) {
                                              DropdownMenuItem(
                                                  text = { Text("项目数据库") },
                                                  leadingIcon = { Icon(Icons.Default.Storage, contentDescription = null) },
                                                  onClick = {
                                                      showTopRightMenu = false
                                                      showProjectDatabaseDialog = true
                                                  }
                                              )
                                          }
                                         if (projectType != ProjectType.WEB) {
                                            DropdownMenuItem(
                                                text = { Text("项目权限") },
                                                leadingIcon = { Icon(Icons.Default.Security, contentDescription = null) },
                                                 onClick = {
                                                     showTopRightMenu = false
                                                     scope.launch {
                                                         projectConfigDataToBuild = readProjectConfigForBuild()
                                                         showPermissionDialog = projectConfigDataToBuild != null
                                                     }
                                                 }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("构建 APK") },
                                                leadingIcon = { Icon(Icons.Default.Code, contentDescription = null) },
                                                onClick = {
                                                    showTopRightMenu = false
                                                    openBuildScreenFromEditor()
                                                 }
                                             )
                                         }
                                          DropdownMenuItem(
                                              text = { Text("设为默认启动文件") },
                                              enabled = hasRealCurrentFile,
                                              leadingIcon = { Icon(Icons.Default.BookmarkAdd, contentDescription = null) },
                                             onClick = {
                                                showTopRightMenu = false
                                                SettingsRepository.edit(prefs) { putString(lastOpenedKey, currentFile.absolutePath) }
                                                 Toast.makeText(context, "已设为默认启动文件", Toast.LENGTH_SHORT).show()
                                             }
                                          )
                                          HorizontalDivider()
                                          DropdownMenuItem(
                                             text = { Text("编辑器偏好设置") },
                                             leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null) },
                                             onClick = { showTopRightMenu = false; showSettingsDialog = true }
                                         )
                                         DropdownMenuItem(
                                             text = { Text("颜色调色板") },
                                             leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null) },
                                             onClick = { showTopRightMenu = false; showPaletteDialog = true }
                                         )
                                          DropdownMenuItem(
                                              text = { Text("VDS 接口文档") },
                                             leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                                            onClick = { showTopRightMenu = false; showApiDocs = true }
                                        )
                                        PluginContributionMenuItems(
                                            placement = PluginContributionPlacement.OVERFLOW_MENU,
                                            onDismiss = { showTopRightMenu = false },
                                            contextFlags = pluginContextFlags
                                        )
                                        }
                                    }
                                if (!compactTopBar) {
                                    PluginContributionIconActions(
                                        placement = PluginContributionPlacement.TOOLBAR,
                                        contextFlags = pluginContextFlags
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = when (uiTopBarStyle) {
                                    "filled" -> MaterialTheme.colorScheme.primaryContainer
                                    "transparent" -> MaterialTheme.colorScheme.background.copy(alpha = 0.0f)
                                    else -> MaterialTheme.colorScheme.surface
                                },
                                titleContentColor = when (uiTopBarStyle) {
                                    "filled" -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                navigationIconContentColor = when (uiTopBarStyle) {
                                    "filled" -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                        )
                    }
                ) { innerPadding ->
                    val curViewType = currentFileViewType
                    Column(
                        modifier = Modifier.fillMaxSize().padding(innerPadding)
                    ) {
                        AnimatedVisibility(
                            visible = settingEnableTabs && !showSearchBar && hasOpenTabs && sessionReady,
                            enter = VdsMotion.fadeEnter + expandVertically(expandFrom = Alignment.Top),
                            exit = VdsMotion.fadeExit + shrinkVertically(shrinkTowards = Alignment.Top)
                        ) {
                            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
                                val tabListState = rememberLazyListState()
                                val tabBarCanScroll by remember {
                                    derivedStateOf {
                                        tabListState.canScrollBackward || tabListState.canScrollForward
                                    }
                                }
                                val visibleTabPaths = openedTabsList.map { it.file.absolutePath }
                                LaunchedEffect(currentFile.absolutePath, visibleTabPaths) {
                                    if (!sessionReady) return@LaunchedEffect
                                    val activeTabIndex = visibleTabPaths.indexOf(currentFile.absolutePath)
                                    if (activeTabIndex >= 0) tabListState.scrollToItem(activeTabIndex)
                                }
                                LazyRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        state = tabListState,
                                        userScrollEnabled = tabBarCanScroll,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        itemsIndexed(openedTabsList, key = { _, tabState -> tabState.file.absolutePath }) { _, tabState ->
                                            val tabFile = tabState.file
                                            val tabPath = tabFile.absolutePath
                                            val isActive = tabPath == currentFile.absolutePath
                                            val isUnsaved = dirtyFiles[tabPath] == true
                                            val tabCount = openedTabsList.size
                                            val hasOthers = tabCount > 1
                                            val canClose = !isActive
                                            val canCloseOthers = hasOthers
                                            val canCloseAll = hasOthers && !isActive
                                            val hasMenuActions = canClose || canCloseOthers || canCloseAll
                                            Box {
                                                Surface(
                                                    shape = RoundedCornerShape(when (uiTabCornerStyle) { "small" -> 4.dp; "large" -> 14.dp; else -> 8.dp }),
                                                    color = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                                    modifier = Modifier.height(when (uiTabBarHeight) { "compact" -> 30.dp; "large" -> 44.dp; else -> 36.dp }),
                                                    border = if (isUnsaved) BorderStroke(1.5.dp, MaterialTheme.colorScheme.error) else null
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier
                                                            .pointerInput(tabPath) {
                                                                detectTapGestures(
                                                                    onTap = { openFile(tabFile) },
                                                                    onLongPress = {
                                                                        if (hasMenuActions) showTabMenuPath = tabPath
                                                                    }
                                                                )
                                                            }
                                                            .padding(start = 10.dp, end = 10.dp)
                                                    ) {
                                                        Text(
                                                            text = tabFile.name,
                                                            fontSize = 13.sp,
                                                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                                            color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1
                                                        )
                                                        if (isUnsaved) {
                                                            Spacer(Modifier.width(4.dp))
                                                            Icon(
                                                                Icons.Default.Circle,
                                                                contentDescription = "未保存",
                                                                modifier = Modifier.size(6.dp),
                                                                tint = MaterialTheme.colorScheme.error
                                                            )
                                                        }
                                                    }
                                                }
                                                if (showTabMenuPath == tabPath && hasMenuActions) {
                                                    DropdownMenu(
                                                        expanded = true,
                                                        onDismissRequest = { showTabMenuPath = null }
                                                    ) {
                                                        if (canClose) {
                                                            DropdownMenuItem(
                                                                text = { Text("关闭", style = MaterialTheme.typography.bodyMedium) },
                                                                leadingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                                onClick = { showTabMenuPath = null; closeTab(tabFile) }
                                                            )
                                                        }
                                                        if (canCloseOthers) {
                                                            DropdownMenuItem(
                                                                text = { Text("关闭其他", style = MaterialTheme.typography.bodyMedium) },
                                                                leadingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                                onClick = { showTabMenuPath = null; closeOtherTabs(tabFile) }
                                                            )
                                                        }
                                                        if (canCloseAll) {
                                                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                                            DropdownMenuItem(
                                                                text = { Text("关闭所有", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) },
                                                                leadingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error) },
                                                                onClick = { showTabMenuPath = null; closeAllTabs() }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        PluginContributionBar(
                            placement = PluginContributionPlacement.TAB_ACTION,
                            modifier = Modifier.fillMaxWidth(),
                            contextFlags = pluginContextFlags
                        )
                        PluginContributionStrip(modifier = Modifier.fillMaxWidth())
                        PluginActionStrip(modifier = Modifier.fillMaxWidth())
                        PluginContributionBar(
                            placement = PluginContributionPlacement.FILE_CONTEXT,
                            modifier = Modifier.fillMaxWidth(),
                            contextFlags = pluginContextFlags
                        )

                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f)
                        ) {
                            when {
                                sessionSkeleton.isEmpty && openedTabs.isEmpty() -> {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "项目中暂无可编辑文件",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                isSvgFile && svgPreviewMode -> {
                                    val mediaTransformState = rememberMediaTransformState(currentFile.absolutePath)
                                    val svgContent = editorInstances[currentFile.absolutePath]?.text?.toString()
                                        ?: openedTabs[currentFile.absolutePath]?.snapshot
                                    val svgContentRevision = if (svgContent != null) {
                                        editorContentVersion
                                    } else {
                                        savedFileStamps[currentFile.absolutePath]?.let { stamp ->
                                            (stamp.lastModified xor stamp.length).hashCode()
                                        } ?: 0
                                    }
                                    Box(modifier = Modifier.fillMaxSize()) {
                                        SvgPreviewCanvas(
                                            file = currentFile,
                                            content = svgContent?.toByteArray(Charsets.UTF_8),
                                            contentRevision = svgContentRevision,
                                            mediaTransformState = mediaTransformState,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        SvgModeToggle(
                                            previewMode = true,
                                            prefs = prefs,
                                            context = context,
                                            onToggle = { svgPreviewMode = false }
                                        )
                                    }
                                }
                                curViewType == FileViewType.IMAGE -> {
                                    val mediaTransformState = rememberMediaTransformState(currentFile.absolutePath)
                                    val transformState = rememberMediaTransformableState(mediaTransformState)
                                    Box(
                                        modifier = Modifier.fillMaxSize().clipToBounds(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(currentFile)
                                                .size(2048)
                                                .crossfade(false)
                                                .build(),
                                            contentDescription = "Image Preview",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(16.dp)
                                                .graphicsLayer {
                                                    scaleX = mediaTransformState.scale
                                                    scaleY = mediaTransformState.scale
                                                    translationX = mediaTransformState.offsetX
                                                    translationY = mediaTransformState.offsetY
                                                }
                                                .transformable(state = transformState)
                                        )
                                    }
                                }
                                curViewType == FileViewType.MEDIA -> {
                                    androidx.compose.runtime.key(currentFile.absolutePath) {
                                        MediaPreviewSurface(file = currentFile, modifier = Modifier.fillMaxSize())
                                    }
                                }
                                curViewType == FileViewType.UNSUPPORTED_BINARY -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize().padding(32.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(72.dp), tint = MaterialTheme.colorScheme.error)
                                            Spacer(Modifier.height(16.dp))
                                            Text(
                                                "文件损坏或包含二进制流",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.error,
                                                textAlign = TextAlign.Center
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                text = "该文件损坏或包含二进制流，无法打开",
                                                textAlign = TextAlign.Center,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                curViewType == FileViewType.TEXT -> {
                                    if (!sessionReady || !openedTabs.containsKey(currentFile.absolutePath)) {
                                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator()
                                        }
                                    } else {
                                    val languageBinding = editorLanguageReadiness[currentFile.absolutePath]
                                    val currentLanguageStatus = languageBinding?.status ?: EditorLanguageStatus.PENDING
                                    val textCanBeRevealed = editorTextCanBeRevealed(
                                        sessionReady,
                                        editorInstance,
                                        languageBinding?.editor,
                                        currentLanguageStatus
                                    )
                                    Box(modifier = Modifier.fillMaxSize()) {
                                    if (isSvgFile && !svgPreviewMode) {
                                        SvgModeToggle(
                                            previewMode = false,
                                            prefs = prefs,
                                            context = context,
                                            onToggle = { svgPreviewMode = true }
                                        )
                                    }
                                    // ★ key(currentFile.absolutePath)：切 tab 时强制 Compose 销毁旧
                                    //   AndroidView 节点、重新执行 factory，从池中取出（或新建）对应
                                    //   文件的 CodeEditor 实例直接 attach，无 setText/scroll 闪动。
                                    val stableAppearanceSnapshot = appearanceSnapshot(currentFile)
                                    val stableTextActionOrder = textActionOrder.toList()
                                    androidx.compose.runtime.key(currentFile.absolutePath) {
                                    AndroidView(
                                        modifier = Modifier.fillMaxSize().padding(horizontal = uiEditorPadding.dp),
                                        factory = { ctx ->
                                            val filePath = currentFile.absolutePath
                                            val pooled = editorInstances[filePath]
                                            if (pooled != null) {
                                                // 已有实例：detach 后交给 AndroidView 接管
                                                pooled.visibility = if (textCanBeRevealed) View.VISIBLE else View.INVISIBLE
                                                (pooled.parent as? android.view.ViewGroup)?.removeView(pooled)
                                                editorPaths[pooled] = filePath
                                                // ★ 修复光标闪烁过快 Bug（真正根因）：
                                                //   快速切换 tab 时，每次 factory 都调用 doOnLayout+requestFocus，
                                                //   requestFocus 会把光标闪烁动画重置到第 0ms。
                                                //   如果连续切换 N 次，积压了 N 个 doOnLayout，
                                                //   最后依次触发 N 次 requestFocus，光标被反复重置，
                                                //   表现为极快闪烁。
                                                //   修复方案：
                                                //   1. 在注册新 doOnLayout 前，先取消 View 上已积压的
                                                //      延迟 requestFocus（通过 tag 存储 Runnable 引用）
                                                //   2. requestFocus 用 postDelayed(150ms) 执行，
                                                //      若在 150ms 内又切走，该 Runnable 会被取消，
                                                //      只有最终停留的那个文件才真正 requestFocus，
                                                //      光标动画只被重置一次，闪烁恢复正常。
                                                val pendingFocus = pendingFocusRunnables[pooled]
                                                if (pendingFocus != null) {
                                                    pooled.removeCallbacks(pendingFocus)
                                                    pendingFocusRunnables.remove(pooled)
                                                }
                                                val savedState = openedTabs[filePath]
                                                pooled.doOnLayout {
                                                    if (savedState != null) {
                                                        runCatching {
                                                            val lineCount = pooled.lineCount
                                                            val targetLine = savedState.cursorLine.coerceIn(0, (lineCount - 1).coerceAtLeast(0))
                                                            val lineLen = runCatching { pooled.text?.getColumnCount(targetLine) ?: 0 }.getOrDefault(0)
                                                            pooled.setSelection(targetLine, savedState.cursorColumn.coerceIn(0, lineLen))
                                                        }
                                                    }
                                                    // 延迟执行 requestFocus，防止快速切换时积压的回调全部触发
                                                    val focusRunnable = Runnable {
                                                        pendingFocusRunnables.remove(pooled)
                                                        pooled.requestFocus()
                                                        runCatching { pooled.setCursorBlinkPeriod(500) }
                                                        pooled.invalidate()
                                                    }
                                                    pendingFocusRunnables[pooled] = focusRunnable
                                                    pooled.postDelayed(focusRunnable, 150)
                                                }
                                                pooled
                                             } else {
                                                 // 第一次打开，创建新实例并初始化内容
                                                 VdsCodeEditor(ctx).apply {
                                                     visibility = View.INVISIBLE
                                                     getComponent(EditorAutoCompletion::class.java).isEnabled = settingAutoComplete

                                                    val tabState = openedTabs[filePath]
                                                    val existingContent = tabState?.contentModel

                                                    // ★ 优先复用带 Undo 历史栈的 Content 模型
                                                    if (existingContent != null) {
                                                        setText(existingContent)
                                                    } else {
                                                        val contentStr = tabState?.snapshot.orEmpty()
                                                        setText(contentStr)
                                                        tabState?.contentModel = this.text as? Content
                                                    }
                                                    editorPaths[this] = filePath
                                                    subscribeAlways<ContentChangeEvent> {
                                                        onEditorContentChanged(this@apply)
                                                    }
                                                    subscribeAlways<SelectionChangeEvent> {
                                                        onEditorSelectionChanged(this@apply)
                                                    }
                                                    subscribeAlways<TextSizeChangeEvent> {
                                                        syncEditorFontSizeFromInstance(this@apply)
                                                    }
                                                    setOnTouchListener { _, event ->
                                                        if (event.actionMasked == MotionEvent.ACTION_UP ||
                                                            event.actionMasked == MotionEvent.ACTION_CANCEL
                                                        ) {
                                                            syncEditorFontSizeFromInstance(this@apply)
                                                        }
                                                        false
                                                    }

                                                    val resolvedDarkFactory = editorDark
                                                    colorScheme = if (resolvedDarkFactory) SchemeDarcula() else EditorColorScheme()
                                                    applyEditorChromeColors(this, resolvedDarkFactory)
                                                    configureTextActionToolbar(this) { selected ->
                                                        searchInitialQuery = selected
                                                        showSearchBar = true
                                                    }
                                                    // ★ 修复滚动状态写入错误文件：
                                                    //   用 factory 局部变量 filePath 而非 currentFile.absolutePath，
                                                    //   防止快速切换时把旧 editor 的滚动位置写进新文件的 state。
                                                    setOnScrollChangeListener { _, scrollX, scrollY, _, _ ->
                                                        if (!cursorFrozenForPreview) {
                                                            openedTabs[filePath]?.let { state ->
                                                                state.scrollX = scrollX
                                                                state.scrollY = scrollY
                                                            }
                                                        }
                                                    }
                                                    if (tabState != null) {
                                                        doOnLayout {
                                                            // ── 用 tabState（factory 时捕获的局部变量）而非 currentFile ──
                                                            // 防止快速切换时 doOnLayout 延迟执行、currentFile 已变的问题
                                                            try {
                                                                val lineCount = this.lineCount
                                                                val targetLine = tabState.cursorLine.coerceIn(0, (lineCount - 1).coerceAtLeast(0))
                                                                val lineLen = runCatching { this.text?.getColumnCount(targetLine) ?: 0 }.getOrDefault(0)
                                                                setSelection(targetLine, tabState.cursorColumn.coerceIn(0, lineLen))
                                                            } catch (_: Exception) {}
                                                            applyEditorAppearance(this@apply, tabState.file, force = true)
                                                            // 延迟 requestFocus + 重置闪烁周期，避免快速切换时重复触发
                                                            val r = Runnable {
                                                                pendingFocusRunnables.remove(this@apply)
                                                                if (editorInstances[filePath] === this@apply) {
                                                                    this@apply.requestFocus()
                                                                    runCatching { this@apply.setCursorBlinkPeriod(500) }
                                                                }
                                                            }
                                                            pendingFocusRunnables[this@apply] = r
                                                            this@apply.postDelayed(r, 150)
                                                        }
                                                    } else {
                                                        doOnLayout {
                                                            applyEditorAppearance(this@apply, File(filePath), force = true)
                                                            val r = Runnable {
                                                                pendingFocusRunnables.remove(this@apply)
                                                                if (editorInstances[filePath] === this@apply) {
                                                                    this@apply.requestFocus()
                                                                    runCatching { this@apply.setCursorBlinkPeriod(500) }
                                                                }
                                                            }
                                                            pendingFocusRunnables[this@apply] = r
                                                            this@apply.postDelayed(r, 150)
                                                        }
                                                    }

                                                    editorInstances[filePath] = this

                                                    // ── LSP：为该文件建立 EditorTab 并连接语言服务器 ──
                                                    // 与 Xed-Editor 的 applyHighlightingAndConnectLSP() 等价：
                                                    // 收集候选服务器 → 过滤未启用/未安装 → 创建 LspProject → 连接。
                                                    // 语法高亮已由 applyLanguageWithChrome 单独负责，此处仅负责 LSP。
                                                    runCatching {
                                                        VdsEditorTabRegistry.attach(
                                                            file = File(filePath),
                                                            projectRoot = File(projectPath),
                                                            editor = this@apply,
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        update = { editor ->
                                            // ★ 修复快速切换内容互相覆盖：
                                            //   update 回调执行时 currentFile 可能已经切换到其他文件，
                                            //   不能用 currentFile.absolutePath 注册/覆盖 editorInstances。
                                            //   factory 里已经正确注册了 editorInstances[filePath]，
                                            //   这里只做外观同步，通过反查 editorInstances 获取正确路径。
                                            val editorFilePath = editorInstances.entries
                                                .find { it.value === editor }?.key
                                                ?: return@AndroidView
                                            val editorTargetFile = openedTabs[editorFilePath]?.file
                                                ?: File(editorFilePath)
                                             if (!cursorFrozenForPreview || editorFilePath != currentFile.absolutePath) {
                                                 if (editorFilePath == currentFile.absolutePath && !cursorFrozenForPreview) {
                                                    applyEditorAppearance(editor, editorTargetFile, stableAppearanceSnapshot)
                                                    configureTextActionToolbar(editor, stableTextActionOrder) { selected ->
                                                        searchInitialQuery = selected
                                                        showSearchBar = true
                                                     }
                                                 }
                                             }
                                             editor.visibility = if (textCanBeRevealed) View.VISIBLE else View.INVISIBLE
                                         }
                                     )
                                     } // end key(currentFile.absolutePath)
                                     if (!textCanBeRevealed) {
                                         Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                             CircularProgressIndicator()
                                         }
                                     }
                                     }
                                     }
                                 }
                            }
                        }
                        if (curViewType == FileViewType.TEXT) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .imePadding()
                            ) {
                                Box(modifier = Modifier.graphicsLayer {
                                    compositingStrategy = CompositingStrategy.Offscreen
                                }) {
                                    EditorSearchBar(
                                        visible = showSearchBar && hasRealCurrentFile,
                                        editor = editorInstance,
                                        contentVersion = if (showSearchBar) editorContentVersion else 0,
                                        initialQuery = searchInitialQuery,
                                        onDismiss = { showSearchBar = false; searchInitialQuery = "" }
                                    )
                                }

                                // Xed-Editor 的额外按键行（命令面板 / Tab / Shift / 方向键 + 符号）。
                                // 对应上游 EditorTab.kt:615 的 `if (Settings.show_extra_keys) ExtraKeys(...)`。
                                // 默认关闭，避免与下方 VDS 自带符号栏重复；开启后置于符号栏之上。
                                if (com.rk.settings.Settings.show_extra_keys && !showSearchBar) {
                                    VdsEditorTabRegistry.tabFor(currentFile)?.let { lspTab ->
                                        com.rk.tabs.editor.ExtraKeys(editorTab = lspTab)
                                    }
                                }

                                if (uiShowSymbolBar) Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shadowElevation = if (showSearchBar) 0.dp else 2.dp
                                ) {
                                    AnimatedVisibility(
                                        visible = !showSearchBar,
                                        enter = VdsMotion.fadeEnter + expandVertically(expandFrom = Alignment.Bottom),
                                        exit = VdsMotion.fadeExit + shrinkVertically(shrinkTowards = Alignment.Bottom)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(uiSymbolBarHeight.dp)
                                        ) {
                                            SymbolPanel(
                                                editor = editorInstance,
                                                rawSymbolStr = settingSymbolKeys
                                            )
                                        }
                                    }
                                }
                        }
                    }
                }
                PluginStatusBar(modifier = Modifier.fillMaxWidth())
                PluginContributionBar(
                    placement = PluginContributionPlacement.STATUS_BAR,
                    modifier = Modifier.fillMaxWidth(),
                    contextFlags = pluginContextFlags
                )
            }

        if (showExitConfirmDialog) {
            ExitUnsavedFilesDialog(
                unsavedFiles = refreshUnsavedList(),
                onSave = {
                    scope.launch {
                        if (saveDirtyFiles(showToast = true)) {
                            showExitConfirmDialog = false
                            saveTreeState()
                            onBack()
                        }
                    }
                },
                onDiscard = {
                    // ★ 误触二级保护：开启时不真正丢弃，保留草稿并记录待处理标记，
                    //   回到主页后再让用户二次确认保存或真正放弃
                    if (discardGuardEnabled) {
                        val unsaved = refreshUnsavedList()
                        // 确保最新内容已写入草稿
                        unsaved.forEach { file ->
                            val tabState = openedTabs[file.absolutePath]
                            val latestText = editorInstances[file.absolutePath]?.text?.toString()
                                ?: tabState?.snapshot
                            if (latestText != null) persistDraftSnapshot(file, latestText)
                        }
                        DiscardGuardManager.record(
                            context,
                            projectPath = projectPath,
                            projectName = projectDir.name,
                            filePaths = unsaved.map { it.absolutePath }
                        )
                    }
                    showExitConfirmDialog = false
                    saveTreeState()
                    onBack()
                },
                onDismiss = { showExitConfirmDialog = false }
            )
        }
        if (showJumpLineDialog && hasRealCurrentFile) {
            JumpLineDialog(editor = editorInstance, onDismiss = { showJumpLineDialog = false })
        }
        AnimatedVisibility(
            visible = showPermissionDialog,
            enter = VdsMotion.fadeEnter,
            exit = VdsMotion.fadeExit
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                PermissionSelectionDialog(
                    selectedPermissions = projectConfigDataToBuild?.selectedPermissions.orEmpty(),
                    onApply = { permissions ->
                        updateProjectPermissions(permissions)
                        showPermissionDialog = false
                    },
                    onDismiss = { showPermissionDialog = false }
                )
            }
        }
        AnimatedVisibility(
            visible = showPaletteDialog,
            enter = VdsMotion.fadeEnter,
            exit = VdsMotion.fadeExit,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                SkydovesPaletteDialog(onDismiss = { showPaletteDialog = false })
            }
        }
        AnimatedVisibility(
            visible = showProjectDatabaseDialog && projectType == ProjectType.PHP,
            enter = VdsMotion.fadeEnter,
            exit = VdsMotion.fadeExit,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                ProjectDatabaseScreen(
                    projectDir = projectDir,
                    onDismiss = { showProjectDatabaseDialog = false },
                    onOpenProjectFile = { file ->
                        showProjectDatabaseDialog = false
                        openFile(file)
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = showApiDocs,
            enter = VdsMotion.fadeEnter,
            exit = VdsMotion.fadeExit
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                VdsApiDocsScreen(onBack = { showApiDocs = false })
            }
        }

        AnimatedVisibility(
            visible = showPluginManagerPage,
            enter = VdsMotion.fadeEnter,
            exit = VdsMotion.fadeExit
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                PluginUiScreen(
                    modifier = Modifier.fillMaxSize(),
                    showHeader = true,
                    onBack = { showPluginManagerPage = false },
                    onImportZip = { pluginInstallZipLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                    onImportFolder = { pluginInstallFolderLauncher.launch(null) },
                    onRefresh = { scope.launch { PluginManager.refreshCurrentProject() } }
                )
            }
        }

        if (!showPluginManagerPage && !showApiDocs) {
            PluginFabRow(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp)
            )
        }

        if (showSettingsDialog) {
            Dialog(
                onDismissRequest = { saveEditorSettings(); showSettingsDialog = false },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.96f)
                        .fillMaxHeight(0.94f),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 2.dp
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, top = 18.dp, end = 16.dp, bottom = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "编辑器偏好设置",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )

                            }
                            IconButton(onClick = { saveEditorSettings(); showSettingsDialog = false }) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "关闭",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Spacer(Modifier.height(2.dp))

                            Text(
                                "代码高亮主题",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                val themes = listOf(
                                    Triple("FOLLOW_APP", "跟随应用", "读取应用当前主题"),
                                    Triple("LIGHT", "浅色", "固定浅色主题"),
                                    Triple("DARCULA", "Darcula", "暗黑 IDE 风格")
                                )
                                Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                                    themes.forEachIndexed { index, (key, title, desc) ->
                                        val selected = settingTheme == key
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable { settingTheme = key; AppThemeState.editorTheme = key; saveString("pref_theme", key) },
                                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else Color.Transparent
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                RadioButton(
                                                    selected = selected,
                                                    onClick = { settingTheme = key; AppThemeState.editorTheme = key; saveString("pref_theme", key) }
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        desc,
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        lineHeight = 14.sp
                                                    )
                                                }
                                            }
                                        }
                                        if (index < themes.lastIndex) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                                modifier = Modifier.padding(horizontal = 12.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Text(
                                "字体与缩进",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    PreferenceSlider(
                                        title = "代码字体大小",
                                        valueLabel = "${settingFontSize.toInt()} sp",
                                        value = settingFontSize,
                                        onValueChange = { settingFontSize = it; AppThemeState.editorFontSize = it; saveFloat("pref_font_size", it) },
                                        valueRange = SettingsDefaults.EDITOR_FONT_SIZE_MIN..SettingsDefaults.EDITOR_FONT_SIZE_MAX,
                                        steps = 18,
                                        description = "控制编辑区文字密度与可读性",
                                        modifier = Modifier.padding(horizontal = 0.dp),
                                    )
                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.Code,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Tab 缩进宽度", fontWeight = FontWeight.Medium)
                                            Text("编辑器中一个 Tab 的显示宽度", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                "$settingTabWidth 格",
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    Slider(
                                        value = settingTabWidth.toFloat(),
                                        onValueChange = { settingTabWidth = it.toInt(); AppThemeState.editorTabWidth = it.toInt(); saveInt("pref_tab_width", it.toInt()) },
                                        valueRange = 2f..8f,
                                        steps = 5
                                    )
                                }
                            }

                            Text(
                                "显示",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("自动换行", fontWeight = FontWeight.Medium)
                                            Text("超长行自动折行显示", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = settingWordWrap, onCheckedChange = { settingWordWrap = it; saveBoolean("pref_word_wrap", it) })
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("显示代码行号", fontWeight = FontWeight.Medium)
                                            Text("左侧显示行号标尺", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = settingLineNumbers, onCheckedChange = { settingLineNumbers = it; saveBoolean("pref_line_numbers", it) })
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("高亮当前行", fontWeight = FontWeight.Medium)
                                            Text("高亮显示光标所在代码行", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = settingHighlightCurrentLine, onCheckedChange = { settingHighlightCurrentLine = it; saveBoolean("pref_highlight_line", it) })
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("括号配对高亮", fontWeight = FontWeight.Medium)
                                            Text("光标靠近括号时高亮对应括号", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = settingHighlightBrackets, onCheckedChange = { settingHighlightBrackets = it; saveBoolean("pref_highlight_brackets", it) })
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("固定行号", fontWeight = FontWeight.Medium)
                                            Text("横向滚动时行号保持在左侧", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = settingPinLineNumber, onCheckedChange = { settingPinLineNumber = it; saveBoolean("pref_pin_line_number", it) })
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("双指缩放", fontWeight = FontWeight.Medium)
                                            Text("允许在编辑区用手势调整字号", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = settingPinchZoom, onCheckedChange = { settingPinchZoom = it; saveBoolean("pref_pinch_zoom", it) })
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("粘性选择", fontWeight = FontWeight.Medium)
                                            Text("拖动选择时光标贴近当前文本行", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = settingStickySelection, onCheckedChange = { settingStickySelection = it; saveBoolean("pref_sticky_selection", it) })
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("显示空白字符", fontWeight = FontWeight.Medium)
                                            Text("可视化空格与 Tab 制表符", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = settingShowWhitespace, onCheckedChange = { settingShowWhitespace = it; saveBoolean("pref_show_whitespace", it) })
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("显示标签栏", fontWeight = FontWeight.Medium)
                                            Text("顶部显示已打开文件标签", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = settingEnableTabs, onCheckedChange = { settingEnableTabs = it; saveBoolean("pref_enable_tabs", it) })
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("创建后自动打开", fontWeight = FontWeight.Medium)
                                            Text("新建文件完成后直接进入编辑器", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(
                                            checked = settingAutoOpenAfterCreate,
                                            onCheckedChange = {
                                                settingAutoOpenAfterCreate = it
                                                EditorPreferenceStore.setAutoOpenAfterCreate(context, it)
                                            }
                                        )
                                    }
                                }
                            }

                            Text(
                                "文本操作栏",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("调整选中文本后的工具栏", fontWeight = FontWeight.Medium)
                                            Text("长按并上下拖动可调整顺序", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        TextButton(onClick = {
                                            resetTextActionOrder()
                                            editorInstances.values.forEach { editor ->
                                                configureTextActionToolbar(editor) { selected ->
                                                    searchInitialQuery = selected
                                                    showSearchBar = true
                                                }
                                            }
                                        }) { Text("恢复顺序") }
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("转到定义", fontWeight = FontWeight.Medium)
                                            Text("在选中文本工具栏中显示 LSP 转到定义", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(
                                            checked = Settings.text_action_go_to_definition,
                                            onCheckedChange = { Settings.text_action_go_to_definition = it; editorInstances.values.forEach { editor -> appliedTextActionToolbars.remove(editor) } }
                                        )
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("查找引用", fontWeight = FontWeight.Medium)
                                            Text("在选中文本工具栏中显示 LSP 查找引用", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(
                                            checked = Settings.text_action_find_references,
                                            onCheckedChange = { Settings.text_action_find_references = it; editorInstances.values.forEach { editor -> appliedTextActionToolbars.remove(editor) } }
                                        )
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("代码折叠", fontWeight = FontWeight.Medium)
                                            Text("在编辑器行号区域显示折叠三角按钮", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(
                                            checked = settingFoldingEnabled,
                                            onCheckedChange = { enabled ->
                                                settingFoldingEnabled = enabled
                                                saveBoolean("pref_folding_enabled", enabled)
                                                editorInstances.values.forEach { it.setFoldingEnabled(enabled) }
                                            }
                                        )
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    var dragRemainder by remember { mutableFloatStateOf(0f) }
                                    textActionOrder.forEachIndexed { index, item ->
                                        key(item) {
                                            val dragging = draggingTextAction == item
                                            val reorderThreshold = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.toPx() }
                                            Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .graphicsLayer { alpha = if (dragging) 0.72f else 1f }
                                                .pointerInput(Unit) {
                                                    detectDragGesturesAfterLongPress(
                                                        onDragStart = {
                                                            draggingTextAction = item
                                                            dragRemainder = 0f
                                                        },
                                                        onDragCancel = {
                                                            draggingTextAction = null
                                                            dragRemainder = 0f
                                                        },
                                                        onDragEnd = {
                                                            draggingTextAction = null
                                                            dragRemainder = 0f
                                                            saveTextActionOrder()
                                                            editorInstances.values.forEach { editor ->
                                                                configureTextActionToolbar(editor) { selected ->
                                                                    searchInitialQuery = selected
                                                                    showSearchBar = true
                                                                }
                                                            }
                                                        },
                                                        onDrag = { change, dragAmount ->
                                                            change.consume()
                                                            dragRemainder += dragAmount.y
                                                            val currentIndex = textActionOrder.indexOf(item)
                                                            when {
                                                                dragRemainder > reorderThreshold && currentIndex < textActionOrder.lastIndex -> {
                                                                    textActionOrder.removeAt(currentIndex)
                                                                    textActionOrder.add(currentIndex + 1, item)
                                                                    dragRemainder = 0f
                                                                }
                                                                dragRemainder < -reorderThreshold && currentIndex > 0 -> {
                                                                    textActionOrder.removeAt(currentIndex)
                                                                    textActionOrder.add(currentIndex - 1, item)
                                                                    dragRemainder = 0f
                                                                }
                                                            }
                                                        }
                                                    )
                                                }
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Menu, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Spacer(Modifier.width(12.dp))
                                            Icon(item.icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                                            Spacer(Modifier.width(16.dp))
                                            Text(item.label, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                            if (dragging) Text("拖动中", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                                            Spacer(Modifier.width(12.dp))
                                            Text("${index + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                            if (index < textActionOrder.lastIndex) {
                                                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            Text(
                                "智能功能",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("自动代码补全", fontWeight = FontWeight.Medium)
                                            Text("键入时弹出智能提示", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = settingAutoComplete, onCheckedChange = { settingAutoComplete = it; saveBoolean("pref_auto_complete", it) })
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("忽略大小写匹配", fontWeight = FontWeight.Medium)
                                            Text("搜索与补全提示忽略大小写", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = settingIgnoreCase, onCheckedChange = { settingIgnoreCase = it; saveBoolean("pref_ignore_case", it) })
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("代码高亮", fontWeight = FontWeight.Medium)
                                            Text("针对常见语言启用语法高亮", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = settingCodeHighlight, onCheckedChange = { settingCodeHighlight = it; saveBoolean("pref_code_highlight", it) })
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                }
                            }

                            Text(
                                "文件树",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("记住文件树展开状态", fontWeight = FontWeight.Medium)
                                        Text("下次打开时自动恢复", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = settingRestoreTreeState, onCheckedChange = { settingRestoreTreeState = it; saveBoolean("pref_restore_tree_state", it) })
                                }
                            }

                            Text(
                                "快捷键盘",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        "自定义底部快捷键盘（空格隔开）",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedTextField(
                                        value = settingSymbolKeys,
                                        onValueChange = { settingSymbolKeys = it; saveString("pref_symbol_keys", it) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(104.dp),
                                        maxLines = 4,
                                        textStyle = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }

                            Spacer(Modifier.height(2.dp))

                            Text(
                                "界面外观",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 4.dp)
                            )

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                                    Text(
                                        "顶栏样式",
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 6.dp)
                                    )
                                    listOf(
                                        Triple("default", "默认 (Surface)", "跟随 Material 3 Surface 颜色"),
                                        Triple("filled", "强调色填充", "使用主题 primaryContainer 颜色"),
                                        Triple("transparent", "透明", "顶栏背景完全透明")
                                    ).forEachIndexed { index, (key, title, desc) ->
                                        val selected = uiTopBarStyle == key
                                        Surface(
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                                .clickable { uiTopBarStyle = key; saveString("pref_ui_topbar_style", key) },
                                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else Color.Transparent
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                RadioButton(selected = selected, onClick = { uiTopBarStyle = key; saveString("pref_ui_topbar_style", key) })
                                                Spacer(Modifier.width(8.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                                                    Text(desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                        if (index < 2) HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(horizontal = 10.dp))
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("文件树宽度比例", fontWeight = FontWeight.Medium)
                                            Text("抽屉面板占屏幕宽度的比例", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                            Text("${(uiDrawerWidthFraction * 100).toInt()}%", modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    Slider(value = uiDrawerWidthFraction, onValueChange = { uiDrawerWidthFraction = it; saveFloat("pref_ui_drawer_width", it) }, valueRange = 0.55f..0.92f, steps = 9)
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("文件树字体大小", fontWeight = FontWeight.Medium)
                                            Text("文件/目录名称显示字号", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                            Text("${uiTreeFontSize.toInt()} sp", modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    Slider(value = uiTreeFontSize, onValueChange = { uiTreeFontSize = it; saveFloat("pref_ui_tree_font_size", it) }, valueRange = 10f..18f, steps = 7)
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                                    Text("Tab 栏标签高度", fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 6.dp))
                                    listOf(
                                        Triple("compact", "紧凑 (30dp)", "更多屏幕空间"),
                                        Triple("normal", "正常 (36dp)", "默认高度"),
                                        Triple("large", "宽松 (44dp)", "更易点击")
                                    ).forEachIndexed { index, (key, title, desc) ->
                                        val selected = uiTabBarHeight == key
                                        Surface(
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                                .clickable { uiTabBarHeight = key; saveString("pref_ui_tab_height", key) },
                                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else Color.Transparent
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                RadioButton(selected = selected, onClick = { uiTabBarHeight = key; saveString("pref_ui_tab_height", key) })
                                                Spacer(Modifier.width(8.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                                                    Text(desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                        if (index < 2) HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(horizontal = 10.dp))
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                                    Text("Tab 圆角风格", fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 6.dp))
                                    listOf(
                                        Triple("small", "方形 (4dp)", "更接近 IDE 风格"),
                                        Triple("medium", "圆润 (8dp)", "默认风格"),
                                        Triple("large", "胶囊 (14dp)", "更现代的外观")
                                    ).forEachIndexed { index, (key, title, desc) ->
                                        val selected = uiTabCornerStyle == key
                                        Surface(
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                                .clickable { uiTabCornerStyle = key; saveString("pref_ui_tab_corner", key) },
                                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else Color.Transparent
                                        ) {
                                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                                RadioButton(selected = selected, onClick = { uiTabCornerStyle = key; saveString("pref_ui_tab_corner", key) })
                                                Spacer(Modifier.width(8.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(title, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                                                    Text(desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                        if (index < 2) HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(horizontal = 10.dp))
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    PreferenceSlider(
                                        title = "编辑区水平内边距",
                                        valueLabel = "${uiEditorPadding} dp",
                                        value = uiEditorPadding.toFloat(),
                                        onValueChange = { uiEditorPadding = it.toInt(); saveInt("pref_ui_editor_padding", it.toInt()) },
                                        valueRange = 0f..24f,
                                        steps = 7,
                                        description = "代码区域两侧的留白距离",
                                        modifier = Modifier.padding(horizontal = 0.dp),
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("显示底部符号栏", fontWeight = FontWeight.Medium)
                                            Text("关闭后快捷键盘完全隐藏", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = uiShowSymbolBar, onCheckedChange = { uiShowSymbolBar = it; saveBoolean("pref_ui_show_symbol_bar", it) })
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("自动保存", fontWeight = FontWeight.Medium)
                                            Text("编辑后自动保存文件", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = autoSaveEnabled, onCheckedChange = { autoSaveEnabled = it; saveBoolean("pref_auto_save", it) })
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    PreferenceSlider(
                                        title = "自动保存延迟",
                                        valueLabel = "${autoSaveDelaySec} 秒",
                                        value = autoSaveDelaySec.toFloat(),
                                        onValueChange = { autoSaveDelaySec = it.toInt(); saveInt("pref_auto_save_delay", it.toInt()) },
                                        valueRange = 1f..10f,
                                        steps = 8,
                                        description = "停止输入后多少秒自动保存",
                                        enabled = autoSaveEnabled,
                                    )
                                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), modifier = Modifier.padding(start = 16.dp))
                                    SettingsRow(
                                        title = "保存成功提示",
                                        description = "保存完成时显示短提示",
                                    ) {
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = saveSuccessTipEnabled, onCheckedChange = { saveSuccessTipEnabled = it; saveBoolean("pref_save_success_tip", it) })
                                    }
                                    SettingsRow(
                                        title = "缩进参考线",
                                        description = "显示代码块缩进层级",
                                    ) {
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = indentGuidesEnabled, onCheckedChange = { indentGuidesEnabled = it; saveBoolean("pref_indent_guides", it) })
                                    }
                                    SettingsRow(
                                        title = "Minimap",
                                        description = "在编辑区右侧显示代码缩略图",
                                        showDivider = false,
                                    ) {
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(checked = minimapEnabled, onCheckedChange = { minimapEnabled = it; saveBoolean("pref_minimap", it) })
                                    }
                                }
                            }

                            Spacer(Modifier.height(2.dp))
                        }

                    }
                }
            }
        }

        fileToOperate?.let { file ->
            FileOperationBottomSheet(
                file = file,
                currentFilePath = currentFile.absolutePath,
                isProjectRoot = file.absolutePath == projectDir.absolutePath,
                onDismiss = { fileToOperate = null },
                onRename = { renameTarget ->
                    fileToRename = renameTarget
                    fileToOperate = null
                },
                onMove = { moveTarget ->
                    if (moveTarget.absolutePath == projectDir.absolutePath) {
                        Toast.makeText(context, "根目录不允许移动", Toast.LENGTH_SHORT).show()
                    } else {
                        fileToMove = moveTarget
                    }
                    fileToOperate = null
                },
                onCreateOrImport = { parent -> createParentDir = parent; showCreateDialog = true; fileToOperate = null },
                onShowInfo = { infoTarget -> fileInfoToShow = infoTarget; fileToOperate = null },
                onDelete = { deleteTarget -> fileToDeleteConfirm = deleteTarget; fileToOperate = null },
                onEnterMultiSelect = { triggerFile ->
                    keyboardController?.hide()
                    focusManager.clearFocus(force = true)
                    multiSelectMode = true
                    selectedFilePaths.clear()
                    selectedFilePaths.add(triggerFile.absolutePath)
                    fileToOperate = null
                }
            )
        }

        fileToDeleteConfirm?.let { file ->
            DeleteConfirmDialog(
                file = file,
                onConfirm = {
                    openFileRequestId++
                    scope.launch {
                        val openPaths = openedTabs.keys.toList()
                        val (deleted, deletedPaths, remainingFallback) = withContext(Dispatchers.IO) {
                            val wasDirectory = file.isDirectory
                            val affectedPaths = if (wasDirectory) {
                                openPaths.filter { path ->
                                    path == file.absolutePath ||
                                        path.startsWith("${file.absolutePath}${File.separator}")
                                } + file.absolutePath
                            } else {
                                listOf(file.absolutePath)
                            }
                            val success = file.deleteRecursively()
                            Triple(
                                success,
                                affectedPaths.distinct(),
                                openPaths.asSequence()
                                    .map(::File)
                                    .firstOrNull { candidate -> candidate.exists() && candidate.isFile }
                                    ?: firstBoundedProjectFile(projectDir)
                            )
                        }
                        if (deleted) {
                            val wasCurrentDeleted = deletedPaths.contains(currentFile.absolutePath)
                            deletedPaths.forEach { path ->
                                openedTabs.remove(path)
                                dirtyFiles.remove(path)
                                savedSnapshots.remove(path)
                                savedFileStamps.remove(path)
                                clearDraftSnapshot(File(path))
                                removeHistoryPath(path)
                                releaseEditor(path)
                            }
                            treeExpandedPaths.keys
                                .filter { expandedPath ->
                                    expandedPath == file.absolutePath ||
                                        expandedPath.startsWith("${file.absolutePath}${File.separator}")
                                }
                                .forEach(treeExpandedPaths::remove)
                            if (wasCurrentDeleted) {
                                val fallback = remainingFallback
                                if (fallback == null) {
                                    onBack()
                                } else if (openedTabs.containsKey(fallback.absolutePath)) {
                                    currentFile = fallback
                                    pushHistory(fallback.absolutePath)
                                    if (fileViewTypes[fallback.absolutePath] == FileViewType.TEXT && settingCodeHighlight) {
                                        val fallbackEditor = editorInstances[fallback.absolutePath]
                                        fallbackEditor?.post {
                                            applyLanguageWithChrome(fallbackEditor, fallback, editorDark)
                                        }
                                    }
                                } else {
                                    openFile(fallback)
                                }
                            }
                            treeRefreshKey++
                            Toast.makeText(context, "已删除", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "删除失败", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onDismiss = { fileToDeleteConfirm = null }
            )
        }

        // 多选批量删除确认对话框
        if (showMultiDeleteConfirm && selectedFilePaths.isNotEmpty()) {
            val filesToDelete = remember(selectedFilePaths.toSet()) {
                selectedFilePaths.mapNotNull { path -> File(path).takeIf { it.exists() } }
            }
            MultiDeleteConfirmDialog(
                selectedFiles = filesToDelete,
                onConfirm = {
                    openFileRequestId++
                    scope.launch {
                        val openPaths = openedTabs.keys.toList()
                        val (deleteResult, remainingFallback) = withContext(Dispatchers.IO) {
                            var failed = false
                            val deletedPaths = mutableListOf<String>()
                            val deletedRootPaths = mutableListOf<String>()
                            filesToDelete
                                .sortedBy { it.absolutePath.length }
                                .forEach { file ->
                                    if (!file.exists()) return@forEach
                                    val wasDirectory = file.isDirectory
                                    val affectedPaths = if (wasDirectory) {
                                        openPaths.filter { path ->
                                            path == file.absolutePath || path.startsWith("${file.absolutePath}${File.separator}")
                                        } + file.absolutePath
                                    } else {
                                        listOf(file.absolutePath)
                                    }
                                    if (file.deleteRecursively()) {
                                        deletedPaths.addAll(affectedPaths)
                                        deletedRootPaths.add(file.absolutePath)
                                    } else {
                                        failed = true
                                    }
                                }
                            Triple(failed, deletedPaths.distinct(), deletedRootPaths.distinct()) to
                                (openPaths.asSequence()
                                    .map(::File)
                                    .firstOrNull { candidate -> candidate.exists() && candidate.isFile }
                                    ?: firstBoundedProjectFile(projectDir))
                        }
                        val (anyFailed, allDeletedPaths, deletedRootPaths) = deleteResult
                        val wasCurrentDeleted = allDeletedPaths.contains(currentFile.absolutePath)
                        allDeletedPaths.forEach { path ->
                            openedTabs.remove(path)
                            dirtyFiles.remove(path)
                            savedSnapshots.remove(path)
                            savedFileStamps.remove(path)
                            treeExpandedPaths.remove(path)
                            clearDraftSnapshot(File(path))
                            removeHistoryPath(path)
                            releaseEditor(path)
                        }
                        treeExpandedPaths.keys
                            .filter { expandedPath ->
                                deletedRootPaths.any { deletedRootPath ->
                                    expandedPath == deletedRootPath ||
                                        expandedPath.startsWith("$deletedRootPath${File.separator}")
                                }
                            }
                            .forEach(treeExpandedPaths::remove)
                        if (wasCurrentDeleted) {
                            val fallback = remainingFallback
                            if (fallback == null) {
                                onBack()
                            } else if (openedTabs.containsKey(fallback.absolutePath)) {
                                currentFile = fallback
                                pushHistory(fallback.absolutePath)
                                if (fileViewTypes[fallback.absolutePath] == FileViewType.TEXT && settingCodeHighlight) {
                                    val fallbackEditor = editorInstances[fallback.absolutePath]
                                    fallbackEditor?.post {
                                        applyLanguageWithChrome(fallbackEditor, fallback, editorDark)
                                    }
                                }
                            } else {
                                openFile(fallback)
                            }
                        }
                        treeRefreshKey++
                        multiSelectMode = false
                        selectedFilePaths.clear()
                        showMultiDeleteConfirm = false
                        Toast.makeText(context, if (anyFailed) "部分删除失败" else "已全部删除", Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { showMultiDeleteConfirm = false }
            )
        }

        fileToRename?.let { file ->
            val isRoot = file.absolutePath == projectDir.absolutePath
            RenameDialog(
                initialName = file.name,
                title = if (isRoot) "重命名项目根目录" else "重命名",
                description = if (isRoot) "根目录重命名后将自动返回项目列表，请重新进入项目" else null,
                onConfirm = rename@{ trimmedName ->
                    val canonicalParent = runCatching { file.parentFile?.canonicalFile }.getOrNull()
                        ?: return@rename "无法读取上级目录"
                    val dest = runCatching { File(canonicalParent, trimmedName).canonicalFile }.getOrNull()
                        ?: return@rename "目标路径无效"
                    if (dest.parentFile != canonicalParent ||
                        (!isRoot && !isCanonicalSamePathOrDescendant(dest, canonicalProjectRoot))
                    ) {
                        return@rename "名称不能包含路径分隔符"
                    }
                    if (dest.exists()) {
                        return@rename "同名项已存在"
                    }
                    val success = withContext(Dispatchers.IO) {
                        try { file.renameTo(dest) } catch (_: Exception) { false }
                    }
                    if (!success) return@rename "重命名失败"

                    val oldPath = file.absolutePath
                    val newPath = dest.absolutePath
                    if (isRoot) {
                        persistTabSessionState()
                        saveTreeState()
                        migratePersistedEditorPaths(prefs, projectPath, newPath, oldPath, newPath)
                        SvgModeStore.migrateProjectPath(prefs, projectPath, newPath)
                    }
                    migratePathState(oldPath, newPath)
                    if (isRoot) {
                        saveTreeState()
                        Toast.makeText(context, "已重命名为「$trimmedName」，请重新进入项目", Toast.LENGTH_LONG).show()
                        onBack()
                    } else {
                        treeRefreshKey++
                        Toast.makeText(context, "重命名成功", Toast.LENGTH_SHORT).show()
                    }
                    null
                },
                onDismiss = { fileToRename = null }
            )
        }

        fileInfoToShow?.let { file ->
            FileInfoDialog(file = file, onDismiss = { fileInfoToShow = null })
        }

        fileToMove?.let { file ->
            MoveToDialog(
                fileToMove = file,
                projectRoot = projectDir,
                onDismiss = { fileToMove = null },
                onMove = { destDir ->
                    openFileRequestId++
                    val canonicalDestDir = canonicalProjectDirectory(destDir)
                    val canonicalSource = runCatching { file.canonicalFile }.getOrNull()
                        ?.takeIf { isCanonicalSamePathOrDescendant(it, canonicalProjectRoot) }
                    if (canonicalDestDir == null || canonicalSource == null ||
                        isCanonicalSamePathOrDescendant(canonicalDestDir, canonicalSource)
                    ) {
                        Toast.makeText(context, "目标目录超出项目范围或位于源目录内", Toast.LENGTH_SHORT).show()
                        return@MoveToDialog
                    }
                    val dest = runCatching { File(canonicalDestDir, file.name).canonicalFile }.getOrNull()
                    if (dest == null || dest.parentFile != canonicalDestDir ||
                        !isCanonicalSamePathOrDescendant(dest, canonicalProjectRoot)
                    ) {
                        Toast.makeText(context, "移动目标越过项目边界", Toast.LENGTH_SHORT).show()
                        return@MoveToDialog
                    }
                    if (dest.exists()) {
                        Toast.makeText(context, "目标位置已存在同名文件/文件夹", Toast.LENGTH_SHORT).show()
                        return@MoveToDialog
                    }
                    scope.launch(Dispatchers.IO) {
                        val success = try { file.renameTo(dest) } catch (_: Exception) { false }
                        withContext(Dispatchers.Main) {
                            if (success) {
                                val oldPath = file.absolutePath
                                val newPath = dest.absolutePath
                                migratePathState(oldPath, newPath)
                                revealTreeTarget(canonicalDestDir, dest.absolutePath)
                                fileToMove = null
                                Toast.makeText(context, "已移动到 ${canonicalDestDir.name}", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "移动失败，请检查权限或目标路径", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            )
        }

        if (showCreateDialog) {
            CreateImportDialog(
                targetParent = createParentDir ?: projectDir,
                onDismiss = { showCreateDialog = false; createParentDir = null },
                onCreate = { createName, isDirMode, autoOpen ->
                    val targetParent = canonicalProjectDirectory(createParentDir ?: projectDir)
                    if (createName.isNotBlank() && targetParent != null) {
                        val f = runCatching { File(targetParent, createName).canonicalFile }.getOrNull()
                        val directChild = f != null && f.parentFile == targetParent &&
                            isCanonicalSamePathOrDescendant(f, canonicalProjectRoot)
                        if (!directChild) {
                            Toast.makeText(context, "名称不能包含路径分隔符", Toast.LENGTH_SHORT).show()
                        } else {
                            scope.launch {
                                val success = withContext(Dispatchers.IO) {
                                    if (isDirMode) f!!.mkdirs() else f!!.createNewFile()
                                }
                                if (success) {
                                    UserAuthManager.recordTaskEvent(context, "file_created")
                                    revealTreeTarget(targetParent)
                                    showCreateDialog = false
                                    createParentDir = null
                                    Toast.makeText(context, "创建成功", Toast.LENGTH_SHORT).show()
                                    if (!isDirMode && autoOpen) {
                                        openFile(f!!)
                                    }
                                } else {
                                    Toast.makeText(context, "创建失败", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                },
                onImportFile = { savePendingImportParent(createParentDir ?: projectDir); importFileLauncher.launch(arrayOf("*/*")); showCreateDialog = false; createParentDir = null },
                onImportImage = { savePendingImportParent(createParentDir ?: projectDir); importImageLauncher.launch(arrayOf("image/*")); showCreateDialog = false; createParentDir = null },
                onImportFolder = { savePendingImportParent(createParentDir ?: projectDir); importFolderLauncher.launch(null); showCreateDialog = false; createParentDir = null },
                onImportZip = { savePendingImportParent(createParentDir ?: projectDir); importZipLauncher.launch(arrayOf("*/*")); showCreateDialog = false; createParentDir = null }
            )
        }

        if (showApkBuildScreen && projectConfigDataToBuild != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                ApkBuildScreen(
                    projectDir = projectDir,
                    config = projectConfigDataToBuild!!,
                    onBackClick = { showApkBuildScreen = false }
                )
            }
        }

        // ── 命令系统：命令面板（Ctrl+Shift+P / global.command_palette）──
        CommandPaletteHost()

        // ── LSP / 命令系统：CodeEditorState 驱动的四个对话框 ──
        // 查找结果列表（跳转定义/引用命中多个）、重命名符号、跳转到行、inlay 颜色取色器
        CurrentEditorStateDialogs()

        // ── 命令系统：全项目代码搜索（global.search_code / Ctrl+Shift+F）──
        if (showCodeSearchDialog) {
            CodeSearchDialog(
                projectRoot = FileWrapper(projectDir),
                openPaths = openedTabs.keys.toSet(),
                onDismiss = { showCodeSearchDialog = false },
            )
        }
    }
}
}
