package com.zfsn.visiodroidstudio

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveLoadingIndicator
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.sin

// ============================================================================
// SharedPreferences 常量
// ============================================================================
const val PREFS_APP      = "VisioDroid_App_Prefs"
const val KEY_ONBOARDING = "hasCompletedOnboarding"

private const val ONBOARDING_PAGE_COUNT = 4

private enum class OnboardingBuildMode(
    val title: String,
    val subtitle: String,
    val detail: String,
    val icon: ImageVector
) {
    SHELL(
        title = "极速容器打包",
        subtitle = "轻量快照",
        detail = "适用于前端混合、Web 项目与原型快速验证。",
        icon = Icons.Default.Bolt
    ),
    COMPILE(
        title = "原生全链路编译",
        subtitle = "完整 Gradle",
        detail = "依赖标准构建链路，支持自定义签名与代码发布。",
        icon = Icons.Default.DeveloperMode
    ),
    PROTECTED(
        title = "高阶安全防护",
        subtitle = "安全加固",
        detail = "集成 DEX 动态保护与核心资产 SO 隔离壳技术。",
        icon = Icons.Default.EnhancedEncryption
    )
}

// ============================================================================
// 工具函数：检测存储权限
// ============================================================================
fun isStoragePermissionGranted(context: Context): Boolean {
    return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
            Environment.isExternalStorageManager()
        else -> {
            val read = ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            val write = ContextCompat.checkSelfPermission(
                context, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            read && write
        }
    }
}

// ============================================================================
// 工具函数：检测安装未知应用权限
// ============================================================================
fun isInstallUnknownAppsGranted(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.packageManager.canRequestPackageInstalls()
    } else {
        true
    }
}

// ============================================================================
// 流光绚丽动态背景
// ============================================================================
@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
private fun OnboardingBackground(blobPrimary: Color, blobAccent: Color) {
    val density       = LocalDensity.current
    val configuration = LocalConfiguration.current
    val screenW = with(density) { configuration.screenWidthDp.dp.toPx() }
    val screenH = with(density) { configuration.screenHeightDp.dp.toPx() }

    val animPrimary by animateColorAsState(blobPrimary, tween(800), label = "bp")
    val animAccent  by animateColorAsState(blobAccent,  tween(800), label = "ba")
    val animBg      by animateColorAsState(MaterialTheme.colorScheme.surface, tween(600), label = "bg")

    val cyan   = Color(0xFF00E5FF)
    val warm   = Color(0xFFFF7043)
    val violet = Color(0xFF9575CD)

    val inf = rememberInfiniteTransition(label = "bg_inf")
    val t1 by inf.animateFloat(
        0f, (2 * Math.PI).toFloat(),
        infiniteRepeatable(tween(22000, easing = LinearEasing), RepeatMode.Restart), label = "t1"
    )
    val t2 by inf.animateFloat(
        0f, (2 * Math.PI).toFloat(),
        infiniteRepeatable(tween(28000, easing = LinearEasing), RepeatMode.Restart), label = "t2"
    )

    Box(modifier = Modifier.fillMaxSize().background(animBg)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .blur(120.dp)
                .graphicsLayer { alpha = 0.95f }
        ) {
            val alpha = if (animBg.luminance() < 0.5f) 0.14f else 0.09f
            drawCircle(
                color  = animPrimary.copy(alpha = alpha),
                center = Offset(screenW * 0.5f + screenW * 0.3f * cos(t1),
                                screenH * 0.35f + screenH * 0.25f * sin(t1)),
                radius = screenW * 0.7f
            )
            drawCircle(
                color  = animAccent.copy(alpha = alpha),
                center = Offset(screenW * 0.5f - screenW * 0.3f * cos(t2),
                                 screenH * 0.65f - screenH * 0.25f * sin(t2)),
                radius = screenW * 0.6f
            )
            drawCircle(
                color = cyan.copy(alpha = alpha * 0.7f),
                center = Offset(screenW * 0.1f + screenW * 0.15f * sin(t1), screenH * 0.2f),
                radius = screenW * 0.4f
            )
            drawCircle(
                color = warm.copy(alpha = alpha * 0.65f),
                center = Offset(screenW * 0.9f, screenH * 0.15f + screenH * 0.1f * cos(t2)),
                radius = screenW * 0.35f
            )
            drawCircle(
                color = violet.copy(alpha = alpha * 0.6f),
                center = Offset(screenW * 0.8f, screenH * 0.85f),
                radius = screenW * 0.45f
            )
        }
    }
}

