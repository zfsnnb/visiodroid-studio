package com.zfsn.visiodroidstudio

import android.content.Context
import android.net.Uri
import com.zfsn.visiodroidstudio.ui.expressive.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile
import coil.compose.AsyncImage
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import com.zfsn.visiodroidstudio.utils.Validator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

// ════════════════════════════════════════════════════════════
//  ProjectType 品牌色扩展
// ════════════════════════════════════════════════════════════
private val ProjectType.brandColor: Color
    get() = when (this) {
        ProjectType.WEB     -> Color(0xFF2196F3)
        ProjectType.APK     -> Color(0xFF4CAF50)
        ProjectType.PHP     -> Color(0xFF777BB4)
        ProjectType.NODEJS  -> Color(0xFF339933)
    }

private val ProjectType.brandColorDark: Color
    get() = when (this) {
        ProjectType.WEB     -> Color(0xFF1565C0)
        ProjectType.APK     -> Color(0xFF2E7D32)
        ProjectType.PHP     -> Color(0xFF4F5B93)
        ProjectType.NODEJS  -> Color(0xFF237323)
    }


fun projectTypeDisplayDescription(projectType: ProjectType): String =
    when (projectType) {
        ProjectType.WEB     -> "Web 项目"
        ProjectType.APK     -> "APK 项目"
        ProjectType.PHP     -> "PHP 项目"
        ProjectType.NODEJS  -> "Node.js 项目"
    }

// ════════════════════════════════════════════════════════════
//  卡片 & 特性开关数据类
// ════════════════════════════════════════════════════════════
private data class ProjectTypeCard(
    val type: ProjectType,
    val icon: ImageVector,
    val shortName: String
)

data class ProjectImportResult(
    val success: Boolean,
    val projectPath: String?,
    val message: String
)

private const val MAX_ZIP_ENTRY_BYTES = 64L * 1024 * 1024
private const val MAX_ZIP_TOTAL_BYTES = 256L * 1024 * 1024
private const val MAX_ZIP_ENTRIES = 10_000
private const val MAX_ZIP_DEPTH = 32

private data class FeatureSwitch(
    val key: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val expandable: Boolean = false
)

private val statusBarColorSourceOptions = listOf(
    "auto" to "自动智能",
    "theme-color" to "网页主题色",
    "page-background" to "页面背景",
    "top-element" to "顶部元素",
    "project-color" to "项目主题色"
)

private val projectTypeCards = listOf(
    ProjectTypeCard(ProjectType.WEB,     Icons.Default.Language, "Web"),
    ProjectTypeCard(ProjectType.APK,     Icons.Default.Android,  "APK"),
    ProjectTypeCard(ProjectType.PHP,     Icons.Default.Code,     "PHP"),
    ProjectTypeCard(ProjectType.NODEJS,  Icons.Default.Terminal, "Node")
)

enum class ProjectConfigSection {
    BASIC,
    ANDROID,
    PHP_RUNTIME,
    WEBVIEW_SHELL,
    NODE_RUNTIME,
    ENTRY_AND_PACKAGING,
    SIGNING_AND_PROTECTION
}

fun visibleProjectConfigSections(projectType: ProjectType): Set<ProjectConfigSection> = when (projectType) {
    ProjectType.WEB -> setOf(ProjectConfigSection.BASIC)
    ProjectType.APK -> setOf(
        ProjectConfigSection.BASIC,
        ProjectConfigSection.ANDROID,
        ProjectConfigSection.ENTRY_AND_PACKAGING,
        ProjectConfigSection.SIGNING_AND_PROTECTION
    )
    ProjectType.PHP -> setOf(
        ProjectConfigSection.BASIC,
        ProjectConfigSection.ENTRY_AND_PACKAGING,
        ProjectConfigSection.SIGNING_AND_PROTECTION
    )
    ProjectType.NODEJS -> setOf(
        ProjectConfigSection.BASIC,
        ProjectConfigSection.NODE_RUNTIME,
        ProjectConfigSection.ENTRY_AND_PACKAGING,
        ProjectConfigSection.SIGNING_AND_PROTECTION
    )
}

fun projectSourceSummary(projectType: ProjectType): String = when (projectType) {
    ProjectType.PHP -> "指定 PHP 项目的资源目录与入口文件"
    else -> "指定项目资源目录与入口文件，影响 APK / Node.js 打包"
}

fun projectEntryDescription(projectType: ProjectType): String = when (projectType) {
    ProjectType.PHP -> "项目启动时使用的入口文件"
    else -> "打包后由壳端默认打开的首页文件"
}

fun projectQuickPackagingTitle(projectType: ProjectType): String =
    if (projectType == ProjectType.PHP) "快速打包" else "快速壳打包"

fun projectQuickPackagingDescription(projectType: ProjectType): String =
    if (projectType == ProjectType.PHP) "使用内置模板快速生成可安装应用，项目资源随应用发布"
    else "使用内置壳 APK 注入网页资源，速度更快，资源写入 APK assets"

fun projectCompilePackagingDescription(projectType: ProjectType): String = when (projectType) {
    ProjectType.PHP -> "Gradle 编译，可选 assets、DEX 或 ELF SO 资源模式"
    ProjectType.NODEJS -> "使用隐藏壳工程执行 Gradle 编译；Node.js 资源固定写入 assets"
    else -> "Gradle 编译，可选 assets、DEX 或 ELF SO 资源模式"
}

fun projectBundledResourceDescription(projectType: ProjectType): String =
    if (projectType == ProjectType.PHP) "PHP 项目资源随应用一起发布，可独立安装运行"
    else "HTML、CSS、JS、PHP 复制到壳工程 assets/<打包源目录>，APK 独立安装运行"

fun projectBundledResourceTitle(projectType: ProjectType): String =
    if (projectType == ProjectType.PHP) "随应用发布" else "编译进 APK"

fun projectSdkDescription(projectType: ProjectType, packagingMode: ApkPackagingMode): String =
    if (packagingMode == ApkPackagingMode.COMPILE) {
        "编译打包可设置 minSdk 26-36、targetSdk 33-36；compileSdk 由系统固定为 36，用于满足当前 AndroidX 依赖要求。"
    } else if (projectType == ProjectType.PHP) {
        "当前为快速打包，SDK 由内置模板决定；切换到编译打包后可自定义。"
    } else {
        "当前为快速壳打包，SDK 由内置壳 APK 决定；切换到编译打包后可自定义。"
    }

private const val VDS_MIN_SDK_MIN = 26
private const val VDS_MAX_SDK = 36
private const val VDS_TARGET_SDK_MIN = 33
private const val VDS_COMPILE_SDK_FIXED = 36

private fun normalizeMinSdk(value: String): Int = value.toIntOrNull()?.coerceIn(VDS_MIN_SDK_MIN, VDS_MAX_SDK) ?: VDS_MIN_SDK_MIN
private fun normalizeTargetSdk(value: String, minSdk: Int): Int = (value.toIntOrNull() ?: VDS_MAX_SDK).coerceIn(maxOf(VDS_TARGET_SDK_MIN, minSdk), VDS_MAX_SDK)
private fun normalizeCompileSdk(): Int = VDS_COMPILE_SDK_FIXED

private fun normalizedResourceMode(projectType: ProjectType, packagingMode: ApkPackagingMode, resourceMode: WebResourceMode): WebResourceMode =
    normalizePackagingConfig(projectType, packagingMode, resourceMode, false).resourceMode

private fun isProtectionSupported(projectType: ProjectType, packagingMode: ApkPackagingMode, resourceMode: WebResourceMode): Boolean =
    PackagingCapabilities.forProjectType(projectType).let {
        resourceMode == WebResourceMode.BUNDLED_ASSETS &&
            it.supportsPackaging(packagingMode) && it.supportsResourceMode(resourceMode)
    }

private fun ProjectConfigState.disableUnsupportedProtection() {
    val supported = isProtectionSupported(selectedProjectType, packagingMode, normalizedResourceMode(selectedProjectType, packagingMode, resourceMode))
    if (!supported) {
        apkProtection = false
        wvProtection = false
    }
}

private val apkFeatureSwitches = listOf(
    FeatureSwitch("fullscreen",       "全屏模式",    "隐藏状态栏进入全屏",                    Icons.Default.Fullscreen),
    FeatureSwitch("keepScreen",       "保持常亮",    "运行期间屏幕不熄灭",                    Icons.Default.LightMode),
    FeatureSwitch("orientation",      "锁定屏幕方向","固定应用屏幕方向（横屏）",              Icons.Default.ScreenRotation),
    FeatureSwitch("pullToRefresh",    "下拉刷新",    "允许用户下拉手势刷新页面",              Icons.Default.Refresh),
    FeatureSwitch("loadingAnimation", "加载动画",    "页面加载时显示转圈加载指示器",          Icons.Default.HourglassBottom),
    FeatureSwitch("crashReport",      "壳端错误日志", "崩溃时写入 visiodroid_shell_crash.log", Icons.Default.BugReport),
    FeatureSwitch("securityPolicy",   "壳安全策略",  "WebView 调试、文件访问、外链与缓存策略", Icons.Default.Security, expandable = true),
    FeatureSwitch("protection",       "打包保护",    "AES-GCM、PBKDF2、内存直读、完整性清单", Icons.Default.Shield,   expandable = true),
    FeatureSwitch("signature",        "自定义签名",  "使用自定义 Keystore 文件签名",          Icons.Default.VpnKey,   expandable = true)
)

private val webviewFeatureSwitches = listOf(
    FeatureSwitch("javascript",       "JavaScript",  "启用 JS 脚本执行",                     Icons.Default.Code),
    FeatureSwitch("domStorage",       "DOM 存储",    "支持 localStorage/sessionStorage",     Icons.Default.Storage),
    FeatureSwitch("zoom",             "页面缩放",    "允许双指缩放页面",                      Icons.Default.ZoomIn),
    FeatureSwitch("cache",            "本地缓存",    "缓存页面资源加快加载",                  Icons.Default.CloudDownload),
    FeatureSwitch("cookies",          "Cookies",     "启用 Cookie 存储与发送",               Icons.Default.Cookie),
    FeatureSwitch("pullToRefresh",    "下拉刷新",    "允许用户下拉手势刷新页面",              Icons.Default.Refresh),
    FeatureSwitch("loadingAnimation", "加载动画",    "页面加载时显示转圈加载指示器",          Icons.Default.HourglassBottom),
    FeatureSwitch("crashReport",      "壳端错误日志", "崩溃时写入 visiodroid_shell_crash.log", Icons.Default.BugReport),
    FeatureSwitch("securityPolicy",   "壳安全策略",  "WebView 调试、文件访问、外链与缓存策略", Icons.Default.Security, expandable = true),
    FeatureSwitch("protection",       "打包保护",    "AES-GCM、PBKDF2、内存直读、完整性清单", Icons.Default.Shield,   expandable = true),
    FeatureSwitch("signature",        "自定义签名",  "使用自定义 Keystore 文件签名",          Icons.Default.VpnKey,   expandable = true)
)

private val nodeFeatureSwitches = listOf(
    FeatureSwitch("fullscreen",       "全屏模式",    "隐藏状态栏进入全屏",                    Icons.Default.Fullscreen),
    FeatureSwitch("keepScreen",       "保持常亮",    "运行期间屏幕不熄灭",                    Icons.Default.LightMode),
    FeatureSwitch("orientation",      "锁定屏幕方向","固定应用屏幕方向（横屏）",              Icons.Default.ScreenRotation),
    FeatureSwitch("pullToRefresh",    "下拉刷新",    "允许用户下拉手势刷新页面",              Icons.Default.Refresh),
    FeatureSwitch("loadingAnimation", "加载动画",    "页面加载时显示转圈加载指示器",          Icons.Default.HourglassBottom),
    FeatureSwitch("crashReport",      "壳端错误日志", "崩溃时写入 visiodroid_shell_crash.log", Icons.Default.BugReport),
    FeatureSwitch("securityPolicy",   "壳安全策略",  "外链、调试、下载与网络访问策略",           Icons.Default.Security, expandable = true),
    FeatureSwitch("protection",       "打包保护",    "AES-GCM、PBKDF2、内存直读、完整性清单", Icons.Default.Shield, expandable = true),
    FeatureSwitch("signature",        "自定义签名",  "使用自定义 Keystore 文件签名",          Icons.Default.VpnKey,   expandable = true)
)

// ════════════════════════════════════════════════════════════
//  统一动画规格（文件级常量，避免每次 recompose 重建对象）
// ════════════════════════════════════════════════════════════
private val sectionEnter: EnterTransition = VdsMotion.fadeEnter
private val sectionExit: ExitTransition = VdsMotion.fadeExit
private val pageEnter: EnterTransition = VdsMotion.fadeEnter
private val pageExit: ExitTransition = VdsMotion.fadeExit


// ════════════════════════════════════════════════════════════
//  名称索引缓存：把磁盘扫描从“每次切换类型”挪到“页面首次进入后台预热”
// ════════════════════════════════════════════════════════════
private data class ProjectNameIndex(
    val projectNames: Set<String> = emptySet(),
    val packageNames: Set<String> = emptySet(),
    val ready: Boolean = false
)

private suspend fun loadProjectNameIndex(homeDirectory: String): ProjectNameIndex = withContext(Dispatchers.IO) {
    val projectNames = linkedSetOf<String>()
    val packageNames = linkedSetOf<String>()

    File(homeDirectory).listFiles()?.forEach { dir ->
        projectNames += dir.name

        val configFile = File(dir, "project.json")
        if (!configFile.exists()) return@forEach

        val jsonText = runCatching { configFile.readText() }.getOrNull() ?: return@forEach
        Regex("\"packageName\"\\s*:\\s*\"([^\"]*)\"")
            .find(jsonText)
            ?.groupValues
            ?.getOrNull(1)
            ?.takeIf { it.isNotBlank() }
            ?.let(packageNames::add)
    }

    ProjectNameIndex(
        projectNames = projectNames,
        packageNames = packageNames,
        ready = true
    )
}


// ════════════════════════════════════════════════════════════
//  ★ CompositionLocal — 品牌色隔离层
//
//  核心原理：
//    当 animatedBrandColor 每帧变化时，Compose 只重组"真正调用
//    LocalBrandColor.current"的叶子节点。
//    不读取此 Local 的组件（OutlinedTextField 等表单字段）
//    在整个颜色动画期间完全跳过重组。
// ════════════════════════════════════════════════════════════
private val LocalBrandColor     = compositionLocalOf { Color(0xFF2196F3) }
private val LocalBrandColorDark = compositionLocalOf { Color(0xFF1565C0) }

// ════════════════════════════════════════════════════════════
//  ★ @Stable 状态持有类
//
//  把原来散落在 ProjectConfigScreen 函数体里的 ~40 个
//  remember { mutableStateOf(...) } 收拢到一个有明确边界的类中。
//  UI 层只负责渲染，所有状态在此声明和变更。
//
//  @Stable 保证：
//    1. 所有公开属性均通过 mutableStateOf 通知 Compose
//    2. 传递同一实例不会触发接收方不必要的重组
// ════════════════════════════════════════════════════════════
@Stable
class ProjectConfigState {

    // ── 基本表单 ──────────────────────────────────────────────
    var selectedProjectType   by mutableStateOf(ProjectType.WEB)
    var appName               by mutableStateOf("WebProject")
    var versionName           by mutableStateOf("1.0")
    var versionCode           by mutableStateOf("1")
    var packageName           by mutableStateOf("")
    var websiteUrl            by mutableStateOf("")
    var packageNameHasChinese by mutableStateOf(false)
    var websiteUrlError       by mutableStateOf("")
    var projectIconUri        by mutableStateOf<Uri?>(null)
    var projectIconSnapshot   by mutableStateOf<BrandingImageSnapshot?>(null)
    var splashImageUri        by mutableStateOf<Uri?>(null)
    var splashImageSnapshot   by mutableStateOf<BrandingImageSnapshot?>(null)
    var splashImagePath       by mutableStateOf("")

    // ── APK / Node.js 打包目录 ───────────────────────────────
    var webSourcePath by mutableStateOf("web")
    var entryFileName  by mutableStateOf("index.html")
    var packagingMode  by mutableStateOf(ApkPackagingMode.COMPILE)
    var resourceMode   by mutableStateOf(WebResourceMode.BUNDLED_ASSETS)
    var minSdk         by mutableStateOf("26")
    var targetSdk      by mutableStateOf("36")
    var compileSdk     by mutableStateOf("36")
    var showPathHelp   by mutableStateOf(false)

    // 记录“自动填充”过的值，避免用户手动输入后又被类型切换覆盖
    var lastAutoAppName by mutableStateOf("WebProject")
    var lastAutoPackageName by mutableStateOf("")
    private var manualPackageName = ""

    // ── APK 功能开关 ──────────────────────────────────────────
    var apkFullscreen      by mutableStateOf(false)
    var apkImmersive       by mutableStateOf(false)
    var apkKeepScreen      by mutableStateOf(false)
    var apkOrientation     by mutableStateOf(false)
    var apkPullToRefresh   by mutableStateOf(false)
    var apkLoadingAnimation by mutableStateOf(false)
    var apkCrashReport by mutableStateOf(true)
    var apkStatusBarColor  by mutableStateOf("")
    var apkStatusBarAutoAdapt by mutableStateOf(true)
    var apkStatusBarColorSource by mutableStateOf("auto")
    var apkProtection      by mutableStateOf(false)
    var apkSignature       by mutableStateOf(false)

    // ── APK 保护子选项 ────────────────────────────────────────
    // 加密算法选择（三选一）
    var apkAlgoGcm       by mutableStateOf(true)   // AES-256-GCM（默认推荐）
    var apkAlgoCbcHmac   by mutableStateOf(false)  // 旧配置兼容，创建页不再展示
    var apkAlgoChaCha20  by mutableStateOf(false)  // 旧配置兼容，创建页不再展示
    // 附加保护层
    var apkKeyDerivation by mutableStateOf(true)   // PBKDF2 动态密钥派生
    var apkMemoryOnly    by mutableStateOf(true)   // 内存直读不落地
    var apkAntiDebug     by mutableStateOf(false)  // JS 反调试注入
    var apkFilenameHash  by mutableStateOf(false)  // 文件名哈希混淆
    var apkJunkInjection by mutableStateOf(false)  // 垃圾数据注入
    var apkConfigObf     by mutableStateOf(false)  // 旧配置兼容，构建时不启用
    // 运行时保护
    var apkSigVerify     by mutableStateOf(true)   // 基础签名校验
    var apkSigNative     by mutableStateOf(true)   // Native 证书解析
    var apkSigKeyBinding by mutableStateOf(true)   // 密钥绑定证书
    var apkSigAntiHook   by mutableStateOf(true)   // JNI/反 Hook 校验
    var apkSigHwBinding  by mutableStateOf(false)  // 硬件认证绑包
    var apkAntiDebugRt   by mutableStateOf(true)   // 反调试检测
    var apkEnvIntegrity  by mutableStateOf(true)   // 环境完整性检测
    var apkRootDetect    by mutableStateOf(false)  // Root 环境检测
    var apkEmulatorDetect by mutableStateOf(false) // 模拟器检测
    var apkHookDetect    by mutableStateOf(false)  // Hook 框架检测
    // ── 新增保护选项 ───────────────────────────────────────────────
    var apkJsObfuscate      by mutableStateOf(false) // JS 代码混淆
    var apkIntegrityCheck   by mutableStateOf(false)  // 资源完整性校验
    var apkScreenshotProtect by mutableStateOf(false) // 截屏录屏防护
    var apkVpnProxyDetect   by mutableStateOf(false) // VPN/代理检测
    var apkCloneAppDetect   by mutableStateOf(false) // 多开/克隆检测
    var apkCustomDetectList by mutableStateOf("")     // 自定义检测包名/特征（逗号分隔）
    // 进阶加固（需原生模块；默认关闭）
    var apkSoSectionEncrypt by mutableStateOf(false)
    var apkMemoryPageProtect by mutableStateOf(false)
    var apkDexSoLinkage     by mutableStateOf(false)
    var apkDisableBackup by mutableStateOf(true)
    var apkDisableWebViewDebugging by mutableStateOf(true)
    var apkDisableProtectedFileAccess by mutableStateOf(true)
    var apkBlockViewSource by mutableStateOf(true)
    var apkExternalLinksInBrowser by mutableStateOf(true)
    var apkNoStoreProtectedResponses by mutableStateOf(true)
    var apkSafeBrowsing by mutableStateOf(true)
    var apkBlockCleartextNetwork by mutableStateOf(true)
    var apkEnforceHttpsForRemote by mutableStateOf(true)
    var apkBlockIntentScheme by mutableStateOf(true)
    var apkBlockExternalDownloads by mutableStateOf(false)
    var apkDisableGeolocation by mutableStateOf(true)
    var apkBlockMixedContent by mutableStateOf(true)
    var apkStartupPerformanceMode by mutableStateOf(ShellStartupPerformanceMode.BALANCED)

