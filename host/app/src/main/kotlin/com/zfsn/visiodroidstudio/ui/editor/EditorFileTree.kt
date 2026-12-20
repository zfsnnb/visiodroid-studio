package com.zfsn.visiodroidstudio.ui.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LocationSearching
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.decode.SvgDecoder
import com.rk.tabs.editor.DiagnosticsRegistry
import com.rk.icons.XedIcon
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import com.zfsn.visiodroidstudio.ui.screens.SettingsDefaults
import io.github.rosemoe.sora.lang.diagnostic.DiagnosticRegion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 每一级缩进的像素宽度（dp）
private val INDENT_PER_LEVEL = 18.dp

// 行高（普通模式）
private val ROW_HEIGHT = 40.dp
// 行高（显示详细信息模式）
private val ROW_HEIGHT_DETAIL = 56.dp

private fun isHiddenInternalPath(file: File): Boolean = when {
    file.name == ".vds" -> !File(file, "database").isDirectory
    file.name.startsWith(".database-staging") || file.name.startsWith(".database-previous") -> true
    else -> file.name.startsWith(".") || file.name == "android-shell-source"
}

private const val TREE_BASELINE_WIDTH_DP = 280
private val CURRENT_FILE_INDICATOR_SLOT_WIDTH = 15.dp
private val MEDIA_FILE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "svg")

internal data class FileTreeSnapshot(
    val version: Int,
    val allDirPaths: List<String>,
    val selectablePaths: List<String>,
    val contentWidthDp: Int,
    val childrenByDirectory: Map<String, List<File>>,
    val metadataByPath: Map<String, FileTreeNodeMetadata>,
    val truncated: Boolean
)

internal data class FileTreeNodeMetadata(
    val isDirectory: Boolean,
    val length: Long,
    val lastModified: Long
)

private fun buildFileTreeSnapshot(
    root: File,
    version: Int,
    foldersFirst: Boolean = true,
    maxNodes: Int = MAX_TREE_COMPOSED_NODES
): FileTreeSnapshot {
    val scan = scanBoundedFileTree(
        root = root,
        maxNodes = maxNodes,
        isHidden = ::isHiddenInternalPath,
        orderChildren = { children -> sortChildren(children, foldersFirst) }
    )
    return buildFileTreeSnapshot(root, version, scan)
}

private fun buildFileTreeSnapshot(
    root: File,
    version: Int,
    scan: BoundedFileTreeScan
): FileTreeSnapshot {
    val metadataByPath = scan.nodes.associate { node ->
        node.file.absolutePath to FileTreeNodeMetadata(
            isDirectory = node.file.isDirectory,
            length = node.file.length(),
            lastModified = node.file.lastModified()
        )
    }
    val allDirPaths = scan.nodes.filter { metadataByPath[it.file.absolutePath]?.isDirectory == true }
        .map { it.file.absolutePath }
    val selectablePaths = scan.nodes.asSequence()
        .map { it.file.absolutePath }
        .filter { it != root.absolutePath }
        .toList()
    val widest = scan.nodes.maxOfOrNull { node ->
        val file = node.file
        8 + node.depth * INDENT_PER_LEVEL.value.toInt() +
            20 + 4 + 16 + 22 + 8 + file.name.length * 8 +
            CURRENT_FILE_INDICATOR_SLOT_WIDTH.value.toInt() + 8
    }?.coerceAtLeast(TREE_BASELINE_WIDTH_DP) ?: TREE_BASELINE_WIDTH_DP
    return FileTreeSnapshot(
        version,
        allDirPaths,
        selectablePaths,
        widest,
        scan.childrenByDirectory,
        metadataByPath,
        scan.truncated
    )
}

private fun mergeFileTreeSnapshot(
    base: FileTreeSnapshot,
    targetedReveal: FileTreeSnapshot?
): FileTreeSnapshot {
    val targeted = targetedReveal ?: return base
    val mergedChildren = (base.childrenByDirectory.keys + targeted.childrenByDirectory.keys).associateWith { path ->
        (base.childrenByDirectory[path].orEmpty() + targeted.childrenByDirectory[path].orEmpty())
            .distinctBy { it.absolutePath }
    }
    return base.copy(
        allDirPaths = (base.allDirPaths + targeted.allDirPaths).distinct(),
        selectablePaths = (base.selectablePaths + targeted.selectablePaths).distinct(),
        contentWidthDp = maxOf(base.contentWidthDp, targeted.contentWidthDp),
        childrenByDirectory = mergedChildren,
        metadataByPath = base.metadataByPath + targeted.metadataByPath,
        truncated = base.truncated || targeted.truncated
    )
}

fun collectSelectableFilePaths(root: File): List<String> {
    return buildFileTreeSnapshot(root, version = 0).selectablePaths
}

