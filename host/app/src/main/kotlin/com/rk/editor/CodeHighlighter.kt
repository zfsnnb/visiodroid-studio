package com.rk.editor

import android.content.Context
import com.rk.file.FileTypeManager
import com.zfsn.visiodroidstudio.ui.editor.EditorLanguageManager
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import io.github.rosemoe.sora.lsp.editor.text.MarkdownCodeHighlighterRegistry
import io.github.rosemoe.sora.lsp.editor.text.withEditorHighlighter
import kotlinx.coroutines.runBlocking

/**
 * 为 LSP hover / 悬浮文档中的 Markdown 代码块提供 TextMate 高亮。
 *
 * 原封搬迁自 Xed-Editor `core/main/.../editor/CodeHighlighter.kt`，
 * 仅把语言与配色的创建方式接到 VDS 的 [EditorLanguageManager]。
 */
object CodeHighlighter {
    fun registerMarkdownCodeHighlighter(context: Context) {
        val appContext = context.applicationContext

        MarkdownCodeHighlighterRegistry.global.withEditorHighlighter { languageName ->
            val textmateScope =
                FileTypeManager.fromMarkdownName(languageName).textmateScope ?: return@withEditorHighlighter null

            runCatching {
                runBlocking { EditorLanguageManager.awaitInitialized(appContext) }
                val language = TextMateLanguage.create(textmateScope, GrammarRegistry.getInstance(), false)
                val colorScheme = TextMateColorScheme.create(ThemeRegistry.getInstance())
                language to colorScheme
            }.getOrNull()
        }
    }
}
