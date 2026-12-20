package com.zfsn.visiodroidstudio.ui.editor

import liqp.Template
import liqp.TemplateParser
import liqp.parser.Flavor
import java.util.concurrent.locks.ReentrantLock

/**
 * LiquidScriptEngine — Liqp Liquid 模板引擎
 *
 * 封装 Liqp（nl.big-o:liqp:0.9.2.3），支持从 JS 桥接层（AndroidBridge / VDS）调用，
 * 在 Android 端将 Shopify Liquid 模板字符串渲染为纯文本输出，并将结果回调给 JS。
 *
 * ⚠ 纯 Java 实现 + ANTLR 解析，零字节码生成，零反射热加载，完全兼容 Android ART。
 * ⚠ 模板直接以字符串形式传入，无需文件系统访问。
 * ⚠ 变量通过 Map<String, Any?> 传入（在桥接层由 varsJson 解析而来）。
 * ⚠ 模板语法示例：
 *      Hi {{ user.name }}, you have {{ items.size }} item(s).
 *      {% if score >= 60 %}及格{% else %}不及格{% endif %}
 *      {% for it in items %}- {{ it }}\n{% endfor %}
 *
 * JS 调用示例：
 *   var r = JSON.parse(VDS.runLiquid("Hi {{ name }}", "onResult", '{"name":"tobi"}'));
 */
object LiquidScriptEngine {

    /** 单次渲染输出的最大字符数（512 KB），超出部分截断并附提示 */
    private const val MAX_OUTPUT_CHARS = 512 * 1024

    /** 懒加载 TemplateParser 单例，初始化代价较高，复用同一实例 */
    private val parserLock = ReentrantLock()

    @Volatile private var _parser: TemplateParser? = null

    private fun getParser(): TemplateParser {
        _parser?.let { return it }
        parserLock.lock()
        return try {
            _parser ?: buildParser().also { _parser = it }
        } finally {
            parserLock.unlock()
        }
    }

    private fun buildParser(): TemplateParser {
        // 默认使用 Liquid 标准方言（与 Shopify Liquid 一致）
        return TemplateParser.Builder()
            .withFlavor(Flavor.LIQUID)
            .build()
    }

    // ── 公开 API ──────────────────────────────────────────────────────────────

    /**
     * 同步渲染一段 Liquid 模板。
     *
     * @param template  Liquid 模板字符串（支持 {{ }} 输出、{% %} 标签、过滤器等）
     * @param variables 预注入的变量 Map（从 JSON 解析而来）
     * @return ScriptResult，output 为渲染后的文本，returnValue 同 output
     */
    fun execute(template: String, variables: Map<String, Any?> = emptyMap()): ScriptResult {
        return try {
            val tpl: Template = getParser().parse(template)
            // Liqp 的 render(Map) 接受 Map<String,Object>，这里把 Kotlin Map 直接当 Java Map 传入
            @Suppress("UNCHECKED_CAST")
            val rawMap: MutableMap<String, Any?> = HashMap(variables)
            val rendered: String = tpl.render(rawMap as Map<String, Any?> as Map<String, Any?> as Map<String, Any?>?
                ?: emptyMap<String, Any?>())
            val limited = limitOutput(rendered)
            ScriptResult(success = true, output = limited, returnValue = limited)
        } catch (e: Exception) {
            ScriptResult(
                success = false,
                output  = "",
                error   = "Liquid 渲染错误 [${e.javaClass.simpleName}]: ${e.message}"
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
 * LiquidSession — 持久化 Liquid 渲染会话
 *
 * 持有一组共享变量，可在多次 render() 调用之间保持/累积变量状态。
 * 每次 render() 使用会话变量 + 本次传入额外变量的合集渲染模板。
 *
 * 线程安全：使用 ReentrantLock 序列化并发调用。
 */
class LiquidSession(initialVariables: Map<String, Any?> = emptyMap()) {

    private val lock = ReentrantLock()
    private val vars = mutableMapOf<String, Any?>().also { it.putAll(initialVariables) }

    @Volatile private var closed = false

    /**
     * 渲染模板，合并会话变量与本次额外变量。
     *
     * @param template      Liquid 模板字符串
     * @param extraVars     本次额外变量（不持久化入会话）
     */
    fun render(template: String, extraVars: Map<String, Any?> = emptyMap()): ScriptResult {
        if (closed) return ScriptResult(
            success = false, output = "", error = "Liquid 会话已关闭，请先调用 createLiquidSession() 创建新会话"
        )
        lock.lock()
        return try {
            val merged = mutableMapOf<String, Any?>().also {
                it.putAll(vars)
                it.putAll(extraVars)
            }
            LiquidScriptEngine.execute(template, merged)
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
