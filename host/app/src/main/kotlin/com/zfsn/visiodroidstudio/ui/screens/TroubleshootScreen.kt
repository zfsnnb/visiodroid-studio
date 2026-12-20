@file:OptIn(ExperimentalMaterial3Api::class)

package com.zfsn.visiodroidstudio.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveLoadingIndicator
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// ==========================================
// 常量配置
// ==========================================

private const val API_USER  = "2939599890"
private const val API_PASS  = "147258369"
private const val API_APPID = "609"
private const val LIST_URL  = "https://yuju.99kpk.top:81/api/file_obtain_list.php"

// ==========================================
// 数据模型
// ==========================================

data class DocItem(
    val id: String,
    val title: String,
    val content: String,
    val time: String,
    val modify: String
)

// ==========================================
// 工具：时间截断到日期
// ==========================================

/**
 * 截取到"年-月-日"，忽略时分秒。
 * "2024-05-17 14:30:00" → "2024-05-17"
 * "2024/05/17T14:30"    → "2024/05/17"
 */
private fun formatDateOnly(raw: String): String {
    if (raw.isBlank()) return ""
    val idx = raw.indexOfFirst { it == ' ' || it == 'T' }
    return if (idx > 0) raw.substring(0, idx) else raw
}

// ==========================================
// 网络请求
// ==========================================

