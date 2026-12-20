package com.zfsn.visiodroidstudio.ui.editor

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.More
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Web
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Http
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.IntegrationInstructions
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.io.File

// ─── Domain Models ─────────────────────────────────────────────────────────────

private data class ApiMethod(
    val name: String,
    val signature: String,
    val description: String,
    val jsExample: String,
    val returnType: String = "",
    val params: List<Pair<String, String>> = emptyList()
)

private data class ApiGroup(
    val title: String,
    val icon: ImageVector,
    val methods: List<ApiMethod>
)

/**
 * emoji → Material 图标映射（兼容旧调用点，把历史 emoji 参数映射为真图标）。
 * 兜底统一用 Icons.Rounded.MenuBook，避免运行期崩溃。
 */
private val apiGroupIconByEmoji: Map<String, ImageVector> = mapOf(
    "💬" to Icons.Rounded.Forum,
    "🪟" to Icons.Rounded.PictureInPictureAlt,
    "📳" to Icons.Rounded.Vibration,
    "📋" to Icons.Rounded.ContentPaste,
    "🔗" to Icons.Rounded.Link,
    "📱" to Icons.Rounded.Smartphone,
    "🏷️" to Icons.Rounded.Label,
    "🌐" to Icons.Rounded.Public,
    "💾" to Icons.Rounded.Save,
    "📁" to Icons.Rounded.Folder,
    "🛡️" to Icons.Rounded.GppGood,
    "⚙️" to Icons.Rounded.Settings,
    "🚀" to Icons.Rounded.RocketLaunch,
    "⬇️" to Icons.Rounded.Download,
    "🔍" to Icons.Rounded.ManageSearch,
    "📖" to Icons.Rounded.MenuBook,
    "📷" to Icons.Rounded.PhotoCamera,
    "🧭" to Icons.Rounded.Explore,
    "🎨" to Icons.Rounded.Palette,
    "☕" to Icons.Rounded.Coffee,
    "▶️" to Icons.Rounded.PlayArrow,
    "📌" to Icons.Rounded.PushPin,
    "ℹ️" to Icons.Rounded.Info,
    "🌙" to Icons.Rounded.NightsStay,
    "🦏" to Icons.Rounded.Android,
    "⚡" to Icons.Rounded.Bolt,
    "♻️" to Icons.Rounded.Autorenew,
    "🧮" to Icons.Rounded.Calculate,
    "➕" to Icons.Rounded.Add,
    "📐" to Icons.Rounded.Straighten,
    "💡" to Icons.Rounded.Lightbulb,
    "🔧" to Icons.Rounded.Handyman,
    "🔁" to Icons.Rounded.Repeat,
    "🌿" to Icons.Rounded.Eco,
    "📄" to Icons.Rounded.Description,
    "⏳" to Icons.Rounded.HourglassEmpty,
    "🟦" to Icons.Rounded.WaterDrop,
    "🔌" to Icons.Rounded.IntegrationInstructions,
    "🟩" to Icons.Rounded.Widgets,
    "🔷" to Icons.Rounded.Diamond,
    "🔶" to Icons.Rounded.Layers,
)

/** 兼容旧 emoji 调用点的辅助构造函数：把 emoji 映射为图标。 */
private fun apiGroup(
    title: String,
    emojiOrIcon: String,
    methods: List<ApiMethod>,
): ApiGroup = ApiGroup(
    title = title,
    icon = apiGroupIconByEmoji[emojiOrIcon] ?: Icons.Rounded.MenuBook,
    methods = methods,
)

private enum class DocTab(val label: String) { API("API"), JAVA("Java"), LUA("Lua"), RHINO("Rhino"), V8("V8"), MXPARSER("mXparser"), JEXL("JEXL3"), JUEL("JUEL"), THYMELEAF("Thymeleaf"), LIQUID("Liquid"), FREEMARKER("FreeMarker"), JANINO("Janino") }

private fun ApiMethod.matches(q: String): Boolean {
    if (q.isBlank()) return true
    val tokens = q.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    val corpus = "$name\n$signature\n$description\n$returnType\n${params.joinToString("\n") { it.first + it.second }}\n$jsExample".lowercase()
    return tokens.all { corpus.contains(it) }
}

// ═══════════════════════════════════════════════════════════════════════════════
// API Endpoint Registry
// ═══════════════════════════════════════════════════════════════════════════════

