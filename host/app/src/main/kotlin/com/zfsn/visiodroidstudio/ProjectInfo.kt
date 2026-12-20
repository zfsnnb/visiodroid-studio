package com.zfsn.visiodroidstudio

import android.net.Uri

/**
 * 项目信息数据类
 *
 * 新增：
 * - webSourcePath / entryFileName：自定义打包目录与入口文件
 * - protectionOptions：打包保护主数据源
 *
 * 旧布尔字段保留，用于兼容旧代码与旧 JSON。
 */
data class ProjectInfo(
    val appName: String,
    val packageName: String = "",
    val versionName: String,
    val versionCode: Int = 1,
    val projectType: ProjectType,
    val iconUri: Uri? = null,
    val iconSnapshot: BrandingImageSnapshot? = null,
    val splashImagePath: String = "",
    val splashSnapshot: BrandingImageSnapshot? = null,
    val homeDirectory: String,

    // 外部入口网址，旧项目兼容字段。
    val websiteUrl: String = "",

    // APK / Node.js 打包目录与入口文件
    val webSourcePath: String = "web",
    val entryFileName: String = "index.html",
    val packagingMode: ApkPackagingMode = ApkPackagingMode.COMPILE,
    val resourceMode: WebResourceMode = WebResourceMode.BUNDLED_ASSETS,

    // 打包保护（主数据源）
    val protectionOptions: Set<ProtectionOption> = emptySet(),
    /** 自定义检测包名/特征，逗号分隔（用户在编辑器填写，写入壳端 vds_config.json） */
    val customDetectList: String = "",
    val selectedPermissions: List<String> = emptyList(),
    val minSdk: Int = 26,
    val targetSdk: Int = 36,
    val compileSdk: Int = 36,
    val securityPolicy: ShellSecurityPolicy = ShellSecurityPolicy(),
    val startupPerformanceMode: ShellStartupPerformanceMode = ShellStartupPerformanceMode.BALANCED,

    // 兼容旧字段（旧代码仍可直接读取）
    val enablePackageProtection: Boolean = false,
    val enableAesEncryption: Boolean = ProtectionOption.AES_256_GCM in protectionOptions ||
                                       ProtectionOption.AES_256_CBC_HMAC in protectionOptions ||
                                       ProtectionOption.CHACHA20_POLY1305 in protectionOptions,
    val enableEmojiEncoding: Boolean = false,  // 已废弃，保留字段兼容旧代码
    val enableKeyTransform: Boolean = ProtectionOption.KEY_DERIVATION in protectionOptions,
    val enableMemoryOnly: Boolean = ProtectionOption.MEMORY_ONLY in protectionOptions,
    val enableX5Kernel: Boolean = ProtectionOption.ANTI_DEBUG in protectionOptions,

    // 显示 / 行为（APK）
    val enableFullscreenMode: Boolean = false,
    val enableImmersiveMode: Boolean = false,
    val enableKeepScreenOn: Boolean = false,
    val enableOrientationLock: Boolean = false,
    val selectedOrientation: String = "AUTO",
    val enablePullToRefresh: Boolean = false,
    val enableLoadingAnimation: Boolean = false,
    val enableCrashReport: Boolean = true,
    val statusBarColor: String = "",
    val statusBarAutoAdapt: Boolean = statusBarColor.isBlank(),
    val statusBarColorSource: String = "auto",
    val statusBarColorWv: String = "",
    val statusBarAutoAdaptWv: Boolean = statusBarColorWv.isBlank(),
    val statusBarColorSourceWv: String = "auto",

    // 签名（APK / WebView 共用，无算法字段）
    val enableCustomSignature: Boolean = false,
    val keystoreFileUri: Uri? = null,
    val keystoreAlias: String = "",
    val keystoreStorePwd: String = "",
    val keystoreKeyPwd: String = "",
    val signingReference: String = "",

    // WebView 功能配置
    val enableWebViewZoom: Boolean = false,
    val enableJavaScript: Boolean = true,
    val enableDomStorage: Boolean = true,
    val enableDatabase: Boolean = false,
    val enableGeolocation: Boolean = false,
    val enableCache: Boolean = true,
    val enableCookies: Boolean = true,
    val enableMixedContent: Boolean = false,
    val enableFileAccess: Boolean = false,
    val enableContentAccess: Boolean = false,
    val enableFileAccessFromFileURLs: Boolean = false,
    val enableUniversalAccessFromFileURLs: Boolean = false,
    val selectedUserAgent: String = "DEFAULT",
    val customUserAgent: String = "",

    // 显示 / 行为（WebView）
    val enableFullscreenModeWv: Boolean = false,
    val enableImmersiveModeWv: Boolean = false,
    val enableKeepScreenOnWv: Boolean = false,
    val enableOrientationLockWv: Boolean = false,
    val selectedOrientationWv: String = "AUTO",
    val enablePullToRefreshWv: Boolean = false,
    val enableLoadingAnimationWv: Boolean = false,

    // 兼容旧字段（ProjectManager / ProjectCreator / 旧配置读取）
    val encryptHtml: Boolean = false,
    val encryptCss: Boolean = false,
    val encryptJs: Boolean = false,
    val obfuscateCode: Boolean = false,
    val encryptStrings: Boolean = false,
    val antiDebug: Boolean = false,
    val selectedEncryptionAlgorithm: EncryptionAlgorithm = EncryptionAlgorithm.AES_256_CBC
)