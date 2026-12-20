package com.zfsn.visiodroidstudio.ui.editor.database

import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MariaDbRuntimeRepositoryTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun defaultsMatchMariaDb10114CloudArtifact() {
        assertEquals(8_131_095L, MariaDbRuntimeRepository.EXPECTED_SIZE)
        assertEquals(
            "f9caa304a5316ba2196f698d9014574f9126f45693edbc7f494e5195ad4cbbc8",
            MariaDbRuntimeRepository.EXPECTED_SHA256,
        )
    }

    @Test
    fun emptyRuntimeUrlFailsWithClearChineseMessage() {
        val repository = repository(runtimeUrl = "")

        val error = runCatching { repository.requireInstalled(temporaryFolder.newFolder("install")) }
            .exceptionOrNull() ?: throw AssertionError("expected failure")

        assertTrue(error.message.orEmpty().contains("MariaDB 运行时下载地址未配置"))
        assertTrue(repository.state.value is MariaDbRuntimeRepository.State.Failed)
    }

    @Test
    fun downloadsVerifiesInstallsExecutableAndReusesMarker() {
        val archive = runtimeZip()
        val downloader = FakeDownloader(archive)
        val repository = repository(archive, downloader)
        val installDir = temporaryFolder.newFolder("runtime")
        val states = mutableListOf<MariaDbRuntimeRepository.State>()

        val first = repository.requireInstalled(installDir, states::add)
        val second = repository.requireInstalled(installDir, states::add)

        assertEquals(first, second)
        assertEquals(1, downloader.calls)
        assertTrue(first.executable.isFile)
        assertTrue(first.executable.canExecute())
        assertTrue(first.bootstrapDir.resolve("mysql_res.zip").isFile)
        assertTrue(first.bootstrapDir.resolve("mysql_charsets.zip").isFile)
        assertTrue(installDir.resolve("runtime.json").readText().contains(MariaDbRuntimeRepository.EXPECTED_VERSION))
        assertTrue(states.any { it is MariaDbRuntimeRepository.State.Downloading && it.downloadedBytes > 0L })
        assertTrue(states.any { it is MariaDbRuntimeRepository.State.Verifying })
        assertTrue(states.any { it is MariaDbRuntimeRepository.State.Extracting })
        assertTrue(states.any { it is MariaDbRuntimeRepository.State.Installing })
        assertTrue(states.last() is MariaDbRuntimeRepository.State.Ready)
    }

    @Test
    fun packagingArchiveIsRecoveredToPersistentStorageAfterTemporaryCacheIsCleared() = runBlocking {
        val archive = runtimeZip()
        val downloader = FakeDownloader(archive)
        val cacheDir = temporaryFolder.newFolder("temporary-downloads")
        val filesDir = temporaryFolder.newFolder("persistent-files")
        val repository = repository(archive, downloader, cacheDir = cacheDir, filesDir = filesDir)
        val installDir = File(filesDir, "runtimes/mariadb/${MariaDbRuntimeRepository.EXPECTED_VERSION}")

        repository.requireInstalled(installDir)
        val persistentArchive = File(
            filesDir,
            "runtimes/mariadb/archives/${MariaDbRuntimeRepository.EXPECTED_VERSION}.zip",
        )
        assertTrue(persistentArchive.isFile)
        assertTrue(cacheDir.listFiles().orEmpty().isEmpty())
        assertTrue(persistentArchive.delete())

        val recovered = repository.requireArchiveForPackaging()

        assertEquals(persistentArchive.canonicalFile, recovered.canonicalFile)
        assertEquals(archive.size.toLong(), recovered.length())
        assertEquals(2, downloader.calls)
        assertTrue(installDir.resolve("runtime.json").isFile)
        assertTrue(repository.state.value is MariaDbRuntimeRepository.State.Ready)
    }

    @Test
    fun packagingArchiveRejectsZipMissingRequiredRuntimeEntries() = runBlocking {
        val archive = runtimeZip(includeCharsets = false)
        val repository = repository(archive)

        val error = runCatching { repository.requireArchiveForPackaging() }
            .exceptionOrNull() ?: throw AssertionError("expected failure")

        assertTrue(error.message.orEmpty().contains("mysql_charsets.zip"))
    }

    @Test
    fun packagingArchiveRejectsPathTraversalEntries() = runBlocking {
        val archive = runtimeZip(extraEntry = "../escape")
        val repository = repository(archive)

        val error = runCatching { repository.requireArchiveForPackaging() }
            .exceptionOrNull() ?: throw AssertionError("expected failure")

        assertTrue(error.message.orEmpty().contains("越界"))
    }

    @Test
    fun cachedRuntimeRequiresExecutableMariaDbEntry() {
        val archive = runtimeZip()
        val repository = repository(archive)
        val installDir = temporaryFolder.newFolder("executable-marker")
        val installed = repository.requireInstalled(installDir)

        assertTrue(installed.executable.setExecutable(false, true))

        assertTrue(repository.installedOrNull(installDir) == null)
    }

    @Test
    fun rejectsWrongSizeDigestMissingFilesAndPathTraversal() {
        val valid = runtimeZip()
        val cases = listOf(
            repository(valid, expectedSize = valid.size.toLong() + 1L) to "大小",
            repository(valid, expectedSha256 = "0".repeat(64)) to "SHA-256",
            repository(runtimeZip(includeCharsets = false)) to "mysql_charsets.zip",
            repository(runtimeZip(extraEntry = "../escape")) to "越界",
        )

        cases.forEachIndexed { index, (repository, expectedMessage) ->
            val error = runCatching {
                repository.requireInstalled(temporaryFolder.newFolder("invalid-$index"))
            }.exceptionOrNull() ?: throw AssertionError("expected failure")
            assertTrue(error.message.orEmpty(), error.message.orEmpty().contains(expectedMessage, ignoreCase = true))
        }
    }

    @Test
    fun cancellationClosesResponseAndDoesNotPublishPartialRuntime() {
        val archive = runtimeZip()
        val downloader = BlockingDownloader(archive)
        val installDir = temporaryFolder.newFolder("cancelled")
        val repository = repository(archive, downloader)
        val worker = Thread { runCatching { repository.requireInstalled(installDir) } }.also { it.start() }

        downloader.awaitOpened()
        repository.cancel()
        worker.join(2_000L)

        assertTrue(downloader.closed)
        assertTrue(repository.state.value is MariaDbRuntimeRepository.State.Cancelled)
        assertFalse(installDir.resolve("runtime.json").exists())
    }

    @Test
    fun cancellationRequestedWhileWaitingForInstallLockIsNotCleared() {
        val archive = runtimeZip()
        val installDir = temporaryFolder.newFolder("queued-cancel")
        val firstDownloader = BlockingDownloader(archive)
        val first = repository(archive, firstDownloader)
        val queuedDownloader = FakeDownloader(archive)
        val queued = repository(archive, queuedDownloader)
        val firstWorker = Thread { runCatching { first.requireInstalled(installDir) } }.also { it.start() }
        firstDownloader.awaitOpened()
        val queuedWorker = Thread { runCatching { queued.requireInstalled(installDir) } }.also { it.start() }
        val deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(2)
        while (queuedWorker.state != Thread.State.BLOCKED && System.nanoTime() < deadline) Thread.yield()
        assertEquals(Thread.State.BLOCKED, queuedWorker.state)

        queued.cancel()
        first.cancel()
        firstWorker.join(2_000L)
        queuedWorker.join(2_000L)

        assertEquals(0, queuedDownloader.calls)
        assertTrue(queued.state.value is MariaDbRuntimeRepository.State.Cancelled)
    }

    @Test
    fun cancellationBeforePublishingDoesNotInstallRuntime() {
        val archive = runtimeZip()
        val installDir = temporaryFolder.newFolder("cancel-before-publish")
        val repository = repository(archive)

        val error = runCatching {
            repository.requireInstalled(installDir) { state ->
                if (state is MariaDbRuntimeRepository.State.Installing) repository.cancel()
            }
        }.exceptionOrNull()

        assertTrue(error is MariaDbRuntimeRepository.DownloadCancelledException)
        assertTrue(repository.state.value is MariaDbRuntimeRepository.State.Cancelled)
        assertFalse(installDir.resolve("runtime.json").exists())
    }

    @Test
    fun cancelledGenerationCannotPublishAfterImmediateRetry() {
        val archive = runtimeZip()
        val downloader = GenerationBlockingDownloader(archive)
        val installDir = temporaryFolder.newFolder("generation-isolation")
        val repository = repository(archive, downloader)
        val publishedStates = mutableListOf<MariaDbRuntimeRepository.State>()

        val cancelledAttempt = Thread {
            runCatching { repository.requireInstalled(installDir, publishedStates::add) }
        }.also { it.start() }
        downloader.awaitFirstOpened()

        repository.cancel()
        val retryAttempt = Thread {
            runCatching { repository.requireInstalled(installDir, publishedStates::add) }
        }.also { it.start() }
        downloader.releaseFirst()

        cancelledAttempt.join(2_000L)
        retryAttempt.join(2_000L)

        assertTrue(downloader.awaitSecondOpened())
        assertEquals(2, downloader.calls)
        assertEquals(1, publishedStates.count { it is MariaDbRuntimeRepository.State.Ready })
        assertTrue(repository.state.value is MariaDbRuntimeRepository.State.Ready)
        assertTrue(installDir.resolve("runtime.json").isFile)
    }

    @Test
    fun cancelReturningPreventsQueuedGenerationStateAndObserverDispatch() {
        val archive = runtimeZip()
        val observerDispatchReached = CountDownLatch(1)
        val releaseObserverDispatch = CountDownLatch(1)
        val observedStates = mutableListOf<MariaDbRuntimeRepository.State>()
        val repository = repository(
            archive = archive,
            beforeObserverDispatch = { state ->
                if (state is MariaDbRuntimeRepository.State.Downloading) {
                    observerDispatchReached.countDown()
                    check(releaseObserverDispatch.await(2, TimeUnit.SECONDS))
                }
            },
        )
        val worker = Thread {
            runCatching {
                repository.requireInstalled(temporaryFolder.newFolder("cancel-queued-emit"), observedStates::add)
            }
        }.also { it.start() }

        assertTrue(observerDispatchReached.await(2, TimeUnit.SECONDS))
        repository.cancel()
        releaseObserverDispatch.countDown()
        worker.join(2_000L)

        assertTrue(repository.state.value is MariaDbRuntimeRepository.State.Cancelled)
        assertFalse(observedStates.any { it is MariaDbRuntimeRepository.State.Downloading })
    }

    @Test
    fun failedPublishRestoresPreviousInstalledRuntime() {
        val installDir = temporaryFolder.newFolder("rollback")
        val previousLibrary = installDir.resolve("libmariadbd-10.11.4.so").apply { writeText("previous") }
        installDir.resolve("mysql_res.zip").writeText("previous")
        installDir.resolve("mysql_charsets.zip").writeText("previous")
        installDir.resolve("runtime.json").writeText("stale")
        val archive = runtimeZip()

        val error = runCatching {
            MariaDbRuntimeInstaller.install(
                archive = temporaryFolder.newFile("runtime.zip").apply { writeBytes(archive) },
                target = installDir,
                identity = MariaDbRuntimeInstaller.Identity("test", sha256(archive), archive.size.toLong()),
                publish = { _, _ -> error("publish failed") },
            )
        }.exceptionOrNull()

        assertTrue(error?.message.orEmpty().contains("publish failed"))
        assertEquals("previous", previousLibrary.readText())
    }

    @Test
    fun publishThatCreatesTargetThenFailsRestoresPreviousRuntime() {
        val installDir = previousRuntime("publish-created-target")
        val archive = runtimeZip()

        val error = runCatching {
            MariaDbRuntimeInstaller.install(
                archive = temporaryFolder.newFile("publish-created-target.zip").apply { writeBytes(archive) },
                target = installDir,
                identity = MariaDbRuntimeInstaller.Identity("test", sha256(archive), archive.size.toLong()),
                publish = { staging, target ->
                    check(staging.renameTo(target))
                    error("publish failed after target creation")
                },
            )
        }.exceptionOrNull()

        assertTrue(error?.message.orEmpty().contains("target creation"))
        assertEquals("previous", installDir.resolve(MariaDbRuntimeInstaller.LIBRARY_NAME).readText())
    }

    @Test
    fun failedPostPublishValidationRestoresPreviousRuntime() {
        val installDir = previousRuntime("post-validation")
        val archive = runtimeZip()

        val error = runCatching {
            MariaDbRuntimeInstaller.install(
                archive = temporaryFolder.newFile("post-validation.zip").apply { writeBytes(archive) },
                target = installDir,
                identity = MariaDbRuntimeInstaller.Identity("test", sha256(archive), archive.size.toLong()),
                publish = { staging, target ->
                    check(staging.renameTo(target))
                    target.resolve(MariaDbRuntimeInstaller.LIBRARY_NAME).setExecutable(false, true)
                },
            )
        }.exceptionOrNull()

        assertTrue(error?.message.orEmpty().contains("marker"))
        assertEquals("previous", installDir.resolve(MariaDbRuntimeInstaller.LIBRARY_NAME).readText())
    }

    private fun repository(
        archive: ByteArray = runtimeZip(),
        downloader: MariaDbRuntimeRepository.Downloader = FakeDownloader(archive),
        runtimeUrl: String = "https://example.test/mariadb-10.11.4.zip",
        expectedSize: Long = archive.size.toLong(),
        expectedSha256: String = sha256(archive),
        beforeObserverDispatch: (MariaDbRuntimeRepository.State) -> Unit = {},
        cacheDir: File = temporaryFolder.newFolder(),
        filesDir: File = temporaryFolder.newFolder(),
    ) = MariaDbRuntimeRepository(
        cacheDir = cacheDir,
        filesDir = filesDir,
        runtimeUrl = runtimeUrl,
        downloader = downloader,
        expectedSize = expectedSize,
        expectedSha256 = expectedSha256,
        beforeObserverDispatch = beforeObserverDispatch,
    )

    private class FakeDownloader(private val bytes: ByteArray) : MariaDbRuntimeRepository.Downloader {
        var calls = 0

        override fun open(url: String, connectTimeoutMs: Int, readTimeoutMs: Int): MariaDbRuntimeRepository.Response {
            calls++
            return MariaDbRuntimeRepository.Response(200, bytes.size.toLong(), ByteArrayInputStream(bytes))
        }
    }

    private class BlockingDownloader(private val bytes: ByteArray) : MariaDbRuntimeRepository.Downloader {
        private val opened = java.util.concurrent.CountDownLatch(1)
        @Volatile var closed = false

        override fun open(url: String, connectTimeoutMs: Int, readTimeoutMs: Int): MariaDbRuntimeRepository.Response {
            opened.countDown()
            return MariaDbRuntimeRepository.Response(200, bytes.size.toLong(), object : java.io.InputStream() {
                override fun read(): Int {
                    while (!closed) Thread.yield()
                    return -1
                }
            }) { closed = true }
        }

        fun awaitOpened() = check(opened.await(2, java.util.concurrent.TimeUnit.SECONDS))
    }

    private class GenerationBlockingDownloader(private val bytes: ByteArray) : MariaDbRuntimeRepository.Downloader {
        private val firstOpened = CountDownLatch(1)
        private val releaseFirst = CountDownLatch(1)
        private val secondOpened = CountDownLatch(1)
        @Volatile var calls = 0

        override fun open(url: String, connectTimeoutMs: Int, readTimeoutMs: Int): MariaDbRuntimeRepository.Response {
            val call = ++calls
            if (call == 1) {
                firstOpened.countDown()
                return MariaDbRuntimeRepository.Response(200, bytes.size.toLong(), object : java.io.InputStream() {
                    private var offset = 0

                    override fun read(): Int {
                        releaseFirst.await()
                        return if (offset < bytes.size) bytes[offset++].toInt() and 0xff else -1
                    }
                })
            }
            secondOpened.countDown()
            return MariaDbRuntimeRepository.Response(200, bytes.size.toLong(), ByteArrayInputStream(bytes))
        }

        fun awaitFirstOpened() = check(firstOpened.await(2, TimeUnit.SECONDS))

        fun releaseFirst() = releaseFirst.countDown()

        fun awaitSecondOpened() = secondOpened.await(2, TimeUnit.SECONDS)
    }

    private fun previousRuntime(name: String): File = temporaryFolder.newFolder(name).apply {
        resolve(MariaDbRuntimeInstaller.LIBRARY_NAME).writeText("previous")
        resolve(MariaDbRuntimeInstaller.SYSTEM_TABLES_NAME).writeText("previous")
        resolve(MariaDbRuntimeInstaller.CHARSETS_NAME).writeText("previous")
        resolve("runtime.json").writeText("stale")
    }

    private fun runtimeZip(includeCharsets: Boolean = true, extraEntry: String? = null): ByteArray =
        java.io.ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                fun entry(name: String, bytes: ByteArray) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(bytes)
                    zip.closeEntry()
                }
                entry("libmariadbd-10.11.4.so", byteArrayOf(1, 2, 3))
                entry("mysql_res.zip", byteArrayOf(4, 5, 6))
                if (includeCharsets) entry("mysql_charsets.zip", byteArrayOf(7, 8, 9))
                extraEntry?.let { entry(it, byteArrayOf(10)) }
            }
        }.toByteArray()

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { "%02x".format(it) }
}
