package com.example.mycompose.shell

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
 * 封装 BeanShell Interpreter，支持从 JS 桥接层（AndroidBridge/VDS）调用，
 * 在 Android 端执行 Java 风格脚本，并将结果/输出回调给 JS。
 *
 * ⚠ BeanShell 支持完整 Java 语法；不支持 Kotlin 专有语法（val/var/fun 等）。
 * ⚠ 预注入变量：context（Android Context）、bridge（AndroidBridge）、TAG（标签）。
 *
 * JS 调用示例：
 *   var r = JSON.parse(VDS.runJava('print("Hello"); 1+1;', "onResult"));
 */
object BshScriptEngine {

    /** 单次脚本输出的最大字符数（256 KB），超出部分截断并附提示 */
    private const val MAX_OUTPUT_CHARS = 256 * 1024

    /**
     * 同步执行一段 Java 脚本。
     *
     * @param code      Java 风格的脚本代码字符串
     * @param variables 预注入的变量 Map
     * @return ScriptResult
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
            val stdout      = limitOutput(baos.toString(StandardCharsets.UTF_8.name()))
            val returnValue = evalResult.toReturnString()

            ScriptResult(success = true, output = stdout, returnValue = returnValue)
        } catch (e: TargetError) {
            ps.flush()
            val cause     = e.target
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

    internal fun limitOutput(raw: String): String {
        if (raw.length <= MAX_OUTPUT_CHARS) return raw
        return raw.take(MAX_OUTPUT_CHARS) +
                "\n… [输出已截断，超过 ${MAX_OUTPUT_CHARS / 1024} KB 限制]"
    }

    private fun Any?.toReturnString(): String = when {
        this == null          -> ""
        this is bsh.Primitive -> if (this == bsh.Primitive.VOID) "" else toString()
        else                  -> toString()
    }
}

// ─────────────────────────────────────────────────────────────────────────────

/**
 * BshSession — 持久化 BeanShell 会话
 *
 * 多次 eval() 调用共享同一 Interpreter 变量空间，适合跨调用保留状态的场景。
 *
 * 线程安全：使用 ReentrantLock 序列化并发调用。
 */
class BshSession(initialVariables: Map<String, Any?> = emptyMap()) {

    private val interpreter = Interpreter()
    private val outputBaos  = ByteArrayOutputStream(4096)
    private val lock        = ReentrantLock()

    @Volatile private var closed = false

    init {
        val ps = PrintStream(outputBaos, true, StandardCharsets.UTF_8.name())
        interpreter.setOut(ps)
        interpreter.setErr(ps)
        initialVariables.forEach { (k, v) ->
            try { interpreter.set(k, v) } catch (_: Exception) {}
        }
    }

    fun eval(code: String): ScriptResult {
        if (closed) return ScriptResult(success = false, output = "", error = "会话已关闭，请先调用 createSession() 创建新会话")
        lock.lock()
        return try {
            outputBaos.reset()
            val evalResult = interpreter.eval(code)
            val stdout     = BshScriptEngine.limitOutput(outputBaos.toString(StandardCharsets.UTF_8.name()))
            val returnValue = when {
                evalResult == null          -> ""
                evalResult is bsh.Primitive ->
                    if (evalResult == bsh.Primitive.VOID) "" else evalResult.toString()
                else -> evalResult.toString()
            }
            ScriptResult(success = true, output = stdout, returnValue = returnValue)
        } catch (e: TargetError) {
            val cause     = e.target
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

    fun set(name: String, value: Any?) {
        if (closed) return
        lock.lock()
        try { interpreter.set(name, value) } catch (_: Exception) {} finally { lock.unlock() }
    }

    fun get(name: String): Any? {
        if (closed) return null
        lock.lock()
        return try { interpreter.get(name) } catch (_: Exception) { null } finally { lock.unlock() }
    }

    fun close() {
        closed = true
        try { outputBaos.reset() } catch (_: Exception) {}
    }
}

// ─────────────────────────────────────────────────────────────────────────────

/**
 * ScriptResult — 脚本执行结果
 *
 * 被 BshScriptEngine、LuaScriptEngine、RhinoScriptEngine 共用。
 */
data class ScriptResult(
    val success: Boolean,
    val output: String,
    val returnValue: String = "",
    val error: String? = null
) {
    fun toJson(): String = JSONObject().apply {
        put("success",     success)
        put("output",      output)
        put("returnValue", returnValue)
        put("error",       error ?: JSONObject.NULL)
    }.toString()
}

