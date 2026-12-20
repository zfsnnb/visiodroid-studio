package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JaninoIntegrationSourceTest — 三端 Janino 3.1.12 动态执行源码契约测试
 *
 * 校验编辑器、内嵌编译壳和 standalone 普通壳的 Janino 依赖、引擎实现、
 * Bridge 接口、R8 混淆规则和生命周期释放保持一致。
 *
 * 运行方式：kotlinc 编译后用 org.junit.runner.JUnitCore 执行（无 Android SDK）。
 */
class JaninoIntegrationSourceTest {

    private val root: File = TestLayout.repoRoot

    private val editorApp = TestLayout.appModule
    private val embeddedShellApp = File(TestLayout.embeddedShellRoot, "app")
    private val standaloneShellApp = File(TestLayout.requirePlainShellRoot(), "app")

    private val editorPkg = "com/zfsn/visiodroidstudio/ui/editor"
    private val shellPkg = "com/example/mycompose/shell"

    private fun editorFile(name: String) = File(editorApp, "src/main/kotlin/$editorPkg/$name")
    private fun embeddedFile(name: String) = File(embeddedShellApp, "src/main/kotlin/$shellPkg/$name")
    private fun standaloneFile(name: String) = File(standaloneShellApp, "src/main/kotlin/$shellPkg/$name")

    private fun read(file: File): String = if (file.exists()) file.readText() else ""

    private val editorEngine = read(editorFile("JaninoScriptEngine.kt"))
    private val embeddedEngine = read(embeddedFile("JaninoScriptEngine.kt"))
    private val standaloneEngine = read(standaloneFile("JaninoScriptEngine.kt"))

    private val editorBridge = read(editorFile("AndroidBridge.kt"))
    private val embeddedBridge = read(embeddedFile("AndroidBridge.kt"))
    private val standaloneBridge = read(standaloneFile("AndroidBridge.kt"))

    private val editorProguard = read(File(editorApp, "proguard-rules.pro"))
    private val embeddedProguard = read(File(embeddedShellApp, "proguard-rules.pro"))
    private val standaloneProguard = read(File(standaloneShellApp, "proguard-rules.pro"))

    private val editorBuild = read(File(editorApp, "build.gradle.kts"))
    private val embeddedBuild = read(File(embeddedShellApp, "build.gradle.kts"))
    private val standaloneBuild = read(File(standaloneShellApp, "build.gradle.kts"))

    private val embeddedMain = read(embeddedFile("MainActivity.kt"))
    private val standaloneMain = read(standaloneFile("MainActivity.kt"))

    private fun File.assertContains(missing: String, vararg tokens: String) {
        tokens.forEach { token ->
            assertTrue("$missing 缺少片段: $token", this.readText().contains(token))
        }
    }

    private fun assertContainsIn(source: String, label: String, vararg tokens: String) {
        tokens.forEach { token ->
            assertTrue("$label 缺少片段: $token", source.contains(token))
        }
    }

    // ── 1. 三端 build.gradle.kts 固定 janino 3.1.12 ──────────────────────────────

    @Test
    fun editorBuildPinsJanino3112() {
        assertTrue("编辑器 build.gradle.kts 未固定 janino:3.1.12",
            editorBuild.contains("org.codehaus.janino:janino:3.1.12"))
    }

    @Test
    fun embeddedShellBuildPinsJanino3112() {
        assertTrue("内嵌壳 build.gradle.kts 未固定 janino:3.1.12",
            embeddedBuild.contains("org.codehaus.janino:janino:3.1.12"))
    }

    @Test
    fun standaloneShellBuildPinsJanino3112() {
        assertTrue("standalone 壳 build.gradle.kts 未固定 janino:3.1.12",
            standaloneBuild.contains("org.codehaus.janino:janino:3.1.12"))
    }

    // ── 2. 三份 JaninoScriptEngine.kt 核心链路关键字 ───────────────────────────

    @Test
    fun editorEngineImplementsCorePipeline() {
        assertContainsIn(editorEngine, "编辑器 JaninoScriptEngine",
            "SimpleCompiler", "InMemoryDexClassLoader", "destroy",
            "CfTranslator", "DxDexFile")
    }

    @Test
    fun embeddedEngineImplementsCorePipeline() {
        assertContainsIn(embeddedEngine, "内嵌壳 JaninoScriptEngine",
            "SimpleCompiler", "InMemoryDexClassLoader", "destroy",
            "CfTranslator", "DxDexFile")
    }

    @Test
    fun standaloneEngineImplementsCorePipeline() {
        assertContainsIn(standaloneEngine, "standalone 壳 JaninoScriptEngine",
            "SimpleCompiler", "InMemoryDexClassLoader", "destroy",
            "CfTranslator", "DxDexFile")
    }

