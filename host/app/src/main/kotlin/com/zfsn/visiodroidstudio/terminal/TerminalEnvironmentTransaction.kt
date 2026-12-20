package com.zfsn.visiodroidstudio.terminal

import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.Base64
import java.util.UUID

interface TerminalEnvironmentSettingsStore {
    fun read(): String
    fun write(serialized: String)
    fun reset()
}

data class TerminalRestoreJournal(
    val phase: String,
    val oldSettingsJson: String,
    val newSettingsJson: String,
    val oldExisted: Map<String, Boolean>,
) {
    fun writeAtomic(file: File) {
        val encoded = buildString {
            append("phase=").append(phase).append('\n')
            append("oldSettingsJson=").append(Base64.getEncoder().encodeToString(oldSettingsJson.toByteArray())).append('\n')
            append("newSettingsJson=").append(Base64.getEncoder().encodeToString(newSettingsJson.toByteArray())).append('\n')
            COMPONENTS.forEach { append("oldExisted.").append(it).append('=').append(oldExisted[it] == true).append('\n') }
        }.toByteArray()
        val parent = requireNotNull(file.parentFile).apply { mkdirs() }
        val temporary = File(parent, ".${file.name}.${UUID.randomUUID()}.tmp")
        FileChannel.open(temporary.toPath(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE).use { channel ->
            channel.write(java.nio.ByteBuffer.wrap(encoded)); channel.force(true)
        }
        atomicMoveFile(temporary, file)
        FileChannel.open(parent.toPath(), StandardOpenOption.READ).use { it.force(true) }
    }

    companion object {
        val COMPONENTS = listOf("rootfs", "home", "fonts", "installed.manifest")
        fun read(file: File): TerminalRestoreJournal {
            val values = file.readLines().associate { it.substringBefore('=') to it.substringAfter('=') }
            fun decoded(name: String) = Base64.getDecoder().decode(values.getValue(name)).toString(Charsets.UTF_8)
            return TerminalRestoreJournal(
                phase = values.getValue("phase"),
                oldSettingsJson = decoded("oldSettingsJson"),
                newSettingsJson = decoded("newSettingsJson"),
                oldExisted = COMPONENTS.associateWith { values["oldExisted.$it"].toBoolean() },
            )
        }
    }
}

class TerminalEnvironmentRestorer(
    private val paths: TerminalPaths,
    private val move: (File, File) -> Unit = ::atomicMoveFile,
    private val checkCancelled: () -> Unit = {},
    private val settingsStore: TerminalEnvironmentSettingsStore = NoOpSettingsStore,
    private val healthCheck: () -> Boolean = { paths.rootfs.isDirectory && paths.installedMarker.isFile },
    private val forceDirectory: (File) -> Unit = FileChannelSync::forceDirectory,
    private val writeJournal: (TerminalRestoreJournal) -> Unit = { it.writeAtomic(paths.restoreJournal) },
) {
    fun commit(
        staging: File = paths.restoreStaging,
        newSettingsJson: String = staging.resolve("settings.json").takeIf(File::isFile)?.readText().orEmpty(),
        beforeFinalize: () -> Unit = {},
    ) = TerminalEnvironmentLock(paths).withLock {
        require(staging == paths.restoreStaging && staging.isDirectory && !Files.isSymbolicLink(staging.toPath())) { "Restore staging is unsafe" }
        val oldExisted = TerminalRestoreJournal.COMPONENTS.associateWith { Files.exists(current(it).toPath(), LinkOption.NOFOLLOW_LINKS) }
        var journal = TerminalRestoreJournal("prepared", settingsStore.read(), newSettingsJson, oldExisted)
        if (paths.restoreRollback.exists()) safeDeleteTree(paths.restoreRollback, paths.terminalRoot)
        if (!paths.restoreRollback.mkdir()) error("Unable to create restore rollback")
        forceRestoreDirectories()
        writeJournal(journal)
        try {
            checkCancelled()
            TerminalRestoreJournal.COMPONENTS.forEach { name -> if (oldExisted.getValue(name)) move(current(name), paths.restoreRollback.resolve(name)) }
            forceRestoreDirectories()
            journal = journal.copy(phase = "old_moved").also(writeJournal)
            checkCancelled()
            TerminalRestoreJournal.COMPONENTS.forEach { name ->
                val next = staging.resolve(name)
                if (Files.exists(next.toPath(), LinkOption.NOFOLLOW_LINKS)) move(next, current(name))
            }
            forceRestoreDirectories()
            journal = journal.copy(phase = "files_published").also(writeJournal)
            settingsStore.write(newSettingsJson)
            journal = journal.copy(phase = "settings_published").also(writeJournal)
            beforeFinalize()
            if (!healthCheck()) error("Restored terminal environment is unhealthy")
            writeJournal(journal.copy(phase = "committed"))
            cleanupCommitted()
        } catch (failure: Throwable) {
            runCatching { rollbackLocked(journal) }.onFailure(failure::addSuppressed)
            throw failure
        }
    }

    fun reconcile() = TerminalEnvironmentLock(paths).withLock {
        if (!paths.restoreJournal.isFile) {
            if (paths.restoreStaging.exists()) safeDeleteTree(paths.restoreStaging, paths.terminalRoot)
            return@withLock
        }
        val journal = TerminalRestoreJournal.read(paths.restoreJournal)
        if (journal.phase == "committed" ||
            (journal.phase == "settings_published" && settingsStore.read() == journal.newSettingsJson && healthCheck())) {
            cleanupCommitted()
        } else rollbackLocked(journal)
    }

    private fun rollbackLocked(journal: TerminalRestoreJournal) {
        TerminalRestoreJournal.COMPONENTS.forEach { name ->
            val destination = current(name)
            val old = paths.restoreRollback.resolve(name)
            val oldWasMoved = Files.exists(old.toPath(), LinkOption.NOFOLLOW_LINKS)
            val newWasPublished = !Files.exists(paths.restoreStaging.resolve(name).toPath(), LinkOption.NOFOLLOW_LINKS) &&
                journal.phase != "prepared"
            if (oldWasMoved) {
                if (Files.exists(destination.toPath(), LinkOption.NOFOLLOW_LINKS)) safeDeleteDirectChild(destination)
                move(old, destination)
            } else if (journal.oldExisted[name] != true && newWasPublished && Files.exists(destination.toPath(), LinkOption.NOFOLLOW_LINKS)) {
                safeDeleteDirectChild(destination)
            }
        }
        forceRestoreDirectories()
        settingsStore.write(journal.oldSettingsJson)
        cleanupArtifacts()
    }

    private fun cleanupCommitted() = cleanupArtifacts()
    private fun cleanupArtifacts() {
        if (paths.restoreStaging.exists()) safeDeleteTree(paths.restoreStaging, paths.terminalRoot)
        if (paths.restoreRollback.exists()) safeDeleteTree(paths.restoreRollback, paths.terminalRoot)
        Files.deleteIfExists(paths.restoreJournal.toPath())
        forceDirectory(paths.terminalRoot)
    }

    private fun current(name: String): File = when (name) {
        "rootfs" -> paths.rootfs
        "home" -> paths.home
        "fonts" -> paths.fonts
        "installed.manifest" -> paths.installedMarker
        else -> error("Unknown restore component")
    }

    private fun safeDeleteDirectChild(file: File) {
        val root = paths.terminalRoot.toPath().toAbsolutePath().normalize()
        val target = file.toPath().toAbsolutePath().normalize()
        if (target.parent != root) throw SecurityException("Unsafe restore target")
        if (Files.isDirectory(target, LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(target)) safeDeleteTree(file, paths.terminalRoot)
        else Files.deleteIfExists(target)
    }

    private fun forceRestoreDirectories() {
        forceDirectory(paths.terminalRoot)
        forceDirectory(paths.restoreStaging)
        forceDirectory(paths.restoreRollback)
    }
}

class TerminalEnvironmentUninstaller(
    private val paths: TerminalPaths,
    private val settingsStore: TerminalEnvironmentSettingsStore = NoOpSettingsStore,
    private val restoreRootfsSourceDefault: () -> Unit = {},
) {
    fun uninstall(clearSessionRecords: Boolean) = TerminalEnvironmentLock(paths).withLock {
        val targets = buildList {
            addAll(listOf(
                paths.rootfs, paths.home, paths.fonts, paths.downloads, paths.bin, paths.installedMarker,
                paths.rootfsInstallTransaction, paths.rootfsStaging, paths.rootfsRollback,
                paths.restoreJournal, paths.restoreStaging, paths.restoreRollback,
                paths.backupStaging, paths.backupExportTemp, paths.backupValidationStaging,
            ))
            if (clearSessionRecords) add(paths.sessions)
        }
        targets.distinct().forEach { target ->
            if (Files.exists(target.toPath(), LinkOption.NOFOLLOW_LINKS)) {
                val normalized = target.toPath().toAbsolutePath().normalize()
                val root = paths.terminalRoot.toPath().toAbsolutePath().normalize()
                if (normalized.parent != root) throw SecurityException("Unsafe uninstall target")
                if (Files.isDirectory(normalized, LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(normalized)) safeDeleteTree(target, paths.terminalRoot)
                else Files.deleteIfExists(normalized)
            }
        }
        settingsStore.reset()
        restoreRootfsSourceDefault()
    }
}

private object NoOpSettingsStore : TerminalEnvironmentSettingsStore {
    override fun read() = ""
    override fun write(serialized: String) = Unit
    override fun reset() = Unit
}

private fun atomicMoveFile(from: File, to: File) {
    to.parentFile?.mkdirs()
    Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
}