fun expandAll(root: File, expandedPaths: SnapshotStateMap<String, Boolean>) {
    val allDirPaths = buildFileTreeSnapshot(root, version = 0).allDirPaths
    Snapshot.withMutableSnapshot {
        allDirPaths.forEach { expandedPaths[it] = true }
    }
}

fun collapseAll(root: File, expandedPaths: SnapshotStateMap<String, Boolean>) {
    val allDirPaths = buildFileTreeSnapshot(root, version = 0).allDirPaths
    Snapshot.withMutableSnapshot {
        allDirPaths.forEach { expandedPaths[it] = false }
    }
}

fun collectAllDirPaths(root: File): List<String> {
    return buildFileTreeSnapshot(root, version = 0).allDirPaths
}


/** 修改时间格式化 */
private fun formatModifiedTime(lastModified: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - lastModified
    return when {
        diff < 60_000 -> "刚刚"
        diff < 3600_000 -> "${diff / 60_000}分钟前"
        diff < 86400_000 -> "${diff / 3600_000}小时前"
        diff < 86400_000 * 7 -> "${diff / 86400_000}天前"
        else -> SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(lastModified))
    }
}

// ── LSP 诊断角标 ───────────────────────────────────────────────────────────
// 对应 Xed-Editor `core/main/.../utils/Utils.kt` 的 getUnderlineColor() 与
// Modifier.drawErrorUnderline()：在文件树节点的文件名下画波浪线，
// 颜色按 DiagnosticRegion.severity 区分（1=Typo 绿、2=Warning 黄、3=Error 红）。

/**
 * 取该文件的诊断波浪线颜色，无诊断返回 null。
 *
 * 上游从 `currentTheme` 的 `EditorColorScheme.PROBLEM_*` 取色；
 * VDS 没有可编辑的编辑器配色表，改用 Material 主题的语义色，
 * 并沿用上游的兜底色值作为 Typo / Warning 的基准。
 */
@Composable
private fun diagnosticUnderlineColor(path: String): Color? =
    when (DiagnosticsRegistry.severityOf(path)) {
        DiagnosticRegion.SEVERITY_TYPO.toInt() -> Color(0x6600FF11)
        DiagnosticRegion.SEVERITY_WARNING.toInt() -> Color(0xAAFFF100)
        DiagnosticRegion.SEVERITY_ERROR.toInt() -> MaterialTheme.colorScheme.error
        else -> null
    }

/** 原封搬迁自上游 `Modifier.drawErrorUnderline()`。 */
private fun Modifier.drawErrorUnderline(errorColor: Color): Modifier = drawBehind {
    val strokeWidth = 4f
    val waveOffset = 5f
    val waveHeight = 6f
    val waveLength = 20f

    val path = Path()
    var x = 0f
    val y = size.height + waveOffset - strokeWidth
    var up = true

    path.moveTo(0f, y)

    while (x < size.width) {
        val remaining = size.width - x
        val segment = minOf(waveLength / 2, remaining)

        val controlX = x + segment / 2
        val endX = x + segment

        val controlY = if (up) y - waveHeight else y + waveHeight

        path.quadraticTo(controlX, controlY, endX, y)

        up = !up
        x = endX
    }

    drawPath(path = path, color = errorColor, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
}

@Composable
private fun MediaFileThumbnail(
    file: File,
    metadata: FileTreeNodeMetadata,
    modifier: Modifier = Modifier
) {
    val ext = file.extension.lowercase(Locale.getDefault())
    val thumbnailSizePx = with(LocalDensity.current) { 22.dp.roundToPx() }
    val cacheKey = remember(file.absolutePath, metadata.lastModified, metadata.length) {
        "${file.absolutePath}:${metadata.lastModified}:${metadata.length}:22"
    }
    val mediaModifier = modifier
        .size(22.dp)
        .clip(RoundedCornerShape(4.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
    when (ext) {
        "png", "jpg", "jpeg", "webp", "gif", "bmp" -> {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(file)
                    .size(thumbnailSizePx)
                    .memoryCacheKey(cacheKey)
                    .diskCacheKey(cacheKey)
                    .crossfade(false)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = mediaModifier
            )
        }
        "svg" -> SvgThumbnail(file, cacheKey, thumbnailSizePx, mediaModifier)
        else -> FileIconFallback(file, isDirectory = false, modifier = Modifier.size(22.dp))
    }
}

private fun isMediaFile(file: File, isDirectory: Boolean): Boolean =
    !isDirectory && file.extension.lowercase(Locale.getDefault()) in MEDIA_FILE_EXTENSIONS

@Composable
private fun SvgThumbnail(file: File, cacheKey: String, thumbnailSizePx: Int, modifier: Modifier = Modifier) {
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current)
            .data(file)
            .decoderFactory(SvgDecoder.Factory())
            .size(thumbnailSizePx)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .crossfade(false)
            .build(),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier,
    )
}

