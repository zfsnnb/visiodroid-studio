package com.rk.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.rk.settings.terminal.DEFAULT_TERMINAL_EXTRA_KEYS
import com.rk.utils.application
import com.zfsn.visiodroidstudio.BuildConfig
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * Xed-Editor 移植代码使用的设置对象。
 *
 * 终端相关项沿用 `xed_terminal_settings` 命名空间（历史行为，不动）；
 * LSP 相关项（`lsp_log_limit` / `record_rpc` / `show_color_previews`）与上游同名同默认值，
 * 通过 [CachedPreference] 落到 [Preference] 的 `xed_settings` 命名空间。
 */
object Settings {
    private val preferences get() = application!!.getSharedPreferences("xed_terminal_settings", Context.MODE_PRIVATE)

    var has_shown_terminal_dir_warning by booleanPreference("has_shown_terminal_dir_warning", false)
    var is_terminal_font_asset by booleanPreference("is_terminal_font_asset", true)
    var expose_home_dir by booleanPreference("expose_home_dir", false)
    var project_as_pwd by booleanPreference("project_as_pwd", true)
    var terminate_sessions_on_exit by booleanPreference("terminate_sessions_on_exit", false)
    var sandbox by booleanPreference("sandbox", true)
    var terminal_clipboard_keybindings by booleanPreference("terminal_clipboard_keybindings", true)
    var terminal_font_size by intPreference("terminal_font_size", 13)
    var terminal_scrollback_buffer by intPreference("terminal_scrollback_buffer", 5000)
    var seccomp_mode by stringPreference("seccomp_mode", "unspecified")
    var terminal_font_path by stringPreference("terminal_font_path", "fonts/SourceCodePro-Medium.ttf")
    var terminal_cursor_style by stringPreference("terminal_cursor_style", "block")
    var terminal_extra_keys by stringPreference("terminal_extra_keys", DEFAULT_TERMINAL_EXTRA_KEYS)

    // ── LSP ────────────────────────────────────────────────────────────────
    /** 编辑器中显示颜色预览（无 LSP 连接时由 DefaultColorProvider 提供）。 */
    var show_color_previews by CachedPreference("show_color_previews", true)

    /** 单个 LSP 实例保留的日志条数上限。 */
    var lsp_log_limit by CachedPreference("lsp_log_limit", 5000)

    /** 是否录制 JSON-RPC 原始帧到 LSP 日志。仅调试构建默认开启。 */
    var record_rpc by CachedPreference("record_rpc", BuildConfig.DEBUG)

    // ── 命令系统 ───────────────────────────────────────────────────────────
    /**
     * 自动保存开关。
     *
     * 上游 `SaveCommand` / `SaveAllCommand` 用它判断"内容未改动时保存按钮是否仍可点"。
     * VDS 的自动保存开关由 `EditorScreen` 写在 `VisioDroid_Settings_Prefs` 的
     * `pref_auto_save` 键上，这里做只读桥接，避免出现两份互不同步的开关。
     */
    val auto_save: Boolean
        get() = runCatching {
            application!!
                .getSharedPreferences(VDS_PREFERENCES_NAME, Context.MODE_PRIVATE)
                .getBoolean("pref_auto_save", false)
        }.getOrDefault(false)

    private const val VDS_PREFERENCES_NAME = "VisioDroid_Settings_Prefs"

    /**
     * 编辑器顶栏命令顺序，以 `|` 分隔命令 id。
     *
     * 与上游同名同语义，由 [com.rk.commands.ToolbarConfiguration] 读写。
     */
    var action_items by CachedPreference(
        "action_items",
        com.rk.commands.ToolbarConfiguration.DEFAULT_EDITOR_TOOLBAR_COMMANDS,
    )

    /** 命令面板中最近一次执行的命令 id，用于置顶显示。与上游同名同语义。 */
    var last_used_command by CachedPreference("last_used_command", "")

    // ── 智能编辑（com.rk.editor.intelligent）────────────────────────────────
    /** 输入 `>` 后自动补全 HTML / XML 闭合标签。与上游同名同默认值。 */
    var auto_close_tags by CachedPreference("auto_close_tags", true)

    /** Markdown 列表项回车时自动续写下一个项目符号。与上游同名同默认值。 */
    var bullet_continuation by CachedPreference("bullet_continuation", true)

    /** 保存前先执行格式化。与上游同名同默认值。 */
    var format_on_save by CachedPreference("format_on_save", false)

    /** 无 LSP 连接时提供 TextMate 关键字补全。与上游同名同默认值。 */
    var textmate_suggestions by CachedPreference("textmate_suggestions", true)

    /** 长按文本工具栏是否显示“转到定义”。 */
    var text_action_go_to_definition by CachedPreference("text_action_go_to_definition", true)

    /** 长按文本工具栏是否显示“查找引用”。 */
    var text_action_find_references by CachedPreference("text_action_find_references", true)

    // ── EditorConfig ───────────────────────────────────────────────────────
    /** 是否读取项目内的 `.editorconfig`。与上游同名同默认值。 */
    var enable_editorconfig by CachedPreference("enable_editorconfig", true)

