package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class Task45PackagingContractTest {
    private val root = File(System.getProperty("user.dir"))
    private fun source(name: String) = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/$name").readText()
    private fun assetSource(name: String) = File(root, "src/main/assets/shell-source/app/src/main/kotlin/com/example/mycompose/shell/$name").readText()

    @Test
    fun phpAndNodeUseAssetsWhileDexAndSoRemainApkOnly() {
        listOf(ProjectType.PHP, ProjectType.NODEJS).forEach { type ->
            val capabilities = PackagingCapabilities.forProjectType(type)
            assertTrue(capabilities.assetsProtection)
            assertFalse(capabilities.dexProtection)
            assertFalse(capabilities.soProtection)
        }
        val apk = PackagingCapabilities.forProjectType(ProjectType.APK)
        assertTrue(apk.dexProtection)
        assertTrue(apk.soProtection)
    }

    @Test
    fun bothPackagersUseRepositoryAndPhpAssetDirectory() {
        val ordinary = source("ApkBuilder.kt")
        val compiled = source("ShellSourceProjectGenerator.kt")
        assertTrue(ordinary.contains("PhpRuntimeRepository"))
        assertTrue(ordinary.contains("requirePrepared"))
        assertTrue(compiled.contains("requirePrepared"))
        listOf(ordinary, compiled).forEach { text ->
            assertTrue(text.contains("PhpRuntimeRepository"))
            assertFalse(text.contains("assets.open(\"lib.zip\")"))
            assertFalse(text.contains("context.assets.open(\"php/lib.zip\")"))
        }
    }

    @Test
    fun allNewConfigCarriersUseV3ProtectionProcessorAndBuildFailuresAreFatal() {
        val ordinary = source("ApkBuilder.kt")
        val compiled = source("ShellSourceProjectGenerator.kt")
        assertTrue(ordinary.contains("ProtectionProcessor.applyConfigObfuscate"))
        assertFalse(ordinary.contains("writeLegacyConfigCarrier"))
        assertTrue(compiled.contains("ProtectionProcessor.applyConfigObfuscate"))
        assertFalse(compiled.contains("_v\":2"))
        assertFalse(ordinary.contains("Logger.w(\"写入 protection 运行时字段失败"))
        assertFalse(ordinary.contains("sigFingerprint\"),  \"0\".repeat(64)"))
        assertTrue(compiled.contains("prot.put(\"signatureVerify\", true)"))
        assertTrue(compiled.contains("prot.put(\"sigFingerprint\", signingFingerprint)"))
    }

    @Test
    fun shellConfigAndRuntimeFailuresAreFailClosed() {
        val embedded = assetSource("MainActivity.kt")
        val standalone = TestLayout.resolve("../../../standalone-shell/shell-source-standalone/shell/app/src/main/kotlin/com/example/mycompose/shell/MainActivity.kt")
            .canonicalFile.readText()
        listOf(embedded, standalone).forEach { shell ->
            val configDecoder = shell.substringAfter("private fun decodeConfigIfNeeded").substringBefore("private fun ", missingDelimiterValue = shell)
            assertTrue(shell.contains("ShellConfigLoadException"))
            assertTrue(shell.contains("SECURITY_SIGNATURE_READ_FAILED"))
            assertTrue(shell.contains("SECURITY_SIGNATURE_FINGERPRINT_INVALID"))
            assertTrue(shell.contains("serverReady = false"))
            assertTrue(shell.contains("NODE:START_FAILED"))
            assertFalse(shell.contains("org.json.JSONObject(raw)\n    }"))
            assertFalse(shell.contains("developmentConfig"))
            assertFalse(shell.contains("allowLegacy"))
            assertFalse(configDecoder.contains("version >= 2"))
            assertTrue(configDecoder.contains("version == 3"))
            assertTrue(shell.contains("CONFIG_CARRIER_MAGIC"))
        }
    }

    @Test
    fun signingFingerprintAndPhpPreviewUseSharedSources() {
        val fingerprint = source("SigningCertificateFingerprint.kt")
        val ordinary = source("ApkBuilder.kt")
        val compiled = source("ShellSourceProjectGenerator.kt")
        val preview = source("ui/editor/php/PHPServerHelper.kt")
        val buildScreen = source("ApkBuildScreen.kt")
        assertTrue(fingerprint.contains("certificate.encoded"))
        assertTrue(fingerprint.contains("MessageDigest.getInstance(\"SHA-256\")"))
        assertTrue(ordinary.contains("SigningCertificateFingerprint.fromKeystore"))
        assertTrue(compiled.contains("SigningCertificateFingerprint.fromKeystore"))
        assertTrue(preview.contains("requirePrepared"))
        assertTrue(preview.contains("PhpRuntimeInstaller.install"))
        assertFalse(preview.contains("assets.open(\"php/"))
        assertTrue(buildScreen.contains("cachedRuntimeOrNull()?.length()"))
    }

    @Test
    fun runtimeInstallMarkersAreStructuredAndComparedExactly() {
        val installer = source("PhpRuntimeInstaller.kt")
        val embedded = assetSource("PHPServerHelper.kt")
        val standalone = TestLayout.resolve("../../../standalone-shell/shell-source-standalone/shell/app/src/main/kotlin/com/example/mycompose/shell/PHPServerHelper.kt")
            .canonicalFile.readText()

        listOf(installer, embedded, standalone).forEach { runtime ->
            assertTrue(runtime.contains("runtimeSha") || runtime.contains("PhpRuntimeVersion.SHA256"))
            assertTrue(runtime.contains("assetStamp"))
            assertTrue(runtime.contains("runtimeSha") || runtime.contains("sha256"))
            assertTrue(runtime.contains("archiveLength"))
            assertTrue(runtime.contains("appVersion"))
            assertTrue(runtime.contains("lib/libandroid-support.so"))
            assertFalse(runtime.contains("readText().contains(assetStamp"))
        }
        assertTrue(embedded.contains("previous.deleteRecursively()"))
        assertTrue(standalone.contains("previous.deleteRecursively()"))
    }

    @Test
    fun apkVerifierFailuresAreFatalAndActualSchemesAreReported() {
        val apkBuilder = source("ApkBuilder.kt")
        assertTrue(apkBuilder.contains("require(result.isVerified)"))
        assertTrue(apkBuilder.contains("verifyApkSignature(signedApk)"))
        assertTrue(apkBuilder.contains("result.isVerified"))
        assertFalse(apkBuilder.contains("APK 签名方案与选择不一致"))
        assertFalse(apkBuilder.contains("\"验证异常: ${'$'}{e.message}\""))
    }

    @Test
    fun dexAndSoV6KeepCryptographicIntegrityWithoutRuntimeIdentityBinding() {
        val generator = source("ShellSourceProjectGenerator.kt")
        val embedded = assetSource("MainActivity.kt")
        val standalone = TestLayout.resolve("../../../standalone-shell/shell-source-standalone/shell/app/src/main/kotlin/com/example/mycompose/shell/MainActivity.kt")
            .canonicalFile.readText()

        assertTrue(generator.contains("vds-web-resource-v6:root:${'$'}buildIdHex:${'$'}domain"))
        assertTrue(generator.contains("vds-web-resource-v6:aad:${'$'}RESOURCE_CONTAINER_VERSION:${'$'}buildIdHex:${'$'}domain"))
        assertFalse(generator.contains("boundFingerprint"))
        listOf(embedded, standalone).forEach { shell ->
            assertTrue(shell.contains("vds-web-resource-v6:root:${'$'}buildId:${'$'}domain"))
            assertTrue(shell.contains("vds-web-resource-v6:path:${'$'}domain:${'$'}path"))
            assertTrue(shell.contains("vds-web-resource-v6:chunk:${'$'}domain"))
            assertTrue(shell.contains("PROTECTED_RESOURCE_LENGTH_INVALID"))
            assertTrue(shell.contains("AES/GCM/NoPadding"))
            assertFalse(shell.contains("PROTECTED_RESOURCE_SIGNING_IDENTITY_INVALID"))
            assertFalse(shell.contains("PROTECTED_RESOURCE_PACKAGE_IDENTITY_INVALID"))
        }
    }
}
