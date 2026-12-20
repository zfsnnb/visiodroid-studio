package com.zfsn.visiodroidstudio.terminal

import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.URI
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request

data class RootfsHttpRequest(val url: String, val headers: Map<String, String>)
class RootfsHttpResponse(val code: Int, val headers: Map<String, String>, val body: InputStream) : AutoCloseable {
    fun header(name: String): String? = headers.entries.firstOrNull { it.key.equals(name, true) }?.value
    override fun close() = body.close()
}
fun interface RootfsHttpTransport { fun execute(request: RootfsHttpRequest): RootfsHttpResponse }

class OkHttpRootfsTransport(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).callTimeout(10, TimeUnit.MINUTES)
        .followRedirects(false).followSslRedirects(false).dns(PublicOnlyDns).build(),
) : RootfsHttpTransport {
    override fun execute(request: RootfsHttpRequest): RootfsHttpResponse {
        val builder = Request.Builder().url(request.url)
        request.headers.forEach(builder::header)
        val response = client.newCall(builder.build()).execute()
        val body = response.body ?: run { response.close(); throw RootfsDownloadException("RootFS server returned an empty response") }
        return RootfsHttpResponse(response.code, response.headers.toMultimap().mapValues { it.value.last() }, body.byteStream())
    }
}

internal object PublicOnlyDns : Dns {
    override fun lookup(hostname: String): List<InetAddress> = Dns.SYSTEM.lookup(hostname).also { addresses ->
        if (addresses.isEmpty() || addresses.any(::isNonPublic)) throw java.net.UnknownHostException("RootFS host resolved to a non-public address")
    }
    private fun isNonPublic(address: InetAddress): Boolean {
        val bytes = address.address
        return address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress || address.isSiteLocalAddress ||
            address.isMulticastAddress || (bytes.size == 16 && (bytes[0].toInt() and 0xfe) == 0xfc)
    }
}

open class RootfsDownloadException(message: String) : Exception(message)
class RootfsHashMismatchException : RootfsDownloadException("RootFS integrity check failed")
class RootfsDownloadCancelledException : RootfsDownloadException("RootFS download cancelled")

data class RootfsDownloadMetadata(
    val url: String, val sha256: String, val expectedSize: Long, val maxSize: Long, val version: String,
    val etag: String, val lastModified: String, val finalUrl: String,
) {
    fun matches(source: TerminalRootfsSource): Boolean = url == source.url && sha256 == source.sha256 &&
        expectedSize == source.expectedSize && maxSize == source.maxSize && version == source.version
    fun encode(): ByteArray = listOf(
        "url=$url", "sha256=$sha256", "expectedSize=$expectedSize", "maxSize=$maxSize", "version=$version",
        "etag=$etag", "lastModified=$lastModified", "finalUrl=$finalUrl",
    ).joinToString("\n", postfix = "\n").toByteArray()
    companion object {
        fun forSource(source: TerminalRootfsSource, finalUrl: String, etag: String, lastModified: String) =
            RootfsDownloadMetadata(source.url, source.sha256, source.expectedSize, source.maxSize, source.version, etag, lastModified, finalUrl)
        fun decode(bytes: ByteArray): RootfsDownloadMetadata? = runCatching {
            val map = bytes.toString(Charsets.UTF_8).lineSequence().filter(String::isNotEmpty).associate { it.substringBefore('=') to it.substringAfter('=') }
            RootfsDownloadMetadata(map.getValue("url"), map.getValue("sha256"), map.getValue("expectedSize").toLong(),
                map.getValue("maxSize").toLong(), map.getValue("version"), map["etag"].orEmpty(), map["lastModified"].orEmpty(), map["finalUrl"].orEmpty())
        }.getOrNull()
    }
}

