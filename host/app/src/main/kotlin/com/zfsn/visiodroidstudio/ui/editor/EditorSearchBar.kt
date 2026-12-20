package com.zfsn.visiodroidstudio.ui.editor

import com.zfsn.visiodroidstudio.ui.expressive.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.EditorSearcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.regex.Pattern

@Composable
private fun SearchContentEffect(
    editor: CodeEditor?,
    query: String,
    contentVersion: Int,
    caseSensitive: Boolean,
    useRegex: Boolean,
    wholeWord: Boolean,
    countMatches: (String) -> Int,
    onResult: (Int) -> Unit,
    onError: () -> Unit
) {
    LaunchedEffect(editor, query, caseSensitive, useRegex, wholeWord, contentVersion) {
        delay(250)
        val activeEditor = editor ?: return@LaunchedEffect
        try {
            val quoted = Pattern.quote(query)
            val actualQuery = when {
                useRegex -> query
                wholeWord -> "\\b$quoted\\b"
                else -> quoted
            }
            val options = EditorSearcher.SearchOptions(!caseSensitive, true)
            val content = activeEditor.text?.toString().orEmpty()
            val count = withContext(Dispatchers.Default) { countMatches(content) }
            activeEditor.searcher.search(actualQuery, options)
            onResult(count)
        } catch (_: Exception) {
            onError()
        }
    }
}

/**
 * 编辑器搜索/替换栏（优化版 v3）
 *
 * 布局结构：
 *  ┌─────────────────────────────────┐
 *  │  [       搜索输入框       ] [×] │  ← 第一行：搜索框独占全宽
 *  │  ◄  ►  1/5        ──  ⇄  ✕  ⋮ │  ← 第二行：导航 + 操作按钮
 *  │  [       替换输入框       ] [×] │  ← 第三行（展开时）
 *  │  [    替换    ] [   全部替换  ] │  ← 第四行（展开时）
 *  └─────────────────────────────────┘
 *
 * 三点按钮 → 向上弹出的下拉菜单（区分大小写 / 正则 / 全词匹配）
 * 全部替换后通过系统 Toast 提示替换数量
 *
 * 动画优化：
 *  - 搜索栏出现/消失统一使用 VdsMotion 淡入淡出
 *  - 替换面板展开/收起使用 VdsMotion 淡入淡出叠加高度展开
 *
 * @param visible        是否显示
 * @param editor         CodeEditor 实例
 * @param contentVersion 编辑器内容版本号（撤销/重做时递增），触发自动重搜索
 * @param onDismiss      关闭回调
 */

