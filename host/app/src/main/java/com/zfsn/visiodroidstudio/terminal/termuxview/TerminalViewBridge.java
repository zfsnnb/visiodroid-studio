package com.zfsn.visiodroidstudio.terminal.termuxview;

import com.termux.terminal.TerminalSession;
import android.view.KeyEvent;
import android.view.MotionEvent;
import com.zfsn.visiodroidstudio.terminal.TerminalAttachmentAuthority;

/** Controlled integration boundary for the vendored terminal view. */
public final class TerminalViewBridge {
    private TerminalViewBridge() {
    }

    public static void attachSession(
        TerminalAttachmentAuthority authority,
        TerminalView view,
        TerminalSession session,
        TerminalViewCallbacks callbacks
    ) {
        requireAuthority(authority);
        view.setTerminalViewClient(new FixedTerminalViewClient(callbacks));
        view.attachSession(session);
    }

    public static void detachSession(TerminalAttachmentAuthority authority, TerminalView view) {
        requireAuthority(authority);
        view.attachSession(null);
        view.setTerminalViewClient(null);
    }

    private static void requireAuthority(TerminalAttachmentAuthority authority) {
        if (authority == null) {
            throw new SecurityException("Terminal attachment authority is required");
        }
    }

    private static final class FixedTerminalViewClient implements TerminalViewClient {
        private final TerminalViewCallbacks callbacks;

        private FixedTerminalViewClient(TerminalViewCallbacks callbacks) {
            if (callbacks == null) throw new NullPointerException("callbacks");
            this.callbacks = callbacks;
        }

        @Override public float onScale(float scale) { return callbacks.onScale(scale); }
        @Override public void onSingleTapUp(MotionEvent event) { callbacks.onSingleTapUp(event); }
        @Override public boolean shouldBackButtonBeMappedToEscape() { return callbacks.shouldBackButtonBeMappedToEscape(); }
        @Override public boolean shouldEnforceCharBasedInput() { return callbacks.shouldEnforceCharBasedInput(); }
        @Override public boolean shouldUseCtrlSpaceWorkaround() { return callbacks.shouldUseCtrlSpaceWorkaround(); }
        @Override public boolean shouldSupportClipboardKeybindings() { return callbacks.shouldSupportClipboardKeybindings(); }
        @Override public boolean isTerminalViewSelected() { return callbacks.isTerminalViewSelected(); }
        @Override public void copyModeChanged(boolean copyMode) { callbacks.copyModeChanged(copyMode); }
        @Override public boolean onKeyDown(int keyCode, KeyEvent event, TerminalSession session) { return callbacks.onKeyDown(keyCode, event); }
        @Override public boolean onKeyUp(int keyCode, KeyEvent event) { return callbacks.onKeyUp(keyCode, event); }
        @Override public boolean onLongPress(MotionEvent event) { return callbacks.onLongPress(event); }
        @Override public boolean readControlKey() { return callbacks.readControlKey(); }
        @Override public boolean readAltKey() { return callbacks.readAltKey(); }
        @Override public boolean readShiftKey() { return callbacks.readShiftKey(); }
        @Override public boolean readFnKey() { return callbacks.readFnKey(); }
        @Override public boolean onCodePoint(int codePoint, boolean controlDown, TerminalSession session) { return callbacks.onCodePoint(codePoint, controlDown); }
        @Override public void onEmulatorSet() { callbacks.onEmulatorSet(); }
        @Override public void logError(String tag, String message) { callbacks.logError(tag, message); }
        @Override public void logWarn(String tag, String message) { callbacks.logWarn(tag, message); }
        @Override public void logInfo(String tag, String message) { callbacks.logInfo(tag, message); }
        @Override public void logDebug(String tag, String message) { callbacks.logDebug(tag, message); }
        @Override public void logVerbose(String tag, String message) { callbacks.logVerbose(tag, message); }
        @Override public void logStackTraceWithMessage(String tag, String message, Exception exception) { callbacks.logStackTraceWithMessage(tag, message, exception); }
        @Override public void logStackTrace(String tag, Exception exception) { callbacks.logStackTrace(tag, exception); }
    }
}