class TerminalRootfsDownloader(private val paths: TerminalPaths, private val transport: RootfsHttpTransport = OkHttpRootfsTransport(), private val clock: () -> Long = System::currentTimeMillis) {
    fun download(source: TerminalRootfsSource, cancelled: () -> Boolean = { false }, progress: (Long, Long) -> Unit): File {
        requireSafeDownloads()
        var metadata = readMetadata()
        if (paths.rootfsPart.exists() && (metadata == null || !metadata.matches(source))) {
            quarantine(paths.rootfsPart)
            quarantine(paths.rootfsDownloadMetadata)
            metadata = null
        }
        if (metadata != null) {
            val initial = TerminalRootfsSource.validateRedirectUrl(source.url)
            val remembered = runCatching { TerminalRootfsSource.validateRedirectUrl(metadata.finalUrl.ifBlank { source.url }) }.getOrNull()
            if (remembered == null || !source.permitsRedirect(initial, remembered)) {
                quarantine(paths.rootfsPart); quarantine(paths.rootfsDownloadMetadata); metadata = null
            }
        }
        var existing = paths.rootfsPart.takeIf(File::exists)?.length() ?: 0L
        if (existing > source.maxSize) throw RootfsDownloadException("Partial RootFS exceeds the size limit")
        if (existing == source.expectedSize) {
            verifyPart(source)
            return publishVerifiedPart(source)
        }
        var current = URI(metadata?.finalUrl?.ifBlank { source.url } ?: source.url)
        val startedFromRememberedFinalUrl = metadata?.finalUrl?.isNotBlank() == true && current.toString() != source.url
        var fallbackAttempted = false
        var waitingForRememberedTerminalResponse = startedFromRememberedFinalUrl
        var headers = linkedMapOf<String, String>()
        if (existing > 0) {
            headers["Range"] = "bytes=$existing-"
            metadata?.let { (it.etag.ifBlank { it.lastModified }).takeIf(String::isNotBlank)?.let { value -> headers["If-Range"] = value } }
        }
        if (!paths.rootfsPart.exists()) Files.newOutputStream(paths.rootfsPart.toPath(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE).use { }
        if (metadata == null) writeMetadata(RootfsDownloadMetadata.forSource(source, current.toString(), "", ""))
        var redirects = 0
        while (true) {
            if (cancelled()) throw RootfsDownloadCancelledException()
            transport.execute(RootfsHttpRequest(current.toString(), headers)).use { response ->
                if (response.code in REDIRECT_CODES) {
                    if (++redirects > MAX_REDIRECTS) throw RootfsDownloadException("Too many RootFS redirects")
                    val location = response.header("Location") ?: throw RootfsDownloadException("RootFS redirect has no location")
                    val next = TerminalRootfsSource.validateRedirectUrl(current.resolve(location).toString())
                    if (!source.permitsRedirect(current, next)) throw RootfsDownloadException("RootFS redirect origin is not trusted")
                    if (!sameOrigin(current, next)) {
                        headers = linkedMapOf()
                        if (!waitingForRememberedTerminalResponse) {
                            existing = 0
                            Files.newOutputStream(paths.rootfsPart.toPath(), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING).use { }
                        }
                    }
                    current = next
                    return@use
                }
                val validRangeResponse = response.code == 200 || (response.code == 416 && existing == source.expectedSize) ||
                    (response.code == 206 && parseContentRangeStart(response.header("Content-Range")) == existing)
                if (waitingForRememberedTerminalResponse && !fallbackAttempted && !validRangeResponse) {
                    fallbackAttempted = true
                    waitingForRememberedTerminalResponse = false
                    current = TerminalRootfsSource.validateRedirectUrl(source.url)
                    headers = linkedMapOf<String, String>().also { if (existing > 0) it["Range"] = "bytes=$existing-" }
                    writeMetadata(RootfsDownloadMetadata.forSource(source, source.url, "", ""))
                    return@use
                }
                waitingForRememberedTerminalResponse = false
                writeMetadata(RootfsDownloadMetadata.forSource(source, current.toString(), response.header("ETag").orEmpty(), response.header("Last-Modified").orEmpty()))
                when (response.code) {
                    200 -> Files.newOutputStream(paths.rootfsPart.toPath(), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE).use {
                        existing = 0; copyLimited(response, it, 0, source, cancelled, progress)
                    }
                    206 -> {
                        if (parseContentRangeStart(response.header("Content-Range")) != existing) throw RootfsDownloadException("RootFS resume response is inconsistent")
                        val options = if (existing == 0L) arrayOf(StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)
                        else arrayOf(StandardOpenOption.WRITE, StandardOpenOption.APPEND)
                        Files.newOutputStream(paths.rootfsPart.toPath(), *options).use { copyLimited(response, it, existing, source, cancelled, progress) }
                    }
                    416 -> if (existing != source.expectedSize) throw RootfsDownloadException("RootFS partial download cannot be resumed")
                    else -> throw RootfsDownloadException("RootFS server returned HTTP ${response.code}")
                }
                verifyPart(source)
                return publishVerifiedPart(source)
            }
        }
    }

    fun isResumable(source: TerminalRootfsSource): Boolean = paths.rootfsPart.isFile && readMetadata()?.matches(source) == true

    private fun copyLimited(response: RootfsHttpResponse, output: java.io.OutputStream, initial: Long, source: TerminalRootfsSource, cancelled: () -> Boolean, progress: (Long, Long) -> Unit) {
        response.header("Content-Length")?.toLongOrNull()?.let { if (it < 0 || initial + it > source.maxSize) throw RootfsDownloadException("RootFS download exceeds the size limit") }
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE); var total = initial; var last = 0L
        while (true) {
            if (cancelled()) throw RootfsDownloadCancelledException()
            val count = response.body.read(buffer); if (count < 0) break
            total += count; if (total > source.maxSize) throw RootfsDownloadException("RootFS download exceeds the size limit")
            output.write(buffer, 0, count)
            val now = clock(); if (now - last >= 100 || total == source.expectedSize) { progress(total, source.expectedSize); last = now }
        }
        output.flush()
    }

