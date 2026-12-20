package com.zfsn.visiodroidstudio.terminal

import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.UUID

data class TerminalInstallResult(val committed: Boolean, val manifest: TerminalInstallationManifest)

class TerminalRootfsInstaller(
    private val paths: TerminalPaths,
    private val checkCancelled: () -> Unit = {},
    private val extractor: (File, File) -> Unit = { archive, staging -> SafeTarGzipExtractor().extract(archive, staging.toPath(), checkCancelled) },
    private val move: (Path, Path) -> Unit = ::atomicMove,
) {
    fun install(archive: File, source: TerminalRootfsSource): TerminalInstallResult = withInstallLock {
        recoverLocked()
        installLocked(archive, source)
    }

    fun recoverIfNeeded(checkCancelled: () -> Unit = {}) = withInstallLock {
        checkCancelled()
        recoverLocked()
    }

    fun clearStaging() { if (paths.rootfsStaging.exists()) deleteTree(paths.rootfsStaging) }

    private fun <T> withInstallLock(block: () -> T): T = TerminalEnvironmentLock(paths).withLock(block)

    private fun installLocked(archive: File, source: TerminalRootfsSource): TerminalInstallResult {
        checkCancelled()
        if (!archive.isFile || Files.isSymbolicLink(archive.toPath()) || sha256(archive) != source.sha256) throw RootfsHashMismatchException()
        if (paths.rootfs.exists()) requireSafeDirectory(paths.rootfs, "Existing RootFS")
        ensureHome()
        if (!paths.rootfsStaging.mkdir()) throw IllegalStateException("Unable to create RootFS staging directory")
        try {
            extractor(archive, paths.rootfsStaging)
            checkCancelled()
            val bash = validateStaging(paths.rootfsStaging)
            val manifest = TerminalInstallationManifest("1", source.sha256, source.version, sha256(bash))
            writeAtomic(File(paths.rootfsStaging, TerminalHealthCheck.INTERNAL_MANIFEST), manifest.encode())
            checkCancelled()
            writeJournal("prepared", markerBackup())
            checkCancelled()
            if (paths.rootfs.exists()) move(paths.rootfs.toPath(), paths.rootfsRollback.toPath())
            writeJournal("old_moved", markerBackup())
            checkCancelled()
            move(paths.rootfsStaging.toPath(), paths.rootfs.toPath())
            writeJournal("new_published", markerBackup())
            checkCancelled()
            writeAtomic(paths.installedMarker, manifest.encode())
            writeJournal("marker_published", "")
            runCatching { cleanupTransaction() }.onFailure { System.err.println("RootFS committed cleanup warning: ${it.message}") }
            return TerminalInstallResult(committed = true, manifest = manifest)
        } catch (failure: Throwable) {
            runCatching { recoverLocked() }.onFailure(failure::addSuppressed)
            throw failure
        }
    }

    private fun recoverLocked() {
        val journal = readJournal() ?: run { clearOrphanStaging(); return }
        val phase = journal["phase"].orEmpty()
        val oldMarker = journal["oldMarker"].orEmpty()
        when (phase) {
            "marker_published" -> if (isPublishedRootfsHealthy(paths.rootfs, paths.installedMarker)) { cleanupTransaction(); return }
            "new_published" -> Unit
            "prepared", "old_moved" -> Unit
        }
        if (paths.rootfsRollback.exists()) {
            if (paths.rootfs.exists()) deleteTree(paths.rootfs)
            move(paths.rootfsRollback.toPath(), paths.rootfs.toPath())
        }
        if (oldMarker.isBlank()) Files.deleteIfExists(paths.installedMarker.toPath()) else writeAtomic(paths.installedMarker, java.util.Base64.getDecoder().decode(oldMarker))
        if (paths.rootfsStaging.exists()) deleteTree(paths.rootfsStaging)
        Files.deleteIfExists(paths.rootfsInstallTransaction.toPath())
    }

    private fun validateStaging(staging: File): File {
        listOf("etc", "usr", "tmp", "var").forEach { requireResolvedDirectory(staging, File(staging, it), it) }
        listOf("bin", "sbin", "lib", "lib64").filter { File(staging, it).exists() }.forEach { requireResolvedDirectory(staging, File(staging, it), it) }
        val bash = File(staging, "bin/bash").canonicalFile
        val root = staging.canonicalFile.toPath()
        if (!bash.toPath().startsWith(root) || !bash.isFile || Files.isSymbolicLink(bash.toPath()) || !bash.setExecutable(true, false)) throw RootfsArchiveException("RootFS is missing executable /bin/bash")
        val osRelease = File(staging, "etc/os-release")
        if (!osRelease.isFile || Files.isSymbolicLink(osRelease.toPath())) throw RootfsArchiveException("RootFS is missing /etc/os-release")
        return bash
    }

    private fun requireResolvedDirectory(root: File, path: File, label: String) {
        val canonical = path.canonicalFile
        if (!canonical.toPath().startsWith(root.canonicalFile.toPath()) || !canonical.isDirectory) throw RootfsArchiveException("RootFS $label directory is unsafe")
    }

    private fun ensureHome() {
        requireSafeDirectory(paths.terminalRoot, "Terminal root")
        if (paths.home.exists()) requireSafeDirectory(paths.home, "Terminal home")
        else if (!paths.home.mkdir()) throw IllegalStateException("Unable to create terminal home")
    }

    private fun requireSafeDirectory(file: File, label: String) {
        if (!file.isDirectory || Files.isSymbolicLink(file.toPath()) || file.canonicalFile != file.absoluteFile) throw SecurityException("$label is unsafe")
    }

    private fun markerBackup(): String = if (paths.installedMarker.isFile) java.util.Base64.getEncoder().encodeToString(paths.installedMarker.readBytes()) else ""
    private fun writeJournal(phase: String, oldMarker: String) = writeAtomic(paths.rootfsInstallTransaction, "phase=$phase\noldMarker=$oldMarker\n".toByteArray())
    private fun readJournal(): Map<String, String>? = if (!paths.rootfsInstallTransaction.isFile) null else paths.rootfsInstallTransaction.readLines().associate { it.substringBefore('=') to it.substringAfter('=') }
    private fun isPublishedRootfsHealthy(rootfs: File, marker: File): Boolean = runCatching {
        val internal = File(rootfs, TerminalHealthCheck.INTERNAL_MANIFEST)
        if (!marker.isFile || marker.length() !in 1..4096 || !internal.isFile) return@runCatching false
        val bytes = marker.readBytes()
        if (!internal.readBytes().contentEquals(bytes)) return@runCatching false
        val fields = bytes.toString(Charsets.UTF_8).lineSequence().filter(String::isNotEmpty).associate { it.substringBefore('=') to it.substringAfter('=') }
        if (fields.keys != setOf("manifestVersion", "archiveSha256", "rootfsVersion", "bashSha256")) return@runCatching false
        val bash = File(rootfs, "bin/bash").canonicalFile
        bash.toPath().startsWith(rootfs.canonicalFile.toPath()) && bash.isFile && !Files.isSymbolicLink(bash.toPath()) && fields.getValue("bashSha256").equals(sha256(bash), true)
    }.getOrDefault(false)
    private fun cleanupTransaction() { if (paths.rootfsRollback.exists()) deleteTree(paths.rootfsRollback); if (paths.rootfsStaging.exists()) deleteTree(paths.rootfsStaging); Files.deleteIfExists(paths.rootfsInstallTransaction.toPath()) }
    private fun clearOrphanStaging() { if (paths.rootfsStaging.exists()) deleteTree(paths.rootfsStaging) }
    private fun deleteTree(target: File) { val root = paths.terminalRoot.toPath().toAbsolutePath().normalize(); val normalized = target.toPath().toAbsolutePath().normalize(); if (normalized.parent != root || target !in setOf(paths.rootfs, paths.rootfsStaging, paths.rootfsRollback)) throw SecurityException("Unsafe cleanup target"); if (Files.exists(normalized, LinkOption.NOFOLLOW_LINKS)) Files.walk(normalized).use { it.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) } }
    private fun writeAtomic(file: File, bytes: ByteArray) { val parent = requireNotNull(file.parentFile); parent.mkdirs(); val temp = File(parent, ".${file.name}.${UUID.randomUUID()}.tmp"); Files.write(temp.toPath(), bytes, StandardOpenOption.CREATE_NEW); FileChannelSync.force(temp); atomicMove(temp.toPath(), file.toPath()); FileChannelSync.forceDirectory(parent) }
    private fun sha256(file: File): String { val digest = MessageDigest.getInstance("SHA-256"); file.inputStream().buffered().use { input -> val buffer = ByteArray(DEFAULT_BUFFER_SIZE); while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) } }; return digest.digest().joinToString("") { "%02x".format(it) } }
    companion object { private fun atomicMove(from: Path, to: Path) = Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING) }
}

internal fun TerminalInstallationManifest.encode(): ByteArray = listOf("manifestVersion=$manifestVersion", "archiveSha256=$archiveSha256", "rootfsVersion=$rootfsVersion", "bashSha256=$bashSha256").joinToString("\n", postfix = "\n").toByteArray()
