package com.zfsn.visiodroidstudio.terminal

import java.io.File

class TerminalPaths(filesDir: File) {
    init {
        require(filesDir.isAbsolute) { "filesDir must be absolute" }
    }

    val terminalRoot = File(filesDir, TERMINAL_DIRECTORY)
    val rootfs = File(terminalRoot, "rootfs")
    val home = File(terminalRoot, "home")
    val bin = File(terminalRoot, "bin")
    val downloads = File(terminalRoot, "downloads")
    val sessions = File(terminalRoot, "sessions")
    val fonts = File(terminalRoot, "fonts")
    val installedMarker = File(terminalRoot, "installed.manifest")
    val rootfsPart = File(downloads, "rootfs.tar.gz.part")
    val rootfsArchive = File(downloads, "rootfs.tar.gz")
    val rootfsDownloadMetadata = File(downloads, "rootfs.download.meta")
    val rootfsInstallLock = File(terminalRoot, "rootfs.install.lock")
    val environmentLock = rootfsInstallLock
    val rootfsInstallTransaction = File(terminalRoot, "install.transaction")
    val rootfsStaging = File(terminalRoot, "rootfs.staging")
    val rootfsRollback = File(terminalRoot, "rootfs.rollback")
    val importTemp = File(downloads, "environment.import.tmp")
    val restoreJournal = File(terminalRoot, "restore.transaction")
    val restoreStaging = File(terminalRoot, "restore.staging")
    val restoreRollback = File(terminalRoot, "restore.rollback")
    val backupStaging = File(terminalRoot, "backup.staging")
    val backupExportTemp = File(terminalRoot, "backup.export.tmp")
    val backupValidationStaging = File(terminalRoot, "backup.validation.staging")

    val allDirectories: List<File> = listOf(
        terminalRoot,
        rootfs,
        home,
        bin,
        downloads,
        sessions,
        fonts,
    )

    companion object {
        const val TERMINAL_DIRECTORY = "xed_terminal"
        const val SETTINGS_NAMESPACE = "xed_terminal_settings"
    }
}
