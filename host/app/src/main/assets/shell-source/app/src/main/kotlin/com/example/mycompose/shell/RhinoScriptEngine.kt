package com.example.mycompose.shell

import org.mozilla.javascript.BaseFunction
import org.mozilla.javascript.Context
import org.mozilla.javascript.NativeJavaObject
import org.mozilla.javascript.RhinoException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import java.util.concurrent.locks.ReentrantLock

/**
 * RhinoScriptEngine — Mozilla Rhino JavaScript 脚本运行引擎
 *
 * 封装 Mozilla Rhino，支持从 JS 桥接层（AndroidBridge/VDS）调用，
 * 在 Android 端执行 ECMAScript 5.1（ES5）脚本代码，并将结果/输出回调给 JS。
 *
 * ⚠ 使用解释模式（optimizationLevel = -1）运行，Android 不允许运行时生成 DEX。
 * ⚠ 预注入变量：context（Android Context）、bridge（AndroidBridge）、TAG（标签）。
 * ⚠ 访问 Java 对象时使用点语法：context.getPackageName()。
 * ⚠ print() / println() 内置可用，输出会被捕获并作为 output 字段返回。
 *
 * JS 调用示例：
 *   var r = JSON.parse(VDS.runRhino('var x=1+1; print(x); x;', "onResult"));
 */
object RhinoScriptEngine {

    /** 单次脚本输出的最大字符数（256 KB），超出部分截断并附提示 */
    private const val MAX_OUTPUT_CHARS = 256 * 1024

    /**
     * 同步执行一段 JavaScript（ES5）脚本。
     *
     * @param code      JavaScript 脚本代码字符串
     * @param variables 预注入的变量 Map
     * @return ScriptResult
     */
    fun execute(code: String, variables: Map<String, Any?> = emptyMap()): ScriptResult {
        val output = StringBuilder()
        val cx = Context.enter()
        return try {
            cx.optimizationLevel = -1   // ⚠ Android 必须为 -1（解释模式）
            val scope = createScope(cx, output)
            injectVariables(scope, cx, variables)

            val result = cx.evaluateString(scope, code, "script", 1, null)

            val stdout      = limitOutput(output.toString())
            val returnValue = jsValueToString(result, scope)

            ScriptResult(success = true, output = stdout, returnValue = returnValue)
        } catch (e: RhinoException) {
            ScriptResult(
                success = false,
                output  = limitOutput(output.toString()),
                error   = "JavaScript 运行错误 [第 ${e.lineNumber()} 行]: ${e.details()}"
            )
        } catch (e: Exception) {
            ScriptResult(
                success = false,
                output  = limitOutput(output.toString()),
                error   = "未知错误 [${e.javaClass.simpleName}]: ${e.message}"
            )
        } finally {
            Context.exit()
        }
    }

    /**
     * 创建标准 Scope 并注入 print / println 函数。
     */
    internal fun createScope(cx: Context, output: StringBuilder): ScriptableObject {
        val scope = cx.initStandardObjects()

        val printFn = object : BaseFunction() {
            override fun getFunctionName(): String = "print"
            override fun call(
                cx: Context, scope: Scriptable, thisObj: Scriptable?, args: Array<Any?>
            ): Any {
                val line = args.joinToString(" ") { Context.toString(it) }
                output.append(line).append("\n")
                return Undefined.instance
            }
        }
        ScriptableObject.putProperty(scope, "print",   printFn)
        ScriptableObject.putProperty(scope, "println", printFn)

        return scope
    }

    /**
     * 将 Java 对象注入到 Rhino Scope（null 值注入为 JS null）。
     */
    internal fun injectVariables(
        scope: ScriptableObject,
        cx: Context,
        variables: Map<String, Any?>
    ) {
        variables.forEach { (key, value) ->
            val jsValue = if (value != null) Context.javaToJS(value, scope) else null
            ScriptableObject.putProperty(scope, key, jsValue)
        }
    }

