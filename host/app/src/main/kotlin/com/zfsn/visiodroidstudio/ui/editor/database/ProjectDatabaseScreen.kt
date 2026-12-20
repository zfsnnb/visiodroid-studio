package com.zfsn.visiodroidstudio.ui.editor.database

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveWavyProgressIndicator
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch
import com.zfsn.visiodroidstudio.ui.settings.PreferenceTemplate
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class DatabaseOperation { INITIALIZE, TEST_CONNECTION, REFRESH }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectDatabaseScreen(projectDir: File, onDismiss: () -> Unit, onOpenProjectFile: (File) -> Unit = {}) {
    val context = LocalContext.current
    val manager = remember(projectDir) { ProjectDatabaseManager(projectDir) }
    val runtime = remember(projectDir) { ProjectDatabaseRuntime(context.applicationContext, projectDir) }
    val initial = remember(projectDir) { manager.readConfig() ?: ProjectDatabaseConfig() }
    val scope = rememberCoroutineScope()
    var portText by remember(projectDir) { mutableStateOf(initial.port.toString()) }
    var databaseName by remember(projectDir) { mutableStateOf(initial.databaseName) }
    var username by remember(projectDir) { mutableStateOf(initial.username) }
    var selectedCharset by remember(projectDir) { mutableStateOf(initial.databaseCharset) }
    var charsetExpanded by remember(projectDir) { mutableStateOf(false) }
    var keepConnected by remember(projectDir) { mutableStateOf(initial.keepConnected) }
    var savingKeepConnected by remember(projectDir) { mutableStateOf(false) }
    var status by remember(projectDir) { mutableStateOf(runtime.status()) }
    var message by remember(projectDir) { mutableStateOf(status.detail) }
    var operationGeneration by remember(projectDir) { mutableStateOf(0L) }
    var activeOperation by remember(projectDir) { mutableStateOf<DatabaseOperation?>(null) }
    var diagnosticReport by remember(projectDir) { mutableStateOf<DatabaseDiagnosticReport?>(null) }
    var showDiagnostics by remember(projectDir) { mutableStateOf(false) }
    val downloadState by MariaDbRuntimeInstallCoordinator.state(context).collectAsState()
    val runtimeBusy = downloadState is MariaDbRuntimeRepository.State.Downloading ||
        downloadState is MariaDbRuntimeRepository.State.Verifying ||
        downloadState is MariaDbRuntimeRepository.State.Extracting ||
        downloadState is MariaDbRuntimeRepository.State.Installing

    LaunchedEffect(Unit) {
        MariaDbRuntimeInstallCoordinator.start(context)
    }

    fun requestedConfig() = ProjectDatabaseConfig(
        port = portText.toIntOrNull() ?: 0,
        databaseName = databaseName,
        username = username,
        charset = selectedCharset.charset,
        collation = selectedCharset.collation,
        keepConnected = keepConnected,
    )

    fun beginOperation(operation: DatabaseOperation): Long {
        if (savingKeepConnected) return -1L
        if (activeOperation != null) return -1L
        if (operation != DatabaseOperation.REFRESH) {
            diagnosticReport = null
            showDiagnostics = false
        }
        operationGeneration += 1
        activeOperation = operation
        return operationGeneration
    }

    fun isCurrentOperation(generation: Long): Boolean {
        if (operationGeneration != generation) return false
        return true
    }

    fun finishOperation(generation: Long) {
        if (isCurrentOperation(generation)) activeOperation = null
    }

    fun refresh() {
        val generation = beginOperation(DatabaseOperation.REFRESH)
        if (generation < 0L) return
        scope.launch {
            try {
                val refreshed = withContext(Dispatchers.IO) { runtime.status() }
                if (isCurrentOperation(generation)) {
                    status = refreshed
                    message = refreshed.detail
                }
            } finally {
                finishOperation(generation)
            }
        }
    }

    fun updateKeepConnected(enabled: Boolean) {
        if (savingKeepConnected || activeOperation != null) return
        if (enabled == keepConnected) return
        val previous = keepConnected
        keepConnected = enabled
        savingKeepConnected = true
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    DatabaseSessionCoordinator.setKeepConnected(context.applicationContext, projectDir, enabled)
                }
            }.onSuccess {
                status = runtime.status()
                message = if (enabled) "已开启后台连接" else "已关闭后台连接，当前数据库服务已释放"
            }.onFailure { error ->
                keepConnected = previous
                message = "后台连接设置保存失败：${error.message ?: "请稍后重试"}"
            }
            savingKeepConnected = false
        }
    }

    fun initialize() {
        if (runtimeBusy || activeOperation != null) return
        if (downloadState !is MariaDbRuntimeRepository.State.Ready) {
            MariaDbRuntimeInstallCoordinator.start(context)
            message = "正在准备 MariaDB 10.11.4 运行时"
            return
        }
        val requested = requestedConfig()
        diagnosticReport = null
        showDiagnostics = false
        val validation = manager.validate(requested)
        if (!validation.isValid) {
            message = validation.message
            return
        }
        val generation = beginOperation(DatabaseOperation.INITIALIZE)
        if (generation < 0L) return
        scope.launch {
            try {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val savedConfig = runtime.initialize(requested)
                        runtime.setKeepConnected(savedConfig.keepConnected)
                        savedConfig
                    }
                }
                    .onSuccess { savedConfig ->
                        if (isCurrentOperation(generation)) {
                            status = runtime.status()
                            message = "MariaDB 10.11.4 初始化完成"
                            diagnosticReport = null
                            showDiagnostics = false
                        }
                    }
                    .onFailure {
                        if (isCurrentOperation(generation)) {
                            message = "初始化失败，请查看诊断详情。"
                            diagnosticReport = runtime.latestDiagnosticReport
                        }
                    }
            } finally {
                finishOperation(generation)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("项目数据库") },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回编辑器")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                StatusCard("PHP 与 MariaDB 联动", listOf(
                    "PHP Runtime" to status.runtimeAvailable,
                    "MariaDB 服务" to status.running,
                    "PDO / MySQLi" to status.initialized,
                ))
            }
            item {
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionTitle(Icons.Default.Settings, "连接配置", "保存后会同步生成 my.cnf 与 PHP 连接文件")
                        OutlinedTextField(portText, { portText = it.filter(Char::isDigit).take(5) }, Modifier.fillMaxWidth(), label = { Text("MariaDB 端口") }, singleLine = true)
                        OutlinedTextField(databaseName, { databaseName = it.take(64) }, Modifier.fillMaxWidth(), label = { Text("数据库名") }, singleLine = true)
                        OutlinedTextField(username, { username = it.take(64) }, Modifier.fillMaxWidth(), label = { Text("用户名") }, singleLine = true)
                        ExposedDropdownMenuBox(
                            expanded = charsetExpanded,
                            onExpandedChange = { charsetExpanded = it },
                        ) {
                            OutlinedTextField(
                                value = selectedCharset.displayName,
                                onValueChange = {},
                                modifier = Modifier.menuAnchor().fillMaxWidth(),
                                readOnly = true,
                                label = { Text("字符集") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(charsetExpanded) },
                                singleLine = true,
                            )
                            ExposedDropdownMenu(
                                expanded = charsetExpanded,
                                onDismissRequest = { charsetExpanded = false },
                            ) {
                                DatabaseCharset.entries.forEach { charset ->
                                    DropdownMenuItem(
                                        text = { Text("${charset.displayName} · ${charset.collation}") },
                                        onClick = {
                                            selectedCharset = charset
                                            charsetExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                        Text(
                            "utf8mb4 支持中文和 emoji，推荐使用",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PreferenceTemplate(
                            modifier = Modifier.clickable(enabled = !savingKeepConnected) {
                                updateKeepConnected(!keepConnected)
                            },
                            enabled = !savingKeepConnected,
                            horizontalPadding = 0.dp,
                            title = { Text("保持后台连接", fontWeight = FontWeight.Medium) },
                            description = { Text("离开数据库页面后继续保持当前项目服务") },
                            endWidget = {
                                ExpressiveSwitch(
                                    checked = keepConnected,
                                    onCheckedChange = null,
                                    enabled = !savingKeepConnected,
                                )
                            },
                        )
                        Button(onClick = ::initialize, modifier = Modifier.fillMaxWidth(), enabled = !runtimeBusy && activeOperation == null) {
                            Text(if (status.initialized) "保存配置" else "初始化数据库")
                        }
                    }
                }
            }
            item {
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle(Icons.Default.Dns, "运行与诊断", "检查 MariaDB、PHP、PDO 和 MySQLi 的完整链路")
                        Text(message, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        RuntimeDownloadStatus(
                            downloadState,
                            { MariaDbRuntimeInstallCoordinator.cancel() },
                            { MariaDbRuntimeInstallCoordinator.start(context) },
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton({ refresh() }, Modifier.weight(1f), enabled = activeOperation == null) { Text("刷新状态") }
                            OutlinedButton({ onOpenProjectFile(manager.logFile) }, Modifier.weight(1f)) { Text("查看日志") }
                        }
                        OutlinedButton(
                            {
                                val generation = beginOperation(DatabaseOperation.TEST_CONNECTION)
                                if (generation < 0L) return@OutlinedButton
                                scope.launch {
                                    message = "正在检查 MariaDB、PHP、PDO 和 MySQLi..."
                                    try {
                                        runCatching {
                                            withContext(Dispatchers.IO) {
                                                val savedConfig = runtime.initialize(requestedConfig())
                                                 runtime.setKeepConnected(savedConfig.keepConnected)
                                                runtime.testConnection(savedConfig)
                                            }
                                        }
                                            .onSuccess {
                                                if (isCurrentOperation(generation)) {
                                                    message = it
                                                    diagnosticReport = null
                                                    showDiagnostics = false
                                                }
                                            }
                                            .onFailure {
                                                if (isCurrentOperation(generation)) {
                                                    message = "连接测试失败，请查看诊断详情。"
                                                    diagnosticReport = runtime.latestDiagnosticReport
                                                }
                                            }
                                        val refreshed = withContext(Dispatchers.IO) { runtime.status() }
                                        if (isCurrentOperation(generation)) status = refreshed
                                    } finally {
                                        finishOperation(generation)
                                    }
                                }
                            },
                            Modifier.fillMaxWidth(),
                            enabled = status.initialized && status.runtimeAvailable && !runtimeBusy && activeOperation == null,
                        ) { Text(if (activeOperation == DatabaseOperation.TEST_CONNECTION) "正在诊断" else "连接测试") }
                        if (diagnosticReport != null && activeOperation == null) {
                            OutlinedButton(
                                onClick = { showDiagnostics = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("查看诊断详情") }
                        }
                    }
                }
            }
            item {
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionTitle(Icons.Default.Code, "高级配置", "连接信息由上方表单保存，通常无需手动修改")
                        Text(
                            "数据库高级配置用于端口、字符集和服务行为；PHP 连接配置供项目代码读取。",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton({ onOpenProjectFile(manager.serverConfigFile) }, Modifier.weight(1f)) { Text("查看服务配置") }
                            OutlinedButton({ onOpenProjectFile(manager.configFile) }, Modifier.weight(1f)) { Text("查看连接配置") }
                        }
                    }
                }
            }
        }
    }
    if (showDiagnostics) {
        diagnosticReport?.let { report ->
            DatabaseDiagnosticDialog(report = report, onDismiss = { showDiagnostics = false })
        }
    }
}

