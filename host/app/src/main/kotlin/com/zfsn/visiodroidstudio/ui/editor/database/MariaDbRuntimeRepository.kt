package com.zfsn.visiodroidstudio.ui.editor.database

import com.zfsn.visiodroidstudio.BuildConfig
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MariaDbRuntimeRepository(
    private val cacheDir: File,
    private val filesDir: File,
    private val runtimeUrl: String,
    private val downloader: Downloader = UrlConnectionDownloader,
    private val expectedSize: Long = EXPECTED_SIZE,
    private val expectedSha256: String = EXPECTED_SHA256,
    private val beforeObserverDispatch: (State) -> Unit = {},
) {
    sealed interface State {
        data object Idle : State
        data class Downloading(
            val downloadedBytes: Long,
            val totalBytes: Long,
            val bytesPerSecond: Long,
        ) : State
        data object Verifying : State
        data object Extracting : State
        data object Installing : State
        data class Ready(val runtime: MariaDbRuntimeInstaller.InstalledRuntime) : State
        data class Failed(val message: String) : State
        data object Cancelled : State
    }

    data class Response(
        val statusCode: Int,
        val contentLength: Long,
        val body: InputStream,
        private val onClose: () -> Unit = {},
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

    class DownloadCancelledException : IOException("MariaDB runtime 下载已取消")

    private val mutableState = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = mutableState.asStateFlow()
    private val mutableArchive = MutableStateFlow<File?>(null)
    val archive: StateFlow<File?> = mutableArchive.asStateFlow()
    private val generation = AtomicLong(0L)
    private val generationLock = Any()
    private val pendingObserverEvents = mutableSetOf<ObserverEvent>()
    private val dispatchingObserverEvent = ThreadLocal<ObserverEvent?>()
    private val responseLock = Any()
    @Volatile private var activeResponse: Response? = null

    fun installedOrNull(target: File): MariaDbRuntimeInstaller.InstalledRuntime? =
        MariaDbRuntimeInstaller.installedOrNull(target, identity())

    fun requireInstalled(
        target: File,
        onState: (State) -> Unit = {},
    ): MariaDbRuntimeInstaller.InstalledRuntime {
        val attempt = synchronized(generationLock) { generation.incrementAndGet() }
        return synchronized(lockFor(target)) {
            emit(attempt, State.Idle, onState)
            try {
                ensureActive(attempt)
                val installed = installedOrNull(target) ?: run {
                    val archive = requireArchive(attempt, onState)
                    MariaDbRuntimeInstaller.install(
                        archive = archive,
                        target = target,
                        identity = identity(),
                        onExtracting = {
                            ensureActive(attempt)
                            emit(attempt, State.Extracting, onState)
                        },
                        onInstalling = {
                            ensureActive(attempt)
                            emit(attempt, State.Installing, onState)
                        },
                        publish = { staging, destination ->
                            synchronized(generationLock) {
                                ensureActive(attempt)
                                atomicMove(staging, destination)
                            }
                        },
                    )
                }
                ensureActive(attempt)
                emit(attempt, State.Ready(installed), onState)
                installed
            } catch (error: DownloadCancelledException) {
                emit(attempt, State.Cancelled, onState)
                throw error
            } catch (error: Exception) {
                if (!isActive(attempt)) {
                    emit(attempt, State.Cancelled, onState)
                    throw DownloadCancelledException()
                }
                emit(attempt, State.Failed(error.message ?: "MariaDB runtime 下载或安装失败"), onState)
                throw error
            }
        }
    }

    suspend fun requireArchiveForPackaging(isCancelled: () -> Boolean = { false }): File =
        requireArchiveForPackagingBlocking(isCancelled)

    internal fun requireArchiveForPackagingBlocking(isCancelled: () -> Boolean = { false }): File {
        val attempt = synchronized(generationLock) { generation.incrementAndGet() }
        val installState = mutableState.value
        return synchronized(lockFor(archiveDir())) {
            emit(attempt, State.Idle, {})
            try {
                requireArchive(attempt, {}, isCancelled).also { mutableArchive.value = it }
            } catch (error: DownloadCancelledException) {
                emit(attempt, State.Cancelled, {})
                throw error
            } catch (error: Exception) {
                if (!isActive(attempt)) {
                    emit(attempt, State.Cancelled, {})
                    throw DownloadCancelledException()
                }
                emit(attempt, State.Failed(error.message ?: "MariaDB 打包归档准备失败"), {})
                throw error
            } finally {
                if (installState is State.Ready && isActive(attempt)) mutableState.value = installState
            }
        }
    }

    fun cancel() {
        val observerEvents: List<ObserverEvent> = synchronized(generationLock) {
            generation.incrementAndGet()
            mutableState.value = State.Cancelled
            val events = pendingObserverEvents.toList()
            events.forEach(ObserverEvent::cancel)
            pendingObserverEvents.clear()
            events
        }
        synchronized(responseLock) {
            runCatching { activeResponse?.close() }
            activeResponse = null
        }
        observerEvents.forEach { event ->
            if (dispatchingObserverEvent.get() !== event) event.awaitCompletion()
        }
    }

    private fun requireArchive(
        attempt: Long,
        onState: (State) -> Unit,
        isCancelled: () -> Boolean = { false },
    ): File {
        require(runtimeUrl.isNotBlank() && !runtimeUrl.contains("your-", ignoreCase = true)) {
            "MariaDB 运行时下载地址未配置，请设置 MARIADB_RUNTIME_URL"
        }
        cacheDir.mkdirs()
        val archive = File(archiveDir(), "$EXPECTED_VERSION.zip")
        if (isValidArchive(archive)) {
            emit(attempt, State.Verifying, onState)
            return archive
        }
        archive.parentFile?.mkdirs()
        val staging = File(cacheDir, "$ARCHIVE_NAME.part")
        try {
            ensureActive(attempt, isCancelled)
            val opened = downloader.open(runtimeUrl, CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS)
            synchronized(responseLock) {
                if (!isActive(attempt)) {
                    opened.close()
                    throw DownloadCancelledException()
                }
                activeResponse = opened
            }
            opened.use { response ->
                require(response.statusCode in 200..299) { "MariaDB runtime HTTP 状态异常: ${response.statusCode}" }
                require(response.contentLength < 0L || response.contentLength == expectedSize) {
                    "MariaDB runtime ZIP 大小校验失败，期望 $expectedSize 字节"
                }
                val digest = MessageDigest.getInstance("SHA-256")
                val startedAt = System.nanoTime()
                var downloaded = 0L
                BufferedInputStream(response.body).use { input ->
                    FileOutputStream(staging).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            ensureActive(attempt, isCancelled)
                            val count = input.read(buffer)
                            if (count < 0) break
                            downloaded += count
                            require(downloaded <= expectedSize) { "MariaDB runtime ZIP 大小超过预期" }
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            val elapsedSeconds = ((System.nanoTime() - startedAt) / 1_000_000_000.0).coerceAtLeast(0.001)
                            emit(attempt, State.Downloading(downloaded, expectedSize, (downloaded / elapsedSeconds).toLong()), onState)
                        }
                        output.fd.sync()
                    }
                }
                ensureActive(attempt, isCancelled)
                emit(attempt, State.Verifying, onState)
                require(downloaded == expectedSize) { "MariaDB runtime ZIP 大小校验失败，期望 $expectedSize 字节，实际 $downloaded 字节" }
                require(digest.digest().toHex().equals(expectedSha256, true)) { "MariaDB runtime SHA-256 校验失败" }
                validateZipEntries(staging)
                ensureActive(attempt, isCancelled)
                val persistentStaging = File(archive.parentFile, ".${archive.name}.part-${System.nanoTime()}")
                try {
                    staging.copyTo(persistentStaging, overwrite = true)
                    FileOutputStream(persistentStaging, true).use { it.fd.sync() }
                    ensureActive(attempt, isCancelled)
                    atomicMove(persistentStaging, archive)
                } finally {
                    persistentStaging.delete()
                }
                return archive
            }
        } finally {
            synchronized(responseLock) { activeResponse = null }
            staging.delete()
        }
    }

    private fun isValidArchive(archive: File): Boolean {
        if (!archive.isFile || archive.length() != expectedSize || !sha256(archive).equals(expectedSha256, true)) return false
        return runCatching { validateZipEntries(archive) }.isSuccess
    }

    private fun validateZipEntries(archive: File) {
        ZipFile(archive).use { zip ->
            val names = zip.entries().asSequence().filterNot { it.isDirectory }.map { entry ->
                val normalized = entry.name.replace('\\', '/')
                require(!normalized.startsWith('/') && normalized.split('/').none { it == ".." }) {
                    "MariaDB runtime ZIP 条目越界: ${entry.name}"
                }
                normalized.substringAfterLast('/')
            }.toSet()
            REQUIRED_ARCHIVE_ENTRIES.forEach { required ->
                require(required in names) { "MariaDB runtime ZIP 缺少 $required" }
            }
        }
    }

    private fun archiveDir(): File = File(filesDir, "runtimes/mariadb/archives")

    private fun identity() = MariaDbRuntimeInstaller.Identity(EXPECTED_VERSION, expectedSha256, expectedSize)

    private fun emit(attempt: Long, state: State, observer: (State) -> Unit) {
        if (!isActive(attempt)) return
        val event = synchronized(generationLock) {
            if (!isActive(attempt)) return
            mutableState.value = state
            ObserverEvent(state, observer).also(pendingObserverEvents::add)
        }
        beforeObserverDispatch(state)
        try {
            event.dispatch()
        } finally {
            synchronized(generationLock) {
                pendingObserverEvents.remove(event)
            }
        }
    }

    private inner class ObserverEvent(
        private val state: State,
        private val observer: (State) -> Unit,
    ) {
        private val status = AtomicInteger(0)
        private val completion = CountDownLatch(1)

        fun cancel() {
            if (status.compareAndSet(0, 3)) completion.countDown()
        }

        fun dispatch() {
            if (!status.compareAndSet(0, 1)) return
            dispatchingObserverEvent.set(this)
            try {
                observer(state)
            } finally {
                dispatchingObserverEvent.remove()
                status.set(2)
                completion.countDown()
            }
        }

        fun awaitCompletion() = completion.await()
    }

    private fun isActive(attempt: Long): Boolean = generation.get() == attempt

    private fun ensureActive(attempt: Long) {
        if (!isActive(attempt)) throw DownloadCancelledException()
    }

    private fun ensureActive(attempt: Long, isCancelled: () -> Boolean) {
        if (isCancelled()) cancel()
        ensureActive(attempt)
    }

    private fun atomicMove(source: File, target: File) {
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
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
        const val EXPECTED_VERSION = "10.11.4"
        const val EXPECTED_SIZE = 8_131_095L
        const val EXPECTED_SHA256 = "f9caa304a5316ba2196f698d9014574f9126f45693edbc7f494e5195ad4cbbc8"
        private const val ARCHIVE_NAME = "mariadb-10.11.4.zip"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 30_000
        private val locks = ConcurrentHashMap<String, Any>()
        private val REQUIRED_ARCHIVE_ENTRIES = setOf(
            MariaDbRuntimeInstaller.LIBRARY_NAME,
            MariaDbRuntimeInstaller.SYSTEM_TABLES_NAME,
            MariaDbRuntimeInstaller.CHARSETS_NAME,
        )
        @Volatile private var applicationInstance: MariaDbRuntimeRepository? = null

        fun forContext(context: android.content.Context): MariaDbRuntimeRepository {
            applicationInstance?.let { return it }
            return synchronized(this) {
                applicationInstance ?: context.applicationContext.let { applicationContext ->
                    MariaDbRuntimeRepository(
                        cacheDir = File(applicationContext.cacheDir, "runtimes/mariadb"),
                        filesDir = applicationContext.filesDir,
                        runtimeUrl = BuildConfig.MARIADB_RUNTIME_URL,
                    ).also { applicationInstance = it }
                }
            }
        }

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
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                ?: ByteArrayInputStream(ByteArray(0))
            return Response(status, connection.contentLengthLong, stream, connection::disconnect)
        }
    }
}
