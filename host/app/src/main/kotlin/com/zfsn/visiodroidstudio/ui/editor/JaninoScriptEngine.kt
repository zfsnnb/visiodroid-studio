package com.zfsn.visiodroidstudio.ui.editor

import android.content.Context
import android.os.Build
import com.android.dx.cf.direct.DirectClassFile
import com.android.dx.cf.direct.StdAttributeFactory
import com.android.dx.command.dexer.DxContext
import com.android.dx.dex.DexOptions
import com.android.dx.dex.cf.CfOptions
import com.android.dx.dex.cf.CfTranslator
import com.android.dx.dex.file.DexFile as DxDexFile
import dalvik.system.InMemoryDexClassLoader
import org.codehaus.janino.SimpleCompiler
import org.json.JSONArray
import org.json.JSONObject
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.LinkedHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * JaninoScriptEngine — Janino 3.1.12 动态 Java 编译执行引擎
 *
 * 核心链路：
 *   用户 Java 源码
 *     → Janino SimpleCompiler 编译 JVM class
 *     → dalvik-dx 转 DEX
 *     → InMemoryDexClassLoader 加载
 *     → 反射调用固定公开类静态入口 public static Object run(Context, Object)
 *     → 结果转有界字符串
 *     → 结构化 JSON
 *
 * 限制：
 *   - 源码最大长度 256KB
 *   - 编译并发上限 4（有界线程池）
 *   - 执行超时 30 秒
 *   - 结果最大长度 64KB
 *
 * 错误类型：compile / dex / entrypoint / runtime / timeout / limit
 *
 * Android API 26+ 使用 dalvik.system.InMemoryDexClassLoader。
 */
class JaninoScriptEngine(private val context: Context) {

    companion object {
        private const val MAX_SOURCE_BYTES = 256 * 1024
        private const val MAX_RESULT_CHARS = 64 * 1024
        private const val EXEC_TIMEOUT_SECONDS = 30L
        private const val MAX_CACHE_ENTRIES = 16
        private const val POOL_SIZE = 4
        private const val ENTRY_METHOD_NAME = "run"

        private const val VERSION = "3.1.12"
        private const val ENTRY_POINT =
            "public static Object run(android.content.Context context, Object bridge)"
    }

    private val executor: ExecutorService =
        Executors.newFixedThreadPool(POOL_SIZE) { r ->
            Thread(r, "JaninoExec").also { it.isDaemon = true }
        }

    private val compileLock = Any()

    /** LRU 编译缓存条目：DEX bytes + 编译产生的类名列表。 */
    private data class DexCache(val dex: ByteArray, val classNames: List<String>)

