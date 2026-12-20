package com.zfsn.visiodroidstudio.creator

import android.content.Context
import android.net.Uri
import com.google.gson.GsonBuilder
import com.zfsn.visiodroidstudio.ApkPackagingMode
import com.zfsn.visiodroidstudio.BrandingImageSnapshot
import com.zfsn.visiodroidstudio.EncryptionAlgorithm
import com.zfsn.visiodroidstudio.ProjectInfo
import com.zfsn.visiodroidstudio.ProjectIdentity
import com.zfsn.visiodroidstudio.ProjectSigningCredentialStore
import com.zfsn.visiodroidstudio.ProjectConfigSigningSanitizer
import com.zfsn.visiodroidstudio.PackagingConfigCodec
import com.zfsn.visiodroidstudio.PackagingConfigState
import com.zfsn.visiodroidstudio.ProjectType
import com.zfsn.visiodroidstudio.ProtectionOption
import com.zfsn.visiodroidstudio.ShellSecurityPolicy
import com.zfsn.visiodroidstudio.WebResourceMode
import com.zfsn.visiodroidstudio.nativebridge.NativeModuleConfig
import com.zfsn.visiodroidstudio.nativebridge.NativeModuleLanguage
import com.zfsn.visiodroidstudio.copyBrandingImageWithLimit
import com.zfsn.visiodroidstudio.writeBrandingImageAtomically
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class ProjectCreator(private val context: Context) {

    private val gson = GsonBuilder().setPrettyPrinting().create()

    suspend fun createProject(config: ProjectConfig, projectDirectory: File? = null): ProjectCreationResult {
        return withContext(Dispatchers.IO) {
            try {
                val projectDir = projectDirectory ?: File(config.homeDirectory, config.appName)
                if (!projectDir.exists()) projectDir.mkdirs()
                val projectId = UUID.randomUUID().toString()
                val effectiveConfig = if (config.enableCustomSignature && config.keystoreFileUri != null) {
                    config.copy(signingReference = ProjectSigningCredentialStore.store(
                        context,
                        projectId,
                        config.keystoreFileUri,
                        config.keystoreAlias,
                        config.keystoreStorePwd,
                        config.keystoreKeyPwd
                    ))
                } else config

                // ── 1. 复制图标到项目目录（统一前缀命名） ─────────
                val savedIconName = copyIconToProject(config.iconUri, config.iconSnapshot, config.appName, projectDir)
                val savedSplashPath = copySplashToProject(config.splashImagePath, config.splashSnapshot, projectDir)

                // ── 2. 根据项目类型创建文件结构 ───────────────────
                when (config.projectType) {
                    ProjectType.WEB     -> createWebProject(projectDir, config)
                    ProjectType.APK     -> createApkProject(projectDir, config)
                    ProjectType.PHP     -> createPhpProject(projectDir, config)
                    ProjectType.NODEJS  -> createNodeProject(projectDir, config)
                }
                if (config.nativeModuleEnabled) {
                    NativeModuleConfig.ensureProjectFiles(projectDir, config.nativeModuleLanguage)
                    writeNativeBridgeExample(projectDir, config)
                }

                // ── 3. 写入主配置文件 project.json ────────────────
                writeProjectJson(projectDir, projectId, effectiveConfig, savedIconName, savedSplashPath)

                // ── 4. 写入详细功能配置文件 project_config.json ───
                writeDetailedConfigJson(projectDir, projectId, effectiveConfig, savedIconName, savedSplashPath)

                ProjectCreationResult(
                    success     = true,
                    message     = "项目创建成功",
                    projectPath = projectDir.absolutePath,
                    zipPath     = null
                )
            } catch (e: Exception) {
                ProjectCreationResult(false, "创建失败: ${e.message}", null)
            }
        }
    }

    // ──────────────────────────────────────────────────────────
    //  图标复制
    // ──────────────────────────────────────────────────────────
    private suspend fun copyIconToProject(iconUri: Uri?, snapshot: BrandingImageSnapshot?, appName: String, projectDir: File): String {
        if (iconUri == null && snapshot == null) return ""
        val safeAppName = appName.replace(Regex("[^a-zA-Z0-9_]"), "_").lowercase()
        val iconDir = File(projectDir, "assets/icon")
        val iconFileName = snapshot?.let { writeBrandingImageAtomically(it, iconDir, "project_icon_$safeAppName") }
            ?: iconUri?.let { copyBrandingImageWithLimit(context, it, iconDir, "project_icon_$safeAppName") }
            ?: return ""
        return "assets/icon/$iconFileName"
    }

    private suspend fun copySplashToProject(source: String, snapshot: BrandingImageSnapshot?, projectDir: File): String {
        if (source.isBlank() && snapshot == null) return ""
        return try {
            val splashDir = File(projectDir, "assets/branding")
            val fileName = snapshot?.let { writeBrandingImageAtomically(it, splashDir, "splash_image") }
                ?: copyBrandingImageWithLimit(context, Uri.parse(source), splashDir, "splash_image")
                ?: return ""
            "assets/branding/$fileName"
        } catch (_: Exception) {
            source.takeIf { !it.startsWith("content:") && !it.startsWith("file:") }.orEmpty()
        }
    }

    // ──────────────────────────────────────────────────────────
    //  Web 项目文件创建
    // ──────────────────────────────────────────────────────────
    private fun createWebProject(projectDir: File, config: ProjectConfig) {
        val webDir = File(projectDir, "web").apply { mkdirs() }

        // index.html
        File(webDir, "index.html").writeText(
            buildWebIndexHtml(config.appName, config.versionName)
        )
        // style.css
        File(webDir, "style.css").writeText(buildWebCss())
        // app.js
        File(webDir, "app.js").writeText(buildWebJs(config.appName))
    }

    // ──────────────────────────────────────────────────────────
    //  APK 项目文件创建
    // ──────────────────────────────────────────────────────────
    private fun createApkProject(projectDir: File, config: ProjectConfig) {
        val appDir = File(projectDir, safeSourceDir(config.webSourcePath, "app")).apply { mkdirs() }
        val entryFile = safeEntryFile(config.entryFileName, "index.html")

        // APK 项目的默认 HTML 模板（与 Web 不同，风格更像 App 启动页）
        File(appDir, entryFile).writeText(
            buildApkIndexHtml(config.appName, config.versionName, config.packageName)
        )
    }

    private fun createPhpProject(projectDir: File, config: ProjectConfig) {
        val appDir = File(projectDir, safeSourceDir(config.webSourcePath, "app")).apply { mkdirs() }
        File(appDir, safeEntryFile(config.entryFileName, "index.php")).writeText(buildPhpIndex(config.appName, config.versionName))
    }

    // ──────────────────────────────────────────────────────────
    //  Node.js 项目文件创建
    // ──────────────────────────────────────────────────────────
    private fun createNodeProject(projectDir: File, config: ProjectConfig) {
        val appDir = File(projectDir, safeSourceDir(config.webSourcePath, "app")).apply { mkdirs() }
        File(appDir, "package.json").writeText(buildNodePackageJson(config.appName))
        File(appDir, "server.js").writeText(buildNodeServerJs(config.appName))
        File(appDir, "public").mkdirs()
        File(appDir, "public/index.html").writeText(buildNodeIndexHtml(config.appName, config.versionName))
    }

    private fun safeSourceDir(path: String, fallback: String): String {
        val normalized = path.trim().replace('\\', '/').trim('/')
        if (normalized.isBlank()) return ""
        val segments = normalized.split('/')
            .map { segment -> segment.trim().filter { it.isLetterOrDigit() || it == '_' || it == '-' || it == '.' } }
            .filter { it.isNotBlank() && it != "." && it != ".." }
        return segments.joinToString("/").takeIf { it.isNotBlank() } ?: fallback
    }

    private fun safeEntryFile(path: String, fallback: String): String {
        val normalized = path.trim().replace('\\', '/').trim('/')
        return normalized.takeIf { it.isNotBlank() && !it.contains("..") } ?: fallback
    }

    // ──────────────────────────────────────────────────────────
    //  写入 project.json（基础元数据）
    // ──────────────────────────────────────────────────────────
    private fun writeProjectJson(projectDir: File, projectId: String, config: ProjectConfig, iconPath: String, splashImagePath: String) {
        val now = System.currentTimeMillis()
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(now))

        val map = linkedMapOf(
            "appName"     to config.appName,
            "packageName" to config.packageName,
            "versionName" to config.versionName,
            "versionCode" to config.versionCode,
            "projectType" to config.projectType.name,
            "websiteUrl"  to config.websiteUrl,
            "iconPath"    to iconPath,
            "splashImagePath" to splashImagePath,
            "webSourcePath" to config.webSourcePath,
            "entryFileName" to config.entryFileName,
            "packagingMode" to config.packagingMode.toString(),
            "resourceMode" to config.resourceMode.toString(),
            "nativeModuleEnabled" to config.nativeModuleEnabled,
            "nativeModuleAbis" to NativeModuleConfig.normalizeAbis(config.nativeModuleAbis),
            "nativeModuleLanguage" to config.nativeModuleLanguage.name,
            "nativeSimpleProtectionEnabled" to (config.nativeModuleEnabled && config.nativeSimpleProtectionEnabled),
            "enablePackageProtection" to config.enablePackageProtection,
            "protectionOptions" to config.protectionOptions.map { it.name }.sorted(),
            "startupPerformanceMode" to config.startupPerformanceMode,
            "createTime"  to now,
            "createDate"  to dateStr,
            "lastModified" to now,
            "generatedBy" to "VisioDroid Studio"
        )

        val json = JSONObject(gson.toJson(map))
        ProjectIdentity.put(json, projectId)
        PackagingConfigCodec.writeInto(json, PackagingConfigState(config.projectType, config.packagingMode, config.resourceMode, config.enablePackageProtection, config.protectionOptions))
        NativeModuleConfig.writeInto(json, config.nativeModuleEnabled, config.nativeModuleAbis, config.nativeSimpleProtectionEnabled, config.nativeModuleLanguage)
        File(projectDir, "project.json").writeText(ProjectConfigSigningSanitizer.sanitize(json).toString(2))
    }

    // ──────────────────────────────────────────────────────────
    //  写入 project_config.json（详细功能开关）
    //  ★ FIX：改用 JSONObject 写入，保证 options 数组和所有新保护字段正确写入，
    //          与 EditorScreen.parseProjectConfigDataFromJson() v2格式对齐。
    // ──────────────────────────────────────────────────────────
    private fun writeDetailedConfigJson(projectDir: File, projectId: String, config: ProjectConfig, iconPath: String, splashImagePath: String) {
        val now = System.currentTimeMillis()
        val opts = config.protectionOptions

        val json = JSONObject()
        ProjectIdentity.put(json, projectId)
        PackagingConfigCodec.writeInto(json, PackagingConfigState(config.projectType, config.packagingMode, config.resourceMode, config.enablePackageProtection, config.protectionOptions))
        json.put("appName",      config.appName)
        json.put("packageName",  config.packageName)
        json.put("versionName",  config.versionName)
        json.put("versionCode",  config.versionCode)
        json.put("websiteUrl",   config.websiteUrl)
        json.put("iconPath",     iconPath)
        json.put("splashImagePath", splashImagePath)
        json.put("webSourcePath", config.webSourcePath)
        json.put("entryFileName", config.entryFileName)
        json.put("protectionOptions", JSONArray().apply {
            opts.forEach { put(it.name) }
        })
        json.put("minSdk", config.minSdk.coerceIn(26, 36))
        json.put("targetSdk", config.targetSdk.coerceIn(maxOf(33, config.minSdk.coerceIn(26, 36)), 36))
        json.put("compileSdk", 36)
        NativeModuleConfig.writeInto(json, config.nativeModuleEnabled, config.nativeModuleAbis, config.nativeSimpleProtectionEnabled, config.nativeModuleLanguage)
        json.put("startupPerformanceMode", config.startupPerformanceMode)
        json.put("selectedPermissions", JSONArray().apply {
            config.selectedPermissions.distinct().sorted().forEach { put(it) }
        })
        json.put("createTime",   now)
        json.put("lastModified", now)

        when (config.projectType) {
            ProjectType.WEB -> {
                val features = JSONObject().apply {
                    put("htmlTemplate", true)
                    put("cssTemplate",  true)
                    put("jsTemplate",   true)
                }
                json.put("features", features)
                json.put("packageProtection", JSONObject().apply {
                    put("enabled", config.enablePackageProtection)
                    put("options", JSONArray().apply { opts.forEach { put(it.name) } })
                    put("aesEncryption", ProtectionOption.AES_256_GCM in opts)
                    put("keyTransform", ProtectionOption.KEY_DERIVATION in opts)
                    put("memoryOnly", ProtectionOption.MEMORY_ONLY in opts)
                    put("filenameHash", ProtectionOption.FILENAME_HASH in opts)
                    put("integrityCheck", ProtectionOption.INTEGRITY_CHECK in opts)
                })
            }

            ProjectType.APK, ProjectType.PHP -> {
                val display = JSONObject().apply {
                    put("enableFullscreenMode",  config.enableFullscreenMode)
                    put("enableImmersiveMode",   config.enableImmersiveMode)
                    put("enableKeepScreenOn",    config.enableKeepScreenOn)
                    put("enableOrientationLock", config.enableOrientationLock)
                    put("selectedOrientation",   config.selectedOrientation)
                    put("enablePullToRefresh",   config.enablePullToRefresh)
                    put("enableLoadingAnimation", config.enableLoadingAnimation)
                    put("enableCrashReport",     config.enableCrashReport)
                    put("statusBarColor",        config.statusBarColor)
                    put("statusBarAutoAdapt",    config.statusBarAutoAdapt)
                    put("statusBarColorSource",  config.statusBarColorSource)
                }
                json.put("display", display)

                // ★ FIX：写入完整 v2 格式 packageProtection（含 options 数组 + 所有布尔保护字段）
                val prot = JSONObject().apply {
                    put("enabled",          config.enablePackageProtection)
                    // v2 options 数组（parseProjectConfigDataFromJson 优先读这个）
                    put("options", JSONArray().apply {
                        opts.forEach { put(it.name) }
                    })
                    // 同时保留布尔字段兼容旧格式读取
                    put("aesEncryption",    ProtectionOption.AES_256_GCM in opts)
                    put("keyTransform",     ProtectionOption.KEY_DERIVATION   in opts)
                    put("memoryOnly",       ProtectionOption.MEMORY_ONLY      in opts)
                    put("antiDebug",        false)
                    put("filenameHash",     ProtectionOption.FILENAME_HASH in opts)
                    put("junkInjection",    false)
                    put("configObfuscate",  false)
                    put("integrityCheck",   ProtectionOption.INTEGRITY_CHECK in opts)
                    put("signatureVerify",  ProtectionOption.SIGNATURE_VERIFY in opts)
                    put("rootDetect",       ProtectionOption.ROOT_DETECT      in opts)
                    put("emulatorDetect",   ProtectionOption.EMULATOR_DETECT  in opts)
                    put("hookDetect",       ProtectionOption.HOOK_DETECT      in opts)
                    put("screenshotProtect", ProtectionOption.SCREENSHOT_PROTECT in opts)
                    put("vpnProxyDetect",    ProtectionOption.VPN_PROXY_DETECT   in opts)
                    put("cloneAppDetect",    ProtectionOption.CLONE_APP_DETECT   in opts)
                    // 自定义检测包名/特征（用户在编辑器填写）
                    put("customDetectList", config.customDetectList.trim())
                }
                json.put("packageProtection", prot)
                json.put("securityPolicy", config.securityPolicy.toJson())
                json.put("startupPerformanceMode", config.startupPerformanceMode)

                val sig = JSONObject().apply {
                    put("enableCustomSignature", config.enableCustomSignature)
                    put("signingReference",      config.signingReference)
                    put("hasKeystore",           config.signingReference.isNotBlank())
                }
                json.put("signature", sig)
            }

            ProjectType.NODEJS -> {
                val wv = JSONObject().apply {
                    put("enableJavaScript",                  config.enableJavaScript)
                    put("enableDomStorage",                  config.enableDomStorage)
                    put("enableDatabase",                    config.enableDatabase)
                    put("enableGeolocation",                 config.enableGeolocation)
                    put("enableCache",                       config.enableCache)
                    put("enableCookies",                     config.enableCookies)
                    put("enableMixedContent",                config.enableMixedContent)
                    put("enableFileAccess",                  config.enableFileAccess)
                    put("enableContentAccess",               config.enableContentAccess)
                    put("enableFileAccessFromFileURLs",      config.enableFileAccessFromFileURLs)
                    put("enableUniversalAccessFromFileURLs", config.enableUniversalAccessFromFileURLs)
                    put("enableWebViewZoom",                 config.enableWebViewZoom)
                    put("selectedUserAgent",                 config.selectedUserAgent)
                    put("customUserAgent",                   config.customUserAgent)
                }
                json.put("webviewSettings", wv)
                val display = JSONObject().apply {
                    put("enableFullscreenMode",  config.enableFullscreenModeWv)
                    put("enableImmersiveMode",   config.enableImmersiveModeWv)
                    put("enableKeepScreenOn",    config.enableKeepScreenOnWv)
                    put("enableOrientationLock", config.enableOrientationLockWv)
                    put("selectedOrientation",   config.selectedOrientationWv)
                    put("enablePullToRefresh",   config.enablePullToRefreshWv)
                    put("enableLoadingAnimation", config.enableLoadingAnimationWv)
                    put("enableCrashReport",     config.enableCrashReport)
                    put("statusBarColor",        config.statusBarColorWv)
                    put("statusBarAutoAdapt",    config.statusBarAutoAdaptWv)
                    put("statusBarColorSource",  config.statusBarColorSourceWv)
                }
                json.put("display", display)

                // Node.js APK 运行仍复用壳端 WebView 展示本地服务页面。
                val prot = JSONObject().apply {
                    put("enabled",          config.enablePackageProtection)
                    put("options", JSONArray().apply {
                        opts.forEach { put(it.name) }
                    })
                    put("aesEncryption",    ProtectionOption.AES_256_GCM in opts)
                    put("keyTransform",     ProtectionOption.KEY_DERIVATION   in opts)
                    put("memoryOnly",       ProtectionOption.MEMORY_ONLY      in opts)
                    put("antiDebug",        false)
                    put("filenameHash",     ProtectionOption.FILENAME_HASH in opts)
                    put("junkInjection",    false)
                    put("configObfuscate",  false)
                    put("integrityCheck",   ProtectionOption.INTEGRITY_CHECK in opts)
                    put("signatureVerify",  ProtectionOption.SIGNATURE_VERIFY in opts)
                    put("rootDetect",       ProtectionOption.ROOT_DETECT      in opts)
                    put("emulatorDetect",   ProtectionOption.EMULATOR_DETECT  in opts)
                    put("hookDetect",       ProtectionOption.HOOK_DETECT      in opts)
                    put("screenshotProtect", ProtectionOption.SCREENSHOT_PROTECT in opts)
                    put("vpnProxyDetect",    ProtectionOption.VPN_PROXY_DETECT   in opts)
                    put("cloneAppDetect",    ProtectionOption.CLONE_APP_DETECT   in opts)
                    // 自定义检测包名/特征（用户在编辑器填写）
                    put("customDetectList", config.customDetectList.trim())
                }
                json.put("packageProtection", prot)
                json.put("securityPolicy", config.securityPolicy.toJson())
                json.put("startupPerformanceMode", config.startupPerformanceMode)

                val sig = JSONObject().apply {
                    put("enableCustomSignature", config.enableCustomSignature)
                    put("signingReference",      config.signingReference)
                    put("hasKeystore",           config.signingReference.isNotBlank())
                }
                json.put("signature", sig)
            }
        }

        File(projectDir, "project_config.json").writeText(ProjectConfigSigningSanitizer.sanitize(json).toString(2))
    }

    private fun writeNativeBridgeExample(projectDir: File, config: ProjectConfig) {
        val sourceDir = File(projectDir, safeSourceDir(config.webSourcePath, "web")).apply { mkdirs() }
        val example = File(sourceDir, "native-bridge-example.js")
        if (!example.exists()) {
            example.writeText(
                """
                async function callVdsNative() {
                    const response = await VDSNative.call({ action: "ping" });
                    console.log(response);
                    return response;
                }
                """.trimIndent() + "\n"
            )
        }
        val testPage = File(sourceDir, "native-test.html")
        if (!testPage.exists()) testPage.writeText(buildNativeTestHtml())
    }

    private fun buildNativeTestHtml(): String = """
        <!DOCTYPE html>
        <html lang="zh-CN">
        <head>
            <meta charset="UTF-8">
            <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no">
            <title>VDS 原生 C 模块测试</title>
            <style>
                * { box-sizing: border-box; margin: 0; padding: 0; }
                body {
                    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
                    background: #0f1420;
                    color: #e6edf3;
                    padding: 16px;
                    line-height: 1.6;
                }
                h1 { font-size: 20px; margin-bottom: 8px; color: #7EB8FF; }
                .hint { font-size: 13px; color: #8b949e; margin-bottom: 20px; }
                .card {
                    background: #161b27;
                    border: 1px solid #30363d;
                    border-radius: 10px;
                    padding: 14px;
                    margin-bottom: 14px;
                }
                .card h2 { font-size: 15px; margin-bottom: 10px; color: #7EB8FF; }
                label { display: block; font-size: 13px; color: #8b949e; margin-bottom: 6px; }
                input[type="text"], input[type="number"] {
                    width: 100%;
                    background: #0d1117;
                    border: 1px solid #30363d;
                    border-radius: 6px;
                    padding: 10px 12px;
                    color: #e6edf3;
                    font-size: 14px;
                    margin-bottom: 10px;
                }
                button {
                    width: 100%;
                    background: #2f6fd8;
                    color: #fff;
                    border: none;
                    border-radius: 8px;
                    padding: 12px;
                    font-size: 14px;
                    font-weight: 600;
                    cursor: pointer;
                }
                button:active { background: #1f5fb8; }
                button.gray { background: #30363d; }
                button.gray:active { background: #21262d; }
                pre {
                    background: #0d1117;
                    border: 1px solid #30363d;
                    border-radius: 6px;
                    padding: 10px;
                    font-size: 12px;
                    overflow-x: auto;
                    white-space: pre-wrap;
                    word-break: break-all;
                    margin-top: 10px;
                    min-height: 20px;
                    color: #7ee787;
                }
                pre.err { color: #ff7b72; }
                .row { display: flex; gap: 10px; }
                .row > div { flex: 1; }
                .status { font-size: 12px; padding: 6px 10px; border-radius: 6px; display: inline-block; margin-bottom: 10px; }
                .status.ok { background: rgba(46,160,67,0.15); color: #7ee787; }
                .status.no { background: rgba(248,81,73,0.15); color: #ff7b72; }
            </style>
        </head>
        <body>
            <h1>VDS 原生 C 模块测试</h1>
            <p class="hint">该页面调用 libvdsuser.so 中的 vds_handle。仅在编译打包 APK 中可用，预览模式会返回结构化错误。</p>
            <span id="status" class="status no">未检测</span>

            <div class="card">
                <h2>1. Ping（连通性测试）</h2>
                <button onclick="doPing()">发送 ping</button>
                <pre id="out-ping">点击按钮查看结果</pre>
            </div>

            <div class="card">
                <h2>2. Add（加法运算）</h2>
                <div class="row">
                    <div><label>a</label><input type="number" id="add-a" value="17"></div>
                    <div><label>b</label><input type="number" id="add-b" value="25"></div>
                </div>
                <button onclick="doAdd()">计算 a + b</button>
                <pre id="out-add">点击按钮查看结果</pre>
            </div>

            <div class="card">
                <h2>3. Upper（字符串大写）</h2>
                <label>text</label>
                <input type="text" id="upper-text" value="hello VDS native module">
                <button onclick="doUpper()">转大写</button>
                <pre id="out-upper">点击按钮查看结果</pre>
            </div>

            <div class="card">
                <h2>4. Stats（字符统计）</h2>
                <label>text</label>
                <input type="text" id="stats-text" value="1234567890">
                <button onclick="doStats()">统计</button>
                <pre id="out-stats">点击按钮查看结果</pre>
            </div>

            <div class="card">
                <h2>5. 自定义 JSON 请求</h2>
                <label>request JSON</label>
                <input type="text" id="custom-json" value='{"action":"add","a":100,"b":200}'>
                <button onclick="doCustom()">发送</button>
                <button class="gray" onclick="runAll()" style="margin-top:8px">一键运行全部测试</button>
                <pre id="out-custom">点击按钮查看结果</pre>
            </div>

            <script>
                function checkBridge() {
                    if (typeof VDSNative === 'undefined' || typeof VDSNative.call !== 'function') {
                        document.getElementById('status').textContent = 'VDSNative.call 不可用（预览模式或未启用 C 模块）';
                        document.getElementById('status').className = 'status no';
                        return false;
                    }
                    document.getElementById('status').textContent = 'VDSNative.call 已就绪';
                    document.getElementById('status').className = 'status ok';
                    return true;
                }

                async function safeCall(request, outId) {
                    var el = document.getElementById(outId);
                    if (!checkBridge()) {
                        el.textContent = JSON.stringify({ ok: false, error: { code: 'BRIDGE_UNAVAILABLE' } }, null, 2);
                        el.className = 'err';
                        return null;
                    }
                    try {
                        var start = performance.now();
                        var res = await VDSNative.call(request);
                        var ms = (performance.now() - start).toFixed(2);
                        el.textContent = JSON.stringify(res, null, 2) + '\n耗时: ' + ms + ' ms';
                        el.className = (res && res.ok) ? '' : 'err';
                        return res;
                    } catch (e) {
                        el.textContent = String((e && e.message) || e);
                        el.className = 'err';
                        return null;
                    }
                }

                function doPing()  { return safeCall({ action: 'ping' }, 'out-ping'); }
                function doAdd()   { return safeCall({ action: 'add', a: Number(document.getElementById('add-a').value), b: Number(document.getElementById('add-b').value) }, 'out-add'); }
                function doUpper() { return safeCall({ action: 'upper', text: document.getElementById('upper-text').value }, 'out-upper'); }
                function doStats() { return safeCall({ action: 'stats', text: document.getElementById('stats-text').value }, 'out-stats'); }
                function doCustom(){
                    var raw = document.getElementById('custom-json').value;
                    var obj;
                    try { obj = JSON.parse(raw); } catch (_) { obj = raw; }
                    return safeCall(obj, 'out-custom');
                }

                async function runAll() {
                    await doPing();
                    await doAdd();
                    await doUpper();
                    await doStats();
                    await doCustom();
                }

                checkBridge();
            </script>
        </body>
        </html>
    """.trimIndent() + "\n"

    private fun ShellSecurityPolicy.toJson(): JSONObject = JSONObject().apply {
        put("disableBackup", disableBackup)
        put("disableWebViewDebugging", disableWebViewDebugging)
        put("disableProtectedFileAccess", disableProtectedFileAccess)
        put("blockViewSourceScheme", blockViewSourceScheme)
        put("openExternalLinksInBrowser", openExternalLinksInBrowser)
        put("noStoreProtectedResponses", noStoreProtectedResponses)
        put("enableSafeBrowsing", enableSafeBrowsing)
        put("blockCleartextNetwork", blockCleartextNetwork)
        put("enforceHttpsForRemote", enforceHttpsForRemote)
        put("blockIntentScheme", blockIntentScheme)
        put("blockExternalDownloads", blockExternalDownloads)
        put("disableGeolocation", disableGeolocation)
        put("blockMixedContent", blockMixedContent)
    }

    // ──────────────────────────────────────────────────────────
    //  HTML 模板
    // ──────────────────────────────────────────────────────────
    private fun buildWebIndexHtml(appName: String, version: String) = """
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>$appName</title>
    <link rel="stylesheet" href="style.css">
</head>
<body>
    <main class="container">
        <p class="eyebrow">WEB PROJECT</p>
        <h1>$appName</h1>
        <p class="summary">这是一个简约的 Web 初始模板。编辑 <code>index.html</code>、<code>style.css</code> 和 <code>app.js</code> 开始构建。</p>
        <div class="meta">
            <span>Version $version</span>
            <span>VisioDroid Studio</span>
        </div>
        <button class="btn-primary" onclick="App.start()">启动示例</button>
    </main>

    <script src="app.js"></script>
</body>
</html>
""".trimIndent()

    private fun buildWebCss() = """
* { margin: 0; padding: 0; box-sizing: border-box; }

:root {
    --primary: #6750A4;
    --surface: #F7F3FF;
    --card: #FFFFFF;
    --text: #1D1B20;
    --muted: #625B71;
    --line: rgba(103,80,164,0.16);
}

body {
    font-family: system-ui, -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif;
    background: var(--surface);
    color: var(--text);
    min-height: 100vh;
    display: grid;
    place-items: center;
    padding: 24px;
}

.container {
    width: min(100%, 520px);
    background: var(--card);
    border: 1px solid var(--line);
    border-radius: 28px;
    padding: 34px;
    box-shadow: 0 24px 70px rgba(54,40,88,0.16);
}

.eyebrow {
    color: var(--primary);
    font-size: 12px;
    font-weight: 800;
    letter-spacing: 0.14em;
    margin-bottom: 12px;
}
h1 { font-size: 32px; line-height: 1.15; margin-bottom: 14px; }
.summary { color: var(--muted); line-height: 1.8; margin-bottom: 22px; }
.meta { display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 24px; }
.meta span, code {
    background: rgba(103,80,164,0.10);
    color: var(--primary);
    padding: 6px 10px;
    border-radius: 999px;
    font-size: 12px;
}
code {
    font-family: monospace;
}
.btn-primary {
    background: var(--primary);
    color: white;
    border: none;
    padding: 12px 18px;
    border-radius: 14px;
    font-size: 15px;
    font-weight: 600;
    cursor: pointer;
}
.btn-primary:hover { opacity: 0.9; }
""".trimIndent()

    private fun buildWebJs(appName: String) = """
// $appName - VisioDroid Studio 生成的 Web 项目脚本
'use strict';

const App = {
    name: '$appName',

    start() {
        console.log(`[${'$'}{this.name}] 应用已启动`);
        this.showWelcome();
    },

    showWelcome() {
        const msg = document.createElement('div');
        msg.style.cssText = 'position:fixed;left:24px;right:24px;bottom:24px;background:#6750A4;color:white;padding:12px 16px;border-radius:14px;font-size:14px;font-weight:600;text-align:center;box-shadow:0 16px 40px rgba(54,40,88,.24);z-index:9999;';
        msg.textContent = `${'$'}{this.name} 已就绪，开始编辑吧`;
        document.body.appendChild(msg);
        setTimeout(() => msg.remove(), 3000);
    }
};

document.addEventListener('DOMContentLoaded', () => {
    console.log('$appName 加载完成 - 由 VisioDroid Studio 创建');
});
""".trimIndent()

    private fun buildApkIndexHtml(appName: String, version: String, packageName: String) = """
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no">
    <title>$appName</title>
    <style>
        * { margin: 0; padding: 0; box-sizing: border-box; }
        body {
            font-family: system-ui, -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif;
            background: #F2FAF2;
            color: #122017;
            min-height: 100vh;
            display: grid;
            place-items: center;
            padding: 24px;
        }
        .card {
            background: white;
            border: 1px solid rgba(76,175,80,.16);
            border-radius: 28px;
            padding: 34px;
            max-width: 520px;
            width: 100%;
            box-shadow: 0 24px 70px rgba(35,92,48,.14);
        }
        .eyebrow {
            color: #2E7D32;
            font-size: 12px;
            font-weight: 800;
            letter-spacing: .14em;
            margin-bottom: 12px;
        }
        h1 { font-size: 32px; line-height: 1.15; margin-bottom: 14px; }
        p { color: #4B5A50; line-height: 1.8; margin-bottom: 22px; }
        .meta { display: flex; flex-wrap: wrap; gap: 10px; }
        .meta span {
            background: rgba(76,175,80,.11);
            color: #2E7D32;
            padding: 6px 10px;
            border-radius: 999px;
            font-size: 12px;
        }
    </style>
</head>
<body>
    <div class="card">
        <p class="eyebrow">APK PROJECT</p>
        <h1>$appName</h1>
        <p>这是一个可打包为 Android APK 的初始模板。编辑 <strong>app/index.html</strong> 开始构建应用界面。</p>
        <div class="meta">
            <span>$packageName</span>
            <span>Version $version</span>
        </div>
    </div>
</body>
</html>
""".trimIndent()

    private fun buildPhpIndex(appName: String, version: String) = """
<?php
${'$'}appName = '$appName';
${'$'}version = '$version';
${'$'}time = date('Y-m-d H:i:s');
?>
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0, user-scalable=no">
    <title><?php echo htmlspecialchars(${'$'}appName); ?></title>
    <style>
        * { margin: 0; padding: 0; box-sizing: border-box; }
        body { font-family: system-ui, -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif; min-height: 100vh; display: grid; place-items: center; padding: 24px; background: #F5F6FF; color: #1f2433; }
        .card { width: 100%; max-width: 520px; background: white; border: 1px solid rgba(119,123,180,.18); border-radius: 28px; padding: 34px; box-shadow: 0 24px 70px rgba(60,65,130,.15); }
        .eyebrow { color: #4F5B93; font-size: 12px; font-weight: 800; letter-spacing: .14em; margin-bottom: 12px; }
        h1 { font-size: 32px; line-height: 1.15; margin-bottom: 14px; }
        p { color: #5c6275; line-height: 1.8; margin-bottom: 22px; }
        .meta { display: flex; flex-wrap: wrap; gap: 10px; }
        .meta span { background: rgba(119,123,180,.12); color: #4F5B93; padding: 6px 10px; border-radius: 999px; font-size: 12px; }
    </style>
</head>
<body>
    <main class="card">
        <p class="eyebrow">PHP APK PROJECT</p>
        <h1><?php echo htmlspecialchars(${'$'}appName); ?></h1>
        <p>这是一个支持 PHP runtime 的 APK 初始模板。编辑 <strong>app/index.php</strong> 开始构建动态页面。</p>
        <div class="meta">
            <span>PHP <?php echo PHP_VERSION; ?></span>
            <span>Version <?php echo htmlspecialchars(${'$'}version); ?></span>
            <span><?php echo htmlspecialchars(${'$'}time); ?></span>
        </div>
    </main>
</body>
</html>
""".trimIndent()

    private fun buildNodePackageJson(appName: String) = """
{
  "name": "${appName.lowercase(Locale.getDefault()).replace(Regex("[^a-z0-9_-]"), "-")}",
  "version": "1.0.0",
  "scripts": {
    "dev": "node server.js",
    "start": "node server.js"
  },
  "dependencies": {}
}
""".trimIndent()

    private fun buildNodeServerJs(appName: String) = """
const http = require('http');
const fs = require('fs');
const path = require('path');

const port = Number(process.env.PORT || 3000);
const publicDir = path.join(__dirname, 'public');

const mimeTypes = {
  '.html': 'text/html; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.svg': 'image/svg+xml; charset=utf-8'
};

http.createServer((req, res) => {
  const urlPath = decodeURIComponent((req.url || '/').split('?')[0]);
  const safePath = urlPath === '/' ? '/index.html' : urlPath;
  const target = path.normalize(path.join(publicDir, safePath));
  if (!target.startsWith(publicDir)) {
    res.writeHead(403);
    res.end('Forbidden');
    return;
  }
  fs.readFile(target, (err, data) => {
    if (err) {
      res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
      res.end('Not Found');
      return;
    }
    res.writeHead(200, { 'Content-Type': mimeTypes[path.extname(target)] || 'application/octet-stream' });
    res.end(data);
  });
}).listen(port, '127.0.0.1', () => {
  console.log('$appName running at http://127.0.0.1:' + port);
});
""".trimIndent()

    private fun buildNodeIndexHtml(appName: String, version: String) = """
<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>$appName</title>
    <style>
        body { margin: 0; min-height: 100vh; display: grid; place-items: center; font-family: system-ui, sans-serif; background: #F4FFF5; color: #123018; }
        main { width: min(520px, calc(100vw - 48px)); padding: 34px; border-radius: 28px; background: white; box-shadow: 0 24px 70px rgba(30, 110, 48, .14); }
        .eyebrow { color: #3C873A; font-size: 12px; font-weight: 800; letter-spacing: .14em; }
        h1 { margin: 12px 0; font-size: 32px; }
        p { line-height: 1.8; color: #516356; }
        code { padding: 2px 6px; border-radius: 8px; background: rgba(104, 160, 99, .14); }
    </style>
</head>
<body>
    <main>
        <p class="eyebrow">NODE.JS PROJECT</p>
        <h1>$appName</h1>
        <p>这是一个 Node.js 项目模板。编辑 <code>app/server.js</code> 和 <code>app/public/index.html</code> 开始开发。</p>
        <p>Version $version</p>
    </main>
</body>
</html>
""".trimIndent()
}