private val API_GROUPS = listOf(
    ApiGroup("UI / 交互层", Icons.Filled.ChatBubble, listOf(
        ApiMethod(
            name = "showToast",
            signature = "VDS.showToast(message, duration?)",
            description = "在视图层底部派发一条瞬态通知（Transient Notification）。duration 控制渲染时长：\"short\" 约 2s（默认），\"long\" 约 3.5s。通知无需用户交互，自动回收。",
            params = listOf("message" to "通知文本载荷", "duration" to "渲染时长策略，\"short\"（默认）或 \"long\""),
            jsExample = "VDS.showToast(\"持久化成功！\");\nVDS.showToast(\"操作异常，请重试\", \"long\");"
        ),
        ApiMethod(
            name = "showAlert",
            signature = "VDS.showAlert(title, message, callbackFn?)",
            description = "挂载一个带标题与消息体的模态对话框（Modal Dialog）。用户触发确认事件后组件卸载，若提供了 callbackFn，将在卸载时同步调用该 JS 回调函数。",
            params = listOf("title" to "对话框标题文本", "message" to "消息体内容", "callbackFn" to "确认事件回调 JS 函数名（可选）"),
            jsExample = "VDS.showAlert(\"提示\", \"文件已持久化\");\nVDS.showAlert(\"完成\", \"上传管道已清空\", \"onClosed\");\nfunction onClosed() { console.log(\"Modal 已卸载\"); }"
        ),
        ApiMethod(
            name = "showConfirm",
            signature = "VDS.showConfirm(title, message, callbackFn)",
            description = "挂载一个「确认 / 取消」二值选择对话框（Binary Confirm Dialog）。用户选择后将调用指定 JS 回调，携带布尔参数：true（已确认）或 false（已取消）。",
            params = listOf("title" to "对话框标题", "message" to "消息体内容", "callbackFn" to "回调 JS 函数名，参数为 true 或 false"),
            jsExample = "VDS.showConfirm(\"确认销毁\", \"该操作不可逆，确定继续？\", \"onConfirm\");\nfunction onConfirm(ok) {\n    if (ok) deleteItem();\n    else VDS.showToast(\"操作已取消\");\n}"
        ),
        ApiMethod(
            name = "showPrompt",
            signature = "VDS.showPrompt(title, hint, defaultValue, callbackFn)",
            description = "挂载一个内嵌文本输入框的输入对话框（Input Dialog）。用户确认后，回调函数接收输入字符串；取消则接收 null。",
            params = listOf(
                "title" to "对话框标题",
                "hint" to "输入框 placeholder 占位文本",
                "defaultValue" to "输入框预��默认值",
                "callbackFn" to "回调 JS 函数名，参数为输入字符串，取消时为 null"
            ),
            jsExample = "VDS.showPrompt(\"新建资源\", \"输入文件名\", \"index.html\", \"onInput\");\nfunction onInput(value) {\n    if (value !== null) console.log(\"用户输入:\", value);\n    else VDS.showToast(\"已取消\");\n}"
        )
    )),

    ApiGroup("悬浮窗", Icons.Filled.Layers, listOf(
        ApiMethod(
            name = "hasFloatingWindowPermission",
            signature = "VDS.hasFloatingWindowPermission() → Boolean",
            description = "判断当前应用是否已经拥有“在其他应用上层显示”的悬浮窗权限。Android 6.0 以上使用系统 Settings.canDrawOverlays 检查。",
            jsExample = "if (!VDS.hasFloatingWindowPermission()) {\n    VDS.openFloatingWindowPermission();\n}"
        ),
        ApiMethod(
            name = "openFloatingWindowPermission",
            signature = "VDS.openFloatingWindowPermission() → Boolean",
            description = "跳转到系统悬浮窗权限设置页。用户授权后需要回到应用再次调用 hasFloatingWindowPermission 判断结果。",
            jsExample = "var opened = VDS.openFloatingWindowPermission();\nconsole.log('settings opened:', opened);"
        ),
        ApiMethod(
            name = "startFloatingWindow",
            signature = "VDS.startFloatingWindow(url, width?, height?, hideToolbar?, x?, y?) → JSON String",
            description = "启动一个系统级 WebView 悬浮窗，底层使用 Android WindowManager 的 TYPE_APPLICATION_OVERLAY，可显示在其他应用上方。width、height、x、y 使用 dp，url 支持 http/https/file 或当前预览服务下的相对路径。返回 JSON，success=false 时包含 error。",
            params = listOf(
                "url" to "悬浮窗加载地址，例如 index.html 或 https://example.com",
                "width" to "宽度 dp，默认 400，最小 120",
                "height" to "高度 dp，默认 600，最小 120",
                "hideToolbar" to "是否隐藏工具条，默认 false",
                "x" to "屏幕左上角 X 坐标 dp，默认 100",
                "y" to "屏幕左上角 Y 坐标 dp，默认 200"
            ),
            jsExample = "if (VDS.hasFloatingWindowPermission()) {\n    var r = JSON.parse(VDS.startFloatingWindow('index.html', 400, 600, false, 100, 200));\n    console.log(r);\n} else {\n    VDS.openFloatingWindowPermission();\n}"
        ),
        ApiMethod(
            name = "startFloatingWindowConfig",
            signature = "VDS.startFloatingWindowConfig(configJson) → JSON String",
            description = "用 JSON 配置启动系统级 WebView 悬浮窗。支持 toolbar.hidden/title/actions、style.backgroundColor/borderColor/cornerRadius、resize.enabled/topLeft/topRight/bottomLeft/bottomRight、minimizedMode=bar|circle、draggable、width、height、x、y。",
            jsExample = "VDS.startFloatingWindowConfig(JSON.stringify({\n    url: 'index.html',\n    width: 420,\n    height: 620,\n    x: 24,\n    y: 120,\n    minimizedMode: 'circle',\n    toolbar: {\n        hidden: false,\n        title: '调试悬浮窗',\n        actions: [\n            { label: '一', action: 'minimize' },\n            { label: '×', action: 'close' }\n        ]\n    },\n    resize: { enabled: true, topLeft: true, topRight: true, bottomLeft: true, bottomRight: true },\n    style: { cornerRadius: 22, backgroundColor: '#202228' }\n}));"
        ),
        ApiMethod(
            name = "closeFloatingWindow",
            signature = "VDS.closeFloatingWindow() → JSON String",
            description = "关闭当前悬浮窗并销毁内部 WebView。可在主页面或悬浮窗页面内部调用。",
            jsExample = "JSON.parse(VDS.closeFloatingWindow());"
        ),
        ApiMethod(
            name = "minimizeFloatingWindow",
            signature = "VDS.minimizeFloatingWindow() → JSON String",
            description = "在正常高度与工具条高度之间切换。工具条隐藏时也会保留最小化状态信息。",
            jsExample = "var state = JSON.parse(VDS.minimizeFloatingWindow());\nconsole.log(state.minimized);"
        ),
        ApiMethod(
            name = "setFloatingWindowSize",
            signature = "VDS.setFloatingWindowSize(width, height) → JSON String",
            description = "动态调整悬浮窗尺寸，参数单位为 dp。调用后自动恢复非最小化状态。",
            jsExample = "VDS.setFloatingWindowSize(480, 720);"
        ),
        ApiMethod(
            name = "setFloatingWindowPosition",
            signature = "VDS.setFloatingWindowPosition(x, y) → JSON String",
            description = "动态调整悬浮窗位置，参数单位为 dp，坐标原点为屏幕左上角。",
            jsExample = "VDS.setFloatingWindowPosition(24, 120);"
        ),
        ApiMethod(
            name = "setFloatingWindowFocusable",
            signature = "VDS.setFloatingWindowFocusable(enabled) → JSON String",
            description = "控制悬浮窗是否获取输入焦点。false 时使用 FLAG_NOT_FOCUSABLE，适合不打断下层页面；true 时悬浮窗可获得输入焦点。",
            jsExample = "VDS.setFloatingWindowFocusable(false);"
        ),
        ApiMethod(
            name = "setFloatingWindowToolbarHidden",
            signature = "VDS.setFloatingWindowToolbarHidden(hidden) → JSON String",
            description = "动态显示或隐藏悬浮窗工具条。工具条包含标题、最小化和关闭按钮。",
            jsExample = "VDS.setFloatingWindowToolbarHidden(true);"
        ),
        ApiMethod(
            name = "setFloatingWindowStyle",
            signature = "VDS.setFloatingWindowStyle(styleJson) → JSON String",
            description = "设置悬浮窗外观与交互样式。支持 backgroundColor、borderColor、cornerRadius、draggable、title。颜色使用 CSS 十六进制格式。",
            jsExample = "VDS.setFloatingWindowStyle(JSON.stringify({\n    title: '调试面板',\n    backgroundColor: '#151821',\n    borderColor: '#665c7cff',\n    cornerRadius: 18,\n    draggable: true\n}));"
        ),
        ApiMethod(
            name = "getFloatingWindowState",
            signature = "VDS.getFloatingWindowState() → JSON String",
            description = "读取悬浮窗当前状态，返回 visible、minimized、toolbarHidden、focusable、draggable、x、y、width、height。尺寸和坐标为当前 WindowManager 像素值。",
            jsExample = "var state = JSON.parse(VDS.getFloatingWindowState()).state;\nconsole.log(state.visible, state.width, state.height);"
        ),
        ApiMethod(
            name = "runLuaScript",
            signature = "VDS.runLuaScript(path, argsJson?, callbackFn?) → JSON String",
            description = "执行项目目录内 Lua 脚本。path 会做 canonical 路径校验，不能越过项目根目录。argsJson 会注入为 args 变量。",
            jsExample = "var r = JSON.parse(VDS.runLuaScript('scripts/tool.lua', JSON.stringify({ name: 'demo' })));\nconsole.log(r.success, r.result);"
        ),
        ApiMethod(
            name = "runProjectCommand",
            signature = "VDS.runProjectCommand(commandId, argsJson?, callbackFn?) → JSON String",
            description = "执行 vds_commands.json 中的项目 native 命令。命令路径允许项目目录或 /storage/emulated/0 公共目录。",
            jsExample = "// vds_commands.json: {\"commands\":[{\"id\":\"tool\",\"path\":\"bin/tool\",\"args\":[],\"timeoutSeconds\":15}]}\nvar r = JSON.parse(VDS.runProjectCommand('tool', JSON.stringify(['--version'])));\nconsole.log(r.exitCode, r.stdout);"
        ),
        ApiMethod(
            name = "runExternalCommand",
            signature = "VDS.runExternalCommand(path, argsJson?, callbackFn?) → JSON String",
            description = "执行项目目录或 /storage/emulated/0 公共目录下的可执行文件。适合用户自定义工具脚本。",
            jsExample = "var r = JSON.parse(VDS.runExternalCommand('/storage/emulated/0/tools/hello', JSON.stringify(['--version'])));\nconsole.log(r.success, r.stdout, r.stderr);"
        )
    )),

    ApiGroup("触觉反馈", Icons.Filled.TouchApp, listOf(
        ApiMethod(
            name = "vibrate",
            signature = "VDS.vibrate(durationMs?)",
            description = "通过 HapticFeedback 子系统触发设备振动执行器（Vibrator Actuator）。可指定振动时长（毫秒），默认 100ms。在支持的设备上自动选用最优触感效果。",
            params = listOf("durationMs" to "振动时长（ms），默认 100"),
            jsExample = "VDS.vibrate();          // 默认 100ms\nVDS.vibrate(300);      // 强触感 300ms\nVDS.vibrate(50);       // 轻触反馈 50ms"
        )
    )),

    ApiGroup("剪贴板 I/O", Icons.Filled.ContentCopy, listOf(
        ApiMethod(
            name = "copyToClipboard",
            signature = "VDS.copyToClipboard(text) → Boolean",
            description = "将文本写入系统剪贴板（Clipboard Manager）。操作原子性：成功返回 true，失败（如权限拒绝）返回 false。",
            params = listOf("text" to "待写入的文本载荷"),
            returnType = "Boolean：true = 写入成功，false = 写入失败",
            jsExample = "var ok = VDS.copyToClipboard(\"Hello World\");\nif (ok) VDS.showToast(\"已写入剪贴板\");\nelse VDS.showToast(\"写入失败\");"
        ),
        ApiMethod(
            name = "getClipboardText",
            signature = "VDS.getClipboardText() → String",
            description = "从系统剪贴板读取当前文本内容。若剪贴板为空或读取权限受限，返回空字符串。",
            returnType = "剪贴板文本载荷，空或失败时返回空字符串",
            jsExample = "var text = VDS.getClipboardText();\nif (text) {\n    console.log(\"剪贴板内容:\", text);\n} else {\n    VDS.showToast(\"剪贴板为空\");\n}"
        )
    )),

    ApiGroup("Intent / 导航", Icons.Filled.Link, listOf(
        ApiMethod(
            name = "shareText",
            signature = "VDS.shareText(text, title?)",
            description = "通过 Android Intent 分享机制（Chooser）向外部应用分发文本数据，用户选择目标应用后完成分发。",
            params = listOf("text" to "待分发的文本载荷", "title" to "Chooser 面板标题（可选）"),
            jsExample = "VDS.shareText(\"来自 VDS 的内容\", \"分享\");"
        ),
        ApiMethod(
            name = "openUrl",
            signature = "VDS.openUrl(url)",
            description = "向系统默认浏览器发起 Intent 跳转，与 openInBrowser 功能等价，保留此 API 以维持向后兼容性（Backward Compatibility）。",
            params = listOf("url" to "目标 URL（需包含 scheme）"),
            jsExample = "VDS.openUrl(\"https://developer.android.com\");"
        ),
        ApiMethod(
            name = "openInBrowser",
            signature = "VDS.openInBrowser(url)",
            description = "通过 ACTION_VIEW Intent 将 URL 委托给系统外部浏览器处理，不在 WebView 内部渲染。",
            params = listOf("url" to "目标 URL（需包含 scheme）"),
            jsExample = "VDS.openInBrowser(\"https://example.com\");"
        ),
        ApiMethod(
            name = "loadLocalPage",
            signature = "VDS.loadLocalPage(filePath)",
            description = "在当前 WebView 实例内导航（Navigate）到项目内本地文件，适合构建离线多页应用（Offline MPA）内部的页面路由。",
            params = listOf("filePath" to "相对项目根目录的文件路径，或设备绝对路径"),
            jsExample = "// 路由至同项目 about 页面\nVDS.loadLocalPage(\"pages/about.html\");\n// 使用绝对路径\nVDS.loadLocalPage(\"/sdcard/myproject/index.html\");"
        ),
        ApiMethod(
            name = "clearHistory",
            signature = "VDS.clearHistory()",
            description = "清空内置 WebView 的导航历史栈（Back Stack）。清空后，返回键将直接触发 Activity 退出而非回退路由。典型用途：认证成功后重置历史栈，防止用户回退至登录态页面。",
            jsExample = "// 认证成功后调用，防止回退至登录页\nVDS.clearHistory();"
        ),
        ApiMethod(
            name = "openQQGroup",
            signature = "VDS.openQQGroup(groupNumber) → Boolean",
            description = "通过 QQ URL Scheme 跳转群聊或加群页面。会按多种 mqqapi/mqqwpa scheme 兜底。",
            jsExample = "VDS.openQQGroup('123456789');"
        ),
        ApiMethod(
            name = "openQQContact",
            signature = "VDS.openQQContact(qqNumber) → Boolean",
            description = "通过 QQ URL Scheme 跳转联系人会话或名片页。目标 QQ 需允许对应会话能力。",
            jsExample = "VDS.openQQContact('10000');"
        ),
        ApiMethod(
            name = "setScreenOrientation",
            signature = "VDS.setScreenOrientation(mode) → Boolean",
            description = "按页面动态切换横竖屏。mode 支持 landscape、portrait、locked、unspecified。",
            jsExample = "VDS.setScreenOrientation('landscape');\n// 离开页面时恢复\nVDS.setScreenOrientation('unspecified');"
        )
    )),

    ApiGroup("设备元数据", Icons.Filled.Android, listOf(
        ApiMethod(
            name = "getDeviceInfo",
            signature = "VDS.getDeviceInfo() → JSON String",
            description = "聚合采集设备硬件与系统元数据，序列化为 JSON 字符串返回。字段涵盖：manufacturer（OEM 品牌）、model（设备型号）、sdkVersion（Android API Level）、osVersion（系统版本名）、language（系统语言区域）、screenWidth/screenHeight（逻辑分辨率）、density（屏幕像素密度 DPI）。",
            returnType = "JSON 字符串，需通过 JSON.parse() 反序列化",
            jsExample = "var info = JSON.parse(VDS.getDeviceInfo());\nconsole.log(\"型号:\", info.model);\nconsole.log(\"API Level:\", info.sdkVersion);\nconsole.log(\"分辨率:\", info.screenWidth + \"x\" + info.screenHeight);"
        ),
        ApiMethod(
            name = "getScreenInfo",
            signature = "VDS.getScreenInfo() → JSON String",
            description = "获取屏幕逻辑尺寸与物理像素密度，返回 JSON 字符串。density 为 DPI 值，数值越高，渲染精度越高。",
            returnType = "JSON：{ width（逻辑宽，px）, height（逻辑高，px）, density（DPI）}",
            jsExample = "var scr = JSON.parse(VDS.getScreenInfo());\nconsole.log(scr.width + \"x\" + scr.height + \" @\" + scr.density + \"dpi\");"
        ),
        ApiMethod(
            name = "getDeviceId",
            signature = "VDS.getDeviceId() → String",
            description = "读取设备唯一标识符（Android ID）。⚠ 警告：执行恢复出厂设置（Factory Reset）后该值将刷新，不建议用于强身份绑定场景。",
            returnType = "Android ID 字符串，读取失败时返回空字符串",
            jsExample = "var id = VDS.getDeviceId();\nconsole.log(\"Device ID:\", id);"
        ),
        ApiMethod(
            name = "getSystemInfo",
            signature = "VDS.getSystemInfo() → JSON String",
            description = "读取系统、设备、屏幕、电量、电池温度和 Android ID 等信息。",
            jsExample = "var sys = JSON.parse(VDS.getSystemInfo());\nconsole.log(sys.model, sys.batteryLevel, sys.batteryTemperatureC);"
        ),
        ApiMethod(
            name = "getLastKnownLocation",
            signature = "VDS.getLastKnownLocation() → JSON String",
            description = "读取系统最后缓存位置。需要 ACCESS_FINE_LOCATION 或 ACCESS_COARSE_LOCATION 权限。",
            jsExample = "var loc = JSON.parse(VDS.getLastKnownLocation());\nconsole.log(loc.latitude, loc.longitude, loc.accuracy);"
        ),
        ApiMethod(
            name = "isLocationEnabled",
            signature = "VDS.isLocationEnabled() → Boolean",
            description = "检查系统 GPS 或网络定位服务是否开启。",
            jsExample = "if (!VDS.isLocationEnabled()) VDS.showToast('请开启定位服务');"
        )
    )),

    ApiGroup("应用清单元数据", Icons.Filled.Info, listOf(
        ApiMethod(
            name = "getAppName",
            signature = "VDS.getAppName() → String",
            description = "读取应用在 AndroidManifest 中声明的 label 属性（即 Launcher 中展示的应用名称）。",
            jsExample = "var name = VDS.getAppName();\nconsole.log(\"App Label:\", name);"
        ),
        ApiMethod(
            name = "getPackageName",
            signature = "VDS.getPackageName() → String",
            description = "读取当前应用的完整 Package Identifier（包名），即 Android 系统用于唯一标识应用进程的命名空间标识符，格式如 com.example.myapp。",
            jsExample = "var pkg = VDS.getPackageName();\nconsole.log(\"Package ID:\", pkg);"
        ),
        ApiMethod(
            name = "getBasePackageName",
            signature = "VDS.getBasePackageName() → String",
            description = "读取剥离构建变体后缀（Build Variant Suffix）后的根包名。例如包名 com.example.app.release，返回 com.example.app。适用于跨构建变体统一标识应用的场景。",
            jsExample = "var base = VDS.getBasePackageName();\n// .debug / .release 等后缀自动剥离"
        ),
        ApiMethod(
            name = "getAppVersionName",
            signature = "VDS.getAppVersionName() → String",
            description = "读取 AndroidManifest 中声明的 versionName（用户可见版本字符串，如 1.2.3），即应用商店及系统设置中展示的版本标识。",
            jsExample = "var ver = VDS.getAppVersionName();\nVDS.showToast(\"Version: \" + ver);"
        ),
        ApiMethod(
            name = "getAppVersionCode",
            signature = "VDS.getAppVersionCode() → Long",
            description = "读取 AndroidManifest 中声明的 versionCode（内部版本号，单调递增整数）。用于程序化版本比对，区别于面向用户的 versionName。",
            jsExample = "var code = VDS.getAppVersionCode();\nconsole.log(\"Version Code:\", code);"
        ),
        ApiMethod(
            name = "getAppMd5",
            signature = "VDS.getAppMd5() → String",
            description = "读取应用签名证书的 MD5 指纹（小写冒号分隔格式，如 a1:b2:c3:...）。正版 APK 的签名指纹固定不变；若 APK 遭重签名篡改，指纹将发生变化。可用于运行时完整性校验（Runtime Integrity Check）。",
            returnType = "MD5 指纹字符串，示例：\"ab:cd:ef:...\"",
            jsExample = "var md5 = VDS.getAppMd5();\nconst TRUSTED_MD5 = \"ab:cd:ef:...\"; // 替换为正式签名指纹\nif (md5 !== TRUSTED_MD5) {\n    VDS.showAlert(\"安全告警\", \"APK 签名异常，请从官方渠道重新获取！\");\n}"
        )
    )),

    ApiGroup("网络连通性", Icons.Filled.Language, listOf(
        ApiMethod(
            name = "getNetworkStatus",
            signature = "VDS.getNetworkStatus() → JSON String",
            description = "查询当前设备的网络连通状态与接入类型，序列化为 JSON 返回。connected 表示是否在线，type 为接入类型：wifi（WLAN）、cellular（蜂窝数据 4G/5G）、ethernet（有线以太网）或 none（离线）。",
            returnType = "JSON：{ connected: Boolean, type: String }",
            jsExample = "var net = JSON.parse(VDS.getNetworkStatus());\nif (!net.connected) {\n    VDS.showToast(\"网络连接不可用\");\n} else {\n    console.log(\"接入类型:\", net.type); // wifi / cellular / ethernet\n}"
        )
    )),

    ApiGroup("持久化键值存储", Icons.Filled.Storage, listOf(
        ApiMethod(
            name = "getPreference",
            signature = "VDS.getPreference(key, defaultValue?) → String",
            description = "从 SharedPreferences 存储层按 key 读取持久化值。数据跨 WebView 生命周期保留（类似 localStorage）。key 不存在时返回 defaultValue，不填则返回空字符串。",
            params = listOf("key" to "存储键名（Key）", "defaultValue" to "缺省回退值（可选，默认为空字符串）"),
            returnType = "存储值字符串，或 defaultValue",
            jsExample = "// 读取主题配置，缺省回退 \"dark\"\nvar theme = VDS.getPreference(\"theme\", \"dark\");\nvar username = VDS.getPreference(\"user.name\");"
        ),
        ApiMethod(
            name = "setPreference",
            signature = "VDS.setPreference(key, value) → Boolean",
            description = "向 SharedPreferences 存储层写入键值对（仅支持字符串类型）。数据持久化存储，不随页面重载丢失。操作成功返回 true。",
            params = listOf("key" to "存储键名", "value" to "待写入的字符串值"),
            returnType = "Boolean：true = 写入成功",
            jsExample = "VDS.setPreference(\"theme\", \"light\");\nVDS.setPreference(\"user.name\", \"张三\");\n// 复杂对象序列化后存储\nVDS.setPreference(\"config\", JSON.stringify({level: 1}));"
        ),
        ApiMethod(
            name = "removePreference",
            signature = "VDS.removePreference(key) → Boolean",
            description = "从 SharedPreferences 存储层按 key 删除指定条目。成功返回 true，key 不存在时返回 false。",
            params = listOf("key" to "待删除的存储键名"),
            returnType = "Boolean：true = 删除成功",
            jsExample = "VDS.removePreference(\"theme\");"
        )
    )),

    ApiGroup("文件系统 I/O", Icons.Filled.FolderOpen, listOf(
        ApiMethod(
            name = "readFile",
            signature = "VDS.readFile(path) → String",
            description = "从文件系统读取文本文件内容。路径解析策略：① 相对项目根目录的相对路径；② assets/ 前缀路径（映射至 assets 资源目录）；③ 设备绝对路径。读取失败返回空字符串。",
            params = listOf("path" to "文件路径（支持相对路径、assets/... 或绝对路径）"),
            returnType = "文件文本内容，失败返回空字符串",
            jsExample = "var html = VDS.readFile(\"index.html\");\nvar cfg  = VDS.readFile(\"data/config.json\");\nvar res  = VDS.readFile(\"assets/data.json\");"
        ),
        ApiMethod(
            name = "writeFile",
            signature = "VDS.writeFile(path, content) → Boolean",
            description = "将文本内容原子写入目标文件路径。若中间层级目录不存在，自动递归创建（mkdirs）。成功返回 true。",
            params = listOf("path" to "目标文件路径", "content" to "待写入的文本载荷"),
            returnType = "Boolean：true = 写入成功",
            jsExample = "var ok = VDS.writeFile(\"data/save.json\", JSON.stringify({ score: 100 }));\nif (ok) VDS.showToast(\"持久化成功\");"
        ),
        ApiMethod(
            name = "writeFileInfo",
            signature = "VDS.writeFileInfo(path, content) → JSON String",
            description = "写入文本文件并返回结构化诊断结果。适合公共存储、下载目录等容易受 Android 权限影响的路径；失败时返回 error、resolvedPath、parentCanWrite、hasAllFilesAccess 等字段。",
            params = listOf("path" to "目标文件路径，支持相对路径或设备绝对路径", "content" to "待写入的文本内容"),
            returnType = "JSON：{success,path,resolvedPath,exists,isFile,isDirectory,canRead,canWrite,parent,parentExists,parentCanWrite,publicExternalPath,hasAllFilesAccess,error?}",
            jsExample = "var r = JSON.parse(VDS.writeFileInfo(\"/storage/emulated/0/VDSDemo/hello.txt\", \"hello\"));\nif (!r.success) console.log(r.error, r.resolvedPath);"
        ),
        ApiMethod(
            name = "saveFile",
            signature = "VDS.saveFile(path, content) → Boolean",
            description = "writeFile 的语义别名，便于业务代码使用更直观的保存命名。路径解析和自动创建目录规则与 writeFile 完全一致。",
            params = listOf("path" to "目标文件路径", "content" to "待保存的文本内容"),
            returnType = "Boolean：true = 保存成功",
            jsExample = "var ok = VDS.saveFile(\"logs/today.txt\", \"启动完成\");\nconsole.log(\"保存结果:\", ok);"
        ),
        ApiMethod(
            name = "fileExists",
            signature = "VDS.fileExists(path) → Boolean",
            description = "探测指定路径的文件或目录是否存在于文件系统中。存在返回 true，否则返回 false。",
            jsExample = "if (VDS.fileExists(\"data/save.json\")) {\n    var data = VDS.readFile(\"data/save.json\");\n} else {\n    console.log(\"存档文件不存在\");\n}"
        ),
        ApiMethod(
            name = "deleteFile",
            signature = "VDS.deleteFile(path) → Boolean",
            description = "从文件系统中删除指定文件。成功返回 true，文件不存在或删除失败返回 false。",
            jsExample = "var ok = VDS.deleteFile(\"temp/cache.json\");\nif (ok) VDS.showToast(\"缓存已清除\");"
        ),
        ApiMethod(
            name = "deleteFileInfo",
            signature = "VDS.deleteFileInfo(path) → JSON String",
            description = "删除文件并返回结构化诊断结果。用于区分文件不存在、目录非空、父目录不可写、公共目录缺少所有文件访问权限等情况。",
            jsExample = "var r = JSON.parse(VDS.deleteFileInfo(\"temp/cache.json\"));\nconsole.log(r.success, r.error || \"deleted\");"
        ),
        ApiMethod(
            name = "listFiles",
            signature = "VDS.listFiles(directory) → JSON String",
            description = "枚举指定目录下的所有条目（文件与子目录），序列化为 JSON 数组返回。每个条目包含：name（名称）、path（绝对路径）、isDirectory（是否目录）、size（字节大小）、lastModified（最后修改时间戳）、extension（文件扩展名）。",
            jsExample = "var files = JSON.parse(VDS.listFiles(\"src\"));\nfiles.forEach(function(f) {\n    if (f.isDirectory) {\n        console.log(\"[DIR]\", f.name);\n    } else {\n        console.log(\"[FILE]\", f.name, f.size + \" bytes\");\n    }\n});"
        ),
        ApiMethod(
            name = "mkdirs",
            signature = "VDS.mkdirs(path) → Boolean",
            description = "递归创建指定路径的目录树（等价于 mkdir -p）。中间层级目录若不存在，一并自动创建。成功返回 true。",
            jsExample = "VDS.mkdirs(\"src/styles/themes\"); // 三级目录一次创建"
        ),
        ApiMethod(
            name = "mkdirsInfo",
            signature = "VDS.mkdirsInfo(path) → JSON String",
            description = "递归创建目录并返回结构化诊断结果。推荐在 /storage/emulated/0 公共目录场景使用，能明确返回是否缺少所有文件访问权限、最终解析路径、父目录是否可写等信息。",
            params = listOf("path" to "目录路径，支持相对路径或设备绝对路径"),
            returnType = "JSON：{success,path,resolvedPath,exists,isDirectory,parentCanWrite,publicExternalPath,hasAllFilesAccess,error?}",
            jsExample = "var r = JSON.parse(VDS.mkdirsInfo(\"/storage/emulated/0/VDSDemo\"));\nif (!r.success) VDS.showAlert(\"创建失败\", r.error + \"\\n\" + r.resolvedPath);"
        ),
        ApiMethod(
            name = "getFileInfo",
            signature = "VDS.getFileInfo(path) → JSON String",
            description = "读取指定路径的文件系统条目元数据，序列化为 JSON 返回。包含：exists（是否存在）、isDirectory、isFile、size（字节）、lastModified（时间戳）、name、path、extension。",
            jsExample = "var info = JSON.parse(VDS.getFileInfo(\"index.html\"));\nif (info.exists) {\n    console.log(\"File Size:\", info.size, \"bytes\");\n    console.log(\"Last Modified:\", new Date(info.lastModified).toLocaleString());\n}"
        ),
        ApiMethod(
            name = "getResolvedPath",
            signature = "VDS.getResolvedPath(path) → String",
            description = "按 VDS 文件路径规则解析最终落点，返回设备上的绝对路径。适合排查相对路径、assets 前缀路径、项目根目录路径最终映射到哪里。解析失败返回空字符串。",
            params = listOf("path" to "相对路径、assets/... 路径或设备绝对路径"),
            returnType = "解析后的绝对路径字符串，失败返回空字符串",
            jsExample = "var absolutePath = VDS.getResolvedPath(\"data/save.json\");\nconsole.log(\"实际路径:\", absolutePath);"
        ),
        ApiMethod(
            name = "getExternalStorageRoot",
            signature = "VDS.getExternalStorageRoot() → String",
            description = "返回当前设备的外部共享存储根目录，通常为 /storage/emulated/0。适合拼接用户可见目录路径。",
            returnType = "外部共享存储根目录绝对路径",
            jsExample = "var root = VDS.getExternalStorageRoot();\nvar dir = root + \"/VDSDemo\";\nconsole.log(dir);"
        )
    )),

    ApiGroup("权限申请 / 运行时授权", Icons.Filled.Security, listOf(
        ApiMethod(
            name = "hasPermission",
            signature = "VDS.hasPermission(permission) → Boolean",
            description = "检查当前 APK 是否已经获得某个 Android 运行时权限。permission 需要传完整权限名，例如 android.permission.CAMERA。传入 android.permission.MANAGE_EXTERNAL_STORAGE 时会按 Android 11+ 特殊权限规则检查所有文件访问状态。",
            params = listOf("permission" to "完整 Android 权限名"),
            returnType = "Boolean：true = 已授权，false = 未授权或调用来源不可信",
            jsExample = "var ok = VDS.hasPermission(\"android.permission.CAMERA\");\nif (!ok) VDS.showToast(\"相机权限尚未授权\");"
        ),
        ApiMethod(
            name = "hasAllFilesAccess",
            signature = "VDS.hasAllFilesAccess() → Boolean",
            description = "检查当前应用是否拥有可写入 /storage/emulated/0 公共目录的文件访问能力。Android 11+ 使用 Environment.isExternalStorageManager()；Android 6-10 使用传统读写存储权限；旧版本直接返回 true。",
            returnType = "Boolean：true = 具备公共存储写入能力",
            jsExample = "if (!VDS.hasAllFilesAccess()) {\n    VDS.openAllFilesAccessSettings();\n}"
        ),
        ApiMethod(
            name = "openAllFilesAccessSettings",
            signature = "VDS.openAllFilesAccessSettings() → Boolean",
            description = "打开当前应用的“所有文件访问权限”系统设置页。Android 11+ 进入 Special App Access 授权页；旧版本进入应用详情页。用户需要授权后返回页面再重试文件操作。",
            returnType = "Boolean：true = 已成功打开系统设置页",
            jsExample = "var opened = VDS.openAllFilesAccessSettings();\nif (opened) VDS.showToast(\"请授权后返回应用\", \"long\");"
        ),
        ApiMethod(
            name = "requestPermissions",
            signature = "VDS.requestPermissions(permissionsJson, callbackFn?)",
            description = "通过 VDS Bridge 发起 Android Runtime Permission 流程。专业解释：JS 侧提交权限数组，Native 宿主使用 ActivityResultContracts.RequestMultiplePermissions 进入系统授权仲裁，回调以结构化 JSON 返回授权矩阵。通俗理解：网页按钮负责发起请求，Android 系统弹出确认框，用户点允许或拒绝后，结果会回到你的 JS 函数。预览容器与打包 APK 现在使用同一套回调结构。permissionsJson 必须是 JSON 数组字符串。回调结构为 {success:Boolean, granted:Boolean, permissions:{permissionName:Boolean}, error?:String}。granted 表示本次请求里的全部权限均已授权。",
            params = listOf(
                "permissionsJson" to "JSON 数组字符串，例如 JSON.stringify([\"android.permission.CAMERA\"])",
                "callbackFn" to "window 上的 JS 回调函数名，可选"
            ),
            returnType = "无同步返回值；授权结果通过 callbackFn(JSON String) 返回",
            jsExample = """window.onPermissionResult = function(jsonStr) {
    var result = JSON.parse(jsonStr);
    if (result.granted) {
        VDS.showToast("权限已全部授权");
    } else {
        console.log("权限结果:", result.permissions);
    }
};

VDS.requestPermissions(JSON.stringify([
    "android.permission.CAMERA",
    "android.permission.READ_MEDIA_IMAGES"
]), "onPermissionResult");"""
        ),
        ApiMethod(
            name = "requestStoragePermission",
            signature = "VDS.requestStoragePermission(callbackFn?)",
            description = "按 Android 版本自动选择存储授权入口。Android 11+ 需要所有文件访问权限时会打开系统 Special App Access 设置页，并通过回调提示用户返回后重试；Android 13+ 媒体读取使用 READ_MEDIA_IMAGES / VIDEO / AUDIO；Android 6-12 使用 READ_EXTERNAL_STORAGE。回调结构与 requestPermissions 一致。",
            params = listOf("callbackFn" to "window 上的 JS 回调函数名，可选"),
            returnType = "无同步返回值；授权结果通过 callbackFn(JSON String) 返回",
            jsExample = """function onStoragePermission(jsonStr) {
    var result = JSON.parse(jsonStr);
    if (result.granted) {
        VDS.showToast("存储/媒体权限已授权");
    } else {
        VDS.showAlert("权限提示", "请在系统弹窗中允许媒体访问");
    }
}

VDS.requestStoragePermission("onStoragePermission");"""
        ),
        ApiMethod(
            name = "权限清单配置",
            signature = "创建/可视化配置页 → Manifest 权限",
            description = "权限链路由三层组成：Manifest 静态声明、Runtime 动态授权、WebView 资源授权。Manifest 是系统准入清单，未声明的危险权限无法被授予；Runtime 是用户确认弹窗；WebView 的 onPermissionRequest 用于给网页的 camera/microphone/geolocation 等资源放行。通俗理解：先在配置里勾选权限，再在 JS 里申请权限，涉及摄像头/麦克风网页 API 时 WebView 还会单独向原生宿主要资源许可。Android 13+ 媒体权限使用 READ_MEDIA_IMAGES、READ_MEDIA_VIDEO、READ_MEDIA_AUDIO；旧版 READ_EXTERNAL_STORAGE 会自动带 maxSdkVersion=32。",
            jsExample = """// 推荐流程
// 1. 在项目配置里勾选 Manifest 权限
// 2. 页面启动时先检查
var cameraReady = VDS.hasPermission("android.permission.CAMERA");
// 3. 用户触发功能时再申请
if (!cameraReady) {
    VDS.requestPermissions(JSON.stringify(["android.permission.CAMERA"]), "onPermissionResult");
}"""
        )
    )),

    ApiGroup("项目运行时配置", Icons.Filled.Tune, listOf(
        ApiMethod(
            name = "getAppConfig",
            signature = "VDS.getAppConfig() → JSON String",
            description = "读取项目根目录下的 webapp.json 运行时配置清单，返回 JSON 字符串。文件不存在时返回 \"{}\"（空对象）。",
            returnType = "JSON 字符串（webapp.json 内容）",
            jsExample = "var cfg = JSON.parse(VDS.getAppConfig());\nconsole.log(\"Project Name:\", cfg.name);\nconsole.log(\"Schema Version:\", cfg.version);"
        ),
        ApiMethod(
            name = "getProjectRoot",
            signature = "VDS.getProjectRoot() → String",
            description = "获取当前预览项目在设备文件系统上的根目录绝对路径。",
            returnType = "项目根目录绝对路径字符串",
            jsExample = "var root = VDS.getProjectRoot();\nconsole.log(\"Project Root:\", root);\nvar savePath = root + \"/data/save.json\";"
        )
    )),

    ApiGroup("应用进程管理", Icons.Filled.Power, listOf(
        ApiMethod(
            name = "launchApp",
            signature = "VDS.launchApp(packageName) → Boolean",
            description = "通过 Package Identifier 向系统发起 Intent 以启动目标应用进程。目标应用已安装且可启动时返回 true，未安装返回 false。",
            params = listOf("packageName" to "目标应用 Package ID（如 com.tencent.mm）"),
            returnType = "Boolean：true = 启动成功，false = 应用未安装",
            jsExample = "var ok = VDS.launchApp(\"com.android.settings\");\nif (!ok) VDS.showToast(\"目标应用未安装\");"
        ),
        ApiMethod(
            name = "launchActivity",
            signature = "VDS.launchActivity(packageName, activityClass) → Boolean",
            description = "通过显式 Intent（Explicit Intent）启动目标应用中指定的 Activity 组件。activityClass 支持完整类名或以 \".\" 开头的短类名（系统自动补全包名前缀）。",
            params = listOf(
                "packageName" to "目标应用 Package ID",
                "activityClass" to "目标 Activity 类名，支持完整类名或 \".ShortName\" 格式"
            ),
            returnType = "Boolean：true = 启动成功",
            jsExample = "// 直接启动系统 WiFi 设置 Activity\nVDS.launchActivity(\"com.android.settings\", \"com.android.settings.wifi.WifiSettings\");\n// 短类名格式\nVDS.launchActivity(\"com.example.app\", \".MainActivity\");"
        ),
        ApiMethod(
            name = "isAppInstalled",
            signature = "VDS.isAppInstalled(packageName) → Boolean",
            description = "通过 PackageManager 检测指定 Package ID 的应用是否已安装于当前设备。已安装返回 true，否则返回 false。",
            params = listOf("packageName" to "待检测应用的 Package ID"),
            returnType = "Boolean：true = 已安装",
            jsExample = "if (VDS.isAppInstalled(\"com.tencent.mm\")) {\n    VDS.showToast(\"微信已安装\");\n} else {\n    VDS.showToast(\"微信未安装\");\n}"
        ),
        ApiMethod(
            name = "uninstallApp",
            signature = "VDS.uninstallApp(packageName)",
            description = "向系统 PackageInstaller 提交卸载请求。系统将弹出卸载确认界面，需用户手动确认，不执行静默卸载（Silent Uninstall）。",
            params = listOf("packageName" to "待卸载应用的 Package ID"),
            jsExample = "VDS.uninstallApp(\"com.example.myapp\");\n// 系统将弹出卸载确认界面"
        )
    )),

    ApiGroup("下载管道控制", Icons.Filled.Download, listOf(
        ApiMethod(
            name = "setDownloadEnabled",
            signature = "VDS.setDownloadEnabled(enabled)",
            description = "控制 WebView 下载管道（Download Pipeline）的启用状态。设为 false 后所有下载请求将被拦截并静默丢弃，用户触发下载链接无任何响应。默认为 true（管道开启）。",
            params = listOf("enabled" to "true = 开启下载管道（默认），false = 拦截所有下载"),
            jsExample = "VDS.setDownloadEnabled(false);  // 拦截下载\nVDS.setDownloadEnabled(true);   // 恢复下载管道"
        ),
        ApiMethod(
            name = "isDownloadEnabled",
            signature = "VDS.isDownloadEnabled() → Boolean",
            description = "查询当前下载管道启用状态。true 表示管道开启，false 表示已拦截。",
            returnType = "Boolean：true = 开启，false = 已拦截",
            jsExample = "console.log(VDS.isDownloadEnabled() ? \"下载管道开启\" : \"下载管道已关闭\");"
        ),
        ApiMethod(
            name = "setDownloadPromptEnabled",
            signature = "VDS.setDownloadPromptEnabled(enabled)",
            description = "控制触发下载时是否显示确认对话框（Confirmation Dialog）。默认 true（显示确认框）。设为 false 后点击下载链接将直接进入静默下载（Silent Download）流程。",
            params = listOf("enabled" to "true = 下载前弹确认框（默认），false = 静默直接下载"),
            jsExample = "VDS.setDownloadPromptEnabled(false);  // 静默下载\nVDS.setDownloadPromptEnabled(true);   // 恢复确认框"
        ),
        ApiMethod(
            name = "isDownloadPromptEnabled",
            signature = "VDS.isDownloadPromptEnabled() → Boolean",
            description = "查询下载确认对话框的当前状态。true = 下载前弹框确认，false = 静默直接下载。",
            returnType = "Boolean：true = 弹框确认，false = 静默下载",
            jsExample = "console.log(VDS.isDownloadPromptEnabled() ? \"弹框确认\" : \"静默下载\");"
        ),
        ApiMethod(
            name = "setDownloadPromptInfo",
            signature = "VDS.setDownloadPromptInfo(title?, message?, extraInfo?)",
            description = "自定义下载确认弹窗的标题、提示语和额外信息区。弹窗会自动显示文件名和文件大小；文件名优先读取 Content-Disposition，其次读取 URL path 或 filename/file/name/download 查询参数，避免 APK 等链接被退化成 .bin。受保护资源模式启用“外链系统浏览器”时，普通远程链接会按外链策略处理；页面内的下载按钮可调用 VDS.downloadFile(...) 直接进入系统下载流程，四种打包/预览环境行为一致。extraInfo 会显示在文件信息卡片内，适合写来源、版本、校验提示、安装说明等业务信息。",
            params = listOf(
                "title" to "弹窗标题，空字符串表示保留当前标题，最长 80 字符",
                "message" to "正文提示语，空字符串表示保留当前提示语，最长 240 字符",
                "extraInfo" to "文件信息区附加文案，最长 500 字符"
            ),
            jsExample = """VDS.setDownloadPromptInfo(
    "确认下载安装包",
    "下载前请确认来源可信。",
    "版本：1.2.0\n来源：官方站点\n校验：下载完成后请核对 SHA-256"
);

// 示例：APK 链接会自动保留 .apk 后缀，避免保存成 .bin
var apkUrl = "https://yuju.99kpk.top:81/pan/935/LuaAppX%20Pro_1.1.6.apk";
var link = document.createElement("a");
link.href = apkUrl;
link.textContent = "下载 LuaAppX Pro 1.1.6";
document.body.appendChild(link);"""
        ),
        ApiMethod(
            name = "getDownloadPromptInfo",
            signature = "VDS.getDownloadPromptInfo() → JSON String",
            description = "读取当前下载确认弹窗配置，返回 title、message、extraInfo。适合页面初始化时判断是否已经设置过自定义提示。",
            returnType = "JSON：{title, message, extraInfo}",
            jsExample = "var promptInfo = JSON.parse(VDS.getDownloadPromptInfo());\nconsole.log(promptInfo.title, promptInfo.extraInfo);"
        ),
        ApiMethod(
            name = "downloadFile",
            signature = "VDS.downloadFile(url, fileName?, mimeType?) → JSON String",
            description = "显式提交系统下载任务，适合自定义下载按钮、确认弹窗后的下载动作，以及 DEX/SO 受保护模式中需要保持内置下载体验的场景。该接口绕过普通链接导航分支，但仍走 Android DownloadManager，不改变外链系统浏览器策略。",
            params = listOf(
                "url" to "下载地址，支持 http/https",
                "fileName" to "可选保存文件名；为空时从 URL、Content-Disposition 或 MIME 推断",
                "mimeType" to "可选 MIME；为空时使用 application/octet-stream"
            ),
            returnType = "JSON：{success, accepted?, downloadId?, fileName} 或 {success:false, error}",
            jsExample = """var result = JSON.parse(VDS.downloadFile(
    "https://yuju.99kpk.top:81/pan/935/LuaAppX%20Pro_1.1.6.apk",
    "LuaAppX Pro_1.1.6.apk",
    "application/vnd.android.package-archive"
));
if (!result.success) VDS.showToast(result.error);"""
        )
    )),

    ApiGroup("运行时能力探测", Icons.Filled.Search, listOf(
        ApiMethod(
            name = "getBridgeVersion",
            signature = "VDS.getBridgeVersion() → String",
            description = "读取 VDS Bridge 核心框架的 Semantic Version（语义化版本号）。可用于运行时特性检测（Feature Detection），实现版本分支兼容逻辑。",
            returnType = "版本号字符串，示例：\"2.5.0\"",
            jsExample = "var ver = VDS.getBridgeVersion();\nconsole.log(\"VDS Bridge Version:\", ver);"
        ),
        ApiMethod(
            name = "getBridgeHealth",
            signature = "VDS.getBridgeHealth() → JSON String",
            description = "读取 Bridge 运行时健康快照（Runtime Health Snapshot）。专业解释：返回当前宿主类型、Bridge 版本、命名空间、Shell 别名状态、可信来源判定、API 注册数量和权限请求通道状态，用于做容器能力协商与启动前自检。通俗理解：页面启动时先调用它，就能知道当前是在预览还是 APK、接口是否注入成功、权限申请通道是否可用。",
            returnType = "JSON：{success, version, host, namespace, shellAlias, trustedOrigin, apiCount, permissionRequester}",
            jsExample = "var health = JSON.parse(VDS.getBridgeHealth());\nconsole.log(health.host, health.version, health.apiCount);\nif (!health.permissionRequester) {\n    VDS.showToast(\"权限申请通道不可用\", \"long\");\n}"
        ),
        ApiMethod(
            name = "getRuntimeInfo",
            signature = "VDS.getRuntimeInfo() → JSON String",
            description = "返回当前宿主、Bridge 协议版本及已注册命名空间，适合页面启动时完成三端能力识别。",
            returnType = "JSON：{success, host, protocolVersion, namespaces}",
            jsExample = "var runtime = JSON.parse(VDS.getRuntimeInfo());\nconsole.log(runtime.host, runtime.namespaces);"
        ),
        ApiMethod(
            name = "validateJson",
            signature = "VDS.validateJson(value) → Boolean",
            description = "校验字符串是否为合法 JSON 值，支持对象、数组和 JSON 基本值。",
            params = listOf("value" to "待校验字符串"),
            returnType = "Boolean",
            jsExample = "console.log(VDS.validateJson('{\"ok\":true}'));"
        ),
        ApiMethod(
            name = "sha256Text",
            signature = "VDS.sha256Text(value) → String",
            description = "计算 UTF-8 文本的 SHA-256 十六进制摘要。",
            params = listOf("value" to "输入文本"),
            returnType = "64 位小写十六进制字符串",
            jsExample = "console.log(VDS.sha256Text('VDS'));"
        ),
        ApiMethod(
            name = "guessMimeType",
            signature = "VDS.guessMimeType(fileName) → String",
            description = "根据文件扩展名推断 Android 已知 MIME 类型。",
            params = listOf("fileName" to "文件名或路径"),
            returnType = "MIME 字符串，无法识别时为空",
            jsExample = "console.log(VDS.guessMimeType('index.html'));"
        ),
        ApiMethod(
            name = "listApis",
            signature = "VDS.listApis() → JSON String",
            description = "枚举当前 VDS Bridge 版本暴露的全部 API 端点名称，序列化为 JSON 数组返回。专业解释：这是 API Availability Guard 的基础能力，可配合 getBridgeHealth 做容器能力协商，避免页面在旧容器中调用缺失端点。通俗理解：调用前先看清单，清单里有再调用。",
            returnType = "JSON 数组字符串，每项为 API 端点名称",
            jsExample = "var apis = JSON.parse(VDS.listApis());\nconsole.log(\"Available APIs:\", apis.length);\n// 运行时探测指定 API 可用性\nif (apis.includes(\"runLua\")) {\n    console.log(\"Lua Runtime: available\");\n}"
        )
    )),

// ═══════════════════════════════════════════════════════════════════════════════
// 扩展接口 — 使用教程
// ═══════════════════════════════════════════════════════════════════════════════

    ApiGroup("扩展接口 · 快速上手", Icons.Filled.MenuBook, listOf(
        ApiMethod(
            name = "注册扩展 Bridge",
            signature = "webView.addJavascriptInterface(bridge, \"命名空间\")",
            description = """VDS 扩展接口由五个独立 Bridge 类组成，须在宿主 Activity/Fragment 中手动注册，每个 Bridge 对应独立的 JS 命名空间：

┌─────────────────────────────────┬───────────┬──────────────────┐
│ 类名                            │ JS 命名空间│ 功能域            │
├─────────────────────────────────┼───────────┼──────────────────┤
│ AndroidBridgeMedia              │ VDSMedia  │ 相机/相册/音频    │
│ AndroidBridgeNetwork            │ VDSNet    │ HTTP/网络检测     │
│ AndroidBridgeSensor             │ VDSSensor │ 传感器/GPS        │
│ AndroidBridgeSystem             │ VDSSys    │ 系统/电池/通知    │
│ AndroidBridgeUI                 │ VDSUI     │ 对话框/主题/颜色  │
└─────────────────────────────────┴───────────┴──────────────────┘

⚠ 安全机制：所有方法内部调用 isCallerTrusted()，仅允许来自 http://127.0.0.1 或 https://127.0.0.1 的页面调用。""",
            params = listOf(
                "bridge" to "对应 Bridge 类的实例",
                "命名空间" to "JS 中访问的全局对象名称（见上表）"
            ),
            jsExample = """// Kotlin 宿主代码（在 setupWebView() 中注册）
val mediaB   = AndroidBridgeMedia(this, webView, projectDir)
val netB     = AndroidBridgeNetwork(this, webView, projectDir)
val sensorB  = AndroidBridgeSensor(this, webView, projectDir)
val sysB     = AndroidBridgeSystem(this, webView, projectDir)
val uiB      = AndroidBridgeUI(this, webView, projectDir)

webView.addJavascriptInterface(mediaB,  "VDSMedia")
webView.addJavascriptInterface(netB,    "VDSNet")
webView.addJavascriptInterface(sensorB, "VDSSensor")
webView.addJavascriptInterface(sysB,    "VDSSys")
webView.addJavascriptInterface(uiB,     "VDSUI")

// WebViewClient 中同步 URL（安全校验必须）
webView.webViewClient = object : WebViewClient() {
    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        mediaB.onPageUrl(url); netB.onPageUrl(url)
        sensorB.onPageUrl(url); sysB.onPageUrl(url); uiB.onPageUrl(url)
    }
}"""
        ),
        ApiMethod(
            name = "回调约定",
            signature = "function callbackFn(jsonStr) { var r = JSON.parse(jsonStr); }",
            description = """所有扩展接口的回调均遵循统一 JSON 协议：

同步方法：直接返回 JSON 字符串，用 JSON.parse() 解析。
异步方法：立即返回 {success:true, async:true}，结果通过 callbackFn 回调传入。

通用错误结构：{ "success": false, "error": "错误描述" }
通用成功结构：{ "success": true, ...业务字段 }

回调函数的挂载方式：
• 直接在 window 上定义全局函数（如 window.onResult = function(j){...}）
• 或使用 function 声明语句（自动提升到 window）

注意：callbackFn 参数传入的是函数名字符串，不是函数引用本身。""",
            jsExample = """// ✅ 正确用法
function onBattery(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) {
        console.log("电量:", r.percent + "%");
        console.log("充电:", r.isCharging);
    } else {
        console.error("错误:", r.error);
    }
}
// 同步调用
var r = JSON.parse(VDSSys.getBatteryInfo());

// 异步调用（callbackFn 传函数名字符串）
VDSNet.httpGet("https://httpbin.org/get", "onHttpResult");
function onHttpResult(jsonStr) {
    var r = JSON.parse(jsonStr);
    console.log("HTTP状态:", r.status, "响应体长度:", r.body.length);
}"""
        ),
        ApiMethod(
            name = "生命周期管理",
            signature = "在 onDestroy() 中释放 Bridge 资源",
            description = """部分 Bridge 持有后台线程池或传感器监听器，必须在 Activity/Fragment 销毁时主动释放，否则会造成内存泄漏或传感器一直占用：

• AndroidBridgeNetwork.destroyNetworkBridge()  — 关闭网络线程池
• AndroidBridgeSensor.stopAllSensors()          — 注销所有传感器监听器

AndroidBridgeMedia / AndroidBridgeSystem / AndroidBridgeUI 无需手动释放。""",
            jsExample = """// Kotlin Activity onDestroy()
override fun onDestroy() {
    super.onDestroy()
    netBridge.destroyNetworkBridge()
    sensorBridge.stopAllSensors()
}

// JS 端也可主动停止传感器
VDSSensor.stopAccelerometer()
VDSSensor.stopGyroscope()"""
        )
    )),

// ═══════════════════════════════════════════════════════════════════════════════
// 扩展接口 — VDSMedia（媒体 / 相机 / 音频）
// ═══════════════════════════════════════════════════════════════════════════════

    ApiGroup("VDSMedia · 媒体 / 相机 / 音频", Icons.Filled.Videocam, listOf(
        ApiMethod(
            name = "takePhoto",
            signature = "VDSMedia.takePhoto(callbackFn?) → JSON String",
            description = "打开系统相机进行拍照。返回摄像头可用性状态；实际拍照结果需在宿主 Activity 的 onActivityResult() 中处理。",
            params = listOf("callbackFn" to "JS 回调函数名，参数为 {success, cameraAvailable, info}"),
            returnType = "JSON：{success, cameraAvailable, info}",
            jsExample = """VDSMedia.takePhoto("onPhotoResult");
function onPhotoResult(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success && r.cameraAvailable)
        VDS.showToast("相机已就绪，请在宿主处理拍照结果");
}"""
        ),
        ApiMethod(
            name = "pickImage",
            signature = "VDSMedia.pickImage(maxWidth?, maxHeight?, quality?, callbackFn?) → JSON String",
            description = "打开系统图库选择图片，返回参数配置信息；实际选���结果需在宿主 Activity 的 onActivityResult() 中处理。",
            params = listOf(
                "maxWidth" to "图片最大宽度（像素），0 = 不限制",
                "maxHeight" to "图片最大高度（像素），0 = 不限制",
                "quality" to "JPEG 压缩质量 1-100，默认 80",
                "callbackFn" to "JS 回调函数名"
            ),
            returnType = "JSON：{success, info, params:{maxWidth, maxHeight, quality}}",
            jsExample = "VDSMedia.pickImage(800, 600, 85, \"onImagePicked\");"
        ),
        ApiMethod(
            name = "imageFileToBase64",
            signature = "VDSMedia.imageFileToBase64(filePath, quality?) → JSON String",
            description = "将设备本地图片文件编码为 Base64 字符串，可直接用于 img.src 的 data URI。",
            params = listOf(
                "filePath" to "图片文件的绝对路径",
                "quality" to "JPEG 压缩质量 1-100，默认 80"
            ),
            returnType = "JSON：{success, base64, width, height, size, mimeType}",
            jsExample = """var r = JSON.parse(VDSMedia.imageFileToBase64("/sdcard/photo.jpg", 75));
if (r.success) {
    document.getElementById("img").src = "data:" + r.mimeType + ";base64," + r.base64;
    console.log("尺寸:", r.width + "x" + r.height, "大小:", r.size);
}"""
        ),
        ApiMethod(
            name = "saveImageToGallery",
            signature = "VDSMedia.saveImageToGallery(base64, fileName?, callbackFn?) → JSON String",
            description = "将 Base64 编码的图片数据保存到系统相册（Android Q+ 自动使用 MediaStore）。",
            params = listOf(
                "base64" to "图片 Base64 字符串（不含 data:image/... 前缀）",
                "fileName" to "保存的文件名（不含扩展名），默认 \"vds_image\"",
                "callbackFn" to "JS 回调，参数为 {success, uri}"
            ),
            returnType = "JSON：{success, uri}",
            jsExample = """VDSMedia.saveImageToGallery(base64Str, "screenshot", "onSaved");
function onSaved(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) VDS.showToast("已保存到相册: " + r.uri);
}"""
        ),
        ApiMethod(
            name = "getImageInfo",
            signature = "VDSMedia.getImageInfo(filePath) → JSON String",
            description = "获取本地图片文件的尺寸、大小、格式等元数据，不加载完整像素数据，速度较快。",
            params = listOf("filePath" to "图片文件绝对路径"),
            returnType = "JSON：{success, width, height, size, mimeType, fileName}",
            jsExample = """var meta = JSON.parse(VDSMedia.getImageInfo("/sdcard/photo.jpg"));
console.log(meta.width + "x" + meta.height, meta.mimeType, meta.size + " bytes");"""
        ),
        ApiMethod(
            name = "getVolumeInfo",
            signature = "VDSMedia.getVolumeInfo() → JSON String",
            description = "获取系统各类音量（媒体/铃声/通知/闹钟）的当前值和最大值，以及当前响铃模式。",
            returnType = "JSON：{mediaVolume, mediaMax, ringerVolume, ringerMax, notificationVolume, notificationMax, alarmVolume, alarmMax, ringerMode}",
            jsExample = """var vol = JSON.parse(VDSMedia.getVolumeInfo());
console.log("媒体音量:", vol.mediaVolume + "/" + vol.mediaMax);
console.log("响铃模式:", vol.ringerMode);  // "normal"/"vibrate"/"silent""""
        ),
        ApiMethod(
            name = "setMediaVolume",
            signature = "VDSMedia.setMediaVolume(volume) → JSON String",
            description = "设置媒体音量（需要 MODIFY_AUDIO_SETTINGS 权限）。超出范围时自动截断到 [0, max]。",
            params = listOf("volume" to "目标音量值（0 ~ mediaMax）"),
            returnType = "JSON：{success, currentVolume, max}",
            jsExample = "var r = JSON.parse(VDSMedia.setMediaVolume(8));\nconsole.log(\"当前音量:\", r.currentVolume, \"/\", r.max);"
        ),
        ApiMethod(
            name = "playSystemSound",
            signature = "VDSMedia.playSystemSound(type?) → JSON String",
            description = "播放系统内置提示音（通知音/铃声/闹钟音），使用设备当前的默认铃声设置。",
            params = listOf("type" to "\"notification\"（默认）/ \"ringtone\" / \"alarm\""),
            returnType = "JSON：{success, type}",
            jsExample = "VDSMedia.playSystemSound(\"notification\");\nVDSMedia.playSystemSound(\"alarm\");"
        ),
        ApiMethod(
            name = "playAudioFile",
            signature = "VDSMedia.playAudioFile(filePath, callbackFn?) → JSON String",
            description = "异步播放本地音频文件（支持 MP3/OGG/WAV 等 Android 原生支持的格式）。播放立即开始，方法立即返回。",
            params = listOf(
                "filePath" to "音频文件绝对路径",
                "callbackFn" to "播放完成后的 JS 回调，参数为 {success, completed}"
            ),
            returnType = "JSON：{success, duration, filePath}",
            jsExample = """VDSMedia.playAudioFile("/sdcard/music/song.mp3", "onPlayDone");
function onPlayDone(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.completed) VDS.showToast("播放完成");
}"""
        ),
        ApiMethod(
            name = "getGalleryImages",
            signature = "VDSMedia.getGalleryImages(limit?, offset?) → JSON String",
            description = "扫描设备外部存储中的图片列表，支持分页。按添加日期倒序排列。",
            params = listOf(
                "limit" to "最大返回数量，默认 20",
                "offset" to "分页偏移量，默认 0"
            ),
            returnType = "JSON：{success, total, limit, offset, items:[{id,name,path,size,dateAdded}]}",
            jsExample = """var r = JSON.parse(VDSMedia.getGalleryImages(10, 0));
console.log("共", r.total, "张图片，本页", r.items.length, "张");
r.items.forEach(function(img) {
    console.log(img.name, img.path);
});"""
        ),
        ApiMethod(
            name = "listMediaApis",
            signature = "VDSMedia.listMediaApis() → JSON Array String",
            description = "枚举 VDSMedia 当前暴露的所有方法名，用于运行时能力探测。",
            returnType = "JSON 数组字符串",
            jsExample = "var apis = JSON.parse(VDSMedia.listMediaApis());\nconsole.log(\"Media APIs:\", apis);"
        )
    )),

// ═══════════════════════════════════════════════════════════════════════════════
// 扩展接口 — VDSNet（HTTP / 网络检测）
// ═══════════════════════════════════════════════════════════════════════════════

    ApiGroup("VDSNet · HTTP / 网络检测", Icons.Filled.Public, listOf(
        ApiMethod(
            name = "httpGet",
            signature = "VDSNet.httpGet(urlStr, callbackFn?, timeoutMs?) → JSON String",
            description = "异步发送 HTTP GET 请求。立即返回 {success:true, async:true}，响应结果通过 callbackFn 传回。请求在独立线程池中执行，不阻塞 JS 主线程。",
            params = listOf(
                "urlStr" to "请求 URL（需包含 scheme）",
                "callbackFn" to "JS 回调函数名，参数为 {success, status, body, headers}",
                "timeoutMs" to "超时毫秒，默认 15000"
            ),
            returnType = "立即返回 {async:true}；结果通过 callbackFn 异步传回",
            jsExample = """VDSNet.httpGet("https://httpbin.org/get", "onGet");
function onGet(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("状态:", r.status, "Body长度:", r.body.length);
    else console.error("请求失败:", r.error);
}"""
        ),
        ApiMethod(
            name = "httpPost",
            signature = "VDSNet.httpPost(urlStr, body, contentType?, callbackFn?, timeoutMs?) → JSON String",
            description = "异步发送 HTTP POST 请求。",
            params = listOf(
                "urlStr" to "请求 URL",
                "body" to "请求体字符串",
                "contentType" to "Content-Type，默认 \"application/json\"",
                "callbackFn" to "JS 回调函数名",
                "timeoutMs" to "超时毫秒，默认 15000"
            ),
            returnType = "立即返回 {async:true}；结果通过 callbackFn 异步传回",
            jsExample = """VDSNet.httpPost(
    "https://httpbin.org/post",
    JSON.stringify({key: "value", count: 42}),
    "application/json",
    "onPost"
);
function onPost(jsonStr) {
    var r = JSON.parse(jsonStr);
    console.log("POST 响应状态:", r.status);
}"""
        ),
        ApiMethod(
            name = "httpRequest",
            signature = "VDSNet.httpRequest(urlStr, method?, body?, headersJson?, callbackFn?, timeoutMs?) → JSON String",
            description = "发送带自定义 Headers 的 HTTP 请求（GET/POST/PUT/DELETE/PATCH/HEAD/OPTIONS）。适合需要携带 Authorization 等自定义请求头的场景。",
            params = listOf(
                "urlStr" to "请求 URL",
                "method" to "HTTP 方法，默认 \"GET\"",
                "body" to "请求体（GET/DELETE 传空字符串 \"\"）",
                "headersJson" to "自定义请求头 JSON 对象字符串",
                "callbackFn" to "JS 回调函数名",
                "timeoutMs" to "超时毫秒，默认 15000"
            ),
            returnType = "立即返回 {async:true}；结果通过 callbackFn 异步传回",
            jsExample = """VDSNet.httpRequest(
    "https://api.example.com/v1/users",
    "GET", "",
    JSON.stringify({"Authorization": "Bearer token123", "Accept": "application/json"}),
    "onUsers"
);
function onUsers(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("用户列表:", r.body);
}"""
        ),
        ApiMethod(
            name = "downloadFile",
            signature = "VDSNet.downloadFile(urlStr, savePath, callbackFn?, timeoutMs?) → JSON String",
            description = "异步下载文件到设备本地指定路径。下载超时默认 60 秒（比普通请求更长）。目标目录不存在时自动创建。",
            params = listOf(
                "urlStr" to "文件下载 URL",
                "savePath" to "保存到设备的绝对路径",
                "callbackFn" to "下载完成 JS 回调，参数为 {success, filePath, size}",
                "timeoutMs" to "超时毫秒，默认 60000"
            ),
            returnType = "立即返回 {async:true}；结果通过 callbackFn 异步传回",
            jsExample = """VDSNet.downloadFile(
    "https://example.com/data.json",
    context + "/files/data.json",
    "onDownload"
);
function onDownload(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) VDS.showToast("下载完成，大小: " + r.size + " bytes");
}"""
        ),
        ApiMethod(
            name = "ping",
            signature = "VDSNet.ping(host, port?, timeoutMs?) → JSON String",
            description = "测试到指定主机+端口的 TCP 连通性（同步）。返回是否可达及延迟毫秒数。建议使用小超时（≤3s）。",
            params = listOf(
                "host" to "主机名或 IP 地址",
                "port" to "端口号，默认 80",
                "timeoutMs" to "超时毫秒，默认 3000"
            ),
            returnType = "JSON：{success, host, port, reachable, latencyMs}",
            jsExample = """var r = JSON.parse(VDSNet.ping("8.8.8.8", 53, 3000));
console.log("连通:", r.reachable, "延迟:", r.latencyMs + "ms");

var r2 = JSON.parse(VDSNet.ping("www.baidu.com", 443, 5000));
console.log("百度HTTPS:", r2.reachable);"""
        ),
        ApiMethod(
            name = "getDetailedNetworkInfo",
            signature = "VDSNet.getDetailedNetworkInfo() → JSON String",
            description = "获取当前网络连通性的详细信息，包括连接类型（WiFi/移动数据/以太网/VPN）、网络是否可用、带宽估算等。",
            returnType = "JSON：{success, connected, type, wifi, cellular, ethernet, vpn, internet, validated, downstreamBandwidthKbps?, upstreamBandwidthKbps?}",
            jsExample = """var net = JSON.parse(VDSNet.getDetailedNetworkInfo());
if (!net.connected) {
    VDS.showToast("无网络连接");
} else {
    console.log("网络类型:", net.type);       // "wifi" / "cellular" / "ethernet"
    console.log("下行带宽:", net.downstreamBandwidthKbps, "Kbps");
}"""
        ),
        ApiMethod(
            name = "resolveDns",
            signature = "VDSNet.resolveDns(hostname, callbackFn?) → JSON String",
            description = "异步解析域名对应的 IP 地址（支持多 IP 返回）。",
            params = listOf(
                "hostname" to "要解析的域名",
                "callbackFn" to "JS 回调，参数为 {success, hostname, addresses:[]}"
            ),
            returnType = "立即返回 {async:true}；结果通过 callbackFn 异步传回",
            jsExample = """VDSNet.resolveDns("www.baidu.com", "onDns");
function onDns(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log(r.hostname, "→", r.addresses.join(", "));
}"""
        ),
        ApiMethod(
            name = "listNetworkApis",
            signature = "VDSNet.listNetworkApis() → JSON Array String",
            description = "枚举 VDSNet 当前暴露的所有方法名，用于运行时能力探测。",
            returnType = "JSON 数组字符串",
            jsExample = "var apis = JSON.parse(VDSNet.listNetworkApis());\nconsole.log(\"Network APIs:\", apis);"
        )
    )),

// ═══════════════════════════════════════════════════════════════════════════════
// 扩展接口 — VDSSensor（传感器 / GPS）
// ═══════════════════════════════════════════════════════════════════════════════

    ApiGroup("VDSSensor · 传感器 / GPS", Icons.Filled.GpsFixed, listOf(
        ApiMethod(
            name = "getSensorList",
            signature = "VDSSensor.getSensorList() → JSON String",
            description = "枚举设备上所有可用的硬件传感器，返回名称、类型、厂商、量程、功耗等详细元数据。",
            returnType = "JSON：{success, count, sensors:[{name,type,vendor,version,maxRange,resolution,power,minDelay}]}",
            jsExample = """var s = JSON.parse(VDSSensor.getSensorList());
console.log("传感器总数:", s.count);
s.sensors.forEach(function(sensor) {
    console.log(sensor.name, "类型:", sensor.type);
});"""
        ),
        ApiMethod(
            name = "hasSensor",
            signature = "VDSSensor.hasSensor(sensorType) → JSON String",
            description = "检查设备是否支持指定类型的传感器。常用类型：1=加速度计, 2=磁场, 4=陀螺仪, 5=光线, 8=距离。",
            params = listOf("sensorType" to "传感器类型常量（Android Sensor.TYPE_XXX）"),
            returnType = "JSON：{success, available, sensorName, sensorType}",
            jsExample = """var accel = JSON.parse(VDSSensor.hasSensor(1));
console.log("加速度计:", accel.available ? "支持" : "不支持", accel.sensorName);
var gyro = JSON.parse(VDSSensor.hasSensor(4));
console.log("陀螺仪:", gyro.available ? accel.sensorName : "不支持");"""
        ),
        ApiMethod(
            name = "startAccelerometer",
            signature = "VDSSensor.startAccelerometer(callbackFn, intervalMs?) → JSON String",
            description = "开始持续监听加速度计。数据变化时触发 JS 回调，返回三轴加速度值（单位 m/s²）。调用 stopAccelerometer() 停止监听，在 onDestroy() 中调用 stopAllSensors() 释放资源。",
            params = listOf(
                "callbackFn" to "JS 回调函数名，参数为 {x, y, z, accuracy, timestamp}",
                "intervalMs" to "采样间隔毫秒（近似），默认 100"
            ),
            returnType = "JSON：{success}",
            jsExample = """VDSSensor.startAccelerometer("onAccel", 100);
function onAccel(jsonStr) {
    var d = JSON.parse(jsonStr);
    document.getElementById("ax").textContent = d.x.toFixed(3);
    document.getElementById("ay").textContent = d.y.toFixed(3);
    document.getElementById("az").textContent = d.z.toFixed(3);
}
// 停止监听
// VDSSensor.stopAccelerometer();"""
        ),
        ApiMethod(
            name = "stopAccelerometer",
            signature = "VDSSensor.stopAccelerometer() → Boolean",
            description = "停止加速度计监听，释放传感器资源。返回 true 表示成功停止（曾有监听器），false 表示当前未在监听。",
            returnType = "Boolean：true = 停止成功，false = 无活跃监听器",
            jsExample = "var stopped = VDSSensor.stopAccelerometer();\nconsole.log(\"已停止加速度计:\", stopped);"
        ),
        ApiMethod(
            name = "startGyroscope",
            signature = "VDSSensor.startGyroscope(callbackFn, intervalMs?) → JSON String",
            description = "开始持续监听陀螺仪（角速度）。回调数据为三轴角速度（单位 rad/s）。",
            params = listOf(
                "callbackFn" to "JS 回调，参数为 {x, y, z, timestamp}（单位 rad/s）",
                "intervalMs" to "采样间隔毫秒，默认 100"
            ),
            returnType = "JSON：{success}",
            jsExample = """VDSSensor.startGyroscope("onGyro", 50);
function onGyro(jsonStr) {
    var d = JSON.parse(jsonStr);
    console.log("角速度 x=" + d.x.toFixed(4) + " y=" + d.y.toFixed(4));
}"""
        ),
        ApiMethod(
            name = "stopGyroscope",
            signature = "VDSSensor.stopGyroscope() → Boolean",
            description = "停止陀螺仪监听，释放传感器资源。",
            returnType = "Boolean：true = 停止成功，false = 无活跃监听器",
            jsExample = "VDSSensor.stopGyroscope();"
        ),
        ApiMethod(
            name = "getLightLevel",
            signature = "VDSSensor.getLightLevel(callbackFn) → JSON String",
            description = "读取一次当前环境光强度（单位：lux），读取完成后自动停止监听，不持续占用传感器。",
            params = listOf("callbackFn" to "JS 回调，参数为 {success, lux, accuracy}"),
            returnType = "JSON：{success}",
            jsExample = """VDSSensor.getLightLevel("onLight");
function onLight(jsonStr) {
    var d = JSON.parse(jsonStr);
    console.log("环境光:", d.lux, "lux");
    if (d.lux < 10) VDS.showToast("环境较暗");
    else if (d.lux > 10000) VDS.showToast("光线很强");
}"""
        ),
        ApiMethod(
            name = "getProximity",
            signature = "VDSSensor.getProximity(callbackFn) → JSON String",
            description = "读取一次距离传感器数值（通常用于检测手机是否贴近耳朵），读取完成后自动停止。",
            params = listOf("callbackFn" to "JS 回调，参数为 {success, distance, near, maxRange}"),
            returnType = "JSON：{success}",
            jsExample = """VDSSensor.getProximity("onProx");
function onProx(jsonStr) {
    var d = JSON.parse(jsonStr);
    console.log("距离:", d.distance, "cm", "贴近:", d.near);
}"""
        ),
        ApiMethod(
            name = "getLastKnownLocation",
            signature = "VDSSensor.getLastKnownLocation() → JSON String",
            description = "获取设备最后缓存的地理位置（GPS/网络定位）。不主动发起定位请求，速度快但可能不是实时坐标。需要 ACCESS_FINE_LOCATION 权限。",
            returnType = "JSON：{success, latitude, longitude, accuracy, altitude, speed, bearing, provider, time}",
            jsExample = """var loc = JSON.parse(VDSSensor.getLastKnownLocation());
if (loc.success) {
    console.log("纬度:", loc.latitude, "经度:", loc.longitude);
    console.log("精度:", loc.accuracy, "m", "来源:", loc.provider);
} else {
    console.error("定位失败:", loc.error);
}"""
        ),
        ApiMethod(
            name = "getLocationStatus",
            signature = "VDSSensor.getLocationStatus() → JSON String",
            description = "检查设备的 GPS 定位服务和网络定位是否已启用，不需要定位权限。",
            returnType = "JSON：{success, gpsEnabled, networkEnabled, anyEnabled}",
            jsExample = """var s = JSON.parse(VDSSensor.getLocationStatus());
if (!s.anyEnabled) {
    VDS.showToast("请开启定位服务");
    VDSSys.openSystemSettings("location");
}"""
        ),
        ApiMethod(
            name = "calcDistance",
            signature = "VDSSensor.calcDistance(lat1, lon1, lat2, lon2) → JSON String",
            description = "计算两个地理坐标之间的球面距离（Haversine 公式），返回米和千米两种单位。不需要网络，纯本地计算。",
            params = listOf(
                "lat1/lon1" to "起点纬度/经度",
                "lat2/lon2" to "终点纬度/经度"
            ),
            returnType = "JSON：{success, distanceMeters, distanceKm}",
            jsExample = """// 计算北京→上海的距离
var r = JSON.parse(VDSSensor.calcDistance(39.9042, 116.4074, 31.2304, 121.4737));
console.log("北京→上海:", r.distanceKm.toFixed(1), "km");
// 输出约 1067.4 km"""
        ),
        ApiMethod(
            name = "listSensorApis",
            signature = "VDSSensor.listSensorApis() → JSON Array String",
            description = "枚举 VDSSensor 当前暴露的所有方法名，用于运行时能力探测。",
            returnType = "JSON 数组字符串",
            jsExample = "var apis = JSON.parse(VDSSensor.listSensorApis());\nconsole.log(\"Sensor APIs:\", apis);"
        )
    )),

// ═══════════════════════════════════════════════════════════════════════════════
// 扩展接口 — VDSSys（系统 / 电池 / 存储 / 通知）
// ═══════════════════════════════════════════════════════════════════════════════

    ApiGroup("VDSSys · 系统 / 电池 / 通知", Icons.Filled.BatteryFull, listOf(
        ApiMethod(
            name = "getBatteryInfo",
            signature = "VDSSys.getBatteryInfo() → JSON String",
            description = "获取完整的电池状态信息，包括电量百分比、充电状态、电池健康、充电方式、电压、温度和电池技术。",
            returnType = "JSON：{success, level, scale, percent, isCharging, isFull, isLow, status, health, plugged, voltageMv, temperatureC, technology}",
            jsExample = """var b = JSON.parse(VDSSys.getBatteryInfo());
console.log("电量:", b.percent + "%");
console.log("充电:", b.isCharging ? b.plugged : "未充电");
console.log("健康:", b.health, "温度:", b.temperatureC + "°C");
if (b.isLow) VDS.showToast("⚠️ 电量低于15%，请充电");"""
        ),
        ApiMethod(
            name = "getScreenState",
            signature = "VDSSys.getScreenState() → JSON String",
            description = "检查屏幕是否处于交互（亮屏）状态。",
            returnType = "JSON：{success, interactive, screenOn}",
            jsExample = "var r = JSON.parse(VDSSys.getScreenState());\nconsole.log(\"屏幕状态:\", r.screenOn ? \"亮屏\" : \"息屏\");"
        ),
        ApiMethod(
            name = "getStorageInfo",
            signature = "VDSSys.getStorageInfo() → JSON String",
            description = "获取内部存储和外部存储（如 SD 卡）的使用情况，包含总量、剩余、已用和使用百分比。",
            returnType = "JSON：{success, internal:{totalMB,freeMB,usedMB,usedPercent}, external:{...}}",
            jsExample = """var s = JSON.parse(VDSSys.getStorageInfo());
var i = s.internal;
console.log("内存: " + i.freeMB + "MB 剩余 / " + i.totalMB + "MB");
console.log("使用率:", i.usedPercent + "%");"""
        ),
        ApiMethod(
            name = "getMemoryInfo",
            signature = "VDSSys.getMemoryInfo() → JSON String",
            description = "获取 JVM 堆内存和系统 RAM 的实时使用情况。",
            returnType = "JSON：{success, heapTotalMB, heapFreeMB, heapUsedMB, heapMaxMB, ramTotalMB, ramAvailMB, ramUsedMB, lowMemory}",
            jsExample = """var mem = JSON.parse(VDSSys.getMemoryInfo());
console.log("堆内存:", mem.heapUsedMB + "/" + mem.heapMaxMB + " MB");
console.log("系统RAM:", mem.ramAvailMB + "MB 可用");
if (mem.lowMemory) VDS.showToast("⚠️ 系统内存不足");"""
        ),
        ApiMethod(
            name = "checkPermission",
            signature = "VDSSys.checkPermission(permission) → JSON String",
            description = "检查应用是否已获得指定 Android 权限。",
            params = listOf("permission" to "权限全名（如 \"android.permission.CAMERA\"）"),
            returnType = "JSON：{success, permission, granted}",
            jsExample = """var perms = [
    "android.permission.CAMERA",
    "android.permission.ACCESS_FINE_LOCATION",
    "android.permission.READ_EXTERNAL_STORAGE"
];
perms.forEach(function(p) {
    var r = JSON.parse(VDSSys.checkPermission(p));
    console.log(p.split(".").pop() + ":", r.granted ? "✅" : "❌");
});"""
        ),
        ApiMethod(
            name = "checkPermissions",
            signature = "VDSSys.checkPermissions(permissionsJson) → JSON String",
            description = "批量检查多个权限状态，一次调用获取所有结果，比逐个调用 checkPermission 更高效。",
            params = listOf("permissionsJson" to "权限名称 JSON 数组字符串"),
            returnType = "JSON：{success, results:[{permission, granted}]}",
            jsExample = """var r = JSON.parse(VDSSys.checkPermissions(
    JSON.stringify(["android.permission.CAMERA","android.permission.ACCESS_FINE_LOCATION"])
));
r.results.forEach(function(item) {
    console.log(item.permission, ":", item.granted ? "已授予" : "未授予");
});"""
        ),
        ApiMethod(
            name = "openAppPermissionSettings",
            signature = "VDSSys.openAppPermissionSettings()",
            description = "跳转到本应用的系统权限设置页面，引导用户手动授予权限。",
            jsExample = "VDSSys.openAppPermissionSettings();"
        ),
        ApiMethod(
            name = "sendNotification",
            signature = "VDSSys.sendNotification(title, content, channelId?, notifId?, channelName?) → JSON String",
            description = "发送本地系统通知。Android 8.0+ 需要 Notification Channel（首次使用时自动创建）。相同 notifId 的通知会覆盖旧通知。",
            params = listOf(
                "title" to "通知标题",
                "content" to "通知内容文本",
                "channelId" to "通知渠道 ID，默认 \"vds_default\"",
                "notifId" to "通知 ID，默认 1001（相同 ID 覆盖）",
                "channelName" to "渠道显示名称，默认与 channelId 相同"
            ),
            returnType = "JSON：{success, notifId}",
            jsExample = """// 发送基础通知
VDSSys.sendNotification("提醒", "您有新消息！");

// 自定义渠道和 ID
VDSSys.sendNotification("下载完成", "文件已保存到 /sdcard/", "download_ch", 2001, "下载通知");"""
        ),
        ApiMethod(
            name = "cancelNotification",
            signature = "VDSSys.cancelNotification(notifId) → JSON String",
            description = "取消指定 ID 的通知。",
            params = listOf("notifId" to "要取消的通知 ID"),
            returnType = "JSON：{success, notifId}",
            jsExample = "VDSSys.cancelNotification(1001);"
        ),
        ApiMethod(
            name = "cancelAllNotifications",
            signature = "VDSSys.cancelAllNotifications() → JSON String",
            description = "取消本应用发出的所有通知。",
            returnType = "JSON：{success}",
            jsExample = "VDSSys.cancelAllNotifications();"
        ),
        ApiMethod(
            name = "areNotificationsEnabled",
            signature = "VDSSys.areNotificationsEnabled() → JSON String",
            description = "检查用户是否允许本应用发送通知（Android 13+ 需要 POST_NOTIFICATIONS 权限）。",
            returnType = "JSON：{success, enabled}",
            jsExample = """var r = JSON.parse(VDSSys.areNotificationsEnabled());
if (!r.enabled) {
    VDS.showToast("请在设置中开启通知权限");
    VDSSys.openAppPermissionSettings();
}"""
        ),
        ApiMethod(
            name = "getScreenBrightness",
            signature = "VDSSys.getScreenBrightness() → JSON String",
            description = "获取当前屏幕亮度（0-255）和是否开启自动亮度。",
            returnType = "JSON：{success, brightness, brightnessPercent, autoBrightness}",
            jsExample = """var r = JSON.parse(VDSSys.getScreenBrightness());
console.log("亮度:", r.brightnessPercent + "%", r.autoBrightness ? "(自动)" : "(手动)");"""
        ),
        ApiMethod(
            name = "getSystemInfo",
            signature = "VDSSys.getSystemInfo() → JSON String",
            description = "获取 Android 系统版本、设备型号、厂商、CPU 架构等硬件和系统信息。",
            returnType = "JSON：{success, androidVersion, sdkInt, securityPatch, kernelVersion, buildNumber, manufacturer, brand, model, hardware, cpuAbi, cpuAbis[]}",
            jsExample = """var sys = JSON.parse(VDSSys.getSystemInfo());
console.log("设备:", sys.manufacturer, sys.model);
console.log("Android:", sys.androidVersion, "(API " + sys.sdkInt + ")");
console.log("安全补丁:", sys.securityPatch);
console.log("CPU架构:", sys.cpuAbi);"""
        ),
        ApiMethod(
            name = "openSystemSettings",
            signature = "VDSSys.openSystemSettings(settingsAction?) → JSON String",
            description = "跳转到指定的系统设置页面。支持的 action 值：\"wifi\" / \"bluetooth\" / \"location\" / \"display\" / \"sound\" / \"application\" / \"developer\" / \"accessibility\" / \"date\" / \"language\" / \"network\" / \"battery\"。",
            params = listOf("settingsAction" to "设置页面标识，默认跳转到主设置页"),
            returnType = "JSON：{success, action}",
            jsExample = """VDSSys.openSystemSettings("wifi");         // WiFi 设置
VDSSys.openSystemSettings("location");     // 位置设置
VDSSys.openSystemSettings("developer");    // 开发者选项"""
        ),
        ApiMethod(
            name = "listSystemApis",
            signature = "VDSSys.listSystemApis() → JSON Array String",
            description = "枚举 VDSSys 当前暴露的所有方法名，用于运行时能力探测。",
            returnType = "JSON 数组字符串",
            jsExample = "var apis = JSON.parse(VDSSys.listSystemApis());\nconsole.log(\"System APIs:\", apis);"
        )
    )),

// ═══════════════════════════════════════════════════════════════════════════════
// 扩展接口 — VDSUI（对话框 / 主题 / 颜色）
// ═══════════════════════════════════════════════════════════════════════════════

    ApiGroup("VDSUI · 对话框 / 主题 / 颜色", Icons.Filled.Palette, listOf(
        ApiMethod(
            name = "showDatePicker",
            signature = "VDSUI.showDatePicker(callbackFn, defaultDate?) → JSON String",
            description = "显示系统原生日期选择器。用户选择后通过 callbackFn 回调，month 字段从 1 开始（1=一月）。",
            params = listOf(
                "callbackFn" to "JS 回调，参数为 {year, month, day, dateStr}",
                "defaultDate" to "默认日期字符串 \"YYYY-MM-DD\"，留空使用今天"
            ),
            returnType = "JSON：{success}",
            jsExample = """VDSUI.showDatePicker("onDate", "2025-01-01");
function onDate(jsonStr) {
    var d = JSON.parse(jsonStr);
    console.log("选中日期:", d.dateStr);   // "2025-06-15"
    console.log("年/月/日:", d.year, d.month, d.day);
    document.getElementById("dateInput").value = d.dateStr;
}"""
        ),
        ApiMethod(
            name = "showTimePicker",
            signature = "VDSUI.showTimePicker(callbackFn, is24Hour?, defaultTime?) → JSON String",
            description = "显示系统原生时间选择器（24小时制或12小时制）。",
            params = listOf(
                "callbackFn" to "JS 回调，参数为 {hour, minute, timeStr}（24小时制）",
                "is24Hour" to "是否使用24小时制，默认 true",
                "defaultTime" to "默认时间 \"HH:MM\"，留空用当前时间"
            ),
            returnType = "JSON：{success}",
            jsExample = """VDSUI.showTimePicker("onTime", true, "09:30");
function onTime(jsonStr) {
    var d = JSON.parse(jsonStr);
    console.log("选中时间:", d.timeStr);   // "09:30"
    console.log("时/分:", d.hour, d.minute);
}"""
        ),
        ApiMethod(
            name = "showSingleChoiceDialog",
            signature = "VDSUI.showSingleChoiceDialog(title, itemsJson, checkedIndex?, callbackFn) → JSON String",
            description = "显示单选列表对话框（RadioButton 列表）。用户选择并点击确定后触发回调；点击取消触发 {canceled:true}。",
            params = listOf(
                "title" to "对话框标题",
                "itemsJson" to "选项 JSON 数组字符串",
                "checkedIndex" to "默认选中项索引，-1 表示无默认",
                "callbackFn" to "JS 回调，参数为 {canceled, index, item}"
            ),
            returnType = "JSON：{success}",
            jsExample = """VDSUI.showSingleChoiceDialog(
    "选择主题颜色",
    JSON.stringify(["蓝色主题", "暗黑主题", "绿色主题"]),
    0,
    "onColorChoice"
);
function onColorChoice(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (!r.canceled) console.log("选择了:", r.item, "索引:", r.index);
    else VDS.showToast("已取消");
}"""
        ),
        ApiMethod(
            name = "showMultiChoiceDialog",
            signature = "VDSUI.showMultiChoiceDialog(title, itemsJson, checkedJson?, callbackFn) → JSON String",
            description = "显示多选列表对话框（Checkbox 列表）。用户可勾选多个选项，确定后回调返回所有勾选项的索引和文本。",
            params = listOf(
                "title" to "对话框标题",
                "itemsJson" to "选项 JSON 数组字符串",
                "checkedJson" to "初始勾选状态 JSON 布尔数组，如 \"[true,false,true]\"",
                "callbackFn" to "JS 回调，参数为 {canceled, checkedIndexes:[], checkedItems:[]}"
            ),
            returnType = "JSON：{success}",
            jsExample = """VDSUI.showMultiChoiceDialog(
    "请求权限",
    JSON.stringify(["相机权限", "位置权限", "存储权限", "通知权限"]),
    JSON.stringify([false, false, false, false]),
    "onPermChoice"
);
function onPermChoice(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (!r.canceled) {
        console.log("勾选项:", r.checkedItems.join("、"));
    }
}"""
        ),
        ApiMethod(
            name = "showProgressDialog",
            signature = "VDSUI.showProgressDialog(title, message) → JSON String",
            description = "显示一个不可取消的加载进度对话框（Loading Spinner）。必须调用 dismissProgressDialog() 关闭，否则会一直显示。",
            params = listOf(
                "title" to "对话框标题",
                "message" to "提示文本"
            ),
            returnType = "JSON：{success, dialogId}（dialogId 用于后续关闭）",
            jsExample = """var r = JSON.parse(VDSUI.showProgressDialog("处理中", "正在上传文件，请稍候..."));
var dialogId = r.dialogId;

// 模拟操作完成后关闭（实际应在回调中关闭）
setTimeout(function() {
    VDSUI.dismissProgressDialog(dialogId);
    VDS.showToast("上传完成！");
}, 3000);"""
        ),
        ApiMethod(
            name = "dismissProgressDialog",
            signature = "VDSUI.dismissProgressDialog(dialogId) → JSON String",
            description = "关闭由 showProgressDialog 创建的加载对话框。",
            params = listOf("dialogId" to "showProgressDialog 返回的 dialogId"),
            returnType = "JSON：{success, found}",
            jsExample = "VDSUI.dismissProgressDialog(dialogId);"
        ),
        ApiMethod(
            name = "getThemeInfo",
            signature = "VDSUI.getThemeInfo() → JSON String",
            description = "获取系统当前主题（深色/浅色模式）、语言区域、布局方向、字体缩放和屏幕密度等信息，用于实现主题自适应 UI。",
            returnType = "JSON：{success, isDarkMode, uiMode, systemMode, appMode, effectiveMode, locale, language, country, layoutDirection, fontScale, screenWidthDp, screenHeightDp}",
            jsExample = """var t = JSON.parse(VDSUI.getThemeInfo());
if (t.isDarkMode) {
    document.body.classList.add("dark-theme");
    document.documentElement.style.setProperty("--bg", "#1a1a2e");
} else {
    document.body.classList.add("light-theme");
}
console.log("语言:", t.language, "方向:", t.layoutDirection);"""
        ),
        ApiMethod(
            name = "parseColor",
            signature = "VDSUI.parseColor(colorStr) → JSON String",
            description = "解析颜色字符串为 RGBA 分量。支持 \"#RGB\" / \"#RRGGBB\" / \"#AARRGGBB\" / \"red\" / \"blue\" 等 Android 命名颜色。",
            params = listOf("colorStr" to "颜色字符串"),
            returnType = "JSON：{success, r, g, b, a, argb, hex, hexFull}",
            jsExample = """var c = JSON.parse(VDSUI.parseColor("#FF5733"));
console.log("R:", c.r, "G:", c.g, "B:", c.b, "A:", c.a);
console.log("HEX:", c.hex);         // "#FF5733"
console.log("HEX Full:", c.hexFull); // "#FFFF5733"

// 支持命名颜色
var red = JSON.parse(VDSUI.parseColor("red"));
console.log("red →", red.hex);"""
        ),
        ApiMethod(
            name = "blendColors",
            signature = "VDSUI.blendColors(color1, color2, ratio?) → JSON String",
            description = "混合两个颜色，ratio 为 color1 的权重（0.0~1.0，默认 0.5 即各占50%）。",
            params = listOf(
                "color1" to "第一个颜色（十六进制字符串）",
                "color2" to "第二个颜色（十六进制字符串）",
                "ratio" to "color1 的占比权重，默认 0.5"
            ),
            returnType = "JSON：{success, hex, r, g, b}",
            jsExample = """var blend = JSON.parse(VDSUI.blendColors("#FF0000", "#0000FF", 0.5));
console.log("混合色:", blend.hex);   // "#7F007F"（紫色）

// 渐变色系
for (var i = 0; i <= 10; i++) {
    var c = JSON.parse(VDSUI.blendColors("#FF0000", "#0000FF", i/10));
    console.log(i*10 + "%:", c.hex);
}"""
        ),
        ApiMethod(
            name = "dpToPx",
            signature = "VDSUI.dpToPx(dp) → JSON String",
            description = "将 dp（设备独立像素）转换为当前设备的实际像素值，基于屏幕密度换算。用于精确控制 WebView 内元素的尺寸与间距。",
            params = listOf("dp" to "dp 值（浮点数）"),
            returnType = "JSON：{success, dp, px, density}",
            jsExample = """var r = JSON.parse(VDSUI.dpToPx(16));
console.log("16dp =", r.px, "px（密度:", r.density + "）");
// 动态设置 padding
document.getElementById("card").style.padding = r.px + "px";"""
        ),
        ApiMethod(
            name = "spToPx",
            signature = "VDSUI.spToPx(sp) → JSON String",
            description = "将 sp（字体缩放像素）转换为实际像素值，考虑用户的字体大小设置。用于字体尺寸换算。",
            params = listOf("sp" to "sp 值（浮点数）"),
            returnType = "JSON：{success, sp, px, scaledDensity}",
            jsExample = """var r = JSON.parse(VDSUI.spToPx(14));
console.log("14sp =", r.px, "px");
document.getElementById("text").style.fontSize = r.px + "px";"""
        ),
        ApiMethod(
            name = "setWebViewZoom",
            signature = "VDSUI.setWebViewZoom(scale) → JSON String",
            description = "设置 WebView 整体缩放比例（0.5~3.0 倍）。1.0 为原始大小，大于 1.0 放大，小于 1.0 缩小。",
            params = listOf("scale" to "缩放比例，范围 0.5~3.0，1.0 = 原始大小"),
            returnType = "JSON：{success, scale}",
            jsExample = """VDSUI.setWebViewZoom(1.5);   // 放大 1.5 倍
VDSUI.setWebViewZoom(1.0);   // 恢复原始大小
VDSUI.setWebViewZoom(0.8);   // 缩小至 80%"""
        ),
        ApiMethod(
            name = "getScrollPosition",
            signature = "VDSUI.getScrollPosition() → JSON String",
            description = "获取 WebView 当前的滚动位置（像素）以及是否还能继续滚动的状态标志。",
            returnType = "JSON：{success, scrollX, scrollY, canScrollLeft, canScrollRight, canScrollUp, canScrollDown}",
            jsExample = """var pos = JSON.parse(VDSUI.getScrollPosition());
console.log("滚动位置: X=" + pos.scrollX + " Y=" + pos.scrollY);
if (!pos.canScrollDown) VDS.showToast("已到达页面底部");"""
        ),
        ApiMethod(
            name = "captureScreenshot",
            signature = "VDSUI.captureScreenshot(quality?) → JSON String",
            description = "截取 WebView 当前可见视口的画面，编码为 Base64 JPEG 字符串返回（同步，带 3s 超时）。",
            params = listOf("quality" to "JPEG 压缩质量 1-100，默认 80"),
            returnType = "JSON：{success, base64, width, height, mimeType}",
            jsExample = """var shot = JSON.parse(VDSUI.captureScreenshot(80));
if (shot.success) {
    var img = document.createElement("img");
    img.src = "data:" + shot.mimeType + ";base64," + shot.base64;
    document.body.appendChild(img);
    VDS.showToast("截图: " + shot.width + "x" + shot.height);
}"""
        ),
        ApiMethod(
            name = "listUIApis",
            signature = "VDSUI.listUIApis() → JSON Array String",
            description = "枚举 VDSUI 当前暴露的所有方法名，用于运行时能力探测。",
            returnType = "JSON 数组字符串",
            jsExample = "var apis = JSON.parse(VDSUI.listUIApis());\nconsole.log(\"UI APIs:\", apis);"
        )
    ))
)