    // ── APK 签名子选项 ────────────────────────────────────────
    var apkKeystoreUri   by mutableStateOf<Uri?>(null)
    var apkKeystoreAlias by mutableStateOf("")
    var apkStorePwd      by mutableStateOf("")
    var apkKeyPwd        by mutableStateOf("")
    var showApkStorePwd  by mutableStateOf(false)
    var showApkKeyPwd    by mutableStateOf(false)

    // ── WebView 功能开关 ──────────────────────────────────────
    var wvJavascript      by mutableStateOf(true)
    var wvDomStorage      by mutableStateOf(true)
    var wvZoom            by mutableStateOf(false)
    var wvCache           by mutableStateOf(true)
    var wvCookies         by mutableStateOf(true)
    var wvFullscreen      by mutableStateOf(false)
    var wvKeepScreen      by mutableStateOf(false)
    var wvOrientation     by mutableStateOf(false)
    var wvPullToRefresh   by mutableStateOf(false)
    var wvLoadingAnimation by mutableStateOf(false)
    var wvCrashReport by mutableStateOf(true)
    var wvStatusBarColor   by mutableStateOf("")
    var wvStatusBarAutoAdapt by mutableStateOf(true)
    var wvStatusBarColorSource by mutableStateOf("auto")
    var wvProtection      by mutableStateOf(false)
    var wvSignature       by mutableStateOf(false)

    // ── WebView 保护子选项 ────────────────────────────────────
    var wvAlgoGcm       by mutableStateOf(true)
    var wvAlgoCbcHmac   by mutableStateOf(false)
    var wvAlgoChaCha20  by mutableStateOf(false)
    var wvKeyDerivation by mutableStateOf(true)
    var wvMemoryOnly    by mutableStateOf(true)
    var wvAntiDebug     by mutableStateOf(false)
    var wvFilenameHash  by mutableStateOf(false)
    var wvJunkInjection by mutableStateOf(false)
    var wvConfigObf     by mutableStateOf(false)
    // 运行时保护
    var wvSigVerify      by mutableStateOf(true)   // 基础签名校验
    var wvSigNative      by mutableStateOf(true)   // Native 证书解析
    var wvSigKeyBinding  by mutableStateOf(true)   // 密钥绑定证书
    var wvSigAntiHook    by mutableStateOf(true)   // JNI/反 Hook 校验
    var wvSigHwBinding   by mutableStateOf(false)  // 硬件认证绑包
    var wvAntiDebugRt    by mutableStateOf(true)   // 反调试检测
    var wvEnvIntegrity   by mutableStateOf(true)   // 环境完整性检测
    var wvCustomDetectList by mutableStateOf("")   // 自定义检测包名/特征
    var wvRootDetect     by mutableStateOf(false)
    var wvEmulatorDetect by mutableStateOf(false)
    var wvHookDetect     by mutableStateOf(false)
    // ── 新增保护选项 ───────────────────────────────────────────────
    var wvJsObfuscate      by mutableStateOf(false)
    var wvIntegrityCheck   by mutableStateOf(false)
    var wvScreenshotProtect by mutableStateOf(false)
    var wvVpnProxyDetect   by mutableStateOf(false)
    var wvCloneAppDetect   by mutableStateOf(false)
    // 进阶加固（需原生模块；默认关闭）
    var wvSoSectionEncrypt by mutableStateOf(false)
    var wvMemoryPageProtect by mutableStateOf(false)
    var wvDexSoLinkage     by mutableStateOf(false)
    var wvDisableBackup by mutableStateOf(true)
    var wvDisableWebViewDebugging by mutableStateOf(true)
    var wvDisableProtectedFileAccess by mutableStateOf(true)
    var wvBlockViewSource by mutableStateOf(true)
    var wvExternalLinksInBrowser by mutableStateOf(true)
    var wvNoStoreProtectedResponses by mutableStateOf(true)
    var wvSafeBrowsing by mutableStateOf(true)
    var wvBlockCleartextNetwork by mutableStateOf(true)
    var wvEnforceHttpsForRemote by mutableStateOf(true)
    var wvBlockIntentScheme by mutableStateOf(true)
    var wvBlockExternalDownloads by mutableStateOf(false)
    var wvDisableGeolocation by mutableStateOf(true)
    var wvBlockMixedContent by mutableStateOf(true)
    var wvStartupPerformanceMode by mutableStateOf(ShellStartupPerformanceMode.BALANCED)

    // ── WebView 签名子选项 ────────────────────────────────────
    var wvKeystoreUri   by mutableStateOf<Uri?>(null)
    var wvKeystoreAlias by mutableStateOf("")
    var wvStorePwd      by mutableStateOf("")
    var wvKeyPwd        by mutableStateOf("")
    var showWvStorePwd  by mutableStateOf(false)
    var showWvKeyPwd    by mutableStateOf(false)
    var selectedPermissions by mutableStateOf<List<String>>(emptyList())

    // ── 页面级 UI 状态 ────────────────────────────────────────
    var showImportSheet by mutableStateOf(false)
    var isImporting     by mutableStateOf(false)
    var isCreating by mutableStateOf(false)
    var showPermissionPage by mutableStateOf(false)

    // ── 派生状态：只有依赖项实际变化时才重新计算 ─────────────────
    //  放在 State Holder 内，让 derivedStateOf 与真正消费它的
    //  FloatingCreateButton 共同受益——无论哪层 recompose 触发，
    //  只有计算结果真正改变时才通知 Button 重组。
    val isFormValid: Boolean by derivedStateOf {
        when (selectedProjectType) {
            ProjectType.WEB     -> appName.isNotBlank() && versionName.isNotBlank()
            ProjectType.APK     -> appName.isNotBlank() && versionName.isNotBlank()
                                    && versionCode.isNotBlank() && packageName.isNotBlank()
                                    && !packageNameHasChinese
            ProjectType.PHP     -> appName.isNotBlank() && versionName.isNotBlank()
                                    && versionCode.isNotBlank() && packageName.isNotBlank()
                                    && !packageNameHasChinese
            ProjectType.NODEJS -> appName.isNotBlank() && versionName.isNotBlank()
                                    && versionCode.isNotBlank() && packageName.isNotBlank()
                                    && !packageNameHasChinese
        }
    }

    fun applyFastProjectTypeDefaults(type: ProjectType) {
        val defaultAppName = when (type) {
            ProjectType.WEB     -> "WebProject"
            ProjectType.APK     -> "ApkProject"
            ProjectType.PHP     -> "PhpProject"
            ProjectType.NODEJS -> "NodeProject"
        }
        val defaultPackageName = when (type) {
            ProjectType.WEB     -> ""
            ProjectType.APK     -> "com.example.app"
            ProjectType.PHP     -> "com.example.phpapp"
            ProjectType.NODEJS -> "com.example.nodeapp"
        }
        val defaultSourcePath = when (type) {
            ProjectType.WEB -> "web"
            ProjectType.APK, ProjectType.PHP -> "app"
            ProjectType.NODEJS -> "app"
        }
        val defaultEntryFile = when (type) {
            ProjectType.PHP -> "index.php"
            ProjectType.NODEJS -> "server.js"
            else -> "index.html"
        }

        // 只有在当前值仍然是“自动填充值”或空值时，才重置；
        // 用户手动改过的内容会被保留。
        if (appName.isBlank() || appName == lastAutoAppName) {
            appName = defaultAppName
        }

        if (selectedProjectType != ProjectType.WEB) {
            if (packageName.isBlank()) {
                manualPackageName = ""
            } else if (packageName != lastAutoPackageName) {
                manualPackageName = packageName
            }
        }
        if (type == ProjectType.WEB) {
            packageName = ""
            packageNameHasChinese = false
        } else if (manualPackageName.isNotBlank()) {
            packageName = manualPackageName
            packageNameHasChinese = packageName.any { it.code > 127 }
        } else if (packageName.isBlank() || packageName == lastAutoPackageName) {
            packageName = defaultPackageName
            packageNameHasChinese = false
        }

        lastAutoAppName = defaultAppName
        lastAutoPackageName = defaultPackageName
        webSourcePath = defaultSourcePath
        entryFileName = defaultEntryFile
        selectedProjectType = type
    }
}

@Composable
private fun rememberProjectConfigState(): ProjectConfigState = remember { ProjectConfigState() }

// ════════════════════════════════════════════════════════════
//  ★ BrandColorProvider — 动画颜色提供层
//
//  将 animateColorAsState 从 ProjectConfigScreen 中提取出来，
//  放进专属的 Composable。当颜色每帧变化时：
//    - BrandColorProvider 自身 recompose（代价极低）
//    - CompositionLocal 更新，仅通知读取它的叶子节点
//    - BasicInfoSection（表单字段）完全不受影响，跳过重组
// ════════════════════════════════════════════════════════════
@Composable
private fun BrandColorProvider(
    projectType: ProjectType,
    content: @Composable () -> Unit
) {
    val color by animateColorAsState(
        targetValue   = projectType.brandColor,
        animationSpec = tween(350, easing = FastOutSlowInEasing),
        label         = "brand_color"
    )
    val colorDark by animateColorAsState(
        targetValue   = projectType.brandColorDark,
        animationSpec = tween(350, easing = FastOutSlowInEasing),
        label         = "brand_color_dark"
    )
    CompositionLocalProvider(
        LocalBrandColor     provides color,
        LocalBrandColorDark provides colorDark,
        content             = content
    )
}

// ════════════════════════════════════════════════════════════
//  IO 辅助函数（Composable 外，无副作用）
// ════════════════════════════════════════════════════════════
private suspend fun generateUniqueProjectName(homeDirectory: String, baseName: String): String =
    withContext(Dispatchers.IO) {
        var name = baseName; var counter = 1
        while (File(homeDirectory, name).exists()) { name = "$baseName$counter"; counter++ }
        name
    }

private suspend fun generateUniquePackageName(homeDirectory: String, base: String): String =
    withContext(Dispatchers.IO) {
        var pkg = base; var counter = 1
        while (true) {
            var exists = false
            File(homeDirectory).listFiles()?.forEach { dir ->
                val cfg = File(dir, "project.json")
                if (cfg.exists() && cfg.readText().contains("\"packageName\": \"$pkg\"")) exists = true
            }
            if (!exists) break
            pkg = "$base$counter"; counter++
        }
        pkg
    }


private fun generateUniqueProjectName(existingNames: Set<String>, baseName: String): String {
    var name = baseName
    var counter = 1
    while (name in existingNames) {
        name = "$baseName$counter"
        counter++
    }
    return name
}

private fun generateUniquePackageName(existingPackages: Set<String>, base: String): String {
    var pkg = base
    var counter = 1
    while (pkg in existingPackages) {
        pkg = "$base$counter"
        counter++
    }
    return pkg
}


private suspend fun resolveCreateNames(
    selectedProjectType: ProjectType,
    appName: String,
    packageName: String,
    lastAutoAppName: String,
    lastAutoPackageName: String,
    homeDirectory: String,
    nameIndex: ProjectNameIndex
): Pair<String, String> = withContext(Dispatchers.IO) {
    // The preloaded index is normally ready. If the user taps create before
    // prewarming finishes, perform one shared fallback scan for both fields
    // instead of scanning the project directory once per collision check.
    val creationNameIndex = if (nameIndex.ready) nameIndex else loadProjectNameIndex(homeDirectory)
    val defaultAppName = when (selectedProjectType) {
        ProjectType.WEB     -> "WebProject"
        ProjectType.APK     -> "ApkProject"
        ProjectType.PHP     -> "PhpProject"
        ProjectType.NODEJS -> "NodeProject"
    }
    val defaultPackageName = when (selectedProjectType) {
        ProjectType.WEB     -> ""
        ProjectType.APK     -> "com.example.app"
        ProjectType.PHP     -> "com.example.phpapp"
        ProjectType.NODEJS -> "com.example.nodeapp"
    }

    val finalAppName = if (appName.isNotBlank() && appName != defaultAppName && appName != lastAutoAppName) {
        appName
    } else {
        if (creationNameIndex.ready) generateUniqueProjectName(creationNameIndex.projectNames, defaultAppName)
        else defaultAppName
    }

    val finalPackageName = if (selectedProjectType == ProjectType.WEB) {
        ""
    } else if (packageName.isNotBlank() && packageName != defaultPackageName && packageName != lastAutoPackageName) {
        packageName
    } else {
        if (creationNameIndex.ready) generateUniquePackageName(creationNameIndex.packageNames, defaultPackageName)
        else defaultPackageName
    }

    finalAppName to finalPackageName
}

// ════════════════════════════════════════════════════════════
//  配置对象构建器（接收 State Holder，接口简洁）
// ════════════════════════════════════════════════════════════
private fun buildApkConfig(s: ProjectConfigState, projectType: ProjectType): ApkProjectConfigData = ApkProjectConfigData(
    enableFullscreenMode    = s.apkFullscreen,
    enableImmersiveMode     = false,
    enableKeepScreenOn      = s.apkKeepScreen,
    enableOrientationLock   = s.apkOrientation,
    // 创建页仅有开关无方向选择器，开启锁定时固定写入 LANDSCAPE
    selectedOrientation     = if (s.apkOrientation) com.zfsn.visiodroidstudio.data.Orientation.LANDSCAPE
                              else com.zfsn.visiodroidstudio.data.Orientation.AUTO,
    enablePullToRefresh     = s.apkPullToRefresh,
    enableLoadingAnimation  = s.apkLoadingAnimation,
    statusBarColor          = s.apkStatusBarColor.trim(),
    statusBarAutoAdapt      = s.apkStatusBarAutoAdapt,
    statusBarColorSource    = s.apkStatusBarColorSource,
    webSourcePath           = s.webSourcePath.trim().trimEnd('/'),
    entryFileName           = s.entryFileName.trim().trimStart('/'),
    resourceMode            = normalizedResourceMode(projectType, s.packagingMode, s.resourceMode),
    minSdk                  = normalizeMinSdk(s.minSdk),
    targetSdk               = normalizeTargetSdk(s.targetSdk, normalizeMinSdk(s.minSdk)),
    compileSdk              = normalizeCompileSdk(),
    enablePackageProtection = s.apkProtection && isProtectionSupported(projectType, s.packagingMode, normalizedResourceMode(projectType, s.packagingMode, s.resourceMode)),
    protectionOptions       = buildSet {
        val protectionSupported = s.apkProtection &&
            isProtectionSupported(projectType, s.packagingMode, normalizedResourceMode(projectType, s.packagingMode, s.resourceMode))
        if (protectionSupported) {
            add(ProtectionOption.AES_256_GCM)
            if (s.apkKeyDerivation) add(ProtectionOption.KEY_DERIVATION)
            if (s.apkMemoryOnly) add(ProtectionOption.MEMORY_ONLY)
            if (s.apkFilenameHash) add(ProtectionOption.FILENAME_HASH)
            if (s.apkIntegrityCheck) add(ProtectionOption.INTEGRITY_CHECK)
        }
        if (s.apkSigVerify) add(ProtectionOption.SIGNATURE_VERIFY)
        if (s.apkSigVerify && s.apkSigNative) add(ProtectionOption.SIGNATURE_NATIVE_VERIFY)
        if (s.apkSigVerify && s.apkSigKeyBinding) add(ProtectionOption.SIGNATURE_KEY_BINDING)
        if (s.apkSigVerify && s.apkSigAntiHook) add(ProtectionOption.SIGNATURE_ANTI_HOOK)
        if (s.apkSigVerify && s.apkSigHwBinding) add(ProtectionOption.SIGNATURE_HW_BINDING)
        if (s.apkAntiDebugRt) add(ProtectionOption.ANTI_DEBUG_RUNTIME)
        if (s.apkEnvIntegrity) add(ProtectionOption.ENV_INTEGRITY)
        if (s.apkRootDetect) add(ProtectionOption.ROOT_DETECT)
        if (s.apkEmulatorDetect) add(ProtectionOption.EMULATOR_DETECT)
        if (s.apkHookDetect) add(ProtectionOption.HOOK_DETECT)
        if (s.apkScreenshotProtect) add(ProtectionOption.SCREENSHOT_PROTECT)
        if (s.apkVpnProxyDetect) add(ProtectionOption.VPN_PROXY_DETECT)
        if (s.apkCloneAppDetect) add(ProtectionOption.CLONE_APP_DETECT)
        if (s.apkSoSectionEncrypt) add(ProtectionOption.SO_SECTION_ENCRYPT)
        if (s.apkMemoryPageProtect) add(ProtectionOption.MEMORY_PAGE_PROTECT)
        if (s.apkDexSoLinkage) add(ProtectionOption.DEX_SO_LINKAGE)
    },
    securityPolicy = ShellSecurityPolicy(
        disableBackup = s.apkDisableBackup,
        disableWebViewDebugging = s.apkDisableWebViewDebugging,
        disableProtectedFileAccess = s.apkDisableProtectedFileAccess,
        blockViewSourceScheme = s.apkBlockViewSource,
        openExternalLinksInBrowser = s.apkExternalLinksInBrowser,
        noStoreProtectedResponses = s.apkNoStoreProtectedResponses,
        enableSafeBrowsing = s.apkSafeBrowsing,
        blockCleartextNetwork = s.apkBlockCleartextNetwork,
        enforceHttpsForRemote = s.apkEnforceHttpsForRemote,
        blockIntentScheme = s.apkBlockIntentScheme,
        blockExternalDownloads = s.apkBlockExternalDownloads,
        disableGeolocation = s.apkDisableGeolocation,
        blockMixedContent = s.apkBlockMixedContent
    ),
    startupPerformanceMode = s.apkStartupPerformanceMode,
    customDetectList = s.apkCustomDetectList,
    enableCustomSignature   = s.apkSignature,
    keystoreFileUri         = s.apkKeystoreUri,
    keystoreAlias           = s.apkKeystoreAlias,
    keystoreStorePwd        = s.apkStorePwd,
    keystoreKeyPwd          = s.apkKeyPwd
)