// ── 配置数据类 ────────────────────────────────────────────────
data class ProjectConfig(
    val appName:       String,
    val packageName:   String,
    val versionName:   String,
    val versionCode:   Int,
    val projectType:   ProjectType,
    val homeDirectory: String,
    val iconUri:       Uri?   = null,
    val iconSnapshot: BrandingImageSnapshot? = null,
    val iconPath:      String = "",
    val splashImagePath: String = "",
    val splashSnapshot: BrandingImageSnapshot? = null,
    val websiteUrl:    String = "",

    // 打包路径
    val webSourcePath: String = "web",
    val entryFileName: String = "index.html",
    val packagingMode: ApkPackagingMode = ApkPackagingMode.COMPILE,
    val resourceMode: WebResourceMode = WebResourceMode.BUNDLED_ASSETS,
    val minSdk: Int = 26,
    val targetSdk: Int = 36,
    val compileSdk: Int = 36,

    val nativeModuleEnabled: Boolean = false,
    val nativeModuleAbis: List<String> = emptyList(),
    val nativeModuleLanguage: NativeModuleLanguage = NativeModuleLanguage.C,
    val nativeSimpleProtectionEnabled: Boolean = false,

    // ★ FIX：新增 protectionOptions，是保护配置的唯一真实来源
    val protectionOptions: Set<ProtectionOption> = emptySet(),
    /** 自定义检测包名/特征，逗号分隔（用户在编辑器填写，写入壳端 vds_config.json） */
    val customDetectList: String = "",
    val selectedPermissions: List<String> = emptyList(),
    val securityPolicy: ShellSecurityPolicy = ShellSecurityPolicy(),
    val startupPerformanceMode: String = "BALANCED",

    // 打包保护（从 protectionOptions 派生，保留兼容旧代码）
    val enablePackageProtection: Boolean = false,
    val enableAesEncryption:     Boolean = ProtectionOption.AES_256_GCM in protectionOptions,
    val enableEmojiEncoding:     Boolean = false,  // 已废弃
    val enableKeyTransform:      Boolean = ProtectionOption.KEY_DERIVATION in protectionOptions,
    val enableMemoryOnly:        Boolean = ProtectionOption.MEMORY_ONLY    in protectionOptions,
    val enableX5Kernel:          Boolean = false,

    // APK 显示
    val enableFullscreenMode:  Boolean = false,
    val enableImmersiveMode:   Boolean = false,
    val enableKeepScreenOn:    Boolean = false,
    val enableOrientationLock: Boolean = false,
    val selectedOrientation:   String  = "AUTO",
    // 壳 APK 行为
    val enablePullToRefresh:   Boolean = false,
    val enableLoadingAnimation: Boolean = false,
    val enableCrashReport:     Boolean = true,
    val statusBarColor:        String  = "",
    val statusBarAutoAdapt:    Boolean = statusBarColor.isBlank(),
    val statusBarColorSource:  String  = "auto",

    // 签名
    val enableCustomSignature: Boolean = false,
    val keystoreFileUri:       Uri?    = null,
    val keystoreAlias:         String  = "",
    val keystoreStorePwd:      String  = "",
    val keystoreKeyPwd:        String  = "",
    val signingReference:      String  = "",

    // WebView 功能
    val enableWebViewZoom:                 Boolean = false,
    val enableJavaScript:                  Boolean = true,
    val enableDomStorage:                  Boolean = true,
    val enableDatabase:                    Boolean = false,
    val enableGeolocation:                 Boolean = false,
    val enableCache:                       Boolean = true,
    val enableCookies:                     Boolean = true,
    val enableMixedContent:                Boolean = false,
    val enableFileAccess:                  Boolean = false,
    val enableContentAccess:               Boolean = false,
    val enableFileAccessFromFileURLs:      Boolean = false,
    val enableUniversalAccessFromFileURLs: Boolean = false,
    val selectedUserAgent:                 String  = "DEFAULT",
    val customUserAgent:                   String  = "",

    // WebView 显示
    val enableFullscreenModeWv:  Boolean = false,
    val enableImmersiveModeWv:   Boolean = false,
    val enableKeepScreenOnWv:    Boolean = false,
    val enableOrientationLockWv: Boolean = false,
    val selectedOrientationWv:   String  = "AUTO",
    // Node.js 壳 APK 行为
    val enablePullToRefreshWv:   Boolean = false,
    val enableLoadingAnimationWv: Boolean = false,
    val statusBarColorWv:        String  = "",
    val statusBarAutoAdaptWv:    Boolean = statusBarColorWv.isBlank(),
    val statusBarColorSourceWv:  String  = "auto",

    // 兼容旧字段
    val encryptHtml:               Boolean           = false,
    val encryptCss:                Boolean           = false,
    val encryptJs:                 Boolean           = false,
    val obfuscateCode:             Boolean           = false,
    val encryptStrings:            Boolean           = false,
    val antiDebug:                 Boolean           = false,
    val selectedEncryptionAlgorithm: EncryptionAlgorithm = EncryptionAlgorithm.AES_256_CBC
)

data class ProjectCreationResult(
    val success:     Boolean,
    val message:     String,
    val projectPath: String?,
    val zipPath:     String? = null
)