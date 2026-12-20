package com.zfsn.visiodroidstudio.ui.editor

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zfsn.visiodroidstudio.ProjectType
import com.zfsn.visiodroidstudio.ProjectTypeResourceIcon
import com.zfsn.visiodroidstudio.PackagingCapabilities
import com.zfsn.visiodroidstudio.normalizePackagingConfig
import com.zfsn.visiodroidstudio.ProjectSigningCredentialStore
import com.zfsn.visiodroidstudio.SigningKeystoreValidator
import com.zfsn.visiodroidstudio.ProjectConfigSigningSanitizer
import com.zfsn.visiodroidstudio.ProjectIdentity
import com.zfsn.visiodroidstudio.AtomicProjectFiles
import com.zfsn.visiodroidstudio.PackagingConfigCodec
import com.zfsn.visiodroidstudio.PackagingConfigState
import com.zfsn.visiodroidstudio.PermissionConfigScreen
import com.zfsn.visiodroidstudio.rememberBrandingImagePicker
import com.zfsn.visiodroidstudio.writeBrandingImageAtomically
import com.zfsn.visiodroidstudio.clearBrandingImages
import com.zfsn.visiodroidstudio.ui.expressive.ExpressiveLoadingIndicator
import com.zfsn.visiodroidstudio.ui.motion.VdsMotion
import com.zfsn.visiodroidstudio.data.Orientation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import com.zfsn.visiodroidstudio.ApkPackagingMode
import com.zfsn.visiodroidstudio.WebResourceMode
import com.zfsn.visiodroidstudio.ShellStartupPerformanceMode
import com.zfsn.visiodroidstudio.nativebridge.NativeModuleConfig
import com.zfsn.visiodroidstudio.nativebridge.NativeModuleLanguage

// ══════════════════════════════════════════════════════════════════
//  品牌色 / 工具函数
// ══════════════════════════════════════════════════════════════════

private val ProjectType.brandColor: Color
    get() = when (this) {
        ProjectType.WEB     -> Color(0xFF2196F3)
        ProjectType.APK     -> Color(0xFF4CAF50)
        ProjectType.PHP     -> Color(0xFF777BB4)
        ProjectType.NODEJS -> Color(0xFF339933)
    }

private val statusBarColorSourceOptions = listOf(
    "auto" to "自动智能",
    "theme-color" to "网页主题色",
    "page-background" to "页面背景",
    "top-element" to "顶部元素",
    "project-color" to "项目主题色"
)

private val ProjectType.label: String
    get() = when (this) {
        ProjectType.WEB     -> "Web 项目"
        ProjectType.APK     -> "APK 项目"
        ProjectType.PHP     -> "PHP 项目"
        ProjectType.NODEJS -> "Node.js"
    }

private fun normalizedResourceMode(projectType: ProjectType, packagingMode: ApkPackagingMode, resourceMode: WebResourceMode): WebResourceMode =
    normalizePackagingConfig(projectType, packagingMode, resourceMode, false).resourceMode

private fun defaultSourceDirName(projectType: ProjectType): String = when (projectType) {
    ProjectType.APK, ProjectType.PHP -> "app"
    ProjectType.WEB -> "web"
    ProjectType.NODEJS -> "app"
}

private fun isProtectionSupported(projectType: ProjectType, packagingMode: ApkPackagingMode, resourceMode: WebResourceMode): Boolean =
    PackagingCapabilities.forProjectType(projectType).let {
        resourceMode == WebResourceMode.BUNDLED_ASSETS &&
            it.supportsPackaging(packagingMode) && it.supportsResourceMode(resourceMode)
    }

private fun normalizedVisualConfigState(projectType: ProjectType, state: VisualConfigState): VisualConfigState =
    state.copy(resourceMode = normalizedResourceMode(projectType, state.packagingMode, state.resourceMode))

// ══════════════════════════════════════════════════════════════════
//  统一动画规格（spring 弹性，丝滑无抖动）
// ══════════════════════════════════════════════════════════════════

private val sectionEnter: EnterTransition = VdsMotion.fadeEnter + expandVertically(expandFrom = Alignment.Top)

private val sectionExit: ExitTransition = VdsMotion.fadeExit + shrinkVertically(shrinkTowards = Alignment.Top)

/** 子面板（保护选项 / 签名选项）展开用稍紧的弹簧 */
private val subPanelEnter: EnterTransition = VdsMotion.fadeEnter + expandVertically(expandFrom = Alignment.Top)

private val subPanelExit: ExitTransition = VdsMotion.fadeExit + shrinkVertically(shrinkTowards = Alignment.Top)

// ══════════════════════════════════════════════════════════════════
//  JSON 读取 & 写入
// ══════════════════════════════════════════════════════════════════

private data class VisualConfigState(
    // 通用
    val appName: String = "MyApp",
    val packageName: String = "",
    val versionName: String = "1.0",
    val versionCode: String = "1",
    val minSdk: String = "26",
    val targetSdk: String = "36",
    val compileSdk: String = "36",
    val websiteUrl: String = "",
    val webSourcePath: String = "web",
    val entryFileName: String = "index.html",
    val iconPath: String = "",
    val splashImagePath: String = "",
    val packagingMode: ApkPackagingMode = ApkPackagingMode.COMPILE,
    val resourceMode: WebResourceMode = WebResourceMode.BUNDLED_ASSETS,
    val nativeModuleEnabled: Boolean = false,
    val nativeModuleAbis: List<String> = listOf(NativeModuleConfig.defaultAbi),
    val nativeModuleLanguage: NativeModuleLanguage = NativeModuleLanguage.C,
    val nativeSimpleProtectionEnabled: Boolean = false,

    // 显示行为
    val enableFullscreen: Boolean = false,
    val enableImmersive: Boolean = false,
    val enableKeepScreen: Boolean = false,
    val enableOrientationLock: Boolean = false,
    val enableCrashReport: Boolean = true,
    val selectedOrientation: Orientation = Orientation.AUTO,
    // 壳 APK 行为
    val enablePullToRefresh: Boolean = false,
    val enableLoadingAnimation: Boolean = false,
    val statusBarColor: String = "",
    val statusBarAutoAdapt: Boolean = statusBarColor.isBlank(),
    val statusBarColorSource: String = "auto",

    // 打包保护
    val enableProtection: Boolean = false,
    val enableAes: Boolean = true,
    val encryptionAlgorithm: String = "AES_256_GCM",
    val enableKeyTransform: Boolean = true,
    val enableMemoryOnly: Boolean = true,
    val enableAntiDebug: Boolean = false,
    val enableFilenameHash: Boolean = false,
    val enableJunkInjection: Boolean = false,
    val enableConfigObfuscate: Boolean = false,
    val enableJsObfuscate: Boolean = false,
    val enableIntegrityCheck: Boolean = false,
    val startupPerformanceMode: ShellStartupPerformanceMode = ShellStartupPerformanceMode.BALANCED,

    // 运行时保护
    val enableSignatureVerify: Boolean = true,
    val enableSignatureNative: Boolean = true,
    val enableSignatureKeyBinding: Boolean = true,
    val enableSignatureAntiHook: Boolean = true,
    val enableSignatureHwBinding: Boolean = false,
    val enableAntiDebugRuntime: Boolean = true,
    val enableEnvIntegrity: Boolean = true,
    val enableRootDetect: Boolean = false,
    val enableEmulatorDetect: Boolean = false,
    val enableHookDetect: Boolean = false,
    val enableScreenshotProtect: Boolean = false,
    val enableVpnProxyDetect: Boolean = false,
    val enableCloneAppDetect: Boolean = false,
    val enableSoSectionEncrypt: Boolean = false,
    val enableMemoryPageProtect: Boolean = false,
    val enableDexSoLinkage: Boolean = false,
    /** 自定义检测包名/特征，逗号分隔；由用户填写（仅打包时写入壳端 vds_config.json） */
    val customDetectList: String = "",

    // 签名
    val enableCustomSignature: Boolean = false,
    val keystoreAlias: String = "",
    // ★ FIX: 新增密码字段，保存/读取签名密钥密码
    val keystoreStorePwd: String = "",
    val keystoreKeyPwd: String = "",
    val keystoreFileUri: Uri? = null,
    val signingReference: String = "",
    val credentialError: String = "",

    // WebView 专属
    val enableJavaScript: Boolean = true,
    val enableDomStorage: Boolean = true,
    val enableZoom: Boolean = false,
    val enableCache: Boolean = true,
    val enableCookies: Boolean = true,
    val enableDatabase: Boolean = false,
    val enableGeolocation: Boolean = false,
    val enableMixedContent: Boolean = false,
    val enableFileAccess: Boolean = false,
    val enableContentAccess: Boolean = true,
    val enableFileAccessFromUrls: Boolean = false,
    val enableUniversalAccess: Boolean = false,
    val selectedUserAgent: String = "DEFAULT",
    val customUserAgent: String = "",
    val selectedPermissions: List<String> = emptyList(),

    // 壳安全策略
    val disableBackup: Boolean = true,
    val disableWebViewDebugging: Boolean = true,
    val disableProtectedFileAccess: Boolean = true,
    val blockViewSourceScheme: Boolean = true,
    val openExternalLinksInBrowser: Boolean = true,
    val noStoreProtectedResponses: Boolean = true,
    val enableSafeBrowsing: Boolean = true,
    val blockCleartextNetwork: Boolean = true,
    val enforceHttpsForRemote: Boolean = true,
    val blockIntentScheme: Boolean = true,
    val blockExternalDownloads: Boolean = false,
    val disableGeolocation: Boolean = true,
    val blockMixedContent: Boolean = true,

)

