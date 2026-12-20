package com.zfsn.visiodroidstudio.terminal

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.security.MessageDigest
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream

data class TerminalArchiveLimits(val maxEntries: Int, val maxTotalBytes: Long, val maxContainerBytes: Long) {
    init { require(maxEntries > 0 && maxTotalBytes > 0 && maxContainerBytes > 0) }
    companion object { val DEFAULT = TerminalArchiveLimits(500_000, 16L * 1024 * 1024 * 1024, 20L * 1024 * 1024 * 1024) }
}

@Serializable
data class TerminalArchiveEntryMetadata(
    val path: String,
    val sha256: String,
    val type: String,
    val mode: Int,
    val size: Long,
    val linkTarget: String? = null,
)

@Serializable
data class TerminalArchiveMetadata(
    val formatVersion: Int,
    val createdAt: String,
    val rootfsVersion: String,
    val archiveSha: String,
    val entryCount: Int,
    val totalBytes: Long,
    val entries: List<TerminalArchiveEntryMetadata>,
    val sessionNames: List<String> = emptyList(),
)

class TerminalEnvironmentArchiveException(message: String, cause: Throwable? = null) : Exception(message, cause)

class TerminalEnvironmentArchive(
    private val paths: TerminalPaths,
    private val limits: TerminalArchiveLimits = TerminalArchiveLimits.DEFAULT,
    private val checkCancelled: () -> Unit = {},
) {
    fun write(output: OutputStream, settings: String, includeFonts: Boolean = true, preserveSessionNames: Boolean = true): TerminalArchiveMetadata {
        val sources = buildList {
            add("rootfs" to paths.rootfs)
            add("home" to paths.home)
            if (includeFonts) add("fonts" to paths.fonts)
            add("installed.manifest" to paths.installedMarker)
        }
        val entries = mutableListOf<TerminalArchiveEntryMetadata>()
        sources.forEach { (name, source) -> if (Files.exists(source.toPath(), LinkOption.NOFOLLOW_LINKS)) scan(source, name, entries) }
        return writeEntries(output, settings.toByteArray(), entries, paths.terminalRoot, preserveSessionNames)
    }

    fun writeSnapshot(output: OutputStream, snapshot: TerminalEnvironmentBackupSnapshotResult, preserveSessionNames: Boolean = true): TerminalArchiveMetadata =
        writeEntries(output, snapshot.root.resolve("settings.json").readBytes(), snapshot.entries, snapshot.root, preserveSessionNames)

    private fun writeEntries(output: OutputStream, settingsBytes: ByteArray, suppliedEntries: List<TerminalArchiveEntryMetadata>, sourceRoot: File, preserveSessionNames: Boolean): TerminalArchiveMetadata {
        val entries = suppliedEntries.toMutableList()
        if (entries.none { it.path == "settings.json" }) {
        entries += TerminalArchiveEntryMetadata("settings.json", sha256(settingsBytes), "file", 384, settingsBytes.size.toLong())
        }
        enforceLimits(entries)
        val rootfsVersion = readRootfsVersion(sourceRoot.resolve("installed.manifest"))
        val archiveSha = sha256(entries.sortedBy { it.path }.joinToString("\n") { "${it.path}\u0000${it.sha256}\u0000${it.type}\u0000${it.mode}\u0000${it.size}\u0000${it.linkTarget.orEmpty()}" }.toByteArray())
        val metadata = TerminalArchiveMetadata(
            FORMAT_VERSION, Instant.now().toString(), rootfsVersion, archiveSha,
            entries.size, entries.sumOf { it.size }, entries.sortedBy { it.path },
            if (preserveSessionNames) sessionNames() else emptyList(),
        )
        try {
            GzipCompressorOutputStream(output).use { gzip ->
                TarArchiveOutputStream(gzip).use { tar ->
                    tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                    val metadataBytes = JSON.encodeToString(metadata).toByteArray()
                    writeBytes(tar, METADATA_PATH, metadataBytes, 384)
                    metadata.entries.forEach { item ->
                        checkCancelled()
                        if (item.path == "settings.json") writeBytes(tar, item.path, settingsBytes, item.mode)
                        else writeSource(tar, item, sourceRoot)
                    }
                    tar.finish()
                }
            }
        } catch (failure: Throwable) {
            if (failure is TerminalEnvironmentArchiveException) throw failure
            throw TerminalEnvironmentArchiveException("Unable to write terminal environment backup", failure)
        }
        return metadata
    }

    fun extract(input: InputStream, staging: File): TerminalArchiveMetadata {
        if (Files.exists(staging.toPath(), LinkOption.NOFOLLOW_LINKS)) safeDeleteTree(staging, paths.terminalRoot)
        if (!staging.mkdir()) throw TerminalEnvironmentArchiveException("Unable to create restore staging")
        try {
            val bounded = BoundedInputStream(input, limits.maxContainerBytes)
            GzipCompressorInputStream(bounded).use { gzip ->
                TarArchiveInputStream(gzip).use { tar ->
                    val first = tar.nextEntry ?: throw TerminalEnvironmentArchiveException("Backup metadata is missing")
                    if (first.name != METADATA_PATH || !first.isFile || first.size !in 1..MAX_METADATA_BYTES) throw TerminalEnvironmentArchiveException("Backup metadata is invalid")
                    val metadata = JSON.decodeFromString<TerminalArchiveMetadata>(tar.readNBytes(first.size.toInt()).toString(Charsets.UTF_8))
                    validateMetadata(metadata)
                    val expected = metadata.entries.associateBy { it.path }.toMutableMap()
                    val declaredSymlinks = metadata.entries.filter { it.type == "symlink" }.map { it.path }
                    val pendingSymlinks = mutableListOf<TerminalArchiveEntryMetadata>()
                    while (true) {
                        checkCancelled()
                        val entry = tar.nextEntry ?: break
                        val name = validateTerminalArchivePath(entry.name.removeSuffix("/"))
                        val declared = expected.remove(name) ?: throw TerminalEnvironmentArchiveException("Undeclared archive entry: $name")
                        if (declared.type != "symlink" && declaredSymlinks.any { name.startsWith("$it/") }) {
                            throw TerminalEnvironmentArchiveException("Entry parent is a symbolic link: $name")
                        }
                        if (declared.type == "symlink") {
                            if (entry.linkName != declared.linkTarget) throw TerminalEnvironmentArchiveException("Symlink mismatch: $name")
                            pendingSymlinks += declared
                        } else {
                            extractEntry(tar, entry, declared, staging)
                        }
                    }
                    if (expected.isNotEmpty()) throw TerminalEnvironmentArchiveException("Backup entries are missing")
                    pendingSymlinks.sortedBy { it.path.count { character -> character == '/' } }.forEach { declared ->
                        val entry = TarArchiveEntry(declared.path, TarArchiveEntry.LF_SYMLINK).apply { linkName = declared.linkTarget }
                        extractEntry(tar, entry, declared, staging)
                    }
                    verifyExtracted(metadata, staging)
                    return metadata
                }
            }
        } catch (failure: Throwable) {
            runCatching { safeDeleteTree(staging, paths.terminalRoot) }
            if (failure is TerminalEnvironmentArchiveException) throw failure
            throw TerminalEnvironmentArchiveException("Unable to read terminal environment backup", failure)
        }
    }

    private fun scan(source: File, archivePath: String, output: MutableList<TerminalArchiveEntryMetadata>) {
        val sourcePath = source.toPath()
        if (Files.isSymbolicLink(sourcePath)) throw TerminalEnvironmentArchiveException("Top-level backup source is a symbolic link: $archivePath")
        if (source.isDirectory) {
            Files.walk(sourcePath).use { stream -> stream.forEach { path ->
                checkCancelled()
                val relative = sourcePath.relativize(path).toString().replace(File.separatorChar, '/')
                val name = if (relative.isEmpty()) archivePath else "$archivePath/$relative"
                val type = when {
                    Files.isSymbolicLink(path) -> "symlink"
                    Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) -> "directory"
                    Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) -> "file"
                    else -> throw TerminalEnvironmentArchiveException("Unsupported source type: $name")
                }
                val target = if (type == "symlink") validateGuestSymlinkTarget(name, Files.readSymbolicLink(path).toString()) else null
                val size = if (type == "file") Files.size(path) else 0L
                val hash = if (type == "file") sha256(path.toFile()) else sha256((target ?: type).toByteArray())
                output += TerminalArchiveEntryMetadata(name, hash, type, mode(path), size, target)
            } }
        } else if (source.isFile) {
            output += TerminalArchiveEntryMetadata(archivePath, sha256(source), "file", mode(sourcePath), source.length())
        }
    }

    private fun writeSource(tar: TarArchiveOutputStream, item: TerminalArchiveEntryMetadata, sourceRoot: File) {
        val source = sourceRoot.resolve(item.path)
        val entry = when (item.type) {
            "directory" -> TarArchiveEntry(item.path, TarArchiveEntry.LF_DIR)
            "symlink" -> TarArchiveEntry(item.path, TarArchiveEntry.LF_SYMLINK).apply { linkName = item.linkTarget }
            "file" -> TarArchiveEntry(item.path)
            else -> throw TerminalEnvironmentArchiveException("Unsupported entry type")
        }.apply { mode = item.mode; size = item.size }
        tar.putArchiveEntry(entry)
        if (item.type == "file") source.inputStream().buffered().use { it.copyTo(tar) }
        tar.closeArchiveEntry()
    }

    private fun extractEntry(tar: TarArchiveInputStream, entry: TarArchiveEntry, declared: TerminalArchiveEntryMetadata, staging: File) {
        val destination = staging.toPath().resolve(declared.path).normalize()
        if (!destination.startsWith(staging.toPath())) throw TerminalEnvironmentArchiveException("Entry escapes staging")
        val actualType = when { entry.isDirectory -> "directory"; entry.isSymbolicLink -> "symlink"; entry.isFile -> "file"; else -> "unsupported" }
        if (actualType != declared.type || entry.size != declared.size) throw TerminalEnvironmentArchiveException("Entry type or size mismatch: ${declared.path}")
        createDirectoriesNoFollow(staging.toPath(), destination.parent ?: staging.toPath())
        when (actualType) {
            "directory" -> Files.createDirectories(destination)
            "symlink" -> {
                val target = validateGuestSymlinkTarget(declared.path, entry.linkName)
                if (target != declared.linkTarget || sha256(target.toByteArray()) != declared.sha256) throw TerminalEnvironmentArchiveException("Symlink mismatch: ${declared.path}")
                Files.createSymbolicLink(destination, Path.of(target))
            }
            "file" -> {
                val digest = MessageDigest.getInstance("SHA-256")
                Files.newOutputStream(destination).use { output -> copyExact(tar, output, declared.size, digest) }
                if (hex(digest.digest()) != declared.sha256) throw TerminalEnvironmentArchiveException("Entry hash mismatch: ${declared.path}")
                destination.toFile().setExecutable(declared.mode and 73 != 0, false)
            }
        }
    }

    private fun verifyExtracted(metadata: TerminalArchiveMetadata, staging: File) {
        val computed = sha256(metadata.entries.sortedBy { it.path }.joinToString("\n") { "${it.path}\u0000${it.sha256}\u0000${it.type}\u0000${it.mode}\u0000${it.size}\u0000${it.linkTarget.orEmpty()}" }.toByteArray())
        if (computed != metadata.archiveSha) throw TerminalEnvironmentArchiveException("Archive manifest hash mismatch")
        val marker = staging.resolve("installed.manifest")
        val internal = staging.resolve("rootfs/${TerminalHealthCheck.INTERNAL_MANIFEST}")
        if (!marker.isFile || !internal.isFile || !marker.readBytes().contentEquals(internal.readBytes())) throw TerminalEnvironmentArchiveException("Terminal manifests do not match")
        val fields = marker.readLines().filter(String::isNotBlank).associate { it.substringBefore('=') to it.substringAfter('=') }
        val bash = staging.resolve("rootfs/bin/bash")
        if (!bash.isFile || Files.isSymbolicLink(bash.toPath())) throw TerminalEnvironmentArchiveException("Restored bash is missing")
        val expectedBash = fields["bashSha256"] ?: throw TerminalEnvironmentArchiveException("Bash hash is missing")
        if (expectedBash != "0".repeat(64) && !expectedBash.equals(sha256(bash), true)) throw TerminalEnvironmentArchiveException("Restored bash hash mismatch")
    }

    private fun validateMetadata(metadata: TerminalArchiveMetadata) {
        if (metadata.formatVersion != FORMAT_VERSION || metadata.createdAt.isBlank() || metadata.archiveSha.length != 64) throw TerminalEnvironmentArchiveException("Unsupported backup metadata")
        if (metadata.entryCount != metadata.entries.size || metadata.totalBytes != metadata.entries.sumOf { it.size }) throw TerminalEnvironmentArchiveException("Backup totals do not match")
        enforceLimits(metadata.entries)
        if (metadata.entries.map { validateTerminalArchivePath(it.path) }.toSet().size != metadata.entries.size) throw TerminalEnvironmentArchiveException("Duplicate backup paths")
    }

    private fun enforceLimits(entries: List<TerminalArchiveEntryMetadata>) {
        if (entries.size > limits.maxEntries || entries.sumOf { it.size } > limits.maxTotalBytes) throw TerminalEnvironmentArchiveException("Terminal backup exceeds configured limits")
    }

    private fun sessionNames(): List<String> = paths.sessions.listFiles().orEmpty().filter { it.isFile && !Files.isSymbolicLink(it.toPath()) }.map { it.name }.sorted()

    companion object {
        const val FORMAT_VERSION = 1
        const val METADATA_PATH = "metadata.json"
        private const val MAX_METADATA_BYTES = 64L * 1024 * 1024
        private val JSON = Json { ignoreUnknownKeys = false; explicitNulls = false }
    }
}