private fun buildWebViewConfig(s: ProjectConfigState): WebViewProjectConfigData = WebViewProjectConfigData(
    enableJavaScript        = s.wvJavascript,
    enableDomStorage        = s.wvDomStorage,
    enableWebViewZoom       = s.wvZoom,
    enableCache             = s.wvCache,
    enableCookies           = s.wvCookies,
    enableFullscreenMode    = s.wvFullscreen,
    enableKeepScreenOn      = s.wvKeepScreen,
    enableOrientationLock   = s.wvOrientation,
    selectedOrientation     = if (s.wvOrientation) com.zfsn.visiodroidstudio.data.Orientation.LANDSCAPE
                              else com.zfsn.visiodroidstudio.data.Orientation.AUTO,
    enablePullToRefresh     = s.wvPullToRefresh,
    enableLoadingAnimation  = s.wvLoadingAnimation,
    statusBarColor          = s.wvStatusBarColor.trim(),
    statusBarAutoAdapt      = s.wvStatusBarAutoAdapt,
    statusBarColorSource    = s.wvStatusBarColorSource,
    webSourcePath           = s.webSourcePath.trim().trimEnd('/'),
    entryFileName           = s.entryFileName.trim().trimStart('/'),
    resourceMode            = normalizedResourceMode(ProjectType.NODEJS, s.packagingMode, s.resourceMode),
    minSdk                  = normalizeMinSdk(s.minSdk),
    targetSdk               = normalizeTargetSdk(s.targetSdk, normalizeMinSdk(s.minSdk)),
    compileSdk              = normalizeCompileSdk(),
    enablePackageProtection = s.wvProtection && isProtectionSupported(ProjectType.NODEJS, s.packagingMode, normalizedResourceMode(ProjectType.NODEJS, s.packagingMode, s.resourceMode)),
    protectionOptions       = buildSet {
        val protectionSupported = s.wvProtection &&
            isProtectionSupported(ProjectType.NODEJS, s.packagingMode, normalizedResourceMode(ProjectType.NODEJS, s.packagingMode, s.resourceMode))
        if (protectionSupported) {
            add(ProtectionOption.AES_256_GCM)
            if (s.wvKeyDerivation) add(ProtectionOption.KEY_DERIVATION)
            if (s.wvMemoryOnly) add(ProtectionOption.MEMORY_ONLY)
            if (s.wvFilenameHash) add(ProtectionOption.FILENAME_HASH)
            if (s.wvIntegrityCheck) add(ProtectionOption.INTEGRITY_CHECK)
        }
        if (s.wvSigVerify) add(ProtectionOption.SIGNATURE_VERIFY)
        if (s.wvSigVerify && s.wvSigNative) add(ProtectionOption.SIGNATURE_NATIVE_VERIFY)
        if (s.wvSigVerify && s.wvSigKeyBinding) add(ProtectionOption.SIGNATURE_KEY_BINDING)
        if (s.wvSigVerify && s.wvSigAntiHook) add(ProtectionOption.SIGNATURE_ANTI_HOOK)
        if (s.wvSigVerify && s.wvSigHwBinding) add(ProtectionOption.SIGNATURE_HW_BINDING)
        if (s.wvAntiDebugRt) add(ProtectionOption.ANTI_DEBUG_RUNTIME)
        if (s.wvEnvIntegrity) add(ProtectionOption.ENV_INTEGRITY)
        if (s.wvRootDetect) add(ProtectionOption.ROOT_DETECT)
        if (s.wvEmulatorDetect) add(ProtectionOption.EMULATOR_DETECT)
        if (s.wvHookDetect) add(ProtectionOption.HOOK_DETECT)
        if (s.wvScreenshotProtect) add(ProtectionOption.SCREENSHOT_PROTECT)
        if (s.wvVpnProxyDetect) add(ProtectionOption.VPN_PROXY_DETECT)
        if (s.wvCloneAppDetect) add(ProtectionOption.CLONE_APP_DETECT)
        if (s.wvSoSectionEncrypt) add(ProtectionOption.SO_SECTION_ENCRYPT)
        if (s.wvMemoryPageProtect) add(ProtectionOption.MEMORY_PAGE_PROTECT)
        if (s.wvDexSoLinkage) add(ProtectionOption.DEX_SO_LINKAGE)
    },
    securityPolicy = ShellSecurityPolicy(
        disableBackup = s.wvDisableBackup,
        disableWebViewDebugging = s.wvDisableWebViewDebugging,
        disableProtectedFileAccess = s.wvDisableProtectedFileAccess,
        blockViewSourceScheme = s.wvBlockViewSource,
        openExternalLinksInBrowser = s.wvExternalLinksInBrowser,
        noStoreProtectedResponses = s.wvNoStoreProtectedResponses,
        enableSafeBrowsing = s.wvSafeBrowsing,
        blockCleartextNetwork = s.wvBlockCleartextNetwork,
        enforceHttpsForRemote = s.wvEnforceHttpsForRemote,
        blockIntentScheme = s.wvBlockIntentScheme,
        blockExternalDownloads = s.wvBlockExternalDownloads,
        disableGeolocation = s.wvDisableGeolocation,
        blockMixedContent = s.wvBlockMixedContent
    ),
    startupPerformanceMode = s.wvStartupPerformanceMode,
    enableCustomSignature   = s.wvSignature,
    keystoreFileUri         = s.wvKeystoreUri,
    keystoreAlias           = s.wvKeystoreAlias,
    keystoreStorePwd        = s.wvStorePwd,
    keystoreKeyPwd          = s.wvKeyPwd
)

private fun buildProjectInfo(
    appName: String, packageName: String, versionName: String, versionCode: Int,
    projectType: ProjectType, iconUri: Uri?, iconSnapshot: BrandingImageSnapshot?, homeDirectory: String, websiteUrl: String,
    splashImagePath: String,
    splashSnapshot: BrandingImageSnapshot?,
    packagingMode: ApkPackagingMode,
    selectedPermissions: List<String>,
    apkCrashReport: Boolean,
    webViewCrashReport: Boolean,
    apkConfig: ApkProjectConfigData?, webViewConfig: WebViewProjectConfigData?
): ProjectInfo = when (projectType) {
        ProjectType.WEB -> {
            val c = (apkConfig ?: ApkProjectConfigData(webSourcePath = "web", entryFileName = "index.html"))
                .copy(resourceMode = normalizedResourceMode(projectType, packagingMode, apkConfig?.resourceMode ?: WebResourceMode.BUNDLED_ASSETS))
            val protectionSupported = isProtectionSupported(projectType, packagingMode, c.resourceMode)
            ProjectInfo(
                appName = appName,
                packageName = "",
                versionName = versionName,
                versionCode = versionCode,
                projectType = projectType,
                iconUri = iconUri,
                iconSnapshot = iconSnapshot,
                splashImagePath = "",
                homeDirectory = homeDirectory,
                websiteUrl = "",
                webSourcePath = c.webSourcePath,
                entryFileName = c.entryFileName,
                packagingMode = packagingMode,
                resourceMode = c.resourceMode,
                protectionOptions = if (c.enablePackageProtection && protectionSupported) c.protectionOptions
                else ProtectionOption.runtimeDetectionOptions(c.protectionOptions),
                enablePackageProtection = c.enablePackageProtection && protectionSupported
            )
        }

    ProjectType.PHP -> {
        val c = (apkConfig ?: ApkProjectConfigData(webSourcePath = "app", entryFileName = "index.php"))
            .copy(resourceMode = normalizedResourceMode(projectType, packagingMode, apkConfig?.resourceMode ?: WebResourceMode.BUNDLED_ASSETS))
        val protectionSupported = isProtectionSupported(projectType, packagingMode, c.resourceMode)
        ProjectInfo(
            appName = appName,
            packageName = packageName,
            versionName = versionName,
            versionCode = versionCode,
            projectType = projectType,
            iconUri = iconUri,
            iconSnapshot = iconSnapshot,
            splashImagePath = splashImagePath,
            splashSnapshot = splashSnapshot,
            homeDirectory = homeDirectory,
            websiteUrl = "",
            webSourcePath = c.webSourcePath,
            entryFileName = c.entryFileName,
            packagingMode = packagingMode,
            resourceMode = c.resourceMode,
            minSdk = c.minSdk,
            targetSdk = c.targetSdk,
            compileSdk = c.compileSdk,
            selectedPermissions = selectedPermissions,
            protectionOptions = if (c.enablePackageProtection && protectionSupported) c.protectionOptions
                else ProtectionOption.runtimeDetectionOptions(c.protectionOptions),
            customDetectList = c.customDetectList,
            securityPolicy = c.securityPolicy,
            startupPerformanceMode = c.startupPerformanceMode,
            enablePackageProtection = c.enablePackageProtection && protectionSupported,
            enableFullscreenMode = c.enableFullscreenMode,
            enableImmersiveMode = false,
            enableKeepScreenOn = c.enableKeepScreenOn,
            enableOrientationLock = c.enableOrientationLock,
            selectedOrientation = c.selectedOrientation.name,
            enablePullToRefresh = c.enablePullToRefresh,
            enableLoadingAnimation = c.enableLoadingAnimation,
            enableCrashReport = apkCrashReport,
            statusBarColor = c.statusBarColor,
            statusBarAutoAdapt = c.statusBarAutoAdapt,
            statusBarColorSource = c.statusBarColorSource,
            enableCustomSignature = c.enableCustomSignature,
            keystoreFileUri = c.keystoreFileUri,
            keystoreAlias = c.keystoreAlias,
            keystoreStorePwd = c.keystoreStorePwd,
            keystoreKeyPwd = c.keystoreKeyPwd
        )
    }

    ProjectType.APK -> {
        val c = (apkConfig ?: ApkProjectConfigData())
            .copy(resourceMode = normalizedResourceMode(projectType, packagingMode, apkConfig?.resourceMode ?: WebResourceMode.BUNDLED_ASSETS))
        val protectionSupported = isProtectionSupported(projectType, packagingMode, c.resourceMode)
        ProjectInfo(
            appName = appName,
            packageName = packageName,
            versionName = versionName,
            versionCode = versionCode,
            projectType = projectType,
            iconUri = iconUri,
            iconSnapshot = iconSnapshot,
            splashImagePath = splashImagePath,
            splashSnapshot = splashSnapshot,
            homeDirectory = homeDirectory,
            websiteUrl = "",
            webSourcePath = c.webSourcePath,
            entryFileName = c.entryFileName,
            packagingMode = packagingMode,
            resourceMode = c.resourceMode,
            minSdk = c.minSdk,
            targetSdk = c.targetSdk,
            compileSdk = c.compileSdk,
            selectedPermissions = selectedPermissions,
            protectionOptions = if (c.enablePackageProtection && protectionSupported) c.protectionOptions
                else ProtectionOption.runtimeDetectionOptions(c.protectionOptions),
            customDetectList = c.customDetectList,
            securityPolicy = c.securityPolicy,
            startupPerformanceMode = c.startupPerformanceMode,
            enablePackageProtection = c.enablePackageProtection && protectionSupported,
            enableFullscreenMode = c.enableFullscreenMode,
            enableImmersiveMode = false,
            enableKeepScreenOn = c.enableKeepScreenOn,
            enableOrientationLock = c.enableOrientationLock,
            selectedOrientation = c.selectedOrientation.name,
            enablePullToRefresh = c.enablePullToRefresh,
            enableLoadingAnimation = c.enableLoadingAnimation,
            enableCrashReport = apkCrashReport,
            statusBarColor = c.statusBarColor,
            statusBarAutoAdapt = c.statusBarAutoAdapt,
            statusBarColorSource = c.statusBarColorSource,
            enableCustomSignature = c.enableCustomSignature,
            keystoreFileUri = c.keystoreFileUri,
            keystoreAlias = c.keystoreAlias,
            keystoreStorePwd = c.keystoreStorePwd,
            keystoreKeyPwd = c.keystoreKeyPwd
        )
    }

    ProjectType.NODEJS -> {
        val c = (webViewConfig ?: WebViewProjectConfigData(webSourcePath = "app", entryFileName = "server.js"))
            .copy(resourceMode = normalizedResourceMode(projectType, packagingMode, webViewConfig?.resourceMode ?: WebResourceMode.BUNDLED_ASSETS))
        val protectionSupported = isProtectionSupported(projectType, packagingMode, c.resourceMode)
        ProjectInfo(
            appName = appName,
            packageName = packageName,
            versionName = versionName,
            versionCode = versionCode,
            projectType = projectType,
            iconUri = iconUri,
            iconSnapshot = iconSnapshot,
            splashImagePath = splashImagePath,
            splashSnapshot = splashSnapshot,
            homeDirectory = homeDirectory,
            websiteUrl = "",
            webSourcePath = c.webSourcePath,
            entryFileName = c.entryFileName,
            packagingMode = packagingMode,
            resourceMode = c.resourceMode,
            minSdk = c.minSdk,
            targetSdk = c.targetSdk,
            compileSdk = c.compileSdk,
            selectedPermissions = selectedPermissions,
            protectionOptions = if (c.enablePackageProtection && protectionSupported) c.protectionOptions
                else ProtectionOption.runtimeDetectionOptions(c.protectionOptions),
            securityPolicy = c.securityPolicy,
            startupPerformanceMode = c.startupPerformanceMode,
            enablePackageProtection = c.enablePackageProtection && protectionSupported,
            enableWebViewZoom = c.enableWebViewZoom,
            enableJavaScript = c.enableJavaScript,
            enableDomStorage = c.enableDomStorage,
            enableDatabase = c.enableDatabase,
            enableGeolocation = c.enableGeolocation,
            enableCache = c.enableCache,
            enableCookies = c.enableCookies,
            enableMixedContent = c.enableMixedContent,
            enableFileAccess = c.enableFileAccess,
            enableContentAccess = c.enableContentAccess,
            enableFileAccessFromFileURLs = c.enableFileAccessFromFileURLs,
            enableUniversalAccessFromFileURLs = c.enableUniversalAccessFromFileURLs,
            selectedUserAgent = c.selectedUserAgent.name,
            customUserAgent = c.customUserAgent,
            enableFullscreenModeWv = c.enableFullscreenMode,
            enableImmersiveModeWv = false,
            enableKeepScreenOnWv = c.enableKeepScreenOn,
            enableOrientationLockWv = c.enableOrientationLock,
            selectedOrientationWv = c.selectedOrientation.name,
            enablePullToRefreshWv = c.enablePullToRefresh,
            enableLoadingAnimationWv = c.enableLoadingAnimation,
            enableCrashReport = webViewCrashReport,
            statusBarColorWv = c.statusBarColor,
            statusBarAutoAdaptWv = c.statusBarAutoAdapt,
            statusBarColorSourceWv = c.statusBarColorSource,
            enableCustomSignature = c.enableCustomSignature,
            keystoreFileUri = c.keystoreFileUri,
            keystoreAlias = c.keystoreAlias,
            keystoreStorePwd = c.keystoreStorePwd,
            keystoreKeyPwd = c.keystoreKeyPwd
        )
    }
}

private fun ProjectConfigState.isApkFeatureEnabled(key: String): Boolean = when (key) {
    "fullscreen"       -> apkFullscreen
    "keepScreen"       -> apkKeepScreen
    "orientation"      -> apkOrientation
    "pullToRefresh"    -> apkPullToRefresh
    "loadingAnimation" -> apkLoadingAnimation
    "crashReport"      -> apkCrashReport
    "securityPolicy"   -> apkHasSecurityPolicyEnabled()
    "protection"       -> apkProtection
    "signature"        -> apkSignature
    else               -> false
}

private fun ProjectConfigState.setApkFeatureEnabled(key: String, value: Boolean) {
    when (key) {
        "fullscreen"       -> apkFullscreen = value
        "keepScreen"       -> apkKeepScreen = value
        "orientation"      -> apkOrientation = value
        "pullToRefresh"    -> apkPullToRefresh = value
        "loadingAnimation" -> apkLoadingAnimation = value
        "crashReport"      -> apkCrashReport = value
        "securityPolicy"   -> setApkSecurityPolicyEnabled(value)
        "protection"       -> apkProtection = value && isProtectionSupported(selectedProjectType, packagingMode, normalizedResourceMode(selectedProjectType, packagingMode, resourceMode))
        "signature"        -> apkSignature = value
    }
}

private fun ProjectConfigState.isWebViewFeatureEnabled(key: String): Boolean = when (key) {
    "javascript"       -> wvJavascript
    "domStorage"       -> wvDomStorage
    "zoom"             -> wvZoom
    "cache"            -> wvCache
    "cookies"          -> wvCookies
    "fullscreen"       -> wvFullscreen
    "keepScreen"       -> wvKeepScreen
    "orientation"      -> wvOrientation
    "pullToRefresh"    -> wvPullToRefresh
    "loadingAnimation" -> wvLoadingAnimation
    "crashReport"      -> wvCrashReport
    "securityPolicy"   -> wvHasSecurityPolicyEnabled()
    "protection"       -> wvProtection
    "signature"        -> wvSignature
    else               -> false
}

private fun ProjectConfigState.setWebViewFeatureEnabled(key: String, value: Boolean) {
    when (key) {
        "javascript"       -> wvJavascript = value
        "domStorage"       -> wvDomStorage = value
        "zoom"             -> wvZoom = value
        "cache"            -> wvCache = value
        "cookies"          -> wvCookies = value
        "fullscreen"       -> wvFullscreen = value
        "keepScreen"       -> wvKeepScreen = value
        "orientation"      -> wvOrientation = value
        "pullToRefresh"    -> wvPullToRefresh = value
        "loadingAnimation" -> wvLoadingAnimation = value
        "crashReport"      -> wvCrashReport = value
        "securityPolicy"   -> setWebViewSecurityPolicyEnabled(value)
        "protection"       -> wvProtection = value && isProtectionSupported(selectedProjectType, packagingMode, normalizedResourceMode(selectedProjectType, packagingMode, resourceMode))
        "signature"        -> wvSignature = value
    }
}

private fun ProjectConfigState.apkHasSecurityPolicyEnabled(): Boolean =
    apkDisableBackup || apkDisableWebViewDebugging || apkDisableProtectedFileAccess || apkBlockViewSource ||
        apkExternalLinksInBrowser || apkNoStoreProtectedResponses || apkSafeBrowsing || apkBlockCleartextNetwork ||
        apkEnforceHttpsForRemote || apkBlockIntentScheme || apkBlockExternalDownloads || apkDisableGeolocation ||
        apkBlockMixedContent

private fun ProjectConfigState.setApkSecurityPolicyEnabled(value: Boolean) {
    apkDisableBackup = value
    apkDisableWebViewDebugging = value
    apkDisableProtectedFileAccess = value
    apkBlockViewSource = value
    apkExternalLinksInBrowser = value
    apkNoStoreProtectedResponses = value
    apkSafeBrowsing = value
    apkBlockCleartextNetwork = value
    apkEnforceHttpsForRemote = value
    apkBlockIntentScheme = value
    apkBlockExternalDownloads = value
    apkDisableGeolocation = value
    apkBlockMixedContent = value
}

private fun ProjectConfigState.wvHasSecurityPolicyEnabled(): Boolean =
    wvDisableBackup || wvDisableWebViewDebugging || wvDisableProtectedFileAccess || wvBlockViewSource ||
        wvExternalLinksInBrowser || wvNoStoreProtectedResponses || wvSafeBrowsing || wvBlockCleartextNetwork ||
        wvEnforceHttpsForRemote || wvBlockIntentScheme || wvBlockExternalDownloads || wvDisableGeolocation ||
        wvBlockMixedContent

private fun ProjectConfigState.setWebViewSecurityPolicyEnabled(value: Boolean) {
    wvDisableBackup = value
    wvDisableWebViewDebugging = value
    wvDisableProtectedFileAccess = value
    wvBlockViewSource = value
    wvExternalLinksInBrowser = value
    wvNoStoreProtectedResponses = value
    wvSafeBrowsing = value
    wvBlockCleartextNetwork = value
    wvEnforceHttpsForRemote = value
    wvBlockIntentScheme = value
    wvBlockExternalDownloads = value
    wvDisableGeolocation = value
    wvBlockMixedContent = value
}


