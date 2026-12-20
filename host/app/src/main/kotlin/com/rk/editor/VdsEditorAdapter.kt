package com.rk.editor

import android.content.Context
import android.graphics.Typeface
import android.util.AttributeSet
import com.rk.settings.Settings
import com.zfsn.visiodroidstudio.ui.editor.EditorLanguageManager
import io.github.rosemoe.sora.graphics.inlayHint.ColorInlayHintRenderer
import io.github.rosemoe.sora.graphics.inlayHint.TextInlayHintRenderer
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage
import io.github.rosemoe.sora.lsp.editor.LspLanguage
import io.github.rosemoe.sora.text.CharPosition
import io.github.rosemoe.sora.text.LineSeparator
import io.github.rosemoe.sora.text.TextRange
import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.widget.component.TextActionItem
import java.io.File
import org.ec4j.core.ResourceProperties
import org.ec4j.core.model.PropertyType

object FontCache {
    fun getTypeface(context: Context, path: String, isAsset: Boolean): Typeface? = runCatching {
        if (isAsset) Typeface.createFromAsset(context.assets, path) else Typeface.createFromFile(File(path))
    }.getOrNull()
}

/**
 * Xed-Editor 的 [CodeEditor] 子类适配层。
 *
 * LSP 层（`com.rk.lsp.*`）以 `com.rk.editor.Editor` 为编辑器类型，并依赖以下成员：
 *
 * - `registerTextAction` / `unregisterTextAction`：注册跳转定义、查找引用、重命名符号三个文本动作
 * - `getSelectedText` / `isUrlSelected`：文本动作的可见性判定
 * - `getTextMateLanguage`：从 [LspLanguage] 中解包被包装的 TextMate 语言
 * - `insertFinalNewline` / `trimTrailingWhitespace`：填充 LSP 的 `FormattingOptions`
 * - `configureLanguage`：应用 TextMate 语法（LSP 连接前后都会调用）
 * - `registerInlayHintRenderers`：启用 inlay hint 与颜色预览的绘制
 *
 * 上述成员的实现全部与 Xed-Editor `core/main/.../editor/Editor.kt` 保持一致，
 * 仅把语法/主题的落地方式接到 VDS 自己的 [EditorLanguageManager]。
 */
