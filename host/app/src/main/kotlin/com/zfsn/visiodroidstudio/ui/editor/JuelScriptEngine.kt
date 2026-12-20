package com.zfsn.visiodroidstudio.ui.editor

import de.odysseus.el.ExpressionFactoryImpl
import de.odysseus.el.util.SimpleContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.locks.ReentrantLock
import javax.el.ExpressionFactory
import javax.el.MethodNotFoundException
import javax.el.PropertyNotFoundException
import javax.el.ValueExpression

/**
 * JuelScriptEngine — JUEL（Java Unified EL）表达式执行引擎
 *
 * 原理：标准 Java 统一表达式语言（JSR-341）独立实现，纯 AST 树解析与反射读取，
 *       无动态编译，无字节码生成，完全兼容 Android ART。
 *
 * 库依赖：de.odysseus.juel:juel-impl:2.2.7（含 juel-api / juel-spi）
 *
 * 特性：
 *   - 支持 EL 2.2 完整语法：${expr} 与 #{expr} 两种形式
 *   - 算术运算（+、-、*、/、div、mod、%）
 *   - 比较运算（==、eq、!=、ne、<、lt、>、gt、<=、le、>=、ge）
 *   - 逻辑运算（&&、and、||、or、!、not）
 *   - 三元表达式（condition ? a : b）和 Elvis（condition ?: b）
 *   - 属性访问（bean.property）与数组/Map 下标（list[0]、map['key']）
 *   - 方法调用（obj.method(args)）
 *   - empty 操作符（empty list）
 *   - 通过 SimpleContext 注入任意 Java/Kotlin 对象，表达式内直接访问
 *   - 线程安全：ExpressionFactory 单例，Session 级别用 ReentrantLock 保护
 *
 * 注意：
 *   - JUEL 执行的是单条 EL 表达式，而非多语句脚本（无 if/for/while 块语法）
 *   - 输出捕获：通过注入 print/println 辅助对象实现（与 JEXL 一致）
 *   - 表达式可带 ${...} 包裹，也可直接写裸表达式（引擎自动补全包裹）
 *
 * JS 调用示例（通过 AndroidBridge）：
 *   // 简单算术
 *   var r = JSON.parse(VDS.runJuel("${6 * 7}", "onResult"));
 *   console.log(r.returnValue); // "42"
 *
 *   // 注入变量后访问属性
 *   var r2 = JSON.parse(VDS.runJuel("${name.length()}", "",
 *       JSON.stringify({ name: "Hello" })));
 *   console.log(r2.returnValue); // "5"
 */
object JuelScriptEngine {

    /** 单次脚本输出的最大字符数（256 KB），超出部分截断并附提示 */
    private const val MAX_OUTPUT_CHARS = 256 * 1024

    /**
     * 共享 ExpressionFactory 单例（线程安全，可复用）。
     *
     * ExpressionFactoryImpl 内部维护 AST 缓存与解析器，
     * 多线程并发创建表达式是安全的。
     */
    private val factory: ExpressionFactory = ExpressionFactoryImpl()

    // ── 公开 API ─────────────────────────────────────────────────────────────