private fun createDirectoriesNoFollow(root: Path, target: Path) {
    val normalizedRoot = root.toAbsolutePath().normalize()
    val normalizedTarget = target.toAbsolutePath().normalize()
    if (!normalizedTarget.startsWith(normalizedRoot)) throw TerminalEnvironmentArchiveException("Entry parent escapes staging")
    var current = normalizedRoot
    normalizedRoot.relativize(normalizedTarget).forEach { segment ->
        current = current.resolve(segment)
        if (Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.isSymbolicLink(current) || !Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) throw TerminalEnvironmentArchiveException("Entry parent is unsafe")
        } else Files.createDirectory(current)
    }
}

internal fun validateTerminalArchivePath(value: String): String {
    if (value.isBlank() || value.startsWith('/') || value.contains('\\') || value.contains('\u0000')) throw TerminalEnvironmentArchiveException("Invalid archive path")
    val normalized = Path.of(value).normalize().toString().replace(File.separatorChar, '/')
    if (normalized != value || value.split('/').any { it.isBlank() || it == "." || it == ".." }) throw TerminalEnvironmentArchiveException("Invalid archive path")
    val top = value.substringBefore('/')
    if (top !in setOf("rootfs", "home", "fonts", "installed.manifest", "settings.json")) throw TerminalEnvironmentArchiveException("Disallowed archive path")
    return value
}

