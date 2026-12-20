@file:OptIn(ExperimentalMaterial3Api::class)

package com.zfsn.visiodroidstudio.ui.screens

import android.content.Intent
import android.net.Uri
import android.util.Base64
import com.zfsn.visiodroidstudio.ui.expressive.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveLoadingIndicator
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveWavyProgressIndicator
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveButton
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveCard
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveTextButton
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import androidx.compose.foundation.text.ClickableText
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.key
import com.zfsn.visiodroidstudio.update.UpdateDownloadCoordinator
import com.zfsn.visiodroidstudio.update.UpdateDownloadState
import com.zfsn.visiodroidstudio.UserAuthManager
// ============================================================================
// 常量 & 数据模型
// ============================================================================

const val UPDATE_API_URL              = ""  // 开源版不内置官方更新服务，按 docs/UPDATE_INTEGRATION.md 自行配置
val UPDATE_CURRENT_VERSION: String
    get() = com.zfsn.visiodroidstudio.BuildConfig.VERSION_NAME
val UPDATE_CURRENT_VERSION_CODE: Int
    get() = com.zfsn.visiodroidstudio.BuildConfig.VERSION_CODE
const val UPDATE_CURRENT_CHANNEL      = "stable"
val UPDATE_VERSION_NAME: String get() = UPDATE_CURRENT_VERSION

data class RemoteAnnouncement(
    val id:          String,
    val title:       String,
    val content:     String,
    val htmlContent: String? = null,   // 富文本 HTML，优先于 content 显示
    val releaseDate: String,
    val important:   Boolean = false
)

data class RemoteUpdateInfo(
    val version:     String,
    val versionCode: Int,
    val downloadUrl: String,
    val changelog:   String,
    val releaseDate: String,
    val md5:         String,
    val isForce:     Boolean = false,
    val isCurrentVersionBlocked: Boolean = false,
    val dialogTitle: String? = null,   // 后台自定义弹窗标题，为空时使用默认值
    val forceUpdateLabel: String? = null
)

data class UpdateHistoryItem(
    val id:   String,
    val ver:  String,
    val date: String,
    val desc: String
)

data class RemoteHomePayload(
    val announcement: RemoteAnnouncement? = null,
    val update:       RemoteUpdateInfo?   = null
)

internal enum class StartupUpdateDecision { NONE, SHOW_UPDATE, SHOW_BLOCKING_ERROR }

internal fun decideStartupUpdate(
    remoteVersionCode: Int,
    currentVersionCode: Int,
    currentVersionBlocked: Boolean,
    downloadUrl: String,
): StartupUpdateDecision {
    val requiresUpdate = currentVersionBlocked || remoteVersionCode > currentVersionCode
    return when {
        !requiresUpdate -> StartupUpdateDecision.NONE
        downloadUrl.isBlank() -> StartupUpdateDecision.SHOW_BLOCKING_ERROR
        else -> StartupUpdateDecision.SHOW_UPDATE
    }
}

internal data class StartupUpdateGateState(
    val generation: Long = 0,
    val pendingUpdate: RemoteUpdateInfo? = null,
    val showDialog: Boolean = false,
    val blockingError: String? = null,
    val isBeta: Boolean = false,
)

internal fun beginStartupUpdateCheck(previous: StartupUpdateGateState, generation: Long): StartupUpdateGateState {
    val confirmedForce = previous.pendingUpdate?.takeIf { it.isForce }
    return StartupUpdateGateState(
        generation = generation,
        pendingUpdate = confirmedForce,
        showDialog = confirmedForce != null,
        blockingError = previous.blockingError,
        isBeta = if (confirmedForce != null) previous.isBeta else false,
    )
}

internal fun failStartupUpdateCheck(state: StartupUpdateGateState, generation: Long): StartupUpdateGateState =
    if (state.generation == generation) state else state

internal fun completeStartupUpdateCheck(
    state: StartupUpdateGateState,
    generation: Long,
    update: RemoteUpdateInfo?,
    isBeta: Boolean,
    hasAnnouncement: Boolean,
    blockingMessage: String = "当前版本已停用，下载地址暂不可用。请稍后重新检查。",
): StartupUpdateGateState {
    if (state.generation != generation) return state
    if (update == null) return StartupUpdateGateState(generation = generation)
    return when (decideStartupUpdate(update.versionCode, UPDATE_CURRENT_VERSION_CODE, update.isCurrentVersionBlocked, update.downloadUrl)) {
        StartupUpdateDecision.NONE -> StartupUpdateGateState(generation = generation)
        StartupUpdateDecision.SHOW_UPDATE -> StartupUpdateGateState(
            generation = generation,
            pendingUpdate = update,
            showDialog = update.isForce || !hasAnnouncement,
            isBeta = isBeta,
        )
        StartupUpdateDecision.SHOW_BLOCKING_ERROR -> StartupUpdateGateState(
            generation = generation,
            blockingError = blockingMessage,
        )
    }
}

sealed class UpdateCheckState {
    object Idle     : UpdateCheckState()
    object Checking : UpdateCheckState()
    data class Failed(val message: String) : UpdateCheckState()
}

// ============================================================================
// 原生富文本解析器（替代 WebView，解析简单 HTML 标签为 AnnotatedString）
// 支持：<b>/<strong> 加粗、<i>/<em> 斜体、<u> 下划线、<span style="color:..."> 颜色、
//       <span style="font-size:..."> 字号、<a href="..."> 超链接、
//       <br>/<p>/<li> 换行/段落/列表
// ============================================================================

/**
 * 将后台输出的简单 HTML 解析为 Compose AnnotatedString。
 * 采用基于正则的轻量解析，不依赖 WebView / HtmlCompat，无闪烁、无边框。
 */
@Composable
fun rememberHtmlAnnotatedString(
    html: String,
    defaultColor: androidx.compose.ui.graphics.Color,
    linkColor: androidx.compose.ui.graphics.Color,
    defaultFontSize: androidx.compose.ui.unit.TextUnit = 16.sp
): Pair<AnnotatedString, List<Triple<Int, Int, String>>> {
    return remember(html, defaultColor, linkColor, defaultFontSize) {
        parseHtmlToAnnotatedString(html, defaultColor, linkColor, defaultFontSize)
    }
}

internal fun safeAnnouncementUrl(rawUrl: String?): String? {
    val url = rawUrl?.trim().orEmpty()
    if (url.isEmpty()) return null
    val scheme = runCatching { java.net.URI(url).scheme }.getOrNull()
    return url.takeIf { scheme.equals("http", ignoreCase = true) || scheme.equals("https", ignoreCase = true) }
}

