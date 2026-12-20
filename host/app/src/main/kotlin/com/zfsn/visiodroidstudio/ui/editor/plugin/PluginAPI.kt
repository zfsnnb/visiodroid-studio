package com.zfsn.visiodroidstudio.ui.editor.plugin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.zfsn.visiodroidstudio.ui.expressive.Toast
import androidx.annotation.Keep
import org.mozilla.javascript.NativeArray
import org.mozilla.javascript.NativeJavaObject
import org.mozilla.javascript.NativeObject
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.Undefined
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import org.mozilla.javascript.Context as RhinoContext

/**
 * 修复说明：
 *
 * 错误原因：TypeError: Cannot find function registerTopBarAction in object k4.i@96a0015
 *
 * 根本原因有两点：
 * 1. ProGuard/R8 混淆：Release 构建时，`internal class PluginAPI` 的类名被混淆为 `k4.i`，
 *    其所有方法名（registerTopBarAction 等）也被重命名，导致 Rhino 引擎通过 Java 反射
 *    按原始方法名查找时失败。
 * 2. Kotlin `internal` 可见性：Rhino 通过 Java 反射调用方法，而 `internal` 修饰符在
 *    某些情况下会导致方法名附加模块后缀，影响反射查找。
 *
 * 修复方法：
 * - 在类上添加 @Keep 注解，防止混淆器重命名整个类
 * - 在所有需要从 JavaScript 调用的公开方法上添加 @Keep 注解
 * - 将 internal class 改为 public class（去掉 internal），确保 Rhino 反射可正常访问
 */
