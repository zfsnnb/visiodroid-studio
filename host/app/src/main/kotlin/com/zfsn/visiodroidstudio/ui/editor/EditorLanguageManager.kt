package com.zfsn.visiodroidstudio.ui.editor

import android.content.Context
import android.util.Log
import com.rk.editor.KeywordManager
import com.rk.file.FileTypeManager
import com.rk.settings.Settings
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import io.github.rosemoe.sora.langs.textmate.registry.FileProviderRegistry
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel
import io.github.rosemoe.sora.langs.textmate.registry.provider.AssetsFileResolver
import io.github.rosemoe.sora.widget.CodeEditor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.eclipse.tm4e.core.registry.IThemeSource
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import io.github.rosemoe.sora.langs.textmate.registry.model.DefaultGrammarDefinition
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

/**
 * TextMate 语言/主题管理器（优化版）
 *
 * 优化要点：
 * 1. 按需高亮：每次切换文件重新创建对应语言实例，不缓存 TextMateLanguage
 * 2. pendingJobs 取消机制：同一 editor 的旧 Job 被取消，防止语言覆盖竞态
 * 3. 内嵌语言解析：使用 create(scope, GrammarRegistry, Boolean) 重载，
 *    GrammarRegistry 已在 init 阶段通过 languages.json 加载了所有 grammar
 *    及其 embeddedLanguages 依赖，HTML 中 <script>/<style> 等可被正确解析
 *
 * assets 目录结构要求:
 * assets/textmate/
 *   html/syntaxes/html.tmLanguage.json
 *   css/syntaxes/css.tmLanguage.json
 *   ...（详见 languages.json）
 *   darcula.json      (暗色主题)
 *   quietlight.json   (亮色主题)
 */
object EditorLanguageManager {

    private const val TAG = "EditorLangMgr"
    private const val ASSETS_BASE = "textmate"
    private const val THEME_DARK = "darcula"
    private const val THEME_LIGHT = "quietlight"

    @Volatile private var initialized = false
    @Volatile private var pendingDarkTheme: Boolean? = null
    private val initializationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val languageScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initializationLock = Any()
    @Volatile private var initialization: Deferred<Unit>? = null
    private var fileProviderRegistered = false
    private var grammarsRegistered = false
    private var themesRegistered = false
    private var loadedGrammarCount = 0
    private var darkThemeRegistered = false
    private var lightThemeRegistered = false

    // ── 文件扩展名 → TextMate grammar scope 名称映射 ────────────────────────
    //
    // 权威数据源是 com.rk.file.BuiltinFileType（从上游整表搬迁，40 个类型、
    // 33 个带 textmateScope，与 assets/textmate/languages.json 的 50 个 grammar
    // 逐一对得上）。这里保留一份显式表用于两件事：
    //   1. 覆盖 BuiltinFileType 未收录的扩展名（如 gradle 走 groovy 语法）
    //   2. 在 BuiltinFileType 查不到时不至于退化为纯文本
    // 查询顺序见 scopeForFile()：先查本表，未命中再回落到 BuiltinFileType。
    val EXT_TO_SCOPE = mapOf(
        // Web
        "html" to "text.html.basic",
        "htm"  to "text.html.basic",
        "css"  to "source.css",
        "scss" to "source.css.scss",
        "less" to "source.css.less",
        "js"   to "source.js",
        "ts"   to "source.ts",
        "tsx"  to "source.tsx",
        "mjs"  to "source.js",
        "cjs"  to "source.js",
        // Android / JVM
        "java"   to "source.java",
        "groovy" to "source.groovy",
        "gradle" to "source.groovy",
        // Data / Config
        "json"  to "source.json",
        "jsonc" to "source.json",
        "yaml"  to "source.yaml",
        "yml"   to "source.yaml",
        // Systems
        "c"    to "source.c",
        "h"    to "source.c",
        "cpp"  to "source.cpp",
        "hpp"  to "source.cpp",
        "py"   to "source.python",
        "rb"   to "source.ruby",
        "go"   to "source.go",
        "rs"   to "source.rust",
        "swift" to "source.swift",
        "dart"  to "source.dart",
        "php"   to "source.php",
        "lua"   to "source.lua",
        "cs"    to "source.cs",
        "sh"    to "source.shell",
        "bash"  to "source.shell",
        "zsh"   to "source.shell",
        "sql"   to "source.sql",
        "ps1"   to "source.powershell",
        // Markup / Config
        "md"         to "text.html.markdown",
        "markdown"   to "text.html.markdown",
        "diff"       to "source.diff",
        "dockerfile" to "source.dockerfile",
        "makefile"   to "source.makefile"
    )