// ============================================================================
// OnboardingScreen 主架构
// ============================================================================
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun OnboardingScreen(
    onFinish: () -> Unit,
    onOpenTerminalEnvironment: (() -> Unit)? = null,
    initialPage: Int = 0
) {
    val context        = LocalContext.current
    val scope          = rememberCoroutineScope()
    val pagerState     = rememberPagerState(
        initialPage = initialPage.coerceIn(0, ONBOARDING_PAGE_COUNT - 1),
        pageCount = { ONBOARDING_PAGE_COUNT }
    )
    var permGranted    by remember { mutableStateOf(isStoragePermissionGranted(context)) }
    var installGranted by remember { mutableStateOf(isInstallUnknownAppsGranted(context)) }
    var envStatus      by remember { mutableStateOf<AcsEnvironmentStatus?>(null) }
    var hasObservedInitialResume by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    var showExit  by remember { mutableStateOf(false) }
    val exitAlpha by animateFloatAsState(
        targetValue   = if (showExit) 1f else 0f,
        animationSpec = tween(500, easing = FastOutSlowInEasing),
        label         = "exit_alpha"
    )

    val legacyLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results -> if (results.values.all { it }) permGranted = true }

    val requestStoragePermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                           Uri.parse("package:${context.packageName}"))
                )
            } catch (_: Exception) {
                try { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
                catch (_: Exception) {}
            }
        } else {
            legacyLauncher.launch(arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ))
        }
    }

    val requestInstallPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                           Uri.parse("package:${context.packageName}"))
                )
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(Unit) {
        envStatus = withContext(Dispatchers.IO) { AcsEnvironmentManager.status(context) }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permGranted    = isStoragePermissionGranted(context)
                installGranted = isInstallUnknownAppsGranted(context)
                if (hasObservedInitialResume) {
                    scope.launch {
                        envStatus = withContext(Dispatchers.IO) { AcsEnvironmentManager.status(context) }
                    }
                } else {
                    hasObservedInitialResume = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val currentPage      = pagerState.currentPage
    val isPermPage       = currentPage == 1
    val isEnvPage        = currentPage == 2
    val isLastPage       = currentPage == ONBOARDING_PAGE_COUNT - 1
    val allPermsGranted  = permGranted && installGranted
    val environmentReady = envStatus?.hasRequiredBuildTools == true

    val colorScheme = MaterialTheme.colorScheme

    val blobPrimary by animateColorAsState(
        targetValue = when {
            isPermPage && allPermsGranted -> colorScheme.primary
            isPermPage                    -> colorScheme.error
            isEnvPage                     -> colorScheme.secondary
            isLastPage                    -> colorScheme.tertiary
            else                          -> colorScheme.primary
        },
        animationSpec = tween(600), label = "blob_p"
    )
    val blobAccent by animateColorAsState(
        targetValue = when {
            isPermPage && allPermsGranted -> colorScheme.tertiary
            isPermPage                    -> colorScheme.onErrorContainer
            isEnvPage                     -> colorScheme.primaryContainer
            isLastPage                    -> colorScheme.secondaryContainer
            else                          -> colorScheme.secondary
        },
        animationSpec = tween(600), label = "blob_a"
    )

    val contentColor by animateColorAsState(
        targetValue   = if (colorScheme.surface.luminance() < 0.5f) Color.White else Color.Black,
        animationSpec = tween(400),
        label         = "content_color"
    )

    val userScrollEnabled = !(isPermPage && !allPermsGranted)

    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Scaffold(
            containerColor      = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                OnboardingBottomBar(
                    pagerState          = pagerState,
                    isLastPage          = isLastPage,
                    isPermPage          = isPermPage,
                    permGranted         = allPermsGranted,
                    activeColor         = colorScheme.primary,
                    onRequestPermission = {
                        when {
                            !permGranted -> requestStoragePermission()
                            !installGranted -> requestInstallPermission()
                        }
                    },
                    onBack = {
                        scope.launch {
                            if (currentPage > 0) pagerState.animateScrollToPage(
                                currentPage - 1, animationSpec = tween(350, easing = FastOutSlowInEasing)
                            )
                        }
                    },
                    onNext = {
                        scope.launch {
                            when {
                                isLastPage -> {
                                    context.getSharedPreferences(PREFS_APP, Context.MODE_PRIVATE)
                                        .edit().putBoolean(KEY_ONBOARDING, true).apply()
                                    showExit = true
                                    delay(500)
                                    onFinish()
                                }
                                isPermPage && !allPermsGranted -> {
                                    when {
                                        !permGranted -> requestStoragePermission()
                                        !installGranted -> requestInstallPermission()
                                    }
                                }
                                else -> pagerState.animateScrollToPage(
                                    currentPage + 1, animationSpec = tween(350, easing = FastOutSlowInEasing)
                                )
                            }
                        }
                    }
                )
            }
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize()) {
                OnboardingBackground(blobPrimary = blobPrimary, blobAccent = blobAccent)
                HorizontalPager(
                    state             = pagerState,
                    modifier          = Modifier.fillMaxSize().padding(padding),
                    userScrollEnabled = userScrollEnabled
                ) { page ->
                    when (page) {
                        0 -> WelcomePage()
                        1 -> PermissionPage(
                            permGranted    = permGranted,
                            installGranted = installGranted,
                            onRequestStoragePermission  = requestStoragePermission,
                            onRequestInstallPermission  = requestInstallPermission
                        )
                        2 -> EnvironmentSetupPage(onOpenTerminalEnvironment = onOpenTerminalEnvironment)
                        3 -> BuildModePage(environmentReady = environmentReady)
                    }
                }
            }
        }
    }

    // 平滑退场动效遮罩
    if (showExit || exitAlpha > 0f) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colorScheme.surface)
                .then(if (exitAlpha < 1f) Modifier.graphicsLayer { alpha = exitAlpha } else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher),
                    contentDescription = "VisioDroid Studio",
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(24.dp))
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("VisioDroid Studio", fontWeight = FontWeight.Bold, fontSize = 22.sp, color = colorScheme.onSurface)
                    Text("构筑创意，即刻启航…", fontSize = 14.sp, color = colorScheme.onSurfaceVariant)
                }
                ExpressiveLoadingIndicator(
                    modifier = Modifier.size(40.dp),
                    color = colorScheme.primary
                )
            }
        }
    }
}

