package com.zfsn.visiodroidstudio

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.zfsn.visiodroidstudio.ui.expressive.Toast
import androidx.core.content.FileProvider
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zfsn.visiodroidstudio.ui.components.PhpBuildSettingsDialog
import com.zfsn.visiodroidstudio.node.NodeRuntimeManager
import com.zfsn.visiodroidstudio.nativebridge.NativeModuleConfig
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveButton
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveCard
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveLoadingIndicator
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveOutlinedButton
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveWavyProgressIndicator
import com.zfsn.visiodroidstudio.ads.AdsRuntime
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import com.zfsn.visiodroidstudio.ui.screens.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

// ── SharedPreferences Keys ──────────────────────────────────────────────────
private const val PREFS_BUILD      = "apk_build_settings"
private const val PREFS_APP_SETTINGS = "VisioDroid_Settings_Prefs"
private const val KEY_SCHEME       = "signing_scheme"
private const val KEY_AUTO_INSTALL = "auto_install"
private const val KEY_AUTO_DELETE  = "auto_delete"
private const val KEY_PHP_INCLUDE_RUNTIME = "php_include_runtime"
private const val KEY_PHP_INCLUDE_DATABASE = "php_include_database"
private const val KEY_PHP_INCLUDE_CURRENT_DATABASE_DATA = "php_include_current_database_data"
private const val KEY_PHP_PORT = "php_port"
private const val KEY_PHP_CUSTOM_RUNTIME_DIR = "php_custom_runtime_dir"
private const val KEY_PHP_PSEUDO_STATIC = "php_pseudo_static"
private const val KEY_PHP_ROUTER_ENTRY = "php_router_entry"
private const val KEY_NODE_INCLUDE_RUNTIME = "node_include_runtime"
private const val KEY_NODE_PORT = "node_port"
private const val KEY_RUNTIME_SELECTED_ABIS = "runtime_selected_abis"
private const val KEY_BUILD_VARIANT = "build_variant"
private const val KEY_PACKAGING_MODE = "packaging_mode"
private const val KEY_RESOURCE_MODE = "resource_mode"
private const val KEY_FIRST_BUILD_NOTICE_SHOWN = "first_build_notice_shown"
private const val KEY_GRADLE_BUILD_CACHE = "gradle_build_cache"
private const val KEY_GRADLE_PARALLEL = "gradle_parallel"
private const val KEY_GRADLE_CONFIGURATION_CACHE = "gradle_configuration_cache"
private const val KEY_GRADLE_DAEMON = "gradle_daemon"
private const val KEY_GRADLE_OFFLINE = "gradle_offline"
private val RESERVED_EDITOR_PHP_PORTS = setOf(5500, 5501, 5502, 5503, 5504, 5510)

enum class BuildVariant(val task: String, val label: String) {
    DEBUG(":app:assembleDebug", "Debug 调试包"),
    DEBUG_OPTIMIZED(":app:assembleDebugOptimized", "Debug 优化包"),
    RELEASE_FAST(":app:assembleReleaseFast", "Release 快速包"),
    RELEASE(":app:assembleRelease", "Release 正式包");

    val badge: String
        get() = when (this) {
            DEBUG -> "调试"
            DEBUG_OPTIMIZED -> "优化"
            RELEASE_FAST -> "快速"
            RELEASE -> "发布"
        }

    val description: String
        get() = when (this) {
            DEBUG -> "调试打包，便于快速验证和日志排错"
            DEBUG_OPTIMIZED -> "调试签名，开启更接近正式包的运行配置"
            RELEASE_FAST -> "正式签名，关闭 R8 和资源压缩，适合快速出正式测试包"
            RELEASE -> "正式签名，启用 R8 和资源压缩，适合最终发布"
        }

    companion object {
        fun fromName(name: String?): BuildVariant = entries.firstOrNull { it.name == name } ?: DEBUG
    }
}

// ── Log Terminal Colors ─────────────────────────────────────────────────────
private val LogColorSuccess = Color(0xFF1B7F37)
private val LogColorError   = Color(0xFFD1242F)
private val LogColorWarn    = Color(0xFF9A6700)
private val LogColorInfo    = Color(0xFF0969DA)
private val LogColorDim     = Color(0xFF57606A)
private val LogColorDefault = Color(0xFF24292F)

private enum class BuildLogTone { Success, Error, Warning, Info, Detail, Default }

private data class ParsedBuildLogLine(
    val message: String,
    val tone: BuildLogTone,
)

// ── Helpers ─────────────────────────────────────────────────────────────────
private fun formatFileSize(bytes: Long): String = when {
    bytes >= 1_048_576 -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1_024     -> "%.1f KB".format(bytes / 1_024.0)
    else               -> "$bytes B"
}

private fun formatDuration(ms: Long): String = when {
    ms >= 60_000 -> "%d 分 %02d 秒".format(ms / 60_000, (ms % 60_000) / 1_000)
    ms >= 1_000  -> "%.1f 秒".format(ms / 1_000.0)
    else         -> "${ms} ms"
}

private data class MemoryUsage(val used: Long, val max: Long)

private fun currentMemoryUsage(): MemoryUsage {
    val runtime = Runtime.getRuntime()
    val used = runtime.totalMemory() - runtime.freeMemory()
    return MemoryUsage(used = used, max = runtime.maxMemory())
}

private fun formatMemoryUsage(memory: MemoryUsage): String = "${formatFileSize(memory.used)} / ${formatFileSize(memory.max)}"

private fun formatDeviceRam(totalRamMb: Int): String = if (totalRamMb > 0) "$totalRamMb MB" else "内存未知"

private fun estimateRemainingTime(elapsedMs: Long, progress: Int): String = when {
    progress <= 12 || elapsedMs <= 0L -> "估算中"
    progress >= 100 -> "0 秒"
    else -> "约 ${formatDuration((elapsedMs * (100 - progress) / progress).coerceAtLeast(0L))}"
}

private fun parseBuildLogLine(line: String): ParsedBuildLogLine {
    val trimmed = line.trimStart()
    val timeMatch = Regex("^\\[(\\d{2}:\\d{2}:\\d{2})]\\s*(.*)$").find(trimmed)
    val message = timeMatch?.groupValues?.getOrNull(2)?.ifBlank { line.trim() } ?: line.trim()
    val tone = when {
        line.contains("成功") || line.contains("完成") -> BuildLogTone.Success
        line.contains("失败") || line.contains("错误") || line.contains("中断") -> BuildLogTone.Error
        line.contains("警告") || line.contains("warn", ignoreCase = true) -> BuildLogTone.Warning
        line.startsWith("    ") -> BuildLogTone.Detail
        line.contains("开始") || line.contains("正在") || line.contains("准备") -> BuildLogTone.Info
        line.contains("删除") || line.contains("大小") || line.contains("输出") -> BuildLogTone.Detail
        else -> BuildLogTone.Default
    }
    return ParsedBuildLogLine(message = message, tone = tone)
}

private fun resourceModeLabel(mode: WebResourceMode): String = when (mode) {
    WebResourceMode.BUNDLED_ASSETS -> "编译进 APK assets"
    WebResourceMode.DEX_ENCRYPTED -> "HTML 加密写入 dex（仅编译打包）"
    WebResourceMode.SO_ENCRYPTED -> "HTML 加密写入 so（仅编译打包）"
}

private fun packagingModeLabel(mode: ApkPackagingMode): String = when (mode) {
    ApkPackagingMode.SHELL -> "普通套壳打包"
    ApkPackagingMode.COMPILE -> "编译打包"
}

private fun normalizedResourceMode(config: ProjectConfigData, packagingMode: ApkPackagingMode, resourceMode: WebResourceMode): WebResourceMode =
    normalizePackagingConfig(config.projectType, packagingMode, resourceMode, config.enablePackageProtection).resourceMode

private fun normalizedBuildConfig(config: ProjectConfigData, packagingMode: ApkPackagingMode, resourceMode: WebResourceMode): ProjectConfigData =
    normalizePackagingConfig(
        config.projectType,
        packagingMode,
        resourceMode,
        config.enablePackageProtection,
        config.protectionOptions
    ).let { normalized ->
        config.copy(
            packagingMode = normalized.packagingMode,
            resourceMode = normalized.resourceMode,
            enablePackageProtection = normalized.enablePackageProtection,
            protectionOptions = normalized.protectionOptions
        )
    }

