package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PackagingConfigCodecTest {
    @Test
    fun jsonRoundTripNormalizesPackagingForEveryProjectType() {
        ProjectType.values().forEach { projectType ->
            listOf(ApkPackagingMode.SHELL, ApkPackagingMode.COMPILE).forEach { packagingMode ->
                val requested = PackagingConfigState(
                    projectType = projectType,
                    packagingMode = packagingMode,
                    resourceMode = WebResourceMode.BUNDLED_ASSETS,
                    enablePackageProtection = true
                )
                val file = File.createTempFile("packaging-$projectType-$packagingMode", ".json")
                try {
                    PackagingConfigCodec.write(file, requested)
                    val decoded = PackagingConfigCodec.read(file)

                    assertEquals(projectType, decoded.projectType)
                    assertEquals(packagingMode, decoded.packagingMode)
                    assertEquals(WebResourceMode.BUNDLED_ASSETS, decoded.resourceMode)
                    assertTrue(decoded.enablePackageProtection)
                } finally {
                    file.delete()
                }
            }
        }
    }

    @Test
    fun jsonRoundTripNormalizesUnsupportedDexAndSoModes() {
        ProjectType.values().forEach { projectType ->
            listOf(WebResourceMode.DEX_ENCRYPTED, WebResourceMode.SO_ENCRYPTED).forEach { resourceMode ->
                val file = File.createTempFile("packaging-invalid-$projectType-$resourceMode", ".json")
                try {
                    PackagingConfigCodec.write(file, PackagingConfigState(
                        projectType = projectType,
                        packagingMode = ApkPackagingMode.COMPILE,
                        resourceMode = resourceMode,
                        enablePackageProtection = true,
                        protectionOptions = setOf(ProtectionOption.AES_256_GCM)
                    ))
                    val decoded = PackagingConfigCodec.read(file)

                    if (projectType == ProjectType.APK) {
                        assertEquals(resourceMode, decoded.resourceMode)
                        assertFalse(decoded.enablePackageProtection)
                        assertTrue(decoded.protectionOptions.isEmpty())
                    } else {
                        assertEquals(WebResourceMode.BUNDLED_ASSETS, decoded.resourceMode)
                        assertTrue(decoded.enablePackageProtection)
                    }
                } finally {
                    file.delete()
                }
            }
        }

        val ordinary = PackagingConfigCodec.decode(PackagingConfigCodec.encode(PackagingConfigState(
            projectType = ProjectType.APK,
            packagingMode = ApkPackagingMode.SHELL,
            resourceMode = WebResourceMode.DEX_ENCRYPTED,
            enablePackageProtection = true
        )))
        assertEquals(WebResourceMode.BUNDLED_ASSETS, ordinary.resourceMode)
        assertTrue(ordinary.enablePackageProtection)

        val disabled = normalizePackagingConfig(ProjectType.WEB, ApkPackagingMode.COMPILE, WebResourceMode.BUNDLED_ASSETS, false)
        assertFalse(disabled.enablePackageProtection)
    }

    @Test
    fun normalizePackagingConfigDisablesProtectionForApkDexAndSoModes() {
        listOf(WebResourceMode.DEX_ENCRYPTED, WebResourceMode.SO_ENCRYPTED).forEach { resourceMode ->
            val normalized = normalizePackagingConfig(
                ProjectType.APK,
                ApkPackagingMode.COMPILE,
                resourceMode,
                enablePackageProtection = true,
                protectionOptions = setOf(ProtectionOption.AES_256_GCM)
            )

            assertFalse(normalized.enablePackageProtection)
            assertTrue(normalized.protectionOptions.isEmpty())
        }

        val assets = normalizePackagingConfig(
            ProjectType.APK,
            ApkPackagingMode.COMPILE,
            WebResourceMode.BUNDLED_ASSETS,
            enablePackageProtection = true,
            protectionOptions = setOf(ProtectionOption.AES_256_GCM)
        )
        assertTrue(assets.enablePackageProtection)
        assertEquals(setOf(ProtectionOption.AES_256_GCM), assets.protectionOptions)
    }

    @Test
    fun dexAndSoModesKeepRuntimeDetectionOptions() {
        val runtimeOptions = setOf(ProtectionOption.ROOT_DETECT, ProtectionOption.HOOK_DETECT)
        listOf(WebResourceMode.DEX_ENCRYPTED, WebResourceMode.SO_ENCRYPTED).forEach { resourceMode ->
            val normalized = normalizePackagingConfig(
                ProjectType.APK,
                ApkPackagingMode.COMPILE,
                resourceMode,
                enablePackageProtection = false,
                protectionOptions = runtimeOptions + ProtectionOption.AES_256_GCM
            )

            assertFalse(normalized.enablePackageProtection)
            assertEquals(runtimeOptions, normalized.protectionOptions)
        }
    }
}