// ============================================================================
// 导航组件：优雅的底部控制栏
// ============================================================================
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun OnboardingBottomBar(
    pagerState          : PagerState,
    isLastPage          : Boolean,
    isPermPage          : Boolean,
    permGranted         : Boolean,
    activeColor         : Color,
    onRequestPermission : () -> Unit,
    onBack              : () -> Unit,
    onNext              : () -> Unit,
) {
    val needsPerm = isPermPage && !permGranted

    Row(
        modifier              = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 24.dp)
            .navigationBarsPadding(),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // 左：返回按钮
        Box(modifier = Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            val backVisible = pagerState.currentPage > 0
            val backAlpha by animateFloatAsState(targetValue = if (backVisible) 1f else 0f, animationSpec = tween(250), label = "b_a")
            val backScale by animateFloatAsState(targetValue = if (backVisible) 1f else 0.7f, animationSpec = tween(250), label = "b_s")

            IconButton(
                onClick  = onBack,
                modifier = Modifier
                    .size(52.dp)
                    .graphicsLayer {
                        alpha  = backAlpha
                        scaleX = backScale
                        scaleY = backScale
                    },
                enabled = backVisible
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = LocalContentColor.current.copy(alpha = 0.8f))
            }
        }

        // 中：指示点（动态弹性形变）
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            repeat(pagerState.pageCount) { idx ->
                val sel = pagerState.currentPage == idx
                val w by animateDpAsState(
                    targetValue = if (sel) 24.dp else 8.dp,
                    animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow),
                    label = "dw$idx"
                )
                val c by animateColorAsState(
                    targetValue = if (sel) activeColor else LocalContentColor.current.copy(alpha = 0.2f),
                    animationSpec = tween(250), label = "dc$idx"
                )
                Box(Modifier.height(8.dp).width(w).clip(CircleShape).background(c))
            }
        }

        // 右：前进或激活授权
        AnimatedContent(
            targetState  = needsPerm,
            transitionSpec = { VdsMotion.fadeContent },
            label        = "rb"
        ) { isPerm ->
            if (isPerm) {
                Button(
                    onClick = onRequestPermission,
                    colors  = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape   = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Lock, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("授予权限", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            } else {
                FilledIconButton(
                    onClick = onNext,
                    modifier = Modifier.size(52.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = activeColor.copy(alpha = 0.9f))
                ) {
                    Icon(
                        imageVector = if (isLastPage) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = if (isLastPage) "开启之旅" else "下一步",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}

// ============================================================================
// 优雅度重构的权限卡片
// ============================================================================
@Composable
private fun PermCard(
    icon      : ImageVector,
    title     : String,
    desc      : String,
    isGranted : Boolean,
    onRequest : () -> Unit
) {
    val borderColor by animateColorAsState(
        if (isGranted) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
        label = "pc_border"
    )
    val containerColor by animateColorAsState(
        if (isGranted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        label = "pc_bg"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape    = RoundedCornerShape(24.dp),
        color    = containerColor,
        border   = BorderStroke(1.dp, borderColor)
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                color = if (isGranted) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon, null, Modifier.size(22.dp),
                        if (isGranted) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(desc, style = MaterialTheme.typography.bodySmall,
                     color = LocalContentColor.current.copy(alpha = 0.6f), lineHeight = 16.sp)
            }
            if (!isGranted) {
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = onRequest,
                    modifier = Modifier.height(38.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("开通", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ============================================================================
// 页面一：极简优美的欢迎页
// ============================================================================
@Composable
private fun WelcomePage() {
    Box(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher),
                contentDescription = "VisioDroid Studio",
                modifier = Modifier
                    .size(112.dp)
                    .clip(RoundedCornerShape(32.dp))
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "VisioDroid Studio",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.5).sp
                    ),
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Innovate the Future on Android",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 0.5.sp
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "立足安卓 · 创造未来",
                    style = MaterialTheme.typography.bodyMedium.copy(color = LocalContentColor.current.copy(alpha = 0.5f)),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

// ============================================================================
// 页面二：更轻盈的权限说明页
// ============================================================================
@Composable
private fun PermissionPage(
    permGranted    : Boolean,
    installGranted : Boolean,
    onRequestStoragePermission : () -> Unit,
    onRequestInstallPermission : () -> Unit
) {
    val allGranted = permGranted && installGranted

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 24.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center
    ) {
        Spacer(Modifier.height(40.dp))
        PageKicker("STEP 2 / ACCESS")
        Spacer(Modifier.height(12.dp))
        Text(
            if (allGranted) "准备就绪" else "安全与权限流",
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (allGranted) "核心沙盒权限配置完毕，已解锁全部开发环境访问权。"
            else "为了能在本地顺畅地创建项目与编译 APK，请开启以下必要权限。",
            style = MaterialTheme.typography.bodyMedium,
            color = LocalContentColor.current.copy(alpha = 0.6f),
            lineHeight = 20.sp
        )

        Spacer(Modifier.height(32.dp))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            PermCard(
                icon      = Icons.Default.AdminPanelSettings,
                title     = "全文件管理访问",
                desc      = "允许读写本地项目、Gradle 缓存以及外部依赖资产。",
                isGranted = permGranted,
                onRequest = onRequestStoragePermission
            )
        } else {
            PermCard(
                icon      = Icons.Default.Storage,
                title     = "读取外部存储",
                desc      = "载入并索引外部项目文件。",
                isGranted = permGranted,
                onRequest = onRequestStoragePermission
            )
            Spacer(Modifier.height(12.dp))
            PermCard(
                icon      = Icons.Default.Save,
                title     = "写入外部存储",
                desc      = "创建、编译并导出项目构建产物。",
                isGranted = permGranted,
                onRequest = onRequestStoragePermission
            )
        }

        Spacer(Modifier.height(12.dp))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PermCard(
                icon      = Icons.Default.Android,
                title     = "应用内快捷安装",
                desc      = "允许应用内直接调起全新编译生成的 APK 安装包。",
                isGranted = installGranted,
                onRequest = onRequestInstallPermission
            )
        }

        Spacer(Modifier.height(80.dp))
    }
}

// ============================================================================
// 页面三：编译环境下载页
// ============================================================================
@Composable
private fun EnvironmentSetupPage(onOpenTerminalEnvironment: (() -> Unit)?) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 24.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        PageKicker("STEP 3 / INFRASTRUCTURE")

        Text(
            "本地编译器链",
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Black)
        )
        Text(
            "全套底层构建工具集可根据您的节奏随时按需安装，环境不占用系统全局存储。",
            style = MaterialTheme.typography.bodyMedium,
            color = LocalContentColor.current.copy(alpha = 0.6f),
            lineHeight = 20.sp
        )

        EnvironmentHeroCard(onOpenTerminalEnvironment = onOpenTerminalEnvironment)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MiniMetricCard("OpenJDK", "v17", Icons.Default.Code, Modifier.weight(1f))
            MiniMetricCard("NDK 编译器", "Native", Icons.Default.Build, Modifier.weight(1f))
            MiniMetricCard("Gradle 内核", "Standalone", Icons.Default.Android, Modifier.weight(1f))
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CompactInfoCard("全栈隔离", "不污染系统空间", Icons.Default.Folder, Modifier.weight(1f))
            CompactInfoCard("暂不配置", "入内通过设置加载", Icons.Default.Schedule, Modifier.weight(1f))
        }

        Spacer(Modifier.height(80.dp))
    }
}

// ============================================================================
// 页面四：构建工作流能力地图
// ============================================================================
@Composable
private fun BuildModePage(environmentReady: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 24.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        PageKicker("FINAL STEP / ARCHITECTURE")

        Text(
            "构建策略矩阵",
            style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Black)
        )
        Text(
            "针对不同的工程量级与安全场景，自由调控底层的打包流水线模式。",
            style = MaterialTheme.typography.bodyMedium,
            color = LocalContentColor.current.copy(alpha = 0.6f),
            lineHeight = 20.sp
        )

        BuildModeShowcase(environmentReady = environmentReady)

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = if (environmentReady) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (environmentReady) Icons.Default.DoneAll else Icons.Default.Info,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = if (environmentReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = if (environmentReady) "基础打包环境已就绪，APK assets 模式可直接构建。"
                           else "安装自托管构建环境后，可在本机完成 APK assets 模式打包。",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalContentColor.current.copy(alpha = 0.7f),
                    lineHeight = 17.sp
                )
            }
        }

        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun BuildModeShowcase(environmentReady: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OnboardingBuildMode.entries.forEach { mode ->
            val available = environmentReady || mode == OnboardingBuildMode.SHELL
            val containerColor = when (mode) {
                OnboardingBuildMode.SHELL -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                else -> if (available) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
            }
            val tintColor = if (available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = containerColor),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(44.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = if (available) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(mode.icon, null, Modifier.size(22.dp), tintColor)
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(mode.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(mode.detail, style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.55f), lineHeight = 15.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    SuggestionChip(
                        onClick = {},
                        label = { Text(if (available) mode.subtitle else "待配置", fontSize = 11.sp) },
                        shape = CircleShape
                    )
                }
            }
        }
    }
}

