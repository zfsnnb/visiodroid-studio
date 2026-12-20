package com.zfsn.visiodroidstudio

import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Task3PackagingSigningSourceTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val sourceRoot = File(appRoot, "src/main/kotlin/com/zfsn/visiodroidstudio")
    private val template = File(appRoot, "src/main/assets/shell-source/app/build.gradle.kts").readText()

    @Test
    fun generatedSigningConfigAppliesEverySelectedSchemeAndValidatesFields() {
        ApkSigningScheme.values().forEach { scheme ->
            val patched = patchAndValidateSigningConfig(template, scheme)

            assertTrue(patched.contains("enableV1Signing = ${scheme.v1}"))
            assertTrue(patched.contains("enableV2Signing = ${scheme.presetV2}"))
            assertTrue(patched.contains("enableV3Signing = ${scheme.presetV3}"))
        }
        assertTrue(template.contains("buildTypes.configureEach"))
        assertTrue(template.contains("signingConfig = signingConfigs.getByName(\"release\")"))
    }

    @Test
    fun malformedSigningTemplateFailsBeforeGradleExecution() {
        val malformed = template.replace("enableV3Signing = true", "")
        val result = runCatching { patchAndValidateSigningConfig(malformed, ApkSigningScheme.V1_V2_V3) }

        assertTrue(result.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun signingValidationRejectsCommentOnlyBindingAndUnboundBuildTypes() {
        val configureEachBlock = """
    buildTypes.configureEach {
        signingConfig = signingConfigs.getByName("release")
    }
"""
        val commentOnly = template.replace(
            configureEachBlock,
            "    // buildTypes.configureEach { signingConfig = signingConfigs.getByName(\"release\") }\n"
        )
        val unboundDebug = template.replace(configureEachBlock, "")

        assertTrue(runCatching { patchAndValidateSigningConfig(commentOnly, ApkSigningScheme.V1_V2_V3) }.exceptionOrNull() is IllegalStateException)
        assertTrue(runCatching { patchAndValidateSigningConfig(unboundDebug, ApkSigningScheme.V1_V2_V3) }.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun releaseSigningPrefersExternalMaterialAndSupportsAndroidIdeFallback() {
        val gradle = File(appRoot, "build.gradle.kts").readText()

        assertTrue(gradle.contains("VDS_RELEASE_STORE_FILE"))
        assertTrue(gradle.contains("VDS_RELEASE_STORE_PASSWORD"))
        assertTrue(gradle.contains("VDS_RELEASE_KEY_ALIAS"))
        assertTrue(gradle.contains("VDS_RELEASE_KEY_PASSWORD"))
        assertTrue(gradle.contains("GradleException"))
        assertTrue(gradle.contains("debug signing materials"))
        assertTrue(gradle.contains("val localStore = debugKeystoreFile()"))
        assertTrue(gradle.contains("if (localStore.isFile)"))
        assertTrue(gradle.contains("release signing materials must be configured in local.properties or Gradle properties"))
    }

    @Test
    fun shellTemplateSigningDefaultsToBundledDebugP12() {
        assertTrue(template.contains("vdsSigningStoreFile = rootProject.file(\"debug.p12\")"))
        assertTrue(template.contains("storeType = \"PKCS12\""))
        assertTrue(template.contains("storePassword = \"123456\""))
        assertTrue(template.contains("keyAlias = \"123456\""))
        assertTrue(template.contains("keyPassword = \"123456\""))
        assertFalse(template.contains("vds-signing.properties"))
        assertFalse(template.contains("requireSigningProperty"))
    }

    @Test
    fun screensAndPackagersUseSharedCapabilities() {
        listOf(
            "ProjectConfigScreen.kt",
            "ApkBuildScreen.kt",
            "ui/editor/VisualConfigScreen.kt",
            "ApkBuilder.kt",
            "ShellSourceProjectGenerator.kt"
        ).forEach { relativePath ->
            val source = File(sourceRoot, relativePath).readText()
            assertTrue("$relativePath must use shared capabilities", source.contains("PackagingCapabilities.forProjectType"))
        }

        val visualConfig = File(sourceRoot, "ui/editor/VisualConfigScreen.kt").readText()
        assertTrue(visualConfig.contains("visible = PackagingCapabilities.forProjectType(projectType).let"))

        val projectConfig = File(sourceRoot, "ProjectConfigScreen.kt").readText()
        val projectSourceSection = projectConfig.substringAfter("private fun ProjectSourceSection")
            .substringBefore("private fun SdkTextField")
        assertTrue(projectSourceSection.contains("visible = PackagingCapabilities.forProjectType(state.selectedProjectType).let"))
        val featureSection = projectConfig.substringAfter("private fun FeatureSwitchesSection")
        assertTrue(featureSection.contains("visible = PackagingCapabilities.forProjectType(state.selectedProjectType).assetsProtection"))
    }

    @Test
    fun ordinaryPackagingReceivesTheSelectedSigningEnum() {
        val backgroundManager = File(sourceRoot, "BackgroundBuildManager.kt").readText()
        val apkBuilder = File(sourceRoot, "ApkBuilder.kt").readText()

        assertTrue(backgroundManager.contains("signingScheme = request.signingScheme"))
        assertTrue(apkBuilder.contains("signingScheme: ApkSigningScheme"))
        assertFalse(backgroundManager.contains("v2Enabled = request.signingScheme.presetV2"))
    }

    @Test
    fun projectCreationCarriesPackagingAndAssetsProtectionForEveryType() {
        val source = File(sourceRoot, "ProjectConfigScreen.kt").readText()
        val builder = source.substringAfter("private fun buildProjectInfo(").substringBefore("private fun ProjectConfigState.isApkFeatureEnabled")
        val php = builder.substringAfter("ProjectType.PHP ->").substringBefore("ProjectType.APK ->")
        val apk = builder.substringAfter("ProjectType.APK ->").substringBefore("ProjectType.NODEJS ->")
        val node = builder.substringAfter("ProjectType.NODEJS ->")
        val web = builder.substringAfter("ProjectType.WEB ->").substringBefore("ProjectType.PHP ->")

        listOf("PHP" to php, "APK" to apk, "NODEJS" to node, "WEB" to web).forEach { (type, branch) ->
            assertTrue("$type must persist packaging mode", branch.contains("packagingMode = packagingMode"))
            assertTrue("$type must persist normalized resource mode", branch.contains("resourceMode = c.resourceMode"))
            assertTrue("$type must persist protection state", branch.contains("enablePackageProtection = c.enablePackageProtection && protectionSupported"))
            assertTrue("$type must persist protection options", branch.contains("protectionOptions = if (c.enablePackageProtection && protectionSupported) c.protectionOptions"))
            assertTrue("$type must keep runtime detection options", branch.contains("else ProtectionOption.runtimeDetectionOptions(c.protectionOptions)"))
        }
        assertFalse(php.contains("enablePackageProtection = false"))
        assertFalse(node.contains("enablePackageProtection = false"))

        val creator = File(sourceRoot, "ProjectCreator.kt").readText()
        assertTrue(creator.contains("\"enablePackageProtection\" to config.enablePackageProtection"))
        assertTrue(creator.contains("\"protectionOptions\" to config.protectionOptions.map { it.name }.sorted()"))
        val detailedWriter = creator.substringAfter("private fun writeDetailedConfigJson").substringBefore("private fun ShellSecurityPolicy.toJson")
        assertTrue(detailedWriter.contains("PackagingConfigCodec.writeInto"))
        assertTrue(detailedWriter.contains("json.put(\"protectionOptions\""))
        val webWriter = detailedWriter.substringAfter("ProjectType.WEB ->").substringBefore("ProjectType.APK, ProjectType.PHP ->")
        assertTrue(webWriter.contains("json.put(\"packageProtection\""))
    }

    @Test
    fun visualConfigPersistsPackagingAndAssetsProtectionForAllTypes() {
        val source = File(sourceRoot, "ui/editor/VisualConfigScreen.kt").readText()
        val writer = source.substringAfter("private fun buildConfigJson").substringBefore("private fun buildProjectJson")
        val projectWriter = source.substringAfter("private fun buildProjectJson").substringBefore("// ══════════════════════════════════════════════════════════════════\n//  主屏幕")

        assertFalse(writer.contains("if (projectType != ProjectType.WEB) {\n        json.put(\"webSourcePath\""))
        assertFalse(writer.contains("if (projectType != ProjectType.WEB && projectType != ProjectType.NODEJS)"))
        assertTrue(writer.contains("json.put(\"packageProtection\", prot)"))
        assertTrue(projectWriter.contains("PackagingConfigCodec.writeInto"))
        assertTrue(projectWriter.contains("json.put(\"protectionOptions\""))

        val packagingUi = source.substringAfter("title = \"打包目录与入口文件\"").substringBefore("// ── 2.")
        assertTrue(packagingUi.contains("if (projectType == ProjectType.APK)"))
        assertFalse(packagingUi.contains("暂不支持写入 dex"))
        assertFalse(packagingUi.contains("暂不支持写入 so"))
        assertTrue(source.contains("visible = PackagingCapabilities.forProjectType(projectType).assetsProtection"))
    }

    @Test
    fun ordinaryWebVisualConfigShowsOnlyBasicFieldsAndPreservesHiddenJson() {
        val source = File(sourceRoot, "ui/editor/VisualConfigScreen.kt").readText()
        val writer = source.substringAfter("private fun buildConfigJson").substringBefore("private fun buildProjectJson")
        val projectWriter = source.substringAfter("private fun buildProjectJson").substringBefore("// ══════════════════════════════════════════════════════════════════\n//  主屏幕")
        val content = source.substringAfter("// ── 项目类型横幅").substringBefore("} // end Column")

        assertTrue(writer.contains("existingJson(file)"))
        assertTrue(writer.contains("if (projectType == ProjectType.WEB)"))
        assertTrue(writer.contains("return updateWebBasicFields"))
        assertTrue(projectWriter.contains("existingJson(file)"))
        assertTrue(projectWriter.contains("return updateWebBasicFields"))
        val save = source.substringAfter("fun save() {").substringBefore("Box(Modifier.fillMaxSize())")
        assertTrue(save.contains("projectType == ProjectType.WEB -> existingReference"))
        assertTrue(save.indexOf("projectType == ProjectType.WEB -> existingReference") < save.indexOf("ProjectSigningCredentialStore.store"))
        assertTrue(content.contains("val showShellSections = projectType != ProjectType.WEB"))
        assertTrue(content.indexOf("if (showShellSections)") < content.indexOf("title = \"品牌资源\""))
        assertTrue(content.substringBefore("if (showShellSections)").contains("label = \"项目名称\""))
        assertTrue(content.substringBefore("if (showShellSections)").contains("label = \"版本名称\""))
    }

    @Test
    fun configReturnUsesSilentSyncAndSortPreservesAnchorsInBothLayouts() {
        val projectList = File(sourceRoot, "ui/screens/ProjectListScreen.kt").readText()
        val closeConfig = projectList.substringAfter("fun closeConfig()").substringBefore("fun deleteSingleProject")
        val applySort = projectList.substringAfter("fun applySort(order: SortOrder)").substringBefore("var pinnedPaths")

        assertTrue(projectList.contains("onSilentSyncProjects: () -> Unit"))
        assertTrue(closeConfig.contains("iconRefreshKey++"))
        assertTrue(closeConfig.contains("onSilentSyncProjects()"))
        assertFalse(closeConfig.contains("onRefreshProjects()"))
        assertTrue(applySort.contains("ProjectLayoutMode.LIST -> listState.firstVisibleItemIndex"))
        assertTrue(applySort.contains("ProjectLayoutMode.CARD -> gridState.firstVisibleItemIndex"))
        assertTrue(applySort.contains("PositionRequest.PreserveAfterSort"))
        assertFalse(applySort.contains("ResetAfterSort"))
        assertFalse(projectList.contains("scrollToItem(0)"))
        assertTrue(Regex("key = \\{ project -> project.path \\}").findAll(projectList).count() >= 2)
        assertTrue(Regex("Modifier\\.animateItem\\(").findAll(projectList).count() >= 2)
    }

    @Test
    fun standaloneAndGeneratedProjectsBindEveryBuildTypeAtFinalBoundary() {
        val repositoryRoot = appRoot.parentFile.parentFile.parentFile
        val standalone = TestLayout.resolve("standalone-shell/shell-source-standalone/shell/app/build.gradle.kts").readText()
        assertTrue(standalone.contains("buildTypes.configureEach"))
        assertTrue(standalone.substringAfter("buildTypes.configureEach").contains("signingConfig = signingConfigs.getByName(\"release\")"))
        patchAndValidateSigningConfig(standalone, ApkSigningScheme.V1_V2_V3)

        val generator = File(sourceRoot, "ShellSourceProjectGenerator.kt").readText()
        val ensureProject = generator.substringAfter("suspend fun ensureProject(").substringBefore("private fun privateGeneratedProjectDir")
        assertTrue(ensureProject.indexOf("patchSigningScheme(generatedDir, signingScheme)") > ensureProject.indexOf("syncWebResources("))
        assertTrue(ensureProject.split("patchSigningScheme(generatedDir, signingScheme)").size - 1 == 1)
    }

    @Test
    fun compilePackagingPreparesSelectedProjectKeystoreWithoutLoggingCredentials() {
        val generator = File(sourceRoot, "ShellSourceProjectGenerator.kt").readText()
        val signingConfig = File(sourceRoot, "ProjectSigningConfig.kt").readText()
        val gradleBuilder = File(sourceRoot, "GradleProjectBuilder.kt").readText()
        val gradleTemplate = File(appRoot, "src/main/assets/shell-source/app/build.gradle.kts").readText()

        assertTrue(signingConfig.contains("ProjectSigningCredentialStore.load"))
        assertTrue(generator.contains("prepareGeneratedSigning(context, projectDir, generatedDir, effectiveConfig)"))
        assertTrue(generator.contains("config.customSigningConfigOrNull(context, projectDir)"))
        assertTrue(generator.contains(".vds/signing.keystore"))
        assertTrue(generator.contains("patchGeneratedSigningValues"))
        assertTrue(generator.contains("File(generatedDir, \"debug.p12\")"))
        assertTrue(generator.contains("\"123456\""))
        assertFalse(gradleTemplate.contains("vds-signing.properties"))
        assertTrue(gradleTemplate.contains("debug.p12"))
        assertFalse(gradleBuilder.contains("keystoreStorePwd"))
        assertFalse(gradleBuilder.contains("keystoreKeyPwd"))
    }

    @Test
    fun defaultSigningIsStableSharedAndGeneratedProjectUsesTheSameSigner() {
        val apkBuilder = File(sourceRoot, "ApkBuilder.kt").readText()
        val generator = File(sourceRoot, "ShellSourceProjectGenerator.kt").readText()
        val defaultSigning = File(sourceRoot, "DefaultSigningManager.kt").readText()

        assertTrue(defaultSigning.contains("File(context.filesDir, DEFAULT_SIGNING_RELATIVE_PATH)"))
        assertTrue(defaultSigning.contains("context.assets.open(DEFAULT_SIGNING_ASSET_PATH)"))
        assertTrue(defaultSigning.contains("generatePkcs12"))
        assertTrue(defaultSigning.contains("if (target.isFile)"))
        assertTrue(defaultSigning.contains("SigningKeystoreValidator.validate"))
        assertTrue(defaultSigning.contains("StandardCopyOption.ATOMIC_MOVE"))

        val signerResolver = apkBuilder.substringAfter("private fun resolveSigningConfig(")
            .substringBefore("private fun signApk(")
        assertTrue(signerResolver.contains("config.customSigningConfigOrNull(context, projectDir)"))
        assertTrue(signerResolver.contains("DefaultSigningManager.resolve(context)"))

        val signApk = apkBuilder.substringAfter("private fun signApk(")
            .substringBefore("private fun verifyApkSignature")
        val fingerprint = apkBuilder.substringAfter("private fun computeSigningCertificateFingerprint")
            .substringBefore("\n}")
        assertTrue(signApk.contains("resolveSigningConfig(context, projectDir, config)"))
        assertTrue(fingerprint.contains("resolveSigningConfig(context, projectDir, config)"))
        assertTrue(generator.contains("SigningCertificateFingerprint.fromKeystore(keystore, \"123456\", \"123456\")"))
        assertTrue(generator.contains("SigningCertificateFingerprint.fromKeystore(keystore, custom.storePassword, custom.alias)"))
        assertFalse(generator.contains("writeGeneratedSigningConfig"))
        assertFalse(apkBuilder.contains("未配置项目签名凭据，请先在项目配置中选择 Keystore"))
        assertTrue(defaultSigning.contains("private fun existingConfig(file: File)"))
        assertTrue(defaultSigning.contains("runCatching { validatedConfig(file) }.getOrElse { bundledConfig(file) }"))
    }

    @Test
    fun generatedDefaultSigningMaterialIsAValidPkcs12Keystore() {
        val keystore = createTempDirectory("vds-default-signing-").resolve("default.p12").toFile()

        DefaultSigningManager.generatePkcs12ForTest(keystore)

        SigningKeystoreValidator.validate(
            keystore,
            DefaultSigningManager.DEFAULT_PASSWORD_FOR_TEST,
            DefaultSigningManager.DEFAULT_ALIAS_FOR_TEST,
            DefaultSigningManager.DEFAULT_PASSWORD_FOR_TEST,
        )
        assertTrue(keystore.isFile && keystore.length() > 0)
    }

    @Test
    fun enabledCustomSigningRemainsFailClosed() {
        val signing = File(sourceRoot, "ProjectSigningConfig.kt").readText()

        assertTrue(signing.contains("if (!enableCustomSignature) return null"))
        assertTrue(signing.contains("throw SigningConfigurationException"))
        assertFalse(signing.contains("getOrNull()"))
    }

    @Test
    fun projectSigningUsesPrivateReferenceAndKeepsSecretsOutOfProjectJson() {
        val store = File(sourceRoot, "ProjectSigningCredentialStore.kt").readText()
        val configData = File(sourceRoot, "ProjectConfigData.kt").readText()
        val creator = File(sourceRoot, "ProjectCreator.kt").readText()
        val visualConfig = File(sourceRoot, "ui/editor/VisualConfigScreen.kt").readText()
        val editor = File(sourceRoot, "ui/editor/EditorScreen.kt").readText()
        val apkBuilder = File(sourceRoot, "ApkBuilder.kt").readText()

        listOf("fun store(", "fun load(", "fun clear(", "AES/GCM/NoPadding", "AndroidKeyStore",
            "canonicalFile", "MAX_KEYSTORE_BYTES", "setReadable(false, false)").forEach { token ->
            assertTrue("credential store must contain $token", store.contains(token))
        }
        assertTrue(configData.contains("val signingReference: String = \"\""))
        assertTrue(creator.contains("ProjectSigningCredentialStore.store"))
        assertTrue(visualConfig.contains("ProjectSigningCredentialStore.store"))
        assertTrue(editor.contains("ProjectSigningCredentialStore.restore"))
        assertTrue(apkBuilder.contains("customSigningConfigOrNull(context, projectDir)"))

        listOf(creator, visualConfig).forEach { writer ->
            val signatureWriter = writer.substringAfter("val sig = JSONObject().apply").substringBefore("json.put(\"signature\"")
            assertTrue(signatureWriter.contains("signingReference"))
            assertTrue(signatureWriter.contains("hasKeystore"))
            assertTrue(signatureWriter.contains("enableCustomSignature"))
            assertFalse(signatureWriter.contains("keystoreStorePwd"))
            assertFalse(signatureWriter.contains("keystoreKeyPwd"))
            assertFalse(signatureWriter.contains("keystoreFileUri"))
        }
    }

    @Test
    fun credentialStoreIsProjectBoundTransactionalAndFailClosed() {
        val store = File(sourceRoot, "ProjectSigningCredentialStore.kt").readText()
        val signing = File(sourceRoot, "ProjectSigningConfig.kt").readText()

        assertTrue(store.contains("sealed interface LoadResult"))
        assertTrue(store.contains("projectId: String"))
        assertFalse(store.contains("projectDir.canonicalFile.path"))
        assertTrue(store.contains("put(\"projectId\""))
        assertTrue(store.contains("metadataProjectId != projectId"))
        assertTrue(store.contains(".commit()"))
        assertTrue(store.contains("ATOMIC_MOVE"))
        assertTrue(store.contains("SigningKeystoreValidator.validate"))
        assertTrue(store.contains("权限设置失败"))
        assertTrue(signing.contains("throw SigningConfigurationException"))
        assertFalse(signing.contains("legacyFile"))
    }

    @Test
    fun restoreSkipsCredentialLookupWhenCustomSignatureIsDisabled() {
        val store = File(sourceRoot, "ProjectSigningCredentialStore.kt").readText()
        val restore = store.substringAfter("fun restore(").substringBefore("fun clear(")

        assertTrue(restore.contains("if (!config.enableCustomSignature) return config"))
        assertTrue(restore.indexOf("if (!config.enableCustomSignature) return config") < restore.indexOf("loadResult("))
        assertTrue(restore.contains("loadResult(context, projectId, config.signingReference)"))
    }

    @Test
    fun productionJsonUsesSharedSanitizerAndPackagingCodec() {
        val sanitizer = File(sourceRoot, "ProjectConfigSigningSanitizer.kt").readText()
        assertTrue(sanitizer.contains("keystoreStorePwd"))
        assertTrue(sanitizer.contains("keystoreKeyPwd"))
        assertTrue(sanitizer.contains("keystoreFileUri"))

        listOf(
            "ProjectCreator.kt",
            "ProjectFileCreator.kt",
            "ui/editor/EditorScreen.kt",
            "ui/editor/VisualConfigScreen.kt"
        ).forEach { relativePath ->
            val source = File(sourceRoot, relativePath).readText()
            assertTrue("$relativePath must sanitize project JSON", source.contains("ProjectConfigSigningSanitizer"))
        }
        val manager = File(sourceRoot, "ProjectManager.kt").readText()
        assertFalse("ProjectManager scans must remain read-only", manager.contains("ProjectConfigSigningSanitizer"))
        listOf("ui/editor/EditorScreen.kt", "ui/editor/VisualConfigScreen.kt").forEach { relativePath ->
            val source = File(sourceRoot, relativePath).readText()
            assertTrue("$relativePath must retain explicit signing migration", source.contains("migrateAndSanitize"))
        }
        listOf("ProjectCreator.kt", "ProjectFileCreator.kt", "ui/editor/VisualConfigScreen.kt").forEach { relativePath ->
            val source = File(sourceRoot, relativePath).readText()
            assertTrue("$relativePath must use production packaging codec", source.contains("PackagingConfigCodec"))
        }
    }

    @Test
    fun backupRulesExcludeSigningMaterial() {
        val manifest = File(appRoot, "src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:fullBackupContent=\"@xml/backup_rules\""))
        assertTrue(manifest.contains("android:dataExtractionRules=\"@xml/data_extraction_rules\""))
        listOf("backup_rules.xml", "data_extraction_rules.xml").forEach { name ->
            val xml = File(appRoot, "src/main/res/xml/$name").readText()
            assertTrue(xml.contains("path=\"signing/\""))
            assertTrue(xml.contains("path=\"project_signing_credentials.xml\""))
        }
    }

    @Test
    fun signingRotationPublishesBothJsonFilesBeforeClearingOldReference() {
        val visualConfig = File(sourceRoot, "ui/editor/VisualConfigScreen.kt").readText()
        val save = visualConfig.substringAfter("fun save() {").substringBefore("Box(Modifier.fillMaxSize())")

        assertTrue(save.contains("AtomicProjectFiles.writePair"))
        assertTrue(save.contains("existingReference"))
        assertTrue(save.contains("published"))
        assertTrue(save.indexOf("AtomicProjectFiles.writePair") < save.lastIndexOf("ProjectSigningCredentialStore.clear"))
        assertTrue(save.contains("ProjectSigningCredentialStore.discard"))
    }

    @Test
    fun legacyMigrationSanitizesBeforeStoreAndMarksRecoveryState() {
        val sanitizer = File(sourceRoot, "ProjectConfigSigningSanitizer.kt").readText()
        val migration = sanitizer.substringAfter("fun migrateAndSanitize")

        assertTrue(migration.contains("credentialStatus"))
        assertTrue(migration.indexOf("AtomicProjectFiles.writePair") < migration.indexOf("ProjectSigningCredentialStore.store"))
        assertTrue(migration.indexOf("sanitize(json)") < migration.indexOf("ProjectSigningCredentialStore.store"))
    }

    @Test
    fun credentialStoreUsesSharedFormatsAndCanClearCorruptMetadataSafely() {
        val store = File(sourceRoot, "ProjectSigningCredentialStore.kt").readText()
        val generated = File(sourceRoot, "ShellSourceProjectGenerator.kt").readText()
        val apkBuilder = File(sourceRoot, "ApkBuilder.kt").readText()

        assertTrue(store.contains("SigningKeystoreValidator.validate"))
        assertTrue(generated.contains("SigningKeystoreValidator.validate"))
        assertTrue(apkBuilder.contains("SigningKeystoreValidator.load"))
        assertFalse(apkBuilder.contains("tryLoadKeyStore"))
        assertTrue(store.contains("fun clear(context: Context, projectId: String"))
        assertFalse(store.substringAfter("fun clear(").substringBefore("private fun copyLimited").contains("loadResult("))
        assertFalse(store.contains("keyPayload"))
        val decrypt = store.substringAfter("private fun decrypt").substringBefore("private fun encryptionKey")
        assertTrue(decrypt.contains("Arrays.fill(combined, 0)"))
        assertTrue(decrypt.contains("Arrays.fill(it, 0)"))
    }

    @Test
    fun everyProductionPackagingReaderAndWriterUsesCodecWithoutRawOverwrite() {
        listOf("ProjectCreator.kt", "ProjectFileCreator.kt", "ui/editor/VisualConfigScreen.kt").forEach { relativePath ->
            val source = File(sourceRoot, relativePath).readText()
            val afterCodec = source.substringAfter("PackagingConfigCodec.writeInto")
            assertFalse("$relativePath overwrites codec packaging fields", afterCodec.contains("put(\"packagingMode\""))
            assertFalse("$relativePath overwrites codec resource fields", afterCodec.contains("put(\"resourceMode\""))
            assertFalse("$relativePath overwrites codec protection field", afterCodec.contains("put(\"enablePackageProtection\""))
        }
        listOf("ui/editor/EditorScreen.kt", "ApkBuildScreen.kt").forEach { relativePath ->
            assertTrue("$relativePath must decode packaging through codec", File(sourceRoot, relativePath).readText().contains("PackagingConfigCodec.readFrom"))
        }
    }

    @Test
    fun controlledSigningTemplatesUseUniqueMarkers() {
        listOf(
            template,
            TestLayout.resolve("standalone-shell/shell-source-standalone/shell/app/build.gradle.kts").readText()
        ).forEach { source ->
            assertTrue(source.split("VDS_SIGNING_FLAGS_START").size == 2)
            assertTrue(source.split("VDS_SIGNING_FLAGS_END").size == 2)
            assertTrue(source.split("VDS_SIGNING_BINDING").size == 2)
        }
    }
}
