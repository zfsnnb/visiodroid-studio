package com.zfsn.visiodroidstudio.ui.editor

import bsh.EvalError
import bsh.Interpreter
import bsh.TargetError
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.locks.ReentrantLock

/**
 * BshScriptEngine — BeanShell Java 脚本运行引擎
 *
 * 封装 BeanShell Interpreter，支持从 JS 桥接层调用，
 * 在 Android 端执行 Java 风格的脚本代码，并将结果/输出回调给 JS。
 *
 * ⚠ 重要说明：
 *   - BeanShell 支持完整 Java 语法（循环、对象创建、调用 Android API 等）
 *   - 不支持 Kotlin 专有语法（val/var/fun/data class/扩展函数/协程等）
 *   - 可通过预注入变量将 Android 原生对象（context / bridge 等）传入脚本
 *
 * 典型用法（通过 AndroidBridge 的 JS 桥调用）：
 *   VDS.runJava(`
 *     import com.zfsn.visiodroidstudio.ui.expressive.Toast;
 *     Toast.makeText(context, "Hello from Java!", Toast.LENGTH_SHORT).show();
 *   `, "onResult");
 *
 * ── 优化说明 ────────────────────────────────────────────────────────────────
 *  1. 使用 ByteArrayOutputStream 替代 StringBuilder 接收输出流，避免多字节
 *     UTF-8 字符在逐字节 write(int) 路径下出现乱码问题。
 *  2. BshSession 使用 ReentrantLock 保证同一会话内多线程串行调用的安全性。
 *  3. 引入 MAX_OUTPUT_CHARS 限制单次输出大小，防止无限输出导致 OOM。
 *  4. BshSession 增加 closed 标志，避免已关闭的会话被继续使用。
 *  5. TargetError 补充原始堆栈首行，方便定位脚本内部异常位置。
 * ───────────────────────────────────────────────────────────────────────────
 */
object BshScriptEngine {

    /** 单次脚本输出的最大字符数（256 KB），超出部分截断并附提示。 */
    private const val MAX_OUTPUT_CHARS = 256 * 1024

