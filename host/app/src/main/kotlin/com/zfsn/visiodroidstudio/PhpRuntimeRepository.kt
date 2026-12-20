package com.zfsn.visiodroidstudio

import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PhpRuntimeRepository(
    private val cacheDir: File,
    private val downloader: Downloader = UrlConnectionDownloader,
    private val expectedSha256: String = RUNTIME_SHA256
) {
    sealed interface State {
        data object Idle : State
        data class Downloading(val downloadedBytes: Long, val totalBytes: Long?) : State
        data class Ready(val file: File, val metadata: Metadata) : State
        data class Failed(val message: String) : State
        data object Cancelled : State
    }

    data class Metadata(
        val url: String,
        val sha256: String,
        val archiveLength: Long,
        val schema: String = METADATA_SCHEMA,
        val version: Int = METADATA_VERSION
    ) {
        val size: Long get() = archiveLength
    }

    data class Response(
        val statusCode: Int,
        val contentLength: Long,
        val body: InputStream,
        private val onClose: () -> Unit = {}
    ) : AutoCloseable {
        override fun close() {
            try {
                body.close()
            } finally {
                onClose()
            }
        }
    }

    fun interface Downloader {
        fun open(url: String, connectTimeoutMs: Int, readTimeoutMs: Int): Response
    }

    class DownloadCancelledException : IOException("PHP runtime 下载已取消")

    val runtimeFile: File get() = activeBundleOrNull()?.let { File(it, ARCHIVE_NAME) } ?: File(cacheDir, ARCHIVE_NAME)
    val metadataFile: File get() = activeBundleOrNull()?.let { File(it, METADATA_NAME) } ?: File(cacheDir, METADATA_NAME)
    private val mutableState = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = mutableState.asStateFlow()
    private val cancelled = AtomicBoolean(false)
    private val responseLock = Any()
    @Volatile private var activeResponse: Response? = null

    fun cachedRuntimeOrNull(): File? = synchronized(lockFor(cacheDir)) {
        recoverActiveBundle()?.let { bundle ->
            readValidMetadata(File(bundle, METADATA_NAME))?.let { metadata ->
                File(bundle, ARCHIVE_NAME).takeIf { validateCachedFile(it, metadata) }
            }
        }
    }

    fun prepare(
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): File = requirePrepared(onProgress, isCancelled)

    fun requirePrepared(
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): File = requireRuntime(onProgress, isCancelled)

    fun requireRuntime(
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false }
    ): File = synchronized(lockFor(cacheDir)) {
        cancelled.set(false)
        cacheDir.mkdirs()
        File(cacheDir, "bundles").listFiles().orEmpty()
            .filter { it.name.startsWith(".") && it.name.endsWith(".staging") }
            .forEach { it.deleteRecursively() }
        FileOutputStream(File(cacheDir, ".download.lock"), true).channel.use { channel ->
            channel.lock().use {
                recoverActiveBundle()?.let { bundle ->
                    val archive = File(bundle, ARCHIVE_NAME)
                    readValidMetadata(File(bundle, METADATA_NAME))?.let { metadata ->
                        if (validateCachedFile(archive, metadata)) {
                            mutableState.value = State.Ready(archive, metadata)
                            return@synchronized archive
                        }
                    }
                }
                downloadAndPublish(onProgress, isCancelled)
            }
        }
    }

    internal fun invalidateMetadataForTest() {
        metadataFile.writeText("invalid")
    }

    fun cancel() {
        cancelled.set(true)
        synchronized(responseLock) {
            runCatching { activeResponse?.close() }
            activeResponse = null
        }
        mutableState.value = State.Cancelled
    }

    private fun downloadAndPublish(
        onProgress: (Long, Long?) -> Unit,
        isCancelled: () -> Boolean
    ): File {
        val bundlesDir = File(cacheDir, BUNDLES_DIR).apply { mkdirs() }
        val bundleId = "bundle-${System.currentTimeMillis()}-${java.util.UUID.randomUUID()}"
        val stagingBundle = File(bundlesDir, ".$bundleId.staging").apply { mkdirs() }
        val temporaryArchive = File(stagingBundle, ARCHIVE_NAME)
        val temporaryMetadata = File(stagingBundle, METADATA_NAME)
        try {
            ensureActive(isCancelled)
            val openedResponse = downloader.open(RUNTIME_URL, CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS)
            synchronized(responseLock) {
                if (cancelled.get() || isCancelled()) {
                    openedResponse.close()
                    throw DownloadCancelledException()
                }
                activeResponse = openedResponse
            }
            openedResponse.use { response ->
                require(response.statusCode in 200..299) { "PHP runtime HTTP 状态异常：${response.statusCode}" }
                require(response.contentLength <= MAX_BYTES) { "PHP runtime 超过 64 MiB 上限" }
                val total = response.contentLength.takeIf { it >= 0L }
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                BufferedInputStream(response.body).use { input ->
                    FileOutputStream(temporaryArchive).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            ensureActive(isCancelled)
                            val count = input.read(buffer)
                            if (count < 0) break
                            downloaded += count
                            require(downloaded <= MAX_BYTES) { "PHP runtime 超过 64 MiB 上限" }
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            mutableState.value = State.Downloading(downloaded, total)
                            onProgress(downloaded, total)
                        }
                        output.fd.sync()
                    }
                }
                require(downloaded > 0L) { "PHP runtime 下载内容为空" }
                ensureActive(isCancelled)
                val sha256 = digest.digest().toHex()
                require(sha256.equals(expectedSha256, ignoreCase = true)) {
                    "PHP runtime SHA-256 校验失败"
                }
                validateZip(temporaryArchive)
                ensureActive(isCancelled)
                val metadata = Metadata(RUNTIME_URL, sha256, downloaded)
                writeMetadata(temporaryMetadata, metadata)
                val published = publishAtomically(stagingBundle, File(bundlesDir, bundleId), bundleId)
                val archive = File(published, ARCHIVE_NAME)
                mutableState.value = State.Ready(archive, metadata)
                return archive
            }
        } catch (error: DownloadCancelledException) {
            mutableState.value = State.Cancelled
            throw error
        } catch (error: Exception) {
            if (cancelled.get() || isCancelled()) {
                mutableState.value = State.Cancelled
                throw DownloadCancelledException()
            }
            mutableState.value = State.Failed(error.message ?: "PHP runtime 下载失败")
            throw error
        } finally {
            synchronized(responseLock) { activeResponse = null }
            runCatching { stagingBundle.deleteRecursively() }
        }
    }

    private fun validateCachedFile(file: File, metadata: Metadata): Boolean = runCatching {
        file.isFile && file.length() == metadata.size && metadata.url == RUNTIME_URL &&
            metadata.sha256.equals(expectedSha256, ignoreCase = true) &&
            sha256(file).equals(metadata.sha256, ignoreCase = true) &&
            validateZip(file).let { true }
    }.getOrDefault(false)

    private fun validateZip(file: File) {
        ZipFile(file).use { zip ->
            val entries = zip.entries().asSequence().toList()
            require(entries.isNotEmpty()) { "PHP runtime ZIP 为空" }
            entries.forEach { entry ->
                val normalized = entry.name.replace('\\', '/')
                require(!normalized.startsWith('/') && normalized.split('/').none { it == ".." }) {
                    "PHP runtime ZIP 条目越界：${entry.name}"
                }
            }
            require(entries.any { !it.isDirectory && it.name.replace('\\', '/') == REQUIRED_ENTRY }) {
                "PHP runtime ZIP 缺少 libandroid-support.so"
            }
        }
    }

    private fun readValidMetadata(file: File): Metadata? = runCatching {
        if (!file.isFile) return@runCatching null
        val text = file.readText()
        fun stringValue(name: String): String? = Regex("\\\"$name\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"")
            .find(text)?.groupValues?.get(1)
        fun longValue(name: String): Long? = Regex("\\\"$name\\\"\\s*:\\s*(\\d+)")
            .find(text)?.groupValues?.get(1)?.toLongOrNull()
        Metadata(
            url = stringValue("url") ?: return@runCatching null,
            sha256 = stringValue("sha256") ?: return@runCatching null,
            archiveLength = longValue("archiveLength") ?: return@runCatching null,
            schema = stringValue("schema") ?: return@runCatching null,
            version = longValue("version")?.toInt() ?: return@runCatching null
        ).takeIf { it.schema == METADATA_SCHEMA && it.version == METADATA_VERSION }
    }.getOrNull()

    private fun writeMetadata(file: File, metadata: Metadata) {
        val text = """{"schema":"${metadata.schema}","version":${metadata.version},"url":"${metadata.url}","sha256":"${metadata.sha256}","archiveLength":${metadata.archiveLength}}"""
        file.writeText(text)
        FileOutputStream(file, true).use { it.fd.sync() }
    }

    private fun atomicMove(source: File, target: File) {
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    private fun publishAtomically(stagingBundle: File, finalBundle: File, bundleId: String): File {
        atomicMove(stagingBundle, finalBundle)
        val pointer = File(cacheDir, ACTIVE_POINTER)
        val temporaryPointer = File(cacheDir, "$ACTIVE_POINTER.part-${java.util.UUID.randomUUID()}")
        FileOutputStream(temporaryPointer).use { output ->
            output.write(bundleId.toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
        atomicMove(temporaryPointer, pointer)
        return finalBundle
    }

    private fun ensureActive(isCancelled: () -> Boolean) {
        if (cancelled.get() || isCancelled()) throw DownloadCancelledException()
    }

    private fun activeBundleOrNull(): File? {
        val id = runCatching { File(cacheDir, ACTIVE_POINTER).takeIf(File::isFile)?.readText()?.trim() }.getOrNull()
            ?.takeIf { it.matches(Regex("bundle-[A-Za-z0-9-]+")) } ?: return null
        return File(File(cacheDir, BUNDLES_DIR), id).takeIf(File::isDirectory)
    }

    private fun recoverActiveBundle(): File? {
        activeBundleOrNull()?.let { bundle ->
            val metadata = readValidMetadata(File(bundle, METADATA_NAME))
            if (metadata != null && validateCachedFile(File(bundle, ARCHIVE_NAME), metadata)) return bundle
        }
        val recovered = File(cacheDir, BUNDLES_DIR).listFiles().orEmpty()
            .filter { it.isDirectory && !it.name.startsWith(".") }
            .sortedByDescending(File::lastModified)
            .firstOrNull { bundle ->
                readValidMetadata(File(bundle, METADATA_NAME))?.let {
                    validateCachedFile(File(bundle, ARCHIVE_NAME), it)
                } == true
            } ?: return null
        val pointerPart = File(cacheDir, "$ACTIVE_POINTER.recovery-${java.util.UUID.randomUUID()}")
        FileOutputStream(pointerPart).use { output ->
            output.write(recovered.name.toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
        atomicMove(pointerPart, File(cacheDir, ACTIVE_POINTER))
        return recovered
    }

    private fun sha256(file: File): String = MessageDigest.getInstance("SHA-256").let { digest ->
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        digest.digest().toHex()
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    companion object {
        // 本仓库 runtime-v1 Release 托管（可自托管替换，见 docs/RUNTIME_HOSTING.md）
        const val RUNTIME_URL = "https://github.com/zfsnnb/visiodroid-studio/releases/download/runtime-v1/lib.zip"
        const val RUNTIME_SHA256 = "b6265a72317fca42abde53e05bed7c598c22bb855981ea19455ce0567d7d1391"
        const val MAX_BYTES = 64L * 1024L * 1024L
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 30_000
        const val REQUIRED_ENTRY = "lib/libandroid-support.so"
        const val METADATA_SCHEMA = "vds.php-runtime"
        const val METADATA_VERSION = 1
        private const val BUNDLES_DIR = "bundles"
        private const val ACTIVE_POINTER = "active"
        private const val ARCHIVE_NAME = "lib.zip"
        private const val METADATA_NAME = "runtime.json"
        private val locks = ConcurrentHashMap<String, Any>()

        fun forContext(context: android.content.Context): PhpRuntimeRepository =
            PhpRuntimeRepository(File(context.filesDir, "runtimes/php"))

        private fun lockFor(dir: File): Any = locks.getOrPut(dir.absoluteFile.normalize().path) { Any() }
    }

    private object UrlConnectionDownloader : Downloader {
        override fun open(url: String, connectTimeoutMs: Int, readTimeoutMs: Int): Response {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = true
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.requestMethod = "GET"
            connection.connect()
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream ?: ByteArrayInputStream(ByteArray(0))
            return Response(status, connection.contentLengthLong, stream, connection::disconnect)
        }
    }
}