    /**
     * 将 Rhino 返回值统一转换为字符串。
     */
    internal fun jsValueToString(value: Any?, scope: Scriptable): String = when {
        value == null || value === Undefined.instance -> ""
        value is NativeJavaObject                    -> value.unwrap()?.toString() ?: ""
        else                                          -> Context.toString(value)
    }

    /** 限制输出长度，超出时截断并追加提示 */
    fun limitOutput(s: String): String =
        if (s.length > MAX_OUTPUT_CHARS)
            s.substring(0, MAX_OUTPUT_CHARS) + "\n…(输出已截断)"
        else s
}

// ─────────────────────────────────────────────────────────────────────────────

/**
 * RhinoSession — 持久化 Rhino JavaScript 会话
 *
 * 持有一个共享 ScriptableObject（Scope），变量在多次 eval() 调用之间保持共享。
 * 适用于需要跨多次脚本调用共享状态的场景（如计数器、游戏状态等）。
 *
 * 线程安全：使用 ReentrantLock 序列化并发调用。
 */
class RhinoSession(initialVars: Map<String, Any?> = emptyMap()) {

    private val lock = ReentrantLock()

    @Volatile private var closed = false

    private val scope: ScriptableObject = run {
        val cx = Context.enter()
        cx.optimizationLevel = -1
        try {
            val s = cx.initStandardObjects()
            RhinoScriptEngine.injectVariables(s, cx, initialVars)
            s
        } finally {
            Context.exit()
        }
    }

    fun eval(code: String): ScriptResult {
        if (closed) return ScriptResult(
            success = false, output = "", error = "会话已关闭，请先调用 createRhinoSession() 重新创建"
        )
        lock.lock()
        try {
            val output = StringBuilder()
            val cx = Context.enter()
            cx.optimizationLevel = -1
            return try {
                val printFn = object : BaseFunction() {
                    override fun getFunctionName(): String = "print"
                    override fun call(
                        cx: Context, scope: Scriptable, thisObj: Scriptable?, args: Array<Any?>
                    ): Any {
                        val line = args.joinToString(" ") { Context.toString(it) }
                        output.append(line).append("\n")
                        return Undefined.instance
                    }
                }
                ScriptableObject.putProperty(scope, "print",   printFn)
                ScriptableObject.putProperty(scope, "println", printFn)

                val result      = cx.evaluateString(scope, code, "session", 1, null)
                val stdout      = RhinoScriptEngine.limitOutput(output.toString())
                val returnValue = RhinoScriptEngine.jsValueToString(result, scope)

                ScriptResult(success = true, output = stdout, returnValue = returnValue)
            } catch (e: RhinoException) {
                ScriptResult(
                    success = false,
                    output  = RhinoScriptEngine.limitOutput(output.toString()),
                    error   = "JavaScript 运行错误 [第 ${e.lineNumber()} 行]: ${e.details()}"
                )
            } catch (e: Exception) {
                ScriptResult(
                    success = false,
                    output  = RhinoScriptEngine.limitOutput(output.toString()),
                    error   = "未知错误 [${e.javaClass.simpleName}]: ${e.message}"
                )
            } finally {
                Context.exit()
            }
        } finally {
            lock.unlock()
        }
    }

    fun set(name: String, value: Any?) {
        if (closed) return
        lock.lock()
        try {
            val cx = Context.enter()
            cx.optimizationLevel = -1
            try {
                val jsValue = if (value != null) Context.javaToJS(value, scope) else null
                ScriptableObject.putProperty(scope, name, jsValue)
            } finally {
                Context.exit()
            }
        } catch (_: Exception) {
        } finally {
            lock.unlock()
        }
    }

    fun get(name: String): String {
        if (closed) return ""
        lock.lock()
        return try {
            val cx = Context.enter()
            cx.optimizationLevel = -1
            try {
                val raw = ScriptableObject.getProperty(scope, name)
                RhinoScriptEngine.jsValueToString(raw, scope)
            } finally {
                Context.exit()
            }
        } catch (_: Exception) {
            ""
        } finally {
            lock.unlock()
        }
    }

    fun close() {
        closed = true
    }
}