@Composable
private fun PageKicker(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 1.sp
        )
    }
}

@Composable
private fun EnvironmentHeroCard(onOpenTerminalEnvironment: (() -> Unit)?) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 0.dp)
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                        )
                    )
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ExpressiveLoadingIndicator(modifier = Modifier.size(36.dp), color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("掌上原生开发沙盒", color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("全异步静默按需下载", color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val chipColors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                        labelColor = MaterialTheme.colorScheme.onSurface,
                        leadingIconContentColor = MaterialTheme.colorScheme.primary
                    )
                    AssistChip(onClick = {}, label = { Text("JDK", fontSize = 11.sp) }, leadingIcon = { Icon(Icons.Default.Code, null, Modifier.size(14.dp)) }, colors = chipColors, border = null)
                    AssistChip(onClick = {}, label = { Text("Android SDK", fontSize = 11.sp) }, leadingIcon = { Icon(Icons.Default.Android, null, Modifier.size(14.dp)) }, colors = chipColors, border = null)
                    AssistChip(onClick = {}, label = { Text("CMake NDK", fontSize = 11.sp) }, leadingIcon = { Icon(Icons.Default.Build, null, Modifier.size(14.dp)) }, colors = chipColors, border = null)
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.18f))
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Download, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("环境可在设置页按需安装", fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniMetricCard(title: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, null, Modifier.size(20.dp), MaterialTheme.colorScheme.primary.copy(alpha = 0.8f))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(title, style = MaterialTheme.typography.labelSmall, color = LocalContentColor.current.copy(alpha = 0.45f))
        }
    }
}

@Composable
private fun CompactInfoCard(title: String, desc: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f))
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp), MaterialTheme.colorScheme.primary.copy(alpha = 0.8f))
            Spacer(Modifier.width(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                Text(desc, style = MaterialTheme.typography.labelSmall, color = LocalContentColor.current.copy(alpha = 0.45f))
            }
        }
    }
}
