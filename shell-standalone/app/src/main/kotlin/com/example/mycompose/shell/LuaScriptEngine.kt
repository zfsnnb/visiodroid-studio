package com.example.mycompose.shell

import org.luaj.vm2.Globals
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaValue
import org.luaj.vm2.lib.jse.CoerceJavaToLua
import org.luaj.vm2.lib.jse.JsePlatform
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.locks.ReentrantLock

/**
 * LuaScriptEngine — LuaJ Lua 脚本运行引擎
 *
 * 封装 LuaJ（org.luaj），支持从 JS 桥接层（AndroidBridge/VDS）调用，
 * 在 Android 端执行 Lua 5.2 风格的脚本代码，并将结果/输出回调给 JS。
 *
 * ⚠ 不使用 LuaJC（JVM 字节码编译器），Android 不允许运行时生成 DEX。
 * ⚠ 预注入变量：context（Android Context）、bridge（AndroidBridge）、TAG（标签）。
 * ⚠ 访问 Java 对象时使用冒号语法：context:getPackageName()。
 *
 * JS 调用示例：
 *   var r = JSON.parse(VDS.runLua('print("Hello") return 42', "onResult"));
 */
object LuaScriptEngine {

    /** 单次脚本输出的最大字符数（256 KB），超出部分截断并附提示 */
    private const val MAX_OUTPUT_CHARS = 256 * 1024

    /**
     * 同步执行一段 Lua 脚本。
     *
     * @param code      Lua 脚本代码字符串
     * @param variables 预注入的变量 Map
     * @return ScriptResult
     */
    fun execute(code: String, variables: Map<String, Any?> = emptyMap()): ScriptResult {
        val baos = ByteArrayOutputStream(4096)
        val ps   = PrintStream(baos, true, StandardCharsets.UTF_8.name())
        return try {
            val globals = createGlobals(ps)
            injectVariables(globals, variables)

            val chunk  = globals.load(code, "script")
            val result = chunk.call()

            ps.flush()
            val stdout      = limitOutput(baos.toString(StandardCharsets.UTF_8.name()))
            val returnValue = if (!result.isnil()) result.tojstring() else ""

            ScriptResult(success = true, output = stdout, returnValue = returnValue)
        } catch (e: LuaError) {
            ps.flush()
            ScriptResult(
                success = false,
                output  = limitOutput(baos.toString(StandardCharsets.UTF_8.name())),
                error   = "Lua 运行错误: ${e.message}"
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
     * 创建标准 Globals 并重定向 stdout/stderr 到指定 PrintStream。
     * ⚠ 不加载 LuaJC，因为 Android 不支持运行时 JVM 字节码生成。
     */
    internal fun createGlobals(out: PrintStream? = null): Globals {
        val globals = JsePlatform.standardGlobals()
        if (out != null) {
            globals.STDOUT = out
            globals.STDERR = out
        }
        return globals
    }

    /** 将 Java 对象注入 Lua globals（nil 值跳过注入） */
    internal fun injectVariables(globals: Globals, variables: Map<String, Any?>) {
        variables.forEach { (key, value) ->
            globals.set(key, if (value != null) CoerceJavaToLua.coerce(value) else LuaValue.NIL)
        }
    }

    /** 限制输出长度，超出时截断并追加提示 */
    fun limitOutput(s: String): String =
        if (s.length > MAX_OUTPUT_CHARS) s.substring(0, MAX_OUTPUT_CHARS) + "\n…(输出已截断)" else s
}

// ─────────────────────────────────────────────────────────────────────────────

/**
 * LuaSession — 持久化 Lua 脚本会话
 *
 * 持有一个 Globals 实例，变量在多次 eval() 调用之间保持共享。
 * 适用于需要跨多次脚本调用共享状态的场景（如计数器、累积数据等）。
 *
 * 线程安全：使用 ReentrantLock 序列化并发调用。
 */
class LuaSession(initialVars: Map<String, Any?> = emptyMap()) {

    private val lock = ReentrantLock()

    @Volatile private var closed = false

    private val globals: Globals = run {
        val g = LuaScriptEngine.createGlobals()
        LuaScriptEngine.injectVariables(g, initialVars)
        g
    }

    private val outputBaos = ByteArrayOutputStream(4096)

    fun eval(code: String): ScriptResult {
        if (closed) return ScriptResult(
            success = false, output = "", error = "会话已关闭，请先调用 createLuaSession() 重新创建"
        )
        lock.lock()
        try {
            outputBaos.reset()
            val ps = PrintStream(outputBaos, true, StandardCharsets.UTF_8.name())
            globals.STDOUT = ps
            globals.STDERR = ps

            return try {
                val chunk  = globals.load(code, "session")
                val result = chunk.call()
                ps.flush()
                val stdout = LuaScriptEngine.limitOutput(
                    outputBaos.toString(StandardCharsets.UTF_8.name())
                )
                val returnValue = if (!result.isnil()) result.tojstring() else ""
                ScriptResult(success = true, output = stdout, returnValue = returnValue)
            } catch (e: LuaError) {
                ps.flush()
                ScriptResult(
                    success = false,
                    output  = LuaScriptEngine.limitOutput(outputBaos.toString(StandardCharsets.UTF_8.name())),
                    error   = "Lua 运行错误: ${e.message}"
                )
            } catch (e: Exception) {
                ScriptResult(
                    success = false,
                    output  = LuaScriptEngine.limitOutput(outputBaos.toString(StandardCharsets.UTF_8.name())),
                    error   = "未知错误 [${e.javaClass.simpleName}]: ${e.message}"
                )
            }
        } finally {
            lock.unlock()
        }
    }

    fun set(name: String, value: Any?) {
        if (closed) return
        lock.lock()
        try {
            globals.set(name, if (value != null) CoerceJavaToLua.coerce(value) else LuaValue.NIL)
        } catch (_: Exception) {} finally { lock.unlock() }
    }

    fun get(name: String): LuaValue {
        if (closed) return LuaValue.NIL
        lock.lock()
        return try { globals.get(name) } catch (_: Exception) { LuaValue.NIL } finally { lock.unlock() }
    }

    fun close() {
        closed = true
        try { outputBaos.reset() } catch (_: Exception) {}
    }
}

