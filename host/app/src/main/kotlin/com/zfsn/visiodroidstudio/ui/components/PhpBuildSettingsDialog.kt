package com.zfsn.visiodroidstudio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveButton
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveTextButton
import com.zfsn.visiodroidstudio.ProjectType

private val reservedEditorPorts = setOf(5500, 5501, 5502, 5503, 5504, 5510)

fun isAllowedShellPhpPort(port: Int): Boolean = port in 1024..65535 && port !in reservedEditorPorts

fun isRuntimeSettingsConfirmEnabled(
    includeRuntime: Boolean,
    phpPortInput: String,
    nodeIncludeRuntime: Boolean,
    nodePortInput: String,
    hasSelectedNodeAbi: Boolean
): Boolean {
    val phpPortIsValid = phpPortInput.toIntOrNull()?.let(::isAllowedShellPhpPort) == true
    val nodePortIsValid = nodePortInput.toIntOrNull()?.let(::isAllowedShellPhpPort) == true
    return (!includeRuntime || phpPortIsValid) &&
        (!nodeIncludeRuntime || nodePortIsValid && hasSelectedNodeAbi)
}

@Composable
fun PhpBuildSettingsDialog(
    projectType: ProjectType = ProjectType.WEB,
    includeRuntime: Boolean,
    includeDatabase: Boolean = false,
    includeCurrentDatabaseData: Boolean = false,
    phpPortInput: String,
    customRuntimeDir: String,
    pseudoStaticEnabled: Boolean = true,
    routerEntryFile: String = "index.php",
    nodeIncludeRuntime: Boolean = true,
    nodePortInput: String = "5520",
    supportedAbis: List<String> = emptyList(),
    installedAbis: Set<String> = emptySet(),
    selectedAbis: Set<String> = emptySet(),
    onIncludeRuntimeChange: (Boolean) -> Unit,
    onIncludeDatabaseChange: (Boolean) -> Unit = {},
    onIncludeCurrentDatabaseDataChange: (Boolean) -> Unit = {},
    onPortChange: (String) -> Unit,
    onCustomRuntimeDirChange: (String) -> Unit,
    onPseudoStaticEnabledChange: (Boolean) -> Unit = {},
    onRouterEntryFileChange: (String) -> Unit = {},
    onNodeIncludeRuntimeChange: (Boolean) -> Unit = {},
    onNodePortChange: (String) -> Unit = {},
    onAbiToggle: (String) -> Unit = {},
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val port = phpPortInput.toIntOrNull()
    val portError = when {
        phpPortInput.isBlank() -> "端口不能为空"
        port == null -> "请输入数字端口"
        port !in 1024..65535 -> "端口范围 1024-65535"
        port in reservedEditorPorts -> "该端口已被编辑器预览使用"
        else -> null
    }
    val nodePort = nodePortInput.toIntOrNull()
    val nodePortError = when {
        nodePortInput.isBlank() -> "端口不能为空"
        nodePort == null -> "请输入数字端口"
        nodePort !in 1024..65535 -> "端口范围 1024-65535"
        nodePort in reservedEditorPorts -> "该端口已被编辑器预览使用"
        else -> null
    }
    val abiError = if (nodeIncludeRuntime && selectedAbis.isEmpty()) "至少选择一个 ABI" else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("运行时设置") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "配置打包运行时与服务端口。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                RuntimeSection(title = "Node.js Runtime") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("注入 Node.js 运行库", fontWeight = FontWeight.SemiBold)
                            Text(
                                "随 APK 打包 Node.js runtime。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = nodeIncludeRuntime,
                            onCheckedChange = onNodeIncludeRuntimeChange,
                            modifier = Modifier.semantics { contentDescription = "切换 Node.js Runtime" },
                            thumbContent = if (nodeIncludeRuntime) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                            } else null
                        )
                    }
                    if (nodeIncludeRuntime) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = nodePortInput,
                                onValueChange = onNodePortChange,
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("Node.js 端口") },
                                singleLine = true,
                                isError = nodePortError != null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                supportingText = { Text(nodePortError ?: "默认 5520") }
                            )
                            HorizontalDivider()
                            Text("ABI 打包范围", fontWeight = FontWeight.SemiBold)
                            Text(
                                "选择已安装的目标 ABI。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            supportedAbis.forEach { abi ->
                                val installed = abi in installedAbis
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = abi in selectedAbis,
                                        onCheckedChange = { if (installed) onAbiToggle(abi) },
                                        enabled = installed
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(abi, fontWeight = FontWeight.Medium)
                                        Text(
                                            if (installed) "已安装，可打包" else "未安装，先到编译环境安装",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            abiError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
                RuntimeSection(title = "PHP Runtime") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("注入 PHP 运行库", fontWeight = FontWeight.SemiBold)
                            Text(
                                "检测到 PHP 文件时注入 runtime。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = includeRuntime,
                            onCheckedChange = onIncludeRuntimeChange,
                            modifier = Modifier.semantics { contentDescription = "切换 PHP Runtime" },
                            thumbContent = if (includeRuntime) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                            } else null
                        )
                    }
                    if (includeRuntime) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = phpPortInput,
                                onValueChange = onPortChange,
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("PHP 端口") },
                                singleLine = true,
                                isError = portError != null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                supportingText = { Text(portError ?: "默认 5511") }
                            )
                            if (projectType == ProjectType.PHP) {
                                HorizontalDivider()
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("启用 PHP 伪静态", fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "不存在的路径交给 PHP 入口脚本处理，支持常见前端路由。",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = pseudoStaticEnabled,
                                        onCheckedChange = onPseudoStaticEnabledChange,
                                        modifier = Modifier.semantics { contentDescription = "切换 PHP 伪静态" },
                                        thumbContent = if (pseudoStaticEnabled) {
                                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                                        } else null
                                    )
                                }
                                if (pseudoStaticEnabled) {
                                    OutlinedTextField(
                                        value = routerEntryFile,
                                        onValueChange = onRouterEntryFileChange,
                                        modifier = Modifier.fillMaxWidth(),
                                        label = { Text("伪静态入口脚本") },
                                        placeholder = { Text("index.php") },
                                        singleLine = true,
                                        supportingText = { Text("相对于项目 Web 根目录，例如 index.php 或 public/index.php") }
                                    )
                                }
                            }
                        }
                    }
                    if (projectType == ProjectType.PHP) {
                        HorizontalDivider()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("打包项目数据库", fontWeight = FontWeight.SemiBold)
                                Text("携带 MariaDB 运行时和初始化数据库结构。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = includeDatabase,
                                onCheckedChange = onIncludeDatabaseChange,
                                thumbContent = if (includeDatabase) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                                } else null,
                            )
                        }
                        if (includeDatabase) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("使用当前数据库数据和表", fontWeight = FontWeight.Medium)
                                    Text("将当前项目数据作为首次安装的初始快照。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Checkbox(checked = includeCurrentDatabaseData, onCheckedChange = onIncludeCurrentDatabaseDataChange)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            ExpressiveButton(
                onClick = onConfirm,
                enabled = isRuntimeSettingsConfirmEnabled(
                    includeRuntime = includeRuntime,
                    phpPortInput = phpPortInput,
                    nodeIncludeRuntime = nodeIncludeRuntime,
                    nodePortInput = nodePortInput,
                    hasSelectedNodeAbi = selectedAbis.isNotEmpty()
                )
            ) { Text("完成") }
        },
        dismissButton = {
            ExpressiveTextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun RuntimeSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        content()
    }
}