// ═══════════════════════════════════════════════════════════════════════════════
// Java（BeanShell）Runtime Data
// ═══════════════════════════════════════════════════════════════════════════════

private val JAVA_GROUPS = listOf(
    ApiGroup("引擎概览", Icons.Filled.Code, listOf(
        ApiMethod(
            name = "概览",
            signature = "BeanShell — 内置 Java 脚本运行时（v2.0b6）",
            description = """运行时：BeanShell 2.0b6，内置于 VDS Bridge，零依赖零配置。允许在 JS 上下文中直接执行 Java 代码，调用 Android Framework API，无需编译打包。

支持语法：标准 Java 语法——循环、条件分支、对象实例化、import 指令、Android API 调用等。
⚠ 不支持 Kotlin 专有语法（val/var/fun/data class/扩展函数/协程等）。
⚠ 泛型方法调用支持受限（BeanShell 泛型解析能力有限）。

两种执行模式：
• 无状态执行（runJava / runJavaAsync）：每次调用隔离沙箱，执行完毕自动回收作用域
• 有状态会话（createSession / evalSession）：变量跨调用持久化，适合多步骤有状态流程

脚本内置变量（无需 import，直接引用）：
• context   →  当前 Application Context，可访问系统服务
• bridge    →  VDS Bridge 代理对象，可调用全部 VDS API
• TAG       →  LogCat 标签字符串 "BshScript"

执行约束：
• 单次脚本最大执行时限 30 秒，超时自动中断并返回错误载荷
• 持久化会话最大并发数 16（超出后 createSession 返回 false）

资源释放：在 Activity/Fragment 的 onDestroy() 生命周期回调中，调用 bridge.destroyScriptEngine() 清理所有会话与后台线程池。""",
            jsExample = """// 基础示例：标准输出 + 表达式返回值
var r = JSON.parse(VDS.runJava('print("Hello from BeanShell!"); 2 + 3;'));
console.log(r.output);       // "Hello from BeanShell!\n"
console.log(r.returnValue);  // "5"

// 调用 Android Framework API：读取 Package ID
VDS.runJava('print(context.getPackageName());', "onResult");

// import 系统类并调用（派发 Toast）
VDS.runJava(`
    import com.zfsn.visiodroidstudio.ui.expressive.Toast;
    Toast.makeText(context, "BeanShell Toast!", Toast.LENGTH_SHORT).show();
    "done";
`, "onResult");

function onResult(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("Success:", r.output || r.returnValue);
    else console.error("Error:", r.error);
}"""
        )
    )),

    ApiGroup("脚本执行", Icons.Filled.PlayArrow, listOf(
        ApiMethod(
            name = "runJava",
            signature = "VDS.runJava(code, callbackFn?) → JSON String",
            description = """同步执行 Java 脚本，阻塞等待执行完成后返回结果载荷（最长 30s）。执行期间 JS 主线程挂起，适合快速轻量操作；耗时 I/O 或密集计算请改用 runJavaAsync 避免 ANR。

返回 JSON 对象字段：
• success      执行是否成功（true / false）
• output       print/println 标准输出内容
• returnValue  脚本末尾表达式的求值结果（字符串化）
• error        异常信息与行号（仅 success=false 时存在）""",
            params = listOf(
                "code" to "Java 风格的脚本代码字符串",
                "callbackFn" to "可选，结果回调 JS 函数名，参数为 JSON 字符串"
            ),
            returnType = "JSON String：{ success, output, returnValue, error }",
            jsExample = """// 标准输出 + 返回值
var r = JSON.parse(VDS.runJava('print("hi"); 1+1;'));
// r.output → "hi\n"   r.returnValue → "2"

// 文件系统 I/O
VDS.runJava(`
    import java.io.*;
    File f = new File(context.getFilesDir(), "data.txt");
    f.getParentFile().mkdirs();
    new FileWriter(f, false).append("persisted!").close();
    f.getAbsolutePath();
`, "onResult");

function onResult(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("File Path:", r.returnValue);
    else console.error("Error:", r.error);
}"""
        ),
        ApiMethod(
            name = "runJavaAsync",
            signature = "VDS.runJavaAsync(code, callbackFn)",
            description = """异步执行 Java 脚本，立即返回，不阻塞 JS 主线程。脚本在独立线程池中执行，完成（或超时/异常）后通过回调函数将结果载荷传回 JS 上下文。
适用于耗时操作：批量文件 I/O、Thread.sleep 等待、高复杂度计算等。
⚠ callbackFn 为必填参数，缺省将导致执行结果静默丢失。""",
            params = listOf(
                "code" to "Java 风格的脚本代码字符串",
                "callbackFn" to "结果回调 JS 函数名（必填）"
            ),
            jsExample = """VDS.runJavaAsync(`
    Thread.sleep(1000);
    print("1s 后异步执行完成");
    "done";
`, "onAsync");

// 批量文件创建示例
VDS.runJavaAsync(`
    import java.io.*;
    File dir = new File(context.getFilesDir(), "logs");
    dir.mkdirs();
    for (int i = 0; i < 5; i++) {
        new FileWriter(new File(dir, "log_" + i + ".txt"))
            .append("log " + i).close();
        print("Created log_" + i + ".txt");
    }
    "完成";
`, "onBatchDone");

function onAsync(jsonStr) {
    var r = JSON.parse(jsonStr);
    console.log(r.success ? r.output : r.error);
}"""
        )
    )),

    ApiGroup("有状态会话", Icons.Filled.Timeline, listOf(
        ApiMethod(
            name = "createSession",
            signature = "VDS.createSession(sessionId) → Boolean",
            description = """创建具名持久化 Java 脚本会话（Named Persistent Session）。会话内声明的变量在多次 evalSession 调用间共享，适合多步骤计算、游戏状态机、有状态业务流程等场景。
⚠ 并发会话上限为 16 个，超出后 createSession 返回 false。会话使用完毕后请及时调用 closeSession 释放资源，防止会话资源泄漏。""",
            params = listOf("sessionId" to "会话唯一标识符（建议语义化命名，如 \"game\" 或 \"calc\"）"),
            returnType = "Boolean：true = 创建成功；false = ID 已存在或已达 16 个上限",
            jsExample = """VDS.createSession("calc");
VDS.evalSession("calc", "int total = 0;", "");
VDS.evalSession("calc", "total += 10;", "");
VDS.evalSession("calc", "total += 25;", "");
VDS.evalSession("calc", "print(total);", "onCalc");  // 输出 35
VDS.closeSession("calc"); // 使用完毕后及时关闭"""
        ),
        ApiMethod(
            name = "evalSession",
            signature = "VDS.evalSession(sessionId, code, callbackFn?) → JSON String",
            description = """在指定会话上下文中执行脚本。本次调用定义或修改的变量，在后续调用中依然可见（变量作用域跨调用持久化）。
⚠ 目标会话必须已通过 createSession 初始化，否则返回错误载荷。""",
            params = listOf(
                "sessionId" to "目标会话标识符",
                "code" to "Java 风格的脚本代码",
                "callbackFn" to "可选，结果回调 JS 函数名"
            ),
            returnType = "JSON String：{ success, output, returnValue, error }",
            jsExample = """VDS.createSession("state");

VDS.evalSession("state", "int x = 10;", "");
VDS.evalSession("state", "x = x * 3; print(x);", "onResult");  // 输出 30
VDS.evalSession("state", `
    String msg = "x squared = " + (x * x);
    print(msg);
    msg;
`, "onResult");  // 输出 "x squared = 900"

function onResult(jsonStr) {
    var r = JSON.parse(jsonStr);
    console.log(r.success ? r.output : r.error);
}
VDS.closeSession("state");"""
        ),
        ApiMethod(
            name = "closeSession",
            signature = "VDS.closeSession(sessionId) → Boolean",
            description = "销毁指定会话，释放其占用的内存与线程资源。请在会话不再需要时及时调用，防止资源堆积超出 16 个并发会话上限。",
            params = listOf("sessionId" to "待销毁的会话标识符"),
            returnType = "Boolean：true = 销毁成功；false = 该会话不存在",
            jsExample = """VDS.closeSession("calc");

// 推荐在页面卸载时统一销毁所有会话
window.addEventListener("beforeunload", function() {
    VDS.closeSession("sessionA");
    VDS.closeSession("sessionB");
});"""
        ),
        ApiMethod(
            name = "getScriptEngineInfo",
            signature = "VDS.getScriptEngineInfo() → JSON String",
            description = "采集 Java 脚本引擎的实时运行时状态快照，序列化为 JSON 返回。包含引擎名称与版本、内置变量清单、当前活跃会话列表、超时配置、线程池规格等。主要用于调试与运维诊断。",
            returnType = "JSON：{ engine, version, syntax, variables[], sessions[], maxSessions, timeoutSecs, poolCoreSize, poolMaxSize }",
            jsExample = """var info = JSON.parse(VDS.getScriptEngineInfo());
console.log(info.engine, info.version);              // BeanShell 2.0b6
console.log("Built-in vars:", info.variables.join(", ")); // context, bridge, TAG
console.log("Active sessions:", info.sessions.join(", ") || "(none)");
console.log("Timeout:", info.timeoutSecs + "s");"""
        )
    ))
)