    @Test
    fun enginesEnforceSourceAndResultLimits() {
        assertContainsIn(editorEngine, "编辑器 JaninoScriptEngine", "256", "64")
        assertContainsIn(embeddedEngine, "内嵌壳 JaninoScriptEngine", "256", "64")
        assertContainsIn(standaloneEngine, "standalone 壳 JaninoScriptEngine", "256", "64")
    }

    @Test
    fun enginesExposeBoundedPoolAndLruCache() {
        listOf(editorEngine, embeddedEngine, standaloneEngine).forEachIndexed { idx, src ->
            val label = listOf("编辑器", "内嵌壳", "standalone 壳")[idx]
            assertTrue("$label 缺少有界线程池（4）", src.contains("4"))
            assertTrue("$label 缺少 LRU 缓存", src.contains("LinkedHashMap") || src.contains("LruCache") || src.contains("cache"))
        }
    }

    @Test
    fun enginesDeclareStructuredErrorTypes() {
        listOf(editorEngine, embeddedEngine, standaloneEngine).forEachIndexed { idx, src ->
            val label = listOf("编辑器", "内嵌壳", "standalone 壳")[idx]
            assertContainsIn(src, label, "compile", "dex", "entrypoint", "runtime", "timeout", "limit")
        }
    }

    // ── 3. 三份 AndroidBridge.kt 注册 Janino 接口 ────────────────────────────────

    @Test
    fun editorBridgeRegistersJaninoApis() {
        assertContainsIn(editorBridge, "编辑器 AndroidBridge",
            "runJanino", "runJaninoAsync", "getJaninoEngineInfo")
    }

    @Test
    fun embeddedBridgeRegistersJaninoApis() {
        assertContainsIn(embeddedBridge, "内嵌壳 AndroidBridge",
            "runJanino", "runJaninoAsync", "getJaninoEngineInfo")
    }

    @Test
    fun standaloneBridgeRegistersJaninoApis() {
        assertContainsIn(standaloneBridge, "standalone 壳 AndroidBridge",
            "runJanino", "runJaninoAsync", "getJaninoEngineInfo")
    }

    @Test
    fun allBridgesListJaninoApisInListApis() {
        assertContainsIn(editorBridge, "编辑器 listApis", "\"runJanino\"", "\"runJaninoAsync\"", "\"getJaninoEngineInfo\"")
        assertContainsIn(embeddedBridge, "内嵌壳 listApis", "\"runJanino\"", "\"runJaninoAsync\"", "\"getJaninoEngineInfo\"")
        assertContainsIn(standaloneBridge, "standalone 壳 listApis", "\"runJanino\"", "\"runJaninoAsync\"", "\"getJaninoEngineInfo\"")
    }

    @Test
    fun allBridgesHoldJaninoEngineInstance() {
        assertTrue("编辑器 AndroidBridge 未持有 JaninoScriptEngine 实例",
            editorEngine.isNotEmpty() && editorBridge.contains("JaninoScriptEngine("))
        assertTrue("内嵌壳 AndroidBridge 未持有 JaninoScriptEngine 实例",
            embeddedEngine.isNotEmpty() && embeddedBridge.contains("JaninoScriptEngine("))
        assertTrue("standalone 壳 AndroidBridge 未持有 JaninoScriptEngine 实例",
            standaloneEngine.isNotEmpty() && standaloneBridge.contains("JaninoScriptEngine("))
    }

    @Test
    fun bridgesExposeJaninoDestroy() {
        assertTrue("编辑器 AndroidBridge 未暴露 Janino 销毁方法",
            editorBridge.contains("destroyJaninoEngine") || editorBridge.contains("janinoEngine.destroy"))
        assertTrue("内嵌壳 AndroidBridge 未暴露 Janino 销毁方法",
            embeddedBridge.contains("destroyJaninoEngine") || embeddedBridge.contains("janinoEngine.destroy"))
        assertTrue("standalone 壳 AndroidBridge 未暴露 Janino 销毁方法",
            standaloneBridge.contains("destroyJaninoEngine") || standaloneBridge.contains("janinoEngine.destroy"))
    }

    // ── 4. 三份 proguard-rules.pro 包含 janino / commons-compiler keep ──────────

    @Test
    fun editorProguardKeepsJaninoAndCommonsCompiler() {
        assertContainsIn(editorProguard, "编辑器 proguard",
            "org.codehaus.janino.**", "org.codehaus.commons.compiler.**",
            "com.zfsn.visiodroidstudio.ui.editor.JaninoScriptEngine")
        assertTrue("编辑器 proguard 缺少 dontwarn janino", editorProguard.contains("-dontwarn org.codehaus.janino.**"))
        assertTrue("编辑器 proguard 缺少 dontwarn commons-compiler",
            editorProguard.contains("-dontwarn org.codehaus.commons.compiler.**"))
    }