private fun loadLatestProjectConfig(projectDir: File, fallback: ProjectConfigData): ProjectConfigData {
    val file = File(projectDir, "project_config.json")
    if (!file.isFile) return fallback
    return runCatching {
        val json = JSONObject(file.readText())
        val packaging = PackagingConfigCodec.readFrom(json)
        val display = json.optJSONObject("display") ?: JSONObject()
        val prot = json.optJSONObject("packageProtection") ?: json.optJSONObject("protection") ?: JSONObject()
        val policy = json.optJSONObject("securityPolicy")
        val options = buildSet {
            val arr = prot.optJSONArray("options")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    runCatching { add(ProtectionOption.valueOf(arr.optString(i))) }
                }
            }
            if (arr == null || arr.length() == 0) {
                if (prot.optBoolean("aesEncryption", false)) add(ProtectionOption.AES_256_GCM)
                if (prot.optBoolean("keyTransform", false)) add(ProtectionOption.KEY_DERIVATION)
                if (prot.optBoolean("memoryOnly", false)) add(ProtectionOption.MEMORY_ONLY)
                if (prot.optBoolean("integrityCheck", false)) add(ProtectionOption.INTEGRITY_CHECK)
                if (prot.optBoolean("signatureVerify", false)) add(ProtectionOption.SIGNATURE_VERIFY)
                if (prot.optBoolean("rootDetect", false)) add(ProtectionOption.ROOT_DETECT)
                if (prot.optBoolean("emulatorDetect", false)) add(ProtectionOption.EMULATOR_DETECT)
                if (prot.optBoolean("hookDetect", false)) add(ProtectionOption.HOOK_DETECT)
                if (prot.optBoolean("screenshotProtect", false)) add(ProtectionOption.SCREENSHOT_PROTECT)
                if (prot.optBoolean("vpnProxyDetect", false)) add(ProtectionOption.VPN_PROXY_DETECT)
                if (prot.optBoolean("cloneAppDetect", false)) add(ProtectionOption.CLONE_APP_DETECT)
            }
        }
        fallback.copy(
            webSourcePath = json.optString("webSourcePath", fallback.webSourcePath),
            entryFileName = json.optString("entryFileName", fallback.entryFileName),
            packagingMode = packaging.packagingMode,
            resourceMode = packaging.resourceMode,
            nativeModuleEnabled = NativeModuleConfig.readEnabled(json),
            nativeModuleAbis = NativeModuleConfig.readAbis(json),
            nativeModuleLanguage = NativeModuleConfig.readLanguage(json),
            nativeSimpleProtectionEnabled = NativeModuleConfig.readSimpleProtectionEnabled(json),
            enableFullscreenMode = display.optBoolean("enableFullscreenMode", fallback.enableFullscreenMode),
            enableImmersiveMode = display.optBoolean("enableImmersiveMode", fallback.enableImmersiveMode),
            enableKeepScreenOn = display.optBoolean("enableKeepScreenOn", fallback.enableKeepScreenOn),
            enableOrientationLock = display.optBoolean("enableOrientationLock", fallback.enableOrientationLock),
            enableCrashReport = display.optBoolean("enableCrashReport", fallback.enableCrashReport),
            enablePullToRefresh = display.optBoolean("enablePullToRefresh", fallback.enablePullToRefresh),
            enableLoadingAnimation = display.optBoolean("enableLoadingAnimation", fallback.enableLoadingAnimation),
            statusBarColor = display.optString("statusBarColor", fallback.statusBarColor),
            statusBarAutoAdapt = display.optBoolean("statusBarAutoAdapt", fallback.statusBarAutoAdapt),
            statusBarColorSource = display.optString("statusBarColorSource", fallback.statusBarColorSource),
            enablePackageProtection = packaging.enablePackageProtection,
            protectionOptions = options.ifEmpty { fallback.protectionOptions },
            customDetectList = prot.optString("customDetectList", fallback.customDetectList),
            securityPolicy = policy.toShellSecurityPolicy(fallback.securityPolicy),
            startupPerformanceMode = ShellStartupPerformanceMode.fromName(json.optString("startupPerformanceMode", fallback.startupPerformanceMode.name))
        )
    }.getOrDefault(fallback)
}

private fun JSONObject?.toShellSecurityPolicy(fallback: ShellSecurityPolicy = ShellSecurityPolicy()): ShellSecurityPolicy = ShellSecurityPolicy(
    disableBackup = this?.optBoolean("disableBackup", fallback.disableBackup) ?: fallback.disableBackup,
    disableWebViewDebugging = this?.optBoolean("disableWebViewDebugging", fallback.disableWebViewDebugging) ?: fallback.disableWebViewDebugging,
    disableProtectedFileAccess = this?.optBoolean("disableProtectedFileAccess", fallback.disableProtectedFileAccess) ?: fallback.disableProtectedFileAccess,
    blockViewSourceScheme = this?.optBoolean("blockViewSourceScheme", fallback.blockViewSourceScheme) ?: fallback.blockViewSourceScheme,
    openExternalLinksInBrowser = this?.optBoolean("openExternalLinksInBrowser", fallback.openExternalLinksInBrowser) ?: fallback.openExternalLinksInBrowser,
    noStoreProtectedResponses = this?.optBoolean("noStoreProtectedResponses", fallback.noStoreProtectedResponses) ?: fallback.noStoreProtectedResponses,
    enableSafeBrowsing = this?.optBoolean("enableSafeBrowsing", fallback.enableSafeBrowsing) ?: fallback.enableSafeBrowsing,
    blockCleartextNetwork = this?.optBoolean("blockCleartextNetwork", fallback.blockCleartextNetwork) ?: fallback.blockCleartextNetwork,
    enforceHttpsForRemote = this?.optBoolean("enforceHttpsForRemote", fallback.enforceHttpsForRemote) ?: fallback.enforceHttpsForRemote,
    blockIntentScheme = this?.optBoolean("blockIntentScheme", fallback.blockIntentScheme) ?: fallback.blockIntentScheme,
    blockExternalDownloads = this?.optBoolean("blockExternalDownloads", fallback.blockExternalDownloads) ?: fallback.blockExternalDownloads,
    disableGeolocation = this?.optBoolean("disableGeolocation", fallback.disableGeolocation) ?: fallback.disableGeolocation,
    blockMixedContent = this?.optBoolean("blockMixedContent", fallback.blockMixedContent) ?: fallback.blockMixedContent
)

private fun persistBuildModeToProjectConfig(projectDir: File, packagingMode: ApkPackagingMode, resourceMode: WebResourceMode) {
    val file = File(projectDir, "project_config.json")
    if (!file.isFile) return
    runCatching {
        val json = JSONObject(file.readText())
        val current = PackagingConfigCodec.readFrom(json)
        PackagingConfigCodec.writeInto(json, current.copy(packagingMode = packagingMode, resourceMode = resourceMode))
        json.put("lastModified", System.currentTimeMillis())
        file.writeText(json.toString(2))
    }
}

private fun parseShellPhpPort(input: String): Int? = input
    .toIntOrNull()
    ?.takeIf { it in 1024..65535 && it !in RESERVED_EDITOR_PHP_PORTS }

private fun shellPhpPortError(input: String): String? {
    val port = input.toIntOrNull()
    return when {
        input.isBlank() -> "端口不能为空"
        port == null -> "请输入数字端口"
        port !in 1024..65535 -> "端口范围 1024-65535"
        port in RESERVED_EDITOR_PHP_PORTS -> "该端口已被编辑器预览使用"
        else -> null
    }
}

private fun parseRuntimeAbiSelection(value: String?, fallbackAbi: String): Set<String> = value.orEmpty()
    .split(',')
    .map { it.trim() }
    .filter { it in NodeRuntimeManager.SUPPORTED_ABIS }
    .toSet()
    .ifEmpty { setOf(fallbackAbi) }

private fun encodeRuntimeAbiSelection(abis: Set<String>): String = abis
    .filter { it in NodeRuntimeManager.SUPPORTED_ABIS }
    .distinct()
    .joinToString(",")