// ═══════════════════════════════════════════════════════════════════════════════
// Janino（动态 Java 编译执行）Runtime Data
// ═══════════════════════════════════════════════════════════════════════════════

private val JANINO_GROUPS = listOf(
    ApiGroup("引擎概览", Icons.Filled.Build, listOf(
        ApiMethod(
            name = "概览",
            signature = "Janino — 动态 Java 编译执行引擎（v3.1.12）",
            description = """运行时：Janino 3.1.12（org.codehaus.janino:janino:3.1.12），内置于 VDS Bridge 三端（编辑器 / 内嵌编译壳 / standalone 普通壳）。

核心链路：
  用户 Java 源码
    → Janino SimpleCompiler 编译 JVM class
    → dalvik-dx 转 DEX
    → InMemoryDexClassLoader 加载
    → 反射调用固定公开类静态入口 public static Object run(android.content.Context context, Object bridge)
    → 结果转有界字符串
    → 结构化 JSON

固定入口约定：
  源码必须声明一个公开类，其中包含唯一静态入口方法：
  public static Object run(android.content.Context context, Object bridge)
  • context  →  当前 Application Context，可访问系统服务
  • bridge   →  VDS Bridge 代理对象，可调用全部 VDS API
  入口返回值会被字符串化后放入 result 字段。

执行约束（限制）：
  • 源码最大长度 256KB
  • 编译并发上限 4（有界线程池，超出排队）
  • 执行超时 30 秒，超时自动中断并返回 timeout 错误
  • 结果最大长度 64KB（超出截断并标注）

返回 JSON 对象字段：
  成功：{ success:true, result, durationMs }
  失败：{ success:false, errorType, message, diagnostics[] }

错误类型（errorType）：
  • compile     编译失败（语法错误 / 类型错误）
  • dex         D8 转 DEX 失败
  • entrypoint  未找到固定入口方法
  • runtime     反射调用 / 运行期异常
  • timeout     执行超时（超过 30s）
  • limit       源码超长 / 引擎已销毁

编译缓存：源码 SHA-256 摘要 → DEX 缓存（LRU，最多 16 条），重复源码命中缓存跳过编译。
资源释放：在宿主 onDestroy() 中调用 bridge.destroyJaninoEngine() 关闭线程池、清空缓存、释放 ClassLoader。""",
            jsExample = """// 同步编译执行：返回 42
var r = JSON.parse(VDS.runJanino("public class Hello { public static Object run(android.content.Context ctx, Object bridge) { return \"42\"; } }"));
console.log(r.success);   // true
console.log(r.result);    // "42"
console.log(r.durationMs);// 编译+执行耗时

// 读取包名示例
VDS.runJanino("public class Pkg { public static Object run(android.content.Context ctx, Object bridge) { return ctx.getPackageName(); } }", "onResult");

function onResult(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("Package:", r.result);
    else console.error("Error:", r.errorType, r.message);
}"""
        )
    )),

    ApiGroup("脚本执行", Icons.Filled.PlayArrow, listOf(
        ApiMethod(
            name = "runJanino",
            signature = "VDS.runJanino(source, callbackFn?) → JSON String",
            description = """同步编译并执行 Java 源码，阻塞等待结果返回（最长 30s）。源码经 Janino 编译为 JVM class、D8 转 DEX、InMemoryDexClassLoader 加载后，反射调用固定入口 public static Object run(android.content.Context context, Object bridge)。
⚠ 源码必须包含上述固定入口方法，否则返回 errorType=entrypoint。

返回 JSON 对象字段：
• success      执行是否成功（true / false）
• result       入口方法返回值（字符串化，成功时存在）
• durationMs   编译+执行耗时毫秒（成功时存在）
• errorType    错误类型（失败时存在，见概览）
• message      错误描述（失败时存在）
• diagnostics  编译诊断信息数组（编译失败时存在）""",
            params = listOf(
                "source" to "Java 源码字符串，必须声明固定入口方法",
                "callbackFn" to "可选，结果回调 JS 函数名，参数为 JSON 字符串"
            ),
            returnType = "JSON String：{ success, result, durationMs, errorType, message, diagnostics }",
            jsExample = """// 同步调用：编译一个返回 42 的类
var r = JSON.parse(VDS.runJanino("public class Hello { public static Object run(android.content.Context ctx, Object bridge) { return \"42\"; } }"));
console.log(r.success, r.result);  // true "42"

// 通过回调接收结果
VDS.runJanino("public class Calc { public static Object run(android.content.Context ctx, Object bridge) { return String.valueOf(6 * 7); } }", "onCalc");

function onCalc(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("Result:", r.result);  // Result: 42
    else console.error(r.errorType, r.message);
}"""
        ),
        ApiMethod(
            name = "runJaninoAsync",
            signature = "VDS.runJaninoAsync(source, callbackFn) → JSON String",
            description = """异步编译并执行 Java 源码，立即返回确认载荷，不阻塞 JS 主线程。源码在独立有界线程池（上限 4）中编译执行，完成（或超时/异常）后通过回调函数将结果载荷传回 JS 上下文。
⚠ callbackFn 为必填参数，缺省将导致执行结果静默丢失。
适用于耗时编译或密集计算场景。""",
            params = listOf(
                "source" to "Java 源码字符串，必须声明固定入口方法",
                "callbackFn" to "结果回调 JS 函数名（必填）"
            ),
            returnType = "JSON String（确认）：{ success:true, async:true }；回调载荷同 runJanino 返回格式",
            jsExample = """// 异步调用：编译后回调断言结果
var src = "public class AsyncCalc { public static Object run(android.content.Context ctx, Object bridge) { return String.valueOf(6 * 7); } }";
VDS.runJaninoAsync(src, "onAsync");

function onAsync(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("Async Result:", r.result);  // Async Result: 42
    else console.error("Async Error:", r.errorType, r.message);
}"""
        )
    )),

    ApiGroup("引擎信息", Icons.Filled.Info, listOf(
        ApiMethod(
            name = "getJaninoEngineInfo",
            signature = "VDS.getJaninoEngineInfo() → JSON String",
            description = "采集 Janino 引擎运行时状态快照，序列化为 JSON 返回。包含引擎名称、版本、固定入口约定。主要用于能力检测、版本展示和调试面板。",
            returnType = "JSON：{ name, version, entryPoint }",
            jsExample = """var info = JSON.parse(VDS.getJaninoEngineInfo());
console.log(info.name);        // "Janino"
console.log(info.version);     // "3.1.12"
console.log(info.entryPoint);  // public static Object run(android.content.Context context, Object bridge)"""
        )
    ))
)

