package com.zfsn.visiodroidstudio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import com.zfsn.visiodroidstudio.node.NodePackagingLayout
import com.zfsn.visiodroidstudio.nativebridge.NativePackagingLayout
import com.zfsn.visiodroidstudio.ui.editor.database.MariaDbRuntimeInstallCoordinator
import com.zfsn.visiodroidstudio.ui.editor.database.DatabaseSessionCoordinator
import com.zfsn.visiodroidstudio.ui.editor.database.ProjectDatabaseConfig
import com.zfsn.visiodroidstudio.ui.editor.database.ProjectDatabaseManager
import com.zfsn.visiodroidstudio.utils.Logger
import com.zfsn.visiodroidstudio.node.NodeRuntimeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.KeyStoreException
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Security
import java.security.cert.X509Certificate
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object ApkBuilder {
    private class BuildCancelledException : Exception("用户已中断普通套壳打包")

    /**
     * 构建阶段卡死时的异常。
     *
     * 与普通异常分开，是因为它必须带出「卡在哪一步、卡了多久」，
     * 否则用户只看到构建一直转圈，无法判断是网络、签名还是打包出的问题。
     */
    class BuildStageTimeoutException(
        val stage: String,
        val elapsedMs: Long,
        timeoutMs: Long
    ) : Exception(
        "构建在「$stage」阶段超过 ${timeoutMs / 1000} 秒没有进展（已等待 ${elapsedMs / 1000} 秒）。\n" +
            "常见原因：\n" +
            "  1. 项目资源过大，打包保护（压缩/加密）耗时超出预期；\n" +
            "  2. 外部存储读写卡顿或空间不足；\n" +
            "  3. 壳 APK 或原生库文件损坏，读取时阻塞。\n" +
            "可尝试：关闭「打包保护」后重试、清理设备存储空间，或减小项目体积。"
    )

    /** 单个构建阶段允许的最长无进展时间。 */
    private const val BUILD_STAGE_TIMEOUT_MS = 10 * 60 * 1000L

    /**
     * 阶段看门狗：记录当前阶段与进入时间，[check] 由阶段切换点调用。
     *
     * 构建本身没有对外部进程调用（不启 aapt2/d8 子进程），所以无法用
     * `waitFor(timeout)` 直接卡住某个调用。这里改为按阶段计时：
     * 任一阶段停留超过 [BUILD_STAGE_TIMEOUT_MS] 就判定卡死并抛出带阶段名的错误。
     */
    private class StageWatchdog {
        private var stage: String = "准备"
        private var stageStartedAt: Long = System.currentTimeMillis()

        fun enter(nextStage: String) {
            // 先确认上一阶段没超时，否则把超时误记到新阶段头上。
            check()
            stage = nextStage
            stageStartedAt = System.currentTimeMillis()
        }

        /** 在阶段切换之外的位置也可主动校验，用于长循环内部打点。 */
        fun check() {
            val elapsed = System.currentTimeMillis() - stageStartedAt
            if (elapsed > BUILD_STAGE_TIMEOUT_MS) {
                throw BuildStageTimeoutException(stage, elapsed, BUILD_STAGE_TIMEOUT_MS)
            }
        }

        /** 把看门狗接入原有的取消检查，两件事一起做。 */
        fun checkWith(cancelled: () -> Boolean) {
            if (cancelled()) throw BuildCancelledException()
            check()
        }
    }
    init {
        try {
            Security.insertProviderAt(BouncyCastleProvider(), 1)
        } catch (_: Exception) {
        }
        try {
            if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
                Security.addProvider(BouncyCastleProvider())
            }
        } catch (_: Exception) {
        }
    }

    private const val SHELL_APK_ASSET_NAME = "shell/shell.apk"
    private const val SHELL_PACKAGE_PLACEHOLDER = "com.visiodroid.shell.template"
    private const val SHELL_APPLICATION_CLASS = "com.example.mycompose.shell.ShellApplication"
    private const val SHELL_LABEL_PLACEHOLDER = "_VISIODROID_APP_NAME_"
    private const val PHP_LIB_ZIP_ASSET = "php/lib.zip"
    private const val PHP_INI_ASSET = "php/php.ini"
    private const val PHP_RUNTIME_METADATA_ASSET = "php/runtime.json"
    private const val PHP_LIB_ZIP_OUTPUT = "assets/php/lib.zip"
    private const val PHP_INI_OUTPUT = "assets/php/php.ini"
    private const val PHP_LIBRARY_NAME = "libphp-8.2.8.so"
    // ★ 修复：与壳 APK build.gradle 中 minSdk=26 保持严格一致。
    // 加入 V8（androidx.javascriptengine）后壳已升至 26，
    // apksig.setMinSdkVersion() 必须与 AndroidManifest 里的 minSdkVersion 一致，
    // 否则 Android 包管理器校验签名块时会发现 SDK 声明矛盾，抛出"安装包异常"。
    private const val SHELL_MIN_SDK = 26

    private const val ICON_SIZE = 512
    private const val ICON_FILE_NAME = "app_icon.png"
    private const val SPLASH_FILE_NAME = "splash_image.png"
    private const val ICON_DRAWABLE_DIR = "res/drawable"

    suspend fun build(
        context: Context,
        projectDir: File,
        config: ProjectConfigData,
        outputDir: File,
        signingScheme: ApkSigningScheme = ApkSigningScheme.getRecommended(),
        phpOptions: PhpBuildOptions = PhpBuildOptions(),
        progressCallback: ((String, Int) -> Unit)? = null,
        isCancelled: () -> Boolean = { false }
    ): BuildResult = withContext(Dispatchers.IO) {
        val capabilities = PackagingCapabilities.forProjectType(config.projectType)
        require(capabilities.ordinaryPackaging) { "${config.projectType} 不支持普通套壳打包" }
        val normalizedPackaging = normalizePackagingConfig(
            config.projectType,
            ApkPackagingMode.SHELL,
            config.resourceMode,
            config.enablePackageProtection,
            config.protectionOptions
        )
        val config = config.copy(
            packagingMode = ApkPackagingMode.SHELL,
            resourceMode = normalizedPackaging.resourceMode,
            enablePackageProtection = normalizedPackaging.enablePackageProtection,
            protectionOptions = normalizedPackaging.protectionOptions
        )
        var activeCacheDir: File? = null
        val watchdog = StageWatchdog()
        // 取消与超时一起检查：两者都要能中断构建，但报错必须区分开
        // （用户主动取消 ≠ 构建卡死）。
        fun ensureNotCancelled() = watchdog.checkWith(isCancelled)
        try {
            ensureNotCancelled()
            require(signingScheme.v1) { "V1 签名必须启用，最低组合为 V1 + V2" }
            outputDir.mkdirs()
            Logger.i("==== 开始构建 APK ====")
            Logger.i("签名方案: ${signingScheme.shortName}")

            context.cacheDir.listFiles()?.forEach { f ->
                if (f.isDirectory && f.name.startsWith("apk_build_")) f.deleteRecursively()
            }

            val cacheDir = File(context.cacheDir, "apk_build_${System.currentTimeMillis()}").apply { mkdirs() }
            activeCacheDir = cacheDir

            watchdog.enter("提取壳 APK")
            progressCallback?.invoke("正在提取壳 APK…", 5)
            val shellApk = extractShellApk(context, cacheDir)
            ensureNotCancelled()

            watchdog.enter("解压壳 APK")
            progressCallback?.invoke("正在解压壳 APK…", 15)
            val unpackedDir = File(cacheDir, "unpacked")
            unpackApk(shellApk, unpackedDir)
            cleanupInheritedShellContent(unpackedDir)
            ensureNotCancelled()
            val effectiveNativeAbis = ShellSourceProjectGenerator.resolveEffectiveNativeAbis(context, config, phpOptions)

            watchdog.enter("注入项目资源")
            progressCallback?.invoke("正在注入项目资源…", 30)
            val phpResult = injectWebAssets(context, projectDir, unpackedDir, config, phpOptions)
            if (config.projectType == ProjectType.PHP && phpOptions.includeDatabase) {
                injectDatabaseBootstrap(context, projectDir, unpackedDir, phpOptions, isCancelled)
            } else {
                File(unpackedDir, "assets/database").takeIf(File::exists)?.deleteRecursively()
            }
            if (phpResult.runtimeIncluded) {
                watchdog.enter("注入 PHP 运行库")
                progressCallback?.invoke("正在注入 PHP 运行库…", 32)
                injectPhpRuntime(context, projectDir, unpackedDir, phpOptions, effectiveNativeAbis.single())
            } else if (phpResult.hasPhpFiles) {
                watchdog.enter("跳过 PHP 运行库")
                progressCallback?.invoke("检测到 PHP 文件，已按设置跳过 PHP 运行库…", 32)
                cleanupDisabledPhpRuntime(unpackedDir)
            } else {
                cleanupDisabledPhpRuntime(unpackedDir)
            }
            if (config.projectType == ProjectType.NODEJS && phpOptions.nodeIncludeRuntime) {
                watchdog.enter("注入 Node.js 运行库")
                progressCallback?.invoke("正在注入 Node.js 运行库…", 33)
                injectNodeRuntime(context, unpackedDir, phpOptions)
            } else if (config.projectType == ProjectType.NODEJS) {
                watchdog.enter("跳过 Node.js 运行库")
                progressCallback?.invoke("已按设置跳过 Node.js 运行库…", 33)
                removeNodeOnlyNativeLibraries(unpackedDir)
            } else {
                removeNodeOnlyNativeLibraries(unpackedDir)
            }
            pruneUnusedNativeAbis(unpackedDir, effectiveNativeAbis)
            ensureNotCancelled()

            watchdog.enter("应用打包保护")
            progressCallback?.invoke("正在应用打包保护…", 35)
            val activeProtectionOptions = effectiveProtectionOptions(config.protectionOptions, config.startupPerformanceMode)
            val shellPackageName = shellPackageName(config)
            if (config.enablePackageProtection && activeProtectionOptions.isNotEmpty()) {
                val sourceDirName = safeAssetStoragePath(config.webSourcePath, defaultSourceDirName(config.projectType))
                val webDir = File(unpackedDir, "assets/$sourceDirName")
                val realSigFingerprint = computeSigningCertificateFingerprint(context, projectDir, config)
                // 签名校验开关：关闭时资源密钥绑定构建期随机值，允许重签名包运行。
                val sigVerify = config.nativeSimpleProtectionEnabled ||
                    ProtectionOption.SIGNATURE_VERIFY in activeProtectionOptions
                val sigNative = sigVerify && ProtectionOption.SIGNATURE_NATIVE_VERIFY in activeProtectionOptions
                val sigKeyBinding = sigVerify && ProtectionOption.SIGNATURE_KEY_BINDING in activeProtectionOptions
                val sigAntiHook = ProtectionOption.SIGNATURE_ANTI_HOOK in activeProtectionOptions
                val sigHwBinding = sigVerify && ProtectionOption.SIGNATURE_HW_BINDING in activeProtectionOptions
                val antiDebug = ProtectionOption.ANTI_DEBUG_RUNTIME in activeProtectionOptions
                val envIntegrity = ProtectionOption.ENV_INTEGRITY in activeProtectionOptions
                val bindingFingerprint = if (sigKeyBinding) realSigFingerprint else
                    ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
                        .joinToString("") { "%02x".format(it.toInt() and 0xff) }
                // 预置 shell.apk 若未包含 v4 解码能力，则回退 v3，避免旧壳无法启动
                val configV4Fingerprint = if (shellSupportsConfigV4(unpackedDir) && sigKeyBinding) realSigFingerprint else null
                val buildId = java.util.UUID.randomUUID().toString()

                val protResult = com.zfsn.visiodroidstudio.encryption.ProtectionProcessor.process(
                    webDir = webDir,
                    options = activeProtectionOptions,
                    packageName = shellPackageName,
                    signingFingerprint = bindingFingerprint,
                    buildId = buildId
                )

                // 将最终保护配置写入 vds_config.json（覆盖 injectWebAssets 写的初始版本）
                val vdsConfig = File(webDir, "vds_config.json")
                if (vdsConfig.exists()) {
                        val assetsRoot = File(unpackedDir, "assets")
                        val json = org.json.JSONObject(vdsConfig.readText())
                        val prot = json.optJSONObject("protection") ?: org.json.JSONObject()

                        val rawSaltOrKey = protResult.saltOrKeyBase64 ?: ""
                        prot.put("enabled",        false)
                        prot.put("envelopeVersion", com.zfsn.visiodroidstudio.encryption.ProtectionProcessor.BUNDLED_ENVELOPE_VERSION)
                        prot.put("buildId",        buildId)
                        prot.put("algoId",         0)
                        prot.put("saltOrKey",      "")
                        prot.put("sigWrapped",     false)
                        prot.put("keyDerivation",  false)
                        prot.put("memoryOnly",     ProtectionOption.MEMORY_ONLY in activeProtectionOptions)
                        prot.put("junkInjection",  false)
                        prot.put("encryptedCount", 0)

                        // 静态保护统一由 AES-GCM + HTML/CSS/PHP 预处理完成。
                        prot.put("antiDebug",      false)
                        prot.put("filenameHash",   false)
                        prot.put("resourceMap", org.json.JSONObject())
                        prot.put("configObfuscate",false)

                        // 运行时保护由壳端启动时读取并执行。
                        prot.put("signatureVerify", false)
                        prot.put("signatureNativeVerify", false)
                        prot.put("signatureKeyBinding", false)
                        prot.put("signatureAntiHook", false)
                        prot.put("signatureHwBinding", false)
                        prot.put("antiDebugRuntime", false)
                        prot.put("envIntegrity", false)
                        prot.put("sigFingerprint", if (sigVerify) realSigFingerprint else "0".repeat(64))
                        prot.put("sigBinding", bindingFingerprint)
                        prot.put("rootDetect",      false)
                        prot.put("emulatorDetect",  false)
                        prot.put("hookDetect",      false)
                        prot.put("jsObfuscate",       false)
                        prot.put("integrityCheck",    false)
                        prot.put("screenshotProtect", false)
                        prot.put("vpnProxyDetect",    false)
                        prot.put("cloneAppDetect",    false)

                        json.put("protection", prot)

                        // 更新入口文件（文件名可能已被 filenameHash 混淆）
                        val entryFile = config.entryFileName.takeIf { it.isNotBlank() } ?: "index.html"
                        val resolvedEntryFile = entryFile
                        val resolvedPhpEntryFile = if (phpResult.runtimeIncluded) {
                            when {
                                protResult.fileMapping[entryFile]?.let { File(webDir, it).isFile } == true -> entryFile
                                File(webDir, "$resolvedEntryFile.enc").isFile -> "$resolvedEntryFile.enc"
                                File(webDir, "$entryFile.enc").isFile -> "$entryFile.enc"
                                else -> resolvedEntryFile
                            }
                        } else resolvedEntryFile
                        json.put("entryFile", resolvedEntryFile)
                        json.optJSONObject("php")?.put("entryFile", resolvedPhpEntryFile.removeSuffix(".enc"))
                        json.optJSONObject("php")?.put(
                            "protected",
                            phpResult.runtimeIncluded && (
                                resolvedPhpEntryFile.endsWith(".enc", ignoreCase = true) ||
                                    protResult.fileMapping.containsKey(entryFile)
                            )
                        )

                        json.put("integrityManifest", buildIntegrityManifest(unpackedDir, webDir, required = true))

                        vdsConfig.writeText(json.toString(2))
                        val carrierName = randomConfigAssetName(assetsRoot)
                        com.zfsn.visiodroidstudio.encryption.ProtectionProcessor.applyConfigObfuscate(
                            vdsConfig, shellPackageName, carrierName, configIterations(config.startupPerformanceMode),
                            configV4Fingerprint
                        )
                        vdsConfig.copyTo(File(assetsRoot, carrierName), overwrite = true)
                        check(File(assetsRoot, carrierName).isFile) { "保护配置载体写入失败" }
                }

                // vds_config.json 最终写入后会用 AES-GCM 加密，壳端启动时解密读取。
            } else {
                val sourceDirName = safeAssetStoragePath(config.webSourcePath, defaultSourceDirName(config.projectType))
                val webDir = File(unpackedDir, "assets/$sourceDirName")
                val vdsConfig = File(webDir, "vds_config.json")
                if (vdsConfig.exists()) {
                    val assetsRoot = File(unpackedDir, "assets")
                    val realSigFingerprint = computeSigningCertificateFingerprint(context, projectDir, config)
                    val sigVerify = config.nativeSimpleProtectionEnabled ||
                        ProtectionOption.SIGNATURE_VERIFY in activeProtectionOptions
                    val sigKeyBinding = sigVerify && ProtectionOption.SIGNATURE_KEY_BINDING in activeProtectionOptions
                    val configV4Fingerprint = if (shellSupportsConfigV4(unpackedDir) && sigKeyBinding) realSigFingerprint else null
                    val json = JSONObject(vdsConfig.readText())
                    json.put("integrityManifest", buildIntegrityManifest(unpackedDir, webDir, required = false))
                    vdsConfig.writeText(json.toString(2))
                    val carrierName = randomConfigAssetName(assetsRoot)
                    com.zfsn.visiodroidstudio.encryption.ProtectionProcessor.applyConfigObfuscate(
                        vdsConfig, shellPackageName, carrierName, configIterations(config.startupPerformanceMode),
                        configV4Fingerprint
                    )
                    vdsConfig.copyTo(File(assetsRoot, carrierName), overwrite = true)
                    check(File(assetsRoot, carrierName).isFile) { "配置载体写入失败" }
                }
            }
            ensureNotCancelled()

            watchdog.enter("替换应用图标")
            progressCallback?.invoke("正在替换应用图标…", 42)
            replaceIcons(context, projectDir, unpackedDir, config)
            replaceSplashImage(projectDir, unpackedDir, config)
            ensureNotCancelled()

            watchdog.enter("修改 AndroidManifest")
            progressCallback?.invoke("正在修改 AndroidManifest…", 45)
            patchManifest(unpackedDir, config)
            ensureNotCancelled()

            watchdog.enter("打包 APK")
            progressCallback?.invoke("正在打包 APK…", 55)
            val packedApk = File(cacheDir, "packed.apk")
            repackApk(unpackedDir, packedApk)
            ensureNotCancelled()

            watchdog.enter("ZIP 对齐")
            progressCallback?.invoke("正在进行 ZIP 对齐…", 62)
            val unsignedApk = File(cacheDir, "unsigned.apk")
            ZipAligner.align(context, packedApk, unsignedApk, alignment = 4)
            ensureNotCancelled()

            watchdog.enter("签名 APK")
            progressCallback?.invoke("正在签名 APK…", 75)
            val safeAppName = config.appName.sanitizeFileName()
            val safeVersion = config.versionName ?: "1.0"
            val previousApks = outputDir.listFiles { f ->
                f.isFile && f.name.startsWith("${safeAppName}_v${safeVersion}_") && f.name.endsWith(".apk")
            }.orEmpty()

            val signedApk = File(outputDir, "${safeAppName}_v${safeVersion}_${System.currentTimeMillis()}.apk")
            signApk(context, projectDir, unsignedApk, signedApk, config, signingScheme.v1, signingScheme.presetV2, signingScheme.presetV3)
            ensureNotCancelled()

            watchdog.enter("验证签名")
            progressCallback?.invoke("正在验证签名…", 90)
            val verifyResult = verifyApkSignature(signedApk)
            val nodeRuntimeEnabled = config.projectType == ProjectType.NODEJS && phpOptions.nodeIncludeRuntime
            NodePackagingLayout.verifyApk(signedApk,
                effectiveNativeAbis,
                nodeRuntimeEnabled,
                expectedNativeRoot = File(unpackedDir, "lib")
            )
            NativePackagingLayout.verifyApk(signedApk, effectiveNativeAbis, config.nativeModuleEnabled)
            previousApks.forEach { if (it.delete()) Logger.i("已删除旧版 APK: ${it.name}") }

            watchdog.enter("清理临时文件")
            progressCallback?.invoke("正在清理临时文件…", 95)
            progressCallback?.invoke("打包完成！", 100)

            BuildResult(true, "打包成功！签名：$verifyResult", signedApk)
        } catch (_: BuildCancelledException) {
            BuildResult(false, "已中断当前普通套壳打包。", null)
        } catch (e: ShellApkNotFoundException) {
            Logger.e("构建异常", e)
            BuildResult(
                false,
                "壳 APK 未找到：${e.message}\n请确认 assets/shell/shell.apk 已放入项目。",
                null,
                e.stackTraceToString()
            )
        } catch (e: BuildStageTimeoutException) {
            // 阶段超时的消息本身就是给用户看的可操作建议，
            // 不能走下面的通用分支去拼接类名和堆栈，否则重点被淹没。
            Logger.e("构建阶段超时：${e.stage}（${e.elapsedMs}ms）", e)
            BuildResult(false, e.message ?: "构建超时", null, e.stackTraceToString())
        } catch (e: Exception) {
            val errDetail = buildString {
                append(e.javaClass.simpleName)
                e.message?.let { append(": $it") }
                var cause = e.cause
                while (cause != null) {
                    append("\n  caused by ${cause.javaClass.simpleName}")
                    cause.message?.let { append(": $it") }
                    cause = cause.cause
                }
                append("\n  ")
                append(e.stackTrace.take(5).joinToString("\n  ") { "at $it" })
            }
            Logger.e("构建异常: $errDetail", e)
            BuildResult(false, "打包失败\n$errDetail", null, errDetail + "\n\n" + e.stackTraceToString())
        } finally {
            activeCacheDir?.deleteRecursively()
        }
    }

    private fun extractShellApk(context: Context, cacheDir: File): File {
        val shellFile = File(cacheDir, "shell.apk")
        try {
            context.assets.open(SHELL_APK_ASSET_NAME).use { input ->
                shellFile.outputStream().use { input.copyTo(it) }
            }
            return shellFile
        } catch (e: IOException) {
            Logger.w("assets 中未找到壳 APK，尝试备用路径: ${e.message}")
        }
        val manualShell = File(context.filesDir, "shell/shell.apk")
        if (manualShell.exists()) {
            manualShell.copyTo(shellFile, overwrite = true)
            return shellFile
        }
        throw ShellApkNotFoundException("壳 APK 不存在。请将 shell.apk 放入 assets/shell/shell.apk 或 ${manualShell.absolutePath}")
    }

    private fun unpackApk(apkFile: File, targetDir: File) {
        targetDir.mkdirs()
        java.util.zip.ZipFile(apkFile).use { zip ->
            for (entry in zip.entries()) {
                val outFile = File(targetDir, entry.name)
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    zip.getInputStream(entry).use { input ->
                        outFile.outputStream().use { input.copyTo(it) }
                    }
                }
            }
        }
    }

    private fun cleanupInheritedShellContent(unpackedDir: File) {
        val inheritedBuildDirectories = listOf("build-env", "build-work", "usr", ".gradle", ".kotlin")
        val assetsDir = File(unpackedDir, "assets")
        inheritedBuildDirectories.forEach { name ->
            File(assetsDir, name).takeIf(File::exists)?.deleteRecursively()
        }
    }

    private fun cleanupDisabledPhpRuntime(unpackedDir: File) {
        File(unpackedDir, "assets/$PHP_LIB_ZIP_ASSET").takeIf(File::exists)?.delete()
        File(unpackedDir, "assets/$PHP_INI_ASSET").takeIf(File::exists)?.delete()
        File(unpackedDir, "assets/$PHP_RUNTIME_METADATA_ASSET").takeIf(File::exists)?.delete()
        File(unpackedDir, "lib").takeIf(File::isDirectory)?.walkBottomUp()
            ?.filter { file -> file.isFile && file.name.startsWith("libphp") && file.extension.equals("so", ignoreCase = true) }
            ?.forEach(File::delete)
    }

    private fun pruneUnusedNativeAbis(unpackedDir: File, effectiveNativeAbis: List<String>) {
        val nativeRoot = File(unpackedDir, "lib")
        if (!nativeRoot.isDirectory) return
        val retainedAbis = effectiveNativeAbis.ifEmpty {
            listOf(android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a")
        }.toSet()
        nativeRoot.listFiles().orEmpty()
            .filter { it.isDirectory && it.name !in retainedAbis }
            .forEach(File::deleteRecursively)
        nativeRoot.walkBottomUp()
            .filter { it.isDirectory && it != nativeRoot && it.listFiles().isNullOrEmpty() }
            .forEach(File::delete)
    }

    private fun injectWebAssets(context: Context, projectDir: File, unpackedDir: File, config: ProjectConfigData, phpOptions: PhpBuildOptions): PhpAssetInjectResult {
        val sourceBasePath = safeProjectSourcePath(config.webSourcePath)
        val sourceDirName = safeAssetStoragePath(sourceBasePath, defaultSourceDirName(config.projectType))
        val assetsDir = File(unpackedDir, "assets").apply { mkdirs() }
        cleanupLegacyWebAssets(assetsDir, sourceDirName)
        val targetWebDir = File(unpackedDir, "assets/$sourceDirName")
        if (targetWebDir.exists()) targetWebDir.deleteRecursively()
        targetWebDir.mkdirs()

        val entryFile     = config.entryFileName.takeIf { it.isNotBlank() } ?: "index.html"

        val webSourceDir = if (sourceBasePath.isBlank()) projectDir else File(projectDir, sourceBasePath)
        require(webSourceDir.exists() && webSourceDir.isDirectory) {
            "打包源目录不存在：${webSourceDir.absolutePath}\n" +
            "留空表示使用项目根目录；填写时请使用相对于项目根目录的文件夹名称。"
        }

        val entryFileObj = File(webSourceDir, entryFile)
        require(entryFileObj.exists() && entryFileObj.isFile) {
            "入口文件不存在：${entryFileObj.absolutePath}\n" +
            "请在配置中确认\"入口文件\"填写正确（相对于打包源目录）。"
        }

        webSourceDir.walkTopDown().forEach { file ->
            if (file.isFile) {
                val relativePath = file.relativeTo(webSourceDir).path
                val destFile = File(targetWebDir, relativePath)
                destFile.parentFile?.mkdirs()
                file.copyTo(destFile, overwrite = true)
            }
        }

        val hasPhpFiles = webSourceDir.walkTopDown().any { it.isFile && it.extension.equals("php", ignoreCase = true) }
        val phpEnabled = hasPhpFiles && phpOptions.includeRuntime

        // 写入初始配置（不含加密密钥，保护阶段会覆盖）
        val configText = buildInitialConfigJson(
            projectDir,
            config,
            sourceDirName,
            entryFile,
            phpEnabled,
            phpOptions.port.coerceIn(1024, 65535),
            config.projectType == ProjectType.NODEJS && phpOptions.nodeIncludeRuntime,
            phpOptions.nodePort.coerceIn(1024, 65535),
            phpOptions,
        )
        File(targetWebDir, "vds_config.json").writeText(configText)
        return PhpAssetInjectResult(hasPhpFiles = hasPhpFiles, runtimeIncluded = phpEnabled)
    }

    private fun cleanupLegacyWebAssets(assetsDir: File, sourceDirName: String) {
        if (sourceDirName != "web") {
            File(assetsDir, "web").takeIf { it.exists() }?.deleteRecursively()
        }
        File(assetsDir, "vds_config.json").takeIf { it.exists() }?.delete()
    }

    private fun shellSupportsConfigV4(unpackedDir: File): Boolean {
        val marker = "VDSCFG4".toByteArray(Charsets.US_ASCII)
        return runCatching {
            unpackedDir.walkTopDown()
                .filter { it.isFile && it.name.startsWith("classes") && it.name.endsWith(".dex") }
                .any { dex -> dex.readBytes().indexOfSlice(marker) >= 0 }
        }.getOrDefault(false)
    }

    private fun ByteArray.indexOfSlice(target: ByteArray): Int {
        if (target.isEmpty() || target.size > size) return -1
        outer@ for (i in 0..size - target.size) {
            for (j in target.indices) {
                if (this[i + j] != target[j]) continue@outer
            }
            return i
        }
        return -1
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
        return MessageDigest.getInstance("SHA-256")
            .digest((System.nanoTime().toString() + random.nextLong()).toByteArray())
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            .let { it.take(18) + "." + it.drop(18).take(7) }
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

    private fun shellPackageName(config: ProjectConfigData): String =
        config.packageName?.takeIf { it.isNotBlank() } ?: "com.example.app"

    private fun injectPhpRuntime(
        context: Context,
        projectDir: File,
        unpackedDir: File,
        phpOptions: PhpBuildOptions,
        phpAbi: String,
    ) {
        val runtime = PhpRuntimeRepository.forContext(context).requirePrepared()
        File(unpackedDir, PHP_LIB_ZIP_OUTPUT).also { target ->
            target.parentFile?.mkdirs()
            runtime.copyTo(target, overwrite = true)
        }
        File(unpackedDir, PHP_INI_OUTPUT).also { target ->
            target.parentFile?.mkdirs()
            context.assets.open("php/php.ini").use { input -> target.outputStream().use { input.copyTo(it) } }
        }
        val sourceLib = findPhpRuntimeLibrary(context)
        val targetLib = File(unpackedDir, "lib/$phpAbi/$PHP_LIBRARY_NAME")
        targetLib.parentFile?.mkdirs()
        sourceLib.copyTo(targetLib, overwrite = true)
        targetLib.setExecutable(true, false)
    }

    private suspend fun injectDatabaseBootstrap(
        context: Context,
        projectDir: File,
        unpackedDir: File,
        options: PhpBuildOptions,
        isCancelled: () -> Boolean,
    ) {
        val target = File(unpackedDir, "assets/database/bootstrap.zip")
        target.parentFile?.mkdirs()
        val runtimeArchive = runCatching {
            MariaDbRuntimeInstallCoordinator.requireArchiveForPackaging(context, isCancelled)
        }.getOrElse { error("MariaDB 打包归档准备失败：${it.message ?: "请检查网络与运行时配置"}") }
        runtimeArchive.copyTo(File(target.parentFile, "runtime.zip"), overwrite = true)
        if (options.includeCurrentDatabaseData) {
            val result = DatabaseSessionCoordinator.withStoppedDatabaseSnapshot(context, projectDir, { !isCancelled() }) {
                DatabaseSnapshotBuilder.create(projectDir, target, shouldContinue = { !isCancelled() })
            }
            File(target.parentFile, "manifest.json").writeText(
                JSONObject().apply {
                    put("schema", 1)
                    put("hasCurrentData", true)
                    put("bootstrapSha256", result.sha256)
                    put("bootstrapSize", result.size)
                }.toString(2)
            )
        } else {
            java.util.zip.ZipOutputStream(target.outputStream().buffered()).use { }
            File(target.parentFile, "manifest.json").writeText("{\"schema\":1,\"hasCurrentData\":false}")
        }
    }

    private fun injectNodeRuntime(context: Context, unpackedDir: File, phpOptions: PhpBuildOptions) {
        val target = File(unpackedDir, "assets/node-runtime")
        val selectedAbis = NodeRuntimeManager.normalizePackagingAbis(phpOptions.selectedRuntimeAbis)
        val nativeRoot = File(unpackedDir, "lib")
        NodePackagingLayout.resetRuntimeAssets(target)
        NodePackagingLayout.pruneNativeNodeLibraries(nativeRoot, selectedAbis, runtimeEnabled = true)
        NodeRuntimeManager.requireRuntimeForPackaging(context, selectedAbis)
        NodeRuntimeManager.copyInstalledRuntimesTo(target, context, selectedAbis)
        NodePackagingLayout.removeAssetNativeLibraryCopies(target)
        NodeRuntimeManager.copyStandaloneNativeTripletTo(nativeRoot, context, selectedAbis)
        NodeRuntimeManager.requireStandaloneNativeTriplet(context, selectedAbis)
        NodePackagingLayout.verifyPreparedLayout(target, nativeRoot, selectedAbis)
    }

    private fun removeNodeOnlyNativeLibraries(unpackedDir: File) {
        NodePackagingLayout.cleanDisabledRuntime(
            File(unpackedDir, "assets/node-runtime"),
            File(unpackedDir, "lib")
        )
        Logger.i("已清理关闭状态的 Node assets 与 native 库")
    }

    private fun injectCustomPhpRuntime(context: Context, input: File, unpackedDir: File) {
        when {
            input.isDirectory -> injectCustomPhpRuntimeDirectory(context, input, unpackedDir)
            input.isFile && input.extension.equals("zip", ignoreCase = true) -> injectCustomPhpRuntimeZip(context, input, unpackedDir)
            else -> throw IOException("自定义 PHP runtime 不存在或格式不支持：${input.absolutePath}")
        }
    }

    private fun injectCustomPhpRuntimeDirectory(context: Context, dir: File, unpackedDir: File) {
        val libZip = dir.walkTopDown().firstOrNull { it.isFile && it.name.equals(PHP_LIB_ZIP_ASSET, ignoreCase = true) }
        val libDir = dir.walkTopDown().firstOrNull { it.isDirectory && it.name == "lib" }
        val phpIni = dir.walkTopDown().firstOrNull { it.isFile && it.name.equals(PHP_INI_ASSET, ignoreCase = true) }
        val phpLib = dir.walkTopDown().firstOrNull { it.isFile && it.name.startsWith("libphp") && it.extension.equals("so", ignoreCase = true) }

        val problems = mutableListOf<String>()
        if (phpLib == null) problems += "缺少 libphp*.so"
        if (libZip == null && libDir == null) problems += "缺少 lib.zip 或 lib/ 依赖目录"
        if (phpLib != null && phpLib.length() <= 1024L * 1024L) problems += "${phpLib.name} 文件过小，可能不是有效 PHP runtime"
        if (problems.isNotEmpty()) {
            throw IOException(buildString {
                appendLine("自定义 PHP runtime 校验失败：${dir.absolutePath}")
                problems.forEach { appendLine("- $it") }
                append("支持目录内任意层级的 libphp*.so、lib.zip 或 lib/，php.ini 可省略并使用内置默认值。")
            })
        }

        val targetLibZip = File(unpackedDir, "assets/$PHP_LIB_ZIP_ASSET").also { it.parentFile?.mkdirs() }
        if (libZip != null) libZip.copyTo(targetLibZip, overwrite = true) else zipDirectoryAsLib(libDir!!, targetLibZip)

        val targetIni = File(unpackedDir, "assets/$PHP_INI_ASSET").also { it.parentFile?.mkdirs() }
        if (phpIni != null) phpIni.copyTo(targetIni, overwrite = true) else context.assets.open(PHP_INI_ASSET).use { input -> targetIni.outputStream().use { input.copyTo(it) } }

        val targetLib = File(unpackedDir, "lib/${bestAbiForCustomPhp(phpLib!!, dir)}/$PHP_LIBRARY_NAME")
        targetLib.parentFile?.mkdirs()
        phpLib.copyTo(targetLib, overwrite = true)
        targetLib.setExecutable(true, false)
    }

    private fun injectCustomPhpRuntimeZip(context: Context, zipFile: File, unpackedDir: File) {
        java.util.zip.ZipFile(zipFile).use { zip ->
            val entries = zip.entries().asSequence().filterNot { it.isDirectory }.toList()
            val phpEntry = entries.firstOrNull { it.name.substringAfterLast('/').startsWith("libphp") && it.name.endsWith(".so", ignoreCase = true) }
            val libZipEntry = entries.firstOrNull { it.name.substringAfterLast('/').equals(PHP_LIB_ZIP_ASSET, ignoreCase = true) }
            val libEntries = entries.filter { it.name.contains("/lib/") || it.name.startsWith("lib/") }
                .filter { it.name.endsWith(".so") || it.name.contains(".so.") }
            val phpIniEntry = entries.firstOrNull { it.name.substringAfterLast('/').equals(PHP_INI_ASSET, ignoreCase = true) }

            val problems = mutableListOf<String>()
            if (phpEntry == null) problems += "zip 中缺少 libphp*.so"
            if (libZipEntry == null && libEntries.isEmpty()) problems += "zip 中缺少 lib.zip 或 lib/ 依赖文件"
            if (problems.isNotEmpty()) {
                throw IOException(buildString {
                    appendLine("自定义 PHP runtime zip 校验失败：${zipFile.absolutePath}")
                    problems.forEach { appendLine("- $it") }
                    append("zip 可包含 libphp*.so、lib.zip、php.ini，或包含 lib/ 依赖目录。")
                })
            }

            val targetLibZip = File(unpackedDir, "assets/$PHP_LIB_ZIP_ASSET").also { it.parentFile?.mkdirs() }
            if (libZipEntry != null) {
                zip.getInputStream(libZipEntry).use { input -> targetLibZip.outputStream().use { input.copyTo(it) } }
            } else {
                zipEntriesAsLib(zip, libEntries, targetLibZip)
            }

            val targetIni = File(unpackedDir, "assets/$PHP_INI_ASSET").also { it.parentFile?.mkdirs() }
            if (phpIniEntry != null) {
                zip.getInputStream(phpIniEntry).use { input -> targetIni.outputStream().use { input.copyTo(it) } }
            } else {
                context.assets.open(PHP_INI_ASSET).use { input -> targetIni.outputStream().use { input.copyTo(it) } }
            }

            val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull { abi -> phpEntry!!.name.contains("/$abi/") }
                ?: android.os.Build.SUPPORTED_ABIS.firstOrNull()
                ?: "arm64-v8a"
            val targetLib = File(unpackedDir, "lib/$abi/$PHP_LIBRARY_NAME")
            targetLib.parentFile?.mkdirs()
            zip.getInputStream(phpEntry!!).use { input -> targetLib.outputStream().use { input.copyTo(it) } }
            targetLib.setExecutable(true, false)
        }
    }

    private fun bestAbiForCustomPhp(phpLib: File, root: File): String {
        val rel = phpLib.relativeToOrNull(root)?.path?.replace("\\", "/") ?: ""
        return android.os.Build.SUPPORTED_ABIS.firstOrNull { abi -> rel.contains("/$abi/") || rel.startsWith("$abi/") }
            ?: android.os.Build.SUPPORTED_ABIS.firstOrNull()
            ?: "arm64-v8a"
    }

    private fun zipDirectoryAsLib(libDir: File, targetZip: File) {
        ZipArchiveOutputStream(BufferedOutputStream(FileOutputStream(targetZip))).use { zos ->
            libDir.walkTopDown().filter { it.isFile }.forEach { file ->
                val entryName = "lib/" + file.relativeTo(libDir).path.replace("\\", "/")
                val entry = ZipArchiveEntry(entryName)
                zos.putArchiveEntry(entry)
                file.inputStream().use { it.copyTo(zos) }
                zos.closeArchiveEntry()
            }
        }
    }

    private fun zipEntriesAsLib(zip: java.util.zip.ZipFile, entries: List<java.util.zip.ZipEntry>, targetZip: File) {
        ZipArchiveOutputStream(BufferedOutputStream(FileOutputStream(targetZip))).use { zos ->
            entries.forEach { sourceEntry ->
                val name = sourceEntry.name.replace("\\", "/")
                val libIndex = name.indexOf("lib/").takeIf { it >= 0 } ?: return@forEach
                val entry = ZipArchiveEntry(name.substring(libIndex))
                zos.putArchiveEntry(entry)
                zip.getInputStream(sourceEntry).use { it.copyTo(zos) }
                zos.closeArchiveEntry()
            }
        }
    }

    private fun findPhpRuntimeLibrary(context: Context): File {
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        val installedLib = File(nativeDir, PHP_LIBRARY_NAME)
        if (installedLib.isFile) return installedLib

        val appSource = File(context.applicationInfo.sourceDir)
        val outDir = File(context.cacheDir, "php_runtime_${System.currentTimeMillis()}").apply { mkdirs() }
        java.util.zip.ZipFile(appSource).use { zip ->
            val entry = android.os.Build.SUPPORTED_ABIS.asSequence()
                .map { abi -> "lib/$abi/$PHP_LIBRARY_NAME" }
                .mapNotNull { name -> zip.getEntry(name) }
                .firstOrNull()
                ?: throw IOException("当前编辑器 APK 中未找到 PHP 运行库：$PHP_LIBRARY_NAME")
            val output = File(outDir, PHP_LIBRARY_NAME)
            zip.getInputStream(entry).use { input -> output.outputStream().use { input.copyTo(it) } }
            return output
        }
    }


    /**
     * 写入初始 vds_config.json（不含运行时加密字段）。
     * 保护字段（saltOrKey / algoId / encryptedCount / sigFingerprint）
     * 由 build() 在 ProtectionProcessor.process() 完成后统一补写，避免被 configObfuscate 提前混淆。
     *
     * 这里会优先读取项目目录里的 project_config.json / project.json，
     * 让“构建页”和“可视化配置页”保存的最新状态都能真正反映到打包产物中。
     */
    private fun buildInitialConfigJson(projectDir: File, config: ProjectConfigData, webSourcePath: String, entryFile: String, phpEnabled: Boolean, phpPort: Int, nodeEnabled: Boolean, nodePort: Int = 5520, phpOptions: PhpBuildOptions = PhpBuildOptions()): String {
        val persistedJson = loadPersistedConfigJson(projectDir)
        val persistedDisplay = persistedJson?.optJSONObject("display") ?: JSONObject()
        val persistedProt = persistedJson?.optJSONObject("packageProtection")
            ?: persistedJson?.optJSONObject("protection")
            ?: JSONObject()

        val resolvedOptions = if (config.enablePackageProtection) {
            config.protectionOptions.ifEmpty { resolveProtectionOptions(persistedProt, defaultProtectionOptions()) }
        } else {
            emptySet()
        }
        val activeOptions = effectiveProtectionOptions(resolvedOptions, config.startupPerformanceMode)

        val enableFullscreen = persistedDisplay.optBoolean("enableFullscreenMode", config.enableFullscreenMode)
        val enableImmersive = persistedDisplay.optBoolean("enableImmersiveMode", config.enableImmersiveMode)
        val enableKeepScreenOn = persistedDisplay.optBoolean("enableKeepScreenOn", config.enableKeepScreenOn)
        val enableOrientationLock = persistedDisplay.optBoolean("enableOrientationLock", config.enableOrientationLock)
        val enableCrashReport = persistedDisplay.optBoolean("enableCrashReport", config.enableCrashReport)
        val orientationValue = persistedDisplay.optString(
            "selectedOrientation",
            config.selectedOrientation?.name ?: "unspecified"
        )
        val enablePullToRefresh = persistedDisplay.optBoolean("enablePullToRefresh", config.enablePullToRefresh)
        val enableLoadingAnimation = persistedDisplay.optBoolean("enableLoadingAnimation", config.enableLoadingAnimation)
        val statusBarColor = persistedDisplay.optString("statusBarColor", config.statusBarColor)
        val statusBarAutoAdapt = persistedDisplay.optBoolean("statusBarAutoAdapt", config.statusBarAutoAdapt)
        val statusBarColorSource = persistedDisplay.optString("statusBarColorSource", config.statusBarColorSource)
        val protectionEnabled = PackagingCapabilities.forProjectType(config.projectType).assetsProtection && config.enablePackageProtection
        val effectiveOptions = if (protectionEnabled) activeOptions else emptySet()
        val databaseConfig = ProjectDatabaseManager(projectDir).readConfig() ?: ProjectDatabaseConfig()

        return """
        {
          "appName": ${jsonString(config.appName)},
          "packageName": ${jsonString(shellPackageName(config))},
          "versionName": ${jsonString(config.versionName)},
          "versionCode": ${config.versionCode},
          "projectType": ${jsonString(config.projectType?.toString() ?: "APK")},
          "configMarker": ${jsonString(com.zfsn.visiodroidstudio.encryption.ProtectionProcessor.CONFIG_CARRIER_MAGIC)},
          "webSourcePath": ${jsonString(webSourcePath)},
          "entryFile": ${jsonString(entryFile)},
          "splashImagePath": ${jsonString(config.splashImagePath)},
          "resourceMode": "BUNDLED_ASSETS",
          "startupPerformanceMode": ${jsonString(config.startupPerformanceMode.name)},
          "securityPolicy": {
            "disableBackup": ${config.securityPolicy.disableBackup},
            "disableWebViewDebugging": ${config.securityPolicy.disableWebViewDebugging},
            "disableProtectedFileAccess": ${config.securityPolicy.disableProtectedFileAccess},
            "blockViewSourceScheme": ${config.securityPolicy.blockViewSourceScheme},
            "openExternalLinksInBrowser": ${config.securityPolicy.openExternalLinksInBrowser},
            "noStoreProtectedResponses": ${config.securityPolicy.noStoreProtectedResponses},
            "enableSafeBrowsing": ${config.securityPolicy.enableSafeBrowsing},
            "blockCleartextNetwork": ${config.securityPolicy.blockCleartextNetwork},
            "enforceHttpsForRemote": ${config.securityPolicy.enforceHttpsForRemote},
            "blockIntentScheme": ${config.securityPolicy.blockIntentScheme},
            "blockExternalDownloads": ${config.securityPolicy.blockExternalDownloads},
            "disableGeolocation": ${config.securityPolicy.disableGeolocation},
            "blockMixedContent": ${config.securityPolicy.blockMixedContent}
          },
          "enableFullscreen": $enableFullscreen,
          "enableImmersive": $enableImmersive,
          "keepScreenOn": $enableKeepScreenOn,
          "enableCrashReport": $enableCrashReport,
          "orientationLock": $enableOrientationLock,
          "orientation": ${jsonString(orientationValue)},
          "enablePullToRefresh": $enablePullToRefresh,
          "enableLoadingAnimation": $enableLoadingAnimation,
          "statusBarColor": ${jsonString(statusBarColor)},
          "statusBarAutoAdapt": $statusBarAutoAdapt,
          "statusBarColorSource": ${jsonString(statusBarColorSource)},
          "php": {
            "enabled": $phpEnabled,
            "port": $phpPort,
            "entryFile": ${jsonString(phpOptions.routerEntryFile.ifBlank { entryFile })},
            "pseudoStaticEnabled": ${phpOptions.pseudoStaticEnabled},
            "protected": false
          },
          "database": {
            "enabled": ${config.projectType == ProjectType.PHP && phpOptions.includeDatabase},
            "hasCurrentData": ${config.projectType == ProjectType.PHP && phpOptions.includeDatabase && phpOptions.includeCurrentDatabaseData},
            "bootstrapAsset": "database/bootstrap.zip",
            "charset": ${jsonString(databaseConfig.charset)},
            "collation": ${jsonString(databaseConfig.collation)}
          },
          "node": {
            "enabled": $nodeEnabled,
            "port": ${nodePort.coerceIn(1024, 65535)},
            "entryFile": ${jsonString(entryFile)},
            "runtimeAssetPath": ${jsonString("node-runtime")}
          },
          "protection": {
            "enabled": $protectionEnabled,
            "algoId": 1,
            "saltOrKey": "",
            "keyDerivation": ${ProtectionOption.KEY_DERIVATION in effectiveOptions},
            "memoryOnly": ${ProtectionOption.MEMORY_ONLY in effectiveOptions},
            "antiDebug": false,
            "filenameHash": ${ProtectionOption.FILENAME_HASH in effectiveOptions},
            "resourceMap": {},
            "junkInjection": false,
            "configObfuscate": false,
            "signatureVerify": ${ProtectionOption.SIGNATURE_VERIFY in effectiveOptions},
            "sigFingerprint": "${"0".repeat(64)}",
            "rootDetect": ${ProtectionOption.ROOT_DETECT in effectiveOptions},
            "emulatorDetect": ${ProtectionOption.EMULATOR_DETECT in effectiveOptions},
            "hookDetect": ${ProtectionOption.HOOK_DETECT in effectiveOptions},
            "jsObfuscate": false,
            "integrityCheck": ${ProtectionOption.INTEGRITY_CHECK in effectiveOptions},
            "screenshotProtect": ${ProtectionOption.SCREENSHOT_PROTECT in effectiveOptions},
            "vpnProxyDetect": ${ProtectionOption.VPN_PROXY_DETECT in effectiveOptions},
            "cloneAppDetect": ${ProtectionOption.CLONE_APP_DETECT in effectiveOptions},
            "encryptedCount": 0
          },
          "buildTime": ${System.currentTimeMillis()}
        }
        """.trimIndent()
    }

    private fun loadPersistedConfigJson(projectDir: File): JSONObject? {
        for (name in listOf("project_config.json", "project.json")) {
            val file = File(projectDir, name)
            if (!file.exists()) continue
            return try {
                JSONObject(file.readText())
            } catch (_: Exception) {
                null
            }
        }
        return null
    }

    private fun resolveProtectionOptions(
        persistedProt: JSONObject,
        fallback: Set<ProtectionOption>
    ): Set<ProtectionOption> {
        val optionsArray = persistedProt.optJSONArray("options")
        if (optionsArray != null && optionsArray.length() > 0) {
            val parsed = buildSet {
                for (i in 0 until optionsArray.length()) {
                    val name = optionsArray.optString(i, "").trim()
                    if (name.isBlank()) continue
                    runCatching { add(ProtectionOption.valueOf(name)) }
                }
            }
            if (parsed.isNotEmpty()) return parsed
        }

        val fromFlags = buildSet {
            if (persistedProt.optBoolean("aesEncryption", false)) add(ProtectionOption.AES_256_GCM)
            if (persistedProt.optBoolean("keyTransform", false)) add(ProtectionOption.KEY_DERIVATION)
            if (persistedProt.optBoolean("memoryOnly", false)) add(ProtectionOption.MEMORY_ONLY)
            if (persistedProt.optBoolean("antiDebug", false)) add(ProtectionOption.ANTI_DEBUG)
            if (persistedProt.optBoolean("filenameHash", false)) add(ProtectionOption.FILENAME_HASH)
            if (persistedProt.optBoolean("junkInjection", false)) add(ProtectionOption.JUNK_INJECTION)
            if (persistedProt.optBoolean("configObfuscate", false)) add(ProtectionOption.CONFIG_OBFUSCATE)
            if (persistedProt.optBoolean("signatureVerify", false)) add(ProtectionOption.SIGNATURE_VERIFY)
            if (persistedProt.optBoolean("rootDetect", false)) add(ProtectionOption.ROOT_DETECT)
            if (persistedProt.optBoolean("emulatorDetect", false)) add(ProtectionOption.EMULATOR_DETECT)
            if (persistedProt.optBoolean("hookDetect", false)) add(ProtectionOption.HOOK_DETECT)
            if (persistedProt.optBoolean("jsObfuscate", false)) add(ProtectionOption.JS_OBFUSCATE)
            if (persistedProt.optBoolean("integrityCheck", false)) add(ProtectionOption.INTEGRITY_CHECK)
            if (persistedProt.optBoolean("screenshotProtect", false)) add(ProtectionOption.SCREENSHOT_PROTECT)
            if (persistedProt.optBoolean("vpnProxyDetect", false)) add(ProtectionOption.VPN_PROXY_DETECT)
            if (persistedProt.optBoolean("cloneAppDetect", false)) add(ProtectionOption.CLONE_APP_DETECT)
        }

        return if (fromFlags.isNotEmpty()) fromFlags else fallback
    }

    private fun defaultProtectionOptions(): Set<ProtectionOption> = setOf(
        ProtectionOption.AES_256_GCM,
        ProtectionOption.KEY_DERIVATION,
        ProtectionOption.MEMORY_ONLY
    )

    private fun defaultSourceDirName(projectType: ProjectType): String = when (projectType) {
        ProjectType.APK, ProjectType.PHP -> "app"
        ProjectType.WEB -> "web"
        ProjectType.NODEJS -> "app"
    }

    private fun safeAssetStoragePath(path: String, fallback: String = "web"): String {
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

    private fun jsonString(value: String?): String = if (value == null) "null" else "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""

    private fun replaceIcons(context: Context, projectDir: File, unpackedDir: File, config: ProjectConfigData) {
        val sourceBitmap = loadIconBitmap(context, projectDir, config)
        if (sourceBitmap != null) {
            try {
                val drawableDir = File(unpackedDir, ICON_DRAWABLE_DIR).apply { mkdirs() }
                val scaledBitmap = Bitmap.createScaledBitmap(sourceBitmap, ICON_SIZE, ICON_SIZE, true)
                val iconFile = File(drawableDir, ICON_FILE_NAME)
                iconFile.outputStream().buffered().use { out ->
                    scaledBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                if (scaledBitmap !== sourceBitmap) scaledBitmap.recycle()
            } catch (e: Exception) {
                Logger.w("replaceIcons: 写入 drawable/app_icon.png 失败：${e.message}")
            } finally {
                sourceBitmap.recycle()
            }
        }

    }

    private fun loadIconBitmap(context: Context, projectDir: File, config: ProjectConfigData): Bitmap? {
        config.iconUri?.let { iconUri ->
            try {
                val bitmap = context.contentResolver.openInputStream(iconUri)?.use { BitmapFactory.decodeStream(it) }
                if (bitmap != null) return bitmap
            } catch (_: Exception) {
            }
        }
        val iconPath = config.iconPath.ifBlank { readIconPath(projectDir).orEmpty() }
        if (!iconPath.isNullOrBlank()) {
            val iconFile = File(projectDir, iconPath)
            if (iconFile.exists()) {
                return BitmapFactory.decodeFile(iconFile.absolutePath)
            }
        }
        return null
    }

    private fun replaceSplashImage(projectDir: File, unpackedDir: File, config: ProjectConfigData) {
        val splashPath = config.splashImagePath.ifBlank { readProjectString(projectDir, "splashImagePath").orEmpty() }
        if (splashPath.isBlank()) return
        val source = File(projectDir, splashPath)
        if (!source.isFile) return
        val bitmap = BitmapFactory.decodeFile(source.absolutePath) ?: return
        try {
            val drawableDir = File(unpackedDir, ICON_DRAWABLE_DIR).apply { mkdirs() }
            File(drawableDir, SPLASH_FILE_NAME).outputStream().buffered().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } catch (e: Exception) {
            Logger.w("replaceSplashImage: 写入 drawable/splash_image.png 失败：${e.message}")
        } finally {
            bitmap.recycle()
        }
    }

    private fun readIconPath(projectDir: File): String? {
        val projectJson = File(projectDir, "project.json")
        if (!projectJson.exists()) return null
        return try {
            val json = JSONObject(projectJson.readText())
            json.optString("iconPath", "").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun readProjectString(projectDir: File, key: String): String? {
        for (name in listOf("project_config.json", "project.json")) {
            val file = File(projectDir, name)
            if (!file.exists()) continue
            try {
                val value = JSONObject(file.readText()).optString(key, "")
                if (value.isNotBlank()) return value
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun patchManifest(unpackedDir: File, config: ProjectConfigData) {
        val manifestFile = File(unpackedDir, "AndroidManifest.xml")
        if (!manifestFile.exists()) return
        val bytes = manifestFile.readBytes()
        if (bytes.size < 4) return

        val replacements = mapOf(
            SHELL_PACKAGE_PLACEHOLDER to shellPackageName(config),
            SHELL_LABEL_PLACEHOLDER to config.appName
        )
        val magic = (bytes[0].toInt() and 0xFF) or
            ((bytes[1].toInt() and 0xFF) shl 8) or
            ((bytes[2].toInt() and 0xFF) shl 16) or
            ((bytes[3].toInt() and 0xFF) shl 24)
        if (magic == 0x00080003.toInt()) {
            try {
                var patchedBytes = BinaryAxmlPatcher.patchManifest(
                    bytes,
                    replacements,
                    requiredShellPermissions() + config.selectedPermissions,
                    versionName = config.versionName,
                    versionCode = config.versionCode
                )
                // ShellApplication 由 R8 保留在 dex 中，但 Manifest 里本身没有该字符串，
                // 因此要在 dex 里确认类存在，再把它注入到 <application android:name>。
                if (signatureVerifyRequested(config) && shellDexHasApplication(unpackedDir)) {
                    patchedBytes = BinaryAxmlPatcher.injectApplicationName(patchedBytes, SHELL_APPLICATION_CLASS)
                }
                manifestFile.writeBytes(patchedBytes)
                val patchedVersion = BinaryAxmlPatcher.readManifestVersion(manifestFile.readBytes())
                require(patchedVersion.first == config.versionName && patchedVersion.second == config.versionCode) {
                    "AndroidManifest 版本修补失败：expected=${config.versionName}/${config.versionCode}, actual=${patchedVersion.first}/${patchedVersion.second}"
                }
            } catch (e: Exception) {
                Logger.e("AndroidManifest.xml 修补失败", e)
                throw e
            }
        } else {
            var content = String(bytes, Charsets.UTF_8)
            replacements.forEach { (placeholder, value) -> content = content.replace(placeholder, value) }
            content = content.replace(Regex("android:versionName=\"[^\"]*\""), "android:versionName=\"${config.versionName}\"")
            content = content.replace(Regex("android:versionCode=\"[^\"]*\""), "android:versionCode=\"${config.versionCode}\"")
            content = content.replace(Regex("android:allowBackup=\"(true|false)\""), "android:allowBackup=\"${!config.securityPolicy.disableBackup}\"")
            content = injectSafeBrowsingMetaData(content, config.securityPolicy.enableSafeBrowsing)
            content = injectTextManifestPermissions(content, config.selectedPermissions)
            manifestFile.writeText(content, Charsets.UTF_8)
        }
    }

    private fun shellDexHasApplication(unpackedDir: File): Boolean {
        val classDescriptor = "L" + SHELL_APPLICATION_CLASS.replace('.', '/') + ";"
        val needle = classDescriptor.toByteArray(Charsets.UTF_8)
        return unpackedDir.listFiles()?.any { file ->
            file.isFile && file.name.startsWith("classes") && file.name.endsWith(".dex") &&
                containsEncodedString(file.readBytes(), String(needle, Charsets.UTF_8))
        } == true
    }

    private fun containsEncodedString(bytes: ByteArray, value: String): Boolean {
        val utf8 = value.toByteArray(Charsets.UTF_8)
        val utf16 = value.toByteArray(Charsets.UTF_16LE)
        fun contains(needle: ByteArray): Boolean {
            if (needle.isEmpty() || needle.size > bytes.size) return false
            outer@ for (i in 0..bytes.size - needle.size) {
                for (j in needle.indices) {
                    if (bytes[i + j] != needle[j]) continue@outer
                }
                return true
            }
            return false
        }
        return contains(utf8) || contains(utf16)
    }

    private fun signatureVerifyRequested(config: ProjectConfigData): Boolean {
        val options = effectiveProtectionOptions(config.protectionOptions, config.startupPerformanceMode)
        return config.nativeSimpleProtectionEnabled || ProtectionOption.SIGNATURE_VERIFY in options
    }

    private fun injectSafeBrowsingMetaData(manifest: String, enabled: Boolean): String {
        val cleaned = manifest.replace(Regex("""\n\s*<meta-data\s+android:name="android.webkit.WebView.EnableSafeBrowsing"\s+android:value="(true|false)"\s*/>"""), "")
        val meta = "\n        <meta-data android:name=\"android.webkit.WebView.EnableSafeBrowsing\" android:value=\"$enabled\" />"
        return cleaned.replace("\n    </application>", "$meta\n    </application>")
    }

    private fun injectTextManifestPermissions(manifest: String, permissions: List<String>): String {
        val normalized = (requiredShellPermissions() + permissions)
            .map { it.trim() }
            .filter { it.startsWith("android.permission.") }
            .distinct()
        val block = normalized.joinToString("\n") { permissionManifestLine(it) }
        if (manifest.contains("<!-- _VISIODROID_PERMISSION_BLOCK_ -->")) {
            return manifest.replace("    <!-- _VISIODROID_PERMISSION_BLOCK_ -->", block.ifBlank { "    <!-- 项目未选择额外权限 -->" })
        }
        if (normalized.isEmpty()) return manifest
        val existing = Regex("<uses-permission\\s+[^>]*android:name=\"([^\"]+)\"[^>]*/>")
            .findAll(manifest)
            .map { it.groupValues[1] }
            .toSet()
        val additions = normalized.filterNot { it in existing }.joinToString("\n") { permissionManifestLine(it) }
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

    private fun repackApk(unpackedDir: File, outputApk: File) {
        ZipArchiveOutputStream(BufferedOutputStream(FileOutputStream(outputApk))).use { zos ->
            val compressedExts = setOf("png", "webp", "jpg", "jpeg", "gif", "mp3", "mp4", "zip", "gz")
            unpackedDir.walkTopDown().filter { it.isFile }.filter { file ->
                val rel = file.relativeTo(unpackedDir).path.replace("\\", "/")
                !rel.startsWith("META-INF/")
            }.forEach { file ->
                val entryName = file.relativeTo(unpackedDir).path.replace("\\", "/")
                val entry = ZipArchiveEntry(entryName)
                val ext = entryName.substringAfterLast('.', "").lowercase()
                // 壳使用 legacy native packaging，安装时会解压 .so，因此可以压缩 native 库以降低 APK 体积。
                val useStored = ext in compressedExts || entryName == "AndroidManifest.xml" || ext == "arsc"
                if (useStored) {
                    entry.method = ZipArchiveEntry.STORED
                    entry.size = file.length()
                    entry.crc = computeCrc32(file)
                } else {
                    entry.method = ZipArchiveEntry.DEFLATED
                }
                zos.putArchiveEntry(entry)
                file.inputStream().use { it.copyTo(zos) }
                zos.closeArchiveEntry()
            }
        }
    }

    private fun buildIntegrityManifest(unpackedDir: File, webDir: File, required: Boolean): JSONObject {
        val entries = org.json.JSONArray()
        val candidates = buildList {
            if (webDir.isDirectory) addAll(webDir.walkTopDown().filter { it.isFile && it.name != "vds_config.json" }.toList())
            addAll(unpackedDir.listFiles().orEmpty().filter { it.isFile && it.name.matches(Regex("classes(?:\\d+)?\\.dex")) })
            addAll(File(unpackedDir, "lib").walkTopDown().filter { it.isFile && it.name == "libvdswebres.so" }.toList())
        }.distinctBy { it.canonicalPath }
        candidates.sortedBy { it.relativeTo(unpackedDir).path }.forEach { file ->
            entries.put(JSONObject().apply {
                put("scope", if (file.toPath().startsWith(File(unpackedDir, "assets").toPath())) "asset" else "apk")
                put("path", file.relativeTo(unpackedDir).path.replace(File.separatorChar, '/').removePrefix("assets/"))
                put("size", file.length())
                put("sha256", sha256File(file))
                put("required", required)
            })
        }
        return JSONObject().put("version", 1).put("required", required).put("entries", entries)
    }

    private fun sha256File(file: File): String {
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
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun computeCrc32(file: File): Long {
        val crc = java.util.zip.CRC32()
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            var len: Int
            while (input.read(buf).also { len = it } != -1) {
                crc.update(buf, 0, len)
            }
        }
        return crc.value
    }

    private fun resolveSigningConfig(
        context: Context,
        projectDir: File,
        config: ProjectConfigData
    ): ProjectSigningConfig = config.customSigningConfigOrNull(context, projectDir)
        ?: DefaultSigningManager.resolve(context)

    private fun signApk(
        context: Context,
        projectDir: File,
        unsignedApk: File,
        signedApk: File,
        config: ProjectConfigData,
        v1Enabled: Boolean = true,
        v2Enabled: Boolean = true,
        v3Enabled: Boolean = false
    ) {
        val signing = resolveSigningConfig(context, projectDir, config)
        val keystoreFile = signing.keystoreFile
        val storePass = signing.storePassword
        val keyAlias = signing.alias
        val keyPass = signing.keyPassword

        val ks = SigningKeystoreValidator.load(keystoreFile, storePass).keyStore
        val keyPassword = keyPass.toCharArray()
        val privateKey = try { ks.getKey(keyAlias, keyPassword) as? PrivateKey } finally { java.util.Arrays.fill(keyPassword, '\u0000') }
            ?: throw KeyStoreException("无法从 Keystore 获取私钥，请检查 alias 和 key 密码。")
        val certChain = ks.getCertificateChain(keyAlias)
            ?.map { it as X509Certificate }
            ?.takeIf { it.isNotEmpty() }
            ?: throw KeyStoreException("证书链为空，请检查 keystore 和 alias 是否正确。")

        val signerConfig = ApkSigner.SignerConfig.Builder("CERT", privateKey, certChain).build()
        ApkSigner.Builder(listOf(signerConfig))
            .setInputApk(unsignedApk)
            .setOutputApk(signedApk)
            .setV1SigningEnabled(v1Enabled)
            .setV2SigningEnabled(v2Enabled)
            .setV3SigningEnabled(v3Enabled)
            .setMinSdkVersion(SHELL_MIN_SDK)
            .build()
            .sign()
    }

    private fun verifyApkSignature(apkFile: File): String = try {
        val result = ApkVerifier.Builder(apkFile).build().verify()
        require(result.isVerified) { "APK 签名验证失败" }
        buildString {
            if (result.isVerifiedUsingV3Scheme) append("V3 ")
            if (result.isVerifiedUsingV2Scheme) append("V2 ")
            if (result.isVerifiedUsingV1Scheme) append("V1")
        }.trim().ifEmpty { "未知" }
    } catch (e: Exception) { throw IllegalStateException("APK 签名验证失败: ${e.message}", e) }

    private fun computeSigningCertificateFingerprint(context: Context, projectDir: File, config: ProjectConfigData): String {
        val signing = resolveSigningConfig(context, projectDir, config)
        return SigningCertificateFingerprint.fromKeystore(signing.keystoreFile, signing.storePassword, signing.alias)
    }
}

internal fun requestedSigningSchemesPresent(
    scheme: ApkSigningScheme,
    v1: Boolean,
    v2: Boolean,
    v3: Boolean
): Boolean = v1 == scheme.v1 && v2 == scheme.presetV2 && (!scheme.presetV3 || v3)

class ShellApkNotFoundException(message: String) : Exception(message)

data class BuildResult(
    val success: Boolean,
    val message: String,
    val apkFile: File? = null,
    /** 完整诊断输出，供失败日志文件导出；UI 只展示 message 摘要。 */
    val fullLog: String = ""
)

data class PhpBuildOptions(
    val includeRuntime: Boolean = true,
    val includeDatabase: Boolean = false,
    val includeCurrentDatabaseData: Boolean = false,
    val port: Int = 5511,
    val customRuntimeDirPath: String = "",
    val pseudoStaticEnabled: Boolean = true,
    val routerEntryFile: String = "index.php",
    val nodeIncludeRuntime: Boolean = true,
    val nodePort: Int = 5520,
    val selectedRuntimeAbis: List<String> = emptyList()
)

private data class PhpAssetInjectResult(
    val hasPhpFiles: Boolean,
    val runtimeIncluded: Boolean
)

fun String.sanitizeFileName(): String =
    replace(Regex("[\\/:*?\"<>|\\s]"), "_").take(64).trimEnd('_').ifEmpty { "app" }