internal fun validateGuestSymlinkTarget(linkPath: String, value: String): String {
    if (value.isBlank() || value.length > 4096 || value.contains('\u0000') || value.contains('\\')) throw TerminalEnvironmentArchiveException("Invalid guest symlink target")
    if (value.startsWith('/') && value.split('/').getOrNull(1) !in setOf("bin", "dev", "etc", "home", "lib", "opt", "root", "run", "sbin", "tmp", "usr", "var")) throw TerminalEnvironmentArchiveException("Invalid guest absolute symlink target")
    if (!value.startsWith('/')) {
        val component = linkPath.substringBefore('/')
        val parent = Path.of(linkPath).parent ?: Path.of(component)
        if (!parent.resolve(value).normalize().startsWith(Path.of(component))) throw TerminalEnvironmentArchiveException("Guest symlink escapes archive component")
    }
    return value
}

private fun readRootfsVersion(marker: File): String = marker.takeIf(File::isFile)?.readLines()?.firstOrNull { it.startsWith("rootfsVersion=") }?.substringAfter('=') ?: "unknown"
private fun mode(path: Path): Int = (if (Files.isReadable(path)) 292 else 0) or (if (Files.isWritable(path)) 146 else 0) or (if (Files.isExecutable(path)) 73 else 0)
private fun writeBytes(tar: TarArchiveOutputStream, name: String, bytes: ByteArray, mode: Int) { val entry = TarArchiveEntry(name).apply { size = bytes.size.toLong(); this.mode = mode }; tar.putArchiveEntry(entry); tar.write(bytes); tar.closeArchiveEntry() }
private fun copyExact(input: InputStream, output: OutputStream, expected: Long, digest: MessageDigest) { var remaining = expected; val buffer = ByteArray(DEFAULT_BUFFER_SIZE); while (remaining > 0) { val count = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt()); if (count < 0) throw TerminalEnvironmentArchiveException("Truncated archive entry"); output.write(buffer, 0, count); digest.update(buffer, 0, count); remaining -= count } }
private fun sha256(file: File): String = file.inputStream().buffered().use { input -> val digest = MessageDigest.getInstance("SHA-256"); val buffer = ByteArray(DEFAULT_BUFFER_SIZE); while (true) { val count = input.read(buffer); if (count < 0) break; digest.update(buffer, 0, count) }; hex(digest.digest()) }
private fun sha256(bytes: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(bytes))
private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

private class BoundedInputStream(private val delegate: InputStream, private val maximum: Long) : InputStream() {
    private var count = 0L
    override fun read(): Int { val value = delegate.read(); if (value >= 0) add(1); return value }
    override fun read(bytes: ByteArray, offset: Int, length: Int): Int { val read = delegate.read(bytes, offset, length); if (read > 0) add(read.toLong()); return read }
    private fun add(value: Long) { count += value; if (count > maximum) throw TerminalEnvironmentArchiveException("Backup container exceeds configured limit") }
}

internal fun safeDeleteTree(target: File, controlledRoot: File) {
    val root = controlledRoot.toPath().toAbsolutePath().normalize()
    val normalized = target.toPath().toAbsolutePath().normalize()
    if (normalized.parent != root || normalized == root) throw SecurityException("Unsafe terminal cleanup target")
    if (Files.exists(normalized, LinkOption.NOFOLLOW_LINKS)) Files.walk(normalized).use { paths -> paths.sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
}
