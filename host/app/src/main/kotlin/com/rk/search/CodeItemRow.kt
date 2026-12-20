package com.rk.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rk.resources.fillPlaceholders
import com.rk.resources.strings
import kotlinx.coroutines.launch

/**
 * 单条代码位置行。
 *
 * 原封搬迁自 Xed-Editor `core/main/.../search/CodeItemRow.kt`，
 * 去掉了上游的 `FileIcon`（依赖图标包）与 `addIf` 扩展（改为内联条件 Modifier）。
 */
@Composable
fun CodeItemRow(
    item: CodeItem,
    onClick: () -> Unit,
    paddingValues: PaddingValues = PaddingValues(start = 16.dp),
    leadingIcon: @Composable (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()

    Row(
        modifier =
            Modifier.fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(paddingValues)
                .let { if (item.isHidden) it.alpha(0.5f) else it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val textMeasurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val style = MaterialTheme.typography.bodySmall
        val measured = textMeasurer.measure(text = "000", style = style)

        val widthInDp = with(density) { measured.size.width.toDp() }

        Text(
            text = "${item.line + 1}",
            style = style,
            maxLines = 1,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            modifier = Modifier.width(widthInDp),
        )
        Spacer(modifier = Modifier.width(4.dp))

        val scrollState = rememberScrollState()
        Row(modifier = Modifier.weight(1f).padding(vertical = 8.dp).horizontalScroll(scrollState)) {
            Text(
                text = item.snippet.text,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = style,
                onTextLayout = { layoutResult ->
                    val highlightStart = item.snippet.highlight.startIndex
                    if (highlightStart < layoutResult.layoutInput.text.length) {
                        val box = layoutResult.getBoundingBox(highlightStart)
                        val targetScroll = (box.left - 16f).toInt().coerceAtLeast(0)
                        scope.launch { scrollState.scrollTo(targetScroll) }
                    }
                },
            )
        }

        Spacer(modifier = Modifier.width(16.dp))

        leadingIcon?.let {
            leadingIcon()
            Spacer(modifier = Modifier.width(16.dp))
        }
    }
}

/**
 * 多个定义 / 引用结果的选择对话框。
 *
 * 原封搬迁自 Xed-Editor `core/main/.../search/FindingsDialog.kt`，
 * 去掉了 `FileIcon` 与 `rememberNumberFormatter`（改为直接格式化计数）。
 */
@Composable
fun FindingsDialog(title: String, description: String, codeItems: List<CodeItem>, onFinish: () -> Unit) {
    val grouped = codeItems.groupBy { it.file.getAbsolutePath() }

    AlertDialog(
        onDismissRequest = onFinish,
        title = { Text(title) },
        text = {
            Column {
                Text(description.fillPlaceholders(codeItems.size.toString()))
                Spacer(modifier = Modifier.height(16.dp))

                LazyColumn {
                    grouped.forEach { (_, items) ->
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier =
                                    Modifier.let { if (items.first().isHidden) it.alpha(0.5f) else it }
                                        .padding(top = 8.dp, bottom = 4.dp),
                            ) {
                                Text(
                                    text =
                                        if (items.first().isOpen) {
                                            stringResource(strings.file_name_opened)
                                                .fillPlaceholders(items.first().file.getName())
                                        } else {
                                            items.first().file.getName()
                                        },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }

                        items(items) { item ->
                            CodeItemRow(
                                item = item,
                                paddingValues = PaddingValues(),
                                onClick = {
                                    item.onClick()
                                    onFinish()
                                },
                            )
                        }

                        item { Spacer(modifier = Modifier.height(8.dp)) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onFinish) { Text(stringResource(id = strings.cancel)) } },
    )
}
