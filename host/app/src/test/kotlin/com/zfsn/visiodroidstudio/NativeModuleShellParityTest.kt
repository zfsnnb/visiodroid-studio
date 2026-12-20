package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeModuleShellParityTest {
    private val root = File(requireNotNull(System.getProperty("user.dir"))).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val embeddedShell = File(root, "src/main/assets/shell-source/app/src/main/kotlin/com/example/mycompose/shell")
    private val repositoryRoot = requireNotNull(requireNotNull(requireNotNull(root.parentFile).parentFile).parentFile)
    private val standaloneShell = TestLayout.resolve("standalone-shell/shell-source-standalone/shell/app/src/main/kotlin/com/example/mycompose/shell")

    @Test
    fun bothShellsShareIdenticalNativeModuleBridge() {
        val embedded = File(embeddedShell, "NativeModuleBridge.kt")
        val standalone = File(standaloneShell, "NativeModuleBridge.kt")
        assertTrue("embedded NativeModuleBridge.kt missing: ${embedded.absolutePath}", embedded.isFile)
        assertTrue("standalone NativeModuleBridge.kt missing: ${standalone.absolutePath}", standalone.isFile)
        assertEquals(embedded.readText(), standalone.readText())
    }

    @Test
    fun nativeModuleBridgeEnforcesFixedJsonEntryAndOriginAllowList() {
        val source = File(embeddedShell, "NativeModuleBridge.kt").readText()
        assertTrue(source.contains("@JavascriptInterface"))
        assertTrue(source.contains("fun call(request: String): String"))
        assertTrue(source.contains("NATIVE_MODULE_UNAVAILABLE"))
        assertTrue(source.contains("NATIVE_MODULE_ORIGIN_DENIED"))
        assertTrue(source.contains("http://127.0.0.1"))
        assertTrue(source.contains("MAX_REQUEST_BYTES"))
        assertTrue(source.contains("MAX_RESPONSE_BYTES"))
        assertTrue(source.contains("NativeModuleRuntime"))
        assertTrue(source.contains("System.loadLibrary(\"vdsuser\")"))
        assertTrue(source.contains("原生桥接仅支持编译打包 APK"))
        assertTrue(source.contains("原生模块调用失败"))
        assertFalse(source.contains("C 原生"))
    }

    @Test
    fun bothShellsInjectVdsNativeHostAndScriptConstant() {
        val embedded = File(embeddedShell, "MainActivity.kt").readText()
        val standalone = File(standaloneShell, "MainActivity.kt").readText()
        listOf(
            "NativeModuleBridge(shellConfig.nativeModuleEnabled)",
            "nativeBridge:            NativeModuleBridge",
            "addJavascriptInterface(nativeBridge, \"VDSNativeHost\")",
            "nativeBridge.onPageUrl(url.orEmpty())",
            "view?.evaluateJavascript(NATIVE_MODULE_SCRIPT, null)",
            "private val NATIVE_MODULE_SCRIPT"
        ).forEach { marker ->
            assertTrue("embedded MainActivity missing: $marker", embedded.contains(marker))
            assertTrue("standalone MainActivity missing: $marker", standalone.contains(marker))
        }
        assertTrue(embedded.contains("原生桥接仅支持编译打包 APK"))
        assertTrue(standalone.contains("原生桥接仅支持编译打包 APK"))
        assertFalse(embedded.contains("C 原生桥接"))
        assertFalse(standalone.contains("C 原生桥接"))
    }

    @Test
    fun visualConfigurationUsesUnifiedNativeModuleCopy() {
        val source = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/VisualConfigScreen.kt").readText()

        assertTrue(source.contains("启用原生模块"))
        assertFalse(source.contains("启用 C 原生模块"))
    }

    @Test
    fun standaloneShellCarriesNativeModuleEnabledFlag() {
        val source = File(standaloneShell, "MainActivity.kt").readText()
        assertTrue(source.contains("val nativeModuleEnabled: Boolean = false"))
        assertTrue(source.contains("nativeModuleEnabled = json.optBoolean(\"nativeModuleEnabled\", false)"))
    }

    @Test
    fun bothShellsKeepTheSameNativeModuleProguardRules() {
        val embeddedRules = File(root, "src/main/assets/shell-source/app/proguard-rules.pro").readText()
        val standaloneRules = TestLayout.resolve("standalone-shell/shell-source-standalone/shell/app/proguard-rules.pro").readText()
        val requiredRules = listOf(
            "-keep,allowoptimization,includedescriptorclasses class com.example.mycompose.shell.EmbeddedNodeRuntime",
            "-keep,allowoptimization,includedescriptorclasses class com.example.mycompose.shell.NativeWebResources",
            "-keep,allowoptimization,includedescriptorclasses class com.example.mycompose.shell.NativeModuleRuntime",
            "native <methods>;",
            "-keepclasseswithmembernames class *"
        )

        requiredRules.forEach { rule ->
            assertTrue("embedded ProGuard missing: $rule", embeddedRules.contains(rule))
            assertTrue("standalone ProGuard missing: $rule", standaloneRules.contains(rule))
        }
    }
}