// ═══════════════════════════════════════════════════════════════════════════════
// Lua（LuaJ）Runtime Data
// ═══════════════════════════════════════════════════════════════════════════════

private val LUA_GROUPS = listOf(
    ApiGroup("引擎概览", Icons.Filled.Terminal, listOf(
        ApiMethod(
            name = "概览",
            signature = "LuaJ — 内置 Lua 5.2 脚本运行时",
            description = """运行时：LuaJ（兼容 Lua 5.2 语法规范），内置于 VDS Bridge，零依赖零配置。

支持标准 Lua 语法及核心标准库：string、table、math、io、os 等。
⚠ 运行时在 Android 上以解释模式（Interpreted Mode）运行，不编译为机器码，适合中等规模脚本处理，不建议执行极高性能需求的密集计算。

在 Lua 脚本中调用 Java/Android 方法时，使用冒号语法（:）：
  context:getPackageName()   ← 冒号调用 Java 方法

脚本内置变量（无需声明，直接引用）：
• context   →  当前 Application Context
• bridge    →  VDS Bridge 代理对象
• TAG       →  LogCat 标签字符串 "LuaScript"

print() 输出自动捕获至结果 output 字段。
单次脚本最大执行时限 30 秒，持久化会话最大并发数 16。
退出时调用 bridge.destroyLuaEngine() 清理运行时资源。""",
            jsExample = """// 在 JS 端调用 LuaJ 执行 Lua 脚本
VDS.runLua(`
    -- Lua 注释语法
    local pkg = context:getPackageName()  -- 冒号语法调用 Java 方法
    print("Package ID: " .. pkg)          -- 字符串拼接使用 ..
    return pkg                            -- return 语句将值传回 JS
`, "onResult");

function onResult(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("Lua Return:", r.returnValue);
    else console.error("Lua Error:", r.error);
}"""
        )
    )),

    ApiGroup("脚本执行", Icons.Filled.PlayArrow, listOf(
        ApiMethod(
            name = "runLua",
            signature = "VDS.runLua(code, callbackFn?) → JSON String",
            description = """同步执行 Lua 脚本，阻塞等待执行完成后返回结果载荷（最长 30s）。

返回 JSON 对象：{ success, output, returnValue, error }
• output：Lua print() 标准输出内容
• returnValue：脚本 return 语句的返回值（字符串化）
• error：异常时的错误类型与详情

Lua 语法要点：
  local var = value     — 局部变量声明（推荐加 local，避免全局命名空间污染）
  context:method()      — 冒号语法调用 Java 方法
  tostring(value)       — 任意值转字符串
  return expression     — 将值返回给 JS 调用方""",
            params = listOf("code" to "Lua 脚本代码字符串", "callbackFn" to "可选，结果回调 JS 函数名"),
            returnType = "JSON String：{ success, output, returnValue, error }",
            jsExample = """// 读取 Package ID 并返回
var r = JSON.parse(VDS.runLua(`
    local pkg = context:getPackageName()
    print("Package ID: " .. pkg)
    return pkg
`));
console.log(r.output, r.returnValue);

// 数学计算：1~100 求和
VDS.runLua(`
    local sum = 0
    for i = 1, 100 do sum = sum + i end
    print("Sum(1..100) = " .. tostring(sum))
    return tostring(sum)
`, "onLua");

function onLua(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("Result:", r.returnValue);
    else console.error("Lua Error:", r.error);
}"""
        ),
        ApiMethod(
            name = "runLuaAsync",
            signature = "VDS.runLuaAsync(code, callbackFn)",
            description = """异步执行 Lua 脚本，立即返回，不阻塞 JS 主线程。脚本在独立线程池中执行，完成（或超时/异常）后通过回调函数传回结果载荷。
适用于大循环计算、批量数据处理等耗时操作。
⚠ callbackFn 为必填参数，缺省将导致执行结果静默丢失。""",
            params = listOf("code" to "Lua 脚本代码字符串", "callbackFn" to "结果回调 JS 函数名（必填）"),
            jsExample = """VDS.runLuaAsync(`
    local sum = 0
    for i = 1, 1000000 do sum = sum + i end
    return tostring(sum)
`, "onLuaAsync");

function onLuaAsync(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("Million Sum:", r.returnValue);
    else console.error("Timeout or Error:", r.error);
}"""
        )
    )),

    ApiGroup("有状态会话", Icons.Filled.Timeline, listOf(
        ApiMethod(
            name = "createLuaSession",
            signature = "VDS.createLuaSession(sessionId) → Boolean",
            description = """创建具名持久化 Lua 脚本会话。会话内的全局变量在多次 evalLuaSession 调用间共享，适合游戏状态机、计数器、跨步骤计算等需要持久化 Lua 变量的场景。
⚠ 并发会话上限为 16 个，超出返回 false。使用完毕后请及时调用 closeLuaSession 释放资源。""",
            params = listOf("sessionId" to "会话唯一标识符字符串"),
            returnType = "Boolean：true = 创建成功；false = ID 已存在或已达上限",
            jsExample = """VDS.createLuaSession("game");
VDS.evalLuaSession("game", "score = 0", "");
VDS.evalLuaSession("game", "score = score + 10", "");
VDS.evalLuaSession("game", "score = score + 10  return tostring(score)", "onScore"); // → "20"
VDS.closeLuaSession("game");"""
        ),
        ApiMethod(
            name = "evalLuaSession",
            signature = "VDS.evalLuaSession(sessionId, code, callbackFn?) → JSON String",
            description = "在指定 Lua 会话上下文中执行脚本。Lua 全局变量跨调用持久化，不自动回收。目标会话必须已通过 createLuaSession 初始化，否则返回错误载荷。",
            params = listOf(
                "sessionId" to "目标 Lua 会话标识符",
                "code" to "Lua 脚本代码",
                "callbackFn" to "可选，结果回调 JS 函数名"
            ),
            returnType = "JSON String：{ success, output, returnValue, error }",
            jsExample = """VDS.createLuaSession("counter");
VDS.evalLuaSession("counter", "count = 0", "");

-- 每次调用 count 持续累加
VDS.evalLuaSession("counter", "count = count + 1  return tostring(count)", "onCount"); // → "1"
VDS.evalLuaSession("counter", "count = count + 1  return tostring(count)", "onCount"); // → "2"

function onCount(jsonStr) {
    var r = JSON.parse(jsonStr);
    document.getElementById("count").textContent = r.returnValue;
}
VDS.closeLuaSession("counter");"""
        ),
        ApiMethod(
            name = "closeLuaSession",
            signature = "VDS.closeLuaSession(sessionId) → Boolean",
            description = "销毁指定 Lua 会话，释放其占用的内存资源。请在不再需要时及时调用，防止超出 16 个并发会话上限。",
            params = listOf("sessionId" to "待销毁的 Lua 会话标识符"),
            returnType = "Boolean：true = 销毁成功；false = 该会话不存在",
            jsExample = """VDS.closeLuaSession("game");

// 推荐在页面卸载时统一销毁
window.addEventListener("beforeunload", function() {
    VDS.closeLuaSession("luaA");
    VDS.closeLuaSession("luaB");
});"""
        ),
        ApiMethod(
            name = "getLuaEngineInfo",
            signature = "VDS.getLuaEngineInfo() → JSON String",
            description = "采集 LuaJ 运行时的实时状态快照，序列化为 JSON 返回。包含引擎版本、内置变量清单、当前活跃会话列表、超时配置等。主要用于调试与运维诊断。",
            returnType = "JSON：{ engine, version, syntax, variables[], sessions[], maxSessions, timeoutSecs, poolCoreSize, poolMaxSize }",
            jsExample = """var info = JSON.parse(VDS.getLuaEngineInfo());
console.log(info.engine, info.version);  // LuaJ 5.2
console.log("Active sessions:", info.sessions);"""
        )
    ))
)

// ═══════════════════════════════════════════════════════════════════════════════
// Rhino（Mozilla JS）Runtime Data
// ═══════════════════════════════════════════════════════════════════════════════

private val RHINO_GROUPS = listOf(
    ApiGroup("引擎概览", Icons.Filled.Functions, listOf(
        ApiMethod(
            name = "概览",
            signature = "Mozilla Rhino — 内置 JavaScript（ES5）运行时（v1.7.15）",
            description = """运行时：Mozilla Rhino 1.7.15，支持标准 JavaScript ES5 规范，内置于 VDS Bridge，零依赖零配置。

该运行时在 Android 原生层（脱离 WebView 沙箱）执行 JS 代码，允许在应用原生上下文中运行 JavaScript 逻辑、直接调用 Android Framework API。

支持的 ES5 语法子集：
  • 变量声明：var（⚠ 不支持 ES6 let/const）
  • 函数：function 声明 + 闭包 + 原型链（⚠ 不支持箭头函数 =>）
  • 数组高阶方法：forEach / map / filter / reduce 等
  • JSON 序列化：JSON.parse / JSON.stringify
  • 正则表达式：RegExp
  • 异常处理：try / catch / finally
  ⚠ 不支持任何 ES6+ 语法：let、const、=>、class、模板字符串等

调用 Java/Android 方法时，使用点语法（.）：
  context.getPackageName()   ← 点语法调用 Java 方法

print/println 输出自动捕获至结果 output 字段。

脚本内置变量（无需声明，直接引用）：
• context   →  当前 Application Context
• bridge    →  VDS Bridge 代理对象
• TAG       →  LogCat 标签字符串 "RhinoScript"

单次脚本最大执行时限 30 秒，持久化会话最大并发数 16。
退出时调用 bridge.destroyRhinoEngine() 清理运行时资源。""",
            jsExample = """// 在 JS 端调用 Rhino 执行 ES5 脚本（点语法调用 Java 方法）
VDS.runRhino(`
    var pkg = context.getPackageName();
    print("Package ID: " + pkg);
    pkg;
`, "onResult");

function onResult(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("Rhino Return:", r.returnValue);
    else console.error("Rhino Error:", r.error);
}"""
        )
    )),

    ApiGroup("脚本执行", Icons.Filled.PlayArrow, listOf(
        ApiMethod(
            name = "runRhino",
            signature = "VDS.runRhino(code, callbackFn?) → JSON String",
            description = """同步执行 ES5 JavaScript 脚本，阻塞等待执行完成后返回结果载荷（最长 30s）。

返回 JSON 对象：{ success, output, returnValue, error }
• output：print() / println() 标准输出内容
• returnValue：脚本末尾表达式的求值结果（字符串化）
• error：异常时的行号与错误详情

⚠ Rhino 遵循 ES5 规范，注意：
  • 变量使用 var，禁止 let/const
  • 函数使用 function() {}，禁止箭头函数 =>""",
            params = listOf("code" to "ES5 JavaScript 脚本代码字符串", "callbackFn" to "可选，结果回调 JS 函数名"),
            returnType = "JSON String：{ success, output, returnValue, error }",
            jsExample = """// 数组运算（ES5 写法）
var r = JSON.parse(VDS.runRhino(`
    var arr = [1, 2, 3, 4, 5];
    var sum = arr.reduce(function(a, b) { return a + b; }, 0);
    print("Sum: " + sum);
    sum;
`));
console.log(r.output, r.returnValue); // "Sum: 15\n"  "15"

// 调用 Android Framework API
VDS.runRhino(`
    var filesDir = context.getFilesDir().getAbsolutePath();
    print("Files Dir: " + filesDir);
    filesDir;
`, "onRhino");

function onRhino(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("Result:", r.returnValue);
    else console.error("Error:", r.error);
}"""
        ),
        ApiMethod(
            name = "runRhinoAsync",
            signature = "VDS.runRhinoAsync(code, callbackFn)",
            description = """异步执行 ES5 JavaScript 脚本，立即返回，不阻塞 JS 主线程。脚本在独立线程池中执行，完成（或超时/异常）后通过回调函数传回结果载荷。
适用于在原生层执行耗时 JS 逻辑同时保持 UI 渲染流畅的场景。
⚠ callbackFn 为必填参数，缺省将导致执行结果静默丢失。""",
            params = listOf("code" to "ES5 JavaScript 脚本代码字符串", "callbackFn" to "结果回调 JS 函数名（必填）"),
            jsExample = """VDS.runRhinoAsync(`
    var result = 0;
    for (var i = 0; i < 1000000; i++) { result += i; }
    print("Million Sum: " + result);
    result;
`, "onRhinoAsync");

function onRhinoAsync(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("Rhino Async Result:", r.returnValue);
    else console.error("Timeout or Error:", r.error);
}"""
        )
    )),

    ApiGroup("有状态会话", Icons.Filled.Timeline, listOf(
        ApiMethod(
            name = "createRhinoSession",
            signature = "VDS.createRhinoSession(sessionId) → Boolean",
            description = """创建具名持久化 Rhino（ES5 JS）脚本会话。变量在多次 evalRhinoSession 调用间共享，适合维护计数器、缓存数据、游戏状态机等需要持久化变量的��景。
⚠ 并发会话上限为 16 个，超出返回 false。使用完毕后请及时调用 closeRhinoSession 释放资源。""",
            params = listOf("sessionId" to "会话唯一标识符字符串"),
            returnType = "Boolean：true = 创建成功；false = ID 已存在或已达上限",
            jsExample = """VDS.createRhinoSession("jsState");
VDS.evalRhinoSession("jsState", "var count = 0;", "");
VDS.evalRhinoSession("jsState", "count++; count;", "onCount"); // → "1"
VDS.evalRhinoSession("jsState", "count++; count;", "onCount"); // → "2"
VDS.closeRhinoSession("jsState");"""
        ),
        ApiMethod(
            name = "evalRhinoSession",
            signature = "VDS.evalRhinoSession(sessionId, code, callbackFn?) → JSON String",
            description = "在指定 Rhino 会话上下文中执行 ES5 JS 脚本，变量跨调用持久化。目标会话必须已通过 createRhinoSession 初始化，否则返回错误载荷。",
            params = listOf(
                "sessionId" to "目标 Rhino 会话标识符",
                "code" to "ES5 JavaScript 脚本代码",
                "callbackFn" to "可选，结果回调 JS 函数名"
            ),
            returnType = "JSON String：{ success, output, returnValue, error }",
            jsExample = """VDS.createRhinoSession("store");
VDS.evalRhinoSession("store", "var items = [];", "");
VDS.evalRhinoSession("store", "items.push('apple'); items.push('banana');", "");
VDS.evalRhinoSession("store", "items.join(', ');", "onResult"); // → "apple, banana"

function onResult(jsonStr) {
    var r = JSON.parse(jsonStr);
    console.log("Rhino Session Result:", r.returnValue);
}
VDS.closeRhinoSession("store");"""
        ),
        ApiMethod(
            name = "closeRhinoSession",
            signature = "VDS.closeRhinoSession(sessionId) → Boolean",
            description = "销毁指定 Rhino 会话，释放其占用的内存资源。请在不再需要时及时调用，防止超出 16 个并发会话上限。",
            params = listOf("sessionId" to "待销毁的 Rhino 会话标识符"),
            returnType = "Boolean：true = 销毁成功；false = 该会话不存在",
            jsExample = """VDS.closeRhinoSession("store");

// 推荐在页面卸载时统一销毁
window.addEventListener("beforeunload", function() {
    VDS.closeRhinoSession("rhinoA");
    VDS.closeRhinoSession("rhinoB");
});"""
        ),
        ApiMethod(
            name = "getRhinoEngineInfo",
            signature = "VDS.getRhinoEngineInfo() → JSON String",
            description = "采集 Rhino 运行时的实时状态快照，序列化为 JSON 返回。包含引擎版本、ECMAScript 版本（ES5）、内置变量清单、内置函数、当前活跃会话列表、超时配置等。主要用于调试与运维诊断。",
            returnType = "JSON：{ engine, version, ecmaVersion, syntax, variables[], builtins[], sessions[], maxSessions, timeoutSecs, poolCoreSize, poolMaxSize, optimizeLevel, note }",
            jsExample = """var info = JSON.parse(VDS.getRhinoEngineInfo());
console.log(info.engine, info.version);   // Mozilla Rhino 1.7.15
console.log("ECMAScript:", info.ecmaVersion);  // ES5（ECMAScript 5.1）
console.log("Builtins:", info.builtins);       // ["print", "println"]
console.log("Active sessions:", info.sessions);"""
        )
    ))
)

// ═══════════════════════════════════════════════════════════════════════════════
// V8（Android JavaScriptEngine）Runtime Data
// ═══════════════════════════════════════════════════════════════════════════════

private val V8_GROUPS = listOf(
    ApiGroup("引擎概览", Icons.Filled.Web, listOf(
        ApiMethod(
            name = "概览",
            signature = "Android JavaScriptEngine — 谷歌官方 Chrome V8 沙盒引擎（ES2020+）",
            description = """运行时：androidx.javascriptengine，基于谷歌官方 Chrome V8 抽离的原生沙盒引擎，在 C++ 层独立进程运行，完整支持现代 JavaScript ES2020+ 规范。

⚠ 系统要求：需要系统 WebView >= 110（Android 13+ 推荐），低版本设备 isV8Available() 返回 false。

与其他脚本引擎的核心区别：
• 支持完整 ES2020+ 语法：async/await、箭头函数 =>、const/let、解构赋值、模板字符串、Proxy/Reflect 等。
• 运行在 C++ 层独立沙盒进程，与宿主 App 内存完全隔离，崩溃不影响主进程。
• ⚠ 不支持直接访问 Android Java 对象（不同于 Rhino/BeanShell），不可调用 Android Framework API。
• print() / console.log/warn/error/info() 均可用，输出被捕获到 output 字段。

执行模式：
• 无状态执行（runV8 / runV8Async）：每次创建独立 Isolate，隔离性最强，执行后自动销毁。
• 有状态会话（createV8Session / evalV8Session）：复用同一 Isolate，全局变量跨调用持久化。

线程模型：
• JavaScriptSandbox 单例全局复用，避免重复创建进程开销。
• v8Executor 有界线程池：core=2, max=4, queue=8。
• V8Session 持有长生命周期 Isolate，使用 ReentrantLock 序列化并发调用。

输出限制：单次脚本 print 输出上限 256 KB，超出部分截断并附提示。
超时限制：单次脚本最大执行时限 30 秒，持久化会话最大并发数 16。
资源释放：在 Activity/Fragment 的 onDestroy() 中调用 bridge.destroyV8Engine() 清理所有会话与沙盒进程。""",
            jsExample = """// 在调用前先检查设备支持情况
if (VDS.isV8Available()) {
    var r = JSON.parse(VDS.runV8(`
        // ES2020+ 现代语法完整支持
        const nums = [1, 2, 3, 4, 5];
        const doubled = nums.map(n => n * 2);
        print('doubled:', doubled.join(', '));
        doubled.reduce((a, b) => a + b, 0);
    `, "onV8Result"));
    console.log(r.output);       // "doubled: 2, 4, 6, 8, 10\n"
    console.log(r.returnValue);  // "30"
} else {
    VDS.showToast("设备不支持 V8 引擎（需要系统 WebView >= 110）");
}

function onV8Result(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("V8 Return:", r.returnValue);
    else console.error("V8 Error:", r.error);
}"""
        )
    )),

    ApiGroup("脚本执行", Icons.Filled.PlayArrow, listOf(
        ApiMethod(
            name = "isV8Available",
            signature = "VDS.isV8Available() → Boolean",
            description = "检查当前设备是否支持 Android JavaScriptEngine（V8 沙盒）。需要系统 WebView >= 110。建议在调用 runV8 / createV8Session 之前先调用此方法进行能力探测。",
            returnType = "Boolean：true = 支持；false = 设备不支持（系统 WebView 过旧）",
            jsExample = """if (VDS.isV8Available()) {
    console.log("V8 引擎可用，支持 ES2020+ 完整语法");
} else {
    VDS.showToast("设备不支持 V8 引擎");
}"""
        ),
        ApiMethod(
            name = "runV8",
            signature = "VDS.runV8(code, callbackFn?) → JSON String",
            description = """同步执行 JavaScript ES2020+ 脚本（在后台线程运行并等待，受 30s 超时保护）。

基于谷歌官方 V8 沙盒引擎，每次调用创建独立 Isolate，执行完毕自动销毁。
print() / console.log/warn/error/info() 输出均被捕获到 output 字段。

返回 JSON 对象字段：
• success      执行是否成功（true / false）
• output       print() / console.log() 标准输出内容（最多 256 KB）
• returnValue  脚本末尾表达式的求值结果（字符串化）
• error        异常信息（仅 success=false 时存在）

⚠ 支持完整 ES2020+ 语法（const/let、箭头函数、async/await 等）。
⚠ 不支持访问 Android Java 对象，不支持 DOM/BOM API。""",
            params = listOf(
                "code" to "JavaScript ES2020+ 脚本代码字符串",
                "callbackFn" to "可选，结果回调 JS 函数名，参数为 JSON 字符串"
            ),
            returnType = "JSON String：{ success, output, returnValue, error }",
            jsExample = """// ES2020+ 现代语法示例
var r = JSON.parse(VDS.runV8(`
    const nums = [1, 2, 3, 4, 5];
    const doubled = nums.map(n => n * 2);
    print('doubled:', doubled.join(', '));
    doubled.reduce((a, b) => a + b, 0);
`));
// r.output → "doubled: 2, 4, 6, 8, 10\n"
// r.returnValue → "30"

// 解构赋值 + 模板字符串
VDS.runV8(`
    const { name = "VDS", version = "1.0" } = { name: "Visiodroid", version: "8.0" };
    print(\`Engine: \${'$'}{name} v\${'$'}{version}\`);
    \`\${'$'}{name}@\${'$'}{version}\`;
`, "onV8Result");

function onV8Result(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("Result:", r.returnValue);
    else console.error("Error:", r.error);
}"""
        ),
        ApiMethod(
            name = "runV8Async",
            signature = "VDS.runV8Async(code, callbackFn)",
            description = """异步执行 JavaScript ES2020+ 脚本，立即返回，不阻塞 JS 主线程。脚本在独立线程池中执行（core=2, max=4），完成（或超时/异常）后通过回调函数传回结果载荷。

适用于密集数值计算、大规模数据处理等耗时操作。
⚠ callbackFn 为必填参数，缺省将导致执行结果静默丢失。""",
            params = listOf(
                "code" to "JavaScript ES2020+ 脚本代码字符串",
                "callbackFn" to "结果回调 JS 函数名（必填）"
            ),
            jsExample = """VDS.runV8Async(`
    let result = 0;
    for (let i = 0; i < 10_000_000; i++) result += i;
    print('计算完成:', result);
    result;
`, "onV8AsyncResult");

function onV8AsyncResult(jsonStr) {
    const r = JSON.parse(jsonStr);
    if (r.success) console.log('V8 异步结果:', r.returnValue);
    else console.error('Timeout or Error:', r.error);
}"""
        )
    )),

    ApiGroup("有状态会话", Icons.Filled.Timeline, listOf(
        ApiMethod(
            name = "createV8Session",
            signature = "VDS.createV8Session(sessionId) → Boolean",
            description = """创建具名持久化 V8 会话（Named Persistent V8 Session）。会话持有一个长生命周期的 JavaScriptIsolate，全局变量在多次 evalV8Session 调用间共享。

适用于：计数器、游戏状态机、跨步骤缓存数据等需要持久化 JS 变量的场景。
⚠ 注意：Isolate 内不使用 var/let/const 的赋值会成为全局变量（自动跨调用保留）。
⚠ 并发会话上限为 16 个，超出返回 false。使用完毕后请及时调用 closeV8Session 释放资源。
⚠ 设备不支持 V8 时（isV8Available() = false）返回 false。""",
            params = listOf("sessionId" to "会话唯一标识符字符串"),
            returnType = "Boolean：true = 创建成功；false = ID 已存在、已达上限或设备不支持",
            jsExample = """VDS.createV8Session("v8State");
VDS.evalV8Session("v8State", "var count = 0;", "");
VDS.evalV8Session("v8State", "count++; count;", "onCount");  // → "1"
VDS.evalV8Session("v8State", "count++; count;", "onCount");  // → "2"
VDS.closeV8Session("v8State");

function onCount(jsonStr) {
    const r = JSON.parse(jsonStr);
    document.getElementById("count").textContent = r.returnValue;
}"""
        ),
        ApiMethod(
            name = "evalV8Session",
            signature = "VDS.evalV8Session(sessionId, code, callbackFn?) → JSON String",
            description = """在指定 V8 会话的 Isolate 上下文中执行脚本。全局变量跨调用持久化，适合多步骤有状态逻辑。

目标会话必须已通过 createV8Session 初始化，否则返回错误载荷。
使用 ReentrantLock 保证并发安全，多个 evalV8Session 调用会排队序列化执行。""",
            params = listOf(
                "sessionId" to "目标 V8 会话标识符",
                "code" to "JavaScript ES2020+ 脚本代码",
                "callbackFn" to "可选，结果回调 JS 函数名"
            ),
            returnType = "JSON String：{ success, output, returnValue, error }",
            jsExample = """VDS.createV8Session("store");
VDS.evalV8Session("store", "const items = [];", "");
VDS.evalV8Session("store", "items.push('apple', 'banana');", "");
VDS.evalV8Session("store", "items.join(', ');", "onResult");  // → "apple, banana"

// ES2020+ 语法（async/await、解构等）在会话中同样有效
VDS.evalV8Session("store", `
    const [first, ...rest] = items;
    print('第一项:', first);
    rest.join(', ');
`, "onResult");

function onResult(jsonStr) {
    const r = JSON.parse(jsonStr);
    console.log("V8 Session Result:", r.returnValue);
}
VDS.closeV8Session("store");"""
        ),
        ApiMethod(
            name = "closeV8Session",
            signature = "VDS.closeV8Session(sessionId) → Boolean",
            description = "关闭并销毁指定 V8 会话，释放 JavaScriptIsolate 资源。请在不再需要时及时调用，防止超出 16 个并发会话上限。",
            params = listOf("sessionId" to "待销毁的 V8 会话标识符"),
            returnType = "Boolean：true = 销毁成功；false = 该会话不存在",
            jsExample = """VDS.closeV8Session("v8State");

// 推荐在页面卸载时统一销毁
window.addEventListener("beforeunload", () => {
    VDS.closeV8Session("sessionA");
    VDS.closeV8Session("sessionB");
});"""
        ),
        ApiMethod(
            name = "getV8EngineInfo",
            signature = "VDS.getV8EngineInfo() → JSON String",
            description = "获取 V8 引擎的实时状态快照，序列化为 JSON 返回。包含引擎名称、V8 可用性、ECMAScript 版本、运行时特性、内置函数清单、当前活跃会话列表、超时配置、线程池规格等。主要用于调试与运维诊断。",
            returnType = "JSON：{ engine, available, ecmaVersion, runtime, syntax, variables[], builtins[], sessions[], maxSessions, timeoutSecs, poolCoreSize, poolMaxSize, note }",
            jsExample = """var info = JSON.parse(VDS.getV8EngineInfo());
console.log(info.engine);          // "Android JavaScriptEngine (Google V8)"
console.log("V8 可用:", info.available);
console.log("ECMAScript:", info.ecmaVersion);  // "ES2020+（现代 JavaScript...）"
console.log("运行时:", info.runtime);           // "C++ 层独立沙盒进程..."
console.log("内置函数:", info.builtins);        // ["print", "console.log", ...]
console.log("活跃会话:", info.sessions);
console.log("Timeout:", info.timeoutSecs + "s");"""
        )
    )),

    ApiGroup("生命周期管理", Icons.Filled.Refresh, listOf(
        ApiMethod(
            name = "destroyV8Engine",
            signature = "bridge.destroyV8Engine()  — Kotlin 宿主调用",
            description = """销毁 V8 引擎：关闭所有 V8 会话（释放所有 Isolate）→ 关闭 v8Executor 线程池 → 释放全局 JavaScriptSandbox 沙盒进程（C++ 进程退出）。

应在宿主 Activity/Fragment 的 onDestroy() 生命周期回调中与其他引擎销毁方法一起调用。

注意：这是 Kotlin 宿主端 API，不通过 JS Bridge 调用。""",
            jsExample = """// Kotlin Activity onDestroy()
override fun onDestroy() {
    super.onDestroy()
    bridge.destroyScriptEngine()   // BeanShell
    bridge.destroyLuaEngine()      // LuaJ
    bridge.destroyRhinoEngine()    // Rhino
    bridge.destroyV8Engine()       // V8（关闭沙盒进程）
}

// JS 端：在页面卸载时主动关闭所有会话（减少资源占用）
window.addEventListener("beforeunload", () => {
    VDS.closeV8Session("sessionA");
    VDS.closeV8Session("sessionB");
    // 沙盒进程本身由宿主 onDestroy 负责销毁
});"""
        )
    ))
)

