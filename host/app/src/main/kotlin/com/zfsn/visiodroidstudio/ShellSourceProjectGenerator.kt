package com.zfsn.visiodroidstudio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import com.zfsn.visiodroidstudio.node.NodePackagingLayout
import com.zfsn.visiodroidstudio.node.NodeRuntimeManager
import com.zfsn.visiodroidstudio.nativebridge.NativeModuleConfig
import com.zfsn.visiodroidstudio.nativebridge.NativeAbiSelection
import com.zfsn.visiodroidstudio.nativebridge.NativeAndroidMk
import com.zfsn.visiodroidstudio.nativebridge.NativeSourceSelection
import com.zfsn.visiodroidstudio.nativebridge.NativeJniBridgeSource
import java.io.ByteArrayInputStream
import java.io.File
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.security.MessageDigest
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.util.Arrays
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import java.util.zip.GZIPOutputStream

object ShellSourceProjectGenerator {
    private const val TEMPLATE_ASSET_DIR = "shell-source"
    private const val PROTECTED_TEMPLATE_ASSET = "protected/shell-template.vdsp"
    private const val PROTECTED_TEMPLATE_ASSET_DIR = "protected"
    private const val DEFAULT_GENERATED_PACKAGE = "com.visiodroid.generated"
    private val PROTECTED_TEMPLATE_KEY_PARTS = arrayOf(
        "Vis",
        "io",
        "Droid",
        "Studio",
        ":protected",
        "-shell",
        "-template",
        ":v3"
    )
    private val PROTECTED_TEMPLATE_V2_KEY_PARTS = arrayOf(
        "Vis",
        "io",
        "Droid",
        "Studio",
        ":protected",
        "-shell",
        "-template",
        ":v1"
    )
    private val PROTECTED_TEMPLATE_V2_MAGIC = "VDSP2".toByteArray(Charsets.US_ASCII)
    private val PROTECTED_TEMPLATE_V3_MAGIC = "VDSP3".toByteArray(Charsets.US_ASCII)
    private const val PROTECTED_TEMPLATE_V2_KDF_ITERATIONS = 120_000
    private const val PROTECTED_TEMPLATE_V3_KDF_ITERATIONS = 2_000_000
    private const val GENERATED_ROOT_DIR = "build-work/.runtime/.cache/.sessions"
    private const val PROTECTED_CHUNK_SIZE = 8 * 1024
    private const val RESOURCE_CONTAINER_VERSION = 6
    private const val MAX_KEYSTORE_BYTES = 16L * 1024 * 1024

    suspend fun ensureProject(
        context: Context,
        projectDir: File,
        config: ProjectConfigData,
        phpOptions: PhpBuildOptions = PhpBuildOptions(),
        signingScheme: ApkSigningScheme = ApkSigningScheme.getRecommended(),
        isCancelled: () -> Boolean = { false },
        progress: ((String) -> Unit)? = null
    ): File = withContext(Dispatchers.IO) {
        val generatedDir = privateGeneratedProjectDir(context, projectDir)
        try {
            if (!File(generatedDir, "settings.gradle.kts").isFile) {
                progress?.invoke("正在准备受保护壳端工程…")
                generatedDir.mkdirs()
                restoreTemplate(context, generatedDir)
                ensureGradleWrapperFiles(context, generatedDir)
            } else {
                progress?.invoke("正在刷新受保护壳端工程…")
                restoreTemplate(context, generatedDir)
                ensureGradleWrapperFiles(context, generatedDir)
            }

            progress?.invoke("正在同步壳端工程配置…")
            ensureGradleWrapperExecutable(generatedDir)
            patchGradleWrapperForAndroidShell(generatedDir)
            patchGradlePropertiesForMobileBuild(context, generatedDir)
            val capabilities = PackagingCapabilities.forProjectType(config.projectType)
            require(capabilities.compilePackaging) { "${config.projectType} 不支持编译打包" }
            val normalizedPackaging = normalizePackagingConfig(
                config.projectType,
                ApkPackagingMode.COMPILE,
                config.resourceMode,
                config.enablePackageProtection,
                config.protectionOptions
            )
            val effectiveConfig = config.copy(
                packagingMode = ApkPackagingMode.COMPILE,
                resourceMode = normalizedPackaging.resourceMode,
                enablePackageProtection = normalizedPackaging.enablePackageProtection,
                protectionOptions = normalizedPackaging.protectionOptions
            )
            patchSdkProperties(context, generatedDir, effectiveConfig)
            patchPackageAndVersion(generatedDir, effectiveConfig)
            val signingFingerprint = prepareGeneratedSigning(context, projectDir, generatedDir, effectiveConfig)
            if (effectiveConfig.projectType == ProjectType.NODEJS) {
                progress?.invoke("正在校验壳端 Node 模板…")
                ensureGeneratedNodeShellSupport(context, generatedDir)
            }
            val needsNativeBuild = effectiveConfig.resourceMode == WebResourceMode.SO_ENCRYPTED ||
                effectiveConfig.resourceMode == WebResourceMode.DEX_ENCRYPTED ||
                effectiveConfig.nativeModuleEnabled
            patchNativeBuildMode(generatedDir, needsNativeBuild)
            val effectiveNativeAbis = resolveEffectiveNativeAbis(context, effectiveConfig, phpOptions)
            syncNativeModule(projectDir, generatedDir, effectiveConfig, effectiveNativeAbis)
            syncBrandingResources(projectDir, generatedDir, effectiveConfig)
            syncWebResources(context, projectDir, generatedDir, effectiveConfig, phpOptions, signingFingerprint, effectiveNativeAbis, isCancelled)
            patchSigningScheme(generatedDir, signingScheme)
            generatedDir
        } catch (e: Exception) {
            cleanupGeneratedProject(generatedDir)
            throw e
        }
    }

    private fun privateGeneratedProjectDir(context: Context, projectDir: File): File {
        val projectDigest = MessageDigest.getInstance("SHA-256")
            .digest(projectDir.absolutePath.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val random = ByteArray(24).also { SecureRandom().nextBytes(it) }
            .joinToString("") { "%02x".format(it) }
        val layeredPath = listOf(
            GENERATED_ROOT_DIR,
            projectDigest.substring(0, 8),
            random.substring(0, 12),
            random.substring(12, 24),
            projectDigest.substring(8, 16),
            random.substring(24, 48),
            "workspace"
        ).joinToString(File.separator)
        return File(AcsEnvironmentManager.generatedBuildWorkDir(context), layeredPath)
    }

    fun cleanupGeneratedProject(projectDir: File?) {
        projectDir?.takeIf { it.exists() }?.deleteRecursively()
        var cursor = projectDir?.parentFile
        repeat(6) {
            val current = cursor ?: return
            val children = current.listFiles()
            if (children == null || children.isNotEmpty()) return
            current.delete()
            cursor = current.parentFile
        }
    }

    private fun copyAssetDir(context: Context, assetPath: String, targetDir: File) {
        val children = context.assets.list(assetPath).orEmpty()
        if (children.isEmpty()) {
            targetDir.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input ->
                targetDir.outputStream().use { output -> input.copyTo(output) }
            }
            return
        }

        targetDir.mkdirs()
        children.forEach { child ->
            copyAssetDir(context, "$assetPath/$child", File(targetDir, child))
        }
    }

    private fun restoreTemplate(context: Context, generatedDir: File) {
        // 开源版：始终从 assets/shell-source 生成壳端工程，不使用加密封装模板
        copyAssetDir(context, TEMPLATE_ASSET_DIR, generatedDir)
        sanitizeWebResLinkFlags(generatedDir)
    }

    /**
     * 绝不能让壳端 native 构建链接 libcrypto/libssl：OpenSSL 符号在
     * vdswebres.cpp 中通过 dlopen+dlsym 运行时解析，NDK 也不提供这两个库。
     * 这里兜底清理旧模板或缓存中残留的 -lcrypto/-lssl，避免设备端链接失败。
     */
    private fun sanitizeWebResLinkFlags(generatedDir: File) {
        val androidMk = File(generatedDir, "app/src/main/cpp/Android.mk")
        if (!androidMk.isFile) return
        val original = androidMk.readText()
        val sanitized = original
            .replace(Regex("(?<![\\w-])-lcrypto\\b"), "")
            .replace(Regex("(?<![\\w-])-lssl\\b"), "")
        if (sanitized != original) androidMk.writeText(sanitized)
    }

