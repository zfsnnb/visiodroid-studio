package com.rk.lsp

import com.zfsn.visiodroidstudio.ui.editor.V8ScriptEngine
import com.zfsn.visiodroidstudio.ui.screens.SettingsDefaults
import org.json.JSONObject

/** Official Prettier standalone bundle executed inside the existing V8 sandbox. */
object PrettierFormatter {
    const val OFFICIAL_VERSION = "2.8.8"

    data class Options(
        val enabled: Boolean = true,
        val tabWidth: Int = 2,
        val useTabs: Boolean = false,
        val semi: Boolean = true,
        val singleQuote: Boolean = false,
        val printWidth: Int = 80,
        val trailingComma: String = "es5",
        val bracketSpacing: Boolean = true,
        val arrowParens: String = "always",
        val proseWrap: String = "preserve",
        val endOfLine: String = "lf",
    )

    data class Status(val available: Boolean, val message: String)

    object PreferenceKeys {
        const val ENABLED = "pref_prettier_enabled"
        const val TAB_WIDTH = "pref_prettier_tab_width"
        const val USE_TABS = "pref_prettier_use_tabs"
        const val SEMI = "pref_prettier_semi"
        const val SINGLE_QUOTE = "pref_prettier_single_quote"
        const val PRINT_WIDTH = "pref_prettier_print_width"
        const val TRAILING_COMMA = "pref_prettier_trailing_comma"
        const val BRACKET_SPACING = "pref_prettier_bracket_spacing"
        const val ARROW_PARENS = "pref_prettier_arrow_parens"
        const val PROSE_WRAP = "pref_prettier_prose_wrap"
        const val END_OF_LINE = "pref_prettier_end_of_line"
    }

    private val lock = Any()
    @Volatile private var bundle: String? = null

    private val assetFiles = listOf(
        "prettier/standalone.js",
        "prettier/plugins_babel.js",
        "prettier/plugins_estree.js",
        "prettier/plugins_html.js",
        "prettier/plugins_postcss.js",
        "prettier/plugins_typescript.js",
        "prettier/plugins_markdown.js",
        "prettier/plugins_yaml.js",
    )

    private fun loadBundle(context: android.content.Context): String =
        bundle ?: synchronized(lock) {
            bundle ?: buildString {
                assetFiles.forEach { path ->
                    context.assets.open(path).bufferedReader(Charsets.UTF_8).use { append(it.readText()) }
                    append("\n;")
                }
            }.also { bundle = it }
        }

    fun parserFor(extension: String): String? = when (extension.lowercase().removePrefix(".")) {
        "js", "jsx", "mjs", "cjs" -> "babel"
        "ts", "tsx" -> "typescript"
        "html", "htm", "xhtml" -> "html"
        "vue" -> "vue"
        "css" -> "css"
        "scss" -> "scss"
        "less" -> "less"
        "json" -> "json-stringify"
        "md", "markdown", "mdx" -> "markdown"
        "yaml", "yml" -> "yaml"
        else -> null
    }

    fun loadOptions(context: android.content.Context): Options {
        val prefs = context.getSharedPreferences(SettingsDefaults.PREFERENCES_NAME, android.content.Context.MODE_PRIVATE)
        val trailingComma = prefs.getString(PreferenceKeys.TRAILING_COMMA, "es5")
            ?.takeIf { it in setOf("none", "es5", "all") } ?: "es5"
        return Options(
            enabled = prefs.getBoolean(PreferenceKeys.ENABLED, true),
            tabWidth = prefs.getInt(PreferenceKeys.TAB_WIDTH, 2).coerceIn(1, 8),
            useTabs = prefs.getBoolean(PreferenceKeys.USE_TABS, false),
            semi = prefs.getBoolean(PreferenceKeys.SEMI, true),
            singleQuote = prefs.getBoolean(PreferenceKeys.SINGLE_QUOTE, false),
            printWidth = prefs.getInt(PreferenceKeys.PRINT_WIDTH, 80).coerceIn(40, 200),
            trailingComma = trailingComma,
            bracketSpacing = prefs.getBoolean(PreferenceKeys.BRACKET_SPACING, true),
            arrowParens = prefs.getString(PreferenceKeys.ARROW_PARENS, "always")
                ?.takeIf { it == "always" || it == "avoid" } ?: "always",
            proseWrap = prefs.getString(PreferenceKeys.PROSE_WRAP, "preserve")
                ?.takeIf { it == "preserve" || it == "always" || it == "never" } ?: "preserve",
            endOfLine = prefs.getString(PreferenceKeys.END_OF_LINE, "lf")
                ?.takeIf { it == "lf" || it == "crlf" || it == "cr" || it == "auto" } ?: "lf",
        )
    }

    /** Performs a real V8 load check instead of merely checking the OS capability flag. */
    fun diagnose(context: android.content.Context): Status {
        val options = loadOptions(context)
        if (!V8ScriptEngine.isAvailable()) {
            return Status(false, "当前系统不支持 V8，代码格式化已全局禁用")
        }
        return runCatching {
            val script = loadBundle(context) + "\nreturn prettier.version;"
            val result = V8ScriptEngine.execute(context, script, 20_000L)
            if (result.success && result.returnValue == OFFICIAL_VERSION) {
                Status(true, "Prettier ${result.returnValue} 已就绪 · V8 沙盒正常")
            } else {
                Status(false, result.error ?: "Prettier 运行检测失败")
            }
        }.getOrElse { Status(false, "Prettier 资源读取失败：${it.message ?: it.javaClass.simpleName}") }
    }

    /** Whether the bundled Prettier path should be attempted for this device. */
    fun shouldUseV8(context: android.content.Context): Boolean {
        val options = loadOptions(context)
        return options.enabled && V8ScriptEngine.isAvailable()
    }

    /** Returns null when the selected engine is unavailable or execution fails. */
    fun format(context: android.content.Context, extension: String, source: String): String? {
        val options = loadOptions(context)
        if (!options.enabled || !V8ScriptEngine.isAvailable()) return null
        val parser = parserFor(extension) ?: return null
        return runCatching {
            val plugins = "[prettierPlugins.babel,prettierPlugins.espree,prettierPlugins.html," +
                "prettierPlugins.postcss,prettierPlugins.typescript,prettierPlugins.markdown,prettierPlugins.yaml]"
            val script = buildString {
                append(loadBundle(context))
                append("\nvar __vdsPlugins__=").append(plugins).append(";\n")
                append("return prettier.format(")
                append(JSONObject.quote(source))
                append(",{")
                append("parser:").append(JSONObject.quote(parser))
                append(",plugins:__vdsPlugins__")
                append(",singleQuote:").append(options.singleQuote)
                append(",semi:").append(options.semi)
                append(",tabWidth:").append(options.tabWidth)
                append(",useTabs:").append(options.useTabs)
                append(",printWidth:").append(options.printWidth)
                append(",trailingComma:").append(JSONObject.quote(options.trailingComma))
                append(",bracketSpacing:").append(options.bracketSpacing)
                append(",arrowParens:").append(JSONObject.quote(options.arrowParens))
                append(",proseWrap:").append(JSONObject.quote(options.proseWrap))
                append(",endOfLine:").append(JSONObject.quote(options.endOfLine))
                append("});")
            }
            val result = V8ScriptEngine.execute(context, script, 20_000L)
            result.returnValue.takeIf { result.success }
        }.getOrNull()
    }
}
