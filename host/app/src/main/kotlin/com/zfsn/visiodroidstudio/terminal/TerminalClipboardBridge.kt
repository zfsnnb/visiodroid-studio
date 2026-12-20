package com.zfsn.visiodroidstudio.terminal

interface TerminalClipboardBackend {
    fun copy(text: String)
    fun paste(): String?
}

class TerminalClipboardBridge(
    private val backend: TerminalClipboardBackend,
) {
    fun copy(text: String) = backend.copy(text)

    fun paste(): String? = backend.paste()
}