// ═══════════════════════════════════════════════════════════════════════════════
// mXparser 数学表达式引擎 Runtime Data
// ═══════════════════════════════════════════════════════════════════════════════

private val MXPARSER_GROUPS = listOf(
    ApiGroup("引擎概览", Icons.Filled.Calculate, listOf(
        ApiMethod(
            name = "概览",
            signature = "mXparser — 内置数学表达式解析运行时（v6.1.1）",
            description = """mXparser — 内置数学表达式解析运行时，内置于 VDS Bridge，零依赖零配置。

原理：纯词法树与 AST 算法解析，零反射，100% 不生成字节码，完全兼容 Android ART，无需任何 DEX 热加载。

核心特性：
• 支持四则运算、幂运算、三角/双曲函数、对数、统计、矩阵等 500+ 内置函数与运算符
• 内置常量：pi（圆周率）、e（自然常数）、[phi]（黄金比例）等
• 支持自定义参数（变量），通过 evalMathWithArgs 传入 JSON 键值对
• 每个 Expression 实例独立创建，天然线程安全，无共享可变状态
• 整数结果自动去除 ".0" 后缀；浮点结果保留最多 15 位有效数字
• NaN / 无效表达式时 success=false 并附详细 checkSyntax() 错误信息

统一回调协议（与其他引擎一致）：
  成功 → { "success": true, "returnValue": "计算结果字符串", "output": "同 returnValue" }
  失败 → { "success": false, "error": "错误描述" }

资源释放：mXparser 每次求值创建独立 Expression 实例，无长生命周期资源。异步任务线程池可在 Activity/Fragment 的 onDestroy() 中调用 bridge.destroyMathEngine() 释放。""",
            jsExample = """// 简单表达式
var r = JSON.parse(VDS.evalMath("2 + 3 * sin(pi)"));
if (r.success) console.log(r.returnValue); // "0"

// 带变量表达式
var r2 = JSON.parse(VDS.evalMathWithArgs("x^2 + y", JSON.stringify({x: 3, y: 5})));
console.log(r2.returnValue); // "14"

// 错误处理
var r3 = JSON.parse(VDS.evalMath("1 / 0 / sqrt(-1)"));
if (!r3.success) console.error("计算失败:", r3.error);"""
        )
    )),

    ApiGroup("基础数学 API", Icons.Filled.Calculate, listOf(
        ApiMethod(
            name = "evalMath",
            signature = "VDS.evalMath(expression) → JSON String",
            description = """计算一个纯数学表达式（无自定义变量）。

内部使用 MxParserEngine.evaluate(expression)，创建独立 Expression 实例并调用 calculate()。
结果为 NaN 时自动调用 checkSyntax() 并将详细错误写入 error 字段。""",
            params = listOf(
                "expression" to "合法 mXparser 表达式字符串，例如 \"2+3*sin(pi)\" 或 \"sqrt(144)/2\""
            ),
            returnType = "JSON 字符串，结构：{ success, returnValue, output, error? }",
            jsExample = """// 基础四则运算
var r = JSON.parse(VDS.evalMath("(100 + 200) * 3 / 6"));
console.log(r.returnValue); // "150"

// 三角函数
var r2 = JSON.parse(VDS.evalMath("sin(pi/6) + cos(pi/3)"));
console.log(r2.returnValue); // "1"

// 幂运算与对数
var r3 = JSON.parse(VDS.evalMath("log(e, e^3)"));
console.log(r3.returnValue); // "3"

// 开方
var r4 = JSON.parse(VDS.evalMath("sqrt(2)"));
console.log(r4.returnValue); // "1.41421356237310"

// 错误表达式
var r5 = JSON.parse(VDS.evalMath("1 +* 2"));
if (!r5.success) console.error(r5.error);"""
        ),
        ApiMethod(
            name = "evalMathWithArgs",
            signature = "VDS.evalMathWithArgs(expression, argsJson) → JSON String",
            description = """带自定义变量的表达式计算。

将 argsJson 反序列化为 Map<String, Double> 后，通过 mXparser Argument 类注入变量绑定，构建含变量的 Expression 实例并计算。
变量名必须为合法 mXparser 标识符（字母开头，仅含字母/数字/下划线）。""",
            params = listOf(
                "expression" to "含变��引用的 mXparser 表达式，例如 \"x^2 + y\"",
                "argsJson"   to "变量绑定 JSON 对象字符串，键为变量名，值为数值，例如 \"{\\\"x\\\":3,\\\"y\\\":5}\""
            ),
            returnType = "JSON 字符串，结构：{ success, returnValue, output, error? }",
            jsExample = """// 二元变量运算
var r = JSON.parse(VDS.evalMathWithArgs("x^2 + y", JSON.stringify({x: 3, y: 5})));
console.log(r.returnValue); // "14"

// 多变量复杂表达式
var r2 = JSON.parse(VDS.evalMathWithArgs(
    "sin(a) + cos(b) * c",
    JSON.stringify({a: Math.PI / 6, b: Math.PI / 3, c: 2})
));
console.log(r2.returnValue);

// 物理公式：牛顿第二定律 F = m * a
var r3 = JSON.parse(VDS.evalMathWithArgs("m * a", JSON.stringify({m: 5.0, a: 9.8})));
console.log("F =", r3.returnValue, "N"); // "F = 49 N"

// 圆面积 A = pi * r^2
var r4 = JSON.parse(VDS.evalMathWithArgs("pi * r^2", JSON.stringify({r: 7})));
console.log("A =", r4.returnValue);"""
        )
    )),

    ApiGroup("内置函数参考", Icons.Filled.Functions, listOf(
        ApiMethod(
            name = "三角函数",
            signature = "sin(x), cos(x), tan(x), cot(x), sec(x), csc(x)",
            description = """标准三角函数，参数单位为弧度（Radian）。

函数列表：
• sin(x)  — 正弦
• cos(x)  — 余弦
• tan(x)  — 正切
• cot(x)  — 余切
• sec(x)  — 正割
• csc(x)  — 余割
• asin(x) — 反正弦（arcsin），返回值 [-π/2, π/2]
• acos(x) — 反余弦（arccos），返回值 [0, π]
• atan(x) — 反正切（arctan），返回值 (-π/2, π/2)
• atan2(y, x) — 四象限反正切

度数转弧度公式：rad = deg * pi / 180""",
            jsExample = """// sin(30°) = 0.5
var r = JSON.parse(VDS.evalMathWithArgs("sin(deg * pi / 180)", JSON.stringify({deg: 30})));
console.log(r.returnValue); // "0.5"

// 勾股定理验证：sin²(x) + cos²(x) = 1
var r2 = JSON.parse(VDS.evalMath("sin(pi/4)^2 + cos(pi/4)^2"));
console.log(r2.returnValue); // "1"

// 反三角函数
var r3 = JSON.parse(VDS.evalMath("asin(0.5) * 180 / pi")); // 30°
console.log(r3.returnValue);"""
        ),
        ApiMethod(
            name = "指数与对数",
            signature = "exp(x), ln(x), log(a, x), log2(x), log10(x)",
            description = """指数与对数函数：

• exp(x)     — 自然指数 eˣ
• ln(x)      — 自然对数 logₑ(x)
• log(a, x)  — 以 a 为底的对数 logₐ(x)（注意：mXparser 中 log 需两参数）
• log2(x)    — 以 2 为底的对数
• log10(x)   — 以 10 为底的常用对数

注意：log(x) 单参数形式在 mXparser 中为自然对数（等价于 ln(x)）。""",
            jsExample = """// 自然对数
var r = JSON.parse(VDS.evalMath("ln(e^5)"));
console.log(r.returnValue); // "5"

// 以 2 为底
var r2 = JSON.parse(VDS.evalMath("log2(1024)"));
console.log(r2.returnValue); // "10"

// 常用对数
var r3 = JSON.parse(VDS.evalMath("log10(1000000)"));
console.log(r3.returnValue); // "6"

// 换底公式验证
var r4 = JSON.parse(VDS.evalMath("log(2, 8)"));
console.log(r4.returnValue); // "3"

// 复利计算：年利率 r，期数 n，本金 P，终值 A = P * e^(r*n)
var r5 = JSON.parse(VDS.evalMathWithArgs("P * exp(r * n)", JSON.stringify({P: 10000, r: 0.05, n: 10})));
console.log("终值:", r5.returnValue);"""
        ),
        ApiMethod(
            name = "幂与开方",
            signature = "sqrt(x), root(n, x), x^y",
            description = """幂运算与开方：

• x^y       — 幂运算（x 的 y 次方），等价于 Math.pow(x, y)
• sqrt(x)   — 平方根，等价于 x^0.5
• root(n,x) — n 次方根，等价于 x^(1/n)
• abs(x)    — 绝对值（取模）""",
            jsExample = """// 平方根
var r = JSON.parse(VDS.evalMath("sqrt(2)"));
console.log(r.returnValue); // "1.41421356237310"

// 立方根
var r2 = JSON.parse(VDS.evalMath("root(3, 27)"));
console.log(r2.returnValue); // "3"

// 幂运算
var r3 = JSON.parse(VDS.evalMath("2^10"));
console.log(r3.returnValue); // "1024"

// 绝对值
var r4 = JSON.parse(VDS.evalMath("abs(-3.14)"));
console.log(r4.returnValue); // "3.14"

// 勾股定理：斜边 c = sqrt(a² + b²)
var r5 = JSON.parse(VDS.evalMathWithArgs("sqrt(a^2 + b^2)", JSON.stringify({a: 3, b: 4})));
console.log("斜边:", r5.returnValue); // "5"""""
        ),
        ApiMethod(
            name = "取整与取余",
            signature = "floor(x), ceil(x), round(x), int(x), frac(x), mod(x, y)",
            description = """取整与取余函数：

• floor(x)    — 向下取整（地板函数）
• ceil(x)     — 向上取整（天花板函数）
• round(x)    — 四舍五入取整
• int(x)      — 截断取整（朝零方向）
• frac(x)     — 取小数部分（x - int(x)）
• mod(x, y)   — 取余（x mod y）""",
            jsExample = """var r1 = JSON.parse(VDS.evalMath("floor(3.7)"));   // "3"
var r2 = JSON.parse(VDS.evalMath("ceil(3.2)"));    // "4"
var r3 = JSON.parse(VDS.evalMath("round(3.567)"));  // "4"
var r4 = JSON.parse(VDS.evalMath("frac(3.75)"));   // "0.75"
var r5 = JSON.parse(VDS.evalMath("mod(17, 5)"));   // "2"

console.log(r1.returnValue, r2.returnValue, r3.returnValue);"""
        ),
        ApiMethod(
            name = "统计函数",
            signature = "min(a,b,...), max(a,b,...), avg(a,b,...), sum(a,b,...)",
            description = """统计与聚合函数，支持多参数（变参）：

• min(a, b, ...)  — 多参数最小值
• max(a, b, ...)  — 多参数最大值
• avg(a, b, ...)  — 算术平均值
• sum(a, b, ...)  — 多参数求和
• med(a, b, ...)  — 中位数
• var(a, b, ...)  — 样本方差
• std(a, b, ...)  — 样本标准差""",
            jsExample = """var r1 = JSON.parse(VDS.evalMath("min(3, 1, 4, 1, 5, 9, 2, 6)"));
console.log(r1.returnValue); // "1"

var r2 = JSON.parse(VDS.evalMath("max(3, 1, 4, 1, 5, 9, 2, 6)"));
console.log(r2.returnValue); // "9"

var r3 = JSON.parse(VDS.evalMath("avg(10, 20, 30, 40, 50)"));
console.log(r3.returnValue); // "30"

// 成绩分析
var scores = [85, 92, 78, 96, 88];
var scoreExpr = "avg(" + scores.join(",") + ")";
var r4 = JSON.parse(VDS.evalMath(scoreExpr));
console.log("平均分:", r4.returnValue);"""
        ),
        ApiMethod(
            name = "内置常量",
            signature = "pi, e, [phi], [Inf], [NaN]",
            description = """mXparser 内置数学常量：

• pi      — 圆周率 π ≈ 3.14159265358979
• e       — 自然常数 ≈ 2.71828182845905
• [phi]   — 黄金比例 φ ≈ 1.61803398874989
• [Inf]   — 正无穷大（Infinity）
• [NaN]   — 非数字（NaN，一般不用于计算）

注意：[phi]、[Inf]、[NaN] 使用中括号包裹语法。""",
            jsExample = """// 圆周率
var r1 = JSON.parse(VDS.evalMath("pi"));
console.log(r1.returnValue); // "3.14159265358979"

// 自然常数
var r2 = JSON.parse(VDS.evalMath("e"));
console.log(r2.returnValue); // "2.71828182845905"

// 黄金比例
var r3 = JSON.parse(VDS.evalMath("[phi]"));
console.log(r3.returnValue); // "1.61803398874989"

// 圆面积（半径 = 5）
var r4 = JSON.parse(VDS.evalMath("pi * 5^2"));
console.log("圆面积:", r4.returnValue);

// 欧拉公式验证：e^(i*pi) + 1 ≈ 0（实部）
var r5 = JSON.parse(VDS.evalMath("e^pi - pi^e")); // 约 0.685
console.log(r5.returnValue);"""
        )
    )),

    ApiGroup("使用场景示例", Icons.Filled.Book, listOf(
        ApiMethod(
            name = "公共存储目录创建",
            signature = "VDS.hasAllFilesAccess + VDS.mkdirsInfo + VDS.writeFileInfo",
            description = "在 /storage/emulated/0 公共目录创建应用目录时，先确认所有文件访问权限，再使用返回 JSON 的 Info 系列接口执行文件操作。这样能区分权限未授予、父目录不可写、路径被解析到其他位置等问题。",
            jsExample = """var root = VDS.getExternalStorageRoot() || "/storage/emulated/0";
var dir = root + "/UNTBIGIN";

function ensurePublicDir() {
    if (!VDS.hasAllFilesAccess()) {
        VDS.openAllFilesAccessSettings();
        VDS.showAlert("需要授权", "请开启所有文件访问权限，返回后再次点击创建按钮。");
        return;
    }

    var dirResult = JSON.parse(VDS.mkdirsInfo(dir + "/download"));
    var dataResult = JSON.parse(VDS.mkdirsInfo(dir + "/userdata"));
    var fileResult = JSON.parse(VDS.writeFileInfo(
        dir + "/userdata/created-by-vds.txt",
        "created at " + new Date().toISOString()
    ));

    console.log("download:", dirResult);
    console.log("userdata:", dataResult);
    console.log("file:", fileResult);

    if (dirResult.success && dataResult.success && fileResult.success) {
        VDS.showToast("公共目录创建成功");
    } else {
        VDS.showAlert("创建失败", JSON.stringify({dirResult, dataResult, fileResult}, null, 2));
    }
}

ensurePublicDir();"""
        ),
        ApiMethod(
            name = "科学计算场景",
            signature = "VDS.evalMath / VDS.evalMathWithArgs",
            description = """mXparser 适用于需要在 JS 层发起高精度数学运算但不希望引入额外 JS 库的场景：

• 理工科公式计算（物理、化学、工程）
• 金融计算（复利、摊还、风险模型）
• 数据统计与聚合
• 用户输入数学表达式的动态求值（计算器、公式编辑器）
• 游戏内数值公式（伤害公式、概率计算）

注意：mXparser 不支持矩阵/向量运算，复数支持有限。大规模数值密集型场景建议配合 V8 会话引擎使用。""",
            jsExample = """// 场景 1：贷款月还款额（等额还款公式）
// M = P * r(1+r)^n / ((1+r)^n - 1)
var P = 500000; // 本金
var annual = 0.045; // 年利率
var years = 30;     // 还款年限

var expr = "P * r * (1+r)^n / ((1+r)^n - 1)";
var args = JSON.stringify({ P: P, r: annual / 12, n: years * 12 });
var r = JSON.parse(VDS.evalMathWithArgs(expr, args));
console.log("月还款额:", r.returnValue, "元");

// 场景 2：BMI 计算
var bmi = JSON.parse(VDS.evalMathWithArgs(
    "weight / (height / 100)^2",
    JSON.stringify({weight: 70, height: 175})
));
console.log("BMI:", bmi.returnValue);

// 场景 3：动态求值用户输入
function calcUserInput(inputStr) {
    var result = JSON.parse(VDS.evalMath(inputStr));
    if (result.success) {
        VDS.showToast("结果: " + result.returnValue);
    } else {
        VDS.showToast("表达式错误: " + result.error);
    }
}
calcUserInput("sin(pi/2) + log10(100)");"""
        ),
        ApiMethod(
            name = "与 V8 引擎协作",
            signature = "VDS.evalMath + VDS.runV8 / VDS.evalV8Session",
            description = """mXparser 与 V8 引擎各有侧重，可协作使用：

mXparser 优势：
• 无沙盒启动开销，首次调用延迟极低（< 1ms）
• 无需检查 isV8Available()，兼容所有 Android 版本
• 专为数学表达式优化，语法更简洁（直接写 "pi * r^2"）

V8 优势：
• 支持完整 JS 语法（循环、条件、数组、闭包等）
• 有状态会话可累积变量
• 适合复杂算法逻辑

推荐策略：纯数学公式 → mXparser；含业务逻辑的脚本 → V8 会话。""",
            jsExample = """// 协作示例：用 mXparser 做公式计算，用 V8 处理业务逻辑

// Step 1：mXparser 高效计算物理量（无版本限制）
var velocity = JSON.parse(VDS.evalMathWithArgs(
    "sqrt(2 * g * h)",
    JSON.stringify({g: 9.8, h: 45})
));

// Step 2：若 V8 可用，用会话引擎做进一步数据处理
if (VDS.isV8Available()) {
    VDS.createV8Session("physics");
    VDS.evalV8Session("physics",
        `var v = ${'$'}{velocity.returnValue};
         var results = [v, v * 0.9, v * 0.8]; // 不同阻力系数
         JSON.stringify(results);`,
        "onPhysicsResult"
    );
} else {
    // 退回到纯 mXparser 计算
    VDS.showToast("终端速度: " + velocity.returnValue + " m/s");
}

function onPhysicsResult(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) {
        var speeds = JSON.parse(r.returnValue);
        console.log("速度列表:", speeds.join(", ") + " m/s");
    }
}"""
        )
    ))
)

// ─── Apache Commons JEXL3 脚本引擎 Runtime Data ───────────────────────────────