private data class VisualConfigLoadResult(
    val projectId: String,
    val state: VisualConfigState
)

private fun VisualConfigState.withStartupPerformanceMode(mode: ShellStartupPerformanceMode): VisualConfigState = when (mode) {
    ShellStartupPerformanceMode.BALANCED -> copy(startupPerformanceMode = mode)
    ShellStartupPerformanceMode.FAST -> copy(
        startupPerformanceMode = mode,
        enableRootDetect = false,
        enableEmulatorDetect = false,
        enableHookDetect = false,
        enableVpnProxyDetect = false,
        enableCloneAppDetect = false
    )
    ShellStartupPerformanceMode.FASTEST -> copy(
        startupPerformanceMode = mode,
        enableRootDetect = false,
        enableEmulatorDetect = false,
        enableHookDetect = false,
        enableVpnProxyDetect = false,
        enableCloneAppDetect = false,
        enableIntegrityCheck = false
    )
}

private fun readConfigFromFile(context: Context, file: File): VisualConfigState {
    if (!file.exists()) return VisualConfigState()
    return try {
        val rawJson = JSONObject(file.readText())
        val json = ProjectConfigSigningSanitizer.migrateAndSanitize(context, requireNotNull(file.parentFile), rawJson)
        if (json.toString() != rawJson.toString()) file.writeText(json.toString(2))
        val projectJson = File(file.parentFile, "project.json").takeIf { it.exists() }?.let { projectFile ->
            runCatching { JSONObject(projectFile.readText()) }.getOrNull()
        } ?: JSONObject()
        val display = json.optJSONObject("display") ?: JSONObject()
        val prot    = json.optJSONObject("packageProtection") ?: projectJson.optJSONObject("packageProtection") ?: JSONObject()
        val protOptions = prot.optJSONArray("options") ?: json.optJSONArray("protectionOptions") ?: projectJson.optJSONArray("protectionOptions")
        val hasProtOption: (String) -> Boolean = { name ->
            var found = false
            if (protOptions != null) {
                for (i in 0 until protOptions.length()) {
                    if (protOptions.optString(i, "").equals(name, ignoreCase = true)) {
                        found = true
                        break
                    }
                }
            }
            found
        }
        val sig     = json.optJSONObject("signature") ?: JSONObject()
        val wv      = json.optJSONObject("webviewSettings") ?: JSONObject()
        val policy  = json.optJSONObject("securityPolicy") ?: JSONObject()
        val projectType = runCatching {
            ProjectType.valueOf(json.optString("projectType", ProjectType.APK.name))
        }.getOrDefault(ProjectType.APK)
        val permissionList = buildList {
            json.optJSONArray("selectedPermissions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
        val ori     = runCatching {
            Orientation.valueOf(display.optString("selectedOrientation", "AUTO"))
        }.getOrDefault(Orientation.AUTO)
        val packaging = PackagingConfigCodec.readFrom(json)
        val packagingMode = packaging.packagingMode
        val resourceMode = normalizedResourceMode(projectType, packagingMode, packaging.resourceMode)
        val protectionSupported = isProtectionSupported(projectType, packagingMode, resourceMode)

        VisualConfigState(
            appName              = json.optString("appName", "MyApp"),
            packageName          = json.optString("packageName", ""),
            versionName          = json.optString("versionName", "1.0"),
            versionCode          = json.optInt("versionCode", 1).toString(),
            minSdk               = json.optInt("minSdk", 26).coerceIn(26, 36).toString(),
            targetSdk            = json.optInt("targetSdk", 36).coerceIn(maxOf(33, json.optInt("minSdk", 26).coerceIn(26, 36)), 36).toString(),
            compileSdk           = "36",
            websiteUrl           = json.optString("websiteUrl", ""),
            webSourcePath        = json.optString("webSourcePath", defaultSourceDirName(projectType)),
            entryFileName        = json.optString("entryFileName", "index.html"),
            iconPath             = json.optString("iconPath", ""),
            splashImagePath      = json.optString("splashImagePath", ""),
            packagingMode        = packagingMode,
            resourceMode         = resourceMode,
            nativeModuleEnabled  = NativeModuleConfig.readEnabled(json),
            nativeModuleAbis     = NativeModuleConfig.readAbis(json),
            nativeModuleLanguage = NativeModuleConfig.readLanguage(json),
            nativeSimpleProtectionEnabled = NativeModuleConfig.readSimpleProtectionEnabled(json),

            enableFullscreen     = display.optBoolean("enableFullscreenMode", false),
            enableImmersive      = display.optBoolean("enableImmersiveMode", false),
            enableKeepScreen     = display.optBoolean("enableKeepScreenOn", false),
            enableOrientationLock= display.optBoolean("enableOrientationLock", false),
            enableCrashReport    = display.optBoolean("enableCrashReport", json.optBoolean("enableCrashReport", true)),
            selectedOrientation  = ori,
            enablePullToRefresh  = display.optBoolean("enablePullToRefresh", false),
            enableLoadingAnimation = display.optBoolean("enableLoadingAnimation", false),
            statusBarColor       = display.optString("statusBarColor", ""),
            statusBarAutoAdapt   = display.optBoolean("statusBarAutoAdapt", display.optString("statusBarColor", "").isBlank()),
            statusBarColorSource = display.optString("statusBarColorSource", "auto"),

            enableProtection     = protectionSupported && prot.optBoolean("enabled", json.optBoolean("enablePackageProtection", projectJson.optBoolean("enablePackageProtection", false))),
            enableAes            = prot.optBoolean("enabled", false) || prot.optBoolean("aesEncryption", true),
            encryptionAlgorithm  = "AES_256_GCM",
            enableKeyTransform   = prot.optBoolean("keyTransform", true),
            enableMemoryOnly     = prot.optBoolean("memoryOnly", true),
            enableAntiDebug      = false,
            enableFilenameHash   = hasProtOption("FILENAME_HASH") || prot.optBoolean("filenameHash", false),
            enableJunkInjection  = false,
            enableConfigObfuscate = false,
            enableJsObfuscate    = false,
            enableIntegrityCheck = prot.optBoolean("integrityCheck", hasProtOption("INTEGRITY_CHECK")),
            startupPerformanceMode = ShellStartupPerformanceMode.fromName(json.optString("startupPerformanceMode", "BALANCED")),

            enableSignatureVerify = prot.optBoolean("signatureVerify", hasProtOption("SIGNATURE_VERIFY")),
            // 旧配置没有这些细分字段：若当时已开启签名校验，按“保持原有强度”回填为开启。
            enableSignatureNative = prot.optBoolean(
                "signatureNativeVerify",
                prot.optBoolean("signatureVerify", false) || hasProtOption("SIGNATURE_NATIVE_VERIFY")
            ),
            enableSignatureKeyBinding = prot.optBoolean(
                "signatureKeyBinding",
                prot.optBoolean("signatureVerify", false) || hasProtOption("SIGNATURE_KEY_BINDING")
            ),
            enableSignatureAntiHook = prot.optBoolean(
                "signatureAntiHook",
                prot.optBoolean("signatureVerify", false) || hasProtOption("SIGNATURE_ANTI_HOOK")
            ),
            enableSignatureHwBinding = prot.optBoolean(
                "signatureHwBinding",
                hasProtOption("SIGNATURE_HW_BINDING")
            ),
            enableAntiDebugRuntime = prot.optBoolean(
                "antiDebugRuntime",
                prot.optBoolean("signatureVerify", false) || hasProtOption("ANTI_DEBUG_RUNTIME")
            ),
            enableEnvIntegrity = prot.optBoolean(
                "envIntegrity",
                prot.optBoolean("signatureVerify", false) || hasProtOption("ENV_INTEGRITY")
            ),
            enableRootDetect     = prot.optBoolean("rootDetect", hasProtOption("ROOT_DETECT")),
            enableEmulatorDetect = prot.optBoolean("emulatorDetect", hasProtOption("EMULATOR_DETECT")),
            enableHookDetect     = prot.optBoolean("hookDetect", hasProtOption("HOOK_DETECT")),
            enableScreenshotProtect = prot.optBoolean("screenshotProtect", hasProtOption("SCREENSHOT_PROTECT")),
            enableVpnProxyDetect = prot.optBoolean("vpnProxyDetect", hasProtOption("VPN_PROXY_DETECT")),
            enableCloneAppDetect = prot.optBoolean("cloneAppDetect", hasProtOption("CLONE_APP_DETECT")),
            enableSoSectionEncrypt = prot.optBoolean("soSectionEncrypt", hasProtOption("SO_SECTION_ENCRYPT")),
            enableMemoryPageProtect = prot.optBoolean("memoryPageProtect", hasProtOption("MEMORY_PAGE_PROTECT")),
            enableDexSoLinkage = prot.optBoolean("dexSoLinkage", hasProtOption("DEX_SO_LINKAGE")),
            customDetectList = prot.optString("customDetectList", ""),

            enableCustomSignature= sig.optBoolean("enableCustomSignature", false),
            keystoreAlias        = sig.optString("keystoreAlias", ""),
            // ★ FIX: 读取签名密码字段
            keystoreStorePwd     = sig.optString("keystoreStorePwd", ""),
            keystoreKeyPwd       = sig.optString("keystoreKeyPwd", ""),
            keystoreFileUri      = sig.optString("keystoreFileUri", "")
                .takeIf { it.startsWith("content:") || it.startsWith("file:") }
                ?.let(Uri::parse),
            signingReference     = sig.optString("signingReference", ""),
            credentialError      = if (sig.optString("credentialStatus") == "needs_reselection") "签名凭据损坏，请重新选择或关闭" else "",

            enableJavaScript     = wv.optBoolean("enableJavaScript", true),
            enableDomStorage     = wv.optBoolean("enableDomStorage", true),
            enableZoom           = wv.optBoolean("enableWebViewZoom", false),
            enableCache          = wv.optBoolean("enableCache", true),
            enableCookies        = wv.optBoolean("enableCookies", true),
            enableDatabase       = wv.optBoolean("enableDatabase", false),
            enableGeolocation    = wv.optBoolean("enableGeolocation", false),
            enableMixedContent   = wv.optBoolean("enableMixedContent", false),
            enableFileAccess     = wv.optBoolean("enableFileAccess", false),
            enableContentAccess  = wv.optBoolean("enableContentAccess", true),
            enableFileAccessFromUrls = wv.optBoolean("enableFileAccessFromFileURLs", false),
            enableUniversalAccess= wv.optBoolean("enableUniversalAccessFromFileURLs", false),
            selectedUserAgent    = wv.optString("selectedUserAgent", "DEFAULT"),
            customUserAgent      = wv.optString("customUserAgent", ""),
            selectedPermissions  = permissionList,
            disableBackup = policy.optBoolean("disableBackup", true),
            disableWebViewDebugging = policy.optBoolean("disableWebViewDebugging", true),
            disableProtectedFileAccess = policy.optBoolean("disableProtectedFileAccess", true),
            blockViewSourceScheme = policy.optBoolean("blockViewSourceScheme", true),
            openExternalLinksInBrowser = policy.optBoolean("openExternalLinksInBrowser", true),
            noStoreProtectedResponses = policy.optBoolean("noStoreProtectedResponses", true),
            enableSafeBrowsing = policy.optBoolean("enableSafeBrowsing", true),
            blockCleartextNetwork = policy.optBoolean("blockCleartextNetwork", true),
            enforceHttpsForRemote = policy.optBoolean("enforceHttpsForRemote", true),
            blockIntentScheme = policy.optBoolean("blockIntentScheme", true),
            blockExternalDownloads = policy.optBoolean("blockExternalDownloads", false),
            disableGeolocation = policy.optBoolean("disableGeolocation", true),
            blockMixedContent = policy.optBoolean("blockMixedContent", true),

        )
    } catch (_: Exception) {
        VisualConfigState()
    }
}

private fun existingJson(file: File): JSONObject =
    if (file.exists()) runCatching { JSONObject(file.readText()) }.getOrDefault(JSONObject()) else JSONObject()

private fun updateWebBasicFields(json: JSONObject, state: VisualConfigState, projectId: String): JSONObject {
    ProjectIdentity.put(json, projectId)
    json.put("projectType", ProjectType.WEB.name)
    json.put("appName", state.appName)
    json.put("versionName", state.versionName)
    json.put("lastModified", System.currentTimeMillis())
    return ProjectConfigSigningSanitizer.sanitize(json)
}

private fun buildConfigJson(file: File, state: VisualConfigState, projectType: ProjectType, projectId: String): JSONObject {
    if (projectType == ProjectType.WEB) {
        return updateWebBasicFields(existingJson(file), state, projectId)
    }
    val json = JSONObject()
    ProjectIdentity.put(json, projectId)
    val normalizedMode = normalizedResourceMode(projectType, state.packagingMode, state.resourceMode)
    val protectionSupported = isProtectionSupported(projectType, state.packagingMode, normalizedMode)
    val protectionEnabled = state.enableProtection && protectionSupported
    PackagingConfigCodec.writeInto(json, PackagingConfigState(projectType, state.packagingMode, normalizedMode, protectionEnabled))
    NativeModuleConfig.writeInto(json, state.nativeModuleEnabled, state.nativeModuleAbis, state.nativeSimpleProtectionEnabled, state.nativeModuleLanguage)

    val typeStr = projectType.name
    json.put("projectType", typeStr)
    json.put("appName",     state.appName)
    json.put("versionName", state.versionName)

    if (projectType != ProjectType.WEB) {
        json.put("packageName", state.packageName)
        json.put("versionCode", state.versionCode.toIntOrNull() ?: 1)
        val minSdk = state.minSdk.toIntOrNull()?.coerceIn(26, 36) ?: 26
        val targetSdk = state.targetSdk.toIntOrNull()?.coerceIn(maxOf(33, minSdk), 36) ?: 36
        val compileSdk = 36
        json.put("minSdk", minSdk)
        json.put("targetSdk", targetSdk)
        json.put("compileSdk", compileSdk)
    }
    if (projectType == ProjectType.NODEJS) {
        json.put("websiteUrl", state.websiteUrl)
    }
    json.put("webSourcePath", state.webSourcePath.trim().trimEnd('/'))
    json.put("entryFileName", state.entryFileName.trim().trimStart('/'))
    json.put("iconPath", state.iconPath.trim())
    json.put("splashImagePath", state.splashImagePath.trim())
    if (projectType != ProjectType.WEB) {
        json.put("startupPerformanceMode", state.startupPerformanceMode.name)
        json.put("selectedPermissions", JSONArray().apply {
            state.selectedPermissions.distinct().sorted().forEach { put(it) }
        })
    }

    // display（APK / Node.js / WEB→APK 均写入）
    val display = JSONObject().apply {
        put("enableFullscreenMode",  state.enableFullscreen)
        put("enableImmersiveMode",   state.enableImmersive)
        put("enableKeepScreenOn",    state.enableKeepScreen)
        put("enableOrientationLock", state.enableOrientationLock)
        put("enableCrashReport",     state.enableCrashReport)
        put("selectedOrientation",   state.selectedOrientation.name)
        put("enablePullToRefresh",   state.enablePullToRefresh)
        put("enableLoadingAnimation", state.enableLoadingAnimation)
        put("statusBarColor",         state.statusBarColor.trim())
        put("statusBarAutoAdapt",     state.statusBarAutoAdapt)
        put("statusBarColorSource",   state.statusBarColorSource)
    }
    if (projectType != ProjectType.WEB) {
        json.put("display", display)
    }

    // packageProtection
    val aesEnabled = protectionEnabled
    val prot = JSONObject().apply {
        put("enabled",          protectionEnabled)
        put("options", JSONArray().apply {
            if (protectionEnabled) {
                put("AES_256_GCM")
                if (state.enableKeyTransform) put("KEY_DERIVATION")
                if (state.enableMemoryOnly) put("MEMORY_ONLY")
                if (state.enableFilenameHash) put("FILENAME_HASH")
                if (state.enableIntegrityCheck) put("INTEGRITY_CHECK")
            }
            // 运行时检测独立于资源加密：DEX/SO 模式下也可单独开关。
            if (state.enableSignatureVerify) put("SIGNATURE_VERIFY")
            if (state.enableSignatureVerify && state.enableSignatureNative) put("SIGNATURE_NATIVE_VERIFY")
            if (state.enableSignatureVerify && state.enableSignatureKeyBinding) put("SIGNATURE_KEY_BINDING")
            if (state.enableSignatureVerify && state.enableSignatureAntiHook) put("SIGNATURE_ANTI_HOOK")
            if (state.enableSignatureVerify && state.enableSignatureHwBinding) put("SIGNATURE_HW_BINDING")
            if (state.enableAntiDebugRuntime) put("ANTI_DEBUG_RUNTIME")
        if (state.enableEnvIntegrity) put("ENV_INTEGRITY")
            if (state.enableEnvIntegrity) put("ENV_INTEGRITY")
            if (state.enableRootDetect) put("ROOT_DETECT")
            if (state.enableEmulatorDetect) put("EMULATOR_DETECT")
            if (state.enableHookDetect) put("HOOK_DETECT")
            if (state.enableScreenshotProtect) put("SCREENSHOT_PROTECT")
            if (state.enableVpnProxyDetect) put("VPN_PROXY_DETECT")
            if (state.enableCloneAppDetect) put("CLONE_APP_DETECT")
        if (state.enableSoSectionEncrypt) put("SO_SECTION_ENCRYPT")
        if (state.enableMemoryPageProtect) put("MEMORY_PAGE_PROTECT")
        if (state.enableDexSoLinkage) put("DEX_SO_LINKAGE")
        })
        put("aesEncryption",    aesEnabled)
        put("encryptionAlgorithm", "AES_256_GCM")
        put("keyTransform",     state.enableKeyTransform)
        put("memoryOnly",       state.enableMemoryOnly)
        put("antiDebug",        false)
        put("filenameHash",     state.enableFilenameHash)
        put("junkInjection",    false)
        put("configObfuscate",  false)
        put("jsObfuscate",      false)
        put("integrityCheck",   state.enableIntegrityCheck)
        put("signatureVerify",  state.enableSignatureVerify)
        put("signatureNativeVerify", state.enableSignatureVerify && state.enableSignatureNative)
        put("signatureKeyBinding", state.enableSignatureVerify && state.enableSignatureKeyBinding)
        put("signatureAntiHook", state.enableSignatureVerify && state.enableSignatureAntiHook)
        put("signatureHwBinding", state.enableSignatureVerify && state.enableSignatureHwBinding)
        put("antiDebugRuntime", state.enableAntiDebugRuntime)
        put("envIntegrity", state.enableEnvIntegrity)
        put("rootDetect",       state.enableRootDetect)
        put("emulatorDetect",   state.enableEmulatorDetect)
        put("hookDetect",       state.enableHookDetect)
        put("screenshotProtect", state.enableScreenshotProtect)
        put("vpnProxyDetect",   state.enableVpnProxyDetect)
        put("cloneAppDetect",   state.enableCloneAppDetect)
        put("soSectionEncrypt", state.enableSoSectionEncrypt)
        put("memoryPageProtect", state.enableMemoryPageProtect)
        put("dexSoLinkage",     state.enableDexSoLinkage)
        put("customDetectList", state.customDetectList.trim())
        put("description",      "AES-GCM 加密·动态密钥·内存直读·HTML/CSS/PHP 预处理·资源清单")
    }
    json.put("protectionOptions", prot.getJSONArray("options"))
    json.put("packageProtection", prot)
    if (projectType != ProjectType.WEB) {
        json.put("startupPerformanceMode", state.startupPerformanceMode.name)
        json.put("securityPolicy", JSONObject().apply {
            put("disableBackup", state.disableBackup)
            put("disableWebViewDebugging", state.disableWebViewDebugging)
            put("disableProtectedFileAccess", state.disableProtectedFileAccess)
            put("blockViewSourceScheme", state.blockViewSourceScheme)
            put("openExternalLinksInBrowser", state.openExternalLinksInBrowser)
            put("noStoreProtectedResponses", state.noStoreProtectedResponses)
            put("enableSafeBrowsing", state.enableSafeBrowsing)
            put("blockCleartextNetwork", state.blockCleartextNetwork)
            put("enforceHttpsForRemote", state.enforceHttpsForRemote)
            put("blockIntentScheme", state.blockIntentScheme)
            put("blockExternalDownloads", state.blockExternalDownloads)
            put("disableGeolocation", state.disableGeolocation)
            put("blockMixedContent", state.blockMixedContent)
        })
    }

    val sig = JSONObject().apply {
        put("enableCustomSignature", state.enableCustomSignature)
        put("signingReference",      state.signingReference)
        put("hasKeystore",           state.signingReference.isNotBlank())
    }
    if (projectType != ProjectType.WEB) {
        json.put("signature", sig)
    }

    // WebView settings
    if (projectType == ProjectType.NODEJS) {
        val wv = JSONObject().apply {
            put("enableJavaScript",                  state.enableJavaScript)
            put("enableDomStorage",                  state.enableDomStorage)
            put("enableWebViewZoom",                 state.enableZoom)
            put("enableCache",                       state.enableCache)
            put("enableCookies",                     state.enableCookies)
            put("enableDatabase",                    state.enableDatabase)
            put("enableGeolocation",                 state.enableGeolocation)
            put("enableMixedContent",                state.enableMixedContent)
            put("enableFileAccess",                  state.enableFileAccess)
            put("enableContentAccess",               state.enableContentAccess)
            put("enableFileAccessFromFileURLs",      state.enableFileAccessFromUrls)
            put("enableUniversalAccessFromFileURLs", state.enableUniversalAccess)
            put("selectedUserAgent",                 state.selectedUserAgent)
            put("customUserAgent",                   state.customUserAgent)
        }
        json.put("webviewSettings", wv)
    }


    json.put("lastModified", System.currentTimeMillis())
    return ProjectConfigSigningSanitizer.sanitize(json)
}

/**
 * ★ FIX: 同步写入 project.json（基础元数据），保留已有的 createTime / iconPath 等字段。
 * 确保 ProjectManager 读取项目列表时能正确识别名称、包名、类型和最后修改时间。
 */
private fun buildProjectJson(file: File, state: VisualConfigState, projectType: ProjectType, projectId: String): JSONObject {
    if (projectType == ProjectType.WEB) {
        return updateWebBasicFields(existingJson(file), state, projectId)
    }
    val json = JSONObject()
    ProjectIdentity.put(json, projectId)
    val normalizedMode = normalizedResourceMode(projectType, state.packagingMode, state.resourceMode)
    val protectionSupported = isProtectionSupported(projectType, state.packagingMode, normalizedMode)
    val protectionEnabled = state.enableProtection && protectionSupported

    // 保留旧文件中不应覆盖的字段（createTime、iconPath、generatedBy 等）
    if (file.exists()) {
        try {
            val existing = JSONObject(file.readText())
            if (existing.has("createTime"))   json.put("createTime",   existing.getLong("createTime"))
            if (existing.has("createDate"))   json.put("createDate",   existing.getString("createDate"))
            if (existing.has("generatedBy"))  json.put("generatedBy",  existing.getString("generatedBy"))
        } catch (_: Exception) { /* 读取旧文件失败则跳过，不影响写入 */ }
    }

    // 覆盖可编辑字段
    json.put("appName",     state.appName)
    json.put("packageName", state.packageName)
    json.put("versionName", state.versionName)
    json.put("versionCode", state.versionCode.toIntOrNull() ?: 1)
    json.put("projectType", projectType.name)
    json.put("iconPath", state.iconPath.trim())
    json.put("splashImagePath", state.splashImagePath.trim())

    if (projectType == ProjectType.NODEJS) {
        json.put("websiteUrl", state.websiteUrl)
    }
    json.put("webSourcePath", state.webSourcePath.trim().trimEnd('/'))
    json.put("entryFileName", state.entryFileName.trim().trimStart('/'))
    PackagingConfigCodec.writeInto(json, PackagingConfigState(projectType, state.packagingMode, normalizedMode, protectionEnabled))
    NativeModuleConfig.writeInto(json, state.nativeModuleEnabled, state.nativeModuleAbis, state.nativeSimpleProtectionEnabled, state.nativeModuleLanguage)
    json.put("protectionOptions", JSONArray().apply {
        if (protectionEnabled) {
            put("AES_256_GCM")
            if (state.enableKeyTransform) put("KEY_DERIVATION")
            if (state.enableMemoryOnly) put("MEMORY_ONLY")
            if (state.enableFilenameHash) put("FILENAME_HASH")
            if (state.enableIntegrityCheck) put("INTEGRITY_CHECK")
        }
        // 运行时检测独立于资源加密：DEX/SO 模式下也可单独开关。
        if (state.enableSignatureVerify) put("SIGNATURE_VERIFY")
        if (state.enableSignatureVerify && state.enableSignatureNative) put("SIGNATURE_NATIVE_VERIFY")
        if (state.enableSignatureVerify && state.enableSignatureKeyBinding) put("SIGNATURE_KEY_BINDING")
        if (state.enableSignatureVerify && state.enableSignatureAntiHook) put("SIGNATURE_ANTI_HOOK")
        if (state.enableSignatureVerify && state.enableSignatureHwBinding) put("SIGNATURE_HW_BINDING")
        if (state.enableAntiDebugRuntime) put("ANTI_DEBUG_RUNTIME")
        if (state.enableEnvIntegrity) put("ENV_INTEGRITY")
        if (state.enableRootDetect) put("ROOT_DETECT")
        if (state.enableEmulatorDetect) put("EMULATOR_DETECT")
        if (state.enableHookDetect) put("HOOK_DETECT")
        if (state.enableScreenshotProtect) put("SCREENSHOT_PROTECT")
        if (state.enableVpnProxyDetect) put("VPN_PROXY_DETECT")
        if (state.enableCloneAppDetect) put("CLONE_APP_DETECT")
        if (state.enableSoSectionEncrypt) put("SO_SECTION_ENCRYPT")
        if (state.enableMemoryPageProtect) put("MEMORY_PAGE_PROTECT")
        if (state.enableDexSoLinkage) put("DEX_SO_LINKAGE")
    })
    if (projectType != ProjectType.WEB) {
        json.put("selectedPermissions", JSONArray().apply {
            state.selectedPermissions.distinct().sorted().forEach { put(it) }
        })
        json.put("enableCrashReport", state.enableCrashReport)
    }

    json.put("lastModified", System.currentTimeMillis())
    return ProjectConfigSigningSanitizer.sanitize(json)
}

// ══════════════════════════════════════════════════════════════════
//  主屏幕
// ══════════════════════════════════════════════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisualConfigScreen(
    projectDir: File,
    projectType: ProjectType,
    onBackClick: () -> Unit,
    saveScope: CoroutineScope,
    onSaveSuccess: () -> Unit
) {
    val context    = LocalContext.current
    val scope      = rememberCoroutineScope()
    // Disk reads, config migration and credential recovery can touch several files. Keep them
    // off the composition thread so opening a project does not block the editor UI.
    val configFile = remember(projectDir) { File(projectDir, "project_config.json") }
    val projectJson = remember(projectDir) { File(projectDir, "project.json") }
    val loadedConfig by produceState<VisualConfigLoadResult?>(
        initialValue = null,
        key1 = configFile
    ) {
        value = withContext(Dispatchers.IO) {
            val projectId = ProjectIdentity.ensure(projectDir)
            val loaded = readConfigFromFile(context, configFile)
            val restored = ProjectSigningCredentialStore.loadResult(context, projectId, loaded.signingReference)
            val state = when (restored) {
                is ProjectSigningCredentialStore.LoadResult.Success -> loaded.copy(
                    keystoreFileUri = Uri.fromFile(restored.config.keystoreFile),
                    keystoreAlias = restored.config.alias,
                    keystoreStorePwd = restored.config.storePassword,
                    keystoreKeyPwd = restored.config.keyPassword
                )
                is ProjectSigningCredentialStore.LoadResult.Failure -> loaded.copy(
                    keystoreFileUri = null,
                    keystoreAlias = "",
                    keystoreStorePwd = "",
                    keystoreKeyPwd = "",
                    credentialError = if (
                        loaded.enableCustomSignature && loaded.signingReference.isNotBlank()
                    ) "签名凭据损坏，请重新选择或关闭" else ""
                )
            }
            VisualConfigLoadResult(projectId, state)
        }
    }

    if (loadedConfig == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    title = { Text("可视化配置", fontWeight = FontWeight.Bold) }
                )
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = projectType.brandColor)
            }
        }
        return
    }

    val resolvedConfig = requireNotNull(loadedConfig)
    val projectId = resolvedConfig.projectId
    var state by remember(resolvedConfig) { mutableStateOf(resolvedConfig.state) }
    var isSaving    by remember { mutableStateOf(false) }
    var saveSuccess by remember { mutableStateOf(false) }
    var showPermissionPage by remember { mutableStateOf(false) }

    // Keystore launcher
    val keystoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> uri?.let {
        val error = SigningKeystoreValidator.validatePickedFile(context, it)
        state = if (error == null) {
            state.copy(keystoreFileUri = it, credentialError = "")
        } else {
            state.copy(keystoreFileUri = null, credentialError = error)
        }
    } }
    val pickIcon = rememberBrandingImagePicker(
        onCropped = { image ->
            scope.launch {
                writeBrandingImageAtomically(image, File(projectDir, "assets/branding"), "app_icon")
                    ?.let { fileName -> state = state.copy(iconPath = "assets/branding/$fileName") }
                    ?: Toast.makeText(context, "图标保存失败", Toast.LENGTH_SHORT).show()
            }
        },
        onError = { error -> Toast.makeText(context, error, Toast.LENGTH_SHORT).show() }
    )
    val pickSplashImage = rememberBrandingImagePicker(
        onCropped = { image ->
            scope.launch {
                writeBrandingImageAtomically(image, File(projectDir, "assets/branding"), "splash_image")
                    ?.let { fileName -> state = state.copy(splashImagePath = "assets/branding/$fileName") }
                    ?: Toast.makeText(context, "启动图保存失败", Toast.LENGTH_SHORT).show()
            }
        },
        onError = { error -> Toast.makeText(context, error, Toast.LENGTH_SHORT).show() }
    )

    val brandColor  = projectType.brandColor
    val scrollState = rememberScrollState()

    BackHandler(enabled = showPermissionPage) {
        showPermissionPage = false
    }
    BackHandler(enabled = isSaving) { }

    // ── ★ FIX: 保存同时写入 project_config.json 和 project.json ──
    fun save() {
        isSaving = true
        saveScope.launch {
            val normalizedState = normalizedVisualConfigState(projectType, state)
            val result = runCatching { withContext(Dispatchers.IO) {
                val existingReference = normalizedState.signingReference
                var newReference = ""
                var published = false
                try {
                    val signingReference = when {
                        projectType == ProjectType.WEB -> existingReference
                        !normalizedState.enableCustomSignature -> ""
                        normalizedState.keystoreFileUri != null -> ProjectSigningCredentialStore.store(
                            context,
                            projectId,
                            normalizedState.keystoreFileUri,
                            normalizedState.keystoreAlias,
                            normalizedState.keystoreStorePwd,
                            normalizedState.keystoreKeyPwd,
                            existingReference
                        ).also { newReference = it }
                        else -> existingReference
                    }
                    val persisted = normalizedState.copy(signingReference = signingReference, credentialError = "")
                    if (persisted.nativeModuleEnabled) NativeModuleConfig.ensureProjectFiles(projectDir, persisted.nativeModuleLanguage)
                    AtomicProjectFiles.writePair(linkedMapOf(
                        configFile to buildConfigJson(configFile, persisted, projectType, projectId).toString(2),
                        projectJson to buildProjectJson(projectJson, persisted, projectType, projectId).toString(2)
                    ))
                    published = true
                    if (existingReference.isNotBlank() && existingReference != signingReference) {
                        runCatching { ProjectSigningCredentialStore.clear(context, projectId, existingReference) }
                    }
                    persisted
                } catch (error: Throwable) {
                    if (!published && newReference.isNotBlank()) runCatching {
                        ProjectSigningCredentialStore.discard(context, projectId, newReference)
                    }.onFailure(error::addSuppressed)
                    throw error
                }
            } }
            isSaving = false
            result.onSuccess { storedState ->
                state = storedState
                saveSuccess = true
                Toast.makeText(context, "配置已保存", Toast.LENGTH_SHORT).show()
                onSaveSuccess()
            }.onFailure { error ->
                Toast.makeText(context, "保存失败：${error.message ?: error.javaClass.simpleName}", Toast.LENGTH_LONG).show()
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBackClick, enabled = !isSaving) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            modifier = Modifier.size(34.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = brandColor.copy(alpha = 0.14f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (projectType == ProjectType.APK) {
                                    Icon(
                                        imageVector = Icons.Default.Android,
                                        contentDescription = "APK 项目",
                                        tint = brandColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    ProjectTypeResourceIcon(
                                        type = projectType,
                                        tint = brandColor,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "可视化配置",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                    }
                },
                actions = {
                    // 保存按钮：使用 Surface+onClick，确保水波纹完整，不被 AppBar 截断
                    Surface(
                        onClick = { save() },
                        enabled = !isSaving,
                        shape = RoundedCornerShape(14.dp),
                        color = brandColor,
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .height(38.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isSaving) {
                                com.zfsn.visiodroidstudio.ui.expressive.ExpressiveLoadingIndicator(
                                    modifier = Modifier.size(16.dp),
                                    contained = false,
                                    color = androidx.compose.ui.graphics.Color.White
                                )
                            } else {
                                Icon(
                                    Icons.Default.Save,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = androidx.compose.ui.graphics.Color.White
                                )
                            }
                            Text(
                                "保存",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = androidx.compose.ui.graphics.Color.White
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 18.dp)
                .padding(top = 16.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // ── 1. 基本信息 ───────────────────────────────────
            ConfigSection(
                title = "基本信息",
                icon  = Icons.Default.Info,
                color = brandColor
            ) {
                ConfigTextField(
                    label = "项目名称",
                    value = state.appName,
                    onChange = { state = state.copy(appName = it) },
                    leadingIcon = Icons.Default.Label
                )
                if (projectType != ProjectType.WEB) {
                    ConfigTextField(
                        label = "项目包名",
                        value = state.packageName,
                        onChange = { state = state.copy(packageName = it) },
                        leadingIcon = Icons.Default.Android,
                        placeholder = "com.example.app"
                    )
                    ConfigTextField(
                        label = "版本号",
                        value = state.versionName,
                        onChange = { state = state.copy(versionName = it) },
                        leadingIcon = Icons.Default.NewReleases,
                        placeholder = "1.0.0"
                    )
                    ConfigTextField(
                        label = "构建号",
                        value = state.versionCode,
                        onChange = { state = state.copy(versionCode = it) },
                        leadingIcon = Icons.Default.Tag,
                        placeholder = "1"
                    )
                    ConfigTextField(
                        label = "最低 SDK",
                        value = state.minSdk,
                        onChange = { state = state.copy(minSdk = it.filter(Char::isDigit).take(2)) },
                        leadingIcon = Icons.Default.Android,
                        placeholder = "26-36"
                    )
                    ConfigTextField(
                        label = "目标 SDK",
                        value = state.targetSdk,
                        onChange = { state = state.copy(targetSdk = it.filter(Char::isDigit).take(2)) },
                        leadingIcon = Icons.Default.Android,
                        placeholder = "33-36"
                    )
                    Text(
                        "编译 SDK 由系统固定为 36，用于满足当前 AndroidX 依赖要求。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    ConfigTextField(
                        label = "版本名称",
                        value = state.versionName,
                        onChange = { state = state.copy(versionName = it) },
                        leadingIcon = Icons.Default.NewReleases,
                        placeholder = "1.0"
                    )
                }
            }

            val showShellSections = projectType != ProjectType.WEB
            if (showShellSections) {
                ConfigSection(
                    title = "品牌资源",
                    icon = Icons.Default.Image,
                    color = brandColor
                ) {
                    BrandingAssetRow(
                        title = "应用图标",
                        description = state.iconPath.ifBlank { "使用默认图标" },
                        icon = Icons.Default.Apps,
                        brandColor = brandColor,
                        onPick = pickIcon,
                        onClear = {
                            scope.launch {
                                clearBrandingImages(File(projectDir, "assets/branding"), "app_icon")
                                state = state.copy(iconPath = "")
                            }
                        }
                    )
                    BrandingAssetRow(
                        title = "启动图",
                        description = state.splashImagePath.ifBlank { "未选择时使用默认启动页" },
                        icon = Icons.Default.Photo,
                        brandColor = brandColor,
                        onPick = pickSplashImage,
                        onClear = { state = state.copy(splashImagePath = "") }
                    )
                }

                ConfigSection(
                    title = "项目权限",
                    icon = Icons.Default.Security,
                    color = brandColor
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
                        onClick = { showPermissionPage = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Default.Security, null, tint = brandColor)
                            Column(Modifier.weight(1f)) {
                                Text("Manifest 权限", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "已选择 ${state.selectedPermissions.size} 项",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                Icons.Default.ChevronRight,
                                null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

            AnimatedVisibility(
                visible = PackagingCapabilities.forProjectType(projectType).let {
                    it.ordinaryPackaging || it.compilePackaging
                },
                enter   = sectionEnter,
                exit    = sectionExit
            ) {
                ConfigSection(
                    title = "打包目录与入口文件",
                    icon  = Icons.Default.Folder,
                    color = brandColor,
                    badge = "APK / WebView"
                ) {
                    InfoCard(
                        text = "指定项目资源目录与入口文件，影响 APK / Node.js 打包",
                        color = brandColor
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val capabilities = PackagingCapabilities.forProjectType(projectType)
                        ConfigTextField(
                            label = "打包源目录",
                            value = state.webSourcePath,
                            onChange = { state = state.copy(webSourcePath = it.trimStart('/').trim()) },
                            leadingIcon = Icons.Default.FolderOpen,
                            placeholder = "web"
                        )
                        ConfigTextField(
                            label = "入口文件名",
                            value = state.entryFileName,
                            onChange = { state = state.copy(entryFileName = it.trimStart('/').trim()) },
                            leadingIcon = Icons.Default.PlayArrow,
                            placeholder = "index.html"
                        )
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        SwitchRow(
                            "普通套壳打包",
                            "使用内置壳 APK 注入网页资源，资源写入 APK assets",
                            Icons.Default.Archive,
                            state.packagingMode == ApkPackagingMode.SHELL,
                            enabled = capabilities.ordinaryPackaging
                        ) { enabled ->
                            if (enabled) state = state.copy(
                                packagingMode = ApkPackagingMode.SHELL,
                                resourceMode = WebResourceMode.BUNDLED_ASSETS
                            )
                        }
                        SwitchRow(
                            "编译打包",
                            if (projectType == ProjectType.APK) "Gradle 编译，可选 assets、DEX 或 ELF SO 资源模式" else "使用隐藏壳工程执行 Gradle 编译，项目资源写入 assets",
                            Icons.Default.Code,
                            state.packagingMode == ApkPackagingMode.COMPILE,
                            enabled = capabilities.compilePackaging
                        ) { enabled ->
                            if (enabled) {
                                state = state.copy(
                                    packagingMode = ApkPackagingMode.COMPILE,
                                    resourceMode = capabilities.normalizeResourceMode(ApkPackagingMode.COMPILE, state.resourceMode)
                                )
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        SwitchRow(
                            "编译进 APK",
                            "HTML、CSS、JS、PHP 复制到壳工程 assets/<打包源目录>，APK 独立安装运行",
                            Icons.Default.Archive,
                            state.resourceMode == WebResourceMode.BUNDLED_ASSETS
                        ) { enabled ->
                            if (enabled) state = state.copy(resourceMode = WebResourceMode.BUNDLED_ASSETS)
                        }
                        if (projectType == ProjectType.APK) {
                            SwitchRow(
                                "加密写入 dex",
                                "仅支持编译打包：资源经压缩、AES-GCM、路径混淆后编译进 dex，首次启动会变慢",
                                Icons.Default.Security,
                                state.packagingMode == ApkPackagingMode.COMPILE && state.resourceMode == WebResourceMode.DEX_ENCRYPTED,
                                enabled = capabilities.dexProtection && state.packagingMode == ApkPackagingMode.COMPILE
                            ) { enabled ->
                                if (enabled && capabilities.dexProtection && state.packagingMode == ApkPackagingMode.COMPILE) {
                                    state = state.copy(resourceMode = WebResourceMode.DEX_ENCRYPTED, enableProtection = false)
                                }
                            }
                            SwitchRow(
                                "加密写入 so",
                                "仅支持编译打包：资源加密后编译进真实 ELF libvdswebres.so，构建需要 Android NDK",
                                Icons.Default.Security,
                                state.packagingMode == ApkPackagingMode.COMPILE && state.resourceMode == WebResourceMode.SO_ENCRYPTED,
                                enabled = capabilities.soProtection && state.packagingMode == ApkPackagingMode.COMPILE
                            ) { enabled ->
                                if (enabled && capabilities.soProtection && state.packagingMode == ApkPackagingMode.COMPILE) {
                                    state = state.copy(resourceMode = WebResourceMode.SO_ENCRYPTED, enableProtection = false)
                                }
                            }
                        }
                    }
                }
            }

            if (showShellSections) {
                ConfigSection(
                    title = "原生模块",
                    icon = Icons.Default.Memory,
                    color = brandColor,
                    badge = "NDK"
                ) {
                    SwitchRow(
                        "启用原生模块",
                        "在应用中启用高性能原生能力",
                        Icons.Default.Code,
                        state.nativeModuleEnabled
                    ) { enabled ->
                        state = state.copy(
                            nativeModuleEnabled = enabled,
                            nativeSimpleProtectionEnabled = if (enabled) state.nativeSimpleProtectionEnabled else false,
                            packagingMode = if (enabled) ApkPackagingMode.COMPILE else state.packagingMode,
                            nativeModuleAbis = NativeModuleConfig.normalizeAbis(state.nativeModuleAbis)
                        )
                    }
                    AnimatedVisibility(visible = state.nativeModuleEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            NativeModuleConfig.supportedAbis.forEach { abi ->
                                CheckRow(
                                    abi,
                                    abi in state.nativeModuleAbis,
                                    Modifier.fillMaxWidth()
                                ) { checked ->
                                    val selected = if (checked) state.nativeModuleAbis + abi else state.nativeModuleAbis - abi
                                    state = state.copy(nativeModuleAbis = NativeModuleConfig.normalizeAbis(selected))
                                }
                            }
                            SwitchRow(
                                "启用 C++",
                                "关闭使用 C，开启使用 C++，两种语言共享稳定 C ABI",
                                Icons.Default.Code,
                                state.nativeModuleLanguage == NativeModuleLanguage.CPP
                            ) { enabled ->
                                state = state.copy(
                                    nativeModuleLanguage = if (enabled) NativeModuleLanguage.CPP else NativeModuleLanguage.C
                                )
                            }
                            SwitchRow(
                                "简单保护",
                                "减少符号暴露并提高二次打包成本",
                                Icons.Default.Security,
                                state.nativeSimpleProtectionEnabled
                            ) { enabled ->
                                state = state.copy(nativeSimpleProtectionEnabled = enabled)
                            }
                            InfoCard("简单保护仍使用标准 Android 原生库，仅提供轻量加固", brandColor)
                        }
                    }
                }
            }

            // ── 2. Node.js 本地服务展示功能由壳端默认值承载，界面保持与 APK / PHP 一致 ────────────────
            AnimatedVisibility(
                visible = false,
                enter   = sectionEnter,
                exit    = sectionExit
            ) {
                ConfigSection(
                    title = "WebView 功能",
                    icon  = Icons.Default.Settings,
                    color = brandColor
                ) {
                    SwitchRow("JavaScript", "启用 JS 脚本执行", Icons.Default.Code,
                        state.enableJavaScript) { state = state.copy(enableJavaScript = it) }
                    SwitchRow("DOM 存储", "支持 localStorage/sessionStorage", Icons.Default.Storage,
                        state.enableDomStorage) { state = state.copy(enableDomStorage = it) }
                    SwitchRow("页面缩放", "允许双指缩放页面", Icons.Default.ZoomIn,
                        state.enableZoom) { state = state.copy(enableZoom = it) }
                    SwitchRow("本地缓存", "缓存页面资源加快加载", Icons.Default.CloudDownload,
                        state.enableCache) { state = state.copy(enableCache = it) }
                    SwitchRow("Cookies", "启用 Cookie 存储与发送", Icons.Default.Cookie,
                        state.enableCookies) { state = state.copy(enableCookies = it) }
                    SwitchRow("数据库支持", "启用 Web SQL Database", Icons.Default.TableChart,
                        state.enableDatabase) { state = state.copy(enableDatabase = it) }
                    SwitchRow("地理定位", "允许页面获取位置信息", Icons.Default.LocationOn,
                        state.enableGeolocation) { state = state.copy(enableGeolocation = it) }
                    SwitchRow("混合内容", "允许 HTTPS 页面加载 HTTP 资源", Icons.Default.Lock,
                        state.enableMixedContent) { state = state.copy(enableMixedContent = it) }
                    SwitchRow("文件访问", "允许访问本地文件", Icons.Default.FolderOpen,
                        state.enableFileAccess) { state = state.copy(enableFileAccess = it) }
                    SwitchRow("内容访问", "允许访问 content:// URI", Icons.Default.ContentPaste,
                        state.enableContentAccess) { state = state.copy(enableContentAccess = it) }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                    Text(
                        "User Agent",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                    )
                    UserAgentSelector(
                        selected = state.selectedUserAgent,
                        onSelect = { state = state.copy(selectedUserAgent = it) }
                    )
                    AnimatedVisibility(
                        visible = state.selectedUserAgent == "CUSTOM",
                        enter   = subPanelEnter,
                        exit    = subPanelExit
                    ) {
                        ConfigTextField(
                            label = "自定义 User Agent",
                            value = state.customUserAgent,
                            onChange = { state = state.copy(customUserAgent = it) },
                            leadingIcon = Icons.Default.Edit
                        )
                    }
                }
            }

            // ── 3. 显示行为 ───────────────────────────────────
            val showDisplaySection = projectType != ProjectType.WEB
            AnimatedVisibility(
                visible = PackagingCapabilities.forProjectType(projectType).assetsProtection,
                enter   = sectionEnter,
                exit    = sectionExit
            ) {
                ConfigSection(
                    title = "显示行为",
                    icon  = Icons.Default.Smartphone,
                    color = brandColor
                ) {
                    SwitchRow("全屏模式", "隐藏状态栏进入全屏", Icons.Default.Fullscreen,
                        state.enableFullscreen) { state = state.copy(enableFullscreen = it) }
                    SwitchRow("保持常亮", "运行期间屏幕不熄灭", Icons.Default.LightMode,
                        state.enableKeepScreen) { state = state.copy(enableKeepScreen = it) }
                    SwitchRow("锁定屏幕方向", "固定应用屏幕方向（横屏）", Icons.Default.ScreenRotation,
                        state.enableOrientationLock) { state = state.copy(enableOrientationLock = it) }
                    SwitchRow("下拉刷新", "允许用户下拉手势刷新页面", Icons.Default.Refresh,
                        state.enablePullToRefresh) { state = state.copy(enablePullToRefresh = it) }
                    SwitchRow("加载动画", "页面加载时显示转圈加载指示器", Icons.Default.HourglassBottom,
                        state.enableLoadingAnimation) { state = state.copy(enableLoadingAnimation = it) }
                    SwitchRow("壳端错误日志", "闪退后保存本地日志，下次打开可复制", Icons.Default.BugReport,
                        state.enableCrashReport) { state = state.copy(enableCrashReport = it) }
                    ConfigTextField(
                        label = "手动状态栏颜色 / 项目主题色",
                        value = state.statusBarColor,
                        onChange = { state = state.copy(statusBarColor = it.trim()) },
                        leadingIcon = Icons.Default.Palette,
                        placeholder = "例如 #2E7D32"
                    )
                    SwitchRow(
                        "自动适配状态栏颜色",
                        "开启后按选择的项目/页面属性取色",
                        Icons.Default.AutoAwesome,
                        state.statusBarAutoAdapt
                    ) { state = state.copy(statusBarAutoAdapt = it) }
                    AnimatedVisibility(
                        visible = state.statusBarAutoAdapt,
                        enter = subPanelEnter,
                        exit = subPanelExit
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "取色来源",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            statusBarColorSourceOptions.chunked(2).forEach { rowOptions ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    rowOptions.forEach { (value, label) ->
                                        OutlinedButton(
                                            onClick = { state = state.copy(statusBarColorSource = value) },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = if (state.statusBarColorSource == value) brandColor.copy(alpha = 0.12f) else Color.Transparent,
                                                contentColor = if (state.statusBarColorSource == value) brandColor else MaterialTheme.colorScheme.onSurface
                                            ),
                                            border = BorderStroke(
                                                1.dp,
                                                if (state.statusBarColorSource == value) brandColor else MaterialTheme.colorScheme.outlineVariant
                                            )
                                        ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    }
                                    if (rowOptions.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    InfoCard("官方建议 Android 15+ 使用 edge-to-edge，并通过系统栏后方内容/保护层控制视觉。本配置会写入壳端，由壳端在 WebView 加载后取色并同步图标深浅。", brandColor)
                }
            }

            // ── 4. 打包保护 ───────────────────────────────────
            AnimatedVisibility(
                visible = showDisplaySection,
                enter   = sectionEnter,
                exit    = sectionExit
            ) {
                ConfigSection(
                    title = "打包保护",
                    icon  = Icons.Default.Shield,
                    color = brandColor
                ) {
                    InfoCard(
                        text = "启用后使用 AES-256-GCM 保护 HTML、CSS、JS、PHP 和 JSON，并在加密前对 HTML/CSS/PHP 做静态规整。",
                        color = brandColor
                    )
                    val protectionSupported = isProtectionSupported(projectType, state.packagingMode, normalizedResourceMode(projectType, state.packagingMode, state.resourceMode))
                    SwitchRow(
                        "启用打包保护",
                        "仅支持普通套壳和编译进资源目录模式",
                        Icons.Default.Security,
                        state.enableProtection && protectionSupported,
                        enabled = protectionSupported
                    ) { enabled -> state = state.copy(enableProtection = enabled, enableAes = enabled || state.enableAes) }
                    AnimatedVisibility(
                        visible = state.enableProtection,
                        enter   = subPanelEnter,
                        exit    = subPanelExit
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "保护方案",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FixedCheckRow("AES-GCM 资源加密", true, Modifier.weight(1f))
                                CheckRow("PBKDF2 动态密钥派生", state.enableKeyTransform, Modifier.weight(1f)) { state = state.copy(enableKeyTransform = it) }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CheckRow("内存直读不落地", state.enableMemoryOnly, Modifier.weight(1f)) { state = state.copy(enableMemoryOnly = it) }
                                CheckRow("资源清单校验", state.enableIntegrityCheck, Modifier.weight(1f)) { state = state.copy(enableIntegrityCheck = it) }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CheckRow("文件名混淆", state.enableFilenameHash, Modifier.weight(1f)) { state = state.copy(enableFilenameHash = it) }
                                Spacer(Modifier.weight(1f))
                            }
                            InfoCard("资源与配置由 AES-GCM 加密；HTML/CSS/PHP 会做轻量压缩。", brandColor)
                            Text(
                                "启动性能模式",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                            ShellStartupPerformanceMode.entries.forEach { mode ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            state = state.withStartupPerformanceMode(mode)
                                        }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = state.startupPerformanceMode == mode,
                                        onClick = { state = state.withStartupPerformanceMode(mode) }
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(mode.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(mode.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // 嵌套：运行时保护
                    ConfigSection(
                        title = "运行时保护",
                        icon  = Icons.Default.Shield,
                        color = brandColor
                    ) {
                        InfoCard(
                            text = "默认开启基础签名保护，可逐项关闭；未勾选的检测不会运行。",
                            color = brandColor
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("签名校验", style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CheckRow("基础校验", state.enableSignatureVerify, Modifier.weight(1f)) { state = state.copy(enableSignatureVerify = it) }
                                CheckRow("Native 证书解析", state.enableSignatureNative, Modifier.weight(1f)) { state = state.copy(enableSignatureNative = it) }
                            }
                            if (state.enableSignatureVerify) {
                                Row(modifier = Modifier.fillMaxWidth().padding(start = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CheckRow("密钥绑定证书", state.enableSignatureKeyBinding, Modifier.weight(1f)) { state = state.copy(enableSignatureKeyBinding = it) }
                                    CheckRow("JNI/反 Hook", state.enableSignatureAntiHook, Modifier.weight(1f)) { state = state.copy(enableSignatureAntiHook = it) }
                                }
                                Row(modifier = Modifier.fillMaxWidth().padding(start = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CheckRow("硬件认证绑包", state.enableSignatureHwBinding, Modifier.weight(1f)) { state = state.copy(enableSignatureHwBinding = it) }
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                            Text("环境检测", style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CheckRow("Root 检测", state.enableRootDetect, Modifier.weight(1f)) { state = state.copy(enableRootDetect = it) }
                                CheckRow("模拟器检测", state.enableEmulatorDetect, Modifier.weight(1f)) { state = state.copy(enableEmulatorDetect = it) }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CheckRow("Hook 框架", state.enableHookDetect, Modifier.weight(1f)) { state = state.copy(enableHookDetect = it) }
                                CheckRow("反调试检测", state.enableAntiDebugRuntime, Modifier.weight(1f)) { state = state.copy(enableAntiDebugRuntime = it) }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CheckRow("环境完整性", state.enableEnvIntegrity, Modifier.weight(1f)) { state = state.copy(enableEnvIntegrity = it) }
                                CheckRow("截屏录屏防护", state.enableScreenshotProtect, Modifier.weight(1f)) { state = state.copy(enableScreenshotProtect = it) }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CheckRow("VPN/代理", state.enableVpnProxyDetect, Modifier.weight(1f)) { state = state.copy(enableVpnProxyDetect = it) }
                                CheckRow("多开/克隆", state.enableCloneAppDetect, Modifier.weight(1f)) { state = state.copy(enableCloneAppDetect = it) }
                            }
                            Text("进阶加固（需原生模块）", style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CheckRow("SO 代码段加密", state.enableSoSectionEncrypt, Modifier.weight(1f)) { state = state.copy(enableSoSectionEncrypt = it) }
                                CheckRow("内存页保护", state.enableMemoryPageProtect, Modifier.weight(1f)) { state = state.copy(enableMemoryPageProtect = it) }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CheckRow("Dex-SO 联动", state.enableDexSoLinkage, Modifier.weight(1f)) { state = state.copy(enableDexSoLinkage = it) }
                                Spacer(Modifier.weight(1f))
                            }
                            // ── 自定义检测包名/特征 ──────────────────────────
                            OutlinedTextField(
                                value = state.customDetectList,
                                onValueChange = { state = state.copy(customDetectList = it) },
                                label = { Text("自定义检测包名/特征") },
                                placeholder = { Text("com.example.hook, frida-agent, libinject.so") },
                                supportingText = { Text("逗号分隔；仅当勾选 Root/Hook 检测时生效，命中会提示具体项") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // ── 5. 壳安全策略 ─────────────────────────────────
            AnimatedVisibility(
                visible = showDisplaySection,
                enter   = sectionEnter,
                exit    = sectionExit
            ) {
                ConfigSection(
                    title = "壳安全策略",
                    icon  = Icons.Default.AdminPanelSettings,
                    color = brandColor
                ) {
                    InfoCard(
                        text = "这些策略会写入壳 APK 的 Manifest、WebView 设置和导航拦截逻辑。默认开启偏安全配置；如业务依赖文件访问、内嵌外链、内置下载弹窗或调试，可按需关闭对应项。",
                        color = brandColor
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CheckRow("关闭备份导出", state.disableBackup, Modifier.weight(1f)) { state = state.copy(disableBackup = it) }
                            CheckRow("关闭 WebView 调试", state.disableWebViewDebugging, Modifier.weight(1f)) { state = state.copy(disableWebViewDebugging = it) }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CheckRow("保护资源禁文件访问", state.disableProtectedFileAccess, Modifier.weight(1f)) { state = state.copy(disableProtectedFileAccess = it) }
                            CheckRow("拦截 view-source", state.blockViewSourceScheme, Modifier.weight(1f)) { state = state.copy(blockViewSourceScheme = it) }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CheckRow("外链系统浏览器", state.openExternalLinksInBrowser, Modifier.weight(1f)) { state = state.copy(openExternalLinksInBrowser = it) }
                            CheckRow("保护资源禁缓存", state.noStoreProtectedResponses, Modifier.weight(1f)) { state = state.copy(noStoreProtectedResponses = it) }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CheckRow("启用 Safe Browsing", state.enableSafeBrowsing, Modifier.weight(1f)) { state = state.copy(enableSafeBrowsing = it) }
                            CheckRow("阻止明文网络", state.blockCleartextNetwork, Modifier.weight(1f)) { state = state.copy(blockCleartextNetwork = it) }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CheckRow("远程链接强制 HTTPS", state.enforceHttpsForRemote, Modifier.weight(1f)) { state = state.copy(enforceHttpsForRemote = it) }
                            CheckRow("阻止 intent scheme", state.blockIntentScheme, Modifier.weight(1f)) { state = state.copy(blockIntentScheme = it) }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CheckRow("阻止外部下载", state.blockExternalDownloads, Modifier.weight(1f)) { state = state.copy(blockExternalDownloads = it) }
                            CheckRow("禁用地理定位", state.disableGeolocation, Modifier.weight(1f)) { state = state.copy(disableGeolocation = it) }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CheckRow("阻止混合内容", state.blockMixedContent, Modifier.weight(1f)) { state = state.copy(blockMixedContent = it) }
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            // ── 5. 签名设置 ───────────────────────────────────
            AnimatedVisibility(
                visible = showDisplaySection,
                enter   = sectionEnter,
                exit    = sectionExit
            ) {
                ConfigSection(
                    title = "签名设置",
                    icon  = Icons.Default.VpnKey,
                    color = brandColor
                ) {
                    SwitchRow("自定义签名", "使用自定义 Keystore 文件签名", Icons.Default.Key,
                        state.enableCustomSignature) { state = state.copy(enableCustomSignature = it) }
                    AnimatedVisibility(
                        visible = state.enableCustomSignature,
                        enter   = subPanelEnter,
                        exit    = subPanelExit
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (state.credentialError.isNotBlank()) {
                                Text(
                                    text = state.credentialError,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            OutlinedCard(
                                onClick = { keystoreLauncher.launch("*/*") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.FolderOpen, null,
                                        tint = brandColor, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Keystore 文件", style = MaterialTheme.typography.labelMedium)
                                        Text(
                                            if (state.keystoreFileUri != null) "已选择文件"
                                            else "点击选择 .jks / .keystore 文件",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (state.keystoreFileUri != null)
                                                MaterialTheme.colorScheme.primary
                                            else
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (state.keystoreFileUri != null) {
                                        Icon(Icons.Default.CheckCircle, null,
                                            tint = androidx.compose.ui.graphics.Color(0xFF4CAF50),
                                            modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                            ConfigTextField(
                                label = "别名",
                                value = state.keystoreAlias,
                                onChange = { state = state.copy(keystoreAlias = it) },
                                leadingIcon = Icons.Default.Badge
                            )
                            PasswordTextField(
                                label = "密钥库密码",
                                value = state.keystoreStorePwd,
                                onChange = { state = state.copy(keystoreStorePwd = it) }
                            )
                            PasswordTextField(
                                label = "密钥密码",
                                value = state.keystoreKeyPwd,
                                onChange = { state = state.copy(keystoreKeyPwd = it) }
                            )
                        }
                    }
                }
            }

            }

        } // end Column
    } // end Scaffold

        AnimatedVisibility(
            visible = showPermissionPage,
            enter = VdsMotion.fadeEnter,
            exit = VdsMotion.fadeExit
        ) {
            PermissionConfigScreen(
                selectedPermissions = state.selectedPermissions,
                onApply = { permissions ->
                    state = state.copy(selectedPermissions = permissions)
                    showPermissionPage = false
                },
                onBack = { showPermissionPage = false }
            )
        }
    } // end Box
} // end VisualConfigScreen

// ══════════════════════════════════════════════════════════════════
//  小组件
// ══════════════════════════════════════════════════════════════════

@Composable
private fun ConfigSection(
    title: String,
    icon: ImageVector,
    color: androidx.compose.ui.graphics.Color,
    badge: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.20f))
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // ── 标题行 ──
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    modifier = Modifier.size(38.dp),
                    shape = RoundedCornerShape(13.dp),
                    color = color.copy(alpha = 0.13f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = color, modifier = Modifier.size(19.dp))
                    }
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (badge != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = color.copy(alpha = 0.12f)
                    ) {
                        Text(
                            badge,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = color,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f),
                thickness = 0.5.dp
            )
            content()
        }
    }
}

@Composable
private fun ConfigTextField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    leadingIcon: ImageVector,
    placeholder: String = ""
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
        placeholder = if (placeholder.isNotBlank()) ({
            Text(
                placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            )
        }) else null,
        leadingIcon = {
            Icon(
                leadingIcon, null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        textStyle = MaterialTheme.typography.bodyMedium
    )
}

@Composable
private fun PasswordTextField(
    label: String,
    value: String,
    onChange: (String) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        leadingIcon = { Icon(Icons.Default.Lock, null, modifier = Modifier.size(18.dp)) },
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    null, modifier = Modifier.size(18.dp)
                )
            }
        },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(14.dp)
    )
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    enabled: Boolean = true,
    onCheck: (Boolean) -> Unit
) {
    val effectiveColor = if (color == androidx.compose.ui.graphics.Color.Unspecified)
        MaterialTheme.colorScheme.primary
    else
        color

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .alpha(if (enabled) 1f else 0.45f),
        shape = RoundedCornerShape(14.dp),
        color = if (checked && enabled)
            effectiveColor.copy(alpha = 0.07f)
        else
            androidx.compose.ui.graphics.Color.Transparent,
        onClick = { if (enabled) onCheck(!checked) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(36.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon, null,
                    modifier = Modifier.size(18.dp),
                    tint = if (checked && enabled) effectiveColor
                           else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )
            }
            com.zfsn.visiodroidstudio.ui.expressive.ExpressiveSwitch(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheck,
                checkedColor = effectiveColor,
            )
        }
    }
}

@Composable
private fun BrandingAssetRow(
    title: String,
    description: String,
    icon: ImageVector,
    brandColor: androidx.compose.ui.graphics.Color,
    onPick: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = brandColor.copy(alpha = 0.07f),
        border = BorderStroke(1.dp, brandColor.copy(alpha = 0.15f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = RoundedCornerShape(15.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, brandColor.copy(alpha = 0.12f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = brandColor, modifier = Modifier.size(22.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                Text(
                    description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = onPick) { Text("选择") }
            if (!description.startsWith("使用默认") && !description.startsWith("未选择")) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.Close, contentDescription = "清空$title")
                }
            }
        }
    }
}

@Composable
private fun CheckRow(
    title: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onCheck: (Boolean) -> Unit
) {
    Surface(
        modifier  = modifier
            .clip(RoundedCornerShape(10.dp))
            .heightIn(min = 40.dp),
        shape     = RoundedCornerShape(10.dp),
        color     = androidx.compose.ui.graphics.Color.Transparent,
        onClick   = { onCheck(!checked) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheck,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun FixedCheckRow(
    title: String,
    checked: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.heightIn(min = 40.dp),
        color = androidx.compose.ui.graphics.Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun InfoCard(text: String, color: androidx.compose.ui.graphics.Color) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.08f),
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
    ) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Default.Info,
                null,
                tint = color,
                modifier = Modifier.size(15.dp).padding(top = 1.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, color = color)
        }
    }
}

@Composable
private fun UserAgentSelector(
    selected: String,
    onSelect: (String) -> Unit
) {
    val agents = listOf(
        Triple("DEFAULT", "系统默认", "使用 WebView 默认 UA"),
        Triple("MOBILE",  "移动端",   "模拟 Android 手机 UA"),
        Triple("DESKTOP", "桌面端",   "模拟桌面浏览器 UA"),
        Triple("CUSTOM",  "自定义",   "手动输入 User Agent")
    )
    Column {
        agents.forEach { (key, name, desc) ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp),
                shape  = RoundedCornerShape(12.dp),
                color  = if (selected == key) MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
                         else androidx.compose.ui.graphics.Color.Transparent,
                onClick = { onSelect(key) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 1.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selected == key,
                        onClick  = { onSelect(key) }
                    )
                    Spacer(Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected == key) FontWeight.SemiBold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}