// ── MD3 Motion 标准缓动曲线 ────────────────────────────────────────────────────
// 参考：https://m3.material.io/styles/motion/easing-and-duration/tokens-specs
/** 容器进入：先快后慢，给人"落地感" */
private val M3EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
/** 容器退出：先慢后快，给人"抬起感" */
private val M3EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
/** 淡入/淡出：标准平滑过渡 */
private val M3Standard             = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorSearchBar(
    visible: Boolean,
    editor: CodeEditor?,
    contentVersion: Int = 0,
    initialQuery: String = "",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    // ── 状态 ─────────────────────────────────────────────────────────────────
    var query       by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var showReplace by remember { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }

    // 搜索选项（三个可切换开关）
    var caseSensitive by remember { mutableStateOf(false) }
    var useRegex      by remember { mutableStateOf(false) }
    var wholeWord     by remember { mutableStateOf(false) }

    var matchCount   by remember { mutableIntStateOf(0) }
    var currentMatch by remember { mutableIntStateOf(0) }
    var noResults    by remember { mutableStateOf(false) }

    // ── 搜索逻辑 ──────────────────────────────────────────────────────────────

    fun buildSearchParams(text: String): Pair<String, EditorSearcher.SearchOptions> {
        val ignoreCase = !caseSensitive
        val quoted = Pattern.quote(text)
        val queryPattern = when {
            useRegex -> text
            wholeWord -> "\\b$quoted\\b"
            else -> quoted
        }
        return queryPattern to EditorSearcher.SearchOptions(ignoreCase, true)
    }

    fun countMatches(content: String, text: String): Int {
        val (actualQuery, _) = buildSearchParams(text)
        return try {
            val flags   = if (caseSensitive) 0 else java.util.regex.Pattern.CASE_INSENSITIVE
            val pattern = java.util.regex.Pattern.compile(actualQuery, flags)
            val matcher = pattern.matcher(content)
            var c = 0; while (matcher.find()) c++; c
        } catch (_: Exception) { 0 }
    }

    fun doSearch(text: String = query) {
        val e = editor ?: return
        if (text.isBlank()) {
            e.searcher.stopSearch()
            matchCount = 0; currentMatch = 0; noResults = false
            return
        }
        noResults = false
        try {
            val (actualQuery, options) = buildSearchParams(text)
            e.searcher.search(actualQuery, options)
        } catch (_: Exception) {
            noResults = true; matchCount = 0; currentMatch = 0
        }
    }

    fun gotoNext() {
        val e = editor ?: return
        if (matchCount == 0) return
        try {
            e.searcher.gotoNext()
            currentMatch = (currentMatch % matchCount) + 1
        } catch (_: Exception) {}
    }

    fun gotoPrev() {
        val e = editor ?: return
        if (matchCount == 0) return
        try {
            e.searcher.gotoPrevious()
            currentMatch = ((currentMatch - 2 + matchCount) % matchCount) + 1
        } catch (_: Exception) {}
    }

    fun doReplace() {
        val e = editor ?: return
        if (matchCount == 0) return
        try {
            e.searcher.replaceCurrentMatch(replacement)
            doSearch()
        } catch (_: Exception) {}
    }

    fun doReplaceAll() {
        val e = editor ?: return
        if (query.isBlank()) return
        val content = e.text?.toString() ?: return
        if (content.isEmpty()) return
        val cursorLine = e.cursor?.leftLine ?: 0
        val cursorCol = e.cursor?.leftColumn ?: 0
        val (actualQuery, _) = buildSearchParams(query)
        scope.launch {
            val replacementResult = try {
                withContext(Dispatchers.Default) {
                    val flags = if (caseSensitive) 0 else java.util.regex.Pattern.CASE_INSENSITIVE
                    val pattern = java.util.regex.Pattern.compile(actualQuery, flags)
                    val matcher = pattern.matcher(content)
                    var count = 0
                    while (matcher.find()) count++
                    count to pattern.matcher(content).replaceAll(
                        java.util.regex.Matcher.quoteReplacement(replacement)
                    )
                }
            } catch (_: Exception) {
                noResults = true
                return@launch
            }
            val (countBefore, newContent) = replacementResult
            if (newContent == content || e.text?.toString() != content) return@launch

            val textObj = e.text
            if (textObj != null) {
                textObj.beginBatchEdit()
                try {
                    val lineCount = textObj.lineCount
                    val lastLine  = (lineCount - 1).coerceAtLeast(0)
                    val lastCol   = try { textObj.getColumnCount(lastLine) } catch (_: Exception) { 0 }
                    textObj.delete(0, 0, lastLine, lastCol)
                    textObj.insert(0, 0, newContent)
                } finally {
                    textObj.endBatchEdit()
                }
            } else {
                e.setText(newContent)
            }

            e.post {
                try {
                    val lineCount  = e.lineCount
                    val targetLine = cursorLine.coerceAtMost((lineCount - 1).coerceAtLeast(0))
                    val lineLen    = try { e.text?.getColumnCount(targetLine) ?: 0 } catch (_: Exception) { 0 }
                    e.setSelection(targetLine, cursorCol.coerceAtMost(lineLen))
                } catch (_: Exception) {}
            }
            doSearch()

            // 全部替换：使用系统 Toast 提示
            if (countBefore > 0) {
                Toast.makeText(context, "已替换 $countBefore 处", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun dismiss() {
        keyboardController?.hide()          // 立即收起键盘，不等动画结束
        editor?.searcher?.stopSearch()
        query = ""; replacement = ""
        matchCount = 0; currentMatch = 0; noResults = false
        showReplace = false
        onDismiss()
    }

    // 搜索词或选项变化时自动重搜索（250ms 防抖）
    // countMatches 用正则扫全文可能耗时，放到 Default 线程，避免阻塞主线程
    // 搜狗等第三方输入法会在文字变化时高频回调，必须确保主线程不被阻塞
    if (visible && query.isNotBlank()) {
        SearchContentEffect(
            editor = editor,
            query = query,
            contentVersion = contentVersion,
            caseSensitive = caseSensitive,
            useRegex = useRegex,
            wholeWord = wholeWord,
            countMatches = { content -> countMatches(content, query) },
            onResult = { count ->
                matchCount = count
                currentMatch = if (count > 0) 1 else 0
                noResults = count == 0
            },
            onError = {
                noResults = true
                matchCount = 0
                currentMatch = 0
            }
        )
    } else if (visible) {
        LaunchedEffect(editor) {
            editor?.searcher?.stopSearch()
            matchCount = 0; currentMatch = 0; noResults = false
        }
    }

    // 搜索栏出现时自动聚焦；消失时立即收起键盘
    LaunchedEffect(visible) {
        if (visible) {
            delay(80)
            runCatching { focusRequester.requestFocus() }
        } else {
            keyboardController?.hide()      // 立即收起，不依赖 focus 自然丢失
            editor?.searcher?.stopSearch()
            matchCount = 0; currentMatch = 0; noResults = false
        }
    }

    LaunchedEffect(visible, initialQuery) {
        if (visible && initialQuery.isNotBlank()) {
            query = initialQuery
        }
    }

    // ── 动画预热（解决首次开启卡顿）─────────────────────────────────────────
    // 根因：第一次运行 AnimatedVisibility 等代码路径时，
    // 等代码路径时，ART JIT 尚未将其编译成本地代码，导致冷路径执行缓慢（"越用越流畅"
    // 就是 JIT 热身后的效果）。
    // 解法：Composition 完成后立刻在 Default 线程触发一次 easing 曲线的值计算，
    // 强制 JIT 提前编译这些热点路径，后续真正显示时直接走编译好的本地代码。
    var warmUpDone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!warmUpDone) {
            withContext(Dispatchers.Default) {
                val t = 0.5f
                M3EmphasizedDecelerate.transform(t)
                M3EmphasizedAccelerate.transform(t)
                M3Standard.transform(t)
            }
            warmUpDone = true
        }
    }

    // 主 UI：搜索栏从顶部滑入 / 向上滑出
    // 搜索栏整体用淡入淡出，避免 expandVertically 撑开布局时
    // 与下方快捷键盘发生「覆盖-顶起」的视觉冲突。
    // 子组件高度保持稳定，快捷键盘始终在原位。
    // spring(StiffnessMedium, NoBouncy)：MD3 推荐的容器进入弹簧参数，约 ~260ms 自然落地。
    // 退出用 tween(180ms) 快速离场，符合 MD3「退出要快」原则。
    //
    // CompositingStrategy.Offscreen：整体离屏渲染后再 alpha 淡出，
    // 避免 Surface 背景和内容分层时「先变白再消失」的闪烁。
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        },
        enter = VdsMotion.fadeEnter,
        exit = VdsMotion.fadeExit
    ) {
        Surface(
            modifier        = Modifier.fillMaxWidth(),
            color           = MaterialTheme.colorScheme.surface,
            border          = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 2.dp   // 4→2dp：减少每帧阴影合成开销
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {

                // ── 第一行：搜索输入框（全宽独占）────────────────────────────
                OutlinedTextField(
                    value         = query,
                    onValueChange = { query = it },
                    modifier      = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    placeholder  = { Text("搜索…", fontSize = 13.sp) },
                    singleLine   = true,
                    isError      = noResults,
                    textStyle    = LocalTextStyle.current.copy(fontSize = 13.sp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        imeAction    = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(onSearch = { gotoNext() }),
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick  = { query = "" },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = "清除",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    shape  = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        errorBorderColor   = MaterialTheme.colorScheme.error,
                        focusedBorderColor = MaterialTheme.colorScheme.primary
                    )
                )

                // ── 第二行：导航 + 计数 + 操作按钮 ───────────────────────────
                Row(
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // 上一个
                    SmallIconButton(
                        onClick     = { gotoPrev() },
                        enabled     = matchCount > 0,
                        contentDesc = "上一个"
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "上一个",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // 下一个
                    SmallIconButton(
                        onClick     = { gotoNext() },
                        enabled     = matchCount > 0,
                        contentDesc = "下一个"
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "下一个",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // 匹配计数徽章
                    if (query.isNotBlank()) {
                        val labelText = when {
                            noResults      -> "无结果"
                            matchCount > 0 -> "$currentMatch/$matchCount"
                            else           -> "…"
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (noResults) MaterialTheme.colorScheme.errorContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text       = labelText,
                                fontSize   = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color      = if (noResults) MaterialTheme.colorScheme.onErrorContainer
                                             else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier   = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // 弹性间隔，将右侧按钮推到末端
                    Spacer(modifier = Modifier.weight(1f))

                    // 展开/收起替换
                    SmallIconButton(
                        onClick     = { showReplace = !showReplace },
                        contentDesc = if (showReplace) "收起替换" else "展开替换",
                        active      = showReplace
                    ) {
                        Icon(Icons.Default.FindReplace, contentDescription = null, modifier = Modifier.size(18.dp))
                    }

                    // 关闭搜索栏
                    SmallIconButton(onClick = { dismiss() }, contentDesc = "关闭搜索") {
                        Icon(Icons.Default.Close, contentDescription = "关闭", modifier = Modifier.size(18.dp))
                    }

                    // 三点：搜索选项（有选项激活时高亮）
                    val anyOptionActive = caseSensitive || useRegex || wholeWord
                    Box {
                        SmallIconButton(
                            onClick     = { showOptions = !showOptions },
                            contentDesc = "搜索选项",
                            active      = anyOptionActive || showOptions
                        ) {
                            Icon(
                                Icons.Default.MoreVert,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // ── 向上弹出的搜索选项下拉菜单 ──────────────────────
                        DropdownMenu(
                            expanded         = showOptions,
                            onDismissRequest = { showOptions = false },
                            modifier         = Modifier.width(220.dp)
                        ) {
                            Text(
                                text     = "搜索选项",
                                style    = MaterialTheme.typography.labelSmall,
                                color    = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            OptionDropdownRow(
                                label    = "区分大小写",
                                tag      = "Aa",
                                checked  = caseSensitive,
                                onToggle = {
                                    caseSensitive = !caseSensitive
                                    showOptions = false
                                }
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            OptionDropdownRow(
                                label    = "正则表达式",
                                tag      = ".*",
                                checked  = useRegex,
                                onToggle = {
                                    useRegex = !useRegex
                                    if (useRegex) wholeWord = false
                                    showOptions = false
                                }
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            OptionDropdownRow(
                                label    = "全词匹配",
                                tag      = "\\b",
                                checked  = wholeWord,
                                onToggle = {
                                    wholeWord = !wholeWord
                                    if (wholeWord) useRegex = false
                                    showOptions = false
                                }
                            )
                        }
                    }
                }

                // ── 第三、四行：替换面板（展开时）───────────────────────────
                AnimatedVisibility(
                    visible = showReplace,
                    // 替换面板属于次级容器，用稍短时长保持轻盈
                    enter = VdsMotion.fadeEnter + expandVertically(),
                    exit = VdsMotion.fadeExit + shrinkVertically()
                ) {
                    Column(
                        modifier            = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // 替换输入框（全宽）
                        OutlinedTextField(
                            value         = replacement,
                            onValueChange = { replacement = it },
                            modifier      = Modifier.fillMaxWidth(),
                            placeholder   = { Text("替换为…", fontSize = 13.sp) },
                            singleLine    = true,
                            textStyle     = LocalTextStyle.current.copy(fontSize = 13.sp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { doReplace() }),
                            trailingIcon = {
                                if (replacement.isNotEmpty()) {
                                    IconButton(
                                        onClick  = { replacement = "" },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "清除替换内容",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            },
                            shape = RoundedCornerShape(10.dp)
                        )

                        // 替换 / 全部替换 按钮（等宽平分）
                        Row(
                            modifier              = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick        = { doReplace() },
                                enabled        = matchCount > 0,
                                modifier       = Modifier
                                    .weight(1f)
                                    .height(38.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape          = RoundedCornerShape(10.dp)
                            ) {
                                Text("替换", fontSize = 13.sp)
                            }
                            Button(
                                onClick        = { doReplaceAll() },
                                enabled        = matchCount > 0,
                                modifier       = Modifier
                                    .weight(1f)
                                    .height(38.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                shape          = RoundedCornerShape(10.dp)
                            ) {
                                Text("全部替换", fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ── 下拉菜单选项行 ─────────────────────────────────────────────────────────────

@Composable
private fun OptionDropdownRow(
    label:    String,
    tag:      String,
    checked:  Boolean,
    onToggle: () -> Unit
) {
    DropdownMenuItem(
        text = {
            Row(
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier              = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape    = RoundedCornerShape(6.dp),
                    color    = if (checked) MaterialTheme.colorScheme.primaryContainer
                               else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(width = 36.dp, height = 24.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text       = tag,
                            fontSize   = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color      = if (checked) MaterialTheme.colorScheme.onPrimaryContainer
                                         else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text  = label,
                    fontSize = 14.sp,
                    color = if (checked) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (checked) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint     = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        onClick = onToggle
    )
}

// ── 小图标按钮 ────────────────────────────────────────────────────────────────

@Composable
private fun SmallIconButton(
    onClick:     () -> Unit,
    contentDesc: String,
    enabled:     Boolean = true,
    active:      Boolean = false,
    content: @Composable () -> Unit
) {
    val bgColor = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    Surface(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(8.dp)),
        color   = bgColor,
        onClick = onClick,
        enabled = enabled
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            CompositionLocalProvider(
                LocalContentColor provides if (enabled) MaterialTheme.colorScheme.onSurface
                                           else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            ) {
                content()
            }
        }
    }
}
