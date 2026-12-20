package com.zfsn.visiodroidstudio.ui.editor

import android.os.Build
import androidx.javascriptengine.JavaScriptIsolate
import androidx.javascriptengine.JavaScriptSandbox
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock

/**
 * V8ScriptEngine — Android JavaScriptEngine（Google 官方 V8 沙盒引擎）
 *
 * 基于 androidx.javascriptengine，封装谷歌官方 Chrome V8 抽离的原生沙盒引擎。
 * 在 C++ 层独立进程运行，无视 ART 限制，完整支持现代 JavaScript（ES2020+）。
 *
 * ⚠ 重要说明：
 *   - 需要设备运行 Android 13（API 33）及以上，低版本返回错误。
 *   - 沙盒在独立进程运行，与宿主 App 内存完全隔离。
 *   - 不支持直接访问 Android Java 对象（不同于 Rhino/BeanShell）。
 *   - 支持 ES2020+ 现代语法：async/await、箭头函数、解构、模板字符串等。
 *   - print() / console.log() 均可用，输出被捕获到 output 字段返回。
 *   - 每次 execute() 创建独立 Isolate，隔离性最强；V8Session 持久化复用。
 *
 * ── 线程模型 ────────────────────────────────────────────────────────────────
 *  - JavaScriptSandbox 是单例，全局复用，避免重复创建进程开销。
 *  - Isolate 是轻量级 JS 上下文，可并发创建，资源使用后及时关闭。
 *  - V8Session 持有一个长生命周期 Isolate，跨调用共享全局变量。
 * ───────────────────────────────────────────────────────────────────────────
 */
object V8ScriptEngine {

    /** 单次脚本输出的最大字符数（256 KB），超出部分截断并附提示 */
    private const val MAX_OUTPUT_CHARS = 256 * 1024

    /** 默认脚本执行超时（秒） */
    private const val DEFAULT_TIMEOUT_SECONDS = 30L

