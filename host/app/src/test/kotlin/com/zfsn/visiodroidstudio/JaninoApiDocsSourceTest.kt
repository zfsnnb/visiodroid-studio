package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JaninoApiDocsSourceTest — Janino 接口文档源码契约测试
 *
 * 校验 VdsApiDocsScreen.kt 将 Janino 3.1.12 动态执行引擎暴露到 API 文档页：
 * Tab 枚举、版本、三个 API 名称、固定入口约定、同步/异步示例、Markdown 导出标题映射。
 *
 * 运行方式：kotlinc 编译后用 org.junit.runner.JUnitCore 执行（无 Android SDK）。
 */
class JaninoApiDocsSourceTest {

    private val root: File = TestLayout.repoRoot

    private val editorApp = TestLayout.appModule
    private val editorPkg = "com/zfsn/visiodroidstudio/ui/editor"

    private fun editorFile(name: String) = File(editorApp, "src/main/kotlin/$editorPkg/$name")

    private val docs: String = run {
        val file = editorFile("VdsApiDocsScreen.kt")
        if (file.exists()) file.readText() else ""
    }

    private fun assertContains(label: String, token: String) {
        assertTrue("$label 缺少片段: $token", docs.contains(token))
    }

    // ── 1. DocTab 枚举包含 JANINO ───────────────────────────────────────────────

    @Test
    fun docsScreenDeclaresJaninoTabEnum() {
        assertTrue("VdsApiDocsScreen.kt 缺少 JANINO 枚举项", docs.contains("JANINO"))
    }

    // ── 2. Janino 3.1.12 版本字符串 ──────────────────────────────────────────────

    @Test
    fun docsScreenPinsJanino3112Version() {
        assertTrue("VdsApiDocsScreen.kt 未声明 Janino 3.1.12 版本", docs.contains("3.1.12"))
    }

    // ── 3. 三个 API 名称 ─────────────────────────────────────────────────────────

    @Test
    fun docsScreenListsThreeJaninoApis() {
        assertContains("VdsApiDocsScreen Janino API", "runJanino")
        assertContains("VdsApiDocsScreen Janino API", "runJaninoAsync")
        assertContains("VdsApiDocsScreen Janino API", "getJaninoEngineInfo")
    }

    // ── 4. 固定入口约定 ─────────────────────────────────────────────────────────

    @Test
    fun docsScreenDocumentsFixedEntryPointConvention() {
        assertContains(
            "VdsApiDocsScreen 入口约定",
            "public static Object run(android.content.Context context, Object bridge)"
        )
    }

    // ── 5. 同步与异步调用示例 ───────────────────────────────────────────────────

    @Test
    fun docsScreenIncludesSyncCallExample() {
        assertContains("VdsApiDocsScreen 同步示例", "VDS.runJanino(")
    }

    @Test
    fun docsScreenIncludesAsyncCallExample() {
        assertContains("VdsApiDocsScreen 异步示例", "VDS.runJaninoAsync(")
    }

    // ── 6. Markdown 导出标题映射包含 Janino ────────────────────────────────────

    @Test
    fun markdownExportTitleMappingIncludesJanino() {
        assertTrue(
            "VdsApiDocsScreen.kt Markdown 导出标题映射缺少 Janino",
            docs.contains("DocTab.JANINO")
        )
    }

    // ── 7. Tab 到文档数据映射包含 Janino ───────────────────────────────────────

    @Test
    fun tabToGroupsMappingIncludesJanino() {
        assertTrue(
            "VdsApiDocsScreen.kt Tab 到文档数据映射缺少 JANINO_GROUPS",
            docs.contains("JANINO_GROUPS")
        )
    }

    // ── 8. 限制与错误类型文档 ──────────────────────────────────────────────────

    @Test
    fun docsScreenDocumentsLimitsAndErrorTypes() {
        assertContains("VdsApiDocsScreen 限制", "256")
        assertContains("VdsApiDocsScreen 限制", "64")
        assertContains("VdsApiDocsScreen 限制", "30")
        listOf("compile", "dex", "entrypoint", "runtime", "timeout", "limit").forEach { err ->
            assertTrue("VdsApiDocsScreen.kt 缺少错误类型 $err", docs.contains(err))
        }
    }
}
