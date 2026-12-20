package com.zfsn.visiodroidstudio

import android.net.Uri
import com.zfsn.visiodroidstudio.data.Orientation
import com.zfsn.visiodroidstudio.nativebridge.NativeModuleLanguage

data class ShellSecurityPolicy(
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
    val blockMixedContent: Boolean = true
)

enum class ShellStartupPerformanceMode(val displayName: String, val description: String) {
    BALANCED("默认强度", "完整配置加密与已选运行时保护，启动速度取决于保护项数量"),
    FAST("快速启动", "降低配置解密成本，并跳过 Root/Hook/模拟器/VPN/多开检测"),
    FASTEST("极速启动", "进一步降低配置解密成本，并忽略完整性清单等启动耗时保护");

    companion object {
        fun fromName(value: String?): ShellStartupPerformanceMode = entries.firstOrNull { it.name == value } ?: BALANCED
    }
}

// ============================================================
//  ProjectConfigData.kt  ——  项目配置数据模型（完整版）
// ============================================================

data class ProjectConfigData(

    // ── 通用字段 ────────────────────────────────────────────────────────────
    val appName: String = "MyApp",
    val packageName: String? = null,
    val versionName: String? = "1.0",
    val versionCode: Int? = 1,
    val projectType: ProjectType = ProjectType.WEB,
    val websiteUrl: String? = null,
    val iconUri: Uri? = null,
    val iconPath: String = "",
    val splashImagePath: String = "",

    // ── APK 项目：打包路径（用户自由指定）───────────────────────────────────
    /**
     * 用户选择的打包源目录，相对于项目根目录的路径（如 "web"、"dist"、"src"）。
     * 若为空则回退到 "web"（兼容旧项目）。
     */
    val webSourcePath: String = "web",

    /**
     * 用户指定的入口文件名（相对于 webSourcePath 的文件名，如 "index.html"、"main.html"）。
     * 若为空则回退到 "index.html"。
     */
    val entryFileName: String = "index.html",
    val packagingMode: ApkPackagingMode = ApkPackagingMode.COMPILE,
    val resourceMode: WebResourceMode = WebResourceMode.BUNDLED_ASSETS,
    val selectedPermissions: List<String> = emptyList(),
    val minSdk: Int = 26,
    val targetSdk: Int = 36,
    val compileSdk: Int = 36,
    val nativeModuleEnabled: Boolean = false,
    val nativeModuleAbis: List<String> = emptyList(),
    val nativeModuleLanguage: NativeModuleLanguage = NativeModuleLanguage.C,
    val nativeSimpleProtectionEnabled: Boolean = false,

    // ── APK 项目：显示 / 行为 ────────────────────────────────────────────────
    val enableFullscreenMode: Boolean = false,
    val enableImmersiveMode: Boolean = false,
    val enableKeepScreenOn: Boolean = false,
    val enableOrientationLock: Boolean = false,
    val enableCrashReport: Boolean = true,
    val selectedOrientation: Orientation? = Orientation.AUTO,
    /** 是否启用下拉刷新（壳 APK） */
    val enablePullToRefresh: Boolean = false,
    /** 是否启用加载动画（壳 APK） */
    val enableLoadingAnimation: Boolean = false,
    /** 状态栏颜色（ARGB/Hex，如 #121212；空字符串表示沿用系统默认） */
    val statusBarColor: String = "",
    val statusBarAutoAdapt: Boolean = statusBarColor.isBlank(),
    val statusBarColorSource: String = "auto",

    // ── APK 项目：打包保护 ───────────────────────────────────────────────────
    val enablePackageProtection: Boolean = false,
    /** 勾选的保护层集合，默认启用 AES 加密 + 内存直读 */
    val protectionOptions: Set<ProtectionOption> = setOf(
        ProtectionOption.AES_256_GCM,
        ProtectionOption.KEY_DERIVATION,
        ProtectionOption.MEMORY_ONLY,
        ProtectionOption.SIGNATURE_VERIFY,
        ProtectionOption.SIGNATURE_NATIVE_VERIFY,
        ProtectionOption.SIGNATURE_KEY_BINDING,
        ProtectionOption.SIGNATURE_ANTI_HOOK,
        ProtectionOption.ANTI_DEBUG_RUNTIME,
        ProtectionOption.ENV_INTEGRITY
    ),
    /** 自定义检测包名/特征，逗号分隔（用户在编辑器填写，写入壳端 vds_config.json） */
    val customDetectList: String = "",
    val securityPolicy: ShellSecurityPolicy = ShellSecurityPolicy(),
    val startupPerformanceMode: ShellStartupPerformanceMode = ShellStartupPerformanceMode.BALANCED,

    // ── APK 项目：签名 ───────────────────────────────────────────────────────
    val enableCustomSignature: Boolean = false,
    val keystoreFileUri: Uri? = null,
    val keystoreAlias: String = "",
    val keystoreStorePwd: String = "",
    val keystoreKeyPwd: String = "",
    val signingReference: String = "",

    // ── Node.js 容器：打包路径 ───────────────────────────────────────────────
    val webSourcePathWv: String = "web",
    val entryFileNameWv: String = "index.html",

    // ── Node.js 容器：WebView 功能开关 ─────────────────────────────────────
    val enableJavaScript: Boolean = true,
    val enableDomStorage: Boolean = true,
    val enableWebViewZoom: Boolean = false,
    val enableCache: Boolean = true,
    val enableCookies: Boolean = true,
    val enableDatabase: Boolean = false,
    val enableGeolocation: Boolean = false,
    val enableMixedContent: Boolean = true,
    val enableFileAccess: Boolean = false,
    val enableContentAccess: Boolean = true,
    val enableFileAccessFromFileURLs: Boolean = false,
    val enableUniversalAccessFromFileURLs: Boolean = false,

    // ── Node.js 容器：UA ─────────────────────────────────────────────────────
    val selectedUserAgent: String = "DEFAULT",
    val customUserAgent: String = "",

    // ── Node.js 容器：显示 / 行为 ────────────────────────────────────────────
    val enableFullscreenModeWv: Boolean = false,
    val enableImmersiveModeWv: Boolean = false,
    val enableKeepScreenOnWv: Boolean = false,
    val enableOrientationLockWv: Boolean = false,
    val selectedOrientationWv: Orientation? = Orientation.AUTO,
    /** 是否启用下拉刷新（Node.js 壳 APK） */
    val enablePullToRefreshWv: Boolean = false,
    /** 是否启用加载动画（Node.js 壳 APK） */
    val enableLoadingAnimationWv: Boolean = false,
    /** 状态栏颜色（空字符串表示系统默认） */
    val statusBarColorWv: String = "",
    val statusBarAutoAdaptWv: Boolean = statusBarColorWv.isBlank(),
    val statusBarColorSourceWv: String = "auto",

    // ── Node.js 容器：打包保护 ───────────────────────────────────────────────
    val enablePackageProtectionWv: Boolean = false,
    val protectionOptionsWv: Set<ProtectionOption> = setOf(
        ProtectionOption.AES_256_GCM,
        ProtectionOption.KEY_DERIVATION,
        ProtectionOption.MEMORY_ONLY,
        ProtectionOption.SIGNATURE_VERIFY,
        ProtectionOption.SIGNATURE_NATIVE_VERIFY,
        ProtectionOption.SIGNATURE_KEY_BINDING,
        ProtectionOption.SIGNATURE_ANTI_HOOK,
        ProtectionOption.ANTI_DEBUG_RUNTIME,
        ProtectionOption.ENV_INTEGRITY
    ),
    val securityPolicyWv: ShellSecurityPolicy = ShellSecurityPolicy(),
    val startupPerformanceModeWv: ShellStartupPerformanceMode = ShellStartupPerformanceMode.BALANCED,

    // ── Node.js 容器：签名 ───────────────────────────────────────────────────
    val enableCustomSignatureWv: Boolean = false,
    val keystoreFileUriWv: Uri? = null,
    val keystoreAliasWv: String = "",
    val keystoreStorePwdWv: String = "",
    val keystoreKeyPwdWv: String = "",

    // ── Web 项目：代码保护 ───────────────────────────────────────────────────
    val encryptHtml: Boolean = false,
    val encryptCss: Boolean = false,
    val encryptJs: Boolean = false,
    val obfuscateCode: Boolean = false,
    val encryptStrings: Boolean = false,
    val antiDebug: Boolean = false,
    val selectedEncryptionAlgorithm: String = "AES_128_GCM"
)

