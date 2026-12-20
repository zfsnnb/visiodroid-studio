package com.zfsn.visiodroidstudio.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.zfsn.visiodroidstudio.backup.*
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveLoadingIndicator
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private enum class CloudBackupRoute { MAIN, CONFIG }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CloudBackupScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf(CloudBackupManager.load(context)) }
    var route by remember { mutableStateOf(CloudBackupRoute.MAIN) }
    var showProjects by remember { mutableStateOf(false) }
    var showTutorial by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var operationMessage by remember { mutableStateOf("") }
    var backupScope by remember { mutableStateOf(BackupManager.getBackupScope(context)) }
    var selectedProjects by remember { mutableStateOf(BackupManager.getSelectedBackupProjects(context)) }
    val projects = remember {
        BackupManager.getSourceDirectory().listFiles()?.filter { it.isDirectory }?.map { it.name }?.sorted().orEmpty()
    }
    var archiveRefresh by remember { mutableIntStateOf(0) }
    val archives = remember(archiveRefresh) {
        File(BackupManager.getBackupDirectory(context), "CloudUploads")
            .listFiles()?.filter { it.isFile && it.extension.equals("zip", true) }
            ?.sortedByDescending { it.lastModified() }.orEmpty()
    }
    val archiveBytes = archives.sumOf { it.length() }
    val lastUpload = remember(archiveRefresh) { CloudBackupManager.loadLastUploadResult(context) }
    var showScopeSheet by remember { mutableStateOf(false) }
    // 测试连接状态：驱动全局进度弹窗，成功/失败都在这一个弹窗里呈现。
    var testState by remember { mutableStateOf<ConnectionTestState>(ConnectionTestState.Idle) }

    BackHandler {
        if (route == CloudBackupRoute.CONFIG) {
            if (!busy) route = CloudBackupRoute.MAIN
        } else {
            onBack()
        }
    }

    if (showProjects) {
        ProjectSelectionDialog(
            projects = projects,
            selected = selectedProjects,
            onDismiss = { showProjects = false },
            onSave = {
                selectedProjects = it
                BackupManager.setSelectedBackupProjects(context, it)
                showProjects = false
            }
        )
    }

    if (showTutorial) {
        CloudBackupTutorialDialog(onDismiss = { showTutorial = false })
    }

    AnimatedContent(
        targetState = route,
        transitionSpec = { VdsMotion.fadeContent },
        label = "cloud_backup_route"
    ) { currentRoute ->
        if (currentRoute == CloudBackupRoute.CONFIG) {
            CloudBackupConfigScreen(
                initial = config,
                busy = busy,
                message = operationMessage,
                onBack = { if (!busy) route = CloudBackupRoute.MAIN },
                onTest = { draft ->
                    testState = ConnectionTestState.Running
                    scope.launch {
                        val startedAt = System.currentTimeMillis()
                        val result = CloudBackupManager.testConnection(draft)
                        val elapsed = System.currentTimeMillis() - startedAt
                        testState = if (result.success) {
                            ConnectionTestState.Success(result.message, elapsed)
                        } else {
                            ConnectionTestState.Failure(result.message, elapsed)
                        }
                    }
                },
                onSave = { draft ->
                    if (CloudBackupManager.save(context, draft)) {
                        config = CloudBackupManager.load(context)
                        operationMessage = "配置已使用系统密钥加密保存"
                        route = CloudBackupRoute.MAIN
                    } else operationMessage = "配置保存失败"
                },
                testState = testState,
                onDismissTest = { testState = ConnectionTestState.Idle }
            )
            return@AnimatedContent
        }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            topBar = {
                TopAppBar(
                    title = { Text("云端备份", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                        }
                    },
                    actions = {
                        IconButton(onClick = { showTutorial = true }) {
                            Icon(Icons.Default.Help, "配置教程")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent
                    )
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "summary") {
                    CloudSummaryHero(
                        config = config,
                        archiveCount = archives.size,
                        archiveBytes = archiveBytes,
                        lastUpload = lastUpload,
                        message = operationMessage
                    )
                }

                item(key = "target") {
                    CloudEntryCard(
                        icon = Icons.Default.Dns,
                        title = "存储服务",
                        subtitle = if (config.endpoint.isBlank()) "未配置，点击设置服务地址与鉴权" else "${config.provider.label} · ${maskedEndpoint(config.endpoint)}",
                        accent = MaterialTheme.colorScheme.primary,
                        badge = if (config.endpoint.isBlank()) "待配置" else "已配置",
                        badgeReady = config.endpoint.isNotBlank(),
                        onClick = { operationMessage = ""; route = CloudBackupRoute.CONFIG }
                    )
                }

                item(key = "auto") {
                    CloudToggleCard(
                        icon = Icons.Default.Autorenew,
                        title = "自动上传",
                        subtitle = when {
                            !BackupManager.isBackupEnabled(context) -> "需先在「本地备份」中开启自动备份"
                            !BackupManager.isAutoBackupEnabled(context) -> "需先开启本地自动备份"
                            config.endpoint.isBlank() -> "需先完成云端配置"
                            else -> "本地自动备份完成后自动上传"
                        },
                        checked = config.enabled,
                        // 本地自动备份未开启时，自动上传没有触发来源，按钮必须置灰。
                        enabled = config.endpoint.isNotBlank() &&
                            BackupManager.isBackupEnabled(context) &&
                            BackupManager.isAutoBackupEnabled(context),
                        accent = MaterialTheme.colorScheme.secondary,
                        onCheckedChange = { enabled ->
                            val updated = config.copy(enabled = enabled)
                            if (CloudBackupManager.save(context, updated)) config = updated
                        }
                    )
                }

                item(key = "scope") {
                    CloudEntryCard(
                        icon = Icons.Default.Folder,
                        title = "备份范围",
                        subtitle = when (backupScope) {
                            BackupScope.ALL -> "全部项目 · ${projects.size} 个"
                            BackupScope.SELECTED -> "已选 ${selectedProjects.size} / ${projects.size} 个"
                        },
                        accent = MaterialTheme.colorScheme.tertiary,
                        badge = null,
                        badgeReady = false,
                        onClick = { showScopeSheet = true }
                    )
                }

                item(key = "upload") {
                    CloudUploadCard(
                        busy = busy,
                        enabled = !busy && config.endpoint.isNotBlank() && projects.isNotEmpty() &&
                            (backupScope == BackupScope.ALL || selectedProjects.isNotEmpty()),
                        label = if (backupScope == BackupScope.ALL) "上传全部项目" else "上传 ${selectedProjects.size} 个项目",
                        onUpload = {
                            busy = true
                            operationMessage = "正在扫描、压缩并上传项目…"
                            val selection = if (backupScope == BackupScope.ALL) null else selectedProjects
                            scope.launch {
                                val result = CloudBackupManager.backupAndUpload(context, selection)
                                operationMessage = result.message
                                busy = false
                                archiveRefresh++
                            }
                        }
                    )
                }

                item(key = "activity") {
                    CloudActivityCard(
                        archives = archives,
                        archiveBytes = archiveBytes,
                        archiveDirectory = File(BackupManager.getBackupDirectory(context), "CloudUploads").absolutePath,
                        lastUpload = lastUpload
                    )
                }

                item(key = "bottom") { Spacer(Modifier.height(20.dp)) }
            }
        }
    }

    if (showScopeSheet) {
        CloudScopeSheet(
            scope = backupScope,
            selectedCount = selectedProjects.size,
            totalCount = projects.size,
            onDismiss = { showScopeSheet = false },
            onPick = { next ->
                backupScope = next
                BackupManager.setBackupScope(context, next)
            },
            onSelectProjects = {
                showScopeSheet = false
                showProjects = true
            }
        )
    }
}