@Composable
private fun FileIconFallback(file: File, isDirectory: Boolean, modifier: Modifier = Modifier) {
    val (icon, iconTint) = getResolvedFileIcon(file)
    XedIcon(icon = icon, contentDescription = null, modifier = modifier, tint = iconTint)
}

/**
 * 对子文件列表应用排序规则：文件夹置顶，按名称排序
 */
private fun sortChildren(
    children: List<File>,
    foldersFirst: Boolean
): List<File> {
    val comparator: Comparator<File> = compareBy { it.name.lowercase() }
    return if (foldersFirst) {
        val dirs = children.filter { it.isDirectory }.sortedWith(comparator)
        val files = children.filter { !it.isDirectory }.sortedWith(comparator)
        dirs + files
    } else {
        children.sortedWith(comparator)
    }
}

private sealed interface TreeChildrenState {
    object Loading : TreeChildrenState
    data class Loaded(val children: List<File>) : TreeChildrenState
}

// ── 缩进参考线 Canvas ───────────────────────────────────────────────────────
@Composable
private fun IndentGuideCanvas(
    level: Int,
    isLastChild: Boolean,
    ancestorIsLastChild: List<Boolean>,
    guideColor: Color,
    modifier: Modifier = Modifier
) {
    if (level <= 0) {
        Box(modifier = modifier)
        return
    }
    Canvas(modifier = modifier) {
        val indentPx = INDENT_PER_LEVEL.toPx()
        val baseOffsetX = 8.dp.toPx()
        val guideRelX = 9.dp.toPx()
        val strokeWidth = 1.2.dp.toPx()
        val dashPathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f), 0f)
        val midY = size.height / 2f

        for (i in 1..level) {
            val x = baseOffsetX + (i - 1) * indentPx + guideRelX
            when {
                i < level -> {
                    val ancestorLast = ancestorIsLastChild.getOrElse(i - 1) { false }
                    if (!ancestorLast) {
                        drawLine(
                            color = guideColor,
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = strokeWidth,
                            pathEffect = dashPathEffect
                        )
                    }
                }
                else -> {
                    drawLine(
                        color = guideColor,
                        start = Offset(x, 0f),
                        end = Offset(x, if (isLastChild) midY else size.height),
                        strokeWidth = strokeWidth,
                        pathEffect = dashPathEffect
                    )
                    val hEnd = x + indentPx * 0.5f
                    drawLine(
                        color = guideColor,
                        start = Offset(x, midY),
                        end = Offset(hEnd, midY),
                        strokeWidth = strokeWidth
                    )
                }
            }
        }
    }
}

