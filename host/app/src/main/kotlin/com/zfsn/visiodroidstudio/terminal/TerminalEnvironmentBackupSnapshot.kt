package com.zfsn.visiodroidstudio.terminal

import java.io.Closeable
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

data class TerminalEnvironmentBackupSnapshotResult(
    val root: File,
    val entries: List<TerminalArchiveEntryMetadata>,
) : Closeable {
    override fun close() { if (root.exists()) safeDeleteTree(root, root.parentFile) }
}

class TerminalEnvironmentBackupSnapshot(private val paths: TerminalPaths, private val checkCancelled: () -> Unit = {}) {
    fun create(settings: String, includeFonts: Boolean): TerminalEnvironmentBackupSnapshotResult {
        if (paths.backupStaging.exists()) safeDeleteTree(paths.backupStaging, paths.terminalRoot)
        if (!paths.backupStaging.mkdir()) throw TerminalEnvironmentArchiveException("Unable to create backup staging")
        val entries = mutableListOf<TerminalArchiveEntryMetadata>()
        try {
            copyComponent(paths.rootfs, "rootfs", entries)
            copyComponent(paths.home, "home", entries)
            if (includeFonts) copyComponent(paths.fonts, "fonts", entries)
            copyComponent(paths.installedMarker, "installed.manifest", entries)
            val settingsFile = paths.backupStaging.resolve("settings.json")
            settingsFile.writeText(settings)
            entries += TerminalArchiveEntryMetadata("settings.json", sha256(settingsFile), "file", 384, settingsFile.length())
            return TerminalEnvironmentBackupSnapshotResult(paths.backupStaging, entries.sortedBy { it.path })
        } catch (failure: Throwable) {
            runCatching { safeDeleteTree(paths.backupStaging, paths.terminalRoot) }
            throw failure
        }
    }

    private fun copyComponent(source: File, archivePath: String, entries: MutableList<TerminalArchiveEntryMetadata>) {
        if (!Files.exists(source.toPath(), LinkOption.NOFOLLOW_LINKS)) return
        if (Files.isSymbolicLink(source.toPath())) throw TerminalEnvironmentArchiveException("Top-level backup source is unsafe")
        val destination = paths.backupStaging.resolve(archivePath)
        if (source.isFile) {
            destination.parentFile.mkdirs(); Files.copy(source.toPath(), destination.toPath(), StandardCopyOption.COPY_ATTRIBUTES)
            entries += metadata(destination.toPath(), archivePath)
            return
        }
        Files.walk(source.toPath()).use { stream -> stream.forEach { path ->
            checkCancelled()
            val relative = source.toPath().relativize(path).toString().replace(File.separatorChar, '/')
            val name = if (relative.isEmpty()) archivePath else "$archivePath/$relative"
            val target = destination.toPath().resolve(relative).normalize()
            when {
                Files.isSymbolicLink(path) -> {
                    val guestTarget = validateGuestSymlinkTarget(name, Files.readSymbolicLink(path).toString())
                    createSnapshotParents(target.parent)
                    Files.createSymbolicLink(target, Path.of(guestTarget))
                }
                Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) -> createSnapshotParents(target)
                Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) -> {
                    createSnapshotParents(target.parent)
                    Files.copy(path, target, StandardCopyOption.COPY_ATTRIBUTES)
                }
                else -> throw TerminalEnvironmentArchiveException("Unsupported backup source type: $name")
            }
            entries += metadata(target, name)
        } }
    }

    private fun createSnapshotParents(target: Path) {
        var current = paths.backupStaging.toPath()
        current.relativize(target).forEach { part -> current = current.resolve(part); if (!Files.exists(current, LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(current) }
    }

    private fun metadata(path: Path, name: String): TerminalArchiveEntryMetadata {
        val type = when {
            Files.isSymbolicLink(path) -> "symlink"
            Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) -> "directory"
            Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) -> "file"
            else -> throw TerminalEnvironmentArchiveException("Unsupported snapshot type")
        }
        val linkTarget = if (type == "symlink") Files.readSymbolicLink(path).toString() else null
        val size = if (type == "file") Files.size(path) else 0L
        val hash = if (type == "file") sha256(path.toFile()) else sha256Bytes((linkTarget ?: type).toByteArray())
        return TerminalArchiveEntryMetadata(name, hash, type, mode(path), size, linkTarget)
    }
}

private fun sha256(file: File): String { val digest = MessageDigest.getInstance("SHA-256"); file.inputStream().use { input -> val buffer = ByteArray(DEFAULT_BUFFER_SIZE); while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) } }; return digest.digest().joinToString("") { "%02x".format(it) } }
private fun sha256Bytes(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
private fun mode(path: Path): Int = (if (Files.isReadable(path)) 292 else 0) or (if (Files.isWritable(path)) 146 else 0) or (if (Files.isExecutable(path)) 73 else 0)