class Editor : CodeEditor {
    constructor(context: Context) : super(context)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs)

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr)

    /** 由 EditorConfig（`insert_final_newline`）驱动，供 LSP 格式化选项使用。 */
    var insertFinalNewline = Settings.insert_final_newline

    /** 由 EditorConfig（`trim_trailing_whitespace`）驱动，供 LSP 格式化选项使用。 */
    var trimTrailingWhitespace = Settings.trim_trailing_whitespace

    /**
     * 应用 `.editorconfig` 属性。
     *
     * 原封搬迁自上游 `Editor.applySettings(ResourceProperties)`：
     * `indent_style` / `indent_size` / `tab_width` 落到缩进与 TextMate 语言，
     * `insert_final_newline` / `trim_trailing_whitespace` 落到 [insertFinalNewline] /
     * [trimTrailingWhitespace]，后两者由 `LspActions.applyFormattingOptions()`
     * 填进 LSP 的 `FormattingOptions`。
     *
     * 与上游的差异：上游还会按 `end_of_line` 设置 `lineEnding`（其 `LineEnding` 枚举
     * 属于未移植的设置页体系），VDS 直接设置 sora 的 `lineSeparator`，效果等价。
     */
    fun applySettings(resourceProperties: ResourceProperties) {
        val indentStyle: PropertyType.IndentStyleValue? =
            resourceProperties.getValue(PropertyType.indent_style, null, false)
        val indentSize: Int? = resourceProperties.getValue(PropertyType.indent_size, null, false)
        val tabSize: Int? = resourceProperties.getValue(PropertyType.tab_width, null, false)

        indentStyle?.let {
            val useTabs = it == PropertyType.IndentStyleValue.tab
            getTextMateLanguage()?.useTab(useTabs)
        }

        val actualTabSize = indentSize ?: tabSize
        actualTabSize?.let {
            props.deleteMultiSpaces = it
            tabWidth = it
            getTextMateLanguage()?.tabSize = it
        }

        val endOfLine: PropertyType.EndOfLineValue? = resourceProperties.getValue(PropertyType.end_of_line, null, false)
        when (endOfLine) {
            PropertyType.EndOfLineValue.cr -> lineSeparator = LineSeparator.CR
            PropertyType.EndOfLineValue.lf -> lineSeparator = LineSeparator.LF
            PropertyType.EndOfLineValue.crlf -> lineSeparator = LineSeparator.CRLF
            else -> Unit
        }

        insertFinalNewline = resourceProperties.getValue(PropertyType.insert_final_newline, insertFinalNewline, false)
        trimTrailingWhitespace =
            resourceProperties.getValue(PropertyType.trim_trailing_whitespace, trimTrailingWhitespace, false)
    }

    suspend fun configureLanguage(scope: String) {
        EditorLanguageManager.applyLanguage(context, this, scope)
    }

    /**
     * 应用主题配色。
     *
     * 上游会依据 Material 配色与 Git 变更色 patch 出一份 TextMate 配色；
     * VDS 的编辑器配色由 [EditorLanguageManager] 按亮/暗主题切换 TextMate 主题，
     * 因此这里只转发暗色标志。参数保持与上游同名同序，调用点无需改动。
     */
    fun setThemeColors(
        isDarkMode: Boolean,
        selectionColors: Any? = null,
        colorScheme: Any? = null,
        gitColorScheme: Any? = null,
    ) {
        EditorLanguageManager.applyTheme(isDarkMode)
    }

    /** Gets the current [TextMateLanguage], unwrapping it from [LspLanguage] if necessary. */
    fun getTextMateLanguage(): TextMateLanguage? {
        val language = editorLanguage

        if (language is TextMateLanguage) {
            return language
        }

        if (language is LspLanguage) {
            return language.wrapperLanguage as? TextMateLanguage
        }

        return null
    }

    /**
     * 启用 inlay hint / 颜色预览渲染器。
     *
     * soraX 的 `LspEditorUIDelegate` 在 inlay hint 打开时也会自行注册渲染器，
     * 这里提前注册可保证无 LSP 连接时的 [DefaultColorProvider] 同样能绘制。
     */
    fun registerDefaultInlayHintRenderers() {
        registerInlayHintRenderers(
            TextInlayHintRenderer.DefaultInstance,
            ColorInlayHintRenderer.DefaultInstance,
        )
    }

    /**
     * Register an action button in the text action window.
     *
     * @param item The text action item instance to register.
     */
    fun registerTextAction(item: TextActionItem) {
        textActionWindow.registerTextAction(item)
    }

    /**
     * Unregister an action button in the text action window.
     *
     * @param item The text action item instance to unregister.
     */
    fun unregisterTextAction(item: TextActionItem) {
        textActionWindow.unregisterTextAction(item)
    }

    /**
     * Retrieves the currently selected text in the editor.
     *
     * @return The selected text or `null` if no text is currently selected.
     */
    fun getSelectedText(): String? {
        if (!isTextSelected) return null

        val selectionStart = cursorRange.startIndex
        val selectionEnd = cursorRange.endIndex
        return text.substring(selectionStart, selectionEnd)
    }

    companion object {
        private val uriRegex =
            Regex(
                "([a-z0-9+.-]+):(?:\\/\\/(?:((?:[a-z0-9-._~!\$&'()*+,;=:]|%[0-9A-F]{2})*)@)?((?:[a-z0-9-._~!\$&'()*+,;=]|%[0-9A-F]{2})*)(?::(\\d*))?(\\/(?:[a-z0-9-._~!\$&'()*+,;=:@/]|%[0-9A-F]{2})*)?|(\\/?(?:[a-z0-9-._~!\$&'()*+,;=:@]|%[0-9A-F]{2})+(?:[a-z0-9-._~!\$&'()*+,;=:@/]|%[0-9A-F]{2})*)?)(?:\\?((?:[a-z0-9-._~!\$&'()*+,;=:/?@]|%[0-9A-F]{2})*))?(?:#((?:[a-z0-9-._~!\$&'()*+,;=:/?@]|%[0-9A-F]{2})*))?"
            )
        private val urlRegex =
            Regex(
                "(?i)https?:\\/\\/(www\\.)?[-a-zA-Z0-9@:%._\\+~#=]{1,256}\\.[a-zA-Z0-9()]{1,6}\\b([-a-zA-Z0-9@:%_\\+.~#?&/=]*)"
            )
    }

    /**
     * Overrides the default word range detection to prioritize identifying URIs at the given position before falling
     * back to standard word boundaries.
     */
    override fun getWordRange(line: Int, column: Int, useIcu: Boolean): TextRange? {
        val urls = uriRegex.findAll(text.getLine(line))
        val foundUrl = urls.find { column in it.range.first..it.range.last }
        if (foundUrl != null) {
            return TextRange(CharPosition(line, foundUrl.range.first), CharPosition(line, foundUrl.range.last + 1))
        }

        return super.getWordRange(line, column, useIcu)
    }

    /**
     * Returns whether a URL is selected in the editor.
     *
     * @return True if a valid URL is selected, false otherwise.
     */
    fun isUrlSelected(): Boolean {
        val text = getSelectedText() ?: return false
        return urlRegex.matches(text)
    }
}