@Composable
private fun DatabaseDiagnosticDialog(report: DatabaseDiagnosticReport, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val maxLogHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.5f).coerceAtMost(420.dp)
    var showComplete by remember(report) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("连接诊断") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = maxLogHeight).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ showComplete = false }, Modifier.weight(1f)) { Text("重点") }
                    OutlinedButton({ showComplete = true }, Modifier.weight(1f)) { Text("完整") }
                }
                SelectionContainer {
                    Text(
                        text = if (showComplete) report.copyText else report.focusedText,
                        modifier = Modifier.fillMaxWidth(),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    "复制前请检查并移除密码、令牌等敏感信息",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { clipboard.setText(AnnotatedString(report.copyText)) }) { Text("复制全部") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}

@Composable
private fun StatusCard(title: String, values: List<Pair<String, Boolean>>) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            values.forEach { (label, ready) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(label)
                    Icon(if (ready) Icons.Default.CheckCircle else Icons.Default.Circle, label, tint = if (ready) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, description: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RuntimeDownloadStatus(state: MariaDbRuntimeRepository.State, onCancel: () -> Unit, onRetry: () -> Unit) {
    val progress = MariaDbRuntimeInstallCoordinator.progress(state) / 100f
    val phase = MariaDbRuntimeInstallCoordinator.message(state)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(phase, fontSize = 12.sp)
        if (progress > 0f && progress < 1f) ExpressiveWavyProgressIndicator({ progress }, Modifier.fillMaxWidth())
        if (state is MariaDbRuntimeRepository.State.Downloading) {
            Text("已下载 ${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)} ${String.format(Locale.US, "%.1f%%", progress * 100)}", fontSize = 11.sp)
            OutlinedButton(onClick = onCancel, Modifier.fillMaxWidth()) { Text("取消下载") }
        }
        if (state is MariaDbRuntimeRepository.State.Failed || state is MariaDbRuntimeRepository.State.Cancelled) {
            OutlinedButton(onClick = onRetry, Modifier.fillMaxWidth()) { Text("重试下载") }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MiB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KiB", bytes / 1024.0)
    else -> "$bytes B"
}
