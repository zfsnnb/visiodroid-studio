@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.zfsn.visiodroidstudio.ui.editor

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.MimeTypeMap
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebChromeClient.FileChooserParams
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebStorage
import android.os.Bundle
import com.zfsn.visiodroidstudio.ui.expressive.Toast
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import com.zfsn.visiodroidstudio.ui.theme.effectiveAppDark
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetState
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLDecoder
import java.net.URL
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import androidx.core.content.FileProvider
import android.webkit.WebResourceRequest
import androidx.compose.material3.Badge
import com.zfsn.visiodroidstudio.ui.editor.php.PHPServerHelper
import com.zfsn.visiodroidstudio.ui.editor.database.DatabaseSessionCoordinator
import com.zfsn.visiodroidstudio.ui.editor.database.PhpAcquireRequest
import com.zfsn.visiodroidstudio.ui.editor.database.PhpLease
import com.zfsn.visiodroidstudio.ui.editor.node.NodeServerHelper
import com.zfsn.visiodroidstudio.ui.editor.node.EmbeddedNodeRuntime
import com.zfsn.visiodroidstudio.ui.editor.node.NodeScriptSession
import com.zfsn.visiodroidstudio.ui.editor.node.NodeScriptTerminal
import com.zfsn.visiodroidstudio.ui.editor.node.NodeSessionController
import com.zfsn.visiodroidstudio.ui.editor.node.NodeSessionSnapshot
import com.zfsn.visiodroidstudio.ui.editor.node.NodeOutputPresentationState
import com.zfsn.visiodroidstudio.performance.PerformanceMonitor
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveLoadingIndicator

private const val PREVIEW_LIVE_PATH = "__visiodroid_preview_live__.html"
private const val ERUDA_ASSET_PATH = "console/eruda-zh-3.0.11.min.js"
private const val ERUDA_VIRTUAL_PATH = "__eruda.js"
private const val PREVIEW_PREPARATION_TIMEOUT_MILLIS = PreviewLoadingState.PREPARATION_TIMEOUT_MILLIS
private const val NODE_SCRIPT_READY_POLL_MILLIS = 50L
private const val PREVIEW_CACHE_CLEAR_TIMEOUT_MILLIS = 5_000L
private const val PREVIEW_CACHE_CLEAR_POLL_MILLIS = 50L

private fun sanitizePreviewPageTitle(title: String?, fileName: String): String? = title
    ?.trim()
    ?.takeIf {
        it.isNotBlank() &&
            !it.equals(fileName, ignoreCase = true) &&
            !it.equals("about:blank", ignoreCase = true) &&
            !URLUtil.isValidUrl(it)
    }

private fun decodeJavascriptString(value: String?): String? {
    if (value.isNullOrBlank() || value == "null") return null
    return runCatching { JSONArray("[$value]").optString(0) }.getOrNull()
}

enum class PreviewContentType { HTML, CSS, JS, PHP, NODEJS, IMAGE, AUDIO, TEXT, BINARY, MISSING_HTML }

enum class DesktopMode(val label: String, val description: String, val userAgent: String?) {
    AUTO(
        "自动 (移动端)",
        "使用设备默认 User-Agent",
        null
    ),
    CHROME(
        "Chrome 桌面",
        "Windows · Chrome 125",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"
    ),
    EDGE(
        "Edge 桌面",
        "Windows · Edge 125",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36 Edg/125.0.0.0"
    ),
    FIREFOX(
        "Firefox 桌面",
        "Windows · Firefox 126",
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:126.0) Gecko/20100101 Firefox/126.0"
    ),
    SAFARI(
        "Safari 桌面",
        "macOS · Safari 17.5",
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_5) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Safari/605.1.15"
    );

    val isDesktopMode: Boolean get() = this != AUTO
}

/** 桌面视口缩放比例：null = 不缩放（AUTO 移动端）；否则为 textZoom 百分比 */
fun DesktopMode.defaultTextZoom(): Int = when (this) {
    DesktopMode.AUTO -> 100
    else             -> 50  // 默认 50%，用户可通过自定义缩放覆盖
}

data class PreviewRequest(
    val projectPath: String,
    val sourceFile: File,
    val sourceContent: String,
    val contentRevision: Int,
    val contentType: PreviewContentType,
    val previewHtmlFile: File? = null,
    val snapshotRoot: File? = null,
    val snapshotGeneration: Long = 0L,
    val snapshotOwner: PreviewSnapshotOwner? = null,
) {
    val runtimeProjectDir: File get() = snapshotRoot ?: File(projectPath)
    fun runtimeFile(logicalFile: File): File = snapshotRoot?.let { root ->
        mapPreviewRuntimeFile(File(projectPath), root, logicalFile)
    } ?: logicalFile
}
data class PreviewRenderResult(val html: String, val title: String, val baseUrl: String)

/**
 * 预览页面在本地服务器上的路径。
 * 优先使用项目内的真实文件相对路径，让地址栏与调试工具显示用户实际编辑的文件名，
 * 而不是内部虚拟文件名；无法定位真实文件时才回退到虚拟路径。
 */
private fun previewPagePath(request: PreviewRequest): String {
    fun relativeTo(rootDir: File?, file: File?): String? {
        val root = rootDir?.let { runCatching { it.canonicalFile }.getOrNull() } ?: return null
        val canonical = file?.let { runCatching { it.canonicalFile }.getOrNull() } ?: return null
        val rootPath = root.absolutePath.trimEnd(File.separatorChar)
        if (!canonical.absolutePath.startsWith(rootPath + File.separator)) return null
        return canonical.absolutePath.removePrefix(rootPath + File.separator).replace(File.separatorChar, '/')
    }
    // 先按项目根目录定位；PHP / Node 预览运行在快照目录里，再按快照根目录定位。
    fun locate(file: File?): String? =
        relativeTo(File(request.projectPath), file) ?: relativeTo(request.snapshotRoot, file)

    val target = when (request.contentType) {
        PreviewContentType.HTML, PreviewContentType.PHP -> locate(request.sourceFile)
        PreviewContentType.CSS, PreviewContentType.JS -> locate(request.previewHtmlFile) ?: locate(request.sourceFile)
        // 音频页面通过 baseUrl + 文件名加载源文件，不能占用它自己的路径。
        PreviewContentType.AUDIO -> null
        PreviewContentType.IMAGE, PreviewContentType.TEXT, PreviewContentType.BINARY,
        PreviewContentType.MISSING_HTML, PreviewContentType.NODEJS -> locate(request.sourceFile)
    }
    if (target != null && target.isNotBlank() && !target.split('/').contains("..")) return target
    // 兜底也要用真实文件名，避免地址栏和调试工具里出现内部虚拟文件名；
    // 音频预览页面的 <audio> 会用 baseUrl + 源文件名加载源文件，不能占用源文件路径。
    if (request.contentType == PreviewContentType.AUDIO) return PREVIEW_LIVE_PATH
    val fallback = (request.sourceFile.takeIf { request.contentType != PreviewContentType.CSS && request.contentType != PreviewContentType.JS }
        ?: request.previewHtmlFile)
        ?.name?.trim()?.takeIf { it.isNotBlank() && !it.contains('?') && !it.contains('#') }
    return fallback ?: PREVIEW_LIVE_PATH
}

private fun Context.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) { if (current is Activity) return current; current = current.baseContext }
    return null
}

private fun File.safeReadText(fallback: String = ""): String = try { if (exists() && isFile) readText() else fallback } catch (_: Exception) { fallback }
private fun escapeHtml(text: String): String = buildString(text.length + 16) { text.forEach { c -> when (c) { '<' -> append("&lt;"); '>' -> append("&gt;"); '&' -> append("&amp;"); '"' -> append("&quot;"); '\'' -> append("&#39;"); else -> append(c) } } }
private fun escapeForStyleTag(text: String): String  = text.replace("</", "<\\/")
private fun escapeForScriptTag(text: String): String = text.replace("</", "<\\/")

private fun loadErudaScriptFromAssets(context: Context): String? = try { context.assets.open(ERUDA_ASSET_PATH).bufferedReader(Charsets.UTF_8).use { it.readText() } } catch (_: Exception) { null }

private fun normalizeBaseUrl(dirPath: String, projectRootPath: String, serverPort: Int): String {
    val rootNorm = projectRootPath.trimEnd('/', '\\')
    val dirNorm  = dirPath.trimEnd('/', '\\')
    val relative = dirNorm.removePrefix(rootNorm).trimStart('/', '\\')
    return if (relative.isEmpty()) "http://127.0.0.1:$serverPort/" else "http://127.0.0.1:$serverPort/$relative/"
}

private fun findBaseHtmlFile(projectDir: File): File? {
    val directCandidates = listOf(File(projectDir, "index.html"), File(projectDir, "index.htm"), File(projectDir, "assets/index.html"), File(projectDir, "app/src/main/assets/index.html"))
    directCandidates.firstOrNull { it.exists() && it.isFile }?.let { return it }
    return try { projectDir.walkTopDown().firstOrNull { file -> file.isFile && file.extension.lowercase(Locale.getDefault()) in setOf("html", "htm", "xhtml") } } catch (_: Exception) { null }
}

private fun collectHtmlFiles(projectDir: File): List<File> = try {
    projectDir.walkTopDown().filter { it.isFile && it.extension.lowercase(Locale.getDefault()) in setOf("html", "htm", "xhtml") }
        .sortedWith(compareBy<File>({ !it.name.equals("index.html", ignoreCase = true) && !it.name.equals("index.htm", ignoreCase = true) }, { it.absolutePath.length }, { it.absolutePath })).toList()
} catch (_: Exception) { emptyList() }

private fun htmlReferencesTarget(htmlFile: File, targetFile: File, projectDir: File): Boolean {
    val content = htmlFile.safeReadText()
    if (content.isBlank()) return false
    val relativePath = try { targetFile.absolutePath.removePrefix(projectDir.absolutePath).trimStart('/', '\\') } catch (_: Exception) { targetFile.name }.replace('\\', '/')
    val parentName = targetFile.parentFile?.name.orEmpty()
    val candidates = listOf(targetFile.name, targetFile.nameWithoutExtension, relativePath, "./$relativePath", "../$relativePath", if (parentName.isNotBlank()) "$parentName/${targetFile.name}" else null, if (parentName.isNotBlank()) "$parentName/${targetFile.nameWithoutExtension}" else null).filterNotNull().filter { it.isNotBlank() }.distinct()
    return candidates.any { token -> content.contains(token, ignoreCase = true) }
}

private fun resolvePreviewHtmlFile(projectPath: String, sourceFile: File): File? {
    val projectDir = File(projectPath)
    val htmlFiles = collectHtmlFiles(projectDir)
    if (htmlFiles.isEmpty()) return null
    if (sourceFile.exists() && sourceFile.isFile && sourceFile.extension.lowercase(Locale.getDefault()) in setOf("html", "htm", "xhtml")) { return sourceFile }
    val ext = sourceFile.extension.lowercase(Locale.getDefault())
    if (ext in setOf("css", "scss", "less", "js", "jsx", "ts", "tsx", "mjs", "cjs")) {
        return htmlFiles.firstOrNull { htmlReferencesTarget(it, sourceFile, projectDir) }
    }
    return htmlFiles.firstOrNull()
}

private fun injectAfterHeadOpen(source: String, block: String): String {
    val regex = Regex("<head(\\s[^>]*)?>", RegexOption.IGNORE_CASE)
    val match = regex.find(source)
    return if (match != null) {
        val insertPos = match.range.last + 1
        source.substring(0, insertPos) + "\n$block\n" + source.substring(insertPos)
    } else {
        val htmlTagRegex = Regex("<html(\\s[^>]*)?>", RegexOption.IGNORE_CASE)
        val htmlMatch = htmlTagRegex.find(source)
        if (htmlMatch != null) {
            val pos = htmlMatch.range.last + 1
            source.substring(0, pos) + "\n<head>\n$block\n</head>\n" + source.substring(pos)
        } else {
            "<head>\n$block\n</head>\n$source"
        }
    }
}

private fun injectBeforeClosingTag(source: String, tag: String, block: String): String {
    val idx = source.lastIndexOf(tag, ignoreCase = true)
    return if (idx >= 0) source.substring(0, idx) + block + source.substring(idx) else source + block
}

private fun buildSupportScript(consoleEnabled: Boolean, consoleConfigJson: String = "{}"): String {
    return buildConsoleSupportScript(consoleEnabled, consoleConfigJson)
}

private fun downloadAttributeProxyScript(): String = """
(function(){
  if (window.__vdsDownloadProxyInstalled) return;
  window.__vdsDownloadProxyInstalled = true;
  document.addEventListener('click', function(event) {
    var node = event.target;
    while (node && node.tagName !== 'A') node = node.parentElement;
    if (!node || !node.hasAttribute('download')) return;
    var href = node.href || '';
    if (!/^https?:\/\//i.test(href)) return;
    var bridge = window.VDS || window.Shell;
    if (!bridge || typeof bridge.downloadFile !== 'function') return;
    event.preventDefault();
    bridge.downloadFile(href, node.getAttribute('download') || '', node.type || '');
  }, true);
})();
""".trimIndent()

private fun withHtmlShell(title: String, baseUrl: String, bodyContent: String, consoleEnabled: Boolean, consoleConfigJson: String): String {
    val consoleBlock = buildSupportScript(consoleEnabled, consoleConfigJson)
    return """<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8" /><meta name="viewport" content="width=device-width, initial-scale=1.0" /><base href="$baseUrl" />$consoleBlock<title>${escapeHtml(title)}</title><style>html, body { margin: 0; padding: 0; width: 100%; }.preview-empty {display: flex; align-items: center; justify-content: center;min-height: 100vh; font-family: sans-serif; font-size: 14px;color: #888; padding: 24px; text-align: center; box-sizing: border-box;}.preview-text {font-family: monospace; font-size: 13px; white-space: pre-wrap;word-break: break-all; padding: 16px; color: #ddd;background: #1a1c20; min-height: 100vh; box-sizing: border-box; margin: 0;}</style></head><body>$bodyContent</body></html>"""
}

private fun resolveMimeTypes(acceptTypes: Array<String>): Array<String> {
    val cleaned = acceptTypes.map { it.trim() }.filter { it.isNotBlank() }.distinct()
    return if (cleaned.isEmpty()) arrayOf("*/*") else cleaned.toTypedArray()
}