    /**
     * 解析文件对应的 TextMate scope。
     *
     * 先查 [EXT_TO_SCOPE]（含 gradle→groovy 这类 VDS 特有映射），
     * 未命中则回落到 [FileTypeManager]（按文件名与扩展名匹配上游整表，
     * 覆盖 kotlin / toml / ini / xml / latex / smali / zig 等另外 20 余种语言）。
     */
    private fun resolveScope(file: File): String? {
        EXT_TO_SCOPE[file.extension.lowercase()]?.let { return it }
        return runCatching { FileTypeManager.fromFileName(file.name).textmateScope }.getOrNull()
    }

    // ── 每个 editor 实例对应一个 apply Job，防止旧任务覆盖新结果 ─────────────
    private val pendingJobs = ConcurrentHashMap<CodeEditor, Job>()

    // ── 初始化：注册 Assets 文件解析器 + 所有 grammar + 主题 ─────────────────
    private fun init(context: Context) = synchronized(initializationLock) {
        if (initialized) return

        // 1. 注册 Assets 文件解析器
        if (!fileProviderRegistered) {
            FileProviderRegistry.getInstance().addFileProvider(
                AssetsFileResolver(context.assets)
            )
            fileProviderRegistered = true
        }

        // 2. 加载语法文件
        // languages.json 里 html/css/php 已声明 embeddedLanguages，
        // GrammarRegistry 加载后自动建立 scope 间的内嵌依赖关系
        if (!grammarsRegistered) {
            val languagesJsonPath = "$ASSETS_BASE/languages.json"
            loadedGrammarCount = tryLoadGrammars(context, languagesJsonPath).takeIf { it > 0 } ?: run {
                if (assetExists(context, languagesJsonPath)) {
                    Log.w(TAG, "loadGrammars failed globally, falling back to per-grammar loading")
                } else {
                    Log.w(TAG, "languages.json not found at $languagesJsonPath — loading fallback grammars")
                }
                loadFallbackGrammars(context)
            }
            grammarsRegistered = loadedGrammarCount > 0
            check(grammarsRegistered) { "No TextMate grammar could be registered" }
        }

        // 3. 注册亮/暗主题
        if (!themesRegistered) {
            if (!darkThemeRegistered) {
                darkThemeRegistered = registerThemeIfExists(context, THEME_DARK, "$ASSETS_BASE/darcula.json")
            }
            if (!lightThemeRegistered) {
                lightThemeRegistered = registerThemeIfExists(context, THEME_LIGHT, "$ASSETS_BASE/quietlight.json")
            }
            if (!darkThemeRegistered || !lightThemeRegistered) {
                throw IllegalStateException("Required TextMate themes could not be registered")
            }
            themesRegistered = true
        }

        initialized = true
        Log.i(TAG, "EditorLanguageManager initialized successfully")

        pendingDarkTheme?.let { dark ->
            runCatching { applyTheme(dark) }
        }
        Unit
    }

    fun prewarm(context: Context) {
        initializationFor(context.applicationContext)
    }

    suspend fun awaitInitialized(context: Context) {
        if (initialized) return
        var lastFailure: Throwable? = null
        repeat(2) {
            val attempt = initializationFor(context.applicationContext)
            try {
                attempt.await()
                return
            } catch (error: Throwable) {
                coroutineContext.ensureActive()
                lastFailure = error
                synchronized(initializationLock) {
                    if (initialization === attempt) initialization = null
                }
            }
        }
        throw lastFailure ?: IllegalStateException("TextMate initialization failed")
    }

