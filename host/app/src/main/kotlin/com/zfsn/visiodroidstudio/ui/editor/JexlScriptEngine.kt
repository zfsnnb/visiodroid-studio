package com.zfsn.visiodroidstudio.ui.editor

import org.apache.commons.jexl3.JexlBuilder
import org.apache.commons.jexl3.JexlContext
import org.apache.commons.jexl3.JexlEngine
import org.apache.commons.jexl3.JexlException
import org.apache.commons.jexl3.MapContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.locks.ReentrantLock

/**
 * JexlScriptEngine — Apache Commons JEXL3 脚本执行引擎（Editor 模块）
 *
 * 原理：Apache 官方出品，基于 AST 抽象语法树纯解释执行，语法极像 JS（ES5 子集）。
 *       零字节码生成，零 DEX 热加载，完全兼容 Android ART。
 *
 * 库：org.apache.commons:commons-jexl3:3.3
 *
 * 特性：
 *   - 语法接近 JavaScript（变量声明、函数、条件、循环、算术、字符串操作等）
 *   - 支持通过 MapContext 注入任意 Java/Kotlin 对象，脚本内直接调用
 *   - 线程安全：JexlEngine 实例为单例共享，Expression/Script 评估线程安全
 *   - 支持持久化会话（JexlSession），多次 eval 共享 MapContext 变量空间
 *   - 整数浮点自动格式化，与其他引擎返回风格一致
 *
 * JS 调用示例（通过 AndroidBridge）：
 *   // 简单脚本
 *   var r = JSON.parse(VDS.runJexl("var x = 6 * 7; x", "onResult"));
 *   console.log(r.returnValue); // "42"
 *
 *   // 带变量注入
 *   var r2 = JSON.parse(VDS.runJexl("greeting + ' ' + name", "",
 *       JSON.stringify({greeting: "Hello", name: "World"})));
 *   console.log(r2.returnValue); // "Hello World"
 */
object JexlScriptEngine {

    /** 单次脚本输出的最大字符数（256 KB），超出部分截断并附提示 */
    private const val MAX_OUTPUT_CHARS = 256 * 1024