// ── 单个文件树节点 ──────────────────────────────────────────────────────────
@Composable
internal fun FileTreeItem(
    file: File,
    level: Int,
    currentFilePath: String,
    expandedPaths: SnapshotStateMap<String, Boolean>,
    treeSnapshot: FileTreeSnapshot?,
    onFileClick: (File) -> Unit,
    onFileLongClick: (File) -> Unit,
    isLastSibling: Boolean = false,
    ancestorIsLastChild: List<Boolean> = emptyList(),
    // 树设置
    showDetail: Boolean = false,
    showGuide: Boolean = true,
    alwaysSelectOpen: Boolean = false,
    compactFolders: Boolean = true,
    loadAnimation: Boolean = true,
    // 多选模式
    multiSelectMode: Boolean = false,
    selectedPaths: Set<String> = emptySet(),
    onToggleSelect: ((File) -> Unit)? = null
) {
    val metadata = treeSnapshot?.metadataByPath?.get(file.absolutePath)
        ?: FileTreeNodeMetadata(isDirectory = level == 0, length = 0L, lastModified = 0L)
    val isDirectory = metadata.isDirectory

    val childrenState: TreeChildrenState = treeSnapshot?.let { snapshot ->
        TreeChildrenState.Loaded(snapshot.childrenByDirectory[file.absolutePath].orEmpty())
    } ?: TreeChildrenState.Loading
    val children = when (val state = childrenState) {
        TreeChildrenState.Loading -> emptyList()
        is TreeChildrenState.Loaded -> state.children
    }

    // 紧凑文件夹：当目录只有一个子目录时，合并显示为 "parent/child" 路径名
    var compactTarget: File? = null
    var displayName = file.name
    if (compactFolders && isDirectory && children.size == 1) {
        var current = file
        val nameParts = mutableListOf(file.name)
        var currentChildren = children
        while (currentChildren.size == 1 && currentChildren[0].isDirectory) {
            val subDir = currentChildren[0]
            current = subDir
            nameParts.add(subDir.name)
            currentChildren = treeSnapshot?.childrenByDirectory?.get(subDir.absolutePath).orEmpty()
        }
        if (nameParts.size > 1) {
            displayName = nameParts.joinToString("/")
            compactTarget = current
        }
    }

    // 紧凑模式下展开路径使用 compactTarget
    val expandPath = (compactTarget ?: file).absolutePath
    val isCompactExpanded = expandedPaths[expandPath] ?: (level == 0)
    val isExpanded = isCompactExpanded

    val isCurrentFile = !isDirectory && file.absolutePath == currentFilePath
    // alwaysSelectOpen：当前打开文件时，该节点高亮（即便不是当前 currentFile 也跟随）
    val highlightAsCurrentFile = isCurrentFile ||
        (alwaysSelectOpen && !isDirectory && file.absolutePath == currentFilePath)
    val isSelected = selectedPaths.contains(file.absolutePath)
    val primaryColor = MaterialTheme.colorScheme.primary
    val guideColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val rowHeight = if (showDetail && !isDirectory) ROW_HEIGHT_DETAIL else ROW_HEIGHT

    val visuallyLast = isLastSibling &&
        (!isDirectory || !isExpanded || children.isEmpty())

    // 详细信息
    val detailText = if (showDetail && !isDirectory) {
        "${formatFileSize(metadata.length)}  ${formatModifiedTime(metadata.lastModified)}"
    } else null

    // LSP 诊断波浪线颜色（仅文件节点，目录不标）
    val diagnosticUnderline = if (isDirectory) null else diagnosticUnderlineColor(file.absolutePath)

    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight)
                .then(
                    if (multiSelectMode && isSelected)
                        Modifier.background(primaryColor.copy(alpha = 0.08f))
                    else Modifier
                )
                .pointerInput(file.absolutePath, multiSelectMode) {
                    detectTapGestures(
                        onTap = {
                            if (multiSelectMode) {
                                if (isDirectory) {
                                    val current = expandedPaths[expandPath] ?: (level == 0)
                                    Snapshot.withMutableSnapshot { expandedPaths[expandPath] = !current }
                                } else {
                                    onToggleSelect?.invoke(file)
                                }
                            } else {
                                if (isDirectory) {
                                    val current = expandedPaths[expandPath] ?: (level == 0)
                                    Snapshot.withMutableSnapshot { expandedPaths[expandPath] = !current }
                                } else {
                                    onFileClick(file)
                                }
                            }
                        },
                        onLongPress = {
                            if (multiSelectMode) {
                                if (level > 0) onToggleSelect?.invoke(file)
                            } else {
                                onFileLongClick(file)
                            }
                        }
                    )
                }
        ) {
            // 缩进参考线（可根据 showGuide 开关控制）
            if (showGuide) {
                IndentGuideCanvas(
                    level = level,
                    isLastChild = visuallyLast,
                    ancestorIsLastChild = ancestorIsLastChild,
                    guideColor = guideColor,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = (8 + level * INDENT_PER_LEVEL.value).dp,
                        end = 8.dp,
                        top = 2.dp,
                        bottom = 2.dp
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (multiSelectMode) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                        contentDescription = null,
                        modifier = Modifier
                            .size(20.dp)
                            .clickable(enabled = level > 0) { onToggleSelect?.invoke(file) },
                        tint = if (isSelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier
                            .size(20.dp)
                            .alpha(if (isDirectory) 1f else 0f),
                        tint = primaryColor
                    )
                }

                Spacer(Modifier.width(4.dp))

                Surface(
                    color = if (highlightAsCurrentFile && !multiSelectMode)
                        primaryColor.copy(alpha = 0.12f) else Color.Transparent,
                    border = if (highlightAsCurrentFile && !multiSelectMode)
                        BorderStroke(1.5.dp, primaryColor.copy(alpha = 0.75f)) else null,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.wrapContentSize()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isMediaFile(file, isDirectory)) {
                            MediaFileThumbnail(file, metadata, modifier = Modifier.size(22.dp))
                        } else {
                            FileIconFallback(file, isDirectory, Modifier.size(22.dp))
                        }

                        Spacer(Modifier.width(8.dp))

                        Column {
                            Text(
                                text = displayName,
                                fontSize = 14.sp,
                                fontWeight = when {
                                    highlightAsCurrentFile -> FontWeight.SemiBold
                                    isDirectory -> FontWeight.Medium
                                    else -> FontWeight.Normal
                                },
                                color = when {
                                    isSelected && multiSelectMode -> primaryColor
                                    highlightAsCurrentFile -> primaryColor
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Clip,
                                // ── LSP 诊断：文件名下画波浪线，与上游 getUnderlineColor() 一致 ──
                                modifier = diagnosticUnderline?.let { Modifier.drawErrorUnderline(it) } ?: Modifier
                            )
                            detailText?.let { detail ->
                                Text(
                                    text = detail,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(CURRENT_FILE_INDICATOR_SLOT_WIDTH)
                                .height(7.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            if (highlightAsCurrentFile && !multiSelectMode) {
                                Box(
                                    Modifier
                                        .size(7.dp)
                                        .background(primaryColor, RoundedCornerShape(50))
                                )
                            }
                        }
                    }
                }
            }
        }

        // 子节点展开区域
        val effectiveChildren = if (compactTarget != null) {
            treeSnapshot?.childrenByDirectory?.get(compactTarget!!.absolutePath).orEmpty()
        } else {
            children
        }
        AnimatedVisibility(
            visible = isDirectory && isExpanded,
            enter = if (loadAnimation) fadeIn(tween(160)) + expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessLow
                ),
                expandFrom = Alignment.Top
            ) else EnterTransition.None,
            exit = if (loadAnimation) fadeOut(tween(100)) + shrinkVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                shrinkTowards = Alignment.Top
            ) else ExitTransition.None
        ) {
            Column {
                if (childrenState is TreeChildrenState.Loading) {
                    Spacer(Modifier.height(1.dp))
                } else if (effectiveChildren.isEmpty()) {
                    Text(
                        text = "暂无文件",
                        color = Color.Gray,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(
                            start = (level * INDENT_PER_LEVEL.value + 50).dp,
                            top = 4.dp,
                            bottom = 8.dp
                        )
                    )
                } else {
                    val childAncestorInfo = ancestorIsLastChild + isLastSibling

                    effectiveChildren.forEachIndexed { index, child ->
                        key(child.absolutePath) {
                            FileTreeItem(
                                    file = child,
                                    level = level + 1,
                                    currentFilePath = currentFilePath,
                                    expandedPaths = expandedPaths,
                                    treeSnapshot = treeSnapshot,
                                    onFileClick = onFileClick,
                                    onFileLongClick = onFileLongClick,
                                    isLastSibling = index == effectiveChildren.lastIndex,
                                    ancestorIsLastChild = childAncestorInfo,
                                    showDetail = showDetail,
                                    showGuide = showGuide,
                                    alwaysSelectOpen = alwaysSelectOpen,
                                    compactFolders = compactFolders,
                                    loadAnimation = loadAnimation,
                                    multiSelectMode = multiSelectMode,
                                    selectedPaths = selectedPaths,
                                    onToggleSelect = onToggleSelect
                                )
                        }
                    }
                }
            }
        }
    }
}

