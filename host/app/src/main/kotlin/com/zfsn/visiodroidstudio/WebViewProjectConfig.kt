package com.zfsn.visiodroidstudio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.zfsn.visiodroidstudio.data.Orientation
import com.zfsn.visiodroidstudio.ui.components.SwitchOption
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion

// ============================================================
//  Node.js 本地服务容器配置
// ============================================================
@Composable
fun WebViewProjectConfig(onConfigChange: (WebViewProjectConfigData) -> Unit) {

    // ── WebView 功能 ─────────────────────────────────────────
    var enableWebViewZoom                    by remember { mutableStateOf(false) }
    var enableJavaScript                     by remember { mutableStateOf(true) }
    var enableDomStorage                     by remember { mutableStateOf(true) }
    var enableDatabase                       by remember { mutableStateOf(false) }
    var enableGeolocation                    by remember { mutableStateOf(false) }
    var enableCache                          by remember { mutableStateOf(true) }
    var enableCookies                        by remember { mutableStateOf(true) }
    var enableMixedContent                   by remember { mutableStateOf(false) }
    var enableFileAccess                     by remember { mutableStateOf(false) }
    var enableContentAccess                  by remember { mutableStateOf(false) }
    var enableFileAccessFromFileURLs         by remember { mutableStateOf(false) }
    var enableUniversalAccessFromFileURLs    by remember { mutableStateOf(false) }
    var selectedUserAgent                    by remember { mutableStateOf(UserAgent.DEFAULT) }
    var customUserAgent                      by remember { mutableStateOf("") }

    // ── 显示 / 行为 ──────────────────────────────────────────
    var enableFullscreenMode  by remember { mutableStateOf(false) }
    var enableImmersiveMode   by remember { mutableStateOf(false) }
    var enableKeepScreenOn    by remember { mutableStateOf(false) }
    var enableOrientationLock by remember { mutableStateOf(false) }
    var selectedOrientation   by remember { mutableStateOf(Orientation.AUTO) }
    // ── 壳 APK 行为 ──────────────────────────────────────────
    var enablePullToRefresh    by remember { mutableStateOf(false) }
    var enableLoadingAnimation by remember { mutableStateOf(false) }
    var statusBarColor         by remember { mutableStateOf("") }
    var statusBarAutoAdapt     by remember { mutableStateOf(true) }
    var statusBarColorSource   by remember { mutableStateOf("auto") }

    // ── 打包路径 ─────────────────────────────────────────────
    var webSourcePath by remember { mutableStateOf("app") }
    var entryFileName by remember { mutableStateOf("server.js") }
    var showPathHelp  by remember { mutableStateOf(false) }

    // ── 签名 ────────────────────────────────────────────────
    var enableCustomSignature by remember { mutableStateOf(false) }
    var keystoreFileUri       by remember { mutableStateOf<Uri?>(null) }
    var keystoreAlias         by remember { mutableStateOf("") }
    var keystoreStorePwd      by remember { mutableStateOf("") }
    var keystoreKeyPwd        by remember { mutableStateOf("") }
    var showStorePwd          by remember { mutableStateOf(false) }
    var showKeyPwd            by remember { mutableStateOf(false) }

    val keystorePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { keystoreFileUri = it } }

    // ── 配置变更回调 ────────────────────────────────────────
    LaunchedEffect(
        enableWebViewZoom, enableJavaScript, enableDomStorage, enableDatabase,
        enableGeolocation, enableCache, enableCookies, enableMixedContent,
        enableFileAccess, enableContentAccess, enableFileAccessFromFileURLs,
        enableUniversalAccessFromFileURLs, selectedUserAgent, customUserAgent,
        enableFullscreenMode, enableImmersiveMode, enableKeepScreenOn,
        enableOrientationLock, selectedOrientation,
        enablePullToRefresh, enableLoadingAnimation, statusBarColor,
        statusBarAutoAdapt, statusBarColorSource,
        webSourcePath, entryFileName,
        enableCustomSignature, keystoreFileUri, keystoreAlias,
        keystoreStorePwd, keystoreKeyPwd
    ) {
        onConfigChange(
            WebViewProjectConfigData(
                enableWebViewZoom                 = enableWebViewZoom,
                enableJavaScript                  = enableJavaScript,
                enableDomStorage                  = enableDomStorage,
                enableDatabase                    = enableDatabase,
                enableGeolocation                 = enableGeolocation,
                enableCache                       = enableCache,
                enableCookies                     = enableCookies,
                enableMixedContent                = enableMixedContent,
                enableFileAccess                  = enableFileAccess,
                enableContentAccess               = enableContentAccess,
                enableFileAccessFromFileURLs      = enableFileAccessFromFileURLs,
                enableUniversalAccessFromFileURLs = enableUniversalAccessFromFileURLs,
                selectedUserAgent                 = selectedUserAgent,
                customUserAgent                   = customUserAgent,
                enableFullscreenMode              = enableFullscreenMode,
                enableImmersiveMode               = enableImmersiveMode,
                enableKeepScreenOn                = enableKeepScreenOn,
                enableOrientationLock             = enableOrientationLock,
                selectedOrientation               = selectedOrientation,
                enablePullToRefresh               = enablePullToRefresh,
                enableLoadingAnimation            = enableLoadingAnimation,
                statusBarColor                    = statusBarColor.trim(),
                statusBarAutoAdapt                = statusBarAutoAdapt,
                statusBarColorSource              = statusBarColorSource,
                webSourcePath                     = webSourcePath.trim().trimEnd('/'),
                entryFileName                     = entryFileName.trim().trimStart('/'),
                enablePackageProtection           = false,
                protectionOptions                 = emptySet(),
                enableCustomSignature             = enableCustomSignature,
                keystoreFileUri                   = keystoreFileUri,
                keystoreAlias                     = keystoreAlias,
                keystoreStorePwd                  = keystoreStorePwd,
                keystoreKeyPwd                    = keystoreKeyPwd
            )
        )
    }

    // ── UI ──────────────────────────────────────────────────
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors   = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text       = "Node.js 容器配置",
                style      = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier   = Modifier.padding(bottom = 12.dp)
            )

            // ── WebView 功能 ──────────────────────────────
            SwitchOption("JavaScript", "启用 JavaScript 执行",
                enableJavaScript) { enableJavaScript = it }
            SwitchOption("DOM 存储", "启用 localStorage / sessionStorage",
                enableDomStorage) { enableDomStorage = it }
            SwitchOption("WebView 缩放", "允许用户捏合缩放页面",
                enableWebViewZoom) { enableWebViewZoom = it }
            SwitchOption("数据库支持", "启用 Web SQL Database",
                enableDatabase) { enableDatabase = it }
            SwitchOption("地理定位", "允许页面获取位置信息",
                enableGeolocation) { enableGeolocation = it }
            SwitchOption("缓存", "启用页面缓存",
                enableCache) { enableCache = it }
            SwitchOption("Cookie", "启用 Cookie 支持",
                enableCookies) { enableCookies = it }
            SwitchOption("混合内容", "允许 HTTPS 页面加载 HTTP 资源",
                enableMixedContent) { enableMixedContent = it }
            SwitchOption("文件访问", "允许从文件 URL 加载本地文件",
                enableFileAccess) { enableFileAccess = it }
            SwitchOption("内容访问", "允许访问 content:// URI",
                enableContentAccess) { enableContentAccess = it }
            SwitchOption("跨域文件访问", "允许文件 URL 访问其他文件 URL",
                enableFileAccessFromFileURLs) { enableFileAccessFromFileURLs = it }
            SwitchOption("通用跨域访问", "允许文件 URL 访问任意 URL（高风险）",
                enableUniversalAccessFromFileURLs) { enableUniversalAccessFromFileURLs = it }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // User Agent
            Text(
                text     = "User Agent",
                style    = MaterialTheme.typography.bodySmall,
                color    = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            UserAgent.values().forEach { ua ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedUserAgent = ua }
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selectedUserAgent == ua, onClick = { selectedUserAgent = ua })
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(ua.displayName, style = MaterialTheme.typography.bodyMedium)
                        Text(ua.description, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            AnimatedVisibility(
                visible = selectedUserAgent == UserAgent.CUSTOM,
                enter   = VdsMotion.fadeEnter + expandVertically(),
                exit    = VdsMotion.fadeExit + shrinkVertically()
            ) {
                OutlinedTextField(
                    value         = customUserAgent,
                    onValueChange = { customUserAgent = it },
                    label         = { Text("自定义 User Agent") },
                    modifier      = Modifier.fillMaxWidth().padding(top = 6.dp),
                    singleLine    = true
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

            // ── 显示配置 ──────────────────────────────────
            SwitchOption("全屏模式", "以全屏模式运行",
                enableFullscreenMode) { enableFullscreenMode = it }
            SwitchOption("保持屏幕常亮", "运行时屏幕不熄灭",
                enableKeepScreenOn) { enableKeepScreenOn = it }
            SwitchOption("屏幕方向锁定", "锁定应用屏幕方向",
                enableOrientationLock) { enableOrientationLock = it }
            SwitchOption("下拉刷新", "允许用户下拉手势刷新页面",
                enablePullToRefresh) { enablePullToRefresh = it }
            SwitchOption("加载动画", "页面加载时显示转圈加载指示器",
                enableLoadingAnimation) { enableLoadingAnimation = it }

            AnimatedVisibility(
                visible = enableOrientationLock,
                enter   = VdsMotion.fadeEnter + expandVertically(),
                exit    = VdsMotion.fadeExit + shrinkVertically()
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    colors   = CardDefaults.cardColors(MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("屏幕方向", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp))
                        Orientation.values().forEach { orientation ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedOrientation = orientation }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedOrientation == orientation,
                                    onClick  = { selectedOrientation = orientation }
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(orientation.displayName, style = MaterialTheme.typography.bodyMedium)
                                    Text(orientation.description, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

            // ── 打包目录 / 入口文件 ──────────────────────
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Text(
                    text       = "打包目录与入口文件",
                    style      = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier   = Modifier.weight(1f)
                )
                IconButton(onClick = { showPathHelp = !showPathHelp }) {
                    Icon(Icons.Default.HelpOutline, "帮助",
                        tint = MaterialTheme.colorScheme.primary)
                }
            }

            AnimatedVisibility(visible = showPathHelp) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    Text(
                        text = "• 打包目录：项目根目录下要打包进 APK 的文件夹\n" +
                               "  例如：web、dist、build/output\n" +
                               "• 入口文件：相对于打包目录的 HTML 启动文件\n" +
                               "  例如：index.html、pages/home.html",
                        style    = MaterialTheme.typography.bodySmall,
                        color    = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            OutlinedTextField(
                value         = webSourcePath,
                onValueChange = { webSourcePath = it },
                label         = { Text("打包源目录") },
                placeholder   = { Text("web") },
                leadingIcon   = { Icon(Icons.Default.Folder, null, modifier = Modifier.size(18.dp)) },
                modifier      = Modifier.fillMaxWidth(),
                singleLine    = true,
                supportingText = { Text("相对于项目根目录，默认 web") }
            )

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value         = entryFileName,
                onValueChange = { entryFileName = it },
                label         = { Text("入口文件") },
                placeholder   = { Text("index.html") },
                leadingIcon   = { Icon(Icons.Default.InsertDriveFile, null, modifier = Modifier.size(18.dp)) },
                modifier      = Modifier.fillMaxWidth(),
                singleLine    = true,
                supportingText = { Text("相对于打包目录的 HTML 文件，默认 index.html") }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

            // ── 自定义签名 ────────────────────────────────
            SwitchOption(
                title         = "自定义签名",
                description   = "使用自定义 Keystore 文件对 APK 签名",
                checked       = enableCustomSignature,
                onCheckedChange = { enableCustomSignature = it }
            )

            AnimatedVisibility(
                visible = enableCustomSignature,
                enter   = VdsMotion.fadeEnter + expandVertically(),
                exit    = VdsMotion.fadeExit + shrinkVertically()
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    colors   = CardDefaults.cardColors(MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier            = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("签名配置", style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold)

                        OutlinedButton(
                            onClick  = { keystorePickerLauncher.launch("*/*") },
                            modifier = Modifier.fillMaxWidth(),
                            shape    = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Folder, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (keystoreFileUri != null) "已选择 Keystore 文件 ✓" else "选择 Keystore 文件")
                        }

                        OutlinedTextField(
                            value = keystoreAlias, onValueChange = { keystoreAlias = it },
                            label = { Text("别名 (Alias)") },
                            modifier = Modifier.fillMaxWidth(), singleLine = true
                        )

                        OutlinedTextField(
                            value = keystoreStorePwd, onValueChange = { keystoreStorePwd = it },
                            label = { Text("密钥库密码") },
                            modifier = Modifier.fillMaxWidth(), singleLine = true,
                            visualTransformation = if (showStorePwd) VisualTransformation.None
                                                   else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showStorePwd = !showStorePwd }) {
                                    Icon(if (showStorePwd) Icons.Default.Visibility
                                         else Icons.Default.VisibilityOff, null)
                                }
                            }
                        )

                        OutlinedTextField(
                            value = keystoreKeyPwd, onValueChange = { keystoreKeyPwd = it },
                            label = { Text("密钥密码") },
                            modifier = Modifier.fillMaxWidth(), singleLine = true,
                            visualTransformation = if (showKeyPwd) VisualTransformation.None
                                                   else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showKeyPwd = !showKeyPwd }) {
                                    Icon(if (showKeyPwd) Icons.Default.Visibility
                                         else Icons.Default.VisibilityOff, null)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

// ── 数据类 ───────────────────────────────────────────────────
data class WebViewProjectConfigData(
    // WebView
    val enableWebViewZoom:                 Boolean     = false,
    val enableJavaScript:                  Boolean     = true,
    val enableDomStorage:                  Boolean     = true,
    val enableDatabase:                    Boolean     = false,
    val enableGeolocation:                 Boolean     = false,
    val enableCache:                       Boolean     = true,
    val enableCookies:                     Boolean     = true,
    val enableMixedContent:                Boolean     = false,
    val enableFileAccess:                  Boolean     = false,
    val enableContentAccess:               Boolean     = false,
    val enableFileAccessFromFileURLs:      Boolean     = false,
    val enableUniversalAccessFromFileURLs: Boolean     = false,
    val selectedUserAgent:                 UserAgent   = UserAgent.DEFAULT,
    val customUserAgent:                   String      = "",
    // 显示
    val enableFullscreenMode:  Boolean     = false,
    val enableImmersiveMode:   Boolean     = false,
    val enableKeepScreenOn:    Boolean     = false,
    val enableOrientationLock: Boolean     = false,
    val selectedOrientation:   Orientation = Orientation.AUTO,
    // 壳 APK 行为
    val enablePullToRefresh:   Boolean     = false,
    val enableLoadingAnimation: Boolean    = false,
    val statusBarColor:        String      = "",
    val statusBarAutoAdapt:    Boolean     = statusBarColor.isBlank(),
    val statusBarColorSource:  String      = "auto",
    // 打包路径
    val webSourcePath:         String      = "web",
    val entryFileName:         String      = "index.html",
    val resourceMode:          WebResourceMode = WebResourceMode.BUNDLED_ASSETS,
    val minSdk:                Int = 26,
    val targetSdk:             Int = 36,
    val compileSdk:            Int = 36,
    // 打包保护
    val enablePackageProtection: Boolean = false,
    val protectionOptions: Set<ProtectionOption> = setOf(
        ProtectionOption.AES_256_GCM, ProtectionOption.KEY_DERIVATION, ProtectionOption.MEMORY_ONLY
    ),
    val securityPolicy: ShellSecurityPolicy = ShellSecurityPolicy(),
    val startupPerformanceMode: ShellStartupPerformanceMode = ShellStartupPerformanceMode.BALANCED,
    // 签名
    val enableCustomSignature: Boolean = false,
    val keystoreFileUri:       Uri?        = null,
    val keystoreAlias:         String  = "",
    val keystoreStorePwd:      String  = "",
    val keystoreKeyPwd:        String  = ""
)

enum class UserAgent(val displayName: String, val description: String) {
    DEFAULT("默认",   "使用系统默认 User Agent"),
    DESKTOP("桌面模式", "模拟桌面浏览器 User Agent"),
    MOBILE("移动模式",  "模拟移动设备 User Agent"),
    CUSTOM("自定义",   "使用自定义 User Agent 字符串")
}