    /**
     * 共享 JexlEngine 单例。
     *
     * silent(true)  — 关闭内部日志输出，防止污染 Android logcat
     * strict(false) — 宽松模式：访问不存在的变量返回 null 而非抛异常，
     *                 与 JS 行为一致，更适合用户脚本
     * cache(512)    — 缓存最近 512 条表达式的 AST，重复执行同一脚本无需重新解析
     */
    private val engine: JexlEngine by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        JexlBuilder()
            .silent(true)
            .strict(false)
            .cache(512)
            .create()
    }

    // ── 公开 API ─────────────────────────────────────────────────────────────

    /**
     * 同步执行一段 JEXL3 脚本。
     *
     * @param code      JEXL3 脚本代码字符串
     * @param variables 预注入的变量 Map，键为变量名，值为任意对象
     * @return ScriptResult，包含执行是否成功、输出内容、返回值和错误信息
     */
    fun execute(code: String, variables: Map<String, Any?> = emptyMap()): ScriptResult {
        val baos = ByteArrayOutputStream(4096)
        val ps   = PrintStream(baos, true, StandardCharsets.UTF_8.name())
        return try {
            val context: JexlContext = MapContext()
            // 注入 print / println 辅助函数，使脚本可以向 output 写内容
            context.set("__out__", ps)
            variables.forEach { (k, v) -> context.set(k, v) }

            // 注入 print/println 为可调用对象
            injectPrintFunctions(context, ps)

            val script = engine.createScript(code)
            val evalResult = script.execute(context)
            ps.flush()
            val stdout = limitOutput(baos.toString(StandardCharsets.UTF_8.name()))
            val returnValue = formatResult(evalResult)

            ScriptResult(success = true, output = stdout, returnValue = returnValue)
        } catch (e: JexlException) {
            ps.flush()
            ScriptResult(
                success = false,
                output  = limitOutput(baos.toString(StandardCharsets.UTF_8.name())),
                error   = buildJexlError(e)
            )
        } catch (e: Exception) {
            ps.flush()
            ScriptResult(
                success = false,
                output  = limitOutput(baos.toString(StandardCharsets.UTF_8.name())),
                error   = "未知错误 [${e.javaClass.simpleName}]: ${e.message}"
            )
        }
    }

    // ── 内部工具 ─────────────────────────────────────────────────────────────

    /**
     * 向 JexlContext 注入 print / println 可调用辅助对象。
     * JEXL3 中无内置 print，通过注入 PrintHelper 实现 print(x) / println(x) 语法。
     */
    private fun injectPrintFunctions(context: JexlContext, ps: PrintStream) {
        context.set("print",   PrintHelper(ps, newline = false))
        context.set("println", PrintHelper(ps, newline = true))
    }

    /** 格式化返回值为字符串，处理 null / Double 精度问题 */
    internal fun formatResult(value: Any?): String = when (value) {
        null          -> ""
        is Double     -> formatDouble(value)
        is Float      -> formatDouble(value.toDouble())
        is Long       -> value.toString()
        is Int        -> value.toString()
        is Boolean    -> value.toString()
        else          -> value.toString()
    }

    /**
     * 将 Double 格式化为可读字符串（整数去掉 .0，保留最多 15 位有效数字）。
     * 与 MxParserEngine.formatDouble 保持一致风格。
     */
    private fun formatDouble(value: Double): String {
        if (value.isInfinite()) return if (value > 0) "Infinity" else "-Infinity"
        if (value.isNaN()) return "NaN"
        if (value == Math.floor(value) && value >= Long.MIN_VALUE && value <= Long.MAX_VALUE) {
            return value.toLong().toString()
        }
        val s = "%.15g".format(value).trimEnd('0').trimEnd('.')
        return s.ifBlank { "0" }
    }

    /** 截断超长输出，附加提示信息 */
    internal fun limitOutput(raw: String): String {
        if (raw.length <= MAX_OUTPUT_CHARS) return raw
        return raw.take(MAX_OUTPUT_CHARS) +
                "\n… [输出已截断，超过 ${MAX_OUTPUT_CHARS / 1024} KB 限制]"
    }

    /** 从 JexlException 提取可读错误信息 */
    private fun buildJexlError(e: JexlException): String {
        val info = e.info
        return if (info != null) {
            "JEXL 执行错误 [行 ${info.line} 列 ${info.column}]: ${e.message}"
        } else {
            "JEXL 执行错误 [${e.javaClass.simpleName}]: ${e.message}"
        }
    }

    /**
     * PrintHelper — 可在 JEXL 脚本中作为函数对象调用。
     *
     * JEXL3 支持通过 context.set("fn", obj) 将对象注入，
     * 然后脚本内调用 fn(arg) 等价于 obj.call(arg)（通过 JexlArithmetic 分派）。
     * 这里利用 Callable 接口实现 print(x) / println(x) 两种形式。
     *
     * 注意：JEXL3 调用注入对象的方式是识别对象方法，
     *       因此此处提供 call(arg) 方法供引擎识别。
     */
    class PrintHelper(private val ps: PrintStream, private val newline: Boolean) {
        fun call(arg: Any?): Any? {
            if (newline) ps.println(arg?.toString() ?: "null")
            else         ps.print(arg?.toString() ?: "null")
            return null
        }
        // 无参版本
        fun call(): Any? {
            if (newline) ps.println()
            return null
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
/**
 * JexlSession — 持久化 JEXL3 会话
 *
 * 维护一个长生命周期的 MapContext，多次调用 eval() 共享同一变量空间。
 * 适合需要跨多次脚本调用保留状态的场景。
 *
 * ── 线程安全 ────────────────────────────────────────────────────────────────
 *  JexlSession 不支持并发调用，使用 ReentrantLock 对 eval() 加锁，保证同一
 *  会话在多线程环境下串行执行，避免 MapContext 数据竞争。
 *
 * 用法：
 *   val session = JexlSession(mapOf("x" to 10))
 *   session.eval("x = x + 5")
 *   session.eval("x * 2")  // 返回 30
 *   session.close()
 */
class JexlSession(initialVariables: Map<String, Any?> = emptyMap()) {

    private val engine: JexlEngine = JexlBuilder()
        .silent(true)
        .strict(false)
        .cache(256)
        .create()

    private val context  = MapContext()
    private val outputBaos = ByteArrayOutputStream(4096)
    private val ps         = PrintStream(outputBaos, true, StandardCharsets.UTF_8.name())
    private val lock       = ReentrantLock()

    /** 是否已关闭，关闭后 eval() 立即返回错误 */
    @Volatile private var closed = false

    init {
        context.set("print",   JexlScriptEngine.PrintHelper(ps, newline = false))
        context.set("println", JexlScriptEngine.PrintHelper(ps, newline = true))
        initialVariables.forEach { (k, v) -> context.set(k, v) }
    }

    /**
     * 在当前会话中执行 JEXL3 脚本代码，共享会话变量。
     * 线程安全：同一会话的并发 eval() 调用会串行排队执行。
     */
    fun eval(code: String): ScriptResult {
        if (closed) {
            return ScriptResult(success = false, output = "", error = "会话已关闭，请先调用 createJexlSession() 创建新会话")
        }
        lock.lock()
        return try {
            outputBaos.reset()
            val script = engine.createScript(code)
            val evalResult = script.execute(context)
            val stdout = JexlScriptEngine.limitOutput(outputBaos.toString(StandardCharsets.UTF_8.name()))
            ScriptResult(success = true, output = stdout, returnValue = JexlScriptEngine.formatResult(evalResult))
        } catch (e: JexlException) {
            val info = e.info
            val errMsg = if (info != null) {
                "JEXL 执行错误 [行 ${info.line} 列 ${info.column}]: ${e.message}"
            } else {
                "JEXL 执行错误 [${e.javaClass.simpleName}]: ${e.message}"
            }
            ScriptResult(
                success = false,
                output  = JexlScriptEngine.limitOutput(outputBaos.toString(StandardCharsets.UTF_8.name())),
                error   = errMsg
            )
        } catch (e: Exception) {
            ScriptResult(
                success = false,
                output  = JexlScriptEngine.limitOutput(outputBaos.toString(StandardCharsets.UTF_8.name())),
                error   = "未知错误 [${e.javaClass.simpleName}]: ${e.message}"
            )
        } finally {
            lock.unlock()
        }
    }

    /**
     * 向会话中注入/更新变量。
     */
    fun set(name: String, value: Any?) {
        if (closed) return
        lock.lock()
        try { context.set(name, value) } finally { lock.unlock() }
    }

    /**
     * 从会话中读取变量值。
     */
    fun get(name: String): Any? {
        if (closed) return null
        lock.lock()
        return try { context.get(name) } finally { lock.unlock() }
    }

    /**
     * 关闭会话，标记为已关闭并释放输出缓冲区。
     */
    fun close() {
        closed = true
        try { outputBaos.reset() } catch (_: Exception) {}
    }
}