// ──────────────────────────────────────────────────────────────────────────────
// 扩展：从 ApkProjectConfigData 转换为 ProjectConfigData
// ──────────────────────────────────────────────────────────────────────────────
fun ApkProjectConfigData.toProjectConfigData(base: ProjectConfigData = ProjectConfigData()): ProjectConfigData =
    base.copy(
        iconUri                 = iconUri,
        webSourcePath           = webSourcePath,
        entryFileName           = entryFileName,
        resourceMode            = resourceMode,
        enableFullscreenMode    = enableFullscreenMode,
        enableImmersiveMode     = enableImmersiveMode,
        enableKeepScreenOn      = enableKeepScreenOn,
        enableOrientationLock   = enableOrientationLock,
        selectedOrientation     = selectedOrientation,
        enablePullToRefresh     = enablePullToRefresh,
        enableLoadingAnimation  = enableLoadingAnimation,
        statusBarColor          = statusBarColor,
        statusBarAutoAdapt      = statusBarAutoAdapt,
        statusBarColorSource    = statusBarColorSource,
        enablePackageProtection = enablePackageProtection,
        protectionOptions       = protectionOptions,
        securityPolicy          = securityPolicy,
        startupPerformanceMode  = startupPerformanceMode,
        minSdk                  = minSdk,
        targetSdk               = targetSdk,
        compileSdk              = compileSdk,
        enableCustomSignature   = enableCustomSignature,
        keystoreFileUri         = keystoreFileUri,
        keystoreAlias           = keystoreAlias,
        keystoreStorePwd        = keystoreStorePwd,
        keystoreKeyPwd          = keystoreKeyPwd
    )

