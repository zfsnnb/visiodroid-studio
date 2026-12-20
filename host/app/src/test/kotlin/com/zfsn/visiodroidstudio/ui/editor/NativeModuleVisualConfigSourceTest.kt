package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeModuleVisualConfigSourceTest {
    private val root = File(System.getProperty("user.dir"))

    private fun load(fileName: String): String =
        File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/$fileName").readText()

    @Test
    fun visualConfigExposesModuleToggleAndAbiSelection() {
        val source = load("VisualConfigScreen.kt")
        assertTrue(source.contains("val nativeModuleEnabled: Boolean"))
        assertTrue(source.contains("val nativeModuleAbis: List<String>"))
        assertTrue(source.contains("val nativeModuleLanguage: NativeModuleLanguage"))
        assertTrue(source.contains("NativeModuleConfig.supportedAbis"))
        assertTrue(source.contains("nativeModuleEnabled = enabled"))
        assertTrue(source.contains("nativeModuleAbis = NativeModuleConfig.normalizeAbis("))
        assertTrue(source.contains("val nativeSimpleProtectionEnabled: Boolean"))
        assertTrue(source.contains("简单保护"))
        assertTrue(source.contains("减少符号暴露并提高二次打包成本"))
        assertTrue(source.contains("在应用中启用高性能原生能力"))
        assertTrue(source.contains("启用 C++"))
        assertTrue(source.contains("稳定 C ABI"))
        assertTrue(source.contains("nativeModuleLanguage = if (enabled) NativeModuleLanguage.CPP else NativeModuleLanguage.C"))
        assertTrue(!source.contains("将 native/ 源码编译为固定 libvdsuser.so"))
    }

    @Test
    fun visualConfigWarnsCompileOnlyUsage() {
        val source = load("VisualConfigScreen.kt")
        assertTrue(source.contains("简单保护仍使用标准 Android 原生库，仅提供轻量加固"))
    }

    @Test
    fun visualConfigPersistsBothConfigurationLayers() {
        val source = load("VisualConfigScreen.kt")
        assertTrue(source.contains("NativeModuleConfig.writeInto(json, state.nativeModuleEnabled, state.nativeModuleAbis, state.nativeSimpleProtectionEnabled, state.nativeModuleLanguage)"))
    }

    @Test
    fun visualConfigCreatesMissingScaffoldOnEnable() {
        val source = load("VisualConfigScreen.kt")
        assertTrue(source.contains("NativeModuleConfig.ensureProjectFiles(projectDir, persisted.nativeModuleLanguage)"))
    }

    @Test
    fun editorScreenHydratesNativeModuleConfiguration() {
        val source = load("EditorScreen.kt")
        assertTrue(source.contains("NativeModuleConfig.readEnabled(json)"))
        assertTrue(source.contains("NativeModuleConfig.readAbis(json)"))
        assertTrue(source.contains("NativeModuleConfig.readLanguage(json)"))
        assertTrue(source.contains("NativeModuleConfig.readSimpleProtectionEnabled(json)"))
    }
}