// ════════════════════════════════════════════════════════════════════════════
//  云端备份：概览 / 入口卡 / 活动 / 弹窗
// ════════════════════════════════════════════════════════════════════════════
@Composable
private fun CloudSummaryHero(
    config: CloudBackupConfig,
    archiveCount: Int,
    archiveBytes: Long,
    lastUpload: CloudUploadRecord?,
    message: String
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.14f), Color.Transparent),
                        radius = 620f
                    )
                )
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = accent.copy(alpha = 0.16f),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (lastUpload?.success == false) Icons.Default.CloudOff else Icons.Default.CloudDone,
                                null,
                                tint = accent,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "云端备份",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            when {
                                config.endpoint.isBlank() -> "等待配置存储服务"
                                config.enabled -> "${config.provider.label} · 自动上传"
                                else -> "${config.provider.label} · 手动上传"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CloudMetric("归档", "$archiveCount", Modifier.weight(1f))
                    CloudMetric("占用", formatBytes(archiveBytes), Modifier.weight(1f))
                    CloudMetric(
                        "最近",
                        when {
                            lastUpload == null -> "—"
                            lastUpload.success -> "成功"
                            else -> "失败"
                        },
                        Modifier.weight(1f)
                    )
                }

                if (message.isNotBlank()) {
                    Text(
                        message,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CloudMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CloudEntryCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    badge: String?,
    badgeReady: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(listOf(accent.copy(alpha = 0.13f), Color.Transparent))
                )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(14.dp), color = accent.copy(alpha = 0.16f), modifier = Modifier.size(42.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp)) }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                badge?.let {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = (if (badgeReady) accent else MaterialTheme.colorScheme.error).copy(alpha = 0.16f)
                    ) {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (badgeReady) accent else MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                }
                Icon(
                    Icons.Default.ChevronRight,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun CloudToggleCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = RoundedCornerShape(14.dp), color = accent.copy(alpha = 0.16f), modifier = Modifier.size(42.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp)) }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                thumbContent = if (checked) {
                    { Icon(Icons.Default.Check, null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                } else null
            )
        }
    }
}