    private fun initializationFor(context: Context): Deferred<Unit> = synchronized(initializationLock) {
        initialization?.takeUnless { it.isCancelled } ?: initializationScope.async<Unit> {
            init(context)
        }.also { attempt ->
            initialization = attempt
            attempt.invokeOnCompletion { error ->
                if (error != null) synchronized(initializationLock) {
                    if (initialization === attempt) initialization = null
                }
            }
        }
    }

    /**
     * 为 CodeEditor 按需设置对应文件类型的语言。
     *
     * 使用 create(scope, GrammarRegistry, Boolean) 重载：
     * - GrammarRegistry 持有所有已注册的 grammar 及 embeddedLanguages 依赖关系
     * - 内嵌语言（HTML 中 <script>/<style>、CSS 嵌 JS 等）可被正确解析高亮
     * - 每次调用创建全新实例，保证与当前文件完全匹配
     * - pendingJobs 确保同一 editor 的旧 Job 被取消，防止竞态覆盖
     */
    fun applyLanguage(
        context: Context,
        editor: CodeEditor,
        file: File,
        onApplied: (() -> Unit)? = null,
        onPlainText: (() -> Unit)? = null,
        onFailure: (() -> Unit)? = null
    ) {
        val ext = file.extension.lowercase()
        val scope = resolveScope(file)

        if (scope == null) {
            pendingJobs.remove(editor)?.cancel()
            runCatching { editor.setEditorLanguage(null) }
            runCatching { onPlainText?.invoke() }
            return
        }

        lateinit var job: Job
        job = languageScope.launch(start = CoroutineStart.LAZY) {
            var language: TextMateLanguage? = null
            var attached = false
            try {
                awaitInitialized(context)
                coroutineContext.ensureActive()
                language = TextMateLanguage.create(
                    scope,
                    GrammarRegistry.getInstance(),
                    true
                )
                // ── 关键字补全：无 LSP 连接时的补全来源，与上游 Editor.configureLanguage() 一致 ──
                if (Settings.textmate_suggestions) {
                    runCatching {
                        KeywordManager.initKeywordRegistry(context.applicationContext)
                        KeywordManager.getKeywords(scope)?.let { language.setCompleterKeywords(it.toTypedArray()) }
                    }
                }
                withContext(Dispatchers.Main) {
                    if (pendingJobs[editor] === job) {
                        editor.colorScheme = TextMateColorScheme.create(ThemeRegistry.getInstance())
                        editor.setEditorLanguage(language)
                        attached = true
                        runCatching { onApplied?.invoke() }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Log.w(TAG, "Failed to create language for ext=$ext scope=$scope: ${e.message}")
                withContext(Dispatchers.Main) {
                    if (pendingJobs[editor] === job) {
                        runCatching { editor.setEditorLanguage(null) }
                        runCatching { onFailure?.invoke() }
                    }
                }
            } finally {
                if (!attached) runCatching { language?.destroy() }
                pendingJobs.remove(editor, job)
            }
        }

        pendingJobs.put(editor, job)?.cancel()
        job.start()
    }

    suspend fun applyLanguage(context: Context, editor: CodeEditor, scope: String) {
        awaitInitialized(context.applicationContext)
        val language = withContext(Dispatchers.IO) {
            TextMateLanguage.create(scope, GrammarRegistry.getInstance(), true)
        }
        // ── 关键字补全：无 LSP 连接时的补全来源，与上游 Editor.configureLanguage() 一致 ──
        if (Settings.textmate_suggestions) {
            runCatching {
                KeywordManager.initKeywordRegistry(context.applicationContext)
                KeywordManager.getKeywords(scope)?.let { language.setCompleterKeywords(it.toTypedArray()) }
            }
        }
        try {
            withContext(Dispatchers.Main) {
                editor.colorScheme = TextMateColorScheme.create(ThemeRegistry.getInstance())
                editor.setEditorLanguage(language)
            }
        } catch (error: Throwable) {
            language.destroy()
            throw error
        }
    }

    fun release(editor: CodeEditor) {
        pendingJobs.remove(editor)?.cancel()
    }

    /** 解析文件扩展名对应的 TextMate scope，供 LSP 层创建 wrapperLanguage 使用。 */
    fun scopeForFile(file: File): String? = resolveScope(file)

    // ── 切换主题：isDark=true 用 Darcula，false 用 Quietlight ────────────────
    fun applyTheme(isDark: Boolean) {
        pendingDarkTheme = isDark
        if (!initialized) return
        val themeName = if (isDark) THEME_DARK else THEME_LIGHT
        try {
            ThemeRegistry.getInstance().setTheme(themeName)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to set theme $themeName: ${e.message}")
        }
    }

    // ── 私有工具方法 ──────────────────────────────────────────────────────────

    private fun tryLoadGrammars(context: Context, languagesJsonPath: String): Int {
        return try {
            val declaredCount = context.assets.open(languagesJsonPath).bufferedReader().use { reader ->
                JSONObject(reader.readText()).optJSONArray("languages")?.length() ?: 0
            }
            if (declaredCount == 0) return 0
            GrammarRegistry.getInstance().loadGrammars(languagesJsonPath)
            declaredCount
        } catch (e: Exception) {
            Log.w(TAG, "loadGrammars exception: ${e.message}", e)
            0
        }
    }

    private fun assetExists(context: Context, path: String): Boolean = runCatching {
        context.assets.open(path).close(); true
    }.getOrDefault(false)

    private fun registerThemeIfExists(context: Context, name: String, assetPath: String): Boolean {
        if (!assetExists(context, assetPath)) {
            Log.w(TAG, "Theme asset not found: $assetPath")
            return false
        }
        return try {
            val themeSource = IThemeSource.fromInputStream(
                context.assets.open(assetPath), assetPath, null
            )
            ThemeRegistry.getInstance().loadTheme(ThemeModel(themeSource, name))
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register theme $name: ${e.message}")
            false
        }
    }

    /**
     * 降级方案：扫描 assets/textmate/ 目录，逐个注册 tmLanguage.json。
     * 每个文件单独 try-catch，一个失败不影响其他语言。
     */
    private fun loadFallbackGrammars(context: Context): Int {
        val base = ASSETS_BASE
        val langs = try {
            context.assets.list(base) ?: emptyArray()
        } catch (_: Exception) {
            emptyArray()
        }
        var successCount = 0
        for (lang in langs) {
            val syntaxDir = "$base/$lang/syntaxes"
            val syntaxFiles = try {
                context.assets.list(syntaxDir) ?: emptyArray()
            } catch (_: Exception) {
                emptyArray()
            }
            for (file in syntaxFiles) {
                if (!file.endsWith(".tmLanguage.json") && !file.endsWith(".tmLanguage")) continue
                try {
                    val grammarPath = "$syntaxDir/$file"
                    val grammarBytes = (runCatching {
                        FileProviderRegistry.getInstance().tryGetInputStream(grammarPath)
                    }.getOrNull() ?: context.assets.open(grammarPath)).use { it.readBytes() }

                    val grammarSource = org.eclipse.tm4e.core.registry.IGrammarSource.fromInputStream(
                        ByteArrayInputStream(grammarBytes), grammarPath, null
                    )
                    val scopeName = readGrammarScopeName(file, grammarBytes)
                    check(scopeName.isNotBlank()) { "Grammar scopeName is missing: $grammarPath" }
                    GrammarRegistry.getInstance().loadGrammar(
                        DefaultGrammarDefinition.withLanguageConfiguration(
                            grammarSource, scopeName
                        )
                    )
                    successCount++
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to load grammar $file: ${e.message}")
                }
            }
        }
        Log.i(TAG, "Fallback grammar loading complete: $successCount grammar(s) loaded")
        return successCount
    }

    private fun readGrammarScopeName(fileName: String, grammarBytes: ByteArray): String {
        val source = String(grammarBytes, Charsets.UTF_8)
        if (fileName.endsWith(".json")) {
            return JSONObject(source).optString("scopeName")
        }
        return Regex(
            """<key>\s*scopeName\s*</key>\s*<string>\s*([^<]+?)\s*</string>""",
            RegexOption.IGNORE_CASE,
        ).find(source)?.groupValues?.get(1).orEmpty()
    }
}
