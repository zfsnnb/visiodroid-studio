package com.rk.search.utils

import android.content.Context
import android.graphics.Typeface
import android.text.Spannable
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import com.rk.activities.main.MainViewModel
import com.rk.file.FileObject
import com.rk.tabs.editor.EditorTab
import io.github.rosemoe.sora.langs.textmate.TextMateColorScheme
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry
import io.github.rosemoe.sora.lsp.editor.text.MarkdownCodeHighlighterRegistry
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.eclipse.lsp4j.Range

data class Snippet(val text: AnnotatedString, val highlight: Highlight)

data class Highlight(val startIndex: Int, val endIndex: Int)

/**
 * 把 [Spanned] 转换为 Compose 的 [AnnotatedString]。
 *
 * 原封搬迁自 Xed-Editor `core/main/.../utils/Utils.kt:225`。
 */
fun Spanned.toAnnotatedString(): AnnotatedString {
    val builder = AnnotatedString.Builder(this.toString())
    val spans = getSpans(0, length, Any::class.java)
    spans.forEach { span ->
        val start = getSpanStart(span)
        val end = getSpanEnd(span)
        val style =
            when (span) {
                is ForegroundColorSpan -> SpanStyle(color = Color(span.foregroundColor))
                is StyleSpan ->
                    when (span.style) {
                        Typeface.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
                        Typeface.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
                        Typeface.BOLD_ITALIC -> SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
                        else -> null
                    }
                is UnderlineSpan -> SpanStyle(textDecoration = TextDecoration.Underline)
                is StrikethroughSpan -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                else -> null
            }
        if (style != null) {
            builder.addStyle(style, start, end)
        }
    }
    return builder.toAnnotatedString()
}

/**
 * 为「跳转定义 / 查找引用」的多结果列表生成带高亮的代码片段。
 *
 * 原封搬迁自 Xed-Editor `core/main/.../search/utils/SnippetBuilder.kt`，
 * 仅把选区背景色来源换成 TextMate 配色的 `MATCHED_TEXT_BACKGROUND`
 * （上游会优先读 `ThemeManager.getSelectionColor()`，VDS 无该缓存）。
 */
class SnippetBuilder(private val context: Context) {

    suspend fun generateSnippet(text: String, highlight: Highlight, fileExt: String): Snippet {
        return withContext(Dispatchers.Default) {
            val trimmedTargetLine = text.trim()
            val leadingWhitespace = text.indexOf(trimmedTargetLine).coerceAtLeast(0)

            val lineLength = trimmedTargetLine.length
            val rangeStartTrimmed = (highlight.startIndex - leadingWhitespace).coerceIn(0, lineLength)
            val rangeEndTrimmed = (highlight.endIndex - leadingWhitespace).coerceIn(rangeStartTrimmed, lineLength)

            val highlightedSpanned =
                MarkdownCodeHighlighterRegistry.global.highlightAsync(
                    code = trimmedTargetLine,
                    language = fileExt,
                    codeTypeface = Typeface.MONOSPACE,
                )

            val highlightedAnnotated = (highlightedSpanned as? Spannable)?.toAnnotatedString() ?: highlightedSpanned

            val backgroundColor = runCatching {
                val colorScheme = TextMateColorScheme.create(ThemeRegistry.getInstance())
                Color(colorScheme.getColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND))
            }.getOrElse { Color(0x40808080) }

            Snippet(
                text =
                    buildAnnotatedString {
                        append(highlightedAnnotated)
                        addStyle(
                            style = SpanStyle(background = backgroundColor),
                            start = rangeStartTrimmed,
                            end = rangeEndTrimmed,
                        )
                    },
                highlight = Highlight(rangeStartTrimmed, rangeEndTrimmed),
            )
        }
    }

    suspend fun generateLspSnippet(viewModel: MainViewModel, targetFile: FileObject, range: Range): Snippet {
        return withContext(Dispatchers.IO) {
            val openedTab =
                viewModel.tabs.find { it is EditorTab && it.file?.getAbsolutePath() == targetFile.getAbsolutePath() }
                    as? EditorTab

            // Only read file if it's not already opened as a tab
            val lines =
                if (openedTab != null) {
                    openedTab.editorState.editor.get()?.text?.toString()?.lines() ?: emptyList()
                } else {
                    runCatching { targetFile.getInputStream().use { it.reader().readText() }.lines() }
                        .getOrElse { emptyList() }
                }

            val targetLine = lines.getOrNull(range.start.line) ?: ""

            val fileExt = targetFile.getExtension()
            return@withContext generateSnippet(
                text = targetLine,
                highlight = Highlight(range.start.character, range.end.character),
                fileExt = fileExt,
            )
        }
    }
}