// ── 文件树设置底部弹出面板 ─────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FileTreeSettingsSheet(
    foldersFirst: Boolean,
    onFoldersFirstChange: (Boolean) -> Unit,
    showDetail: Boolean,
    onShowDetailChange: (Boolean) -> Unit,
    showGuide: Boolean,
    onShowGuideChange: (Boolean) -> Unit,
    alwaysSelectOpen: Boolean,
    onAlwaysSelectOpenChange: (Boolean) -> Unit,
    cacheEnabled: Boolean,
    onCacheEnabledChange: (Boolean) -> Unit,
    compactFolders: Boolean,
    onCompactFoldersChange: (Boolean) -> Unit,
    loadAnimation: Boolean,
    onLoadAnimationChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { androidx.compose.material3.BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                tonalElevation = 0.dp
            ) {
                Column {
                    listOf(
                        Triple("文件夹置顶", foldersFirst, onFoldersFirstChange),
                        Triple("显示详细信息", showDetail, onShowDetailChange),
                        Triple("显示缩进参考线", showGuide, onShowGuideChange),
                        Triple("始终选中打开的文件", alwaysSelectOpen, onAlwaysSelectOpenChange),
                        Triple("文件树缓存", cacheEnabled, onCacheEnabledChange),
                        Triple("紧凑文件夹", compactFolders, onCompactFoldersChange),
                        Triple("加载动画", loadAnimation, onLoadAnimationChange),
                    ).forEachIndexed { index, (label, checked, onChange) ->
                        @Suppress("UNCHECKED_CAST")
                        val onChangeTyped = onChange as (Boolean) -> Unit
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onChangeTyped(!checked) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = label,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(
                                checked = checked,
                                onCheckedChange = onChangeTyped,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                        if (index < 6) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                thickness = 0.5.dp
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

// ── 多选批量删除确认对话框 ─────────────────────────────────────────────────
@Composable
fun MultiDeleteConfirmDialog(
    selectedFiles: List<File>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val fileCount = selectedFiles.count { !it.isDirectory }
    val dirCount = selectedFiles.count { it.isDirectory }
    val summary = buildString {
        if (fileCount > 0) append("${fileCount} 个文件")
        if (fileCount > 0 && dirCount > 0) append("和 ")
        if (dirCount > 0) append("${dirCount} 个目录")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
        title = {
            Text(
                "批量删除确认",
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "即将永久删除 $summary，目录将连同其全部内容一起删除，此操作不可撤销！",
                    fontSize = 14.sp
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        selectedFiles.take(8).forEach { f ->
                            Text(
                                text = "• ${f.name}${if (f.isDirectory) "/" else ""}",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (selectedFiles.size > 8) {
                            Text(
                                text = "…还有 ${selectedFiles.size - 8} 项",
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("确认全部删除")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

// ── 主文件树面板 ────────────────────────────────────────────────────────────
@Composable
fun FileTreePanel(
    rootFile: File,
    currentFilePath: String,
    treeRefreshKey: Int,
    revealTrigger: Int,
    revealTargetPath: String? = null,
    onRevealConsumed: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    expandedPaths: SnapshotStateMap<String, Boolean>? = null,
    // 侧边栏宽度（由 EditorScreen 持久化）
    drawerWidthFraction: Float = 0.78f,
    onDrawerWidthChange: ((Float) -> Unit)? = null,
    // 文件树设置（去掉 sortMode）
    treeFoldersFirst: Boolean = true,
    onTreeFoldersFirstChange: ((Boolean) -> Unit)? = null,
    treeShowDetail: Boolean = false,
    onTreeShowDetailChange: ((Boolean) -> Unit)? = null,
    treeShowGuide: Boolean = true,
    onTreeShowGuideChange: ((Boolean) -> Unit)? = null,
    treeAlwaysSelectOpen: Boolean = false,
    onTreeAlwaysSelectOpenChange: ((Boolean) -> Unit)? = null,
    treeCacheEnabled: Boolean = true,
    onTreeCacheEnabledChange: ((Boolean) -> Unit)? = null,
    treeCompactFolders: Boolean = SettingsDefaults.TREE_COMPACT_FOLDERS,
    onTreeCompactFoldersChange: ((Boolean) -> Unit)? = null,
    treeLoadAnimation: Boolean = SettingsDefaults.TREE_LOAD_ANIMATION,
    onTreeLoadAnimationChange: ((Boolean) -> Unit)? = null,
    // 操作回调
    onCreateNew: (() -> Unit)? = null,
    onLocateCurrentFile: (() -> Unit)? = null,
    onExitProject: (() -> Unit)? = null,
    onFileClick: (File) -> Unit,
    onFileLongClick: (File) -> Unit,
    // 多选模式
    multiSelectMode: Boolean = false,
    selectedPaths: Set<String> = emptySet(),
    onToggleSelect: ((File) -> Unit)? = null,
    onExitMultiSelect: (() -> Unit)? = null,
    onDeleteSelected: (() -> Unit)? = null,
    onShareSelected: (() -> Unit)? = null,
    isSharingSelected: Boolean = false,
    onSelectAll: ((List<String>) -> Unit)? = null
) {
    @Suppress("NAME_SHADOWING")
    val expandedPaths = expandedPaths ?: remember { mutableStateMapOf<String, Boolean>() }

    var showTreeSettings by remember { mutableStateOf(false) }
    val treeScope = rememberCoroutineScope()

    val latestTreeRefreshKey by rememberUpdatedState(treeRefreshKey)
    val treeCache = remember { mutableMapOf<String, FileTreeSnapshot>() }
    val cacheKey = "${rootFile.absolutePath}:$treeFoldersFirst"
    val baseTreeSnapshot by produceState<FileTreeSnapshot?>(
        initialValue = if (treeCacheEnabled) treeCache[cacheKey] else null,
        rootFile.absolutePath,
        treeRefreshKey,
        treeFoldersFirst
    ) {
        if (treeCacheEnabled && treeCache[cacheKey] != null) {
            value = treeCache[cacheKey]
        }
        val snapshot = withContext(Dispatchers.IO) {
            buildFileTreeSnapshot(rootFile, treeRefreshKey, treeFoldersFirst)
        }
        if (shouldPublishFileTreeSnapshot(snapshot.version, latestTreeRefreshKey)) {
            value = snapshot
            if (treeCacheEnabled) treeCache[cacheKey] = snapshot
        }
    }
    var targetedReveal by remember(rootFile.absolutePath, treeRefreshKey, treeFoldersFirst) {
        mutableStateOf<FileTreeSnapshot?>(null)
    }
    val treeSnapshot = baseTreeSnapshot?.let { mergeFileTreeSnapshot(it, targetedReveal) }
    val allDirPaths = treeSnapshot?.allDirPaths.orEmpty()
    val selectablePaths = treeSnapshot?.selectablePaths.orEmpty()
    val treeContentWidthDp = treeSnapshot?.contentWidthDp ?: TREE_BASELINE_WIDTH_DP
    LaunchedEffect(revealTrigger, revealTargetPath, treeSnapshot) {
        val snapshot = treeSnapshot ?: return@LaunchedEffect
        if (revealTrigger <= 0) return@LaunchedEffect
        val targetPath = revealTargetPath ?: return@LaunchedEffect
        var revealTargetedSnapshot = targetedReveal
        if (targetPath != rootFile.absolutePath && targetPath !in snapshot.metadataByPath) {
            val directedSnapshot = withContext(Dispatchers.IO) {
                val scan = scanBoundedPathToTarget(
                    root = rootFile,
                    target = File(targetPath),
                    maxNodes = minOf(MAX_TREE_COMPOSED_NODES, MAX_TREE_SCAN_DEPTH + 2),
                    isHidden = ::isHiddenInternalPath
                )
                buildFileTreeSnapshot(rootFile, treeRefreshKey, scan)
            }
            if (directedSnapshot.metadataByPath.containsKey(targetPath)) {
                targetedReveal = directedSnapshot
                revealTargetedSnapshot = directedSnapshot
            }
        }
        val revealSnapshot = mergeFileTreeSnapshot(snapshot, revealTargetedSnapshot)
        Snapshot.withMutableSnapshot {
            revealSnapshot.allDirPaths.forEach { path ->
                if (isSamePathOrDescendant(targetPath, path)) expandedPaths[path] = true
            }
        }
        onRevealConsumed?.invoke(targetPath)
    }
    val isAllExpanded by remember(allDirPaths, rootFile.absolutePath) {
        derivedStateOf {
            allDirPaths.isNotEmpty() && allDirPaths.all { path ->
                expandedPaths[path] ?: (path == rootFile.absolutePath)
            }
        }
    }
    val hasAnyExpanded by remember(allDirPaths, rootFile.absolutePath) {
        derivedStateOf {
            allDirPaths.any { path ->
                expandedPaths[path] ?: (path == rootFile.absolutePath)
            }
        }
    }

    val disabledTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    val primaryColor = MaterialTheme.colorScheme.primary
    val horizontalScrollState = rememberScrollState()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val listHeight = (maxHeight - 124.dp).coerceAtLeast(0.dp)
        val availableTreeWidth = maxWidth

        Column(modifier = Modifier.fillMaxSize()) {

            // ── 顶部工具栏 ──────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 左侧：多选时显示关闭+计数，普通时留空
                AnimatedContent(
                    targetState = multiSelectMode,
                    transitionSpec = { VdsMotion.fadeContent },
                    label = "toolbar_left"
                ) { inMultiSelect ->
                    if (inMultiSelect) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { onExitMultiSelect?.invoke() }) {
                                Icon(Icons.Default.Close, contentDescription = "退出多选", tint = primaryColor)
                            }
                            Text(
                                text = "已选 ${selectedPaths.size} 项",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryColor
                            )
                        }
                    } else {
                    }
                }

                // 右侧图标组
                AnimatedContent(
                    targetState = multiSelectMode,
                    transitionSpec = { VdsMotion.fadeContent },
                    label = "toolbar_right"
                ) { inMultiSelect ->
                    if (inMultiSelect) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // 全选 / 取消全选
                            IconButton(
                                onClick = { onSelectAll?.invoke(selectablePaths) },
                                enabled = selectablePaths.isNotEmpty()
                            ) {
                                val isAllSelected = selectablePaths.isNotEmpty() &&
                                    selectedPaths.containsAll(selectablePaths)
                                Icon(
                                    imageVector = if (isAllSelected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                    contentDescription = if (isAllSelected) "取消全选" else "全选",
                                    tint = if (selectablePaths.isNotEmpty()) primaryColor else disabledTint
                                )
                            }
                            IconButton(
                                onClick = { onShareSelected?.invoke() },
                                enabled = selectedPaths.isNotEmpty() && !isSharingSelected
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = "分享选中项",
                                    tint = if (selectedPaths.isNotEmpty() && !isSharingSelected) primaryColor else disabledTint
                                )
                            }
                            // 删除选中
                            IconButton(
                                onClick = { onDeleteSelected?.invoke() },
                                enabled = selectedPaths.isNotEmpty()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteForever,
                                    contentDescription = "删除选中",
                                    tint = if (selectedPaths.isNotEmpty()) MaterialTheme.colorScheme.error else disabledTint
                                )
                            }
                        }
                    } else {
                        // 普通模式：设置在第一个，加号在最后
                        Row(
                            modifier = Modifier.fillMaxWidth(), // 🌟 撑满整个宽度
                            horizontalArrangement = Arrangement.SpaceEvenly, // 🌟 均匀分布每个图标
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { showTreeSettings = true }) {
                                Icon(imageVector = Icons.Default.Settings, contentDescription = "文件树设置", tint = primaryColor)
                            }
                            if (onLocateCurrentFile != null) {
                                IconButton(onClick = onLocateCurrentFile) {
                                    Icon(imageVector = Icons.Default.LocationSearching, contentDescription = "一键定位", tint = primaryColor)
                                }
                            }
                            IconButton(
                                onClick = {
                                    treeScope.launch(Dispatchers.Default) {
                                        val paths = allDirPaths.toList()
                                        Snapshot.withMutableSnapshot {
                                            paths.forEach { expandedPaths[it] = false }
                                        }
                                    }
                                },
                                enabled = hasAnyExpanded
                            ) {
                                Icon(
                                    imageVector = Icons.Default.UnfoldLess,
                                    contentDescription = "一键收缩",
                                    tint = if (hasAnyExpanded) primaryColor else disabledTint
                                )
                            }
                            IconButton(
                                onClick = {
                                    treeScope.launch(Dispatchers.Default) {
                                        val paths = allDirPaths.toList()
                                        Snapshot.withMutableSnapshot {
                                            paths.forEach { expandedPaths[it] = true }
                                        }
                                    }
                                },
                                enabled = !isAllExpanded
                            ) {
                                Icon(
                                    imageVector = Icons.Default.UnfoldMore,
                                    contentDescription = "一键展开",
                                    tint = if (!isAllExpanded) primaryColor else disabledTint
                                )
                            }
                            if (onCreateNew != null) {
                                IconButton(onClick = onCreateNew) {
                                    Icon(imageVector = Icons.Default.AddBox, contentDescription = "新建", tint = primaryColor)
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            // ── 文件树主体 ──────────────────────────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(listHeight)
                    .horizontalScroll(horizontalScrollState)
            ) {
                val effectiveTreeWidth: Dp = maxOf(availableTreeWidth, treeContentWidthDp.dp)
                LazyColumn(
                    modifier = Modifier.width(effectiveTreeWidth).height(listHeight)
                ) {
                        item {
                            FileTreeItem(
                                file = rootFile,
                                level = 0,
                                currentFilePath = currentFilePath,
                                expandedPaths = expandedPaths,
                                treeSnapshot = treeSnapshot,
                                onFileClick = onFileClick,
                                onFileLongClick = onFileLongClick,
                                isLastSibling = true,
                                ancestorIsLastChild = emptyList(),
                                showDetail = treeShowDetail,
                                showGuide = treeShowGuide,
                                alwaysSelectOpen = treeAlwaysSelectOpen,
                                compactFolders = treeCompactFolders,
                                loadAnimation = treeLoadAnimation,
                                multiSelectMode = multiSelectMode,
                                selectedPaths = selectedPaths,
                                onToggleSelect = onToggleSelect
                            )
                        }
                        if (treeSnapshot?.truncated == true) {
                            item {
                                Text(
                                    text = "文件过多，仅显示前 $MAX_TREE_COMPOSED_NODES 项",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }
                }
                if (treeSnapshot == null) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)

            ListItem(
                headlineContent = {
                    Text(
                        text = "退出项目",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.error
                    )
                },
                leadingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                        contentDescription = "退出",
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                modifier = Modifier.fillMaxWidth().clickable { onExitProject?.invoke() }
            )
        }
    }

    // 文件树设置面板
    if (showTreeSettings) {
        FileTreeSettingsSheet(
            foldersFirst = treeFoldersFirst,
            onFoldersFirstChange = { onTreeFoldersFirstChange?.invoke(it) },
            showDetail = treeShowDetail,
            onShowDetailChange = { onTreeShowDetailChange?.invoke(it) },
            showGuide = treeShowGuide,
            onShowGuideChange = { onTreeShowGuideChange?.invoke(it) },
            alwaysSelectOpen = treeAlwaysSelectOpen,
            onAlwaysSelectOpenChange = { onTreeAlwaysSelectOpenChange?.invoke(it) },
            cacheEnabled = treeCacheEnabled,
            onCacheEnabledChange = { onTreeCacheEnabledChange?.invoke(it) },
            compactFolders = treeCompactFolders,
            onCompactFoldersChange = { onTreeCompactFoldersChange?.invoke(it) },
            loadAnimation = treeLoadAnimation,
            onLoadAnimationChange = { onTreeLoadAnimationChange?.invoke(it) },
            onDismiss = { showTreeSettings = false }
        )
    }
}
