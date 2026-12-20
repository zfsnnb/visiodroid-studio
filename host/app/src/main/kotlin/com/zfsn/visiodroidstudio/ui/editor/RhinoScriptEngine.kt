package com.zfsn.visiodroidstudio.ui.editor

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
 * 封装 Mozilla Rhino，支持从 JS 桥接层调用，
 * 在 Android 端执行 ECMAScript 5.1（ES5）脚本代码，并将结果/输出回调给 JS。
 *
 * ⚠ 重要说明：
 *   - 使用解释模式（optimizationLevel = -1）运行，Android 不允许运行时生成 DEX
 *   - 支持完整 ES5 语法：函数、闭包、原型链、JSON、RegExp 等
 *   - 可通过预注入变量将 Android 原生对象（context / bridge 等）传入脚本
 *   - 访问 Java 对象方法时使用标准 JS 点语法：context.getPackageName()
 *   - print() / println() 已内置，输出结果会被捕获并作为 output 字段返回
 *
 * 典型用法（通过 AndroidBridge 的 JS 桥调用）：
 *   VDS.runRhino(`
 *     var pkg = context.getPackageName();
 *     print("包名: " + pkg);
 *     pkg;
 *   `, "onResult");
 *
 * ── 优化说明 ────────────────────────────────────────────────────────────────
 *  1. Context.enter() / Context.exit() 严格配对（try/finally 保证），防止 Context 泄漏。
 *  2. 每次 execute() 新建独立 Scope，完全隔离，不会产生变量污染。
 *  3. 使用 StringBuilder 捕获 print() 输出，MAX_OUTPUT_CHARS 限制 OOM 风险。
 *  4. RhinoSession 保持 Scope 持久化，每次 eval() 进入/退出 Context，
 *     同一 Scope 跨调用共享变量状态（计数器、缓存等）。
 *  5. RhinoSession 使用 ReentrantLock 保证同一会话内多线程串行调用安全。
 *  6. closed 标志防止已关闭会话被继续使用。
 * ───────────────────────────────────────────────────────────────────────────
 */
object RhinoScriptEngine {

    /** 单次脚本输出的最大字符数（256 KB），超出部分截断并附提示。 */
    private const val MAX_OUTPUT_CHARS = 256 * 1024

    /**
     * 同步执行一段 JavaScript（ES5）脚本。
     *
     * @param code      JavaScript 脚本代码字符串
     * @param variables 预注入的变量 Map，键为变量名，值为任意 Java 对象（自动包装为 JS 对象）
     * @return ScriptResult 包含执行是否成功、stdout 输出、返回值和错误信息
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
     * 创建标准 Scope（initStandardObjects）并注入 print / println 函数。
     *
     * @param cx     已 enter() 的 Rhino Context
     * @param output 输出捕获 StringBuilder，print() 调用时追加到此处
     */
    internal fun createScope(cx: Context, output: StringBuilder): ScriptableObject {
        val scope = cx.initStandardObjects()

        // ── 注入 print / println 函数 ─────────────────────────────────────────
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
     *
     * @param scope     目标 Scope
     * @param cx        当前 Context
     * @param variables 变量 Map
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
     * - undefined / null → 空字符串
     * - NativeJavaObject → unwrap 后 toString
     * - 其他 → Context.toString()
     */
    internal fun jsValueToString(value: Any?, scope: Scriptable): String = when {
        value == null || value === Undefined.instance -> ""
        value is NativeJavaObject                    -> value.unwrap()?.toString() ?: ""
        else                                          -> Context.toString(value)
    }

    /** 限制输出长度，超出时截断并追加提示。 */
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
 * 适用于需要跨多次脚本调用共享状态的场景（如计数器、游戏状态、累积数据等）。
 *
 * ── 实现要点 ────────────────────────────────────────────────────────────────
 *  - Rhino Context 是线程局部对象，每次 eval() 调用均 enter/exit。
 *  - Scope（ScriptableObject）是普通对象，可跨调用复用，是变量持久化的关键。
 *  - print / println 函数在每次 eval() 开始时重新绑定到当前轮次的 StringBuilder，
 *    确保 output 输出准确归属于当次调用。
 *  - ReentrantLock 保证同一会话在多线程环境下串行调用，防止 Scope 状态混乱。
 *
 * 用法：
 *   val session = RhinoSession(mapOf("context" to context))
 *   session.eval("var count = 0;")
 *   session.eval("count += 1; print(count);")  // 输出 1
 *   session.eval("count += 1; print(count);")  // 输出 2
 *   session.close()
 * ───────────────────────────────────────────────────────────────────────────
 *
 * @param initialVars 初始注入的变量（创建时一次性注入，后续调用仍可访问）
 */
class RhinoSession(initialVars: Map<String, Any?> = emptyMap()) {

    private val lock = ReentrantLock()

    /** 会话是否已关闭 */
    @Volatile private var closed = false

    /**
     * 持久化 Scope，跨 eval 调用共享所有变量和函数定义。
     * 初始化时进入一次 Context 完成 Scope 创建 + 初始变量注入后立即退出。
     */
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

    /**
     * 在会话 Scope 上下文中执行脚本（变量跨调用保留）。
     *
     * @param code JavaScript 脚本代码
     * @return ScriptResult 执行结果
     */
    fun eval(code: String): ScriptResult {
        if (closed) return ScriptResult(
            success = false,
            output  = "",
            error   = "会话已关闭，请先调用 createRhinoSession() 重新创建"
        )

        lock.lock()
        try {
            val output = StringBuilder()
            val cx = Context.enter()
            cx.optimizationLevel = -1
            return try {
                // 每次调用前重新绑定 print 到当前轮次的 output StringBuilder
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

    /**
     * 向会话 Scope 中注入/更新变量（可在 eval() 之间动态修改变量）。
     *
     * @param name  变量名
     * @param value Java 对象（自动包装为 JS 对象），null 注入为 JS null
     */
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

    /**
     * 从会话 Scope 中读取变量（以字符串形式返回）。
     *
     * @param name 变量名
     * @return 变量的字符串表示，变量不存在或为 undefined 时返回空字符串
     */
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

    /**
     * 关闭会话，标记为已关闭。
     * 关闭后所有 eval / set / get 调用均会被拒绝，Scope 由 GC 负责回收。
     */
    fun close() {
        closed = true
    }
}
