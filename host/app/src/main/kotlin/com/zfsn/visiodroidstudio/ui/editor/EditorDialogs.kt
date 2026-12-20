package com.zfsn.visiodroidstudio.ui.editor

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.zfsn.visiodroidstudio.ui.expressive.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.rk.icons.XedIcon
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import io.github.rosemoe.sora.widget.CodeEditor
import kotlinx.coroutines.android.awaitFrame
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ── 私有工具：把文件夹打包成 ZIP，存入 cache/editor_shares ──────────────────
private suspend fun zipFolderToCache(context: Context, folder: File): File? =
    withContext(Dispatchers.IO) {
        try {
            val shareDir = File(context.cacheDir, "editor_shares").apply { mkdirs() }
            // 清理旧的同名 zip，避免残留
            shareDir.listFiles { f -> f.name == "${folder.name}.zip" }?.forEach { it.delete() }
            val zipFile = File(shareDir, "${folder.name}.zip")
            val canonicalRoot = folder.canonicalFile
            val budget = TreeNodeCompositionBudget(MAX_TREE_COMPOSED_NODES)
            val visitedCanonicalDirectories = mutableSetOf<String>()

            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                fun addEntry(file: File, entryName: String, depth: Int) {
                    if (depth > MAX_TREE_SCAN_DEPTH || !budget.tryAcquire()) return
                    val canonicalFile = runCatching { file.canonicalFile }.getOrNull() ?: return
                    if (!isCanonicalSamePathOrDescendant(canonicalFile, canonicalRoot)) return
                    if (canonicalFile.isDirectory) {
                        if (!visitedCanonicalDirectories.add(canonicalFile.path)) return
                        val children = canonicalFile.listFiles()?.take(MAX_TREE_COMPOSED_NODES)
                        if (children.isNullOrEmpty()) {
                            zos.putNextEntry(ZipEntry("$entryName/"))
                            zos.closeEntry()
                        } else {
                            for (child in children) addEntry(child, "$entryName/${child.name}", depth + 1)
                        }
                    } else {
                        zos.putNextEntry(ZipEntry(entryName))
                        canonicalFile.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
                addEntry(canonicalRoot, folder.name, 0)
            }
            zipFile
        } catch (_: Exception) {
            null
        }
    }

// ── 底部操作表通用行组件（对齐 ProjectListScreen.BottomSheetItem）──────────
@Composable
private fun BottomSheetItem(
    label: String,
    sublabel: String? = null,
    icon: @Composable () -> Unit,
    labelColor: Color = Color.Unspecified,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "bottomSheetItemScale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .scale(scale)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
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
fun JumpLineDialog(
    editor: CodeEditor?,
    onDismiss: () -> Unit
) {
    var lineInput by remember { mutableStateOf("") }
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("跳转到行") },
        text = {
            OutlinedTextField(
                value = lineInput,
                onValueChange = { if (it.isEmpty() || it.all { c -> c.isDigit() }) lineInput = it },
                label = { Text("输入目标行号") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = {
                val line = lineInput.toIntOrNull() ?: 1
                try {
                    val maxLine = editor?.lineCount ?: 1
                    val targetLine = maxOf(0, minOf(line - 1, maxLine - 1))
                    editor?.setSelection(targetLine, 0)
                    // Move the viewport as well as the caret. Without this,
                    // jumping to a valid line could leave the caret off-screen
                    // after a fold/scroll operation.
                    editor?.ensurePositionVisible(targetLine, 0)
                    if (line > maxLine) {
                        Toast.makeText(context, "已定位到最后一行（共 ${maxLine} 行）", Toast.LENGTH_SHORT).show()
                    }
                } catch (_: Exception) {
                    Toast.makeText(context, "跳转失败", Toast.LENGTH_SHORT).show()
                }
                onDismiss()
            }) {
                Text("跳转")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
fun PaletteDialog(
    onDismiss: () -> Unit
) {
    var red by remember { mutableFloatStateOf(0f) }
    var green by remember { mutableFloatStateOf(0f) }
    var blue by remember { mutableFloatStateOf(0f) }
    var hexInput by remember { mutableStateOf("#000000") }
    var recentColors by remember { mutableStateOf(listOf<Color>()) }
    val context = LocalContext.current
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    fun colorToHex(color: Color): String = "#${Integer.toHexString(color.toArgb()).substring(2).uppercase()}"

    fun currentColor(): Color = Color(red / 255f, green / 255f, blue / 255f)

    fun syncHexFromRgb() {
        hexInput = colorToHex(currentColor())
    }

    fun setColor(color: Color, rememberAsRecent: Boolean = true) {
        red = color.red * 255f
        green = color.green * 255f
        blue = color.blue * 255f
        syncHexFromRgb()
        if (rememberAsRecent) {
            recentColors = listOf(color) + recentColors.filter { it.toArgb() != color.toArgb() }.take(5)
        }
    }

    fun copyText(label: String, text: String) {
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label 已复制", Toast.LENGTH_SHORT).show()
    }

    fun parseHexToColor(value: String): Color? {
        val cleaned = value.trim().removePrefix("#")
        if (cleaned.length != 6 && cleaned.length != 8) return null
        return try {
            Color(android.graphics.Color.parseColor("#${cleaned.uppercase()}"))
        } catch (_: Exception) {
            null
        }
    }

    val current = currentColor()
    val complementary = Color(1f - current.red, 1f - current.green, 1f - current.blue)
    val currentHex = colorToHex(current)
    val currentRgb = "RGB(${red.toInt()}, ${green.toInt()}, ${blue.toInt()})"
    val textColor = if (((current.red + current.green + current.blue) / 3f) > 0.55f) Color.Black else Color.White

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("颜色调色板", fontWeight = FontWeight.Bold)
                Text(
                    "支持 HEX、RGB、预设色块和最近颜色快速取色",
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().height(132.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = current
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                currentHex,
                                color = textColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                currentRgb,
                                color = textColor,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("HEX 颜色", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { input ->
                            hexInput = input
                            parseHexToColor(input)?.let { color ->
                                red = color.red * 255f
                                green = color.green * 255f
                                blue = color.blue * 255f
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("#RRGGBB") }
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column {
                        Text("R: ${red.toInt()}", fontSize = 13.sp)
                        androidx.compose.material3.Slider(
                            value = red,
                            onValueChange = { red = it; syncHexFromRgb() },
                            valueRange = 0f..255f,
                            steps = 255
                        )
                    }
                    Column {
                        Text("G: ${green.toInt()}", fontSize = 13.sp)
                        androidx.compose.material3.Slider(
                            value = green,
                            onValueChange = { green = it; syncHexFromRgb() },
                            valueRange = 0f..255f,
                            steps = 255
                        )
                    }
                    Column {
                        Text("B: ${blue.toInt()}", fontSize = 13.sp)
                        androidx.compose.material3.Slider(
                            value = blue,
                            onValueChange = { blue = it; syncHexFromRgb() },
                            valueRange = 0f..255f,
                            steps = 255
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("常用色块", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    val presets = listOf(
                        Color(0xFFE53935), Color(0xFFEF6C00), Color(0xFFFBC02D),
                        Color(0xFF43A047), Color(0xFF1E88E5), Color(0xFF8E24AA),
                        Color(0xFF3949AB), Color(0xFF00897B), Color(0xFF6D4C41),
                        Color(0xFF546E7A), Color(0xFF000000), Color(0xFFFFFFFF)
                    )
                    presets.chunked(6).forEach { rowColors ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            rowColors.forEach { preset ->
                                val presetText = if (((preset.red + preset.green + preset.blue) / 3f) > 0.55f) Color.Black else Color.White
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(preset)
                                        .clickable { setColor(preset) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "",
                                        color = presetText,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("最近使用", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    if (recentColors.isEmpty()) {
                        Text(
                            "还没有最近颜色，先选择一个颜色试试。",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            recentColors.forEach { recent ->
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(recent)
                                        .clickable { setColor(recent, rememberAsRecent = false) }
                                )
                            }
                        }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("快速操作", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { copyText("HEX", currentHex) }, modifier = Modifier.weight(1f)) {
                                Text("复制 HEX")
                            }
                            Button(onClick = { copyText("RGB", currentRgb) }, modifier = Modifier.weight(1f)) {
                                Text("复制 RGB")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val random = Color(
                                        kotlin.random.Random.nextInt(32, 224) / 255f,
                                        kotlin.random.Random.nextInt(32, 224) / 255f,
                                        kotlin.random.Random.nextInt(32, 224) / 255f
                                    )
                                    setColor(random)
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("随机取色") }
                            OutlinedButton(
                                onClick = { setColor(complementary) },
                                modifier = Modifier.weight(1f)
                            ) { Text("互补色") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    setColor(Color.Red)
                                    recentColors = emptyList()
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("重置红色") }
                            OutlinedButton(
                                onClick = { recentColors = emptyList() },
                                modifier = Modifier.weight(1f)
                            ) { Text("清空最近") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    copyText("HEX", currentHex)
                    onDismiss()
                }
            ) { Text("确定并复制") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileOperationBottomSheet(
    file: File,
    currentFilePath: String,
    isProjectRoot: Boolean = false,
    onDismiss: () -> Unit,
    onRename: (File) -> Unit,
    onMove: (File) -> Unit,
    onCreateOrImport: (File) -> Unit,
    onShowInfo: (File) -> Unit,
    onDelete: (File) -> Unit,
    onEnterMultiSelect: ((File) -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val scope = rememberCoroutineScope()

    // 修复：skipPartiallyExpanded = true 确保弹出时完全展开
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // 用于文件夹打包时显示"正在打包…"状态
    var isZipping by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        // 对齐 ProjectListScreen 的细条 drag handle
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .width(32.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // ── 标题行 ──────────────────────────────────────────────────────
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                val (headerIcon, headerTint) = getResolvedFileIcon(file)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    XedIcon(
                        icon = headerIcon,
                        contentDescription = null,
                        tint = headerTint,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (file.isDirectory) "目录"
                               else "${file.extension.uppercase().ifEmpty { "文件" }} · ${formatFileSize(file.length())}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ── 分组一：常用操作（复制 / 分享 / 重命名）───────────────────
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                border = BorderStroke(
                    0.5.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    BottomSheetItem(
                        label = "复制文件名",
                        icon = {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        showDivider = true,
                        onClick = {
                            clipboard.setPrimaryClip(ClipData.newPlainText("name", file.name))
                            Toast.makeText(context, "文件名已复制", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }
                    )
                    BottomSheetItem(
                        label = "复制绝对路径",
                        icon = {
                            Icon(
                                Icons.Default.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        showDivider = true,
                        onClick = {
                            clipboard.setPrimaryClip(ClipData.newPlainText("path", file.absolutePath))
                            Toast.makeText(context, "路径已复制", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }
                    )
                    BottomSheetItem(
                        label = when {
                            isZipping -> "正在打包…"
                            file.isDirectory -> "打包分享"
                            else -> "分享文件"
                        },
                        icon = {
                            Icon(
                                if (isZipping) Icons.Default.HourglassEmpty else Icons.Default.Share,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        showDivider = true,
                        onClick = {
                            if (!isZipping) {
                                if (file.isFile) {
                                    try {
                                        val uri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            file
                                        )
                                        val mimeType = context.contentResolver.getType(uri) ?: "*/*"
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            type = mimeType
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "分享文件"))
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "分享失败: ${e.message}", Toast.LENGTH_SHORT).show()
                                    }
                                    onDismiss()
                                } else if (file.isDirectory) {
                                    isZipping = true
                                    scope.launch {
                                        val zipFile = zipFolderToCache(context, file)
                                        isZipping = false
                                        if (zipFile != null) {
                                            try {
                                                val uri = FileProvider.getUriForFile(
                                                    context,
                                                    "${context.packageName}.fileprovider",
                                                    zipFile
                                                )
                                                val intent = Intent(Intent.ACTION_SEND).apply {
                                                    putExtra(Intent.EXTRA_STREAM, uri)
                                                    type = "application/zip"
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                context.startActivity(Intent.createChooser(intent, "分享压缩包"))
                                            } catch (e: Exception) {
                                                Toast.makeText(context, "分享失败: ${e.message}", Toast.LENGTH_SHORT).show()
                                            }
                                        } else {
                                            Toast.makeText(context, "打包失败，请重试", Toast.LENGTH_SHORT).show()
                                        }
                                        onDismiss()
                                    }
                                }
                            }
                        }
                    )
                    BottomSheetItem(
                        label = "重命名",
                        icon = {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        showDivider = true,
                        onClick = {
                            onRename(file)
                            onDismiss()
                        }
                    )
                    if (!isProjectRoot) BottomSheetItem(
                        label = "移动到…",
                        sublabel = "将此${if (file.isDirectory) "文件夹" else "文件"}移动到其他目录",
                        icon = {
                            Icon(
                                Icons.Default.DriveFileMove,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        showDivider = false,
                        onClick = {
                            onMove(file)
                            onDismiss()
                        }
                    )
                }
            }

            // ── 分组二：目录专属操作（新建 / 导入资源）───────────────────
            if (file.isDirectory) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    border = BorderStroke(
                        0.5.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    )
                ) {
                    BottomSheetItem(
                        label = "新建/导入资源",
                        sublabel = "新建文件/文件夹，或从本地导入资源",
                        icon = {
                            Icon(
                                Icons.Default.CreateNewFolder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        labelColor = MaterialTheme.colorScheme.primary,
                        showDivider = false,
                        onClick = {
                            onCreateOrImport(file)
                            onDismiss()
                        }
                    )
                }
            }

            // ── 分组三：查看属性 ────────────────────────────────────────────
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                border = BorderStroke(
                    0.5.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
            ) {
                BottomSheetItem(
                    label = "查看详细属性",
                    icon = {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    showDivider = false,
                    onClick = {
                        onShowInfo(file)
                        onDismiss()
                    }
                )
            }

            // ── 分组四（可选）：多选模式入口 ───────────────────────────────
            if (onEnterMultiSelect != null && !isProjectRoot) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    border = BorderStroke(
                        0.5.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    )
                ) {
                    BottomSheetItem(
                        label = "多选",
                        sublabel = "进入多选模式，批量操作文件",
                        icon = {
                            Icon(
                                Icons.Default.Checklist,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        showDivider = false,
                        onClick = {
                            onEnterMultiSelect(file)
                            onDismiss()
                        }
                    )
                }
            }

            // ── 分组五：危险操作（永久删除）────────────────────────────────
            if (!isProjectRoot) Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f),
                tonalElevation = 0.dp,
                border = BorderStroke(
                    0.5.dp,
                    MaterialTheme.colorScheme.error.copy(alpha = 0.2f)
                )
            ) {
                BottomSheetItem(
                    label = "永久删除",
                    icon = {
                        Icon(
                            Icons.Default.DeleteForever,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    labelColor = MaterialTheme.colorScheme.error,
                    showDivider = false,
                    onClick = {
                        if (file.absolutePath != currentFilePath) {
                            onDelete(file)
                        } else {
                            Toast.makeText(context, "无法删除当前正在编辑的文件", Toast.LENGTH_SHORT).show()
                        }
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
fun DeleteConfirmDialog(
    file: File,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("确认永久删除", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("即将永久删除以下${if (file.isDirectory) "目录及其全部内容" else "文件"}，此操作不可撤销！", fontSize = 14.sp)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        file.absolutePath,
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("确认删除")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
fun RenameDialog(
    initialName: String,
    title: String = "重命名",
    label: String = "新名称",
    description: String? = null,
    onConfirm: suspend (String) -> String?,
    onDismiss: () -> Unit
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember(initialName) { FocusRequester() }
    val scope = rememberCoroutineScope()
    var newName by remember(initialName) {
        mutableStateOf(
            TextFieldValue(initialName, TextRange(0, initialName.length))
        )
    }
    var errorMessage by remember(initialName) { mutableStateOf<String?>(null) }
    var isSubmitting by remember(initialName) { mutableStateOf(false) }
    fun submitRename() {
        if (isSubmitting) return
        val trimmedName = newName.text.trim()
        errorMessage = validateFileName(newName.text)
        if (errorMessage != null) return
        if (trimmedName == initialName) {
            errorMessage = "名称未发生变化"
            return
        }
        isSubmitting = true
        scope.launch {
            val submitError = runCatching { onConfirm(trimmedName) }
                .getOrElse { error -> error.message?.takeIf { it.isNotBlank() } ?: "重命名失败" }
            if (submitError == null) {
                onDismiss()
            } else {
                errorMessage = submitError
                isSubmitting = false
            }
        }
    }
    LaunchedEffect(initialName) {
        awaitFrame()
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                description?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedTextField(
                    value = newName,
                    onValueChange = {
                        newName = it
                        errorMessage = null
                    },
                    label = { Text(label) },
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { message -> { Text(message) } },
                    enabled = !isSubmitting,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitRename() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { submitRename() },
                enabled = !isSubmitting
            ) { Text(if (isSubmitting) "处理中..." else "确认") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("取消") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateImportDialog(
    targetParent: File,
    onDismiss: () -> Unit,
    onCreate: (String, Boolean, Boolean) -> Unit,
    onImportFile: () -> Unit,
    onImportImage: () -> Unit,
    onImportFolder: () -> Unit,
    onImportZip: () -> Unit
) {
    val context = LocalContext.current
    var createName by remember { mutableStateOf("") }
    var isDirMode by remember { mutableStateOf(false) }
    val autoOpenFile = remember(context) { EditorPreferenceStore.isAutoOpenAfterCreate(context) }
    // 0 = 模式选择, 1 = 新建表单
    var step by remember { mutableStateOf(0) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .width(32.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ── 标题栏 ──────────────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step == 1) {
                    val backInteractionSource = remember { MutableInteractionSource() }
                    val backPressed by backInteractionSource.collectIsPressedAsState()
                    val backScale by animateFloatAsState(
                        targetValue = if (backPressed) 0.92f else 1f,
                        animationSpec = tween(durationMillis = 120),
                        label = "backButtonScale"
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .scale(backScale)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .clickable(
                                interactionSource = backInteractionSource,
                                indication = ripple(bounded = true)
                            ) {
                                step = 0
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = step,
                        transitionSpec = { VdsMotion.fadeContent },
                        label = "titleStepSwitch"
                    ) { currentStep ->
                        Column {
                            Text(
                                text = if (currentStep == 0) "新建 / 导入资源" else "新建${if (isDirMode) "文件夹" else "文件"}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "目录：${targetParent.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = step,
                transitionSpec = { VdsMotion.fadeContent },
                label = "stepContentSwitch"
            ) { currentStep ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (currentStep == 0) {
                        // ── 分组一：新建 ────────────────────────────────────────────
                        Text(
                            text = "新建",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                BottomSheetItem(
                                    label = "新建文件",
                                    sublabel = "创建空文件并打开编辑",
                                    icon = {
                                        Icon(
                                            Icons.AutoMirrored.Filled.NoteAdd,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    labelColor = MaterialTheme.colorScheme.primary,
                                    showDivider = true,
                                    onClick = {
                                        isDirMode = false
                                        createName = ""
                                        step = 1
                                    }
                                )
                                BottomSheetItem(
                                    label = "新建文件夹",
                                    sublabel = "在当前目录下创建子目录",
                                    icon = {
                                        Icon(
                                            Icons.Default.CreateNewFolder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    labelColor = MaterialTheme.colorScheme.primary,
                                    showDivider = false,
                                    onClick = {
                                        isDirMode = true
                                        createName = ""
                                        step = 1
                                    }
                                )
                            }
                        }

                        // ── 分组二：导入 ────────────────────────────────────────────
                        Text(
                            text = "导入",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                BottomSheetItem(
                                    label = "导入文件",
                                    sublabel = "从存储选择任意文件",
                                    icon = {
                                        Icon(
                                            Icons.Default.UploadFile,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    showDivider = true,
                                    onClick = { onImportFile(); onDismiss() }
                                )
                                BottomSheetItem(
                                    label = "导入图片",
                                    sublabel = "从相册或文件选择图片",
                                    icon = {
                                        Icon(
                                            Icons.Default.Image,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    showDivider = true,
                                    onClick = { onImportImage(); onDismiss() }
                                )
                                BottomSheetItem(
                                    label = "导入文件夹",
                                    sublabel = "将整个目录复制到此处",
                                    icon = {
                                        Icon(
                                            Icons.Default.FolderOpen,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    showDivider = true,
                                    onClick = { onImportFolder(); onDismiss() }
                                )
                                BottomSheetItem(
                                    label = "导入压缩文件",
                                    sublabel = "选择压缩文件并解压到此处",
                                    icon = {
                                        Icon(
                                            Icons.Default.FolderZip,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    showDivider = false,
                                    onClick = { onImportZip(); onDismiss() }
                                )
                            }
                        }
                    } else {
                        // ── Step 1：填写名称并确认 ──────────────────────────────────
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                OutlinedTextField(
                                    value = createName,
                                    onValueChange = { createName = it },
                                    label = { Text(if (isDirMode) "文件夹名称" else "文件名称") },
                                    placeholder = { Text(if (isDirMode) "例：assets" else "例：index.html") },
                                    leadingIcon = {
                                        Icon(
                                            if (isDirMode) Icons.Default.CreateNewFolder else Icons.AutoMirrored.Filled.NoteAdd,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                // 文件 / 文件夹切换（带动画）
                                val toggleBgColor by animateColorAsState(
                                    targetValue = if (isDirMode)
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                    else
                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                                    animationSpec = tween(durationMillis = 300),
                                    label = "toggleBg"
                                )
                                val toggleContentColor by animateColorAsState(
                                    targetValue = if (isDirMode)
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    else
                                        MaterialTheme.colorScheme.onSecondaryContainer,
                                    animationSpec = tween(durationMillis = 300),
                                    label = "toggleContent"
                                )
                                val toggleInteractionSource = remember { MutableInteractionSource() }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = toggleBgColor,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateContentSize(animationSpec = spring<IntSize>())
                                        .clip(RoundedCornerShape(10.dp)),
                                    onClick = { isDirMode = !isDirMode },
                                    interactionSource = toggleInteractionSource
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Crossfade(
                                            targetState = isDirMode,
                                            animationSpec = tween(durationMillis = 250),
                                            label = "toggleIcon"
                                        ) { isDir ->
                                            Icon(
                                                if (isDir) Icons.Default.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                                                contentDescription = null,
                                                tint = toggleContentColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Crossfade(
                                                targetState = isDirMode,
                                                animationSpec = tween(durationMillis = 250),
                                                label = "toggleTitle"
                                            ) { isDir ->
                                                Text(
                                                    text = if (isDir) "创建为文件夹" else "创建为文件",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    color = toggleContentColor
                                                )
                                            }
                                            Crossfade(
                                                targetState = isDirMode,
                                                animationSpec = tween(durationMillis = 250),
                                                label = "toggleSubtitle"
                                            ) { isDir ->
                                                Text(
                                                    text = if (isDir) "点击切换为创建文件" else "点击切换为创建文件夹",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = toggleContentColor.copy(alpha = 0.7f)
                                                )
                                            }
                                        }
                                        com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(
                                            checked = isDirMode,
                                            onCheckedChange = { isDirMode = it }
                                        )
                                    }
                                }

                            }
                        }

                        Button(
                            onClick = {
                                if (createName.isNotBlank()) {
                                    onCreate(createName, isDirMode, !isDirMode && autoOpenFile)
                                    onDismiss()
                                }
                            },
                            enabled = createName.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Crossfade(
                                targetState = isDirMode,
                                animationSpec = tween(durationMillis = 250),
                                label = "btnIcon"
                            ) { isDir ->
                                Icon(
                                    if (isDir) Icons.Default.CreateNewFolder else Icons.AutoMirrored.Filled.NoteAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Crossfade(
                                targetState = isDirMode,
                                animationSpec = tween(durationMillis = 250),
                                label = "btnText"
                            ) { isDir ->
                                Text(
                                    text = "确认创建${if (isDir) "文件夹" else "文件"}",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreateImportDialog(
    targetParent: File,
    onDismiss: () -> Unit,
    onCreate: (String, Boolean, Boolean, Boolean) -> Unit,
    onImportFile: () -> Unit,
    onImportImage: () -> Unit,
    onImportFolder: () -> Unit,
    onImportZip: () -> Unit
) {
    CreateImportDialog(
        targetParent = targetParent,
        onDismiss = onDismiss,
        onCreate = { createName, isDirMode, autoOpen ->
            onCreate(createName, isDirMode, autoOpen, false)
        },
        onImportFile = onImportFile,
        onImportImage = onImportImage,
        onImportFolder = onImportFolder,
        onImportZip = onImportZip
    )
}

@Composable
fun FileInfoDialog(
    file: File,
    onDismiss: () -> Unit
) {
    val sdf = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }
    val directoryCounts by produceState<Pair<Int, Int>?>(
        initialValue = null,
        file.absolutePath,
        file.lastModified()
    ) {
        value = if (file.isDirectory) withContext(Dispatchers.IO) {
            val children = runCatching { file.canonicalFile.listFiles().orEmpty() }.getOrDefault(emptyArray<File>())
            children.count { it.isFile } to children.count { it.isDirectory }
        } else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val (infoIcon, infoTint) = getResolvedFileIcon(file)
                XedIcon(icon = infoIcon, contentDescription = null, modifier = Modifier.size(22.dp), tint = infoTint)
                Spacer(Modifier.width(8.dp))
                Text("文件属性", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FileInfoRow("文件名", file.name)
                FileInfoRow("类型", if (file.isDirectory) "目录 (Directory)" else "文件 · ${file.extension.uppercase().ifEmpty { "无扩展名" }}")
                FileInfoRow("完整路径", file.absolutePath)
                FileInfoRow("上级目录", file.parent ?: "/")
                if (file.isFile) {
                    FileInfoRow("文件大小", "${formatFileSize(file.length())} (${file.length()} Bytes)")
                }
                if (file.isDirectory) {
                    FileInfoRow("子文件数", "${directoryCounts?.first ?: 0} 个文件")
                    FileInfoRow("子目录数", "${directoryCounts?.second ?: 0} 个目录")
                }
                FileInfoRow("最后修改", sdf.format(Date(file.lastModified())))
                FileInfoRow("权限", buildString {
                    if (file.canRead()) append("可读 ")
                    if (file.canWrite()) append("可写 ")
                    if (file.canExecute()) append("可执行")
                }.trim().ifEmpty { "无权限" })
                FileInfoRow("是否隐藏", if (file.isHidden) "是" else "否")
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("关闭") } }
    )
}

// ══════════════════════════════════════════════════════════════════════════════
// MoveToDialog — 长按文件/文件夹后选择目标目录并执行移动
// ══════════════════════════════════════════════════════════════════════════════
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoveToDialog(
    fileToMove: File,
    projectRoot: File,
    onDismiss: () -> Unit,
    onMove: (destDir: File) -> Unit
) {
    val canonicalProjectRoot = remember(projectRoot.absolutePath) {
        runCatching { projectRoot.canonicalFile }.getOrDefault(projectRoot.absoluteFile)
    }
    // 当前浏览目录，初始为 canonical 项目根目录，返回上级不会越过该边界。
    var currentDir by remember(projectRoot.absolutePath) { mutableStateOf(canonicalProjectRoot) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // 列出当前目录下所有可作为目标的子文件夹（排除被移动的本身及其子路径）
    val subDirs by produceState<List<File>>(
        initialValue = emptyList(),
        currentDir.absolutePath,
        fileToMove.absolutePath,
        projectRoot.absolutePath
    ) {
        value = withContext(Dispatchers.IO) {
            val canonicalRoot = runCatching { projectRoot.canonicalFile }.getOrNull() ?: return@withContext emptyList()
            val canonicalCurrent = runCatching { currentDir.canonicalFile }.getOrNull() ?: return@withContext emptyList()
            val canonicalSource = runCatching { fileToMove.canonicalFile }.getOrNull() ?: return@withContext emptyList()
            if (!isCanonicalSamePathOrDescendant(canonicalCurrent, canonicalRoot)) return@withContext emptyList()
            runCatching {
                canonicalCurrent.listFiles()
                    ?.asSequence()
                    ?.filter { candidate ->
                        candidate.isDirectory &&
                            isCanonicalSamePathOrDescendant(candidate, canonicalRoot) &&
                            !isCanonicalSamePathOrDescendant(candidate, canonicalSource)
                    }
                    ?.sortedBy { it.name.lowercase() }
                    ?.toList()
                    .orEmpty()
            }.getOrDefault(emptyList())
        }
    }

    // 能否把当前目录作为目标（不能移动到自身父目录，因为等于没移动）
    val canMoveHere = runCatching { currentDir.canonicalFile != fileToMove.parentFile?.canonicalFile }.getOrDefault(false)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 4.dp)
                    .width(32.dp)
                    .height(4.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ── 标题栏 ──────────────────────────────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 返回上级按钮
                if (currentDir.absolutePath != canonicalProjectRoot.absolutePath) {
                    val backInteraction = remember { MutableInteractionSource() }
                    val backPressed by backInteraction.collectIsPressedAsState()
                    val backScale by animateFloatAsState(
                        targetValue = if (backPressed) 0.90f else 1f,
                        animationSpec = tween(120),
                        label = "moveBackScale"
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .scale(backScale)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .clickable(interactionSource = backInteraction, indication = ripple(bounded = true)) {
                                val parent = currentDir.parentFile
                                currentDir = if (parent != null && isCanonicalSamePathOrDescendant(parent, canonicalProjectRoot)) {
                                    parent.canonicalFile
                                } else {
                                    canonicalProjectRoot
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回上级",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "移动「${fileToMove.name}」",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "当前位置：${currentDir.absolutePath.removePrefix(canonicalProjectRoot.parent ?: "")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )

            // ── 子文件夹列表 ────────────────────────────────────────────────
            if (subDirs.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(80.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "此目录下没有子文件夹",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        subDirs.forEachIndexed { idx, dir ->
                            val interactionSource = remember { MutableInteractionSource() }
                            val pressed by interactionSource.collectIsPressedAsState()
                            val scale by animateFloatAsState(
                                targetValue = if (pressed) 0.985f else 1f,
                                animationSpec = tween(120),
                                label = "moveDirScale"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .scale(scale)
                                    .combinedClickable(
                                        interactionSource = interactionSource,
                                        indication = ripple(bounded = true),
                                        onClick = { currentDir = dir }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = dir.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    Icons.Default.ChevronRight,
                                    contentDescription = "进入",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            if (idx < subDirs.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                                    modifier = Modifier.padding(start = 48.dp)
                                )
                            }
                        }
                    }
                }
            }

            // ── 移动到此处 按钮 ─────────────────────────────────────────────
            Button(
                onClick = { onMove(currentDir); onDismiss() },
                enabled = canMoveHere,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (canMoveHere) "移动到「${currentDir.name}」" else "已在此目录中",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
