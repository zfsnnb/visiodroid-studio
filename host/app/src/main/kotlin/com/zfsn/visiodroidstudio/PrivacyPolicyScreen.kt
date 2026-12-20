@file:OptIn(ExperimentalMaterial3Api::class)

package com.zfsn.visiodroidstudio.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import com.zfsn.visiodroidstudio.ConsentGateState
import com.zfsn.visiodroidstudio.REQUIRED_CONSENT_READ_MILLIS
import com.zfsn.visiodroidstudio.hasReachedPolicyBottom
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay

// ==========================================
// 数据模型
// ==========================================

data class PolicySection(
    val title: String,
    val icon: ImageVector,
    val content: @Composable () -> Unit
)

// ==========================================
// 主屏幕
// ==========================================

@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    // 改用普通滚动，保证全部内容一次性加载
    val scrollState = rememberScrollState()

    // 顶栏滚动联动分割线（通过 ScrollState.value 判断偏移量）
    val showTopBarDivider by remember {
        derivedStateOf { scrollState.value > 50 }
    }

    // @Composable 函数，直接在 composable 作用域内调用
    val policySections = buildPolicySections()

    Scaffold(
        topBar = {
            // ✅ 去掉 windowInsets = WindowInsets(0)，与 AboutUsScreen 保持一致
            //    让 Scaffold 正确处理系统状态栏高度，避免内容被状态栏遮挡
            Column {
                TopAppBar(
                    title = {
                        Text(
                            "隐私政策与服务协议",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "返回",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
                // 顶栏底部分割线，滚动后显示
                AnimatedVisibility(
                    visible = showTopBarDivider,
                    enter = VdsMotion.fadeEnter,
                    exit = VdsMotion.fadeExit
                ) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        thickness = 0.5.dp
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(scrollState)
        ) {
            // 顶栏已经提供页面标题，正文头部只保留版本和阅读索引，避免重复标题卡片。
            PolicyOverview(policySections)

            // 全部条款卡片一次性渲染
            policySections.forEach { section ->
                PolicySectionBlock(
                    title = section.title,
                    icon = section.icon,
                    content = section.content
                )
            }

            // 底部版权区：与 AboutUsScreen 对齐，bottom = 48.dp
            PolicyFooter()
        }
    }
}

// ==========================================
// Hero 头图区
// ==========================================

@Composable
private fun PolicyHeader() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Gavel, null, modifier = Modifier.size(19.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("VisioDroid Studio", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("重点说明与完整条款", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("V3.0", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                Text("2026.07 更新", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Single vertical reading card for the policy overview. Keeping the identity,
 * version, reading index and key notice together prevents the top of the page
 * from looking like several unrelated horizontal strips.
 */
@Composable
private fun PolicyOverview(sections: List<PolicySection>) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.Gavel,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        "VisioDroid Studio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "重点说明与完整条款",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "V3.0",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "2026.07 更新",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Icon(
                    Icons.Rounded.ListAlt,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text("阅读目录", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "${sections.size} 章 · 必要权限已标注",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("使用前请阅读重点条款", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "本地优先、权限、账号与第三方服务说明",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ==========================================
// 条款卡片
// ==========================================

@Composable
private fun PolicySectionBlock(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    title,
                    fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
            }

            PolicySectionDivider()

            content()
    }
}

@Composable
private fun PolicySectionDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 12.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        thickness = 0.7.dp,
    )
}

// ==========================================
// 权限说明行
// ==========================================

@Composable
fun PermissionLine(name: String, desc: String, critical: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (critical)
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.15f)
                else
                    MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.18f)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Surface(
            color = if (critical) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
            shape = RoundedCornerShape(4.dp),
            modifier = Modifier
                .padding(top = 3.dp)
                .width(3.dp)
                .height(36.dp)
        ) {}

        Spacer(Modifier.width(10.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Spacer(Modifier.width(6.dp))
                if (critical) {
                    Surface(
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            "必要",
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            "可选",
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                desc,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 17.sp
            )
        }
    }
}

// ==========================================
// 底部版权区
// ==========================================

@Composable
private fun PolicyFooter() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp, bottom = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        HorizontalDivider(
            modifier = Modifier
                .fillMaxWidth(0.3f)
                .padding(bottom = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        Text(
            "Copyright © 2026 VisioDroid Studio",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            "Powered by 追风少年",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "本协议最终解释权归追风少年所有",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
            fontSize = 10.sp
        )
    }
}

@Composable
fun ConsentGateScreen(
    onAgree: () -> Boolean,
    onDecline: () -> Unit,
    onGranted: () -> Unit
) {
    val scrollState = rememberScrollState()
    val lifecycleOwner = LocalLifecycleOwner.current
    var gateState by remember {
        mutableStateOf(
            ConsentGateState(
                isForeground = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            )
        )
    }
    var policyLayoutReady by remember { mutableStateOf(false) }
    val onPolicyLayoutReady = remember { { policyLayoutReady = true } }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> gateState = gateState.onForegroundChanged(true)
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> gateState = gateState.onForegroundChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(gateState.isForeground, gateState.consentGranted) {
        while (gateState.isForeground && !gateState.consentGranted) {
            delay(250L)
            gateState = gateState.onForegroundElapsed(250L)
        }
    }
    LaunchedEffect(scrollState.value, scrollState.maxValue, policyLayoutReady) {
        if (hasReachedPolicyBottom(scrollState.value, scrollState.maxValue, policyLayoutReady)) {
            gateState = gateState.onScrollChanged(true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("隐私政策与服务协议", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onDecline) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                ),
            )
        },
        bottomBar = {
            Surface(shadowElevation = 8.dp) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val agreeAction = {
                        gateState = gateState.onPersistStarted()
                        val success = onAgree()
                        gateState = gateState.onPersistResult(success)
                        if (success) onGranted()
                    }
                    val remainingSeconds = ((REQUIRED_CONSENT_READ_MILLIS - gateState.foregroundReadMillis).coerceAtLeast(0L) + 999L) / 1000L
                    Text(
                        when {
                            remainingSeconds > 0 -> "请继续阅读 ${remainingSeconds} 秒并查看完整正文"
                            !gateState.reachedBottom -> "请查看正文底部"
                            else -> "阅读条件已完成，请选择是否同意"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = gateState.errorMessage?.let { MaterialTheme.colorScheme.error }
                            ?: MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    gateState.errorMessage?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onDecline,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Text("拒绝并退出", maxLines = 1, fontSize = 12.sp)
                        }
                        Button(
                            enabled = gateState.canAgree,
                            onClick = agreeAction,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp)
                        ) {
                            Text(
                                if (gateState.isPersisting) "正在保存" else "同意并继续",
                                maxLines = 1,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        ConsentPolicyContent(
            scrollState = scrollState,
            contentPadding = padding,
            onLayoutReady = onPolicyLayoutReady
        )
    }
}

@Composable
private fun ConsentPolicyContent(
    scrollState: ScrollState,
    contentPadding: PaddingValues,
    onLayoutReady: () -> Unit
) {
    val policySections = buildPolicySections()
    Column(
        Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(scrollState)
            .onGloballyPositioned { onLayoutReady() }
    ) {
        PolicyOverview(policySections)
        policySections.forEach { PolicySectionBlock(it.title, it.icon, it.content) }
        PolicyFooter()
    }
}

// ==========================================
// 条款数据工厂（@Composable，直接在 composable 作用域调用，不可放入 remember{}）
// ==========================================

@Composable
private fun buildPolicySections(): List<PolicySection> = listOf(

    PolicySection("一、总则与协议说明", Icons.Rounded.AssignmentLate) {
        PolicyBodyText(
            "欢迎使用 VisioDroid Studio（以下简称\"本产品\"或\"本应用\"）。本隐私政策及用户服务协议（以下简称\"本协议\"）由追风少年工作室（以下简称\"我们\"）制订并发布，旨在向您说明我们如何收集、使用、存储和保护您的个人信息，以及您作为用户所享有的权利与应承担的义务。\n\n" +
                    "在使用本产品之前，请您仔细阅读本协议的全部内容。完成规定阅读条件并点击\"同意并继续\"，且同意状态成功保存后，即表示您理解并接受本协议全部条款。拒绝协议将退出应用。\n\n" +
                    "我们保留在法律许可范围内修订本协议的权利。协议版本升级后，应用会再次展示全文并要求您重新完成阅读和明确同意。"
        )
    },

    PolicySection("二、本地项目文件与编辑草稿", Icons.Rounded.FolderOpen) {
        PolicyBodyText(
            "1. 本地优先：本产品的核心编辑、预览、构建和运行时管理功能主要在设备本地执行。本地项目文件包括 HTML、CSS、JavaScript、PHP、图片、音视频、配置文件、Android 工程文件及用户导入的其他资源。\n\n" +
                    "2. 编辑草稿：编辑器可能保存最近打开文件、光标位置、主题、字号、自动保存草稿、临时预览文件和用户偏好，用于恢复工作状态。上述数据通常保存在应用私有目录或用户主动选择的项目目录中。\n\n" +
                    "3. 项目访问范围：应用仅在用户打开、创建、导入、预览、构建、备份或运行项目时处理对应文件。用户主动授予外部目录访问权限后，应用会按功能需要读取或写入该目录中的文件。"
        )
    },

    PolicySection("三、权限、插件与运行时", Icons.Rounded.AdminPanelSettings) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PermissionLine(
                "文件读写权限",
                "用于读取用户指定的项目源代码目录、资源文件、备份包和导出产物，并在保存、重命名、删除、构建、备份时写入必要文件。",
                true
            )
            PermissionLine(
                "安装未知来源应用",
                "当用户完成项目打包并需要一键安装调试时，本应用将唤起系统安装界面（由 Android 系统接管）。本应用不会在后台静默安装任何软件，全程需要用户确认。",
                true
            )
            PermissionLine(
                "网络访问权限",
                "用于账号、排行榜、更新、公告、下载、外部链接访问、QQ头像加载以及用户主动打开的 WebView预览页面。网络请求的内容取决于用户访问的页面和所使用的功能。",
                true
            )
            PermissionLine(
                "悬浮窗权限",
                "用于用户主动开启的悬浮工具入口或辅助操作面板。该权限由系统授权和管理，关闭后相关悬浮功能停止工作。",
                false
            )
            PermissionLine(
                "振动权限",
                "用于操作成功或失败的触觉反馈。该能力仅触发设备振动，不用于读取项目内容或账号资料。",
                false
            )
            PermissionLine(
                "相机、麦克风与位置",
                "仅在用户项目通过 WebView 或 VDS 接口主动调用对应能力时申请系统授权。授权结果、媒体内容和位置信息由用户选择的项目逻辑处理；拒绝后对应项目功能停止。",
                false
            )
        }
    },

    PolicySection("四、插件、WebView预览与 Node/PHP运行时", Icons.Rounded.Extension) {
        PolicyBodyText(
            "1. 插件：插件通常放在项目 .plugins 目录中，包含 plugin.json 与脚本文件。插件可通过宿主开放的 PluginAPI 注入按钮、菜单、横幅、状态栏、快捷命令和 UI 插槽。插件元数据、启用状态和加载错误会用于插件管理页面展示。\n\n" +
                    "2. 插件边界：插件运行在宿主提供的脚本环境内，能够影响编辑器界面中的扩展点。用户应只安装可信来源插件，并自行评估插件代码对项目内容和工作流的影响。\n\n" +
                    "3. WebView预览：预览功能会在本地 WebView 中打开项目页面、本地临时地址或用户输入的链接。网页自身的脚本、Cookie、缓存、网络请求和第三方资源受 Android WebView 及目标网站行为影响。\n\n" +
                    "4. Node/PHP运行时：应用可管理 Node、PHP、Gradle、JDK 等运行环境，用于本地运行、预览或构建项目。运行时执行的脚本可能读取项目文件、生成依赖缓存、写入日志或访问网络，具体取决于用户项目和命令。\n\n" +
                    "5. 本地终端：用户主动启动终端后，应用会在设备内创建终端会话并执行用户输入的命令。命令可访问的项目文件、网络和运行时资源取决于 Android 授权、终端环境及命令本身；会话输出用于界面展示和排错。\n\n" +
                    "6. MCP：用户主动启用 MCP 服务后，应用可在本机启动服务并向已连接客户端提供用户授权项目范围内的开发工具。连接地址、授权项目和会话由用户管理；远程客户端或用户配置的服务地址可能按照其自身规则处理请求内容。"
        )
    },

    PolicySection("五、账号、排行榜、更新、公告、下载与 QQ头像", Icons.Rounded.CloudSync) {
        PolicyBodyText(
            "1. 在线功能：当用户使用账号、排行榜、在线人员、检查更新、公告、资源下载等功能时，应用需要与对应服务通信，并可能处理用户主动填写的昵称、QQ号、头像标识、排行信息、版本号、设备和网络请求基础信息。\n\n" +
                    "2. QQ头像：关于页或资料页可能通过 QQ 头像地址加载头像图片。加载头像时，头像服务提供方会接收到对应图片请求。\n\n" +
                    "3. 下载内容：应用可能下载更新包、运行时组件、模板、公告图片或项目依赖。下载文件会保存到应用目录、缓存目录或用户选择的位置，并在用户执行安装、解压、导入或清理操作时被继续处理。\n\n" +
                    "4. 外部链接：用户点击 GitHub、Gitee、QQ群、开发者主页、资源页面等外部链接后，将进入第三方应用或网页。第三方平台的数据处理规则由对应平台提供。\n\n" +
                    "5. 安全信息类别：为保障在线服务稳定运行，应用及服务可能处理必要的网络与设备基础信息及账号活动信息。设备信号包括经本地 SHA-256 哈希的硬件、系统和 Widevine DRM 关联值，以及 Root 文件痕迹、test-keys 构建标签、Bootloader、安全补丁级别、Verified Boot 状态、闪存锁定状态和 debuggable 状态。Widevine DRM 原值仅在设备本地参与哈希，不会作为原值上传。\n\n" +
                    "6. 风险评分用途：上述摘要信号用于账号关联分析、异常识别和风险评分，以维护账号与服务安全、排查异常和保护用户权益。风险评分属于辅助风控判断，不作为设备真实性认证，也不证明设备、系统或账号的真实身份。\n\n" +
                    "7. 处理原则：我们遵循必要、适度和透明原则，仅在实现相关用途所需的范围和期限内处理，并依据适用规则进行删除或去标识化。\n\n" +
                    "8. 今日榜：今日榜按上海业务日期统计编辑器在线时长，跨业务日后旧日期的今日时长会按服务端配置清理；累计总榜时长独立保存。"
        )
    },

    PolicySection("六、备份、日志、数据保留和用户控制", Icons.Rounded.SettingsBackupRestore) {
        PolicyBodyText(
            "1. 备份：本地备份会按照用户选择的位置写入项目文件和备份包；云备份仅在用户主动配置服务地址、认证信息并执行备份或恢复时，与该服务通信。备份内容、保留期限和访问控制由用户选择的存储位置及服务配置决定。\n\n" +
                    "2. 日志：部分功能可能产生必要的运行记录和错误信息，用于展示执行结果、排查故障和改进稳定性。\n\n" +
                    "3. 数据保留：本地项目文件、编辑草稿、设置、插件状态、下载缓存、运行时组件、构建输出和日志会保留到用户删除、清理缓存、卸载应用、覆盖项目或使用系统清除数据功能为止。在线账号或排行榜数据按照对应在线功能的页面规则处理。\n\n" +
                    "4. 用户控制：用户可以通过项目文件管理、插件管理、设置页、权限设置、清理缓存、退出账号、删除项目、删除备份、清除应用数据或卸载应用来控制相关数据。撤销权限后，依赖该权限的功能将停止或受限。\n\n" +
                    "5. 在线数据：在线功能相关信息按照实现服务所需的合理期限处理。用户完成必要身份核验后，可以提出查阅、更正、导出、注销或删除请求。"
        )
    },

    PolicySection("七、安全边界与责任限制", Icons.Rounded.GppBad) {
        PolicyBodyText(
            "1. 本产品按现有能力提供编辑、预览、运行、构建、插件和工具箱功能。不同设备、系统版本、WebView 内核、运行时组件、项目依赖和第三方服务状态可能影响功能表现。\n\n" +
                    "2. 应用会尽合理努力保护本地数据和网络通信，但软件、系统、网络和第三方服务均可能存在风险。用户应自行备份重要项目，并谨慎运行来源不明的脚本、插件、依赖和安装包。\n\n" +
                    "3. 用户对自己创建、导入、编辑、运行、构建、发布或分享的项目内容负责。因项目代码、插件、依赖、外部网站、运行命令或第三方服务造成的结果，由用户结合实际场景自行评估。\n\n" +
                    "4. 通信与数据保护：应用采用符合行业实践的安全措施保护通信和必要业务数据，并根据风险变化持续改进保护能力。\n\n" +
                    "5. 服务安全：我们通过身份校验、访问控制、异常识别和安全审计等类别的措施维护账号与服务安全。\n\n" +
                    "6. 反滥用条款：用户应以合法、合理方式使用在线服务。对可能影响服务稳定或其他用户权益的行为，我们会依据必要、适度和透明原则采取保护措施，并提供适用的反馈或申诉渠道。"
        )
    },

    PolicySection("八、第三方服务链接及外部平台声明", Icons.Rounded.Link) {
        PolicyBodyText(
            "1. 本产品内可能包含指向 GitHub、Gitee、QQ群、开发者主页、开源许可证页面、下载地址和用户项目中配置的外部网站链接。\n\n" +
                    "2. 用户离开本应用进入第三方平台后，第三方平台可能收集账号、设备、网络、Cookie、访问记录或提交内容。请在使用前阅读对应平台的规则。\n\n" +
                    "3. 本产品使用若干开源库和 Android 系统能力。开源组件由各自作者维护，并受各自许可证约束。\n\n" +
                    "4. 广告服务：应用可能接入第三方广告 SDK，用于广告展示、激励支持和必要的加载诊断。广告服务提供方可能按照其规则处理设备与网络基础信息、广告请求和展示结果；应用仅在实现广告功能和排查展示问题所需范围内使用相关结果。"
        )
    },

    PolicySection("九、隐私权利行使与用户请求响应", Icons.Rounded.ManageAccounts) {
        PolicyBodyText(
            "您可以通过以下方式管理自己的信息和功能授权：\n\n" +
                    "1. 查阅与更正：在应用设置、项目目录、插件管理、账号或排行榜资料页面查看和修改相关信息。\n\n" +
                    "2. 删除与清理：删除项目文件、清理下载缓存、删除备份、移除插件、清空日志、退出账号，或使用系统应用信息页清除数据。\n\n" +
                    "3. 权限控制：通过系统设置撤销文件、网络相关能力、悬浮窗、通知、安装未知来源等权限。撤销后，相关功能会停止或提示重新授权。\n\n" +
                    "4. 撤回与反馈：用户可在系统设置撤回权限，并可通过关于页联系方式提出在线账号查阅、更正、导出、注销、删除、投诉或申诉请求。运营方将在核验请求人与数据主体关系后反馈处理进度；法律要求保留的数据将在法定期限届满后处理。\n\n" +
                    "5. 未成年人：未成年人应在监护人指导下使用本产品。涉及在线资料或敏感权限时，监护人可通过联系渠道申请查询、更正或删除相关信息。\n\n" +
                    "6. 在线安全信息：用户可以请求查阅、更正或删除与账号相关的必要安全信息；运营方将在完成必要身份核验后依据适用规则处理。"
        )
    },

    PolicySection("十、协议变更与通知机制", Icons.Rounded.Notifications) {
        PolicyBodyText(
            "1. 重大变更通知：若本协议发生涉及用户权益的重大变更（如新增数据收集类型、变更共享范围等），我们将在变更生效前至少 7 日，通过以下方式通知您：应用内弹窗提示、更新日志说明。\n\n" +
                    "2. 非重大变更：对于文字描述的优化、条款结构的调整等非实质性变更，我们将在发布时直接更新本政策，并修改文件顶部的\"最后修订\"日期。\n\n" +
                    "3. 版本升级确认：协议版本发生升级时，应用会重新展示协议门禁。完成前台阅读时长、滚动到底并明确同意后，新版本协议才会生效；拒绝将退出应用。"
        )
    },

    PolicySection("十一、法律适用与争议解决", Icons.Rounded.Balance) {
        PolicyBodyText(
            "1. 生效与查阅：首次启动及协议版本升级时，应用会在主界面前展示本协议。完成前台累计阅读时长并滚动到正文底部后，用户可明确同意或拒绝；同意状态成功保存后协议生效。您也可随时在应用「设置」中查阅完整内容。\n\n" +
                    "2. 准据法：本协议的订立、效力、解释、履行及争议解决均适用中华人民共和国法律（不包含香港特别行政区、澳门特别行政区及台湾地区法律）。\n\n" +
                    "3. 责任边界：用户应评估项目代码、插件、依赖、网络页面和运行命令的来源与用途。运营方依据适用法律承担产品运营责任；第三方服务及用户自主内容产生的责任依据具体行为、过错和适用规则确定。\n\n" +
                    "4. 条款独立性：本协议各条款相互独立。无论任一条款因任何原因被认定为部分或全部无效，均不影响其余条款的效力与执行。\n\n" +
                    "5. 完整协议：本协议构成双方就本产品使用事项的完整协议，取代双方此前就相关事项达成的所有口头或书面协议。"
        )
    },

    PolicySection("十二、AI 协作开发与劳动价值", Icons.Rounded.Psychology) {
        PolicyBodyText(
            "本产品大量使用 AI 协作开发。AI 是提高检索、编码和验证效率的工程工具，需求分析、架构取舍、持续调试、产品方向、交互设计、回归验证、兼容性处理、发布质量和维护责任均由开发者承担。会向 AI 提问只是起点，把大量零散输出筛选、修正并整合成稳定可交付的产品，需要持续判断、实践和负责。\n\n" +
                    "一个能运行的片段与一个长期可用的产品之间，隔着真实设备适配、异常链路处理、性能优化、数据安全、版本迁移和无数次回归。每次系统升级、依赖变化和用户反馈都可能带来新问题，定位并修复 Bug、保持功能兼容、更新文档和持续发布会长期消耗时间与精力。这些工作不会因为使用 AI 自动消失，也不会由一句提示词自动完成。\n\n" +
                    "任何人都可以使用同类工具，产品价值由最终交付、测试覆盖、使用体验和长期维护共同证明。声称‘我也会用 AI’的人，可以用完整成品、可靠测试、持续更新和问题修复记录展示能力。只动嘴评价工具、跳过实际交付的人，展示的是观点；真正承担开发的人，交付的是结果、时间和责任。拿 AI 当作贬低开发劳动的理由，只会暴露对软件工程复杂度和长期成本的低估。\n\n" +
                    "我们公开说明 AI 协作，是对开发过程保持透明，也是对现代工程工具的正常使用。我们接受基于事实、体验和代码质量的批评，并持续修复可验证的问题。本说明用于维护开发劳动的基本尊重，不针对任何个人或群体。"
        )
    },

    PolicySection("十三、联系我们与反馈渠道", Icons.Rounded.ContactSupport) {
        PolicyBodyText(
            "若您对本协议有任何疑问、投诉或建议，欢迎通过以下渠道联系我们：\n\n" +
                    "• 开发者邮箱：opensource@example.com\n" +
                    "• 官方交流群：可前往应用「设置」-「关于我们」页面，点击加入官方交流群按钮即可进入\n\n" +
                    "隐私请求将在完成必要身份核验后登记处理。发生可能影响用户权益的数据安全事件时，我们将依据适用规则采取处置措施，并通过应用内通知或已提供的联系方式告知事件概况、影响范围和建议措施。\n\n感谢您信任并使用 VisioDroid Studio。"
        )
    }
)

// ==========================================
// 正文文本通用组件
// ==========================================

@Composable
private fun PolicyBodyText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        lineHeight = 20.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        letterSpacing = 0.1.sp
    )
}