    private fun verifyPart(source: TerminalRootfsSource) {
        if (paths.rootfsPart.length() != source.expectedSize || !sha256(paths.rootfsPart).equals(source.sha256, true)) {
            quarantine(paths.rootfsPart); Files.deleteIfExists(paths.rootfsDownloadMetadata.toPath()); throw RootfsHashMismatchException()
        }
    }
    private fun publishVerifiedPart(source: TerminalRootfsSource): File {
        atomicMove(paths.rootfsPart.toPath(), paths.rootfsArchive.toPath())
        if (paths.rootfsArchive.length() != source.expectedSize || !sha256(paths.rootfsArchive).equals(source.sha256, true)) {
            quarantine(paths.rootfsArchive); Files.deleteIfExists(paths.rootfsDownloadMetadata.toPath()); throw RootfsHashMismatchException()
        }
        Files.deleteIfExists(paths.rootfsDownloadMetadata.toPath()); return paths.rootfsArchive
    }
    private fun requireSafeDownloads() {
        paths.terminalRoot.mkdirs(); if (Files.isSymbolicLink(paths.terminalRoot.toPath())) throw RootfsDownloadException("Terminal directory is unsafe")
        paths.downloads.mkdirs(); if (Files.isSymbolicLink(paths.downloads.toPath()) || paths.downloads.canonicalFile != paths.downloads.absoluteFile) throw RootfsDownloadException("RootFS download directory is unsafe")
        listOf(paths.rootfsPart, paths.rootfsArchive, paths.rootfsDownloadMetadata).forEach { if (Files.isSymbolicLink(it.toPath())) throw RootfsDownloadException("RootFS download file is unsafe") }
    }
    private fun readMetadata(): RootfsDownloadMetadata? = runCatching {
        if (!paths.rootfsDownloadMetadata.isFile || Files.isSymbolicLink(paths.rootfsDownloadMetadata.toPath()) || paths.rootfsDownloadMetadata.length() > 8192) null
        else RootfsDownloadMetadata.decode(paths.rootfsDownloadMetadata.readBytes())
    }.getOrNull()
    private fun writeMetadata(metadata: RootfsDownloadMetadata) = atomicWrite(paths.rootfsDownloadMetadata, metadata.encode())
    private fun quarantine(file: File) { if (file.exists()) atomicMove(file.toPath(), File(paths.downloads, "rootfs.tar.gz.invalid-${clock()}-${file.name.substringAfterLast('.')}").toPath()) }
    private fun parseContentRangeStart(value: String?) = Regex("bytes ([0-9]+)-[0-9]+/[0-9*]+").matchEntire(value.orEmpty())?.groupValues?.get(1)?.toLongOrNull()
    private fun sha256(file: File): String { val digest = MessageDigest.getInstance("SHA-256"); file.inputStream().buffered().use { input -> val b = ByteArray(DEFAULT_BUFFER_SIZE); while (true) { val n = input.read(b); if (n < 0) break; digest.update(b, 0, n) } }; return digest.digest().joinToString("") { "%02x".format(it) } }
    private fun atomicWrite(file: File, bytes: ByteArray) { val parent = requireNotNull(file.parentFile); val temp = File(parent, ".${file.name}.${UUID.randomUUID()}.tmp"); Files.write(temp.toPath(), bytes, StandardOpenOption.CREATE_NEW); FileChannelSync.force(temp); atomicMove(temp.toPath(), file.toPath()); FileChannelSync.forceDirectory(parent) }
    private fun atomicMove(from: java.nio.file.Path, to: java.nio.file.Path) = Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    private fun sameOrigin(a: URI, b: URI) = a.scheme.equals(b.scheme, true) && a.host.equals(b.host, true) && (if (a.port < 0) 443 else a.port) == (if (b.port < 0) 443 else b.port)
    companion object { private const val MAX_REDIRECTS = 5; private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308) }
}

internal object FileChannelSync {
    fun force(file: File) = java.nio.channels.FileChannel.open(file.toPath(), StandardOpenOption.WRITE).use { it.force(true) }
    fun forceDirectory(directory: File) { runCatching { java.nio.channels.FileChannel.open(directory.toPath(), StandardOpenOption.READ).use { it.force(true) } } }
}
