package com.zfsn.visiodroidstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PackagingCapabilitiesTest {
    @Test
    fun everyProjectTypeSupportsBothPackagingModesAndAssetsProtection() {
        ProjectType.values().forEach { projectType ->
            val capabilities = PackagingCapabilities.forProjectType(projectType)

            assertTrue("$projectType ordinary packaging", capabilities.ordinaryPackaging)
            assertTrue("$projectType compile packaging", capabilities.compilePackaging)
            assertTrue("$projectType assets protection", capabilities.assetsProtection)
        }
    }

    @Test
    fun onlyApkSupportsDexAndSoProtection() {
        ProjectType.values().forEach { projectType ->
            val capabilities = PackagingCapabilities.forProjectType(projectType)
            val expected = projectType == ProjectType.APK

            assertEquals("$projectType dex protection", expected, capabilities.dexProtection)
            assertEquals("$projectType so protection", expected, capabilities.soProtection)
        }
    }

    @Test
    fun unsupportedResourceModesNormalizeToAssetsAtExecutionBoundary() {
        listOf(ProjectType.PHP, ProjectType.NODEJS, ProjectType.WEB).forEach { projectType ->
            val capabilities = PackagingCapabilities.forProjectType(projectType)

            assertEquals(WebResourceMode.BUNDLED_ASSETS, capabilities.normalizeResourceMode(ApkPackagingMode.SHELL, WebResourceMode.SO_ENCRYPTED))
            assertEquals(WebResourceMode.BUNDLED_ASSETS, capabilities.normalizeResourceMode(ApkPackagingMode.COMPILE, WebResourceMode.DEX_ENCRYPTED))
            assertEquals(WebResourceMode.BUNDLED_ASSETS, capabilities.normalizeResourceMode(ApkPackagingMode.COMPILE, WebResourceMode.SO_ENCRYPTED))
        }

        val apk = PackagingCapabilities.forProjectType(ProjectType.APK)
        assertEquals(WebResourceMode.DEX_ENCRYPTED, apk.normalizeResourceMode(ApkPackagingMode.COMPILE, WebResourceMode.DEX_ENCRYPTED))
        assertEquals(WebResourceMode.SO_ENCRYPTED, apk.normalizeResourceMode(ApkPackagingMode.COMPILE, WebResourceMode.SO_ENCRYPTED))
        assertFalse(apk.normalizeResourceMode(ApkPackagingMode.SHELL, WebResourceMode.SO_ENCRYPTED) == WebResourceMode.SO_ENCRYPTED)
    }
}
