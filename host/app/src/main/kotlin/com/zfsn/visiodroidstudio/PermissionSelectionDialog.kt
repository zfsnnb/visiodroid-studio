package com.zfsn.visiodroidstudio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import androidx.compose.ui.unit.sp
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PermissionConfigScreen(
    selectedPermissions: List<String>,
    onApply: (List<String>) -> Unit,
    onBack: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var draft by remember(selectedPermissions) { mutableStateOf(selectedPermissions.toSet()) }
    var selectedCategory by remember { mutableStateOf("全部") }

    val allInfos = AndroidPermissionCatalog.permissionInfos
    val categories = remember(allInfos) {
        listOf("全部") + allInfos.map { it.category }.distinct().sorted()
    }
    val filteredGrouped = remember(query, selectedCategory, draft) {
        val term = query.trim()
        allInfos.filter { info ->
            (selectedCategory == "全部" || info.category == selectedCategory) &&
                (term.isBlank() || info.name.contains(term, ignoreCase = true) ||
                    info.title.contains(term, ignoreCase = true) ||
                    info.description.contains(term, ignoreCase = true))
        }.groupBy { it.category }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("配置项目权限", fontWeight = FontWeight.Bold, fontSize = 20.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    ExpressiveButton(
                        onClick = { onApply(draft.toList().sorted()) },
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Text("保存配置", fontWeight = FontWeight.SemiBold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    singleLine = true,
                    placeholder = { Text("输入关键词") },
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    },
                    trailingIcon = {
                        AnimatedVisibility(
                            visible = query.isNotBlank(),
                            enter = VdsMotion.fadeEnter,
                            exit = VdsMotion.fadeExit
                        ) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "清除")
                            }
                        }
                    },
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    )
                )
            }

            item {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(categories) { category ->
                        val badgeText = remember(draft, category) {
                            if (category == "全部") {
                                "${draft.size}/${allInfos.size}"
                            } else {
                                val catTotal = allInfos.count { it.category == category }
                                val catSelected = allInfos.count { it.category == category && it.name in draft }
                                "$catSelected/$catTotal"
                            }
                        }
                        val isSelected = category == selectedCategory
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedCategory = category },
                            label = { Text("$category  $badgeText", fontSize = 13.sp) },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (filteredGrouped.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 80.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.outlineVariant
                        )
                        Text(
                            text = "未找到匹配的权限条目",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            filteredGrouped.forEach { (categoryName, permsInGroup) ->
                item(key = "header_$categoryName") {
                    val isAllInGroupSelected = remember(draft, permsInGroup) {
                        permsInGroup.all { it.name in draft }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = categoryName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = if (isAllInGroupSelected) "取消全选" else "全选类别",
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable {
                                    val groupNames = permsInGroup.map { it.name }.toSet()
                                    draft = if (isAllInGroupSelected) draft - groupNames else draft + groupNames
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isAllInGroupSelected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                items(permsInGroup, key = { it.name }) { info ->
                    PermissionModernRow(
                        info = info,
                        isSelected = info.name in draft,
                        onToggle = {
                            draft = if (info.name in draft) draft - info.name else draft + info.name
                        }
                    )
                }
            }
            item { Spacer(Modifier.height(40.dp)) }
        }
    }
}

@Composable
private fun PermissionModernRow(
    info: AndroidPermissionCatalog.PermissionInfo,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    val traitIcon = remember(info.category) {
        when (info.category) {
            "网络与连接" -> Icons.Default.Share
            "文件与媒体" -> Icons.Default.Build
            "相机与音频" -> Icons.Default.PlayArrow
            "位置" -> Icons.Default.LocationOn
            "通信与账号" -> Icons.Default.Person
            "生物与传感器" -> Icons.Default.Lock
            "应用管理" -> Icons.Default.List
            "后台保活" -> Icons.Default.Refresh
            "系统设置" -> Icons.Default.Settings
            "通知" -> Icons.Default.Notifications
            "健康与健身" -> Icons.Default.Person
            else -> Icons.Default.Info
        }
    }

    val iconContainerColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = tween(120),
        label = "icon_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        animationSpec = tween(120),
        label = "icon_tint"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(iconContainerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = traitIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = iconTint
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = info.title,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = info.description,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (info.name == "android.permission.SYSTEM_ALERT_WINDOW") {
                Text(
                    text = "特殊权限：打包时写入 Manifest；运行时需调用 VDS.openFloatingWindowPermission() 跳转系统设置开启。",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "系统标识 · ${info.name.removePrefix("android.permission.")}",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Checkbox(
            checked = isSelected,
            onCheckedChange = null
        )
    }
}

@Composable
fun PermissionSelectionDialog(
    selectedPermissions: List<String>,
    onApply: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    PermissionConfigScreen(
        selectedPermissions = selectedPermissions,
        onApply = onApply,
        onBack = onDismiss
    )
}