// ── Main Screen ─────────────────────────────────────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApkBuildScreen(
    projectDir: File,
    config: ProjectConfigData,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope   = rememberCoroutineScope()
    val prefs   = remember { context.getSharedPreferences(PREFS_BUILD, Context.MODE_PRIVATE) }
    val latestConfig = remember(projectDir.absolutePath, config) { loadLatestProjectConfig(projectDir, config) }
    val settingsPrefs = remember { context.getSharedPreferences("VisioDroid_Settings_Prefs", Context.MODE_PRIVATE) }
    val backgroundBuildEnabled = settingsPrefs.getBoolean("background_build_enabled", true)

    // ── Settings state ──────────────────────────────────────────────────────
    var signingScheme by remember {
        mutableStateOf(ApkSigningScheme.fromName(prefs.getString(KEY_SCHEME, null)))
    }
    var autoInstall by remember { mutableStateOf(prefs.getBoolean(KEY_AUTO_INSTALL, false)) }
    var autoDelete  by remember { mutableStateOf(prefs.getBoolean(KEY_AUTO_DELETE,  false)) }
    var gradleBuildCache by remember { mutableStateOf(prefs.getBoolean(KEY_GRADLE_BUILD_CACHE, true)) }
    var gradleParallel by remember { mutableStateOf(prefs.getBoolean(KEY_GRADLE_PARALLEL, true)) }
    var gradleConfigurationCache by remember { mutableStateOf(prefs.getBoolean(KEY_GRADLE_CONFIGURATION_CACHE, false)) }
    var gradleDaemon by remember { mutableStateOf(prefs.getBoolean(KEY_GRADLE_DAEMON, false)) }
    var gradleOffline by remember { mutableStateOf(prefs.getBoolean(KEY_GRADLE_OFFLINE, false)) }
    val appSettings = remember { context.getSharedPreferences(PREFS_APP_SETTINGS, Context.MODE_PRIVATE) }
    var phpIncludeRuntime by remember { mutableStateOf(prefs.getBoolean(KEY_PHP_INCLUDE_RUNTIME, appSettings.getBoolean(KEY_PHP_INCLUDE_RUNTIME, true))) }
    var phpIncludeDatabase by remember { mutableStateOf(config.projectType == ProjectType.PHP && prefs.getBoolean(KEY_PHP_INCLUDE_DATABASE, false)) }
    var phpIncludeCurrentDatabaseData by remember { mutableStateOf(config.projectType == ProjectType.PHP && prefs.getBoolean(KEY_PHP_INCLUDE_CURRENT_DATABASE_DATA, false)) }
    var phpPort by remember { mutableStateOf(prefs.getInt(KEY_PHP_PORT, appSettings.getInt(KEY_PHP_PORT, 5511)).toString()) }
    var phpCustomRuntimeDir by remember { mutableStateOf(prefs.getString(KEY_PHP_CUSTOM_RUNTIME_DIR, appSettings.getString(KEY_PHP_CUSTOM_RUNTIME_DIR, "") ?: "") ?: "") }
    var phpPseudoStatic by remember { mutableStateOf(prefs.getBoolean(KEY_PHP_PSEUDO_STATIC, config.projectType == ProjectType.PHP)) }
    var phpRouterEntry by remember { mutableStateOf(prefs.getString(KEY_PHP_ROUTER_ENTRY, "index.php") ?: "index.php") }
    var nodeIncludeRuntime by remember { mutableStateOf(prefs.getBoolean(KEY_NODE_INCLUDE_RUNTIME, appSettings.getBoolean(KEY_NODE_INCLUDE_RUNTIME, true))) }
    var nodePort by remember { mutableStateOf(prefs.getInt(KEY_NODE_PORT, appSettings.getInt(KEY_NODE_PORT, 5520)).toString()) }
    val currentNodeAbi = remember { NodeRuntimeManager.abi() }
    var selectedRuntimeAbis by remember {
        mutableStateOf(parseRuntimeAbiSelection(appSettings.getString(KEY_RUNTIME_SELECTED_ABIS, null), currentNodeAbi))
    }
    var installedNodeAbis by remember { mutableStateOf(setOf<String>()) }
    LaunchedEffect(Unit) {
        installedNodeAbis = withContext(Dispatchers.IO) {
            NodeRuntimeManager.cachedMultiStatus(context).installed.map { it.abi }.toSet()
        }
    }
    var buildVariant by remember { mutableStateOf(BuildVariant.fromName(prefs.getString(KEY_BUILD_VARIANT, null))) }
    var buildPackagingMode by remember {
        mutableStateOf(latestConfig.packagingMode)
    }
    var buildResourceMode by remember {
        mutableStateOf(normalizedResourceMode(latestConfig, buildPackagingMode, latestConfig.resourceMode))
    }

    fun savePrefs() {
        val validPhpPort = parseShellPhpPort(phpPort)
        val validNodePort = parseShellPhpPort(nodePort)
        val encodedAbis = encodeRuntimeAbiSelection(selectedRuntimeAbis)
        val prefsEditor = prefs.edit()
            .putString(KEY_SCHEME,        signingScheme.name)
            .putBoolean(KEY_AUTO_INSTALL, autoInstall)
            .putBoolean(KEY_AUTO_DELETE,  autoDelete)
            .putBoolean(KEY_PHP_INCLUDE_RUNTIME, phpIncludeRuntime)
            .putBoolean(KEY_PHP_INCLUDE_DATABASE, config.projectType == ProjectType.PHP && phpIncludeDatabase)
            .putBoolean(KEY_PHP_INCLUDE_CURRENT_DATABASE_DATA, config.projectType == ProjectType.PHP && phpIncludeDatabase && phpIncludeCurrentDatabaseData)
            .putString(KEY_PHP_CUSTOM_RUNTIME_DIR, phpCustomRuntimeDir)
            .putBoolean(KEY_PHP_PSEUDO_STATIC, config.projectType == ProjectType.PHP && phpPseudoStatic)
            .putString(KEY_PHP_ROUTER_ENTRY, phpRouterEntry.trim().trimStart('/').ifBlank { "index.php" })
            .putBoolean(KEY_NODE_INCLUDE_RUNTIME, nodeIncludeRuntime)
            .putString(KEY_BUILD_VARIANT, buildVariant.name)
            .putString(KEY_PACKAGING_MODE, buildPackagingMode.name)
            .putString(KEY_RESOURCE_MODE, normalizedResourceMode(latestConfig, buildPackagingMode, buildResourceMode).name)
            .putBoolean(KEY_GRADLE_BUILD_CACHE, gradleBuildCache)
            .putBoolean(KEY_GRADLE_PARALLEL, gradleParallel)
            .putBoolean(KEY_GRADLE_CONFIGURATION_CACHE, gradleConfigurationCache)
            .putBoolean(KEY_GRADLE_DAEMON, gradleDaemon)
            .putBoolean(KEY_GRADLE_OFFLINE, gradleOffline)
        if (validPhpPort != null) prefsEditor.putInt(KEY_PHP_PORT, validPhpPort)
        if (validNodePort != null) prefsEditor.putInt(KEY_NODE_PORT, validNodePort)
        prefsEditor.apply()

        SettingsRepository.edit(appSettings) {
            putBoolean(KEY_PHP_INCLUDE_RUNTIME, phpIncludeRuntime)
            putString(KEY_PHP_CUSTOM_RUNTIME_DIR, phpCustomRuntimeDir)
            putBoolean(KEY_NODE_INCLUDE_RUNTIME, nodeIncludeRuntime)
            putString(KEY_RUNTIME_SELECTED_ABIS, encodedAbis)
            if (validPhpPort != null) putInt(KEY_PHP_PORT, validPhpPort)
            if (validNodePort != null) putInt(KEY_NODE_PORT, validNodePort)
        }

        DefaultPackagingPreferences.save(
            context,
            DefaultPackagingSelection(buildPackagingMode, normalizedResourceMode(latestConfig, buildPackagingMode, buildResourceMode))
        )
    }

    // ── Background build state ──────────────────────────────────────────────
    val backgroundState = BackgroundBuildManager.state
    val isBuilding by backgroundState.isBuilding
    val buildDone by backgroundState.done
    val buildSuccess by backgroundState.success
    val buildCancelled by backgroundState.cancelled
    val activePackagingMode by backgroundState.packagingMode
    val progress by backgroundState.progress
    val stepText by backgroundState.stepText
    val resultMsg by backgroundState.resultMessage
    val outputApk by backgroundState.outputApk
    val apkExists by backgroundState.apkExists
    val failureLogFile by backgroundState.failureLogFile
    val buildElapsed by backgroundState.elapsed
    var memoryUsage by remember { mutableStateOf(currentMemoryUsage()) }
    val deviceTotalRamMb = remember { BuildHeapAdvisor.deviceTotalRamMb(context) }
    val recommendedHeapMb = remember(deviceTotalRamMb) { BuildHeapAdvisor.recommendedHeapMbForRam(deviceTotalRamMb) }
    val maxHeapMb = remember(deviceTotalRamMb) { BuildHeapAdvisor.maxAllowedHeapMb(deviceTotalRamMb) }
    var memoryLimitMb by remember { mutableStateOf(BuildHeapAdvisor.loadHeapMb(context).toString()) }

    val logLines       = backgroundState.logs
    val logScrollState = rememberScrollState()

    var showSettings      by remember { mutableStateOf(false) }
    var showModeSettings  by remember { mutableStateOf(false) }
    var showPhpSettings   by remember { mutableStateOf(false) }
    var showBuildStats    by remember { mutableStateOf(false) }
    var showFirstBuildNotice by remember { mutableStateOf(false) }
    var isScreenIn        by remember { mutableStateOf(false) }
    var isDismissing      by remember { mutableStateOf(false) }
    var resultCardKey     by remember { mutableStateOf(0) } // 新增：用于强制重组结果卡片
    // 重建挂起标志：点击重建后先让旧卡片完整退出，再实际重置状态开始构建
    var isRebuildPending  by remember { mutableStateOf(false) }

    val animatedProgress by animateFloatAsState(
        targetValue   = progress / 100f,
        animationSpec = tween(350, easing = FastOutSlowInEasing),
        label         = "build_progress"
    )

    val outputDir = remember {
        File(context.getExternalFilesDir(null), "VisioDroid/Output").also { it.mkdirs() }
    }
    val phpRuntimeSizeText = remember {
        val assetBytes = PhpRuntimeRepository.forContext(context).cachedRuntimeOrNull()?.length() ?: 0L
        val libBytes = File(context.applicationInfo.nativeLibraryDir, "libphp-8.2.8.so")
            .takeIf { it.isFile }
            ?.length()
            ?: 0L
        formatFileSize(assetBytes + libBytes)
    }

    fun startBackgroundBuild() {
        if (!prefs.getBoolean(KEY_FIRST_BUILD_NOTICE_SHOWN, false)) {
            prefs.edit().putBoolean(KEY_FIRST_BUILD_NOTICE_SHOWN, true).apply()
        }
        val currentConfig = loadLatestProjectConfig(projectDir, latestConfig)
        buildResourceMode = normalizedResourceMode(currentConfig, buildPackagingMode, buildResourceMode)
        val runPackagingMode = buildPackagingMode
        val runResourceMode = normalizedResourceMode(currentConfig, runPackagingMode, buildResourceMode)
        val effectiveConfig = normalizedBuildConfig(currentConfig, runPackagingMode, runResourceMode)
        val nativeBuildError = validateNativeBuildMode(effectiveConfig, runPackagingMode)
        if (nativeBuildError != null) {
            Toast.makeText(context, nativeBuildError, Toast.LENGTH_SHORT).show()
            return
        }
        BackgroundBuildManager.start(
            BackgroundBuildRequest(
                context = context,
                projectDir = projectDir,
                outputDir = outputDir,
                effectiveConfig = effectiveConfig,
                packagingMode = runPackagingMode,
                buildVariant = buildVariant,
                phpOptions = PhpBuildOptions(
                    includeRuntime = phpIncludeRuntime,
                    includeDatabase = config.projectType == ProjectType.PHP && phpIncludeDatabase,
                    includeCurrentDatabaseData = config.projectType == ProjectType.PHP && phpIncludeDatabase && phpIncludeCurrentDatabaseData,
                    port = parseShellPhpPort(phpPort) ?: 5511,
                    customRuntimeDirPath = phpCustomRuntimeDir,
                    pseudoStaticEnabled = config.projectType == ProjectType.PHP && phpPseudoStatic,
                    routerEntryFile = phpRouterEntry.trim().trimStart('/').ifBlank { "index.php" },
                    nodeIncludeRuntime = nodeIncludeRuntime,
                    nodePort = parseShellPhpPort(nodePort) ?: 5520,
                    selectedRuntimeAbis = selectedRuntimeAbis.toList()
                ),
                signingScheme = signingScheme,
                autoInstall = autoInstall,
                autoDelete = autoDelete
            )
        )
    }

    fun dismissFirstBuildNotice() {
        prefs.edit().putBoolean(KEY_FIRST_BUILD_NOTICE_SHOWN, true).apply()
        showFirstBuildNotice = false
    }

    // 删除 APK 并同步状态
    fun deleteApk(apk: File, fromLog: Boolean = false) {
        val deleted = BackgroundBuildManager.deleteOutput(apk)
        if (deleted) Toast.makeText(context, "安装包已删除", Toast.LENGTH_SHORT).show()
    }

    fun resetForRebuild() {
        resultCardKey += 1  // 递增key，强制销毁并重建ResultCard
        startBackgroundBuild()
    }

    fun markBuildInterrupted(message: String, logMessage: String) {
        if (!isBuilding) return
        BackgroundBuildManager.cancel()
    }

    fun interruptBuildForConfigChange() {
        markBuildInterrupted(
            message = "已中断当前构建，可重新选择构建配置后点击「重新构建」。",
            logMessage = "中断：构建配置已更改，请点击「重新构建」应用新设置"
        )
    }

    fun interruptBuild() {
        markBuildInterrupted(
            message = "已中断当前构建，可调整配置后点击「重新构建」。",
            logMessage = "中断：用户手动停止当前构建"
        )
    }

    fun applyBuildModeSettings(
        nextPackagingMode: ApkPackagingMode,
        nextResourceMode: WebResourceMode,
        nextBuildVariant: BuildVariant
    ) {
        val normalizedMode = normalizedResourceMode(latestConfig, nextPackagingMode, nextResourceMode)
        val changed = buildPackagingMode != nextPackagingMode ||
            buildResourceMode != normalizedMode ||
            buildVariant != nextBuildVariant
        if (changed) {
            buildPackagingMode = nextPackagingMode
            buildResourceMode = normalizedMode
            buildVariant = nextBuildVariant
            savePrefs()
            persistBuildModeToProjectConfig(projectDir, nextPackagingMode, normalizedMode)
            if (isBuilding) interruptBuildForConfigChange()
        }
        showModeSettings = false
    }

    // 监听 isRebuildPending：等旧卡片退出动画结束后再真正重置并触发构建
    LaunchedEffect(isRebuildPending) {
        if (!isRebuildPending) return@LaunchedEffect
        // 等待退出动画完成（exit 动画 180ms，留余量到 220ms）
        delay(220)
        resetForRebuild()
        isRebuildPending = false
    }

    LaunchedEffect(isBuilding, progress) {
        while (isBuilding) {
            memoryUsage = currentMemoryUsage()
            delay(1000)
        }
        memoryUsage = currentMemoryUsage()
    }

    LaunchedEffect(buildDone, buildSuccess) {
        if (buildDone && buildSuccess) {
            (context as? android.app.Activity)?.let { AdsRuntime.tryShowPending(it) }
        }
    }

    // ── Screen enter animation ──────────────────────────────────────────────
    LaunchedEffect(Unit) { isScreenIn = true }

    LaunchedEffect(projectDir.absolutePath, showFirstBuildNotice) {
        if (showFirstBuildNotice) return@LaunchedEffect
        val sameProject = backgroundState.projectPath.value == projectDir.absolutePath
        if (!sameProject || (!isBuilding && !buildDone && logLines.isEmpty())) {
            startBackgroundBuild()
        }
    }

    // ── Dismiss animation ───────────────────────────────────────────────────
    LaunchedEffect(isDismissing) {
        if (isDismissing) {
            delay(220)
            onBackClick()
        }
    }

    // ── Settings BottomSheet ───────────────────────────────────────────────
    if (showSettings) {
        BuildSettingsDialog(
            signingScheme         = signingScheme,
            autoInstall           = autoInstall,
            autoDelete            = autoDelete,
            gradleBuildCache      = gradleBuildCache,
            gradleParallel        = gradleParallel,
            gradleConfigurationCache = gradleConfigurationCache,
            gradleDaemon          = gradleDaemon,
            gradleOffline         = gradleOffline,
            memoryLimitMb         = memoryLimitMb,
            recommendedHeapMb     = recommendedHeapMb,
            deviceTotalRamMb      = deviceTotalRamMb,
            maxHeapMb             = maxHeapMb,
            onSigningSchemeChange = { signingScheme = it; savePrefs() },
            onAutoInstallChange   = { autoInstall = it; savePrefs() },
            onAutoDeleteChange    = { autoDelete = it; savePrefs() },
            onGradleBuildCacheChange = { gradleBuildCache = it; savePrefs() },
            onGradleParallelChange = { gradleParallel = it; savePrefs() },
            onGradleConfigurationCacheChange = { gradleConfigurationCache = it; savePrefs() },
            onGradleDaemonChange = { gradleDaemon = it; savePrefs() },
            onGradleOfflineChange = { gradleOffline = it; savePrefs() },
            onMemoryLimitChange = { value ->
                // 输入过程中保留原始文本，写入时按本机上限归一化，避免打字时被强制改写
                memoryLimitMb = value.filter(Char::isDigit).take(5)
                memoryLimitMb.toIntOrNull()?.let { BuildHeapAdvisor.saveHeapMb(context, it) }
            },
            onDismiss             = { showSettings = false }
        )
    }

    if (showModeSettings) {
        BuildModeSettingsDialog(
            projectType = config.projectType,
            packagingMode = buildPackagingMode,
            resourceMode = buildResourceMode,
            buildVariant = buildVariant,
            isBuilding = isBuilding,
            onApply = ::applyBuildModeSettings,
            onDismiss = { showModeSettings = false }
        )
    }

    if (showPhpSettings) {
        PhpBuildSettingsDialog(
            includeRuntime = phpIncludeRuntime,
            projectType = config.projectType,
            includeDatabase = phpIncludeDatabase,
            includeCurrentDatabaseData = phpIncludeCurrentDatabaseData,
            phpPortInput = phpPort,
            customRuntimeDir = phpCustomRuntimeDir,
            pseudoStaticEnabled = phpPseudoStatic,
            routerEntryFile = phpRouterEntry,
            nodeIncludeRuntime = nodeIncludeRuntime,
            nodePortInput = nodePort,
            supportedAbis = NodeRuntimeManager.SUPPORTED_ABIS,
            installedAbis = installedNodeAbis,
            selectedAbis = selectedRuntimeAbis,
            onIncludeRuntimeChange = { phpIncludeRuntime = it },
            onIncludeDatabaseChange = { phpIncludeDatabase = it; if (!it) phpIncludeCurrentDatabaseData = false },
            onIncludeCurrentDatabaseDataChange = { phpIncludeCurrentDatabaseData = it },
            onPortChange = {
                phpPort = it.filter(Char::isDigit).take(5)
            },
            onCustomRuntimeDirChange = { phpCustomRuntimeDir = it },
            onPseudoStaticEnabledChange = { phpPseudoStatic = it },
            onRouterEntryFileChange = { value ->
                phpRouterEntry = value.replace('\\', '/').trimStart('/').take(160)
            },
            onNodeIncludeRuntimeChange = { nodeIncludeRuntime = it },
            onNodePortChange = {
                nodePort = it.filter(Char::isDigit).take(5)
            },
            onAbiToggle = { abi ->
                val next = if (abi in selectedRuntimeAbis) selectedRuntimeAbis - abi else selectedRuntimeAbis + abi
                selectedRuntimeAbis = next
            },
            onConfirm = {
                savePrefs()
                showPhpSettings = false
            },
            onDismiss = {
                phpIncludeRuntime = prefs.getBoolean(KEY_PHP_INCLUDE_RUNTIME, appSettings.getBoolean(KEY_PHP_INCLUDE_RUNTIME, true))
                phpIncludeDatabase = config.projectType == ProjectType.PHP && prefs.getBoolean(KEY_PHP_INCLUDE_DATABASE, false)
                phpIncludeCurrentDatabaseData = config.projectType == ProjectType.PHP && prefs.getBoolean(KEY_PHP_INCLUDE_CURRENT_DATABASE_DATA, false)
                phpPort = prefs.getInt(KEY_PHP_PORT, appSettings.getInt(KEY_PHP_PORT, 5511)).toString()
                phpCustomRuntimeDir = prefs.getString(KEY_PHP_CUSTOM_RUNTIME_DIR, appSettings.getString(KEY_PHP_CUSTOM_RUNTIME_DIR, "") ?: "") ?: ""
                phpPseudoStatic = prefs.getBoolean(KEY_PHP_PSEUDO_STATIC, config.projectType == ProjectType.PHP)
                phpRouterEntry = prefs.getString(KEY_PHP_ROUTER_ENTRY, "index.php") ?: "index.php"
                nodeIncludeRuntime = prefs.getBoolean(KEY_NODE_INCLUDE_RUNTIME, appSettings.getBoolean(KEY_NODE_INCLUDE_RUNTIME, true))
                nodePort = prefs.getInt(KEY_NODE_PORT, appSettings.getInt(KEY_NODE_PORT, 5520)).toString()
                selectedRuntimeAbis = parseRuntimeAbiSelection(
                    appSettings.getString(KEY_RUNTIME_SELECTED_ABIS, null),
                    currentNodeAbi
                )
                showPhpSettings = false
            }
        )
    }

    if (showBuildStats) {
        BuildStatsSheet(
            elapsedText = formatDuration(buildElapsed),
            remainingText = estimateRemainingTime(buildElapsed, progress),
            progress = progress,
            memoryUsage = memoryUsage,
            memoryLimitMb = memoryLimitMb,
            isBuilding = isBuilding,
            releaseHint = buildPackagingMode == ApkPackagingMode.COMPILE && buildVariant in listOf(BuildVariant.RELEASE_FAST, BuildVariant.RELEASE),
            onMemoryLimitChange = { value ->
                memoryLimitMb = value.filter(Char::isDigit).take(5)
                memoryLimitMb.toIntOrNull()?.let { BuildHeapAdvisor.saveHeapMb(context, it) }
            },
            recommendedHeapMb = recommendedHeapMb,
            deviceTotalRamMb = deviceTotalRamMb,
            maxHeapMb = maxHeapMb,
            onDismiss = { showBuildStats = false }
        )
    }

    // ── UI ──────────────────────────────────────────────────────────────────
    AnimatedVisibility(
        visible = isScreenIn && !isDismissing,
        enter   = VdsMotion.fadeEnter,
        exit    = VdsMotion.fadeExit
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    title = {
                        Column {
                            // 用 AnimatedContent 实现标题文字切换动画
                            AnimatedContent(
                                targetState = when {
                                    isBuilding   -> "正在构建…"
                                    buildCancelled -> "打包已中断"
                                    buildSuccess -> "打包成功"
                                    buildDone    -> "打包失败"
                                    else         -> "APK 构建"
                                },
                                transitionSpec = { VdsMotion.fadeContent },
                                label = "topbar_title"
                            ) { title ->
                                Text(
                                    text       = title,
                                    fontWeight = FontWeight.Bold,
                                    style      = MaterialTheme.typography.titleMedium
                                )
                            }
                            AnimatedVisibility(
                                visible = isBuilding || (buildDone && buildElapsed > 0),
                                enter   = VdsMotion.fadeEnter + expandVertically(),
                                exit    = VdsMotion.fadeExit + shrinkVertically()
                            ) {
                                Text(
                                    text = if (isBuilding) stepText
                                           else "耗时 ${formatDuration(buildElapsed)}",
                                    style    = MaterialTheme.typography.labelSmall,
                                    color    = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                val latestBackgroundBuildEnabled = settingsPrefs.getBoolean("background_build_enabled", true)
                                if (isBuilding && latestBackgroundBuildEnabled) {
                                    Toast.makeText(context, "构建将在后台继续", Toast.LENGTH_SHORT).show()
                                } else if (isBuilding) {
                                    BackgroundBuildManager.cancel()
                                    Toast.makeText(context, "已终止构建", Toast.LENGTH_SHORT).show()
                                }
                                isDismissing = true
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    actions = {
                        IconButton(onClick = { showBuildStats = true }) {
                            Icon(Icons.Default.Info, contentDescription = "构建状态详情")
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "构建设置")
                        }
                        IconButton(onClick = { showModeSettings = true }) {
                            Icon(Icons.Default.Security, contentDescription = "打包模式设置")
                        }
                        IconButton(onClick = { showPhpSettings = true }) {
                            Icon(Icons.Default.Code, contentDescription = "运行时设置")
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 14.dp)
                    .padding(top = 8.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // ── 进度卡片（始终可见，重新设计）───────────────────────────
                ProgressCard(
                    isBuilding       = isBuilding,
                    buildDone        = buildDone,
                    buildSuccess     = buildSuccess,
                    buildCancelled   = buildCancelled,
                    stepText         = stepText,
                    animatedProgress = animatedProgress,
                    progress         = progress,
                    projectName      = config.packageName
                        ?.substringAfterLast('.')
                        ?.replaceFirstChar { it.uppercase() }
                        ?: "未知项目",
                    onInterrupt      = ::interruptBuild,
                )

                // ── 结果卡片（构建完成后滑入）────────────────────────────────
                // 使用 key 强制在重建时销毁旧卡片，避免退出动画显示旧状态
                key(resultCardKey) {
                    AnimatedVisibility(
                        visible = buildDone && !isRebuildPending,
                        enter   = VdsMotion.fadeEnter + expandVertically(),
                        exit    = VdsMotion.fadeExit
                    ) {
                        ResultCard(
                            buildSuccess = buildSuccess,
                            buildCancelled = buildCancelled,
                            packagingMode = activePackagingMode,
                            resultMsg    = resultMsg,
                            outputApk    = outputApk,
                            failureLogFile = failureLogFile,
                            apkExists    = apkExists,
                            autoDelete   = autoDelete,
                            buildElapsed = buildElapsed,
                            onInstall    = { apk ->
                                installApkInternal(context, apk)
                                if (autoDelete) {
                                    scope.launch {
                                        delay(3500)
                                        deleteApk(apk, fromLog = true)
                                    }
                                }
                            },
                            onShare      = { apk ->
                                if (apk.exists()) shareApkInternal(context, apk)
                                else Toast.makeText(context, "APK 文件已被删除，无法分享", Toast.LENGTH_SHORT).show()
                            },
                            onShareFailureLog = { file -> shareBuildFailureLog(context, file) },
                            onDelete     = { apk -> deleteApk(apk, fromLog = true) },
                            onRebuild    = {
                                if (!isBuilding && !isRebuildPending) {
                                    // 先设置挂起标志，让卡片触发退出动画；
                                    // LaunchedEffect(isRebuildPending) 会在动画结束后真正重置并开始构建
                                    isRebuildPending = true
                                }
                            }
                        )
                    }
                }

                // ── 构建日志 ────────────────────────────────────────────────
                BuildLogCard(
                    modifier    = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 220.dp),
                    logLines    = logLines,
                    scrollState = logScrollState,
                    context     = context
                )
            }
        }
    }
}

// ── Progress Card（重新设计：更现代的构建进度 UI）────────────────────────────
@Composable
private fun FirstBuildHintLine() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Timer,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "首次构建会初始化 Gradle 缓存，等待较久属正常；完成后会快很多。",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ProgressCard(
    isBuilding: Boolean,
    buildDone: Boolean,
    buildSuccess: Boolean,
    buildCancelled: Boolean,
    stepText: String,
    animatedProgress: Float,
    progress: Int,
    projectName: String,
    onInterrupt: () -> Unit,
) {
    val successGreen = Color(0xFF3FB950)
    val barColor = when {
        buildSuccess -> successGreen
        buildCancelled -> MaterialTheme.colorScheme.tertiary
        buildDone    -> MaterialTheme.colorScheme.error
        else         -> MaterialTheme.colorScheme.primary
    }
    // 卡片背景色随状态渐变
    val cardBgColor = when {
        buildSuccess -> successGreen.copy(alpha = 0.06f)
        buildCancelled -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.16f)
        buildDone    -> MaterialTheme.colorScheme.error.copy(alpha = 0.06f)
        isBuilding   -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        else         -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    }

    ExpressiveCard(
        modifier = Modifier.fillMaxWidth(),
        shape    = RoundedCornerShape(16.dp),
        colors   = CardDefaults.cardColors(containerColor = cardBgColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {

            // ── 顶部：项目名 + 状态图标 ─────────────────────────────────────
            Row(
                modifier          = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text       = projectName,
                        style      = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines   = 1,
                        overflow   = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    // 步骤文字用 AnimatedContent 实现滚动切换
                    AnimatedContent(
                        targetState = stepText,
                        transitionSpec = { VdsMotion.fadeContent },
                        label = "step_text"
                    ) { text ->
                        Text(
                            text     = text,
                            style    = MaterialTheme.typography.bodySmall,
                            color    = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                // 状态图标区域
                Box(
                    modifier         = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isBuilding -> ExpressiveLoadingIndicator(
                            modifier = Modifier.size(34.dp),
                            color = barColor,
                        )
                        buildSuccess -> Box(
                            modifier         = Modifier
                                .size(36.dp)
                                .background(successGreen.copy(alpha = 0.15f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint     = successGreen,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        buildCancelled -> Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(MaterialTheme.colorScheme.tertiaryContainer, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Stop,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        buildDone -> Box(
                            modifier         = Modifier
                                .size(36.dp)
                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = null,
                                tint     = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        else -> Box(modifier = Modifier.size(36.dp))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // ── 进度条 ──────────────────────────────────────────────────────
            ExpressiveWavyProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier.fillMaxWidth(),
                color = barColor,
                trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
            )

            AnimatedVisibility(
                visible = isBuilding,
                enter = VdsMotion.fadeEnter + expandVertically(),
                exit = VdsMotion.fadeExit + shrinkVertically(),
            ) {
                Column {
                    Spacer(Modifier.height(10.dp))
                    ExpressiveOutlinedButton(
                        onClick = onInterrupt,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("中断构建", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // ── 进度数值 ────────────────────────────────────────────────────
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment     = Alignment.CenterVertically
            ) {
                Text(
                    text  = if (isBuilding) "构建中…" else if (buildDone) (if (buildSuccess) "构建完成" else "构建失败") else "等待",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AnimatedContent(
                    targetState = progress,
                    transitionSpec = { VdsMotion.fadeContent },
                    label = "progress_pct"
                ) { pct ->
                    Text(
                        text       = "$pct%",
                        style      = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color      = barColor
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BuildStatsSheet(
    elapsedText: String,
    remainingText: String,
    progress: Int,
    memoryUsage: MemoryUsage,
    memoryLimitMb: String,
    recommendedHeapMb: Int,
    deviceTotalRamMb: Int,
    maxHeapMb: Int,
    isBuilding: Boolean,
    releaseHint: Boolean,
    onMemoryLimitChange: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val limitBytes = memoryLimitMb.toLongOrNull()?.times(1_048_576L) ?: 0L
    val overLimit = limitBytes > 0L && memoryUsage.used > limitBytes
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("构建状态", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("后台构建会话，可离开页面后继续运行", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            ExpressiveCard(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    BuildRuntimeInfoRow("当前进度", "$progress%")
                    BuildRuntimeInfoRow("当前耗时", elapsedText)
                    BuildRuntimeInfoRow("预计剩余", if (isBuilding) remainingText else "已完成")
                    BuildRuntimeInfoRow("真实内存", formatMemoryUsage(memoryUsage))
                    BuildRuntimeInfoRow("构建堆上限", "-Xmx${memoryLimitMb}m（推荐 ${recommendedHeapMb}m）")
                    if (releaseHint) {
                        Text(
                            text = "Release/R8 正式打包阶段耗时波动更大，预计剩余仅作为趋势参考。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }

            OutlinedTextField(
                value = memoryLimitMb,
                onValueChange = onMemoryLimitChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("构建堆上限 MB") },
                supportingText = {
                    Text(
                        if (overLimit) {
                            "当前 App 内存已超过该值，可继续增大构建堆"
                        } else {
                            "Gradle/R8 的 JVM 堆（-Xmx）。本机 ${formatDeviceRam(deviceTotalRamMb)}，推荐 ${recommendedHeapMb} MB，" +
                                "上限 ${maxHeapMb} MB"
                        }
                    )
                },
                isError = overLimit,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        }
    }
}

@Composable
private fun BuildRuntimeInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
    }
}

// ── Result Card ──────────────────────────────────────────────────────────────
@Composable
private fun ResultCard(
    buildSuccess: Boolean,
    buildCancelled: Boolean,
    packagingMode: ApkPackagingMode,
    resultMsg: String,
    outputApk: File?,
    failureLogFile: File?,
    apkExists: Boolean,
    autoDelete: Boolean,
    buildElapsed: Long,
    onInstall: (File) -> Unit,
    onShare: (File) -> Unit,
    onShareFailureLog: (File) -> Unit,
    onDelete: (File) -> Unit,
    onRebuild: () -> Unit
) {
    val successGreen = Color(0xFF3FB950)
    val borderColor = when {
        buildSuccess -> successGreen.copy(alpha = 0.22f)
        buildCancelled -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.28f)
        else -> MaterialTheme.colorScheme.error.copy(alpha = 0.28f)
    }

    ExpressiveCard(
        modifier  = Modifier.fillMaxWidth(),
        shape     = RoundedCornerShape(16.dp),
        colors    = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        border    = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {

            // ── 标题行 ──────────────────────────────────────────────────────
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = when {
                        buildSuccess -> successGreen.copy(alpha = 0.12f)
                        buildCancelled -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                buildSuccess -> Icons.Default.Check
                                buildCancelled -> Icons.Default.Stop
                                else -> Icons.Default.Close
                            },
                            contentDescription = null,
                            tint = when {
                                buildSuccess -> successGreen
                                buildCancelled -> MaterialTheme.colorScheme.tertiary
                                else -> MaterialTheme.colorScheme.error
                            },
                            modifier           = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = when {
                        buildCancelled -> "${packagingModeLabel(packagingMode)}已中断"
                        buildSuccess -> "打包成功"
                        else -> "打包失败"
                    },
                    style      = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        buildSuccess -> Color(0xFF2EA043)
                        buildCancelled -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.error
                    },
                    modifier   = Modifier.weight(1f)
                )
                // 耗时标签
                if (buildElapsed > 0) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    ) {
                        Row(
                            modifier          = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Timer, contentDescription = null,
                                modifier = Modifier.size(10.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text  = formatDuration(buildElapsed),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }

            if (resultMsg.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text  = resultMsg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (buildSuccess) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    lineHeight = 16.sp,
                    maxLines = if (buildSuccess) 3 else 5,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // ── APK 信息（成功时） ──────────────────────────────────────────
            if (buildSuccess && outputApk != null) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = borderColor)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
                    Icon(
                        Icons.Default.Folder,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp).padding(top = 1.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = outputApk.absolutePath,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            fontFamily = FontFamily.Monospace
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val exists = apkExists && outputApk.exists()
                            if (exists) Text(formatFileSize(outputApk.length()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (exists) "文件存在" else "文件已删除",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (exists) successGreen else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }

                // ── 操作按钮 ────────────────────────────────────────────────
                Spacer(Modifier.height(12.dp))

                if (apkExists && outputApk.exists()) {
                    // 主操作：安装 + 分享 并排
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExpressiveButton(
                            onClick  = { onInstall(outputApk) },
                            modifier = Modifier.weight(1f),
                            shape    = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text       = if (autoDelete) "安装并删除" else "安装",
                                fontWeight = FontWeight.SemiBold,
                                fontSize   = 13.sp
                            )
                        }
                        ExpressiveOutlinedButton(
                            onClick  = { onShare(outputApk) },
                            modifier = Modifier.weight(1f),
                            shape    = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("分享", fontSize = 13.sp)
                        }
                    }

                    // 次操作：手动删除
                    if (!autoDelete) {
                        Spacer(Modifier.height(6.dp))
                        ExpressiveButton(
                            onClick  = { onDelete(outputApk) },
                            modifier = Modifier.fillMaxWidth(),
                            shape    = RoundedCornerShape(10.dp),
                            border   = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.42f)),
                            colors   = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                contentColor   = MaterialTheme.colorScheme.error
                            ),
                            elevation = null
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("删除安装包", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                } else {
                    // APK 已被删除：只显示提示
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape    = RoundedCornerShape(8.dp),
                        color    = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Text(
                            text     = "安装包已删除，如需安装请重新构建",
                            style    = MaterialTheme.typography.labelSmall,
                            color    = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            // ── 失败操作：重新构建 + 完整日志分享并排 ─────────────────────────
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ExpressiveButton(
                    onClick = onRebuild,
                    modifier = if (!buildSuccess && failureLogFile != null) Modifier.weight(1f) else Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    elevation = null
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("重新构建", fontWeight = FontWeight.SemiBold)
                }
                if (!buildSuccess && failureLogFile != null) {
                    ExpressiveOutlinedButton(
                        onClick = { onShareFailureLog(failureLogFile) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("分享日志", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
    }
}

// ── Build Log Card ───────────────────────────────────────────────────────────
@Composable
private fun BuildLogCard(
    modifier: Modifier,
    logLines: List<String>,
    scrollState: androidx.compose.foundation.ScrollState,
    context: Context
) {
    ExpressiveCard(
        modifier = modifier.fillMaxWidth(),
        colors   = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border   = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        shape    = RoundedCornerShape(22.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)
        ) {
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment     = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text       = "构建日志",
                        style      = MaterialTheme.typography.labelMedium,
                        color      = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (logLines.isNotEmpty()) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        ) {
                            Text(
                                text       = "${logLines.size}",
                                style      = MaterialTheme.typography.labelSmall,
                                color      = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier   = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (logLines.isNotEmpty()) {
                    IconButton(
                        onClick  = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("build_log", logLines.joinToString("\n")))
                            Toast.makeText(context, "日志已复制到剪贴板", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = "复制日志",
                            tint     = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Surface(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (logLines.isEmpty()) {
                        EmptyBuildLogHint()
                    } else {
                        logLines.forEachIndexed { index, line -> LogLineItem(index + 1, line) }
                    }
                }
            }
        }
    }
}

// ── Log Line ─────────────────────────────────────────────────────────────────
@Composable
private fun LogLineItem(lineNumber: Int, line: String) {
    val parsed = parseBuildLogLine(line)
    val toneColor = when (parsed.tone) {
        BuildLogTone.Success -> LogColorSuccess
        BuildLogTone.Error -> LogColorError
        BuildLogTone.Warning -> LogColorWarn
        BuildLogTone.Info -> LogColorInfo
        BuildLogTone.Detail -> LogColorDim
        BuildLogTone.Default -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val background = when (parsed.tone) {
        BuildLogTone.Success -> toneColor.copy(alpha = 0.08f)
        BuildLogTone.Error -> toneColor.copy(alpha = 0.09f)
        BuildLogTone.Warning -> toneColor.copy(alpha = 0.09f)
        BuildLogTone.Info -> toneColor.copy(alpha = 0.07f)
        BuildLogTone.Detail -> toneColor.copy(alpha = 0.04f)
        BuildLogTone.Default -> Color.Transparent
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = background
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(
                text = lineNumber.toString().padStart(3, '0'),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.width(30.dp)
            )
            Text(
                text = parsed.message,
                style = MaterialTheme.typography.bodySmall,
                color = if (parsed.tone == BuildLogTone.Default) MaterialTheme.colorScheme.onSurface else toneColor,
                lineHeight = 14.sp,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun EmptyBuildLogHint() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text("等待构建事件", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BuildModeSettingsDialog(
    projectType: ProjectType,
    packagingMode: ApkPackagingMode,
    resourceMode: WebResourceMode,
    buildVariant: BuildVariant,
    isBuilding: Boolean,
    onApply: (ApkPackagingMode, WebResourceMode, BuildVariant) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftPackagingMode by remember { mutableStateOf(packagingMode) }
    var draftResourceMode by remember { mutableStateOf(resourceMode) }
    var draftBuildVariant by remember { mutableStateOf(buildVariant) }
    val capabilities = PackagingCapabilities.forProjectType(projectType)
    val normalizedDraftResourceMode = normalizedResourceMode(projectType, draftPackagingMode, draftResourceMode)
    val changed = draftPackagingMode != packagingMode ||
        normalizedDraftResourceMode != normalizedResourceMode(projectType, packagingMode, resourceMode) ||
        draftBuildVariant != buildVariant
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("打包模式", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("控制本次构建的打包方式、资源载荷和 Debug/Release", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(22.dp))
            ModeOptionGroup(icon = Icons.Default.Folder, title = "打包方式") {
                ModeRadioRow(
                    title = "普通套壳打包",
                    description = "内置壳 APK 注入资源，适合快速出包",
                    badge = "快速",
                    selected = draftPackagingMode == ApkPackagingMode.SHELL,
                    enabled = capabilities.ordinaryPackaging,
                    onClick = {
                        draftPackagingMode = ApkPackagingMode.SHELL
                        draftResourceMode = normalizedResourceMode(projectType, draftPackagingMode, draftResourceMode)
                    }
                )
                ModeRadioRow(
                    title = "编译打包",
                    description = "私有壳工程 Gradle 编译，支持 dex/so 加密资源",
                    badge = "完整",
                    selected = draftPackagingMode == ApkPackagingMode.COMPILE,
                    enabled = capabilities.compilePackaging,
                    onClick = {
                        draftPackagingMode = ApkPackagingMode.COMPILE
                        draftResourceMode = normalizedResourceMode(projectType, draftPackagingMode, draftResourceMode)
                    }
                )
            }

            Spacer(Modifier.height(12.dp))
            ModeOptionGroup(icon = Icons.Default.Security, title = "资源模式") {
                ModeRadioRow(
                    title = "编译进 APK assets",
                    description = "兼容性最高，启动速度最快",
                    badge = "兼容",
                    selected = normalizedDraftResourceMode == WebResourceMode.BUNDLED_ASSETS,
                    onClick = { draftResourceMode = WebResourceMode.BUNDLED_ASSETS }
                )
                ModeRadioRow(
                    title = "加密写入 dex",
                    description = if (projectType == ProjectType.NODEJS) "Node.js 运行时需要可执行文件和 assets 目录，暂不支持写入 dex" else "压缩、AES-GCM、随机 IV、路径混淆",
                    badge = "保护",
                    selected = draftPackagingMode == ApkPackagingMode.COMPILE && normalizedDraftResourceMode == WebResourceMode.DEX_ENCRYPTED,
                    enabled = capabilities.dexProtection && draftPackagingMode == ApkPackagingMode.COMPILE,
                    onClick = { draftResourceMode = WebResourceMode.DEX_ENCRYPTED }
                )
                ModeRadioRow(
                    title = "加密写入 so",
                    description = if (projectType == ProjectType.NODEJS) "Node.js 运行时需要可执行文件和 assets 目录，暂不支持写入 so" else "加密资源编译进 ELF，首次构建需要 Android NDK",
                    badge = "增强",
                    selected = draftPackagingMode == ApkPackagingMode.COMPILE && normalizedDraftResourceMode == WebResourceMode.SO_ENCRYPTED,
                    enabled = capabilities.soProtection && draftPackagingMode == ApkPackagingMode.COMPILE,
                    onClick = { draftResourceMode = WebResourceMode.SO_ENCRYPTED }
                )
            }

            Spacer(Modifier.height(12.dp))
            ModeOptionGroup(icon = Icons.Default.PlayArrow, title = "编译类型") {
                BuildVariant.entries.forEach { variant ->
                    ModeRadioRow(
                        title = variant.label,
                        description = variant.description,
                        badge = variant.badge,
                        selected = draftBuildVariant == variant,
                        enabled = draftPackagingMode == ApkPackagingMode.COMPILE,
                        onClick = { draftBuildVariant = variant }
                    )
                }
            }

            if (isBuilding && changed) {
                Text(
                    text = "应用后会中断当前构建，新设置将在重新构建时生效。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.height(8.dp))
            }
            ExpressiveButton(
                onClick = { onApply(draftPackagingMode, normalizedDraftResourceMode, draftBuildVariant) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(if (changed) "应用设置" else "完  成", fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun normalizedResourceMode(projectType: ProjectType, packagingMode: ApkPackagingMode, resourceMode: WebResourceMode): WebResourceMode =
    normalizePackagingConfig(projectType, packagingMode, resourceMode, false).resourceMode

@Composable
private fun ModeRadioRow(
    title: String,
    description: String,
    badge: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val alpha = if (enabled) 1f else 0.48f
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f) else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp).alpha(alpha),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.size(22.dp)
            ) {
                if (selected) Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Surface(shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Text(badge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp))
                    }
                }
                Text(description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ModeOptionGroup(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    ExpressiveCard(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

// ── Settings Dialog（MD3 原生 ModalBottomSheet）──────────────────────────────
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BuildSettingsDialog(
    signingScheme: ApkSigningScheme,
    autoInstall: Boolean,
    autoDelete: Boolean,
    gradleBuildCache: Boolean,
    gradleParallel: Boolean,
    gradleConfigurationCache: Boolean,
    gradleDaemon: Boolean,
    gradleOffline: Boolean,
    memoryLimitMb: String,
    recommendedHeapMb: Int,
    deviceTotalRamMb: Int,
    maxHeapMb: Int,
    onSigningSchemeChange: (ApkSigningScheme) -> Unit,
    onAutoInstallChange: (Boolean) -> Unit,
    onAutoDeleteChange: (Boolean) -> Unit,
    onGradleBuildCacheChange: (Boolean) -> Unit,
    onGradleParallelChange: (Boolean) -> Unit,
    onGradleConfigurationCacheChange: (Boolean) -> Unit,
    onGradleDaemonChange: (Boolean) -> Unit,
    onGradleOfflineChange: (Boolean) -> Unit,
    onMemoryLimitChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val recommended       = ApkSigningScheme.getRecommended()
    val recommendedReason = ApkSigningScheme.getRecommendedReason()
    val sheetState        = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState       = sheetState,
        shape            = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            // ── 标题 ────────────────────────────────────────────────────────
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape    = CircleShape,
                    color    = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = null,
                            tint     = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "构建设置",
                        style      = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text  = "设置持久保存，下次进入依然有效",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            // ── 签名方案 ─────────────────────────────────────────────────────
            SettingsSectionLabel(icon = Icons.Default.Security, title = "签名方案")
            Spacer(Modifier.height(8.dp))

            // 推荐提示
            Surface(
                shape    = RoundedCornerShape(10.dp),
                color    = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier          = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = null,
                        tint     = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text       = "推荐：${recommended.shortName}",
                            style      = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color      = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text  = recommendedReason,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            ApkSigningScheme.values().forEach { scheme ->
                SigningSchemeRow(
                    scheme        = scheme,
                    selected      = signingScheme == scheme,
                    isRecommended = scheme == recommended,
                    onClick       = { onSigningSchemeChange(scheme) }
                )
            }

            Spacer(Modifier.height(20.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(16.dp))

            SettingsSectionLabel(icon = Icons.Default.Timer, title = "构建速度优化")
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = memoryLimitMb,
                onValueChange = onMemoryLimitChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Gradle JVM 堆上限 MB") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                supportingText = {
                    val typed = memoryLimitMb.toIntOrNull()
                    val effective = typed?.coerceIn(BuildHeapAdvisor.MIN_HEAP_MB, maxHeapMb)
                    Text(
                        if (typed != null && effective != null && typed != effective) {
                            "本机 ${formatDeviceRam(deviceTotalRamMb)}，推荐 ${recommendedHeapMb} MB；" +
                                "实际生效 -Xmx${effective}m（可填 ${BuildHeapAdvisor.MIN_HEAP_MB}-${maxHeapMb}）"
                        } else {
                            "本机 ${formatDeviceRam(deviceTotalRamMb)}，推荐 ${recommendedHeapMb} MB，上限 ${maxHeapMb} MB；仅编译打包生效"
                        }
                    )
                }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { onMemoryLimitChange(recommendedHeapMb.toString()) }) {
                    Text("使用推荐值 -Xmx${recommendedHeapMb}m")
                }
            }
            Spacer(Modifier.height(10.dp))
            SettingsSwitchRow(
                icon = Icons.Default.Speed,
                title = "Gradle 构建缓存",
                description = "复用任务输出，推荐开启",
                checked = gradleBuildCache,
                onCheckedChange = onGradleBuildCacheChange
            )
            SettingsSwitchRow(
                icon = Icons.Default.Build,
                title = "并行构建",
                description = "独立任务并行执行",
                checked = gradleParallel,
                onCheckedChange = onGradleParallelChange
            )
            SettingsSwitchRow(
                icon = Icons.Default.Memory,
                title = "配置缓存",
                description = "缓存配置阶段",
                checked = gradleConfigurationCache,
                onCheckedChange = onGradleConfigurationCacheChange
            )
            SettingsSwitchRow(
                icon = Icons.Default.Refresh,
                title = "Gradle Daemon",
                description = "保留后台 JVM 加速",
                checked = gradleDaemon,
                onCheckedChange = onGradleDaemonChange
            )
            SettingsSwitchRow(
                icon = Icons.Default.Storage,
                title = "离线构建",
                description = "仅使用本地依赖缓存",
                checked = gradleOffline,
                onCheckedChange = onGradleOfflineChange
            )

            Spacer(Modifier.height(20.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(16.dp))

            // ── 安装选项 ──────────────────────────────────────────────────────
            SettingsSectionLabel(icon = Icons.Default.InstallMobile, title = "安装选项")
            Spacer(Modifier.height(10.dp))

            SettingsSwitchRow(
                icon            = Icons.Default.PlayArrow,
                title           = "打包完成后自动安装",
                description     = "打包成功后直接唤起系统安装界面",
                checked         = autoInstall,
                onCheckedChange = onAutoInstallChange
            )
            Spacer(Modifier.height(4.dp))
            SettingsSwitchRow(
                icon            = Icons.Default.Delete,
                title           = "安装后自动删除安装包",
                description     = if (autoInstall)
                    "触发安装约 3.5 秒后自动删除 APK 文件"
                else
                    "需配合「自动安装」使用，或手动点击删除",
                checked         = autoDelete,
                dimmed          = !autoInstall,
                onCheckedChange = onAutoDeleteChange
            )

            // 提示
            if (!autoInstall && autoDelete) {
                Spacer(Modifier.height(4.dp))
                Surface(
                    shape    = RoundedCornerShape(6.dp),
                    color    = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text     = "💡 自动安装关闭时，可在结果卡片中手动点击「删除安装包」",
                        style    = MaterialTheme.typography.labelSmall,
                        color    = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            ExpressiveButton(
                onClick  = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                shape    = RoundedCornerShape(10.dp),
                enabled  = true
            ) {
                Text("完  成", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ── Small Composables ────────────────────────────────────────────────────────
@Composable
private fun SettingsSectionLabel(icon: ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector        = icon,
            contentDescription = null,
            tint               = MaterialTheme.colorScheme.primary,
            modifier           = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text       = title,
            style      = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color      = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun SigningSchemeRow(
    scheme: ApkSigningScheme,
    selected: Boolean,
    isRecommended: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text       = scheme.displayName,
                    style      = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
                if (isRecommended) {
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text     = "推荐",
                            style    = MaterialTheme.typography.labelSmall,
                            color    = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            fontSize = 9.sp
                        )
                    }
                }
            }
            Text(
                text  = scheme.description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    dimmed: Boolean = false,
    onCheckedChange: (Boolean) -> Unit
) {
    val alpha = if (dimmed) 0.5f else 1f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector        = icon,
            contentDescription = null,
            tint               = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
            modifier           = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text       = title,
                style      = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color      = LocalContentColor.current.copy(alpha = alpha)
            )
            Text(
                text  = description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)
            )
        }
        ExpressiveSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

// ── APK Actions ──────────────────────────────────────────────────────────────
private fun installApkInternal(context: Context, apkFile: File) {
    ApkInstallHelper.install(context, apkFile)
}

private fun shareApkInternal(context: Context, apkFile: File) {
    if (!apkFile.exists()) {
        Toast.makeText(context, "APK 文件已被删除，无法分享", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        context.startActivity(
            Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }, "分享 APK 到…").apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        )
    } catch (e: Exception) {
        Toast.makeText(context, "无法分享 APK：${e.message}", Toast.LENGTH_LONG).show()
    }
}

private fun shareBuildFailureLog(context: Context, logFile: File) {
    if (!logFile.isFile) {
        Toast.makeText(context, "错误日志文件不存在，请重新构建后再试", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", logFile)
        context.startActivity(
            Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "VisioDroid Studio 构建错误日志")
                putExtra(Intent.EXTRA_TEXT, "请查看附件中的完整构建错误日志。")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }, "分享错误日志到…").apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        )
    }.onFailure {
        Toast.makeText(context, "无法分享错误日志：${it.message}", Toast.LENGTH_LONG).show()
    }
}