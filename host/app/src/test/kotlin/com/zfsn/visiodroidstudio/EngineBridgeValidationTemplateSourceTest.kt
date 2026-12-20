package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineBridgeValidationTemplateSourceTest {
    private val template = File(System.getProperty("user.dir")).parentFile
        .resolve("test-templates/engine-bridge-validation.html")

    @Test
    fun templateIsLightMobileFirstAndAccessible() {
        val source = template.readText()
        assertTrue(source.contains("width=device-width, initial-scale=1"))
        assertTrue(source.contains("color-scheme: light"))
        assertTrue(source.contains("min-height: 44px"))
        assertTrue(source.contains("aria-live=\"polite\""))
        assertTrue(source.contains("@media (min-width: 760px)"))
        assertFalse(source.contains("prefers-color-scheme: dark"))
    }

    @Test
    fun templateCoversAllEnginesAndBridgeNamespaces() {
        val source = template.readText()
        listOf(
            "runJava", "runLua", "runRhino", "runV8", "evalMath", "runJexl", "runJuel",
            "runThymeleaf", "runLiquid", "runFreemarker"
        ).forEach { assertTrue("Missing engine method $it", source.contains(it)) }
        listOf("VDS", "Shell", "VDSMedia", "VDSSensor", "VDSNet", "VDSSys", "VDSUI", "VDSConsole")
            .forEach { assertTrue("Missing bridge $it", source.contains(it)) }
        assertTrue(source.contains("createJexlSession"))
        assertTrue(source.contains("evalJexlSession"))
        assertTrue(source.contains("closeJexlSession"))
    }

    @Test
    fun templateProvidesDetailedExecutionAndErrorTools() {
        val source = template.readText()
        listOf("runSerial", "runParallel", "runErrorCheck", "runOne", "copyError", "copyAllErrors")
            .forEach { assertTrue("Missing runner function $it", source.contains("function $it")) }
        assertTrue(source.contains("Promise.all"))
        listOf(
            "runJavaAsync", "runLuaAsync", "runRhinoAsync", "runV8Async", "evalMathAsync",
            "runJexlAsync", "runJuelAsync", "runThymeleafAsync", "runLiquidAsync", "runFreemarkerAsync"
        ).forEach { assertTrue("Missing real parallel engine method $it", source.contains(it)) }
        assertTrue(source.contains("parallel && test.parallelRun ? test.parallelRun : test.run"))
        assertTrue(source.contains("args.splice(callbackIndex"))
        assertTrue(source.contains("error.stack"))
        assertTrue(source.contains("navigator.clipboard.writeText"))
        assertTrue(source.contains("document.execCommand('copy')"))
        assertTrue(source.contains("一键检测错误"))
        assertTrue(source.contains("复制全部错误"))
        assertTrue(source.contains("单项复测"))
        assertTrue(source.contains("复制调用"))
        assertTrue(source.contains("status:'cancelled'"))
        assertTrue(source.contains("manual: true"))
        assertTrue(source.contains("runAllChecks"))
        assertTrue(source.contains("showProblems"))
        assertTrue(source.contains("navigateProblem"))
        assertTrue(source.contains("'missing','permission','cancelled'"))
    }

    // ── Janino 验证用例（Task 3） ───────────────────────────────────────────────

    @Test
    fun templateIncludesJaninoSyncCallSuccessAssertion() {
        val source = template.readText()
        assertTrue("模板缺少 Janino 同步调用用例（runJanino）", source.contains("runJanino"))
        assertTrue("模板缺少 Janino 同步成功断言（返回 42）", source.contains("'42'"))
    }

    @Test
    fun templateIncludesJaninoAsyncCallSuccessAssertion() {
        val source = template.readText()
        assertTrue("模板缺少 Janino 异步调用用例（runJaninoAsync）", source.contains("runJaninoAsync"))
    }

    @Test
    fun templateIncludesJaninoCompileErrorAssertion() {
        val source = template.readText()
        assertTrue("模板缺少 Janino 编译错误用例（errorType=compile）", source.contains("errorType"))
        assertTrue("模板缺少 Janino 编译错误断言（compile）", source.contains("compile"))
    }
}
