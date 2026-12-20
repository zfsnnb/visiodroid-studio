package com.zfsn.visiodroidstudio.ui.editor

import io.github.rosemoe.sora.widget.CodeEditor
import io.github.rosemoe.sora.event.ContentChangeEvent
import io.github.rosemoe.sora.text.Content

/**
 * 智能输入特性：参考 Xed-Editor IntelligentFeature 模式。
 * 监听编辑器内容变化，在输入特定字符时自动插入配对字符。
 *
 * 支持的自动配对：
 * - HTML/XML 标签：输入 < 时根据上下文自动闭合
 * - 括号配对：()、[]、{} 自动补全右半
 * - 引号配对：""、'' 自动补全右半
 * - Markdown 列表续行：行尾为 - 或 * 时换行自动续行
 */
object IntelligentInput {

    private val bracketPairs = mapOf(
        '(' to ')',
        '[' to ']',
        '{' to '}',
        '"' to '"',
        '\'' to '\''
    )

    private val htmlExtensions = setOf("html", "htm", "xml", "svg", "vue", "jsx", "tsx")

    /**
     * 处理内容变化事件，执行智能输入补全。
     * 在 ContentChangeEvent 订阅中调用。
     */
    fun handleContentChange(editor: CodeEditor, event: ContentChangeEvent, fileExtension: String) {
        if (event.action != ContentChangeEvent.ACTION_INSERT) return
        val changedText = event.changedText?.toString() ?: return
        if (changedText.isEmpty()) return

        val cursor = editor.cursor
        if (cursor == null || cursor.left != cursor.right) return

        when {
            changedText.length == 1 -> handleSingleChar(editor, changedText[0], cursor.leftLine, cursor.leftColumn, fileExtension)
            changedText == "\n" -> handleNewLine(editor, cursor.leftLine, cursor.leftColumn, fileExtension)
        }
    }

    private fun handleSingleChar(editor: CodeEditor, char: Char, line: Int, column: Int, fileExt: String) {
        // 括号/引号自动配对
        if (char in bracketPairs) {
            val closing = bracketPairs[char]!!
            val text = editor.text
            val lineContent = text.getLine(line)
            // 光标在行尾或下一个字符是空白/右括号时才自动配对
            val nextChar = if (column < lineContent.length) lineContent[column] else null
            val shouldPair = nextChar == null || nextChar.isWhitespace() || nextChar in setOf(')', ']', '}', '>', ';', ',')
            if (shouldPair) {
                editor.insertText(closing.toString(), 1)
                // 将光标移回中间
                editor.setSelection(line, column)
            }
        }

        // HTML 标签自动闭合：输入 > 时检查是否需要闭合标签
        if (char == '>' && fileExt in htmlExtensions) {
            val text = editor.text
            val lineContent = text.getLine(line)
            val beforeCursor = lineContent.substring(0, column)
            // 查找最近的未闭合 < 标签名
            val tagMatch = Regex("<([a-zA-Z][a-zA-Z0-9-]*)(?:\\s[^<>]*)?>$").find(beforeCursor)
            if (tagMatch != null) {
                val tagName = tagMatch.groupValues[1]
                // 自闭合标签不补全
                if (tagName.lowercase() in setOf("br", "hr", "img", "input", "meta", "link", "area", "base", "col", "embed", "source", "track", "wbr")) return
                // 检查是否已经有闭合标签
                val afterCursor = if (column < lineContent.length) lineContent.substring(column) else ""
                if (!afterCursor.startsWith("</$tagName>")) {
                    editor.insertText("</$tagName>", 1)
                    editor.setSelection(line, column)
                }
            }
        }
    }

    private fun handleNewLine(editor: CodeEditor, line: Int, column: Int, fileExt: String) {
        val text = editor.text
        if (line == 0) return
        val prevLineContent = text.getLine(line - 1).toString()

        // Markdown 列表续行
        val listMatch = Regex("^(\\s*)([-*+]\\s+)(.*)$").find(prevLineContent)
        if (listMatch != null) {
            val indent = listMatch.groupValues[1]
            val marker = listMatch.groupValues[2]
            // 如果上一行列表项内容为空，不续行（清除标记）
            val content = listMatch.groupValues[3].trim()
            if (content.isNotEmpty()) {
                editor.insertText(indent + marker, 1)
            }
            return
        }

        // 缩进续行：保持上一行的缩进
        val prevIndent = prevLineContent.takeWhile { it == ' ' || it == '\t' }
        if (prevIndent.isNotEmpty()) {
            editor.insertText(prevIndent, 1)
        }
    }
}