private fun renderPreviewHtml(context: Context, request: PreviewRequest, consoleEnabled: Boolean, consoleConfigJson: String, userAgent: String, serverPort: Int): PreviewRenderResult {
    val projectDir = File(request.projectPath)
    val resolvedHtmlFile = when (request.contentType) { PreviewContentType.MISSING_HTML -> null else -> request.previewHtmlFile?.takeIf { it.exists() && it.isFile } ?: resolvePreviewHtmlFile(request.projectPath, request.sourceFile) }
    val baseFile = resolvedHtmlFile ?: request.sourceFile
    val baseUrl  = normalizeBaseUrl((baseFile.parentFile ?: projectDir).absolutePath, request.projectPath, serverPort)
    // An empty editor buffer is valid preview content. Falling back to disk here
    // resurrects text the user has deleted but has not saved yet.
    val sourceText = request.sourceContent
    val supportScript = buildSupportScript(consoleEnabled, consoleConfigJson)
    val title = when (request.contentType) { PreviewContentType.HTML, PreviewContentType.CSS, PreviewContentType.JS, PreviewContentType.PHP, PreviewContentType.NODEJS -> baseFile.name.ifBlank { request.sourceFile.name.ifBlank { "预览" } } else -> request.sourceFile.name.ifBlank { "预览" } }

    val html = when (request.contentType) {
        PreviewContentType.HTML -> {
            val raw = sourceText
            val baseBlock = """<base href="$baseUrl" />$supportScript"""
            val merged = when { raw.contains("<head", ignoreCase = true) -> injectAfterHeadOpen(raw, baseBlock); raw.contains("<html", ignoreCase = true) -> injectAfterHeadOpen(raw, baseBlock); else -> withHtmlShell(title, baseUrl, raw, consoleEnabled, consoleConfigJson) }
            if (merged.contains("<html", ignoreCase = true)) merged else withHtmlShell(title, baseUrl, merged, consoleEnabled, consoleConfigJson)
        }
        PreviewContentType.CSS -> {
            val htmlTarget = resolvedHtmlFile
            if (htmlTarget == null) { withHtmlShell(title, baseUrl, """<div class="preview-empty">未找到与当前文件关联的 HTML 文件</div>""", consoleEnabled, consoleConfigJson) } else {
                val template = htmlTarget.safeReadText().ifBlank { findBaseHtmlFile(projectDir)?.safeReadText().orEmpty() }
                if (template.isBlank()) { withHtmlShell(title, baseUrl, """<div class="preview-empty">未找到可用于 CSS 预览的 HTML 模板</div>""", consoleEnabled, consoleConfigJson) } else {
                    val css = escapeForStyleTag(sourceText)
                    val merged = injectAfterHeadOpen(template, """<base href="$baseUrl" /><style id="__preview_css">$css</style>$supportScript""")
                    if (merged.contains("<html", ignoreCase = true)) merged else withHtmlShell(title, baseUrl, merged, consoleEnabled, consoleConfigJson)
                }
            }
        }
        PreviewContentType.JS -> {
            val htmlTarget = resolvedHtmlFile
            if (htmlTarget == null) { withHtmlShell(title, baseUrl, """<div class="preview-empty">未找到与当前文件关联的 HTML 文件</div>""", consoleEnabled, consoleConfigJson) } else {
                val template = htmlTarget.safeReadText().ifBlank { findBaseHtmlFile(projectDir)?.safeReadText().orEmpty() }
                if (template.isBlank()) { withHtmlShell(title, baseUrl, """<div class="preview-empty">未找到可用于 JS 预览的 HTML 模板</div>""", consoleEnabled, consoleConfigJson) } else {
                    val js = escapeForScriptTag(sourceText)
                    val withBase = injectAfterHeadOpen(template, """<base href="$baseUrl" />$supportScript""")
                    val merged = if (withBase.contains("</body>", ignoreCase = true)) { injectBeforeClosingTag(withBase, "</body>", """<script>$js</script>""") } else { withBase + """<script>$js</script>""" }
                    if (merged.contains("<html", ignoreCase = true)) merged else withHtmlShell(title, baseUrl, merged, consoleEnabled, consoleConfigJson)
                }
            }
        }
        PreviewContentType.PHP -> { withHtmlShell(title, baseUrl, """<div class="preview-empty">正在启动 PHP 预览服务器...</div>""", consoleEnabled, consoleConfigJson) }
        PreviewContentType.NODEJS -> { withHtmlShell("Node.js 预览", baseUrl, """<div class="preview-empty"><strong>正在启动 Node.js 预览服务…</strong><br/>将使用已安装的 Node runtime 执行 <code>server.js</code> 并打开本地服务。</div>""", consoleEnabled, consoleConfigJson) }
        PreviewContentType.IMAGE -> { val src = request.sourceFile.absolutePath; withHtmlShell(title, baseUrl, """<div style="display:flex;min-height:100vh;align-items:center;justify-content:center;padding:16px"><img src="file://$src" style="max-width:100%;max-height:100vh;object-fit:contain;border-radius:16px" /></div>""", consoleEnabled, consoleConfigJson) }
        PreviewContentType.AUDIO -> { withHtmlShell(title, baseUrl, """<div style="display:flex;min-height:100vh;align-items:center;justify-content:center;padding:24px"><div style="width:min(560px,100%);padding:24px;border-radius:24px;background:#172033;color:#fff"><h2 style="margin-top:0">音频预览</h2><p>${escapeHtml(request.sourceFile.name)}</p><audio controls preload="metadata" style="width:100%" src="${baseUrl}${Uri.encode(request.sourceFile.name)}"></audio></div></div>""", consoleEnabled, consoleConfigJson) }
        PreviewContentType.BINARY -> { withHtmlShell(title, baseUrl, """<div class="preview-empty">当前文件是二进制内容，无法进行网页预览。</div>""", consoleEnabled, consoleConfigJson) }
        PreviewContentType.MISSING_HTML -> { withHtmlShell(title, baseUrl, """<div class="preview-empty">未找到与当前文件关联的 HTML 文件</div>""", consoleEnabled, consoleConfigJson) }
        PreviewContentType.TEXT -> { withHtmlShell(title, baseUrl, """<div class="preview-text">${escapeHtml(sourceText)}</div>""", consoleEnabled, consoleConfigJson) }
    }
    return PreviewRenderResult(html = html, title = title, baseUrl = baseUrl)
}

