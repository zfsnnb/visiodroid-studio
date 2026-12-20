package com.zfsn.visiodroidstudio.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.zfsn.visiodroidstudio.terminal.termuxview.TerminalViewCallbacks

internal class TerminalViewSessionClient(
    private val clipboard: TerminalClipboardBridge,
    private val onScreenUpdated: () -> Unit,
    private val onCursorStateChanged: (Boolean) -> Unit,
    private val cursorStyle: Int,
) : TerminalSessionClient {
    override fun onTextChanged(changedSession: TerminalSession) = refresh()
    override fun onTitleChanged(changedSession: TerminalSession) = refresh()
    override fun onSessionFinished(finishedSession: TerminalSession) = refresh()

    override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
        clipboard.copy(text)
    }

    override fun onPasteTextFromClipboard(session: TerminalSession) {
        clipboard.paste()?.let { session.write(it) }
    }

    override fun onBell(session: TerminalSession) = Unit
    override fun onColorsChanged(session: TerminalSession) = refresh()
    override fun onTerminalCursorStateChange(state: Boolean) = onCursorStateChanged(state)
    override fun getTerminalCursorStyle(): Int? = cursorStyle
    override fun logError(tag: String, message: String) { Log.e(tag, message) }
    override fun logWarn(tag: String, message: String) { Log.w(tag, message) }
    override fun logInfo(tag: String, message: String) { Log.i(tag, message) }
    override fun logDebug(tag: String, message: String) { Log.d(tag, message) }
    override fun logVerbose(tag: String, message: String) { Log.v(tag, message) }
    override fun logStackTraceWithMessage(tag: String, message: String, exception: Exception) {
        Log.e(tag, message, exception)
    }

    override fun logStackTrace(tag: String, exception: Exception) {
        Log.e(tag, exception.message, exception)
    }

    private fun refresh() {
        onScreenUpdated()
    }
}

internal class AndroidTerminalClipboardBackend(context: Context) : TerminalClipboardBackend {
    private val context = context.applicationContext
    private val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    override fun copy(text: String) {
        clipboard.setPrimaryClip(ClipData.newPlainText("Terminal text", text))
    }

    override fun paste(): String? = clipboard.primaryClip
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(context)
        ?.toString()
}

internal class TerminalViewInputClient(
    private val setTextSize: (Int) -> Unit,
    private val isSelected: () -> Boolean,
    private val requestFocus: () -> Unit,
    private val onFontSizeChanged: (Int) -> Unit,
    private val clipboardKeybindings: Boolean,
    initialFontSize: Int,
) : TerminalViewCallbacks {
    private var fontSize = initialFontSize

    override fun onScale(scale: Float): Float {
        fontSize = (fontSize * scale).toInt().coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE)
        setTextSize(fontSize)
        onFontSizeChanged(fontSize)
        return 1f
    }

    override fun onSingleTapUp(e: MotionEvent) {
        requestFocus()
    }

    override fun shouldBackButtonBeMappedToEscape(): Boolean = false
    override fun shouldEnforceCharBasedInput(): Boolean = false
    override fun shouldUseCtrlSpaceWorkaround(): Boolean = false
    override fun shouldSupportClipboardKeybindings(): Boolean = clipboardKeybindings
    override fun isTerminalViewSelected(): Boolean = isSelected()
    override fun copyModeChanged(copyMode: Boolean) = Unit
    override fun onKeyDown(keyCode: Int, e: KeyEvent): Boolean = false
    override fun onKeyUp(keyCode: Int, e: KeyEvent): Boolean = false
    override fun onLongPress(event: MotionEvent): Boolean = false
    override fun readControlKey(): Boolean = false
    override fun readAltKey(): Boolean = false
    override fun readShiftKey(): Boolean = false
    override fun readFnKey(): Boolean = false
    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean): Boolean = false
    override fun onEmulatorSet() = Unit
    override fun logError(tag: String, message: String) { Log.e(tag, message) }
    override fun logWarn(tag: String, message: String) { Log.w(tag, message) }
    override fun logInfo(tag: String, message: String) { Log.i(tag, message) }
    override fun logDebug(tag: String, message: String) { Log.d(tag, message) }
    override fun logVerbose(tag: String, message: String) { Log.v(tag, message) }
    override fun logStackTraceWithMessage(tag: String, message: String, exception: Exception) {
        Log.e(tag, message, exception)
    }

    override fun logStackTrace(tag: String, exception: Exception) {
        Log.e(tag, exception.message, exception)
    }

    private companion object {
        const val MIN_FONT_SIZE = TerminalSettings.MIN_FONT_SIZE_SP
        const val MAX_FONT_SIZE = TerminalSettings.MAX_FONT_SIZE_SP
    }
}
