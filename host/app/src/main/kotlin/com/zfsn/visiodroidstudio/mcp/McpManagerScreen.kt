package com.zfsn.visiodroidstudio.mcp

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zfsn.visiodroidstudio.manager.ProjectListItem
import com.zfsn.visiodroidstudio.manager.ProjectManager
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch
import com.zfsn.visiodroidstudio.ui.settings.PreferenceDivider
import com.zfsn.visiodroidstudio.ui.settings.PreferenceLayout
import com.zfsn.visiodroidstudio.ui.settings.PreferenceTemplate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun McpManagerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val projectManager = remember { ProjectManager(context) }
    val projects by projectManager.projectListFlow.collectAsState()
    val connection by McpServerController.state.collectAsState()
    var selectedProjectPath by remember { mutableStateOf<String?>(null) }
    var launcherEnabled by remember { mutableStateOf(McpFeatureSettings.isLauncherEnabled(context)) }
    var projectMenuEnabled by remember { mutableStateOf(McpFeatureSettings.isProjectMenuEnabled(context)) }
    var portText by remember { mutableStateOf(McpFeatureSettings.getPort(context).toString()) }
    val configuredPort = McpFeatureSettings.validatePort(portText)
    var failureDialogShownFor by remember { mutableStateOf<String?>(null) }
    var showTools by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { projectManager.syncLocalProjects() }
    LaunchedEffect(projects) {
        if (selectedProjectPath == null || projects.none { it.path == selectedProjectPath }) {
            selectedProjectPath = projects.firstOrNull()?.path
        }
    }

    PreferenceLayout(
        label = "MCP 管理器",
        onBack = onBack,
        actions = {
            IconButton(onClick = { showTools = true }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.Build, contentDescription = "可用工具")
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val activeConnection = connection
            val canRetry = activeConnection?.state == McpServiceState.FAILED
            val isStopping = activeConnection?.state == McpServiceState.STOPPING
            McpSectionCard(title = "服务与项目") {
                McpStatusCard(activeConnection)
                PreferenceDivider()
                OutlinedTextField(
                    value = activeConnection?.port?.toString() ?: portText,
                    onValueChange = { value ->
                        if (activeConnection == null && value.all(Char::isDigit)) {
                            portText = value.take(5)
                            McpFeatureSettings.validatePort(portText)?.let { McpFeatureSettings.setPort(context, it) }
                        }
                    },
                    label = { Text("固定端口") },
                    supportingText = {
                        Text(if (activeConnection == null) "有效范围 1024..65535" else "停止服务后可修改端口")
                    },
                    isError = activeConnection == null && McpFeatureSettings.validatePort(portText) == null,
                    enabled = activeConnection == null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                )
                PreferenceDivider()
                PreferenceTemplate(
                    title = { Text("授权项目") },
                    description = { Text("选择一个项目，本次服务仅允许访问该项目。") },
                )
                if (projects.isEmpty()) {
                    PreferenceDivider()
                    PreferenceTemplate(title = { Text("当前没有可授权项目") })
                } else {
                    projects.forEach { project ->
                        PreferenceDivider(startIndent = 64.dp)
                        McpProjectOption(project, selectedProjectPath == project.path) {
                            selectedProjectPath = project.path
                        }
                    }
                }
                activeConnection?.let {
                    PreferenceDivider()
                    McpConnectionCard(it, context)
                }
                PreferenceDivider()
                if (activeConnection == null || canRetry) {
                    Button(
                        onClick = { selectedProjectPath?.let { McpServerController.start(context, it) } },
                        enabled = selectedProjectPath != null && configuredPort != null,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Text(if (canRetry) "重新启动 MCP 服务" else "启动 MCP 服务")
                    }
                    if (activeConnection != null) {
                        OutlinedButton(
                            onClick = { McpServerController.stop(context) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null)
                            Text("停止 MCP 服务")
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = { McpServerController.stop(context) },
                        enabled = !isStopping,
                        modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Text(if (activeConnection.state == McpServiceState.READY) "停止 MCP 服务" else "中断启动")
                    }
                }
            }
            McpSectionCard(title = "入口设置") {
                McpPreferenceRow(
                    title = "显示独立桌面图标",
                    description = "在系统桌面显示 VDS MCP 快捷入口",
                    checked = launcherEnabled,
                    onCheckedChange = {
                        launcherEnabled = it
                        McpFeatureSettings.setLauncherEnabled(context, it)
                    }
                )
                PreferenceDivider()
                McpPreferenceRow(
                    title = "在项目长按菜单中显示",
                    description = "显示“启动 MCP 服务”快捷操作",
                    checked = projectMenuEnabled,
                    onCheckedChange = {
                        projectMenuEnabled = it
                        McpFeatureSettings.setProjectMenuEnabled(context, it)
                    }
                )
            }
        }
    }
    if (showTools) McpToolsDialog(onDismiss = { showTools = false })

    val failedConnection = connection?.takeIf { it.state == McpServiceState.FAILED }
    if (failedConnection != null && failureDialogShownFor != failedConnection.sessionId) {
        McpStartupFailureDialog(
            connection = failedConnection,
            onCopy = {
                val diagnostic = buildString {
                    failedConnection.diagnosticCode?.let { appendLine("诊断码: $it") }
                    failedConnection.error?.let { appendLine("错误: $it") }
                    val info = McpDiagnostics.lastDiagnosticInfo
                    if (info.isNotBlank()) append(info)
                }
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("MCP 诊断信息", diagnostic))
                Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
            },
            onRetry = {
                failureDialogShownFor = failedConnection.sessionId
                McpDiagnostics.clear()
                selectedProjectPath?.let { McpServerController.start(context, it) }
            },
            onDismiss = {
                failureDialogShownFor = failedConnection.sessionId
            }
        )
    }
}

