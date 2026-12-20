package com.rk.commands.lsp

import com.rk.commands.EditorActionContext
import com.rk.commands.EditorCommand
import com.rk.icons.Icon
import com.rk.resources.drawables
import com.rk.resources.getString
import com.rk.resources.strings
import com.rk.tabs.editor.EditorTab
import com.rk.lsp.formatDocumentSuspend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class FormatDocumentCommand : EditorCommand() {
    override val id: String = "editor.format_document"

    override fun getLabel(): String = strings.format_document.getString()

    override fun action(context: EditorActionContext) {
        val tab = context.editorTab
        val connector = tab.lspConnector
        if (connector?.isConnected() == true && connector.isFormattingSupported()) {
            // LSP formatting is asynchronous and does not go through sora's local formatter.
            tab.scope.launch { formatDocumentSuspend(tab) }
        } else {
            tab.registerTask(EditorTab.FORMAT_DOCUMENT_TASK_ID)
            // formatCodeAsync touches the editor and must run on the UI thread.
            tab.scope.launch(Dispatchers.Main) { context.editor.formatCodeAsync() }
        }
    }

    override fun getIcon(): Icon = Icon.ResourceIcon(drawables.auto_fix)
}
