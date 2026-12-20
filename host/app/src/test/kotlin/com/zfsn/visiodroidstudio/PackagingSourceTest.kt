package com.zfsn.visiodroidstudio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PackagingSourceTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val installer = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/AcsSelfHostedEnvironmentInstaller.kt").readText()
    private val apkBuilder = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ApkBuilder.kt").readText()
    private val nodePackagingLayout = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/node/NodePackagingLayout.kt").readText()
    private val projectCreator = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ProjectCreator.kt").readText()
    private val shellGenerator = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt").readText()
    private val mariaDbCoordinator = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/database/MariaDbRuntimeInstallCoordinator.kt").readText()
    private val jexlEngine = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/JexlScriptEngine.kt").readText()
    private val androidBridge = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/AndroidBridge.kt").readText()
    private val zipAligner = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ZipAligner.kt").readText()
    private val streamingZipAligner = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/StreamingZipAligner.kt").readText()
    private val repositoryRoot = appRoot.parentFile.parentFile.parentFile

    @Test
    fun bundledJniIncludesPhpArm64Runtime() {
        val gradle = File(appRoot, "build.gradle.kts").readText()
        assertTrue(
            "Bundled JNI sync must include the ARM64 PHP executable",
            gradle.contains("include(\"**/libphp-8.2.8.so\")")
        )
        assertTrue(
            "PHP executable must be validated as an AArch64 ELF",
            gradle.contains("validateBundledPhp") && gradle.contains("PHP must target AArch64")
        )
    }

    @Test
    fun phpDatabaseAssetsAreConditionalAndPreserveDeviceData() {
        val buildScreen = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ApkBuildScreen.kt").readText()
        val runtimeDialog = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ui/components/PhpBuildSettingsDialog.kt").readText()
        val options = apkBuilder.substringAfter("data class PhpBuildOptions(").substringBefore(")\n\nprivate data class")
        val shell = TestLayout.resolve("main/VisioDroidStudio/app/src/main/assets/shell-source/app/src/main/kotlin/com/example/mycompose/shell/MainActivity.kt").readText()

        assertTrue(buildScreen.contains("config.projectType == ProjectType.PHP && phpIncludeDatabase"))
        assertTrue(runtimeDialog.contains("projectType == ProjectType.PHP"))
        assertTrue(runtimeDialog.contains("使用当前数据库数据和表"))
        assertTrue(options.contains("includeDatabase") && options.contains("includeCurrentDatabaseData"))
        assertTrue(apkBuilder.contains("runtime.zip"))
        assertTrue(apkBuilder.contains("assets/database/bootstrap.zip"))
        assertTrue(shell.contains("databaseEnabled") && shell.contains("databaseBootstrapAsset"))
        assertTrue(shell.contains("!marker.isFile && !databaseDir.walkTopDown().any { it.isFile }"))
        assertTrue(shell.contains("libmariadbd-10.11.4.so").and(shell.contains("setExecutable(true, true)")))
        val databaseProcess = TestLayout.resolve("main/VisioDroidStudio/app/src/main/assets/shell-source/app/src/main/kotlin/com/example/mycompose/shell/DatabaseProcess.kt").readText()
        val phpHelper = TestLayout.resolve("main/VisioDroidStudio/app/src/main/assets/shell-source/app/src/main/kotlin/com/example/mycompose/shell/PHPServerHelper.kt").readText()
        assertTrue(databaseProcess.contains("const val DEFAULT_PORT = 55306") && databaseProcess.contains("ProcessBuilder"))
        assertTrue(databaseProcess.contains("socket=${'$'}{File(root, \"run/mariadb.sock\").absolutePath}"))
        assertTrue(databaseProcess.contains("datadir=${'$'}{File(root, \"data\").absolutePath}"))
        assertTrue(databaseProcess.contains("\"\"\".trimIndent()"))
        assertTrue(phpHelper.contains("DatabaseProcess.isReady"))
        assertTrue(shell.contains("shellConfig.databaseEnabled"))
        assertTrue(apkBuilder.contains("ProjectDatabaseManager(projectDir).readConfig() ?: ProjectDatabaseConfig()"))
        assertTrue(apkBuilder.contains("\"charset\": ${'$'}{jsonString(databaseConfig.charset)}"))
        assertTrue(shellGenerator.contains("put(\"charset\", databaseConfig.charset)"))
        assertTrue(shellGenerator.contains("put(\"collation\", databaseConfig.collation)"))
        assertTrue(shell.contains("databaseCharset") && shell.contains("databaseCollation"))
        assertTrue(shell.contains("optString(\"charset\", \"utf8mb4\")"))
        assertTrue(databaseProcess.contains("intent?.getStringExtra(EXTRA_CHARSET)") && databaseProcess.contains("EXTRA_COLLATION"))
        assertTrue(databaseProcess.contains("character-set-server=${'$'}charset"))
        assertTrue(databaseProcess.contains("collation-server=${'$'}collation"))
    }

    @Test
    fun databasePackagingUsesRecoverablePersistentArchiveInterface() {
        val forbiddenCacheArchive = "runtimes/mariadb/mariadb-10.11.4.zip"

        assertTrue(apkBuilder.contains("MariaDbRuntimeInstallCoordinator.requireArchiveForPackaging(context, isCancelled)"))
        assertTrue(shellGenerator.contains(".requireArchiveForPackaging(context, isCancelled)"))
        assertFalse(apkBuilder.contains(forbiddenCacheArchive))
        assertFalse(shellGenerator.contains(forbiddenCacheArchive))
        assertTrue(apkBuilder.contains("MariaDB 打包归档准备失败"))
        assertTrue(shellGenerator.contains("MariaDB 打包归档准备失败"))
        val archivePreparation = mariaDbCoordinator.substringAfter("suspend fun requireArchiveForPackaging")
            .substringBefore("fun progress")
        assertTrue(archivePreparation.contains("installMutex.withLock"))
        assertTrue(archivePreparation.contains("scope.launch(Dispatchers.IO)"))
        assertTrue(archivePreparation.contains("suspendCancellableCoroutine"))
        assertTrue(archivePreparation.contains("ensureActive"))
    }

    @Test
    fun backgroundCancellationPropagatesIntoDatabaseArchiveDownload() {
        val backgroundManager = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/BackgroundBuildManager.kt").readText()

        assertTrue(backgroundManager.contains("isCancelled = { currentSession != sessionId"))
        assertTrue(apkBuilder.contains("requireArchiveForPackaging(context, isCancelled)"))
        assertTrue(shellGenerator.contains("requireArchiveForPackaging(context, isCancelled)"))
    }

    @Test
    fun shellValidatesDatabaseBootstrapManifestBeforePublishingReadyMarker() {
        val shell = TestLayout.resolve("main/VisioDroidStudio/app/src/main/assets/shell-source/app/src/main/kotlin/com/example/mycompose/shell/MainActivity.kt").readText()
        val standalone = TestLayout.resolve("standalone-shell/shell-source-standalone/shell/app/src/main/kotlin/com/example/mycompose/shell/MainActivity.kt").readText()

        listOf(shell, standalone).forEach { source ->
            val install = source.substringAfter("private fun installDatabaseBootstrapIfNeeded")
                .substringBefore("private fun parseStringMap")
            assertTrue(install.contains("bootstrapSha256"))
            assertTrue(install.contains("MessageDigest"))
            assertTrue(install.indexOf("bootstrapSha256") < install.indexOf("File(staging, \".vds-database-ready\")"))
        }
        val databasePackaging = shellGenerator.substringAfter("if (config.projectType == ProjectType.PHP && phpOptions.includeDatabase)")
            .substringBefore("syncNodeRuntimeIfNeeded")
        assertTrue(databasePackaging.contains("hasCurrentData\", false"))
        assertTrue(databasePackaging.contains("ZipOutputStream(bootstrap.outputStream().buffered()).use { }"))
    }

    @Test
    fun directSignatureVerificationRequiresOnlyVerifiedAndReportsActualSchemes() {
        val verifier = apkBuilder.substringAfter("private fun verifyApkSignature").substringBefore("private fun computeSigningCertificateFingerprint")
        assertTrue(apkBuilder.contains("verifyApkSignature(signedApk)"))
        assertTrue(verifier.contains("require(result.isVerified)"))
        assertTrue(verifier.contains("result.isVerifiedUsingV1Scheme"))
        assertTrue(verifier.contains("result.isVerifiedUsingV2Scheme"))
        assertTrue(verifier.contains("result.isVerifiedUsingV3Scheme"))
        assertFalse(verifier.contains("requestedSigningSchemesPresent"))
    }

    @Test
    fun completedBuildTitlesAreUniform() {
        val buildScreen = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/ApkBuildScreen.kt").readText()
        val topBarTitle = buildScreen.substringAfter("TopAppBar(")
            .substringBefore("navigationIcon =")
        val resultCardTitle = buildScreen.substringAfter("private fun ResultCard(")
            .substringAfter("text = when {")
            .substringBefore("style      = MaterialTheme.typography.titleSmall")

        assertTrue(topBarTitle.contains("buildSuccess -> \"打包成功\""))
        assertTrue(topBarTitle.contains("buildDone    -> \"打包失败\""))
        assertFalse(topBarTitle.contains("packagingModeLabel("))
        assertTrue(resultCardTitle.contains("buildSuccess -> \"打包成功\""))
        assertTrue(resultCardTitle.contains("else -> \"打包失败\""))
        assertFalse(resultCardTitle.contains("packagingModeLabel(packagingMode)}成功"))
        assertFalse(resultCardTitle.contains("packagingModeLabel(packagingMode)}失败"))
    }

    @Test
    fun backgroundBuildLogsAndNotificationsRetainPackagingMode() {
        val backgroundManager = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/BackgroundBuildManager.kt").readText()
        val backgroundNotifier = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio/BackgroundBuildNotifier.kt").readText()
        val completedLog = backgroundManager.substringAfter("state.elapsed.longValue = System.currentTimeMillis() - state.startedAt.longValue")
            .substringBefore("BackgroundBuildNotifier.showFinished")
        val cancelledDisplay = backgroundManager.substringAfter("fun cancel()")
            .substringBefore("fun deleteOutput")
        val progressNotification = backgroundNotifier.substringAfter("fun showProgress(")
            .substringBefore("fun showFinished(")
        val finishedNotification = backgroundNotifier.substringAfter("fun showFinished(")
            .substringBefore("fun showCancelled(")
        val cancelledNotification = backgroundNotifier.substringAfter("fun showCancelled(")
            .substringBefore("private fun baseBuilder")

        assertTrue(completedLog.contains("state.logs.add(\"${'$'}{backgroundPackagingModeLabel(request.packagingMode)}"))
        assertTrue(cancelledDisplay.contains("val modeLabel = backgroundPackagingModeLabel(state.packagingMode.value)"))
        assertTrue(cancelledDisplay.contains("state.stepText.value = \"${'$'}{modeLabel}已中断\""))
        assertTrue(cancelledDisplay.contains("state.resultMessage.value = \"已中断当前${'$'}{modeLabel}。\""))
        assertTrue(progressNotification.contains("setContentTitle(\"${'$'}{backgroundPackagingModeLabel(packagingMode)}进行中\")"))
        assertTrue(progressNotification.contains("setContentText(packagingNotificationText(packagingMode, step))"))
        assertTrue(finishedNotification.contains("setContentTitle(\"${'$'}{backgroundPackagingModeLabel(packagingMode)}"))
        assertTrue(finishedNotification.contains("setContentText(packagingNotificationText(packagingMode, message))"))
        assertTrue(cancelledNotification.contains("setContentTitle(\"${'$'}{backgroundPackagingModeLabel(packagingMode)}已中断\")"))
        assertTrue(cancelledNotification.contains("setContentText(packagingNotificationText(packagingMode, \"后台任务已停止\"))"))
    }

    @Test
    fun domesticGradleDistributionUsesHuaweiCloudMirror() {
        assertTrue(
            "Gradle domestic mirror should use the reachable Huawei Cloud distribution",
            installer.contains("https://mirrors.huaweicloud.com/gradle/gradle-8.10.2-bin.zip")
        )
        assertFalse(
            "Tencent Gradle distribution mirror returns 404 for this Gradle package",
            installer.contains("https://mirrors.cloud.tencent.com/gradle/gradle-8.10.2-bin.zip")
        )
    }

    @Test
    fun domesticDownloadsUseReachableMirrorsAndProxy() {
        assertTrue(installer.contains("https://gh-proxy.com/"))
        assertFalse(installer.contains("https://ghfast.top/"))
        val lspScripts = File(
            appRoot.parentFile,
            "features/terminal/src/main/assets/terminal/lsp"
        ).walkTopDown().filter { it.extension == "sh" }.toList()
        assertTrue(lspScripts.isNotEmpty())
        lspScripts.forEach { script ->
            val text = script.readText()
            if (text.contains("npm install") || text.contains("npm update")) {
                assertTrue("${script.name} must use the shared npm mirror helper", text.contains("npm_install_global") || text.contains("npm_update_global"))
            }
        }
        val terminalUtils = File(appRoot.parentFile, "features/terminal/src/main/assets/terminal/utils.sh").readText()
        assertTrue(terminalUtils.contains("registry.npmmirror.com"))
        assertTrue(terminalUtils.contains("npm_install_global") && terminalUtils.contains("npm_update_global"))
    }

    @Test
    fun packagingPrefersExternalZipalignToAvoidLargeHeapApkCopies() {
        assertTrue(
            "ApkBuilder should pass Context so ZipAligner can find SDK build-tools/zipalign",
            apkBuilder.contains("ZipAligner.align(context, packedApk, unsignedApk")
        )
        assertTrue(
            "ZipAligner should run external zipalign before falling back to in-process alignment",
            zipAligner.contains("findExternalZipalign") && zipAligner.contains("ProcessBuilder")
        )
        assertTrue(
            "ZipAligner fallback should stream entries without loading a complete APK into memory",
            zipAligner.contains("StreamingZipAligner.align") &&
                streamingZipAligner.contains("contents.copyTo(output)")
        )
        assertFalse(
            "ZipAligner fallback should not load a complete APK into memory",
            zipAligner.contains("inputFile.readBytes()") || streamingZipAligner.contains("inputFile.readBytes()")
        )
    }

    @Test
    fun nonNodePackagesRemoveNodeOnlyNativeWrapper() {
        assertTrue(
            "ApkBuilder should remove libvdsnode.so unless a Node runtime is being packaged",
            apkBuilder.contains("removeNodeOnlyNativeLibraries(unpackedDir)") &&
                apkBuilder.contains("NodePackagingLayout.cleanDisabledRuntime") &&
                nodePackagingLayout.contains("libvdsnode.so")
        )
    }

    @Test
    fun directPackagingDisablesNodeWhenRuntimeIsExcluded() {
        val configCall = apkBuilder
            .substringAfter("val configText = buildInitialConfigJson(")
            .substringBefore("File(targetWebDir, \"vds_config.json\")")
        val configBuilder = apkBuilder.substringAfter("private fun buildInitialConfigJson(")

        assertTrue(configCall.contains("config.projectType == ProjectType.NODEJS && phpOptions.nodeIncludeRuntime"))
        assertTrue(configBuilder.contains("nodeEnabled: Boolean"))
        assertTrue(configBuilder.contains("\"enabled\": ${'$'}nodeEnabled"))
        assertFalse(configBuilder.contains("\"enabled\": ${'$'}{config.projectType == ProjectType.NODEJS}"))
    }

    @Test
    fun standaloneShellDoesNotParticipateInNativeBuild() {
        val standaloneApp = TestLayout.resolve("standalone-shell/shell-source-standalone/shell/app")
        assertTrue("普通套壳源码目录必须纳入契约验证", standaloneApp.isDirectory)
        val standaloneGradle = File(standaloneApp, "build.gradle.kts").readText()
        val standaloneAndroidMk = File(standaloneApp, "src/main/cpp/Android.mk").readText()
        assertFalse(
            "普通套壳源码不应参与 NDK 构建",
            standaloneGradle.contains("externalNativeBuild")
        )
        assertFalse(standaloneGradle.contains("ndkVersion"))
        assertFalse(standaloneGradle.contains("vdsNdkVersion"))
        assertFalse(
            "独立壳端不应重复构建 vdsnode",
            standaloneAndroidMk.contains("LOCAL_MODULE := vdsnode")
        )
        assertTrue(standaloneAndroidMk.contains("LOCAL_MODULE := vdswebres"))
    }

    @Test
    fun directPackagingChecksCancellationBetweenMajorStages() {
        val backgroundManager = File(
            appRoot,
            "src/main/kotlin/com/zfsn/visiodroidstudio/BackgroundBuildManager.kt"
        ).readText()

        assertTrue(apkBuilder.contains("isCancelled: () -> Boolean = { false }"))
        assertTrue(apkBuilder.contains("BuildCancelledException"))
        assertTrue(apkBuilder.windowed("ensureNotCancelled()".length)
            .count { it == "ensureNotCancelled()" } >= 7)
        assertTrue(backgroundManager.contains("isCancelled = { currentSession != sessionId }"))
    }

    @Test
    fun projectMetadataUsesPersistedIconForBothPackagingModes() {
        assertTrue(projectCreator.contains("writeDetailedConfigJson(projectDir, projectId, effectiveConfig, savedIconName, savedSplashPath)"))
        assertTrue(projectCreator.contains("json.put(\"iconPath\",     iconPath)"))
        assertTrue(shellGenerator.contains("config.iconPath.ifBlank { readProjectString(projectDir, \"iconPath\").orEmpty() }"))
        assertFalse(apkBuilder.contains("dir.name.startsWith(\"mipmap\")"))
    }

    @Test
    fun directPackagingPatchesInstalledVersionMetadata() {
        assertTrue(apkBuilder.contains("versionName = config.versionName"))
        assertTrue(apkBuilder.contains("versionCode = config.versionCode"))
        assertTrue(apkBuilder.contains("content.replace(Regex(\"android:versionName="))
        assertTrue(apkBuilder.contains("content.replace(Regex(\"android:versionCode="))
        assertTrue(apkBuilder.contains("BinaryAxmlPatcher.readManifestVersion"))
        assertTrue(apkBuilder.contains("AndroidManifest 版本修补失败"))
    }

    @Test
    fun directPackagingRemovesBuildEnvironmentsAndCompressesNativeLibraries() {
        listOf("build-env", "build-work", ".gradle", ".kotlin").forEach { excluded ->
            assertTrue("Missing package exclusion for $excluded", apkBuilder.contains("\"$excluded\""))
        }
        assertFalse(apkBuilder.contains("val useStored = ext == \"so\""))
    }

    @Test
    fun directPackagingRemovesDisabledPhpRuntimeFromInheritedShell() {
        assertTrue(apkBuilder.contains("cleanupDisabledPhpRuntime(unpackedDir)"))
        assertTrue(apkBuilder.contains("file.name.startsWith(\"libphp\")"))
        assertTrue(apkBuilder.contains("PHP_LIB_ZIP_ASSET"))
        assertTrue(apkBuilder.contains("PHP_INI_ASSET"))
    }

    @Test
    fun jexlInitializationIsLazyAndReportsRootCause() {
        assertTrue(jexlEngine.contains("by lazy(LazyThreadSafetyMode.SYNCHRONIZED)"))
        val jexlBridge = androidBridge.substringAfter("fun runJexl(").substringBefore("fun destroyJexlEngine()")
        assertTrue(jexlBridge.contains("rootCauseMessage(e)"))
        assertFalse(jexlBridge.contains("执行调度异常: ${'$'}{e.message}"))
        assertTrue(jexlBridge.contains("future.get(SCRIPT_TIMEOUT_SECONDS, TimeUnit.SECONDS)"))
        assertTrue(jexlBridge.contains("future.cancel(true)"))
        assertFalse(jexlBridge.contains("FutureTask"))
        assertTrue(jexlBridge.contains("lastJexlInitializationError"))
    }

    @Test
    fun nativeBridgeAssetIsBundledWithShellSourceTemplate() {
        val asset = File(appRoot, "src/main/assets/shell-source/app/src/main/assets/native-bridge.js")
        assertTrue("native-bridge.js missing", asset.isFile)
        val script = asset.readText()
        assertTrue(script.contains("window.VDSNative"))
        assertTrue(script.contains("VDSNativeHost"))
        assertTrue(script.contains("NATIVE_MODULE_UNAVAILABLE"))
    }

    @Test
    fun apkBuilderPrunesUnusedAbisAfterLibraryInjection() {
        assertTrue(apkBuilder.contains("fun pruneUnusedNativeAbis("))
        assertTrue(apkBuilder.contains("retainedAbis"))
    }
}
