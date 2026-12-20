package com.zfsn.visiodroidstudio.terminal;

import android.content.Context;
import android.graphics.Typeface;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;

import com.termux.terminal.TerminalSession;
import com.termux.terminal.TerminalSessionClient;
import com.zfsn.visiodroidstudio.terminal.termuxview.TerminalView;
import com.zfsn.visiodroidstudio.terminal.termuxview.TerminalViewBridge;
import com.zfsn.visiodroidstudio.terminal.termuxview.TerminalViewCallbacks;

public final class TerminalSurfaceView extends FrameLayout {
    private final TerminalView terminalView;
    private TerminalSession attachedSession;
    private TerminalSessionClient defaultSessionClient;
    private TerminalAttachmentAuthority attachedAuthority;

    public TerminalSurfaceView(Context context) {
        super(context);
        setFocusable(true);
        setFocusableInTouchMode(true);
        terminalView = new TerminalView(context, null);
        terminalView.setTextSize(14);
        super.addView(terminalView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    public void requestTerminalFocus() {
        terminalView.requestFocus();
        terminalView.post(() -> {
            InputMethodManager inputMethodManager =
                (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            inputMethodManager.showSoftInput(terminalView, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    void attach(
        TerminalAttachmentAuthority authority,
        TerminalSession session,
        TerminalSessionClient sessionClient,
        TerminalViewCallbacks callbacks,
        TerminalSessionClient defaultClient
    ) {
        requireAuthority(authority);
        if (attachedSession != null) detach(authority);
        try {
            session.updateTerminalSessionClient(sessionClient);
            TerminalViewBridge.attachSession(authority, terminalView, session, callbacks);
            attachedSession = session;
            defaultSessionClient = defaultClient;
            attachedAuthority = authority;
        } catch (RuntimeException failure) {
            cleanup(authority, session, defaultClient, failure);
            throw failure;
        }
    }

    void detach(TerminalAttachmentAuthority authority) {
        requireAuthority(authority);
        if (attachedAuthority != null && attachedAuthority != authority) {
            throw new SecurityException("Terminal attachment authority does not own this surface");
        }
        TerminalSession session = attachedSession;
        TerminalSessionClient defaultClient = defaultSessionClient;
        attachedSession = null;
        defaultSessionClient = null;
        attachedAuthority = null;
        if (session == null) return;
        RuntimeException failure = cleanup(authority, session, defaultClient, null);
        if (failure != null) throw failure;
    }

    void refresh() {
        terminalView.onScreenUpdated();
    }

    void setTerminalTextSize(int textSize) {
        terminalView.setTextSize(textSize);
    }

    void applySettings(TerminalSettings settings, TerminalPaths paths) {
        terminalView.setTextSize(settings.getFontSizeSp());
        TerminalFont font = settings.getFont();
        Typeface typeface = Typeface.MONOSPACE;
        if (font instanceof TerminalFont.Imported) {
            java.io.File file = new java.io.File(paths.getFonts(), ((TerminalFont.Imported) font).getRelativePath());
            try {
                if (file.isFile() && !java.nio.file.Files.isSymbolicLink(file.toPath())) {
                    typeface = Typeface.createFromFile(file);
                }
            } catch (RuntimeException ignored) {
                typeface = Typeface.MONOSPACE;
            }
        }
        terminalView.setTypeface(typeface);
        terminalView.onScreenUpdated();
    }

    void setTerminalCursorState(boolean state) {
        terminalView.setTerminalCursorBlinkerState(state, true);
    }

    private RuntimeException cleanup(
        TerminalAttachmentAuthority authority,
        TerminalSession session,
        TerminalSessionClient defaultClient,
        RuntimeException primary
    ) {
        RuntimeException failure = primary;
        try {
            session.updateTerminalSessionClient(defaultClient);
        } catch (RuntimeException cleanupFailure) {
            failure = append(failure, cleanupFailure);
        }
        try {
            TerminalViewBridge.detachSession(authority, terminalView);
        } catch (RuntimeException cleanupFailure) {
            failure = append(failure, cleanupFailure);
        }
        return failure;
    }

    private static void requireAuthority(TerminalAttachmentAuthority authority) {
        if (authority == null) throw new SecurityException("Terminal attachment authority is required");
    }

    private static RuntimeException append(RuntimeException primary, RuntimeException additional) {
        if (primary == null) return additional;
        primary.addSuppressed(additional);
        return primary;
    }
}