// ════════════════════════════════════════════════════════════
//  ★ 主屏幕 — 精简为纯协调层
//
//  职责：持有 state、注册 launchers、触发副作用、
//         搭建 BrandColorProvider + Scaffold 骨架，
//         将具体 UI 委托给各功能区子 Composable。
//  不再直接写任何 UI 细节，不直接读取 LocalBrandColor。
// ════════════════════════════════════════════════════════════
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectConfigScreen(
    onBackClick: () -> Unit,
    onProjectCreated: (ProjectInfo, onProjectCreationFailed: () -> Unit) -> Unit,
    onProjectImported: (String) -> Unit
) {
    val state         = rememberProjectConfigState()
    val context       = LocalContext.current
    val scope         = rememberCoroutineScope()
    val homeDirectory = "/storage/emulated/0/VisioDroidStudio/Projects"

    // ── Launchers ─────────────────────────────────────────────
    val pickProjectIcon = rememberBrandingImagePicker(
        onCropped = { image ->
            state.projectIconUri = null
            state.projectIconSnapshot = image
        },
        onError = { error -> Toast.makeText(context, error, Toast.LENGTH_SHORT).show() }
    )
    val pickSplashImage = rememberBrandingImagePicker(
        onCropped = { image ->
            state.splashImageUri = null
            state.splashImageSnapshot = image
            state.splashImagePath = "assets/branding/splash_image.png"
        },
        onError = { error -> Toast.makeText(context, error, Toast.LENGTH_SHORT).show() }
    )
    val apkKeystoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            val error = SigningKeystoreValidator.validatePickedFile(context, it)
            if (error != null) {
                Toast.makeText(context, error, Toast.LENGTH_LONG).show()
            } else {
                state.apkKeystoreUri = it
            }
        }
    }
    val wvKeystoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            val error = SigningKeystoreValidator.validatePickedFile(context, it)
            if (error != null) {
                Toast.makeText(context, error, Toast.LENGTH_LONG).show()
            } else {
                state.wvKeystoreUri = it
            }
        }
    }
    val importFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let {
            scope.launch {
                state.isImporting = true
                val result = importProjectFolder(context, it, homeDirectory)
                state.isImporting = false
                Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                if (result.success && result.projectPath != null) onProjectImported(result.projectPath)
            }
        }
    }
    val importZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            scope.launch {
                state.isImporting = true
                val result = importProjectZip(context, it, homeDirectory)
                state.isImporting = false
                Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                if (result.success && result.projectPath != null) onProjectImported(result.projectPath)
            }
        }
    }

    // ── 名称索引预热：把最重的目录扫描挪到后台，只做一次 ───────
    val nameIndex by produceState(initialValue = ProjectNameIndex(), homeDirectory) {
        value = loadProjectNameIndex(homeDirectory)
    }

    // ── 名称预热：只做索引加载，不在切换类型时回写输入框，避免闪烁 ───────
    // 唯一化放到“创建按钮点击瞬间”执行，保证用户看到的始终是自己当前输入的内容。

    // remember(key) 缓存，避免每次 recompose 遍历列表
    val currentTypeCardsByType = remember { projectTypeCards.associateBy { it.type } }
    val currentTypeCard = currentTypeCardsByType[state.selectedProjectType] ?: currentTypeCardsByType.getValue(ProjectType.WEB)

    // ── 导入底部弹出 ──────────────────────────────────────────
    if (state.showImportSheet) {
        ImportBottomSheet(
            onDismiss      = { state.showImportSheet = false },
            onImportFolder = { state.showImportSheet = false; importFolderLauncher.launch(null) },
            onImportZip    = {
                state.showImportSheet = false
                importZipLauncher.launch(arrayOf(
                    "application/zip", "application/x-zip",
                    "application/x-zip-compressed", "application/octet-stream"
                ))
            }
        )
    }

    // ── 品牌色动画层包裹全部 UI ──────────────────────────────
    BrandColorProvider(projectType = state.selectedProjectType) {
        Box(modifier = Modifier.fillMaxSize()) {
            AnimatedContent(
                targetState = state.showPermissionPage,
                transitionSpec = { pageEnter togetherWith pageExit },
                label = "create_project_permission_page"
            ) { showPermissionPage ->
                if (showPermissionPage) {
                    PermissionConfigScreen(
                        selectedPermissions = state.selectedPermissions,
                        onApply = { permissions ->
                            state.selectedPermissions = permissions
                            state.showPermissionPage = false
                        },
                        onBack = { state.showPermissionPage = false }
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Scaffold(
                            topBar = {
                                ConfigTopBar(
                                    isImporting = state.isImporting,
                                    onBack      = onBackClick,
                                    onImport    = { if (!state.isImporting) state.showImportSheet = true }
                                )
                            }
                        ) { paddingValues ->
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(paddingValues)
                                    .consumeWindowInsets(paddingValues)
                                    .imePadding()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                ConfigScreenBanner(
                                    state       = state,
                                    currentCard = currentTypeCard,
                                    onPickIcon  = pickProjectIcon
                                )

                                Column(
                                    modifier            = Modifier.padding(horizontal = 18.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    BasicInfoSection(state = state)
                                    val sections = visibleProjectConfigSections(state.selectedProjectType)
                                    if (ProjectConfigSection.ENTRY_AND_PACKAGING in sections) {
                                        ProjectSourceSection(state = state)
                                    }
                                    if (ProjectConfigSection.ANDROID in sections ||
                                        ProjectConfigSection.NODE_RUNTIME in sections ||
                                        ProjectConfigSection.SIGNING_AND_PROTECTION in sections
                                    ) {
                                        FeatureSwitchesSection(
                                            state = state,
                                            onPickApkKeystore = { apkKeystoreLauncher.launch("*/*") },
                                            onPickWvKeystore = { wvKeystoreLauncher.launch("*/*") },
                                            onPickSplashImage = pickSplashImage
                                        )
                                    }
                                    if (ProjectConfigSection.ANDROID in sections) {
                                        ProjectPermissionsSection(state = state)
                                    }
                                    if (state.selectedProjectType != ProjectType.WEB) {
                                        StorageLocationSection(homeDirectory = homeDirectory)
                                    }
                                    Spacer(Modifier.height(96.dp))
                                }
                            }
                        }

                        FloatingCreateButton(
                            modifier         = Modifier.align(Alignment.BottomCenter),
                            scope            = scope,
                            state            = state,
                            nameIndex        = nameIndex,
                            homeDirectory    = homeDirectory,
                            onProjectCreated = onProjectCreated
                        )
                    }
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════════
//  TopBar（读品牌色）
// ════════════════════════════════════════════════════════════
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConfigTopBar(
    isImporting: Boolean,
    onBack: () -> Unit,
    onImport: () -> Unit
) {
    val brandColor = LocalBrandColor.current
    TopAppBar(
        title          = { Text("新建项目", fontWeight = FontWeight.Bold, color = Color.White) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回", tint = Color.White)
            }
        },
        actions = {
            IconButton(onClick = onImport) {
                if (isImporting) {
                    com.zfsn.visiodroidstudio.ui.expressive.ExpressiveLoadingIndicator(
                        modifier = Modifier.size(22.dp),
                        contained = false,
                        color = Color.White,
                    )
                } else {
                    Icon(Icons.Default.FileUpload, "导入项目", tint = Color.White)
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = brandColor)
    )
}

// ════════════════════════════════════════════════════════════
//  ★ Banner 区（读品牌色）
//  包含：渐变背景、图标选择、项目类型切换卡、类型描述条
// ════════════════════════════════════════════════════════════
@Composable
private fun ConfigScreenBanner(
    state: ProjectConfigState,
    currentCard: ProjectTypeCard,
    onPickIcon: () -> Unit
) {
    val brandColor     = LocalBrandColor.current
    val brandColorDark = LocalBrandColorDark.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(brush = Brush.verticalGradient(colors = listOf(brandColor, brandColorDark)))
            .padding(horizontal = 22.dp)
            .padding(top = 28.dp, bottom = 32.dp)
    ) {
        Column(
            modifier            = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 图标选择区
            Box(contentAlignment = Alignment.BottomEnd, modifier = Modifier.offset(y = (-4).dp)) {
                if (state.projectIconSnapshot != null) {
                    AsyncImage(
                        model            = state.projectIconSnapshot?.bytes,
                        contentDescription = "项目图标",
                        modifier         = Modifier.size(88.dp).clip(CircleShape).clickable(onClick = onPickIcon),
                        contentScale     = ContentScale.Crop
                    )
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier         = Modifier
                            .size(88.dp)
                            .clip(CircleShape)
                            .background(brush = Brush.radialGradient(colors = listOf(brandColor, brandColorDark)))
                            .clickable(onClick = onPickIcon)
                    ) {
                        AnimatedContent(
                            targetState  = currentCard.type,
                            transitionSpec = { VdsMotion.fadeContent },
                            label        = "icon_anim"
                        ) { type ->
                            val card = projectTypeCards.first { it.type == type }
                            ProjectTypeCardIcon(
                                card = card,
                                tint = Color.White,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                }
                Surface(
                    shape           = CircleShape,
                    color           = MaterialTheme.colorScheme.surface,
                    modifier        = Modifier.size(28.dp).offset(x = 2.dp, y = 2.dp),
                    shadowElevation = 2.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.CameraAlt, "更换图标", modifier = Modifier.size(15.dp), tint = brandColor)
                    }
                }
            }

            // 项目类型选择卡
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                projectTypeCards.forEach { card ->
                    key(card.type) {
                        ProjectTypeCardItem(
                            card       = card,
                            isSelected = state.selectedProjectType == card.type,
                            onClick    = { state.applyFastProjectTypeDefaults(card.type) },
                            modifier   = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    // 类型描述条（紧贴 Banner 下方）
    Surface(modifier = Modifier.fillMaxWidth(), color = brandColor.copy(alpha = 0.08f)) {
        Row(
            modifier          = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState  = currentCard.type,
                transitionSpec = { VdsMotion.fadeContent },
                label        = "chip_icon"
            ) { type ->
                val card = projectTypeCards.first { it.type == type }
                ProjectTypeCardIcon(
                    card = card,
                    tint = brandColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            AnimatedContent(
                targetState  = projectTypeDisplayDescription(state.selectedProjectType),
                transitionSpec = { VdsMotion.fadeContent },
                label        = "chip_desc"
            ) { desc ->
                Text(text = desc, style = MaterialTheme.typography.bodySmall, color = brandColor, fontWeight = FontWeight.Medium)
            }
        }
    }

    Spacer(Modifier.height(16.dp))
}

// ════════════════════════════════════════════════════════════
//  ★ 基本信息区（不读品牌色）
//
//  这是本次重构最关键的隔离边界：
//  此 Composable 内不调用 LocalBrandColor.current，
//  因此品牌色动画运行时（~350ms、每帧）完全跳过此区域，
//  所有 OutlinedTextField 均不参与重组。
// ════════════════════════════════════════════════════════════
@Composable
private fun BasicInfoSection(state: ProjectConfigState) {
    SectionHeader(icon = Icons.Default.Info, title = "基本信息")

    ElevatedCard(
        modifier  = Modifier.fillMaxWidth(),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
        shape     = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedTextField(
                value           = state.appName,
                onValueChange   = { state.appName = it },
                label           = { Text("项目名称 *") },
                placeholder     = { Text("例如: MyApplication") },
                modifier        = Modifier.fillMaxWidth(),
                singleLine      = true,
                isError         = state.appName.isBlank(),
                supportingText  = { Text("同时作为项目文件夹名") },
                leadingIcon     = { Icon(Icons.Default.DriveFileRenameOutline, null) },
                shape           = RoundedCornerShape(12.dp)
            )

            AnimatedVisibility(
                visible = state.selectedProjectType != ProjectType.WEB,
                enter   = sectionEnter,
                exit    = sectionExit
            ) {
                OutlinedTextField(
                    value         = state.packageName,
                    onValueChange = { input ->
                        val hasChinese = input.any { c ->
                            c.code > 0x7F && (c.isLetter() || c.code in 0x4E00..0x9FFF
                                    || c.code in 0x3400..0x4DBF || c.code in 0xF900..0xFAFF)
                        }
                        state.packageNameHasChinese = hasChinese
                        val filtered = input.filter { c ->
                            c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '.' || c == '_' || c == ' '
                        }
                        state.packageName = filtered.replace(" ", ".").lowercase()
                    },
                    label          = { Text("项目包名 *") },
                    placeholder    = { Text("com.example.myapp") },
                    modifier       = Modifier.fillMaxWidth(),
                    singleLine     = true,
                    isError        = (state.packageName.isBlank() && state.selectedProjectType != ProjectType.WEB)
                            || state.packageNameHasChinese,
                    supportingText = {
                        if (state.packageNameHasChinese)
                            Text("包名不支持中文，已自动过滤", color = MaterialTheme.colorScheme.error)
                        else
                            Text("格式：com.company.appname（仅限英文、数字、点、下划线）")
                    },
                    leadingIcon    = { Icon(Icons.Default.Apps, null) },
                    shape          = RoundedCornerShape(12.dp)
                )
            }

            AnimatedContent(
                targetState  = state.selectedProjectType == ProjectType.WEB,
                transitionSpec = { VdsMotion.fadeContent },
                label = "version_fields"
            ) { isWeb ->
                if (isWeb) {
                    OutlinedTextField(
                        value          = state.versionName,
                        onValueChange  = { state.versionName = it },
                        label          = { Text("版本号 *") },
                        placeholder    = { Text("1.0") },
                        modifier       = Modifier.fillMaxWidth(),
                        singleLine     = true,
                        isError        = state.versionName.isBlank(),
                        supportingText = { Text("显示版本") },
                        leadingIcon    = { Icon(Icons.Default.Tag, null) },
                        shape          = RoundedCornerShape(12.dp)
                    )
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value          = state.versionName,
                            onValueChange  = { state.versionName = it },
                            label          = { Text("版本号 *") },
                            placeholder    = { Text("1.0") },
                            modifier       = Modifier.weight(1f),
                            singleLine     = true,
                            isError        = state.versionName.isBlank(),
                            supportingText = { Text("显示版本") },
                            leadingIcon    = { Icon(Icons.Default.Tag, null) },
                            shape          = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value         = state.versionCode,
                            onValueChange = { if (it.all(Char::isDigit)) state.versionCode = it },
                            label          = { Text("构建号 *") },
                            placeholder    = { Text("1") },
                            modifier       = Modifier.weight(1f),
                            singleLine     = true,
                            isError        = state.versionCode.isBlank(),
                            supportingText = { Text("整数递增") },
                            shape          = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = false,
                enter   = sectionEnter,
                exit    = sectionExit
            ) {
                OutlinedTextField(
                    value         = state.websiteUrl,
                    onValueChange = { url ->
                        state.websiteUrl = url
                        state.websiteUrlError = when {
                            url.isBlank()                                                  -> ""
                            !url.startsWith("http://") && !url.startsWith("https://")      -> "网址必须以 http:// 或 https:// 开头"
                            !Validator.isValidUrl(url)                                     -> "请输入真实有效的网址（如 https://example.com）"
                            else                                                           -> ""
                        }
                    },
                    label          = { Text("入口网址 *") },
                    placeholder    = { Text("https://example.com") },
                    modifier       = Modifier.fillMaxWidth(),
                    singleLine     = true,
                    isError        = false
                            || state.websiteUrlError.isNotEmpty(),
                    leadingIcon    = { Icon(Icons.Default.Link, null) },
                    supportingText = {
                        if (state.websiteUrlError.isNotEmpty())
                            Text(state.websiteUrlError, color = MaterialTheme.colorScheme.error)
                        else
                            Text("Node.js 项目通过本地服务端口运行预览")
                    },
                    shape = RoundedCornerShape(12.dp)
                )
            }

        }
    }

}

@Composable
private fun ProjectSourceSection(state: ProjectConfigState) {
    AnimatedVisibility(
        visible = PackagingCapabilities.forProjectType(state.selectedProjectType).let {
            it.ordinaryPackaging || it.compilePackaging
        },
        enter   = sectionEnter,
        exit    = sectionExit
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeader(icon = Icons.Default.Folder, title = "打包目录与入口文件")

            ElevatedCard(
                modifier  = Modifier.fillMaxWidth(),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                shape     = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // 说明行：图标 + 文字对齐，帮助按钮紧靠右
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Info, null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = projectSourceSummary(state.selectedProjectType),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            lineHeight = 16.sp
                        )
                        IconButton(
                            onClick = { state.showPathHelp = !state.showPathHelp },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.HelpOutline,
                                contentDescription = "帮助",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                            )
                        }
                    }

                    AnimatedVisibility(visible = state.showPathHelp) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Text("• ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                                    Text(
                                        "打包源目录：留空表示项目根目录，也可填写 web、app、dist、build/output",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        lineHeight = 18.sp
                                    )
                                }
                                Row(verticalAlignment = Alignment.Top) {
                                    Text("• ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                                    Text(
                                        "入口文件：相对于打包源目录的启动文件，如 index.html、main.html",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        lineHeight = 18.sp
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value         = state.webSourcePath,
                        onValueChange = { state.webSourcePath = it.trimStart('/').trim() },
                        label         = { Text("打包源目录", style = MaterialTheme.typography.bodySmall) },
                        placeholder   = { Text("留空 = 项目根目录", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)) },
                        modifier      = Modifier.fillMaxWidth(),
                        singleLine    = true,
                        leadingIcon   = {
                            Icon(Icons.Default.FolderOpen, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        supportingText = {
                            Text(
                                "相对于项目根目录；留空时直接使用项目根目录",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        },
                        shape         = RoundedCornerShape(12.dp)
                    )

                    OutlinedTextField(
                        value         = state.entryFileName,
                        onValueChange = { state.entryFileName = it.trimStart('/').trim() },
                        label         = { Text("入口文件名 *", style = MaterialTheme.typography.bodySmall) },
                        placeholder   = { Text("index.html", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)) },
                        modifier      = Modifier.fillMaxWidth(),
                        singleLine    = true,
                        leadingIcon   = {
                            Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        supportingText = {
                            Text(
                                projectEntryDescription(state.selectedProjectType),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        },
                        shape         = RoundedCornerShape(12.dp)
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val capabilities = PackagingCapabilities.forProjectType(state.selectedProjectType)
                        Text(
                            "打包模式",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        PackagingModeOption(
                            selected = state.packagingMode == ApkPackagingMode.SHELL,
                            title = projectQuickPackagingTitle(state.selectedProjectType),
                            description = projectQuickPackagingDescription(state.selectedProjectType),
                            enabled = capabilities.ordinaryPackaging,
                            onClick = {
                                state.packagingMode = ApkPackagingMode.SHELL
                                state.resourceMode = WebResourceMode.BUNDLED_ASSETS
                                state.disableUnsupportedProtection()
                            }
                        )
                        PackagingModeOption(
                            selected = state.packagingMode == ApkPackagingMode.COMPILE,
                            title = "编译打包",
                            description = projectCompilePackagingDescription(state.selectedProjectType),
                            enabled = capabilities.compilePackaging,
                            onClick = {
                                state.packagingMode = ApkPackagingMode.COMPILE
                                state.resourceMode = capabilities.normalizeResourceMode(state.packagingMode, state.resourceMode)
                                state.disableUnsupportedProtection()
                            }
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "资源打包方式",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        ResourceModeOption(
                            selected = state.resourceMode == WebResourceMode.BUNDLED_ASSETS,
                            title = projectBundledResourceTitle(state.selectedProjectType),
                            description = projectBundledResourceDescription(state.selectedProjectType),
                            onClick = {
                                state.resourceMode = WebResourceMode.BUNDLED_ASSETS
                                state.disableUnsupportedProtection()
                            }
                        )
                        ResourceModeOption(
                            selected = state.resourceMode == WebResourceMode.DEX_ENCRYPTED,
                            title = "加密写入 dex",
                            description = if (state.selectedProjectType == ProjectType.NODEJS) "Node.js 运行时需要可执行文件和 assets 目录，暂不支持写入 dex" else "仅支持编译打包：资源经压缩、AES-GCM、路径混淆后编译进 dex，首次启动会变慢",
                            enabled = PackagingCapabilities.forProjectType(state.selectedProjectType).dexProtection && state.packagingMode == ApkPackagingMode.COMPILE,
                            onClick = {
                                if (PackagingCapabilities.forProjectType(state.selectedProjectType).dexProtection && state.packagingMode == ApkPackagingMode.COMPILE) {
                                    state.resourceMode = WebResourceMode.DEX_ENCRYPTED
                                    state.apkProtection = false
                                    state.wvProtection = false
                                }
                            }
                        )
                        ResourceModeOption(
                            selected = state.resourceMode == WebResourceMode.SO_ENCRYPTED,
                            title = "加密写入 so",
                            description = if (state.selectedProjectType == ProjectType.NODEJS) "Node.js 运行时需要可执行文件和 assets 目录，暂不支持写入 so" else "仅支持编译打包：资源加密后编译进真实 ELF libvdswebres.so，构建需要 Android NDK",
                            enabled = PackagingCapabilities.forProjectType(state.selectedProjectType).soProtection && state.packagingMode == ApkPackagingMode.COMPILE,
                            onClick = {
                                if (PackagingCapabilities.forProjectType(state.selectedProjectType).soProtection && state.packagingMode == ApkPackagingMode.COMPILE) {
                                    state.resourceMode = WebResourceMode.SO_ENCRYPTED
                                    state.apkProtection = false
                                    state.wvProtection = false
                                }
                            }
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "SDK 设置",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            projectSdkDescription(state.selectedProjectType, state.packagingMode),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            SdkTextField(
                                label = "最低 SDK",
                                value = state.minSdk,
                                enabled = state.packagingMode == ApkPackagingMode.COMPILE,
                                modifier = Modifier.weight(1f),
                                onValueChange = { state.minSdk = it.filter(Char::isDigit).take(2) }
                            )
                            SdkTextField(
                                label = "目标 SDK",
                                value = state.targetSdk,
                                enabled = state.packagingMode == ApkPackagingMode.COMPILE,
                                modifier = Modifier.weight(1f),
                                onValueChange = { state.targetSdk = it.filter(Char::isDigit).take(2) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SdkTextField(
    label: String,
    value: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        modifier = modifier,
        enabled = enabled,
        singleLine = true,
        shape = RoundedCornerShape(12.dp)
    )
}

@Composable
private fun ResourceModeOption(
    selected: Boolean,
    title: String,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.45f
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp).alpha(alpha),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RadioButton(selected = selected, enabled = enabled, onClick = onClick)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PackagingModeOption(
    selected: Boolean,
    title: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit
) = ResourceModeOption(
    selected = selected,
    title = title,
    description = description,
    enabled = enabled,
    onClick = onClick
)

// ════════════════════════════════════════════════════════════
//  专属功能开关区（读品牌色，拆为独立子 Composable）
// ════════════════════════════════════════════════════════════
@Composable
private fun ProjectPermissionsSection(state: ProjectConfigState) {
    AnimatedVisibility(
        visible = state.selectedProjectType != ProjectType.WEB,
        enter = sectionEnter,
        exit = sectionExit
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeader(icon = Icons.Default.Security, title = "项目权限")
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                shape = RoundedCornerShape(16.dp),
                onClick = { state.showPermissionPage = true }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = LocalBrandColor.current.copy(alpha = 0.12f)
                    ) {
                        Icon(
                            Icons.Default.Security,
                            contentDescription = null,
                            tint = LocalBrandColor.current,
                            modifier = Modifier.padding(10.dp).size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Manifest 权限配置", fontWeight = FontWeight.SemiBold)
                        Text(
                            "已选择 ${state.selectedPermissions.size} 项权限，编译打包时写入壳端 Manifest。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun FeatureSwitchesSection(
    state: ProjectConfigState,
    onPickApkKeystore: () -> Unit,
    onPickWvKeystore: () -> Unit,
    onPickSplashImage: () -> Unit
) {
    AnimatedVisibility(
        visible = PackagingCapabilities.forProjectType(state.selectedProjectType).assetsProtection,
        enter   = sectionEnter,
        exit    = sectionExit
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeader(
                icon = Icons.Default.Tune,
                title = when (state.selectedProjectType) {
                    ProjectType.APK -> "Android、签名与保护"
                    ProjectType.PHP -> "PHP 项目配置"
                    ProjectType.NODEJS -> "Node Runtime、签名与保护"
                    ProjectType.WEB -> ""
                }
            )

            ElevatedCard(
                modifier  = Modifier.fillMaxWidth(),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
                shape     = RoundedCornerShape(16.dp)
            ) {
                AnimatedContent(
                    targetState  = state.selectedProjectType,
                    transitionSpec = { VdsMotion.fadeContent },
                    label = "feature_switches"
                ) { projectType ->
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        when (projectType) {
                            ProjectType.APK -> ApkFeatureSwitches(state = state, onPickKeystore = onPickApkKeystore, onPickSplashImage = onPickSplashImage)
                            ProjectType.PHP -> ApkFeatureSwitches(state = state, onPickKeystore = onPickApkKeystore, onPickSplashImage = onPickSplashImage)
                            ProjectType.NODEJS -> NodeFeatureSwitches(state = state, onPickKeystore = onPickWvKeystore, onPickSplashImage = onPickSplashImage)
                            ProjectType.WEB -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApkFeatureSwitches(state: ProjectConfigState, onPickKeystore: () -> Unit, onPickSplashImage: () -> Unit, showAndroidOptions: Boolean = true) {
    if (showAndroidOptions) {
        apkFeatureSwitches
            .filter { !it.expandable }
            .forEach { feature ->
                key(feature.key) {
                    FeatureSwitchRow(
                        feature = feature,
                        checked = state.isApkFeatureEnabled(feature.key)
                    ) { checked ->
                        state.setApkFeatureEnabled(feature.key, checked)
                    }
                }
            }

        ShellDisplayOptions(
            statusBarColor = state.apkStatusBarColor,
            onStatusBarColorChange = { state.apkStatusBarColor = it.trim() },
            statusBarAutoAdapt = state.apkStatusBarAutoAdapt,
            onStatusBarAutoAdaptChange = { state.apkStatusBarAutoAdapt = it },
            statusBarColorSource = state.apkStatusBarColorSource,
            onStatusBarColorSourceChange = { state.apkStatusBarColorSource = it },
            splashImagePath = state.splashImagePath,
            onPickSplashImage = onPickSplashImage,
            onClearSplashImage = { state.splashImageUri = null; state.splashImageSnapshot = null; state.splashImagePath = "" }
        )

        ExpandableFeatureSwitchRow(
            feature = apkFeatureSwitches.first { it.key == "securityPolicy" },
            checked = state.apkHasSecurityPolicyEnabled(),
            onCheckedChange = { state.setApkSecurityPolicyEnabled(it) },
            isExpanded = state.apkHasSecurityPolicyEnabled()
        ) {
        ShellSecurityPolicySubPanel(
            disableBackup = state.apkDisableBackup,
            disableWebViewDebugging = state.apkDisableWebViewDebugging,
            disableProtectedFileAccess = state.apkDisableProtectedFileAccess,
            blockViewSource = state.apkBlockViewSource,
            externalLinksInBrowser = state.apkExternalLinksInBrowser,
            noStoreProtectedResponses = state.apkNoStoreProtectedResponses,
            safeBrowsing = state.apkSafeBrowsing,
            blockCleartextNetwork = state.apkBlockCleartextNetwork,
            enforceHttpsForRemote = state.apkEnforceHttpsForRemote,
            blockIntentScheme = state.apkBlockIntentScheme,
            blockExternalDownloads = state.apkBlockExternalDownloads,
            disableGeolocation = state.apkDisableGeolocation,
            blockMixedContent = state.apkBlockMixedContent,
            onDisableBackup = { state.apkDisableBackup = it },
            onDisableWebViewDebugging = { state.apkDisableWebViewDebugging = it },
            onDisableProtectedFileAccess = { state.apkDisableProtectedFileAccess = it },
            onBlockViewSource = { state.apkBlockViewSource = it },
            onExternalLinksInBrowser = { state.apkExternalLinksInBrowser = it },
            onNoStoreProtectedResponses = { state.apkNoStoreProtectedResponses = it },
            onSafeBrowsing = { state.apkSafeBrowsing = it },
            onBlockCleartextNetwork = { state.apkBlockCleartextNetwork = it },
            onEnforceHttpsForRemote = { state.apkEnforceHttpsForRemote = it },
            onBlockIntentScheme = { state.apkBlockIntentScheme = it },
            onBlockExternalDownloads = { state.apkBlockExternalDownloads = it },
            onDisableGeolocation = { state.apkDisableGeolocation = it },
            onBlockMixedContent = { state.apkBlockMixedContent = it }
        )
    }
    }

    Spacer(Modifier.height(2.dp))

    ExpandableFeatureSwitchRow(
        feature         = apkFeatureSwitches.first { it.key == "protection" },
        checked         = state.apkProtection,
        onCheckedChange = { state.apkProtection = it },
        isExpanded      = state.apkProtection,
        enabled = isProtectionSupported(state.selectedProjectType, state.packagingMode, normalizedResourceMode(state.selectedProjectType, state.packagingMode, state.resourceMode))
    ) {
        PackageProtectionSubPanel(
            algoGcm         = state.apkAlgoGcm,
            algoCbcHmac     = state.apkAlgoCbcHmac,
            algoChaCha20    = state.apkAlgoChaCha20,
            keyDerivation   = state.apkKeyDerivation,
            memoryOnly      = state.apkMemoryOnly,
            antiDebug       = state.apkAntiDebug,
            filenameHash    = state.apkFilenameHash,
            junkInjection   = state.apkJunkInjection,
            configObf       = state.apkConfigObf,
            startupPerformanceMode = state.apkStartupPerformanceMode,
            onStartupPerformanceMode = { mode ->
                state.apkStartupPerformanceMode = mode
                if (mode != ShellStartupPerformanceMode.BALANCED) {
                    state.apkRootDetect = false
                    state.apkEmulatorDetect = false
                    state.apkHookDetect = false
                    state.apkVpnProxyDetect = false
                    state.apkCloneAppDetect = false
                }
                if (mode == ShellStartupPerformanceMode.FASTEST) state.apkIntegrityCheck = false
            },
            onAlgoGcm       = { state.apkAlgoGcm = true;  state.apkAlgoCbcHmac = false; state.apkAlgoChaCha20 = false },
            onAlgoCbcHmac   = { state.apkAlgoGcm = false; state.apkAlgoCbcHmac = true;  state.apkAlgoChaCha20 = false },
            onAlgoChaCha20  = { state.apkAlgoGcm = false; state.apkAlgoCbcHmac = false; state.apkAlgoChaCha20 = true  },
            onKeyDerivation = { state.apkKeyDerivation = it },
            onMemory        = { state.apkMemoryOnly = it },
            onAntiDebug     = { state.apkAntiDebug = it },
            onFilenameHash  = { state.apkFilenameHash = it },
            onJunkInjection = { state.apkJunkInjection = it },
            onConfigObf     = { state.apkConfigObf = it },
            sigVerify       = state.apkSigVerify,
            sigNative       = state.apkSigNative,
            sigKeyBinding   = state.apkSigKeyBinding,
            sigAntiHook     = state.apkSigAntiHook,
            antiDebugRuntime = state.apkAntiDebugRt,
            rootDetect      = state.apkRootDetect,
            emulatorDetect  = state.apkEmulatorDetect,
            hookDetect      = state.apkHookDetect,
            onSigVerify     = { state.apkSigVerify = it },
            onSigNative     = { state.apkSigNative = it },
            onSigKeyBinding = { state.apkSigKeyBinding = it },
            onSigAntiHook   = { state.apkSigAntiHook = it },
            onAntiDebugRuntime = { state.apkAntiDebugRt = it },
            onRootDetect    = { state.apkRootDetect = it },
            onEmulatorDetect = { state.apkEmulatorDetect = it },
            onHookDetect    = { state.apkHookDetect = it },
            jsObfuscate     = state.apkJsObfuscate,
            integrityCheck  = state.apkIntegrityCheck,
            screenshotProtect = state.apkScreenshotProtect,
            vpnProxyDetect  = state.apkVpnProxyDetect,
            cloneAppDetect  = state.apkCloneAppDetect,
            onJsObfuscate   = { state.apkJsObfuscate = it },
            onIntegrityCheck = { state.apkIntegrityCheck = it },
            onScreenshotProtect = { state.apkScreenshotProtect = it },
            onVpnProxyDetect = { state.apkVpnProxyDetect = it },
            onCloneAppDetect = { state.apkCloneAppDetect = it },
            soSectionEncrypt = state.apkSoSectionEncrypt,
            memoryPageProtect = state.apkMemoryPageProtect,
            dexSoLinkage    = state.apkDexSoLinkage,
            onSoSectionEncrypt = { state.apkSoSectionEncrypt = it },
            onMemoryPageProtect = { state.apkMemoryPageProtect = it },
            onDexSoLinkage  = { state.apkDexSoLinkage = it },
            customDetectList = state.apkCustomDetectList,
            onCustomDetectListChange = { state.apkCustomDetectList = it }
        )
    }

    RuntimeProtectionSection(
        sigVerify = state.apkSigVerify, sigNative = state.apkSigNative,
        sigKeyBinding = state.apkSigKeyBinding, sigAntiHook = state.apkSigAntiHook,
        sigHwBinding = state.apkSigHwBinding,
        antiDebugRuntime = state.apkAntiDebugRt, envIntegrity = state.apkEnvIntegrity,
        rootDetect = state.apkRootDetect, emulatorDetect = state.apkEmulatorDetect,
        hookDetect = state.apkHookDetect, screenshotProtect = state.apkScreenshotProtect,
        vpnProxyDetect = state.apkVpnProxyDetect, cloneAppDetect = state.apkCloneAppDetect,
        soSectionEncrypt = state.apkSoSectionEncrypt, memoryPageProtect = state.apkMemoryPageProtect,
        dexSoLinkage = state.apkDexSoLinkage, customDetectList = state.apkCustomDetectList,
        onSigVerify = { state.apkSigVerify = it }, onSigNative = { state.apkSigNative = it },
        onSigKeyBinding = { state.apkSigKeyBinding = it }, onSigAntiHook = { state.apkSigAntiHook = it },
        onSigHwBinding = { state.apkSigHwBinding = it },
        onAntiDebugRuntime = { state.apkAntiDebugRt = it }, onEnvIntegrity = { state.apkEnvIntegrity = it },
        onRootDetect = { state.apkRootDetect = it }, onEmulatorDetect = { state.apkEmulatorDetect = it },
        onHookDetect = { state.apkHookDetect = it }, onScreenshotProtect = { state.apkScreenshotProtect = it },
        onVpnProxyDetect = { state.apkVpnProxyDetect = it }, onCloneAppDetect = { state.apkCloneAppDetect = it },
        onSoSectionEncrypt = { state.apkSoSectionEncrypt = it },
        onMemoryPageProtect = { state.apkMemoryPageProtect = it },
        onDexSoLinkage = { state.apkDexSoLinkage = it },
        onCustomDetectListChange = { state.apkCustomDetectList = it }
    )

    Spacer(Modifier.height(2.dp))

    ExpandableFeatureSwitchRow(
        feature         = apkFeatureSwitches.first { it.key == "signature" },
        checked         = state.apkSignature,
        onCheckedChange = { state.apkSignature = it },
        isExpanded      = state.apkSignature
    ) {
        SignatureSubPanel(
            keystoreUri      = state.apkKeystoreUri,
            alias            = state.apkKeystoreAlias,
            storePwd         = state.apkStorePwd,
            keyPwd           = state.apkKeyPwd,
            showStorePwd     = state.showApkStorePwd,
            showKeyPwd       = state.showApkKeyPwd,
            onPickKeystore   = onPickKeystore,
            onAliasChange    = { state.apkKeystoreAlias = it },
            onStorePwdChange = { state.apkStorePwd = it },
            onKeyPwdChange    = { state.apkKeyPwd = it },
            onToggleStorePwd  = { state.showApkStorePwd = !state.showApkStorePwd },
            onToggleKeyPwd    = { state.showApkKeyPwd = !state.showApkKeyPwd }
        )
    }
}

@Composable
private fun WebViewFeatureSwitches(state: ProjectConfigState, onPickKeystore: () -> Unit, onPickSplashImage: () -> Unit) {
    webviewFeatureSwitches
        .filter { !it.expandable }
        .forEach { feature ->
            key(feature.key) {
                FeatureSwitchRow(
                    feature = feature,
                    checked = state.isWebViewFeatureEnabled(feature.key)
                ) { checked ->
                    state.setWebViewFeatureEnabled(feature.key, checked)
                }
            }
        }

    ShellDisplayOptions(
        statusBarColor = state.wvStatusBarColor,
        onStatusBarColorChange = { state.wvStatusBarColor = it.trim() },
        statusBarAutoAdapt = state.wvStatusBarAutoAdapt,
        onStatusBarAutoAdaptChange = { state.wvStatusBarAutoAdapt = it },
        statusBarColorSource = state.wvStatusBarColorSource,
        onStatusBarColorSourceChange = { state.wvStatusBarColorSource = it },
        splashImagePath = state.splashImagePath,
        onPickSplashImage = onPickSplashImage,
        onClearSplashImage = { state.splashImageUri = null; state.splashImageSnapshot = null; state.splashImagePath = "" }
    )

    ExpandableFeatureSwitchRow(
        feature = webviewFeatureSwitches.first { it.key == "securityPolicy" },
        checked = state.wvHasSecurityPolicyEnabled(),
        onCheckedChange = { state.setWebViewSecurityPolicyEnabled(it) },
        isExpanded = state.wvHasSecurityPolicyEnabled()
    ) {
        ShellSecurityPolicySubPanel(
            disableBackup = state.wvDisableBackup,
            disableWebViewDebugging = state.wvDisableWebViewDebugging,
            disableProtectedFileAccess = state.wvDisableProtectedFileAccess,
            blockViewSource = state.wvBlockViewSource,
            externalLinksInBrowser = state.wvExternalLinksInBrowser,
            noStoreProtectedResponses = state.wvNoStoreProtectedResponses,
            safeBrowsing = state.wvSafeBrowsing,
            blockCleartextNetwork = state.wvBlockCleartextNetwork,
            enforceHttpsForRemote = state.wvEnforceHttpsForRemote,
            blockIntentScheme = state.wvBlockIntentScheme,
            blockExternalDownloads = state.wvBlockExternalDownloads,
            disableGeolocation = state.wvDisableGeolocation,
            blockMixedContent = state.wvBlockMixedContent,
            onDisableBackup = { state.wvDisableBackup = it },
            onDisableWebViewDebugging = { state.wvDisableWebViewDebugging = it },
            onDisableProtectedFileAccess = { state.wvDisableProtectedFileAccess = it },
            onBlockViewSource = { state.wvBlockViewSource = it },
            onExternalLinksInBrowser = { state.wvExternalLinksInBrowser = it },
            onNoStoreProtectedResponses = { state.wvNoStoreProtectedResponses = it },
            onSafeBrowsing = { state.wvSafeBrowsing = it },
            onBlockCleartextNetwork = { state.wvBlockCleartextNetwork = it },
            onEnforceHttpsForRemote = { state.wvEnforceHttpsForRemote = it },
            onBlockIntentScheme = { state.wvBlockIntentScheme = it },
            onBlockExternalDownloads = { state.wvBlockExternalDownloads = it },
            onDisableGeolocation = { state.wvDisableGeolocation = it },
            onBlockMixedContent = { state.wvBlockMixedContent = it }
        )
    }

    HorizontalDivider(
        modifier  = Modifier.padding(vertical = 4.dp),
        thickness = 0.5.dp,
        color     = MaterialTheme.colorScheme.outlineVariant
    )

    ExpandableFeatureSwitchRow(
        feature         = webviewFeatureSwitches.first { it.key == "protection" },
        checked         = state.wvProtection,
        onCheckedChange = { state.wvProtection = it },
        isExpanded      = state.wvProtection,
        enabled = isProtectionSupported(state.selectedProjectType, state.packagingMode, normalizedResourceMode(state.selectedProjectType, state.packagingMode, state.resourceMode))
    ) {
        PackageProtectionSubPanel(
            algoGcm         = state.wvAlgoGcm,
            algoCbcHmac     = state.wvAlgoCbcHmac,
            algoChaCha20    = state.wvAlgoChaCha20,
            keyDerivation   = state.wvKeyDerivation,
            memoryOnly      = state.wvMemoryOnly,
            antiDebug       = state.wvAntiDebug,
            filenameHash    = state.wvFilenameHash,
            junkInjection   = state.wvJunkInjection,
            configObf       = state.wvConfigObf,
            startupPerformanceMode = state.wvStartupPerformanceMode,
            onStartupPerformanceMode = { mode ->
                state.wvStartupPerformanceMode = mode
                if (mode != ShellStartupPerformanceMode.BALANCED) {
                    state.wvRootDetect = false
                    state.wvEmulatorDetect = false
                    state.wvHookDetect = false
                    state.wvVpnProxyDetect = false
                    state.wvCloneAppDetect = false
                }
                if (mode == ShellStartupPerformanceMode.FASTEST) state.wvIntegrityCheck = false
            },
            onAlgoGcm       = { state.wvAlgoGcm = true;  state.wvAlgoCbcHmac = false; state.wvAlgoChaCha20 = false },
            onAlgoCbcHmac   = { state.wvAlgoGcm = false; state.wvAlgoCbcHmac = true;  state.wvAlgoChaCha20 = false },
            onAlgoChaCha20  = { state.wvAlgoGcm = false; state.wvAlgoCbcHmac = false; state.wvAlgoChaCha20 = true  },
            onKeyDerivation = { state.wvKeyDerivation = it },
            onMemory        = { state.wvMemoryOnly = it },
            onAntiDebug     = { state.wvAntiDebug = it },
            onFilenameHash  = { state.wvFilenameHash = it },
            onJunkInjection = { state.wvJunkInjection = it },
            onConfigObf     = { state.wvConfigObf = it },
            sigVerify       = state.wvSigVerify,
            sigNative       = state.wvSigNative,
            sigKeyBinding   = state.wvSigKeyBinding,
            sigAntiHook     = state.wvSigAntiHook,
            antiDebugRuntime = state.wvAntiDebugRt,
            rootDetect      = state.wvRootDetect,
            emulatorDetect  = state.wvEmulatorDetect,
            hookDetect      = state.wvHookDetect,
            onSigVerify     = { state.wvSigVerify = it },
            onSigNative     = { state.wvSigNative = it },
            onSigKeyBinding = { state.wvSigKeyBinding = it },
            onSigAntiHook   = { state.wvSigAntiHook = it },
            onAntiDebugRuntime = { state.wvAntiDebugRt = it },
            onRootDetect    = { state.wvRootDetect = it },
            onEmulatorDetect = { state.wvEmulatorDetect = it },
            onHookDetect    = { state.wvHookDetect = it },
            jsObfuscate     = state.wvJsObfuscate,
            integrityCheck  = state.wvIntegrityCheck,
            screenshotProtect = state.wvScreenshotProtect,
            vpnProxyDetect  = state.wvVpnProxyDetect,
            cloneAppDetect  = state.wvCloneAppDetect,
            onJsObfuscate   = { state.wvJsObfuscate = it },
            onIntegrityCheck = { state.wvIntegrityCheck = it },
            onScreenshotProtect = { state.wvScreenshotProtect = it },
            onVpnProxyDetect = { state.wvVpnProxyDetect = it },
            onCloneAppDetect = { state.wvCloneAppDetect = it },
            soSectionEncrypt = state.wvSoSectionEncrypt,
            memoryPageProtect = state.wvMemoryPageProtect,
            dexSoLinkage    = state.wvDexSoLinkage,
            onSoSectionEncrypt = { state.wvSoSectionEncrypt = it },
            onMemoryPageProtect = { state.wvMemoryPageProtect = it },
            onDexSoLinkage  = { state.wvDexSoLinkage = it }
        )
    }

    RuntimeProtectionSection(
        sigVerify = state.wvSigVerify, sigNative = state.wvSigNative,
        sigKeyBinding = state.wvSigKeyBinding, sigAntiHook = state.wvSigAntiHook,
        sigHwBinding = state.wvSigHwBinding,
        antiDebugRuntime = state.wvAntiDebugRt, envIntegrity = state.wvEnvIntegrity,
        rootDetect = state.wvRootDetect, emulatorDetect = state.wvEmulatorDetect,
        hookDetect = state.wvHookDetect, screenshotProtect = state.wvScreenshotProtect,
        vpnProxyDetect = state.wvVpnProxyDetect, cloneAppDetect = state.wvCloneAppDetect,
        soSectionEncrypt = state.wvSoSectionEncrypt, memoryPageProtect = state.wvMemoryPageProtect,
        dexSoLinkage = state.wvDexSoLinkage, customDetectList = state.wvCustomDetectList,
        onSigVerify = { state.wvSigVerify = it }, onSigNative = { state.wvSigNative = it },
        onSigKeyBinding = { state.wvSigKeyBinding = it }, onSigAntiHook = { state.wvSigAntiHook = it },
        onSigHwBinding = { state.wvSigHwBinding = it },
        onAntiDebugRuntime = { state.wvAntiDebugRt = it }, onEnvIntegrity = { state.wvEnvIntegrity = it },
        onRootDetect = { state.wvRootDetect = it }, onEmulatorDetect = { state.wvEmulatorDetect = it },
        onHookDetect = { state.wvHookDetect = it }, onScreenshotProtect = { state.wvScreenshotProtect = it },
        onVpnProxyDetect = { state.wvVpnProxyDetect = it }, onCloneAppDetect = { state.wvCloneAppDetect = it },
        onSoSectionEncrypt = { state.wvSoSectionEncrypt = it },
        onMemoryPageProtect = { state.wvMemoryPageProtect = it },
        onDexSoLinkage = { state.wvDexSoLinkage = it },
        onCustomDetectListChange = { state.wvCustomDetectList = it }
    )

    Spacer(Modifier.height(2.dp))

    ExpandableFeatureSwitchRow(
        feature         = webviewFeatureSwitches.first { it.key == "signature" },
        checked         = state.wvSignature,
        onCheckedChange = { state.wvSignature = it },
        isExpanded      = state.wvSignature
    ) {
        SignatureSubPanel(
            keystoreUri      = state.wvKeystoreUri,
            alias            = state.wvKeystoreAlias,
            storePwd         = state.wvStorePwd,
            keyPwd           = state.wvKeyPwd,
            showStorePwd     = state.showWvStorePwd,
            showKeyPwd       = state.showWvKeyPwd,
            onPickKeystore   = onPickKeystore,
            onAliasChange    = { state.wvKeystoreAlias = it },
            onStorePwdChange = { state.wvStorePwd = it },
            onKeyPwdChange    = { state.wvKeyPwd = it },
            onToggleStorePwd  = { state.showWvStorePwd = !state.showWvStorePwd },
            onToggleKeyPwd    = { state.showWvKeyPwd = !state.showWvKeyPwd }
        )
    }
}

@Composable
private fun NodeFeatureSwitches(state: ProjectConfigState, onPickKeystore: () -> Unit, onPickSplashImage: () -> Unit) {
    Text(
        "Node 脚本打包 APK 后，请在入口脚本启动 HTTP 服务并提供页面内容；未提供服务时预览会超时。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
    )
    nodeFeatureSwitches
        .filter { !it.expandable }
        .forEach { feature ->
            key(feature.key) {
                FeatureSwitchRow(
                    feature = feature,
                    checked = state.isWebViewFeatureEnabled(feature.key)
                ) { checked -> state.setWebViewFeatureEnabled(feature.key, checked) }
            }
        }

    ShellDisplayOptions(
        statusBarColor = state.wvStatusBarColor,
        onStatusBarColorChange = { state.wvStatusBarColor = it.trim() },
        statusBarAutoAdapt = state.wvStatusBarAutoAdapt,
        onStatusBarAutoAdaptChange = { state.wvStatusBarAutoAdapt = it },
        statusBarColorSource = state.wvStatusBarColorSource,
        onStatusBarColorSourceChange = { state.wvStatusBarColorSource = it },
        splashImagePath = state.splashImagePath,
        onPickSplashImage = onPickSplashImage,
        onClearSplashImage = { state.splashImageUri = null; state.splashImageSnapshot = null; state.splashImagePath = "" }
    )

    ExpandableFeatureSwitchRow(
        feature = nodeFeatureSwitches.first { it.key == "securityPolicy" },
        checked = state.wvHasSecurityPolicyEnabled(),
        onCheckedChange = { state.setWebViewSecurityPolicyEnabled(it) },
        isExpanded = state.wvHasSecurityPolicyEnabled()
    ) {
        ShellSecurityPolicySubPanel(
            disableBackup = state.wvDisableBackup,
            disableWebViewDebugging = state.wvDisableWebViewDebugging,
            disableProtectedFileAccess = state.wvDisableProtectedFileAccess,
            blockViewSource = state.wvBlockViewSource,
            externalLinksInBrowser = state.wvExternalLinksInBrowser,
            noStoreProtectedResponses = state.wvNoStoreProtectedResponses,
            safeBrowsing = state.wvSafeBrowsing,
            blockCleartextNetwork = state.wvBlockCleartextNetwork,
            enforceHttpsForRemote = state.wvEnforceHttpsForRemote,
            blockIntentScheme = state.wvBlockIntentScheme,
            blockExternalDownloads = state.wvBlockExternalDownloads,
            disableGeolocation = state.wvDisableGeolocation,
            blockMixedContent = state.wvBlockMixedContent,
            onDisableBackup = { state.wvDisableBackup = it },
            onDisableWebViewDebugging = { state.wvDisableWebViewDebugging = it },
            onDisableProtectedFileAccess = { state.wvDisableProtectedFileAccess = it },
            onBlockViewSource = { state.wvBlockViewSource = it },
            onExternalLinksInBrowser = { state.wvExternalLinksInBrowser = it },
            onNoStoreProtectedResponses = { state.wvNoStoreProtectedResponses = it },
            onSafeBrowsing = { state.wvSafeBrowsing = it },
            onBlockCleartextNetwork = { state.wvBlockCleartextNetwork = it },
            onEnforceHttpsForRemote = { state.wvEnforceHttpsForRemote = it },
            onBlockIntentScheme = { state.wvBlockIntentScheme = it },
            onBlockExternalDownloads = { state.wvBlockExternalDownloads = it },
            onDisableGeolocation = { state.wvDisableGeolocation = it },
            onBlockMixedContent = { state.wvBlockMixedContent = it }
        )
    }

    ExpandableFeatureSwitchRow(
        feature = nodeFeatureSwitches.first { it.key == "protection" },
        checked = state.wvProtection,
        onCheckedChange = { state.wvProtection = it },
        isExpanded = state.wvProtection,
        enabled = isProtectionSupported(state.selectedProjectType, state.packagingMode, normalizedResourceMode(state.selectedProjectType, state.packagingMode, state.resourceMode))
    ) {
        PackageProtectionSubPanel(
            algoGcm = state.wvAlgoGcm,
            algoCbcHmac = state.wvAlgoCbcHmac,
            algoChaCha20 = state.wvAlgoChaCha20,
            keyDerivation = state.wvKeyDerivation,
            memoryOnly = state.wvMemoryOnly,
            antiDebug = state.wvAntiDebug,
            filenameHash = state.wvFilenameHash,
            junkInjection = state.wvJunkInjection,
            configObf = state.wvConfigObf,
            startupPerformanceMode = state.wvStartupPerformanceMode,
            onStartupPerformanceMode = { state.wvStartupPerformanceMode = it },
            onAlgoGcm = { state.wvAlgoGcm = true; state.wvAlgoCbcHmac = false; state.wvAlgoChaCha20 = false },
            onAlgoCbcHmac = { state.wvAlgoGcm = false; state.wvAlgoCbcHmac = true; state.wvAlgoChaCha20 = false },
            onAlgoChaCha20 = { state.wvAlgoGcm = false; state.wvAlgoCbcHmac = false; state.wvAlgoChaCha20 = true },
            onKeyDerivation = { state.wvKeyDerivation = it },
            onMemory = { state.wvMemoryOnly = it },
            onAntiDebug = { state.wvAntiDebug = it },
            onFilenameHash = { state.wvFilenameHash = it },
            onJunkInjection = { state.wvJunkInjection = it },
            onConfigObf = { state.wvConfigObf = it },
            sigVerify = state.wvSigVerify,
            sigNative = state.wvSigNative,
            sigKeyBinding = state.wvSigKeyBinding,
            sigAntiHook = state.wvSigAntiHook,
            antiDebugRuntime = state.wvAntiDebugRt,
            rootDetect = state.wvRootDetect,
            emulatorDetect = state.wvEmulatorDetect,
            hookDetect = state.wvHookDetect,
            onSigVerify = { state.wvSigVerify = it },
            onSigNative = { state.wvSigNative = it },
            onSigKeyBinding = { state.wvSigKeyBinding = it },
            onSigAntiHook = { state.wvSigAntiHook = it },
            onAntiDebugRuntime = { state.wvAntiDebugRt = it },
            onRootDetect = { state.wvRootDetect = it },
            onEmulatorDetect = { state.wvEmulatorDetect = it },
            onHookDetect = { state.wvHookDetect = it },
            jsObfuscate = state.wvJsObfuscate,
            integrityCheck = state.wvIntegrityCheck,
            screenshotProtect = state.wvScreenshotProtect,
            vpnProxyDetect = state.wvVpnProxyDetect,
            cloneAppDetect = state.wvCloneAppDetect,
            onJsObfuscate = { state.wvJsObfuscate = it },
            onIntegrityCheck = { state.wvIntegrityCheck = it },
            onScreenshotProtect = { state.wvScreenshotProtect = it },
            onVpnProxyDetect = { state.wvVpnProxyDetect = it },
            onCloneAppDetect = { state.wvCloneAppDetect = it },
            soSectionEncrypt = state.wvSoSectionEncrypt,
            memoryPageProtect = state.wvMemoryPageProtect,
            dexSoLinkage    = state.wvDexSoLinkage,
            onSoSectionEncrypt = { state.wvSoSectionEncrypt = it },
            onMemoryPageProtect = { state.wvMemoryPageProtect = it },
            onDexSoLinkage  = { state.wvDexSoLinkage = it }
        )
    }

    RuntimeProtectionSection(
        sigVerify = state.wvSigVerify, sigNative = state.wvSigNative,
        sigKeyBinding = state.wvSigKeyBinding, sigAntiHook = state.wvSigAntiHook,
        sigHwBinding = state.wvSigHwBinding,
        antiDebugRuntime = state.wvAntiDebugRt, envIntegrity = state.wvEnvIntegrity,
        rootDetect = state.wvRootDetect, emulatorDetect = state.wvEmulatorDetect,
        hookDetect = state.wvHookDetect, screenshotProtect = state.wvScreenshotProtect,
        vpnProxyDetect = state.wvVpnProxyDetect, cloneAppDetect = state.wvCloneAppDetect,
        soSectionEncrypt = state.wvSoSectionEncrypt, memoryPageProtect = state.wvMemoryPageProtect,
        dexSoLinkage = state.wvDexSoLinkage, customDetectList = state.wvCustomDetectList,
        onSigVerify = { state.wvSigVerify = it }, onSigNative = { state.wvSigNative = it },
        onSigKeyBinding = { state.wvSigKeyBinding = it }, onSigAntiHook = { state.wvSigAntiHook = it },
        onSigHwBinding = { state.wvSigHwBinding = it },
        onAntiDebugRuntime = { state.wvAntiDebugRt = it }, onEnvIntegrity = { state.wvEnvIntegrity = it },
        onRootDetect = { state.wvRootDetect = it }, onEmulatorDetect = { state.wvEmulatorDetect = it },
        onHookDetect = { state.wvHookDetect = it }, onScreenshotProtect = { state.wvScreenshotProtect = it },
        onVpnProxyDetect = { state.wvVpnProxyDetect = it }, onCloneAppDetect = { state.wvCloneAppDetect = it },
        onSoSectionEncrypt = { state.wvSoSectionEncrypt = it },
        onMemoryPageProtect = { state.wvMemoryPageProtect = it },
        onDexSoLinkage = { state.wvDexSoLinkage = it },
        onCustomDetectListChange = { state.wvCustomDetectList = it }
    )

    Spacer(Modifier.height(2.dp))

    ExpandableFeatureSwitchRow(
        feature = nodeFeatureSwitches.first { it.key == "signature" },
        checked = state.wvSignature,
        onCheckedChange = { state.wvSignature = it },
        isExpanded = state.wvSignature
    ) {
        SignatureSubPanel(
            keystoreUri = state.wvKeystoreUri,
            alias = state.wvKeystoreAlias,
            storePwd = state.wvStorePwd,
            keyPwd = state.wvKeyPwd,
            showStorePwd = state.showWvStorePwd,
            showKeyPwd = state.showWvKeyPwd,
            onPickKeystore = onPickKeystore,
            onAliasChange = { state.wvKeystoreAlias = it },
            onStorePwdChange = { state.wvStorePwd = it },
            onKeyPwdChange = { state.wvKeyPwd = it },
            onToggleStorePwd = { state.showWvStorePwd = !state.showWvStorePwd },
            onToggleKeyPwd = { state.showWvKeyPwd = !state.showWvKeyPwd }
        )
    }
}

@Composable
private fun ShellDisplayOptions(
    statusBarColor: String,
    onStatusBarColorChange: (String) -> Unit,
    statusBarAutoAdapt: Boolean,
    onStatusBarAutoAdaptChange: (Boolean) -> Unit,
    statusBarColorSource: String,
    onStatusBarColorSourceChange: (String) -> Unit,
    splashImagePath: String,
    onPickSplashImage: () -> Unit,
    onClearSplashImage: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 2.dp),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
        Text(
            text = "显示配置",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        OutlinedTextField(
            value = statusBarColor,
            onValueChange = onStatusBarColorChange,
            label = { Text("手动状态栏颜色 / 项目主题色") },
            placeholder = { Text("例如 #2E7D32") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Palette, null) },
            supportingText = { Text("关闭自动适配时作为固定状态栏颜色；选择项目主题色时作为自动取色来源。") },
            shape = RoundedCornerShape(12.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Default.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("自动适配状态栏颜色", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    "开启后按选择的项目/页面属性取色；关闭后固定使用上方颜色。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = statusBarAutoAdapt,
                onCheckedChange = onStatusBarAutoAdaptChange,
                thumbContent = if (statusBarAutoAdapt) {
                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                } else null
            )
        }
        AnimatedVisibility(visible = statusBarAutoAdapt) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "取色来源",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    statusBarColorSourceOptions.chunked(2).forEach { rowOptions ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowOptions.forEach { (value, label) ->
                                OutlinedButton(
                                    onClick = { onStatusBarColorSourceChange(value) },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = if (statusBarColorSource == value) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                                        contentColor = if (statusBarColorSource == value) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        if (statusBarColorSource == value) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    )
                                ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }
                            if (rowOptions.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.Image, null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("启动图", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        splashImagePath.ifBlank { "未选择时使用默认启动页" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(onClick = onPickSplashImage) { Text("选择") }
                if (splashImagePath.isNotBlank()) {
                    TextButton(onClick = onClearSplashImage) { Text("清除") }
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════════
//  存储位置区（读品牌色）
// ════════════════════════════════════════════════════════════
@Composable
private fun StorageLocationSection(homeDirectory: String) {
    val brandColor = LocalBrandColor.current
    SectionHeader(icon = Icons.Default.FolderOpen, title = "存储位置")
    ElevatedCard(
        modifier  = Modifier.fillMaxWidth(),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 1.dp),
        shape     = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier          = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape    = RoundedCornerShape(10.dp),
                color    = brandColor.copy(alpha = 0.12f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.FolderOpen, null, modifier = Modifier.size(20.dp), tint = brandColor)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("项目保存至", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Text(homeDirectory, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
            }
        }
    }
}

// ════════════════════════════════════════════════════════════
//  ★ 悬浮胶囊按钮
//  固定几何尺寸，仅对按钮内容做一次有意义的状态过渡。
// ════════════════════════════════════════════════════════════
@Composable
private fun FloatingCreateButton(
    modifier: Modifier,
    scope: CoroutineScope,
    state: ProjectConfigState,
    nameIndex: ProjectNameIndex,
    homeDirectory: String,
    onProjectCreated: (ProjectInfo, onProjectCreationFailed: () -> Unit) -> Unit
) {
    val context = LocalContext.current
    Box(
        modifier        = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        val buttonColor = if (state.isFormValid) state.selectedProjectType.brandColor
            else MaterialTheme.colorScheme.surfaceVariant
        val textColor = if (state.isFormValid) Color.White
            else MaterialTheme.colorScheme.onSurfaceVariant

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
            color           = buttonColor,
            shadowElevation = if (state.isFormValid) 8.dp else 2.dp,
            shape           = RoundedCornerShape(50),
            onClick         = {
                if (!state.isFormValid || state.isCreating) return@Surface
                    state.isCreating = true
                    val typeSnapshot = state.selectedProjectType
                    val appNameSnapshot = state.appName
                    val packageNameSnapshot = state.packageName
                    val versionNameSnapshot = state.versionName
                    val versionCodeSnapshot = state.versionCode
                    val iconSnapshot = state.projectIconUri
                    val iconBytesSnapshot = state.projectIconSnapshot
                    val splashBytesSnapshot = state.splashImageSnapshot
                    val splashImagePathSnapshot = state.splashImagePath
                    val selectedPermissionsSnapshot = state.selectedPermissions.toList()
                    val apkCrashReportSnapshot = state.apkCrashReport
                    val wvCrashReportSnapshot = state.wvCrashReport
                    val websiteUrlSnapshot = state.websiteUrl
                    val packagingModeSnapshot = state.packagingMode
                    val resourceModeSnapshot = normalizedResourceMode(typeSnapshot, packagingModeSnapshot, state.resourceMode)
                    if (state.resourceMode != resourceModeSnapshot) state.resourceMode = resourceModeSnapshot
                    val apkConfigSnapshot = if (typeSnapshot != ProjectType.NODEJS) buildApkConfig(state, typeSnapshot) else null
                    val webViewConfigSnapshot = if (typeSnapshot == ProjectType.NODEJS) buildWebViewConfig(state) else null
                    val lastAutoAppNameSnapshot = state.lastAutoAppName
                    val lastAutoPackageNameSnapshot = state.lastAutoPackageName

                    scope.launch {
                        try {
                            // 名称冲突检查和配置对象组装不读取 UI，放到后台调度器，
                            // 让创建页主线程只负责反馈进度和结果。
                            val info = withContext(Dispatchers.Default) {
                                val (resolvedAppName, resolvedPackageName) = resolveCreateNames(
                                    selectedProjectType  = typeSnapshot,
                                    appName              = appNameSnapshot,
                                    packageName          = packageNameSnapshot,
                                    lastAutoAppName      = lastAutoAppNameSnapshot,
                                    lastAutoPackageName   = lastAutoPackageNameSnapshot,
                                    homeDirectory        = homeDirectory,
                                    nameIndex            = nameIndex
                                )

                                buildProjectInfo(
                                    appName       = resolvedAppName,
                                    packageName   = resolvedPackageName,
                                    versionName   = versionNameSnapshot,
                                    versionCode   = versionCodeSnapshot.toIntOrNull() ?: 1,
                                    projectType   = typeSnapshot,
                                    iconUri       = iconSnapshot,
                                    iconSnapshot  = iconBytesSnapshot,
                                    splashImagePath = splashImagePathSnapshot,
                                    splashSnapshot = splashBytesSnapshot,
                                    homeDirectory = homeDirectory,
                                    websiteUrl    = websiteUrlSnapshot,
                                    packagingMode = packagingModeSnapshot,
                                    selectedPermissions = if (typeSnapshot == ProjectType.WEB) emptyList() else selectedPermissionsSnapshot,
                                    apkCrashReport = apkCrashReportSnapshot,
                                    webViewCrashReport = wvCrashReportSnapshot,
                                    apkConfig     = apkConfigSnapshot,
                                    webViewConfig = webViewConfigSnapshot
                                )
                            }
                            onProjectCreated(info) { state.isCreating = false }
                        } catch (error: Exception) {
                            state.isCreating = false
                            Toast.makeText(context, "创建准备失败：${error.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                },
        ) {
            Box(modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
                // stateKey 仅由 isFormValid + type 决定
                val stateKey = when {
                    state.isCreating -> "creating"
                    state.isFormValid -> state.selectedProjectType.name
                    else -> "invalid"
                }
                AnimatedContent(
                    targetState  = stateKey,
                    transitionSpec = { VdsMotion.fadeContent },
                    label = "button_content_anim"
                ) { key ->
                    Row(
                        verticalAlignment     = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when {
                            key == "creating" -> {
                                com.zfsn.visiodroidstudio.ui.expressive.ExpressiveLoadingIndicator(
                                    modifier = Modifier.size(22.dp),
                                    contained = false,
                                    color = textColor
                                )
                                Text("正在创建项目", color = textColor, fontWeight = FontWeight.Bold)
                            }
                            key == "invalid" -> {
                                Icon(Icons.Default.EditNote, null, tint = textColor, modifier = Modifier.size(20.dp))
                                Text("请完善项目信息", color = textColor, fontWeight = FontWeight.Medium)
                            }
                            key == ProjectType.WEB.name -> {
                                Icon(Icons.Default.RocketLaunch, null, tint = textColor, modifier = Modifier.size(20.dp))
                                Text("一键创建 Web 项目", color = textColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            }
                            key == ProjectType.APK.name -> {
                                Icon(Icons.Default.RocketLaunch, null, tint = textColor, modifier = Modifier.size(20.dp))
                                Text("一键创建 APK 项目", color = textColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            }
                            key == ProjectType.PHP.name -> {
                                Icon(Icons.Default.RocketLaunch, null, tint = textColor, modifier = Modifier.size(20.dp))
                                Text("一键创建 PHP 项目", color = textColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            }
                            key == ProjectType.NODEJS.name -> {
                                Icon(Icons.Default.RocketLaunch, null, tint = textColor, modifier = Modifier.size(20.dp))
                                Text("一键创建 Node.js 项目", color = textColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ════════════════════════════════════════════════════════════
//  导入底部弹出（读品牌色）
// ════════════════════════════════════════════════════════════
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportBottomSheet(
    onDismiss: () -> Unit,
    onImportFolder: () -> Unit,
    onImportZip: () -> Unit
) {
    val brandColor = LocalBrandColor.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor   = MaterialTheme.colorScheme.surface,
        shape            = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("导入项目", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("选择导入来源", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ImportOptionCard(
                icon     = Icons.Default.FolderOpen,
                iconBg   = brandColor.copy(alpha = 0.15f),
                iconTint = brandColor,
                title    = "导入文件夹",
                subtitle = "从本地文件夹导入项目目录",
                onClick  = onImportFolder
            )
            ImportOptionCard(
                icon     = Icons.Default.FolderZip,
                iconBg   = MaterialTheme.colorScheme.secondaryContainer,
                iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                title    = "导入压缩包",
                subtitle = "从 ZIP 压缩包中解压并导入项目",
                onClick  = onImportZip
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .padding(12.dp, 10.dp),
                verticalAlignment     = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Default.Info, null,
                    modifier = Modifier.size(14.dp).padding(top = 1.dp),
                    tint     = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
                Text(
                    "若导入的项目不含配置文件，将自动生成 Web 类型默认配置",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                )
            }
        }
    }
}

// ════════════════════════════════════════════════════════════
//  导入选项卡
// ════════════════════════════════════════════════════════════
@Composable
private fun ImportOptionCard(
    icon: ImageVector, iconBg: Color, iconTint: Color,
    title: String, subtitle: String, onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape    = RoundedCornerShape(16.dp),
        color    = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        onClick  = onClick
    ) {
        Row(
            modifier              = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(shape = RoundedCornerShape(12.dp), color = iconBg, modifier = Modifier.size(46.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title,    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
        }
    }
}

// ════════════════════════════════════════════════════════════
//  分组标题（使用 Material primaryColor，不读品牌色）
// ════════════════════════════════════════════════════════════
@Composable
private fun SectionHeader(icon: ImageVector, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier          = Modifier.padding(horizontal = 2.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(text = title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    }
}

// ════════════════════════════════════════════════════════════
//  项目类型卡片（读品牌色 via LocalBrandColor，无参数传递）
// ════════════════════════════════════════════════════════════
@Composable
private fun ProjectTypeCardIcon(
    card: ProjectTypeCard,
    tint: Color,
    modifier: Modifier = Modifier
) {
    if (card.type == ProjectType.APK) {
        Icon(
            imageVector = card.icon,
            contentDescription = card.shortName,
            tint = tint,
            modifier = modifier
        )
    } else {
        ProjectTypeResourceIcon(
            type = card.type,
            tint = tint,
            modifier = modifier,
            contentDescription = card.shortName
        )
    }
}

@Composable
private fun ProjectTypeCardItem(
    card: ProjectTypeCard,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val brandColor   = LocalBrandColor.current
    val bgAlpha      by animateFloatAsState(targetValue = if (isSelected) 0.95f else 0.15f, animationSpec = tween(300), label = "card_bg_alpha")
    val scale        by animateFloatAsState(targetValue = if (isSelected) 1.04f else 1f, animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioMediumBouncy), label = "card_scale")
    val contentColor = if (isSelected) brandColor else Color.White.copy(alpha = 0.85f)

    Surface(
        modifier = modifier.scale(scale).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
        shape    = RoundedCornerShape(14.dp),
        color    = Color.White.copy(alpha = bgAlpha)
    ) {
        Column(
            modifier            = Modifier.padding(vertical = 12.dp, horizontal = 8.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ProjectTypeCardIcon(
                card = card,
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text       = card.shortName,
                style      = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                color      = contentColor
            )
        }
    }
}

// ════════════════════════════════════════════════════════════
//  普通功能开关行（直接读 LocalBrandColor，无 brandColor 参数）
// ════════════════════════════════════════════════════════════
@Composable
private fun FeatureSwitchRow(
    feature: FeatureSwitch,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val brandColor = LocalBrandColor.current
    val bgAlpha by animateFloatAsState(targetValue = if (checked) 1f else 0f, animationSpec = tween(200), label = "switch_row_bg")
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier  = Modifier.fillMaxWidth(),
        shape     = RoundedCornerShape(10.dp),
        color     = brandColor.copy(alpha = 0.08f * bgAlpha),
        onClick   = { onCheckedChange(!checked) },
        interactionSource = interactionSource
    ) {
        Row(
            modifier          = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape    = RoundedCornerShape(8.dp),
                color    = if (checked) brandColor.copy(alpha = 0.18f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.08f),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector     = feature.icon,
                        contentDescription = null,
                        modifier        = Modifier.size(18.dp),
                        tint            = if (checked) brandColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = feature.title, style = MaterialTheme.typography.bodyMedium, fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal, color = MaterialTheme.colorScheme.onSurface)
                Text(text = feature.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            ExpressiveSwitch(
                checked         = checked,
                onCheckedChange = onCheckedChange,
                checkedColor    = brandColor,
            )
        }
    }
}

// ════════════════════════════════════════════════════════════
//  可展开功能开关行（直接读 LocalBrandColor）
// ════════════════════════════════════════════════════════════
@Composable
private fun ExpandableFeatureSwitchRow(
    feature: FeatureSwitch,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    isExpanded: Boolean,
    enabled: Boolean = true,
    expandedContent: @Composable ColumnScope.() -> Unit
) {
    val brandColor      = LocalBrandColor.current
    val chevronRotation by animateFloatAsState(
        targetValue   = if (isExpanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioNoBouncy),
        label         = "chevron_rotation"
    )
    val bgAlpha by animateFloatAsState(targetValue = if (checked) 1f else 0f, animationSpec = tween(200), label = "expandable_row_bg")

    Column(modifier = Modifier.alpha(if (enabled) 1f else 0.45f)) {
        val interactionSource = remember { MutableInteractionSource() }
        Surface(
            modifier  = Modifier.fillMaxWidth(),
            shape     = RoundedCornerShape(if (isExpanded) 12.dp else 10.dp),
            color     = brandColor.copy(alpha = 0.08f * bgAlpha),
            onClick   = { if (enabled) onCheckedChange(!checked) },
            interactionSource = interactionSource
        ) {
            Row(
                modifier          = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape    = RoundedCornerShape(8.dp),
                    color    = if (checked) brandColor.copy(alpha = 0.18f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.08f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(imageVector = feature.icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = if (checked) brandColor else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = feature.title, style = MaterialTheme.typography.bodyMedium, fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal, color = MaterialTheme.colorScheme.onSurface)
                    Text(text = feature.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                if (checked) {
                    Icon(
                        imageVector     = Icons.Default.KeyboardArrowDown,
                        contentDescription = if (isExpanded) "收起" else "展开",
                        modifier        = Modifier.size(20.dp).rotate(chevronRotation),
                        tint            = brandColor
                    )
                    Spacer(Modifier.width(4.dp))
                }
                ExpressiveSwitch(
                    checked         = checked,
                    onCheckedChange = { if (enabled) onCheckedChange(it) },
                    checkedColor    = brandColor,
                )
            }
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter   = VdsMotion.fadeEnter,
            exit    = VdsMotion.fadeExit
        ) {
            Surface(
                modifier       = Modifier.fillMaxWidth().padding(top = 2.dp),
                shape          = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp),
                color          = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier            = Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content             = expandedContent
                )
            }
        }
    }
}

// ════════════════════════════════════════════════════════════
//  打包保护子面板
//  - AES-GCM 固定启用
//  - PBKDF2、内存直读、完整性清单按需启用
// ════════════════════════════════════════════════════════════
@Composable
private fun PackageProtectionSubPanel(
    algoGcm: Boolean, algoCbcHmac: Boolean, algoChaCha20: Boolean,
    keyDerivation: Boolean, memoryOnly: Boolean, antiDebug: Boolean,
    filenameHash: Boolean, junkInjection: Boolean, configObf: Boolean,
    startupPerformanceMode: ShellStartupPerformanceMode,
    onStartupPerformanceMode: (ShellStartupPerformanceMode) -> Unit,
    sigVerify: Boolean, rootDetect: Boolean, emulatorDetect: Boolean, hookDetect: Boolean,
    sigNative: Boolean = true, sigKeyBinding: Boolean = true,
    sigAntiHook: Boolean = true, antiDebugRuntime: Boolean = true,
    jsObfuscate: Boolean, integrityCheck: Boolean, screenshotProtect: Boolean,
    vpnProxyDetect: Boolean, cloneAppDetect: Boolean,
    soSectionEncrypt: Boolean = false,
    memoryPageProtect: Boolean = false,
    dexSoLinkage: Boolean = false,
    customDetectList: String = "",
    onCustomDetectListChange: (String) -> Unit = {},
    onAlgoGcm: () -> Unit, onAlgoCbcHmac: () -> Unit, onAlgoChaCha20: () -> Unit,
    onKeyDerivation: (Boolean) -> Unit, onMemory: (Boolean) -> Unit,
    onAntiDebug: (Boolean) -> Unit, onFilenameHash: (Boolean) -> Unit,
    onJunkInjection: (Boolean) -> Unit, onConfigObf: (Boolean) -> Unit,
    onSigVerify: (Boolean) -> Unit, onRootDetect: (Boolean) -> Unit,
    onSigNative: (Boolean) -> Unit = {}, onSigKeyBinding: (Boolean) -> Unit = {},
    onSigAntiHook: (Boolean) -> Unit = {}, onAntiDebugRuntime: (Boolean) -> Unit = {},
    onEmulatorDetect: (Boolean) -> Unit, onHookDetect: (Boolean) -> Unit,
    onJsObfuscate: (Boolean) -> Unit, onIntegrityCheck: (Boolean) -> Unit,
    onScreenshotProtect: (Boolean) -> Unit, onVpnProxyDetect: (Boolean) -> Unit,
    onCloneAppDetect: (Boolean) -> Unit,
    onSoSectionEncrypt: (Boolean) -> Unit = {},
    onMemoryPageProtect: (Boolean) -> Unit = {},
    onDexSoLinkage: (Boolean) -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.70f)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "保护项会在构建时真实写入并执行",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = "AES-GCM 加密资源与配置，PBKDF2 动态派生密钥。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                lineHeight = 18.sp
            )
        }
    }

    Spacer(Modifier.height(8.dp))
    Text(
        text       = "启动性能模式",
        style      = MaterialTheme.typography.labelMedium,
        color      = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold
    )
    ShellStartupPerformanceMode.entries.forEach { mode ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onStartupPerformanceMode(mode) }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = startupPerformanceMode == mode, onClick = { onStartupPerformanceMode(mode) })
            Column(Modifier.weight(1f)) {
                Text(mode.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text(mode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    Spacer(Modifier.height(8.dp))
    Text(
        text       = "保护项",
        style      = MaterialTheme.typography.labelMedium,
        color      = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold
    )
    Spacer(Modifier.height(4.dp))

    ProtectionFixedOption("AES-256-GCM 认证加密", "固定启用，保护 APK 内 HTML、CSS、JS、PHP、JSON 与配置文件")
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CheckboxSubOption("PBKDF2 动态密钥",   keyDerivation, onKeyDerivation, Modifier.weight(1f))
        CheckboxSubOption("内存直读不落地",     memoryOnly,    onMemory,        Modifier.weight(1f))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CheckboxSubOption("资源完整性校验",     integrityCheck, onIntegrityCheck, Modifier.weight(1f))
        CheckboxSubOption("文件名混淆",         filenameHash, onFilenameHash, Modifier.weight(1f))
    }


}

@Composable
private fun RuntimeProtectionSection(
    sigVerify: Boolean, sigNative: Boolean, sigKeyBinding: Boolean, sigAntiHook: Boolean,
    sigHwBinding: Boolean, antiDebugRuntime: Boolean, envIntegrity: Boolean,
    rootDetect: Boolean, emulatorDetect: Boolean, hookDetect: Boolean,
    screenshotProtect: Boolean, vpnProxyDetect: Boolean, cloneAppDetect: Boolean,
    soSectionEncrypt: Boolean = false, memoryPageProtect: Boolean = false,
    dexSoLinkage: Boolean = false,
    customDetectList: String = "",
    onSigVerify: (Boolean) -> Unit, onSigNative: (Boolean) -> Unit,
    onSigKeyBinding: (Boolean) -> Unit, onSigAntiHook: (Boolean) -> Unit,
    onSigHwBinding: (Boolean) -> Unit = {},
    onAntiDebugRuntime: (Boolean) -> Unit, onEnvIntegrity: (Boolean) -> Unit,
    onRootDetect: (Boolean) -> Unit, onEmulatorDetect: (Boolean) -> Unit,
    onHookDetect: (Boolean) -> Unit, onScreenshotProtect: (Boolean) -> Unit,
    onVpnProxyDetect: (Boolean) -> Unit, onCloneAppDetect: (Boolean) -> Unit,
    onSoSectionEncrypt: (Boolean) -> Unit = {},
    onMemoryPageProtect: (Boolean) -> Unit = {},
    onDexSoLinkage: (Boolean) -> Unit = {},
    onCustomDetectListChange: (String) -> Unit = {}
) {
    var expanded by remember { mutableStateOf(true) }
    val selected = listOf(sigVerify, antiDebugRuntime, envIntegrity, rootDetect, emulatorDetect,
        hookDetect, screenshotProtect, vpnProxyDetect, cloneAppDetect, sigHwBinding).count { it }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("运行时保护", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                Text("$selected 项", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(
                    if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null, modifier = Modifier.size(18.dp)
                )
            }
            Text(
                "签名：基础比对 / Native 解析 / 密钥绑定 / 反 Hook；环境：Root、模拟器、Hook、调试、完整性。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (expanded) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CheckboxSubOption("基础签名校验", sigVerify, onSigVerify, Modifier.weight(1f),
                        help = "多来源交叉校验：旧/新签名 API、签名历史、APK 归档直接解析全部比对；同时检测 PackageManager 动态代理与 Application 替换，并在 Application 构造期（早于 attachBaseContext）先校验一次。")
                    CheckboxSubOption("Native 证书解析", sigNative, onSigNative, Modifier.weight(1f),
                        help = "由 native 层重算 APK 内容摘要并用证书公钥验证 v2/v3 签名，不经过 PackageManager；可拦截改包、签名块嫁接与重签名，即使 Java 层全部被 hook 仍生效。")
                }
                if (sigVerify) {
                    Row(Modifier.fillMaxWidth().padding(start = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CheckboxSubOption("密钥绑定证书", sigKeyBinding, onSigKeyBinding, Modifier.weight(1f),
                            help = "资源解密密钥由实际证书指纹经 HKDF 派生；APK 被重签或证书被替换后密钥不匹配，解密直接失败。")
                        CheckboxSubOption("JNI/反 Hook", sigAntiHook, onSigAntiHook, Modifier.weight(1f),
                            help = "校验 JNI 调用方必须位于真实 libart 映射，并检测 open/openat 等 libc 符号是否被 hook 框架劫持。")
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CheckboxSubOption("硬件认证绑包", sigHwBinding, onSigHwBinding, Modifier.weight(1f),
                            help = "用 KeyStore 硬件密钥（TEE/StrongBox）的认证证书核对安装包签名摘要，改包或重签后认证链与摘要不再匹配。")
                        Spacer(Modifier.weight(1f))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CheckboxSubOption("反调试检测", antiDebugRuntime, onAntiDebugRuntime, Modifier.weight(1f),
                        help = "检测 TracerPid、调试端口与 ptrace 状态，并校验自身可执行段 CRC，命中后终止进程。")
                    CheckboxSubOption("环境完整性", envIntegrity, onEnvIntegrity, Modifier.weight(1f),
                        help = "检查 Bootloader 锁状态、SELinux 强制模式、内核版本一致性、qemu/frida/magisk 落点等低误报特征。")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CheckboxSubOption("Root 检测", rootDetect, onRootDetect, Modifier.weight(1f),
                        help = "扫描 su 二进制、magisk 目录与常见 root 路径，命中后给出提示。")
                    CheckboxSubOption("模拟器检测", emulatorDetect, onEmulatorDetect, Modifier.weight(1f),
                        help = "通过 qemu 管道、硬件特征与传感器数量等判据识别模拟器环境。")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CheckboxSubOption("Hook 框架", hookDetect, onHookDetect, Modifier.weight(1f),
                        help = "扫描 Xposed/LSPosed/Frida/Substrate 等框架的包名、进程与特征文件。")
                    CheckboxSubOption("截屏录屏防护", screenshotProtect, onScreenshotProtect, Modifier.weight(1f),
                        help = "为窗口设置 FLAG_SECURE，阻止系统截屏与录屏。")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CheckboxSubOption("VPN/代理", vpnProxyDetect, onVpnProxyDetect, Modifier.weight(1f),
                        help = "检测系统代理设置与 tun 网卡，发现代理链路时给出提示。")
                    CheckboxSubOption("多开/克隆", cloneAppDetect, onCloneAppDetect, Modifier.weight(1f),
                        help = "校验应用数据目录与进程名，识别多开分身或克隆环境。")
                }
                Text("进阶加固（需原生模块）", style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CheckboxSubOption("SO 代码段加密", soSectionEncrypt, onSoSectionEncrypt, Modifier.weight(1f),
                        help = "加密 .text 段并在运行时按页解密，静态反编译无法看到原始指令。")
                    CheckboxSubOption("内存页保护", memoryPageProtect, onMemoryPageProtect, Modifier.weight(1f),
                        help = "解密后的代码页设置为只读可执行，阻止内存 dump 与二次写入。")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CheckboxSubOption("Dex-SO 联动", dexSoLinkage, onDexSoLinkage, Modifier.weight(1f),
                        help = "Dex 与 SO 加载相互校验，单独替换其中一方会导致启动失败。")
                    Spacer(Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = customDetectList,
                    onValueChange = onCustomDetectListChange,
                    label = { Text("自定义检测包名/特征") },
                    placeholder = { Text("com.example.hook, frida-agent, libinject.so") },
                    supportingText = { Text("逗号分隔；Root/Hook 检测命中时提示具体项") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ShellSecurityPolicySubPanel(
    disableBackup: Boolean, disableWebViewDebugging: Boolean, disableProtectedFileAccess: Boolean,
    blockViewSource: Boolean, externalLinksInBrowser: Boolean, noStoreProtectedResponses: Boolean,
    safeBrowsing: Boolean, blockCleartextNetwork: Boolean, enforceHttpsForRemote: Boolean,
    blockIntentScheme: Boolean, blockExternalDownloads: Boolean, disableGeolocation: Boolean,
    blockMixedContent: Boolean,
    onDisableBackup: (Boolean) -> Unit, onDisableWebViewDebugging: (Boolean) -> Unit,
    onDisableProtectedFileAccess: (Boolean) -> Unit, onBlockViewSource: (Boolean) -> Unit,
    onExternalLinksInBrowser: (Boolean) -> Unit, onNoStoreProtectedResponses: (Boolean) -> Unit,
    onSafeBrowsing: (Boolean) -> Unit, onBlockCleartextNetwork: (Boolean) -> Unit,
    onEnforceHttpsForRemote: (Boolean) -> Unit, onBlockIntentScheme: (Boolean) -> Unit,
    onBlockExternalDownloads: (Boolean) -> Unit, onDisableGeolocation: (Boolean) -> Unit,
    onBlockMixedContent: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.70f)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "壳安全策略会写入生成应用",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = "推荐保持开启；如项目依赖文件访问、内嵌外链、内置下载弹窗或调试，可按需关闭对应项。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                lineHeight = 18.sp
            )
        }
    }

    Spacer(Modifier.height(10.dp))
    Text(
        text = "WebView / 壳安全策略",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = FontWeight.SemiBold
    )
    Text(
        text = "推荐开启；如项目依赖文件访问、内嵌外链、内置下载弹窗或调试，可按需关闭对应项。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 4.dp)
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CheckboxSubOption("关闭备份导出", disableBackup, onDisableBackup, Modifier.weight(1f))
        CheckboxSubOption("关闭 WebView 调试", disableWebViewDebugging, onDisableWebViewDebugging, Modifier.weight(1f))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CheckboxSubOption("保护模式禁文件访问", disableProtectedFileAccess, onDisableProtectedFileAccess, Modifier.weight(1f))
        CheckboxSubOption("拦截 view-source", blockViewSource, onBlockViewSource, Modifier.weight(1f))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CheckboxSubOption("外链系统浏览器", externalLinksInBrowser, onExternalLinksInBrowser, Modifier.weight(1f))
        CheckboxSubOption("保护资源禁缓存", noStoreProtectedResponses, onNoStoreProtectedResponses, Modifier.weight(1f))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CheckboxSubOption("启用 Safe Browsing", safeBrowsing, onSafeBrowsing, Modifier.weight(1f))
        CheckboxSubOption("阻止明文网络", blockCleartextNetwork, onBlockCleartextNetwork, Modifier.weight(1f))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CheckboxSubOption("远程链接强制 HTTPS", enforceHttpsForRemote, onEnforceHttpsForRemote, Modifier.weight(1f))
        CheckboxSubOption("阻止 intent scheme", blockIntentScheme, onBlockIntentScheme, Modifier.weight(1f))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CheckboxSubOption("阻止外部下载", blockExternalDownloads, onBlockExternalDownloads, Modifier.weight(1f))
        CheckboxSubOption("禁用地理定位", disableGeolocation, onDisableGeolocation, Modifier.weight(1f))
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CheckboxSubOption("阻止混合内容", blockMixedContent, onBlockMixedContent, Modifier.weight(1f))
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun ProtectionFixedOption(title: String, description: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ════════════════════════════════════════════════════════════
//  签名子面板
// ════════════════════════════════════════════════════════════
@Composable
private fun SignatureSubPanel(
    keystoreUri: Uri?, alias: String, storePwd: String, keyPwd: String,
    showStorePwd: Boolean, showKeyPwd: Boolean,
    onPickKeystore: () -> Unit, onAliasChange: (String) -> Unit,
    onStorePwdChange: (String) -> Unit, onKeyPwdChange: (String) -> Unit,
    onToggleStorePwd: () -> Unit, onToggleKeyPwd: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Keystore 签名配置",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )

        // Keystore 文件选择按钮
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = if (keystoreUri != null)
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        ) {
            Row(
                modifier = Modifier
                    .clickable(onClick = onPickKeystore)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    if (keystoreUri != null) Icons.Default.CheckCircle else Icons.Default.Folder,
                    null,
                    modifier = Modifier.size(18.dp),
                    tint = if (keystoreUri != null) MaterialTheme.colorScheme.primary
                           else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    if (keystoreUri != null) "已选择 Keystore ✓" else "选择 Keystore 文件",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (keystoreUri != null) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (keystoreUri != null) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Default.ChevronRight, null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        }

        OutlinedTextField(
            value         = alias,
            onValueChange = onAliasChange,
            label         = { Text("别名", style = MaterialTheme.typography.bodySmall) },
            leadingIcon   = { Icon(Icons.Default.Badge, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            modifier      = Modifier.fillMaxWidth(),
            singleLine    = true,
            shape         = RoundedCornerShape(12.dp)
        )
        OutlinedTextField(
            value                  = storePwd,
            onValueChange          = onStorePwdChange,
            label                  = { Text("密钥库密码", style = MaterialTheme.typography.bodySmall) },
            leadingIcon            = { Icon(Icons.Default.Lock, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            modifier               = Modifier.fillMaxWidth(),
            singleLine             = true,
            visualTransformation   = if (showStorePwd) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon           = {
                IconButton(onClick = onToggleStorePwd) {
                    Icon(if (showStorePwd) Icons.Default.Visibility else Icons.Default.VisibilityOff, null, modifier = Modifier.size(18.dp))
                }
            },
            shape = RoundedCornerShape(12.dp)
        )
        OutlinedTextField(
            value                  = keyPwd,
            onValueChange          = onKeyPwdChange,
            label                  = { Text("密钥密码", style = MaterialTheme.typography.bodySmall) },
            leadingIcon            = { Icon(Icons.Default.Lock, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            modifier               = Modifier.fillMaxWidth(),
            singleLine             = true,
            visualTransformation   = if (showKeyPwd) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon           = {
                IconButton(onClick = onToggleKeyPwd) {
                    Icon(if (showKeyPwd) Icons.Default.Visibility else Icons.Default.VisibilityOff, null, modifier = Modifier.size(18.dp))
                }
            },
            shape = RoundedCornerShape(12.dp)
        )
    }
}

// ════════════════════════════════════════════════════════════
//  复选框子选项
// ════════════════════════════════════════════════════════════
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CheckboxSubOption(
    label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier, help: String? = null
) {
    var showHelp by remember { mutableStateOf(false) }
    Surface(
        modifier  = modifier
            .heightIn(min = 40.dp)
            .then(
                if (help != null) Modifier.combinedClickable(
                    onClick = { onCheckedChange(!checked) },
                    onLongClick = { showHelp = true }
                ) else Modifier.clickable { onCheckedChange(!checked) }
            ),
        shape     = RoundedCornerShape(8.dp),
        color     = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
    ) {
        Row(
            modifier          = Modifier
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                lineHeight = 15.sp,
                modifier = Modifier.weight(1f),
                color = if (checked) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (help != null) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = "查看说明",
                    modifier = Modifier
                        .size(14.dp)
                        .clickable { showHelp = true },
                    tint = if (checked) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                           else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
    if (showHelp && help != null) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            confirmButton = {
                TextButton(onClick = { showHelp = false }) { Text("知道了") }
            },
            title = { Text(label) },
            text = { Text(help, lineHeight = 20.sp) }
        )
    }
}

// ════════════════════════════════════════════════════════════
//  导入项目：文件夹
// ════════════════════════════════════════════════════════════
private suspend fun importProjectFolder(
    context: Context, folderUri: Uri, homeDirectory: String
): ProjectImportResult = withContext(Dispatchers.IO) {
    var workspace: ProjectPublicationWorkspace? = null
    try {
        val homeDir    = File(homeDirectory).also { if (!it.exists()) it.mkdirs() }
        val sourceDoc  = DocumentFile.fromTreeUri(context, folderUri)
            ?: return@withContext ProjectImportResult(false, null, "导入失败：无法读取所选文件夹")
        val folderName = sourceDoc.name ?: "ImportedProject"
        var projectName = folderName; var counter = 1
        while (File(homeDir, projectName).exists()) { projectName = "$folderName($counter)"; counter++ }
        workspace = ProjectPublicationCoordinator.createWorkspace(homeDir, projectName)
        val copyResult = copyDocumentFolder(context, sourceDoc, workspace.stagingDirectory, workspace.stagingDirectory)
        check(copyResult.success) { copyResult.message }
        ensureProjectConfig(workspace.stagingDirectory, projectName)
        val publication = ProjectPublicationCoordinator.publish(workspace)
        check(publication.success) { publication.message }
        ProjectImportResult(true, workspace.finalDirectory.absolutePath, "导入成功：$projectName")
    } catch (e: Exception) {
        workspace?.let { ProjectPublicationCoordinator.markFailed(it, e.message.orEmpty()) }
        ProjectImportResult(false, null, "导入失败：${e.message}")
    }
}

// ════════════════════════════════════════════════════════════
//  导入项目：ZIP 压缩包
// ════════════════════════════════════════════════════════════
private suspend fun importProjectZip(
    context: Context, zipUri: Uri, homeDirectory: String
): ProjectImportResult = withContext(Dispatchers.IO) {
    var workspace: ProjectPublicationWorkspace? = null
    try {
        val homeDir = File(homeDirectory).also { if (!it.exists()) it.mkdirs() }
        var zipName = "ImportedProject"
        context.contentResolver.query(zipUri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst())
                zipName = cursor.getString(0).removeSuffix(".zip").removeSuffix(".ZIP").ifBlank { "ImportedProject" }
        }
        var projectName = zipName; var counter = 1
        while (File(homeDir, projectName).exists()) { projectName = "$zipName($counter)"; counter++ }
        val inputStream = context.contentResolver.openInputStream(zipUri)
            ?: return@withContext ProjectImportResult(false, null, "导入失败：无法读取压缩包")
        inputStream.use { archiveInput ->
            workspace = ProjectPublicationCoordinator.createWorkspace(homeDir, projectName)
            val activeWorkspace = requireNotNull(workspace)
            val projectDir = activeWorkspace.stagingDirectory
             val extraction = ProjectZipExtractor.extract(
                 archiveInput,
                 projectDir,
                 ZipImportLimits(MAX_ZIP_ENTRY_BYTES, MAX_ZIP_TOTAL_BYTES, MAX_ZIP_ENTRIES, MAX_ZIP_DEPTH)
             )
             check(extraction.success) { extraction.message }
        }
        val activeWorkspace = requireNotNull(workspace)
        ensureProjectConfig(activeWorkspace.stagingDirectory, projectName)
        val publication = ProjectPublicationCoordinator.publish(activeWorkspace)
        check(publication.success) { publication.message }
        ProjectImportResult(true, activeWorkspace.finalDirectory.absolutePath, "导入成功：$projectName")
    } catch (e: Exception) {
        workspace?.let { ProjectPublicationCoordinator.markFailed(it, e.message.orEmpty()) }
        ProjectImportResult(false, null, "导入失败：${e.message}")
    }
}

// ════════════════════════════════════════════════════════════
//  递归复制 DocumentFile 文件夹
// ════════════════════════════════════════════════════════════
private fun copyDocumentFolder(
    context: Context,
    source: DocumentFile,
    destDir: File,
    stagingRoot: File
): ProjectFileOperationResult = try {
    source.listFiles().forEach { file ->
        val name = file.name ?: error("源文件缺少名称")
        val destination = ProjectPublicationCoordinator.resolveImportChild(destDir, name, stagingRoot)
        check(!destination.exists()) { "Provider 导入目标已存在: $name" }
        if (file.isDirectory) {
            val subDir = destination
            check(subDir.mkdir() || subDir.isDirectory) { "无法创建目录: $name" }
            val nested = copyDocumentFolder(context, file, subDir, stagingRoot)
            check(nested.success) { nested.message }
        } else {
            val input = context.contentResolver.openInputStream(file.uri)
                ?: error("无法读取文件: $name")
            input.use { stream ->
                FileOutputStream(destination).use { output -> stream.copyTo(output, bufferSize = 8192) }
            }
        }
    }
    ProjectFileOperationResult(true)
} catch (error: Exception) {
    ProjectFileOperationResult(false, "复制失败: ${error.message.orEmpty()}")
}

// ════════════════════════════════════════════════════════════
//  确保项目有配置文件（首次导入时自动生成）
// ════════════════════════════════════════════════════════════
private fun ensureProjectConfig(projectDir: File, projectName: String) {
    val detected = ProjectPublicationCoordinator.detectProjectLayout(projectDir)
        ?: ProjectLayout(ProjectType.WEB, "", "index.html")
    val configFile = File(projectDir, "project.json")
    val now = System.currentTimeMillis()
    val projectJson = runCatching {
        if (configFile.isFile) JSONObject(configFile.readText()) else JSONObject()
    }.getOrDefault(JSONObject())
    projectJson.apply {
        put("appName",      optString("appName", projectName).ifBlank { projectName })
        if (!has("packageName")) put("packageName",  "")
        if (!has("versionName")) put("versionName",  "1.0")
        if (!has("versionCode")) put("versionCode",  1)
        put("projectType",  detected.projectType.name)
        put("webSourcePath", detected.sourcePath)
        put("entryFileName", detected.entryFileName)
        if (!has("createTime")) put("createTime",   now)
        put("lastModified", now)
    }
    configFile.writeText(projectJson.toString(2))

    val detailedConfigFile = File(projectDir, "project_config.json")
    val detailedJson = runCatching {
        if (detailedConfigFile.isFile) JSONObject(detailedConfigFile.readText()) else JSONObject()
    }.getOrDefault(JSONObject())
    detailedJson.apply {
        put("projectType", detected.projectType.name)
        put("appName", optString("appName", projectName).ifBlank { projectName })
        if (!has("packageName")) put("packageName", "")
        if (!has("versionName")) put("versionName", "1.0")
        if (!has("versionCode")) put("versionCode", 1)
        put("webSourcePath", detected.sourcePath)
        put("entryFileName", detected.entryFileName)
        if (!has("packagingMode")) put("packagingMode", ApkPackagingMode.COMPILE.toString())
        if (!has("resourceMode")) put("resourceMode", WebResourceMode.BUNDLED_ASSETS.toString())
        put("lastModified", now)
        if (!has("createTime")) put("createTime", now)
    }
    detailedConfigFile.writeText(detailedJson.toString(2))

    val entryDirectory = if (detected.sourcePath.isBlank()) projectDir else File(projectDir, detected.sourcePath)
    val detectedEntry = detected.entryFileName.takeIf { it.isNotBlank() }?.let { File(entryDirectory, it) }
    val indexFile = File(projectDir, "index.html")
    if (detected.projectType == ProjectType.WEB && detectedEntry?.isFile != true) {
        indexFile.writeText("""<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
    <title>$projectName</title>
    <style>
        *, *::before, *::after { box-sizing: border-box; margin: 0; padding: 0; }
        body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', 'PingFang SC', sans-serif; min-height: 100vh; background: #f5f5f5; display: flex; align-items: center; justify-content: center; padding: 24px 16px; }
        .card { background: #ffffff; border-radius: 20px; padding: 40px 28px; max-width: 400px; width: 100%; box-shadow: 0 4px 24px rgba(0, 0, 0, 0.08); text-align: center; }
        .icon { width: 64px; height: 64px; border-radius: 16px; background: #e8f0fe; display: flex; align-items: center; justify-content: center; margin: 0 auto 20px; font-size: 30px; }
        h1 { font-size: clamp(15px, 4vw, 22px); font-weight: 700; color: #1a1a1a; line-height: 1.4; word-break: break-all; margin-bottom: 8px; }
        .desc { font-size: 13px; color: #888; line-height: 1.6; margin-bottom: 28px; }
        .divider { height: 1px; background: #f0f0f0; margin-bottom: 24px; }
        .steps { display: flex; flex-direction: column; gap: 12px; text-align: left; }
        .step { display: flex; align-items: flex-start; gap: 12px; }
        .step-num { width: 22px; height: 22px; border-radius: 50%; background: #e8f0fe; color: #4285f4; font-size: 11px; font-weight: 700; display: flex; align-items: center; justify-content: center; flex-shrink: 0; margin-top: 1px; }
        .step-text { font-size: 13px; color: #555; line-height: 1.55; }
        .step-text strong { color: #222; font-weight: 600; }
        .footer { margin-top: 28px; font-size: 11px; color: #bbb; }
    </style>
</head>
<body>
    <div class="card">
        <div class="icon">🚀</div>
        <h1>$projectName</h1>
        <p class="desc">项目已成功创建，开始编辑吧</p>
        <div class="divider"></div>
        <div class="steps">
            <div class="step"><div class="step-num">1</div><div class="step-text"><strong>编辑文件</strong> — 修改 HTML / CSS / JS 源文件</div></div>
            <div class="step"><div class="step-num">2</div><div class="step-text"><strong>打包发布</strong> — APK 或 Node.js 项目一键构建</div></div>
            <div class="step"><div class="step-num">3</div><div class="step-text"><strong>项目配置</strong> — 在设置中修改包名、版本号等</div></div>
        </div>
        <div class="footer">由 VisioDroid Studio 自动生成 · 可自由替换此文件</div>
    </div>
</body>
</html>""")
    }
}