fun WebViewProjectConfigData.toProjectConfigData(base: ProjectConfigData = ProjectConfigData()): ProjectConfigData =
    base.copy(
        webSourcePathWv                     = webSourcePath,
        entryFileNameWv                     = entryFileName,
        resourceMode                        = resourceMode,
        enableJavaScript                    = enableJavaScript,
        enableDomStorage                    = enableDomStorage,
        enableWebViewZoom                   = enableWebViewZoom,
        enableCache                         = enableCache,
        enableCookies                       = enableCookies,
        enableDatabase                      = enableDatabase,
        enableGeolocation                   = enableGeolocation,
        enableMixedContent                  = enableMixedContent,
        enableFileAccess                    = enableFileAccess,
        enableContentAccess                 = enableContentAccess,
        enableFileAccessFromFileURLs        = enableFileAccessFromFileURLs,
        enableUniversalAccessFromFileURLs   = enableUniversalAccessFromFileURLs,
        selectedUserAgent                   = selectedUserAgent.name,
        customUserAgent                     = customUserAgent,
        enableFullscreenModeWv              = enableFullscreenMode,
        enableImmersiveModeWv               = enableImmersiveMode,
        enableKeepScreenOnWv                = enableKeepScreenOn,
        enableOrientationLockWv             = enableOrientationLock,
        selectedOrientationWv               = selectedOrientation,
        enablePullToRefreshWv               = enablePullToRefresh,
        enableLoadingAnimationWv            = enableLoadingAnimation,
        statusBarColorWv                    = statusBarColor,
        statusBarAutoAdaptWv                = statusBarAutoAdapt,
        statusBarColorSourceWv              = statusBarColorSource,
        enablePackageProtectionWv           = false,
        protectionOptionsWv                 = emptySet(),
        securityPolicyWv                    = securityPolicy,
        startupPerformanceModeWv            = startupPerformanceMode,
        minSdk                              = minSdk,
        targetSdk                           = targetSdk,
        compileSdk                          = compileSdk,
        enableCustomSignatureWv             = enableCustomSignature,
        keystoreFileUriWv                   = keystoreFileUri,
        keystoreAliasWv                     = keystoreAlias,
        keystoreStorePwdWv                  = keystoreStorePwd,
        keystoreKeyPwdWv                    = keystoreKeyPwd
    )