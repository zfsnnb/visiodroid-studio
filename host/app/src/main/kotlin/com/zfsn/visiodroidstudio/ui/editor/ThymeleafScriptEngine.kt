package com.zfsn.visiodroidstudio.ui.editor

import org.thymeleaf.TemplateEngine
import org.thymeleaf.context.Context
import org.thymeleaf.templatemode.TemplateMode
import org.thymeleaf.templateresolver.StringTemplateResolver
import java.io.StringWriter
import java.util.concurrent.locks.ReentrantLock

/**
 * ThymeleafScriptEngine — Thymeleaf HTML 模板引擎
 *
 * 封装 Thymeleaf（org.thymeleaf:thymeleaf:3.1.3.RELEASE），支持从 JS 桥接层（AndroidBridge/VDS）调用，
 * 在 Android 端将 Thymeleaf 模板字符串渲染为 HTML 输出，并将结果回调给 JS。
 *
 * ⚠ 纯 Java 编写，纯字符串 + DOM 树解析，零字节码生成，完全兼容 Android ART。
 * ⚠ 使用 StringTemplateResolver，模板直接以字符串形式传入，无需文件系统访问。
 * ⚠ 变量通过 varsJson（JSON 字符串）传入，以 Thymeleaf Context 形式注入模板。
 * ⚠ 模板语法示例：<p th:text="${name}">默认值</p>
 *
 * JS 调用示例：
 *   var r = JSON.parse(VDS.runThymeleaf('<p th:text="${msg}">Hi</p>', "onResult", '{"msg":"Hello"}'));
 */
object ThymeleafScriptEngine {

    /** 单次渲染输出的最大字符数（512 KB），超出部分截断并附提示 */
    private const val MAX_OUTPUT_CHARS = 512 * 1024

    /** 懒加载 TemplateEngine 单例，初始化代价较高，复用同一实例 */
    private val engineLock = ReentrantLock()

    @Volatile private var _engine: TemplateEngine? = null

    private fun getEngine(): TemplateEngine {
        _engine?.let { return it }
        engineLock.lock()
        return try {
            _engine ?: buildEngine().also { _engine = it }
        } finally {
            engineLock.unlock()
        }
    }

    private fun buildEngine(): TemplateEngine {
        val resolver = StringTemplateResolver().apply {
            templateMode = TemplateMode.HTML
            isCacheable   = false           // 模板来自动态字符串，不缓存
        }
        return TemplateEngine().apply {
            setTemplateResolver(resolver)
        }
    }

    // ── 公开 API ──────────────────────────────────────────────────────────────

    /**
     * 同步渲染一段 Thymeleaf 模板。
     *
     * @param template  Thymeleaf HTML 模板字符串（支持所有 th:* 标准方言）
     * @param variables 预注入的变量 Map（从 JSON 解析而来）
     * @return ScriptResult，output 为渲染后的 HTML 字符串，returnValue 同 output
     */
    fun execute(template: String, variables: Map<String, Any?> = emptyMap()): ScriptResult {
        return try {
            val ctx = Context().apply {
                variables.forEach { (k, v) -> setVariable(k, v) }
            }
            val writer = StringWriter()
            getEngine().process(template, ctx, writer)
            val html = limitOutput(writer.toString())
            ScriptResult(success = true, output = html, returnValue = html)
        } catch (e: Exception) {
            ScriptResult(
                success = false,
                output  = "",
                error   = "Thymeleaf 渲染错误 [${e.javaClass.simpleName}]: ${e.message}"
            )
        }
    }

    // ── 内部工具 ──────────────────────────────────────────────────────────────

    internal fun limitOutput(raw: String): String {
        if (raw.length <= MAX_OUTPUT_CHARS) return raw
        return raw.take(MAX_OUTPUT_CHARS) +
                "\n… [输出已截断，超过 ${MAX_OUTPUT_CHARS / 1024} KB 限制]"
    }
}

// ─────────────────────────────────────────────────────────────────────────────

/**
 * ThymeleafSession — 持久化 Thymeleaf 渲染会话
 *
 * 持有一组共享变量，可在多次 render() 调用之间保持/累积变量状态。
 * 每次 render() 使用会话变量 + 本次传入变量的合集渲染模板。
 *
 * 线程安全：使用 ReentrantLock 序列化并发调用。
 */
class ThymeleafSession(initialVariables: Map<String, Any?> = emptyMap()) {

    private val lock = ReentrantLock()
    private val vars = mutableMapOf<String, Any?>().also { it.putAll(initialVariables) }

    @Volatile private var closed = false

    /**
     * 渲染模板，合并会话变量与本次额外变量。
     *
     * @param template      Thymeleaf HTML 模板字符串
     * @param extraVars     本次额外变量（不持久化入会话）
     */
    fun render(template: String, extraVars: Map<String, Any?> = emptyMap()): ScriptResult {
        if (closed) return ScriptResult(
            success = false, output = "", error = "会话已关闭，请先调用 createThymeleafSession() 创建新会话"
        )
        lock.lock()
        return try {
            val merged = mutableMapOf<String, Any?>().also {
                it.putAll(vars)
                it.putAll(extraVars)
            }
            ThymeleafScriptEngine.execute(template, merged)
        } finally {
            lock.unlock()
        }
    }

    /** 设置会话变量（持久化，后续 render 可用） */
    fun set(name: String, value: Any?) {
        if (closed) return
        lock.lock()
        try { vars[name] = value } finally { lock.unlock() }
    }

    /** 获取会话变量 */
    fun get(name: String): Any? {
        if (closed) return null
        lock.lock()
        return try { vars[name] } finally { lock.unlock() }
    }

    fun close() {
        closed = true
        lock.lock()
        try { vars.clear() } finally { lock.unlock() }
    }
}