@Composable
private fun CloudUploadCard(
    busy: Boolean,
    enabled: Boolean,
    label: String,
    onUpload: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(14.dp), color = accent.copy(alpha = 0.16f), modifier = Modifier.size(42.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.CloudUpload, null, tint = accent, modifier = Modifier.size(22.dp))
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("上传到云端", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "压缩当前范围并上传到已配置的存储服务",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            FilledTonalButton(
                onClick = onUpload,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Icon(Icons.Default.CloudUpload, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (busy) "正在上传…" else label, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CloudActivityCard(
    archives: List<File>,
    archiveBytes: Long,
    archiveDirectory: String,
    lastUpload: CloudUploadRecord?
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("最近活动", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${archives.size} 个归档", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            lastUpload?.let { record ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = (if (record.success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error).copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (record.success) Icons.Default.CloudDone else Icons.Default.CloudOff,
                            null,
                            modifier = Modifier.size(18.dp),
                            tint = if (record.success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (record.success) "最近上传成功" else "最近上传失败",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "${formatDate(record.timestamp)} · ${record.message}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (archives.isEmpty()) {
                Text(
                    "还没有本地归档，完成一次上传后会在这里显示",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                archives.take(3).forEach { archive ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Archive,
                            null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                archive.name,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${formatBytes(archive.length())} · ${formatDate(archive.lastModified())}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Text(
                "保存目录：$archiveDirectory",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CloudScopeSheet(
    scope: BackupScope,
    selectedCount: Int,
    totalCount: Int,
    onDismiss: () -> Unit,
    onPick: (BackupScope) -> Unit,
    onSelectProjects: () -> Unit
) {
    // 备份范围说明文字较长，半展开会把「下一步」按钮挤出屏幕。
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(24.dp))
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("备份范围", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "选择上传全部项目或仅上传指定项目",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            BackupScope.entries.forEach { option ->
                val selected = scope == option
                Surface(
                    onClick = {
                        onPick(option)
                        if (option == BackupScope.SELECTED && selectedCount == 0) onSelectProjects()
                        else if (option == BackupScope.SELECTED) onSelectProjects()
                        else onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(option.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            if (option == BackupScope.SELECTED) {
                                Text(
                                    "已选择 $selectedCount / $totalCount 个项目",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (option == BackupScope.SELECTED) {
                            Icon(
                                Icons.Default.ChevronRight,
                                null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}





@Composable
private fun TutorialBlock(title: String, steps: List<String>) {
    Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    steps.forEachIndexed { index, step -> Text("${index + 1}. $step", style = MaterialTheme.typography.bodyMedium) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CloudBackupConfigScreen(
    initial: CloudBackupConfig,
    busy: Boolean,
    message: String,
    onBack: () -> Unit,
    onTest: (CloudBackupConfig) -> Unit,
    onSave: (CloudBackupConfig) -> Unit,
    testState: ConnectionTestState = ConnectionTestState.Idle,
    onDismissTest: () -> Unit = {}
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    var secretVisible by remember { mutableStateOf(false) }
    var saveAttempted by remember { mutableStateOf(false) }
    val validationError = CloudBackupManager.validateConfig(draft)
    val accent = MaterialTheme.colorScheme.primary

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        topBar = {
            TopAppBar(
                title = { Text("存储服务配置", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !busy) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回云端备份")
                    }
                },
                actions = {
                    TextButton(
                        onClick = { onTest(draft) },
                        enabled = validationError == null && testState !is ConnectionTestState.Running
                    ) {
                        Icon(Icons.Default.NetworkCheck, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("测试", fontWeight = FontWeight.SemiBold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                )
            )
        },
        bottomBar = {
            // 悬浮按钮：只保留按钮自身的圆角，不加投影，避免外面出现一圈灰边。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (saveAttempted && validationError != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            validationError,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                Button(
                    onClick = {
                        saveAttempted = true
                        if (validationError == null) onSave(draft)
                    },
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        disabledContentColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Icon(Icons.Default.Save, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("加密保存配置", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 服务类型选择：卡片式
            SettingsSection(title = "存储服务类型", icon = Icons.Default.Dns, accent = accent) {
                CloudBackupProviderType.entries.forEach { provider ->
                    OptionRow(
                        title = provider.label,
                        subtitle = when (provider) {
                            CloudBackupProviderType.WEBDAV -> "支持 PROPFIND / PUT，兼容坚果云、Nextcloud"
                            CloudBackupProviderType.CUSTOM_HTTPS -> "自定义 PUT / POST 接口，适配预签名 URL"
                            CloudBackupProviderType.FTP -> "支持 FTP 与 FTPS，建议优先使用 FTPS"
                        },
                        selected = draft.provider == provider,
                        onClick = {
                            draft = draft.copy(
                                provider = provider,
                                authType = if (provider == CloudBackupProviderType.FTP && draft.authType == CloudBackupAuthType.BEARER)
                                    CloudBackupAuthType.BASIC else draft.authType
                            )
                        }
                    )
                }
            }

            SettingsSection(title = "连接信息", icon = Icons.Default.Link, accent = accent) {
                if (draft.provider == CloudBackupProviderType.FTP) {
                    // 协议单独选择，用户不必记住 ftp:// 前缀。
                    Text("传输协议", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(false to "FTP", true to "FTPS").forEach { (secure, label) ->
                            FilterChip(
                                selected = draft.ftpSecure == secure,
                                onClick = { draft = draft.copy(ftpSecure = secure) },
                                label = { Text(label) }
                            )
                        }
                    }
                    CloudField(
                        value = draft.ftpHost,
                        onValueChange = { draft = draft.copy(ftpHost = it.trim()) },
                        label = "服务器地址",
                        hint = "填写 IP 或域名，例如 192.168.1.10",
                        singleLine = true
                    )
                    CloudField(
                        value = if (draft.ftpPort > 0) draft.ftpPort.toString() else "",
                        onValueChange = { value ->
                            val digits = value.filter(Char::isDigit).take(5)
                            draft = draft.copy(ftpPort = digits.toIntOrNull() ?: 0)
                        },
                        label = "端口",
                        hint = if (draft.ftpSecure) "留空使用默认 990" else "留空使用默认 21",
                        singleLine = true
                    )
                } else {
                    CloudField(
                        value = draft.endpoint,
                        onValueChange = { draft = draft.copy(endpoint = it) },
                        label = "服务地址",
                        hint = "例如 https://dav.jianguoyun.com/dav；内网可用 http://192.168.1.10:5005/dav",
                        singleLine = true
                    )
                }
                if (draft.provider != CloudBackupProviderType.CUSTOM_HTTPS) {
                    CloudField(
                        value = draft.remotePath,
                        onValueChange = { draft = draft.copy(remotePath = it) },
                        label = "远端目录",
                        hint = "服务允许访问的相对目录",
                        singleLine = true
                    )
                } else {
                    Text("请求方法", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("PUT", "POST").forEach { method ->
                            FilterChip(
                                selected = draft.customMethod == method,
                                onClick = { draft = draft.copy(customMethod = method) },
                                label = { Text(method) }
                            )
                        }
                    }
                }
            }

            SettingsSection(title = "鉴权方式", icon = Icons.Default.Lock, accent = accent) {
                CloudBackupAuthType.entries
                    .filter { draft.provider != CloudBackupProviderType.FTP || it != CloudBackupAuthType.BEARER }
                    .forEach { auth ->
                        OptionRow(
                            title = auth.label,
                            subtitle = when (auth) {
                                CloudBackupAuthType.NONE -> "公开可写的存储端点"
                                CloudBackupAuthType.BASIC -> "使用用户名与应用专用密码"
                                CloudBackupAuthType.BEARER -> "使用 Token 作为 Authorization 头"
                            },
                            selected = draft.authType == auth,
                            onClick = { draft = draft.copy(authType = auth) }
                        )
                    }
                if (draft.authType == CloudBackupAuthType.BASIC) {
                    CloudField(
                        value = draft.username,
                        onValueChange = { draft = draft.copy(username = it) },
                        label = "用户名",
                        singleLine = true
                    )
                }
                if (draft.authType != CloudBackupAuthType.NONE) {
                    CloudField(
                        value = draft.secret,
                        onValueChange = { draft = draft.copy(secret = it) },
                        label = if (draft.authType == CloudBackupAuthType.BEARER) "Bearer Token" else "密码 / 应用密码",
                        singleLine = true,
                        visualTransformation = if (secretVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailing = {
                            IconButton(onClick = { secretVisible = !secretVisible }) {
                                Icon(
                                    if (secretVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    if (secretVisible) "隐藏密码" else "显示密码"
                                )
                            }
                        }
                    )
                }
            }

            SettingsSection(title = "上传策略", icon = Icons.Default.Tune, accent = accent) {
                Text("网络约束", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CloudBackupNetworkConstraint.entries.forEach { constraint ->
                        FilterChip(
                            selected = draft.networkConstraint == constraint,
                            onClick = { draft = draft.copy(networkConstraint = constraint) },
                            label = { Text(constraint.label) }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                RangeRow(
                    title = "本地归档保留",
                    subtitle = "上传后本地保留最近的归档数量",
                    chips = CloudBackupManager.retentionOptions.map { "最近 $it 个" to it },
                    selected = draft.localArchiveRetention,
                    onSelect = { draft = draft.copy(localArchiveRetention = it) }
                )
                SwitchRow(
                    title = "上传成功后保留本地归档",
                    subtitle = "关闭后上传完成即删除本地压缩包",
                    checked = draft.keepLocalAfterUpload,
                    onCheckedChange = { draft = draft.copy(keepLocalAfterUpload = it) }
                )
            }

            SettingsSection(title = "文件命名", icon = Icons.Default.DriveFileRenameOutline, accent = accent) {
                CloudBackupFileNamePreset.entries.forEach { preset ->
                    OptionRow(
                        title = preset.label,
                        subtitle = CloudBackupManager.previewArchiveName(preset),
                        selected = draft.fileNamePreset == preset,
                        onClick = { draft = draft.copy(fileNamePreset = preset) }
                    )
                }
            }

            if (message.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        message,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    // 测试连接统一走这个弹窗：进度、成功、失败都在这里展示。
    ConnectionTestDialog(
        state = testState,
        onRetry = { onTest(draft) },
        onDismiss = onDismissTest
    )
}

@Composable
private fun SettingsSection(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(10.dp), color = accent.copy(alpha = 0.16f), modifier = Modifier.size(30.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = accent, modifier = Modifier.size(17.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
private fun OptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CloudField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    hint: String? = null,
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        supportingText = hint?.let { { Text(it, style = MaterialTheme.typography.labelSmall) } },
        singleLine = singleLine,
        shape = RoundedCornerShape(14.dp),
        visualTransformation = visualTransformation,
        trailingIcon = trailing
    )
}

@Composable
private fun RangeRow(
    title: String,
    subtitle: String,
    chips: List<Pair<String, Int>>,
    selected: Int,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            chips.forEach { (label, value) ->
                FilterChip(
                    selected = selected == value,
                    onClick = { onSelect(value) },
                    label = { Text(label) }
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            thumbContent = if (checked) {
                { Icon(Icons.Default.Check, null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
            } else null
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CloudBackupTutorialDialog(onDismiss: () -> Unit) {
    var expanded by remember { mutableIntStateOf(0) }
    val providers = listOf(
        Triple(
            Icons.Default.Cloud,
            "WebDAV",
            listOf(
                "准备支持 HTTPS 的 WebDAV 服务与应用专用密码",
                "填写服务根地址与远端目录",
                "点击测试连接，确认 PROPFIND 可访问该目录",
                "保存配置后选择项目范围并执行首次上传"
            )
        ),
        Triple(
            Icons.Default.Http,
            "自定义 HTTPS",
            listOf(
                "准备能接收 application/zip 的 HTTPS 接口",
                "确认接口使用 PUT 或 POST，并填写最终地址",
                "按接口要求配置 Basic 或 Bearer 鉴权",
                "测试端点后执行一次真实上传完成验收"
            )
        ),
        Triple(
            Icons.Default.Dns,
            "FTP / FTPS",
            listOf(
                "先选择传输协议：FTP（不加密）或 FTPS（TLS 加密）",
                "服务器地址只填 IP 或域名，不要带 ftp:// 前缀，例如 192.168.1.10",
                "端口单独填写；留空时 FTP 用 21、FTPS 用 990",
                "再填写远端目录、用户名与密码",
                "FTPS 会启用 TLS；普通 FTP 不加密，建议仅在可信网络使用",
                "点击右上角「测试」确认登录成功且远端目录可创建"
            )
        )
    )

    // 教程内容是多个可展开的服务商步骤，半展开时用户要上滑才能看到
    // 后面的条目，容易误以为只有前两项。
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Help, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("配置教程", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "三步完成云端备份接入",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                providers.forEachIndexed { index, (icon, title, steps) ->
                    val open = expanded == index
                    Surface(
                        onClick = { expanded = if (open) -1 else index },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Icon(
                                    if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (open) {
                                steps.forEachIndexed { stepIndex, step ->
                                    Row(verticalAlignment = Alignment.Top) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                            modifier = Modifier.size(20.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    "${stepIndex + 1}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Text(step, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "TLS 使用系统证书校验，重定向会被拒绝；存储空间由用户自行提供，应用不提供云存储。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(16.dp)
            ) { Text("知道了", fontWeight = FontWeight.Bold) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProjectSelectionDialog(projects: List<String>, selected: Set<String>, onDismiss: () -> Unit, onSave: (Set<String>) -> Unit) {
    var draft by remember(selected) { mutableStateOf(selected) }

    // 项目多选列表通常较长，半展开时会遮住确认按钮。
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Folder, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(24.dp))
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("选择备份项目", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "已选择 ${draft.size} / ${projects.size} 个",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { draft = projects.toSet() }) { Text("全选") }
                TextButton(onClick = { draft = emptySet() }) { Text("清空") }
            }

            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (projects.isEmpty()) {
                    Text(
                        "还没有可备份的项目",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                projects.forEach { project ->
                    val checked = project in draft
                    Surface(
                        onClick = { draft = if (checked) draft - project else draft + project },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                project,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) { Text("取消") }
                Button(
                    onClick = { onSave(draft) },
                    enabled = draft.isNotEmpty(),
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) { Text("保存 ${draft.size} 项", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

private fun maskedEndpoint(endpoint: String): String = runCatching {
    val uri = java.net.URI(endpoint)
    if (uri.host.isNullOrBlank()) "待配置" else "${uri.scheme}://${uri.host}${uri.path.orEmpty().take(24)}"
}.getOrDefault(if (endpoint.isBlank()) "待配置" else "已配置")

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L * 1024L -> "%.2f GB".format(bytes / 1024.0 / 1024.0 / 1024.0)
    bytes >= 1024L * 1024L -> "%.2f MB".format(bytes / 1024.0 / 1024.0)
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}

private fun formatDate(timestamp: Long): String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

// ============================================================================
// 连接测试状态与进度弹窗
// ============================================================================

/** 测试连接的三态模型：进行中 / 成功 / 失败，成功失败都带耗时。 */
private sealed interface ConnectionTestState {
    data object Idle : ConnectionTestState
    data object Running : ConnectionTestState
    data class Success(val message: String, val elapsedMs: Long) : ConnectionTestState
    data class Failure(val message: String, val elapsedMs: Long) : ConnectionTestState
}

/**
 * 连接测试弹窗。
 *
 * 进度与结果都收在同一个弹窗里：阶段图标做缩放淡入，结果卡片按成功/失败切换配色，
 * 底部提供重测与关闭，避免结果提示散落在页面底部。
 */
@Composable
private fun ConnectionTestDialog(
    state: ConnectionTestState,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    if (state is ConnectionTestState.Idle) return
    val success = state is ConnectionTestState.Success
    val failed = state is ConnectionTestState.Failure
    val accent = when {
        success -> Color(0xFF2E7D32)
        failed -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    if (state is ConnectionTestState.Idle) return
    AlertDialog(
        onDismissRequest = { if (state !is ConnectionTestState.Running) onDismiss() },
        icon = {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    success -> Icon(
                        Icons.Default.CheckCircle, null,
                        tint = accent, modifier = Modifier.size(30.dp)
                    )
                    failed -> Icon(
                        Icons.Default.ErrorOutline, null,
                        tint = accent, modifier = Modifier.size(30.dp)
                    )
                    else -> ExpressiveLoadingIndicator(
                        modifier = Modifier.size(30.dp),
                        contained = false,
                        color = accent
                    )
                }
            }
        },
        title = {
            Text(
                when {
                    success -> "连接测试成功"
                    failed -> "连接测试失败"
                    else -> "正在测试连接"
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    when (state) {
                        is ConnectionTestState.Running -> "正在探测服务器、校验凭据并检查远端目录…"
                        is ConnectionTestState.Success -> "服务器响应正常，可以保存配置并开始上传"
                        is ConnectionTestState.Failure -> "请检查地址、端口、凭据与网络后重试"
                        else -> ""
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                if (state is ConnectionTestState.Success || state is ConnectionTestState.Failure) {
                    val detail = if (state is ConnectionTestState.Success) state.message
                                 else (state as ConnectionTestState.Failure).message
                    val elapsed = if (state is ConnectionTestState.Success) state.elapsedMs
                                  else (state as ConnectionTestState.Failure).elapsedMs
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                detail.ifBlank { if (success) "连接成功" else "连接失败" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "耗时 $elapsed ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (state !is ConnectionTestState.Running) {
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        },
        dismissButton = {
            if (state !is ConnectionTestState.Running) {
                TextButton(onClick = onRetry) { Text("重新测试") }
            }
        },
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    )
}
