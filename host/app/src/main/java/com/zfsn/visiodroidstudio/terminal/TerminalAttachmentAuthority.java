package com.zfsn.visiodroidstudio.terminal;

/** Unforgeable-by-public-API capability for terminal runtime attachment. */
public final class TerminalAttachmentAuthority {
    private TerminalAttachmentAuthority() {
    }

    static TerminalAttachmentAuthority createForService() {
        return new TerminalAttachmentAuthority();
    }
}