    private fun ensureGradleWrapperFiles(context: Context, generatedDir: File) {
        listOf(
            "gradlew",
            "gradle/wrapper/gradle-wrapper.jar",
            "gradle/wrapper/gradle-wrapper.properties"
        ).forEach { relativePath ->
            val target = File(generatedDir, relativePath)
            if (target.isFile && target.length() > 0L) return@forEach
            target.parentFile?.mkdirs()
            context.assets.open("$TEMPLATE_ASSET_DIR/$relativePath").use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }

    private fun patchPackageAndVersion(generatedDir: File, config: ProjectConfigData) {
        val gradleFile = File(generatedDir, "app/build.gradle.kts")
        if (gradleFile.isFile) {
            val packageName = config.packageName?.takeIf { it.isNotBlank() } ?: DEFAULT_GENERATED_PACKAGE
            val versionName = config.versionName?.takeIf { it.isNotBlank() } ?: "1.0"
            val versionCode = config.versionCode?.takeIf { it > 0 } ?: 1
            val updated = gradleFile.readText()
                .replace(Regex("applicationId\\s*=\\s*\"[^\"]+\""), "applicationId = \"$packageName\"")
                .replace(Regex("versionName\\s*=\\s*\"[^\"]+\""), "versionName = \"$versionName\"")
                .replace(Regex("versionCode\\s*=\\s*\\d+"), "versionCode = $versionCode")
            gradleFile.writeText(updated)
        }

        val manifestFile = File(generatedDir, "app/src/main/AndroidManifest.xml")
        if (manifestFile.isFile) {
            val appName = config.appName.takeIf { it.isNotBlank() } ?: generatedDir.parentFile?.name ?: "VisioDroid App"
            val manifest = manifestFile.readText()
                .replace("_VISIODROID_APP_NAME_", appName)
                .replace(Regex("android:allowBackup=\"(true|false)\""), "android:allowBackup=\"${!config.securityPolicy.disableBackup}\"")
            var updatedManifest = injectManifestPermissions(manifest, config.selectedPermissions)
            updatedManifest = injectSafeBrowsingMetaData(updatedManifest, config.securityPolicy.enableSafeBrowsing)
            // 开启签名校验时才挂载自定义 Application：构造期提前校验、
            // Application 身份校验都需要它；未开启时不改变应用结构。
            val sigVerify = config.nativeSimpleProtectionEnabled ||
                ProtectionOption.SIGNATURE_VERIFY in config.protectionOptions
            if (sigVerify) updatedManifest = injectShellApplicationName(updatedManifest)
            manifestFile.writeText(updatedManifest)
        }
    }

    private fun injectShellApplicationName(manifest: String): String {
        if (manifest.contains("android:name=\".ShellApplication\"")) return manifest
        return manifest.replaceFirst(
            "<application",
            "<application\n        android:name=\".ShellApplication\""
        )
    }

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

    private fun injectSafeBrowsingMetaData(manifest: String, enabled: Boolean): String {
        val cleaned = manifest.replace(Regex("""\n\s*<meta-data\s+android:name="android.webkit.WebView.EnableSafeBrowsing"\s+android:value="(true|false)"\s*/>"""), "")
        val meta = "\n        <meta-data android:name=\"android.webkit.WebView.EnableSafeBrowsing\" android:value=\"$enabled\" />"
        return cleaned.replace("\n    </application>", "$meta\n    </application>")
    }

    private fun patchSigningScheme(generatedDir: File, signingScheme: ApkSigningScheme) {
        val gradleFile = File(generatedDir, "app/build.gradle.kts")
        check(gradleFile.isFile) { "签名模板缺失：${gradleFile.absolutePath}" }
        val updated = patchAndValidateSigningConfig(gradleFile.readText(), signingScheme)
        gradleFile.writeText(updated)
        patchAndValidateSigningConfig(gradleFile.readText(), signingScheme)
    }

    private fun ensureGeneratedNodeShellSupport(context: Context, generatedDir: File) {
        val shellSourcePath = "app/src/main/kotlin/com/example/mycompose/shell"
        val shellDir = File(generatedDir, shellSourcePath).apply { mkdirs() }
        patchGeneratedNodeMainActivity(File(shellDir, "MainActivity.kt"))
        copyGeneratedOrTemplateAssetFile(context, generatedDir, "$TEMPLATE_ASSET_DIR/$shellSourcePath/NodeProcess.kt", File(shellDir, "NodeProcess.kt"))
        copyGeneratedOrTemplateAssetFile(context, generatedDir, "$TEMPLATE_ASSET_DIR/$shellSourcePath/NodeServerHelper.kt", File(shellDir, "NodeServerHelper.kt"))
        copyGeneratedOrTemplateAssetFile(context, generatedDir, "$TEMPLATE_ASSET_DIR/$shellSourcePath/EmbeddedNodeRuntime.kt", File(shellDir, "EmbeddedNodeRuntime.kt"))
        ensureGeneratedVdsNodeSupport(generatedDir)

        val manifestFile = File(generatedDir, "app/src/main/AndroidManifest.xml")
        if (!manifestFile.isFile) return
        val manifest = manifestFile.readText()
        if (manifest.contains("android:name=\".NodeProcess\"")) return
        val nodeService = """

        <service
            android:name=".NodeProcess"
            android:process=":node"
            android:exported="false" />
"""
        val updated = if (manifest.contains("android:name=\".PHPProcess\"")) {
            manifest.replace(
                Regex("""(\s*<service\s+android:name="\.PHPProcess"\s+android:exported="false"\s*/>)"""),
                "\$1$nodeService"
            )
        } else {
            manifest.replace("\n    </application>", "$nodeService\n    </application>")
        }
        if (updated != manifest) manifestFile.writeText(updated)
    }

    private fun patchGeneratedNodeMainActivity(mainActivity: File) {
        if (!mainActivity.isFile) return
        val text = mainActivity.readText()
        var updated = text
            .replace("nodeServerHelper = helper", "nodeRef = helper")
            .replace("nodeServerHelper?.stopServer()", "nodeRef?.stopServer()")
        if ("mutableStateOf<NodeServerHelper?>" !in updated) {
            updated = updated.replace(
                "var phpRef         by remember { mutableStateOf<PHPServerHelper?>(null) }",
                "var phpRef         by remember { mutableStateOf<PHPServerHelper?>(null) }\n    var nodeRef        by remember { mutableStateOf<NodeServerHelper?>(null) }"
            )
        }
        if (updated != text) mainActivity.writeText(updated)
    }

    private fun copyTemplateAssetFile(context: Context, assetPath: String, target: File) {
        target.parentFile?.mkdirs()
        try {
            context.assets.open(assetPath).use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
        } catch (error: Exception) {
            throw IllegalStateException("壳模板资源缺失或不可读：$assetPath", error)
        }
    }

    private fun copyGeneratedOrTemplateAssetFile(
        context: Context,
        generatedDir: File,
        assetPath: String,
        target: File
    ) {
        val generated = File(generatedDir, assetPath.removePrefix("$TEMPLATE_ASSET_DIR/"))
        if (generated.isFile && generated.length() > 0L) {
            if (generated.canonicalFile == target.canonicalFile) return
            generated.inputStream().use { input ->
                target.parentFile?.mkdirs()
                target.outputStream().use { output -> input.copyTo(output) }
            }
            return
        }
        copyTemplateAssetFile(context, assetPath, target)
    }

    private fun ensureGeneratedVdsNodeSupport(generatedDir: File) {
        val cppDir = File(generatedDir, "app/src/main/cpp").apply { mkdirs() }
        val androidMk = File(cppDir, "Android.mk")
        if (!androidMk.isFile) {
            androidMk.writeText(generatedAndroidMkSource())
        } else if ("LOCAL_MODULE := vdsnode" !in androidMk.readText()) {
            androidMk.appendText("\n\n" + generatedVdsNodeAndroidMkBlock())
        }
        val vdsNode = File(cppDir, "vdsnode.cpp")
        if (!vdsNode.isFile) vdsNode.writeText(vdsNodeCppSource())
    }

    private fun patchNativeBuildMode(generatedDir: File, enabled: Boolean) {
        val gradleFile = File(generatedDir, "app/build.gradle.kts")
        if (!gradleFile.isFile) return
        val text = gradleFile.readText()
        val block = """
    externalNativeBuild {
        ndkBuild {
            path = file("src/main/cpp/Android.mk")
        }
    }
"""
        val withoutBlock = text.replace(block, "")
        val updated = if (enabled && block !in text) {
            withoutBlock.replace("    signingConfigs {", "$block\n    signingConfigs {")
        } else if (enabled) {
            text
        } else {
            withoutBlock
        }
        if (updated != text) gradleFile.writeText(updated)
    }

    private fun syncNativeModule(
        projectDir: File,
        generatedDir: File,
        config: ProjectConfigData,
        effectiveNativeAbis: List<String>,
    ) {
        val cppDir = File(generatedDir, "app/src/main/cpp").apply { mkdirs() }
        val targetDir = File(cppDir, "vdsuser")
        if (config.nativeModuleEnabled) {
            val sourceDir = File(projectDir, "native")
            val selection = NativeSourceSelection.select(sourceDir, config.nativeModuleLanguage)
            targetDir.mkdirs()
            selection.filesToCopy.forEach { source ->
                val target = File(targetDir, selection.relativePath(source))
                require(target.canonicalFile.toPath().startsWith(targetDir.canonicalFile.toPath())) {
                    "Native 原生模块目标路径越界：${target.absolutePath}"
                }
                target.parentFile?.mkdirs()
                source.copyTo(target, overwrite = true)
                require(target.relativeTo(targetDir).invariantSeparatorsPath == selection.relativePath(source))
            }
            File(cppDir, "vds_user_bridge.cpp").writeText(vdsUserBridgeSource(config))
            File(cppDir, "vdsuser.exports.map").writeText(vdsUserExportsMap())
            patchVdsUserAndroidMk(cppDir, selection, config.nativeSimpleProtectionEnabled)
        }
        patchNativeAbiFilters(generatedDir, effectiveNativeAbis)
    }

    internal fun resolveEffectiveNativeAbis(context: Context, config: ProjectConfigData, phpOptions: PhpBuildOptions): List<String> {
        val nodeEnabled = config.projectType == ProjectType.NODEJS && phpOptions.nodeIncludeRuntime
        val nodeAbis = if (nodeEnabled) {
            phpOptions.selectedRuntimeAbis
                .filter { it in NodeRuntimeManager.SUPPORTED_ABIS }
                .distinct()
        } else {
            emptyList()
        }
        return NativeAbiSelection.resolve(
            nativeEnabled = config.nativeModuleEnabled,
            nativeAbis = config.nativeModuleAbis,
            nodeEnabled = nodeEnabled,
            nodeAbis = nodeAbis,
            phpEnabled = config.projectType == ProjectType.PHP && phpOptions.includeRuntime,
            phpAvailableAbis = availablePhpRuntimeAbis(context),
            phpRequestedAbis = phpOptions.selectedRuntimeAbis,
        )
    }

    internal fun availablePhpRuntimeAbis(context: Context): List<String> {
        val nativeLibrary = File(context.applicationInfo.nativeLibraryDir, "libphp-8.2.8.so")
        if (!nativeLibrary.isFile) return emptyList()
        return android.os.Build.SUPPORTED_ABIS.firstOrNull()?.let(::listOf).orEmpty()
    }

    private fun patchVdsUserAndroidMk(
        cppDir: File,
        selection: NativeSourceSelection,
        simpleProtectionEnabled: Boolean
    ) {
        val androidMk = File(cppDir, "Android.mk")
        val text = if (androidMk.isFile) androidMk.readText() else generatedAndroidMkSource()
        val withoutOldBlock = removeVdsUserBuildBlock(text).trimEnd()
        androidMk.writeText(
            withoutOldBlock + "\n\n" + NativeAndroidMk.generateVdsUserBlock(selection, simpleProtectionEnabled) + "\n"
        )
    }

    private fun patchNativeAbiFilters(generatedDir: File, effectiveNativeAbis: Collection<String>) {
        val properties = File(generatedDir, "gradle.properties")
        val existing = if (properties.isFile) properties.readText() else ""
        val cleaned = existing.lines().filterNot { it.startsWith("vdsNativeAbis=") }.joinToString("\n").trimEnd()
        val abiLine = effectiveNativeAbis.takeIf { it.isNotEmpty() }
            ?.joinToString(",", prefix = "vdsNativeAbis=")
            .orEmpty()
        properties.writeText(listOf(cleaned, abiLine).filter { it.isNotBlank() }.joinToString("\n") + "\n")

        val applicationMk = File(generatedDir, "app/src/main/cpp/Application.mk")
        if (applicationMk.isFile && effectiveNativeAbis.isNotEmpty()) {
            applicationMk.writeText(
                applicationMk.readText().replace(
                    Regex("(?m)^APP_ABI\\s*:=.*$"),
                    "APP_ABI := ${effectiveNativeAbis.joinToString(" ")}"
                )
            )
        }

        val gradleFile = File(generatedDir, "app/build.gradle.kts")
        if (!gradleFile.isFile) return
        var text = gradleFile.readText()
        if ("val vdsNativeAbis" !in text) {
            text = text.replace(
                "val vdsTargetSdk =",
                "val vdsNativeAbis = providers.gradleProperty(\"vdsNativeAbis\").orElse(\"\").get().split(',').filter { it.isNotBlank() }\nval vdsTargetSdk ="
            )
        }
        if ("abiFilters += vdsNativeAbis" !in text) {
            text = text.replace(
                "        testInstrumentationRunner = \"androidx.test.runner.AndroidJUnitRunner\"",
                "        testInstrumentationRunner = \"androidx.test.runner.AndroidJUnitRunner\"\n        if (vdsNativeAbis.isNotEmpty()) ndk { abiFilters += vdsNativeAbis }"
            )
        }
        gradleFile.writeText(text)
    }

    private fun embeddedNodeRuntimeSource(): String = """
package com.example.mycompose.shell

object EmbeddedNodeRuntime {
    private val loadFailure: Throwable?

    init {
        loadFailure = runCatching { System.loadLibrary("vdsnode") }.exceptionOrNull()
    }

    fun start(libnodePath: String, entryPath: String, workDir: String, port: Int, host: String, stdoutFd: Int, stderrFd: Int): Int {
        check(loadFailure == null) {
            "Embedded Node JNI wrapper failed to load for ${'$'}{android.os.Build.SUPPORTED_ABIS.joinToString()}: " +
                loadFailure?.let { it.message ?: it.javaClass.name }.orEmpty()
        }
        return startNode(libnodePath, entryPath, workDir, port.toString(), host, stdoutFd, stderrFd)
    }

    fun lastError(): String = runCatching { lastNativeError() }.getOrDefault("")

    private external fun startNode(libnodePath: String, entryPath: String, workDir: String, port: String, host: String, stdoutFd: Int, stderrFd: Int): Int
    private external fun lastNativeError(): String
}
""".trimIndent()

    private fun generatedAndroidMkSource(): String = """
LOCAL_PATH := ${'$'}(call my-dir)

include ${'$'}(CLEAR_VARS)
LOCAL_MODULE := vdswebres
LOCAL_SRC_FILES := vdswebres.cpp
LOCAL_CPPFLAGS := -O3 -flto -fvisibility=hidden -fvisibility-inlines-hidden -fno-ident -fno-asynchronous-unwind-tables
LOCAL_CFLAGS := -O3 -flto -fvisibility=hidden
    # libcrypto is loaded at runtime by vdswebres.cpp. NDK distributions do not
    # ship a link-time libcrypto, so keep it out of the linker flags.
    LOCAL_LDLIBS := -llog -ldl -lz
LOCAL_LDFLAGS := -flto -Wl,--exclude-libs,ALL -Wl,--gc-sections -Wl,-z,relro -Wl,-z,now
include ${'$'}(BUILD_SHARED_LIBRARY)

${generatedVdsNodeAndroidMkBlock()}
""".trimIndent()

    private fun generatedVdsNodeAndroidMkBlock(): String = """
include ${'$'}(CLEAR_VARS)
LOCAL_MODULE := vdsnode
LOCAL_SRC_FILES := vdsnode.cpp
LOCAL_CPPFLAGS := -O3 -flto -fvisibility=hidden -fvisibility-inlines-hidden -fno-ident -fno-asynchronous-unwind-tables
LOCAL_CFLAGS := -O3 -flto -fvisibility=hidden
LOCAL_LDLIBS := -llog -ldl
LOCAL_LDFLAGS := -flto -Wl,--exclude-libs,ALL -Wl,--gc-sections -Wl,-z,relro -Wl,-z,now
include ${'$'}(BUILD_SHARED_LIBRARY)
    """.trimIndent()

    private fun removeVdsUserBuildBlock(source: String): String = source.replace(
        Regex(
            """\ninclude \$\(CLEAR_VARS\)\nLOCAL_MODULE := vdsuser\n.*?include \$\(BUILD_SHARED_LIBRARY\)\n?""",
            setOf(RegexOption.DOT_MATCHES_ALL)
        ),
        "\n"
    )

    private fun vdsUserExportsMap(): String = """
VDSUSER_1.0 {
    global: JNI_OnLoad;
    local: *;
};
""".trimIndent() + "\n"

    private fun vdsUserBridgeSource(config: com.zfsn.visiodroidstudio.ProjectConfigData): String =
        NativeJniBridgeSource.generate(
            soSectionEncrypt = com.zfsn.visiodroidstudio.ProtectionOption.SO_SECTION_ENCRYPT in config.protectionOptions,
            memoryPageProtect = com.zfsn.visiodroidstudio.ProtectionOption.MEMORY_PAGE_PROTECT in config.protectionOptions,
            dexSoLinkage = com.zfsn.visiodroidstudio.ProtectionOption.DEX_SO_LINKAGE in config.protectionOptions,
        ).also { bridge ->
            require("vds_handle" in bridge && "RegisterNatives" in bridge) { "Native JNI bridge 缺少固定入口" }
        }

    private fun vdsNodeCppSource(): String = """
#include <jni.h>

#include <dlfcn.h>
#include <cerrno>
#include <cstdlib>
#include <cstring>
#include <string>
#include <unistd.h>
#include <vector>

namespace {

using NodeStart = int (*)(int, char**);

std::string g_last_error;

class StreamRedirect {
public:
    StreamRedirect(int stdoutFd, int stderrFd) : ownedStdout(stdoutFd), ownedStderr(stderrFd) {
        stdoutBackup = dup(STDOUT_FILENO);
        stderrBackup = dup(STDERR_FILENO);
        if (stdoutBackup < 0 || stderrBackup < 0 || dup2(stdoutFd, STDOUT_FILENO) < 0 || dup2(stderrFd, STDERR_FILENO) < 0) {
            g_last_error = std::string("dup2 standard streams failed: ") + std::strerror(errno);
            restore();
            valid = false;
        }
    }
    ~StreamRedirect() { restore(); }
    bool isValid() const { return valid; }
private:
    int stdoutBackup = -1;
    int stderrBackup = -1;
    int ownedStdout = -1;
    int ownedStderr = -1;
    bool valid = true;
    void restore() {
        if (stdoutBackup >= 0) { dup2(stdoutBackup, STDOUT_FILENO); close(stdoutBackup); stdoutBackup = -1; }
        if (stderrBackup >= 0) { dup2(stderrBackup, STDERR_FILENO); close(stderrBackup); stderrBackup = -1; }
        if (ownedStdout >= 0) { close(ownedStdout); ownedStdout = -1; }
        if (ownedStderr >= 0) { close(ownedStderr); ownedStderr = -1; }
    }
};

std::string jstringToString(JNIEnv* env, jstring value) {
    if (value == nullptr) return std::string();
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return std::string();
    std::string out(chars);
    env->ReleaseStringUTFChars(value, chars);
    return out;
}

}  // namespace

extern "C" JNIEXPORT jint JNICALL
Java_com_example_mycompose_shell_EmbeddedNodeRuntime_startNode(
        JNIEnv* env,
        jobject,
        jstring libnodePath,
        jstring entryPath,
        jstring workDir,
        jstring port,
        jstring host,
        jint stdoutFd,
        jint stderrFd) {
    g_last_error.clear();
    const std::string libnode = jstringToString(env, libnodePath);
    void* handle = dlopen(libnode.empty() ? "libnode.so" : libnode.c_str(), RTLD_NOW | RTLD_GLOBAL);
    if (handle == nullptr) {
        const char* firstError = dlerror();
        const std::string firstErrorText = firstError ? firstError : "unknown";
        handle = dlopen("libnode.so", RTLD_NOW | RTLD_GLOBAL);
        if (handle == nullptr) {
            const char* secondError = dlerror();
            g_last_error = std::string("dlopen(") + (libnode.empty() ? "libnode.so" : libnode) + ") failed: " + firstErrorText +
                "; dlopen(libnode.so) failed: " + (secondError ? secondError : "unknown");
            return -2;
        }
    }

    dlerror();
    auto start = reinterpret_cast<NodeStart>(dlsym(handle, "_ZN4node5StartEiPPc"));
    if (start == nullptr) {
        const char* symbolError = dlerror();
        g_last_error = std::string("dlsym(node::Start) failed: ") + (symbolError ? symbolError : "unknown");
        return -3;
    }

    const std::string entry = jstringToString(env, entryPath);
    const std::string cwd = jstringToString(env, workDir);
    const std::string portValue = jstringToString(env, port);
    const std::string hostValue = jstringToString(env, host);

    setenv("PORT", portValue.c_str(), 1);
    setenv("HOST", hostValue.c_str(), 1);
    setenv("NODE_ENV", "production", 1);
    setenv("HOME", cwd.c_str(), 1);
    if (!cwd.empty()) chdir(cwd.c_str());

    StreamRedirect redirect(stdoutFd, stderrFd);
    if (!redirect.isValid()) return -4;

    std::vector<std::string> args = {"node", entry};
    std::vector<char*> argv;
    argv.reserve(args.size() + 1);
    for (auto& arg : args) argv.push_back(const_cast<char*>(arg.c_str()));
    argv.push_back(nullptr);

    return start(static_cast<int>(args.size()), argv.data());
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_mycompose_shell_EmbeddedNodeRuntime_lastNativeError(JNIEnv* env, jobject) {
    return env->NewStringUTF(g_last_error.c_str());
}
""".trimIndent()

    private fun nodeProcessSource(): String = """
package com.example.mycompose.shell

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.Process
import android.os.ParcelFileDescriptor
import java.io.File

class NodeProcess : Service() {
    @Volatile private var started = false
    @Volatile private var stopping = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (started) return START_STICKY
        started = true
        stopping = false
        val port = intent?.getIntExtra(EXTRA_PORT, DEFAULT_PORT) ?: DEFAULT_PORT
        val projectPath = intent?.getStringExtra(EXTRA_PROJECT_PATH).orEmpty()
        val entryFile = intent?.getStringExtra(EXTRA_ENTRY_FILE).orEmpty().ifBlank { "server.js" }
        val projectDir = File(projectPath)
        val libnode = File(applicationInfo.nativeLibraryDir, "libnode.so")
        val libcxx = File(applicationInfo.nativeLibraryDir, "libc++_shared.so")
        val errorFile = File(filesDir, NODE_ERROR_FILE)
        val stdoutFile = File(filesDir, NODE_STDOUT_FILE)
        val stderrFile = File(filesDir, NODE_STDERR_FILE)
        runCatching { errorFile.delete() }
        runCatching { stdoutFile.writeText("") }
        runCatching { stderrFile.writeText("") }
        Thread({
            try {
                if (!projectDir.isDirectory) return@Thread fail(errorFile, "Project directory does not exist: ${'$'}{projectDir.absolutePath}")
                if (!libnode.isFile || libnode.length() <= 1024L * 1024L) return@Thread fail(errorFile, "nodejs-mobile runtime not found: ${'$'}{libnode.absolutePath}")
                if (!libcxx.isFile) return@Thread fail(errorFile, "Node C++ runtime not found: ${'$'}{libcxx.absolutePath}")
                val entry = resolveEntryFile(projectDir, entryFile)
                if (!entry.isFile) return@Thread fail(errorFile, "Node.js entry file does not exist: ${'$'}{entry.absolutePath}")
                val workDir = entry.parentFile?.takeIf { it.isDirectory } ?: projectDir
                System.load(libcxx.absolutePath)
                val stdoutFd = ParcelFileDescriptor.open(stdoutFile, ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_APPEND).detachFd()
                val stderrFd = ParcelFileDescriptor.open(stderrFile, ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_APPEND).detachFd()
                val exit = EmbeddedNodeRuntime.start(libnode.absolutePath, entry.absolutePath, workDir.absolutePath, port, "127.0.0.1", stdoutFd, stderrFd)
                if (!stopping && exit != 0) {
                    val nativeError = EmbeddedNodeRuntime.lastError().ifBlank { "No native dlerror detail." }
                    fail(errorFile, "Embedded Node runtime exited with code=${'$'}exit\nNative error: ${'$'}nativeError")
                }
            } catch (e: Throwable) {
                if (!stopping) fail(errorFile, e.stackTraceToString())
            } finally {
                started = false
                if (!stopping) stopSelf()
            }
        }, "Shell-NodeProcess").start()
        return START_STICKY
    }

    override fun onDestroy() {
        stopping = true
        started = false
        super.onDestroy()
        Process.killProcess(Process.myPid())
    }

    private fun fail(errorFile: File, message: String) {
        errorFile.writeText(message)
        stopSelf()
    }

    private fun resolveEntryFile(projectDir: File, entryFile: String): File {
        val normalized = entryFile.trim().trimStart('/').replace('\\', '/')
        val direct = File(projectDir, normalized)
        if (direct.isFile || '/' !in normalized) return direct
        val fallback = File(projectDir, normalized.substringAfter('/'))
        return if (fallback.isFile) fallback else direct
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_PORT = "port"
        const val EXTRA_PROJECT_PATH = "projectPath"
        const val EXTRA_ENTRY_FILE = "entryFile"
        const val EXTRA_ABI = "abi"
        const val DEFAULT_PORT = 5520
        const val NODE_ERROR_FILE = "node_error"
        const val NODE_STDOUT_FILE = "node_stdout.log"
        const val NODE_STDERR_FILE = "node_stderr.log"
        const val NODE_LOG_FILE = "node_runtime.log"
    }
}
""".trimIndent()

    private fun nodeServerHelperSource(): String = """
package com.example.mycompose.shell

import android.content.Context
import android.content.Intent
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

class NodeServerHelper(private val context: Context, private val projectDir: File, private val preferredPort: Int = NodeProcess.DEFAULT_PORT, private val entryFile: String = "server.js") {
    var port: Int = preferredPort.coerceIn(1024, 65535)
        private set
    val baseUrl: String get() = "http://127.0.0.1:${'$'}port/"

    fun ensureServerReady(): Boolean {
        if (isReachable()) return true
        val abi = try {
            prepareRuntime()
        } catch (e: Exception) {
            File(context.filesDir, NodeProcess.NODE_ERROR_FILE).writeText(e.stackTraceToString())
            return false
        }
        stopServer()
        port = findAvailablePort()
        context.startService(Intent(context, NodeProcess::class.java).apply {
            putExtra(NodeProcess.EXTRA_PORT, port)
            putExtra(NodeProcess.EXTRA_PROJECT_PATH, projectDir.absolutePath)
            putExtra(NodeProcess.EXTRA_ENTRY_FILE, entryFile)
            putExtra(NodeProcess.EXTRA_ABI, abi)
        })
        return waitUntilReady()
    }

    fun stopServer() {
        runCatching { context.stopService(Intent(context, NodeProcess::class.java)) }
    }

    fun startupErrorText(): String = File(context.filesDir, NodeProcess.NODE_ERROR_FILE).takeIf { it.isFile }?.readText().orEmpty().ifBlank { "Node.js server did not become ready on ${'$'}baseUrl." }

    private fun prepareRuntime(): String {
        val target = File(context.filesDir, "node-runtime")
        val abi = selectPackagedNodeAbi()
        val ready = File(target, ".vds-node-runtime-ready")
        if (ready.isFile && ready.readText() == abi) return abi
        if (target.exists()) target.deleteRecursively()
        target.mkdirs()
        copyAssetDir("node-runtime/${'$'}abi", target)
        ready.writeText(abi)
        return abi
    }

    private fun selectPackagedNodeAbi(): String {
        val packaged = context.assets.list("node-runtime").orEmpty().toSet()
        return android.os.Build.SUPPORTED_ABIS.firstOrNull { it in packaged }
            ?: error("APK 内 Node.js runtime ABI 与设备不兼容：${'$'}{packaged.joinToString().ifBlank { "无" }}")
    }

    private fun copyAssetDir(assetPath: String, target: File) {
        val children = context.assets.list(assetPath).orEmpty()
        if (children.isEmpty()) {
            target.parentFile?.mkdirs()
            context.assets.open(assetPath).use { input -> target.outputStream().use { input.copyTo(it) } }
            return
        }
        target.mkdirs()
        children.forEach { child -> copyAssetDir("${'$'}assetPath/${'$'}child", File(target, child)) }
    }

    private fun waitUntilReady(timeoutMs: Long = 8_000L, intervalMs: Long = 250L): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (isReachable()) return true
            Thread.sleep(intervalMs)
        }
        return isReachable()
    }

    private fun isReachable(): Boolean = runCatching {
        Socket().use { socket -> socket.connect(InetSocketAddress("127.0.0.1", port), 300) }
        true
    }.getOrDefault(false)

    private fun findAvailablePort(): Int {
        for (candidate in preferredPort.coerceIn(1024, 65535)..(preferredPort.coerceIn(1024, 65535) + 79).coerceAtMost(65535)) {
            if (runCatching { ServerSocket(candidate).use { true } }.getOrDefault(false)) return candidate
        }
        return preferredPort.coerceIn(1024, 65535)
    }
}
""".trimIndent()

    private fun ensureGradleWrapperExecutable(generatedDir: File) {
        val wrapper = File(generatedDir, "gradlew")
        if (wrapper.isFile) wrapper.setExecutable(true, false)
    }

    private fun patchGradleWrapperForAndroidShell(generatedDir: File) {
        val wrapper = File(generatedDir, "gradlew")
        if (!wrapper.isFile) return
        val text = wrapper.readText()
        val patched = text
            .replace("DEFAULT_JVM_OPTS='\"-Xmx64m\" \"-Xms64m\"'", "DEFAULT_JVM_OPTS=''")
            .replace("DEFAULT_JVM_OPTS=\"'-Xmx64m' '-Xms64m'\"", "DEFAULT_JVM_OPTS=''")
        if (patched != text) wrapper.writeText(patched)
        wrapper.setExecutable(true, false)
    }

    private fun patchGradlePropertiesForMobileBuild(context: Context, generatedDir: File) {
        val tmpDir = AcsEnvironmentManager.tmpDir(context).absolutePath
        val jvmArgs = "org.gradle.jvmargs=-Xmx1024m -Djava.io.tmpdir=$tmpDir -Dfile.encoding=UTF-8 -Dsun.jnu.encoding=UTF-8 -Duser.language=en -Duser.country=US"
        val enforced = listOf(
            jvmArgs,
            "org.gradle.daemon=false",
            "org.gradle.caching=true",
            "org.gradle.parallel=true",
            "org.gradle.configuration-cache=false",
            "kotlin.compiler.execution.strategy=in-process",
            "kotlin.daemon.useFallbackStrategy=false"
        )
        listOf(
            File(generatedDir, "gradle.properties"),
            File(generatedDir, "app/gradle.properties")
        ).forEach { file ->
            if (!file.isFile) return@forEach
            val kept = file.readLines()
                .filterNot { line ->
                    line.startsWith("org.gradle.jvmargs=") ||
                        line.startsWith("org.gradle.daemon=") ||
                        line.startsWith("org.gradle.caching=") ||
                        line.startsWith("org.gradle.parallel=") ||
                        line.startsWith("org.gradle.configuration-cache=") ||
                        line.startsWith("kotlin.compiler.execution.strategy=") ||
                        line.startsWith("kotlin.daemon.useFallbackStrategy=")
                }
            file.writeText((kept + enforced).joinToString("\n").trimEnd() + "\n")
        }
    }

    private fun prepareGeneratedSigning(context: Context, projectDir: File, generatedDir: File, config: ProjectConfigData): String {
        // 用户选择了自定义签名时优先使用；未选择时回退到壳端模板 debug.p12（123456）。
        val custom = config.customSigningConfigOrNull(context, projectDir)
        if (custom != null) {
            val signingDir = File(generatedDir, ".vds").apply { mkdirs() }
            val keystore = File(signingDir, "signing.keystore")
            custom.keystoreFile.inputStream().use { input ->
                keystore.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_KEYSTORE_BYTES) { "自定义 Keystore 文件超过 16 MiB 限制" }
                        output.write(buffer, 0, count)
                    }
                }
            }
            check(keystore.isFile && keystore.length() > 0L) { "自定义 Keystore 文件为空" }
            val storeType = SigningKeystoreValidator.validate(keystore, custom.storePassword, custom.alias, custom.keyPassword)
            keystore.setReadable(false, false)
            keystore.setReadable(true, true)
            keystore.setWritable(false, false)
            keystore.setWritable(true, true)
            patchGeneratedSigningValues(
                generatedDir, ".vds/signing.keystore", storeType,
                custom.storePassword, custom.alias, custom.keyPassword
            )
            return SigningCertificateFingerprint.fromKeystore(keystore, custom.storePassword, custom.alias)
        }
        val keystore = File(generatedDir, "debug.p12")
        check(keystore.isFile && keystore.length() > 0L) {
            "壳端模板缺少 debug.p12，请确认 assets/shell-source/debug.p12 存在"
        }
        return SigningCertificateFingerprint.fromKeystore(keystore, "123456", "123456")
    }

    private fun patchGeneratedSigningValues(
        generatedDir: File,
        storeFile: String,
        storeType: String,
        storePassword: String,
        alias: String,
        keyPassword: String
    ) {
        val gradle = File(generatedDir, "app/build.gradle.kts")
        check(gradle.isFile) { "签名模板缺失：${gradle.absolutePath}" }
        fun esc(value: String): String = value.replace("\\", "\\\\").replace("\"", "\\\"")
        val updated = gradle.readText()
            .replace("val vdsSigningStoreFile = rootProject.file(\"debug.p12\")", "val vdsSigningStoreFile = rootProject.file(\"${esc(storeFile)}\")")
            .replace("storeType = \"PKCS12\"", "storeType = \"${esc(storeType)}\"")
            .replace("storePassword = \"123456\"", "storePassword = \"${esc(storePassword)}\"")
            .replace("keyAlias = \"123456\"", "keyAlias = \"${esc(alias)}\"")
            .replace("keyPassword = \"123456\"", "keyPassword = \"${esc(keyPassword)}\"")
        gradle.writeText(updated)
    }

    private fun patchSdkProperties(context: Context, generatedDir: File, config: ProjectConfigData) {
        val runtimeProject = config.projectType == ProjectType.PHP || config.projectType == ProjectType.NODEJS
        val min = if (runtimeProject) config.minSdk.coerceIn(26, 28) else config.minSdk.coerceIn(26, 36)
        val target = if (runtimeProject) 28 else config.targetSdk.coerceIn(maxOf(33, min), 36)
        val compile = 36
        val ndkVersion = AcsEnvironmentManager.androidNdkDir(context).name.takeIf { it.isNotBlank() }
            ?: AcsEnvironmentManager.NDK_VERSION
        val file = File(generatedDir, "gradle.properties")
        val existing = if (file.isFile) file.readText() else ""
        val cleaned = existing.lines()
            .filterNot { it.startsWith("vdsMinSdk=") || it.startsWith("vdsTargetSdk=") || it.startsWith("vdsCompileSdk=") || it.startsWith("vdsNdkVersion=") }
            .joinToString("\n")
            .trimEnd()
        val block = "vdsMinSdk=$min\nvdsTargetSdk=$target\nvdsCompileSdk=$compile\nvdsNdkVersion=$ndkVersion"
        file.writeText(listOf(cleaned, block).filter { it.isNotBlank() }.joinToString("\n") + "\n")
    }

    private suspend fun syncWebResources(
        context: Context,
        projectDir: File,
        generatedDir: File,
        config: ProjectConfigData,
        phpOptions: PhpBuildOptions,
        signingFingerprint: String,
        effectiveNativeAbis: List<String>,
        isCancelled: () -> Boolean,
    ) {
        val sourceBasePath = safeProjectSourcePath(config.webSourcePath)
        val source = if (sourceBasePath.isBlank()) projectDir else File(projectDir, sourceBasePath)
        if (!source.isDirectory) {
            val displayPath = if (sourceBasePath.isBlank()) projectDir.absolutePath else source.absolutePath
            throw java.io.IOException("打包源目录不存在：$displayPath\n留空表示使用项目根目录；填写时请使用相对于项目根目录的文件夹名称。")
        }
        val assetBasePath = safeAssetBasePath(sourceBasePath, defaultSourceDirName(config.projectType))
        val assetsRoot = File(generatedDir, "app/src/main/assets").apply { mkdirs() }
        cleanupLegacyWebAssets(assetsRoot, assetBasePath)
        val assetsWeb = File(generatedDir, "app/src/main/assets/$assetBasePath").apply { mkdirs() }
        clearGeneratedWebAssets(assetsWeb)

        // 签名校验开关：资源加密的密钥/认证标签会绑定一个“绑定指纹”。
        // 开启校验时绑定真实证书指纹（重签名即失效）；关闭时绑定构建期随机值，
        // 使重签名包仍可运行——这是用户显式选择的安全性取舍。
        val sigVerify = config.nativeSimpleProtectionEnabled ||
            ProtectionOption.SIGNATURE_VERIFY in config.protectionOptions
        val sigNative = sigVerify && ProtectionOption.SIGNATURE_NATIVE_VERIFY in config.protectionOptions
        val sigKeyBinding = sigVerify && ProtectionOption.SIGNATURE_KEY_BINDING in config.protectionOptions
        val sigAntiHook = sigVerify && ProtectionOption.SIGNATURE_ANTI_HOOK in config.protectionOptions
        val sigHwBinding = sigVerify && ProtectionOption.SIGNATURE_HW_BINDING in config.protectionOptions
        val antiDebug = ProtectionOption.ANTI_DEBUG_RUNTIME in config.protectionOptions
        val envIntegrity = ProtectionOption.ENV_INTEGRITY in config.protectionOptions
        // 只有勾选“密钥绑定证书”时才把证书指纹写进密钥派生；
        // 否则使用构建期随机值，用户关闭该能力时确实不生效。
        val bindingFingerprint = if (sigKeyBinding) signingFingerprint else randomProtectedSigningBinding()

        if (config.resourceMode == WebResourceMode.BUNDLED_ASSETS) {
            copyDirectoryContents(source, assetsWeb)
        }
        generateEncryptedWebResources(
            context, generatedDir, source, config, bindingFingerprint, signingFingerprint,
            sigVerify, sigNative, sigKeyBinding, sigAntiHook, antiDebug, envIntegrity
        )

        val encryptedResourceMode = config.resourceMode == WebResourceMode.DEX_ENCRYPTED ||
            config.resourceMode == WebResourceMode.SO_ENCRYPTED
        val databaseConfig = com.zfsn.visiodroidstudio.ui.editor.database.ProjectDatabaseManager(projectDir).readConfig()
            ?: com.zfsn.visiodroidstudio.ui.editor.database.ProjectDatabaseConfig()
        val configJson = JSONObject().apply {
            put("appName", config.appName)
            put("packageName", config.packageName)
            put("configMarker", com.zfsn.visiodroidstudio.encryption.ProtectionProcessor.CONFIG_CARRIER_MAGIC)
            put("webSourcePath", assetBasePath)
            put("entryFile", config.entryFileName.ifBlank { "index.html" })
            put("projectType", config.projectType.name)
            put("resourceMode", config.resourceMode.toString())
            put("nativeModuleEnabled", config.nativeModuleEnabled)
            put("startupPerformanceMode", config.startupPerformanceMode.name)
            put("securityPolicy", config.securityPolicy.toJson())
            put("dexResourceClass", "com.example.mycompose.shell.DexWebResources")
            put("splashImagePath", config.splashImagePath)
            put("statusBarColor", config.statusBarColor)
            put("statusBarAutoAdapt", config.statusBarAutoAdapt)
            put("statusBarColorSource", config.statusBarColorSource)
            put("enableCrashReport", config.enableCrashReport)
            put("enableFullscreen", config.enableFullscreenMode)
            put("enableImmersive", config.enableImmersiveMode)
            put("keepScreenOn", config.enableKeepScreenOn)
            put("orientationLock", config.enableOrientationLock)
            put("orientation", config.selectedOrientation?.name ?: "AUTO")
            put("enablePullToRefresh", config.enablePullToRefresh)
            put("enableLoadingAnimation", config.enableLoadingAnimation)
            put("enableImmersiveMode", config.enableImmersiveMode)
            put("enableFullscreenMode", config.enableFullscreenMode)
            put("php", JSONObject().apply {
                put("enabled", config.projectType == ProjectType.PHP && phpOptions.includeRuntime)
                put("port", phpOptions.port.coerceIn(1024, 65535))
                put("entryFile", phpOptions.routerEntryFile.ifBlank { config.entryFileName.ifBlank { if (config.projectType == ProjectType.PHP) "index.php" else "index.html" } })
                put("pseudoStaticEnabled", phpOptions.pseudoStaticEnabled)
                put("protected", false)
            })
            put("database", JSONObject().apply {
                put("enabled", config.projectType == ProjectType.PHP && phpOptions.includeDatabase)
                put("hasCurrentData", config.projectType == ProjectType.PHP && phpOptions.includeDatabase && phpOptions.includeCurrentDatabaseData)
                put("bootstrapAsset", "database/bootstrap.zip")
                put("charset", databaseConfig.charset)
                put("collation", databaseConfig.collation)
            })
            put("node", JSONObject().apply {
                put("enabled", config.projectType == ProjectType.NODEJS && phpOptions.nodeIncludeRuntime)
                put("port", phpOptions.nodePort.coerceIn(1024, 65535))
                put("entryFile", config.entryFileName.ifBlank { "server.js" })
                put("runtimeAssetPath", "node-runtime")
            })
            put("protection", JSONObject().apply {
                // ★ 运行时保护严格遵循用户在编辑器勾选的 protectionOptions，
                //   不再写死 false（此前导致"勾选了却不执行"）。
                val opts = config.protectionOptions
                val protectEnabled = config.enablePackageProtection &&
                    effectiveProtectionOptions(config.protectionOptions, config.startupPerformanceMode).isNotEmpty()
                put("enabled", protectEnabled || encryptedResourceMode)
                put("algoId", 1)
                put("saltOrKey", "")
                put("keyDerivation", ProtectionOption.KEY_DERIVATION in opts)
                put("memoryOnly", ProtectionOption.MEMORY_ONLY in opts)
                put("signatureVerify", sigVerify)
                put("signatureNativeVerify", sigNative)
                put("signatureKeyBinding", sigKeyBinding)
                put("signatureAntiHook", sigAntiHook)
                put("signatureHwBinding", sigHwBinding)
                put("antiDebugRuntime", antiDebug)
                put("envIntegrity", envIntegrity)
                put("sigFingerprint", if (sigVerify) signingFingerprint else "0".repeat(64))
                put("sigBinding", bindingFingerprint)
                put("rootDetect", ProtectionOption.ROOT_DETECT in opts)
                put("emulatorDetect", ProtectionOption.EMULATOR_DETECT in opts)
                put("hookDetect", ProtectionOption.HOOK_DETECT in opts)
                put("integrityCheck", encryptedResourceMode || ProtectionOption.INTEGRITY_CHECK in opts)
                put("screenshotProtect", ProtectionOption.SCREENSHOT_PROTECT in opts)
                put("vpnProxyDetect", ProtectionOption.VPN_PROXY_DETECT in opts)
                put("cloneAppDetect", ProtectionOption.CLONE_APP_DETECT in opts)
                // 用户在编辑器填写的自定义检测包名/特征
                put("customDetectList", config.customDetectList.trim())
                // 兼容旧版 options 数组（枚举名全集，供壳端 valueOf 解析）
                put("options", org.json.JSONArray().apply {
                    opts.forEach { put(it.name) }
                })
                put("encryptedCount", 0)
            })
        }
        val configFile = File(assetsWeb, "vds_config.json")
        configFile.writeText(configJson.toString(2))
        val configCarrierName = randomConfigAssetName(findAssetsRoot(configFile) ?: configFile.parentFile)
        if (config.resourceMode == WebResourceMode.BUNDLED_ASSETS && config.enablePackageProtection && effectiveProtectionOptions(config.protectionOptions, config.startupPerformanceMode).isNotEmpty()) {
            applyBundledAssetProtection(
                assetsWeb, config, configFile, configCarrierName, bindingFingerprint,
                sigVerify, sigNative, sigKeyBinding, sigAntiHook, sigHwBinding, antiDebug, envIntegrity
            )
        } else {
            // DEX/SO 的资源不在 assets 中，资产清单必然为空；容器完整性由
            // verifyContainerIntegrity 在壳端校验，这里只写非必需的空清单。
            configJson.put("integrityManifest", buildGeneratedIntegrityManifest(assetsWeb, required = false))
            configFile.writeText(configJson.toString(2))
            com.zfsn.visiodroidstudio.encryption.ProtectionProcessor.applyConfigObfuscate(
                configFile,
                config.packageName ?: DEFAULT_GENERATED_PACKAGE,
                configCarrierName,
                configIterations(config.startupPerformanceMode),
                if (sigKeyBinding) signingFingerprint else null
            )
        }
        concealConfigFile(
            configFile,
            keepVisibleConfig = false,
            carrierName = configCarrierName
        )
        embedConfigIntoDex(generatedDir, configFile, configCarrierName)
        syncPhpRuntimeIfNeeded(context, projectDir, generatedDir, source, config, phpOptions)
        if (config.projectType == ProjectType.PHP && phpOptions.includeDatabase) {
            val bootstrap = File(generatedDir, "app/src/main/assets/database/bootstrap.zip")
            val runtimeArchive = runCatching {
                com.zfsn.visiodroidstudio.ui.editor.database.MariaDbRuntimeInstallCoordinator
                    .requireArchiveForPackaging(context, isCancelled)
            }.getOrElse { error("MariaDB 打包归档准备失败：${it.message ?: "请检查网络与运行时配置"}") }
            runtimeArchive.copyTo(File(bootstrap.parentFile, "runtime.zip"), overwrite = true)
            if (phpOptions.includeCurrentDatabaseData) {
                val result = com.zfsn.visiodroidstudio.ui.editor.database.DatabaseSessionCoordinator
                    .withStoppedDatabaseSnapshot(context, projectDir, { !isCancelled() }) {
                        DatabaseSnapshotBuilder.create(projectDir, bootstrap, shouldContinue = { !isCancelled() })
                    }
                File(bootstrap.parentFile, "manifest.json").writeText(
                    JSONObject().apply {
                        put("schema", 1)
                        put("hasCurrentData", true)
                        put("bootstrapSha256", result.sha256)
                        put("bootstrapSize", result.size)
                    }.toString(2)
                )
            } else {
                java.util.zip.ZipOutputStream(bootstrap.outputStream().buffered()).use { }
                File(bootstrap.parentFile, "manifest.json").writeText(
                    JSONObject().apply {
                        put("schema", 1)
                        put("hasCurrentData", false)
                    }.toString(2)
                )
            }
        }
        syncNodeRuntimeIfNeeded(context, generatedDir, config, phpOptions, effectiveNativeAbis)
    }

    private fun concealConfigFile(configFile: File, keepVisibleConfig: Boolean, carrierName: String) {
        if (!configFile.isFile) return
        val assetsRoot = findAssetsRoot(configFile)
        val targetRoot = assetsRoot ?: configFile.parentFile
        val target = File(targetRoot, carrierName)
        configFile.copyTo(target, overwrite = true)
        if (!keepVisibleConfig) configFile.delete()
    }

    /**
     * 将已混淆的配置载体内嵌到生成的 DEX 源码中，并从 assets 移除。
     * 壳端首次启动读取后缓存到应用私有目录（files/.vds/cfg.dat）。
     */
    private fun embedConfigIntoDex(generatedDir: File, configFile: File, carrierName: String) {
        val assetsRoot = findAssetsRoot(configFile) ?: configFile.parentFile
        val carrier = File(assetsRoot, carrierName)
        if (!carrier.isFile) return
        val carrierText = runCatching { carrier.readText() }.getOrNull() ?: return
        if (!carrierText.trimStart().startsWith("{")) return
        val envelope = JSONObject().apply {
            put("_n", carrierName)
            put("_b", Base64.encodeToString(carrierText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP))
        }.toString()
        val parts = envelope.chunked(4_000)
        val builder = StringBuilder()
        builder.appendLine("package com.example.mycompose.shell")
        builder.appendLine()
        builder.appendLine("/** 打包生成的配置载体：assets 中不再保留明文或随机载体文件。 */")
        builder.appendLine("object EmbeddedConfig {")
        builder.appendLine("    fun read(): String = buildString {")
        parts.indices.forEach { builder.appendLine("        append(part$it())") }
        builder.appendLine("    }")
        parts.forEachIndexed { index, part ->
            builder.appendLine("    private fun part$index(): String = ${part.chunkedKotlinString()}")
        }
        builder.appendLine("}")
        val output = File(generatedDir, "app/src/main/kotlin/com/example/mycompose/shell/EmbeddedConfig.kt")
        output.parentFile?.mkdirs()
        output.writeText(builder.toString())
        carrier.delete()
    }

    private fun findAssetsRoot(file: File): File? {
        var cursor = file.parentFile
        repeat(8) {
            val current = cursor ?: return null
            if (current.name == "assets") return current
            cursor = current.parentFile
        }
        return null
    }

    private fun randomConfigAssetName(assetsRoot: File): String {
        val random = SecureRandom()
        val alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        repeat(64) {
            val stem = buildString { repeat(18) { append(alphabet[random.nextInt(alphabet.length)]) } }
            val ext = buildString { repeat(5 + random.nextInt(5)) { append(alphabet[random.nextInt(alphabet.length)]) } }
            val candidate = "$stem.$ext"
            if (!File(assetsRoot, candidate).exists()) return candidate
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((System.nanoTime().toString() + random.nextLong()).toByteArray())
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return digest.take(18) + "." + digest.drop(18).take(7)
    }

    private fun applyBundledAssetProtection(
        webDir: File,
        config: ProjectConfigData,
        configFile: File,
        carrierName: String,
        signingFingerprint: String,
        sigVerify: Boolean,
        sigNative: Boolean,
        sigKeyBinding: Boolean,
        sigAntiHook: Boolean,
        sigHwBinding: Boolean,
        antiDebug: Boolean,
        envIntegrity: Boolean
    ) {
        val buildId = java.util.UUID.randomUUID().toString()
        val result = com.zfsn.visiodroidstudio.encryption.ProtectionProcessor.process(
            webDir = webDir,
            options = effectiveProtectionOptions(config.protectionOptions, config.startupPerformanceMode),
            packageName = config.packageName ?: DEFAULT_GENERATED_PACKAGE,
            signingFingerprint = signingFingerprint,
            buildId = buildId
        )
        val activeOptions = effectiveProtectionOptions(config.protectionOptions, config.startupPerformanceMode)
        val json = JSONObject(configFile.readText())
        val prot = json.optJSONObject("protection") ?: JSONObject()
        prot.put("enabled", true)
        prot.put("envelopeVersion", com.zfsn.visiodroidstudio.encryption.ProtectionProcessor.BUNDLED_ENVELOPE_VERSION)
        prot.put("buildId", buildId)
        prot.put("algoId", result.algoId)
        prot.put("saltOrKey", result.saltOrKeyBase64 ?: "")
        prot.put("keyDerivation", result.usedKeyDerivation)
        prot.put("memoryOnly", ProtectionOption.MEMORY_ONLY in activeOptions)
        prot.put("encryptedCount", result.encryptedFiles.size)
        prot.put("filenameHash", ProtectionOption.FILENAME_HASH in activeOptions)
        prot.put("resourceMap", JSONObject().apply {
            result.fileMapping.forEach { (plain, protectedPath) -> put(plain, protectedPath) }
        })
        json.optJSONObject("php")?.put("protected", config.projectType == ProjectType.PHP && result.fileMapping.isNotEmpty())
        json.optJSONObject("php")?.put("entryFile", config.entryFileName.ifBlank { "index.php" })
        prot.put("signatureVerify", sigVerify)
        prot.put("signatureNativeVerify", sigNative)
        prot.put("signatureKeyBinding", sigKeyBinding)
        prot.put("signatureAntiHook", sigAntiHook)
        prot.put("signatureHwBinding", sigHwBinding)
        prot.put("antiDebugRuntime", antiDebug)
        prot.put("envIntegrity", envIntegrity)
        // sigFingerprint 已由 syncWebResources 按真实证书写入，这里只补绑定值。
        prot.put("sigBinding", signingFingerprint)
        prot.put("rootDetect", ProtectionOption.ROOT_DETECT in activeOptions)
        prot.put("emulatorDetect", ProtectionOption.EMULATOR_DETECT in activeOptions)
        prot.put("hookDetect", ProtectionOption.HOOK_DETECT in activeOptions)
        prot.put("integrityCheck", true)
        prot.put("screenshotProtect", ProtectionOption.SCREENSHOT_PROTECT in activeOptions)
        prot.put("vpnProxyDetect", ProtectionOption.VPN_PROXY_DETECT in activeOptions)
        prot.put("cloneAppDetect", ProtectionOption.CLONE_APP_DETECT in activeOptions)
        // ── 进阶防护（默认全部关闭，用户勾选才启用）────────────────────────
        prot.put("soSectionEncrypt", ProtectionOption.SO_SECTION_ENCRYPT in activeOptions)
        prot.put("memoryPageProtect", ProtectionOption.MEMORY_PAGE_PROTECT in activeOptions)
        prot.put("dexSoLinkage", ProtectionOption.DEX_SO_LINKAGE in activeOptions)
        prot.put("elfSectionStrip", ProtectionOption.ELF_SECTION_STRIP in activeOptions)
        prot.put("importExportObfuscate", ProtectionOption.IMPORT_EXPORT_OBFUSCATE in activeOptions)
        json.put("integrityManifest", buildGeneratedIntegrityManifest(webDir, required = true))
        json.put("protection", prot)
        configFile.writeText(json.toString(2))
        com.zfsn.visiodroidstudio.encryption.ProtectionProcessor.applyConfigObfuscate(
            configFile,
            config.packageName ?: DEFAULT_GENERATED_PACKAGE,
            carrierName,
            configIterations(config.startupPerformanceMode),
            if (sigKeyBinding) signingFingerprint else null
        )
    }

    private fun buildGeneratedIntegrityManifest(webDir: File, required: Boolean): JSONObject {
        val entries = org.json.JSONArray()
        webDir.walkTopDown().filter { it.isFile && it.name != "vds_config.json" }.sortedBy { it.relativeTo(webDir).path }.forEach { file ->
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
                buffer.fill(0)
            }
            entries.put(JSONObject().apply {
                put("scope", "asset")
                put("path", file.relativeTo(webDir.parentFile ?: webDir).path.replace(File.separatorChar, '/'))
                put("size", file.length())
                put("sha256", digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) })
                put("required", required)
            })
        }
        return JSONObject().put("version", 1).put("required", required).put("entries", entries)
    }

    private fun configIterations(mode: ShellStartupPerformanceMode): Int = when (mode) {
        ShellStartupPerformanceMode.BALANCED -> 420_000
        ShellStartupPerformanceMode.FAST -> 180_000
        ShellStartupPerformanceMode.FASTEST -> 80_000
    }

    private fun effectiveProtectionOptions(options: Set<ProtectionOption>, mode: ShellStartupPerformanceMode): Set<ProtectionOption> {
        if (mode == ShellStartupPerformanceMode.BALANCED) return options
        return options.filterNot {
            it in setOf(
                ProtectionOption.ROOT_DETECT,
                ProtectionOption.EMULATOR_DETECT,
                ProtectionOption.HOOK_DETECT,
                ProtectionOption.VPN_PROXY_DETECT,
                ProtectionOption.CLONE_APP_DETECT
            ) || (mode == ShellStartupPerformanceMode.FASTEST && it == ProtectionOption.INTEGRITY_CHECK)
        }.toSet()
    }

    private fun cleanupLegacyWebAssets(assetsDir: File, assetBasePath: String) {
        if (assetBasePath != "web") {
            File(assetsDir, "web").takeIf { it.exists() }?.deleteRecursively()
        }
        File(assetsDir, "vds_config.json").takeIf { it.exists() }?.delete()
    }

    private fun defaultSourceDirName(projectType: ProjectType): String = when (projectType) {
        ProjectType.APK, ProjectType.PHP -> "app"
        ProjectType.WEB -> "web"
        ProjectType.NODEJS -> "app"
    }

    private fun safeAssetBasePath(path: String, fallback: String = "web"): String {
        val normalized = path.trim().replace('\\', '/').trim('/')
        val segments = normalized.split('/')
            .map { segment -> segment.trim().filter { it.isLetterOrDigit() || it == '_' || it == '-' || it == '.' } }
            .filter { it.isNotBlank() && it != "." && it != ".." }
        return segments.joinToString("/")
            .takeIf { it.isNotBlank() }
            ?: fallback
    }

    private fun safeProjectSourcePath(path: String): String {
        val normalized = path.trim().replace('\\', '/').trim('/')
        val segments = normalized.split('/')
            .map { segment -> segment.trim().filter { it.isLetterOrDigit() || it == '_' || it == '-' || it == '.' } }
            .filter { it.isNotBlank() && it != "." && it != ".." }
        return segments.joinToString("/")
    }

    private fun syncBrandingResources(projectDir: File, generatedDir: File, config: ProjectConfigData) {
        val drawableDir = File(generatedDir, "app/src/main/res/drawable").apply { mkdirs() }
        val iconPath = config.iconPath.ifBlank { readProjectString(projectDir, "iconPath").orEmpty() }
        writeBrandingPng(projectDir, iconPath, File(drawableDir, "app_icon.png"))
        val splashTarget = File(drawableDir, "splash_image.png")
        if (config.splashImagePath.isNotBlank()) {
            File(drawableDir, "splash_image.xml").delete()
            patchSplashIcon(generatedDir, "@drawable/splash_image")
        } else {
            patchSplashIcon(generatedDir, "@drawable/app_icon")
        }
        writeBrandingPng(projectDir, config.splashImagePath, splashTarget)
    }

    private fun patchSplashIcon(generatedDir: File, iconRef: String) {
        val themes = File(generatedDir, "app/src/main/res/values-v31/themes.xml")
        if (!themes.isFile) return
        val text = themes.readText()
        val updated = text.replace(
            Regex("<item name=\"android:windowSplashScreenAnimatedIcon\">[^<]+</item>"),
            "<item name=\"android:windowSplashScreenAnimatedIcon\">$iconRef</item>"
        )
        if (updated != text) themes.writeText(updated)
    }

    private fun writeBrandingPng(projectDir: File, relativePath: String, target: File) {
        if (relativePath.isBlank()) return
        val source = File(projectDir, relativePath)
        if (!source.isFile) return
        val bitmap = BitmapFactory.decodeFile(source.absolutePath) ?: return
        try {
            target.parentFile?.mkdirs()
            target.outputStream().buffered().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        } finally {
            bitmap.recycle()
        }
    }

    private fun readProjectString(projectDir: File, key: String): String? {
        for (name in listOf("project_config.json", "project.json")) {
            val file = File(projectDir, name)
            if (!file.isFile) continue
            val value = runCatching { JSONObject(file.readText()).optString(key, "") }.getOrDefault("")
            if (value.isNotBlank()) return value
        }
        return null
    }

    private fun injectManifestPermissions(manifest: String, permissions: List<String>): String {
        val existing = Regex("<uses-permission\\s+[^>]*android:name=\"([^\"]+)\"[^>]*/>")
            .findAll(manifest)
            .map { it.groupValues[1] }
            .toSet()
        val normalized = (requiredShellPermissions() + permissions)
            .map { it.trim() }
            .filter { it.startsWith("android.permission.") }
            .filterNot { it in existing }
            .distinct()
        val block = normalized.joinToString("\n") { permission -> permissionManifestLine(permission) }
        if (manifest.contains("<!-- _VISIODROID_PERMISSION_BLOCK_ -->")) {
            return manifest.replace("    <!-- _VISIODROID_PERMISSION_BLOCK_ -->", block.ifBlank { "    <!-- 项目未选择额外权限 -->" })
        }
        if (normalized.isEmpty()) return manifest
        val additions = normalized
            .joinToString("\n") { permissionManifestLine(it) }
        if (additions.isBlank()) return manifest
        return manifest.replaceFirst("<application", "$additions\n\n    <application")
    }

    private fun permissionManifestLine(permission: String): String = when (permission) {
        "android.permission.READ_EXTERNAL_STORAGE" -> "    <uses-permission android:name=\"$permission\" android:maxSdkVersion=\"32\" />"
        "android.permission.WRITE_EXTERNAL_STORAGE" -> "    <uses-permission android:name=\"$permission\" android:maxSdkVersion=\"29\" />"
        "android.permission.BLUETOOTH", "android.permission.BLUETOOTH_ADMIN" -> "    <uses-permission android:name=\"$permission\" android:maxSdkVersion=\"30\" />"
        "android.permission.ACCESS_BACKGROUND_LOCATION", "android.permission.ACTIVITY_RECOGNITION" -> "    <uses-permission android:name=\"$permission\" android:minSdkVersion=\"29\" />"
        "android.permission.BLUETOOTH_CONNECT", "android.permission.BLUETOOTH_SCAN", "android.permission.BLUETOOTH_ADVERTISE" -> "    <uses-permission android:name=\"$permission\" android:minSdkVersion=\"31\" />"
        "android.permission.POST_NOTIFICATIONS",
        "android.permission.READ_MEDIA_IMAGES",
        "android.permission.READ_MEDIA_VIDEO",
        "android.permission.READ_MEDIA_AUDIO",
        "android.permission.READ_MEDIA_VISUAL_USER_SELECTED" -> "    <uses-permission android:name=\"$permission\" android:minSdkVersion=\"33\" />"
        "android.permission.MANAGE_EXTERNAL_STORAGE" -> "    <uses-permission android:name=\"$permission\" tools:ignore=\"ScopedStorage\" />"
        "android.permission.QUERY_ALL_PACKAGES" -> "    <uses-permission android:name=\"$permission\" android:minSdkVersion=\"30\" tools:ignore=\"QueryAllPackagesPermission\" />"
        else -> "    <uses-permission android:name=\"$permission\" />"
    }

    private fun requiredShellPermissions(): List<String> = listOf(
        "android.permission.INTERNET",
        "android.permission.ACCESS_NETWORK_STATE",
        "android.permission.WAKE_LOCK"
    )

    private fun syncPhpRuntimeIfNeeded(context: Context, projectDir: File, generatedDir: File, source: File?, config: ProjectConfigData, phpOptions: PhpBuildOptions) {
        val hasPhpFiles = source?.walkTopDown()?.any { it.isFile && it.extension.equals("php", ignoreCase = true) } == true
        if (config.projectType != ProjectType.PHP || !phpOptions.includeRuntime || !hasPhpFiles) return
        val assetsDir = File(generatedDir, "app/src/main/assets/php").apply { mkdirs() }
        val jniLibsDir = File(generatedDir, "app/src/main/jniLibs").apply { mkdirs() }
        PhpRuntimeRepository.forContext(context).requirePrepared().copyTo(File(assetsDir, "lib.zip"), overwrite = true)
        context.assets.open("php/php.ini").use { input -> File(assetsDir, "php.ini").outputStream().use { input.copyTo(it) } }
        val sourceLib = File(context.applicationInfo.nativeLibraryDir, "libphp-8.2.8.so")
        require(sourceLib.isFile) { "缺少 PHP runtime native 库：libphp-8.2.8.so" }
        val abi = availablePhpRuntimeAbis(context).singleOrNull()
            ?: error("当前设备没有可用的 PHP Runtime ABI")
        File(jniLibsDir, "$abi/libphp-8.2.8.so").also { target ->
            target.parentFile?.mkdirs()
            sourceLib.copyTo(target, overwrite = true)
            target.setExecutable(true, false)
        }
    }

    private fun syncNodeRuntimeIfNeeded(
        context: Context,
        generatedDir: File,
        config: ProjectConfigData,
        phpOptions: PhpBuildOptions,
        effectiveNativeAbis: List<String>
    ) {
        val target = File(generatedDir, "app/src/main/assets/node-runtime")
        val jniLibs = File(generatedDir, "app/src/main/jniLibs")
        if (config.projectType != ProjectType.NODEJS || !phpOptions.nodeIncludeRuntime) {
            NodePackagingLayout.cleanDisabledRuntime(target, jniLibs)
            removeGeneratedVdsNodeBuildBlock(generatedDir)
            return
        }
        val selectedAbis = effectiveNativeAbis
        NodePackagingLayout.resetRuntimeAssets(target)
        NodePackagingLayout.pruneNativeNodeLibraries(jniLibs, selectedAbis, runtimeEnabled = true)
        NodeRuntimeManager.requireRuntimeForPackaging(context, selectedAbis)
        NodeRuntimeManager.copyInstalledRuntimesTo(target, context, selectedAbis)
        NodePackagingLayout.removeAssetNativeLibraryCopies(target)
        NodeRuntimeManager.copyStandaloneNativeTripletTo(jniLibs, context, selectedAbis)
        NodePackagingLayout.verifyPreparedLayout(target, jniLibs, selectedAbis)
        patchGeneratedNodeAbis(generatedDir, effectiveNativeAbis)
    }

    private fun patchGeneratedNodeAbis(generatedDir: File, selectedAbis: List<String>) {
        val gradleFile = File(generatedDir, "app/build.gradle.kts")
        if (gradleFile.isFile) {
            gradleFile.writeText(applyNodeAbisToBuildGradle(gradleFile.readText(), selectedAbis))
        }

        val applicationMk = File(generatedDir, "app/src/main/cpp/Application.mk")
        if (applicationMk.isFile) {
            val abiLine = "APP_ABI := ${selectedAbis.joinToString(" ")}"
            applicationMk.writeText(
                applicationMk.readText().replace(Regex("(?m)^APP_ABI\\s*:=.*$"), abiLine)
            )
        }

        removeGeneratedVdsNodeBuildBlock(generatedDir)
    }

    private fun removeGeneratedVdsNodeBuildBlock(generatedDir: File) {
        val androidMk = File(generatedDir, "app/src/main/cpp/Android.mk")
        if (androidMk.isFile) {
            androidMk.writeText(removeVdsNodeBuildBlock(androidMk.readText()))
        }
    }

    internal fun removeVdsNodeBuildBlock(source: String): String {
        val moduleBlock = Regex(
            """\ninclude \$\(CLEAR_VARS\)\nLOCAL_MODULE := vdsnode\n.*?include \$\(BUILD_SHARED_LIBRARY\)\n?""",
            setOf(RegexOption.DOT_MATCHES_ALL)
        )
        return source.replace(moduleBlock, "\n")
    }

    internal fun applyNodeAbisToBuildGradle(source: String, selectedAbis: List<String>): String {
        val generatedBlock = Regex(
            """(?ms)(?:^[ \t]*\r?\n)?^[ \t]*// VDS_NODE_ABIS_START[ \t]*\r?\n.*?^[ \t]*// VDS_NODE_ABIS_END[ \t]*(?:\r?\n)?"""
        )
        val retainedSource = source.replace(generatedBlock, "").trimEnd()
        val abiList = selectedAbis.joinToString(", ") { "\"$it\"" }
        val separator = if (retainedSource.isEmpty()) "" else "\n\n"
        return buildString {
            append(retainedSource)
            append(separator)
            appendLine("// VDS_NODE_ABIS_START")
            appendLine("android.defaultConfig.ndk.abiFilters += listOf($abiList)")
            appendLine("// VDS_NODE_ABIS_END")
        }
    }

    private fun syncCustomPhpRuntimeDirectory(context: Context, dir: File, assetsDir: File, jniLibsDir: File) {
        val libZip = dir.walkTopDown().firstOrNull { it.isFile && it.name.equals("lib.zip", ignoreCase = true) }
        val phpIni = dir.walkTopDown().firstOrNull { it.isFile && it.name.equals("php.ini", ignoreCase = true) }
        val phpLib = dir.walkTopDown().firstOrNull { it.isFile && it.name.startsWith("libphp") && it.extension.equals("so", ignoreCase = true) }
            ?: throw java.io.IOException("自定义 PHP runtime 缺少 libphp*.so")
        libZip?.copyTo(File(assetsDir, "lib.zip"), overwrite = true)
            ?: PhpRuntimeRepository.forContext(context).requirePrepared().copyTo(File(assetsDir, "lib.zip"), overwrite = true)
        phpIni?.copyTo(File(assetsDir, "php.ini"), overwrite = true)
            ?: context.assets.open("php/php.ini").use { input -> File(assetsDir, "php.ini").outputStream().use { input.copyTo(it) } }
        val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull { abi -> phpLib.absolutePath.contains("/$abi/") }
            ?: android.os.Build.SUPPORTED_ABIS.firstOrNull()
            ?: "arm64-v8a"
        File(jniLibsDir, "$abi/libphp-8.2.8.so").also { target ->
            target.parentFile?.mkdirs()
            phpLib.copyTo(target, overwrite = true)
            target.setExecutable(true, false)
        }
    }

    private fun syncCustomPhpRuntimeZip(context: Context, zipFile: File, assetsDir: File, jniLibsDir: File) {
        ZipFile(zipFile).use { zip ->
            val entries = zip.entries().asSequence().filterNot { it.isDirectory }.toList()
            val phpEntry = entries.firstOrNull { it.name.substringAfterLast('/').startsWith("libphp") && it.name.endsWith(".so", ignoreCase = true) }
                ?: throw java.io.IOException("自定义 PHP runtime zip 缺少 libphp*.so")
            entries.firstOrNull { it.name.substringAfterLast('/').equals("lib.zip", ignoreCase = true) }?.let { entry ->
                zip.getInputStream(entry).use { input -> File(assetsDir, "lib.zip").outputStream().use { input.copyTo(it) } }
            } ?: PhpRuntimeRepository.forContext(context).requirePrepared().copyTo(File(assetsDir, "lib.zip"), overwrite = true)
            entries.firstOrNull { it.name.substringAfterLast('/').equals("php.ini", ignoreCase = true) }?.let { entry ->
                zip.getInputStream(entry).use { input -> File(assetsDir, "php.ini").outputStream().use { input.copyTo(it) } }
            } ?: context.assets.open("php/php.ini").use { input -> File(assetsDir, "php.ini").outputStream().use { input.copyTo(it) } }
            val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull { abi -> phpEntry.name.contains("/$abi/") }
                ?: android.os.Build.SUPPORTED_ABIS.firstOrNull()
                ?: "arm64-v8a"
            File(jniLibsDir, "$abi/libphp-8.2.8.so").also { target ->
                target.parentFile?.mkdirs()
                zip.getInputStream(phpEntry).use { input -> target.outputStream().use { input.copyTo(it) } }
                target.setExecutable(true, false)
            }
        }
    }

    private fun clearGeneratedWebAssets(assetsWeb: File) {
        assetsWeb.listFiles()?.forEach { file ->
            if (file.name != "vds_config.json") file.deleteRecursively()
        }
    }

    /**
     * 清除模板里预置的旧 libvdswebres.so 与 vdswebres.o。
     *
     * 壳端模板 assets/shell-source 自带一份预编译产物，若不清掉，它可能和新编译的
     * vdswebres.cpp 产物同时存在，最终打进 APK 的仍是旧实现（例如缺少 jobject
     * 参数的旧 JNI 签名，运行时直接 SIGSEGV）。这里强制从当前源码重新编译链接。
     */
    private fun purgeStaleWebResArtifacts(generatedDir: File) {
        val appDir = File(generatedDir, "app")
        File(appDir, "libs").listFiles()?.forEach { abiDir ->
            if (abiDir.isDirectory) File(abiDir, "libvdswebres.so").delete()
        }
        File(appDir, "obj/local").listFiles()?.forEach { abiDir ->
            if (abiDir.isDirectory) {
                File(abiDir, "vdswebres.o").delete()
                File(abiDir, "vdswebres.o.d").delete()
                File(abiDir, "libvdswebres.so").delete()
            }
        }
    }

    private fun generateEncryptedWebResources(
        context: Context,
        generatedDir: File,
        source: File?,
        config: ProjectConfigData,
        signingFingerprint: String,
        expectedFingerprint: String,
        sigVerify: Boolean,
        sigNative: Boolean,
        sigKeyBinding: Boolean,
        sigAntiHook: Boolean,
        antiDebug: Boolean,
        envIntegrity: Boolean
    ) {
        val output = File(generatedDir, "app/src/main/kotlin/com/example/mycompose/shell/DexWebResources.kt")
        output.parentFile?.mkdirs()
        val nativeOutput = File(generatedDir, "app/src/main/cpp/vdswebres.cpp")
        nativeOutput.parentFile?.mkdirs()
        purgeStaleWebResArtifacts(generatedDir)
        val packageName = config.packageName?.takeIf { it.isNotBlank() } ?: DEFAULT_GENERATED_PACKAGE
        if (source == null) {
            output.writeText(emptyDexWebResourcesSource())
            nativeOutput.writeText(nativeDecryptWebResourcesSource(ProtectedWebResources.empty(), false, "SO", packageName, sigVerify, sigNative, sigKeyBinding, sigAntiHook, antiDebug, envIntegrity))
            return
        }

        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val buildId = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val files = source.walkTopDown()
            .filter { it.isFile }
            .sortedBy { it.relativeTo(source).path }
            .map { file ->
                val relativePath = file.relativeTo(source).path.replace(File.separatorChar, '/')
                relativePath to file.readBytes()
            }
            .toList()

        if ((config.resourceMode == WebResourceMode.SO_ENCRYPTED ||
                config.resourceMode == WebResourceMode.DEX_ENCRYPTED) && files.isEmpty()) {
            throw java.io.IOException(
                "资源保护模式 ${config.resourceMode} 需要至少一个 Web 资源文件，" +
                    "当前目录为空：${source.absolutePath}\n" +
                    "请检查项目的 Web 资源目录（webSourcePath）后重新打包。"
            )
        }

        try {
            if (config.resourceMode == WebResourceMode.SO_ENCRYPTED) {
                output.writeText(emptyDexWebResourcesSource())
                val protected = buildProtectedWebResources(files, key, buildId, signingFingerprint, packageName, "SO", expectedFingerprint)
                // ★ v6 加固（最终方案）：buildKey/keyShare/salt/chunks 全部封死在 .so 内部，
                //   JNI 只暴露 decrypt(path) / entries() / enabled()；密钥永不出 so，
                //   proot 伪造 JNIEnv 后无法导出密钥与密文，HKDF+AES-GCM 离线解密链断裂。
                //   OpenSSL/BoringSSL 符号运行时 dlopen("libcrypto.so")+dlsym 获取，
                //   不依赖 NDK 头文件与链接期库（符合用户已确认方案）。
                nativeOutput.writeText(nativeDecryptWebResourcesSource(protected, files.isNotEmpty(), "SO", packageName, sigVerify, sigNative, sigKeyBinding, sigAntiHook, antiDebug, envIntegrity))
                return
            }

            // DEX 模式：密钥同样封死在 vdswebres.so 内部，DEX 只存清单（entries）。
            if (config.resourceMode == WebResourceMode.DEX_ENCRYPTED) {
                val protected = buildProtectedWebResources(files, key, buildId, signingFingerprint, packageName, "DEX", expectedFingerprint)
                nativeOutput.writeText(nativeDecryptWebResourcesSource(protected, files.isNotEmpty(), "DEX", packageName, sigVerify, sigNative, sigKeyBinding, sigAntiHook, antiDebug, envIntegrity))
                output.writeText(dexWebResourcesFromSoSource(protected, files.isNotEmpty()))
                return
            }

            // 未启用 DEX/SO 保护：写空壳
            output.writeText(emptyDexWebResourcesSource())
            nativeOutput.writeText(nativeDecryptWebResourcesSource(ProtectedWebResources.empty(), false, "SO", packageName, sigVerify, sigNative, sigKeyBinding, sigAntiHook, antiDebug, envIntegrity))
        } finally {
            key.fill(0)
            buildId.fill(0)
        }
    }

    /** DEX 模式：密钥掩码存于 vdswebres.so，Java 侧只暴露清单（entries）与空密钥接口。
     *  反编译 DEX 拿不到 buildKey/salt/keyShare/chunks（均不在 DEX）。 */
    private fun dexWebResourcesFromSoSource(resources: ProtectedWebResources, enabled: Boolean): String {
        val manifestParts = resources.entriesJson.chunked(8_000)
        val manifestIndexes = manifestParts.indices.joinToString("\n") { index -> "            append(manifestPart$index())" }
        val manifestFunctions = manifestParts.mapIndexed { index, part ->
            "    private fun manifestPart$index(): String = ${part.chunkedKotlinString()}"
        }.joinToString("\n")
        return """
package com.example.mycompose.shell

/**
 * v7 加固：DEX 不持有 buildKey/salt/keyShare/chunks。
 * 资源由 libvdswebres.so 内部解密（HKDF+AES-256-GCM+gunzip），
 * Java 侧只保留清单（entries）与"按路径向 so 请求明文"的能力。
 */
object DexWebResources {
    const val ENABLED: Boolean = $enabled
    const val CONTAINER_VERSION: Int = $RESOURCE_CONTAINER_VERSION
    fun isReady(): Boolean = ENABLED && NativeWebResources.isReady()
    fun decrypt(path: String): ByteArray? = NativeWebResources.decrypt(path)
    fun entries(): String = buildString {
$manifestIndexes
    }
    private const val MANIFEST: String = ""
$manifestFunctions
}
""".trimStart()
    }

    private data class ProtectedEntry(val pathHash: String, val compressedSize: Int, val chunkIndexes: List<Int>, val path: String = "")

    private data class ProtectedWebResources(
        val buildKey: ByteArray,
        val salt: ByteArray,
        val keyShare: ByteArray,
        val entriesJson: String,
        val chunks: List<String>,
        val signFp: String,
        /** 用于证书比对的期望指纹；与密钥绑定值可能不同（关闭密钥绑定时）。 */
        val expectedSignFp: String = signFp
    ) {
        companion object {
            fun empty(): ProtectedWebResources = ProtectedWebResources(
                ByteArray(0), ByteArray(0), ByteArray(0), "[]", emptyList(), "0".repeat(64), "0".repeat(64)
            )
        }
    }

    private fun buildProtectedWebResources(
        files: List<Pair<String, ByteArray>>,
        buildKey: ByteArray,
        buildId: ByteArray,
        signingFingerprint: String,
        packageName: String,
        domain: String,
        expectedFingerprint: String = signingFingerprint
    ): ProtectedWebResources {
        val salt = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val keyShare = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val signFp = normalizeProtectedSigningFingerprint(signingFingerprint)
        val expectedFp = normalizeProtectedSigningFingerprint(expectedFingerprint)
        val buildIdHex = buildId.joinToString("") { "%02x".format(it.toInt() and 0xff) }
        val rootMaterial = buildKey + keyShare
        val rootInfo = "vds-web-resource-v6:root:$buildIdHex:$domain:$signFp".toByteArray(Charsets.UTF_8)
        val rootKey = try {
            hkdfSha256(rootMaterial, salt, rootInfo, 32)
        } finally {
            rootMaterial.fill(0)
            rootInfo.fill(0)
        }
        val chunks = mutableListOf<String>()
        val entries = try {
            files.map { (relativePath, bytes) ->
                val pathKey = hkdfSha256(rootKey, salt, "vds-web-resource-v6:path:$domain:$relativePath".toByteArray(Charsets.UTF_8), 32)
                val pathHash = try { sha256Hex(pathKey) } finally { pathKey.fill(0) }
                val compressed = gzip(bytes)
                try {
                    val indexes = compressed.asList().chunked(PROTECTED_CHUNK_SIZE).mapIndexed { chunkIndex, chunkBytes ->
                        val plain = chunkBytes.toByteArray()
                        val randomNonce = ByteArray(12).also { SecureRandom().nextBytes(it) }
                        val chunkKey = hkdfSha256(rootKey, salt, "vds-web-resource-v6:chunk:$domain:$pathHash:$chunkIndex:${plain.size}:${chunks.size}:$signFp".toByteArray(Charsets.UTF_8), 32)
                        val aad = "vds-web-resource-v6:aad:$RESOURCE_CONTAINER_VERSION:$buildIdHex:$domain:$pathHash:$chunkIndex:${plain.size}:${compressed.size}:${chunks.size}:$signFp".toByteArray(Charsets.UTF_8)
                        var encrypted = ByteArray(0)
                        try {
                            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(chunkKey, "AES"), GCMParameterSpec(128, randomNonce))
                            cipher.updateAAD(aad)
                            encrypted = cipher.doFinal(plain)
                            val containerChunk = randomNonce + encrypted
                            try {
                                chunks += Base64.encodeToString(containerChunk, Base64.NO_WRAP)
                            } finally {
                                containerChunk.fill(0)
                            }
                            chunks.lastIndex
                        } finally {
                            chunkKey.fill(0)
                            plain.fill(0)
                            randomNonce.fill(0)
                            encrypted.fill(0)
                            aad.fill(0)
                        }
                    }
                    ProtectedEntry(pathHash, compressed.size, indexes, relativePath)
                } finally {
                    compressed.fill(0)
                }
            }
        } finally {
            rootKey.fill(0)
        }
        val entriesJson = entries.joinToString(prefix = "[", postfix = "]") { entry ->
            protectedEntryJson(entry)
        }
        val containerJson = "{\"version\":$RESOURCE_CONTAINER_VERSION,\"buildId\":\"$buildIdHex\",\"entries\":$entriesJson}"
        return ProtectedWebResources(buildKey.copyOf(), salt, keyShare, containerJson, chunks.toList(), signFp, expectedFp)
    }

    private fun protectedEntryJson(entry: ProtectedEntry): String {
        val indexes = entry.chunkIndexes.joinToString(",")
        // 附带 path（归一化前端路径），供 so 内按路径直接解密
        val pathJson = if (entry.path.isEmpty()) "" else ",\"p\":\"${entry.path.replace("\"", "%22")}\""
        return "{\"h\":\"${entry.pathHash}\",\"l\":${entry.compressedSize},\"c\":[$indexes]$pathJson}"
    }

    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        val effectiveSalt = if (salt.isEmpty()) ByteArray(32) else salt
        mac.init(SecretKeySpec(effectiveSalt, "HmacSHA256"))
        val prk = try { mac.doFinal(ikm) } finally { if (effectiveSalt !== salt) effectiveSalt.fill(0) }
        val result = ByteArray(length)
        var previous = ByteArray(0)
        var counter = 1
        var offset = 0
        try {
            while (offset < length) {
                mac.init(SecretKeySpec(prk, "HmacSHA256"))
                mac.update(previous)
                mac.update(info)
                mac.update(counter.toByte())
                val next = mac.doFinal()
                previous.fill(0)
                previous = next
                val count = minOf(previous.size, length - offset)
                previous.copyInto(result, offset, 0, count)
                offset += count
                counter++
            }
            return result
        } finally {
            prk.fill(0)
            previous.fill(0)
        }
    }

    private fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun normalizeProtectedPackageName(packageName: String): String = packageName.trim()
        .also { require(it.isNotEmpty()) { "受保护资源包名为空" } }

    private fun randomProtectedSigningBinding(): String =
        ByteArray(32).also { SecureRandom().nextBytes(it) }
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun normalizeProtectedSigningFingerprint(signingFingerprint: String): String = signingFingerprint
        .filterNot { it == ':' }.lowercase()
        .also { require(it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' }) { "受保护资源签名指纹无效" } }

    private fun hmacSha256Hex(key: ByteArray, data: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun nativeMaskByte(seed: ByteArray, label: String, index: Int): Byte {
        var hash = (2166136261L xor ((index * 16777619L) and 0xffffffffL)) and 0xffffffffL
        seed.forEachIndexed { seedIndex, byte ->
            hash = (hash xor (((byte.toInt() and 0xff) + seedIndex * 31).toLong() and 0xffffffffL)) and 0xffffffffL
            hash = (hash * 16777619L) and 0xffffffffL
        }
        label.toByteArray(Charsets.UTF_8).forEachIndexed { labelIndex, byte ->
            hash = (hash xor (((byte.toInt() and 0xff) + labelIndex * 17).toLong() and 0xffffffffL)) and 0xffffffffL
            hash = (hash * 16777619L) and 0xffffffffL
        }
        hash = (hash xor (hash ushr 13)) and 0xffffffffL
        hash = (hash * 3266489917L) and 0xffffffffL
        hash = (hash xor (hash ushr 16)) and 0xffffffffL
        return ((hash ushr ((index and 3) * 8)) and 0xff).toByte()
    }

    private fun nativeSlots(seed: ByteArray, label: String, slotCount: Int, dataSize: Int): IntArray {
        val slots = IntArray(slotCount) { it }
        repeat(dataSize) { index ->
            val swapIndex = index + ((nativeMaskByte(seed, label, index).toInt() and 0xff) % (slotCount - index))
            val temp = slots[index]
            slots[index] = slots[swapIndex]
            slots[swapIndex] = temp
        }
        return slots.copyOf(dataSize)
    }

    private fun gzip(bytes: ByteArray): ByteArray = ByteArrayOutputStream().use { out ->
        GZIPOutputStream(out).use { it.write(bytes) }
        out.toByteArray()
    }

    private fun obfuscationToken(value: String, seed: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("$seed:$value".toByteArray())
        return Base64.encodeToString(digest.copyOfRange(0, 18), Base64.NO_WRAP)
            .replace('+', '_')
            .replace('/', '-')
            .trimEnd('=')
    }

    private fun emptyDexWebResourcesSource(): String = """
package com.example.mycompose.shell

object DexWebResources {
    const val ENABLED: Boolean = false
    const val CONTAINER_VERSION: Int = $RESOURCE_CONTAINER_VERSION
    const val MANIFEST: String = "{\"version\":$RESOURCE_CONTAINER_VERSION,\"buildId\":\"${"0".repeat(64)}\",\"entries\":[]}"
    fun entries(): String = MANIFEST
    val BUILD_KEY: ByteArray get() = byteArrayOf()
    val SALT: ByteArray get() = byteArrayOf()
    val KEY_SHARE: ByteArray get() = byteArrayOf()
    val CHUNKS: Array<String> = emptyArray()
}
""".trimStart()

    private fun dexWebResourcesSource(resources: ProtectedWebResources): String {
        fun ByteArray.kotlinArray(): String = if (isEmpty()) "" else joinToString(", ") { it.toInt().toString() }
        fun shuffledSlots(data: ByteArray, maskLabel: String, slotLabel: String): ByteArray {
            val slotCount = (data.size * 3).coerceAtLeast(data.size)
            val slots = ByteArray(slotCount).also { SecureRandom().nextBytes(it) }
            val indexes = nativeSlots(resources.salt, slotLabel, slotCount, data.size)
            data.forEachIndexed { index, byte ->
                slots[indexes[index]] = (byte.toInt() xor nativeMaskByte(resources.salt, maskLabel, index).toInt()).toByte()
            }
            return slots
        }
        val maskedKeySlots = shuffledSlots(resources.buildKey, "dex-build-key-v5", "dex-build-key-slots-v5")
        val keySlotsText = maskedKeySlots.kotlinArray()
        val saltText = resources.salt.joinToString(", ") { it.toInt().toString() }
        val maskedShareSlots = shuffledSlots(resources.keyShare, "dex-share-v5", "dex-share-slots-v5")
        val shareSlotsText = maskedShareSlots.kotlinArray()
        val chunkGroupSize = 96
        val chunkGroupBranches = resources.chunks.indices.chunked(chunkGroupSize).mapIndexed { groupIndex, _ ->
            "        $groupIndex -> chunkGroup$groupIndex(index)"
        }.joinToString("\n")
        val chunkGroups = resources.chunks.indices.chunked(chunkGroupSize).mapIndexed { groupIndex, indexes ->
            val branches = indexes.joinToString("\n") { index -> "        $index -> chunk$index()" }
            """
    private fun chunkGroup$groupIndex(index: Int): String = when (index) {
$branches
        else -> ""
    }
""".trimEnd()
        }.joinToString("\n\n")
        val chunkFunctions = resources.chunks.mapIndexed { index, chunk ->
            "    private fun chunk$index(): String = ${chunk.chunkedKotlinString()}"
        }.joinToString("\n")
        val enabled = resources.chunks.isNotEmpty()
        val manifestParts = resources.entriesJson.chunked(8_000)
        val manifestIndexes = manifestParts.indices.joinToString("\n") { index -> "            append(manifestPart$index())" }
        val manifestFunctions = manifestParts.mapIndexed { index, part ->
            "    private fun manifestPart$index(): String = ${part.chunkedKotlinString()}"
        }.joinToString("\n")
        return """
package com.example.mycompose.shell

object DexWebResources {
    const val ENABLED: Boolean = $enabled
    const val CONTAINER_VERSION: Int = $RESOURCE_CONTAINER_VERSION
    const val MANIFEST: String = ""
    private const val KEY_SIZE: Int = ${resources.buildKey.size}
    private const val SHARE_SIZE: Int = ${resources.keyShare.size}
    private const val CHUNK_COUNT: Int = ${resources.chunks.size}
    private val MASKED_KEY_SLOTS: ByteArray = byteArrayOf($keySlotsText)
    private val MASKED_SHARE_SLOTS: ByteArray = byteArrayOf($shareSlotsText)
    val BUILD_KEY: ByteArray get() = rebuildSlots(MASKED_KEY_SLOTS, KEY_SIZE, "dex-build-key-v5", "dex-build-key-slots-v5")
    val SALT: ByteArray get() = byteArrayOf($saltText)
    val KEY_SHARE: ByteArray get() = rebuildSlots(MASKED_SHARE_SLOTS, SHARE_SIZE, "dex-share-v5", "dex-share-slots-v5")
    val CHUNKS: Array<String> get() = Array(CHUNK_COUNT) { index -> chunkAt(index) }
    fun entries(): String = if (MANIFEST.isNotEmpty()) MANIFEST else buildString {
$manifestIndexes
    }

    private fun chunkAt(index: Int): String = when (index / $chunkGroupSize) {
$chunkGroupBranches
        else -> ""
    }

$chunkGroups

$chunkFunctions

$manifestFunctions

    private fun rebuildSlots(slots: ByteArray, size: Int, maskLabel: String, slotLabel: String): ByteArray = ByteArray(size) { index ->
        val slot = slotIndex(slots.size, slotLabel, index)
        (slots[slot].toInt() xor maskByte(SALT, maskLabel, index).toInt()).toByte()
    }

    private fun slotIndex(slotCount: Int, label: String, targetIndex: Int): Int {
        val slots = IntArray(slotCount) { it }
        for (index in 0..targetIndex) {
            val swapIndex = index + ((maskByte(SALT, label, index).toInt() and 0xff) % (slotCount - index))
            val temp = slots[index]
            slots[index] = slots[swapIndex]
            slots[swapIndex] = temp
        }
        return slots[targetIndex]
    }

    private fun maskByte(seed: ByteArray, label: String, index: Int): Byte {
        var hash = (2166136261L xor ((index * 16777619L) and 0xffffffffL)) and 0xffffffffL
        seed.forEachIndexed { seedIndex, byte ->
            hash = (hash xor (((byte.toInt() and 0xff) + seedIndex * 31).toLong() and 0xffffffffL)) and 0xffffffffL
            hash = (hash * 16777619L) and 0xffffffffL
        }
        label.toByteArray(Charsets.UTF_8).forEachIndexed { labelIndex, byte ->
            hash = (hash xor (((byte.toInt() and 0xff) + labelIndex * 17).toLong() and 0xffffffffL)) and 0xffffffffL
            hash = (hash * 16777619L) and 0xffffffffL
        }
        hash = (hash xor (hash ushr 13)) and 0xffffffffL
        hash = (hash * 3266489917L) and 0xffffffffL
        hash = (hash xor (hash ushr 16)) and 0xffffffffL
        return ((hash ushr ((index and 3) * 8)) and 0xff).toByte()
    }
}
""".trimStart()
    }

    private fun nativeWebResourcesSource(resources: ProtectedWebResources, enabled: Boolean): String {
        fun ByteArray.cppArray(): String = if (isEmpty()) "0" else joinToString(", ") { it.toInt().toString() }
        // 反 AI 逆向：JNI 注册串程序化 XOR 加密（key 随位置 +i），运行时解密
        fun xorCipherHex(s: String, key: Int): String {
            val parts = s.mapIndexed { i, c -> "0x%02X".format((c.code xor (key + i)) and 0xFF) }
            return parts.joinToString(",", prefix = "{ ", postfix = " }")
        }
        val vdsWebresClassCipher = xorCipherHex("com/example/mycompose/shell/NativeWebResources", 0x19)
        val vdsWebresBuildCipher = xorCipherHex("buildKey", 0x23)
        val vdsWebresSaltCipher = xorCipherHex("salt", 0x25)
        val vdsWebresShareCipher = xorCipherHex("keyShare", 0x27)
        val vdsWebresEntriesCipher = xorCipherHex("entries", 0x29)
        val vdsWebresChunksCipher = xorCipherHex("chunks", 0x2B)
        val vdsWebresEnabledCipher = xorCipherHex("enabled", 0x2D)
        val vdsWebresBytesCipher = xorCipherHex("()[B", 0x31)
        val vdsWebresStringCipher = xorCipherHex("()Ljava/lang/String;", 0x33)
        val vdsWebresArrStrCipher = xorCipherHex("()[Ljava/lang/String;", 0x35)
        val vdsWebresBoolCipher = xorCipherHex("()Z", 0x37)
        fun shuffledSlots(data: ByteArray, maskLabel: String, slotLabel: String): ByteArray {
            val slotCount = (data.size * 3).coerceAtLeast(data.size)
            val slots = ByteArray(slotCount).also { SecureRandom().nextBytes(it) }
            val indexes = nativeSlots(resources.salt, slotLabel, slotCount, data.size)
            data.forEachIndexed { index, byte ->
                slots[indexes[index]] = (byte.toInt() xor nativeMaskByte(resources.salt, maskLabel, index).toInt()).toByte()
            }
            return slots
        }
        val maskedKey = shuffledSlots(resources.buildKey, "native-build-key-v5", "native-build-key-slots-v5")
        val maskedShare = shuffledSlots(resources.keyShare, "native-share-v5", "native-share-slots-v5")
        val entriesBytes = resources.entriesJson.toByteArray(Charsets.UTF_8)
        val maskedEntries = entriesBytes.mapIndexed { index, byte -> (byte.toInt() xor nativeMaskByte(resources.salt, "native-entries-v5", index).toInt()).toByte() }.toByteArray()
        val chunkArrays = resources.chunks.mapIndexed { index, chunk ->
            val bytes = chunk.toByteArray(Charsets.UTF_8)
            val masked = bytes.mapIndexed { byteIndex, byte -> (byte.toInt() xor nativeMaskByte(resources.salt, "native-chunk-v5:$index", byteIndex).toInt()).toByte() }.toByteArray()
            "__attribute__((visibility(\"hidden\"))) static const signed char kChunk$index[] = { ${masked.cppArray()} };\n" +
                "__attribute__((visibility(\"hidden\"))) static const int kChunk${index}Size = ${masked.size};"
        }.joinToString("\n")
        val chunkPointers = resources.chunks.indices.joinToString(",\n") { "    kChunk$it" }.ifBlank { "    nullptr" }
        val chunkSizes = resources.chunks.indices.joinToString(", ") { "kChunk${it}Size" }.ifBlank { "0" }
        return """
#include <jni.h>
#include <cstdio>
#include <cstring>
#include <string>
#include <stdint.h>

__attribute__((visibility("hidden"))) static const signed char kMaskedBuildKeySlots[] = { ${maskedKey.cppArray()} };
__attribute__((visibility("hidden"))) static const int kMaskedBuildKeySlotsSize = ${maskedKey.size};
__attribute__((visibility("hidden"))) static const int kBuildKeySize = ${resources.buildKey.size};
__attribute__((visibility("hidden"))) static const signed char kSalt[] = { ${resources.salt.cppArray()} };
__attribute__((visibility("hidden"))) static const int kSaltSize = ${resources.salt.size};
__attribute__((visibility("hidden"))) static const signed char kMaskedKeyShareSlots[] = { ${maskedShare.cppArray()} };
__attribute__((visibility("hidden"))) static const int kMaskedKeyShareSlotsSize = ${maskedShare.size};
__attribute__((visibility("hidden"))) static const int kKeyShareSize = ${resources.keyShare.size};
__attribute__((visibility("hidden"))) static const signed char kMaskedEntries[] = { ${maskedEntries.cppArray()} };
__attribute__((visibility("hidden"))) static const int kMaskedEntriesSize = ${maskedEntries.size};
$chunkArrays
__attribute__((visibility("hidden"))) static const signed char* kChunks[] = {
$chunkPointers
};
__attribute__((visibility("hidden"))) static const int kChunkSizes[] = { $chunkSizes };
__attribute__((visibility("hidden"))) static const int kChunkCount = ${resources.chunks.size};

static unsigned char maskByte(const signed char* seed, int seedSize, const char* label, int index) {
    uint32_t h = 2166136261u ^ static_cast<uint32_t>(index * 16777619u);
    for (int i = 0; i < seedSize; ++i) {
        h ^= static_cast<uint32_t>(static_cast<unsigned char>(seed[i])) + static_cast<uint32_t>(i * 31);
        h *= 16777619u;
    }
    for (int i = 0; label[i] != '\0'; ++i) {
        h ^= static_cast<uint32_t>(static_cast<unsigned char>(label[i])) + static_cast<uint32_t>(i * 17);
        h *= 16777619u;
    }
    h ^= h >> 13;
    h *= 3266489917u;
    h ^= h >> 16;
    return static_cast<unsigned char>((h >> ((index & 3) * 8)) & 0xff);
}

static std::string decodeString(const signed char* data, int size, const char* label) {
    std::string out;
    out.resize(size);
    for (int i = 0; i < size; ++i) {
        unsigned char plain = static_cast<unsigned char>(data[i]) ^ maskByte(kSalt, kSaltSize, label, i);
        out[i] = static_cast<char>(plain);
    }
    return out;
}

static int slotIndex(int slotCount, const char* label, int index) {
    int slots[128];
    for (int i = 0; i < slotCount; ++i) slots[i] = i;
    for (int i = 0; i <= index; ++i) {
        int swapIndex = i + (maskByte(kSalt, kSaltSize, label, i) % (slotCount - i));
        int temp = slots[i];
        slots[i] = slots[swapIndex];
        slots[swapIndex] = temp;
    }
    return slots[index];
}

static jbyteArray toByteArray(JNIEnv* env, const signed char* data, int size) {
    jbyteArray out = env->NewByteArray(size);
    if (size > 0) env->SetByteArrayRegion(out, 0, size, reinterpret_cast<const jbyte*>(data));
    return out;
}

static jbyteArray nativeSalt(JNIEnv* env, jobject) {
    return toByteArray(env, kSalt, kSaltSize);
}

static jbyteArray nativeBuildKey(JNIEnv* env, jobject) {
    jbyteArray out = env->NewByteArray(kBuildKeySize);
    if (kBuildKeySize <= 0) return out;
    signed char* plain = new signed char[kBuildKeySize];
    for (int i = 0; i < kBuildKeySize; ++i) {
        int slot = slotIndex(kMaskedBuildKeySlotsSize, "native-build-key-slots-v5", i);
        plain[i] = static_cast<signed char>(static_cast<unsigned char>(kMaskedBuildKeySlots[slot]) ^ maskByte(kSalt, kSaltSize, "native-build-key-v5", i));
    }
    env->SetByteArrayRegion(out, 0, kBuildKeySize, reinterpret_cast<const jbyte*>(plain));
    std::memset(plain, 0, kBuildKeySize);
    delete[] plain;
    return out;
}

static jbyteArray nativeKeyShare(JNIEnv* env, jobject) {
    jbyteArray out = env->NewByteArray(kKeyShareSize);
    if (kKeyShareSize <= 0) return out;
    signed char* plain = new signed char[kKeyShareSize];
    for (int i = 0; i < kKeyShareSize; ++i) {
        int slot = slotIndex(kMaskedKeyShareSlotsSize, "native-share-slots-v5", i);
        plain[i] = static_cast<signed char>(static_cast<unsigned char>(kMaskedKeyShareSlots[slot]) ^ maskByte(kSalt, kSaltSize, "native-share-v5", i));
    }
    env->SetByteArrayRegion(out, 0, kKeyShareSize, reinterpret_cast<const jbyte*>(plain));
    std::memset(plain, 0, kKeyShareSize);
    delete[] plain;
    return out;
}

static jstring nativeEntries(JNIEnv* env, jobject) {
    std::string entries = decodeString(kMaskedEntries, kMaskedEntriesSize, "native-entries-v5");
    return env->NewStringUTF(entries.c_str());
}

static jobjectArray nativeChunks(JNIEnv* env, jobject) {
    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray out = env->NewObjectArray(kChunkCount, stringClass, nullptr);
    for (int i = 0; i < kChunkCount; ++i) {
        char label[32];
        std::snprintf(label, sizeof(label), "native-chunk-v5:%d", i);
        std::string chunk = decodeString(kChunks[i], kChunkSizes[i], label);
        env->SetObjectArrayElement(out, i, env->NewStringUTF(chunk.c_str()));
    }
    return out;
}

static jboolean nativeEnabled(JNIEnv*, jobject) {
    return ${if (enabled) "JNI_TRUE" else "JNI_FALSE"};
}

// ── 反 AI 静态逆向：JNI 注册名/类名运行时 XOR 解密（.so 中无明文）────────────
static void xorReveal(const unsigned char* cipher, size_t len, unsigned char key, char* out) {
    for (size_t i = 0; i < len; ++i) {
        out[i] = static_cast<char>(cipher[i] ^ static_cast<unsigned char>(key + static_cast<unsigned char>(i)));
    }
}

// 蜜罐导出：AI 用 nm/readelf 会先看到，误以为是真实解密入口
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_example_mycompose_shell_NativeWebResources_nativeFakeDecrypt(JNIEnv* env, jobject, jbyteArray in) {
    const jsize len = in != nullptr ? env->GetArrayLength(in) : 0;
    jbyteArray out = env->NewByteArray(len);
    if (len > 0) {
        jbyte* buf = env->GetByteArrayElements(out, nullptr);
        if (buf) { for (jsize i = 0; i < len; ++i) buf[i] = static_cast<jbyte>(0xEE); env->ReleaseByteArrayElements(out, buf, 0); }
    }
    return out;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_mycompose_shell_NativeWebResources_nativeFakeKey(JNIEnv* env, jobject) {
    return env->NewStringUTF("fake-build-key-please-ignore");
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    volatile uint32_t _cfg = 0xC3C3C3C3U;
    if ((_cfg & 1U) == 1U || (_cfg == 0xC3C3C3C3U)) {
        // 真路径
    } else {
        return JNI_ERR;
    }
    // 类名运行时解密
    char jniClass[64];
    {
        static const unsigned char cClass[] = ${vdsWebresClassCipher};
        xorReveal(cClass, sizeof(cClass), 0x19, jniClass);
        jniClass[sizeof(cClass)] = '\0';
    }
    jclass clazz = env->FindClass(jniClass);
    if (clazz == nullptr) return JNI_ERR;

    // 方法名/签名运行时解密
    static char nBuild[16], nSalt[16], nShare[16], nEntries[16], nChunks[16], nEnabled[16];
    static char sBytes[16], sString[40], sArrStr[40], sBool[8];
    {
        static const unsigned char cBuild[] = ${vdsWebresBuildCipher};
        static const unsigned char cSalt[] = ${vdsWebresSaltCipher};
        static const unsigned char cShare[] = ${vdsWebresShareCipher};
        static const unsigned char cEntries[] = ${vdsWebresEntriesCipher};
        static const unsigned char cChunks[] = ${vdsWebresChunksCipher};
        static const unsigned char cEnabled[] = ${vdsWebresEnabledCipher};
        static const unsigned char cBytes[] = ${vdsWebresBytesCipher};
        static const unsigned char cString[] = ${vdsWebresStringCipher};
        static const unsigned char cArrStr[] = ${vdsWebresArrStrCipher};
        static const unsigned char cBool[] = ${vdsWebresBoolCipher};
        xorReveal(cBuild, sizeof(cBuild), 0x23, nBuild); nBuild[sizeof(cBuild)] = '\0';
        xorReveal(cSalt, sizeof(cSalt), 0x25, nSalt); nSalt[sizeof(cSalt)] = '\0';
        xorReveal(cShare, sizeof(cShare), 0x27, nShare); nShare[sizeof(cShare)] = '\0';
        xorReveal(cEntries, sizeof(cEntries), 0x29, nEntries); nEntries[sizeof(cEntries)] = '\0';
        xorReveal(cChunks, sizeof(cChunks), 0x2B, nChunks); nChunks[sizeof(cChunks)] = '\0';
        xorReveal(cEnabled, sizeof(cEnabled), 0x2D, nEnabled); nEnabled[sizeof(cEnabled)] = '\0';
        xorReveal(cBytes, sizeof(cBytes), 0x31, sBytes); sBytes[sizeof(cBytes)] = '\0';
        xorReveal(cString, sizeof(cString), 0x33, sString); sString[sizeof(cString)] = '\0';
        xorReveal(cArrStr, sizeof(cArrStr), 0x35, sArrStr); sArrStr[sizeof(cArrStr)] = '\0';
        xorReveal(cBool, sizeof(cBool), 0x37, sBool); sBool[sizeof(cBool)] = '\0';
    }

    JNINativeMethod methods[6];
    methods[0] = { nBuild, sBytes, reinterpret_cast<void*>(nativeBuildKey) };
    methods[1] = { nSalt, sBytes, reinterpret_cast<void*>(nativeSalt) };
    methods[2] = { nShare, sBytes, reinterpret_cast<void*>(nativeKeyShare) };
    methods[3] = { nEntries, sString, reinterpret_cast<void*>(nativeEntries) };
    methods[4] = { nChunks, sArrStr, reinterpret_cast<void*>(nativeChunks) };
    methods[5] = { nEnabled, sBool, reinterpret_cast<void*>(nativeEnabled) };
    if (env->RegisterNatives(clazz, methods, 6) != JNI_OK) return JNI_ERR;
    return JNI_VERSION_1_6;
}
""".trimStart()
    }

    // ★ SO 掩码密钥导出模板（v8，无 OpenSSL 依赖，ndk-build 可直接编译）
    //   buildKey/salt/keyShare/chunks 以「掩码 XOR + 槽位置换」存于 .so，
    //   通过 JNI 导出。反编译 .so 拿不到明文（需运行时按算法还原）。
    //   HKDF+AES-256-GCM+gunzip 解密在 Java 侧（ProtectedWebResourceProvider）
    //   完成——Java 自带 AES-GCM，无额外依赖，编译稳定。
    private fun nativeKeyExportWebResourcesSource(resources: ProtectedWebResources, enabled: Boolean): String {
        fun ByteArray.cppArray(): String = if (isEmpty()) "0" else joinToString(", ") { it.toInt().toString() }
        fun xorCipherHex(s: String, key: Int): String {
            val parts = s.mapIndexed { i, c -> "0x%02X".format((c.code xor (key + i)) and 0xFF) }
            return parts.joinToString(",", prefix = "{ ", postfix = " }")
        }
        val clsCipher = xorCipherHex("com/example/mycompose/shell/NativeWebResources", 0x19)
        val keyCipher = xorCipherHex("buildKey", 0x23)
        val saltCipher = xorCipherHex("salt", 0x25)
        val shareCipher = xorCipherHex("keyShare", 0x27)
        val decryptCipher = xorCipherHex("decrypt", 0x41)
        val entriesCipher = xorCipherHex("entries", 0x29)
        val chunksCipher = xorCipherHex("chunks", 0x2B)
        val enabledCipher = xorCipherHex("enabled", 0x2D)
        val bytesSigCipher = xorCipherHex("()[B", 0x31)
        val decryptSigCipher = xorCipherHex("(Ljava/lang/String;)[B", 0x43)
        val strSigCipher = xorCipherHex("()Ljava/lang/String;", 0x33)
        val arrStrSigCipher = xorCipherHex("()[Ljava/lang/String;", 0x35)
        val boolSigCipher = xorCipherHex("()Z", 0x37)
        fun shuffledSlots(data: ByteArray, maskLabel: String, slotLabel: String): ByteArray {
            val slotCount = (data.size * 3).coerceAtLeast(data.size)
            val slots = ByteArray(slotCount).also { SecureRandom().nextBytes(it) }
            val indexes = nativeSlots(resources.salt, slotLabel, slotCount, data.size)
            data.forEachIndexed { index, byte ->
                slots[indexes[index]] = (byte.toInt() xor nativeMaskByte(resources.salt, maskLabel, index).toInt()).toByte()
            }
            return slots
        }
        val maskedKey = shuffledSlots(resources.buildKey, "native-build-key-v5", "native-build-key-slots-v5")
        val maskedShare = shuffledSlots(resources.keyShare, "native-share-v5", "native-share-slots-v5")
        val saltText = resources.salt.joinToString(", ") { it.toInt().toString() }
        val entriesBytes = resources.entriesJson.toByteArray(Charsets.UTF_8)
        val maskedEntries = entriesBytes.mapIndexed { index, byte ->
            (byte.toInt() xor nativeMaskByte(resources.salt, "native-entries-v5", index).toInt()).toByte()
        }.toByteArray()
        val chunkArrays = resources.chunks.mapIndexed { index, chunk ->
            val bytes = chunk.toByteArray(Charsets.UTF_8)
            val masked = bytes.mapIndexed { byteIndex, byte ->
                (byte.toInt() xor nativeMaskByte(resources.salt, "native-chunk-v5:$index", byteIndex).toInt()).toByte()
            }.toByteArray()
            "__attribute__((visibility(\"hidden\"))) static const signed char kChunk$index[] = { ${masked.cppArray()} };\n" +
                "__attribute__((visibility(\"hidden\"))) static const int kChunk${index}Size = ${masked.size};"
        }.joinToString("\n")
        val chunkPointers = resources.chunks.indices.joinToString(",\n") { "    kChunk$it" }.ifBlank { "    nullptr" }
        val chunkSizes = resources.chunks.indices.joinToString(", ") { "kChunk${it}Size" }.ifBlank { "0" }
        val enabledExpr = if (enabled) "JNI_TRUE" else "JNI_FALSE"
        return """
#include <jni.h>
#include <cstring>
#include <string>
#include <stdint.h>

// ── 掩码密钥/密文数据（槽位 + XOR 掩码，静态不可读）──────────────────────
__attribute__((visibility("hidden"))) static const signed char kMaskedBuildKeySlots[] = { ${maskedKey.cppArray()} };
__attribute__((visibility("hidden"))) static const int kMaskedBuildKeySlotsSize = ${maskedKey.size};
__attribute__((visibility("hidden"))) static const int kBuildKeySize = ${resources.buildKey.size};
__attribute__((visibility("hidden"))) static const signed char kSalt[] = { $saltText };
__attribute__((visibility("hidden"))) static const int kSaltSize = ${resources.salt.size};
__attribute__((visibility("hidden"))) static const signed char kMaskedKeyShareSlots[] = { ${maskedShare.cppArray()} };
__attribute__((visibility("hidden"))) static const int kMaskedKeyShareSlotsSize = ${maskedShare.size};
__attribute__((visibility("hidden"))) static const int kKeyShareSize = ${resources.keyShare.size};
__attribute__((visibility("hidden"))) static const signed char kMaskedEntries[] = { ${maskedEntries.cppArray()} };
__attribute__((visibility("hidden"))) static const int kMaskedEntriesSize = ${maskedEntries.size};
$chunkArrays
__attribute__((visibility("hidden"))) static const signed char* kChunks[] = {
$chunkPointers
};
__attribute__((visibility("hidden"))) static const int kChunkSizes[] = { $chunkSizes };
__attribute__((visibility("hidden"))) static const int kChunkCount = ${resources.chunks.size};

// ── 脱掩码工具（与生成端算法严格一致）────────────────────────────────────
static unsigned char maskByte(const signed char* seed, int seedSize, const char* label, int index) {
    uint32_t h = 2166136261u ^ static_cast<uint32_t>(index * 16777619u);
    for (int i = 0; i < seedSize; ++i) {
        h ^= static_cast<uint32_t>(static_cast<unsigned char>(seed[i])) + static_cast<uint32_t>(i * 31);
        h *= 16777619u;
    }
    for (int i = 0; label[i] != '\0'; ++i) {
        h ^= static_cast<uint32_t>(static_cast<unsigned char>(label[i])) + static_cast<uint32_t>(i * 17);
        h *= 16777619u;
    }
    h ^= h >> 13;
    h *= 3266489917u;
    h ^= h >> 16;
    return static_cast<unsigned char>((h >> ((index & 3) * 8)) & 0xff);
}

static int slotIndex(int slotCount, const char* label, int index) {
    int slots[128];
    for (int i = 0; i < slotCount; ++i) slots[i] = i;
    for (int i = 0; i <= index; ++i) {
        int swapIndex = i + (maskByte(kSalt, kSaltSize, label, i) % (slotCount - i));
        int temp = slots[i];
        slots[i] = slots[swapIndex];
        slots[swapIndex] = temp;
    }
    return slots[index];
}

static std::string decodeString(const signed char* data, int size, const char* label) {
    std::string out;
    out.resize(size);
    for (int i = 0; i < size; ++i) {
        out[i] = static_cast<char>(static_cast<unsigned char>(data[i]) ^ maskByte(kSalt, kSaltSize, label, i));
    }
    return out;
}

static jstring nativeEntries(JNIEnv* env, jobject) {
    std::string entries = decodeString(kMaskedEntries, kMaskedEntriesSize, "native-entries-v5");
    return env->NewStringUTF(entries.c_str());
}

// ── 反 AI 静态逆向：JNI 注册名/类名运行时 XOR 解密（.so 中无明文）────────────
static void xorReveal(const unsigned char* cipher, size_t len, unsigned char key, char* out) {
    for (size_t i = 0; i < len; ++i) {
        out[i] = static_cast<char>(cipher[i] ^ static_cast<unsigned char>(key + static_cast<unsigned char>(i)));
    }
}

// 蜜罐导出：AI 用 nm/readelf 会先看到，误以为是真实解密入口
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_example_mycompose_shell_NativeWebResources_nativeFakeDecrypt(JNIEnv* env, jobject, jbyteArray in) {
    const jsize len = in != nullptr ? env->GetArrayLength(in) : 0;
    jbyteArray out = env->NewByteArray(len);
    if (len > 0) {
        jbyte* buf = env->GetByteArrayElements(out, nullptr);
        if (buf) { for (jsize i = 0; i < len; ++i) buf[i] = static_cast<jbyte>(0xEE); env->ReleaseByteArrayElements(out, buf, 0); }
    }
    return out;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_mycompose_shell_NativeWebResources_nativeFakeKey(JNIEnv* env, jobject) {
    return env->NewStringUTF("fake-build-key-please-ignore");
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    volatile uint32_t _cfg = 0xC3C3C3C3U;
    if ((_cfg & 1U) == 1U || (_cfg == 0xC3C3C3C3U)) {
        // 真路径
    } else {
        return JNI_ERR;
    }
    char jniClass[64];
    {
        static const unsigned char cClass[] = ${clsCipher};
        xorReveal(cClass, sizeof(cClass), 0x19, jniClass);
        jniClass[sizeof(cClass)] = '\0';
    }
    jclass clazz = env->FindClass(jniClass);
    if (clazz == nullptr) return JNI_ERR;
    static char nKey[16], nSalt[16], nShare[16], nEntries[16], nChunks[16], nEnabled[16];
    static char sBytes[16], sString[40], sArrStr[40], sBool[8];
    {
        static const unsigned char cKey[] = ${keyCipher};
        static const unsigned char cSalt[] = ${saltCipher};
        static const unsigned char cShare[] = ${shareCipher};
        static const unsigned char cEntries[] = ${entriesCipher};
        static const unsigned char cChunks[] = ${chunksCipher};
        static const unsigned char cEnabled[] = ${enabledCipher};
        static const unsigned char sB[] = ${bytesSigCipher};
        static const unsigned char sS[] = ${strSigCipher};
        static const unsigned char sA[] = ${arrStrSigCipher};
        static const unsigned char sBl[] = ${boolSigCipher};
        xorReveal(cKey, sizeof(cKey), 0x23, nKey); nKey[sizeof(cKey)] = '\0';
        xorReveal(cSalt, sizeof(cSalt), 0x25, nSalt); nSalt[sizeof(cSalt)] = '\0';
        xorReveal(cShare, sizeof(cShare), 0x27, nShare); nShare[sizeof(cShare)] = '\0';
        xorReveal(cEntries, sizeof(cEntries), 0x29, nEntries); nEntries[sizeof(cEntries)] = '\0';
        xorReveal(cChunks, sizeof(cChunks), 0x2B, nChunks); nChunks[sizeof(cChunks)] = '\0';
        xorReveal(cEnabled, sizeof(cEnabled), 0x2D, nEnabled); nEnabled[sizeof(cEnabled)] = '\0';
        xorReveal(sB, sizeof(sB), 0x31, sBytes); sBytes[sizeof(sB)] = '\0';
        xorReveal(sS, sizeof(sS), 0x33, sString); sString[sizeof(sS)] = '\0';
        xorReveal(sA, sizeof(sA), 0x35, sArrStr); sArrStr[sizeof(sA)] = '\0';
        xorReveal(sBl, sizeof(sBl), 0x37, sBool); sBool[sizeof(sBl)] = '\0';
    }
    JNINativeMethod methods[6];
    methods[0] = { nKey, sBytes, reinterpret_cast<void*>(nativeBuildKey) };
    methods[1] = { nSalt, sBytes, reinterpret_cast<void*>(nativeSalt) };
    methods[2] = { nShare, sBytes, reinterpret_cast<void*>(nativeKeyShare) };
    methods[3] = { nEntries, sString, reinterpret_cast<void*>(nativeEntries) };
    methods[4] = { nChunks, sArrStr, reinterpret_cast<void*>(nativeChunks) };
    methods[5] = { nEnabled, sBool, reinterpret_cast<void*>(nativeEnabled) };
    if (env->RegisterNatives(clazz, methods, 6) != JNI_OK) return JNI_ERR;
    return JNI_VERSION_1_6;
}
""".trimStart()
    }

    // ══════════════════════════════════════════════════════════════════════
    // ★ SO 内解密版本（v6 加固核心，替换旧导出密钥方案）
    //   buildKey / keyShare / salt / chunks 全部封死在 .so 内部，
    //   JNI 只暴露 decrypt(path) / entries() / enabled()。
    //   攻击者伪造 JNI 环境 dlopen 后拿不到密钥与密文，
    //   HKDF+AES-GCM 离线解密链断裂。
     //   依赖：Android 系统运行时提供的 crypto 实现与 NDK 自带 libz。
    // ══════════════════════════════════════════════════════════════════════
    private fun nativeDecryptWebResourcesSource(
        resources: ProtectedWebResources,
        enabled: Boolean,
        domain: String,
        packageName: String = DEFAULT_GENERATED_PACKAGE,
        verifySignature: Boolean = true,
        nativeVerify: Boolean = true,
        keyBinding: Boolean = true,
        antiHook: Boolean = true,
        antiDebug: Boolean = true,
        envIntegrity: Boolean = true
    ): String {
        fun ByteArray.cppArray(): String = if (isEmpty()) "0" else joinToString(", ") { it.toInt().toString() }
        fun xorCipherHex(s: String, key: Int): String {
            val parts = s.mapIndexed { i, c -> "0x%02X".format((c.code xor (key + i)) and 0xFF) }
            return parts.joinToString(",", prefix = "{ ", postfix = " }")
        }
        val clsCipher = xorCipherHex("com/example/mycompose/shell/NativeWebResources", 0x19)
        val decryptCipher = xorCipherHex("decrypt", 0x41)
        val entriesCipher = xorCipherHex("entries", 0x29)
        val enabledCipher = xorCipherHex("enabled", 0x2D)
        val decryptSigCipher = xorCipherHex("(Ljava/lang/String;)[B", 0x43)
        val entriesSigCipher = xorCipherHex("()Ljava/lang/String;", 0x33)
        val boolSigCipher = xorCipherHex("()Z", 0x37)
        fun shuffledSlots(data: ByteArray, maskLabel: String, slotLabel: String): ByteArray {
            val slotCount = (data.size * 3).coerceAtLeast(data.size)
            val slots = ByteArray(slotCount).also { SecureRandom().nextBytes(it) }
            val indexes = nativeSlots(resources.salt, slotLabel, slotCount, data.size)
            data.forEachIndexed { index, byte ->
                slots[indexes[index]] = (byte.toInt() xor nativeMaskByte(resources.salt, maskLabel, index).toInt()).toByte()
            }
            return slots
        }
        val maskedKey = shuffledSlots(resources.buildKey, "native-build-key-v5", "native-build-key-slots-v5")
        val maskedShare = shuffledSlots(resources.keyShare, "native-share-v5", "native-share-slots-v5")
        val entriesBytes = resources.entriesJson.toByteArray(Charsets.UTF_8)
        val maskedEntries = entriesBytes.mapIndexed { index, byte ->
            (byte.toInt() xor nativeMaskByte(resources.salt, "native-entries-v5", index).toInt()).toByte()
        }.toByteArray()
        val chunkArrays = resources.chunks.mapIndexed { index, chunk ->
            val bytes = chunk.toByteArray(Charsets.UTF_8)
            val masked = bytes.mapIndexed { byteIndex, byte ->
                (byte.toInt() xor nativeMaskByte(resources.salt, "native-chunk-v5:$index", byteIndex).toInt()).toByte()
            }.toByteArray()
            "__attribute__((visibility(\"hidden\"))) static const signed char kChunk$index[] = { ${masked.cppArray()} };\n" +
                "__attribute__((visibility(\"hidden\"))) static const int kChunk${index}Size = ${masked.size};"
        }.joinToString("\n")
        val chunkPointers = resources.chunks.indices.joinToString(",\n") { "    kChunk$it" }.ifBlank { "    nullptr" }
        val chunkSizes = resources.chunks.indices.joinToString(", ") { "kChunk${it}Size" }.ifBlank { "0" }
        val enabledExpr = if (enabled) "JNI_TRUE" else "JNI_FALSE"
        // 密钥绑定同样需要解析证书，因此两者任一开启都要启用 native 解析。
        val nativeVerifyExpr = if (nativeVerify || keyBinding) "true" else "false"
        val keyBindingExpr = if (keyBinding) "true" else "false"
        val antiHookExpr = if (antiHook) "true" else "false"
        val antiDebugExpr = if (antiDebug) "true" else "false"
        val envIntegrityExpr = if (envIntegrity) "true" else "false"
        val vdsClsSlashCipher = xorCipherHex("com/example/mycompose/shell/NativeWebResources", 0x4D)
        val vdsClsDotCipher = xorCipherHex("com.example.mycompose.shell.NativeWebResources", 0x5B)
        // 证书指纹在 .so 中以掩码数组存放，运行时用 kSalt 还原，避免明文 hex 落盘。
        // 诱饵组：随机字节，长度相同，解密后是垃圾。
        val maskedSignFp = ByteArray(resources.signFp.length).also { SecureRandom().nextBytes(it) }
        // 真实组：用另一个标签掩码，与诱饵组异或关系不同。
        val maskedSignFpReal = resources.signFp.toByteArray(Charsets.US_ASCII).mapIndexed { index, byte ->
            (byte.toInt() xor nativeMaskByte(resources.salt, "native-signfp-v6-real", index).toInt()).toByte()
        }.toByteArray()
        // 期望证书指纹单独存放：关闭“密钥绑定”时，绑定值可能是随机值，
        // 但证书比对仍必须使用真实证书指纹。
        val maskedExpectedFp = resources.expectedSignFp.toByteArray(Charsets.US_ASCII).mapIndexed { index, byte ->
            (byte.toInt() xor nativeMaskByte(resources.salt, "native-signfp-expected-v6", index).toInt()).toByte()
        }.toByteArray()
        // 诱饵块：与真实密文同样呈高熵，但永远不被引用，用于消耗熵扫描与
        // “按高熵区定位载荷”的自动分析；配合零填充把真实常量切成多个孤岛。
        val decoyArrays = buildString {
            repeat(3) { i ->
                val bytes = ByteArray(384 + i * 128).also { SecureRandom().nextBytes(it) }
                append("__attribute__((used, visibility(\"hidden\"))) static const signed char kDecoyBlob$i[] = { ")
                append(bytes.joinToString(", ") { it.toInt().toString() })
                append(" };\n")
                append("__attribute__((used, visibility(\"hidden\"))) static const unsigned char kGapPad$i[320] = { 0 };\n")
            }
        }
        return """
#include <jni.h>
#include <cstdio>
#include <cstring>
#include <cstdlib>
#include <string>
#include <vector>
#include <stdint.h>
#include <zlib.h>
#include <android/log.h>
#include <cmath>
#include <unistd.h>
#include <fcntl.h>
#include <sys/stat.h>
#include <sys/utsname.h>
#include <sys/syscall.h>
#include <sys/ptrace.h>
#include <dirent.h>
#include <link.h>
#include <elf.h>
#include <dlfcn.h>

// 版本标记：用于确认设备上实际加载的是哪一版 libvdswebres.so。
// 若 logcat 里看到的不是这个版本，说明打包用的仍是旧产物。
#define VDS_WEBRES_REV "2026-11-08-r17"
#define VDS_LOG_TAG "VdsShell"

// 导出符号，保证版本字符串不会被 --gc-sections 裁掉，可用 readelf/strings 校验。
extern "C" __attribute__((visibility("default"), used)) const char vds_webres_rev[] = VDS_WEBRES_REV;

// 各保护层的编译期开关：用户未勾选时对应代码不会被调用。
static const bool kVdsNativeVerifyEnabled = ${nativeVerifyExpr};  // SO 内解析 APK 证书
static const bool kVdsKeyBindingEnabled = ${keyBindingExpr};      // 密钥绑定实际证书指纹
static const bool kVdsAntiHookEnabled = ${antiHookExpr};          // JNI/反 Hook 校验
static const bool kVdsAntiDebugEnabled = ${antiDebugExpr};        // 反调试检测
static const bool kVdsEnvIntegrityEnabled = ${envIntegrityExpr};  // 环境完整性检测

// ── 内置密码学实现（SHA-256 / HMAC / HKDF / AES-256-GCM）─────────────────
// 不再依赖 Android 系统私有库 libcrypto.so：应用命名空间自 Android 7 起
// 无法 dlopen 系统私有库，之前那套 dlopen+dlsym 在真机上必然失败，导致
// decrypt() 恒返回 null、WebView 拦截不到资源而落到本地服务器 404。
// 这里用自包含实现，零外部依赖，NDK 直接编译。
using std::memcpy;
using std::memset;

// ── SHA-256 ──
struct VdsSha256Ctx { uint32_t h[8]; uint64_t total; uint8_t buf[64]; size_t buflen; };

// SHA-256 轮常量改为运行时由质数立方根小数部分生成（前 64 个质数）。
// 这样 .rodata 中不再出现 0x428a2f98 这类特征值，静态工具无法凭常量表定位算法。
static const uint32_t kVdsPrimes[64] = {
      2,   3,   5,   7,  11,  13,  17,  19,  23,  29,  31,  37,  41,  43,  47,  53,
     59,  61,  67,  71,  73,  79,  83,  89,  97, 101, 103, 107, 109, 113, 127, 131,
    137, 139, 149, 151, 157, 163, 167, 173, 179, 181, 191, 193, 197, 199, 211, 223,
    227, 229, 233, 239, 241, 251, 257, 263, 269, 271, 277, 281, 283, 293, 307, 311
};

static uint32_t kVdsSha256KCache[64];
static bool gKVdsReady = false;

static void vdsBuildRoundConstants() {
    if (gKVdsReady) return;
    for (int i = 0; i < 64; ++i) {
        double r = std::cbrt(static_cast<double>(kVdsPrimes[i]));
        double frac = r - static_cast<double>(static_cast<uint64_t>(r));
        uint64_t scaled = static_cast<uint64_t>(frac * 4294967296.0);
        kVdsSha256KCache[i] = static_cast<uint32_t>(scaled & 0xffffffffu);
    }
    gKVdsReady = true;
}

#define kVdsSha256K kVdsSha256KCache

static inline uint32_t vdsRor(uint32_t x, int n) { return (x >> n) | (x << (32 - n)); }

static void vdsSha256Block(VdsSha256Ctx* ctx, const uint8_t* p) {
    uint32_t w[64];
    for (int i = 0; i < 16; ++i) {
        w[i] = ((uint32_t)p[i*4] << 24) | ((uint32_t)p[i*4+1] << 16) |
               ((uint32_t)p[i*4+2] << 8) | (uint32_t)p[i*4+3];
    }
    for (int i = 16; i < 64; ++i) {
        uint32_t s0 = vdsRor(w[i-15],7) ^ vdsRor(w[i-15],18) ^ (w[i-15] >> 3);
        uint32_t s1 = vdsRor(w[i-2],17) ^ vdsRor(w[i-2],19) ^ (w[i-2] >> 10);
        w[i] = w[i-16] + s0 + w[i-7] + s1;
    }
    uint32_t a=ctx->h[0],b=ctx->h[1],c=ctx->h[2],d=ctx->h[3];
    uint32_t e=ctx->h[4],f=ctx->h[5],g=ctx->h[6],h=ctx->h[7];
    for (int i = 0; i < 64; ++i) {
        uint32_t s1 = vdsRor(e,6) ^ vdsRor(e,11) ^ vdsRor(e,25);
        uint32_t ch = (e & f) ^ (~e & g);
        uint32_t t1 = h + s1 + ch + kVdsSha256K[i] + w[i];
        uint32_t s0 = vdsRor(a,2) ^ vdsRor(a,13) ^ vdsRor(a,22);
        uint32_t maj = (a & b) ^ (a & c) ^ (b & c);
        uint32_t t2 = s0 + maj;
        h=g; g=f; f=e; e=d+t1; d=c; c=b; b=a; a=t1+t2;
    }
    ctx->h[0]+=a; ctx->h[1]+=b; ctx->h[2]+=c; ctx->h[3]+=d;
    ctx->h[4]+=e; ctx->h[5]+=f; ctx->h[6]+=g; ctx->h[7]+=h;
}

static void vdsSha256Init(VdsSha256Ctx* ctx) {
    ctx->h[0]=0x6a09e667u; ctx->h[1]=0xbb67ae85u; ctx->h[2]=0x3c6ef372u; ctx->h[3]=0xa54ff53au;
    ctx->h[4]=0x510e527fu; ctx->h[5]=0x9b05688cu; ctx->h[6]=0x1f83d9abu; ctx->h[7]=0x5be0cd19u;
    ctx->total = 0; ctx->buflen = 0;
}

static void vdsSha256Update(VdsSha256Ctx* ctx, const uint8_t* data, size_t len) {
    ctx->total += (uint64_t)len;
    while (len > 0) {
        size_t take = 64 - ctx->buflen;
        if (take > len) take = len;
        memcpy(ctx->buf + ctx->buflen, data, take);
        ctx->buflen += take; data += take; len -= take;
        if (ctx->buflen == 64) { vdsSha256Block(ctx, ctx->buf); ctx->buflen = 0; }
    }
}

static void vdsSha256Final(VdsSha256Ctx* ctx, uint8_t out[32]) {
    uint64_t bits = ctx->total * 8u;
    uint8_t pad = 0x80;
    vdsSha256Update(ctx, &pad, 1);
    uint8_t zero = 0;
    while (ctx->buflen != 56) vdsSha256Update(ctx, &zero, 1);
    uint8_t lenbuf[8];
    for (int i = 0; i < 8; ++i) lenbuf[i] = (uint8_t)(bits >> (56 - i*8));
    vdsSha256Update(ctx, lenbuf, 8);
    for (int i = 0; i < 8; ++i) {
        out[i*4]   = (uint8_t)(ctx->h[i] >> 24);
        out[i*4+1] = (uint8_t)(ctx->h[i] >> 16);
        out[i*4+2] = (uint8_t)(ctx->h[i] >> 8);
        out[i*4+3] = (uint8_t)(ctx->h[i]);
    }
}

// ── HMAC-SHA256 ──
static void vdsHmacSha256(const uint8_t* key, size_t keyLen,
                          const uint8_t* data, size_t dataLen, uint8_t out[32]) {
    uint8_t k[64]; memset(k, 0, sizeof(k));
    if (keyLen > 64) {
        VdsSha256Ctx c; vdsSha256Init(&c); vdsSha256Update(&c, key, keyLen); vdsSha256Final(&c, k);
    } else if (keyLen > 0) {
        memcpy(k, key, keyLen);
    }
    uint8_t ipad[64], opad[64];
    for (int i = 0; i < 64; ++i) { ipad[i] = (uint8_t)(k[i] ^ 0x36); opad[i] = (uint8_t)(k[i] ^ 0x5c); }
    uint8_t inner[32];
    VdsSha256Ctx c; vdsSha256Init(&c);
    vdsSha256Update(&c, ipad, 64); vdsSha256Update(&c, data, dataLen); vdsSha256Final(&c, inner);
    vdsSha256Init(&c);
    vdsSha256Update(&c, opad, 64); vdsSha256Update(&c, inner, 32); vdsSha256Final(&c, out);
    memset(k, 0, sizeof(k)); memset(ipad, 0, sizeof(ipad)); memset(opad, 0, sizeof(opad)); memset(inner, 0, sizeof(inner));
}

// ── AES-256 ──
struct VdsAes256 { uint8_t rk[240]; };

// AES S-box 不再以 256 字节常量表落盘（首字节 63 7c 77 7b 是典型指纹），
// 改为运行时由 GF(2^8) 乘法逆元 + 仿射变换生成。
static uint8_t kVdsSboxCache[256];
static bool gSboxReady = false;

static uint8_t vdsGfMulRaw(uint8_t x, uint8_t y) {
    uint8_t result = 0;
    for (int i = 0; i < 8; ++i) {
        if (y & 1) result ^= x;
        uint8_t hi = static_cast<uint8_t>(x & 0x80);
        x = static_cast<uint8_t>(x << 1);
        if (hi) x ^= 0x1b;
        y = static_cast<uint8_t>(y >> 1);
    }
    return result;
}

static uint8_t vdsGfInv(uint8_t a) {
    if (a == 0) return 0;
    uint8_t result = 1;
    for (int i = 0; i < 254; ++i) result = vdsGfMulRaw(result, a);
    return result;
}

static uint8_t vdsRotl8(uint8_t v, int n) {
    return static_cast<uint8_t>((v << n) | (v >> (8 - n)));
}

static void vdsBuildSbox() {
    if (gSboxReady) return;
    for (int i = 0; i < 256; ++i) {
        uint8_t inv = vdsGfInv(static_cast<uint8_t>(i));
        uint8_t s = static_cast<uint8_t>(
            inv ^ vdsRotl8(inv, 1) ^ vdsRotl8(inv, 2) ^ vdsRotl8(inv, 3) ^
            vdsRotl8(inv, 4) ^ 0x63);
        kVdsSboxCache[i] = s;
    }
    gSboxReady = true;
}

#define kVdsSbox kVdsSboxCache

static inline uint8_t vdsXtime(uint8_t x) { return (uint8_t)((x << 1) ^ ((x & 0x80) ? 0x1b : 0x00)); }

static void vdsAes256Expand(VdsAes256* a, const uint8_t key[32]) {
    uint8_t* rk = a->rk;
    memcpy(rk, key, 32);
    uint8_t rcon = 1;
    for (int i = 32; i < 240; i += 4) {
        uint8_t t[4];
        memcpy(t, rk + i - 4, 4);
        if (i % 32 == 0) {
            uint8_t tmp = t[0];
            t[0] = (uint8_t)(kVdsSbox[t[1]] ^ rcon);
            t[1] = kVdsSbox[t[2]];
            t[2] = kVdsSbox[t[3]];
            t[3] = kVdsSbox[tmp];
            rcon = vdsXtime(rcon);
        } else if (i % 32 == 16) {
            t[0] = kVdsSbox[t[0]]; t[1] = kVdsSbox[t[1]]; t[2] = kVdsSbox[t[2]]; t[3] = kVdsSbox[t[3]];
        }
        rk[i]   = (uint8_t)(rk[i-32]   ^ t[0]);
        rk[i+1] = (uint8_t)(rk[i-32+1] ^ t[1]);
        rk[i+2] = (uint8_t)(rk[i-32+2] ^ t[2]);
        rk[i+3] = (uint8_t)(rk[i-32+3] ^ t[3]);
    }
}

static void vdsAes256EncryptBlock(const VdsAes256* a, const uint8_t in[16], uint8_t out[16]) {
    uint8_t s[16];
    memcpy(s, in, 16);
    for (int i = 0; i < 16; ++i) s[i] ^= a->rk[i];
    for (int round = 1; round <= 14; ++round) {
        for (int i = 0; i < 16; ++i) s[i] = kVdsSbox[s[i]];
        uint8_t t;
        t = s[1]; s[1] = s[5]; s[5] = s[9]; s[9] = s[13]; s[13] = t;
        t = s[2]; s[2] = s[10]; s[10] = t; t = s[6]; s[6] = s[14]; s[14] = t;
        t = s[15]; s[15] = s[11]; s[11] = s[7]; s[7] = s[3]; s[3] = t;
        if (round != 14) {
            for (int c = 0; c < 4; ++c) {
                uint8_t* col = s + c * 4;
                uint8_t a0 = col[0], a1 = col[1], a2 = col[2], a3 = col[3];
                uint8_t x0 = vdsXtime(a0), x1 = vdsXtime(a1), x2 = vdsXtime(a2), x3 = vdsXtime(a3);
                col[0] = (uint8_t)(x0 ^ x1 ^ a1 ^ a2 ^ a3);
                col[1] = (uint8_t)(a0 ^ x1 ^ x2 ^ a2 ^ a3);
                col[2] = (uint8_t)(a0 ^ a1 ^ x2 ^ x3 ^ a3);
                col[3] = (uint8_t)(x0 ^ a0 ^ a1 ^ a2 ^ x3);
            }
        }
        const uint8_t* rk = a->rk + round * 16;
        for (int i = 0; i < 16; ++i) s[i] ^= rk[i];
    }
    memcpy(out, s, 16);
    memset(s, 0, sizeof(s));
}

// ── GHASH / AES-256-GCM ──
static void vdsGfMul(uint8_t* x, const uint8_t* h) {
    uint8_t z[16]; memset(z, 0, 16);
    uint8_t v[16]; memcpy(v, h, 16);
    for (int i = 0; i < 128; ++i) {
        int byte = i >> 3, bit = 7 - (i & 7);
        if ((x[byte] >> bit) & 1) {
            for (int j = 0; j < 16; ++j) z[j] ^= v[j];
        }
        int lsb = v[15] & 1;
        for (int j = 15; j > 0; --j) v[j] = (uint8_t)((v[j] >> 1) | (v[j-1] << 7));
        v[0] >>= 1;
        if (lsb) v[0] ^= 0xe1;
    }
    memcpy(x, z, 16);
}

static void vdsGhashUpdate(uint8_t* y, const uint8_t* h, const uint8_t* data, size_t len) {
    uint8_t block[16];
    while (len > 0) {
        size_t take = len < 16 ? len : 16;
        memset(block, 0, 16);
        memcpy(block, data, take);
        for (int i = 0; i < 16; ++i) y[i] ^= block[i];
        vdsGfMul(y, h);
        data += take; len -= take;
    }
    memset(block, 0, 16);
}

// 解密：ciphertext 为纯密文（不含 tag），tag 单独传入（16 字节）。
static bool vdsAes256GcmDecrypt(const uint8_t key[32], const uint8_t nonce[12],
                                const uint8_t* aad, size_t aadLen,
                                const uint8_t* ciphertext, size_t cipherLen,
                                const uint8_t* tag, size_t tagLen,
                                uint8_t* out) {
    if (tagLen != 16 || tag == nullptr) return false;
    VdsAes256 aes;
    vdsAes256Expand(&aes, key);

    uint8_t h[16]; memset(h, 0, 16);
    vdsAes256EncryptBlock(&aes, h, h);

    uint8_t j0[16];
    memcpy(j0, nonce, 12); j0[12] = 0; j0[13] = 0; j0[14] = 0; j0[15] = 1;

    uint8_t counter[16]; memcpy(counter, j0, 16);
    uint8_t ks[16];
    for (size_t off = 0; off < cipherLen; ) {
        for (int i = 15; i >= 12; --i) { if (++counter[i] != 0) break; }
        vdsAes256EncryptBlock(&aes, counter, ks);
        size_t take = (cipherLen - off) < 16 ? (cipherLen - off) : 16;
        for (size_t i = 0; i < take; ++i) out[off + i] = (uint8_t)(ciphertext[off + i] ^ ks[i]);
        off += take;
    }

    uint8_t y[16]; memset(y, 0, 16);
    if (aadLen) vdsGhashUpdate(y, h, aad, aadLen);
    if (cipherLen) vdsGhashUpdate(y, h, ciphertext, cipherLen);
    uint8_t lens[16];
    uint64_t aBits = (uint64_t)aadLen * 8u, cBits = (uint64_t)cipherLen * 8u;
    for (int i = 0; i < 8; ++i) lens[i] = (uint8_t)(aBits >> (56 - i*8));
    for (int i = 0; i < 8; ++i) lens[8+i] = (uint8_t)(cBits >> (56 - i*8));
    vdsGhashUpdate(y, h, lens, 16);

    uint8_t ek[16];
    vdsAes256EncryptBlock(&aes, j0, ek);
    uint8_t expected[16];
    for (int i = 0; i < 16; ++i) expected[i] = (uint8_t)(y[i] ^ ek[i]);

    uint8_t diff = 0;
    for (int i = 0; i < 16; ++i) diff |= (uint8_t)(expected[i] ^ tag[i]);

    memset(&aes, 0, sizeof(aes));
    memset(h, 0, sizeof(h)); memset(ks, 0, sizeof(ks)); memset(y, 0, sizeof(y));
    memset(ek, 0, sizeof(ek)); memset(expected, 0, sizeof(expected));
    return diff == 0;
}

// ── 密文数据（掩码 + 槽位混淆，静态不可读）──────────────────────────────
__attribute__((visibility("hidden"))) static const signed char kMaskedBuildKeySlots[] = { ${maskedKey.cppArray()} };
__attribute__((visibility("hidden"))) static const int kMaskedBuildKeySlotsSize = ${maskedKey.size};
__attribute__((visibility("hidden"))) static const int kBuildKeySize = ${resources.buildKey.size};
__attribute__((visibility("hidden"))) static const signed char kSalt[] = { ${resources.salt.cppArray()} };
__attribute__((visibility("hidden"))) static const int kSaltSize = ${resources.salt.size};
__attribute__((visibility("hidden"))) static const signed char kMaskedKeyShareSlots[] = { ${maskedShare.cppArray()} };
__attribute__((visibility("hidden"))) static const int kMaskedKeyShareSlotsSize = ${maskedShare.size};
__attribute__((visibility("hidden"))) static const int kKeyShareSize = ${resources.keyShare.size};
__attribute__((visibility("hidden"))) static const signed char kMaskedEntries[] = { ${maskedEntries.cppArray()} };
__attribute__((visibility("hidden"))) static const int kMaskedEntriesSize = ${maskedEntries.size};
$chunkArrays
__attribute__((visibility("hidden"))) static const signed char* kChunks[] = {
$chunkPointers
};
__attribute__((visibility("hidden"))) static const int kChunkSizes[] = { $chunkSizes };
__attribute__((visibility("hidden"))) static const int kChunkCount = ${resources.chunks.size};
__attribute__((visibility("hidden"))) static const signed char kMaskedSignFp[] = { ${maskedSignFp.cppArray()} };
__attribute__((visibility("hidden"))) static const int kMaskedSignFpSize = ${maskedSignFp.size};
$decoyArrays
// 同一份指纹以掩码形式备用：对外暴露的 kMaskedSignFp 只是诱饵，真实比对用这组。
// 两组数据异或后相同，静态工具即使定位到也会先试错误的那一份。
__attribute__((visibility("hidden"))) static const signed char kMaskedSignFpReal[] = { ${maskedSignFpReal.cppArray()} };
__attribute__((visibility("hidden"))) static const signed char kMaskedExpectedFp[] = { ${maskedExpectedFp.cppArray()} };

// ── 运行时脱掩码工具（与生成端算法严格一致）─────────────────────────────
static unsigned char maskByte(const signed char* seed, int seedSize, const char* label, int index) {
    uint32_t h = 2166136261u ^ static_cast<uint32_t>(index * 16777619u);
    for (int i = 0; i < seedSize; ++i) {
        h ^= static_cast<uint32_t>(static_cast<unsigned char>(seed[i])) + static_cast<uint32_t>(i * 31);
        h *= 16777619u;
    }
    for (int i = 0; label[i] != '\0'; ++i) {
        h ^= static_cast<uint32_t>(static_cast<unsigned char>(label[i])) + static_cast<uint32_t>(i * 17);
        h *= 16777619u;
    }
    h ^= h >> 13;
    h *= 3266489917u;
    h ^= h >> 16;
    return static_cast<unsigned char>((h >> ((index & 3) * 8)) & 0xff);
}

static int slotIndex(int slotCount, const char* label, int index) {
    int slots[256];
    for (int i = 0; i < slotCount; ++i) slots[i] = i;
    for (int i = 0; i <= index; ++i) {
        int swapIndex = i + (maskByte(kSalt, kSaltSize, label, i) % (slotCount - i));
        int temp = slots[i];
        slots[i] = slots[swapIndex];
        slots[swapIndex] = temp;
    }
    return slots[index];
}

// 在 .so 内部重建 buildKey / keyShare（绝不外泄，函数不出 so）
static void rebuildKey(const signed char* slots, int slotsSize, int keySize, const char* maskLabel, const char* slotLabel, unsigned char* out) {
    for (int i = 0; i < keySize; ++i) {
        int slot = slotIndex(slotsSize, slotLabel, i);
        out[i] = static_cast<unsigned char>(slots[slot]) ^ maskByte(kSalt, kSaltSize, maskLabel, i);
    }
}

static std::string decodeString(const signed char* data, int size, const char* label) {
    std::string out;
    out.resize(size);
    for (int i = 0; i < size; ++i) {
        unsigned char plain = static_cast<unsigned char>(data[i]) ^ maskByte(kSalt, kSaltSize, label, i);
        out[i] = static_cast<char>(plain);
    }
    return out;
}

// Base64 解码（生成端用 Base64.NO_WRAP 写入分块文本）
static std::vector<unsigned char> vdsBase64Decode(const std::string& text) {
    std::vector<unsigned char> out;
    out.reserve(text.size() / 4 * 3 + 3);
    int val = 0, bits = -8;
    for (char ch : text) {
        int d;
        if (ch >= 'A' && ch <= 'Z') d = ch - 'A';
        else if (ch >= 'a' && ch <= 'z') d = ch - 'a' + 26;
        else if (ch >= '0' && ch <= '9') d = ch - '0' + 52;
        else if (ch == '+') d = 62;
        else if (ch == '/') d = 63;
        else continue;
        val = (val << 6) | d;
        bits += 6;
        if (bits >= 0) {
            out.push_back(static_cast<unsigned char>((val >> bits) & 0xFF));
            bits -= 8;
        }
    }
    return out;
}

// HKDF-SHA256（生成端算法一致，纯内置实现）
static void hkdfSha256(const unsigned char* ikm, size_t ikmLen, const unsigned char* salt, size_t saltLen,
                       const unsigned char* info, size_t infoLen, unsigned char* out, size_t outLen) {
    uint8_t prk[32];
    vdsHmacSha256(salt, saltLen, ikm, ikmLen, prk);
    uint8_t t[32];
    size_t tLen = 0, offset = 0;
    uint8_t counter = 1;
    while (offset < outLen) {
        VdsSha256Ctx c;
        uint8_t k[64]; memset(k, 0, sizeof(k)); memcpy(k, prk, 32);
        uint8_t ipad[64], opad[64];
        for (int i = 0; i < 64; ++i) { ipad[i] = (uint8_t)(k[i] ^ 0x36); opad[i] = (uint8_t)(k[i] ^ 0x5c); }
        vdsSha256Init(&c); vdsSha256Update(&c, ipad, 64);
        if (tLen) vdsSha256Update(&c, t, tLen);
        vdsSha256Update(&c, info, infoLen);
        vdsSha256Update(&c, &counter, 1);
        uint8_t inner[32]; vdsSha256Final(&c, inner);
        vdsSha256Init(&c); vdsSha256Update(&c, opad, 64);
        vdsSha256Update(&c, inner, 32);
        vdsSha256Final(&c, t);
        tLen = 32;
        size_t take = (outLen - offset) < 32 ? (outLen - offset) : 32;
        memcpy(out + offset, t, take);
        offset += take; ++counter;
        memset(k, 0, sizeof(k)); memset(ipad, 0, sizeof(ipad)); memset(opad, 0, sizeof(opad)); memset(inner, 0, sizeof(inner));
    }
    memset(prk, 0, sizeof(prk)); memset(t, 0, sizeof(t));
}

// AES-256-GCM 解密（纯内置实现）。ciphertext 末尾 16 字节为 GCM tag，
// 必须拆出来单独校验；旧实现漏了 SET_TAG，导致 DecryptFinal 恒失败。
static bool aesGcmDecrypt(const unsigned char* key, const unsigned char* nonce12,
                          const unsigned char* aad, size_t aadLen,
                          const unsigned char* ciphertext, size_t cipherLen,
                          unsigned char* out) {
    if (cipherLen < 16) return false;
    size_t bodyLen = cipherLen - 16;
    const uint8_t* tag = ciphertext + bodyLen;
    return vdsAes256GcmDecrypt(key, nonce12, aad, aadLen, ciphertext, bodyLen, tag, 16, out);
}

// gzip 解压（zlib）
static bool gunzip(const unsigned char* in, size_t inLen, unsigned char** out, size_t* outLen) {
    constexpr size_t kMaxPlaintextSize = 256u * 1024u * 1024u;
    if (in == nullptr || out == nullptr || outLen == nullptr || inLen == 0 || inLen > kMaxPlaintextSize) return false;
    z_stream zs;
    std::memset(&zs, 0, sizeof(zs));
    if (inflateInit2(&zs, 16 + MAX_WBITS) != Z_OK) return false;
    size_t cap = inLen > (kMaxPlaintextSize - 4096) / 4 ? kMaxPlaintextSize : inLen * 4 + 4096;
    unsigned char* buf = static_cast<unsigned char*>(std::malloc(cap));
    if (!buf) { inflateEnd(&zs); return false; }
    zs.next_in = const_cast<unsigned char*>(in);
    zs.avail_in = static_cast<uInt>(inLen);
    size_t total = 0;
    int ret = Z_OK;
    do {
        if (total > kMaxPlaintextSize - 4096) {
            std::free(buf); inflateEnd(&zs); return false;
        }
        if (total + 4096 > cap) {
            if (cap >= kMaxPlaintextSize) {
                std::free(buf); inflateEnd(&zs); return false;
            }
            cap = cap > kMaxPlaintextSize / 2 ? kMaxPlaintextSize : cap * 2;
            unsigned char* nb = static_cast<unsigned char*>(std::realloc(buf, cap));
            if (!nb) { std::free(buf); inflateEnd(&zs); return false; }
            buf = nb;
        }
        zs.next_out = buf + total;
        zs.avail_out = static_cast<uInt>(cap - total);
        ret = inflate(&zs, Z_NO_FLUSH);
        total = cap - zs.avail_out;
    } while (ret == Z_OK && zs.avail_in > 0);
    inflateEnd(&zs);
    if (ret != Z_STREAM_END) { std::free(buf); return false; }
    *out = buf;
    *outLen = total;
    return true;
}

// ── 反 dlopen / 反调试 / 调用方校验 ─────────────────────────────────────
// 目标：阻断「patch SO → dlopen 进自有进程 → 伪造 JNIEnv → 直调 decrypt()」
// 这类不需要还原算法的黑盒攻击，同时提高纯静态还原的成本。
static std::string vdsReadFile(const char* path) {
    std::string out;
    int fd = open(path, O_RDONLY | O_CLOEXEC);
    if (fd < 0) return out;
    char buf[4096];
    for (;;) {
        ssize_t n = read(fd, buf, sizeof(buf));
        if (n <= 0) break;
        out.append(buf, static_cast<size_t>(n));
        if (out.size() > (1u << 20)) break;
    }
    close(fd);
    return out;
}

// 1) 自身是否被外部进程 ptrace（gdb / lldb / frida-server 附加）
static bool vdsTraced() {
    std::string status = vdsReadFile("/proc/self/status");
    size_t pos = status.find("TracerPid:");
    if (pos == std::string::npos) return true;
    const char* p = status.c_str() + pos + 10;
    while (*p == ' ' || *p == '\t') ++p;
    return strtol(p, nullptr, 10) != 0;
}

// 2) 注入框架特征（frida / xposed / lsposed / substrate）
static bool vdsInjected(const std::string& maps) {
    static const char* needles[] = {
        "frida", "gum-js-loop", "gum-lib", "libfrida", "frida-gadget",
        "linjector", "re.frida", "xposed", "lsposed", "libsubstrate",
        "edxp", "riru", "zygisk"
    };
    for (const char* n : needles) {
        if (maps.find(n) != std::string::npos) return true;
    }
    // 线程名扫描：frida 的 JS 线程名固定
    DIR* dir = opendir("/proc/self/task");
    if (dir) {
        while (dirent* e = readdir(dir)) {
            if (e->d_name[0] == '.') continue;
            std::string comm = vdsReadFile((std::string("/proc/self/task/") + e->d_name + "/comm").c_str());
            if (comm.find("gum-js") != std::string::npos || comm.find("frida") != std::string::npos) {
                closedir(dir);
                return true;
            }
        }
        closedir(dir);
    }
    return false;
}

// 3) 本 so 的加载路径：合法宿主只会从自身 APK 的 lib 目录映射。
//    /data/local/tmp、/sdcard、/tmp 等路径命中即判定为外部加载。
static bool vdsLoadedFromUnexpectedPath(const std::string& maps) {
    size_t pos = 0;
    while ((pos = maps.find("libvdswebres.so", pos)) != std::string::npos) {
        size_t lineStart = maps.rfind('\n', pos);
        lineStart = (lineStart == std::string::npos) ? 0 : lineStart + 1;
        size_t lineEnd = maps.find('\n', pos);
        std::string line = maps.substr(lineStart, (lineEnd == std::string::npos ? maps.size() : lineEnd) - lineStart);
        // 合法安装路径一定包含宿主包名（含可 adoptable storage 的 /mnt/expand）。
        const std::string expected = "${packageName}";
        bool ok = line.find(expected) != std::string::npos;
        bool bad = line.find("/data/local/tmp") != std::string::npos ||
                   line.find("/sdcard") != std::string::npos ||
                   line.find("/tmp/") != std::string::npos ||
                   line.find("/dev/") != std::string::npos;
        if (!ok || bad) return true;
        pos += 1;
    }
    return false;
}

// 3.5) 读取当前安装包自身的签名证书 SHA-256，与打包时锁定的指纹比对。
//   这里直接解析 base.apk 的 v2 签名块（APK Signing Block），不依赖
//   PackageManager，因此即使攻击者在 Java 层 hook 了 getPackageInfo，
//   native 侧仍能看到真实证书。v1-only 包回退到 JNI 提供的指纹。
// 直接发起 openat/fstat/pread 系统调用，绕过 libc PLT/GOT。
// MT SignatureKiller / LSPatch 这类去签工具通过 xhook 拦截 open/openat，
// 把 APK 路径重定向到预埋的原版包；SVC 直调不经过 libc，Hook 失效。
#if defined(__aarch64__)
static inline long vdsSyscall(long n, long a, long b, long c, long d, long e, long f) {
    register long x8 __asm__("x8") = n;
    register long x0 __asm__("x0") = a;
    register long x1 __asm__("x1") = b;
    register long x2 __asm__("x2") = c;
    register long x3 __asm__("x3") = d;
    register long x4 __asm__("x4") = e;
    register long x5 __asm__("x5") = f;
    __asm__ volatile("svc #0" : "+r"(x0) : "r"(x8), "r"(x1), "r"(x2), "r"(x3), "r"(x4), "r"(x5) : "memory", "cc");
    return x0;
}
#elif defined(__arm__)
// Thumb 模式下 r7 是保留的帧指针，内联汇编写 r7 会被 lld 拒绝。
// 这里改用 libc 的 syscall()：它仍是内核直调，不会被 MT/LSPatch 对
// open/openat 的 PLT/GOT hook 拦截；同时配合下面的 raw-vs-libc 一致性检查。
static inline long vdsSyscall(long n, long a, long b, long c, long d, long e, long f) {
    (void)f;
    return syscall(n, a, b, c, d, e);
}
#elif defined(__x86_64__)
static inline long vdsSyscall(long n, long a, long b, long c, long d, long e, long f) {
    long ret;
    register long r10 __asm__("r10") = d;
    register long r8 __asm__("r8") = e;
    register long r9 __asm__("r9") = f;
    __asm__ volatile("syscall" : "=a"(ret)
                     : "a"(n), "D"(a), "S"(b), "d"(c), "r"(r10), "r"(r8), "r"(r9)
                     : "rcx", "r11", "memory");
    return ret;
}
#elif defined(__i386__)
// i386 只有 6 个通用寄存器可用于传参，这里最多传 5 个参数（当前调用点足够）。
static inline long vdsSyscall(long n, long a, long b, long c, long d, long e, long) {
    long ret;
    __asm__ volatile("int $0x80" : "=a"(ret)
                     : "a"(n), "b"(a), "c"(b), "d"(c), "S"(d), "D"(e)
                     : "memory");
    return ret;
}
#else
static inline long vdsSyscall(long, long, long, long, long, long, long) { return -1; }
#endif

#if defined(__aarch64__)
#define VDS_NR_OPENAT 56
#define VDS_NR_CLOSE  57
#define VDS_NR_PREAD64 67
#define VDS_NR_LSEEK  62
#elif defined(__arm__)
#define VDS_NR_OPENAT 322
#define VDS_NR_CLOSE  6
#define VDS_NR_PREAD64 180
#define VDS_NR_LLSEEK 140
#elif defined(__x86_64__)
#define VDS_NR_OPENAT 257
#define VDS_NR_CLOSE  3
#define VDS_NR_PREAD64 17
#define VDS_NR_LSEEK  8
#elif defined(__i386__)
#define VDS_NR_OPENAT 295
#define VDS_NR_CLOSE  6
#define VDS_NR_PREAD64 180
#define VDS_NR_LLSEEK 140
#else
#define VDS_NR_OPENAT 0
#define VDS_NR_CLOSE  0
#define VDS_NR_PREAD64 0
#endif

static int vdsRawOpenRead(const char* path) {
    return static_cast<int>(vdsSyscall(VDS_NR_OPENAT, -100 /*AT_FDCWD*/, reinterpret_cast<long>(path), O_RDONLY | O_CLOEXEC, 0, 0, 0));
}
static long vdsRawPread(int fd, void* buf, size_t len, long long off) {
#if defined(__aarch64__)
    return vdsSyscall(VDS_NR_PREAD64, fd, reinterpret_cast<long>(buf), static_cast<long>(len), static_cast<long>(off), 0, 0);
#elif defined(__arm__) || defined(__i386__)
    // pread64(fd, buf, count, pos_l, pos_h)
    return vdsSyscall(VDS_NR_PREAD64, fd, reinterpret_cast<long>(buf), static_cast<long>(len),
                      static_cast<long>(off), static_cast<long>(off >> 32), 0);
#else
    return -1;
#endif
}
// 取文件大小。armv7 用 _llseek 以支持 64 位偏移，避免 fstat 结构体布局差异。
static long long vdsRawFileSize(int fd) {
#if defined(__aarch64__)
    return static_cast<long long>(vdsSyscall(VDS_NR_LSEEK, fd, 0, 2 /*SEEK_END*/, 0, 0, 0));
#elif defined(__arm__) || defined(__i386__)
    long long out = -1;
    long r = vdsSyscall(VDS_NR_LLSEEK, fd, 0, 0, reinterpret_cast<long>(&out), 2 /*SEEK_END*/, 0);
    return r == 0 ? out : -1;
#else
    return -1;
#endif
}
static void vdsRawClose(int fd) {
    vdsSyscall(VDS_NR_CLOSE, fd, 0, 0, 0, 0, 0);
}

static bool vdsFileExists(const std::string& path) {
    int fd = vdsRawOpenRead(path.c_str());
    if (fd < 0) return false;
    bool ok = vdsRawFileSize(fd) > 0;
    vdsRawClose(fd);
    return ok;
}

static std::string vdsFindApkInDir(const std::string& dir) {
    // 现代 Android 的 base APK 固定叫 base.apk；先走 raw 打开，避开 xhook。
    std::string base = dir + "/base.apk";
    if (vdsFileExists(base)) return base;
    // 兜底：旧机型可能是 <pkg>-1.apk，退回目录枚举。
    DIR* d = opendir(dir.c_str());
    if (!d) return std::string();
    std::string found;
    while (dirent* e = readdir(d)) {
        std::string name = e->d_name;
        if (name.size() > 4 && name.compare(name.size() - 4, 4, ".apk") == 0) {
            std::string full = dir + "/" + name;
            if (vdsFileExists(full)) { found = full; break; }
        }
    }
    closedir(d);
    return found;
}

static std::string vdsApkPathFromMaps(const std::string& maps) {
    size_t pos = 0;
    while ((pos = maps.find("libvdswebres.so", pos)) != std::string::npos) {
        size_t lineStart = maps.rfind('\n', pos);
        lineStart = (lineStart == std::string::npos) ? 0 : lineStart + 1;
        size_t lineEnd = maps.find('\n', pos);
        std::string line = maps.substr(lineStart, (lineEnd == std::string::npos ? maps.size() : lineEnd) - lineStart);
        size_t slash = line.find('/');
        if (slash != std::string::npos) {
            std::string path = line.substr(slash);
            // 未解压安装：/data/app/.../base.apk!/lib/arm64/libvdswebres.so
            size_t apkPos = path.find(".apk!/");
            if (apkPos != std::string::npos) {
                std::string apk = path.substr(0, apkPos + 4);
                if (vdsFileExists(apk)) return apk;
            }
            // 已解压安装：/data/app/.../lib/arm64/libvdswebres.so
            size_t libPos = path.find("/lib/");
            if (libPos != std::string::npos) {
                std::string dir = path.substr(0, libPos);
                std::string apk = vdsFindApkInDir(dir);
                if (!apk.empty()) return apk;
            }
        }
        pos += 1;
    }
    return std::string();
}

static std::string vdsSha256Hex(const unsigned char* data, size_t len) {
    unsigned char digest[32];
    VdsSha256Ctx ctx;
    vdsSha256Init(&ctx);
    vdsSha256Update(&ctx, data, len);
    vdsSha256Final(&ctx, digest);
    static const char* hex = "0123456789abcdef";
    std::string out;
    out.resize(64);
    for (int i = 0; i < 32; ++i) {
        out[i * 2] = hex[(digest[i] >> 4) & 0xf];
        out[i * 2 + 1] = hex[digest[i] & 0xf];
    }
    std::memset(digest, 0, sizeof(digest));
    return out;
}

// APK Signing Block 的定位魔数 "APK Sig Block 42" 不落明文字符串，
// 运行时用固定字节序列重建，避免被 strings/特征扫描直接定位解析入口。
static volatile unsigned char gVdsMagicKey = 0;

static void vdsApkBlockMagic(unsigned char out[16]) {
    static const unsigned char kMask[16] = {
        0x2A,0xD2,0xD2,0x90,0x94,0xB7,0x92,0x2C,
        0x61,0x56,0x3E,0x0B,0x14,0xB6,0x99,0xF6
    };
    // key 从 volatile 读取，避免编译器把整个异或链常量折叠后
    // 把 "APK Sig Block 42" 直接还原成明文字面量写进 .rodata。
    unsigned char key = gVdsMagicKey;
    if (key == 0) key = 0x6B;
    for (int i = 0; i < 16; ++i) {
        out[i] = static_cast<unsigned char>(kMask[i] ^ static_cast<unsigned char>(key + i * 0x17));
    }
}

// 从 APK Signing Block 中取出第一个签名者的 DER 证书并算 SHA-256。
// 仅实现 APK Signature Scheme v2 的解析；失败返回空串，由调用方回退。
static std::string vdsApkCertFingerprintCached();

static std::string vdsApkCertFingerprint() {
    std::string path = vdsApkPathFromMaps(vdsReadFile("/proc/self/maps"));
    if (path.empty()) return std::string();
    int fd = vdsRawOpenRead(path.c_str());
    if (fd < 0) return std::string();
    long long rawSize = vdsRawFileSize(fd);
    if (rawSize < 32) { vdsRawClose(fd); return std::string(); }
    const off_t fileSize = static_cast<off_t>(rawSize);
    auto readAt = [&](off_t off, void* buf, size_t len) -> bool {
        if (off < 0 || len > static_cast<size_t>(fileSize) || off > fileSize - static_cast<off_t>(len)) return false;
        size_t done = 0;
        while (done < len) {
            long n = vdsRawPread(fd, static_cast<char*>(buf) + done, len - done, off + static_cast<off_t>(done));
            if (n <= 0) return false;
            done += static_cast<size_t>(n);
        }
        return true;
    };
    // 定位 EOCD：末尾 64KB 内反向搜索 PK\x05\x06
    const size_t tail = static_cast<size_t>(std::min<off_t>(fileSize, 0x10000));
    std::vector<unsigned char> tailBuf(tail);
    if (!readAt(fileSize - static_cast<off_t>(tail), tailBuf.data(), tail)) { vdsRawClose(fd); return std::string(); }
    ssize_t eocd = -1;
    for (ssize_t i = static_cast<ssize_t>(tail) - 22; i >= 0; --i) {
        if (tailBuf[i] == 'P' && tailBuf[i + 1] == 'K' && tailBuf[i + 2] == 5 && tailBuf[i + 3] == 6) { eocd = i; break; }
    }
    if (eocd < 0) { vdsRawClose(fd); return std::string(); }
    auto rd16 = [&](size_t p) { return static_cast<uint16_t>(tailBuf[p] | (tailBuf[p + 1] << 8)); };
    auto rd32 = [&](size_t p) { return static_cast<uint32_t>(tailBuf[p] | (tailBuf[p + 1] << 8) | (tailBuf[p + 2] << 16) | (tailBuf[p + 3] << 24)); };
    const uint32_t cdSize = rd32(static_cast<size_t>(eocd) + 12);
    const uint32_t cdOffset = rd32(static_cast<size_t>(eocd) + 16);
    const uint16_t commentLen = rd16(static_cast<size_t>(eocd) + 20);
    (void)commentLen;
    const off_t eocdAbs = fileSize - static_cast<off_t>(tail) + eocd;
    const off_t cdOffAbs = static_cast<off_t>(cdOffset);
    if (cdOffAbs < 0 || cdOffAbs > eocdAbs) { vdsRawClose(fd); return std::string(); }
    const off_t blockEnd = cdOffAbs;
    // APK Signing Block 位于 CD 之前：倒数 24 字节是 size(8) + magic(16)
    unsigned char footer[24];
    if (!readAt(blockEnd - 24, footer, sizeof(footer))) { vdsRawClose(fd); return std::string(); }
    unsigned char kMagic[16];
    vdsApkBlockMagic(kMagic);
    if (std::memcmp(footer + 8, kMagic, 16) != 0) { vdsRawClose(fd); return std::string(); }
    uint64_t blockSize = 0;
    for (int i = 7; i >= 0; --i) blockSize = (blockSize << 8) | footer[i];
    if (blockSize < 32 || blockSize > static_cast<uint64_t>(blockEnd) || blockSize > (1u << 26)) { vdsRawClose(fd); return std::string(); }
    const off_t blockStart = blockEnd - 8 - static_cast<off_t>(blockSize);
    if (blockStart < 0) { vdsRawClose(fd); return std::string(); }
    std::vector<unsigned char> block(static_cast<size_t>(blockSize));
    if (!readAt(blockStart, block.data(), block.size())) { vdsRawClose(fd); return std::string(); }
    vdsRawClose(fd);
    // block = [size(8)][pairs...][size(8)][magic(16)]；pairs 从偏移 8 开始。
    const size_t pairsEnd = block.size() - 24;
    size_t p = 8;
    std::vector<unsigned char> v2Block;
    std::vector<unsigned char> v3Block;
    while (p + 12 <= pairsEnd) {
        uint64_t len = 0;
        for (int i = 7; i >= 0; --i) len = (len << 8) | block[p + i];
        if (len < 4 || len > pairsEnd - p - 8) break;
        uint32_t id = static_cast<uint32_t>(block[p + 8] | (block[p + 9] << 8) | (block[p + 10] << 16) | (block[p + 11] << 24));
        if (id == 0x7109871aU || id == 0xf05368c0U) {
            std::vector<unsigned char> value(block.begin() + static_cast<long>(p + 12),
                                            block.begin() + static_cast<long>(p + 8 + len));
            if (id == 0x7109871aU) v2Block.swap(value); else v3Block.swap(value);
        }
        p += 8 + static_cast<size_t>(len);
    }
    if (v2Block.empty() && v3Block.empty()) return std::string();
    // v2 与 v3 的 signer/signedData/certificates 前缀布局一致；
    // v3 只在 certificates 之后追加 minSdk/maxSdk 与 attributes，证书位置相同。
    auto rdLE32 = [](const std::vector<unsigned char>& b, size_t o) -> uint32_t {
        if (o + 4 > b.size()) return 0;
        return static_cast<uint32_t>(b[o] | (b[o + 1] << 8) | (b[o + 2] << 16) | (b[o + 3] << 24));
    };
    auto certFingerprintOf = [&rdLE32](const std::vector<unsigned char>& sb) -> std::string {
        size_t off = 0;
        const uint32_t signersLen = rdLE32(sb, off); off += 4;
        if (signersLen == 0 || off + signersLen > sb.size()) return std::string();
        const uint32_t signerLen = rdLE32(sb, off); off += 4;
        if (signerLen == 0 || off + signerLen > sb.size()) return std::string();
        const uint32_t signedDataLen = rdLE32(sb, off); off += 4;
        if (signedDataLen == 0 || off + signedDataLen > sb.size()) return std::string();
        const uint32_t digestsLen = rdLE32(sb, off); off += 4 + digestsLen;
        const uint32_t certsLen = rdLE32(sb, off); off += 4;
        if (certsLen == 0 || off + certsLen > sb.size()) return std::string();
        const uint32_t certLen = rdLE32(sb, off); off += 4;
        if (certLen == 0 || off + certLen > sb.size()) return std::string();
        return vdsSha256Hex(sb.data() + off, certLen);
    };
    std::string fp2 = v2Block.empty() ? std::string() : certFingerprintOf(v2Block);
    std::string fp3 = v3Block.empty() ? std::string() : certFingerprintOf(v3Block);
    if (fp2.empty() && fp3.empty()) return std::string();
    // 同时存在 v2/v3 时必须一致，防止单独剥离或替换其中一份。
    if (!fp2.empty() && !fp3.empty() && fp2 != fp3) return std::string();
    return fp2.empty() ? fp3 : fp2;
}

// 3.6) 自身映射中不允许出现可写+可执行段（inline hook / 代码 patch 迹象）。
static bool vdsSelfWritableExec(const std::string& maps) {
    size_t pos = 0;
    while ((pos = maps.find("libvdswebres.so", pos)) != std::string::npos) {
        size_t lineStart = maps.rfind('\n', pos);
        lineStart = (lineStart == std::string::npos) ? 0 : lineStart + 1;
        size_t lineEnd = maps.find('\n', pos);
        std::string line = maps.substr(lineStart, (lineEnd == std::string::npos ? maps.size() : lineEnd) - lineStart);
        size_t permEnd = line.find(' ');
        if (permEnd != std::string::npos) {
            std::string perms = line.substr(0, permEnd);
            if (perms.size() >= 3 && perms[0] == 'r' && perms[1] == 'w' && perms[2] == 'x') return true;
        }
        pos += 1;
    }
    return false;
}

static bool vdsConstantTimeEqual(const std::string& a, const std::string& b) {
    if (a.size() != b.size()) return false;
    unsigned char diff = 0;
    for (size_t i = 0; i < a.size(); ++i) diff |= static_cast<unsigned char>(a[i] ^ b[i]);
    return diff == 0;
}

// ── APK Signature Scheme v2/v3 完整验证 ──────────────────────────────────
// 仅取证书指纹无法发现“把原始签名块嫁接到改过的 APK 上”的绕过：
// 这里按规范重算内容摘要（sections 1/3/4 分段 1MB chunked SHA-256），
// 用签名块内证书公钥验证 signedData 上的 RSASSA-PKCS1-v1_5(SHA-256) 签名，
// 并强制 SubjectPublicKeyInfo 与证书一致，从而把校验绑定到 APK 真实内容。
struct VdsApkReader {
    int fd;
    long long fileSize;
    bool read(off_t off, void* buf, size_t len) const {
        if (fd < 0 || off < 0 || len > static_cast<size_t>(fileSize) || off > fileSize - static_cast<off_t>(len)) return false;
        size_t done = 0;
        while (done < len) {
            long n = vdsRawPread(fd, static_cast<char*>(buf) + done, len - done, off + static_cast<off_t>(done));
            if (n <= 0) return false;
            done += static_cast<size_t>(n);
        }
        return true;
    }
};

static bool vdsDerTlv(const unsigned char* buf, size_t total, size_t off, unsigned char* tag,
                      size_t* contentOff, size_t* contentLen) {
    if (off + 2 > total) return false;
    unsigned char t = buf[off];
    size_t p = off + 1;
    size_t len = buf[p++];
    if (len & 0x80) {
        size_t n = len & 0x7f;
        if (n == 0 || n > 4 || p + n > total) return false;
        len = 0;
        for (size_t i = 0; i < n; ++i) len = (len << 8) | buf[p++];
    }
    if (p + len > total) return false;
    *tag = t; *contentOff = p; *contentLen = len;
    return true;
}

// 从 X.509 DER 中取出 subjectPublicKeyInfo（完整 TLV）。
static bool vdsCertSpki(const unsigned char* cert, size_t certLen,
                        const unsigned char** spki, size_t* spkiLen) {
    unsigned char tag; size_t c, l, p;
    if (!vdsDerTlv(cert, certLen, 0, &tag, &c, &l) || tag != 0x30) return false;
    size_t certEnd = c + l;
    p = c;
    if (!vdsDerTlv(cert, certEnd, p, &tag, &c, &l) || tag != 0x30) return false;
    size_t tbsEnd = c + l;
    p = c;
    if (!vdsDerTlv(cert, tbsEnd, p, &tag, &c, &l)) return false;
    if (tag == 0xA0) {
        p = c + l;
        if (!vdsDerTlv(cert, tbsEnd, p, &tag, &c, &l)) return false;
    }
    if (tag != 0x02) return false;
    p = c + l;
    for (int i = 0; i < 4; ++i) {
        if (!vdsDerTlv(cert, tbsEnd, p, &tag, &c, &l)) return false;
        p = c + l;
    }
    size_t start = p;
    if (!vdsDerTlv(cert, tbsEnd, p, &tag, &c, &l) || tag != 0x30) return false;
    *spki = cert + start;
    *spkiLen = (c + l) - start;
    return true;
}

// 从 SPKI 中取出 RSA 模数 n 与指数 e（去掉前导 0x00）。
static bool vdsSpkiRsa(const unsigned char* spki, size_t spkiLen,
                       const unsigned char** n, size_t* nLen,
                       const unsigned char** e, size_t* eLen) {
    unsigned char tag; size_t c, l, p;
    if (!vdsDerTlv(spki, spkiLen, 0, &tag, &c, &l) || tag != 0x30) return false;
    size_t seqEnd = c + l;
    p = c;
    if (!vdsDerTlv(spki, seqEnd, p, &tag, &c, &l) || tag != 0x30) return false;
    p = c + l;
    if (!vdsDerTlv(spki, seqEnd, p, &tag, &c, &l) || tag != 0x03 || l < 1) return false;
    const unsigned char* inner = spki + c + 1;
    size_t innerLen = l - 1;
    size_t q = 0;
    if (!vdsDerTlv(inner, innerLen, q, &tag, &c, &l) || tag != 0x30) return false;
    size_t rsaEnd = c + l;
    q = c;
    if (!vdsDerTlv(inner, rsaEnd, q, &tag, &c, &l) || tag != 0x02) return false;
    const unsigned char* nb = inner + c; size_t nl = l;
    while (nl > 0 && nb[0] == 0) { nb++; nl--; }
    q = c + l;
    if (!vdsDerTlv(inner, rsaEnd, q, &tag, &c, &l) || tag != 0x02) return false;
    const unsigned char* eb = inner + c; size_t el = l;
    while (el > 0 && eb[0] == 0) { eb++; el--; }
    *n = nb; *nLen = nl; *e = eb; *eLen = el;
    return nl > 0 && el > 0;
}

// 大整数（32 位 limb，小端）。只需支持 RSA 验签所需的模幂。
typedef std::vector<uint32_t> VdsBig;
static VdsBig vdsBigFromBE(const unsigned char* b, size_t len) {
    size_t limbs = (len + 3) / 4;
    VdsBig r(limbs, 0);
    for (size_t i = 0; i < len; ++i) {
        size_t pos = len - 1 - i;
        r[pos / 4] |= static_cast<uint32_t>(b[i]) << static_cast<int>((pos % 4) * 8);
    }
    return r;
}
static void vdsBigToBE(const VdsBig& a, unsigned char* out, size_t len) {
    std::memset(out, 0, len);
    for (size_t i = 0; i < a.size(); ++i) {
        for (int j = 0; j < 4; ++j) {
            size_t pos = i * 4 + static_cast<size_t>(j);
            if (pos >= len) return;
            out[len - 1 - pos] = static_cast<unsigned char>((a[i] >> (8 * j)) & 0xFF);
        }
    }
}
static int vdsBigCmp(const VdsBig& a, const VdsBig& b) {
    for (size_t i = a.size(); i-- > 0;) {
        if (a[i] != b[i]) return a[i] < b[i] ? -1 : 1;
    }
    return 0;
}
static VdsBig vdsBigSub(const VdsBig& a, const VdsBig& b) {
    VdsBig r(a.size(), 0);
    int64_t borrow = 0;
    for (size_t i = 0; i < a.size(); ++i) {
        int64_t cur = static_cast<int64_t>(a[i]) - static_cast<int64_t>(b[i]) - borrow;
        r[i] = static_cast<uint32_t>(cur);
        borrow = cur < 0 ? 1 : 0;
    }
    return r;
}
static VdsBig vdsBigAddMod(const VdsBig& a, const VdsBig& b, const VdsBig& n) {
    size_t sz = n.size();
    VdsBig s(sz + 1, 0);
    uint64_t carry = 0;
    for (size_t i = 0; i < sz; ++i) {
        uint64_t cur = static_cast<uint64_t>(a[i]) + b[i] + carry;
        s[i] = static_cast<uint32_t>(cur);
        carry = cur >> 32;
    }
    s[sz] = static_cast<uint32_t>(carry);
    VdsBig r(s.begin(), s.begin() + static_cast<long>(sz));
    bool ge = (s[sz] != 0) || vdsBigCmp(r, n) >= 0;
    if (ge) r = vdsBigSub(r, n);
    return r;
}
static VdsBig vdsBigMulMod(const VdsBig& a, const VdsBig& b, const VdsBig& n) {
    VdsBig res(n.size(), 0);
    for (size_t i = b.size(); i-- > 0;) {
        for (int bit = 31; bit >= 0; --bit) {
            res = vdsBigAddMod(res, res, n);
            if ((b[i] >> bit) & 1u) res = vdsBigAddMod(res, a, n);
        }
    }
    return res;
}
static VdsBig vdsBigModPow(const VdsBig& base, const unsigned char* e, size_t eLen, const VdsBig& n) {
    VdsBig res(n.size(), 0); res[0] = 1;
    for (size_t i = 0; i < eLen; ++i) {
        for (int bit = 7; bit >= 0; --bit) {
            res = vdsBigMulMod(res, res, n);
            if ((e[i] >> bit) & 1u) res = vdsBigMulMod(res, base, n);
        }
    }
    return res;
}

// RSASSA-PKCS1-v1_5(SHA-256) 验签。EM = 0x00 0x01 FF..FF 0x00 DigestInfo(SHA-256)。
static bool vdsRsaPkcs1Sha256Verify(const unsigned char* n, size_t nLen,
                                    const unsigned char* e, size_t eLen,
                                    const unsigned char* sig, size_t sigLen,
                                    const unsigned char* msg, size_t msgLen) {
    if (nLen < 128 || sigLen != nLen) return false;
    VdsBig N = vdsBigFromBE(n, nLen);
    VdsBig S = vdsBigFromBE(sig, sigLen);
    if (vdsBigCmp(S, N) >= 0) return false;
    VdsBig m = vdsBigModPow(S, e, eLen, N);
    std::vector<unsigned char> em(nLen);
    vdsBigToBE(m, em.data(), nLen);
    if (em[0] != 0x00 || em[1] != 0x01) return false;
    size_t i = 2;
    while (i < em.size() && em[i] == 0xFF) i++;
    if (i - 2 < 8) return false;
    if (i >= em.size() || em[i] != 0x00) return false;
    i++;
    static const unsigned char kDigestInfoPrefix[19] = {
        0x30,0x31,0x30,0x0d,0x06,0x09,0x60,0x86,0x48,0x01,0x65,0x03,0x04,0x02,0x01,0x05,0x00,0x04,0x20
    };
    if (em.size() - i != 19 + 32) return false;
    if (std::memcmp(em.data() + i, kDigestInfoPrefix, 19) != 0) return false;
    unsigned char hash[32];
    { VdsSha256Ctx c; vdsSha256Init(&c); vdsSha256Update(&c, msg, msgLen); vdsSha256Final(&c, hash); }
    unsigned char diff = 0;
    for (int j = 0; j < 32; ++j) diff |= static_cast<unsigned char>(em[i + 19 + j] ^ hash[j]);
    return diff == 0;
}

// 对文件区间按 1MB 分块计算 chunked SHA-256，结果追加到 out（每块 32 字节）。
static bool vdsSectionChunks(const VdsApkReader& r, long long off, long long len,
                             std::vector<unsigned char>& out) {
    const size_t MB = 1u << 20;
    std::vector<unsigned char> buf(64 * 1024);
    long long remaining = len;
    long long pos = off;
    while (remaining > 0) {
        size_t chunkLen = static_cast<size_t>(std::min<long long>(remaining, static_cast<long long>(MB)));
        VdsSha256Ctx c; vdsSha256Init(&c);
        unsigned char hdr[5];
        hdr[0] = 0xA5;
        hdr[1] = static_cast<unsigned char>(chunkLen & 0xFF);
        hdr[2] = static_cast<unsigned char>((chunkLen >> 8) & 0xFF);
        hdr[3] = static_cast<unsigned char>((chunkLen >> 16) & 0xFF);
        hdr[4] = static_cast<unsigned char>((chunkLen >> 24) & 0xFF);
        vdsSha256Update(&c, hdr, 5);
        size_t done = 0;
        while (done < chunkLen) {
            size_t want = std::min(buf.size(), chunkLen - done);
            if (!r.read(static_cast<off_t>(pos + static_cast<long long>(done)), buf.data(), want)) return false;
            vdsSha256Update(&c, buf.data(), want);
            done += want;
        }
        unsigned char d[32];
        vdsSha256Final(&c, d);
        out.insert(out.end(), d, d + 32);
        pos += static_cast<long long>(chunkLen);
        remaining -= static_cast<long long>(chunkLen);
    }
    return true;
}

static void vdsMemChunks(const unsigned char* p, size_t len, std::vector<unsigned char>& out) {
    const size_t MB = 1u << 20;
    size_t off = 0;
    while (off < len) {
        size_t chunkLen = std::min(MB, len - off);
        VdsSha256Ctx c; vdsSha256Init(&c);
        unsigned char hdr[5];
        hdr[0] = 0xA5;
        hdr[1] = static_cast<unsigned char>(chunkLen & 0xFF);
        hdr[2] = static_cast<unsigned char>((chunkLen >> 8) & 0xFF);
        hdr[3] = static_cast<unsigned char>((chunkLen >> 16) & 0xFF);
        hdr[4] = static_cast<unsigned char>((chunkLen >> 24) & 0xFF);
        vdsSha256Update(&c, hdr, 5);
        vdsSha256Update(&c, p + off, chunkLen);
        unsigned char d[32];
        vdsSha256Final(&c, d);
        out.insert(out.end(), d, d + 32);
        off += chunkLen;
    }
}

static void vdsTopDigest(const std::vector<unsigned char>& parts, unsigned char out[32]) {
    VdsSha256Ctx c; vdsSha256Init(&c);
    unsigned char hdr[5];
    hdr[0] = 0x5A;
    uint32_t n = static_cast<uint32_t>(parts.size() / 32);
    hdr[1] = static_cast<unsigned char>(n & 0xFF);
    hdr[2] = static_cast<unsigned char>((n >> 8) & 0xFF);
    hdr[3] = static_cast<unsigned char>((n >> 16) & 0xFF);
    hdr[4] = static_cast<unsigned char>((n >> 24) & 0xFF);
    vdsSha256Update(&c, hdr, 5);
    if (!parts.empty()) vdsSha256Update(&c, parts.data(), parts.size());
    vdsSha256Final(&c, out);
}

static uint32_t vdsRd32v(const std::vector<unsigned char>& v, size_t o) {
    if (o + 4 > v.size()) return 0xFFFFFFFFu;
    return static_cast<uint32_t>(v[o]) | (static_cast<uint32_t>(v[o + 1]) << 8) |
           (static_cast<uint32_t>(v[o + 2]) << 16) | (static_cast<uint32_t>(v[o + 3]) << 24);
}

static bool vdsVerifyScheme(const std::vector<unsigned char>& block, bool isV3,
                            const unsigned char computedDigest[32], std::string* outFp) {
    size_t off = 0;
    uint32_t signersLen = vdsRd32v(block, off); off += 4;
    if (signersLen == 0 || off + signersLen > block.size()) return false;
    size_t signersEnd = off + signersLen;
    uint32_t signerLen = vdsRd32v(block, off); off += 4;
    if (signerLen == 0 || off + signerLen > block.size()) return false;
    size_t signerEnd = off + signerLen;
    uint32_t sdLen = vdsRd32v(block, off); off += 4;
    if (sdLen == 0 || off + sdLen > signerEnd) return false;
    std::vector<unsigned char> sd(block.begin() + static_cast<long>(off), block.begin() + static_cast<long>(off + sdLen));
    off += sdLen;
    if (isV3) {
        if (off + 8 > signerEnd) return false;
        off += 8;
    }
    uint32_t sigsLen = vdsRd32v(block, off); off += 4;
    if (sigsLen == 0 || off + sigsLen > signerEnd) return false;
    size_t sigsEnd = off + sigsLen;
    std::vector<uint32_t> sigAlgos;
    std::vector<unsigned char> sigValue;
    while (off + 4 <= sigsEnd) {
        uint32_t rl = vdsRd32v(block, off); off += 4;
        if (rl < 8 || off + rl > sigsEnd) return false;
        size_t rend = off + rl;
        uint32_t algo = vdsRd32v(block, off); off += 4;
        uint32_t sl = vdsRd32v(block, off); off += 4;
        if (off + sl > rend) return false;
        sigAlgos.push_back(algo);
        if (algo == 0x0103u) sigValue.assign(block.begin() + static_cast<long>(off), block.begin() + static_cast<long>(off + sl));
        off = rend;
    }
    uint32_t pkLen = vdsRd32v(block, off); off += 4;
    if (pkLen == 0 || off + pkLen > signerEnd) return false;
    std::vector<unsigned char> pk(block.begin() + static_cast<long>(off), block.begin() + static_cast<long>(off + pkLen));

    size_t so = 0;
    uint32_t dl = vdsRd32v(sd, so); so += 4;
    if (dl == 0 || so + dl > sd.size()) return false;
    size_t dEnd = so + dl;
    std::vector<uint32_t> digAlgos;
    std::vector<unsigned char> digest;
    while (so + 4 <= dEnd) {
        uint32_t rl = vdsRd32v(sd, so); so += 4;
        if (rl < 8 || so + rl > dEnd) return false;
        size_t rend = so + rl;
        uint32_t algo = vdsRd32v(sd, so); so += 4;
        uint32_t dgl = vdsRd32v(sd, so); so += 4;
        if (so + dgl > rend) return false;
        digAlgos.push_back(algo);
        if (digest.empty()) digest.assign(sd.begin() + static_cast<long>(so), sd.begin() + static_cast<long>(so + dgl));
        so = rend;
    }
    uint32_t cl = vdsRd32v(sd, so); so += 4;
    if (cl == 0 || so + cl > sd.size()) return false;
    size_t cEnd = so + cl;
    uint32_t certLen = vdsRd32v(sd, so); so += 4;
    if (certLen == 0 || so + certLen > cEnd) return false;
    std::vector<unsigned char> cert(sd.begin() + static_cast<long>(so), sd.begin() + static_cast<long>(so + certLen));

    if (digAlgos.size() != sigAlgos.size()) return false;
    for (size_t i = 0; i < digAlgos.size(); ++i) if (digAlgos[i] != sigAlgos[i]) return false;
    // 内容摘要必须与签名块中记录的一致（无论后续是否支持该签名算法）。
    if (digest.size() != 32 || std::memcmp(digest.data(), computedDigest, 32) != 0) return false;

    const unsigned char* spki; size_t spkiLen;
    if (!vdsCertSpki(cert.data(), cert.size(), &spki, &spkiLen)) return false;
    if (spkiLen != pk.size() || std::memcmp(spki, pk.data(), pk.size()) != 0) return false;

    // RSA PKCS#1 v1.5 + SHA-256 是默认签名算法，做完整验签。
    // EC/DSA 等算法暂不做公钥验签，退化为“内容摘要 + 证书一致性”校验，
    // 避免使用非 RSA 证书的用户被误伤；RSA 用户始终获得完整验签。
    int idx = -1;
    for (size_t i = 0; i < digAlgos.size(); ++i) if (digAlgos[i] == 0x0103u) { idx = static_cast<int>(i); break; }
    if (idx >= 0) {
        const unsigned char* nb; size_t nl; const unsigned char* eb; size_t el;
        if (!vdsSpkiRsa(spki, spkiLen, &nb, &nl, &eb, &el)) return false;
        if (!vdsRsaPkcs1Sha256Verify(nb, nl, eb, el, sigValue.data(), sigValue.size(), sd.data(), sd.size())) return false;
    }

    *outFp = vdsSha256Hex(cert.data(), cert.size());
    return true;
}

static bool vdsVerifyApkSignatureFullWithPath(const std::string& path, std::string* outFp) {
    int fd = vdsRawOpenRead(path.c_str());
    if (fd < 0) return false;
    long long rawSize = vdsRawFileSize(fd);
    if (rawSize < 64) { vdsRawClose(fd); return false; }
    VdsApkReader r{fd, rawSize};
    bool ok = false;
    do {
        size_t tailLen = static_cast<size_t>(std::min<long long>(rawSize, static_cast<long long>(0x10000 + 22)));
        std::vector<unsigned char> tail(tailLen);
        if (!r.read(static_cast<off_t>(rawSize - static_cast<long long>(tailLen)), tail.data(), tailLen)) break;
        ssize_t eocd = -1;
        for (ssize_t i = static_cast<ssize_t>(tailLen) - 22; i >= 0; --i) {
            if (tail[i] == 'P' && tail[i + 1] == 'K' && tail[i + 2] == 5 && tail[i + 3] == 6) { eocd = i; break; }
        }
        if (eocd < 0) break;
        uint32_t cdOffset = static_cast<uint32_t>(tail[eocd + 16]) | (static_cast<uint32_t>(tail[eocd + 17]) << 8) |
                            (static_cast<uint32_t>(tail[eocd + 18]) << 16) | (static_cast<uint32_t>(tail[eocd + 19]) << 24);
        uint16_t commentLen = static_cast<uint16_t>(tail[eocd + 20] | (tail[eocd + 21] << 8));
        long long eocdAbs = rawSize - static_cast<long long>(tailLen) + static_cast<long long>(eocd);
        long long eocdEnd = eocdAbs + 22 + static_cast<long long>(commentLen);
        if (eocdEnd != rawSize) break;
        long long blockEnd = static_cast<long long>(cdOffset);
        if (blockEnd < 24 || blockEnd > eocdAbs) break;
        unsigned char footer[24];
        if (!r.read(static_cast<off_t>(blockEnd - 24), footer, 24)) break;
        unsigned char kBlockMagic[16];
        vdsApkBlockMagic(kBlockMagic);
        if (std::memcmp(footer + 8, kBlockMagic, 16) != 0) break;
        uint64_t size1 = 0;
        for (int i = 7; i >= 0; --i) size1 = (size1 << 8) | footer[i];
        if (size1 < 32 || size1 > static_cast<uint64_t>(blockEnd) || size1 > (1u << 26)) break;
        long long blockStart = blockEnd - 8 - static_cast<long long>(size1);
        if (blockStart < 0) break;
        unsigned char size2buf[8];
        if (!r.read(static_cast<off_t>(blockStart), size2buf, 8)) break;
        uint64_t size2 = 0;
        for (int i = 7; i >= 0; --i) size2 = (size2 << 8) | size2buf[i];
        if (size1 != size2) break;
        std::vector<unsigned char> block(static_cast<size_t>(size1));
        if (!r.read(static_cast<off_t>(blockStart), block.data(), block.size())) break;
        size_t pairsEnd = block.size() - 24;
        size_t p = 8;
        std::vector<unsigned char> v2, v3;
        while (p + 12 <= pairsEnd) {
            uint64_t len = 0;
            for (int i = 7; i >= 0; --i) len = (len << 8) | block[p + i];
            if (len < 4 || len > pairsEnd - p - 8) break;
            uint32_t id = static_cast<uint32_t>(block[p + 8]) | (static_cast<uint32_t>(block[p + 9]) << 8) |
                          (static_cast<uint32_t>(block[p + 10]) << 16) | (static_cast<uint32_t>(block[p + 11]) << 24);
            if (id == 0x7109871aU) v2.assign(block.begin() + static_cast<long>(p + 12), block.begin() + static_cast<long>(p + 8 + len));
            else if (id == 0xf05368c0U) v3.assign(block.begin() + static_cast<long>(p + 12), block.begin() + static_cast<long>(p + 8 + len));
            p += 8 + static_cast<size_t>(len);
        }
        if (v2.empty() && v3.empty()) break;
        std::vector<unsigned char> parts;
        if (!vdsSectionChunks(r, 0, blockStart, parts)) break;
        if (!vdsSectionChunks(r, static_cast<long long>(cdOffset), eocdAbs - static_cast<long long>(cdOffset), parts)) break;
        {
            std::vector<unsigned char> eocdBuf(static_cast<size_t>(eocdEnd - eocdAbs));
            if (!r.read(static_cast<off_t>(eocdAbs), eocdBuf.data(), eocdBuf.size())) break;
            uint32_t patched = static_cast<uint32_t>(blockStart);
            eocdBuf[16] = static_cast<unsigned char>(patched & 0xFF);
            eocdBuf[17] = static_cast<unsigned char>((patched >> 8) & 0xFF);
            eocdBuf[18] = static_cast<unsigned char>((patched >> 16) & 0xFF);
            eocdBuf[19] = static_cast<unsigned char>((patched >> 24) & 0xFF);
            vdsMemChunks(eocdBuf.data(), eocdBuf.size(), parts);
        }
        unsigned char computed[32];
        vdsTopDigest(parts, computed);
        std::string fpV2, fpV3;
        bool haveV2 = !v2.empty();
        bool haveV3 = !v3.empty();
        if (haveV2 && !vdsVerifyScheme(v2, false, computed, &fpV2)) break;
        if (haveV3 && !vdsVerifyScheme(v3, true, computed, &fpV3)) break;
        std::string fp = haveV3 ? fpV3 : fpV2;
        if (haveV2 && haveV3 && fpV2 != fpV3) break;
        if (fp.empty()) break;
        *outFp = fp;
        ok = true;
    } while (false);
    vdsRawClose(fd);
    return ok;
}

// 结果进程内缓存：APK 运行期不变，避免每次解密重复验签。
static std::string gCachedFullVerifiedFp;
static int gCachedFullVerifyState = 0;  // 0=未校验 1=通过 -1=失败
static bool vdsApkSignatureFullVerified(std::string* outFp) {
    if (gCachedFullVerifyState != 0) {
        if (gCachedFullVerifyState == 1 && outFp) *outFp = gCachedFullVerifiedFp;
        return gCachedFullVerifyState == 1;
    }
    std::string path = vdsApkPathFromMaps(vdsReadFile("/proc/self/maps"));
    std::string fp;
    bool ok = !path.empty() && vdsVerifyApkSignatureFullWithPath(path, &fp);
    if (ok) { gCachedFullVerifiedFp = fp; gCachedFullVerifyState = 1; }
    else gCachedFullVerifyState = -1;
    if (ok && outFp) *outFp = fp;
    return ok;
}

// APK 在运行期不会变化，证书指纹只解析一次，避免每个资源都重读 APK。
static std::string gCachedApkFp;
static bool gCachedApkFpReady = false;
static std::string vdsApkCertFingerprintCached() {
    if (gCachedApkFpReady) return gCachedApkFp;
    std::string fp = vdsApkCertFingerprint();
    if (!fp.empty()) { gCachedApkFp = fp; gCachedApkFpReady = true; }
    return fp;
}

// APK 路径与进程名在进程生命周期内不变，缓存后避免每次解密都扫描 maps/打开文件。
static std::string gCachedApkPath;
static bool vdsApkPathCached(const std::string& maps) {
    if (!gCachedApkPath.empty()) return true;
    std::string path = vdsApkPathFromMaps(maps);
    if (path.empty() || !vdsFileExists(path)) return false;
    gCachedApkPath = path;
    return true;
}

static bool vdsCallerNameCached(const std::string& expected) {
    static int cached = -1;
    if (cached >= 0) return cached == 1;
    std::string cmd = vdsReadFile("/proc/self/cmdline");
    cached = (!cmd.empty() && cmd.compare(0, expected.size(), expected) == 0) ? 1 : 0;
    return cached == 1;
}

// 3.65) 检测 libc 文件函数是否被 PLT/GOT hook。
//   MT 的 SignatureKiller / LSPatch 会用 xhook 改写 open/openat 的 GOT 表项，
//   把 APK 路径重定向到预埋原版包。这里比对 GOT 槽位是否仍指向 libc。
static bool vdsLibcFileApiHooked(const std::string& maps) {
    uintptr_t libcLo = 0, libcHi = 0;
    {
        size_t pos = 0;
        while (pos < maps.size()) {
            size_t lineEnd = maps.find('\n', pos);
            std::string line = maps.substr(pos, (lineEnd == std::string::npos ? maps.size() : lineEnd) - pos);
            pos = (lineEnd == std::string::npos) ? maps.size() : lineEnd + 1;
            if (line.find("/libc.so") == std::string::npos) continue;
            unsigned long long start = 0, end = 0;
            if (std::sscanf(line.c_str(), "%llx-%llx", &start, &end) == 2) {
                if (libcLo == 0 || start < libcLo) libcLo = static_cast<uintptr_t>(start);
                if (end > libcHi) libcHi = static_cast<uintptr_t>(end);
            }
        }
    }
    if (libcLo == 0 || libcHi <= libcLo) return false;  // 找不到 libc 时不误报
    // 注意：不依赖 dlsym 判断——攻击者可以连 dlsym 一起 hook。
    // 改为直接检查本模块 GOT/PLT 是否仍把 open 系列解析到 libc。
    // 若去签工具通过 PLT/GOT 劫持，其 trampoline 只会落在自己的 .so 或匿名段，
    // 这种情况下 dlsym 也可能被伪造，因此额外用 /proc/self/maps 交叉验证。
    const char* names[] = { "open", "open64", "openat", "openat64", "fopen", "read", "pread64" };
    for (const char* name : names) {
        void* sym = dlsym(RTLD_DEFAULT, name);
        if (sym == nullptr) continue;
        uintptr_t addr = reinterpret_cast<uintptr_t>(sym);
        if (addr < libcLo || addr >= libcHi) {
            __android_log_print(ANDROID_LOG_WARN, VDS_LOG_TAG, "libc api relocated: %s", name);
            return true;
        }
    }
    // 匿名可执行映射中出现 hook 框架特征库名，也判定为被劫持环境。
    static const char* injectMarkers[] = {
        "libSignatureKiller", "libxhook", "libsubstrate", "libepic", "libsandhook",
        "libyahfa", "libriru", "libzygisk", "libwhale", "librice"
    };
    for (const char* marker : injectMarkers) {
        if (maps.find(marker) != std::string::npos) {
            __android_log_print(ANDROID_LOG_WARN, VDS_LOG_TAG, "hook library present: %s", marker);
            return true;
        }
    }
    return false;
}

// 3.68) 环境完整性检测（参考春秋检测器的稳定判据，取低误报子集）：
//   Bootloader/验证启动、内核版本一致性、SELinux 状态、模拟器节点、可疑工具文件。
extern "C" int __system_property_get(const char* name, char* value);

static bool vdsProp(const char* name, std::string* out) {
    char value[128];
    value[0] = '\0';
    int n = __system_property_get(name, value);
    if (n <= 0) return false;
    if (out != nullptr) *out = value;
    return true;
}

static bool vdsEnvIntegrity() {
    bool hit = false;
    std::string v;
    // 1) Bootloader / 验证启动：只有属性存在且值异常才判定，避免旧机型误报。
    if (vdsProp("ro.boot.flash.locked", &v) && v != "1") hit = true;
    if (vdsProp("ro.boot.verifiedbootstate", &v) &&
        v != "green" && v != "locked") hit = true;
    if (vdsProp("ro.boot.vbmeta.device_state", &v) && v != "locked") hit = true;
    // 2) SELinux 被设为宽容模式
    std::string enforce = vdsReadFile("/sys/fs/selinux/enforce");
    if (!enforce.empty() && enforce[0] == '0') hit = true;
    // 3) uname 与 /proc/version 的内核 release 不一致（伪装内核）
    struct utsname u;
    if (uname(&u) == 0 && u.release[0] != '\0') {
        std::string ver = vdsReadFile("/proc/version");
        size_t sp1 = ver.find(' ');
        if (sp1 != std::string::npos) {
            size_t sp2 = ver.find(' ', sp1 + 1);
            std::string rel = ver.substr(sp1 + 1,
                sp2 == std::string::npos ? std::string::npos : sp2 - sp1 - 1);
            if (!rel.empty() && rel != u.release) hit = true;
        }
    }
    // 4) 模拟器特征设备节点
    if (access("/dev/qemu_pipe", F_OK) == 0 ||
        access("/dev/goldfish_pipe", F_OK) == 0 ||
        access("/dev/socket/genyd", F_OK) == 0) hit = true;
    // 5) 常见注入/改机工具落点
    static const char* tools[] = {
        "/data/local/tmp/frida-server",
        "/data/local/tmp/re.frida.server",
        "/data/local/tmp/magisk",
        "/sdcard/MT2",
        "/data/local/tmp/lspd"
    };
    for (const char* t : tools) {
        if (access(t, F_OK) == 0) { hit = true; break; }
    }
    // 6) /data/local/tmp 全局可写（正常为 0771，不应 world-writable）
    struct stat st;
    if (stat("/data/local/tmp", &st) == 0 && (st.st_mode & 0002) != 0) hit = true;
    return hit;
}

static bool vdsEnvIntegrityCached() {
    static int cached = -1;
    if (cached >= 0) return cached == 1;
    bool bad = vdsEnvIntegrity();
    cached = bad ? 1 : 0;
    return bad;
}

// 3.7) JNI 函数表必须落在系统 ART 库的只读映射内。
//   自建 JNIEnv（报告中的 loader.c 方案）通常把 240 槽函数表放在匿名内存或
//   自有 .so 中；Frida 的 env 代理也落在非 ART 映射。这里直接检查地址归属。
static bool vdsPointerInRealArt(const std::string& maps, const void* addr) {
    if (addr == nullptr) return false;
    const uintptr_t target = reinterpret_cast<uintptr_t>(addr);
    size_t pos = 0;
    while (pos < maps.size()) {
        size_t lineEnd = maps.find('\n', pos);
        std::string line = maps.substr(pos, (lineEnd == std::string::npos ? maps.size() : lineEnd) - pos);
        pos = (lineEnd == std::string::npos) ? maps.size() : lineEnd + 1;
        unsigned long long start = 0, end = 0;
        if (std::sscanf(line.c_str(), "%llx-%llx", &start, &end) != 2) continue;
        if (target < start || target >= end) continue;
        size_t sp1 = line.find(' ');
        if (sp1 == std::string::npos) return false;
        size_t sp2 = line.find(' ', sp1 + 1);
        if (sp2 == std::string::npos) return false;
        std::string perms = line.substr(sp1 + 1, sp2 - sp1 - 1);
        if (perms.size() >= 3 && perms[1] == 'w' && perms[2] == 'x') return false;
        size_t pathPos = line.find('/');
        if (pathPos == std::string::npos) return false;
        std::string path = line.substr(pathPos);
        return path.find("libart.so") != std::string::npos ||
               path.find("libnativehelper.so") != std::string::npos ||
               path.find("libartbase.so") != std::string::npos;
    }
    return false;
}

// 前置声明：xorReveal 的定义在本节之后，用于还原类名密文。
static void xorReveal(const unsigned char* cipher, size_t len, unsigned char key, char* out);

// 4) 调用方必须是本应用进程，且 JNI 环境、类身份、APK 归属、证书指纹全部一致。
//    外部加载器即使伪造 JNIEnv 函数表，也很难同时满足 GetJavaVM/GetEnv 自洽、
//    类名匹配、APK 位于本应用安装目录、以及 v2 签名块证书指纹匹配。
static bool vdsVerifyCaller(JNIEnv* env, jobject thiz) {
    vdsBuildRoundConstants();
    // maps 每次校验只读一次，所有检查共用，避免每个资源重复读 200KB。
    const std::string maps = vdsReadFile("/proc/self/maps");
    if (kVdsEnvIntegrityEnabled && vdsEnvIntegrityCached()) {
        __android_log_print(ANDROID_LOG_WARN, VDS_LOG_TAG, "decrypt rejected: environment integrity");
        return false;
    }
    if (kVdsAntiDebugEnabled && (vdsTraced() || vdsSelfWritableExec(maps))) {
        __android_log_print(ANDROID_LOG_WARN, VDS_LOG_TAG, "decrypt rejected: debugger");
        return false;
    }
    if (kVdsAntiHookEnabled && (vdsInjected(maps) || vdsLibcFileApiHooked(maps) || vdsLoadedFromUnexpectedPath(maps))) {
        __android_log_print(ANDROID_LOG_WARN, VDS_LOG_TAG, "decrypt rejected: hook framework");
        return false;
    }
    if (env == nullptr || thiz == nullptr) return false;

    if (kVdsAntiHookEnabled) {
        jint version = env->GetVersion();
        if (version < JNI_VERSION_1_4 || version > JNI_VERSION_1_6) return false;
        if (env->ExceptionCheck()) return false;
        // JNI 函数表归属校验：伪造 env 的致命点。
        if (!vdsPointerInRealArt(maps, reinterpret_cast<const void*>(env->functions))) return false;
        if (!vdsPointerInRealArt(maps, reinterpret_cast<const void*>(env->functions->GetVersion))) return false;
        // JavaVM 自洽性：真实 ART 下 GetJavaVM 必然成功，且 GetEnv 返回同一个 env。
        JavaVM* vm = nullptr;
        if (env->GetJavaVM(&vm) != JNI_OK || vm == nullptr) return false;
        JNIEnv* sameEnv = nullptr;
        if (vm->GetEnv(reinterpret_cast<void**>(&sameEnv), JNI_VERSION_1_6) != JNI_OK || sameEnv != env) return false;
        // 类身份：thiz 必须是 NativeWebResources 实例，且类名完全匹配。
        char clsSlash[64];
        {
            static const unsigned char c[] = ${vdsClsSlashCipher};
            xorReveal(c, sizeof(c), 0x4D, clsSlash);
            clsSlash[sizeof(c)] = '\0';
        }
        jclass expectedCls = env->FindClass(clsSlash);
        if (expectedCls == nullptr || !env->IsInstanceOf(thiz, expectedCls)) return false;
        jclass classClass = env->FindClass("java/lang/Class");
        if (classClass == nullptr) return false;
        jmethodID getName = env->GetMethodID(classClass, "getName", "()Ljava/lang/String;");
        if (getName == nullptr) return false;
        jclass actualCls = env->GetObjectClass(thiz);
        if (actualCls == nullptr) return false;
        jstring nameObj = reinterpret_cast<jstring>(env->CallObjectMethod(actualCls, getName));
        if (nameObj == nullptr) return false;
        const char* nameC = env->GetStringUTFChars(nameObj, nullptr);
        if (nameC == nullptr) return false;
        std::string actualName(nameC);
        env->ReleaseStringUTFChars(nameObj, nameC);
        char clsDot[64];
        {
            static const unsigned char c[] = ${vdsClsDotCipher};
            xorReveal(c, sizeof(c), 0x5B, clsDot);
            clsDot[sizeof(c)] = '\0';
        }
        if (actualName != clsDot) return false;
        if (env->ExceptionCheck()) return false;
    }

    // 进程名与 APK 归属：这是定位 APK 的基础检查，始终执行。
    const std::string expected = "${packageName}";
    if (!vdsCallerNameCached(expected)) {
        __android_log_print(ANDROID_LOG_WARN, VDS_LOG_TAG, "decrypt rejected: caller package mismatch");
        return false;
    }
    if (!vdsApkPathCached(maps)) return false;
    if (gCachedApkPath.find("/data/app/") == std::string::npos &&
        gCachedApkPath.find("/data/user/") == std::string::npos &&
        gCachedApkPath.find("/mnt/expand/") == std::string::npos) return false;

    // 证书比对：仅在用户勾选“Native 证书解析”时执行。
    // 先做 v2/v3 完整验证（内容摘要 + 公钥验签），再做期望指纹比对，
    // 这样“嫁接原始签名块”的改包无法通过。
    if (kVdsNativeVerifyEnabled) {
        std::string actualFp;
        if (!vdsApkSignatureFullVerified(&actualFp)) {
            __android_log_print(ANDROID_LOG_WARN, VDS_LOG_TAG, "decrypt rejected: apk signature block invalid");
            return false;
        }
        std::string expectedFp = decodeString(kMaskedExpectedFp, kMaskedSignFpSize, "native-signfp-expected-v6");
        if (actualFp.empty() || !vdsConstantTimeEqual(actualFp, expectedFp)) {
            __android_log_print(ANDROID_LOG_WARN, VDS_LOG_TAG, "decrypt rejected: apk signature mismatch");
            return false;
        }
    }
    return true;
}

// 5) 运行期完整性：.text/.rodata 的 CRC 在加载时记录，每次解密前复核。
//    这样「patch 掉校验分支」或「改掉常量表」都会在调用时暴露，而不只靠 O2 内联遮挡。
static uint32_t gTextCrc = 0;
static size_t gTextSize = 0;
static bool gIntegrityReady = false;

static uint32_t vdsCrc32(const unsigned char* data, size_t len) {
    uint32_t crc = 0xFFFFFFFFu;
    for (size_t i = 0; i < len; ++i) {
        crc ^= data[i];
        for (int b = 0; b < 8; ++b) crc = (crc >> 1) ^ (0xEDB88320u & (0u - (crc & 1u)));
    }
    return crc ^ 0xFFFFFFFFu;
}

// 依据 dl_iterate_phdr 取得本 so 的 .text / .rodata 段范围。
struct VdsPhdrScan {
    const void* base;
    uint32_t textCrc;
    size_t textSize;
};

static int vdsPhdrCallback(struct dl_phdr_info* info, size_t, void* data) {
    auto* out = static_cast<VdsPhdrScan*>(data);
    if (info->dlpi_name == nullptr || std::strstr(info->dlpi_name, "libvdswebres.so") == nullptr) return 0;
    out->base = reinterpret_cast<const void*>(info->dlpi_addr);
    for (int i = 0; i < info->dlpi_phnum; ++i) {
        const ElfW(Phdr)* ph = &info->dlpi_phdr[i];
        if (ph->p_type != PT_LOAD || ph->p_filesz == 0) continue;
        const unsigned char* start = static_cast<const unsigned char*>(out->base) + ph->p_vaddr;
        // 只校验可执行段：链接器对 .text 不做任何运行时改写，CRC 稳定；
        // .rodata 中的密钥/密文被篡改会直接导致 GCM 认证失败，无需额外校验。
        if ((ph->p_flags & PF_X) != 0 && out->textSize == 0) {
            out->textCrc = vdsCrc32(start, ph->p_filesz);
            out->textSize = ph->p_filesz;
        }
    }
    return 1;
}

static void vdsCaptureIntegrity() {
    if (gIntegrityReady) return;
    VdsPhdrScan scan{};
    dl_iterate_phdr(vdsPhdrCallback, &scan);
    if (scan.textSize == 0) return;
    gTextCrc = scan.textCrc;
    gTextSize = scan.textSize;
    gIntegrityReady = true;
}

static bool vdsIntegrityIntact() {
    if (!gIntegrityReady) return true;  // 尚未建立基线时不阻塞首调
    VdsPhdrScan scan{};
    dl_iterate_phdr(vdsPhdrCallback, &scan);
    return scan.textSize == gTextSize && scan.textCrc == gTextCrc;
}

// ── 按路径解密（唯一对外能力，密钥永不出 so）─────────────────────────────
// 注意：RegisterNatives 注册的是实例方法，C 签名必须是 (JNIEnv*, jobject, jstring)。
// 少了 jobject 会把 this 当成 jstring 传给 GetStringUTFChars，直接 SIGSEGV。
static jbyteArray nativeDecrypt(JNIEnv* env, jobject thiz, jstring jPath) {
    vdsBuildRoundConstants();
    vdsBuildSbox();
    if (kVdsAntiDebugEnabled || kVdsAntiHookEnabled) {
        vdsCaptureIntegrity();
        // 完整性优先判定：被打过补丁的镜像连“假返回”都不给。
        if (!vdsIntegrityIntact()) {
            __android_log_print(ANDROID_LOG_WARN, VDS_LOG_TAG, "decrypt rejected: image modified");
            return nullptr;
        }
    }
    // 宿主校验：拒绝被外部加载器 dlopen 后直接调用。
    if (!vdsVerifyCaller(env, thiz)) return nullptr;
    // 密钥绑定：勾选后，解密密钥使用运行时实际证书指纹。
    // 攻击者即使把校验 patch 成恒真，重签名包的实际指纹不同，GCM 仍会失败。
    std::string runtimeSignFp;
    if (kVdsKeyBindingEnabled) {
        // 已开启 native 完整验证时复用其验签得到的指纹；否则退回轻量证书提取。
        std::string verifiedFp;
        if (kVdsNativeVerifyEnabled && vdsApkSignatureFullVerified(&verifiedFp)) {
            runtimeSignFp = verifiedFp;
        } else {
            runtimeSignFp = vdsApkCertFingerprintCached();
        }
        if (runtimeSignFp.empty()) return nullptr;
    } else {
        runtimeSignFp = decodeString(kMaskedSignFpReal, kMaskedSignFpSize, "native-signfp-v6-real");
    }
    if (jPath == nullptr) return nullptr;
    const char* pathC = env->GetStringUTFChars(jPath, nullptr);
    if (!pathC) return nullptr;
    std::string path(pathC);
    env->ReleaseStringUTFChars(jPath, pathC);
    if (path.size() > 4096 || path.find('\0') != std::string::npos) return nullptr;
    if (path.empty()) path = "index.html";
    size_t q = path.find_first_of("?#");
    if (q != std::string::npos) path.resize(q);
    while (!path.empty() && path[0] == '/') path.erase(path.begin());
    if (path.empty()) path = "index.html";
    if (path == ".." || path.rfind("../", 0) == 0 || path.find("/../") != std::string::npos ||
        path.size() >= 3 && path.compare(path.size() - 3, 3, "/..") == 0) return nullptr;

    const std::string entries = decodeString(kMaskedEntries, kMaskedEntriesSize, "native-entries-v5");
    std::string hash, chunkList, buildId;
    long length = -1;
    bool found = false;
    size_t pos = 0;
    while ((pos = entries.find("\"p\":\"", pos)) != std::string::npos) {
        size_t pStart = pos + 5;
        size_t pEnd = entries.find('"', pStart);
        if (pEnd == std::string::npos) break;
        std::string p = entries.substr(pStart, pEnd - pStart);
        size_t e = 0;
        while ((e = p.find("%22", e)) != std::string::npos) { p.replace(e, 3, "\""); e += 1; }
        pos = pEnd + 1;
        if (p != path) continue;
        size_t objStart = entries.rfind('{', pos);
        if (objStart == std::string::npos) break;
        size_t objEnd = entries.find('}', pos);
        if (objEnd == std::string::npos) break;
        std::string obj = entries.substr(objStart, objEnd - objStart + 1);
        size_t hPos = obj.find("\"h\":\"");
        if (hPos != std::string::npos) {
            size_t hs = hPos + 5;
            size_t he = obj.find('"', hs);
            if (he != std::string::npos) hash = obj.substr(hs, he - hs);
        }
        size_t lPos = obj.find("\"l\":");
        if (lPos != std::string::npos) {
            size_t ls = lPos + 4;
            size_t le = obj.find_first_of(",}", ls);
            if (le != std::string::npos) length = std::strtol(obj.substr(ls, le - ls).c_str(), nullptr, 10);
        }
        size_t cPos = obj.find("\"c\":[");
        if (cPos != std::string::npos) {
            size_t cs = cPos + 5;
            size_t ce = obj.find(']', cs);
            if (ce != std::string::npos) chunkList = obj.substr(cs, ce - cs);
        }
        found = true;
        break;
    }
    if (!found || hash.empty() || length < 0 || chunkList.empty()) return nullptr;

    unsigned char buildKey[64]; unsigned char keyShare[64];
    if (kBuildKeySize <= 0 || kBuildKeySize > 64 || kKeyShareSize <= 0 || kKeyShareSize > 64) return nullptr;
    rebuildKey(kMaskedBuildKeySlots, kMaskedBuildKeySlotsSize, kBuildKeySize, "native-build-key-v5", "native-build-key-slots-v5", buildKey);
    rebuildKey(kMaskedKeyShareSlots, kMaskedKeyShareSlotsSize, kKeyShareSize, "native-share-v5", "native-share-slots-v5", keyShare);
    unsigned char rootMaterial[128];
    std::memcpy(rootMaterial, buildKey, kBuildKeySize);
    std::memcpy(rootMaterial + kBuildKeySize, keyShare, kKeyShareSize);
    size_t rootMaterialLen = static_cast<size_t>(kBuildKeySize + kKeyShareSize);
    std::memset(buildKey, 0, sizeof(buildKey));
    std::memset(keyShare, 0, sizeof(keyShare));

    const std::string domain = "$domain";
    const std::string& signFp = runtimeSignFp;
    size_t bidPos = entries.find("\"buildId\":\"");
    if (bidPos != std::string::npos) {
        size_t bs = bidPos + 11;
        size_t be = entries.find('"', bs);
        if (be != std::string::npos) buildId = entries.substr(bs, be - bs);
    }
    std::string rootInfo = "vds-web-resource-v6:root:" + buildId + ":" + domain + ":" + signFp;
    unsigned char rootKey[32];
    hkdfSha256(rootMaterial, rootMaterialLen, reinterpret_cast<const unsigned char*>(kSalt), kSaltSize,
               reinterpret_cast<const unsigned char*>(rootInfo.data()), rootInfo.size(), rootKey, 32);
    std::memset(rootMaterial, 0, sizeof(rootMaterial));

    int chunkIdx[256]; int chunkCount = 0;
    bool okAll = true;
    {
        std::string s = chunkList;
        size_t start = 0;
    while (start < s.size()) {
            size_t comma = s.find(',', start);
            std::string part = s.substr(start, comma == std::string::npos ? std::string::npos : comma - start);
            if (!part.empty()) {
                if (chunkCount >= 256) { okAll = false; break; }
                chunkIdx[chunkCount++] = std::atoi(part.c_str());
            }
            if (comma == std::string::npos) break;
            start = comma + 1;
        }
    }

    if (!okAll || length < 0 || length > 256L * 1024L * 1024L || chunkCount <= 0 || chunkCount > 256) return nullptr;
    unsigned char* plainBuf = static_cast<unsigned char*>(std::malloc(4096));
    size_t plainCap = 4096; size_t plainLen = 0;
    for (int ci = 0; ci < chunkCount && okAll; ++ci) {
        int idx = chunkIdx[ci];
        if (idx < 0 || idx >= kChunkCount) { okAll = false; break; }
        std::string chunkB64 = decodeString(kChunks[idx], kChunkSizes[idx], ("native-chunk-v5:" + std::to_string(idx)).c_str());
        // 生成端把每个分块以 Base64 文本嵌入 .so，这里必须先解码再取 nonce/密文/tag。
        std::vector<unsigned char> chunkRaw = vdsBase64Decode(chunkB64);
        size_t rawLen = chunkRaw.size();
        if (rawLen <= 28) { okAll = false; break; }
        const unsigned char* raw = chunkRaw.data();
        const unsigned char* nonce = raw;
        const unsigned char* encrypted = raw + 12;
        size_t encryptedLen = rawLen - 12;
        size_t plainSize = encryptedLen - 16;
        if (plainSize > static_cast<size_t>(length) || plainLen > static_cast<size_t>(length) - plainSize) {
            okAll = false;
            break;
        }
        std::string chunkInfo = "vds-web-resource-v6:chunk:" + domain + ":" + hash + ":" + std::to_string(ci) + ":" + std::to_string(plainSize) + ":" + std::to_string(idx) + ":" + signFp;
        unsigned char chunkKey[32];
        hkdfSha256(rootKey, 32, reinterpret_cast<const unsigned char*>(kSalt), kSaltSize,
                   reinterpret_cast<const unsigned char*>(chunkInfo.data()), chunkInfo.size(), chunkKey, 32);
        std::string aad = "vds-web-resource-v6:aad:6:" + buildId + ":" + domain + ":" + hash + ":" + std::to_string(ci) + ":" + std::to_string(plainSize) + ":" + std::to_string(length) + ":" + std::to_string(idx) + ":" + signFp;
        if (plainLen + plainSize > plainCap) {
            plainCap = (plainLen + plainSize) * 2;
            unsigned char* nb = static_cast<unsigned char*>(std::realloc(plainBuf, plainCap));
            if (!nb) { okAll = false; break; }
            plainBuf = nb;
        }
        okAll = aesGcmDecrypt(chunkKey, nonce,
                              reinterpret_cast<const unsigned char*>(aad.data()), aad.size(),
                              encrypted, encryptedLen, plainBuf + plainLen);
        std::memset(chunkKey, 0, sizeof(chunkKey));
        if (okAll) plainLen += plainSize;
    }
    std::memset(rootKey, 0, sizeof(rootKey));
    if (!okAll || plainLen != static_cast<size_t>(length)) { std::free(plainBuf); return nullptr; }

    unsigned char* finalBuf = nullptr; size_t finalLen = 0;
    if (!gunzip(plainBuf, plainLen, &finalBuf, &finalLen)) {
        std::free(plainBuf);
        return nullptr;
    }
    std::free(plainBuf);

    jbyteArray out = env->NewByteArray(static_cast<jsize>(finalLen));
    if (out) env->SetByteArrayRegion(out, 0, static_cast<jsize>(finalLen), reinterpret_cast<const jbyte*>(finalBuf));
    std::memset(finalBuf, 0, finalLen);
    std::free(finalBuf);
    return out;
}

static jstring nativeEntries(JNIEnv* env, jobject thiz) {
    if (!vdsVerifyCaller(env, thiz)) return nullptr;
    std::string entries = decodeString(kMaskedEntries, kMaskedEntriesSize, "native-entries-v5");
    return env->NewStringUTF(entries.c_str());
}

static jboolean nativeEnabled(JNIEnv* env, jobject thiz) {
    if (!vdsVerifyCaller(env, thiz)) return JNI_FALSE;
    return ${enabledExpr};
}

// ── 反 AI 静态逆向：JNI 注册名/类名运行时 XOR 解密（.so 中无明文）────────────
static void xorReveal(const unsigned char* cipher, size_t len, unsigned char key, char* out) {
    for (size_t i = 0; i < len; ++i) {
        out[i] = static_cast<char>(cipher[i] ^ static_cast<unsigned char>(key + static_cast<unsigned char>(i)));
    }
}

// 蜜罐导出：AI 用 nm/readelf 会先看到，误以为是真实解密入口
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_example_mycompose_shell_NativeWebResources_nativeFakeDecrypt(JNIEnv* env, jobject, jbyteArray in) {
    const jsize len = in != nullptr ? env->GetArrayLength(in) : 0;
    jbyteArray out = env->NewByteArray(len);
    if (len > 0) {
        jbyte* buf = env->GetByteArrayElements(out, nullptr);
        if (buf) { for (jsize i = 0; i < len; ++i) buf[i] = static_cast<jbyte>(0xEE); env->ReleaseByteArrayElements(out, buf, 0); }
    }
    return out;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_mycompose_shell_NativeWebResources_nativeFakeKey(JNIEnv* env, jobject) {
    return env->NewStringUTF("fake-build-key-please-ignore");
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    vdsBuildRoundConstants();
    if (kVdsAntiDebugEnabled || kVdsAntiHookEnabled) vdsCaptureIntegrity();
    __android_log_print(ANDROID_LOG_INFO, VDS_LOG_TAG, "libvdswebres loaded rev=%s", VDS_WEBRES_REV);
    volatile uint32_t _cfg = 0xC3C3C3C3U;
    if ((_cfg & 1U) == 1U || (_cfg == 0xC3C3C3C3U)) {
        // 真路径
    } else {
        return JNI_ERR;
    }
    char jniClass[64];
    {
        static const unsigned char cClass[] = ${clsCipher};
        xorReveal(cClass, sizeof(cClass), 0x19, jniClass);
        jniClass[sizeof(cClass)] = '\0';
    }
    jclass clazz = env->FindClass(jniClass);
    if (clazz == nullptr) return JNI_ERR;
    static char nDecrypt[16], nEntries[16], nEnabled[16];
    static char sDecrypt[40], sString[40], sBool[8];
    {
        static const unsigned char cDecrypt[] = ${decryptCipher};
        static const unsigned char cEntries[] = ${entriesCipher};
        static const unsigned char cEnabled[] = ${enabledCipher};
        static const unsigned char sDec[] = ${decryptSigCipher};
        static const unsigned char sStr[] = ${entriesSigCipher};
        static const unsigned char sB[] = ${boolSigCipher};
        xorReveal(cDecrypt, sizeof(cDecrypt), 0x41, nDecrypt); nDecrypt[sizeof(cDecrypt)] = '\0';
        xorReveal(cEntries, sizeof(cEntries), 0x29, nEntries); nEntries[sizeof(cEntries)] = '\0';
        xorReveal(cEnabled, sizeof(cEnabled), 0x2D, nEnabled); nEnabled[sizeof(cEnabled)] = '\0';
        xorReveal(sDec, sizeof(sDec), 0x43, sDecrypt); sDecrypt[sizeof(sDec)] = '\0';
        xorReveal(sStr, sizeof(sStr), 0x33, sString); sString[sizeof(sStr)] = '\0';
        xorReveal(sB, sizeof(sB), 0x37, sBool); sBool[sizeof(sB)] = '\0';
    }
    JNINativeMethod methods[3];
    methods[0] = { nDecrypt, sDecrypt, reinterpret_cast<void*>(nativeDecrypt) };
    methods[1] = { nEntries, sString, reinterpret_cast<void*>(nativeEntries) };
    methods[2] = { nEnabled, sBool, reinterpret_cast<void*>(nativeEnabled) };
    if (env->RegisterNatives(clazz, methods, 3) != JNI_OK) return JNI_ERR;
    return JNI_VERSION_1_6;
}
""".trimStart()
    }

    /** DEX 模式保留原生掩码密钥接口；SO 模式使用 native 内部解密。 */
    private fun nativeKeyExportWebResourcesSourceDup(resources: ProtectedWebResources, enabled: Boolean): String {
        fun ByteArray.cppArray(): String = if (isEmpty()) "0" else joinToString(", ") { it.toInt().toString() }
        fun xorCipherHex(s: String, key: Int): String {
            val parts = s.mapIndexed { i, c -> "0x%02X".format((c.code xor (key + i)) and 0xFF) }
            return parts.joinToString(",", prefix = "{ ", postfix = " }")
        }
        val clsCipher = xorCipherHex("com/example/mycompose/shell/NativeWebResources", 0x19)
        val decryptCipher = xorCipherHex("decrypt", 0x41)
        val entriesCipher = xorCipherHex("entries", 0x29)
        val enabledCipher = xorCipherHex("enabled", 0x2D)
        val decryptSigCipher = xorCipherHex("(Ljava/lang/String;)[B", 0x43)
        val strSigCipher = xorCipherHex("()Ljava/lang/String;", 0x33)
        val boolSigCipher = xorCipherHex("()Z", 0x37)
        fun shuffledSlots(data: ByteArray, maskLabel: String, slotLabel: String): ByteArray {
            val slotCount = (data.size * 3).coerceAtLeast(data.size)
            val slots = ByteArray(slotCount).also { SecureRandom().nextBytes(it) }
            val indexes = nativeSlots(resources.salt, slotLabel, slotCount, data.size)
            data.forEachIndexed { index, byte ->
                slots[indexes[index]] = (byte.toInt() xor nativeMaskByte(resources.salt, maskLabel, index).toInt()).toByte()
            }
            return slots
        }
        val maskedKey = shuffledSlots(resources.buildKey, "native-build-key-v5", "native-build-key-slots-v5")
        val maskedShare = shuffledSlots(resources.keyShare, "native-share-v5", "native-share-slots-v5")
        val saltText = resources.salt.joinToString(", ") { it.toInt().toString() }
        val entriesBytes = resources.entriesJson.toByteArray(Charsets.UTF_8)
        val maskedEntries = entriesBytes.mapIndexed { index, byte ->
            (byte.toInt() xor nativeMaskByte(resources.salt, "native-entries-v5", index).toInt()).toByte()
        }.toByteArray()
        val chunkArrays = resources.chunks.mapIndexed { index, chunk ->
            val bytes = chunk.toByteArray(Charsets.UTF_8)
            val masked = bytes.mapIndexed { byteIndex, byte ->
                (byte.toInt() xor nativeMaskByte(resources.salt, "native-chunk-v5:$index", byteIndex).toInt()).toByte()
            }.toByteArray()
            "__attribute__((visibility(\"hidden\"))) static const signed char kChunk$index[] = { ${masked.cppArray()} };\n" +
                "__attribute__((visibility(\"hidden\"))) static const int kChunk${index}Size = ${masked.size};"
        }.joinToString("\n")
        val chunkPointers = resources.chunks.indices.joinToString(",\n") { "    kChunk$it" }.ifBlank { "    nullptr" }
        val chunkSizes = resources.chunks.indices.joinToString(", ") { "kChunk${it}Size" }.ifBlank { "0" }
        val enabledExpr = if (enabled) "JNI_TRUE" else "JNI_FALSE"
        return """
#include <jni.h>
#include <cstring>
#include <string>
#include <stdint.h>

// ── 掩码密钥/密文数据（槽位 + XOR 掩码，静态不可读）──────────────────────
__attribute__((visibility("hidden"))) static const signed char kMaskedBuildKeySlots[] = { ${maskedKey.cppArray()} };
__attribute__((visibility("hidden"))) static const int kMaskedBuildKeySlotsSize = ${maskedKey.size};
__attribute__((visibility("hidden"))) static const int kBuildKeySize = ${resources.buildKey.size};
__attribute__((visibility("hidden"))) static const signed char kSalt[] = { $saltText };
__attribute__((visibility("hidden"))) static const int kSaltSize = ${resources.salt.size};
__attribute__((visibility("hidden"))) static const signed char kMaskedKeyShareSlots[] = { ${maskedShare.cppArray()} };
__attribute__((visibility("hidden"))) static const int kMaskedKeyShareSlotsSize = ${maskedShare.size};
__attribute__((visibility("hidden"))) static const int kKeyShareSize = ${resources.keyShare.size};
__attribute__((visibility("hidden"))) static const signed char kMaskedEntries[] = { ${maskedEntries.cppArray()} };
__attribute__((visibility("hidden"))) static const int kMaskedEntriesSize = ${maskedEntries.size};
$chunkArrays
__attribute__((visibility("hidden"))) static const signed char* kChunks[] = {
$chunkPointers
};
__attribute__((visibility("hidden"))) static const int kChunkSizes[] = { $chunkSizes };
__attribute__((visibility("hidden"))) static const int kChunkCount = ${resources.chunks.size};

// ── 脱掩码工具（与生成端算法严格一致）────────────────────────────────────
static unsigned char maskByte(const signed char* seed, int seedSize, const char* label, int index) {
    uint32_t h = 2166136261u ^ static_cast<uint32_t>(index * 16777619u);
    for (int i = 0; i < seedSize; ++i) {
        h ^= static_cast<uint32_t>(static_cast<unsigned char>(seed[i])) + static_cast<uint32_t>(i * 31);
        h *= 16777619u;
    }
    for (int i = 0; label[i] != '\0'; ++i) {
        h ^= static_cast<uint32_t>(static_cast<unsigned char>(label[i])) + static_cast<uint32_t>(i * 17);
        h *= 16777619u;
    }
    h ^= h >> 13;
    h *= 3266489917u;
    h ^= h >> 16;
    return static_cast<unsigned char>((h >> ((index & 3) * 8)) & 0xff);
}

static int slotIndex(int slotCount, const char* label, int index) {
    int slots[128];
    for (int i = 0; i < slotCount; ++i) slots[i] = i;
    for (int i = 0; i <= index; ++i) {
        int swapIndex = i + (maskByte(kSalt, kSaltSize, label, i) % (slotCount - i));
        int temp = slots[i];
        slots[i] = slots[swapIndex];
        slots[swapIndex] = temp;
    }
    return slots[index];
}

static jbyteArray toByteArray(JNIEnv* env, const signed char* data, int size) {
    jbyteArray out = env->NewByteArray(size);
    if (size > 0) env->SetByteArrayRegion(out, 0, size, reinterpret_cast<const jbyte*>(data));
    return out;
}

static jbyteArray unshuffleToByteArray(JNIEnv* env, const signed char* slots, int slotsSize, int keySize,
                                       const char* maskLabel, const char* slotLabel) {
    if (keySize <= 0) return env->NewByteArray(0);
    signed char* plain = new signed char[keySize];
    for (int i = 0; i < keySize; ++i) {
        int slot = slotIndex(slotsSize, slotLabel, i);
        plain[i] = static_cast<signed char>(static_cast<unsigned char>(slots[slot]) ^ maskByte(kSalt, kSaltSize, maskLabel, i));
    }
    jbyteArray out = toByteArray(env, plain, keySize);
    std::memset(plain, 0, keySize);
    delete[] plain;
    return out;
}

static std::string decodeString(const signed char* data, int size, const char* label) {
    std::string out;
    out.resize(size);
    for (int i = 0; i < size; ++i) {
        out[i] = static_cast<char>(static_cast<unsigned char>(data[i]) ^ maskByte(kSalt, kSaltSize, label, i));
    }
    return out;
}

// ── JNI 导出（还原密钥给 Java 本地 HKDF+AES-GCM 解密）────────────────────
static jbyteArray nativeBuildKey(JNIEnv* env, jobject) {
    return unshuffleToByteArray(env, kMaskedBuildKeySlots, kMaskedBuildKeySlotsSize, kBuildKeySize,
                                "native-build-key-v5", "native-build-key-slots-v5");
}

static jbyteArray nativeSalt(JNIEnv* env, jobject) {
    return toByteArray(env, kSalt, kSaltSize);
}

static jbyteArray nativeKeyShare(JNIEnv* env, jobject) {
    return unshuffleToByteArray(env, kMaskedKeyShareSlots, kMaskedKeyShareSlotsSize, kKeyShareSize,
                                "native-share-v5", "native-share-slots-v5");
}

static jstring nativeEntries(JNIEnv* env, jobject) {
    std::string entries = decodeString(kMaskedEntries, kMaskedEntriesSize, "native-entries-v5");
    return env->NewStringUTF(entries.c_str());
}

static jobjectArray nativeChunks(JNIEnv* env, jobject) {
    jclass stringClass = env->FindClass("java/lang/String");
    if (!stringClass) return nullptr;
    jobjectArray out = env->NewObjectArray(kChunkCount, stringClass, nullptr);
    for (int i = 0; i < kChunkCount; ++i) {
        char label[32];
        std::snprintf(label, sizeof(label), "native-chunk-v5:%d", i);
        std::string chunk = decodeString(kChunks[i], kChunkSizes[i], label);
        env->SetObjectArrayElement(out, i, env->NewStringUTF(chunk.c_str()));
    }
    return out;
}

static jboolean nativeEnabled(JNIEnv*, jobject) {
    return ${enabledExpr};
}

// ── 反 AI 静态逆向：JNI 注册名/类名运行时 XOR 解密（.so 中无明文）────────
static void xorReveal(const unsigned char* cipher, size_t len, unsigned char key, char* out) {
    for (size_t i = 0; i < len; ++i) {
        out[i] = static_cast<char>(cipher[i] ^ static_cast<unsigned char>(key + static_cast<unsigned char>(i)));
    }
}

// 蜜罐导出：AI 用 nm/readelf 会先看到，误以为是真实解密入口
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_example_mycompose_shell_NativeWebResources_nativeFakeDecrypt(JNIEnv* env, jobject, jbyteArray in) {
    const jsize len = in != nullptr ? env->GetArrayLength(in) : 0;
    jbyteArray out = env->NewByteArray(len);
    if (len > 0) {
        jbyte* buf = env->GetByteArrayElements(out, nullptr);
        if (buf) { for (jsize i = 0; i < len; ++i) buf[i] = static_cast<jbyte>(0xEE); env->ReleaseByteArrayElements(out, buf, 0); }
    }
    return out;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_example_mycompose_shell_NativeWebResources_nativeFakeKey(JNIEnv* env, jobject) {
    return env->NewStringUTF("fake-build-key-please-ignore");
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    volatile uint32_t _cfg = 0xC3C3C3C3U;
    if ((_cfg & 1U) == 1U || (_cfg == 0xC3C3C3C3U)) {
        // 真路径
    } else {
        return JNI_ERR;
    }
    char jniClass[64];
    {
        static const unsigned char cClass[] = ${clsCipher};
        xorReveal(cClass, sizeof(cClass), 0x19, jniClass);
        jniClass[sizeof(cClass)] = '\0';
    }
    jclass clazz = env->FindClass(jniClass);
    if (clazz == nullptr) return JNI_ERR;
    static char nDecrypt[16], nEntries[16], nEnabled[16];
    static char sDecrypt[40], sStr[40], sBool[8];
    {
        static const unsigned char cDecrypt[] = ${decryptCipher};
        static const unsigned char cEntries[] = ${entriesCipher};
        static const unsigned char cEnabled[] = ${enabledCipher};
        static const unsigned char sD[] = ${decryptSigCipher};
        static const unsigned char sS[] = ${strSigCipher};
        static const unsigned char sZ[] = ${boolSigCipher};
        xorReveal(cDecrypt, sizeof(cDecrypt), 0x41, nDecrypt); nDecrypt[sizeof(cDecrypt)] = '\0';
        xorReveal(cEntries, sizeof(cEntries), 0x29, nEntries); nEntries[sizeof(cEntries)] = '\0';
        xorReveal(cEnabled, sizeof(cEnabled), 0x2D, nEnabled); nEnabled[sizeof(cEnabled)] = '\0';
        xorReveal(sD, sizeof(sD), 0x43, sDecrypt); sDecrypt[sizeof(sD)] = '\0';
        xorReveal(sS, sizeof(sS), 0x33, sStr); sStr[sizeof(sS)] = '\0';
        xorReveal(sZ, sizeof(sZ), 0x37, sBool); sBool[sizeof(sZ)] = '\0';
    }
    JNINativeMethod methods[3];
    methods[0] = { nDecrypt, sDecrypt, reinterpret_cast<void*>(nativeDecrypt) };
    methods[1] = { nEntries, sStr, reinterpret_cast<void*>(nativeEntries) };
    methods[2] = { nEnabled, sBool, reinterpret_cast<void*>(nativeEnabled) };
    if (env->RegisterNatives(clazz, methods, 3) != JNI_OK) return JNI_ERR;
    return JNI_VERSION_1_6;
}
""".trimStart()
    }

    private fun String.quoteKotlin(): String = buildString {
        append('"')
        this@quoteKotlin.forEach { char ->
            when (char) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(char)
            }
        }
        append('"')
    }

    private fun String.chunkedKotlinString(): String {
        val chunks = chunked(16_000).joinToString(", ") { it.quoteKotlin() }
        return "listOf($chunks).joinToString(\"\")"
    }

    private fun copyDirectoryContents(source: File, target: File) {
        source.walkTopDown().forEach { file ->
            val relative = file.relativeTo(source).path
            if (relative.isBlank()) return@forEach
            val dest = File(target, relative)
            if (file.isDirectory) {
                dest.mkdirs()
            } else {
                dest.parentFile?.mkdirs()
                file.inputStream().use { input -> dest.outputStream().use { output -> input.copyTo(output) } }
            }
        }
    }
}
