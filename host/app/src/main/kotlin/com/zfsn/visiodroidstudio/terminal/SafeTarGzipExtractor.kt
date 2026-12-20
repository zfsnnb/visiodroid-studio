package com.zfsn.visiodroidstudio.terminal

import java.io.File
import java.io.FileInputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.concurrent.CancellationException
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream

data class RootfsExtractionLimits(
    val maxEntries: Int = 200_000,
    val maxTotalBytes: Long = 2L * 1024 * 1024 * 1024,
    val maxFileBytes: Long = 256L * 1024 * 1024,
    val maxPathLength: Int = 1024,
)

class RootfsArchiveException(message: String) : Exception(message)
class RootfsOperationCancelledException : CancellationException("RootFS operation cancelled")

class SafeTarGzipExtractor(private val limits: RootfsExtractionLimits = RootfsExtractionLimits()) {
    fun extract(archive: File, destination: Path, checkCancelled: () -> Unit = {}) {
        requireDestination(destination)
        val symlinks = mutableListOf<PendingLink>()
        val hardlinks = mutableListOf<PendingLink>()
        var entries = 0
        var totalBytes = 0L
        TarArchiveInputStream(GzipCompressorInputStream(FileInputStream(archive))).use { tar ->
            while (true) {
                checkCancelled()
                val entry = tar.nextEntry as? TarArchiveEntry ?: break
                entries++
                if (entries > limits.maxEntries) fail("RootFS archive contains too many entries")
                val relative = safeRelative(entry.name)
                if (entry.isSparse || entry.realSize != entry.size) fail("Sparse RootFS entries are forbidden")
                when {
                    entry.isSymbolicLink -> symlinks += PendingLink(relative, entry.linkName)
                    entry.isLink -> hardlinks += PendingLink(relative, entry.linkName)
                    entry.isDirectory -> ensureDirectories(destination, relative)
                    entry.isFile -> {
                        if (entry.size < 0 || entry.size > limits.maxFileBytes) fail("RootFS file exceeds the size limit")
                        totalBytes = checkedTotal(totalBytes, entry.size)
                        writeFile(tar, destination, relative, entry, checkCancelled)
                    }
                    else -> fail("Unsupported RootFS archive entry")
                }
            }
        }
        hardlinks.forEach { link ->
            checkCancelled()
            val targetRelative = safeRelative(link.target)
            val target = destination.resolve(targetRelative)
            if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(target)) fail("RootFS hard link target is unsafe")
            totalBytes = checkedTotal(totalBytes, Files.size(target))
            val output = prepareLinkDestination(destination, link.path)
            try {
                Files.createLink(output, target)
            } catch (_: UnsupportedOperationException) {
                Files.copy(target, output, StandardCopyOption.COPY_ATTRIBUTES)
            } catch (_: java.nio.file.FileSystemException) {
                Files.copy(target, output, StandardCopyOption.COPY_ATTRIBUTES)
            }
        }
        symlinks.forEach { link ->
            checkCancelled()
            val output = prepareLinkDestination(destination, link.path)
            if (link.target.indexOf('\u0000') >= 0 || link.target.indexOf('\\') >= 0 || link.target.length > limits.maxPathLength) fail("RootFS symlink target is invalid")
            Files.createSymbolicLink(output, Path.of(link.target))
        }
        checkCancelled()
    }

    private fun checkedTotal(current: Long, added: Long): Long = (current + added).also {
        if (it < current || it > limits.maxTotalBytes) fail("Expanded RootFS exceeds the size limit")
    }

    private fun writeFile(tar: TarArchiveInputStream, root: Path, relative: Path, entry: TarArchiveEntry, checkCancelled: () -> Unit) {
        relative.parent?.let { ensureDirectories(root, it) }
        val output = root.resolve(relative)
        if (Files.exists(output, LinkOption.NOFOLLOW_LINKS)) fail("Duplicate RootFS archive path")
        Files.newOutputStream(output, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS).use { stream ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var remaining = entry.size
            while (remaining > 0) {
                checkCancelled()
                val count = tar.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                if (count <= 0) fail("Truncated RootFS archive entry")
                stream.write(buffer, 0, count)
                remaining -= count
            }
        }
        val mode = entry.mode and 0x1ff
        output.toFile().setReadable(mode and 0b100_100_100 != 0, false)
        output.toFile().setWritable(mode and 0b010_010_010 != 0, true)
        output.toFile().setExecutable(mode and 0b001_001_001 != 0, false)
        if (relative.toString().replace(File.separatorChar, '/') == "bin/bash" || relative.toString().replace(File.separatorChar, '/') == "usr/bin/bash") {
            output.toFile().setExecutable(true, false)
        }
    }

    private fun prepareLinkDestination(root: Path, relative: Path): Path {
        relative.parent?.let { ensureDirectories(root, it) }
        return root.resolve(relative).also { if (Files.exists(it, LinkOption.NOFOLLOW_LINKS)) fail("Duplicate RootFS archive path") }
    }

    private fun ensureDirectories(root: Path, relative: Path) {
        var current = root
        relative.forEach { component ->
            current = current.resolve(component.toString())
            if (Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
                if (Files.isSymbolicLink(current) || !Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) fail("RootFS path parent is unsafe")
            } else Files.createDirectory(current)
        }
    }

    private fun safeRelative(name: String): Path {
        if (name.isEmpty() || name.length > limits.maxPathLength || name.indexOf('\u0000') >= 0 || name.indexOf('\\') >= 0 || name.startsWith('/')) fail("RootFS archive path is invalid")
        if (name.split('/').any { it == ".." }) fail("RootFS archive path escapes the destination")
        return Path.of(name).normalize().also { if (it.isAbsolute || it.none()) fail("RootFS archive path escapes the destination") }
    }

    private fun requireDestination(destination: Path) {
        if (Files.exists(destination, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.isSymbolicLink(destination) || !Files.isDirectory(destination, LinkOption.NOFOLLOW_LINKS)) fail("RootFS staging directory is unsafe")
        } else Files.createDirectories(destination)
    }

    private fun fail(message: String): Nothing = throw RootfsArchiveException(message)
    private data class PendingLink(val path: Path, val target: String)
}
