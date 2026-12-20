package com.zfsn.visiodroidstudio.ui.editor.database

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveWavyProgressIndicator
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProjectDatabaseDialog(projectDir: File, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val manager = remember(projectDir) { ProjectDatabaseManager(projectDir) }
    val runtime = remember(projectDir) { ProjectDatabaseRuntime(context.applicationContext, projectDir) }
    val initial = remember(projectDir) { manager.readConfig() ?: ProjectDatabaseConfig() }
    val scope = rememberCoroutineScope()
    var portText by remember(projectDir) { mutableStateOf(initial.port.toString()) }
    var databaseName by remember(projectDir) { mutableStateOf(initial.databaseName) }
    var username by remember(projectDir) { mutableStateOf(initial.username) }
    var status by remember(projectDir) { mutableStateOf(runtime.status()) }
    var message by remember(projectDir) { mutableStateOf(status.detail) }
    var initializing by remember(projectDir) { mutableStateOf(false) }
    val runtimeDownloadState by runtime.runtimeState.collectAsState()
    val runtimeBusy = runtimeDownloadState is MariaDbRuntimeRepository.State.Downloading ||
        runtimeDownloadState is MariaDbRuntimeRepository.State.Verifying ||
        runtimeDownloadState is MariaDbRuntimeRepository.State.Extracting ||
        runtimeDownloadState is MariaDbRuntimeRepository.State.Installing

    fun requestedConfig() = ProjectDatabaseConfig(
        port = portText.toIntOrNull() ?: 0,
        databaseName = databaseName,
        username = username,
    )

    fun initializeDatabase() {
        if (runtimeBusy || initializing) return
        val requested = requestedConfig()
        val validation = manager.validate(requested)
        if (!validation.isValid) {
            message = validation.message
            return
        }
        scope.launch {
            initializing = true
            try {
                runCatching { withContext(Dispatchers.IO) { runtime.initialize(requested) } }
                    .onSuccess {
                        status = runtime.status()
                        message = "MariaDB 10.11.4 初始化系统表、字符集和 PHP 示例已生成"
                    }
                    .onFailure { message = it.message.orEmpty() }
            } finally {
                initializing = false
            }
        }
    }

    fun refresh() {
        scope.launch { status = withContext(Dispatchers.IO) { runtime.status() }; message = status.detail }
    }

    AlertDialog(
        onDismissRequest = { if (!initializing) onDismiss() },
        title = { Text("项目数据库") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "每个项目使用独立的 .vds/database 目录，服务仅监听 127.0.0.1。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("MariaDB 端口") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = databaseName,
                    onValueChange = { databaseName = it.take(64) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("数据库名") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.take(64) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("用户名") },
                    singleLine = true,
                )
                HorizontalDivider()
                Text("PHP PDO / MySQLi", fontWeight = FontWeight.SemiBold)
                Text(
                    ".vds/database/php/pdo.php\n.vds/database/php/mysqli.php",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("MariaDB 运行资产", fontWeight = FontWeight.SemiBold)
                Text(
                    message,
                    fontSize = 12.sp,
                    color = if (status.runtimeAvailable || !status.initialized) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
                MariaDbRuntimeDownloadStatus(
                    state = runtimeDownloadState,
                    onCancel = runtime::cancelRuntimeDownload,
                    onRetry = ::initializeDatabase,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = !runtimeBusy && !initializing,
                        onClick = ::initializeDatabase,
                    ) { Text("初始化数据库") }
                    OutlinedButton(modifier = Modifier.weight(1f), onClick = { refresh() }) { Text("刷新状态") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = status.initialized && status.runtimeAvailable && !status.running && !runtimeBusy && !initializing,
                        onClick = {
                            scope.launch {
                                status = withContext(Dispatchers.IO) { runtime.start() }
                                message = if (status.runtimeAvailable) "数据库服务启动请求已提交" else status.detail
                            }
                        },
                    ) { Text("启动服务") }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        enabled = status.running,
                        onClick = { runtime.stop(); refresh() },
                    ) { Text("停止服务") }
                }
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = status.initialized && status.runtimeAvailable && !runtimeBusy && !initializing,
                    onClick = {
                        scope.launch {
                            message = "正在执行 PDO/MySQLi 连接测试..."
                            runCatching { withContext(Dispatchers.IO) { runtime.testConnection(requestedConfig()) } }
                                .onSuccess { message = it; status = runtime.status() }
                                .onFailure { message = it.message.orEmpty() }
                        }
                    },
                ) { Text("连接测试") }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !initializing,
                modifier = Modifier.padding(horizontal = 4.dp),
            ) { Text("完成") }
        },
    )
}

@Composable
private fun MariaDbRuntimeDownloadStatus(
    state: MariaDbRuntimeRepository.State,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
) {
    val progress = when (state) {
        is MariaDbRuntimeRepository.State.Downloading -> state.downloadedBytes.toFloat() / state.totalBytes.coerceAtLeast(1L)
        is MariaDbRuntimeRepository.State.Verifying -> 0.9f
        is MariaDbRuntimeRepository.State.Extracting -> 0.94f
        is MariaDbRuntimeRepository.State.Installing -> 0.98f
        is MariaDbRuntimeRepository.State.Ready -> 1f
        else -> 0f
    }
    val phase = when (state) {
        is MariaDbRuntimeRepository.State.Idle -> "等待下载 MariaDB 10.11.4 运行时"
        is MariaDbRuntimeRepository.State.Downloading -> "正在下载 MariaDB 10.11.4"
        is MariaDbRuntimeRepository.State.Verifying -> "正在校验 ZIP 大小与 SHA-256"
        is MariaDbRuntimeRepository.State.Extracting -> "正在安全解压运行时"
        is MariaDbRuntimeRepository.State.Installing -> "正在安装并发布运行时"
        is MariaDbRuntimeRepository.State.Ready -> "MariaDB 10.11.4 运行时已就绪"
        is MariaDbRuntimeRepository.State.Failed -> state.message
        is MariaDbRuntimeRepository.State.Cancelled -> "MariaDB 运行时下载已取消"
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(phase, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        if (state is MariaDbRuntimeRepository.State.Downloading ||
            state is MariaDbRuntimeRepository.State.Verifying ||
            state is MariaDbRuntimeRepository.State.Extracting ||
            state is MariaDbRuntimeRepository.State.Installing
        ) {
            ExpressiveWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
        if (state is MariaDbRuntimeRepository.State.Downloading) {
            val percent = (progress * 100f).coerceIn(0f, 100f)
            Text(
                "已下载 ${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)}  " +
                    String.format(Locale.US, "%.1f%%", percent) + "  ${formatBytes(state.bytesPerSecond)}/s",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = onCancel) { Text("取消下载") }
        }
        if (state is MariaDbRuntimeRepository.State.Failed || state is MariaDbRuntimeRepository.State.Cancelled) {
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = onRetry) { Text("重试下载") }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.2f MiB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.US, "%.1f KiB", bytes / 1024.0)
    else -> "$bytes B"
}