// ─────────────────────────────────────────────────────────────────────────────
// 电脑模式底部弹窗 — 优化后的 MD3 UI 带有丝滑滑块
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun PreviewDesktopModeSheet(
    currentMode: DesktopMode,
    customTextZoom: Int,
    onSelectMode: (DesktopMode) -> Unit,
    onTextZoomChange: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .size(width = 32.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.DesktopWindows,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "浏览器模式",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            // ── 模式列表 ──────────────────────────────────────────────
            DesktopMode.entries.forEach { mode ->
                val isSelected = mode == currentMode

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(
                            onClick = {
                                onSelectMode(mode)
                                // 可选：选中即刻关闭弹窗
                                // scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                            }
                        )
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                            else Color.Transparent
                        )
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    RadioButton(
                        selected = isSelected,
                        onClick = {
                            onSelectMode(mode)
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                        Text(
                            text = mode.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // ── 桌面模式缩放调节（仅桌面模式时显示，完全动态调整）──────────────────
            AnimatedVisibility(visible = currentMode != DesktopMode.AUTO) {
                Column {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "页面缩放",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.weight(1f))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "${customTextZoom}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Spacer(Modifier.height(4.dp))

                        // 使用滑块进行顺滑调整
                        Slider(
                            value = customTextZoom.toFloat(),
                            onValueChange = { onTextZoomChange(it.roundToInt()) },
                            valueRange = 25f..150f,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(
                            text = "调整滑块可实时预览页面缩放效果",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
    }
}

private data class JsAlertState(val message: String, val result: JsResult)
private data class JsConfirmState(val message: String, val result: JsResult)
private data class JsBeforeUnloadState(val message: String, val result: JsResult)
private data class JsPromptState(val message: String, val defaultValue: String, val result: JsPromptResult)
private data class DownloadPromptState(
    val url: String,
    val userAgent: String,
    val contentDisposition: String,
    val mimetype: String,
    val contentLength: Long,
    val title: String,
    val message: String,
    val extraInfo: String
)

private data class PendingWebPermission(
    val request: PermissionRequest,
    val origin: PreviewOrigin,
    val identity: PreviewIdentity,
    val loadKey: Int
)

private data class PendingGeoPermission(
    val originText: String,
    val callback: GeolocationPermissions.Callback,
    val origin: PreviewOrigin,
    val identity: PreviewIdentity,
    val loadKey: Int
)

private data class PendingFileChooser(
    val androidCallback: ValueCallback<Array<Uri>>?,
    val jsCallbackName: String?
)

private data class PendingPermissionResult(
    val webPermission: PendingWebPermission? = null,
    val jsCallbackName: String? = null
)

private data class PendingImagePick(
    val bridge: AndroidBridgeMedia,
    val maxWidth: Int,
    val maxHeight: Int,
    val quality: Int
)

private fun WebView.attachPreviewJavascriptInterfaces(
    bridge: AndroidBridge,
    consoleBridge: PreviewConsoleBridge,
    mediaBridge: AndroidBridgeMedia,
    sensorBridge: AndroidBridgeSensor,
    networkBridge: AndroidBridgeNetwork,
    systemBridge: AndroidBridgeSystem,
    uiBridge: AndroidBridgeUI
) {
    // Compatibility mode keeps synchronous APIs and fixed names. WebView exposes these objects to every frame;
    // lifecycle removal and each bridge's trusted top-level URL check define the available security boundary.
    addJavascriptInterface(bridge, "VDS")
    addJavascriptInterface(bridge, "Shell")
    addJavascriptInterface(consoleBridge, "VDSConsole")
    addJavascriptInterface(mediaBridge, "VDSMedia")
    addJavascriptInterface(sensorBridge, "VDSSensor")
    addJavascriptInterface(networkBridge, "VDSNet")
    addJavascriptInterface(systemBridge, "VDSSys")
    addJavascriptInterface(uiBridge, "VDSUI")
}

private fun WebView.removePreviewJavascriptInterfaces() {
    listOf("VDS", "Shell", "VDSConsole", "VDSMedia", "VDSSensor", "VDSNet", "VDSSys", "VDSUI", "VDSCacheClear")
        .forEach(::removeJavascriptInterface)
}

private class PreviewCacheClearJavascriptBridge(private val onComplete: () -> Unit) {
    @JavascriptInterface
    fun completed() = onComplete()
}

private class PreviewRuntimeCleanup(
    private val context: Context,
    private val nodeServerHelper: NodeServerHelper,
    private val requestSnapshotLease: PreviewSnapshotLease?,
) {
    private val cleanupExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "PreviewRuntimeCleanup").apply { isDaemon = true }
    }
    private val cleaned = AtomicBoolean(false)
    private val requestLeaseReleased = AtomicBoolean(false)
    @Volatile private var phpAcquire: PhpAcquireRequest? = null
    @Volatile private var phpLease: PhpLease? = null

    fun trackPhpAcquire(request: PhpAcquireRequest?) {
        phpAcquire = request
    }

    fun trackPhpLease(lease: PhpLease?) {
        phpLease = lease
    }

    fun releaseRequestSnapshotLease() {
        if (requestLeaseReleased.compareAndSet(false, true)) {
            requestSnapshotLease?.let(PreviewSnapshotCoordinator::release)
        }
    }

    fun cleanup() {
        if (!cleaned.compareAndSet(false, true)) return
        phpAcquire?.let(DatabaseSessionCoordinator::cancelPhpOnlyAcquire)
        phpAcquire = null
        DatabaseSessionCoordinator.releasePhpOnly(context, phpLease)
        phpLease = null
        nodeServerHelper.releasePreviewLease()
        releaseRequestSnapshotLease()
    }

    fun cleanupAsync() {
        cleanupExecutor.execute {
            try {
                cleanup()
            } finally {
                cleanupExecutor.shutdown()
            }
        }
    }
}

@Composable
fun PreviewScreen(
    request: PreviewRequest,
    desktopMode: DesktopMode,
    customTextZoom: Int,
    consoleEnabled: Boolean,
    fullscreen: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenBrowser: (Uri) -> Unit,
    onDesktopModeChange: (DesktopMode) -> Unit,
    onCustomTextZoomChange: (Int) -> Unit,
    onConsoleEnabledChange: (Boolean) -> Unit,
    onFullscreenChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val view    = LocalView.current
    val previewPrefs = remember { context.getSharedPreferences("VisioDroid_Preview_Settings", Context.MODE_PRIVATE) }
    val logicalProjectDir = remember(request.projectPath) { File(request.projectPath) }
    val projectDir = remember(request.snapshotRoot, request.projectPath) { request.runtimeProjectDir }
    val localServer = remember(request.projectPath) { LocalServer.getInstance(projectDir) }
    val serverPort = localServer.actualPort
    var menuExpanded        by remember { mutableStateOf(false) }
    var showModeSheet       by remember { mutableStateOf(false) }
    var showPreviewPortDialog by remember { mutableStateOf(false) }
    var phpPreviewPortInput by remember { mutableStateOf(previewPrefs.getInt("php_preview_port", 5510).toString()) }
    var nodePreviewPortInput by remember { mutableStateOf(previewPrefs.getInt("node_preview_port", 5520).toString()) }
    var appliedPhpPreviewPort by remember { mutableIntStateOf(previewPrefs.getInt("php_preview_port", 5510)) }
    var appliedNodePreviewPort by remember { mutableIntStateOf(previewPrefs.getInt("node_preview_port", 5520)) }
    var nodeRunScriptMode by remember { mutableStateOf(previewPrefs.getBoolean("node_run_script_mode", false)) }
    var webViewRef          by remember { mutableStateOf<WebView?>(null) }
    val previewIdentity = remember(
        request.sourceFile.absolutePath,
        request.contentType,
        request.previewHtmlFile?.absolutePath,
        request.projectPath,
        nodeRunScriptMode,
        appliedPhpPreviewPort,
        appliedNodePreviewPort
    ) {
        PreviewIdentity(
            projectPath = request.projectPath,
            sourcePath = request.sourceFile.absolutePath,
            contentType = request.contentType.name,
            previewPath = request.previewHtmlFile?.absolutePath.orEmpty(),
            runtimeTarget = when (request.contentType) {
                PreviewContentType.NODEJS -> "node:$appliedNodePreviewPort:script=$nodeRunScriptMode:snapshot=${request.snapshotGeneration}"
                PreviewContentType.PHP -> "php:$appliedPhpPreviewPort:snapshot=${request.snapshotGeneration}"
                else -> "local:$serverPort"
            }
        )
    }
    val contentRevision = request.contentRevision
    var previewDocumentState by remember {
        mutableStateOf(PreviewDocumentState(previewIdentity, contentRevision))
    }
    var forceRefreshKey by remember { mutableIntStateOf(0) }
    var webViewGeneration by remember { mutableIntStateOf(0) }

    var renderedResult      by remember { mutableStateOf<PreviewRenderResult?>(null) }
    var restoredWebViewState by remember { mutableStateOf(false) }
    var pageHtmlTitle       by remember { mutableStateOf<String?>(null) }
    var pageHtmlTitleTargetKey by remember { mutableStateOf(previewIdentity) }
    val currentPreviewIdentity by rememberUpdatedState(previewIdentity)
    val currentPreviewLoadKey by rememberUpdatedState(previewDocumentState.loadKey)
    val currentPreviewFileName by rememberUpdatedState(request.sourceFile.name)
    val previewSessionTracker = remember { PreviewSessionTracker() }
    var bridgeRef           by remember { mutableStateOf<AndroidBridge?>(null) }
    var sensorRef           by remember { mutableStateOf<AndroidBridgeSensor?>(null) }
    var bridgeMediaRef      by remember { mutableStateOf<AndroidBridgeMedia?>(null) }

    val consoleEnabledRef = remember { mutableStateOf(consoleEnabled) }
    consoleEnabledRef.value = consoleEnabled
    val consoleState = remember { PreviewConsoleState() }
    val performanceMonitor = remember(projectDir) { PerformanceMonitor(context, projectDir) }
    var activePreviewCallback by remember { mutableStateOf<PreviewLoadCallback?>(null) }
    val consoleConfigJson = buildConsoleSettingsJson(consoleState)
    val consoleBridge = remember {
        PreviewConsoleBridge(
            state = consoleState,
            isEnabled = { consoleEnabledRef.value }
        )
    }
    var attachPreviewInterfaces by remember { mutableStateOf<(() -> Unit)?>(null) }
    DisposableEffect(consoleBridge) {
        onDispose { consoleBridge.close() }
    }
    DisposableEffect(performanceMonitor) {
        onDispose { performanceMonitor.closeAll() }
    }
    LaunchedEffect(consoleState.perf.lastOrNull()?.timestamp, performanceMonitor) {
        consoleState.perf.lastOrNull()?.let { sample ->
            val frameTime = if (sample.fps > 0f) 1000f / sample.fps else 0f
            performanceMonitor.recordFrame(
                frameTimeMs = frameTime.takeIf { it > 0f },
                timestampMs = sample.timestamp,
                memoryMb = sample.memoryMb.takeIf { it > 0f }
            )
        }
    }
    val requestConsoleSnapshot: () -> Unit = remember {
        {
            webViewRef?.post {
                webViewRef?.evaluateJavascript(buildConsoleRequestSnapshotScript(), null)
            }
            Unit
        }
    }
    val executeConsoleScript: (String) -> Unit = remember {
        { code: String ->
            webViewRef?.post {
                webViewRef?.evaluateJavascript(buildConsoleEvalScript(code), null)
            }
            Unit
        }
    }
    val reloadPreview: () -> Unit = remember {
        {
            webViewRef?.post { webViewRef?.reload() }
            Unit
        }
    }
    val clearSvgCache: () -> Unit = remember {
        {
            webViewRef?.post {
                webViewRef?.clearCache(true)
                webViewRef?.reload()
                recordSvgCacheCleared(consoleState)
                webViewRef?.evaluateJavascript(buildConsoleRequestSnapshotScript(), null)
            }
            Unit
        }
    }
    val reinjectConsoleScript: (String) -> Unit = remember {
        { script: String ->
            webViewRef?.post {
                webViewRef?.evaluateJavascript(script, null)
            }
            Unit
        }
    }
    val highlightConsoleText: (String) -> Unit = remember {
        { text: String ->
            webViewRef?.post {
                webViewRef?.evaluateJavascript(buildHighlightScript(text), null)
            }
            Unit
        }
    }

    var loadingState        by remember(previewDocumentState.loadKey) { mutableStateOf(PreviewLoadingState.preparing()) }
    var historyBoundary     by remember(previewDocumentState.loadKey) { mutableStateOf(PreviewHistoryBoundary()) }
    val fileChooserRequests = remember { PreviewActivityRequestTracker<PendingFileChooser>(previewDocumentState.loadKey) }
    val permissionRequests = remember { PreviewActivityRequestTracker<PendingPermissionResult>(previewDocumentState.loadKey) }
    val geoRequests = remember { PreviewActivityRequestTracker<PendingGeoPermission>(previewDocumentState.loadKey) }
    val cameraRequests = remember { PreviewActivityRequestTracker<AndroidBridgeMedia>(previewDocumentState.loadKey) }
    val cameraPermissionRequests = remember { PreviewActivityRequestTracker<AndroidBridgeMedia>(previewDocumentState.loadKey) }
    val imagePickerRequests = remember { PreviewActivityRequestTracker<PendingImagePick>(previewDocumentState.loadKey) }
    val activityResultRegistry = remember(context) {
        (context.findActivity() as? ComponentActivity)?.activityResultRegistry
    }
    val activityResultKeyPrefix = remember { "preview-${java.util.UUID.randomUUID()}" }
    val activityResultLaunchers = remember { mutableMapOf<String, ActivityResultLauncher<*>>() }

    fun <Input, Output, Pending> launchActivityRequest(
        channel: String,
        tracker: PreviewActivityRequestTracker<Pending>,
        pending: Pending,
        contract: ActivityResultContract<Input, Output>,
        input: Input,
        onResult: (Pending, Output) -> Unit
    ) {
        val registry = activityResultRegistry ?: return
        val ticket = tracker.start(pending, channel)
        val requestKey = "$channel:${ticket.generation}:${ticket.requestId}"
        val launcher = registry.register("$activityResultKeyPrefix:$requestKey", contract) { result ->
            activityResultLaunchers.remove(requestKey)?.unregister()
            tracker.complete(ticket.requestId, ticket.generation)?.let { current ->
                onResult(current, result)
            }
        }
        activityResultLaunchers[requestKey] = launcher
        launcher.launch(input)
    }

    fun invalidatePendingDocumentCallbacks() {
        fileChooserRequests.cancelCurrent().forEach { it.androidCallback?.onReceiveValue(null) }
        permissionRequests.cancelCurrent().forEach { pending ->
            pending.webPermission?.request?.deny()
        }
        geoRequests.cancelCurrent().forEach { it.callback.invoke(it.originText, false, false) }
        cameraRequests.cancelCurrent().forEach(AndroidBridgeMedia::cancelPendingCallbacks)
        cameraPermissionRequests.cancelCurrent().forEach(AndroidBridgeMedia::cancelPendingCallbacks)
        imagePickerRequests.cancelCurrent().forEach { it.bridge.cancelPendingCallbacks() }
    }

    var jsAlertState        by remember { mutableStateOf<JsAlertState?>(null) }
    var jsConfirmState      by remember { mutableStateOf<JsConfirmState?>(null) }
    var jsBeforeUnloadState by remember { mutableStateOf<JsBeforeUnloadState?>(null) }
    var jsPromptState       by remember { mutableStateOf<JsPromptState?>(null) }
    var jsPromptInput       by remember { mutableStateOf("") }
    var downloadPromptState by remember { mutableStateOf<DownloadPromptState?>(null) }
    val snackbarHostState   = remember { androidx.compose.material3.SnackbarHostState() }
    val coroutineScope      = rememberCoroutineScope()

    fun cancelPendingJsResults() {
        jsAlertState?.result?.cancel()
        jsConfirmState?.result?.cancel()
        jsBeforeUnloadState?.result?.cancel()
        jsPromptState?.result?.cancel()
        jsAlertState = null
        jsConfirmState = null
        jsBeforeUnloadState = null
        jsPromptState = null
        jsPromptInput = ""
    }

    val phpServerHelper = remember(request.projectPath, request.sourceFile.absolutePath, request.snapshotRoot, request.snapshotGeneration) {
        val entry = runCatching {
            request.runtimeFile(request.sourceFile).canonicalFile
                .relativeTo(projectDir.canonicalFile)
                .invariantSeparatorsPath
        }.getOrDefault("index.php")
        PHPServerHelper(
            context.applicationContext,
            logicalProjectDir,
            projectDir,
            request.snapshotGeneration,
            pseudoStaticEnabled = true,
            routerEntryFile = entry.ifBlank { "index.php" },
        )
    }
    val phpPreviewOwner = remember(request.projectPath) { "preview-${UUID.randomUUID()}" }
    var phpPreviewLease by remember(request.projectPath) { mutableStateOf<PhpLease?>(null) }
    var phpPendingAcquire by remember(request.projectPath) { mutableStateOf<PhpAcquireRequest?>(null) }
    val nodeServerHelper = remember(request.projectPath, request.snapshotRoot, request.snapshotGeneration) {
        NodeServerHelper(context.applicationContext, logicalProjectDir, projectDir, request.snapshotGeneration)
    }
    val cacheClearOperations = remember { PreviewCacheClearOperationState() }
    var activeCacheClearOperation by remember { mutableStateOf<PreviewCacheClearOperation?>(null) }
    fun completeCacheClear(completion: PreviewCacheClearCompletion) {
        if (activeCacheClearOperation != completion.operation) return
        activeCacheClearOperation = null
        if (
            completion.operation.webViewGeneration != webViewGeneration ||
            completion.operation.previewIdentity != currentPreviewIdentity ||
            completion.operation.loadKey != currentPreviewLoadKey
        ) return
        webViewRef?.clearCache(true)
        WebStorage.getInstance().deleteAllData()
        if (completion.rebuildWebView) webViewGeneration++
        forceRefreshKey++
        previewDocumentState = previewDocumentState.copy(loadKey = completion.operation.loadKey + 1)
        Toast.makeText(
            context,
            if (completion.success) "预览缓存已清除" else "缓存清理已超时，预览已重建",
            Toast.LENGTH_SHORT
        ).show()
    }
    fun refreshPreview(force: Boolean) {
        val webView = webViewRef ?: return
        if (!force) {
            // 普通刷新只重载当前 WebView。PHP/Node 会话由现有错误恢复链路按需重启，
            // 避免每次点击刷新都同步探测并重新申请运行时租约。
            webView.post { webView.reload() }
            return
        }
        webView.post {
            webView.stopLoading()
            val operation = cacheClearOperations.begin(
                webViewGeneration = webViewGeneration,
                previewIdentity = currentPreviewIdentity,
                loadKey = currentPreviewLoadKey,
            )
            activeCacheClearOperation = operation
            val token = operation.token
            webView.evaluateJavascript(
                """(()=>{const token='$token';window.__vdsCacheClearResults=window.__vdsCacheClearResults||{};window.__vdsCacheClearResults[token]='pending';(async()=>{try{if(window.caches){for(const key of await caches.keys()){await caches.delete(key)}}window.__vdsCacheClearResults[token]='ok'}catch(error){window.__vdsCacheClearResults[token]='failed'}})();return 'started'})()"""
            ) {
                coroutineScope.launch {
                    while (activeCacheClearOperation == operation) {
                        val currentWebView = webViewRef
                        if (currentWebView !== webView || !cacheClearOperations.owns(
                                operation.token,
                                webViewGeneration,
                                currentPreviewIdentity,
                                currentPreviewLoadKey,
                            )) return@launch
                        currentWebView.evaluateJavascript(
                            "(()=>window.__vdsCacheClearResults?.['$token']||'pending')()"
                        ) { rawResult ->
                            val result = decodeJavascriptString(rawResult)
                            if (result == "ok" || result == "failed") {
                                cacheClearOperations.javascriptCompleted(operation.token, result)?.let(::completeCacheClear)
                            }
                        }
                        delay(PREVIEW_CACHE_CLEAR_POLL_MILLIS)
                    }
                }
            }
            CookieManager.getInstance().removeAllCookies {
                CookieManager.getInstance().flush()
                cacheClearOperations.cookieCompleted(operation.token)?.let(::completeCacheClear)
            }
        }
    }
    LaunchedEffect(activeCacheClearOperation) {
        val operation = activeCacheClearOperation ?: return@LaunchedEffect
        delay(PREVIEW_CACHE_CLEAR_TIMEOUT_MILLIS)
        cacheClearOperations.timeout(operation.token)?.let(::completeCacheClear)
    }
    val nodeController = remember(request.projectPath) { NodeSessionController() }
    var nodeSnapshot by remember { mutableStateOf(NodeSessionSnapshot()) }
    var nodeOutputState by rememberSaveable(request.projectPath,
        stateSaver = Saver(
            save = {
                arrayListOf(
                    it.sessionId.orEmpty(),
                    it.isPaused.toString(),
                    it.unreadCount.toString(),
                    it.lastObservedSequence.toString()
                )
            },
            restore = {
                NodeOutputPresentationState(
                    sessionId = it[0].ifBlank { null },
                    isPaused = it[1].toBoolean(),
                    unreadCount = it[2].toInt(),
                    lastObservedSequence = it[3].toLong()
                )
            }
        )
    ) { mutableStateOf(NodeOutputPresentationState()) }
    var nodeScriptSession by remember { mutableStateOf<NodeScriptSession?>(null) }
    var outputCursor by remember { mutableStateOf<com.zfsn.visiodroidstudio.ui.editor.node.NodeScriptOutputCursor?>(null) }
    var nodePollingEnabled by remember { mutableStateOf(false) }
    var nodePollingJob by remember { mutableStateOf<Job?>(null) }
    val nodeOutputMutex = remember { Mutex() }
    var nodeRestartKey by remember { mutableIntStateOf(0) }

    val requestSnapshotLease = remember(request.snapshotOwner) {
        request.snapshotOwner?.let { PreviewSnapshotCoordinator.acquire(it, "preview-request") }
    }
    val runtimeCleanup = remember(nodeServerHelper, phpServerHelper, requestSnapshotLease) {
        PreviewRuntimeCleanup(context.applicationContext, nodeServerHelper, requestSnapshotLease)
    }
    DisposableEffect(runtimeCleanup) {
        onDispose { runtimeCleanup.cleanupAsync() }
    }

    suspend fun appendNodeOutput(
        output: com.zfsn.visiodroidstudio.ui.editor.node.NodeScriptOutput,
        sessionId: String,
        forceVisible: Boolean = false
    ) {
        nodeOutputMutex.withLock {
            val observed = nodeController.appendObserved(sessionId, output.events)
            if (observed.isEmpty()) return@withLock
            val session = nodeScriptSession
                ?.takeIf { it.sessionId == sessionId }
                ?: nodeServerHelper.restoreScriptSession(sessionId)
            val pauseSpool = com.zfsn.visiodroidstudio.ui.editor.node.NodePauseSpool(session.directory)
            if (nodeOutputState.isPaused && !forceVisible) {
                val appendResult = withContext(Dispatchers.IO) { pauseSpool.append(observed) }
                if (!appendResult.success) {
                    val spoolRead = withContext(Dispatchers.IO) { pauseSpool.readAll() }
                    if (spoolRead.error != null) {
                        val errorEvent = nodeController.appendSystemError(
                            sessionId,
                            "Node 输出暂停存储失败，暂停历史读取失败，已保留历史并自动恢复当前输出：${spoolRead.error}"
                        )
                        nodeOutputState = nodeOutputState.resume().appendVisible(observed + listOfNotNull(errorEvent))
                        nodeSnapshot = nodeController.snapshot
                        Toast.makeText(context, "暂停历史读取失败，历史已保留", Toast.LENGTH_LONG).show()
                        return@withLock
                    }
                    val clearResult = withContext(Dispatchers.IO) { pauseSpool.clear() }
                    val errorEvent = nodeController.appendSystemError(
                        sessionId,
                        "Node 输出暂停存储失败，已自动恢复输出：${appendResult.error.orEmpty()}"
                    )
                    nodeOutputState = nodeOutputState.resume().appendVisible(
                        spoolRead.validEvents + observed + listOfNotNull(errorEvent)
                    )
                    nodeSnapshot = nodeController.snapshot
                    val detail = if (clearResult.success) "已自动恢复输出" else "缓存清理失败，后续将按序列去重"
                    Toast.makeText(context, "Node 输出暂停存储失败，$detail", Toast.LENGTH_LONG).show()
                } else {
                    nodeOutputState = nodeOutputState.observePaused(observed.size)
                }
            } else {
                nodeSnapshot = nodeController.snapshot
                nodeOutputState = nodeOutputState.appendVisible(observed)
            }
        }
    }

    suspend fun toggleNodePause() {
        nodeOutputMutex.withLock {
            val session = nodeScriptSession
                ?: nodeOutputState.sessionId?.let(nodeServerHelper::restoreScriptSession)
            val pauseSpool = session?.let {
                com.zfsn.visiodroidstudio.ui.editor.node.NodePauseSpool(it.directory)
            }
            if (nodeOutputState.isPaused) {
                val spoolRead = withContext(Dispatchers.IO) {
                    pauseSpool?.readAll()
                        ?: com.zfsn.visiodroidstudio.ui.editor.node.NodeSpoolReadResult(emptyList(), 0L, false)
                }
                if (spoolRead.error != null) {
                    Toast.makeText(context, "暂停输出读取失败：${spoolRead.error}", Toast.LENGTH_LONG).show()
                    return@withLock
                }
                val clearResult = withContext(Dispatchers.IO) {
                    pauseSpool?.clear()
                        ?: com.zfsn.visiodroidstudio.ui.editor.node.NodeSpoolOperationResult(true)
                }
                if (!clearResult.success) {
                    Toast.makeText(context, "暂停输出恢复失败：${clearResult.error.orEmpty()}", Toast.LENGTH_LONG).show()
                    return@withLock
                }
                nodeOutputState = nodeOutputState.resume().appendVisible(spoolRead.validEvents)
                if (spoolRead.corruption) {
                    val errorEvent = nodeController.appendSystemError(
                        nodeOutputState.sessionId.orEmpty(),
                        "暂停输出缓存存在损坏尾部，已恢复全部有效事件"
                    )
                    nodeOutputState = nodeOutputState.appendVisible(listOfNotNull(errorEvent))
                    nodeSnapshot = nodeController.snapshot
                }
                Toast.makeText(context, "已恢复输出", Toast.LENGTH_SHORT).show()
            } else {
                val clearResult = withContext(Dispatchers.IO) {
                    pauseSpool?.clear()
                        ?: com.zfsn.visiodroidstudio.ui.editor.node.NodeSpoolOperationResult(true)
                }
                if (!clearResult.success) {
                    Toast.makeText(context, "无法暂停输出：${clearResult.error.orEmpty()}", Toast.LENGTH_LONG).show()
                    return@withLock
                }
                nodeOutputState = nodeOutputState.pause(nodeSnapshot)
                Toast.makeText(context, "已暂停输出", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun startNodePolling(session: NodeScriptSession) {
        val cursor = outputCursor ?: nodeServerHelper.createScriptOutputCursor(session).also { outputCursor = it }
        nodePollingJob = coroutineScope.launch {
            nodeController.started(session.sessionId)
            nodeSnapshot = nodeController.snapshot
            nodeOutputState = nodeOutputState.sync(nodeSnapshot)
            while (nodePollingEnabled && nodeScriptSession?.sessionId == session.sessionId) {
                val output = withContext(Dispatchers.IO) { nodeServerHelper.readScriptOutput(session, cursor) }
                appendNodeOutput(output, session.sessionId)
                output.exitCode?.let {
                    val finalOutput = withContext(Dispatchers.IO) {
                        nodeServerHelper.readFinalScriptOutput(session, cursor)
                    }
                    appendNodeOutput(finalOutput, session.sessionId)
                    if (it == 0 || it == com.zfsn.visiodroidstudio.ui.editor.node.NodeProcess.STOPPED_EXIT_CODE) {
                        nodeController.exited(session.sessionId, it)
                    } else {
                        nodeController.error(session.sessionId, "Node.js 脚本运行失败，退出码 $it")
                    }
                    nodeSnapshot = nodeController.snapshot
                    nodePollingEnabled = false
                    nodeServerHelper.completeScript()
                    return@launch
                }
                nodeSnapshot = nodeController.snapshot
                delay(50L)
            }
        }
    }

    LaunchedEffect(request.contentType, nodeRunScriptMode, nodeServerHelper) {
        if (request.contentType != PreviewContentType.NODEJS || nodeRunScriptMode) {
            nodeServerHelper.releasePreviewLease()
        }
    }

    val instanceAlreadyRunning = remember { localServer.actualPort > 0 }
    var isFirstLoad  by remember { mutableStateOf(!instanceAlreadyRunning) }
    var resumeCount  by remember { mutableIntStateOf(0) }
    var phpRecoveryCount by remember { mutableIntStateOf(0) }
    var phpRecoveryInFlight by remember { mutableStateOf(false) }
    val webViewState = rememberSaveable { Bundle() }

    LaunchedEffect(previewIdentity, contentRevision) {
        val targetChanged = previewDocumentState.identity != previewIdentity
        val revisionChanged = !targetChanged && previewDocumentState.contentRevision != contentRevision
        previewDocumentState = if (revisionChanged) {
            previewDocumentState.copy(contentRevision = contentRevision, pageTitle = pageHtmlTitle)
        } else {
            reducePreviewDocument(
                previewDocumentState.copy(pageTitle = pageHtmlTitle),
                previewIdentity,
                contentRevision
            )
        }
        if (revisionChanged) refreshPreview(force = true)
        pageHtmlTitle = previewDocumentState.pageTitle
        if (targetChanged) pageHtmlTitleTargetKey = previewIdentity
    }

    LaunchedEffect(request.projectPath) {
        consoleBridge.invalidatePending()
        localServer.clearAllVirtualFiles()
        localServer.updateRootDir(projectDir)
        consoleState.clearAll()
    }

    LaunchedEffect(previewDocumentState.loadKey) {
        loadingState = loadingState.reset()
        historyBoundary = PreviewHistoryBoundary()
        previewSessionTracker.reset()
        activityResultLaunchers.values.forEach { it.unregister() }
        activityResultLaunchers.clear()
        consoleBridge.invalidatePending()
        activePreviewCallback = null
        invalidatePendingDocumentCallbacks()
        fileChooserRequests.advanceGeneration(currentPreviewLoadKey)
        permissionRequests.advanceGeneration(currentPreviewLoadKey)
        geoRequests.advanceGeneration(currentPreviewLoadKey)
        cameraRequests.advanceGeneration(currentPreviewLoadKey)
        cameraPermissionRequests.advanceGeneration(currentPreviewLoadKey)
        imagePickerRequests.advanceGeneration(currentPreviewLoadKey)
        cancelPendingJsResults()
    }

    LaunchedEffect(loadingState.activeNavigation) {
        val navigation = loadingState.activeNavigation ?: return@LaunchedEffect
        delay((navigation.deadlineMillis - System.currentTimeMillis()).coerceAtLeast(0L))
        if (
            loadingState.activeNavigation == navigation &&
            navigation.callback.identity == currentPreviewIdentity &&
            navigation.callback.loadKey == currentPreviewLoadKey &&
            previewSessionTracker.claimTimeout(navigation)
        ) {
            loadingState = loadingState.timedOut(navigation)
            webViewRef?.stopLoading()
            isFirstLoad = false
            val message = "预览页面加载超时，请刷新后重试"
            consoleState.addSystemLog(message, "预览")
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(loadingState.currentToken, loadingState.preparationDeadlineMillis) {
        val preparationToken = loadingState.currentToken
        val deadlineMillis = loadingState.preparationDeadlineMillis
        if (preparationToken == 0L || deadlineMillis == 0L) return@LaunchedEffect
        delay((deadlineMillis - System.currentTimeMillis()).coerceAtLeast(0L))
        if (
            loadingState.currentToken == preparationToken &&
            loadingState.activeNavigation == null &&
            loadingState.isLoading
        ) {
            loadingState = loadingState.preparationTimedOut(preparationToken)
            webViewRef?.stopLoading()
            phpPendingAcquire?.let { DatabaseSessionCoordinator.cancelPhpOnlyAcquire(it) }
            nodeServerHelper.cancelAcquire()
            isFirstLoad = false
            snackbarHostState.showSnackbar("预览准备超时，请刷新后重试")
        }
    }

    val consoleSnapshotNeeded = consoleState.expanded && when (consoleState.currentTab) {
        PreviewConsoleTab.ELEMENTS,
        PreviewConsoleTab.OBJECTS,
        PreviewConsoleTab.RESOURCES,
        PreviewConsoleTab.SOURCE,
        PreviewConsoleTab.INFO,
        PreviewConsoleTab.DIAGNOSTICS,
        PreviewConsoleTab.MONITOR -> true
        else -> false
    }
    val consoleSourceNeeded = consoleState.expanded && consoleState.currentTab == PreviewConsoleTab.SOURCE
    LaunchedEffect(consoleEnabled, consoleConfigJson) {
        consoleBridge.setEnabled(consoleEnabled)
        val wv = webViewRef ?: return@LaunchedEffect
        wv.post {
            if (consoleEnabled) {
                wv.evaluateJavascript(buildConsoleReinjectScript(consoleConfigJson), null)
                wv.evaluateJavascript(
                    buildConsoleRuntimeConfigScript(
                        consoleEnabled = true,
                        panelOpen = consoleState.expanded,
                        snapshotNeeded = consoleSnapshotNeeded,
                        sourceNeeded = consoleSourceNeeded
                    ),
                    null
                )
            } else {
                wv.evaluateJavascript(
                    buildConsoleRuntimeConfigScript(false, false, false, false),
                    null
                )
                wv.evaluateJavascript(buildConsoleDestroyScript(), null)
            }
        }
    }
    LaunchedEffect(
        consoleEnabled,
        consoleState.expanded,
        consoleState.currentTab,
        consoleSnapshotNeeded,
        consoleSourceNeeded
    ) {
        if (!consoleEnabled) return@LaunchedEffect
        val wv = webViewRef ?: return@LaunchedEffect
        wv.post {
            wv.evaluateJavascript(
                buildConsoleRuntimeConfigScript(
                    consoleEnabled = true,
                    panelOpen = consoleState.expanded,
                    snapshotNeeded = consoleSnapshotNeeded,
                    sourceNeeded = consoleSourceNeeded
                ),
                null
            )
        }
    }

    DisposableEffect(localServer) {
        onDispose {
            localServer.clearAllVirtualFiles()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, performanceMonitor) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    menuExpanded = false
                    showModeSheet = false
                    webViewRef?.saveState(webViewState)
                }
                Lifecycle.Event.ON_RESUME -> resumeCount++
                else -> {}
            }
            performanceMonitor.onLifecycleEvent(event)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val effectiveUserAgent = remember(desktopMode) {
        when (desktopMode) {
            DesktopMode.AUTO   -> WebSettings.getDefaultUserAgent(context)
            else               -> desktopMode.userAgent ?: WebSettings.getDefaultUserAgent(context)
        }
    }

    val effectiveTextZoom = remember(desktopMode, customTextZoom) {
        if (desktopMode == DesktopMode.AUTO) 100 else customTextZoom.coerceIn(25, 150)
    }

    fun deliverFileResult(pending: PendingFileChooser, uris: List<Uri>) {
        val androidCallback = pending.androidCallback
        val callbackName = pending.jsCallbackName
        if (androidCallback == null && callbackName == null) return
        androidCallback?.onReceiveValue(uris.takeIf { it.isNotEmpty() }?.toTypedArray())
        val payload = if (uris.isEmpty()) "null" else JSONArray(uris.map(Uri::toString)).toString()
        val script = "(function(){try{if(typeof window['$callbackName']==='function'){window['$callbackName']($payload);}window.dispatchEvent(new CustomEvent('visio-file-picked',{detail:$payload}));}catch(e){console.error(e);}})();"
        webViewRef?.post { webViewRef?.evaluateJavascript(script, null) }
    }

    fun isCurrentPermissionSession(
        origin: PreviewOrigin,
        identity: PreviewIdentity,
        loadKey: Int
    ): Boolean = activePreviewCallback?.let { callback ->
        val currentTopOrigin = parsePreviewOrigin(webViewRef?.url)
        val allowedOrigins = buildPreviewAllowedOrigins(
            serverPort,
            appliedPhpPreviewPort,
            appliedNodePreviewPort,
            phpServerHelper.port,
            nodeServerHelper.port
        )
        origin == currentTopOrigin && origin in allowedOrigins &&
            callback.identity == currentPreviewIdentity &&
            callback.loadKey == currentPreviewLoadKey &&
            callback.identity == identity && callback.loadKey == loadKey
    } == true

    fun deliverPermissionResult(pending: PendingPermissionResult, results: Map<String, Boolean>) {
        val jsCallback = pending.jsCallbackName
        if (pending.webPermission == null && !jsCallback.isNullOrBlank()) {
            val permissionsJson = JSONObject().apply {
                results.forEach { (permission, isGranted) -> put(permission, isGranted) }
            }
            val resultJson = JSONObject().apply {
                put("success", true)
                put("granted", results.isNotEmpty() && results.values.all { it })
                put("permissions", permissionsJson)
            }.toString()
            val callbackName = JSONObject.quote(jsCallback)
            val payload = JSONObject.quote(resultJson)
            webViewRef?.post {
                webViewRef?.evaluateJavascript("(function(){try{if(typeof window[$callbackName]==='function')window[$callbackName]($payload);}catch(e){console.error(e);}})();", null)
            }
            return
        }
        pending.webPermission?.let { permission ->
            val permReq = permission.request
            if (!isCurrentPermissionSession(
                    permission.origin,
                    permission.identity,
                    permission.loadKey
                )
            ) {
                permReq.deny()
                return@let
            }
            val grantedResources = permReq.resources.filter { resource ->
                when (resource) {
                    PermissionRequest.RESOURCE_VIDEO_CAPTURE -> results[Manifest.permission.CAMERA] == true
                    PermissionRequest.RESOURCE_AUDIO_CAPTURE -> results[Manifest.permission.RECORD_AUDIO] == true
                    else -> false
                }
            }.toTypedArray()
            if (grantedResources.size == permReq.resources.size) permReq.grant(grantedResources) else permReq.deny()
        }
    }

    fun applyImmersiveMode(enabled: Boolean) {
        val activity = context.findActivity() ?: return
        val controller = WindowCompat.getInsetsController(activity.window, view)
        if (enabled) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            WindowCompat.setDecorFitsSystemWindows(activity.window, false)
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_BARS_BY_TOUCH
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    fun triggerDownload(url: String, userAgent: String, contentDisposition: String, mimeType: String) {
        try {
            val filename = guessDownloadFileName(url, contentDisposition, mimeType)
            val req = DownloadManager.Request(Uri.parse(url)).apply {
                addRequestHeader("User-Agent", userAgent)
                setMimeType(mimeType)
                setTitle(filename)
                setDescription("正在下载...")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename)
            }
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(req)
            Toast.makeText(context, "已开始下载：$filename", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "下载失败：${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun navigateBackOrExit() {
        val webView = webViewRef
        val history = webView?.copyBackForwardList()
        val currentIndex = history?.currentIndex ?: -1
        val currentIdentity = history
            ?.takeIf { currentIndex in 0 until it.size }
            ?.getItemAtIndex(currentIndex)
            ?.let { item -> item.originalUrl ?: item.url }
        val rootItemIdentity = history
            ?.takeIf { historyBoundary.rootIndex in 0 until it.size }
            ?.getItemAtIndex(historyBoundary.rootIndex)
            ?.let { item -> item.originalUrl ?: item.url }
        if (
            webView != null && webView.canGoBack() &&
            historyBoundary.hasUserDocumentHistory(currentIndex, currentIdentity, rootItemIdentity)
        ) {
            val targetIdentity = history
                ?.takeIf { currentIndex - 1 in 0 until it.size }
                ?.getItemAtIndex(currentIndex - 1)
                ?.let { item -> item.originalUrl ?: item.url }
            activePreviewCallback?.let { callback ->
                previewSessionTracker.expectTransition(webView.url, targetIdentity, callback)
            }
            webView.goBack()
        } else {
            onBack()
        }
    }

    BackHandler {
        if (fullscreen) {
            onFullscreenChange(false)
        } else {
            navigateBackOrExit()
        }
    }

    val isDarkMode = effectiveAppDark()
    var landscapeMode by remember { mutableStateOf(false) }
    SideEffect {
        val activity = context.findActivity() ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(activity.window, view)
        controller.isAppearanceLightStatusBars     = !isDarkMode
        controller.isAppearanceLightNavigationBars = !isDarkMode
    }

    LaunchedEffect(Unit) {
        val activity = context.findActivity() ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(activity.window, view)
        controller.hide(WindowInsetsCompat.Type.ime())
    }

    LaunchedEffect(fullscreen) {
        if (fullscreen) {
            delay(200L)
            applyImmersiveMode(true)
        } else {
            applyImmersiveMode(false)
        }
    }
    DisposableEffect(Unit) { onDispose { applyImmersiveMode(false) } }

    DisposableEffect(landscapeMode) {
        val activity = context.findActivity()
        val previousOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = if (landscapeMode) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDispose { activity?.requestedOrientation = previousOrientation }
    }

    LaunchedEffect(resumeCount) { if (resumeCount > 0) applyImmersiveMode(fullscreen) }

    // ★ 性能优化：只有页面核心内容或影响渲染的内容发生变化，才触发完整 HTML 生成和 WebView Reload
    // 移除了 customTextZoom（滑块缩放不再触发重载页面）
    fun recoverPhpPreview(view: WebView?, targetUrl: String?) {
        if (request.contentType != PreviewContentType.PHP || view == null || targetUrl.isNullOrBlank()) return
        if (!hasSamePreviewOrigin(targetUrl, phpServerHelper.baseUrl)) return
        if (phpRecoveryInFlight) return
        phpRecoveryInFlight = true
        phpRecoveryCount++
    }

    fun preparePreviewTitleLoad(
        expectedUrl: String?,
        identity: PreviewIdentity,
        loadKey: Int
    ): PreviewLoadCallback {
        val token = UUID.randomUUID().toString()
        val session = PreviewLoadCallback(
            token = token,
            identity = identity,
            loadKey = loadKey,
            url = expectedUrl?.let { baseUrl ->
                runCatching {
                    Uri.parse(baseUrl).buildUpon()
                        .appendQueryParameter("vds_title_token", token)
                        .build()
                        .toString()
                }.getOrDefault(baseUrl)
            }
        )
        return session
    }

    fun installBridgeSession(view: WebView, callback: PreviewLoadCallback): Boolean {
        val allowedOrigins = buildPreviewAllowedOrigins(
            serverPort,
            appliedPhpPreviewPort,
            appliedNodePreviewPort,
            phpServerHelper.port,
            nodeServerHelper.port
        )
        val targetOrigin = parsePreviewOrigin(callback.url)
        if (targetOrigin == null || targetOrigin !in allowedOrigins) {
            activePreviewCallback = null
            view.removePreviewJavascriptInterfaces()
            return false
        }
        activePreviewCallback = callback
        attachPreviewInterfaces?.invoke()
        return true
    }

    fun ownsCurrentPreviewCallback(
        callbackView: WebView?,
        callback: PreviewLoadCallback?,
        session: PreviewNavigationSession?
    ): Boolean = ownsPreviewCallback(
        isCurrentView = callbackView != null && callbackView === webViewRef,
        currentIdentity = currentPreviewIdentity,
        currentLoadKey = currentPreviewLoadKey,
        callback = callback,
        eventSession = session,
        activeSession = session?.takeIf(previewSessionTracker::isLatest)
    )

    fun ownsCurrentWebView(owner: WebView?): Boolean {
        val callback = owner?.tag as? PreviewLoadCallback ?: return false
        return owner === webViewRef && callback.identity == currentPreviewIdentity &&
            callback.loadKey == currentPreviewLoadKey && activePreviewCallback == callback
    }

    LaunchedEffect(previewDocumentState.loadKey, phpRecoveryCount, nodeRestartKey, forceRefreshKey) {
        val preparationToken = loadingState.currentToken
        if (serverPort <= 0) {
            loadingState = loadingState.runtimeFailed(preparationToken)
            isFirstLoad = false
            snackbarHostState.showSnackbar("本地预览服务尚未就绪，请刷新后重试")
            return@LaunchedEffect
        }
        val loadIdentity = previewDocumentState.identity
        val loadKey = previewDocumentState.loadKey
        fun isCurrentLoad(): Boolean =
            loadIdentity == currentPreviewIdentity && loadKey == currentPreviewLoadKey
        fun ownsPreparation(): Boolean = isCurrentLoad() && loadingState.ownsPreparation(preparationToken)
        if (request.contentType == PreviewContentType.NODEJS) {
            loadingState = loadingState.runtimeStarted()
            val preferredNodePort = appliedNodePreviewPort
            if (nodeRunScriptMode) {
                val session = nodeServerHelper.prepareScriptSession()
                if (!ownsPreparation()) return@LaunchedEffect
                nodeController.restart(session.sessionId)
                nodeSnapshot = nodeController.snapshot
                nodeOutputState = nodeOutputState.sync(nodeSnapshot)
                try {
                    withContext(Dispatchers.IO) {
                        nodeServerHelper.startScript(session, "app/server.js", preferredNodePort)
                    }
                    withTimeout(PREVIEW_PREPARATION_TIMEOUT_MILLIS) {
                        while (!nodeServerHelper.isScriptReady(session)) {
                            delay(NODE_SCRIPT_READY_POLL_MILLIS)
                        }
                    }
                } catch (timeout: TimeoutCancellationException) {
                    nodeServerHelper.stopScript(session)
                    if (!ownsPreparation()) return@LaunchedEffect
                    loadingState = loadingState.runtimeFailed(preparationToken)
                    isFirstLoad = false
                    val message = "Node.js 脚本启动超时"
                    nodeController.error(session.sessionId, message)
                    nodeSnapshot = nodeController.snapshot
                    consoleState.addSystemLog(message, "Node.js")
                    snackbarHostState.showSnackbar(message)
                    return@LaunchedEffect
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    nodeServerHelper.stopScript(session)
                    throw cancelled
                } catch (error: Exception) {
                    nodeServerHelper.stopScript(session)
                    if (!ownsPreparation()) return@LaunchedEffect
                    loadingState = loadingState.runtimeFailed(preparationToken)
                    isFirstLoad = false
                    val message = "Node.js 脚本启动失败：${error.message.orEmpty()}"
                    nodeController.error(session.sessionId, message)
                    nodeSnapshot = nodeController.snapshot
                    consoleState.addSystemLog(message, "Node.js")
                    snackbarHostState.showSnackbar(message)
                    return@LaunchedEffect
                }
                if (!ownsPreparation()) {
                    nodeServerHelper.stopScript(session)
                    return@LaunchedEffect
                }
                loadingState = loadingState.runtimeFailed(preparationToken)
                nodeScriptSession = session
                outputCursor = nodeServerHelper.createScriptOutputCursor(session)
                nodePollingEnabled = true
                startNodePolling(session)
                renderedResult = PreviewRenderResult("", "Node.js 脚本", nodeServerHelper.baseUrl)
                return@LaunchedEffect
            }
            val preparationJob = currentCoroutineContext()[Job]
            val nodeReady = try {
                withTimeout(PREVIEW_PREPARATION_TIMEOUT_MILLIS) {
                    withContext(Dispatchers.IO) {
                        nodeServerHelper.ensureServerReady(
                            "app/server.js",
                            preferredNodePort,
                            shouldContinue = { preparationJob?.isActive == true && ownsPreparation() }
                        )
                    }
                }
            } catch (timeout: TimeoutCancellationException) {
                nodeServerHelper.cancelAcquire()
                runtimeCleanup.releaseRequestSnapshotLease()
                webViewRef?.stopLoading()
                if (!ownsPreparation()) return@LaunchedEffect
                loadingState = loadingState.runtimeFailed(preparationToken)
                isFirstLoad = false
                val message = "Node.js 预览服务启动超时"
                consoleState.addSystemLog(message, "Node.js")
                snackbarHostState.showSnackbar(message)
                return@LaunchedEffect
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                nodeServerHelper.cancelAcquire()
                runtimeCleanup.releaseRequestSnapshotLease()
                throw cancelled
            } catch (error: Exception) {
                nodeServerHelper.cancelAcquire()
                runtimeCleanup.releaseRequestSnapshotLease()
                if (!ownsPreparation()) return@LaunchedEffect
                loadingState = loadingState.runtimeFailed(preparationToken)
                isFirstLoad = false
                val message = "Node.js 预览服务启动失败：${error.message.orEmpty()}"
                consoleState.addSystemLog(message, "Node.js")
                snackbarHostState.showSnackbar(message)
                return@LaunchedEffect
            } finally {
                runtimeCleanup.releaseRequestSnapshotLease()
            }
            if (!ownsPreparation()) return@LaunchedEffect
            if (!nodeReady) {
                runtimeCleanup.releaseRequestSnapshotLease()
                val message = if (nodeRunScriptMode) "Node.js 脚本执行失败，已显示运行日志。" else "Node.js 预览服务启动失败，已显示诊断页面。"
                consoleState.addSystemLog(message, "Node.js")
            }
            renderedResult = PreviewRenderResult(
                html = "",
                title = request.sourceFile.name.ifBlank { if (nodeRunScriptMode) "Node.js 脚本" else "Node.js 预览" },
                baseUrl = nodeServerHelper.baseUrl
            )
            val wv = webViewRef
            if (wv != null) {
                wv.settings.userAgentString = effectiveUserAgent
                applyDesktopModeWebViewSettings(wv.settings, desktopMode, effectiveTextZoom)
                if (nodeReady) {
                    val titleSession = preparePreviewTitleLoad(nodeServerHelper.baseUrl, loadIdentity, loadKey)
                    installBridgeSession(wv, titleSession)
                    wv.tag = titleSession
                    wv.loadUrl(titleSession.url ?: nodeServerHelper.baseUrl)
                }
                else {
                    val errorHtml = withTimeout(PREVIEW_PREPARATION_TIMEOUT_MILLIS) {
                        withContext(Dispatchers.IO) { nodeServerHelper.buildStartupErrorHtml() }
                    }
                    if (!ownsPreparation()) return@LaunchedEffect
                    val titleSession = preparePreviewTitleLoad(nodeServerHelper.baseUrl, loadIdentity, loadKey)
                    installBridgeSession(wv, titleSession)
                    wv.tag = titleSession
                    wv.loadDataWithBaseURL(titleSession.url, errorHtml, "text/html", "UTF-8", null)
                }
            }
            return@LaunchedEffect
        }
        if (request.contentType == PreviewContentType.PHP) {
            loadingState = loadingState.runtimeStarted()
            val preferredPhpPort = appliedPhpPreviewPort
            val phpAcquire = DatabaseSessionCoordinator.beginPhpOnlyAcquire(
                logicalProjectDir,
                preferredPhpPort,
                phpPreviewOwner,
                runtimeProjectDir = projectDir,
                snapshotGeneration = request.snapshotGeneration,
            )
            phpPendingAcquire = phpAcquire
            runtimeCleanup.trackPhpAcquire(phpAcquire)
            var acquiredPhpLease: PhpLease? = null
            var keepPhpLease = false
            val phpReady = try {
                val lease = withTimeout(PREVIEW_PREPARATION_TIMEOUT_MILLIS) {
                    withContext(Dispatchers.IO) {
                        DatabaseSessionCoordinator.acquirePhpOnly(
                            context.applicationContext,
                            projectDir,
                            phpAcquire,
                        ) {
                            if (!ownsPreparation()) throw kotlinx.coroutines.CancellationException()
                        }
                    }
                }
                acquiredPhpLease = lease
                if (lease != null && ownsPreparation()) {
                    phpPreviewLease?.let { DatabaseSessionCoordinator.releasePhpOnly(context.applicationContext, it) }
                    phpPreviewLease = lease
                    phpServerHelper.adoptPort(lease.identity.port)
                    runtimeCleanup.trackPhpLease(lease)
                    keepPhpLease = true
                }
                lease != null
            } catch (timeout: TimeoutCancellationException) {
                DatabaseSessionCoordinator.cancelPhpOnlyAcquire(phpAcquire)
                runtimeCleanup.releaseRequestSnapshotLease()
                webViewRef?.stopLoading()
                if (!ownsPreparation()) return@LaunchedEffect
                loadingState = loadingState.runtimeFailed(preparationToken)
                isFirstLoad = false
                val message = "PHP 预览服务启动超时"
                consoleState.addSystemLog(message, "PHP")
                snackbarHostState.showSnackbar(message)
                return@LaunchedEffect
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                runtimeCleanup.releaseRequestSnapshotLease()
                throw cancelled
            } catch (error: Exception) {
                runtimeCleanup.releaseRequestSnapshotLease()
                if (!ownsPreparation()) return@LaunchedEffect
                loadingState = loadingState.runtimeFailed(preparationToken)
                isFirstLoad = false
                val message = "PHP 预览服务启动失败：${error.message.orEmpty()}"
                consoleState.addSystemLog(message, "PHP")
                snackbarHostState.showSnackbar(message)
                return@LaunchedEffect
            } finally {
                phpPendingAcquire = null
                runtimeCleanup.trackPhpAcquire(null)
                if (!keepPhpLease) {
                    DatabaseSessionCoordinator.cancelPhpOnlyAcquire(phpAcquire)
                    DatabaseSessionCoordinator.releasePhpOnly(context.applicationContext, acquiredPhpLease)
                    runtimeCleanup.trackPhpLease(null)
                }
                runtimeCleanup.releaseRequestSnapshotLease()
            }
            if (!ownsPreparation()) {
                return@LaunchedEffect
            }
            phpRecoveryInFlight = false
            if (!phpReady) {
                runtimeCleanup.releaseRequestSnapshotLease()
                consoleState.addSystemLog("PHP 预览服务启动失败，已显示诊断页面。", "PHP")
            }
            renderedResult = PreviewRenderResult(
                html = "",
                title = request.sourceFile.name.ifBlank { "PHP 预览" },
                baseUrl = phpServerHelper.baseUrl
            )
            val phpUrl = try {
                withTimeout(PREVIEW_PREPARATION_TIMEOUT_MILLIS) {
                    withContext(Dispatchers.IO) {
                        PHPServerHelper.relativeUrl(projectDir, request.runtimeFile(request.sourceFile), phpServerHelper.port)
                    }
                }
            } catch (timeout: TimeoutCancellationException) {
                runtimeCleanup.releaseRequestSnapshotLease()
                if (!ownsPreparation()) return@LaunchedEffect
                loadingState = loadingState.runtimeFailed(preparationToken)
                isFirstLoad = false
                val message = "PHP 预览地址生成超时"
                consoleState.addSystemLog(message, "PHP")
                snackbarHostState.showSnackbar(message)
                return@LaunchedEffect
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                runtimeCleanup.releaseRequestSnapshotLease()
                throw cancelled
            } catch (error: Exception) {
                runtimeCleanup.releaseRequestSnapshotLease()
                if (!ownsPreparation()) return@LaunchedEffect
                loadingState = loadingState.runtimeFailed(preparationToken)
                isFirstLoad = false
                val message = "PHP 预览地址生成失败：${error.message.orEmpty()}"
                consoleState.addSystemLog(message, "PHP")
                snackbarHostState.showSnackbar(message)
                return@LaunchedEffect
            }
            if (!ownsPreparation()) return@LaunchedEffect
            val wv = webViewRef
            if (wv != null) {
                wv.settings.userAgentString = effectiveUserAgent
                applyDesktopModeWebViewSettings(wv.settings, desktopMode, effectiveTextZoom)
                if (phpReady) {
                    val titleSession = preparePreviewTitleLoad(phpUrl, loadIdentity, loadKey)
                    if (!ownsPreparation()) return@LaunchedEffect
                    installBridgeSession(wv, titleSession)
                    wv.tag = titleSession
                    wv.loadUrl(titleSession.url ?: phpUrl)
                } else {
                    val errorHtml = withTimeout(PREVIEW_PREPARATION_TIMEOUT_MILLIS) {
                        withContext(Dispatchers.IO) { phpServerHelper.buildStartupErrorHtml() }
                    }
                    if (!ownsPreparation()) return@LaunchedEffect
                    val titleSession = preparePreviewTitleLoad(phpServerHelper.baseUrl, loadIdentity, loadKey)
                    installBridgeSession(wv, titleSession)
                    wv.tag = titleSession
                    wv.loadDataWithBaseURL(titleSession.url, errorHtml, "text/html", "UTF-8", null)
                }
            }
            return@LaunchedEffect
        }
        val result = try {
            withTimeout(PREVIEW_PREPARATION_TIMEOUT_MILLIS) {
                withContext(Dispatchers.IO) {
                    renderPreviewHtml(context, request, consoleEnabled, consoleConfigJson, effectiveUserAgent, serverPort)
                }
            }
        } catch (timeout: TimeoutCancellationException) {
            if (!ownsPreparation()) return@LaunchedEffect
            loadingState = loadingState.runtimeFailed(preparationToken)
            isFirstLoad = false
            val message = "预览内容渲染超时"
            consoleState.addSystemLog(message, "预览")
            snackbarHostState.showSnackbar(message)
            return@LaunchedEffect
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (!ownsPreparation()) return@LaunchedEffect
            loadingState = loadingState.runtimeFailed(preparationToken)
            isFirstLoad = false
            val message = "预览内容渲染失败：${error.message.orEmpty()}"
            consoleState.addSystemLog(message, "预览")
            snackbarHostState.showSnackbar(message)
            return@LaunchedEffect
        }
        if (!ownsPreparation()) return@LaunchedEffect
        val previewPath = previewPagePath(request)
        localServer.setPreviewDocument(previewPath, result.html)
        renderedResult = result
        val extractedTitle = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(result.html)?.groupValues?.getOrNull(1)?.trim()
            ?.let { android.text.Html.fromHtml(it, android.text.Html.FROM_HTML_MODE_LEGACY).toString().trim() }
            ?.takeIf {
                it.isNotBlank() &&
                    !it.equals(result.title, ignoreCase = true) &&
                    !it.equals("about:blank", ignoreCase = true) &&
                    !URLUtil.isValidUrl(it)
            }
        extractedTitle?.let {
            pageHtmlTitle = it
            pageHtmlTitleTargetKey = previewIdentity
            previewDocumentState = previewDocumentState.copy(pageTitle = it)
        }

        val wv = webViewRef
        val liveUrl = "http://127.0.0.1:$serverPort/" + Uri.encode(previewPath, "/")
        if (!restoredWebViewState) {
            if (wv == null) return@LaunchedEffect
            // 确保 UA 切换后重新加载生效
            wv.settings.userAgentString = effectiveUserAgent
            applyDesktopModeWebViewSettings(wv.settings, desktopMode, effectiveTextZoom)
            val titleSession = preparePreviewTitleLoad(liveUrl, loadIdentity, loadKey)
            installBridgeSession(wv, titleSession)
            wv.tag = titleSession
            wv.loadUrl(titleSession.url ?: liveUrl)
        }
        restoredWebViewState = false
        }

    val closeButtonOffset = remember { mutableStateOf(Offset(-1f, -1f)) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = if (fullscreen) WindowInsets(0, 0, 0, 0) else WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical),
        snackbarHost = {
            androidx.compose.material3.SnackbarHost(hostState = snackbarHostState) { data ->
                androidx.compose.material3.Snackbar(
                    snackbarData   = data,
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor   = MaterialTheme.colorScheme.inverseOnSurface,
                    actionColor    = MaterialTheme.colorScheme.inversePrimary
                )
            }
        },
        topBar = {
            AnimatedVisibility(
                visible = !fullscreen,
                enter = VdsMotion.fadeEnter,
                exit = VdsMotion.fadeExit
            ) {
                TopAppBar(
                    title = {
                        val fileName = request.sourceFile.name.ifBlank { renderedResult?.title.orEmpty() }.ifBlank { "预览" }
                        val htmlTitle = pageHtmlTitle
                            ?.takeIf { pageHtmlTitleTargetKey == previewIdentity }
                            ?.trim()
                            ?.takeIf { it.isNotBlank() && !it.equals(fileName, ignoreCase = true) }
                        if (htmlTitle == null) {
                            Text(
                                text = fileName,
                                style = if (landscapeMode) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.Center) {
                                Text(
                                    text = fileName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = htmlTitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") }
                    },
                    actions = {
                        if (request.contentType == PreviewContentType.NODEJS || request.contentType == PreviewContentType.PHP) {
                            Surface(
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .wrapContentWidth()
                                    .widthIn(min = 72.dp, max = 152.dp)
                                    .height(32.dp),
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                            ) {
                                Text(
                                    text = if (request.contentType == PreviewContentType.NODEJS && nodeRunScriptMode) "脚本运行" else "端口 ${if (request.contentType == PreviewContentType.NODEJS) appliedNodePreviewPort else appliedPhpPreviewPort}",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (request.contentType != PreviewContentType.NODEJS || !nodeRunScriptMode) {
                            IconButton(onClick = {
                                refreshPreview(force = false)
                            }) {
                                Icon(Icons.Default.Refresh, contentDescription = "刷新预览")
                            }
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) { Icon(Icons.Default.MoreVert, contentDescription = "更多") }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                DropdownMenuItem(
                                    text = { Text("浏览器模式") },
                                    leadingIcon = { Icon(Icons.Default.DesktopWindows, null) },
                                    onClick = { menuExpanded = false; showModeSheet = true }
                                )
                                DropdownMenuItem(text = { Text(if (fullscreen) "退出全屏" else "全屏模式") }, leadingIcon = { Icon(Icons.Default.Fullscreen, null) }, onClick = { menuExpanded = false; onFullscreenChange(!fullscreen) })
                                DropdownMenuItem(text = { Text(if (landscapeMode) "退出横屏" else "横屏模式") }, leadingIcon = { Icon(Icons.Default.ScreenRotation, null) }, onClick = { menuExpanded = false; landscapeMode = !landscapeMode })
                                DropdownMenuItem(text = { Text("在浏览器打开") }, leadingIcon = { Icon(Icons.Default.Public, null) }, onClick = {
                                    menuExpanded = false
                                    val target = webViewRef?.url?.takeIf { it.startsWith("http://") || it.startsWith("https://") } ?: renderedResult?.baseUrl
                                    if (target.isNullOrBlank()) {
                                        Toast.makeText(context, "当前预览地址不可打开", Toast.LENGTH_SHORT).show()
                                    } else {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
                                            .onFailure { Toast.makeText(context, "无法打开浏览器：${it.message}", Toast.LENGTH_SHORT).show() }
                                    }
                                })
                                if (request.contentType == PreviewContentType.NODEJS || request.contentType == PreviewContentType.PHP) {
                                    DropdownMenuItem(text = { Text("预览端口设置") }, leadingIcon = { Icon(Icons.Default.Settings, null) }, onClick = {
                                        menuExpanded = false
                                        showPreviewPortDialog = true
                                    })
                                }
                                if (request.contentType == PreviewContentType.NODEJS) {
                                    DropdownMenuItem(text = { Text(if (nodeRunScriptMode) "切换为 HTTP 预览" else "切换为脚本运行") }, leadingIcon = { Icon(Icons.Default.Code, null) }, onClick = {
                                        menuExpanded = false
                                        nodeServerHelper.stopServer()
                                        nodeRunScriptMode = !nodeRunScriptMode
                                        previewPrefs.edit().putBoolean("node_run_script_mode", nodeRunScriptMode).apply()
                                    })
                                }
                                DropdownMenuItem(text = { Text("清除缓存") }, leadingIcon = { Icon(Icons.Default.Refresh, null) }, onClick = {
                                    menuExpanded = false
                                    refreshPreview(force = true)
                                })
                                DropdownMenuItem(text = { Text(if (consoleEnabled) "关闭调试工具" else "开启调试工具") }, leadingIcon = { Icon(Icons.Default.Code, null) }, onClick = {
                                    menuExpanded = false
                                    onConsoleEnabledChange(!consoleEnabled)
                                })
                            }
                        }
                    },
                    expandedHeight = 64.dp,
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface, titleContentColor = MaterialTheme.colorScheme.onSurface)
                )
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)) {
            val density = LocalDensity.current
            val closeButtonSize = 48.dp
            val maxOffsetX = constraints.maxWidth.toFloat() - closeButtonSize.value * density.density
            val maxOffsetY = constraints.maxHeight.toFloat() - closeButtonSize.value * density.density

            if (closeButtonOffset.value.x < 0f && maxOffsetX > 0) {
                closeButtonOffset.value = Offset(maxOffsetX - 16.dp.value * density.density, 16.dp.value * density.density)
            }

            if (request.contentType == PreviewContentType.NODEJS && nodeRunScriptMode) {
                NodeScriptTerminal(
                    snapshot = nodeSnapshot,
                    visibleEvents = nodeOutputState.visibleEvents(nodeSnapshot),
                    isPaused = nodeOutputState.isPaused,
                    unreadCount = nodeOutputState.unreadCount,
                    onStop = {
                        val session = nodeScriptSession
                        val cursor = outputCursor
                        nodePollingEnabled = false
                        if (session != null && nodeController.stop()) {
                            nodeSnapshot = nodeController.snapshot
                            coroutineScope.launch {
                                nodePollingJob?.cancelAndJoin()
                                nodePollingJob = null
                                val stopped = withContext(Dispatchers.IO) { nodeServerHelper.stopScript(session) }
                                if (stopped) {
                                    if (cursor != null) {
                                        val finalOutput = withContext(Dispatchers.IO) {
                                            nodeServerHelper.readFinalScriptOutput(session, cursor)
                                        }
                                        appendNodeOutput(finalOutput, session.sessionId)
                                    }
                                    nodeController.stopped(session.sessionId)
                                    Toast.makeText(context, "脚本已停止", Toast.LENGTH_SHORT).show()
                                } else {
                                    nodeController.stopFailed(session.sessionId, "Node 进程停止失败")
                                    Toast.makeText(context, "脚本停止失败", Toast.LENGTH_SHORT).show()
                                }
                                nodeSnapshot = nodeController.snapshot
                                nodeScriptSession = null
                                outputCursor = null
                            }
                        }
                    },
                    onRestart = {
                        val session = nodeScriptSession
                        val cursor = outputCursor
                        nodePollingEnabled = false
                        if (session != null) nodeController.stop()
                        nodeSnapshot = nodeController.snapshot
                        Toast.makeText(context, "正在重启脚本", Toast.LENGTH_SHORT).show()
                        coroutineScope.launch {
                            nodePollingJob?.cancelAndJoin()
                            nodePollingJob = null
                            val stopped = session == null || withContext(Dispatchers.IO) {
                                nodeServerHelper.stopScript(session)
                            }
                            if (stopped) {
                                if (session != null && cursor != null) {
                                    val finalOutput = withContext(Dispatchers.IO) {
                                        nodeServerHelper.readFinalScriptOutput(session, cursor)
                                    }
                                    appendNodeOutput(finalOutput, session.sessionId)
                                }
                                nodeScriptSession = null
                                outputCursor = null
                                nodeRestartKey++
                            } else {
                                nodeController.stopFailed(session.sessionId, "旧 Node 进程停止失败，已取消重启")
                                nodeSnapshot = nodeController.snapshot
                                Toast.makeText(context, "重启失败：旧脚本未停止", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onPauseToggle = {
                        coroutineScope.launch { toggleNodePause() }
                    },
                    onClear = {
                        coroutineScope.launch {
                            nodeOutputMutex.withLock {
                                val session = nodeScriptSession
                                    ?: nodeOutputState.sessionId?.let(nodeServerHelper::restoreScriptSession)
                                val pauseSpool = session?.let {
                                    com.zfsn.visiodroidstudio.ui.editor.node.NodePauseSpool(it.directory)
                                }
                                val clearResult = withContext(Dispatchers.IO) {
                                    pauseSpool?.clear()
                                        ?: com.zfsn.visiodroidstudio.ui.editor.node.NodeSpoolOperationResult(true)
                                }
                                if (!clearResult.success) {
                                    Toast.makeText(
                                        context,
                                        "输出清空失败：${clearResult.error.orEmpty()}，可稍后重试",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    return@withLock
                                }
                                nodeController.clear()
                                nodeSnapshot = nodeController.snapshot
                                nodeOutputState = nodeOutputState.clear(nodeSnapshot)
                                Toast.makeText(context, "输出已清空", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            } else {
                val previewSurfaceColor = MaterialTheme.colorScheme.surface
                key(webViewGeneration) {
                AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                         webViewRef = this

                        ViewCompat.setOnApplyWindowInsetsListener(this) { _, _ -> WindowInsetsCompat.CONSUMED }
                        setBackgroundColor(previewSurfaceColor.toArgb())
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) { @Suppress("DEPRECATION") WebSettingsCompat.setForceDark(settings, if (isDarkMode) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF) }
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) { WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, isDarkMode) }

                        settings.apply {
                            javaScriptEnabled = true
                            javaScriptCanOpenWindowsAutomatically = true
                            domStorageEnabled = true
                            databaseEnabled = true
                            allowFileAccess = true
                            allowContentAccess = true
                            @Suppress("DEPRECATION")
                            allowFileAccessFromFileURLs = true
                            @Suppress("DEPRECATION")
                            allowUniversalAccessFromFileURLs = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            loadsImagesAutomatically = true
                            blockNetworkImage = false
                            blockNetworkLoads = false
                            cacheMode = WebSettings.LOAD_DEFAULT
                            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                            setSupportZoom(true)
                            builtInZoomControls = true
                            displayZoomControls = false
                            userAgentString = effectiveUserAgent
                            mediaPlaybackRequiresUserGesture = false
                        }
                        // 初始化时应用桌面模式 WebView 参数
                        applyDesktopModeWebViewSettings(settings, desktopMode, effectiveTextZoom)

                        val floatingWindowManager = FloatingWebWindowManager(ctx, projectDir)
                        val bridge = AndroidBridge(
                            ctx,
                            this,
                            projectDir,
                            permissionRequester = { permissions, callback ->
                                permissionRequests.cancelCurrent().forEach { it.webPermission?.request?.deny() }
                                launchActivityRequest(
                                    "permission",
                                    permissionRequests,
                                    PendingPermissionResult(jsCallbackName = callback),
                                    ActivityResultContracts.RequestMultiplePermissions(),
                                    permissions,
                                    ::deliverPermissionResult
                                )
                            },
                            floatingWindowManager = floatingWindowManager
                        )
                        bridgeRef = bridge

                        val bridgeMedia  = AndroidBridgeMedia(ctx, this, projectDir)
                        val bridgeSensor = AndroidBridgeSensor(ctx, this, projectDir)
                        val bridgeNet    = AndroidBridgeNetwork(ctx, this, projectDir)
                        val bridgeSys    = AndroidBridgeSystem(ctx, this, projectDir)
                        val bridgeUI     = AndroidBridgeUI(ctx, this, projectDir)
                        sensorRef = bridgeSensor
                        bridgeMediaRef = bridgeMedia

                        bridgeMedia.onRequestCamera = { outputUri ->
                            launchActivityRequest(
                                "camera",
                                cameraRequests,
                                bridgeMedia,
                                ActivityResultContracts.TakePicture(),
                                outputUri
                            ) { current, success -> current.deliverCameraResult(success) }
                        }
                        bridgeMedia.onRequestCameraPermission = {
                            launchActivityRequest(
                                "camera-permission",
                                cameraPermissionRequests,
                                bridgeMedia,
                                ActivityResultContracts.RequestPermission(),
                                android.Manifest.permission.CAMERA
                            ) { current, granted ->
                                if (granted) current.retryTakePhotoIfPending() else current.cancelPendingCallbacks()
                            }
                        }
                        bridgeMedia.onRequestImagePicker = { mw, mh, q ->
                            launchActivityRequest(
                                "image-picker",
                                imagePickerRequests,
                                PendingImagePick(bridgeMedia, mw, mh, q),
                                ActivityResultContracts.GetContent(),
                                "image/*"
                            ) { pending, uri ->
                                pending.bridge.deliverImagePickResult(uri, context, pending.maxWidth, pending.maxHeight, pending.quality)
                            }
                        }
                        bridge.onDownloadFile = { url, fileName, mimeType ->
                            if (bridge.downloadEnabled) {
                                val userAgent = settings.userAgentString.orEmpty()
                                val contentDisposition = if (fileName.isBlank()) "" else "attachment; filename=\"${fileName.replace("\"", "")}\""
                                if (bridge.downloadPromptEnabled) {
                                    downloadPromptState = DownloadPromptState(url, userAgent, contentDisposition, mimeType, -1L, bridge.downloadPromptTitle, bridge.downloadPromptMessage, bridge.downloadPromptExtraInfo)
                                } else {
                                    triggerDownload(url, userAgent, contentDisposition, mimeType)
                                }
                            }
                        }
                        val attachInterfaces = {
                            attachPreviewJavascriptInterfaces(
                                bridge,
                                consoleBridge,
                                bridgeMedia,
                                bridgeSensor,
                                bridgeNet,
                                bridgeSys,
                                bridgeUI
                            )
                        }
                        attachPreviewInterfaces = {
                            if (webViewRef === this) attachInterfaces()
                        }
                        attachInterfaces()

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                if (!ownsCurrentWebView(view)) return true
                                val url = request?.url?.toString() ?: return false
                                val uri = request.url ?: return false
                                val scheme = uri.scheme?.lowercase() ?: ""
                                val allowedOrigins = buildPreviewAllowedOrigins(
                                    serverPort,
                                    appliedPhpPreviewPort,
                                    appliedNodePreviewPort,
                                    phpServerHelper.port,
                                    nodeServerHelper.port
                                )
                                val trustedOrigin = parsePreviewOrigin(url) in allowedOrigins
                                if (request.isForMainFrame) {
                                    if (trustedOrigin) {
                                        activePreviewCallback?.let { callback ->
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && request.isRedirect) {
                                                previewSessionTracker.expectRedirect(url, callback)
                                            } else {
                                                previewSessionTracker.expectTransition(view?.url, url, callback)
                                            }
                                        }
                                        attachInterfaces()
                                    } else {
                                        activePreviewCallback = null
                                        invalidatePendingDocumentCallbacks()
                                        view?.removePreviewJavascriptInterfaces()
                                        bridge.onPageUrl(url)
                                        consoleBridge.onPageUrl(url)
                                        bridgeMedia.onPageUrl(url)
                                        bridgeSensor.onPageUrl(url)
                                        bridgeNet.onPageUrl(url)
                                        bridgeSys.onPageUrl(url)
                                        bridgeUI.onPageUrl(url)
                                    }
                                }
                                if (scheme == "http" || scheme == "https") return false
                                return try {
                                    val intent = when (scheme) {
                                        "intent" -> android.content.Intent.parseUri(url, android.content.Intent.URI_INTENT_SCHEME)
                                        else -> android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
                                    }
                                    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    view?.context?.startActivity(intent)
                                    true
                                } catch (_: Exception) { true }
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                val loadCallback = view?.tag as? PreviewLoadCallback
                                if (view == null || view !== webViewRef || loadCallback == null) return
                                val isCurrentCallback = loadCallback != null &&
                                    loadCallback.identity == currentPreviewIdentity &&
                                    loadCallback.loadKey == currentPreviewLoadKey
                                val navigationSession = if (loadCallback != null && isCurrentCallback) {
                                    previewSessionTracker.onPageStarted(url, loadCallback)
                                } else null
                                if (navigationSession == null) return
                                if (!ownsCurrentPreviewCallback(view, loadCallback, navigationSession)) return
                                if (!url.isNullOrBlank() && !url.equals("about:blank", ignoreCase = true)) {
                                    invalidatePendingDocumentCallbacks()
                                }
                                bridge.onPageUrl(url ?: "")
                                consoleBridge.onPageUrl(url ?: "")
                                bridgeMedia.onPageUrl(url ?: "")
                                bridgeSensor.onPageUrl(url ?: "")
                                bridgeNet.onPageUrl(url ?: "")
                                bridgeSys.onPageUrl(url ?: "")
                                bridgeUI.onPageUrl(url ?: "")
                                val allowedOrigins = buildPreviewAllowedOrigins(
                                    serverPort,
                                    appliedPhpPreviewPort,
                                    appliedNodePreviewPort,
                                    phpServerHelper.port,
                                    nodeServerHelper.port
                                )
                                val origin = parsePreviewOrigin(url)
                                val isCurrentSession = navigationSession != null &&
                                    navigationSession.callback.identity == currentPreviewIdentity &&
                                    navigationSession.callback.loadKey == currentPreviewLoadKey
                                if (isCurrentSession && origin in allowedOrigins) {
                                    activePreviewCallback = navigationSession.callback
                                    attachInterfaces()
                                } else {
                                    activePreviewCallback = null
                                    view?.removePreviewJavascriptInterfaces()
                                }
                                if (!url.isNullOrBlank() && !url.equals("about:blank", ignoreCase = true)) {
                                    if (isCurrentSession) {
                                        loadingState = loadingState.started(navigationSession).runtimeSettled()
                                    }
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                val isValidPage = !url.isNullOrBlank() && !url.equals("about:blank", ignoreCase = true)
                                val navigationSession = previewSessionTracker.resolveCurrent(url)
                                val titleSession = navigationSession?.callback
                                if (!ownsCurrentPreviewCallback(view, titleSession, navigationSession)) return
                                val isCurrentNavigation = navigationSession != null &&
                                    previewSessionTracker.isLatest(navigationSession) &&
                                    navigationSession.callback.identity == currentPreviewIdentity &&
                                    navigationSession.callback.loadKey == currentPreviewLoadKey &&
                                    view?.url == url
                                val currentOrigin = parsePreviewOrigin(url)
                                val allowedOrigins = buildPreviewAllowedOrigins(
                                    serverPort,
                                    appliedPhpPreviewPort,
                                    appliedNodePreviewPort,
                                    phpServerHelper.port,
                                    nodeServerHelper.port
                                )
                                val isCurrentTrustedNavigation = isCurrentNavigation && titleSession != null &&
                                    currentOrigin in allowedOrigins && activePreviewCallback == titleSession
                                val completionClaimed = isCurrentNavigation && isValidPage &&
                                    previewSessionTracker.claimCompletion(navigationSession)
                                if (completionClaimed && isCurrentTrustedNavigation) {
                                    view?.evaluateJavascript(downloadAttributeProxyScript(), null)
                                }
                                if (
                                    completionClaimed &&
                                    isValidPage &&
                                    view?.url == url &&
                                    titleSession != null &&
                                    isCurrentTrustedNavigation &&
                                    pageHtmlTitleTargetKey == titleSession.identity
                                ) {
                                    view.evaluateJavascript("document.title") { rawTitle ->
                                        if (
                                            !previewSessionTracker.isLatest(navigationSession) ||
                                            titleSession.identity != currentPreviewIdentity ||
                                            titleSession.loadKey != currentPreviewLoadKey ||
                                            pageHtmlTitleTargetKey != titleSession.identity
                                        ) {
                                        return@evaluateJavascript
                                        }
                                        val decodedTitle = decodeJavascriptString(rawTitle)
                                        pageHtmlTitle = sanitizePreviewPageTitle(decodedTitle, currentPreviewFileName)
                                        pageHtmlTitleTargetKey = titleSession.identity
                                        previewDocumentState = previewDocumentState.copy(pageTitle = pageHtmlTitle)
                                    }
                                }
                                if (completionClaimed) {
                                    if (loadingState.activeNavigation == navigationSession) {
                                        loadingState = loadingState.settled(navigationSession)
                                    }
                                    if (previewDocumentState.replaceHistoryOnSuccess) {
                                        view?.clearHistory()
                                        val history = view?.copyBackForwardList()
                                        val rootIndex = history?.currentIndex ?: -1
                                        val rootIdentity = history
                                            ?.takeIf { rootIndex in 0 until it.size }
                                            ?.getItemAtIndex(rootIndex)
                                            ?.let { item -> item.originalUrl ?: item.url }
                                        historyBoundary = historyBoundary.recordRoot(rootIndex, rootIdentity)
                                        previewDocumentState = previewDocumentState.copy(replaceHistoryOnSuccess = false)
                                    }
                                    isFirstLoad = false
                                }
                                if (completionClaimed && isCurrentTrustedNavigation && isValidPage) {
                                    if (consoleEnabledRef.value) {
                                        view?.evaluateJavascript(buildConsoleBootstrapScript(consoleConfigJson), null)
                                        view?.evaluateJavascript(
                                            buildConsoleRuntimeConfigScript(
                                                consoleEnabled = true,
                                                panelOpen = consoleState.expanded,
                                                snapshotNeeded = consoleSnapshotNeeded,
                                                sourceNeeded = consoleSourceNeeded
                                            ),
                                            null
                                        )
                                    } else {
                                        view?.evaluateJavascript(buildConsoleDestroyScript(), null)
                                    }
                                }
                            }

                            override fun onReceivedError(view: WebView?, request: android.webkit.WebResourceRequest?, error: android.webkit.WebResourceError?) {
                                super.onReceivedError(view, request, error)
                                val callback = view?.tag as? PreviewLoadCallback
                                val failedUrl = request?.url?.toString()
                                val eventSession = previewSessionTracker.resolveCurrent(failedUrl)
                                if (!ownsCurrentPreviewCallback(view, callback, eventSession)) return
                                if (request?.isForMainFrame == true) {
                                    val url = request.url?.toString()
                                    val desc = error?.description?.toString().orEmpty()
                                    if (hasSamePreviewOrigin(url, phpServerHelper.baseUrl) && desc.contains("CONNECTION_REFUSED", ignoreCase = true)) {
                                        recoverPhpPreview(view, url)
                                        return
                                    }
                                }
                                val failedNavigation = callback?.takeIf {
                                    request?.isForMainFrame == true &&
                                    it.identity == currentPreviewIdentity && it.loadKey == currentPreviewLoadKey
                                }?.let { previewSessionTracker.claimFailure(failedUrl, it) }
                                if (failedNavigation != null) {
                                    loadingState = loadingState.failed(failedNavigation)
                                    isFirstLoad = false
                                    val desc = error?.description?.toString() ?: "ERR_UNKNOWN"
                                    coroutineScope.launch { snackbarHostState.showSnackbar(desc) }
                                }
                            }

                            override fun onReceivedHttpError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                errorResponse: WebResourceResponse?
                            ) {
                                super.onReceivedHttpError(view, request, errorResponse)
                                if (request?.isForMainFrame != true) return
                                val callback = view?.tag as? PreviewLoadCallback
                                val failedUrl = request.url?.toString()
                                val eventSession = previewSessionTracker.resolveCurrent(failedUrl)
                                if (!ownsCurrentPreviewCallback(view, callback, eventSession)) return
                                val failedNavigation = callback?.let { previewSessionTracker.claimFailure(failedUrl, it) }
                                if (failedNavigation != null) {
                                    loadingState = loadingState.failed(failedNavigation)
                                    isFirstLoad = false
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("HTTP ${errorResponse?.statusCode ?: 0}")
                                    }
                                }
                            }

                            @Suppress("DEPRECATION")
                            override fun onReceivedError(view: WebView?, errorCode: Int, description: String?, failingUrl: String?) {
                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                                    val callback = view?.tag as? PreviewLoadCallback
                                    val eventSession = previewSessionTracker.resolveCurrent(failingUrl)
                                    if (!ownsCurrentPreviewCallback(view, callback, eventSession)) return
                                    if (hasSamePreviewOrigin(failingUrl, phpServerHelper.baseUrl) && errorCode == WebViewClient.ERROR_CONNECT) {
                                        recoverPhpPreview(view, failingUrl)
                                        return
                                    }
                                    val failedNavigation = callback?.takeIf {
                                        it.identity == currentPreviewIdentity && it.loadKey == currentPreviewLoadKey
                                    }?.let { previewSessionTracker.claimFailure(failingUrl, it) }
                                    if (failedNavigation != null) {
                                        loadingState = loadingState.failed(failedNavigation)
                                        isFirstLoad = false
                                        val desc = description ?: "ERR_UNKNOWN"
                                        coroutineScope.launch { snackbarHostState.showSnackbar(desc) }
                                    }
                                }
                            }
                        }

                        val chromeOwner = this
                        webChromeClient = object : WebChromeClient() {
                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                super.onReceivedTitle(view, title)
                            }

                            override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
                                if (!ownsCurrentWebView(chromeOwner)) return false
                                val level = when (consoleMessage.messageLevel()) {
                                    ConsoleMessage.MessageLevel.ERROR -> PreviewConsoleLevel.ERROR
                                    ConsoleMessage.MessageLevel.WARNING -> PreviewConsoleLevel.WARN
                                    ConsoleMessage.MessageLevel.DEBUG -> PreviewConsoleLevel.DEBUG
                                    ConsoleMessage.MessageLevel.TIP -> PreviewConsoleLevel.INFO
                                    else -> PreviewConsoleLevel.LOG
                                }
                                consoleState.addLog(
                                    PreviewConsoleEntry(
                                        level = level,
                                        text = consoleMessage.message().orEmpty().ifBlank { "(empty)" },
                                        source = listOf(consoleMessage.sourceId(), consoleMessage.lineNumber().takeIf { it > 0 }?.toString())
                                            .filterNotNull()
                                            .filter { it.isNotBlank() }
                                            .joinToString(":"),
                                        timestamp = System.currentTimeMillis()
                                    )
                                )
                                if (level == PreviewConsoleLevel.ERROR && consoleState.autoShowOnError) consoleState.expanded = true
                                return false
                            }
                            override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                                if (result == null) return false
                                if (!ownsCurrentWebView(view)) { result.cancel(); return true }
                                jsAlertState = JsAlertState(message ?: "", result)
                                return true
                            }
                            override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                                if (result == null) return false
                                if (!ownsCurrentWebView(view)) { result.cancel(); return true }
                                jsConfirmState = JsConfirmState(message ?: "", result)
                                return true
                            }
                            override fun onJsPrompt(view: WebView?, url: String?, message: String?, defaultValue: String?, result: JsPromptResult?): Boolean {
                                if (result == null) return false
                                if (!ownsCurrentWebView(view)) { result.cancel(); return true }
                                jsPromptInput = defaultValue ?: ""
                                jsPromptState = JsPromptState(message ?: "", defaultValue ?: "", result)
                                return true
                            }
                            override fun onJsBeforeUnload(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                                if (result == null) return false
                                if (!ownsCurrentWebView(view)) { result.cancel(); return true }
                                jsBeforeUnloadState = JsBeforeUnloadState(message?.takeIf { it.isNotBlank() } ?: "系统可能不会保存你所做的更改。", result)
                                return true
                            }
                            override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message?): Boolean {
                                if (!ownsCurrentWebView(view)) return true
                                if (resultMsg != null) {
                                    val outerView = view ?: return true
                                    val dummyWebView = WebView(outerView.context)
                                    dummyWebView.webViewClient = object : WebViewClient() {
                                        override fun onPageStarted(wv: WebView?, targetUrl: String?, favicon: android.graphics.Bitmap?) {
                                            if (!targetUrl.isNullOrBlank() && !targetUrl.equals("about:blank", ignoreCase = true)) { outerView.post { outerView.loadUrl(targetUrl) } }
                                            wv?.destroy()
                                        }
                                    }
                                    val transport = resultMsg.obj
                                    if (transport is WebView.WebViewTransport) { transport.webView = dummyWebView; resultMsg.sendToTarget() } else { dummyWebView.destroy() }
                                }
                                return true
                            }
                            override fun onCloseWindow(window: WebView?) {}
                            override fun onPermissionRequest(request: PermissionRequest) {
                                if (!ownsCurrentWebView(chromeOwner)) { request.deny(); return }
                                val session = activePreviewCallback
                                val requestOrigin = parsePreviewOrigin(request.origin?.toString())
                                if (session == null || requestOrigin == null ||
                                    !isCurrentPermissionSession(
                                        requestOrigin,
                                        session.identity,
                                        session.loadKey
                                    )
                                ) {
                                    request.deny()
                                    return
                                }
                                val neededPerms = mutableListOf<String>()
                                for (resource in request.resources) { when (resource) { PermissionRequest.RESOURCE_VIDEO_CAPTURE -> neededPerms.add(Manifest.permission.CAMERA); PermissionRequest.RESOURCE_AUDIO_CAPTURE -> neededPerms.add(Manifest.permission.RECORD_AUDIO) } }
                                if (neededPerms.size != request.resources.size || neededPerms.isEmpty()) { request.deny(); return }
                                val alreadyGranted = neededPerms.all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }
                                if (alreadyGranted) {
                                    request.grant(request.resources)
                                } else {
                                    permissionRequests.cancelCurrent().forEach { it.webPermission?.request?.deny() }
                                    val pending = PendingWebPermission(
                                        request,
                                        requestOrigin,
                                        session.identity,
                                        session.loadKey
                                    )
                                    launchActivityRequest(
                                        "permission",
                                        permissionRequests,
                                        PendingPermissionResult(webPermission = pending),
                                        ActivityResultContracts.RequestMultiplePermissions(),
                                        neededPerms.toTypedArray(),
                                        ::deliverPermissionResult
                                    )
                                }
                            }
                            override fun onPermissionRequestCanceled(request: PermissionRequest) {
                                if (!ownsCurrentWebView(chromeOwner)) return
                                permissionRequests.cancelFirst { it.webPermission?.request === request }
                            }
                            override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
                                if (origin == null || callback == null) return
                                if (!ownsCurrentWebView(chromeOwner)) { callback.invoke(origin, false, false); return }
                                val session = activePreviewCallback
                                val requestOrigin = parsePreviewOrigin(origin)
                                if (session == null || requestOrigin == null ||
                                    !isCurrentPermissionSession(
                                        requestOrigin,
                                        session.identity,
                                        session.loadKey
                                    )
                                ) {
                                    callback.invoke(origin, false, false)
                                    return
                                }
                                val locationPerms = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                val alreadyGranted = locationPerms.any { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }
                                if (alreadyGranted) {
                                    callback.invoke(origin, true, false)
                                } else {
                                    geoRequests.cancelCurrent().forEach {
                                        it.callback.invoke(it.originText, false, false)
                                    }
                                    val pending = PendingGeoPermission(
                                        origin,
                                        callback,
                                        requestOrigin,
                                        session.identity,
                                        session.loadKey
                                    )
                                    launchActivityRequest(
                                        "geolocation",
                                        geoRequests,
                                        pending,
                                        ActivityResultContracts.RequestMultiplePermissions(),
                                        locationPerms
                                    ) { permission, results ->
                                        val granted = results.values.any { it }
                                        val stillCurrent = isCurrentPermissionSession(
                                            permission.origin,
                                            permission.identity,
                                            permission.loadKey
                                        )
                                        permission.callback.invoke(permission.originText, granted && stillCurrent, false)
                                    }
                                }
                            }
                            override fun onGeolocationPermissionsHidePrompt() {
                                if (!ownsCurrentWebView(chromeOwner)) return
                                geoRequests.cancelCurrent().forEach { it.callback.invoke(it.originText, false, false) }
                            }
                            override fun onShowFileChooser(webView: WebView?, filePathCallback: ValueCallback<Array<Uri>>?, fileChooserParams: FileChooserParams?): Boolean {
                                if (filePathCallback == null || fileChooserParams == null) return false
                                if (!ownsCurrentWebView(webView)) { filePathCallback.onReceiveValue(null); return true }
                                val acceptTypes = resolveMimeTypes(fileChooserParams.acceptTypes)
                                val multiple = fileChooserParams.mode == FileChooserParams.MODE_OPEN_MULTIPLE
                                fileChooserRequests.cancelCurrent().forEach {
                                    it.androidCallback?.onReceiveValue(null)
                                }
                                if (multiple) {
                                    launchActivityRequest(
                                        "multiple-file",
                                        fileChooserRequests,
                                        PendingFileChooser(filePathCallback, null),
                                        ActivityResultContracts.OpenMultipleDocuments(),
                                        acceptTypes,
                                        ::deliverFileResult
                                    )
                                } else {
                                    launchActivityRequest(
                                        "single-file",
                                        fileChooserRequests,
                                        PendingFileChooser(filePathCallback, null),
                                        ActivityResultContracts.OpenDocument(),
                                        acceptTypes
                                    ) { pending, uri -> deliverFileResult(pending, listOfNotNull(uri)) }
                                }
                                return true
                            }
                        }

                         setDownloadListener { url, userAgent, contentDisposition, mimetype, contentLength ->
                            if (!ownsCurrentWebView(chromeOwner)) return@setDownloadListener
                            val br = bridgeRef
                            if (br?.downloadEnabled != true) return@setDownloadListener
                            if (br.downloadPromptEnabled) {
                                downloadPromptState = DownloadPromptState(url, userAgent, contentDisposition, mimetype, contentLength, br.downloadPromptTitle, br.downloadPromptMessage, br.downloadPromptExtraInfo)
                            } else {
                                triggerDownload(url, userAgent, contentDisposition, mimetype)
                            }
                         }
                         restoredWebViewState = !webViewState.isEmpty && restoreState(webViewState) != null
                         if (restoredWebViewState) {
                             loadingState = loadingState.preparationFinished()
                             isFirstLoad = false
                         }
                    }
                },
                update = { webView ->
                    webViewRef = webView
                    // ★ 性能优化核心：在此处直接动态更新 WebView 设置，滑块操作即可实时生效，不再重载 HTML。
                    webView.settings.userAgentString = effectiveUserAgent
                    applyDesktopModeWebViewSettings(webView.settings, desktopMode, effectiveTextZoom)

                    webView.setBackgroundColor(previewSurfaceColor.toArgb())
                    if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) { @Suppress("DEPRECATION") WebSettingsCompat.setForceDark(webView.settings, if (isDarkMode) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF) }
                    if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) { WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, isDarkMode) }
                },
                onRelease = { webView ->
                    webView.saveState(webViewState)
                    webView.removePreviewJavascriptInterfaces()
                    attachPreviewInterfaces = null
                    activePreviewCallback = null
                    invalidatePendingDocumentCallbacks()
                    cancelPendingJsResults()
                    bridgeRef?.destroyJexlEngine()
                    bridgeRef?.destroyFloatingWindow()
                    if (webViewRef === webView) { webViewRef = null }
                    bridgeRef = null
                    sensorRef?.stopAllSensors()
                    sensorRef = null
                    bridgeMediaRef = null
                    runCatching { webView.destroy() }
                }
                )
                }
            }

            PreviewLoadingOverlay(isLoading = loadingState.isLoading, isFirstLoad = isFirstLoad)

            AnimatedVisibility(
                visible = consoleEnabled,
                enter = VdsMotion.fadeEnter,
                exit = VdsMotion.fadeExit,
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                PreviewConsolePanel(
                    state = consoleState,
                    modifier = Modifier.fillMaxSize(),
                    onClose = { onConsoleEnabledChange(false) },
                    onRequestRefresh = requestConsoleSnapshot,
                    onExecuteScript = executeConsoleScript,
                    onReload = reloadPreview,
                    onClearSvgCache = clearSvgCache,
                    onReinjectScript = reinjectConsoleScript,
                    onHighlightText = highlightConsoleText,
                    onClearLogs = consoleBridge::clearLogs,
                    onClearAll = consoleBridge::clearAll,
                    onOpenFpsOverlay = { performanceMonitor.openCapsule() },
                    onOpenPerformanceOverlay = { performanceMonitor.openChart() },
                    isEditorDarkTheme = isDarkMode
                )
            }

            PreviewFloatingCloseButton(
                fullscreen = fullscreen,
                closeButtonOffsetState = closeButtonOffset,
                maxOffsetX = maxOffsetX,
                maxOffsetY = maxOffsetY,
                closeButtonSize = closeButtonSize,
                onOffsetChange = { closeButtonOffset.value = it },
                onExitFullscreen = { onFullscreenChange(false) }
            )

            // ─── Dialogs ───────────────────────────────────────────────────

            jsAlertState?.let { state ->
                AlertDialog(
                    onDismissRequest = { state.result.confirm(); jsAlertState = null },
                    confirmButton = { Button(onClick = { state.result.confirm(); jsAlertState = null }) { Text("确定") } },
                    text = { Text(text = state.message, style = MaterialTheme.typography.bodyMedium) }
                )
            }
            jsConfirmState?.let { state ->
                AlertDialog(
                    onDismissRequest = { state.result.cancel(); jsConfirmState = null },
                    confirmButton = { Button(onClick = { state.result.confirm(); jsConfirmState = null }) { Text("确定") } },
                    dismissButton = { TextButton(onClick = { state.result.cancel(); jsConfirmState = null }) { Text("取消") } },
                    text = { Text(text = state.message, style = MaterialTheme.typography.bodyMedium) }
                )
            }
            jsBeforeUnloadState?.let { state ->
                AlertDialog(
                    onDismissRequest = { state.result.cancel(); jsBeforeUnloadState = null },
                    confirmButton = { Button(onClick = { state.result.confirm(); jsBeforeUnloadState = null }) { Text("离开") } },
                    dismissButton = { TextButton(onClick = { state.result.cancel(); jsBeforeUnloadState = null }) { Text("留在页面") } },
                    text = { Text(text = state.message, style = MaterialTheme.typography.bodyMedium) }
                )
            }
            jsPromptState?.let { state ->
                AlertDialog(
                    onDismissRequest = { state.result.cancel(); jsPromptState = null },
                    confirmButton = { Button(onClick = { state.result.confirm(jsPromptInput); jsPromptState = null }) { Text("确定") } },
                    dismissButton = { TextButton(onClick = { state.result.cancel(); jsPromptState = null }) { Text("取消") } },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (state.message.isNotBlank()) { Text(text = state.message, style = MaterialTheme.typography.bodyMedium) }
                            OutlinedTextField(value = jsPromptInput, onValueChange = { jsPromptInput = it }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        }
                    }
                )
            }
            downloadPromptState?.let { state ->
                val filename = guessDownloadFileName(state.url, state.contentDisposition, state.mimetype)
                AlertDialog(
                    onDismissRequest = { downloadPromptState = null },
                    title = { Text(state.title.ifBlank { "确认下载" }) },
                    confirmButton = { Button(onClick = { triggerDownload(state.url, state.userAgent, state.contentDisposition, state.mimetype); downloadPromptState = null }) { Text("下载") } },
                    dismissButton = { TextButton(onClick = { downloadPromptState = null }) { Text("取消") } },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(text = state.message.ifBlank { "确定要下载此文件吗？" }, style = MaterialTheme.typography.bodyMedium)
                            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(text = filename, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(text = "大小：${formatDownloadSize(state.contentLength)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (state.extraInfo.isNotBlank()) Text(text = state.extraInfo, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                )
            }
        }
    }

    if (showModeSheet) {
        PreviewDesktopModeSheet(
            currentMode = desktopMode,
            customTextZoom = customTextZoom,
            onSelectMode = { mode ->
                onDesktopModeChange(mode)
            },
            onTextZoomChange = { zoom ->
                onCustomTextZoomChange(zoom)
            },
            onDismiss = { showModeSheet = false }
        )
    }
    if (showPreviewPortDialog) {
        PreviewPortDialog(
            contentType = request.contentType,
            phpPortInput = phpPreviewPortInput,
            nodePortInput = nodePreviewPortInput,
            onPhpPortChange = { value -> phpPreviewPortInput = value.filter(Char::isDigit).take(5) },
            onNodePortChange = { value -> nodePreviewPortInput = value.filter(Char::isDigit).take(5) },
            onApply = {
                when (request.contentType) {
                    PreviewContentType.PHP -> phpPreviewPortInput.toIntOrNull()?.coerceIn(1024, 65535)?.let { port ->
                        if (port != appliedPhpPreviewPort) {
                            val oldLease = phpPreviewLease
                            coroutineScope.launch(Dispatchers.IO) {
                                DatabaseSessionCoordinator.releasePhpOnly(context.applicationContext, oldLease)
                                withContext(Dispatchers.Main.immediate) {
                                    if (phpPreviewLease === oldLease) {
                                        phpPreviewLease = null
                                        runtimeCleanup.trackPhpLease(null)
                                    }
                                    appliedPhpPreviewPort = port
                                    previewPrefs.edit().putInt("php_preview_port", port).apply()
                                }
                            }
                        }
                    }
                    PreviewContentType.NODEJS -> nodePreviewPortInput.toIntOrNull()?.coerceIn(1024, 65535)?.let { port ->
                        if (port != appliedNodePreviewPort) {
                            nodeServerHelper.stopServer()
                            appliedNodePreviewPort = port
                            previewPrefs.edit().putInt("node_preview_port", port).apply()
                        }
                    }
                    else -> Unit
                }
                showPreviewPortDialog = false
            },
            onDismiss = { showPreviewPortDialog = false }
        )
    }
}

@Composable
private fun PreviewPortDialog(
    contentType: PreviewContentType,
    phpPortInput: String,
    nodePortInput: String,
    onPhpPortChange: (String) -> Unit,
    onNodePortChange: (String) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val targetPhp = contentType == PreviewContentType.PHP
    val targetNode = contentType == PreviewContentType.NODEJS
    val activePort = if (targetNode) nodePortInput else phpPortInput
    val port = activePort.toIntOrNull()
    val error = when {
        activePort.isBlank() -> "端口不能为空"
        port == null -> "请输入数字端口"
        port !in 1024..65535 -> "端口范围 1024-65535"
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("预览端口设置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (targetNode) "Node.js 预览服务" else "PHP 预览服务",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = activePort,
                    onValueChange = if (targetNode) onNodePortChange else onPhpPortChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (targetNode) "Node.js 预览端口" else "PHP 预览端口") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = {
                        Text(error ?: "有效范围 1024-65535。保存后只重启当前预览服务。")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onApply, enabled = error == null) { Text("应用") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

private fun formatDownloadSize(bytes: Long): String {
    if (bytes <= 0L) return "未知"
    val units = arrayOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var unitIndex = 0
    while (value >= 1024 && unitIndex < units.lastIndex) {
        value /= 1024
        unitIndex++
    }
    return if (unitIndex == 0) "${bytes}B" else "%.2f%s".format(Locale.US, value, units[unitIndex])
}

private fun guessDownloadFileName(url: String, contentDisposition: String, mimeType: String): String {
    val candidates = listOfNotNull(
        filenameFromContentDisposition(contentDisposition),
        filenameFromUrl(url),
        runCatching { URLUtil.guessFileName(url, contentDisposition, mimeType) }.getOrNull()
    ).map { sanitizeDownloadFileName(it) }.filter { it.isNotBlank() }
    val best = candidates.firstOrNull { hasUsefulExtension(it) } ?: candidates.firstOrNull().orEmpty()
    return appendMimeExtensionIfNeeded(best, mimeType).ifBlank { "download" }
}

private fun filenameFromContentDisposition(contentDisposition: String): String? {
    if (contentDisposition.isBlank()) return null
    Regex("filename\\*=([^;]+)", RegexOption.IGNORE_CASE).find(contentDisposition)?.groupValues?.getOrNull(1)?.let { raw ->
        val value = raw.trim().trim('"')
        val encoded = value.substringAfter("''", value)
        return runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrDefault(encoded)
    }
    Regex("filename=\\\"?([^\\\";]+)\\\"?", RegexOption.IGNORE_CASE).find(contentDisposition)?.groupValues?.getOrNull(1)?.let { raw ->
        return runCatching { URLDecoder.decode(raw.trim(), "UTF-8") }.getOrDefault(raw.trim())
    }
    return null
}

private fun filenameFromUrl(url: String): String? = runCatching {
    val uri = Uri.parse(url)
    listOf("filename", "file", "name", "download").firstNotNullOfOrNull { key ->
        uri.getQueryParameter(key)?.takeIf { it.contains('.') }
    } ?: uri.lastPathSegment?.takeIf { it.contains('.') }
}.getOrNull()

private fun sanitizeDownloadFileName(name: String): String =
    name.substringAfterLast('/').substringAfterLast('\\').trim().replace(Regex("[\\u0000-\\u001F]"), "")

private fun hasUsefulExtension(name: String): Boolean {
    val ext = name.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.US)
    return ext.isNotBlank() && ext != "bin" && ext.length <= 12
}

private fun appendMimeExtensionIfNeeded(name: String, mimeType: String): String {
    if (name.isBlank() || hasUsefulExtension(name)) return name
    val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType.substringBefore(';').trim().lowercase(Locale.US))
    return if (!ext.isNullOrBlank() && ext != "bin") "${name.substringBeforeLast('.', name)}.$ext" else name
}

private fun applyDesktopModeWebViewSettings(settings: WebSettings, mode: DesktopMode, textZoom: Int = 50) {
    when (mode) {
        DesktopMode.AUTO -> {
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.textZoom = 100
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
        }
        else -> {
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.textZoom = textZoom.coerceIn(25, 150)
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
        }
    }
}

@Composable
private fun PreviewLoadingOverlay(isLoading: Boolean, isFirstLoad: Boolean) {
    AnimatedVisibility(visible = isLoading, enter = VdsMotion.fadeEnter, exit = VdsMotion.fadeExit) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ExpressiveLoadingIndicator(modifier = Modifier.size(52.dp), color = MaterialTheme.colorScheme.primary)
                Text(
                    text = if (isFirstLoad) "正在连接本地服务器…" else "正在加载…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PreviewFloatingCloseButton(
    fullscreen: Boolean,
    closeButtonOffsetState: androidx.compose.runtime.State<Offset>,
    maxOffsetX: Float,
    maxOffsetY: Float,
    closeButtonSize: androidx.compose.ui.unit.Dp,
    onOffsetChange: (Offset) -> Unit,
    onExitFullscreen: () -> Unit
) {
    AnimatedVisibility(
        visible = fullscreen,
        enter = VdsMotion.fadeEnter,
        exit = VdsMotion.fadeExit
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .offset { IntOffset(closeButtonOffsetState.value.x.roundToInt(), closeButtonOffsetState.value.y.roundToInt()) }
                    .size(closeButtonSize)
                    .clip(CircleShape)
                    .pointerInput(Unit) {
                        detectDragGestures { _, dragAmount ->
                            val cur = closeButtonOffsetState.value
                            val newX = (cur.x + dragAmount.x).coerceIn(0f, maxOffsetX)
                            val newY = (cur.y + dragAmount.y).coerceIn(0f, maxOffsetY)
                            onOffsetChange(Offset(newX, newY))
                        }
                    }
                    .clickable { onExitFullscreen() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "退出全屏", tint = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}