private suspend fun fetchDocList(): Result<List<DocItem>> = withContext(Dispatchers.IO) {
    runCatching {
        val params = "user=${URLEncoder.encode(API_USER, "UTF-8")}" +
                "&pass=${URLEncoder.encode(API_PASS, "UTF-8")}" +
                "&appid=${URLEncoder.encode(API_APPID, "UTF-8")}"

        val conn = (URL(LIST_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10_000
            readTimeout    = 15_000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        conn.outputStream.use { it.write(params.toByteArray()) }
        val raw = conn.inputStream.bufferedReader().readText()
        conn.disconnect()

        val json = JSONObject(raw)
        if (json.optInt("code", -1) != 1)
            error("API 返回错误：${json.optString("msg", "未知错误")}")

        val listArr = json.optJSONArray("list") ?: return@runCatching emptyList()
        (0 until listArr.length()).map { i ->
            val obj = listArr.getJSONObject(i)
            DocItem(
                id      = obj.optString("id",      ""),
                title   = obj.optString("title",   "（无标题）"),
                content = obj.optString("content", ""),
                time    = obj.optString("time",    ""),
                modify  = obj.optString("modify",  "")
            )
        }
    }
}

// ==========================================
// 主屏幕
// ==========================================

@Composable
fun TroubleshootScreen(onBack: () -> Unit) {
    val scrollState = rememberScrollState()

    var isLoaded     by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var docItems     by remember { mutableStateOf<List<DocItem>>(emptyList()) }
    var errorMsg     by remember { mutableStateOf<String?>(null) }

    val showDivider by remember { derivedStateOf { scrollState.value > 50 } }

    var searchQuery by remember { mutableStateOf("") }
    var showSearch  by remember { mutableStateOf(false) }

    // 优化：处理空格。去除首尾空格后，将关键词按空格拆分，确保所有关键词都能匹配上
    val filteredItems = remember(docItems, searchQuery, showSearch) {
        if (!showSearch || searchQuery.isBlank()) docItems
        else {
            val keywords = searchQuery.trim().split("\\s+".toRegex())
            docItems.filter { item ->
                keywords.all { keyword ->
                    item.title.contains(keyword, ignoreCase = true) ||
                    item.content.contains(keyword, ignoreCase = true)
                }
            }
        }
    }

    suspend fun load() {
        isRefreshing = true
        errorMsg     = null
        fetchDocList()
            .onSuccess { list ->
                docItems = list
                if (list.isEmpty()) errorMsg = "暂无文档内容，请稍后再试。"
            }
            .onFailure { errorMsg = it.message ?: "加载失败" }
        isRefreshing = false
    }

    LaunchedEffect(Unit) { delay(300L); load(); isLoaded = true }

    var refreshTrigger by remember { mutableStateOf(0) }
    LaunchedEffect(refreshTrigger) { if (refreshTrigger > 0) load() }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        AnimatedContent(
                            targetState = showSearch,
                            transitionSpec = { VdsMotion.fadeContent },
                            label = "titleAnim"
                        ) { searching ->
                            if (searching) {
                                OutlinedTextField(
                                    value         = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder   = { Text("搜索文档…", fontSize = 14.sp) },
                                    singleLine    = true,
                                    modifier      = Modifier
                                        .fillMaxWidth()
                                        .padding(end = 8.dp),
                                    shape  = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor   = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                    )
                                )
                            } else {
                                Text(
                                    "疑难解答",
                                    fontWeight    = FontWeight.Black,
                                    fontSize      = 17.sp,
                                    letterSpacing = 0.3.sp
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        // 优化：无论是搜索状态还是普通状态，点击都直接返回退出页面
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "返回",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    },
                    actions = {
                        // 搜索/关闭按钮：点叉号同时清空并关闭
                        IconButton(onClick = {
                            if (showSearch) { showSearch = false; searchQuery = "" }
                            else showSearch = true
                        }) {
                            Icon(
                                if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = if (showSearch) "关闭搜索" else "搜索",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        // 刷新按钮
                        val rotation by animateFloatAsState(
                            targetValue   = if (isRefreshing) 360f else 0f,
                            animationSpec = if (isRefreshing)
                                infiniteRepeatable(tween(700, easing = LinearEasing))
                            else tween(0),
                            label = "refreshRotation"
                        )
                        IconButton(onClick = { refreshTrigger++ }, enabled = !isRefreshing) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "刷新",
                                modifier = Modifier.size(22.dp).rotate(rotation)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor    = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
                // 滚动时出现的分割线
                AnimatedVisibility(
                    visible = showDivider,
                    enter   = VdsMotion.fadeEnter,
                    exit    = VdsMotion.fadeExit
                ) {
                    HorizontalDivider(
                        color     = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        thickness = 0.5.dp
                    )
                }
            }
        }
    ) { paddingValues ->

        AnimatedVisibility(
            visible = isLoaded,
            enter   = VdsMotion.fadeEnter
        ) {
            Column(
                modifier = Modifier
                    .padding(paddingValues)
                    .fillMaxSize()
                    .verticalScroll(scrollState)
            ) {
                // 优化：搜索时隐藏 HeroBanner
                AnimatedVisibility(
                    visible = !showSearch,
                    enter = VdsMotion.fadeEnter + expandVertically(),
                    exit = VdsMotion.fadeExit + shrinkVertically()
                ) {
                    Column {
                        HeroBanner()
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }

                when {
                    isRefreshing && docItems.isEmpty() -> LoadingPlaceholder()
                    errorMsg != null && docItems.isEmpty() -> ErrorPlaceholder(
                        message = errorMsg!!,
                        onRetry = { refreshTrigger++ }
                    )
                    filteredItems.isEmpty() && showSearch && searchQuery.isNotBlank() ->
                        EmptySearchResult(query = searchQuery)
                    else -> {
                        // 搜索结果数量提示（带展开/收起动画）
                        AnimatedVisibility(
                            visible = showSearch && searchQuery.isNotBlank(),
                            enter   = VdsMotion.fadeEnter + expandVertically(),
                            exit    = VdsMotion.fadeExit + shrinkVertically()
                        ) {
                            Text(
                                text     = "找到 ${filteredItems.size} 篇文档",
                                style    = MaterialTheme.typography.bodySmall,
                                color    = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                            )
                        }

                        filteredItems.forEachIndexed { index, item ->
                            key(item.id) {
                                DocCard(
                                    index     = index,
                                    item      = item,
                                    highlight = if (showSearch) searchQuery else ""
                                )
                            }
                        }

                        if (docItems.isNotEmpty() && errorMsg == null) {
                            BottomHint(onRefresh = { refreshTrigger++ })
                        }
                    }
                }

                Spacer(modifier = Modifier.height(40.dp))
            }
        }

        if (!isLoaded) {
            Box(
                modifier         = Modifier.fillMaxSize().padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                ExpressiveLoadingIndicator(modifier = Modifier.size(44.dp))
            }
        }
    }
}

// ==========================================
// Hero 横幅
// ==========================================

@Composable
private fun HeroBanner() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.secondaryContainer
                    )
                )
            )
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.QuestionAnswer,
                    contentDescription = null,
                    tint     = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "常见问题解答",
                    fontWeight = FontWeight.Bold,
                    fontSize   = 15.sp,
                    color      = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    "遇到问题？这里可能有你需要的答案。",
                    style  = MaterialTheme.typography.bodySmall,
                    color  = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                    lineHeight = 18.sp
                )
            }
        }
    }
}

// ==========================================
// 文档折叠卡片
// ==========================================