@Keep
class PluginAPI internal constructor(
    private val runtime: PluginRuntime,
    private val context: Context
) {
    @Keep
    fun registerTopBarAction(spec: Any?) {
        val map = spec.toStringMap()
        runtime.topBarActions += PluginTopBarAction(
            pluginId = runtime.manifest.id,
            pluginName = runtime.manifest.name,
            id = map.string("id", fallback = "top_bar_${runtime.topBarActions.size + 1}"),
            title = map.string("title", fallback = "未命名动作"),
            icon = map.stringOrNull("icon"),
            callbackName = map.stringOrNull("onClick"),
            enabled = map.bool("enabled", default = true)
        )
    }

    @Keep
    fun registerOverflowMenuItem(spec: Any?) {
        val map = spec.toStringMap()
        runtime.overflowMenuItems += PluginOverflowMenuItem(
            pluginId = runtime.manifest.id,
            pluginName = runtime.manifest.name,
            id = map.string("id", fallback = "overflow_${runtime.overflowMenuItems.size + 1}"),
            title = map.string("title", fallback = "未命名菜单项"),
            icon = map.stringOrNull("icon"),
            callbackName = map.stringOrNull("onClick"),
            enabled = map.bool("enabled", default = true)
        )
    }

    @Keep
    fun registerEditorBanner(spec: Any?) {
        val map = spec.toStringMap()
        runtime.editorBanners += PluginEditorBanner(
            pluginId = runtime.manifest.id,
            pluginName = runtime.manifest.name,
            id = map.string("id", fallback = "banner_${runtime.editorBanners.size + 1}"),
            title = map.string("title", fallback = "未命名横幅"),
            subtitle = map.stringOrNull("subtitle") ?: map.stringOrNull("description"),
            actionLabel = map.stringOrNull("actionLabel"),
            callbackName = map.stringOrNull("onClick"),
            icon = map.stringOrNull("icon"),
            enabled = map.bool("enabled", default = true)
        )
    }

    @Keep
    fun registerStatusBarItem(spec: Any?) {
        val map = spec.toStringMap()
        runtime.statusBarItems += PluginStatusBarItem(
            pluginId = runtime.manifest.id,
            pluginName = runtime.manifest.name,
            id = map.string("id", fallback = "status_${runtime.statusBarItems.size + 1}"),
            label = map.string("label", fallback = ""),
            icon = map.stringOrNull("icon"),
            callbackName = map.stringOrNull("onClick"),
            enabled = map.bool("enabled", default = true)
        )
    }

    @Keep
    fun registerSymbolKey(spec: Any?) {
        val map = spec.toStringMap()
        runtime.symbolKeys += PluginSymbolKey(
            pluginId = runtime.manifest.id,
            pluginName = runtime.manifest.name,
            id = map.string("id", fallback = "sym_${runtime.symbolKeys.size + 1}"),
            symbol = map.string("symbol", fallback = ""),
            displayLabel = map.stringOrNull("label"),
            enabled = map.bool("enabled", default = true)
        )
    }

    @Keep
    fun registerFabAction(spec: Any?) {
        val map = spec.toStringMap()
        runtime.fabActions += PluginFabAction(
            pluginId = runtime.manifest.id,
            pluginName = runtime.manifest.name,
            id = map.string("id", fallback = "fab_${runtime.fabActions.size + 1}"),
            title = map.string("title", fallback = ""),
            icon = map.stringOrNull("icon"),
            callbackName = map.stringOrNull("onClick"),
            enabled = map.bool("enabled", default = true)
        )
    }

    @Keep
    fun registerBreadcrumbBadge(spec: Any?) {
        val map = spec.toStringMap()
        runtime.breadcrumbBadges += PluginBreadcrumbBadge(
            pluginId = runtime.manifest.id,
            pluginName = runtime.manifest.name,
            id = map.string("id", fallback = "badge_${runtime.breadcrumbBadges.size + 1}"),
            text = map.string("text", fallback = ""),
            color = map.stringOrNull("color"),
            callbackName = map.stringOrNull("onClick"),
            enabled = map.bool("enabled", default = true)
        )
    }

    @Keep
    fun registerUiSlot(spec: Any?) {
        val map = spec.toStringMap()
        runtime.uiSlots += PluginUiSlot(
            pluginId = runtime.manifest.id,
            pluginName = runtime.manifest.name,
            id = map.string("id", fallback = "ui_${runtime.uiSlots.size + 1}"),
            anchor = map.string("anchor", fallback = "editor.header"),
            kind = map.string("kind", fallback = "card"),
            title = map.string("title", fallback = ""),
            subtitle = map.stringOrNull("subtitle") ?: map.stringOrNull("description"),
            text = map.stringOrNull("text"),
            icon = map.stringOrNull("icon"),
            actionLabel = map.stringOrNull("actionLabel") ?: map.stringOrNull("label"),
            color = map.stringOrNull("color"),
            callbackName = map.stringOrNull("onClick") ?: map.stringOrNull("callback"),
            enabled = map.bool("enabled", default = true),
            priority = map.int("priority", default = 0)
        )
    }

    @Keep
    fun registerCommand(spec: Any?) {
        val map = spec.toStringMap()
        runtime.commands += PluginRuntimeCommand(
            pluginId = runtime.manifest.id,
            pluginName = runtime.manifest.name,
            id = map.string("id", fallback = "command_${runtime.commands.size + 1}"),
            title = map.string("title", fallback = "未命名命令"),
            icon = map.stringOrNull("icon"),
            callbackName = map.stringOrNull("onClick") ?: map.stringOrNull("callback"),
            enabled = map.bool("enabled", default = true)
        )
    }

    @Keep
    fun registerSidebar(spec: Any?) {
        val map = spec.toStringMap()
        runtime.sidebars += PluginRuntimeSidebar(
            pluginId = runtime.manifest.id,
            pluginName = runtime.manifest.name,
            id = map.string("id", fallback = "sidebar_${runtime.sidebars.size + 1}"),
            title = map.string("title", fallback = "未命名侧边栏"),
            subtitle = map.stringOrNull("subtitle") ?: map.stringOrNull("description"),
            position = map.string("position", fallback = "right"),
            callbackName = map.stringOrNull("onClick") ?: map.stringOrNull("callback"),
            enabled = map.bool("enabled", default = true)
        )
    }

    @Keep
    fun registerEditorNotice(spec: Any?) {
        val map = spec.toStringMap()
        runtime.editorNotices += PluginEditorNotice(
            pluginId = runtime.manifest.id,
            pluginName = runtime.manifest.name,
            id = map.string("id", fallback = "notice_${runtime.editorNotices.size + 1}"),
            title = map.string("title", fallback = "插件通知"),
            message = map.stringOrNull("message") ?: map.stringOrNull("description"),
            level = map.string("level", fallback = "info"),
            callbackName = map.stringOrNull("onClick") ?: map.stringOrNull("callback"),
            enabled = map.bool("enabled", default = true)
        )
    }

    @Keep
    fun registerContextAction(spec: Any?) {
        val map = spec.toStringMap()
        runtime.contextActions += PluginContextAction(
            pluginId = runtime.manifest.id,
            pluginName = runtime.manifest.name,
            id = map.string("id", fallback = "context_${runtime.contextActions.size + 1}"),
            title = map.string("title", fallback = "未命名动作"),
            icon = map.stringOrNull("icon"),
            callbackName = map.stringOrNull("onClick") ?: map.stringOrNull("callback"),
            enabled = map.bool("enabled", default = true)
        )
    }

    @Keep
    fun registerQuickTask(spec: Any?) {
        val map = spec.toStringMap()
        runtime.quickTasks += PluginQuickTask(
            pluginId = runtime.manifest.id,
            pluginName = runtime.manifest.name,
            id = map.string("id", fallback = "task_${runtime.quickTasks.size + 1}"),
            title = map.string("title", fallback = "未命名任务"),
            description = map.stringOrNull("description") ?: map.stringOrNull("subtitle"),
            icon = map.stringOrNull("icon"),
            callbackName = map.stringOrNull("onClick") ?: map.stringOrNull("callback"),
            enabled = map.bool("enabled", default = true)
        )
    }

    @Keep
    fun registerContribution(spec: Any?) {
        val map = spec.toStringMap()
        runtime.contributions += PluginContribution(
            pluginId = runtime.manifest.id,
            pluginName = runtime.manifest.name,
            id = map.string("id", fallback = "contribution_${runtime.contributions.size + 1}"),
            placement = PluginContributionPlacement.fromKey(map.string("placement", fallback = "overflow_menu")),
            title = map.string("title", fallback = "未命名插件动作"),
            icon = map.stringOrNull("icon"),
            colorRole = map.string("color", fallback = map.string("colorRole", fallback = "primary")),
            order = map.int("order", default = 0),
            visibleWhen = map.stringOrNull("visibleWhen"),
            enabledWhen = map.stringOrNull("enabledWhen"),
            callbackName = map.stringOrNull("onClick") ?: map.stringOrNull("callback"),
            visible = map.bool("visible", default = true),
            enabled = map.bool("enabled", default = true)
        )
    }

    @Keep
    fun showToast(message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    @Keep
    fun getProjectPath(): String = runtime.projectDir.absolutePath

    @Keep
    fun getPluginId(): String = runtime.manifest.id

    @Keep
    fun getPluginName(): String = runtime.manifest.name

    // ─── 当前文档能力 ──────────────────────────────────────────────────────────

    @Keep
    fun getCurrentFilePath(): String = onMain { PluginManager.editorHost?.currentFilePath().orEmpty() }

    @Keep
    fun getCurrentFileText(): String = onMain { PluginManager.editorHost?.currentFileText().orEmpty() }

    @Keep
    fun getSelectionText(): String = onMain { PluginManager.editorHost?.currentSelection().orEmpty() }

    @Keep
    fun setCurrentFileText(text: String): Boolean =
        onMain { PluginManager.editorHost?.setCurrentFileText(text) ?: false }

    @Keep
    fun insertText(text: String): Boolean =
        onMain { PluginManager.editorHost?.insertText(text) ?: false }

    @Keep
    fun replaceSelection(text: String): Boolean =
        onMain { PluginManager.editorHost?.replaceSelection(text) ?: false }

    // ─── 项目文件能力（限制在项目目录内）──────────────────────────────────────

    @Keep
    fun readFile(relativePath: String): String {
        val file = resolveProjectFile(relativePath) ?: return ""
        return runCatching { if (file.isFile) file.readText() else "" }.getOrDefault("")
    }

    @Keep
    fun writeFile(relativePath: String, content: String): Boolean {
        val file = resolveProjectFile(relativePath) ?: return false
        return runCatching {
            file.parentFile?.mkdirs()
            file.writeText(content)
            true
        }.getOrDefault(false)
    }

    @Keep
    fun deleteFile(relativePath: String): Boolean {
        val file = resolveProjectFile(relativePath) ?: return false
        return runCatching { file.isFile && file.delete() }.getOrDefault(false)
    }

    /** 返回 JSON 数组字符串：[{name,path,isDirectory,size}] */
    @Keep
    fun listFiles(relativePath: String): String {
        val dir = resolveProjectFile(relativePath) ?: return "[]"
        val children = runCatching { dir.listFiles() }.getOrNull().orEmpty().sortedBy { it.name.lowercase() }
        return JSONArray().apply {
            children.forEach { child ->
                put(org.json.JSONObject().apply {
                    put("name", child.name)
                    put("path", relativePathOf(child))
                    put("isDirectory", child.isDirectory)
                    put("size", if (child.isFile) child.length() else 0L)
                })
            }
        }.toString()
    }

    @Keep
    fun fileExists(relativePath: String): Boolean =
        resolveProjectFile(relativePath)?.exists() == true

    /** 返回项目内相对路径；绝对路径必须位于项目目录内。 */
    @Keep
    fun relativePath(path: String): String {
        val file = resolveProjectFile(path) ?: return ""
        return relativePathOf(file)
    }

    // ─── 剪贴板与插件持久化数据 ────────────────────────────────────────────────

    @Keep
    fun readClipboard(): String = onMain {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        manager?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
    }

    @Keep
    fun writeClipboard(text: String) {
        Handler(Looper.getMainLooper()).post {
            val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return@post
            manager.setPrimaryClip(ClipData.newPlainText(runtime.manifest.name, text))
        }
    }

    @Keep
    fun getSavedData(key: String, defaultValue: String): String =
        pluginPrefs().getString(prefsKey(key), defaultValue) ?: defaultValue

    @Keep
    fun saveData(key: String, value: String) {
        pluginPrefs().edit().putString(prefsKey(key), value).apply()
    }

    @Keep
    fun removeSavedData(key: String) {
        pluginPrefs().edit().remove(prefsKey(key)).apply()
    }

    private fun pluginPrefs() =
        context.getSharedPreferences("VisioDroid_Plugin_Data", Context.MODE_PRIVATE)

    private fun prefsKey(key: String) = "${runtime.manifest.id}:$key"

    private fun resolveProjectFile(path: String): File? {
        val raw = path.trim().trimStart('/', '\\')
        val projectRoot = runCatching { runtime.projectDir.canonicalFile }.getOrNull() ?: return null
        val candidate = runCatching {
            if (File(path).isAbsolute) File(path).canonicalFile else File(projectRoot, raw).canonicalFile
        }.getOrNull() ?: return null
        val rootPath = projectRoot.absolutePath.trimEnd(File.separatorChar)
        return candidate.takeIf {
            it.absolutePath == rootPath || it.absolutePath.startsWith(rootPath + File.separator)
        }
    }

    private fun relativePathOf(file: File): String {
        val root = runCatching { runtime.projectDir.canonicalFile }.getOrNull() ?: return file.name
        val rootPath = root.absolutePath.trimEnd(File.separatorChar)
        val path = runCatching { file.canonicalFile.absolutePath }.getOrDefault(file.absolutePath)
        return path.removePrefix(rootPath).trimStart(File.separatorChar).replace(File.separatorChar, '/')
    }

    private fun <T> onMain(block: () -> T): T = runBlocking {
        withContext(Dispatchers.Main) { block() }
    }

    private fun Any?.toStringMap(): Map<String, Any?> = when (this) {
        null, is Undefined -> emptyMap()
        is NativeObject -> {
            val result = linkedMapOf<String, Any?>()
            ids.forEach { id ->
                val key = RhinoContext.toString(id)
                result[key] = get(key, this)
            }
            result
        }
        is NativeArray -> {
            val result = linkedMapOf<String, Any?>()
            for (index in 0 until length.toInt()) {
                result[index.toString()] = get(index, this)
            }
            result
        }
        is NativeJavaObject -> unwrap().toStringMap()
        is Scriptable -> {
            val result = linkedMapOf<String, Any?>()
            ids.forEach { id ->
                val key = RhinoContext.toString(id)
                result[key] = ScriptableObject.getProperty(this, key)
            }
            result
        }
        else -> mapOf("value" to this)
    }

    private fun Map<String, Any?>.string(key: String, fallback: String = ""): String {
        val value = this[key] ?: return fallback
        return when (value) {
            is NativeJavaObject -> value.unwrap()?.toString()?.trim().orEmpty()
            else -> value.toString().trim()
        }.takeIf { it.isNotEmpty() } ?: fallback
    }

    private fun Map<String, Any?>.stringOrNull(key: String): String? {
        val value = this[key] ?: return null
        val text = when (value) {
            is NativeJavaObject -> value.unwrap()?.toString()
            else -> value.toString()
        }?.trim()
        return text?.takeIf { it.isNotEmpty() }
    }

    private fun Map<String, Any?>.int(key: String, default: Int): Int {
        val value = this[key] ?: return default
        return when (value) {
            is Number -> value.toInt()
            is NativeJavaObject -> (value.unwrap() as? Number)?.toInt() ?: default
            else -> value.toString().toIntOrNull() ?: default
        }
    }

    private fun Map<String, Any?>.bool(key: String, default: Boolean): Boolean {
        val value = this[key] ?: return default
        return when (value) {
            is Boolean -> value
            is NativeJavaObject -> value.unwrap() as? Boolean ?: default
            else -> value.toString().toBooleanStrictOrNull() ?: default
        }
    }
}