    /**
     * 同步执行一段 Java 脚本。
     *
     * @param code      Java 风格的脚本代码字符串
     * @param variables 预注入的变量 Map，键为变量名，值为任意对象
     * @return ScriptResult 包含执行是否成功、stdout 输出、返回值和错误信息
     */
    fun execute(code: String, variables: Map<String, Any?> = emptyMap()): ScriptResult {
        val baos = ByteArrayOutputStream(4096)
        val ps   = PrintStream(baos, true, StandardCharsets.UTF_8.name())
        return try {
            val interpreter = Interpreter()
            interpreter.setOut(ps)
            interpreter.setErr(ps)
            variables.forEach { (key, value) -> interpreter.set(key, value) }

            val evalResult = interpreter.eval(code)
            ps.flush()
            val stdout = limitOutput(baos.toString(StandardCharsets.UTF_8.name()))
            val returnValue = evalResult.toReturnString()

            ScriptResult(success = true, output = stdout, returnValue = returnValue)
        } catch (e: TargetError) {
            ps.flush()
            val cause = e.target
            val firstLine = cause?.stackTrace?.firstOrNull()?.let { " (${it.fileName}:${it.lineNumber})" } ?: ""
            ScriptResult(
                success = false,
                output  = limitOutput(baos.toString(StandardCharsets.UTF_8.name())),
                error   = "运行时异常 [${cause?.javaClass?.simpleName}$firstLine]: ${cause?.message ?: e.message}"
            )
        } catch (e: EvalError) {
            ps.flush()
            ScriptResult(
                success = false,
                output  = limitOutput(baos.toString(StandardCharsets.UTF_8.name())),
                error   = "脚本语法/执行错误 [第 ${e.errorLineNumber} 行]: ${e.message}"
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

    /** 截断超长输出，附加提示信息 */
    internal fun limitOutput(raw: String): String {
        if (raw.length <= MAX_OUTPUT_CHARS) return raw
        return raw.take(MAX_OUTPUT_CHARS) +
                "\n… [输出已截断，超过 ${MAX_OUTPUT_CHARS / 1024} KB 限制]"
    }

    /** 将 eval 返回值统一转为字符串 */
    private fun Any?.toReturnString(): String = when {
        this == null                 -> ""
        this is bsh.Primitive        -> if (this == bsh.Primitive.VOID) "" else toString()
        else                         -> toString()
    }
}

// ─────────────────────────────────────────────────────────────────────────────
/**
 * BshSession — 持久化 BeanShell 会话
 *
 * 创建一个长生命周期的 Interpreter，多次调用 eval() 共享同一变量空间。
 * 适合需要跨多次脚本调用保留状态的场景。
 *
 * ── 线程安全 ────────────────────────────────────────────────────────────────
 *  BshSession 不支持并发调用，使用 ReentrantLock 对 eval() 加锁，保证同一
 *  会话在多线程环境下串行执行，避免 outputBaos 数据竞争和 Interpreter 内部
 *  状态混乱。
 *
 * 用法：
 *   val session = BshSession(mapOf("context" to context))
 *   session.eval("int x = 10;")
 *   session.eval("print(x + 5);")  // 输出 15
 *   session.close()
 */
class BshSession(initialVariables: Map<String, Any?> = emptyMap()) {

    private val interpreter  = Interpreter()
    private val outputBaos   = ByteArrayOutputStream(4096)
    private val lock         = ReentrantLock()

    /** 是否已关闭，关闭后 eval() 立即返回错误，不再执行任何脚本 */
    @Volatile private var closed = false

    init {
        val ps = PrintStream(outputBaos, true, StandardCharsets.UTF_8.name())
        interpreter.setOut(ps)
        interpreter.setErr(ps)
        initialVariables.forEach { (k, v) ->
            try { interpreter.set(k, v) } catch (_: Exception) {}
        }
    }

    /**
     * 在当前会话中执行脚本代码，共享会话变量。
     * 线程安全：同一会话的并发 eval() 调用会串行排队执行。
     */
    fun eval(code: String): ScriptResult {
        if (closed) {
            return ScriptResult(success = false, output = "", error = "会话已关闭，请先调用 createSession() 创建新会话")
        }
        lock.lock()
        return try {
            outputBaos.reset()
            val evalResult = interpreter.eval(code)
            val stdout = BshScriptEngine.limitOutput(outputBaos.toString(StandardCharsets.UTF_8.name()))
            val returnValue = when {
                evalResult == null          -> ""
                evalResult is bsh.Primitive ->
                    if (evalResult == bsh.Primitive.VOID) "" else evalResult.toString()
                else                        -> evalResult.toString()
            }
            ScriptResult(success = true, output = stdout, returnValue = returnValue)
        } catch (e: TargetError) {
            val cause = e.target
            val firstLine = cause?.stackTrace?.firstOrNull()?.let { " (${it.fileName}:${it.lineNumber})" } ?: ""
            ScriptResult(
                success = false,
                output  = BshScriptEngine.limitOutput(outputBaos.toString(StandardCharsets.UTF_8.name())),
                error   = "运行时异常 [${cause?.javaClass?.simpleName}$firstLine]: ${cause?.message ?: e.message}"
            )
        } catch (e: EvalError) {
            ScriptResult(
                success = false,
                output  = BshScriptEngine.limitOutput(outputBaos.toString(StandardCharsets.UTF_8.name())),
                error   = "脚本语法/执行错误 [第 ${e.errorLineNumber} 行]: ${e.message}"
            )
        } catch (e: Exception) {
            ScriptResult(
                success = false,
                output  = BshScriptEngine.limitOutput(outputBaos.toString(StandardCharsets.UTF_8.name())),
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
        try { interpreter.set(name, value) } catch (_: Exception) {} finally { lock.unlock() }
    }

    /**
     * 从会话中读取变量值。
     */
    fun get(name: String): Any? {
        if (closed) return null
        lock.lock()
        return try { interpreter.get(name) } catch (_: Exception) { null } finally { lock.unlock() }
    }

    /**
     * 关闭会话，标记为已关闭并释放输出缓冲区。
     * BeanShell Interpreter 无显式 dispose 接口，设置 closed 标志后
     * 后续 eval/set/get 调用均会被拒绝，由 GC 负责回收 Interpreter 实例。
     */
    fun close() {
        closed = true
        try { outputBaos.reset() } catch (_: Exception) {}
    }
}

// ─────────────────────────────────────────────────────────────────────────────
/**
 * 脚本执行结果数据类。
 *
 * @param success     是否执行成功（无异常）
 * @param output      脚本中 print/println 等 stdout/stderr 输出内容
 * @param returnValue 脚本最后一个表达式的返回值（toString 后的字符串），无返回值为 ""
 * @param error       错误信息，仅 success=false 时不为 null
 */
data class ScriptResult(
    val success: Boolean,
    val output: String,
    val returnValue: String = "",
    val error: String? = null
) {
    /**
     * 序列化为 JSON 字符串，供 AndroidBridge 回调给 JS 端使用。
     *
     * 格式：
     * {
     *   "success": true,
     *   "output": "Hello\n",
     *   "returnValue": "42",
     *   "error": null
     * }
     */
    fun toJson(): String = JSONObject().apply {
        put("success",     success)
        put("output",      output)
        put("returnValue", returnValue)
        put("error",       error ?: JSONObject.NULL)
    }.toString()
}
