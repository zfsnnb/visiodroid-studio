package com.zfsn.visiodroidstudio.ui.editor.node

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.distinctUntilChanged

private data class NodeOutputLine(
    val key: String,
    val type: NodeEventType,
    val text: String
)

@Composable
fun NodeScriptTerminal(
    snapshot: NodeSessionSnapshot,
    visibleEvents: List<NodeSessionEvent>,
    isPaused: Boolean,
    unreadCount: Int,
    onStop: () -> Unit,
    onRestart: () -> Unit,
    onPauseToggle: () -> Unit,
    onClear: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        NodeTerminalOutput(visibleEvents, Modifier.weight(1f))
        NodeTerminalActions(
            isPaused = isPaused,
            unreadCount = unreadCount,
            onStop = onStop,
            onRestart = onRestart,
            onPauseToggle = onPauseToggle,
            onClear = onClear
        )
    }
}

@Composable
private fun NodeTerminalHeader(snapshot: NodeSessionSnapshot) {
    snapshot.status
}

@Composable
private fun NodeTerminalOutput(events: List<NodeSessionEvent>, modifier: Modifier = Modifier) {
    val lines = remember(events) {
        events.flatMap { event ->
            val text = when (event.type) {
                NodeEventType.STATUS -> "[系统] ${statusLabel(event.status ?: NodeSessionStatus.IDLE)}"
                NodeEventType.EXIT -> "[系统] 进程已退出${event.exitCode?.let { "，退出码 $it" }.orEmpty()}"
                else -> event.text
            }
            text.split('\n').let { splitLines ->
                if (splitLines.lastOrNull().isNullOrEmpty()) splitLines.dropLast(1) else splitLines
            }.mapIndexed { index, line -> NodeOutputLine("${event.sequence}:$index", event.type, line) }
        }
    }
    val listState = rememberLazyListState()
    var autoFollow by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress to listState.canScrollForward }
            .distinctUntilChanged()
            .collect { (scrolling, canScrollForward) ->
                if (scrolling) autoFollow = !canScrollForward
            }
    }
    LaunchedEffect(lines.size, autoFollow) {
        if (autoFollow && lines.isNotEmpty()) listState.scrollToItem(lines.lastIndex)
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface
    ) {
        if (lines.isEmpty()) {
            Text(
                "等待脚本输出…",
                modifier = Modifier.padding(20.dp),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                items(lines, key = NodeOutputLine::key) { line ->
                    Text(
                        text = line.text,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        ),
                        color = eventColor(line.type)
                    )
                }
            }
        }
    }
}

@Composable
private fun NodeTerminalActions(
    isPaused: Boolean,
    unreadCount: Int,
    onStop: () -> Unit,
    onRestart: () -> Unit,
    onPauseToggle: () -> Unit,
    onClear: () -> Unit,
) {
    BottomAppBar(
        modifier = Modifier.fillMaxWidth().height(64.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 3.dp,
        contentPadding = PaddingValues(horizontal = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TerminalAction(Icons.Default.Stop, "停止", onStop)
            TerminalAction(Icons.Default.Refresh, "重启", onRestart)
            TerminalAction(
                if (isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                if (isPaused) buildString {
                    append("恢复")
                    if (unreadCount > 0) append(" · 未读 $unreadCount")
                } else "暂停",
                onPauseToggle
            )
            TerminalAction(Icons.Default.DeleteSweep, "清空", onClear)
        }
    }
}

@Composable
private fun TerminalAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription = label)
    }
}

@Composable
private fun eventColor(type: NodeEventType): Color = when (type) {
    NodeEventType.STDOUT -> MaterialTheme.colorScheme.onSurface
    NodeEventType.STDERR -> MaterialTheme.colorScheme.tertiary
    NodeEventType.STATUS, NodeEventType.EXIT -> MaterialTheme.colorScheme.primary
    NodeEventType.ERROR -> MaterialTheme.colorScheme.error
}

private fun statusLabel(status: NodeSessionStatus): String = when (status) {
    NodeSessionStatus.IDLE -> "等待启动"
    NodeSessionStatus.STARTING -> "正在启动"
    NodeSessionStatus.RUNNING -> "运行中"
    NodeSessionStatus.STOPPING -> "正在停止"
    NodeSessionStatus.EXITED -> "已退出"
    NodeSessionStatus.FAILED -> "运行失败"
}