private val JEXL_GROUPS = listOf(
    ApiGroup("引擎概览", Icons.Filled.Settings, listOf(
        ApiMethod(
            name = "概览",
            signature = "Apache Commons JEXL3 — 内置 JEXL3 脚本运行时（v3.3）",
            description = """运行时：Apache Commons JEXL3（3.3），内置于 VDS Bridge，零依赖零配置。

原理：基于 AST（抽象语法树）纯解释执行，语法为 JavaScript/Java 混合风格（ES5 子集），零字节码生成，完全兼容 Android ART，无动态类加载限制。


核心特性：
• 语法类 JS：变量声明（var）、函数定义、条件分支、for/while 循环、算术、字符串操作
• MapContext 变量注入：可通过 varsJson 参数将任意 Java/Kotlin 对象传入脚本
• 内置 print(x) / println(x) 辅助函数，输出收录于 output 字段
• 线程安全：JexlEngine 单例共享，Expression/Script 评估线程安全
• 持久化会话（JexlSession）：多次 evalJexlSession 共享 MapContext 变量空间
• AST 缓存 512 条，重复执行同一脚本无需重新解析，性能优异

引擎模式对比：
• 无状态执行（runJexl / runJexlAsync）：每次调用独立沙箱，执行完毕自动回收作用域
• 持久化会话（createJexlSession / evalJexlSession）：多次 eval 共享同一 MapContext

退出时调用 bridge.destroyJexlEngine() 清理线程池与所有活跃会话。""",
            jsExample = """// 检查 JEXL3 引擎信息
var info = JSON.parse(VDS.getJexlEngineInfo());
console.log("引擎:", info.engine);     // Apache Commons JEXL3
console.log("版本:", info.version);    // 3.3
console.log("语法:", info.syntax);
console.log("活跃会话:", JSON.stringify(info.sessions));"""
        )
    )),

    ApiGroup("无状态脚本执行", Icons.Filled.PlayArrow, listOf(
        ApiMethod(
            name = "runJexl",
            signature = "VDS.runJexl(code, callbackFn?, varsJson?) → JSON String",
            description = """同步执行 JEXL3 脚本，阻塞等待执行完成后返回结果载荷（最长 30s）。执行期间 JS 主线程挂起，适合快速轻量操作；耗时操作请改用 runJexlAsync。

返回 JSON 载荷字段：
• success      — Boolean，脚本是否执行成功
• output       — 脚本中 print() / println() 的标准输出内容
• returnValue  — 脚本最后一条表达式的计算结果（字符串化）
• error        — 执行失败时的错误信息（含行列号）

变量注入：将 varsJson 传入一个 JSON 对象字符串，脚本内可直接按变量名引用。""",
            params = listOf(
                "code" to "JEXL3 脚本代码字符串",
                "callbackFn" to "可选，结果回调 JS 函数名",
                "varsJson" to "可选，变量注入 JSON 对象字符串，例如 \"{\\\"x\\\":10}\""
            ),
            returnType = "JSON 字符串：{ success, output, returnValue, error }",
            jsExample = """// 基础算术
var r = JSON.parse(VDS.runJexl("var n = 6 * 7; n"));
console.log(r.returnValue); // "42"

// 字符串拼接 + 变量注入
var r2 = JSON.parse(VDS.runJexl(
    "greeting + ' ' + name",
    "",
    JSON.stringify({ greeting: "Hello", name: "JEXL3" })
));
console.log(r2.returnValue); // "Hello JEXL3"

// 使用 print 输出
var r3 = JSON.parse(VDS.runJexl(`
    for (var i = 1; i <= 5; i++) {
        println("第 " + i + " 次循环");
    }
    "done"
`));
console.log(r3.output);
console.log(r3.returnValue); // "done"

// 带回调函数
VDS.runJexl("Math:sqrt(144)", "onResult");
function onResult(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) console.log("结果:", r.returnValue); // "12"
}"""
        ),
        ApiMethod(
            name = "runJexlAsync",
            signature = "VDS.runJexlAsync(code, callbackFn, varsJson?)",
            description = """异步执行 JEXL3 脚本，立即返回，不阻塞 JS 主线程。脚本在独立线程池（core=2, max=6）中执行，完成（或超时/异常）后通过回调函数将结果载荷传回 JS 上下文。

适用于耗时计算、循环密集型操作，避免 ANR。回调参数与 runJexl 返回值格式完全相同。""",
            params = listOf(
                "code" to "JEXL3 脚本代码字符串",
                "callbackFn" to "结果回调 JS 函数名（必填）",
                "varsJson" to "可选，变量注入 JSON 对象字符串"
            ),
            jsExample = """VDS.runJexlAsync(`
    var sum = 0;
    for (var i = 1; i <= 1000000; i++) {
        sum = sum + i;
    }
    sum
`, "onJexlDone");

function onJexlDone(jsonStr) {
    var r = JSON.parse(jsonStr);
    if (r.success) {
        VDS.showToast("计算结果: " + r.returnValue);
    } else {
        console.error("JEXL 错误:", r.error);
    }
}"""
        )
    )),

    ApiGroup("持久化会话", Icons.Filled.Sync, listOf(
        ApiMethod(
            name = "createJexlSession",
            signature = "VDS.createJexlSession(sessionId, varsJson?) → Boolean",
            description = """创建一个具名持久化 JEXL3 会话（Named Persistent Session）。会话内声明的变量在多次 evalJexlSession 调用间共享，适合多步骤计算、游戏状态机、有状态业务流程等场景。

• 同一 sessionId 已存在时返回 false（不覆盖）
• 活跃会话总数达到上限时返回 false
• 使用完毕后务必调用 closeJexlSession 释放资源""",
            params = listOf(
                "sessionId" to "自定义会话唯一标识符",
                "varsJson" to "可选，会话初始变量 JSON 对象字符串"
            ),
            returnType = "Boolean：true = 创建成功，false = 已存在或超出上限",
            jsExample = """// 创建带初始变量的会话
VDS.createJexlSession("counter", JSON.stringify({ count: 0, step: 1 }));

// 在会话中累加
VDS.evalJexlSession("counter", "count = count + step; count", "onCount");
VDS.evalJexlSession("counter", "count = count + step; count", "onCount");

function onCount(jsonStr) {
    var r = JSON.parse(jsonStr);
    VDS.showToast("当前计数: " + r.returnValue);
}"""
        ),
        ApiMethod(
            name = "evalJexlSession",
            signature = "VDS.evalJexlSession(sessionId, code, callbackFn?) → JSON String",
            description = """在指定 JEXL3 会话中执行脚本代码，共享会话变量空间。线程安全：同一会话的并发 eval 调用会串行排队执行。

会话不存在时返回错误 JSON，错误信息提示需先调用 createJexlSession()。""",
            params = listOf(
                "sessionId" to "目标会话 ID",
                "code" to "JEXL3 脚本代码字符串",
                "callbackFn" to "可选，结果回调 JS 函数名"
            ),
            returnType = "JSON 字符串：{ success, output, returnValue, error }",
            jsExample = """// 多步骤计算示例
VDS.createJexlSession("calc", JSON.stringify({ x: 10 }));

// Step 1：修改变量
var r1 = JSON.parse(VDS.evalJexlSession("calc", "x = x * x; x"));
console.log(r1.returnValue); // "100"

// Step 2：在同一会话中继续计算
var r2 = JSON.parse(VDS.evalJexlSession("calc", "x + 55"));
console.log(r2.returnValue); // "155"（x 已变为 100）

// 用完关闭
VDS.closeJexlSession("calc");"""
        ),
        ApiMethod(
            name = "closeJexlSession",
            signature = "VDS.closeJexlSession(sessionId) → Boolean",
            description = """关闭并销毁指定 JEXL3 会话，释放 MapContext 变量空间与输出缓冲区。关闭后再次调用 evalJexlSession 将返回错误。

返回 true 表示成功关闭，false 表示会话 ID 不存在。""",
            params = listOf("sessionId" to "待关闭的会话 ID"),
            returnType = "Boolean：true = 关闭成功，false = 会话不存在",
            jsExample = """VDS.createJexlSession("mySession", "{}");
// ... 使用会话 ...
var ok = VDS.closeJexlSession("mySession");
if (ok) console.log("会话已释放");"""
        )
    )),

    ApiGroup("引擎诊断", Icons.Filled.Build, listOf(
        ApiMethod(
            name = "getJexlEngineInfo",
            signature = "VDS.getJexlEngineInfo() → JSON String",
            description = """采集 JEXL3 引擎的实时运行时状态快照，序列化为 JSON 返回。包含引擎名称与版本、语法描述、执行原理、print 函数支持、当前活跃会话列表、最大会话数、超时配置等。主要用于调试与运维诊断。""",
            returnType = "JSON：{ engine, version, syntax, principle, print, sessions, maxSessions, timeoutSecs }",
            jsExample = """var info = JSON.parse(VDS.getJexlEngineInfo());
console.log("引擎名称:", info.engine);      // Apache Commons JEXL3
console.log("版本号:",   info.version);     // 3.3
console.log("执行原理:", info.principle);
console.log("活跃会话:", JSON.stringify(info.sessions));
console.log("最大会话:", info.maxSessions);
console.log("超时(s):", info.timeoutSecs);"""
        )
    )),

    ApiGroup("JEXL3 语法速查", Icons.Filled.MenuBook, listOf(
        ApiMethod(
            name = "JEXL3 语法参考",
            signature = "语法风格：JavaScript / Java 混合（ES5 子集）",
            description = """JEXL3 核心语法速查：

变量与赋值：
  var x = 10;
  var name = "Alice";

算术运算：
  +  -  *  /  %         — 标准四则运算与取模
  ^  **                 — 幂运算（两种写法均支持）

比较与逻辑：
  ==  !=  <  >  <=  >=  — 比较运算符
  &&  ||  !              — 逻辑运算符
  =~  !~                 — 正则匹配 / 不匹配

条件分支：
  if (x > 0) { ... } else { ... }
  x > 0 ? "正" : "负"   — 三元运算符

循环：
  for (var i = 0; i < 10; i++) { ... }
  while (condition) { ... }
  foreach (item : list) { ... }   — JEXL 特有 foreach

函数定义：
  var add = function(a, b) { return a + b; };
  add(3, 4)   // 7

Java 静态方法调用：
  Math:sqrt(144)         // 12.0（冒号调用静态方法）
  Math:max(10, 20)       // 20
  Integer:parseInt("42") // 42

字符串操作：
  "hello".toUpperCase()  // "HELLO"
  "abc".length()         // 3
  "hello world".contains("world") // true
  "a,b,c".split(",")

数组与 Map：
  [1, 2, 3]              — 数组字面量
  { "key": "value" }     — Map 字面量
  arr.size()             — 获取长度

内置辅助函数（VDS 注入）：
  print(x)               — 输出不换行
  println(x)             — 输出并换行""",
            jsExample = """// 综合示例：Fibonacci 数列
var r = JSON.parse(VDS.runJexl(`
    var a = 0; var b = 1;
    var result = [];
    for (var i = 0; i < 10; i++) {
        result.add(a);
        var tmp = a + b;
        a = b;
        b = tmp;
    }
    result
`));
console.log(r.returnValue); // "[0, 1, 1, 2, 3, 5, 8, 13, 21, 34]"

// 调用 Java 静态方法
var r2 = JSON.parse(VDS.runJexl("Math:round(Math:sqrt(2) * 1000) / 1000.0"));
console.log(r2.returnValue); // "1.414"

// 变量注入 + 函数调用
var r3 = JSON.parse(VDS.runJexl(
    "var greet = function(n) { return 'Hi, ' + n + '!'; }; greet(username)",
    "",
    JSON.stringify({ username: "VDS" })
));
console.log(r3.returnValue); // "Hi, VDS!"
"""
        ),
        ApiMethod(
            name = "JEXL3 vs 其他引擎",
            signature = "引擎选型对比参考",
            description = """JEXL3 与其他内置引擎的定位对比：

JEXL3 优势：
• 零字节码 / 零 DEX 热加载，ART 兼容性最优，不受系统热加载限制
• 语法最接近 JS（var、for、while、function、三元运算符）
• 可通过 MapContext 安全注入任意 Java/Kotlin 对象，隔离性好
• 启动开销极低，适合频繁调用的轻量计算场景
• AST 缓存机制，重复执行同脚本性能接近 JIT

与 BeanShell（Java 引擎）对比：
  JEXL3 — 沙箱隔离更强，语法更简洁；BeanShell 支持完整 Java 语法
与 LuaJ 对比：
  JEXL3 — 语法对 JS 开发者更友好；Lua 有更完整的标准库
与 Rhino / V8 对比：
  JEXL3 — ART 兼容性更优；Rhino/V8 支持完整 ECMAScript 标准
与 mXparser 对比：
  JEXL3 — 支持完整编程逻辑；mXparser 专精高精度数学表达式

推荐策略：
  纯数学公式          → mXparser
  需要完整 Java API   → BeanShell（runJava）
  完整 ECMAScript     → V8 / Rhino
  轻量逻辑 + 对象注入 → JEXL3（runJexl）""",
            jsExample = """// JEXL3 与 mXparser 协作示例
// Step 1：mXparser 计算复杂数学公式
var mathResult = JSON.parse(VDS.runMxParser("sin(pi/6) + cos(pi/3)"));
var val1 = parseFloat(mathResult.returnValue);

// Step 2：JEXL3 处理业务逻辑
var r = JSON.parse(VDS.runJexl(
    "val > 0.9 ? 'Pass' : 'Fail'",
    "",
    JSON.stringify({ val: val1 })
));
VDS.showToast("结果: " + r.returnValue);"""
        )
    ))
)

// ─── Thymeleaf 模板渲染引擎 Runtime Data ───────────────────────────────────────


// ─── JUEL（Java Unified EL）Runtime Data ─────────────────────────────────────

private val JUEL_GROUPS = listOf(
    ApiGroup("引擎概览", Icons.Filled.Link, listOf(
        ApiMethod(
            name = "概览",
            signature = "JUEL — 内置 Java Unified EL 运行时（v2.2.7）",
            description = """运行时：JUEL 2.2.7（de.odysseus.juel），内置于 VDS Bridge，零依赖零配置。

原理：标准 Java 统一表达式语言（JSR-341）独立实现，纯 AST 树解析与反射读取，无动态编译，无字节码生成，完全兼容 Android ART。

核心特性：
• EL 2.2 完整语法：${'$'}{expr} 与 #{'$'}{expr} 两种形式均支持
• 算术：+、-、*、/、div、mod、%
• 比较：==、eq、!=、ne、<、lt、>、gt、<=、le、>=、ge
• 逻辑：&&、and、||、or、!、not
• 三元：condition ? a : b；Elvis：condition ?: b
• 属性访问：bean.property；下标：list[0]、map['key']
• 方法调用：obj.method(args)
• empty 操作符：empty list
• 通过 varsJson 注入任意 Java/Kotlin 对象，表达式内直接访问属性和方法

会话模式：
• 无状态执行（runJuel / runJuelAsync）：每次调用独立 SimpleContext，执行完毕自动回收
• 持久化会话（createJuelSession / evalJuelSession）：多次 eval 共享同一 SimpleContext 变量空间

适用场景：模板占位符求值、配置表达式、业务规则引擎、数据绑定表达式验证。

退出时调用 bridge.destroyJuelEngine() 清理线程池与所有活跃会话。""",
            jsExample = """// 检查 JUEL 引擎信息
var info = JSON.parse(VDS.getJuelEngineInfo());
console.log("引擎:", info.engine);     // JUEL (Java Unified EL)
console.log("版本:", info.version);   // 2.2.7
console.log("超时:", info.timeoutSecs + "s");"""
        )
    )),
    ApiGroup("无状态执行", Icons.Filled.PlayArrow, listOf(
        ApiMethod(
            name = "runJuel",
            signature = "VDS.runJuel(expression, callbackFn?, varsJson?) → JSON String",
            description = """同步执行一条 JUEL EL 表达式，阻塞等待执行完成后返回结果载荷（最长 30s）。执行期间 JS 主线程挂起，适合快速轻量求值；耗时操作请改用 runJuelAsync。

表达式格式：支持 ${'$'}{...}、#{...} 包裹形式，也可直接写裸表达式（引擎自动补全 ${'$'}{...}）。""",
            params = listOf(
                "expression" to "EL 表达式字符串，如 ${'$'}{1+1} 或直接写 1+1",
                "callbackFn" to "（可选）回调函数名，若非空则异步回调结果，同时同步返回",
                "varsJson"   to "（可选）JSON 字符串，键值对将注入为表达式变量"
            ),
            jsExample = """// 简单算术
var r = JSON.parse(VDS.runJuel("${'$'}{6 * 7}"));
console.log(r.returnValue); // "42"

// 裸表达式（自动补 ${'$'}{}）
var r2 = JSON.parse(VDS.runJuel("2 + 3 * 4"));
console.log(r2.returnValue); // "14"

// 注入变量后访问
var r3 = JSON.parse(VDS.runJuel(
    "${'$'}{greeting.concat(' ').concat(name)}",
    "",
    JSON.stringify({ greeting: "Hello", name: "JUEL" })
));
console.log(r3.returnValue); // "Hello JUEL"

// 三元表达式
var r4 = JSON.parse(VDS.runJuel("${'$'}{score >= 60 ? '及格' : '不及格'}", "",
    JSON.stringify({ score: 85 })));
console.log(r4.returnValue); // "及格"

// 方法调用
var r5 = JSON.parse(VDS.runJuel("${'$'}{text.toUpperCase()}", "",
    JSON.stringify({ text: "hello" })));
console.log(r5.returnValue); // "HELLO"

// print 输出捕获
var r6 = JSON.parse(VDS.runJuel("${'$'}{print('value=')}" + "${'$'}{x * 2}", "",
    JSON.stringify({ x: 21 })));
console.log(r6.output);      // "value="
console.log(r6.returnValue); // "42"

// 带回调
VDS.runJuel("${'$'}{3.14 * r * r}", "onResult",
    JSON.stringify({ r: 5 }));
function onResult(json) {
    var r = JSON.parse(json);
    console.log(r.returnValue); // "78.5"
}"""
        ),
        ApiMethod(
            name = "runJuelAsync",
            signature = "VDS.runJuelAsync(expression, callbackFn, varsJson?)",
            description = """异步执行一条 JUEL EL 表达式，立即返回，不阻塞 JS 主线程。表达式在独立线程池（core=2, max=6）中执行，完成（或超时/异常）后通过回调函数将结果载荷传回 JS 上下文。

适用于需要注入复杂 Java 对象后进行耗时属性遍历的场景，避免 ANR。回调参数与 runJuel 返回值格式完全相同。""",
            params = listOf(
                "expression" to "EL 表达式字符串",
                "callbackFn" to "必填回调函数名",
                "varsJson"   to "（可选）JSON 字符串，键值对将注入为表达式变量"
            ),
            jsExample = """VDS.runJuelAsync(
    "${'$'}{items.size()}",
    "onCount",
    JSON.stringify({ items: [1,2,3,4,5] })
);
function onCount(json) {
    var r = JSON.parse(json);
    if (r.success) console.log("元素个数:", r.returnValue);
    else           console.error("错误:", r.error);
}"""
        )
    )),
    ApiGroup("持久化会话", Icons.Filled.Sync, listOf(
        ApiMethod(
            name = "createJuelSession",
            signature = "VDS.createJuelSession(sessionId, varsJson?) → Boolean",
            description = """创建一个持久化 JUEL 会话，返回 true 表示创建成功。

会话维护一个共享的 SimpleContext 变量空间，多次 evalJuelSession 调用可累积副作用（如通过 set() 更新变量）。最多同时存在 16 个会话。""",
            params = listOf(
                "sessionId" to "会话唯一标识符（字符串），重复 ID 返回 false",
                "varsJson"  to "（可选）初始化变量 JSON 字符串"
            ),
            jsExample = """var ok = VDS.createJuelSession("mySession",
    JSON.stringify({ x: 10, prefix: "val" }));
console.log(ok); // true"""
        ),
        ApiMethod(
            name = "evalJuelSession",
            signature = "VDS.evalJuelSession(sessionId, expression, callbackFn?) → JSON String",
            description = """在指定会话中执行一条 EL 表达式，共享会话的 SimpleContext 变量空间。

注意：EL 标准本身不支持赋值语句（x = x + 1），若需在会话间更新变量，请在 JS 端用 VDS.runJuel 注入新值后重新 eval，或配合原生变量注入使用。""",
            params = listOf(
                "sessionId"  to "已创建的会话 ID",
                "expression" to "EL 表达式字符串",
                "callbackFn" to "（可选）回调函数名"
            ),
            jsExample = """VDS.createJuelSession("calc", JSON.stringify({ a: 3, b: 4 }));

// 勾股定理
var r = JSON.parse(VDS.evalJuelSession("calc",
    "${'$'}{Math.sqrt(a*a + b*b)}"));
console.log(r.returnValue); // "5.0"

// 字符串操作
var r2 = JSON.parse(VDS.evalJuelSession("calc",
    "${'$'}{prefix.concat(a)}",
    "",  // callbackFn 为空
));"""
        ),
        ApiMethod(
            name = "closeJuelSession",
            signature = "VDS.closeJuelSession(sessionId) → Boolean",
            description = "关闭并销毁指定 JUEL 会话，释放其 SimpleContext 与输出缓冲区，返回 true 表示成功（会话存在且已关闭）。",
            params = listOf("sessionId" to "要关闭的会话 ID"),
            jsExample = """var closed = VDS.closeJuelSession("calc");
console.log(closed); // true"""
        ),
        ApiMethod(
            name = "getJuelEngineInfo",
            signature = "VDS.getJuelEngineInfo() → JSON String",
            description = "返回 JUEL 引擎的当前状态信息，包含版本、语法说明、活跃会话列表、最大会话数和超时配置。",
            jsExample = """var info = JSON.parse(VDS.getJuelEngineInfo());
console.log(info.engine);      // JUEL (Java Unified EL)
console.log(info.version);     // 2.2.7
console.log(info.sessions);    // [] 或 ["s1", "s2", ...]
console.log(info.maxSessions); // 16
console.log(info.timeoutSecs); // 30"""
        )
    )),
    ApiGroup("EL 语法速查", Icons.Filled.MenuBook, listOf(
        ApiMethod(
            name = "EL 表达式语法",
            signature = "JUEL EL 2.2（JSR-341）语法参考",
            description = """── 基础语法 ──────────────────────────────────────────
表达式包裹：  ${'$'}{expr}   或   #{expr}
裸表达式：    引擎自动补 ${'$'}{...}

── 字面量 ────────────────────────────────────────────
整数：    ${'$'}{42}
浮点：    ${'$'}{3.14}
字符串：  ${'$'}{'hello'} 或 ${'$'}{"hello"}
布尔：    ${'$'}{true}   ${'$'}{false}
空值：    ${'$'}{null}

── 算术运算 ──────────────────────────────────────────
${'$'}{a + b}   ${'$'}{a - b}   ${'$'}{a * b}
${'$'}{a / b}   ${'$'}{a div b}   （同等）
${'$'}{a % b}   ${'$'}{a mod b}   （同等）

── 比较运算 ──────────────────────────────────────────
${'$'}{a == b}  ${'$'}{a eq b}
${'$'}{a != b}  ${'$'}{a ne b}
${'$'}{a < b}   ${'$'}{a lt b}
${'$'}{a > b}   ${'$'}{a gt b}
${'$'}{a <= b}  ${'$'}{a le b}
${'$'}{a >= b}  ${'$'}{a ge b}

── 逻辑运算 ──────────────────────────────────────────
${'$'}{a && b}  ${'$'}{a and b}
${'$'}{a || b}  ${'$'}{a or b}
${'$'}{!a}      ${'$'}{not a}

── 条件与 Elvis ──────────────────────────────────────
${'$'}{cond ? a : b}
${'$'}{value ?: defaultVal}  （value 为 null/false 时取 default）

── 属性与下标访问 ────────────────────────────────────
${'$'}{bean.property}         → bean.getProperty()
${'$'}{list[0]}               → list.get(0)
${'$'}{map['key']}            → map.get("key")
${'$'}{map.key}               → 同上

── 方法调用 ──────────────────────────────────────────
${'$'}{str.toUpperCase()}
${'$'}{str.contains('el')}
${'$'}{str.length()}
${'$'}{list.size()}
${'$'}{obj.method(arg1, arg2)}

── empty 操作符 ──────────────────────────────────────
${'$'}{empty list}   → list 为 null/空集合/空字符串时为 true

── 与其他引擎对比 ────────────────────────────────────
JUEL    — 标准 Java EL，单表达式求值，无多语句脚本块
JEXL3   — 支持完整脚本（变量赋值、循环、函数定义）
BeanShell — 支持完整 Java 语法多行脚本
Rhino   — ECMAScript 5.1 完整 JS 运行时""",
            jsExample = """// 综合示例：用户信息处理
var user = { name: "Alice", age: 28, scores: [90, 85, 92] };

// 属性访问
var r1 = JSON.parse(VDS.runJuel("${'$'}{user.name}", "",
    JSON.stringify({ user: user })));
// returnValue: "Alice"

// 方法调用
var r2 = JSON.parse(VDS.runJuel("${'$'}{user.name.toLowerCase()}", "",
    JSON.stringify({ user: user })));
// returnValue: "alice"

// 条件判断
var r3 = JSON.parse(VDS.runJuel("${'$'}{user.age >= 18 ? '成年' : '未成年'}", "",
    JSON.stringify({ user: user })));
// returnValue: "成年"

// empty 操作符
var r4 = JSON.parse(VDS.runJuel("${'$'}{empty items}", "",
    JSON.stringify({ items: [] })));
// returnValue: "true" """
        )
    ))
)

private val THYMELEAF_GROUPS = listOf(
    ApiGroup("引擎概览", Icons.Filled.Language, listOf(
        ApiMethod(
            name = "概览",
            signature = "Thymeleaf 3 — 内置 HTML 模板渲染运行时（v3.1.3.RELEASE）",
            description = """运行时：Thymeleaf 3.1.3.RELEASE，纯 Java 编写的 HTML 标签模板引擎。

核心机制：基于字符串与 DOM 树解析，零字节码生成、零 DEX 热加载，完全兼容 Android ART。


标准方言（部分）：
  th:text="${'$'}{expr}"   — 文本替换（HTML 转义）
  th:utext="${'$'}{expr}"  — 文本替换（不转义）
  th:if / th:unless    — 条件渲染
  th:each="x : ${'$'}{list}" — 循环
  th:attr="href=${'$'}{url}" — 属性绑定
  th:class / th:style   — 类与样式
  th:fragment / th:replace — 片段复用""",
            jsExample = """// 渲染简单 HTML 片段
var r = JSON.parse(VDS.runThymeleaf(
    "<p th:text=\"${'$'}{greeting} + ' ' + ${'$'}{name}\">x</p>",
    "",
    JSON.stringify({greeting:"Hello", name:"World"})
));
console.log(r.returnValue); // <p>Hello World</p>

// 检查引擎信息
var info = JSON.parse(VDS.getThymeleafEngineInfo());
console.log(info.engine);   // Thymeleaf
console.log(info.version);  // 3.1.3.RELEASE"""
        )
    )),
    ApiGroup("同步渲染", Icons.Filled.Schedule, listOf(
        ApiMethod(
            name = "runThymeleaf",
            signature = "VDS.runThymeleaf(template, callbackFn?, varsJson?) → JSON 字符串",
            description = """同步渲染一段 Thymeleaf 模板（最长 30s），阻塞等待结果。""",
            returnType = "JSON 字符串：{success, output, returnValue, error}",
            params = listOf(
                "template"   to "Thymeleaf 模板字符串",
                "callbackFn" to "可选 JS 回调函数名（同步调用传空字符串即可）",
                "varsJson"   to "变量 JSON 对象字符串（可空）"
            ),
            jsExample = """// 循环渲染列表
var tpl = `<ul>
  <li th:each="item : ${'$'}{items}" th:text="${'$'}{item}">x</li>
</ul>`;
var r = JSON.parse(VDS.runThymeleaf(
    tpl,
    "",
    JSON.stringify({items: ["苹果","香蕉","橘子"]})
));
console.log(r.returnValue);

// 条件渲染（内联模式 [[...]]）
var tpl2 = "<p>[[${'$'}{name}]] 你好，今天是 [[${'$'}{day}]]。</p>";
var r2 = JSON.parse(VDS.runThymeleaf(
    tpl2,
    "",
    JSON.stringify({name:"小明", day:"周三"})
));
console.log(r2.returnValue); // <p>小明 你好，今天是 周三。</p>"""
        )
    )),
    ApiGroup("异步渲染", Icons.Filled.Schedule, listOf(
        ApiMethod(
            name = "runThymeleafAsync",
            signature = "VDS.runThymeleafAsync(template, callbackFn, varsJson?) → void",
            description = """异步渲染 Thymeleaf 模板，立即返回，不阻塞 JS 主线程。完成后回调函数将收到结果 JSON。""",
            returnType = "void（结果通过回调返回）",
            params = listOf(
                "template"   to "Thymeleaf 模板字符串",
                "callbackFn" to "JS 回调函数名（必填）",
                "varsJson"   to "变量 JSON（可空）"
            ),
            jsExample = """window.onTpl = function(j){
    var r = JSON.parse(j);
    if (r.success) document.getElementById("box").innerHTML = r.returnValue;
    else console.error(r.error);
};
VDS.runThymeleafAsync(
    "<div th:text=\"${'$'}{title}\">title</div>",
    "onTpl",
    JSON.stringify({title:"标题"})
);"""
        )
    )),
    ApiGroup("持久化会话", Icons.Filled.Sync, listOf(
        ApiMethod(
            name = "createThymeleafSession",
            signature = "VDS.createThymeleafSession(sessionId, varsJson?) → boolean",
            description = """创建一个具名持久化 Thymeleaf 会话，多次 renderThymeleafSession 共享同一变量空间。""",
            returnType = "true=创建成功；false=已存在或超出上限",
            params = listOf("sessionId" to "会话 ID", "varsJson" to "初始变量 JSON（可空）"),
            jsExample = """VDS.createThymeleafSession("page", JSON.stringify({user:"Alice", theme:"dark"}));"""
        ),
        ApiMethod(
            name = "renderThymeleafSession",
            signature = "VDS.renderThymeleafSession(sessionId, template, callbackFn?, extraVarsJson?) → JSON 字符串",
            description = """在指定会话内渲染模板，共享会话变量空间（线程安全）。""",
            returnType = "JSON 字符串",
            params = listOf(
                "sessionId"    to "会话 ID",
                "template"     to "Thymeleaf 模板字符串",
                "callbackFn"   to "可选 JS 回调函数名（同步传空字符串）",
                "extraVarsJson" to "本次额外变量 JSON（不写入会话，可空）"
            ),
            jsExample = """var r = JSON.parse(VDS.renderThymeleafSession(
    "page",
    "<p>欢迎 <span th:text=\"${'$'}{user}\">x</span>，主题：[[${'$'}{theme}]]</p>",
    "",
    JSON.stringify({extra:"附加数据"})
));
console.log(r.returnValue);"""
        ),
        ApiMethod(
            name = "closeThymeleafSession",
            signature = "VDS.closeThymeleafSession(sessionId) → boolean",
            description = """关闭并销毁指定 Thymeleaf 会话，释放变量空间。""",
            returnType = "true=关闭成功；false=会话不存在",
            params = listOf("sessionId" to "会话 ID"),
            jsExample = """VDS.closeThymeleafSession("page");"""
        )
    )),
    ApiGroup("引擎信息", Icons.Filled.Info, listOf(
        ApiMethod(
            name = "getThymeleafEngineInfo",
            signature = "VDS.getThymeleafEngineInfo() → JSON 字符串",
            description = """采集 Thymeleaf 引擎运行时状态：版本、支持模式、活跃会话列表、超时配置等。""",
            returnType = "JSON 字符串",
            jsExample = """var info = JSON.parse(VDS.getThymeleafEngineInfo());
console.log(info.modes);    // ["HTML","XML","TEXT","JAVASCRIPT","CSS","RAW"]
console.log(info.sessions); // 活跃会话 ID 列表"""
        )
    )),
    ApiGroup("语法速查", Icons.Filled.MenuBook, listOf(
        ApiMethod(
            name = "Thymeleaf 3 语法参考",
            signature = "Thymeleaf 3 标准方言核心语法",
            description = """Thymeleaf 3 标准方言核心语法：

变量表达式
  ${'$'}{user.name}        Bean 属性 / Map 取值
  ${'$'}{list[0]}          下标
  ${'$'}{#strings.toUpperCase(x)}  内置工具对象

文本输出
  th:text="${'$'}{expr}"   转义后输出
  th:utext="${'$'}{expr}"  原样输出（含 HTML）
  内联 [[${'$'}{x}]]       转义内联
  内联 [(${'$'}{x})]       原样内联

控制结构
  th:if="${'$'}{cond}"     条件渲染
  th:unless="${'$'}{cond}" 反向条件
  th:each="x,it : ${'$'}{list}" 循环（it.index 等迭代状态）
  th:switch / th:case  分支选择

属性
  th:attr="href=${'$'}{url},title=${'$'}{t}"
  th:class="${'$'}{active ? 'on':'off'}"
  th:src / th:href / th:value 等专用属性

片段
  th:fragment="card"
  th:replace="~{tpl :: card}"

字面量与运算符
  字符串：'hello'
  数字：3.14
  布尔：true / false
  算术：+ - * / %
  比较：== != > < >= <= eq ne gt lt ge le
  逻辑：and or !
  三目：a ? b : c""",
            jsExample = """// 综合示例：列表 + 条件 + 属性
var tpl = `<ul>
  <li th:each="t : ${'$'}{tasks}"
      th:class="${'$'}{t.done ? 'done':'todo'}"
      th:text="${'$'}{t.title}">x</li>
</ul>`;
var r = JSON.parse(VDS.runThymeleaf(tpl, "", JSON.stringify({
    tasks: [
        {title:"洗碗", done:true},
        {title:"写代码", done:false}
    ]
})));
console.log(r.returnValue);"""
        )
    ))
)


