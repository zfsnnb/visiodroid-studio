package com.rk.editor

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.InputStreamReader
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** TextMate assets 路径常量。与上游 `core/main/.../editor/TextMateConstants.kt` 同名同值。 */
const val TEXTMATE_PREFIX = "textmate/"
const val DARCULA_THEME = "darcula.json"
const val QUIETLIGHT_THEME = "quietlight.json"
const val LANGUAGES_FILE = "languages.json"
const val KEYWORDS_FILE = "keywords.json"

/**
 * TextMate 关键字补全表。
 *
 * 原封搬迁自 Xed-Editor `core/main/.../editor/KeywordManager.kt`。
 * 从 `assets/textmate/keywords.json` 加载各 scope 的关键字列表，
 * 由 [com.rk.editor.Editor.configureLanguage] 注入
 * `TextMateLanguage.setCompleterKeywords()`，提供**无 LSP 连接时**的关键字补全。
 *
 * 当前 keywords.json 覆盖 13 个 scope（asm / java / html / kotlin / python 等）。
 */
object KeywordManager {
    private val keywordRegistryInitialized = CompletableDeferred<Unit>()
    private lateinit var keywords: Map<String, List<String>>

    suspend fun initKeywordRegistry(context: Context) {
        if (keywordRegistryInitialized.isCompleted) return

        withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open(TEXTMATE_PREFIX + KEYWORDS_FILE).use {
                    val gson = Gson()
                    val typeToken = object : TypeToken<Map<String, List<String>>>() {}
                    keywords = gson.fromJson(InputStreamReader(it), typeToken)
                }
            }.onFailure {
                // 资源缺失时退化为空表，不阻塞编辑器初始化
                keywords = emptyMap()
            }

            if (!keywordRegistryInitialized.isCompleted) {
                keywordRegistryInitialized.complete(Unit)
            }
        }
    }

    suspend fun getKeywords(textmateScope: String): List<String>? {
        keywordRegistryInitialized.await()
        return keywords[textmateScope]
    }

    /** 是否已完成加载。供不便挂起的调用点做非阻塞判断。 */
    fun isReady(): Boolean = keywordRegistryInitialized.isCompleted
}