    /** 文件末尾插入换行（`.editorconfig` 未指定时的默认值）。与上游同名同默认值。 */
    var insert_final_newline by CachedPreference("insert_final_newline", false)

    /** 删除行尾空白（`.editorconfig` 未指定时的默认值）。与上游同名同默认值。 */
    var trim_trailing_whitespace by CachedPreference("trim_trailing_whitespace", false)

    // ── 额外按键行（com.rk.tabs.editor.ExtraKeys）────────────────────────────
    /**
     * 是否显示额外按键行。
     *
     * 与上游同名，但默认值不同：上游默认「无硬件键盘时显示」，
     * VDS 编辑器底部已有自带的符号栏（`EditorComponents.kt` 的 `SymbolPanel`，
     * 由 `pref_ui_show_symbol_bar` 控制），两者叠加会出现重复的符号键，
     * 因此这里默认关闭，由用户按需开启以获得命令键（命令面板 / Tab / Shift / 方向键）。
     */
    var show_extra_keys by CachedPreference("show_extra_keys", false)

    /**
     * 额外按键行的命令部分，以 `|` 分隔命令 id。与上游同名同默认值。
     *
     * 默认值取自上游 `settings/editor/EditExtraKeys.kt` 的
     * `DEFAULT_EXTRA_KEYS_COMMANDS`。
     */
    var extra_keys_commands by
        CachedPreference(
            "extra_keys_commands",
            "global.command_palette|editor.emulate_key.tab|editor.emulate_key.shift|" +
                "editor.emulate_key.dpad_left|editor.emulate_key.dpad_up|" +
                "editor.emulate_key.dpad_right|editor.emulate_key.dpad_down",
        )

    /** 额外按键行的符号部分，逐字符插入。与上游同名同默认值。 */
    var extra_keys_symbols by CachedPreference("extra_keys_symbols", "()\"{}[];")

    /** 命令键与符号键分两行显示。与上游同名同默认值。 */
    var split_extra_keys by CachedPreference("split_extra_keys", false)

    /** 额外按键绘制背景色块。与上游同名同默认值。 */
    var extra_keys_bg by CachedPreference("extra_keys_bg", false)

    // ── 代码搜索 ───────────────────────────────────────────────────────────
    /** 读写文件使用的字符集。与上游同名同默认值。 */
    var encoding by CachedPreference("encoding", "UTF-8")

    /** 搜索时忽略大小写。与上游同名同默认值。 */
    var search_ignore_case by CachedPreference("search_ignore_case", true)

    /** 搜索时是否包含隐藏文件（以 `.` 开头）。与上游同名同默认值。 */
    var show_hidden_files_search by CachedPreference("show_hidden_files_search", false)

    /**
     * 搜索排除规则（glob，每行一条）。与上游同名同默认值。
     *
     * 由 `GlobExcluder` 解析，跳过依赖目录与构建产物。
     */
    var excluded_files by CachedPreference(
        "excluded_files",
        listOf(
            "**/.git/**",
            "**/node_modules/**",
            "**/build/**",
            "**/.gradle/**",
            "**/.idea/**",
            "**/vendor/**",
            "**/__pycache__/**",
            "**/dist/**",
        ).joinToString("\n"),
    )

    private fun booleanPreference(key: String, default: Boolean) = PreferenceDelegate(
        read = { preferences.getBoolean(key, default) },
        write = { preferences.edit { putBoolean(key, it) } },
    )
    private fun intPreference(key: String, default: Int) = PreferenceDelegate(
        read = { preferences.getInt(key, default) },
        write = { preferences.edit { putInt(key, it) } },
    )
    private fun stringPreference(key: String, default: String) = PreferenceDelegate(
        read = { preferences.getString(key, default) ?: default },
        write = { preferences.edit { putString(key, it) } },
    )
}

object TerminalFontRevision {
    var revision by mutableIntStateOf(0)
        private set

    fun bump() {
        revision++
    }
}

/**
 * 通用键值读写门面。
 *
 * 原封搬迁自 Xed-Editor `core/main/.../settings/Settings.kt` 的 `Preference` 对象
 * （去掉了依赖 kotlin-reflect 的 `preferenceTypes` 与 `preloadAllSettings`）。
 * LSP 用它保存 per-server 开关、启动超时、initializationOptions 等动态键。
 */
object Preference {
    private val sharedPreferences: SharedPreferences by lazy {
        application!!.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    }

    const val PREFERENCES_NAME = "xed_settings"

    // Registry mapping preference keys to their CachedPreference delegates so that
    // external Preference.setXxx() calls can propagate updates into the MutableState.
    private val delegateRegistry = mutableMapOf<String, CachedPreference<*>>()

