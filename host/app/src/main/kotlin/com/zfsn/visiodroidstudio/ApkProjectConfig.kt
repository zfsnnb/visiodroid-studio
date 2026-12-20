package com.zfsn.visiodroidstudio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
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
import com.zfsn.visiodroidstudio.ui.components.CheckboxOption
import com.zfsn.visiodroidstudio.ui.components.SwitchOption
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion

// ============================================================
//  APK 项目配置
// ============================================================
@Composable
fun ApkProjectConfig(onConfigChange: (ApkProjectConfigData) -> Unit) {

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

    // ── 图标 ────────────────────────────────────────────────
    var iconUri by remember { mutableStateOf<Uri?>(null) }

    // ── 打包路径 ─────────────────────────────────────────────
    var webSourcePath by remember { mutableStateOf("web") }
    var entryFileName by remember { mutableStateOf("index.html") }
    var showPathHelp  by remember { mutableStateOf(false) }

    // ── 打包保护 ────────────────────────────────────────────
    var enablePackageProtection by remember { mutableStateOf(false) }
    var protectionOptions by remember {
        mutableStateOf<Set<ProtectionOption>>(
            setOf(ProtectionOption.AES_256_GCM, ProtectionOption.KEY_DERIVATION, ProtectionOption.MEMORY_ONLY)
        )
    }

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

    val iconPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { iconUri = it } }

    // ── 配置变更回调 ────────────────────────────────────────
    LaunchedEffect(
        enableFullscreenMode, enableImmersiveMode, enableKeepScreenOn,
        enableOrientationLock, selectedOrientation,
        enablePullToRefresh, enableLoadingAnimation, statusBarColor,
        statusBarAutoAdapt, statusBarColorSource,
        iconUri,
        webSourcePath, entryFileName,
        enablePackageProtection, protectionOptions,
        enableCustomSignature, keystoreFileUri, keystoreAlias,
        keystoreStorePwd, keystoreKeyPwd
    ) {
        onConfigChange(
            ApkProjectConfigData(
                enableFullscreenMode     = enableFullscreenMode,
                enableImmersiveMode      = enableImmersiveMode,
                enableKeepScreenOn       = enableKeepScreenOn,
                enableOrientationLock    = enableOrientationLock,
                selectedOrientation      = selectedOrientation,
                enablePullToRefresh      = enablePullToRefresh,
                enableLoadingAnimation   = enableLoadingAnimation,
                statusBarColor           = statusBarColor.trim(),
                statusBarAutoAdapt       = statusBarAutoAdapt,
                statusBarColorSource     = statusBarColorSource,
                iconUri                  = iconUri,
                webSourcePath            = webSourcePath.trim().trimEnd('/'),
                entryFileName            = entryFileName.trim().trimStart('/'),
                enablePackageProtection  = enablePackageProtection,
                protectionOptions        = protectionOptions,
                enableCustomSignature    = enableCustomSignature,
                keystoreFileUri          = keystoreFileUri,
                keystoreAlias            = keystoreAlias,
                keystoreStorePwd         = keystoreStorePwd,
                keystoreKeyPwd           = keystoreKeyPwd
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
                text       = "APK 项目配置",
                style      = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier   = Modifier.padding(bottom = 12.dp)
            )

            // ── 图标选择 ──────────────────────────────────
            Text(
                text       = "应用图标",
                style      = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier   = Modifier.padding(bottom = 6.dp)
            )
            OutlinedButton(
                onClick  = { iconPickerLauncher.launch("image/*") },
                modifier = Modifier.fillMaxWidth(),
                shape    = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Image, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (iconUri != null) "已选择应用图标 ✓"
                    else "选择应用图标（PNG / WebP / JPG）"
                )
            }
            if (iconUri != null) {
                TextButton(
                    onClick  = { iconUri = null },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("清除图标", color = MaterialTheme.colorScheme.error)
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
                    Icon(
                        Icons.Default.HelpOutline, "帮助",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            AnimatedVisibility(visible = showPathHelp) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    Text(
                        text = "• 打包目录：项目根目录下要打包进 APK 的文件夹路径\n" +
                               "  例如：web、dist、build/output\n" +
                               "• 入口文件：相对于打包目录的 HTML 启动文件\n" +
                               "  例如：index.html、pages/home.html\n" +
                                "• APK / Node.js 项目填写本地目录",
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

            // ── 显示配置 ──────────────────────────────────
            SwitchOption(
                title           = "全屏模式",
                description     = "应用以全屏模式运行",
                checked         = enableFullscreenMode,
                onCheckedChange = { enableFullscreenMode = it }
            )

            SwitchOption(
                title           = "保持屏幕常亮",
                description     = "应用运行时屏幕不熄灭",
                checked         = enableKeepScreenOn,
                onCheckedChange = { enableKeepScreenOn = it }
            )

            SwitchOption(
                title           = "屏幕方向锁定",
                description     = "强制以横屏方向运行应用",
                checked         = enableOrientationLock,
                onCheckedChange = {
                    enableOrientationLock = it
                    selectedOrientation = if (it) Orientation.LANDSCAPE else Orientation.AUTO
                }
            )

            SwitchOption(
                title           = "下拉刷新",
                description     = "允许用户下拉手势刷新页面",
                checked         = enablePullToRefresh,
                onCheckedChange = { enablePullToRefresh = it }
            )

            SwitchOption(
                title           = "加载动画",
                description     = "页面加载时显示转圈加载指示器",
                checked         = enableLoadingAnimation,
                onCheckedChange = { enableLoadingAnimation = it }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

            // ── 打包保护 ──────────────────────────────────
            SwitchOption(
                title           = "打包保护",
                description     = "启用多重代码与资源保护策略，大幅提高逆向难度",
                checked         = enablePackageProtection,
                onCheckedChange = { enablePackageProtection = it }
            )

            AnimatedVisibility(
                visible = enablePackageProtection,
                enter   = VdsMotion.fadeEnter + expandVertically(),
                exit    = VdsMotion.fadeExit + shrinkVertically()
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    colors   = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text       = "保护选项（可多选叠加，越多越难破解）",
                            style      = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier   = Modifier.padding(bottom = 8.dp)
                        )

                        // 分两列排布，遍历所有 ProtectionOption
                        val options = ProtectionOption.values().toList()
                        options.chunked(2).forEach { rowOptions ->
                            Row(
                                modifier              = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowOptions.forEach { opt ->
                                    CheckboxOption(
                                        text           = opt.displayName,
                                        checked        = opt in protectionOptions,
                                        onCheckedChange = { checked ->
                                            protectionOptions = if (checked)
                                                protectionOptions + opt
                                            else
                                                protectionOptions - opt
                                        },
                                        modifier       = Modifier.weight(1f)
                                    )
                                }
                                // 若该行只有一个元素，用 Spacer 补齐
                                if (rowOptions.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }

                        // 选项说明
                        if (protectionOptions.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(
                                        "已启用保护说明：",
                                        style      = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color      = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    protectionOptions.forEach { opt ->
                                        Text(
                                            "• ${opt.displayName}：${opt.description}",
                                            style    = MaterialTheme.typography.bodySmall,
                                            color    = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

            // ── 自定义签名 ────────────────────────────────
            SwitchOption(
                title           = "自定义签名",
                description     = "使用自定义 Keystore 文件对 APK 签名",
                checked         = enableCustomSignature,
                onCheckedChange = { enableCustomSignature = it }
            )

            AnimatedVisibility(
                visible = enableCustomSignature,
                enter   = VdsMotion.fadeEnter + expandVertically(),
                exit    = VdsMotion.fadeExit + shrinkVertically()
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    colors   = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(
                        modifier            = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text       = "签名配置",
                            style      = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )

                        OutlinedButton(
                            onClick  = { keystorePickerLauncher.launch("*/*") },
                            modifier = Modifier.fillMaxWidth(),
                            shape    = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Folder, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (keystoreFileUri != null) "已选择 Keystore 文件 ✓"
                                else "选择 Keystore 文件"
                            )
                        }

                        OutlinedTextField(
                            value         = keystoreAlias,
                            onValueChange = { keystoreAlias = it },
                            label         = { Text("别名 (Alias)") },
                            modifier      = Modifier.fillMaxWidth(),
                            singleLine    = true
                        )

                        OutlinedTextField(
                            value         = keystoreStorePwd,
                            onValueChange = { keystoreStorePwd = it },
                            label         = { Text("密钥库密码") },
                            modifier      = Modifier.fillMaxWidth(),
                            singleLine    = true,
                            visualTransformation = if (showStorePwd)
                                VisualTransformation.None
                            else
                                PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showStorePwd = !showStorePwd }) {
                                    Icon(
                                        if (showStorePwd) Icons.Default.Visibility
                                        else Icons.Default.VisibilityOff,
                                        null
                                    )
                                }
                            }
                        )

                        OutlinedTextField(
                            value         = keystoreKeyPwd,
                            onValueChange = { keystoreKeyPwd = it },
                            label         = { Text("密钥密码") },
                            modifier      = Modifier.fillMaxWidth(),
                            singleLine    = true,
                            visualTransformation = if (showKeyPwd)
                                VisualTransformation.None
                            else
                                PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showKeyPwd = !showKeyPwd }) {
                                    Icon(
                                        if (showKeyPwd) Icons.Default.Visibility
                                        else Icons.Default.VisibilityOff,
                                        null
                                    )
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
data class ApkProjectConfigData(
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
    val iconUri:               Uri?        = null,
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
    val customDetectList: String = "",
    val securityPolicy: ShellSecurityPolicy = ShellSecurityPolicy(),
    val startupPerformanceMode: ShellStartupPerformanceMode = ShellStartupPerformanceMode.BALANCED,
    // 签名
    val enableCustomSignature: Boolean = false,
    val keystoreFileUri:       Uri?        = null,
    val keystoreAlias:         String  = "",
    val keystoreStorePwd:      String  = "",
    val keystoreKeyPwd:        String  = ""
)