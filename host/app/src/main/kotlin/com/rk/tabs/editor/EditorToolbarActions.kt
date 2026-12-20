package com.rk.tabs.editor

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.rk.commands.ActionContext
import com.rk.commands.KeybindingsManager
import com.rk.commands.ToggleableCommand
import com.rk.commands.ToolbarConfiguration
import com.rk.components.XedDropdownMenuItem
import com.rk.components.compose.utils.holdable
import com.rk.icons.Icon
import com.rk.icons.XedIcon
import com.rk.resources.strings
import kotlin.math.min

/**
 * 命令系统的溢出菜单条目。
 *
 * VDS 的编辑器顶栏已有固定的五个主操作按钮（终端/撤销/重做/预览/保存），
 * 空间不足以再放一排命令按钮，因此把 [ToolbarConfiguration.editorCommands]
 * 渲染成「更多」菜单里的条目。交互特性与 [EditorToolbarActions] 的溢出菜单一致：
 * 显示图标、标签、快捷键组合，`ToggleableCommand` 开启时高亮，禁用态置灰。
 *
 * @param onDismiss 点击条目后关闭宿主菜单
 */
@Composable
fun EditorCommandMenuItems(onDismiss: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val commands by remember { derivedStateOf { ToolbarConfiguration.editorCommands } }

    commands.filter { it.isSupported() }.forEach { command ->
        val keyCombination = KeybindingsManager.getKeyCombinationForCommand(command)
        val displayKeyCombination = keyCombination?.getDisplayName()

        XedDropdownMenuItem(
            enabled = command.isEnabled(),
            text = {
                Text(
                    text = command.getLabel(),
                    color =
                        if (command is ToggleableCommand && command.isOn()) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.Unspecified
                        },
                )
            },
            onClick = {
                command.performCommand(ActionContext(activity))
                onDismiss()
            },
            leadingIcon = {
                XedIcon(
                    command.getIcon(),
                    contentDescription = command.getLabel(),
                    tint =
                        if (command is ToggleableCommand && command.isOn()) {
                            MaterialTheme.colorScheme.primary
                        } else LocalContentColor.current,
                )
            },
            trailingIcon =
                displayKeyCombination?.let {
                    {
                        Text(
                            modifier = Modifier.padding(start = 4.dp),
                            text = it,
                            maxLines = 1,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
        )
    }
}

@Composable
fun EditorToolbarActions(modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    val activity = LocalActivity.current ?: return

    val allActions by remember { derivedStateOf { ToolbarConfiguration.editorCommands } }

    BoxWithConstraints(modifier = modifier) {
        val itemWidth = 64.dp
        val availableWidth = maxWidth - 48.dp
        val maxVisibleCount = (availableWidth / itemWidth).toInt().coerceAtLeast(0)

        val visibleActions = allActions.filter { it.isSupported() }

        var actualVisibleCount = min(visibleActions.size, maxVisibleCount)

        // 保证溢出菜单里不会只剩一项
        if (visibleActions.size - actualVisibleCount == 1) {
            actualVisibleCount += 1
        }

        val toolbarActions = visibleActions.take(actualVisibleCount)
        val dropdownActions = visibleActions.drop(actualVisibleCount)

        Row(horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            toolbarActions.forEach { command ->
                IconButton(
                    onClick = { /* 由 holdable modifier 处理 */ },
                    modifier =
                        Modifier.size(48.dp).holdable(
                            enabled = command.isEnabled(),
                            repeatOnHold = command.repeatOnHold,
                            onLongClick = { command.onLongClick(ActionContext(activity)) },
                            onClick = { command.performCommand(ActionContext(activity)) },
                        ),
                    enabled = command.isEnabled(),
                    colors =
                        IconButtonDefaults.iconButtonColors().let {
                            if (command is ToggleableCommand && command.isOn())
                                it.copy(
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    disabledContentColor = MaterialTheme.colorScheme.primary,
                                )
                            else it
                        },
                ) {
                    XedIcon(
                        icon = if (command.preferText) Icon.TextIcon(command.getLabel()) else command.getIcon(),
                        contentDescription = command.getLabel(),
                    )
                }
            }

            if (dropdownActions.isNotEmpty()) {
                Box(modifier = Modifier.wrapContentSize(Alignment.TopEnd)) {
                    IconButton(onClick = { expanded = true }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.MoreVert, stringResource(strings.more))
                    }

                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        dropdownActions.forEach { command ->
                            val keyCombination = KeybindingsManager.getKeyCombinationForCommand(command)
                            val displayKeyCombination = keyCombination?.getDisplayName()

                            XedDropdownMenuItem(
                                enabled = command.isEnabled(),
                                text = {
                                    Text(
                                        text = command.getLabel(),
                                        color =
                                            if (command is ToggleableCommand && command.isOn()) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                Color.Unspecified
                                            },
                                    )
                                },
                                onClick = {
                                    command.performCommand(ActionContext(activity))
                                    expanded = false
                                },
                                leadingIcon = {
                                    XedIcon(
                                        command.getIcon(),
                                        contentDescription = command.getLabel(),
                                        tint =
                                            if (command is ToggleableCommand && command.isOn()) {
                                                MaterialTheme.colorScheme.primary
                                            } else LocalContentColor.current,
                                    )
                                },
                                trailingIcon =
                                    displayKeyCombination?.let {
                                        {
                                            Text(
                                                modifier = Modifier.padding(start = 4.dp),
                                                text = it,
                                                maxLines = 1,
                                                fontFamily = FontFamily.Monospace,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    },
                            )
                        }
                    }
                }
            }
        }
    }
}
