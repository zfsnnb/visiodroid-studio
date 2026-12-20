package com.zfsn.visiodroidstudio.ui.editor.plugin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun PluginContributionStrip(
    modifier: Modifier = Modifier
) {
    val banners = PluginManager.editorBanners.filter { it.enabled }
    val notices = PluginManager.editorNotices.filter { it.enabled }
    val errors = PluginManager.loadErrors
    if (banners.isEmpty() && notices.isEmpty() && errors.isEmpty()) return
    val scope = rememberCoroutineScope()

    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (errors.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "插件加载提示",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        errors.take(3).forEach { error ->
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (errors.size > 3) {
                            Text(
                                text = "还有 ${errors.size - 3} 条错误未显示",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            notices.forEach { notice ->
                val noticeColor = when (notice.level.lowercase()) {
                    "error" -> MaterialTheme.colorScheme.errorContainer
                    "warning" -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.primaryContainer
                }
                Card(
                    onClick = { if (notice.callbackName != null) scope.launch { PluginManager.invokeEditorNotice(notice) } },
                    colors = CardDefaults.cardColors(containerColor = noticeColor)
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(notice.title, style = MaterialTheme.typography.titleSmall)
                        notice.message?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            if (banners.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = banners,
                        key = { "${it.pluginId}:${it.id}" }
                    ) { banner ->
                        Card(
                            modifier = Modifier.heightIn(min = 58.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = resolvePluginIcon(banner.icon),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = banner.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!banner.subtitle.isNullOrBlank()) {
                                        Text(
                                            text = banner.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!banner.actionLabel.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.padding(top = 2.dp))
                                        Button(onClick = { scope.launch { PluginManager.invokeBannerAction(banner) } }) {
                                            Text(text = banner.actionLabel)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PluginActionStrip(modifier: Modifier = Modifier) {
    val contextActions = PluginManager.contextActions.filter { it.enabled }
    val quickTasks = PluginManager.quickTasks.filter { it.enabled }
    if (contextActions.isEmpty() && quickTasks.isEmpty()) return
    val scope = rememberCoroutineScope()

    LazyRow(
        modifier = modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(contextActions, key = { "context:${it.pluginId}:${it.id}" }) { action ->
            Card(onClick = { scope.launch { PluginManager.invokeContextAction(action) } }) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(resolvePluginIcon(action.icon), contentDescription = null)
                    Text(action.title, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        items(quickTasks, key = { "task:${it.pluginId}:${it.id}" }) { task ->
            Card(
                onClick = { scope.launch { PluginManager.invokeQuickTask(task) } },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(resolvePluginIcon(task.icon), contentDescription = null)
                    Column(Modifier.padding(start = 6.dp)) {
                        Text(task.title, style = MaterialTheme.typography.labelLarge)
                        task.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PluginTopBarActionsRow(
    modifier: Modifier = Modifier
) {
    val actions = PluginManager.topBarActions.filter { it.enabled }
    if (actions.isEmpty()) return

    val scope = rememberCoroutineScope()
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(
            items = actions,
            key = { "${it.pluginId}:${it.id}" }
        ) { action ->
            Card(
                onClick = { scope.launch { PluginManager.invokeTopBarAction(action) } },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = resolvePluginIcon(action.icon),
                        contentDescription = null
                    )
                    Text(
                        text = action.title,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
fun PluginLoadedSummaryCard(
    modifier: Modifier = Modifier
) {
    val loaded = PluginManager.loadedPlugins
    val commands = PluginManager.commands
    val sidebars = PluginManager.sidebars
    val topBarActions = PluginManager.topBarActions
    val statusBarItems = PluginManager.statusBarItems
    val uiSlots = PluginManager.uiSlots
    val fabActions = PluginManager.fabActions
    val symbolKeys = PluginManager.symbolKeys

    Card(
        modifier = modifier,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "插件状态",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = "已加载：${loaded.count { it.enabled }} / ${loaded.size}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = "命令：${commands.size}  |  侧边栏：${sidebars.size}  |  顶栏按钮：${topBarActions.size}",
                style = MaterialTheme.typography.bodySmall
            )
            if (statusBarItems.isNotEmpty() || fabActions.isNotEmpty() || symbolKeys.isNotEmpty() || uiSlots.isNotEmpty()) {
                Text(
                    text = "状态栏：${statusBarItems.size}  |  FAB：${fabActions.size}  |  符号键：${symbolKeys.size}  |  插槽：${uiSlots.size}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
fun PluginOverflowMenuIcon(actionIcon: String?) {
    Icon(
        imageVector = resolvePluginIcon(actionIcon),
        contentDescription = null
    )
}

internal fun resolvePluginIcon(iconName: String?): ImageVector {
    if (iconName == null) return Icons.Filled.Extension
    // normalise: lowercase + strip spaces/underscores for flexible matching
    val key = iconName.lowercase().replace("_", "").replace(" ", "").replace("-", "")
    return when (key) {
        // ── code / dev ──────────────────────────────────────────────────
        "code" -> Icons.Filled.Code
        "build", "compile", "hammer" -> Icons.Filled.Build
        "playarrow", "play", "run" -> Icons.Filled.PlayArrow
        "save" -> Icons.Filled.Save
        "savealt", "savedown", "download" -> Icons.Filled.SaveAlt
        "search" -> Icons.Filled.Search
        "searchoff" -> Icons.Filled.SearchOff
        "copy", "contentcopy" -> Icons.Filled.ContentCopy
        "add", "plus", "create", "newfolder" -> Icons.Filled.Add
        "refresh", "reload" -> Icons.Filled.Refresh
        "close", "cancel", "x" -> Icons.Filled.Close
        "undo" -> Icons.Filled.Undo
        "redo" -> Icons.Filled.Redo
        "menu", "hamburger" -> Icons.Filled.Menu
        "morevert", "morehorizontal", "overflow", "threedots" -> Icons.Filled.MoreVert
        // ── ui / navigation ──────────────────────────────────────────────
        "settings", "gear", "preferences" -> Icons.Filled.Settings
        "tune", "sliders", "filter" -> Icons.Filled.Tune
        "palette", "color", "colorlens" -> Icons.Filled.Palette
        "info", "information" -> Icons.Filled.Info
        "warning", "warn", "alert" -> Icons.Filled.Warning
        "extension", "plugin", "puzzle" -> Icons.Filled.Extension
        "autoawesome", "sparkle", "magic", "star", "stars", "auto" -> Icons.Filled.AutoAwesome
        "formatlistnumbered", "linenumber", "linenumbers", "format" -> Icons.Filled.FormatListNumbered
        // ── file / folder ────────────────────────────────────────────────
        "folderopen", "folder", "directory", "openfolder" -> Icons.Filled.FolderOpen
        "description", "document", "file", "textfile" -> Icons.Filled.Description
        "bookmarkadd", "bookmark", "pin" -> Icons.Filled.BookmarkAdd
        // ── misc ─────────────────────────────────────────────────────────
        "wavinghand", "wave", "hello", "hi", "hand" -> Icons.Filled.AutoAwesome   // no WavingHand in Filled; use AutoAwesome as closest
        "arrowback", "back", "arrowleft", "left" -> Icons.Filled.ArrowBack
        "arrowforward", "arrowright", "right", "forward" -> Icons.Filled.ArrowForward
        "circle", "dot", "bullet" -> Icons.Filled.Circle
        "error", "bug", "fail" -> Icons.Filled.Error
        "checkmark", "check", "done", "success" -> Icons.Filled.CheckCircle
        "source", "git", "vcs" -> Icons.Filled.Code
        "widgets", "widget", "grid", "apps" -> Icons.Filled.Widgets
        "storage", "disk", "database", "db" -> Icons.Filled.Storage
        "textfields", "text", "abc", "textformat" -> Icons.Filled.Code
        // fallback
        else -> Icons.Filled.Extension
    }
}

private fun pluginContributionsAt(
    placement: PluginContributionPlacement,
    contextFlags: Set<String>
): List<PluginContribution> = PluginManager.contributions
    .asSequence()
    .filter { it.placement == placement && it.visible && it.visibleWhen.matchesPluginCondition(contextFlags) }
    .sortedWith(compareBy<PluginContribution> { it.order }.thenBy { it.pluginName }.thenBy { it.id })
    .toList()

private fun String?.matchesPluginCondition(contextFlags: Set<String>): Boolean {
    val condition = this?.trim()?.lowercase().orEmpty()
    if (condition.isEmpty() || condition == "always") return true
    return condition.split('|').any { alternative ->
        alternative.split('&').all { rawFlag ->
            val flag = rawFlag.trim()
            if (flag.startsWith('!')) flag.drop(1) !in contextFlags else flag in contextFlags
        }
    }
}

private fun PluginContribution.isEnabledFor(contextFlags: Set<String>): Boolean =
    enabled && enabledWhen.matchesPluginCondition(contextFlags)

@Composable
private fun pluginContributionColor(colorRole: String): Color = when (colorRole.lowercase()) {
    "error" -> MaterialTheme.colorScheme.error
    "warning", "tertiary" -> MaterialTheme.colorScheme.tertiary
    "secondary" -> MaterialTheme.colorScheme.secondary
    "surface" -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> MaterialTheme.colorScheme.primary
}

@Composable
fun PluginContributionIconActions(
    placement: PluginContributionPlacement,
    contextFlags: Set<String> = emptySet(),
    maxItems: Int = 3
) {
    val contributions = pluginContributionsAt(placement, contextFlags).take(maxItems)
    if (contributions.isEmpty()) return
    val scope = rememberCoroutineScope()
    contributions.forEach { item ->
        IconButton(
            enabled = item.isEnabledFor(contextFlags),
            onClick = { scope.launch { PluginManager.invokeContribution(item) } }
        ) {
            Icon(
                imageVector = resolvePluginIcon(item.icon),
                contentDescription = item.title,
                tint = pluginContributionColor(item.colorRole)
            )
        }
    }
}

@Composable
fun PluginContributionMenuItems(
    placement: PluginContributionPlacement,
    onDismiss: () -> Unit,
    contextFlags: Set<String> = emptySet()
) {
    val contributions = pluginContributionsAt(placement, contextFlags)
    if (contributions.isEmpty()) return
    val scope = rememberCoroutineScope()
    contributions.forEach { item ->
        DropdownMenuItem(
            text = { Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = {
                Icon(resolvePluginIcon(item.icon), contentDescription = null, tint = pluginContributionColor(item.colorRole))
            },
            enabled = item.isEnabledFor(contextFlags),
            onClick = {
                onDismiss()
                scope.launch { PluginManager.invokeContribution(item) }
            }
        )
    }
}

@Composable
fun PluginContributionBar(
    placement: PluginContributionPlacement,
    modifier: Modifier = Modifier,
    contextFlags: Set<String> = emptySet()
) {
    val contributions = pluginContributionsAt(placement, contextFlags)
    if (contributions.isEmpty()) return
    val scope = rememberCoroutineScope()
    LazyRow(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(end = 8.dp)
    ) {
        items(contributions, key = { "${placement.key}:${it.pluginId}:${it.id}" }) { item ->
            Surface(
                onClick = { scope.launch { PluginManager.invokeContribution(item) } },
                enabled = item.isEnabledFor(contextFlags),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(resolvePluginIcon(item.icon), contentDescription = null, tint = pluginContributionColor(item.colorRole))
                    Text(item.title, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
    }
}

/**
 * 底部状态栏注入（显示在编辑器底部，插件可在此展示信息标签）。
 * 放在符号栏下方或编辑器 Column 底部调用。
 */
@Composable
fun PluginStatusBar(modifier: Modifier = Modifier) {
    val items = PluginManager.statusBarItems.filter { it.enabled }
    if (items.isEmpty()) return

    val scope = rememberCoroutineScope()
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(end = 8.dp)
        ) {
            items(items = items, key = { "${it.pluginId}:${it.id}" }) { item ->
                val interactionSource = remember { MutableInteractionSource() }
                Row(
                    modifier = if (item.callbackName != null) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) { scope.launch { PluginManager.invokeStatusBarItem(item) } }
                    } else Modifier,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (item.icon != null) {
                        Icon(
                            imageVector = resolvePluginIcon(item.icon),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * 面包屑栏下方徽章注入（显示在面包屑右侧，用于状态提示）。
 * 内联到面包屑 Row 中调用，传入 rowScope。
 */
@Composable
fun PluginBreadcrumbBadges(modifier: Modifier = Modifier) {
    val badges = PluginManager.breadcrumbBadges.filter { it.enabled }
    if (badges.isEmpty()) return
    val scope = rememberCoroutineScope()
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        badges.forEach { badge ->
            val containerColor = when (badge.color?.lowercase()) {
                "error" -> MaterialTheme.colorScheme.errorContainer
                "primary" -> MaterialTheme.colorScheme.primaryContainer
                "warning" -> MaterialTheme.colorScheme.tertiaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            val contentColor = when (badge.color?.lowercase()) {
                "error" -> MaterialTheme.colorScheme.onErrorContainer
                "primary" -> MaterialTheme.colorScheme.onPrimaryContainer
                "warning" -> MaterialTheme.colorScheme.onTertiaryContainer
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            Card(
                onClick = { if (badge.callbackName != null) scope.launch { PluginManager.invokeBreadcrumbBadge(badge) } },
                colors = CardDefaults.cardColors(containerColor = containerColor),
                border = BorderStroke(0.5.dp, contentColor.copy(alpha = 0.3f))
            ) {
                Text(
                    text = badge.text,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * 插件注入的 FAB 按钮行（显示在编辑器右下角，AI FAB 上方）。
 */
@Composable
fun PluginFabRow(modifier: Modifier = Modifier) {
    val actions = PluginManager.fabActions.filter { it.enabled }
    if (actions.isEmpty()) return
    val scope = rememberCoroutineScope()
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.End
    ) {
        actions.forEach { action ->
            SmallFloatingActionButton(
                onClick = { scope.launch { PluginManager.invokeFabAction(action) } },
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ) {
                Icon(
                    imageVector = resolvePluginIcon(action.icon),
                    contentDescription = action.title
                )
            }
        }
    }
}


@Composable
fun PluginUiSlotStrip(
    anchor: String,
    modifier: Modifier = Modifier
) {
    val slots = PluginManager.uiSlots
        .asSequence()
        .filter { it.enabled && it.matchesAnchor(anchor) }
        .sortedWith(
            compareBy<PluginUiSlot> { it.priority }
                .thenBy { it.pluginName }
                .thenBy { it.id }
        )
        .toList()

    if (slots.isEmpty()) return

    val scope = rememberCoroutineScope()
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "插件注入 · $anchor",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            slots.take(4).forEach { slot ->
                Card(
                    onClick = {
                        if (!slot.callbackName.isNullOrBlank()) {
                            scope.launch { PluginManager.invokeUiSlot(slot) }
                        }
                    },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = resolvePluginIcon(slot.icon),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (slot.title.isBlank()) slot.pluginName else slot.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val secondLine = slot.subtitle ?: slot.text
                                if (!secondLine.isNullOrBlank()) {
                                    Text(
                                        text = secondLine,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (!slot.actionLabel.isNullOrBlank()) {
                                    Button(onClick = { if (!slot.callbackName.isNullOrBlank()) scope.launch { PluginManager.invokeUiSlot(slot) } }) {
                                        Text(text = slot.actionLabel)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (slots.size > 4) {
                Text(
                    text = "还有 ${slots.size - 4} 个注入项未显示",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun PluginCapabilityOverviewCard(modifier: Modifier = Modifier) {
    val loaded = PluginManager.loadedPlugins
    val counts = listOf(
        "顶部按钮" to PluginManager.topBarActions.size,
        "溢出菜单" to PluginManager.overflowMenuItems.size,
        "横幅" to PluginManager.editorBanners.size,
        "通用插槽" to PluginManager.uiSlots.size,
        "命令" to PluginManager.commands.size,
        "侧边栏" to PluginManager.sidebars.size,
        "状态栏" to PluginManager.statusBarItems.size,
        "符号键" to PluginManager.symbolKeys.size,
        "FAB" to PluginManager.fabActions.size,
        "徽章" to PluginManager.breadcrumbBadges.size,
        "通知" to PluginManager.editorNotices.size,
        "上下文动作" to PluginManager.contextActions.size,
        "快捷任务" to PluginManager.quickTasks.size
    )

    Card(
        modifier = modifier,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "当前开放的编辑器入口",
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = "已加载插件：${loaded.count { it.enabled }} / ${loaded.size}",
                style = MaterialTheme.typography.bodySmall
            )
            counts.forEach { (label, value) ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(text = label, style = MaterialTheme.typography.labelMedium)
                        Text(text = value.toString(), style = MaterialTheme.typography.titleMedium)
                    }
                }
                Spacer(modifier = Modifier.heightIn(min = 4.dp))
            }
        }
    }
}

internal fun PluginUiSlot.matchesAnchor(targetAnchor: String): Boolean {
    val tokens = anchor.split(',', '|')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return false
    return tokens.any { token ->
        when {
            token == "*" -> true
            token.endsWith("*") -> targetAnchor.startsWith(token.removeSuffix("*"))
            else -> token == targetAnchor
        }
    }
}

/**
 * 插件注入的符号键行（显示在 SymbolPanel 上方，点击后通过 onSymbolClick 回调插入字符）。
 */
@Composable
fun PluginSymbolKeyStrip(
    onSymbolClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val keys = PluginManager.symbolKeys.filter { it.enabled }
    if (keys.isEmpty()) return

    androidx.compose.foundation.lazy.LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        contentPadding = PaddingValues(horizontal = 2.dp)
    ) {
        items(items = keys, key = { "${it.pluginId}:${it.id}" }) { key ->
            Surface(
                onClick = { onSymbolClick(key.symbol) },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = key.displayLabel ?: key.symbol,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    maxLines = 1
                )
            }
        }
    }
}