fun parseHtmlToAnnotatedString(
    html: String,
    defaultColor: androidx.compose.ui.graphics.Color,
    linkColor: androidx.compose.ui.graphics.Color,
    defaultFontSize: androidx.compose.ui.unit.TextUnit = 16.sp
): Pair<AnnotatedString, List<Triple<Int, Int, String>>> {
    // 预处理：统一换行
    val normalized = html
        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<p[^>]*>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("</li>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<li[^>]*>", RegexOption.IGNORE_CASE), "• ")
        .replace(Regex("<ul[^>]*>|</ul>|<ol[^>]*>|</ol>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("<h[1-6][^>]*>", RegexOption.IGNORE_CASE), "")
        .replace(Regex("</h[1-6]>", RegexOption.IGNORE_CASE), "\n")

    // 标记结构：(text, isBold, isItalic, isUnderline, color?, fontSize?, url?)
    data class Span(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val color: androidx.compose.ui.graphics.Color? = null,
        val backgroundColor: androidx.compose.ui.graphics.Color? = null,
        val fontSize: androidx.compose.ui.unit.TextUnit? = null,
        val url: String? = null
    )

    val spans = mutableListOf<Span>()
    val links = mutableListOf<Triple<Int, Int, String>>() // start, end, url

    // 栈式解析
    var remaining = normalized
    var bold = false; var italic = false; var underline = false
    var color: androidx.compose.ui.graphics.Color? = null
    var backgroundColor: androidx.compose.ui.graphics.Color? = null
    var fontSize: androidx.compose.ui.unit.TextUnit? = null
    var url: String? = null
    val colorStack = ArrayDeque<androidx.compose.ui.graphics.Color?>()
    val bgColorStack = ArrayDeque<androidx.compose.ui.graphics.Color?>()
    val fontSizeStack = ArrayDeque<androidx.compose.ui.unit.TextUnit?>()
    val urlStack = ArrayDeque<String?>()

    val tagRegex = Regex("<([^>]+)>")

    while (remaining.isNotEmpty()) {
        val match = tagRegex.find(remaining)
        if (match == null) {
            spans += Span(remaining, bold, italic, underline, color, backgroundColor, fontSize, url)
            break
        }
        // 标签前的文本
        val before = remaining.substring(0, match.range.first)
        if (before.isNotEmpty()) {
            spans += Span(before, bold, italic, underline, color, backgroundColor, fontSize, url)
        }
        remaining = remaining.substring(match.range.last + 1)

        val tagContent = match.groupValues[1].trim()
        when {
            // 开标签
            tagContent.startsWith("b", ignoreCase = true) && !tagContent.startsWith("br", ignoreCase = true) -> bold = true
            tagContent.equals("strong", ignoreCase = true) -> bold = true
            tagContent.startsWith("i", ignoreCase = true) && !tagContent.startsWith("img", ignoreCase = true) -> italic = true
            tagContent.equals("em", ignoreCase = true) -> italic = true
            tagContent.startsWith("u", ignoreCase = true) -> underline = true
            // <span style="...">
            tagContent.startsWith("span", ignoreCase = true) -> {
                colorStack.addLast(color)
                bgColorStack.addLast(backgroundColor)
                fontSizeStack.addLast(fontSize)
                val styleMatch = Regex("style\\s*=\\s*[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE).find(tagContent)
                val style = styleMatch?.groupValues?.get(1) ?: ""
                // color（字体颜色）：匹配 color: 但排除 background-color:
                val colorMatch = Regex("(?:^|;)\\s*(?<!background-)color\\s*:\\s*([^;]+)").find(style)
                color = colorMatch?.groupValues?.get(1)?.trim()?.let {
                    runCatching { androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(
                        if (it.startsWith("#")) it else if (it.matches(Regex("rgb\\(.*\\)"))) {
                            val nums = Regex("\\d+").findAll(it).map { n -> n.value.toInt() }.toList()
                            "#%02x%02x%02x".format(nums.getOrElse(0){0}, nums.getOrElse(1){0}, nums.getOrElse(2){0})
                        } else "#000000"
                    )) }.getOrNull()
                } ?: color
                // background-color（背景高亮色）
                val bgColorMatch = Regex("(?:^|;)\\s*background-color\\s*:\\s*([^;]+)").find(style)
                backgroundColor = bgColorMatch?.groupValues?.get(1)?.trim()?.let {
                    runCatching { androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(
                        if (it.startsWith("#")) it else if (it.matches(Regex("rgb\\(.*\\)"))) {
                            val nums = Regex("\\d+").findAll(it).map { n -> n.value.toInt() }.toList()
                            "#%02x%02x%02x".format(nums.getOrElse(0){0}, nums.getOrElse(1){0}, nums.getOrElse(2){0})
                        } else "#ffffff"
                    )) }.getOrNull()
                } ?: backgroundColor
                // font-size
                val fsMatch = Regex("(?:^|;)\\s*font-size\\s*:\\s*([\\d.]+)(px|pt|em|rem)?").find(style)
                fontSize = fsMatch?.groupValues?.get(1)?.toFloatOrNull()?.let { size ->
                    val unit = fsMatch.groupValues[2]
                    val px = when (unit) {
                        "pt"  -> size * 1.333f
                        "em", "rem" -> size * 16f
                        else  -> size
                    }
                    (px.coerceIn(10f, 36f)).sp
                } ?: fontSize
            }
            // <a href="...">
            tagContent.startsWith("a ", ignoreCase = true) || tagContent.equals("a", ignoreCase = true) -> {
                urlStack.addLast(url)
                val hrefMatch = Regex("href\\s*=\\s*[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE).find(tagContent)
                url = safeAnnouncementUrl(hrefMatch?.groupValues?.get(1))
                color = linkColor
                underline = true
            }
            // Quill class-based size
            tagContent.contains("ql-size", ignoreCase = true) || tagContent.contains("class=", ignoreCase = true) -> {
                colorStack.addLast(color)
                fontSizeStack.addLast(fontSize)
                val classMatch = Regex("class\\s*=\\s*[\"']([^\"']*)[\"']").find(tagContent)
                val cls = classMatch?.groupValues?.get(1) ?: ""
                fontSize = when {
                    cls.contains("ql-size-small") -> 13.sp
                    cls.contains("ql-size-large") -> 20.sp
                    cls.contains("ql-size-huge")  -> 26.sp
                    else -> null
                } ?: fontSize
            }
            // 闭标签
            tagContent.equals("/b", ignoreCase = true) || tagContent.equals("/strong", ignoreCase = true) -> bold = false
            tagContent.equals("/i", ignoreCase = true) || tagContent.equals("/em", ignoreCase = true) -> italic = false
            tagContent.equals("/u", ignoreCase = true) -> underline = false
            tagContent.equals("/span", ignoreCase = true) -> {
                color = if (colorStack.isNotEmpty()) colorStack.removeLast() else null
                backgroundColor = if (bgColorStack.isNotEmpty()) bgColorStack.removeLast() else null
                fontSize = if (fontSizeStack.isNotEmpty()) fontSizeStack.removeLast() else null
            }
            tagContent.equals("/a", ignoreCase = true) -> {
                url = if (urlStack.isNotEmpty()) urlStack.removeLast() else null
                color = if (colorStack.isNotEmpty()) colorStack.lastOrNull() else null
                underline = false
            }
        }
    }

    // 构建 AnnotatedString
    val annotated = buildAnnotatedString {
        var charPos = 0
        for (span in spans) {
            val cleanText = span.text
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", "\u00A0")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
            if (cleanText.isEmpty()) continue

            val spanStyle = SpanStyle(
                fontWeight = if (span.bold) androidx.compose.ui.text.font.FontWeight.Bold else null,
                fontStyle  = if (span.italic) androidx.compose.ui.text.font.FontStyle.Italic else null,
                textDecoration = when {
                    span.underline -> androidx.compose.ui.text.style.TextDecoration.Underline
                    else -> null
                },
                color      = span.color ?: defaultColor,
                background = span.backgroundColor ?: androidx.compose.ui.graphics.Color.Unspecified,
                fontSize   = span.fontSize ?: defaultFontSize
            )
            withStyle(spanStyle) {
                append(cleanText)
                if (span.url != null) {
                    links += Triple(charPos, charPos + cleanText.length, span.url)
                }
            }
            charPos += cleanText.length
        }
    }
    return annotated to links
}

// ============================================================================
// CryptoSession
// ============================================================================

data class CryptoSession(
    val nonce:     String,
    val timestamp: String,
    val salt:      String,
    val sign:      String,
    val key:       ByteArray   // 32 字节 AES-256 会话密钥
) {
    override fun equals(other: Any?): Boolean = other is CryptoSession && nonce == other.nonce
    override fun hashCode(): Int = nonce.hashCode()
}

// ============================================================================
// 开源版：不包含接口加密实现
// ============================================================================
// UpdateRemoteClient（适配新加密接口）
// ============================================================================

// ============================================================================
// UI
// ============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateScreen(
    onBack: () -> Unit,
    initialShowHistory: Boolean = false
) {
    val context     = LocalContext.current
    val scope       = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var checkState             by remember { mutableStateOf<UpdateCheckState>(UpdateCheckState.Idle) }
    var updateInfo             by remember { mutableStateOf<RemoteUpdateInfo?>(null) }
    var historyList            by remember { mutableStateOf<List<UpdateHistoryItem>>(emptyList()) }
    var announcement           by remember { mutableStateOf<RemoteAnnouncement?>(null) }
    var showUpdateDialog       by remember { mutableStateOf(false) }
    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var isLoadingHistory       by remember { mutableStateOf(false) }
    var historyError           by remember { mutableStateOf<String?>(null) }
    var progressVisible        by remember { mutableStateOf(false) }
    var progressValue          by remember { mutableStateOf(0f) }
    var betaStatus             by remember { mutableStateOf(if (UserAuthManager.isLoggedIn(context)) "loading" else "not_logged_in") }
    var betaReason             by remember { mutableStateOf("") }
    var betaSubmitting         by remember { mutableStateOf(false) }
    var betaOptIn              by remember { mutableStateOf(true) }
    var betaEligible           by remember { mutableStateOf(true) }
    var betaEligibilityMessage by remember { mutableStateOf("") }
    var betaOptInSwitching     by remember { mutableStateOf(false) }
    var usingBetaChannel       by remember { mutableStateOf(false) }
    var showHistoryPage        by remember { mutableStateOf(initialShowHistory) }

    fun closeHistory() {
        if (initialShowHistory) onBack() else showHistoryPage = false
    }

    // 避免不必要的重组：用 derivedStateOf 计算派生状态
    val hasUpdate      by remember { derivedStateOf { updateInfo != null } }
    val isChecking     by remember { derivedStateOf { checkState is UpdateCheckState.Checking } }
    val checkFailed    by remember { derivedStateOf { checkState as? UpdateCheckState.Failed } }

    // 无限旋转动画（仅检查时生效）
    val infiniteTransition = rememberInfiniteTransition(label = "refresh_spin")
    val spinDegrees by infiniteTransition.animateFloat(
        initialValue   = 0f,
        targetValue    = 360f,
        animationSpec  = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label          = "spin"
    )

    // 稳定的 lambda 引用，避免每帧重组
    val openBrowser: (String) -> Unit = remember {
        { url ->
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }.onFailure {
                Toast.makeText(context, "跳转失败，请手动复制链接", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val goUpdateNow: () -> Unit = remember {
        { updateInfo?.downloadUrl?.let(openBrowser) }
    }

    fun loadRemoteData(manual: Boolean = false) {
        if (isChecking) return
        checkState       = UpdateCheckState.Checking
        isLoadingHistory = true
        progressVisible  = true
        progressValue    = 0.72f
        scope.launch {
            // ★ Beta 审批通过且用户选择加入时使用 beta 渠道获取更新与历史
            val betaRemote            = UserAuthManager.fetchBetaStatus(context)
            val remoteBetaStatus      = betaRemote.status
            val optedIn               = betaRemote.optIn
            val useBeta               = remoteBetaStatus == "approved" && optedIn
            val channel               = if (useBeta) "beta" else UPDATE_CURRENT_CHANNEL
            val (home, homeMsg)       = UpdateRemoteClient.fetchHome(channel)
            // ★ 历史更新始终显示正式版（Stable）记录，与所处渠道无关
            val (history, historyMsg) = UpdateRemoteClient.fetchHistory(UPDATE_CURRENT_CHANNEL)

            withContext(Dispatchers.Main) {
                betaStatus       = remoteBetaStatus
                betaOptIn        = optedIn
                betaEligible     = betaRemote.eligible
                betaEligibilityMessage = betaRemote.eligibilityMessage
                usingBetaChannel = useBeta
                historyList      = history ?: emptyList()
                historyError     = if (history == null) historyMsg.ifBlank { "加载更新历史失败" } else null
                isLoadingHistory = false
                progressValue    = 1f

                if (home == null) {
                    checkState = UpdateCheckState.Failed(homeMsg.ifBlank { "检查失败" })
                    scope.launch {
                        delay(450)
                        progressVisible = false
                    }
                    if (manual) Toast.makeText(
                        context, "检查失败：${homeMsg.ifBlank { "网络异常" }}", Toast.LENGTH_LONG
                    ).show()
                    return@withContext
                }

                // ★ 修复：正确赋值 announcement
                announcement = home.announcement

                val latestUpdate = home.update
                val updateDecision = latestUpdate?.let {
                    decideStartupUpdate(it.versionCode, UPDATE_CURRENT_VERSION_CODE, it.isCurrentVersionBlocked, it.downloadUrl)
                } ?: StartupUpdateDecision.NONE
                val isNewVersion = updateDecision == StartupUpdateDecision.SHOW_UPDATE

                updateInfo = if (updateDecision != StartupUpdateDecision.NONE) latestUpdate else null

                if (manual) {
                    Toast.makeText(
                        context,
                        if (updateDecision == StartupUpdateDecision.SHOW_BLOCKING_ERROR) "当前版本需要更新，下载地址暂不可用"
                        else if (isNewVersion) "发现新版本 ${latestUpdate?.version}"
                        else "当前已是最新版本",
                        Toast.LENGTH_SHORT
                    ).show()
                }

                // 有新版本时自动弹出对话框
                if (isNewVersion && latestUpdate != null) {
                    showUpdateDialog = true
                } else if (updateDecision == StartupUpdateDecision.SHOW_BLOCKING_ERROR) {
                    checkState = UpdateCheckState.Failed("当前版本需要更新，但下载地址暂不可用")
                }


                if (updateDecision != StartupUpdateDecision.SHOW_BLOCKING_ERROR) checkState = UpdateCheckState.Idle
                scope.launch {
                    delay(450)
                    progressVisible = false
                }
            }
        }
    }

    LaunchedEffect(Unit) { loadRemoteData() }

    // ── 历史更新独立页面（带进出动画，仅展示正式版记录）──────────────────
    AnimatedContent(
        targetState = showHistoryPage,
        transitionSpec = { VdsMotion.fadeContent },
        label = "update_history_route"
    ) { onHistory ->
        if (onHistory) {
            androidx.activity.compose.BackHandler { closeHistory() }
            UpdateHistoryScreen(
                historyList = historyList,
                isLoading   = isLoadingHistory,
                historyError = historyError,
                onBack      = { closeHistory() },
                onRefresh   = {
                    if (!isLoadingHistory) {
                        isLoadingHistory = true
                        historyError = null
                        scope.launch {
                            val (history, historyMsg) = UpdateRemoteClient.fetchHistory(UPDATE_CURRENT_CHANNEL)
                            withContext(Dispatchers.Main) {
                                if (history != null) historyList = history
                                historyError     = if (history == null) historyMsg.ifBlank { "加载更新历史失败" } else null
                                isLoadingHistory = false
                            }
                        }
                    }
                }
            )
        } else {

    Scaffold(
        topBar = {
            Column {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            "检查更新",
                            fontWeight = FontWeight.Bold,
                            style      = MaterialTheme.typography.titleLarge
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    actions = {
                        // ★ 历史更新入口（独立页面）
                        IconButton(onClick = { showHistoryPage = true }) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = "历史更新",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick  = { loadRemoteData(manual = true) },
                            enabled  = !isChecking
                        ) {
                            Icon(
                                imageVector     = Icons.Filled.Refresh,
                                contentDescription = "刷新",
                                modifier        = Modifier.graphicsLayer {
                                    rotationZ = if (isChecking) spinDegrees else 0f
                                },
                                tint = if (isChecking)
                                    MaterialTheme.colorScheme.primary
                                else
                                    MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
                // 检查中：显示全宽进度条
                AnimatedVisibility(
                    visible = progressVisible,
                    enter   = VdsMotion.fadeEnter + expandVertically(),
                    exit    = VdsMotion.fadeExit + shrinkVertically()
                ) {
                    ExpressiveWavyProgressIndicator(
                        progress = { progressValue },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                }
            }
        }
    ) { paddingValues ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(paddingValues)
                .padding(bottom = 32.dp)
        ) {

            // ── 英雄横幅：渐变背景 + 版本信息 ──────────────────────────────
            HeroBanner(
                hasUpdate  = hasUpdate,
                isChecking = isChecking,
                checkFailed = checkFailed,
                updateInfo  = updateInfo
            )

            Spacer(Modifier.height(8.dp))

            // ── Beta 计划（注册并登录后可申请，审批通过自动切换 Beta 渠道）──
            BetaProgramCard(
                status         = betaStatus,
                reason         = betaReason,
                submitting     = betaSubmitting,
                optIn          = betaOptIn,
                eligible       = betaEligible,
                eligibilityMessage = betaEligibilityMessage,
                optInSwitching = betaOptInSwitching,
                onOptInChange  = { wantIn ->
                    if (!betaOptInSwitching) {
                        betaOptInSwitching = true
                        scope.launch {
                            val (ok, message) = UserAuthManager.setBetaOptIn(context, wantIn)
                            withContext(Dispatchers.Main) {
                                betaOptInSwitching = false
                                if (ok) {
                                    betaOptIn = wantIn
                                    Toast.makeText(
                                        context,
                                        if (wantIn) "已加入 Beta 通道" else "已退出 Beta，恢复正式版更新",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    // 切换渠道后刷新更新数据
                                    loadRemoteData()
                                } else {
                                    Toast.makeText(context, message.ifBlank { "切换失败，请稍后再试" }, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                },
                onReasonChange = { betaReason = it.take(200) },
                onApply        = {
                    if (!UserAuthManager.isLoggedIn(context)) {
                        Toast.makeText(context, "请先登录后申请 Beta", Toast.LENGTH_SHORT).show()
                    } else if (!betaSubmitting) {
                        betaSubmitting = true
                        scope.launch {
                            val (status, message) = UserAuthManager.applyForBeta(context, betaReason)
                            withContext(Dispatchers.Main) {
                                betaSubmitting = false
                                if (status != null) {
                                    betaStatus = status
                                    Toast.makeText(context, if (status == "approved") "你已拥有 Beta 资格" else "Beta 申请已提交，等待审核", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, message.ifBlank { "申请失败，请稍后再试" }, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
            )

            // ── 新版本详情（条件显示，带动画）──────────────────────────────
            AnimatedVisibility(
                visible = hasUpdate && updateInfo != null,
                enter   = VdsMotion.fadeEnter + expandVertically(),
                exit    = VdsMotion.fadeExit + shrinkVertically()
            ) {
                updateInfo?.let { info ->
                    UpdateDetailCard(
                        info        = info,
                        onDownload  = { showUpdateDialog = true }
                    )
                }
            }

            // ── 公告预览 ───────────────────────────────────────────────────
            announcement?.let { item ->
                AnnouncementCard(
                    item    = item,
                    onClick = { showAnnouncementDialog = true }
                )
            }

            // ── 错误状态 ───────────────────────────────────────────────────
            checkFailed?.let { failed ->
                UpdateSectionCard(title = "请求失败", icon = Icons.Filled.Info) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier          = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Filled.Error,
                            null,
                            tint     = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            failed.message,
                            color    = MaterialTheme.colorScheme.error,
                            style    = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    ExpressiveButton(
                        onClick  = { loadRemoteData(manual = true) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.filledTonalButtonColors()
                    ) {
                        Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("重试")
                    }
                }
            }
        }
    }
        }
    }

    // ── 公告对话框（精美流光渐变风格）──────────────────────────────────────
    if (showAnnouncementDialog && announcement != null) {
        AnnouncementDialog(
            item      = announcement!!,
            onDismiss = { showAnnouncementDialog = false }
        )
    }

    // ── 更新对话框（MD3 底部 Sheet）──────────────────────────────────────
    if (showUpdateDialog && updateInfo != null) {
        UpdateDialog(
            info       = updateInfo!!,
            isBeta     = usingBetaChannel,
            onDismiss  = { showUpdateDialog = false },
            onDownload = { goUpdateNow() }
        )
    }
}

// ============================================================================
// 历史更新独立页面（版本卡布局，仅展示正式版记录）
// ============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateHistoryScreen(
    historyList: List<UpdateHistoryItem>,
    isLoading:   Boolean,
    historyError: String? = null,
    onBack:      () -> Unit,
    onRefresh:   () -> Unit = {}
) {
    // 刷新旋转动画
    val infiniteTransition = rememberInfiniteTransition(label = "history_refresh_spin")
    val spinDegrees by infiniteTransition.animateFloat(
        initialValue  = 0f,
        targetValue   = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label         = "history_spin"
    )
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        "历史更新",
                        fontWeight = FontWeight.Bold,
                        style      = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = onRefresh, enabled = !isLoading) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "刷新",
                            modifier = Modifier.graphicsLayer {
                                rotationZ = if (isLoading) spinDegrees else 0f
                            },
                            tint = if (isLoading) MaterialTheme.colorScheme.primary
                                   else MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { paddingValues ->
        AnimatedContent(
            targetState = isLoading,
            transitionSpec = { VdsMotion.fadeContent },
            label = "history_loading_content",
            modifier = Modifier.fillMaxSize().padding(paddingValues)
        ) { loading ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 32.dp),
                // 条目间距已内建在 HistoryTimelineItem 内部，此处必须为 0，
                // 否则时间轴竖线会在条目之间断开。
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                when {
                    loading -> items(4, key = { "history-skeleton-$it" }) {
                        // 列表整体间距为 0（保证时间轴连续），此处自行补回卡片间距
                        Box(Modifier.padding(bottom = 12.dp)) { HistoryVersionSkeletonCard() }
                    }
                    historyError != null -> item(key = "history-error") {
                        HistoryState(
                            icon = Icons.Filled.Error,
                            title = "更新历史加载失败",
                            message = historyError,
                            actionLabel = "重新加载",
                            onAction = onRefresh
                        )
                    }
                    historyList.isEmpty() -> item(key = "history-empty") {
                        HistoryState(
                            icon = Icons.Filled.History,
                            title = "暂无历史更新",
                            message = "发布新版本后会在这里展示更新记录"
                        )
                    }
                    else -> {
                        item(key = "history-summary") {
                            Text(
                                "共 ${historyList.size} 个正式版本",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                // 与轨道右侧正文左边缘对齐：26dp 轨道 + 10dp 间距
                                modifier = Modifier.padding(start = 36.dp, top = 4.dp, bottom = 12.dp)
                            )
                        }
                        itemsIndexed(
                            items = historyList,
                            key = { _, item -> item.id }
                        ) { index, item ->
                            HistoryTimelineItem(
                                item = item,
                                isLatest = index == 0,
                                isLast = index == historyList.lastIndex,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryVersionSkeletonCard() {
    val infiniteTransition = rememberInfiniteTransition(label = "history_skeleton")
    val alpha by infiniteTransition.animateFloat(
        initialValue  = 0.35f,
        targetValue   = 0.75f,
        animationSpec = infiniteRepeatable(
            tween(700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    val shimmer = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = alpha)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(76.dp).height(20.dp).clip(RoundedCornerShape(6.dp)).background(shimmer))
                Spacer(Modifier.weight(1f))
                Box(Modifier.width(82.dp).height(28.dp).clip(RoundedCornerShape(14.dp)).background(shimmer))
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth(0.9f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(shimmer))
            Spacer(Modifier.height(9.dp))
            Box(Modifier.fillMaxWidth(0.7f).height(12.dp).clip(RoundedCornerShape(6.dp)).background(shimmer))
        }
    }
}

@Composable
private fun HistoryTimelineItem(item: UpdateHistoryItem, isLatest: Boolean, isLast: Boolean) {
    // 轨道式条目：不包裹卡片，靠节点、版本号与留白建立层级。
    // 底部间距做进条目内部，竖线才能穿过间距保持连续，
    // 因此外层 LazyColumn 的 verticalArrangement 必须是 0。
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        verticalAlignment = Alignment.Top
    ) {
        HistoryTimelineMarker(isLatest = isLatest, isLast = isLast)
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (isLast) 0.dp else 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "V${item.ver}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isLatest) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface
                )
                if (isLatest) {
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        modifier = Modifier.padding(start = 8.dp)
                    ) {
                        Text(
                            text = "最新",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = item.date,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(10.dp))

            Column {
                item.desc.lineSequence()
                    .filter { it.isNotBlank() }
                    .forEach { line ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(vertical = 3.dp)
                        ) {
                            // 3dp 圆点替代「·」字符：字符宽度随字体变化，
                            // 圆点是固定尺寸，多行时能与正文左边缘精确对齐。
                            Box(
                                modifier = Modifier
                                    .padding(top = 9.dp)
                                    .size(3.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isLatest) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outline
                                    )
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = line.trimStart('-', '·', '•', ' '),
                                style = MaterialTheme.typography.bodyMedium,
                                lineHeight = 21.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
            }
        }
    }
}

@Composable
private fun HistoryTimelineMarker(isLatest: Boolean, isLast: Boolean) {
    Column(
        modifier = Modifier.width(26.dp).fillMaxHeight(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 最新版本用实心节点 + 淡色光晕强调；历史版本退为细描边空心环。
        Box(
            modifier = Modifier.padding(top = 2.dp).size(26.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isLatest) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                )
                Box(
                    modifier = Modifier
                        .size(13.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                )
            }
        }
        if (!isLast) {
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            )
        }
    }
}

@Composable
private fun HistoryState(
    icon: ImageVector,
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {}
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 84.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.size(88.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(40.dp))
            }
        }
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null) FilledTonalButton(onClick = onAction) { Text(actionLabel) }
    }
}

// ============================================================================
// Beta 计划卡片
// ============================================================================

@Composable
private fun BetaProgramCard(
    status: String,
    reason: String,
    submitting: Boolean,
    optIn: Boolean = true,
    eligible: Boolean = true,
    eligibilityMessage: String = "",
    optInSwitching: Boolean = false,
    onOptInChange: (Boolean) -> Unit = {},
    onReasonChange: (String) -> Unit,
    onApply: () -> Unit
) {
    val approved  = status == "approved"
    val pending   = status == "pending"
    val loggedOut = status == "not_logged_in"
    val loading   = status == "loading"
    UpdateSectionCard(title = "Beta 计划", icon = Icons.Filled.NewReleases) {
        SuggestionChip(
            onClick = {},
            label   = { Text(if (approved && optIn) "Beta 通道" else "Stable 通道") },
            icon    = { Icon(if (approved && optIn) Icons.Filled.Verified else Icons.Filled.Security, null, Modifier.size(16.dp)) }
        )
        Spacer(Modifier.height(8.dp))
        Text(
            when {
                loading  -> "正在获取 Beta 资格状态"
                approved && optIn  -> "你已加入 Beta 通道，当前只接收 Beta 测试版本；关闭开关后恢复正式版更新。"
                approved && !optIn -> "你已通过 Beta 审核但当前处于退出状态，仅接收正式版更新。"
                pending  -> "申请正在审核，审核通过后自动切换到 Beta 通道。"
                loggedOut -> "注册并登录账号后可以申请 Beta 测试资格。"
                status == "rejected" -> "上次申请未通过，你可以补充原因后重新申请。"
                status == "revoked"  -> "Beta 权限已撤销，你可以重新提交申请。"
                !eligible -> "暂不符合 Beta 申请条件：$eligibilityMessage"
                else -> "Beta 版本包含预发布功能，可能存在稳定性问题。"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // ★ 审批通过后可自由加入/退出 Beta
        if (approved) {
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "加入 Beta 更新",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            if (optIn) "当前仅接收 Beta 测试更新" else "当前仅接收正式版更新",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ExpressiveSwitch(
                        checked = optIn,
                        onCheckedChange = onOptInChange,
                        enabled = !optInSwitching
                    )
                }
            }
        }
        if (!approved && !pending && !loggedOut && !loading) {
            if (!eligible) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "暂不能提交申请：$eligibilityMessage",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = reason,
                onValueChange = onReasonChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("申请原因") },
                minLines = 2,
                maxLines = 4
            )
            Spacer(Modifier.height(10.dp))
            Button(onClick = onApply, enabled = !submitting && eligible, modifier = Modifier.fillMaxWidth()) {
                Text(if (submitting) "提交中" else "申请 Beta")
            }
        }
    }
}

// ============================================================================
// 公告弹窗（Material 3 AlertDialog，主题配色，布局优化）
// ============================================================================

@Composable
fun AnnouncementDialog(
    item:      RemoteAnnouncement,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val accentColor = if (item.important) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val accentContainer = if (item.important) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer

    AlertDialog(
        onDismissRequest = { if (!item.important) onDismiss() },
        shape = RoundedCornerShape(28.dp),
        icon = {
            Surface(shape = CircleShape, color = accentContainer, modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (item.important) Icons.Filled.Warning else Icons.Filled.Notifications,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        },
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    item.title,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.important) {
                        Surface(shape = RoundedCornerShape(6.dp), color = accentContainer) {
                            Text(
                                "重要公告",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accentColor
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        item.releaseDate,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    val contentHtml = if (!item.htmlContent.isNullOrBlank()) item.htmlContent else item.content
                    if (!item.htmlContent.isNullOrBlank()) {
                        val (annotatedText, linkRanges) = rememberHtmlAnnotatedString(
                            contentHtml,
                            MaterialTheme.colorScheme.onSurface,
                            MaterialTheme.colorScheme.primary
                        )
                        ClickableText(
                            annotatedText,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 24.sp
                            ),
                            onClick = { offset ->
                                linkRanges.firstOrNull { offset in it.first until it.second }
                                    ?.third
                                    ?.let(::safeAnnouncementUrl)
                                    ?.let { url ->
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        }
                                    }
                            }
                        )
                    } else {
                        Text(
                            item.content,
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 24.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(44.dp)
            ) { Text("我知道了", fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = {
            if (!item.important) {
                TextButton(onClick = onDismiss) { Text("稍后查看") }
            }
        }
    )
}

// ============================================================================
// 更新弹窗（Material 3 底部 Sheet 全新实现）
//  - 纯 MaterialTheme 配色，不再使用后台自定义背景色
//  - 默认完全展开，更新内容直接全部显示
//  - 下载进度使用 MD3 Expressive 波浪进度条
//  - Beta 更新显示独立标识
// ============================================================================

@Composable
fun UpdateDialog(
    info:       RemoteUpdateInfo,
    isBeta:     Boolean = false,
    onDismiss:  () -> Unit,
    onDownload: () -> Unit = {}
) {
    val context = LocalContext.current
    val downloadState by UpdateDownloadCoordinator.state.collectAsState()
    // ★ 强制更新 / 下载中不允许关闭。
    //   必须用 rememberUpdatedState 保证 confirmValueChange lambda 里读到最新值。
    val dismissAllowed by rememberUpdatedState(
        !info.isForce && downloadState !is UpdateDownloadState.Downloading
    )
    // ★ 修复强制更新"卡死"：以前用户下滑 sheet 会进入 Hidden 状态，
    //   但 onDismissRequest 里因强制更新不移除 composable，导致全屏触摸拦截层
    //   残留而 sheet 不可见，页面看似卡死。现在直接阻止 sheet 进入 Hidden。
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { value -> value != SheetValue.Hidden || dismissAllowed }
    )

    val dialogTitle = info.dialogTitle?.takeIf { it.isNotBlank() }
        ?: if (info.isForce) "需要强制更新" else "发现新版本"
    val forceUpdateLabel = info.forceUpdateLabel?.takeIf { it.isNotBlank() } ?: "强制更新"

    ModalBottomSheet(
        onDismissRequest = { if (dismissAllowed) onDismiss() },
        sheetState = sheetState,
        // ★ 强制更新时禁用返回键关闭
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !info.isForce),
        dragHandle = { if (!info.isForce) BottomSheetDefaults.DragHandle() else Spacer(Modifier.height(16.dp)) },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 20.dp)
        ) {
            // ── 头部：主题色图标 + 标题 + 渠道标识 ─────────────────
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(60.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(com.zfsn.visiodroidstudio.R.drawable.ic_launcher),
                            contentDescription = "VisioDroid Studio",
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            dialogTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isBeta) MaterialTheme.colorScheme.tertiaryContainer
                                    else MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                if (isBeta) "Beta 更新" else "正式版",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isBeta) MaterialTheme.colorScheme.onTertiaryContainer
                                        else MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        if (info.isForce) {
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.errorContainer
                            ) {
                                Text(
                                    forceUpdateLabel,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                    Text(
                        "V${info.version}  ·  ${info.releaseDate}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // ── 更新日志（默认全部展开显示）──────────────────────
            Text(
                "更新内容",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                // ★ 更新内容较多时限制高度并支持内部滚动，按钮始终可见
                Column(
                    modifier = Modifier
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    info.changelog
                        .split("\n")
                        .filter { it.isNotBlank() }
                        .forEach { line ->
                            Row(verticalAlignment = Alignment.Top) {
                                // ★ padding 放在 size 之前，避免图标被内缩；
                                //   top 偏移与 bodyMedium 首行基线对齐
                                Icon(
                                    Icons.Filled.CheckCircle, null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(top = 3.dp).size(16.dp)
                                )
                                Spacer(Modifier.width(9.dp))
                                Text(
                                    line.trimStart('-', '·', '•', ' '),
                                    lineHeight = 22.sp,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                }
            }

            // ── 下载进度（MD3 Expressive 波浪进度条）─────────────
            when (val state = downloadState) {
                is UpdateDownloadState.Downloading -> {
                    Spacer(Modifier.height(18.dp))
                    val progress = state.total?.takeIf { it > 0 }?.let { state.downloaded.toFloat() / it }
                    ExpressiveWavyProgressIndicator(
                        progress = { (progress ?: 0f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (state.total == null) "已下载 ${formatDownloadBytes(state.downloaded)}"
                        else "${((progress ?: 0f) * 100).toInt()}%  ·  ${formatDownloadBytes(state.downloaded)} / ${formatDownloadBytes(state.total)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                UpdateDownloadState.Verifying -> {
                    Spacer(Modifier.height(18.dp))
                    ExpressiveWavyProgressIndicator(
                        progress = { 1f },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.tertiary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("正在校验安装包完整性", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                is UpdateDownloadState.Failed -> {
                    Spacer(Modifier.height(14.dp))
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Error, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(state.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
                else -> Unit
            }

            Spacer(Modifier.height(20.dp))

            // ── 底部按钮 ──────────────────────────────────────────
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!info.isForce) {
                    FilledTonalButton(
                        onClick = { if (dismissAllowed) onDismiss() },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) { Text("稍后更新", fontWeight = FontWeight.Medium) }
                }
                Button(
                    onClick = {
                        when (downloadState) {
                            is UpdateDownloadState.Ready -> UpdateDownloadCoordinator.install(context)
                            is UpdateDownloadState.Downloading, UpdateDownloadState.Verifying -> Unit
                            else -> UpdateDownloadCoordinator.start(context, info)
                        }
                    },
                    enabled = downloadState !is UpdateDownloadState.Downloading && downloadState !is UpdateDownloadState.Verifying,
                    modifier = if (info.isForce) Modifier.fillMaxWidth().height(50.dp) else Modifier.weight(1.4f).height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.CloudDownload, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when (downloadState) {
                            is UpdateDownloadState.Ready -> "立即安装"
                            is UpdateDownloadState.Failed -> "重新下载"
                            is UpdateDownloadState.Downloading -> "下载中"
                            UpdateDownloadState.Verifying -> "校验中"
                            else -> if (info.isForce) "立即更新" else "下载更新"
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private fun formatDownloadBytes(value: Long): String = when {
    value >= 1024L * 1024L -> String.format(java.util.Locale.getDefault(), "%.1f MB", value / 1024.0 / 1024.0)
    value >= 1024L -> String.format(java.util.Locale.getDefault(), "%.1f KB", value / 1024.0)
    else -> "$value B"
}

// ============================================================================
// 英雄横幅组件
// ============================================================================

@Composable
private fun HeroBanner(
    hasUpdate:   Boolean,
    isChecking:  Boolean,
    checkFailed: UpdateCheckState.Failed?,
    updateInfo:  RemoteUpdateInfo?
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                    )
                )
            )
            .padding(horizontal = 20.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // App 图标圆形背景
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.SystemUpdate,
                    contentDescription  = null,
                    tint     = Color.White,
                    modifier = Modifier.size(38.dp)
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                "VisioDroid Studio",
                style      = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color      = Color.White.copy(alpha = 0.9f)
            )

            Spacer(Modifier.height(6.dp))

            Text(
                "V$UPDATE_CURRENT_VERSION",
                style      = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.ExtraBold,
                color      = Color.White
            )

            Spacer(Modifier.height(6.dp))

            Text(
                "Build $UPDATE_CURRENT_VERSION_CODE  ·  $UPDATE_CURRENT_CHANNEL",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f)
            )

            Spacer(Modifier.height(20.dp))

            // 状态胶囊（固定最小高度，防止状态切换时布局跳变）
            Box(
                modifier         = Modifier.height(36.dp),
                contentAlignment = Alignment.Center
            ) {
            when {
                isChecking -> {
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier          = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExpressiveLoadingIndicator(
                                modifier = Modifier.size(16.dp),
                                contained = false,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "正在检查更新…",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                checkFailed != null -> {
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Row(
                            modifier          = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.Error,
                                null,
                                tint     = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "检查失败",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
                hasUpdate -> {
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier          = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.NewReleases,
                                null,
                                tint     = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "发现新版本 V${updateInfo?.version}",
                                style      = MaterialTheme.typography.labelLarge,
                                color      = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                else -> {
                    Surface(
                        shape = RoundedCornerShape(50.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier          = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                null,
                                tint     = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "已是最新版本",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            } // end when
            } // end Box
        }
    }
}

// ============================================================================
// 新版本详情卡片
// ============================================================================

@Composable
private fun UpdateDetailCard(
    info:       RemoteUpdateInfo,
    onDownload: () -> Unit
) {
    UpdateSectionCard(title = "新版本详情", icon = Icons.Filled.SystemUpdate) {
        // 版本信息 Chips
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier              = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            SuggestionChip(
                onClick = {},
                label   = { Text("V${info.version}", maxLines = 1, softWrap = false, overflow = TextOverflow.Clip) },
                icon    = { Icon(Icons.Filled.NewReleases, null, Modifier.size(16.dp)) },
                colors  = SuggestionChipDefaults.suggestionChipColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
            SuggestionChip(
                onClick = {},
                label   = { Text(info.releaseDate, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip) },
                icon    = { Icon(Icons.Filled.Schedule, null, Modifier.size(16.dp)) }
            )
            SuggestionChip(
                onClick = {},
                label   = { Text("#${info.versionCode}", maxLines = 1, softWrap = false, overflow = TextOverflow.Clip) },
                icon    = { Icon(Icons.Filled.Verified, null, Modifier.size(16.dp)) }
            )
        }

        // 强制更新警告
        if (info.isForce) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape    = RoundedCornerShape(10.dp),
                color    = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier          = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Error,
                        null,
                        tint     = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "该版本为强制更新，必须先完成更新后才能继续使用",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // 更新日志（逐行格式化）
        Text(
            "更新日志",
            fontWeight = FontWeight.Bold,
            style      = MaterialTheme.typography.titleSmall
        )
        Spacer(Modifier.height(8.dp))
        Surface(
            shape    = RoundedCornerShape(10.dp),
            color    = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier              = Modifier.padding(12.dp),
                verticalArrangement   = Arrangement.spacedBy(6.dp)
            ) {
                info.changelog
                    .split("\n")
                    .filter { it.isNotBlank() }
                    .forEach { line ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text(
                                "•",
                                color    = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 6.dp, top = 1.dp),
                                style    = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                line.trimStart('-', '·', '•', ' '),
                                lineHeight = 24.sp,
                                style      = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
            }
        }

        Spacer(Modifier.height(16.dp))

        // 下载按钮
        ExpressiveButton(
            onClick      = onDownload,
            modifier     = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape        = RoundedCornerShape(14.dp),
            colors       = if (info.isForce)
                ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            else
                ButtonDefaults.buttonColors()
        ) {
            Icon(Icons.Filled.CloudDownload, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(
                if (info.isForce) "立即更新（强制）" else "立即下载更新",
                style      = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

// ============================================================================
// 版本历史行
// ============================================================================

@Composable
private fun HistoryRow(item: UpdateHistoryItem) {
    Row(
        modifier          = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        SuggestionChip(
            onClick = {},
            label   = { Text(item.ver, style = MaterialTheme.typography.labelMedium) },
            colors  = SuggestionChipDefaults.suggestionChipColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            )
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                item.date,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(item.desc, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

// ============================================================================
// 版本历史骨架加载态（Shimmer 动效）
// ============================================================================

@Composable
private fun HistorySkeletonRows() {
    val transition = rememberInfiniteTransition(label = "skeleton_shimmer")
    val translateAnim by transition.animateFloat(
        initialValue  = -600f,
        targetValue   = 1200f,
        animationSpec = infiniteRepeatable(
            animation  = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_offset"
    )

    val shimmerBase    = MaterialTheme.colorScheme.onSurface
    val shimmerBrush   = Brush.linearGradient(
        colors = listOf(
            shimmerBase.copy(alpha = 0.05f),
            shimmerBase.copy(alpha = 0.13f),
            shimmerBase.copy(alpha = 0.05f)
        ),
        start = Offset(translateAnim, 0f),
        end   = Offset(translateAnim + 600f, 200f)
    )

    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        repeat(4) { index ->
            if (index > 0) {
                HorizontalDivider(
                    modifier  = Modifier.padding(vertical = 10.dp),
                    thickness = 0.5.dp,
                    color     = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )
            }
            Row(
                modifier          = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                // 版本 Chip 骨架
                Box(
                    modifier = Modifier
                        .width(54.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(shimmerBrush)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    // 日期行骨架
                    Box(
                        modifier = Modifier
                            .width(70.dp)
                            .height(11.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(shimmerBrush)
                    )
                    Spacer(Modifier.height(6.dp))
                    // 描述行骨架（宽度错开，更自然）
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (index % 2 == 0) 0.88f else 0.76f)
                            .height(13.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(shimmerBrush)
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (index % 2 == 0) 0.60f else 0.72f)
                            .height(13.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(shimmerBrush)
                    )
                }
            }
        }
    }
}

// ============================================================================
// 公告卡片（带重要徽章）
// ============================================================================

@Composable
private fun AnnouncementCard(
    item:    RemoteAnnouncement,
    onClick: () -> Unit
) {
    UpdateSectionCard(
        title = item.title.ifBlank { if (item.important) "重要公告" else "公告" },
        icon  = if (item.important) Icons.Filled.Warning else Icons.Filled.Notifications
    ) {
        Row(
            modifier          = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    Icons.Filled.Schedule, null,
                    tint     = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    item.releaseDate,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            ExpressiveTextButton(onClick = onClick) { Text("查看") }
        }

        Spacer(Modifier.height(8.dp))

        Text(
            text      = item.content.lines().take(2).joinToString("\n"),
            lineHeight = 26.sp,
            style      = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
            color      = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines   = 2
        )
    }
}

// ============================================================================
// 通用 Section 卡片（零阴影，细描边风格）
// ============================================================================

@Composable
private fun UpdateSectionCard(
    title:   String,
    icon:    ImageVector,
    content: @Composable () -> Unit
) {
    ExpressiveCard(
        modifier  = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .animateContentSize(tween(280)),
        shape     = RoundedCornerShape(16.dp),
        colors    = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border    = BorderStroke(
            width = 0.8.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        icon,
                        null,
                        tint     = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    title,
                    fontWeight = FontWeight.SemiBold,
                    style      = MaterialTheme.typography.titleSmall
                )
            }
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

// ============================================================================
// 开源版：更新与公告数据源占位实现
// 默认不请求任何服务，返回"无更新/无公告"；对接方式见 docs/UPDATE_INTEGRATION.md
// ============================================================================
object UpdateRemoteClient {
    suspend fun fetchHome(channel: String = UPDATE_CURRENT_CHANNEL): Pair<RemoteHomePayload?, String> =
        null to "开源版未内置更新服务"

    suspend fun fetchDonors(): List<DonorInfo>? = null

    suspend fun fetchAdsConfig(): Pair<String?, String> = null to "开源版未集成广告"

    suspend fun fetchAdsSupportStats(): Pair<JSONObject?, String> = null to "开源版未集成广告"

    suspend fun createAnonymousRewardEvent(deviceId: String): Pair<JSONObject?, String> =
        null to "开源版未集成广告"

    suspend fun checkUpdate(channel: String = UPDATE_CURRENT_CHANNEL): Pair<RemoteUpdateInfo?, String> =
        null to "开源版未内置更新服务"

    suspend fun fetchHistory(channel: String = UPDATE_CURRENT_CHANNEL): Pair<List<UpdateHistoryItem>?, String> =
        null to "开源版未内置更新历史"

    fun closeHistory() = Unit
}
