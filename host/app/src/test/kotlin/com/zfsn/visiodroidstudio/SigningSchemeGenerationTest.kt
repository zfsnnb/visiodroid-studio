package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SigningSchemeGenerationTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    @Test
    fun embeddedVariantsHaveEffectiveSigningConfigForBothSupportedSchemes() {
        val template = File(appRoot, "src/main/assets/shell-source/app/build.gradle.kts").readText()
        val expectedVariants = setOf("debug", "release", "debugOptimized", "releaseFast")

        listOf(ApkSigningScheme.V1_V2, ApkSigningScheme.V1_V2_V3).forEach { scheme ->
            val generated = inspectSigningConfig(patchAndValidateSigningConfig(template, scheme))

            assertEquals(expectedVariants, generated.buildTypes)
            expectedVariants.forEach { variant ->
                assertEquals("release", generated.effectiveSigningConfigByBuildType.getValue(variant))
            }
            assertEquals(scheme.v1, generated.v1Enabled)
            assertEquals(scheme.presetV2, generated.v2Enabled)
            assertEquals(scheme.presetV3, generated.v3Enabled)
        }
    }

    @Test
    fun standaloneDeclaredBuildTypesHaveEffectiveSigningConfig() {
        val repositoryRoot = appRoot.parentFile.parentFile.parentFile
        val template = TestLayout.resolve("standalone-shell/shell-source-standalone/shell/app/build.gradle.kts").readText()

        listOf(ApkSigningScheme.V1_V2, ApkSigningScheme.V1_V2_V3).forEach { scheme ->
            val generated = inspectSigningConfig(patchAndValidateSigningConfig(template, scheme))

            assertTrue(generated.buildTypes.isNotEmpty())
            generated.buildTypes.forEach { buildType ->
                assertEquals("release", generated.effectiveSigningConfigByBuildType.getValue(buildType))
            }
        }
    }
}