@Composable
private fun McpSectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Text(
            title,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        PreferenceDivider()
        Column(content = content)
    }
}

@Composable
private fun McpToolsDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("可用工具 ${McpToolRegistry.toolNames.size} 个") },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                McpToolRegistry.toolNames.groupBy(::mcpToolCategory).toSortedMap().forEach { (category, names) ->
                    item(key = "category-$category") { McpToolCategorySection(category) }
                    items(names.sorted(), key = { "tool-$it" }) { name ->
                        Column(Modifier.fillMaxWidth().padding(start = 8.dp)) {
                            Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(mcpToolDescription(name), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("关闭") }
        }
    )
}

@Composable
private fun McpToolCategorySection(category: String) {
    Text(category, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

private fun mcpToolCategory(name: String): String = when {
    name.startsWith("read") || name.startsWith("list") -> "读取"
    name.startsWith("write") || name.contains("patch") || name.contains("replace") -> "编辑"
    name.startsWith("search") -> "搜索"
    else -> "项目"
}

private fun mcpToolDescription(name: String): String = when (name) {
    "project_info" -> "查看当前授权项目信息"
    "list_files", "list_directory", "directory_tree" -> "浏览授权项目内的目录与文件"
    "read_file", "read_files", "read_file_head_tail", "read_file_range", "batch_read_ranges" -> "批量范围读取，按总量限制读取文本"
    "write_file", "apply_patch", "batch_patch", "replace_text" -> "按版本校验原子修改文本"
    "create_directory", "create_directories" -> "在授权项目内创建目录"
    "move_path", "copy_file" -> "在授权项目内移动或复制文件"
    "search_text", "search_paths", "search_definitions" -> "在授权项目内搜索内容或路径"
    "file_info", "file_hash", "text_stats", "compare_files", "list_recent_files" -> "读取文件状态与差异信息"
    "list_project_diagnostics", "project_config_summary", "project_dependency_summary" -> "只读汇总项目结构与配置"
    "write_template" -> "安全替换变量并创建模板文件"
    "read_json", "write_json" -> "解析或按版本写入 JSON 对象"
    "delete_path" -> "文件删除，按版本约束删除授权项目内路径"
    else -> "受授权项目范围和输入预算保护的项目工具"
}

@Composable
private fun McpProjectOption(project: ProjectListItem, selected: Boolean, onClick: () -> Unit) {
    PreferenceTemplate(
        modifier = Modifier.clickable(onClick = onClick),
        title = { Text(project.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        description = { Text(project.path, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        startWidget = { Icon(Icons.Default.Folder, contentDescription = null) },
        endWidget = { RadioButton(selected = selected, onClick = onClick) },
    )
}

@Composable
private fun McpConnectionCard(connection: McpConnectionState, context: Context) {
    PreferenceTemplate(
            title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Hub, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    when {
                        connection.error != null -> "服务启动失败"
                        connection.running -> "服务已就绪"
                        else -> connection.stageLabel()
                    },
                    modifier = Modifier.padding(start = 8.dp),
                    fontWeight = FontWeight.Bold
                )
            }
            },
            description = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            connection.takeIf { it.running }?.let {
                McpCopyRow("Endpoint", it.endpoint, context)
            }
            if (connection.isStarting) {
                Text(
                    "当前阶段：${connection.stageLabel()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            connection.diagnosticCode?.let { code ->
                Text(
                    "诊断码：$code",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            connection.error?.let { error ->
                Text(
                    error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (connection.state == McpServiceState.FAILED) {
                mcpDiagnosticHint(connection.diagnosticCode)?.let { hint ->
                    Text(
                        hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
                }
            },
    )
}

private fun McpConnectionState.stageLabel(): String = when (state) {
    McpServiceState.DISPATCHING -> "正在分发启动请求…"
    McpServiceState.ENGINE_CREATING -> "正在创建引擎…"
    McpServiceState.BINDING -> "正在绑定端口…"
    McpServiceState.STOPPING -> "正在停止…"
    McpServiceState.FAILED -> "启动失败"
    McpServiceState.READY -> "服务已就绪"
}

private fun mcpDiagnosticHint(code: String?): String? = when (code) {
    "runtime_linkage_failed" -> "建议：已自动重试，如持续失败请查看诊断弹窗详情或检查应用完整性。"
    "engine_bind_failed" -> "建议：端口可能被占用或网络异常，请在设置中更换 MCP 端口后重试。"
    "startup_timeout" -> "建议：设备负载过高，请关闭后台应用后重试。"
    "engine_readiness_failed" -> "建议：引擎端口解析失败，请重试或重启应用。"
    "engine_factory_failed" -> "建议：引擎创建失败，请重启应用后重试。"
    else -> null
}

@Composable
private fun McpStartupFailureDialog(
    connection: McpConnectionState,
    onCopy: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("MCP 服务启动失败", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                connection.diagnosticCode?.let { code ->
                    Text(
                        "诊断码：$code",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                connection.error?.let { error ->
                    Text(
                        "错误：$error",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val diagnosticInfo = McpDiagnostics.lastDiagnosticInfo
                if (diagnosticInfo.isNotBlank()) {
                    Text(
                        "完整诊断信息：",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        diagnosticInfo,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .heightIn(max = 240.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onRetry) { Text("重试") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onCopy) { Text("复制诊断信息") }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        }
    )
}

@Composable
private fun McpCopyRow(label: String, value: String, context: Context) {
    Row(modifier = Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText(label, value))
            Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
        }) {
            Icon(Icons.Default.ContentCopy, contentDescription = "复制 $label", modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun McpStatusCard(connection: McpConnectionState?) {
    McpNoticeCard(
        icon = if (connection == null) Icons.Default.Info else Icons.Default.Hub,
        text = when {
            connection == null -> "服务已停止"
            connection.error != null -> connection.error.orEmpty()
            connection.running -> "服务已就绪"
            else -> connection?.stageLabel() ?: "正在启动服务"
        }
    )
}

@Composable
private fun McpNoticeCard(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    PreferenceTemplate(
        title = { Text(text) },
        startWidget = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
    )
}

@Composable
private fun McpPreferenceRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    PreferenceTemplate(
        modifier = Modifier.clickable { onCheckedChange(!checked) },
        title = { Text(title) },
        description = { Text(description) },
        endWidget = { ExpressiveSwitch(checked = checked, onCheckedChange = null) },
    )
}