    /**
     * 同步执行一条 JUEL EL 表达式。
     *
     * @param expression EL 表达式字符串（支持 ${...}、#{...} 或裸表达式）
     * @param variables  预注入的变量 Map，键为变量名，值为任意对象
     * @return ScriptResult，包含执行是否成功、输出内容、返回值和错误信息
     */
    fun execute(expression: String, variables: Map<String, Any?> = emptyMap()): ScriptResult {
        val baos = ByteArrayOutputStream(4096)
        val ps   = PrintStream(baos, true, StandardCharsets.UTF_8.name())
        return try {
            val context = SimpleContext()

            // 注入 print / println 辅助对象
            injectPrintFunctions(context, ps)

            // 注入用户变量（先转换为 JUEL 兼容类型，避免 Android 上 Introspector 缺失问题）
            variables.forEach { (k, v) ->
                val (converted, type) = toJuelCompatible(v)
                @Suppress("UNCHECKED_CAST")
                context.setVariable(k, factory.createValueExpression(converted, type as Class<Any>))
            }

            // 规范化表达式：若未包裹 ${ } 或 #{ }，自动补 ${ }
            val normalized = normalizeExpression(expression)

            val ve: ValueExpression = factory.createValueExpression(context, normalized, Any::class.java)
            val evalResult = ve.getValue(context)
            ps.flush()

            val stdout      = limitOutput(baos.toString(StandardCharsets.UTF_8.name()))
            val returnValue = formatResult(evalResult)

            ScriptResult(success = true, output = stdout, returnValue = returnValue)
        } catch (e: PropertyNotFoundException) {
            ps.flush()
            ScriptResult(
                success = false,
                output  = limitOutput(baos.toString(StandardCharsets.UTF_8.name())),
                error   = "EL 属性未找到 [PropertyNotFoundException]: ${e.message}"
            )
        } catch (e: MethodNotFoundException) {
            ps.flush()
            ScriptResult(
                success = false,
                output  = limitOutput(baos.toString(StandardCharsets.UTF_8.name())),
                error   = "EL 方法未找到 [MethodNotFoundException]: ${e.message}"
            )
        } catch (e: javax.el.ELException) {
            ps.flush()
            ScriptResult(
                success = false,
                output  = limitOutput(baos.toString(StandardCharsets.UTF_8.name())),
                error   = "EL 表达式错误 [${e.javaClass.simpleName}]: ${e.message}"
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
     * 向 SimpleContext 注入 print / println 可调用辅助对象。
     * JUEL 通过 ValueExpression 调用注入对象的公开方法，
     * 脚本内 print(x) 等价于调用 PrintHelper.call(x)。
     */
    private fun injectPrintFunctions(context: SimpleContext, ps: PrintStream) {
        val printHelper   = JuelPrintHelper(ps, newline = false)
        val printlnHelper = JuelPrintHelper(ps, newline = true)
        context.setVariable("print",
            factory.createValueExpression(printHelper, JuelPrintHelper::class.java))
        context.setVariable("println",
            factory.createValueExpression(printlnHelper, JuelPrintHelper::class.java))
    }

    /**
     * 规范化 EL 表达式：
     * - 若已是 ${...} 或 #{...} 形式，原样返回
     * - 否则，包裹为 ${expr}
     */
    internal fun normalizeExpression(expr: String): String {
        val trimmed = expr.trim()
        return if (trimmed.startsWith("\${") || trimmed.startsWith("#{")) trimmed
        else "\${$trimmed}"
    }

    /** 格式化返回值为字符串，处理 null / Double 精度问题 */
    internal fun formatResult(value: Any?): String = when (value) {
        null       -> ""
        is Double  -> formatDouble(value)
        is Float   -> formatDouble(value.toDouble())
        is Long    -> value.toString()
        is Int     -> value.toString()
        is Boolean -> value.toString()
        else       -> value.toString()
    }

    /**
     * 将 Double 格式化为可读字符串（整数去掉 .0，最多保留 15 位有效数字）。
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

    /**
     * 将值转换为 JUEL/EL 兼容的 Java 类型，避免 Android 上 java.beans.Introspector 缺失。
     *
     * 问题根源：ExpressionFactoryImpl 对注入对象做 BeanInfo 自省时会调用
     * java.beans.Introspector，而 Android 没有该类，导致 NoClassDefFoundError。
     *
     * 解决方案：
     *  - JSONArray  → java.util.ArrayList（EL 中可用 list[0]、list.size() 等）
     *  - JSONObject → java.util.LinkedHashMap（EL 中可用 map['key']、map.key 等）
     *  - 其他基础类型（String/Int/Long/Double/Boolean/null）直接使用，无需转换。
     *
     * @return Pair<转换后的值, 对应的 Class>
     */
    internal fun toJuelCompatible(value: Any?): Pair<Any?, Class<*>> {
        return when (value) {
            null             -> null to Any::class.java
            is JSONArray     -> {
                val list = ArrayList<Any?>(value.length())
                for (i in 0 until value.length()) {
                    list.add(toJuelCompatible(value.opt(i)).first)
                }
                list to java.util.List::class.java
            }
            is JSONObject    -> {
                val map = java.util.LinkedHashMap<String, Any?>()
                value.keys().forEach { k -> map[k] = toJuelCompatible(value.opt(k)).first }
                map to java.util.Map::class.java
            }
            is String        -> value to String::class.java
            is Int           -> value to Int::class.javaObjectType
            is Long          -> value to Long::class.javaObjectType
            is Double        -> value to Double::class.javaObjectType
            is Float         -> value to Float::class.javaObjectType
            is Boolean       -> value to Boolean::class.javaObjectType
            is java.util.List<*> -> value to java.util.List::class.java
            is java.util.Map<*,*> -> value to java.util.Map::class.java
            else             -> value to value.javaClass
        }
    }

    /**
     * JuelPrintHelper — 可在 JUEL 表达式中通过 print(x) / println(x) 调用。
     *
     * JUEL 通过 SimpleContext 注入对象后，使用 ValueExpression 调用其 call() 方法。
     * 脚本内写 ${print(someVar)} 时，引擎会反射调用 call(someVar)。
     */
    class JuelPrintHelper(private val ps: PrintStream, private val newline: Boolean) {
        fun call(arg: Any?): String {
            if (newline) ps.println(arg?.toString() ?: "null")
            else         ps.print(arg?.toString() ?: "null")
            return ""
        }
        fun call(): String {
            if (newline) ps.println()
            return ""
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────

/**
 * JuelSession — 持久化 JUEL 会话
 *
 * 维护一个长生命周期的 SimpleContext，多次调用 eval() 共享同一变量空间。
 * 适合需要跨多次表达式调用保留状态的场景。
 *
 * ── 线程安全 ────────────────────────────────────────────────────────────────
 *  使用 ReentrantLock 对 eval() / set() / get() 加锁，保证同一会话在多线程
 *  环境下串行执行，避免 SimpleContext 数据竞争。
 *
 * 用法：
 *   val session = JuelSession(mapOf("x" to 10))
 *   session.eval("\${x + 5}")   // 返回 "15"（仅计算，不修改 x）
 *   session.set("y", 20)
 *   session.eval("\${x + y}")  // 返回 "30"
 *   session.close()
 */
class JuelSession(initialVariables: Map<String, Any?> = emptyMap()) {

    private val factory: ExpressionFactory = ExpressionFactoryImpl()
    private val context  = SimpleContext()
    private val outputBaos = ByteArrayOutputStream(4096)
    private val ps         = PrintStream(outputBaos, true, StandardCharsets.UTF_8.name())
    private val lock       = ReentrantLock()

    /** 是否已关闭，关闭后 eval() 立即返回错误 */
    @Volatile private var closed = false

    init {
        context.setVariable("print",
            factory.createValueExpression(JuelScriptEngine.JuelPrintHelper(ps, newline = false),
                JuelScriptEngine.JuelPrintHelper::class.java))
        context.setVariable("println",
            factory.createValueExpression(JuelScriptEngine.JuelPrintHelper(ps, newline = true),
                JuelScriptEngine.JuelPrintHelper::class.java))
        initialVariables.forEach { (k, v) ->
            val (converted, type) = JuelScriptEngine.toJuelCompatible(v)
            @Suppress("UNCHECKED_CAST")
            context.setVariable(k, factory.createValueExpression(converted, type as Class<Any>))
        }
    }

    /**
     * 在当前会话中执行一条 JUEL EL 表达式，共享会话变量。
     * 线程安全：同一会话的并发 eval() 调用会串行排队执行。
     */
    fun eval(expression: String): ScriptResult {
        if (closed) {
            return ScriptResult(success = false, output = "", error = "会话已关闭，请先调用 createJuelSession() 创建新会话")
        }
        lock.lock()
        return try {
            outputBaos.reset()
            val normalized = JuelScriptEngine.normalizeExpression(expression)
            val ve: ValueExpression = factory.createValueExpression(context, normalized, Any::class.java)
            val evalResult = ve.getValue(context)
            val stdout = JuelScriptEngine.limitOutput(outputBaos.toString(StandardCharsets.UTF_8.name()))
            ScriptResult(success = true, output = stdout, returnValue = JuelScriptEngine.formatResult(evalResult))
        } catch (e: PropertyNotFoundException) {
            ScriptResult(
                success = false,
                output  = JuelScriptEngine.limitOutput(outputBaos.toString(StandardCharsets.UTF_8.name())),
                error   = "EL 属性未找到 [PropertyNotFoundException]: ${e.message}"
            )
        } catch (e: MethodNotFoundException) {
            ScriptResult(
                success = false,
                output  = JuelScriptEngine.limitOutput(outputBaos.toString(StandardCharsets.UTF_8.name())),
                error   = "EL 方法未找到 [MethodNotFoundException]: ${e.message}"
            )
        } catch (e: javax.el.ELException) {
            ScriptResult(
                success = false,
                output  = JuelScriptEngine.limitOutput(outputBaos.toString(StandardCharsets.UTF_8.name())),
                error   = "EL 表达式错误 [${e.javaClass.simpleName}]: ${e.message}"
            )
        } catch (e: Exception) {
            ScriptResult(
                success = false,
                output  = JuelScriptEngine.limitOutput(outputBaos.toString(StandardCharsets.UTF_8.name())),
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
        try {
            val (converted, type) = JuelScriptEngine.toJuelCompatible(value)
            @Suppress("UNCHECKED_CAST")
            context.setVariable(name, factory.createValueExpression(converted, type as Class<Any>))
        } catch (_: Exception) {
        } finally {
            lock.unlock()
        }
    }

    /**
     * 从会话中读取变量的当前值（将注入的 ValueExpression 求值返回）。
     */
    fun get(name: String): Any? {
        if (closed) return null
        lock.lock()
        return try {
            val ve = context.variableMapper?.resolveVariable(name) ?: return null
            ve.getValue(context)
        } catch (_: Exception) {
            null
        } finally {
            lock.unlock()
        }
    }

    /**
     * 关闭会话，标记为已关闭并释放输出缓冲区。
     */
    fun close() {
        closed = true
        try { outputBaos.reset() } catch (_: Exception) {}
    }
}