private val LIQUID_GROUPS = listOf(
    ApiGroup("引擎概览", Icons.Filled.Message, listOf(
        ApiMethod(
            name = "概览",
            signature = "Liqp (Liquid) — 内置 Liquid 模板引擎（v0.9.2.3）",
            description = """运行时：nl.big-o:liqp:0.9.2.3，基于 Shopify Liquid 语法的纯 Java 模板引擎。

核心特性：
- 支持 {{ 变量输出 }}
- 支持 {% if %} / {% for %} / {% case %} 等控制流标签
- 支持 | 过滤器链式处理
- 变量通过 Map / JSON 注入，不依赖文件系统
- 完全适配 Android ART，无需字节码生成

适用场景：
- HTML / 文本模板渲染
- 轻量化服务端模板移植
- 动态内容拼装与数据展示""",
            jsExample = """// 最小模板示例
var r = JSON.parse(VDS.runLiquid("Hello {{ name }}!", "", JSON.stringify({
  name: "tobi"
})));
console.log(r.output);

// 条件 + 循环
var tpl = `{% if user.vip %}VIP{% else %}Normal{% endif %}
{% for item in items %}- {{ item }}{% endfor %}`;
var result = JSON.parse(VDS.runLiquid(tpl, "", JSON.stringify({
  user: { vip: true },
  items: ["A", "B", "C"]
})));
console.log(result.returnValue);"""
        )
    )),

    ApiGroup("JS 桥接接口", Icons.Filled.Link, listOf(
        ApiMethod(
            name = "runLiquid",
            signature = "VDS.runLiquid(template, callbackFn?, varsJson?)",
            description = """同步渲染一段 Liquid 模板并返回 JSON 字符串结果。

返回结构：
- success：是否成功
- output：渲染后的文本
- returnValue：与 output 保持一致
- error：失败时的错误信息

varsJson 为可选 JSON 字符串，会在渲染前注入为模板变量。callbackFn 传入回调函数名时，完成后会额外触发 JS 回调。""",
            params = listOf(
                "template" to "Liquid 模板文本，支持 {{ }}、{% %}、过滤器与控制流标签",
                "callbackFn" to "可选 JS 回调函数名；为空时仅返回 JSON 字符串",
                "varsJson" to "可选 JSON 字符串，作为模板变量注入"
            ),
            returnType = "String：JSON 字符串，包含 success / output / returnValue / error",
            jsExample = """var res = JSON.parse(VDS.runLiquid(
  "Hi {{ name }}",
  "",
  JSON.stringify({ name: "tobi" })
));
console.log(res.output);"""
        ),
        ApiMethod(
            name = "runLiquidAsync",
            signature = "VDS.runLiquidAsync(template, callbackFn, varsJson?)",
            description = """异步渲染 Liquid 模板，结果通过 callbackFn 回调返回。

适合：
- 模板较长
- 变量较多
- 希望避免阻塞当前 JS 执行流的场景""",
            params = listOf(
                "template" to "Liquid 模板文本",
                "callbackFn" to "JS 回调函数名，异步完成后返回结果 JSON",
                "varsJson" to "可选 JSON 字符串，作为模板变量注入"
            ),
            jsExample = """VDS.runLiquidAsync(
  "{% for item in items %}{{ item }}{% endfor %}",
  "onLiquidDone",
  JSON.stringify({ items: ["A", "B", "C"] })
);

function onLiquidDone(json) {
  const r = JSON.parse(json);
  console.log(r.returnValue);
}"""
        ),
        ApiMethod(
            name = "createLiquidSession",
            signature = "VDS.createLiquidSession(sessionId, varsJson?)",
            description = "创建一个持久化 Liquid 会话，用于多次渲染时共享变量上下文。sessionId 必须唯一；若已存在同名会话或会话数达到上限，则创建失败。",
            params = listOf(
                "sessionId" to "会话唯一标识",
                "varsJson" to "可选初始变量 JSON 字符串"
            ),
            returnType = "Boolean：true = 创建成功，false = 会话已存在或达到上限",
            jsExample = """var ok = VDS.createLiquidSession(
  "page_1",
  JSON.stringify({ title: "Dashboard" })
);
if (!ok) VDS.showToast("会话创建失败");"""
        ),
        ApiMethod(
            name = "renderLiquidSession",
            signature = "VDS.renderLiquidSession(sessionId, template, callbackFn?, extraVarsJson?)",
            description = """在指定会话中渲染 Liquid 模板。会话变量与 extraVarsJson 进行合并后再执行渲染。

特点：
- 保留会话上下文
- 支持额外变量覆盖或补充
- 返回结果格式与 runLiquid 一致""",
            params = listOf(
                "sessionId" to "会话标识，必须先通过 createLiquidSession 创建",
                "template" to "Liquid 模板文本",
                "callbackFn" to "可选 JS 回调函数名",
                "extraVarsJson" to "可选额外变量 JSON 字符串"
            ),
            returnType = "String：JSON 字符串，包含 success / output / returnValue / error",
            jsExample = """var json = VDS.renderLiquidSession(
  "page_1",
  "<h1>{{ title }}</h1>",
  "onRendered",
  JSON.stringify({ title: "Hello Liquid" })
);"""
        ),
        ApiMethod(
            name = "closeLiquidSession",
            signature = "VDS.closeLiquidSession(sessionId)",
            description = "关闭并销毁指定 Liquid 会话，释放该会话持有的变量上下文。",
            params = listOf("sessionId" to "要关闭的会话标识"),
            returnType = "Boolean：true = 关闭成功，false = 会话不存在或已关闭",
            jsExample = """var closed = VDS.closeLiquidSession("page_1");
console.log("closed =", closed);"""
        ),
        ApiMethod(
            name = "getLiquidEngineInfo",
            signature = "VDS.getLiquidEngineInfo()",
            description = "返回 Liquid 引擎当前状态信息，适合用于能力检测、版本展示和调试面板。",
            returnType = "String：JSON 字符串，包含 engine / version / flavor / syntax / sessions / maxSessions / timeoutSecs 等字段",
            jsExample = """var info = JSON.parse(VDS.getLiquidEngineInfo());
console.log(info.engine, info.version);"""
        )
    ))
)

// ════════════════════════════════════════════════════════════════════════════════
// Apache FreeMarker 模板引擎 — API 文档数据
// ════════════════════════════════════════════════════════════════════════════════

private val FREEMARKER_GROUPS = listOf(
    ApiGroup("引擎概览", Icons.Filled.Apps, listOf(
        ApiMethod(
            name = "概览",
            signature = "Apache FreeMarker — 内置 FTL 模板引擎（v2.3.34）",
            description = """运行时：org.freemarker:freemarker:2.3.34，Apache 官方出品的纯 Java 通用模板引擎。

核心特性：
- 支持 ${'$'}{var} 变量输出、?内建函数（?upper_case / ?string / ?number / ?size 等）
- 支持 <#if condition>…</#if> 条件语句
- 支持 <#list items as item>…</#list> / <#list items as k,v>…</#list> 遍历
- 支持 <#assign x = expr> 变量赋值
- 支持 <#macro name params>…</#macro> + <@name /> 宏定义与调用
- 支持 ${'$'}{value!""} 或 ${'$'}{value!"默认"} 空值缺省处理
- 支持 <#include "key"> 子模板包含（StringLoader 模式下需先注册）
- 支持 <#setting locale="zh_CN"> 等运行时配置
- 零外部依赖，纯 Java 字符串 + AST 解析，零字节码生成，完全兼容 Android ART

⚠ 与 Liquid / Thymeleaf 的区别：
  FreeMarker 使用 FTL（FreeMarker Template Language）专属语法，表达能力更丰富（宏、命名空间、递归等）。
  Liquid 面向内容页面，Thymeleaf 面向 HTML DOM，FreeMarker 面向任意文本（邮件/配置/代码生成等）。

退出时调用 bridge.destroyFreemarkerEngine() 清理运行时资源。""",
            jsExample = """var r = JSON.parse(VDS.runFreemarker(`
<#assign items = ["Apple","Banana","Cherry"]>
<#list items as it>
${'$'}{it?index+1}. ${'$'}{it?upper_case}
</#list>
Total: ${'$'}{items?size} items.
`, "", "{}"));
console.log(r.output);"""
        )
    )),
    ApiGroup("无状态渲染", Icons.Filled.PlayArrow, listOf(
        ApiMethod(
            name = "runFreemarker",
            signature = "VDS.runFreemarker(template, callbackFn?, varsJson?) → JSON String",
            description = """同步渲染一段 FreeMarker 模板，阻塞等待执行完成后返回结果载荷（最长 30s）。
执行期间 JS 主线程挂起，适合轻量模板渲染；大批量/耗时渲染请改用 runFreemarkerAsync。

返回 JSON：{ success, output, returnValue, error }
- output / returnValue：渲染后的文本内容（两者相同）
- error：渲染失败时的错误描述（含出错行号）""",
            params = listOf(
                "template"   to "FreeMarker 模板字符串（FTL 语法）",
                "callbackFn" to "（可选）JS 回调函数名；不为空时同时触发回调",
                "varsJson"   to "（可选）JSON 字符串，键值对注入为模板数据模型"
            ),
            returnType = "JSON String：{ success: Boolean, output: String, returnValue: String, error: String|null }",
            jsExample = """// 基础变量输出
var r = JSON.parse(VDS.runFreemarker(
  'Hello, ${'$'}{name}! You have ${'$'}{count} messages.',
  "", '{"name":"Alice","count":3}'
));
console.log(r.output); // "Hello, Alice! You have 3 messages."

// 条件 + 循环
VDS.runFreemarker(`
<#list users as u>
${'$'}{u.name}<#if u.vip> ★</#if>
</#list>
`, "onResult", JSON.stringify({ users: [
  {name:"Bob", vip:true}, {name:"Carol", vip:false}
]}));"""
        ),
        ApiMethod(
            name = "runFreemarkerAsync",
            signature = "VDS.runFreemarkerAsync(template, callbackFn, varsJson?)",
            description = """异步渲染一段 FreeMarker 模板，立即返回，渲染完成后通过 callbackFn 回调 JS。
适合耗时模板渲染，不阻塞 JS 主线程。callbackFn 不可为空。""",
            params = listOf(
                "template"   to "FreeMarker 模板字符串",
                "callbackFn" to "JS 回调函数名（必填）",
                "varsJson"   to "（可选）JSON 数据模型字符串"
            ),
            returnType = "void（结果通过 callbackFn(jsonStr) 回调）",
            jsExample = """window.onFtlDone = function(jsonStr) {
  var r = JSON.parse(jsonStr);
  document.getElementById("output").innerHTML = r.output;
};
VDS.runFreemarkerAsync(`
<#assign total = items?size>
共 ${'$'}{total} 条记录：
<#list items as item>
- ${'$'}{item}
</#list>
`, "onFtlDone", JSON.stringify({ items: ["Alpha","Beta","Gamma"] }));"""
        )
    )),
    ApiGroup("持久化会话", Icons.Filled.Sync, listOf(
        ApiMethod(
            name = "createFreemarkerSession",
            signature = "VDS.createFreemarkerSession(sessionId, varsJson?)",
            description = """创建一个持久化 FreeMarker 会话，用于多次渲染时共享数据模型变量。
sessionId 必须唯一；若已存在同名会话或会话数达到上限，则创建失败（返回 false）。""",
            params = listOf(
                "sessionId" to "会话唯一标识（字符串）",
                "varsJson"  to "（可选）初始数据模型变量 JSON"
            ),
            returnType = "Boolean：true 创建成功，false 失败（已存在 / 超出上限）",
            jsExample = """var ok = VDS.createFreemarkerSession(
  "report_1",
  JSON.stringify({ company: "VDS Inc.", year: 2025 })
);
if (ok) console.log("会话创建成功");"""
        ),
        ApiMethod(
            name = "renderFreemarkerSession",
            signature = "VDS.renderFreemarkerSession(sessionId, template, callbackFn?, extraVarsJson?)",
            description = """在指定会话中渲染 FreeMarker 模板。会话变量与 extraVarsJson 合并后注入模板。

- 会话变量（createFreemarkerSession 时传入）在整个会话期间持久有效
- extraVarsJson 仅对本次渲染生效，不更新会话状态
- 返回结果格式与 runFreemarker 一致""",
            params = listOf(
                "sessionId"    to "会话标识，必须先通过 createFreemarkerSession 创建",
                "template"     to "FreeMarker 模板文本",
                "callbackFn"   to "（可选）JS 回调函数名",
                "extraVarsJson" to "（可选）本次额外变量 JSON，不持久化"
            ),
            returnType = "JSON String：{ success, output, returnValue, error }",
            jsExample = """var json = VDS.renderFreemarkerSession(
  "report_1",
  '${'$'}{company} Annual Report ${'$'}{year} — Q${'$'}{quarter}',
  "",
  JSON.stringify({ quarter: 3 })
);
console.log(JSON.parse(json).output);
// "VDS Inc. Annual Report 2025 — Q3""""
        ),
        ApiMethod(
            name = "closeFreemarkerSession",
            signature = "VDS.closeFreemarkerSession(sessionId)",
            description = "关闭并销毁指定 FreeMarker 会话，释放该会话持有的数据模型变量。",
            params = listOf("sessionId" to "要关闭的会话标识"),
            returnType = "Boolean：true 关闭成功，false 会话不存在",
            jsExample = """var closed = VDS.closeFreemarkerSession("report_1");
console.log("已关闭:", closed);"""
        )
    )),
    ApiGroup("引擎信息", Icons.Filled.Info, listOf(
        ApiMethod(
            name = "getFreemarkerEngineInfo",
            signature = "VDS.getFreemarkerEngineInfo()",
            description = "返回 FreeMarker 引擎当前状态信息，适合用于能力检测、版本展示和调试面板。",
            returnType = "String：JSON 字符串，包含 engine / version / flavor / syntax / sessions / maxSessions / timeoutSecs 等字段",
            jsExample = """var info = JSON.parse(VDS.getFreemarkerEngineInfo());
console.log(info.engine, info.version); // "Apache FreeMarker" "2.3.34"
console.log("活跃会话:", info.sessions);"""
        )
    ))
)

// ─── Markdown Export ───────────────────────────────────────────────────────────

// ─── Markdown Export ───────────────────────────────────────────────────────────


private fun buildApiMarkdown(tab: DocTab, groups: List<ApiGroup>): String {
    val sb = StringBuilder()

    val tabLabel = when (tab) {
        DocTab.API      -> "VDS API Reference"
        DocTab.JAVA     -> "VDS Java / BeanShell 脚本引擎"
        DocTab.LUA      -> "VDS Lua (LuaJ) 脚本引擎"
        DocTab.RHINO    -> "VDS Rhino (Mozilla JS) 脚本引擎"
        DocTab.V8       -> "VDS V8 (Android JavaScriptEngine) 脚本引擎"
        DocTab.MXPARSER -> "VDS mXparser 数学表达式引擎"
        DocTab.JEXL     -> "VDS Apache Commons JEXL3 脚本引擎"
        DocTab.JUEL     -> "VDS JUEL（Java Unified EL）表达式引擎"
        DocTab.THYMELEAF -> "VDS Thymeleaf 模板渲染引擎"
        DocTab.LIQUID   -> "VDS Liqp / Liquid 模板渲染引擎"
        DocTab.FREEMARKER -> "VDS Apache FreeMarker 模板渲染引擎"
        DocTab.JANINO    -> "VDS Janino 动态 Java 编译执行引擎"
    }

    val totalMethods = groups.sumOf { it.methods.size }

    sb.appendLine("# $tabLabel")
    sb.appendLine()
    sb.appendLine("> 本文档由 `VdsApiDocsScreen.kt` 自动导出，可直接复制给 AI、同事或文档系统使用。")
    sb.appendLine("> 当前分类：${groups.size} 个，接口 / 端点：$totalMethods 个。")
    sb.appendLine()

    if (groups.isNotEmpty()) {
        sb.appendLine("## 目录")
        sb.appendLine()
        groups.forEachIndexed { index, group ->
            val number = index + 1
            sb.appendLine("$number. ${group.title}（${group.methods.size} 项）")
        }
        sb.appendLine()
    }

    groups.forEachIndexed { index, group ->
        if (index > 0) {
            sb.appendLine("---")
            sb.appendLine()
        }

        sb.appendLine("## ${group.title}")
        sb.appendLine()

        group.methods.forEachIndexed { methodIndex, method ->
            if (methodIndex > 0) sb.appendLine()

            sb.appendLine("### `${method.name}`")
            sb.appendLine()

            sb.appendLine("**Method Signature**")
            sb.appendLine()
            sb.appendLine("```")
            sb.appendLine(method.signature)
            sb.appendLine("```")
            sb.appendLine()

            sb.appendLine("**描述**")
            sb.appendLine()
            sb.appendLine(method.description.trim())
            sb.appendLine()

            if (method.params.isNotEmpty()) {
                sb.appendLine("**Parameters**")
                sb.appendLine()
                method.params.forEach { (name, desc) ->
                    sb.appendLine("- `$name` — ${desc.trim()}")
                }
                sb.appendLine()
            }

            if (method.returnType.isNotEmpty()) {
                sb.appendLine("**Return Value**")
                sb.appendLine()
                sb.appendLine(method.returnType.trim())
                sb.appendLine()
            }

            sb.appendLine("**示例代码**")
            sb.appendLine()
            sb.appendLine("```javascript")
            sb.appendLine(method.jsExample.trimEnd())
            sb.appendLine("```")
            sb.appendLine()
        }
    }

    return sb.toString().trimEnd() + "\n"
}
// ─── Stable precomputed tab lists (避免在 Composable 内重复分配) ──────────────

private val API_SUB_TABS: List<String> = listOf("全部") + API_GROUPS.map { it.title }

// ═══════════════════════════════════════════════════════════════════════════════
// Main Screen Composable
// ═══════════════════════════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun VdsApiDocsScreen(onBack: () -> Unit) {
    var activeTab   by rememberSaveable { mutableStateOf(DocTab.API) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchOpen  by rememberSaveable { mutableStateOf(false) }
    var subFilter   by rememberSaveable { mutableStateOf("全部") }
    var showDownloadDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope      = rememberCoroutineScope()
    val context    = LocalContext.current
    val clipboard  = LocalClipboardManager.current
    val haptic     = LocalHapticFeedback.current
    val listState  = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }

    // 稳定回调：防止引用变化触发子组件不必要的重组
    val onCopy: (label: String, code: String) -> Unit = remember(scope, snackbarHostState) {
        { label, code ->
            clipboard.setText(AnnotatedString(code))
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            scope.launch { snackbarHostState.showSnackbar("已复制到剪贴板") }
        }
    }

    val groups = remember(activeTab) {
        when (activeTab) {
            DocTab.API   -> API_GROUPS
            DocTab.JAVA  -> JAVA_GROUPS
            DocTab.LUA   -> LUA_GROUPS
            DocTab.RHINO -> RHINO_GROUPS
            DocTab.V8    -> V8_GROUPS
            DocTab.MXPARSER -> MXPARSER_GROUPS
            DocTab.JEXL  -> JEXL_GROUPS
            DocTab.JUEL  -> JUEL_GROUPS
            DocTab.THYMELEAF -> THYMELEAF_GROUPS
            DocTab.LIQUID    -> LIQUID_GROUPS
            DocTab.FREEMARKER -> FREEMARKER_GROUPS
            DocTab.JANINO    -> JANINO_GROUPS
        }
    }

    val query = searchQuery.trim()

    val filtered by remember(query, activeTab, subFilter, groups) {
        derivedStateOf {
            groups.asSequence().mapNotNull { group ->
                val match = group.methods.filter { method ->
                    val groupOk = query.isNotBlank() ||
                        activeTab != DocTab.API ||
                        subFilter == "全部" ||
                        group.title == subFilter
                    groupOk && method.matches(query)
                }
                if (match.isEmpty()) null else group.copy(methods = match)
            }.toList()
        }
    }

    LaunchedEffect(query, activeTab, subFilter) {
        if (listState.firstVisibleItemIndex > 0) listState.scrollToItem(0)
    }

    // ── 下载辅助函数 ────────────────────────────────────────────────────────
    fun downloadGroups(targetGroups: List<ApiGroup>, fileName: String) {
        scope.launch {
            val md = buildApiMarkdown(activeTab, targetGroups)
            try {
                val file = File("/storage/emulated/0/Download/$fileName")
                withContext(Dispatchers.IO) { file.writeText(md) }
                snackbarHostState.showSnackbar("已保存到 Download/$fileName")
            } catch (e: Exception) {
                try {
                    val file = File(context.filesDir, fileName)
                    withContext(Dispatchers.IO) { file.writeText(md) }
                    snackbarHostState.showSnackbar("已保存到应用目录：$fileName")
                } catch (e2: Exception) {
                    snackbarHostState.showSnackbar("下载失败：${e2.message}")
                }
            }
        }
    }

    // ── 下载选择对话框 ──────────────────────────────────────────────────────
    if (showDownloadDialog) {
        AlertDialog(
            onDismissRequest = { showDownloadDialog = false },
            title = { Text("下载文档", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    // 下载全部
                    val tabLabel = activeTab.label
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                showDownloadDialog = false
                                downloadGroups(groups, "VDS_API_${tabLabel}_All.md")
                            },
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.FileDownload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    "下载全部",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    "${groups.sumOf { it.methods.size }} 个 API 端点",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    Text(
                        "或按分类单独下载",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )

                    // 每个分类单独下载
                    groups.forEach { group ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    showDownloadDialog = false
                                    val safeName = group.title
                                        .replace(Regex("[/\\\\:*?\"<>|\\s]"), "_")
                                    downloadGroups(
                                        listOf(group),
                                        "VDS_API_${tabLabel}_${safeName}.md"
                                    )
                                },
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    group.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        group.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        "${group.methods.size} 个端点",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    Icons.Default.FileDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showDownloadDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (searchOpen) {
                        // 精简搜索框：BasicTextField 替代 OutlinedTextField，去除多余装饰层
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            "搜索接口名、关键词、参数…",
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )
                    } else {
                        Text("VDS API Reference", fontWeight = FontWeight.SemiBold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (searchOpen) { searchOpen = false; searchQuery = "" }
                        else onBack()
                    }) {
                        Icon(
                            if (searchOpen) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (searchOpen) "关闭搜索" else "返回"
                        )
                    }
                },
                actions = {
                    if (!searchOpen) {
                        // ── 下载为 Markdown 文档 ────────────────────────────
                        IconButton(onClick = { showDownloadDialog = true }) {
                            Icon(Icons.Default.FileDownload, contentDescription = "下载为 Markdown")
                        }
                        // ── 搜索 ────────────────────────────────────────────
                        IconButton(onClick = {
                            searchOpen = true
                            scope.launch { delay(80); focusRequester.requestFocus() }
                        }) {
                            Icon(Icons.Default.Search, contentDescription = "搜索")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {

            // ── 主 Tab 栏 ──────────────────────────────────────────────────────
            val tabShape = RoundedCornerShape(999.dp)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(DocTab.entries, key = { it.name }) { tab ->
                    val sel = tab == activeTab
                    val bgColor by animateColorAsState(
                        targetValue = if (sel) MaterialTheme.colorScheme.primary
                                      else MaterialTheme.colorScheme.surfaceVariant,
                        animationSpec = tween(180),
                        label = "tabBg"
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (sel) MaterialTheme.colorScheme.onPrimary
                                      else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(180),
                        label = "tabText"
                    )
                    Surface(
                        shape = tabShape,
                        color = bgColor,
                        modifier = Modifier
                            .clip(tabShape)
                            .clickable {
                                activeTab = tab
                                subFilter = "全部"
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                    ) {
                        Text(
                            tab.label,
                            fontSize = 13.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                            color = textColor,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // ── API Tab 二级分类过滤 ───────────────────────────────────────────
            if (activeTab == DocTab.API && query.isBlank()) {
                val subShape = RoundedCornerShape(999.dp)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(API_SUB_TABS, key = { it }) { t ->
                        val sel = t == subFilter
                        val chipBg by animateColorAsState(
                            targetValue = if (sel) MaterialTheme.colorScheme.secondaryContainer
                                          else MaterialTheme.colorScheme.surface,
                            animationSpec = tween(160),
                            label = "chipBg"
                        )
                        val chipText by animateColorAsState(
                            targetValue = if (sel) MaterialTheme.colorScheme.onSecondaryContainer
                                          else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(160),
                            label = "chipText"
                        )
                        Surface(
                            shape = subShape,
                            color = chipBg,
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .clip(subShape)
                                .clickable {
                                    subFilter = t
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                        ) {
                            Text(
                                t,
                                fontSize = 11.sp,
                                color = chipText,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

            // ── 内容列表 ───────────────────────────────────────────────────────
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier
                                .size(48.dp)
                                .alpha(0.3f),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "未找到匹配的 API 端点",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.alpha(0.7f)
                        )
                        Text(
                            "请尝试其他关键词，或切换到其他分类查找",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.alpha(0.4f)
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    filtered.forEach { group ->
                        stickyHeader(key = "hdr_${activeTab}_${group.title}") {
                            GroupHeader(group)
                        }
                        items(
                            group.methods,
                            key = { "${activeTab}_${group.title}_${it.name}" }
                        ) { method ->
                            MethodCard(method, onCopy)
                        }
                    }
                }
            }
        }
    }
}

// ─── Composable Components ─────────────────────────────────────────────────────

@Composable
private fun GroupHeader(group: ApiGroup) {
    // Surface 保证 sticky header 遮挡滚动内容时背景不透明
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 左侧强调色竖条
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(20.dp)
                    .background(
                        MaterialTheme.colorScheme.primary,
                        RoundedCornerShape(999.dp)
                    )
            )
            Icon(
                group.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                group.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            // 方法数量角标
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    "${group.methods.size}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun MethodCard(
    method: ApiMethod,
    onCopy: (label: String, code: String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // API 端点名称 Badge
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    method.name,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            // 方法签名
            CodeBlock(
                label = "方法签名",
                code = method.signature,
                onCopy = onCopy
            )

            // 功能描述
            Text(
                method.description,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 20.sp
            )

            // 参数规格
            if (method.params.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "参数说明",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    method.params.forEach { (paramName, desc) ->
                        Row(
                            modifier = Modifier.padding(start = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            // 圆点指示器
                            Box(
                                modifier = Modifier
                                    .padding(top = 5.dp)
                                    .size(5.dp)
                                    .background(
                                        MaterialTheme.colorScheme.primary,
                                        CircleShape
                                    )
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    paramName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    desc,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }
                }
            }

            // 返回值规格
            if (method.returnType.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            "返回值",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            method.returnType,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            lineHeight = 18.sp
                        )
                    }
                }
            }

            // 示例代码（CodeBlock 自带标签栏，无需外层重复标题）
            CodeBlock(
                label = "使用示例",
                code = method.jsExample,
                onCopy = onCopy
            )
        }
    }
}

@Composable
private fun CodeBlock(
    label: String,
    code: String,
    onCopy: (label: String, code: String) -> Unit
) {
    val scroll = rememberScrollState()
    val blockShape = RoundedCornerShape(10.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(blockShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, blockShape)
            .pointerInput(code) {
                detectTapGestures(onLongPress = { onCopy(label, code) })
            }
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        // 标签栏：左侧 section 标签 + 右侧复制按钮
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
            )
            IconButton(
                onClick = { onCopy(label, code) },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    Icons.Default.ContentCopy,
                    contentDescription = "复制 $label",
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        // 代码内容，支持横向滚动
        Box(Modifier.fillMaxWidth().horizontalScroll(scroll)) {
            Text(
                code,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp,
                softWrap = false
            )
        }
    }
}