package com.zfsn.visiodroidstudio.terminal.termuxview;

import android.view.KeyEvent;
import android.view.MotionEvent;

/** Session-free callbacks accepted by the public terminal view bridge. */
public interface TerminalViewCallbacks {
    float onScale(float scale);
    void onSingleTapUp(MotionEvent event);
    boolean shouldBackButtonBeMappedToEscape();
    boolean shouldEnforceCharBasedInput();
    boolean shouldUseCtrlSpaceWorkaround();
    boolean shouldSupportClipboardKeybindings();
    boolean isTerminalViewSelected();
    void copyModeChanged(boolean copyMode);
    boolean onKeyDown(int keyCode, KeyEvent event);
    boolean onKeyUp(int keyCode, KeyEvent event);
    boolean onLongPress(MotionEvent event);
    boolean readControlKey();
    boolean readAltKey();
    boolean readShiftKey();
    boolean readFnKey();
    boolean onCodePoint(int codePoint, boolean controlDown);
    void onEmulatorSet();
    void logError(String tag, String message);
    void logWarn(String tag, String message);
    void logInfo(String tag, String message);
    void logDebug(String tag, String message);
    void logVerbose(String tag, String message);
    void logStackTraceWithMessage(String tag, String message, Exception exception);
    void logStackTrace(String tag, Exception exception);
}
