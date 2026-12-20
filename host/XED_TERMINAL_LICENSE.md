# Xed Terminal License Notice

This source package includes a terminal foundation migrated from Xed-Editor and
the Termux terminal libraries used by that feature.

## Xed-Editor terminal feature

- Upstream: Xed-Editor, https://github.com/Xed-Editor/Xed-Editor
- Migrated component: `features/terminal`
- Upstream version: Xed-Editor 3.4.4, source revision
  `03d549b2ed6ee3eb22c460b469e8ab84aac4b886`
- License: GNU General Public License version 3 only (GPL-3.0-only)
- Local modification date: 2026-08-02
- Local modification scope: integration into the VisioDroidStudio package,
  dependency wiring, terminal entry/navigation integration, and isolated
  terminal storage and settings under `filesDir/xed_terminal` and the
  `xed_terminal_settings` namespace
- Complete offline license text: `LICENSES/GPL-3.0-only.txt`

The corresponding modified source is delivered with this notice in the current
VisioDroidStudio source package.

### Adaptation notes for revision 03d549b2ed6ee3eb22c460b469e8ab84aac4b886

The VDS integration intentionally adapts Xed terminal behavior instead of
claiming a behavior-identical copy. The following matrix records the relevant
terminal migration decisions.

| Xed terminal capability | VDS adaptation | Status and rationale |
| --- | --- | --- |
| `SessionService` partial WakeLock and notification toggle | `TerminalSessionService` uses a user-controlled `TerminalSettings.keepCpuAwake`, a service-scoped immutable notification action, and idempotent release on environment quiesce, final-session close, and service destruction | Safely equivalent. The default remains off and no lock is acquired before the persisted user setting is loaded. |
| `XedCliServer` local socket for opening editor files from terminal commands | No local socket server is started by the VDS terminal service | Not applicable. VDS does not expose Xed's process-to-editor command channel; omitting it avoids an additional local command surface. |
| Global `pendingCommand` with executable, arguments, environment, and sandbox flag | `TrustedTerminalPendingCommand` is an internal, non-persisted request and can only append `/bin/bash --login -c` after the Ubuntu RootFS and authorized project bind set has been validated | Security-equivalent replacement. Ordinary persisted `pendingCommand` text cannot execute and cannot expand bind mounts. |
| Xed sandbox and direct host shell modes | VDS always launches the validated Ubuntu RootFS through PRoot with per-session host directories, a private `PROOT_TMP_DIR`, and an authorized direct-child project bind | Deliberate restriction. Direct `/system/bin/sh`, arbitrary host environment inheritance, and unrestricted paths are excluded. |
| Xed `PUBLIC_HOME`, `EXT_HOME`, external-files home, and editor-tab-derived working directory | VDS uses private `filesDir/xed_terminal/home`; project working directories are explicit authorized project mounts | Deliberate isolation. Broad external-home access is not migrated. |
| Xed terminal files, LSP launch scripts, `termux-x11` shim, `stat` and `vmstat` files | VDS initializes only the Ubuntu files and runtime data required by its RootFS contract | Not applicable to the VDS Ubuntu terminal runtime. |
| Session rename and current-session state held directly by the service | VDS persists session records through `TerminalSessionRepository`, publishes runtime generation/state flows, and reattaches the surface after restart | Safely equivalent with crash-resilient persistence and explicit UI ownership. |
| Xed terminal environment lifetime managed as app-private files | VDS adds transactional RootFS install/rollback and SAF-selected environment export/import; SAF grants identify the user-selected archive document, while the live home remains app-private | Extended VDS adaptation. SAF is used for explicit backup and restore, not as a live terminal home or unrestricted filesystem mount. |

These adaptations retain the upstream GPL notice and identify behavior that is
restricted, replaced, or omitted for the VDS security and storage model.

## PRoot native core and bundled extensions

- Immediate source: Xed-Editor `features/terminal/proot/src/main/cpp`
- Xed-Editor source revision: `03d549b2ed6ee3eb22c460b469e8ab84aac4b886`
- Original project: PRoot, https://proot-me.github.io/
- Migrated scope: complete C/ASM snapshot including loader, talloc, ptrace,
  tracee, syscall, path, execve, CLI and extensions
- PRoot source license: GNU General Public License version 2 or any later
  version (GPL-2.0-or-later)
- Complete offline license text: `LICENSES/GPL-2.0-or-later.txt`
- The three compiled allocation/compatibility files `talloc.c`, `replace.c` and
  `closefrom.c` use GNU Lesser General Public License version 3 or any later
  version (LGPL-3.0-or-later), with individual copyright notices retained
- Vendored `talloc/system/python.h` carries GPL-3.0-or-later terms and is not compiled by the PRoot CMake target
- Complete offline license text: `LICENSES/LGPL-3.0-or-later.txt`
- Local integration changes: CMake parent integration, portable CMake-based
  loader symbol extraction, arm64-only loader policy and linker hardening

The future Task 8.3 installer writes `archiveSha256` from its fixed trusted
RootFS configuration. Task 8.2 validates marker structure, mirrored manifest
content and the installed Bash binding. These checks detect launch-time changes
inside the app process boundary; they do not claim protection from coordinated
same-UID replacement of every bound file and marker.

PRoot already contains the `extension/link2symlink` implementation used by the
`--link2symlink` command option. Xed-Editor's separate
`features/terminal/link2symlink` library is an `LD_PRELOAD` compatibility shim
that converts host `link` and `linkat` calls to symbolic links. The restricted
Ubuntu launch path uses PRoot's built-in extension, so the independent shim is
documented as an upstream alternative and is not built or loaded.

## Termux terminal-view and terminal-emulator

- Upstream: Termux application, https://github.com/termux/termux-app
- Upstream version: v0.118.3
- Migrated components: `terminal-view` and `terminal-emulator`
- Upstream attribution: Termux v0.118.3 states that these libraries use code
  from Terminal Emulator for Android, originally named Android Terminal
  Emulator, https://github.com/jackpal/Android-Terminal-Emulator
- Copyright attribution retained from the Terminal Emulator for Android
  upstream NOTICE: Copyright (c) 2005-2008, The Android Open Source Project
- Subsequent changes remain attributed to their respective Termux
  contributors through the Termux repository history and source package
- License for the migrated Android Terminal Emulator code: Apache License 2.0
- Local modification date: 2026-08-02
- Local modification scope: dependency integration with the migrated Xed
  terminal feature; the Termux library source itself is consumed at v0.118.3
- Complete offline license text: `LICENSES/Apache-2.0.txt`

### terminal-view v0.118.3 vendored source

The eight Java files under
`app/src/main/java/com/zfsn/visiodroidstudio/terminal/termuxview/` and its
subpackages are vendored from Xed-Editor's `terminal-view/src/main` snapshot of
Termux terminal-view v0.118.3. Files without an individual copyright header are
covered by this notice and the Apache License 2.0 text referenced above.

Local modifications comprise package relocation, resource prefixing, the
TerminalSession field made private, removal of the public session getter,
package-private view attachment methods, and the final `TerminalViewBridge`
integration boundary. The Xed-only auto-scroll extension was removed to retain
compatibility with the unmodified terminal-emulator v0.118.3 dependency. The
runtime attachment bridge is additionally guarded by a non-publicly-creatable
`TerminalAttachmentAuthority` capability, allowing standard ViewGroup traversal
without granting callers permission to rebind a terminal runtime. The
corresponding modified source and resources are delivered with this notice.
Upstream attribution and license terms remain in effect.
