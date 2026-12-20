package com.zfsn.visiodroidstudio.ui.editor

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
 * 封装 LuaJ（org.luaj），支持从 JS 桥接层调用，
 * 在 Android 端执行 Lua 5.2 风格的脚本代码，并将结果/输出回调给 JS。
 *
 * ⚠ 重要说明：
 *   - 使用 JsePlatform.standardGlobals() 创建 Globals，包含标准 Lua 库
 *   - 不使用 LuaJC（JVM 字节码编译器），Android 不允许运行时生成 DEX
 *   - 可通过预注入变量将 Android 原生对象（context / bridge 等）传入脚本
 *   - Lua 中访问 Java 对象：直接用 Java 方法名调用即可（LuaJ 自动映射）
 *
 * 典型用法（通过 AndroidBridge 的 JS 桥调用）：
 *   VDS.runLua(`
 *     print("Hello from Lua!")
 *     local result = context:getPackageName()
 *     return result
 *   `, "onResult");
 *
 * ── 优化说明 ────────────────────────────────────────────────────────────────
 *  1. 使用 ByteArrayOutputStream 替代 StringBuilder 接收输出流，避免多字节
 *     UTF-8 字符在逐字节 write(int) 路径下出现乱码问题。
 *  2. LuaSession 使用 ReentrantLock 保证同一会话内多线程串行调用的安全性。
 *  3. 引入 MAX_OUTPUT_CHARS 限制单次输出大小，防止无限输出导致 OOM。
 *  4. LuaSession 增加 closed 标志，避免已关闭的会话被继续使用。
 *  5. globals.STDOUT / STDERR 重定向到 ByteArrayOutputStream 捕获 print() 输出。
 * ───────────────────────────────────────────────────────────────────────────
 */
object LuaScriptEngine {

    /** 单次脚本输出的最大字符数（256 KB），超出部分截断并附提示。 */
    private const val MAX_OUTPUT_CHARS = 256 * 1024

    /**
     * 同步执行一段 Lua 脚本。
     *
     * @param code      Lua 脚本代码字符串
     * @param variables 预注入的变量 Map，键为变量名，值为任意对象（自动通过 CoerceJavaToLua 转换）
     * @return ScriptResult 包含执行是否成功、stdout 输出、返回值和错误信息
     */
    fun execute(code: String, variables: Map<String, Any?> = emptyMap()): ScriptResult {
        val baos = ByteArrayOutputStream(4096)
        val ps   = PrintStream(baos, true, StandardCharsets.UTF_8.name())
        return try {
            val globals = createGlobals(ps)
            injectVariables(globals, variables)

            val chunk = globals.load(code, "script")
            val result = chunk.call()

            ps.flush()
            val stdout = limitOutput(baos.toString(StandardCharsets.UTF_8.name()))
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

    /** 将 Java 对象注入 Lua globals（nil 值跳过注入）。 */
    internal fun injectVariables(globals: Globals, variables: Map<String, Any?>) {
        variables.forEach { (key, value) ->
            globals.set(key, if (value != null) CoerceJavaToLua.coerce(value) else LuaValue.NIL)
        }
    }

    /** 限制输出长度，超出时截断并追加提示。 */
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
 * 线程安全：使用 ReentrantLock 序列化并发调用，避免数据竞争。
 *
 * @param initialVars 初始注入的变量（创建时一次性注入）
 */
class LuaSession(initialVars: Map<String, Any?> = emptyMap()) {

    private val lock = ReentrantLock()

    /** 会话是否已关闭 */
    @Volatile private var closed = false

    /** 持久化 Lua 全局环境，跨 eval 调用共享 */
    private val globals: Globals = run {
        val g = LuaScriptEngine.createGlobals()
        LuaScriptEngine.injectVariables(g, initialVars)
        g
    }

    /** 复用的输出缓冲区，每次 eval 前 reset */
    private val outputBaos = ByteArrayOutputStream(4096)

    /**
     * 在会话 Globals 上下文中执行脚本（变量跨调用保留）。
     *
     * @param code Lua 脚本代码
     * @return ScriptResult 执行结果
     */
    fun eval(code: String): ScriptResult {
        if (closed) return ScriptResult(
            success = false,
            output  = "",
            error   = "会话已关闭，请先调用 createLuaSession() 重新创建"
        )
        lock.lock()
        try {
            outputBaos.reset()
            val ps = PrintStream(outputBaos, true, StandardCharsets.UTF_8.name())
            globals.STDOUT = ps
            globals.STDERR = ps

            return try {
                val chunk = globals.load(code, "session")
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
                    output  = LuaScriptEngine.limitOutput(
                        outputBaos.toString(StandardCharsets.UTF_8.name())
                    ),
                    error   = "Lua 运行错误: ${e.message}"
                )
            } catch (e: Exception) {
                ScriptResult(
                    success = false,
                    output  = LuaScriptEngine.limitOutput(
                        outputBaos.toString(StandardCharsets.UTF_8.name())
                    ),
                    error   = "未知错误 [${e.javaClass.simpleName}]: ${e.message}"
                )
            }
        } finally {
            lock.unlock()
        }
    }

    /**
     * 向会话 Globals 中注入/更新变量。
     */
    fun set(name: String, value: Any?) {
        if (closed) return
        lock.lock()
        try {
            globals.set(name, if (value != null) CoerceJavaToLua.coerce(value) else LuaValue.NIL)
        } catch (_: Exception) {} finally { lock.unlock() }
    }

    /**
     * 从会话 Globals 中读取变量（返回 LuaValue，可用 .tojstring()/.toboolean() 等转换）。
     */
    fun get(name: String): LuaValue {
        if (closed) return LuaValue.NIL
        lock.lock()
        return try { globals.get(name) } catch (_: Exception) { LuaValue.NIL } finally { lock.unlock() }
    }

    /**
     * 关闭会话，标记为已关闭并释放输出缓冲区。
     * 关闭后后续 eval/set/get 调用均会被拒绝，由 GC 负责回收 Globals 实例。
     */
    fun close() {
        closed = true
        try { outputBaos.reset() } catch (_: Exception) {}
    }
}
