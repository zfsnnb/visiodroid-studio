package com.rk.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.rk.file.FileObject
import com.rk.resources.strings
import com.rk.utils.logError
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch

/**
 * 全项目代码搜索对话框。
 *
 * 上游 `search/CodeSearchDialog.kt`（442 行）依赖 `SearchViewModel`
 * 与索引库，并支持索引/直接双策略切换、文件掩码输入、结果分组折叠。
 * VDS 只保留 direct 策略（见 [ProjectCodeSearch]），因此这里重写为
 * 一个精简对话框，行为覆盖上游的核心路径：
 *
 * - 输入即搜（回车触发），结果流式追加，边搜边显示
 * - 搜索中显示进度条，可随时改词重搜（自动取消上一次）
 * - 结果复用上游的 [CodeItemRow]，含语法高亮片段与行列号
 * - 点击结果跳转到对应文件的对应位置（走 `CodeItem.onClick`）
 * - 结果数上限 500 条，避免超大项目卡死 UI
 *
 * @param projectRoot 搜索根目录
 * @param openPaths 已在编辑器打开的文件路径（这些文件跳过磁盘搜索）
 * @param onDismiss 关闭对话框
 */
@Composable
fun CodeSearchDialog(
    projectRoot: FileObject,
    openPaths: Set<String> = emptySet(),
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var submittedQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    val results = remember { mutableStateListOf<CodeItem>() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(submittedQuery) {
        results.clear()
        if (submittedQuery.isBlank()) {
            isSearching = false
            return@LaunchedEffect
        }
        isSearching = true
        ProjectCodeSearch
            .search(
                context = context,
                projectRoot = projectRoot,
                query = submittedQuery,
                openPaths = openPaths,
            )
            .catch { logError(it, "Code search failed") }
            .onCompletion { isSearching = false }
            .collect { item ->
                if (results.size < MAX_RESULTS) results.add(item)
            }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(strings.search_code)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(strings.search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                        onSearch = { submittedQuery = query },
                    ),
                )

                if (isSearching) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (submittedQuery.isNotBlank()) {
                    Text(
                        text = "${results.size}" + if (results.size >= MAX_RESULTS) "+" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (results.isEmpty() && isSearching) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator()
                    }
                }

                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(results) { item ->
                        CodeItemRow(
                            item = item,
                            onClick = {
                                scope.launch { item.onClick() }
                                onDismiss()
                            },
                            paddingValues = PaddingValues(vertical = 2.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { submittedQuery = query }, enabled = query.isNotBlank()) {
                Text(stringResource(strings.search))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(strings.cancel)) }
        },
        modifier = Modifier.padding(vertical = 8.dp),
    )
}

private const val MAX_RESULTS = 500
