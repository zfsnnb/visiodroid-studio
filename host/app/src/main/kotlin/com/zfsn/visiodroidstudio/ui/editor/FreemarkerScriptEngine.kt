package com.zfsn.visiodroidstudio.ui.editor

import freemarker.cache.StringTemplateLoader
import freemarker.template.Configuration
import freemarker.template.TemplateExceptionHandler
import java.io.StringWriter
import java.util.concurrent.locks.ReentrantLock

/**
 * FreemarkerScriptEngine — Apache FreeMarker 模板引擎
 *
 * 封装 Apache FreeMarker（org.freemarker:freemarker-gae:2.3.34），支持从 JS 桥接层
 * （AndroidBridge/VDS）调用，在 Android 端将 FreeMarker 模板字符串渲染为文本输出。
 *
 * ⚠ 必须使用 freemarker-gae 变体：标准版 freemarker 内部 TemplateNodeModel 接口
 *   继承了 javax.swing.tree.TreeNode，Android ART 无 Swing，运行时抛
 *   NoClassDefFoundError。freemarker-gae 裁掉了全部 Swing/AWT 依赖。
 * ⚠ 纯 Java FTL 解析与渲染，零字节码生成，完全兼容 Android ART。
 * ⚠ 每次 execute() 独立创建 Configuration + StringTemplateLoader，
 *   避免多线程共享 loader 时的 putTemplate/getTemplate 竞态问题。
 *
 * FreeMarker 语法速查：
 *   ${name}                       — 输出变量
 *   ${price?string["0.00"]}       — 格式化数字
 *   <#if condition>…</#if>        — 条件
 *   <#list items as item>…</#list>— 循环
 *   <#assign x = 1>               — 赋值
 *   ${name!"默认值"}               — 空值默认
 *   <#macro name>…</#macro> / <@name /> — 宏定义与调用
 *
 * JS 调用示例：
 *   var r = JSON.parse(VDS.runFreemarker(
 *     'Hello, ${name}! You have ${count} messages.',
 *     "onResult",
 *     '{"name":"Alice","count":3}'
 *   ));
 *   console.log(r.output); // "Hello, Alice! You have 3 messages."
 */
object FreemarkerScriptEngine {

    /** 单次渲染输出的最大字符数（512 KB），超出部分截断并附提示 */
    private const val MAX_OUTPUT_CHARS = 512 * 1024

    // ── 公开 API ──────────────────────────────────────────────────────────────

    /**
     * 同步渲染一段 FreeMarker 模板。
     *
     * @param template  FreeMarker 模板字符串（FTL 语法）
     * @param variables 预注入的变量 Map（从 JSON 解析而来）
     * @return ScriptResult，output / returnValue 均为渲染后的文本
     */
    fun execute(template: String, variables: Map<String, Any?> = emptyMap()): ScriptResult {
        return try {
            // 每次独立创建 Configuration + StringTemplateLoader，
            // 彻底规避多线程共享 loader 时的并发竞态。
            val loader = StringTemplateLoader()
            val templateKey = "tpl"
            loader.putTemplate(templateKey, template)

            val cfg = Configuration(Configuration.VERSION_2_3_34).apply {
                setTemplateLoader(loader)
                defaultEncoding          = "UTF-8"
                templateExceptionHandler = TemplateExceptionHandler.RETHROW_HANDLER
                logTemplateExceptions    = false
                wrapUncheckedExceptions  = true
                locale                   = java.util.Locale.ROOT
            }

            val ftl    = cfg.getTemplate(templateKey)
            val writer = StringWriter()
            ftl.process(variables, writer)

            val rendered = limitOutput(writer.toString())
            ScriptResult(success = true, output = rendered, returnValue = rendered)

        } catch (e: freemarker.template.TemplateException) {
            ScriptResult(
                success = false,
                output  = "",
                error   = "FreeMarker 模板错误: ${e.message?.lines()?.firstOrNull() ?: e.message}"
            )
        } catch (e: Exception) {
            ScriptResult(
                success = false,
                output  = "",
                error   = "FreeMarker 渲染错误 [${e.javaClass.simpleName}]: ${e.message}"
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
 * FreemarkerSession — 持久化 FreeMarker 渲染会话
 *
 * 持有一组共享变量（数据模型），可在多次 render() 调用之间保持/累积变量状态。
 * 线程安全：使用 ReentrantLock 序列化并发调用。
 */
class FreemarkerSession(initialVariables: Map<String, Any?> = emptyMap()) {

    private val lock = ReentrantLock()
    private val vars = mutableMapOf<String, Any?>().also { it.putAll(initialVariables) }

    @Volatile private var closed = false

    /**
     * 渲染模板，合并会话变量与本次额外变量。
     *
     * @param template  FreeMarker 模板字符串
     * @param extraVars 本次额外变量（不持久化入会话）
     */
    fun render(template: String, extraVars: Map<String, Any?> = emptyMap()): ScriptResult {
        if (closed) return ScriptResult(
            success = false, output = "", error = "会话已关闭，请先调用 createFreemarkerSession() 创建新会话"
        )
        lock.lock()
        return try {
            val merged = mutableMapOf<String, Any?>().also {
                it.putAll(vars)
                it.putAll(extraVars)
            }
            FreemarkerScriptEngine.execute(template, merged)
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
