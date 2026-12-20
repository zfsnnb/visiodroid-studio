package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectCreatorNativeModuleTest {
    private val root = File(System.getProperty("user.dir"))

    @Test
    fun creatorDelegatesToNativeModuleConfigWhenEnabled() {
        val source = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/ProjectCreator.kt").readText()
        assertTrue(source.contains("if (config.nativeModuleEnabled)"))
        assertTrue(source.contains("NativeModuleConfig.ensureProjectFiles(projectDir, config.nativeModuleLanguage)"))
    }

    @Test
    fun creatorWritesExampleAndPersistsConfiguration() {
        val source = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/ProjectCreator.kt").readText()
        assertTrue(source.contains("writeNativeBridgeExample(projectDir, config)"))
        assertTrue(source.contains("\"nativeModuleEnabled\" to config.nativeModuleEnabled"))
        assertTrue(source.contains("\"nativeModuleAbis\" to NativeModuleConfig.normalizeAbis(config.nativeModuleAbis)"))
        assertTrue(source.contains("\"nativeModuleLanguage\" to config.nativeModuleLanguage.name"))
        assertTrue(source.contains("NativeModuleConfig.writeInto(json, config.nativeModuleEnabled, config.nativeModuleAbis, config.nativeSimpleProtectionEnabled, config.nativeModuleLanguage)"))
    }

    @Test
    fun exampleJavascriptUsesPromiseBridgeCall() {
        val source = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/ProjectCreator.kt").readText()
        val block = source.substringAfter("private fun writeNativeBridgeExample(").substringBefore("\n    }")
        assertTrue(block.contains("native-bridge-example.js"))
        assertTrue(block.contains("VDSNative.call({ action: \"ping\" })"))
        assertTrue(source.contains("native-test.html"))
        assertTrue(source.contains("private fun buildNativeTestHtml()"))
        assertTrue(source.contains("VDSNative.call(request)"))
        assertTrue(source.contains("function doPing()"))
        assertTrue(source.contains("function doAdd()"))
        assertTrue(source.contains("function doUpper()"))
        assertTrue(source.contains("function doStats()"))
    }

    @Test
    fun projectConfigExposesNativeModuleFields() {
        val source = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/ProjectCreator.kt").readText()
        assertTrue(source.contains("val nativeModuleEnabled: Boolean"))
        assertTrue(source.contains("val nativeModuleAbis: List<String>"))
        assertTrue(source.contains("val nativeModuleLanguage: NativeModuleLanguage = NativeModuleLanguage.C"))
    }
}