    internal fun registerDelegate(key: String, delegate: CachedPreference<*>) {
        delegateRegistry[key] = delegate
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> notifyDelegate(key: String, value: T) {
        (delegateRegistry[key] as? CachedPreference<T>)?.applyStateValue(value)
    }

    fun getAll(): Map<String, Any?> = sharedPreferences.all

    fun put(key: String, value: Any) {
        when (value) {
            is String -> setString(key, value)
            is Boolean -> setBoolean(key, value)
            is Int -> setInt(key, value)
            is Long -> setLong(key, value)
            is Float -> setFloat(key, value)
            else -> throw IllegalArgumentException("Unsupported preference type")
        }
    }

    fun clearData() {
        sharedPreferences.edit(commit = true) { clear() }
    }

    fun removeKey(key: String) {
        // 兼容：终端设置历史上写在 xed_terminal_settings 命名空间
        val terminalPrefs = application!!.getSharedPreferences("xed_terminal_settings", Context.MODE_PRIVATE)
        if (terminalPrefs.contains(key)) {
            terminalPrefs.edit { remove(key) }
        }

        if (!sharedPreferences.contains(key)) {
            return
        }

        sharedPreferences.edit { remove(key) }
    }

    fun contains(key: String): Boolean = sharedPreferences.contains(key)

    fun getBoolean(key: String): Boolean? = if (sharedPreferences.contains(key)) getBoolean(key, false) else null

    fun getBoolean(key: String, default: Boolean): Boolean = runCatching {
        sharedPreferences.getBoolean(key, default)
    }.getOrElse {
        it.printStackTrace()
        setBoolean(key, default)
        default
    }

    fun setBoolean(key: String, value: Boolean) {
        notifyDelegate(key, value)
        runCatching { sharedPreferences.edit { putBoolean(key, value) } }.onFailure { it.printStackTrace() }
    }

    fun getString(key: String): String? = if (sharedPreferences.contains(key)) getString(key, "") else null

    fun getString(key: String, default: String): String = runCatching {
        sharedPreferences.getString(key, default) ?: default
    }.getOrElse {
        it.printStackTrace()
        setString(key, default)
        default
    }

    fun setString(key: String, value: String?) {
        notifyDelegate(key, value)
        runCatching { sharedPreferences.edit { putString(key, value) } }.onFailure { it.printStackTrace() }
    }

    fun getInt(key: String): Int? = if (sharedPreferences.contains(key)) getInt(key, 0) else null

    fun getInt(key: String, default: Int): Int = runCatching {
        sharedPreferences.getInt(key, default)
    }.getOrElse {
        it.printStackTrace()
        setInt(key, default)
        default
    }

    fun setInt(key: String, value: Int) {
        notifyDelegate(key, value)
        runCatching { sharedPreferences.edit { putInt(key, value) } }.onFailure { it.printStackTrace() }
    }

    fun getLong(key: String): Long? = if (sharedPreferences.contains(key)) getLong(key, 0L) else null

    fun getLong(key: String, default: Long): Long = runCatching {
        sharedPreferences.getLong(key, default)
    }.getOrElse {
        it.printStackTrace()
        setLong(key, default)
        default
    }

    fun setLong(key: String, value: Long) {
        notifyDelegate(key, value)
        runCatching { sharedPreferences.edit { putLong(key, value) } }.onFailure { it.printStackTrace() }
    }

    fun getFloat(key: String): Float? = if (sharedPreferences.contains(key)) getFloat(key, 0f) else null

    fun getFloat(key: String, default: Float): Float = runCatching {
        sharedPreferences.getFloat(key, default)
    }.getOrElse {
        it.printStackTrace()
        setFloat(key, default)
        default
    }

    fun setFloat(key: String, value: Float) {
        notifyDelegate(key, value)
        runCatching { sharedPreferences.edit { putFloat(key, value) } }.onFailure { it.printStackTrace() }
    }
}

/**
 * 兼具持久化与 Compose 可观察性的偏好委托。
 *
 * 原封搬迁自 Xed-Editor `core/main/.../settings/Settings.kt`。
 */
open class CachedPreference<T>(val key: String, val defaultValue: T) : ReadWriteProperty<Any?, T> {
    private var state by mutableStateOf(loadInitialValue())

    init {
        Preference.registerDelegate(key, this)
    }

    @Suppress("UNCHECKED_CAST")
    private fun loadInitialValue(): T {
        return when (defaultValue) {
            is Boolean -> Preference.getBoolean(key, defaultValue) as T
            is String -> Preference.getString(key, defaultValue) as T
            is Int -> Preference.getInt(key, defaultValue) as T
            is Long -> Preference.getLong(key, defaultValue) as T
            is Float -> Preference.getFloat(key, defaultValue) as T
            else -> throw IllegalArgumentException("Unsupported preference type")
        }
    }

    override fun getValue(thisRef: Any?, property: KProperty<*>): T = state

    override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
        when (value) {
            is Boolean -> Preference.setBoolean(key, value)
            is String -> Preference.setString(key, value)
            is Int -> Preference.setInt(key, value)
            is Long -> Preference.setLong(key, value)
            is Float -> Preference.setFloat(key, value)
            else -> throw IllegalArgumentException("Unsupported preference type")
        }
    }

    internal fun applyStateValue(value: T) {
        state = value
    }
}

private class PreferenceDelegate<T>(private val read: () -> T, private val write: (T) -> Unit) {
    operator fun getValue(thisRef: Any?, property: KProperty<*>): T = read()
    operator fun setValue(thisRef: Any?, property: KProperty<*>, value: T) = write(value)
}