    /**
     * 全局 JavaScriptSandbox 单例引用。
     * 使用 AtomicReference 保证多线程安全的懒初始化与重置。
     */
    private val sandboxRef = AtomicReference<JavaScriptSandbox?>(null)
    @Volatile private var sandboxPermanentlyUnavailable = false
    private val sandboxLock = ReentrantLock()
    private val sandboxExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "V8SandboxInit").also { it.isDaemon = true }
    }

    /**
     * 检查当前设备是否支持 AndroidJSEngine（需要 API 26+ 且系统含有 WebView 更新）。
     * 实际 JavaScriptSandbox 需要 API 26+，但完整功能建议 API 33+。
     */
    fun isAvailable(): Boolean {
        // Older WebView providers may report support but do not implement the
        // feature handshake used by JavaScriptSandbox (notably Android 10).
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        if (sandboxPermanentlyUnavailable) return false
        return try {
            JavaScriptSandbox.isSupported()
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * 获取或创建全局 JavaScriptSandbox 单例。
     * 首次调用时同步等待沙盒进程启动（通常 < 500ms）。
     *
     * @param context Android Context
     * @return JavaScriptSandbox 实例，不可用时抛出异常
     */
    fun getOrCreateSandbox(context: android.content.Context): JavaScriptSandbox {
        check(isAvailable()) { "JavaScriptSandbox 不可用" }
        // 先尝试复用已有实例（直接返回，不检查连接状态——beta01 无此 API）
        sandboxRef.get()?.let { return it }
        sandboxLock.lock()
        return try {
            // 双重检查
            sandboxRef.get()?.let { return it }
            try {
                val future: ListenableFuture<JavaScriptSandbox> =
                    JavaScriptSandbox.createConnectedInstanceAsync(context)
                val sandbox = future.get(10, TimeUnit.SECONDS)
                sandboxRef.set(sandbox)
                sandbox
            } catch (error: Throwable) {
                sandboxRef.set(null)
                // A provider that lacks getSupportedFeatures will keep failing
                // on every attempt; remember it and let the formatter fall back.
                val message = generateSequence(error) { it.cause }
                    .mapNotNull { it.message }
                    .joinToString(" ")
                if (message.contains("getSupportedFeatures", ignoreCase = true) ||
                    message.contains("unimplemented", ignoreCase = true)
                ) {
                    sandboxPermanentlyUnavailable = true
                }
                throw if (error is Exception) error else RuntimeException(error)
            }
        } finally {
            sandboxLock.unlock()
        }
    }

    /**
     * 同步执行一段 JavaScript 脚本（ES2020+）。
     *
     * 每次调用均创建独立 Isolate，完全隔离，执行完毕后自动关闭。
     * print() / console.log() 输出均被捕获到 ScriptResult.output。
     *
     * @param context   Android Context（用于获取沙盒）
     * @param code      JavaScript 脚本代码字符串
     * @param timeoutMs 超时毫秒数，默认 30000ms
     * @return ScriptResult
     */
    fun execute(
        context: android.content.Context,
        code: String,
        timeoutMs: Long = DEFAULT_TIMEOUT_SECONDS * 1000
    ): ScriptResult {
        if (!isAvailable()) {
            return ScriptResult(
                success = false,
                output = "",
                error = "AndroidJSEngine 不可用：设备不支持 JavaScriptSandbox（需要系统 WebView >= 110）"
            )
        }
        return try {
            val sandbox = getOrCreateSandbox(context)
            val isolate = sandbox.createIsolate()
            try {
                val wrappedCode = wrapWithPrintCapture(code)
                val future = isolate.evaluateJavaScriptAsync(wrappedCode)
                val raw = future.get(timeoutMs, TimeUnit.MILLISECONDS) ?: ""
                parseWrappedResult(raw)
            } catch (e: TimeoutException) {
                ScriptResult(
                    success = false, output = "",
                    error = "V8 脚本执行超时（超过 ${timeoutMs / 1000}s），已强制中断"
                )
            } catch (e: ExecutionException) {
                ScriptResult(
                    success = false, output = "",
                    error = "V8 执行错误: ${e.cause?.message ?: e.message}"
                )
            } catch (e: CancellationException) {
                ScriptResult(success = false, output = "", error = "V8 脚本执行被取消")
            } finally {
                runCatching { isolate.close() }
            }
        } catch (e: Throwable) {
            ScriptResult(
                success = false, output = "",
                error = "V8 沙盒初始化失败: ${e.javaClass.simpleName}: ${e.message}"
            )
        }
    }

    /**
     * 将用户脚本包裹在 print 捕获层中，使 print()/console.log() 输出可被捕获。
     *
     * 包裹后的代码返回格式：
     *   __OUTPUT__<captured>\n__RETURN__<returnValue>
     * 由 parseWrappedResult() 解析。
     */
    internal fun wrapWithPrintCapture(code: String): String = """
(function() {
    var __lines__ = [];
    var print = function() {
        var args = Array.prototype.slice.call(arguments);
        __lines__.push(args.join(' '));
    };
    var console = {
        log:   function() { var a = Array.prototype.slice.call(arguments); __lines__.push(a.join(' ')); },
        warn:  function() { var a = Array.prototype.slice.call(arguments); __lines__.push('[warn] ' + a.join(' ')); },
        error: function() { var a = Array.prototype.slice.call(arguments); __lines__.push('[error] ' + a.join(' ')); },
        info:  function() { var a = Array.prototype.slice.call(arguments); __lines__.push('[info] ' + a.join(' ')); }
    };
    var __returnVal__;
    try {
        __returnVal__ = (function() {
${code}
        })();
    } catch(e) {
        return '__ERROR__' + e.toString();
    }
    var __out__ = __lines__.join('\n') + (__lines__.length > 0 ? '\n' : '');
    var __ret__ = (__returnVal__ === undefined || __returnVal__ === null) ? '' : String(__returnVal__);
    return '__OUTPUT__' + __out__ + '\n__RETURN__' + __ret__;
})();
""".trimIndent()

    /**
     * 解析 wrapWithPrintCapture 产生的包裹结果字符串。
     */
    internal fun parseWrappedResult(raw: String): ScriptResult {
        return when {
            raw.startsWith("__ERROR__") -> {
                ScriptResult(
                    success = false,
                    output = "",
                    error = "JavaScript 运行错误: ${raw.removePrefix("__ERROR__")}"
                )
            }
            raw.contains("__OUTPUT__") && raw.contains("\n__RETURN__") -> {
                val afterOutput = raw.removePrefix("__OUTPUT__")
                val returnIdx = afterOutput.lastIndexOf("\n__RETURN__")
                val output = if (returnIdx >= 0) afterOutput.substring(0, returnIdx + 1) else afterOutput
                val returnValue = if (returnIdx >= 0)
                    afterOutput.substring(returnIdx + "\n__RETURN__".length)
                else ""
                ScriptResult(
                    success = true,
                    output = limitOutput(output),
                    returnValue = returnValue
                )
            }
            else -> ScriptResult(success = true, output = "", returnValue = raw)
        }
    }

    /** 限制输出长度，超出时截断并追加提示 */
    fun limitOutput(s: String): String =
        if (s.length > MAX_OUTPUT_CHARS)
            s.substring(0, MAX_OUTPUT_CHARS) + "\n…(输出已截断)"
        else s

    /**
     * 销毁全局沙盒，释放 C++ 进程资源。
     * 应在 App 退出或不再需要 V8 引擎时调用。
     */
    fun destroySandbox() {
        sandboxLock.lock()
        try {
            sandboxRef.getAndSet(null)?.let { runCatching { it.close() } }
        } finally {
            sandboxLock.unlock()
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────

/**
 * V8Session — 持久化 V8 JavaScript 会话
 *
 * 持有一个长生命周期的 JavaScriptIsolate，全局变量在多次 eval() 之间共享。
 * 适用于需要跨多次脚本调用保留状态的场景（计数器、游戏状态、缓存数据等）。
 *
 * ⚠ 注意：Isolate 内变量通过 JS 全局作用域共享（不使用 var/let/const 的赋值为全局变量）。
 * ⚠ 线程安全：使用 ReentrantLock 序列化并发调用。
 *
 * @param context     Android Context
 * @param timeoutMs   每次 eval 的超时毫秒数，默认 30000ms
 */
class V8Session(
    private val context: android.content.Context,
    private val timeoutMs: Long = 30_000L
) {
    private val lock = ReentrantLock()

    @Volatile private var closed = false

    private var isolate: JavaScriptIsolate? = null

    init {
        initIsolate()
    }

    private fun initIsolate() {
        try {
            val sandbox = V8ScriptEngine.getOrCreateSandbox(context)
            isolate = sandbox.createIsolate()
        } catch (_: Throwable) {
            // isolate 为 null，eval() 时会返回错误
        }
    }

    /**
     * 在会话 Isolate 中执行脚本（全局变量跨调用保留）。
     *
     * @param code JavaScript 脚本代码（ES2020+）
     * @return ScriptResult 执行结果
     */
    fun eval(code: String): ScriptResult {
        if (closed) return ScriptResult(
            success = false, output = "",
            error = "V8 会话已关闭，请先调用 createV8Session() 重新创建"
        )
        val iso = isolate ?: return ScriptResult(
            success = false, output = "",
            error = "V8 Isolate 未初始化，设备可能不支持 JavaScriptSandbox"
        )
        lock.lock()
        return try {
            val wrappedCode = V8ScriptEngine.wrapWithPrintCapture(code)
            val future = iso.evaluateJavaScriptAsync(wrappedCode)
            val raw = try {
                future.get(timeoutMs, TimeUnit.MILLISECONDS) ?: ""
            } catch (e: TimeoutException) {
                return ScriptResult(
                    success = false, output = "",
                    error = "V8 脚本执行超时（超过 ${timeoutMs / 1000}s），已强制中断"
                )
            } catch (e: ExecutionException) {
                return ScriptResult(
                    success = false, output = "",
                    error = "V8 执行错误: ${e.cause?.message ?: e.message}"
                )
            }
            V8ScriptEngine.parseWrappedResult(raw)
        } catch (e: Exception) {
            ScriptResult(
                success = false, output = "",
                error = "未知错误 [${e.javaClass.simpleName}]: ${e.message}"
            )
        } finally {
            lock.unlock()
        }
    }

    /**
     * 关闭会话，释放 Isolate 资源。
     */
    fun close() {
        closed = true
        lock.lock()
        try {
            runCatching { isolate?.close() }
            isolate = null
        } finally {
            lock.unlock()
        }
    }
}