    /** LRU 编译缓存：源码 SHA-256 摘要 → DexCache，最多 16 条。 */
    private val cache: LinkedHashMap<String, DexCache> =
        object : LinkedHashMap<String, DexCache>(MAX_CACHE_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DexCache>?): Boolean =
                size > MAX_CACHE_ENTRIES
        }

    /** 动态加载的 ClassLoader 引用，destroy 时释放。 */
    @Volatile private var activeLoader: ClassLoader? = null

    @Volatile private var destroyed = false

    // ── 结果模型 ───────────────────────────────────────────────────────────────

    data class JaninoResult(
        val success: Boolean,
        val result: String = "",
        val durationMs: Long = 0L,
        val errorType: String? = null,
        val message: String? = null,
        val diagnostics: List<String> = emptyList()
    ) {
        fun toJson(): String = JSONObject().apply {
            put("success", success)
            if (success) {
                put("result", result)
                put("durationMs", durationMs)
            } else {
                put("errorType", errorType ?: "runtime")
                put("message", message ?: "")
                put("diagnostics", JSONArray(diagnostics))
            }
        }.toString()

        companion object {
            fun error(type: String, message: String, diagnostics: List<String> = emptyList()) =
                JaninoResult(success = false, errorType = type, message = message, diagnostics = diagnostics)
        }
    }

    // ── 对外接口 ───────────────────────────────────────────────────────────────

    /** 同步执行 Java 源码，返回结构化 JSON 字符串。 */
    fun execute(source: String): JaninoResult {
        if (destroyed) return JaninoResult.error("limit", "Janino 引擎已销毁")
        val sourceBytes = source.toByteArray()
        if (sourceBytes.size > MAX_SOURCE_BYTES) {
            return JaninoResult.error("limit", "源码超过 ${MAX_SOURCE_BYTES / 1024}KB 限制")
        }

        val future: Future<JaninoResult> = executor.submit<JaninoResult> { doExecute(source) }
        return try {
            future.get(EXEC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (e: TimeoutException) {
            future.cancel(true)
            JaninoResult.error("timeout", "执行超时（超过 ${EXEC_TIMEOUT_SECONDS}s），已强制中断")
        } catch (e: Exception) {
            JaninoResult.error("runtime", "执行调度异常: ${rootCause(e)}")
        }
    }

    /** 异步执行 Java 源码，完成后回调一次（最多触发一次回调）。 */
    fun executeAsync(source: String, callback: (JaninoResult) -> Unit) {
        if (destroyed) {
            callback(JaninoResult.error("limit", "Janino 引擎已销毁"))
            return
        }
        val fired = AtomicBoolean(false)
        executor.execute {
            val result = execute(source)
            if (fired.compareAndSet(false, true)) callback(result)
        }
    }

    /** 引擎信息 JSON。 */
    fun infoJson(): String = JSONObject().apply {
        put("name", "Janino")
        put("version", VERSION)
        put("entryPoint", ENTRY_POINT)
    }.toString()

    // ── 核心实现 ───────────────────────────────────────────────────────────────

    private fun doExecute(source: String): JaninoResult {
        val start = System.currentTimeMillis()
        return try {
            val digest = sha256(source)
            val cached = synchronized(compileLock) { cache[digest] }
            val entry: DexCache = if (cached != null) {
                cached
            } else {
                val compiled = compileAndDex(source)
                synchronized(compileLock) { cache[digest] = compiled }
                compiled
            }

            val loader = createDexLoader(entry.dex)
            activeLoader = loader
            val result = invokeEntry(loader, entry.classNames)
            val elapsed = System.currentTimeMillis() - start
            JaninoResult(success = true, result = boundString(result), durationMs = elapsed)
        } catch (e: CompileFailure) {
            JaninoResult.error("compile", e.message ?: "编译失败", e.diagnostics)
        } catch (e: DexFailure) {
            JaninoResult.error("dex", e.message ?: "DEX 转换失败")
        } catch (e: EntryFailure) {
            JaninoResult.error("entrypoint", e.message ?: "入口缺失")
        } catch (e: LimitFailure) {
            JaninoResult.error("limit", e.message ?: "超限")
        } catch (e: Throwable) {
            JaninoResult.error("runtime", "运行时异常 [${e.javaClass.simpleName}]: ${e.message}")
        }
    }

    /** Janino SimpleCompiler 编译 → dalvik-dx 转 DEX，返回 DexCache(dex, classNames)。 */
    private fun compileAndDex(source: String): DexCache {
        val bytecodes: Map<String, ByteArray> = try {
            val compiler = SimpleCompiler()
            compiler.cook(source)
            compiler.bytecodes
        } catch (e: Throwable) {
            throw CompileFailure("编译失败: ${rootCause(e)}", listOf(extractLine(e)))
        }

        if (bytecodes.isEmpty()) {
            throw CompileFailure("编译失败: 未生成任何类")
        }

        val classNames = bytecodes.keys.toList()
        val dexBytes = try {
            runDexer(bytecodes)
        } catch (e: Throwable) {
            throw DexFailure("DEX 转换失败: ${rootCause(e)}")
        }
        return DexCache(dexBytes, classNames)
    }

    /** 使用 dalvik-dx 在运行时把 class bytes 转为单个 DEX bytes（纯内存，无临时文件）。 */
    private fun runDexer(bytecodes: Map<String, ByteArray>): ByteArray {
        val dexOptions = DexOptions().apply { minSdkVersion = Build.VERSION_CODES.O }
        val cfOptions = CfOptions().apply { optimize = false }
        val dxContext = DxContext()
        val dexFile = DxDexFile(dexOptions)
        bytecodes.forEach { (className, bytes) ->
            val internalPath = className.replace('.', '/') + ".class"
            val classFile = DirectClassFile(bytes, internalPath, true)
            classFile.setAttributeFactory(StdAttributeFactory.THE_ONE)
            classFile.magic
            dexFile.add(
                CfTranslator.translate(dxContext, classFile, bytes, cfOptions, dexOptions, dexFile)
            )
        }
        return dexFile.toDex(null, false)
    }

    /** Android API 26+ 使用 InMemoryDexClassLoader 加载 DEX bytes。 */
    private fun createDexLoader(dexBytes: ByteArray): ClassLoader {
        val parent = JaninoScriptEngine::class.java.classLoader
        val buffers = arrayOf(ByteBuffer.wrap(dexBytes))
        return InMemoryDexClassLoader(buffers, parent)
    }

    /** 反射调用固定公开类静态入口 run(Context, Object)，返回首个匹配方法的返回值。 */
    private fun invokeEntry(loader: ClassLoader, classNames: List<String>): Any? {
        for (name in classNames) {
            val clazz = try {
                loader.loadClass(name)
            } catch (_: Throwable) {
                continue
            }
            val method = findEntryMethod(clazz) ?: continue
            return method.invoke(null, context, this@JaninoScriptEngine as? Any)
        }
        throw EntryFailure(
            "未找到入口方法 $ENTRY_POINT；请声明 public static Object run(android.content.Context context, Object bridge)"
        )
    }

    private fun findEntryMethod(clazz: Class<*>): Method? {
        return clazz.declaredMethods.firstOrNull { m ->
            Modifier.isStatic(m.modifiers) &&
                m.name == ENTRY_METHOD_NAME &&
                m.parameterCount == 2 &&
                m.parameterTypes[0].name == "android.content.Context" &&
                m.parameterTypes[1] == java.lang.Object::class.java &&
                m.returnType == java.lang.Object::class.java
        }
    }

    // ── 工具 ───────────────────────────────────────────────────────────────────

    private fun sha256(source: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(source.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun boundString(value: Any?): String {
        val raw = when (value) {
            null -> ""
            is Unit, is Void -> ""
            else -> value.toString()
        }
        if (raw.length <= MAX_RESULT_CHARS) return raw
        return raw.take(MAX_RESULT_CHARS) +
            "\n… [结果已截断，超过 ${MAX_RESULT_CHARS / 1024}KB 限制]"
    }

    private fun extractLine(e: Throwable): String {
        val msg = e.message ?: e.toString()
        val m = Regex("(?:line|行)\\s*([0-9]+)").find(msg)
        return if (m != null) "第 ${m.groupValues[1]} 行: $msg" else msg
    }

    private fun rootCause(e: Throwable): String {
        var cur: Throwable = e
        while (cur.cause != null && cur.cause !== cur) cur = cur.cause as Throwable
        return cur.message ?: cur.toString()
    }

    // ── 错误标记 ───────────────────────────────────────────────────────────────

    private class CompileFailure(message: String, val diagnostics: List<String> = emptyList()) : Exception(message)
    private class DexFailure(message: String) : Exception(message)
    private class EntryFailure(message: String) : Exception(message)
    private class LimitFailure(message: String) : Exception(message)

    // ── 生命周期 ───────────────────────────────────────────────────────────────

    /**
     * 销毁 Janino 引擎：关闭线程池、清空 LRU 缓存、释放动态 ClassLoader。
     * 应在宿主 onDestroy() 中调用。
     */
    fun destroy() {
        destroyed = true
        runCatching { executor.shutdownNow() }
        synchronized(compileLock) { cache.clear() }
        activeLoader = null
    }
}