@Composable
private fun DocCard(index: Int, item: DocItem, highlight: String = "") {
    var expanded     by remember { mutableStateOf(false) }
    var showTimeInfo by remember { mutableStateOf(false) }

    val dateCreated  = remember(item.id) { formatDateOnly(item.time) }
    val dateModified = remember(item.id) { formatDateOnly(item.modify) }
    val hasTimeInfo  = remember(item.id) { dateCreated.isNotBlank() || dateModified.isNotBlank() }

    val cardBg by animateColorAsState(
        targetValue   = if (expanded)
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        else
            MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(250),
        label = "cardBg"
    )

    val chevronRotation by animateFloatAsState(
        targetValue   = if (expanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "chevronRotation"
    )

    Card(
        modifier  = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp),
        colors    = CardDefaults.cardColors(containerColor = cardBg),
        shape     = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.animateContentSize(
                animationSpec = spring(stiffness = Spring.StiffnessMedium)
            )
        ) {
            // ── 标题行 ───────────────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 编号徽章
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            if (expanded) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "${index + 1}",
                        fontSize   = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color      = if (expanded)
                            MaterialTheme.colorScheme.onPrimary
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text       = item.title,
                    style      = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color      = MaterialTheme.colorScheme.onSurface,
                    modifier   = Modifier.weight(1f),
                    lineHeight  = 22.sp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint     = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp).rotate(chevronRotation)
                )
            }

            // ── 展开内容 ─────────────────────────────────────────────
            if (expanded) {
                HorizontalDivider(
                    modifier  = Modifier.padding(horizontal = 16.dp),
                    color     = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    thickness = 0.5.dp
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(IntrinsicSize.Max)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text       = item.content.ifBlank { "（暂无内容）" },
                        style      = MaterialTheme.typography.bodyMedium,
                        color      = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 22.sp,
                        modifier   = Modifier.fillMaxWidth()
                    )
                }

                // ── 时间信息（可折叠）────────────────────────────────
                if (hasTimeInfo) {
                    HorizontalDivider(
                        modifier  = Modifier.padding(horizontal = 16.dp),
                        color     = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                        thickness = 0.5.dp
                    )

                    val timeChevronRotation by animateFloatAsState(
                        targetValue   = if (showTimeInfo) 180f else 0f,
                        animationSpec = tween(200),
                        label = "timeChevron"
                    )

                    // 展开/收起按钮
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showTimeInfo = !showTimeInfo }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                            tint     = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        )
                        Text(
                            text  = if (showTimeInfo) "收起日期" else "查看日期",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp).rotate(timeChevronRotation),
                            tint     = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        )
                    }

                    // 展开后的日期内容
                    AnimatedVisibility(
                        visible = showTimeInfo,
                        enter   = VdsMotion.fadeEnter + expandVertically(),
                        exit    = VdsMotion.fadeExit + shrinkVertically()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            if (dateCreated.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.AccessTime,
                                        contentDescription = "创建",
                                        modifier = Modifier.size(11.dp),
                                        tint     = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                    )
                                    Text(
                                        "创建 · $dateCreated",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    )
                                }
                            }
                            if (dateModified.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "更新",
                                        modifier = Modifier.size(11.dp),
                                        tint     = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                    )
                                    Text(
                                        "更新 · $dateModified",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// Shimmer 骨架屏
// ==========================================

@Composable
private fun LoadingPlaceholder() {
    Column(
        modifier            = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 高度交替，视觉更自然
        repeat(6) { i ->
            ShimmerCard(height = when (i % 3) { 0 -> 60.dp; 1 -> 52.dp; else -> 56.dp })
        }
    }
}

@Composable
private fun ShimmerCard(height: androidx.compose.ui.unit.Dp = 56.dp) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue  = 0.25f,
        targetValue   = 0.6f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "shimmerAlpha"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = alpha))
    )
}

// ==========================================
// 错误占位
// ==========================================

@Composable
private fun ErrorPlaceholder(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.errorContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.WifiOff,
                contentDescription = null,
                tint     = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(36.dp)
            )
        }
        Text("加载失败", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
        Text(
            message,
            style     = MaterialTheme.typography.bodySmall,
            color     = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Button(onClick = onRetry, shape = RoundedCornerShape(12.dp)) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("重试")
        }
    }
}

// ==========================================
// 搜索无结果
// ==========================================

@Composable
private fun EmptySearchResult(query: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.SearchOff,
                contentDescription = null,
                tint     = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp)
            )
        }
        Text(
            "未找到与「$query」相关的文档",
            style     = MaterialTheme.typography.bodyMedium,
            color     = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Text(
            "试试其他关键词，或检查拼写",
            style     = MaterialTheme.typography.bodySmall,
            color     = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center
        )
    }
}

// ==========================================
// 底部提示
// ==========================================

@Composable
private fun BottomHint(onRefresh: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HorizontalDivider(
            color     = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            thickness = 0.5.dp
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "没有找到你的问题？",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(onClick = onRefresh) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("刷新内容", style = MaterialTheme.typography.bodySmall)
        }
    }
}
