package com.zfsn.visiodroidstudio.terminal

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.BasicFileAttributes
import java.util.UUID

class TerminalFontImporter(
    private val paths: TerminalPaths,
    private val maxBytes: Int = DEFAULT_MAX_BYTES,
    private val validateStagedFont: (Path) -> Unit = {},
    private val verifyPublishedFont: (Path) -> Unit = {},
) {
    fun import(displayName: String, input: InputStream): TerminalFont.Imported {
        require(SAFE_NAME.matches(displayName)) { "Font name must be a safe ttf/otf file name" }
        require(maxBytes > 0) { "Font size limit must be positive" }
        val root = paths.terminalRoot.toPath()
        val fonts = paths.fonts.toPath()
        if (Files.exists(root, LinkOption.NOFOLLOW_LINKS) && Files.isSymbolicLink(root)) {
            throw SecurityException("Terminal root must not be a symbolic link")
        }
        Files.createDirectories(root)
        if (Files.exists(fonts, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.isSymbolicLink(fonts)) throw SecurityException("Terminal fonts directory must not be a symbolic link")
            require(Files.isDirectory(fonts, LinkOption.NOFOLLOW_LINKS)) { "Terminal fonts path must be a directory" }
        } else {
            Files.createDirectory(fonts)
        }
        val destination = fonts.resolve(displayName).normalize()
        if (destination.parent != fonts || Files.isSymbolicLink(destination)) {
            throw SecurityException("Font destination must stay in TerminalPaths.fonts")
        }
        if (Files.exists(destination, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.isSymbolicLink(destination)) throw SecurityException("Font destination must not be a symbolic link")
            throw java.nio.file.FileAlreadyExistsException(destination.toString())
        }
        val canonicalFonts = fonts.toRealPath(LinkOption.NOFOLLOW_LINKS)
        val fontsKey = fileKey(fonts)
        require(canonicalFonts.parent == root.toRealPath(LinkOption.NOFOLLOW_LINKS)) {
            "Terminal fonts directory must stay under TerminalPaths.terminalRoot"
        }
        val temporary = fonts.resolve(".import-${UUID.randomUUID()}.tmp")
        var size = 0L
        var stagedIdentity: FileIdentity? = null
        try {
            FileChannel.open(
                temporary,
                StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE,
                LinkOption.NOFOLLOW_LINKS,
            ).use { channel ->
                require(temporary.toRealPath(LinkOption.NOFOLLOW_LINKS).parent == canonicalFonts) {
                    "Temporary font escaped TerminalPaths.fonts"
                }
                input.use { source ->
                    val buffer = ByteArray(COPY_BUFFER_SIZE)
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        size += count
                        require(size <= maxBytes) { "Font exceeds size limit" }
                        channel.write(ByteBuffer.wrap(buffer, 0, count))
                    }
                }
                require(size >= FONT_HEADER_SIZE) { "Font must contain a supported header" }
                channel.force(true)
            }
            validateHeader(temporary)
            validateStagedFont(temporary)
            stagedIdentity = identity(temporary)
            require(
                !Files.isSymbolicLink(fonts) &&
                    fonts.toRealPath(LinkOption.NOFOLLOW_LINKS) == canonicalFonts &&
                    fileKey(fonts) == fontsKey
            ) {
                "Terminal fonts directory changed during import"
            }
            if (Files.exists(destination, LinkOption.NOFOLLOW_LINKS)) {
                if (Files.isSymbolicLink(destination)) throw SecurityException("Font destination must not be a symbolic link")
                throw java.nio.file.FileAlreadyExistsException(destination.toString())
            }
            Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE)
            try {
                verifyDirectoryIdentity(fonts, canonicalFonts, fontsKey)
                require(destination.toRealPath(LinkOption.NOFOLLOW_LINKS).parent == canonicalFonts) {
                    "Published font escaped TerminalPaths.fonts"
                }
                verifyPublishedFont(destination)
            } catch (failure: Throwable) {
                cleanupPublishedFont(
                    destination,
                    temporary,
                    canonicalFonts,
                    fontsKey,
                    requireNotNull(stagedIdentity),
                    failure,
                )
                throw failure
            }
            return TerminalFont.Imported(displayName, size)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun validateHeader(file: Path) {
        val header = ByteArray(FONT_HEADER_SIZE)
        Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS).use { source ->
            require(source.read(header) == FONT_HEADER_SIZE) { "Font header is incomplete" }
        }
        val supported = header.contentEquals(byteArrayOf(0, 1, 0, 0)) ||
            header.contentEquals("true".toByteArray()) ||
            header.contentEquals("OTTO".toByteArray()) ||
            header.contentEquals("ttcf".toByteArray())
        require(supported) { "Unsupported font format" }
    }

    private fun fileKey(path: Path): Any? = Files.readAttributes(
        path,
        BasicFileAttributes::class.java,
        LinkOption.NOFOLLOW_LINKS,
    ).fileKey()

    private fun verifyDirectoryIdentity(fonts: Path, canonicalFonts: Path, expectedKey: Any?) {
        require(!Files.isSymbolicLink(fonts)) { "Terminal fonts directory became a symbolic link" }
        val currentReal = fonts.toRealPath(LinkOption.NOFOLLOW_LINKS)
        require(currentReal == canonicalFonts && Files.isSameFile(fonts, canonicalFonts)) {
            "Terminal fonts directory changed"
        }
        val currentKey = fileKey(fonts)
        if (expectedKey != null && currentKey != null) {
            require(currentKey == expectedKey) { "Terminal fonts directory identity changed" }
        }
    }

    private fun cleanupPublishedFont(
        destination: Path,
        temporary: Path,
        canonicalFonts: Path,
        expectedKey: Any?,
        stagedIdentity: FileIdentity,
        primary: Throwable,
    ) {
        try {
            verifyDirectoryIdentity(paths.fonts.toPath(), canonicalFonts, expectedKey)
            if (
                Files.exists(destination, LinkOption.NOFOLLOW_LINKS) &&
                !Files.isSymbolicLink(destination) &&
                destination.toRealPath(LinkOption.NOFOLLOW_LINKS).parent == canonicalFonts &&
                stagedIdentity.matches(identity(destination))
            ) {
                Files.deleteIfExists(destination)
            }
        } catch (cleanupFailure: Throwable) {
            primary.addSuppressed(cleanupFailure)
        }
        try {
            Files.deleteIfExists(temporary)
        } catch (cleanupFailure: Throwable) {
            primary.addSuppressed(cleanupFailure)
        }
    }

    private fun identity(path: Path): FileIdentity {
        val attributes = Files.readAttributes(
            path,
            BasicFileAttributes::class.java,
            LinkOption.NOFOLLOW_LINKS,
        )
        return FileIdentity(attributes.fileKey(), attributes.size(), attributes.lastModifiedTime().toMillis())
    }

    private data class FileIdentity(
        val key: Any?,
        val size: Long,
        val modifiedMillis: Long,
    ) {
        fun matches(other: FileIdentity): Boolean =
            if (key != null && other.key != null) key == other.key
            else size == other.size && modifiedMillis == other.modifiedMillis
    }

    companion object {
        const val DEFAULT_MAX_BYTES = 8 * 1024 * 1024
        private const val COPY_BUFFER_SIZE = 16 * 1024
        private const val FONT_HEADER_SIZE = 4
        private val SAFE_NAME = Regex("[A-Za-z0-9._-]+\\.(?i:ttf|otf)")
    }
}