    @Test
    fun embeddedProguardKeepsJaninoAndCommonsCompiler() {
        assertContainsIn(embeddedProguard, "内嵌壳 proguard",
            "org.codehaus.janino.**", "org.codehaus.commons.compiler.**",
            "com.example.mycompose.shell.JaninoScriptEngine")
    }

    @Test
    fun standaloneProguardKeepsJaninoAndCommonsCompiler() {
        assertContainsIn(standaloneProguard, "standalone 壳 proguard",
            "org.codehaus.janino.**", "org.codehaus.commons.compiler.**",
            "com.example.mycompose.shell.JaninoScriptEngine")
    }

    // ── 4.1 运行时 dexer 换成 dalvik-dx，禁止依赖构建期 R8 ─────────────────────

    @Test
    fun enginesDoNotDependOnBuildTimeR8() {
        val engines = listOf(
            "编辑器 JaninoScriptEngine" to editorEngine,
            "内嵌壳 JaninoScriptEngine" to embeddedEngine,
            "standalone 壳 JaninoScriptEngine" to standaloneEngine
        )
        engines.forEach { (label, src) ->
            assertFalse("$label 仍引用 com.android.tools.r8（会导致 Release 期 R8 处理自身 jar 崩溃）",
                src.contains("com.android.tools.r8"))
        }
        val builds = listOf(
            "编辑器 build.gradle.kts" to editorBuild,
            "内嵌壳 build.gradle.kts" to embeddedBuild,
            "standalone 壳 build.gradle.kts" to standaloneBuild
        )
        builds.forEach { (label, src) ->
            // 剥掉 // 行注释后再断言：注释里说明"为什么不用 R8"是允许的，
            // 真实的依赖声明或 import 一律禁止。
            val code = src.lineSequence()
                .map { it.substringBefore("//") }
                .joinToString("\n")
            assertFalse("$label 仍声明 com.android.tools:r8 运行时依赖",
                code.contains("com.android.tools:r8"))
            assertFalse("$label 仍引用 com.android.tools.r8",
                code.contains("com.android.tools.r8"))
        }
    }

    @Test
    fun allProguardKeepDalvikDx() {
        assertContainsIn(editorProguard, "编辑器 proguard", "com.android.dx.**")
        assertContainsIn(embeddedProguard, "内嵌壳 proguard", "com.android.dx.**")
        assertContainsIn(standaloneProguard, "standalone 壳 proguard", "com.android.dx.**")
    }

    @Test
    fun allBuildsPinDalvikDx() {
        val coordinate = "com.jakewharton.android.repackaged:dalvik-dx:14.0.0_r21"
        assertTrue("编辑器 build.gradle.kts 未固定 $coordinate", editorBuild.contains(coordinate))
        assertTrue("内嵌壳 build.gradle.kts 未固定 $coordinate", embeddedBuild.contains(coordinate))
        assertTrue("standalone 壳 build.gradle.kts 未固定 $coordinate", standaloneBuild.contains(coordinate))
    }

    // ── 5. 两份壳 MainActivity.kt 销毁 Janino 资源 ─────────────────────────────

    @Test
    fun embeddedShellMainActivityDestroysJanino() {
        assertTrue("内嵌壳 MainActivity 未调用 Janino 销毁",
            embeddedMain.contains("destroyJaninoEngine") || embeddedMain.contains("janinoEngine.destroy"))
    }

    @Test
    fun standaloneShellMainActivityDestroysJanino() {
        assertTrue("standalone 壳 MainActivity 未调用 Janino 销毁",
            standaloneMain.contains("destroyJaninoEngine") || standaloneMain.contains("janinoEngine.destroy"))
    }

    // ── 6. 内嵌壳与 standalone 壳 JaninoScriptEngine 一致（仅允许包名差异）────────

    @Test
    fun embeddedAndStandaloneEnginesAreContentConsistent() {
        val norm: (String) -> String = { src ->
            src.replace(Regex("^\\s*package\\s+[^;]+;", RegexOption.MULTILINE), "")
                .replace(Regex("^\\s*import\\s+[^;]+;", RegexOption.MULTILINE), "")
        }
        assertFalse("内嵌壳 JaninoScriptEngine.kt 不存在", embeddedEngine.isBlank())
        assertFalse("standalone 壳 JaninoScriptEngine.kt 不存在", standaloneEngine.isBlank())
        assertEquals("内嵌壳与 standalone 壳 JaninoScriptEngine 内容不一致（超出包名差异）",
            norm(embeddedEngine), norm(standaloneEngine))
    }
}
