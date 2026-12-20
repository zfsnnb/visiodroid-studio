package com.zfsn.visiodroidstudio.ui.editor.plugin

import com.zfsn.visiodroidstudio.ui.editor.ScriptResult
import org.mozilla.javascript.BaseFunction
import org.mozilla.javascript.Context
import org.mozilla.javascript.NativeJavaObject
import org.mozilla.javascript.RhinoException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import org.mozilla.javascript.WrapFactory
import java.util.concurrent.locks.ReentrantLock

/**
 * 插件专用 Rhino 会话。
 * 目的：让 PluginManager 不依赖工程里是否存在其他 RhinoSession 实现。
 */
internal class RhinoSession(initialVars: Map<String, Any?> = emptyMap()) {
    private val lock = ReentrantLock()
    @Volatile private var closed = false

    private val scope: ScriptableObject = run {
        val cx = Context.enter()
        cx.optimizationLevel = -1
        applyWrapFactory(cx)
        try {
            val s = cx.initStandardObjects()
            initialVars.forEach { (key, value) ->
                val jsValue = if (value != null) Context.javaToJS(value, s) else null
                ScriptableObject.putProperty(s, key, jsValue)
            }
            s
        } finally {
            Context.exit()
        }
    }

    fun set(name: String, value: Any?) {
        if (closed) return
        lock.lock()
        try {
            val cx = Context.enter()
            cx.optimizationLevel = -1
            applyWrapFactory(cx)
            try {
                val jsValue = if (value != null) Context.javaToJS(value, scope) else null
                ScriptableObject.putProperty(scope, name, jsValue)
            } finally {
                Context.exit()
            }
        } finally {
            lock.unlock()
        }
    }

    fun eval(code: String): ScriptResult {
        if (closed) {
            return ScriptResult(success = false, output = "", error = "会话已关闭")
        }

        lock.lock()
        try {
            val output = StringBuilder()
            val cx = Context.enter()
            cx.optimizationLevel = -1
            applyWrapFactory(cx)
            return try {
                val printFn = object : BaseFunction() {
                    override fun getFunctionName(): String = "print"
                    override fun call(
                        cx: Context,
                        scope: Scriptable,
                        thisObj: Scriptable?,
                        args: Array<Any?>
                    ): Any {
                        val line = args.joinToString(" ") { Context.toString(it) }
                        output.append(line).append('\n')
                        return Undefined.instance
                    }
                }
                ScriptableObject.putProperty(scope, "print", printFn)
                ScriptableObject.putProperty(scope, "println", printFn)

                val result = cx.evaluateString(scope, code, "plugin", 1, null)
                ScriptResult(
                    success = true,
                    output = output.toString(),
                    returnValue = RhinoScriptValue.toString(result, scope)
                )
            } catch (e: RhinoException) {
                ScriptResult(
                    success = false,
                    output = output.toString(),
                    error = "JavaScript 运行错误 [第 ${e.lineNumber()} 行]: ${e.details()}"
                )
            } catch (e: Exception) {
                ScriptResult(
                    success = false,
                    output = output.toString(),
                    error = "未知错误 [${e.javaClass.simpleName}]: ${e.message}"
                )
            } finally {
                Context.exit()
            }
        } finally {
            lock.unlock()
        }
    }

    fun close() {
        closed = true
    }

    /**
     * 让 Java/Kotlin 返回的 String、Boolean、数字直接成为 JS 原始值。
     * 否则插件拿到的字符串是 NativeJavaObject，无法使用 replace/trim 等 JS 字符串方法。
     */
    private fun applyWrapFactory(cx: Context) {
        cx.wrapFactory = object : WrapFactory() {
            override fun wrap(
                cx: Context,
                scope: Scriptable,
                obj: Any?,
                staticType: Class<*>?
            ): Any? {
                if (obj is String || obj is Boolean || obj is Number) return obj
                return super.wrap(cx, scope, obj, staticType)
            }
        }
    }
}

private object RhinoScriptValue {
    fun toString(value: Any?, scope: Scriptable): String = when {
        value == null || value === Undefined.instance -> ""
        value is NativeJavaObject -> value.unwrap()?.toString().orEmpty()
        else -> Context.toString(value)
    }
}
