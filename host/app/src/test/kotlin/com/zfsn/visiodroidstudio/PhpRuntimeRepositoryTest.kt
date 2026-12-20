package com.zfsn.visiodroidstudio

import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PhpRuntimeRepositoryTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun downloadsValidatedRuntimeAndReusesCache() {
        val archive = runtimeZip()
        val downloader = FakeDownloader(archive)
        val repository = PhpRuntimeRepository(temporaryFolder.root, downloader, expectedSha256 = sha256(archive))

        val first = repository.requirePrepared()
        val second = repository.requirePrepared()

        assertEquals(first, second)
        assertArrayEquals(archive, first.readBytes())
        assertEquals(1, downloader.calls)
        assertTrue(repository.metadataFile.readText().contains(sha256(archive)))
        assertTrue(repository.metadataFile.readText().contains("\"schema\""))
        assertTrue(repository.metadataFile.readText().contains("\"archiveLength\""))
    }

    @Test
    fun rejectsOversizedEmptyNon2xxUnreadableAndUnsafeArchives() {
        listOf(
            ByteArray(0) to "为空",
            "not zip".toByteArray() to "ZIP",
            runtimeZip("../escape") to "越界"
        ).forEach { (payload, expected) ->
            val repository = PhpRuntimeRepository(temporaryFolder.newFolder(), FakeDownloader(payload), expectedSha256 = sha256(payload))
            val error: Throwable = runCatching { repository.requireRuntime() }.exceptionOrNull()
                ?: throw AssertionError("expected failure")
            assertTrue(error.message.orEmpty(), error.message.orEmpty().contains(expected, ignoreCase = true))
        }
        val archive = runtimeZip()
        listOf(
            FakeDownloader(archive, statusCode = 404) to "HTTP",
            FakeDownloader(archive, contentLength = PhpRuntimeRepository.MAX_BYTES + 1) to "64 MiB"
        ).forEach { (downloader, expected) ->
            val repository = PhpRuntimeRepository(temporaryFolder.newFolder(), downloader, expectedSha256 = sha256(archive))
            val error: Throwable = runCatching { repository.requireRuntime() }.exceptionOrNull()
                ?: throw AssertionError("expected failure")
            assertTrue(error.message.orEmpty(), error.message.orEmpty().contains(expected, ignoreCase = true))
        }
    }

    @Test
    fun rejectsMissingRuntimeStructureAndDigestMismatch() {
        val incomplete = runtimeZip("lib/other.so")
        val missing = PhpRuntimeRepository(temporaryFolder.newFolder(), FakeDownloader(incomplete), expectedSha256 = sha256(incomplete))
        assertTrue(runCatching { missing.requireRuntime() }.exceptionOrNull()?.message.orEmpty().contains("libandroid-support.so"))

        val mismatch = PhpRuntimeRepository(temporaryFolder.newFolder(), FakeDownloader(runtimeZip()), expectedSha256 = "0".repeat(64))
        assertTrue(runCatching { mismatch.requireRuntime() }.exceptionOrNull()?.message.orEmpty().contains("SHA-256"))
    }

    @Test
    fun cancellationAndFailedRefreshPreservePublishedCache() {
        val archive = runtimeZip()
        val cache = temporaryFolder.newFolder()
        val good = PhpRuntimeRepository(cache, FakeDownloader(archive), expectedSha256 = sha256(archive))
        val published = good.requirePrepared()
        val original = published.readBytes()

        good.invalidateMetadataForTest()
        val failing = PhpRuntimeRepository(cache, FakeDownloader("broken".toByteArray()), expectedSha256 = sha256(archive))
        runCatching { failing.requirePrepared() }
        assertArrayEquals(original, published.readBytes())

        val cancelled = PhpRuntimeRepository(temporaryFolder.newFolder(), FakeDownloader(archive), expectedSha256 = sha256(archive))
        val error = runCatching { cancelled.requireRuntime(isCancelled = { true }) }.exceptionOrNull()
        assertTrue(error is PhpRuntimeRepository.DownloadCancelledException)
        assertFalse(cancelled.runtimeFile.exists())
        assertTrue(cancelled.state.value is PhpRuntimeRepository.State.Cancelled)
    }

    @Test
    fun cancelDisconnectsActiveResponseAndKeepsPreviousBundle() {
        val archive = runtimeZip()
        val downloader = BlockingDownloader(archive)
        val repository = PhpRuntimeRepository(temporaryFolder.newFolder(), downloader, expectedSha256 = sha256(archive))
        val worker = Thread { runCatching { repository.requirePrepared() } }.also { it.start() }
        downloader.awaitOpened()
        repository.cancel()
        worker.join(2_000)
        assertTrue(downloader.closed)
        assertTrue(repository.state.value is PhpRuntimeRepository.State.Cancelled)
    }

    @Test
    fun recoversPublishedBundleWhenActivePointerReferencesMissingBundle() {
        val archive = runtimeZip()
        val cache = temporaryFolder.newFolder()
        val repository = PhpRuntimeRepository(cache, FakeDownloader(archive), expectedSha256 = sha256(archive))
        val published = repository.requirePrepared()
        File(cache, "active").writeText("bundle-missing")

        val recovered = PhpRuntimeRepository(cache, FakeDownloader(ByteArray(0)), expectedSha256 = sha256(archive))
            .cachedRuntimeOrNull()

        assertEquals(published.canonicalFile, recovered?.canonicalFile)
        assertEquals(published.parentFile.name, File(cache, "active").readText())
    }

    @Test
    fun removesOrphanAndFailedStagingBundles() {
        val archive = runtimeZip()
        val cache = temporaryFolder.newFolder()
        val bundles = File(cache, "bundles").apply { mkdirs() }
        File(bundles, ".bundle-orphan.staging").apply { mkdirs(); File(this, "partial").writeText("x") }

        val repository = PhpRuntimeRepository(cache, FakeDownloader("broken".toByteArray()), expectedSha256 = sha256(archive))
        runCatching { repository.requirePrepared() }

        assertTrue(bundles.listFiles().orEmpty().none { it.name.endsWith(".staging") })
    }

    private class BlockingDownloader(private val bytes: ByteArray) : PhpRuntimeRepository.Downloader {
        private val opened = java.util.concurrent.CountDownLatch(1)
        @Volatile var closed = false
        override fun open(url: String, connectTimeoutMs: Int, readTimeoutMs: Int): PhpRuntimeRepository.Response {
            opened.countDown()
            return PhpRuntimeRepository.Response(200, bytes.size.toLong(), object : java.io.InputStream() {
                override fun read(): Int {
                    while (!closed) Thread.yield()
                    return -1
                }
            }) { closed = true }
        }
        fun awaitOpened() = check(opened.await(2, java.util.concurrent.TimeUnit.SECONDS))
    }

    private class FakeDownloader(
        private val bytes: ByteArray,
        private val statusCode: Int = 200,
        private val contentLength: Long = bytes.size.toLong()
    ) : PhpRuntimeRepository.Downloader {
        var calls = 0
        override fun open(url: String, connectTimeoutMs: Int, readTimeoutMs: Int): PhpRuntimeRepository.Response {
            calls++
            assertEquals(PhpRuntimeRepository.RUNTIME_URL, url)
            assertTrue(connectTimeoutMs > 0)
            assertTrue(readTimeoutMs > 0)
            return PhpRuntimeRepository.Response(statusCode, contentLength, ByteArrayInputStream(bytes))
        }
    }

    private fun runtimeZip(entryName: String = "lib/libandroid-support.so"): ByteArray =
        java.io.ByteArrayOutputStream().also { output ->
            ZipOutputStream(output).use { zip ->
                zip.putNextEntry(ZipEntry(entryName))
                zip.write(byteArrayOf(1, 2, 3))
                zip.closeEntry()
            }
        }.toByteArray()

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { "%02x".format(it) }
}
