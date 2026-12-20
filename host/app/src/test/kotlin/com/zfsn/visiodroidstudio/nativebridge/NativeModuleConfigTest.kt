package com.zfsn.visiodroidstudio.nativebridge

import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeModuleConfigTest {
    @Test
    fun normalizesKnownAbisAndDefaultsToArm64() {
        assertEquals(listOf("arm64-v8a"), NativeModuleConfig.normalizeAbis(emptyList()))
        assertEquals(listOf("arm64-v8a", "x86"), NativeModuleConfig.normalizeAbis(listOf("x86", "arm64-v8a", "invalid")))
    }

    @Test
    fun createsCModuleSourceBuildFileAndDocumentation() {
        val project = createTempDirectory("vds-native-module").toFile()
        NativeModuleConfig.ensureProjectFiles(project)

        assertTrue(File(project, "native/vds_user.c").readText().contains("vds_handle"))
        assertTrue(File(project, "native/CMakeLists.txt").readText().contains("add_library(vdsuser SHARED"))
        assertTrue(File(project, "native/README.md").readText().contains("VDSNative.call"))
        val cSource = File(project, "native/vds_user.c").readText()
        assertTrue(cSource.contains("strcmp(action, \"ping\")"))
        assertTrue(cSource.contains("strcmp(action, \"add\")"))
        assertTrue(cSource.contains("strcmp(action, \"upper\")"))
        assertTrue(cSource.contains("strcmp(action, \"stats\")"))
    }

    @Test
    fun writesAndReadsNativeModuleConfiguration() {
        val expected = NativeModuleConfigValue(
            enabled = true,
            abis = listOf("arm64-v8a", "x86"),
            language = NativeModuleLanguage.CPP,
            simpleProtectionEnabled = true
        )

        val encoded = NativeModuleConfig.encode(
            enabled = expected.enabled,
            abis = listOf("x86", "arm64-v8a", "invalid"),
            simpleProtectionEnabled = expected.simpleProtectionEnabled,
            language = expected.language
        )

        assertEquals(expected, NativeModuleConfig.decode(encoded))
    }

    @Test
    fun invalidJsonTypesFallBackToSafeNativeDefaults() {
        val expected = NativeModuleConfigValue(
            enabled = false,
            abis = listOf(NativeModuleConfig.defaultAbi),
            language = NativeModuleLanguage.C,
            simpleProtectionEnabled = false
        )

        assertEquals(
            expected,
            NativeModuleConfig.decode(
                """{"nativeModuleEnabled":{},"nativeModuleAbis":{},"nativeModuleLanguage":[],"nativeSimpleProtectionEnabled":null}"""
            )
        )
        assertEquals(expected, NativeModuleConfig.decode("[]"))
        assertEquals(expected, NativeModuleConfig.decode("null"))
    }

    @Test
    fun persistsSimpleProtectionFlag() {
        val encoded = NativeModuleConfig.encode(true, listOf("arm64-v8a"), true)
        assertTrue(encoded.contains("\"nativeSimpleProtectionEnabled\":true"))
        assertTrue(NativeModuleConfig.encode(false, listOf("arm64-v8a"), true).contains("\"nativeSimpleProtectionEnabled\":false"))
    }

    @Test
    fun nativeLanguageDefaultsToCForMissingBlankAndInvalidValues() {
        assertEquals(NativeModuleLanguage.C, NativeModuleLanguage.fromName(null))
        assertEquals(NativeModuleLanguage.C, NativeModuleLanguage.fromName(""))
        assertEquals(NativeModuleLanguage.C, NativeModuleLanguage.fromName("RUST"))
        assertEquals(NativeModuleLanguage.C, NativeModuleLanguage.fromName("cpp"))
        assertEquals(NativeModuleLanguage.CPP, NativeModuleLanguage.fromName("CPP"))
    }

    @Test
    fun writesAndEncodesNativeLanguageWhileOldCallsDefaultToC() {
        assertTrue(NativeModuleConfig.encode(true, listOf("arm64-v8a"), false, NativeModuleLanguage.CPP).contains("\"nativeModuleLanguage\":\"CPP\""))
        assertEquals(NativeModuleLanguage.CPP, NativeModuleConfig.decodeLanguage(NativeModuleConfig.encode(true, listOf("arm64-v8a"), false, NativeModuleLanguage.CPP)))
        assertTrue(NativeModuleConfig.encode(true, listOf("arm64-v8a")).contains("\"nativeModuleLanguage\":\"C\""))
    }

    @Test
    fun createsCScaffoldWithStableApiHeader() {
        val project = createTempDirectory("vds-native-c").toFile()

        NativeModuleConfig.ensureProjectFiles(project, NativeModuleLanguage.C)

        val header = File(project, "native/vds_native_api.h").readText()
        val source = File(project, "native/vds_user.c").readText()
        val cmake = File(project, "native/CMakeLists.txt").readText()
        assertTrue(header.contains("extern \"C\""))
        assertTrue(header.contains("const char *vds_handle(const char *request_json);"))
        assertTrue(source.contains("#include \"vds_native_api.h\""))
        assertTrue(cmake.contains("project(vdsuser LANGUAGES C)"))
        assertTrue(cmake.contains("vds_user.c"))
        assertFalse(File(project, "native/vds_user.cpp").exists())
    }

    @Test
    fun createsCpp17ScaffoldAndPreservesLanguageSpecificSourcesOnSwitch() {
        val project = createTempDirectory("vds-native-cpp").toFile()
        NativeModuleConfig.ensureProjectFiles(project, NativeModuleLanguage.C)
        val cSource = File(project, "native/vds_user.c")
        cSource.writeText("custom c source")

        NativeModuleConfig.ensureProjectFiles(project, NativeModuleLanguage.CPP)

        val cppSource = File(project, "native/vds_user.cpp")
        val cmake = File(project, "native/CMakeLists.txt").readText()
        assertEquals("custom c source", cSource.readText())
        assertTrue(cppSource.readText().contains("#include \"vds_native_api.h\""))
        assertTrue(cmake.contains("project(vdsuser LANGUAGES CXX)"))
        assertTrue(cmake.contains("CXX_STANDARD 17"))
        assertTrue(cmake.contains("vds_user.cpp"))

        cppSource.writeText("custom cpp source")
        NativeModuleConfig.ensureProjectFiles(project, NativeModuleLanguage.C)
        assertEquals("custom c source", cSource.readText())
        assertEquals("custom cpp source", cppSource.readText())
        assertTrue(File(project, "native/README.md").readText().contains("稳定 C ABI"))
    }
}
