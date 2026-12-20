package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Task9SecurityHardeningSourceTest {
    private val app = File(requireNotNull(System.getProperty("user.dir")))
    private val project = requireNotNull(requireNotNull(requireNotNull(app.parentFile).parentFile).parentFile)
    private val embedded = File(app, "src/main/assets/shell-source/app/src/main")
    private val standalone = TestLayout.resolve("standalone-shell/shell-source-standalone/shell/app")

    private fun embeddedSource(name: String) =
        File(embedded, "kotlin/com/example/mycompose/shell/$name").readText()

    private fun standaloneSource(name: String) =
        File(standalone, "src/main/kotlin/com/example/mycompose/shell/$name").readText()

    private fun shellSources() = listOf(embeddedSource("MainActivity.kt"), standaloneSource("MainActivity.kt"))

    @Test
    fun containerFailuresExposeConcreteDiagnostics() {
        val main = embeddedSource("MainActivity.kt")
        assertTrue(main.contains("PROTECTED_RESOURCE_CONTAINER_UNAVAILABLE\\n"))
        assertTrue(main.contains("DexWebResources.CONTAINER_VERSION"))
        assertTrue(main.contains("NativeWebResources.diagnostics()"))
        assertTrue(main.contains("android.os.Build.SUPPORTED_ABIS.joinToString"))

        val native = embeddedSource("NativeWebResources.kt")
        assertTrue(native.contains("val loadError: String?"))
        assertTrue(native.contains("val enabledFlag: Boolean?"))
        assertTrue(native.contains("fun diagnostics(): String"))
    }

    @Test
    fun configCarrierIsEmbeddedAndCachedPrivately() {
        val generator = File(app, "src/main/kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt").readText()
        assertTrue(generator.contains("embedConfigIntoDex"))
        assertTrue(generator.contains("object EmbeddedConfig"))
        assertTrue(generator.contains("carrier.delete()"))

        val main = embeddedSource("MainActivity.kt")
        assertTrue(main.contains("parseEmbeddedConfigEnvelope"))
        assertTrue(main.contains("File(context.filesDir, \".vds\")"))
        assertTrue(main.contains("EmbeddedConfig.read()"))
    }

    @Test
    fun protectedConfigAndIntegrityFailuresAreFailClosed() {
        listOf(embeddedSource("MainActivity.kt"), standaloneSource("MainActivity.kt")).forEach { source ->
            assertTrue(source.contains("version == 3"))
            assertFalse(source.contains("version >= 3"))
            assertTrue(source.contains("CONFIG_INTEGRITY_MANIFEST_MISSING"))
            assertTrue(source.contains("INTEGRITY_MANIFEST_INVALID"))
            assertTrue(source.contains("SECURITY_SIGNATURE_READ_FAILED"))
            assertTrue(source.contains("required = shellConfig.protectionEnabled"))
            assertTrue(source.contains("MessageDigest.isEqual"))
            assertTrue(source.contains("digestStream"))
        }
    }

    @Test
    fun transientSecretsAndProvidersHaveExplicitCleanupContracts() {
        shellSources().forEach { source ->
            assertTrue(source.contains("class ProtectedWebResourceProvider") && source.contains("fun destroy()"))
            assertTrue(source.contains("rootKey.fill(0)"))
            assertTrue(source.contains("buildKey.fill(0)"))
            assertTrue(source.contains("keyShare.fill(0)"))
            assertTrue(source.contains("protectedProvider?.destroy()"))
            assertTrue(source.contains("assetDecryptor?.destroy()"))
            assertTrue(source.contains("plain.fill(0)"))
            assertTrue(source.contains("keyMaterialChars.fill('\\u0000')"))
        }
    }

    @Test
    fun v6ResourceContainerBindsTamperResistantMetadataWithoutRuntimeIdentityCoupling() {
        val generator = File(app, "src/main/kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt").readText()
        assertTrue(generator.contains("RESOURCE_CONTAINER_VERSION = 6"))
        assertTrue(generator.contains("val buildId = ByteArray(32).also { SecureRandom().nextBytes(it) }"))
        assertTrue(generator.contains("\"buildId\""))
        assertTrue(generator.contains("buildProtectedWebResources(files, key, buildId, signingFingerprint, packageName, \"DEX\")"))
        assertTrue(generator.contains("vds-web-resource-v6:root:\$buildIdHex:\$domain"))
        assertFalse(generator.contains("boundFingerprint"))
        assertTrue(generator.contains("vds-web-resource-v6:path:"))
        assertTrue(generator.contains("vds-web-resource-v6:chunk:"))
        assertTrue(generator.contains("vds-web-resource-v6:aad:\$RESOURCE_CONTAINER_VERSION:\$buildIdHex:\$domain:\$pathHash:\$chunkIndex:\${plain.size}"))
        assertTrue(generator.contains("ByteArray(12).also { SecureRandom().nextBytes(it) }"))
        assertTrue(generator.contains("GCMParameterSpec(128, randomNonce)"))
        assertTrue(generator.contains("cipher.updateAAD(aad)"))
        assertTrue(generator.contains("buildId.fill(0)"))

        shellSources().forEach { source ->
            assertTrue(source.contains("RESOURCE_CONTAINER_VERSION = 6"))
            assertTrue(source.contains("require(containerVersion == RESOURCE_CONTAINER_VERSION)"))
            assertTrue(source.contains("container.getString(\"buildId\")"))
            assertTrue(source.contains("require(buildId.length == 64"))
            assertTrue(source.contains("vds-web-resource-v6:root:\$buildId:\$domain"))
            assertTrue(source.contains("vds-web-resource-v6:path:"))
            assertTrue(source.contains("vds-web-resource-v6:chunk:"))
            assertTrue(source.contains("vds-web-resource-v6:aad:\$containerVersion:\$buildId:\$domain:\${entry.hash}:\$partIndex:\${encrypted.size - 16}"))
            assertTrue(source.contains("GCMParameterSpec(128, nonce)"))
            assertTrue(source.contains("cipher.updateAAD(aad)"))
            assertTrue(source.contains("PROTECTED_RESOURCE_METADATA_INVALID"))
        }
    }

    @Test
    fun dexAndSoModesCannotDisableContainerIntegrityChecks() {
        shellSources().forEach { source ->
            assertTrue(source.contains("protectedResourceMode"))
            assertTrue(source.contains("shellConfig.integrityCheck || protectedResourceMode"))
            assertTrue(source.contains("verifyContainerIntegrity()"))
            assertTrue(source.contains("PROTECTED_RESOURCE_INTEGRITY_FAILED"))
            assertTrue(source.contains("PROTECTED_RESOURCE_CONTAINER_UNAVAILABLE"))
        }
    }

    @Test
    fun signatureAndEnvelopeValidationUseStrictFailClosedChecks() {
        shellSources().forEach { source ->
            assertTrue(source.contains("MessageDigest.isEqual(actual.lowercase().toByteArray"))
            assertTrue(source.contains("PROTECTED_RESOURCE_CONTAINER_VERSION_INVALID"))
        }
        val localServer = embeddedSource("LocalServer.kt")
        assertTrue(localServer.contains("BUNDLED_ENVELOPE_VERSION_UNSUPPORTED"))
        assertTrue(localServer.contains("require(envelopeVersion == 0 || envelopeVersion == 1)"))
    }

    @Test
    fun resourceCryptoBuffersAreClearedInFinallyBlocks() {
        val generator = File(app, "src/main/kotlin/com/zfsn/visiodroidstudio/ShellSourceProjectGenerator.kt").readText()
        assertTrue(generator.contains("pathKey.fill(0)"))
        assertTrue(generator.contains("chunkKey.fill(0)"))
        assertTrue(generator.contains("plain.fill(0)"))
        assertTrue(generator.contains("randomNonce.fill(0)"))
        assertTrue(generator.contains("encrypted.fill(0)"))

        shellSources().forEach { source ->
            assertTrue(source.contains("pathKey.fill(0)"))
            assertTrue(source.contains("chunkKey.fill(0)"))
            assertTrue(source.contains("nonce.fill(0)"))
            assertTrue(source.contains("encrypted.fill(0)"))
            assertTrue(source.contains("compressed.fill(0)"))
            assertTrue(source.contains("plainChunks.forEach { it.fill(0) }"))
        }
    }

    @Test
    fun phpPlaintextSessionsAreClearedAtBothLifecycleEdges() {
        listOf(embeddedSource("MainActivity.kt"), standaloneSource("MainActivity.kt")).forEach { source ->
            assertTrue(source.contains("cleanupPhpRuntimeSessions(sessionsRoot)"))
            assertTrue(source.contains("cleanupPhpRuntimeSessions(File(filesDir, \"www/php_runtime_sessions\"))"))
            assertTrue(source.contains("phpRuntimeDir?.let"))
            assertTrue(source.contains("secureCleanupPhpRuntimeSession(dir)"))
        }
    }

    @Test
    fun nativeBuildsUseEquivalentHardeningFlags() {
        val files = listOf(
            File(app, "src/main/cpp/CMakeLists.txt"),
            File(embedded, "cpp/CMakeLists.txt"),
            File(standalone, "src/main/cpp/CMakeLists.txt"),
            File(app, "src/main/cpp/Android.mk"),
            File(embedded, "cpp/Android.mk"),
            File(standalone, "src/main/cpp/Android.mk")
        )
        files.forEach { file ->
            val source = file.readText()
            assertTrue(file.path, source.contains("-fvisibility=hidden"))
            assertTrue(file.path, source.contains("-fstack-protector-strong"))
            assertTrue(file.path, source.contains("-D_FORTIFY_SOURCE=2"))
            assertTrue(file.path, source.contains("-ffunction-sections"))
            assertTrue(file.path, source.contains("-fdata-sections"))
            assertTrue(file.path, source.contains("-Wl,-z,relro"))
            assertTrue(file.path, source.contains("-z,now"))
            assertTrue(file.path, source.contains("-z,noexecstack"))
            assertTrue(file.path, source.contains("--gc-sections"))
            assertTrue(file.path, source.contains("--exclude-libs,ALL"))
            assertTrue(file.path, source.contains("--strip-all") || source.contains("-s"))
        }
    }

    @Test
    fun embeddedAndStandaloneSecuritySourcesRemainIdentical() {
        listOf("MainActivity.kt", "PHPServerHelper.kt").forEach { name ->
            assertEquals(name, embeddedSource(name), standaloneSource(name))
        }
    }
}
