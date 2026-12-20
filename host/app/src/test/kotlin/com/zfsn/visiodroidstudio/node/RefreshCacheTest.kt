package com.zfsn.visiodroidstudio.node

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class RefreshCacheTest {
    @Test
    fun ordinaryReadsReuseTheCachedValue() = runBlocking {
        val cache = RefreshCache<String>()
        val loads = AtomicInteger()

        assertEquals("value", cache.get(forceRefresh = false) { loads.incrementAndGet(); "value" })
        assertEquals("value", cache.get(forceRefresh = false) { loads.incrementAndGet(); "other" })
        assertEquals(1, loads.get())
    }

    @Test
    fun concurrentForcedRefreshesShareOneLoad() = runBlocking {
        val cache = RefreshCache<String>()
        val loadStarted = CompletableDeferred<Unit>()
        val releaseLoad = CompletableDeferred<Unit>()
        val loads = AtomicInteger()
        val loader: suspend () -> String = {
            loads.incrementAndGet()
            loadStarted.complete(Unit)
            withTimeout(2_000) { releaseLoad.await() }
            "ready"
        }

        val first = async { cache.get(forceRefresh = true, loader) }
        withTimeout(2_000) { loadStarted.await() }
        val second = async(start = CoroutineStart.UNDISPATCHED) { cache.get(forceRefresh = true, loader) }
        releaseLoad.complete(Unit)

        assertEquals("ready", withTimeout(2_000) { first.await() })
        assertEquals("ready", withTimeout(2_000) { second.await() })
        assertEquals(1, loads.get())
    }

    @Test
    fun invalidationDuringLoadRejectsTheOldResult() = runBlocking {
        val cache = RefreshCache<String>()
        val firstLoadStarted = CompletableDeferred<Unit>()
        val releaseFirstLoad = CompletableDeferred<Unit>()
        val loads = AtomicInteger()

        val result = async {
            cache.get(forceRefresh = true) {
                when (loads.incrementAndGet()) {
                    1 -> {
                        firstLoadStarted.complete(Unit)
                        withTimeout(2_000) { releaseFirstLoad.await() }
                        "stale"
                    }
                    else -> "fresh"
                }
            }
        }
        withTimeout(2_000) { firstLoadStarted.await() }
        cache.invalidate()
        releaseFirstLoad.complete(Unit)

        assertEquals("fresh", withTimeout(2_000) { result.await() })
        assertEquals(2, loads.get())
        assertEquals("fresh", cache.get(forceRefresh = false) { error("cache miss") })
    }

    @Test
    fun explicitUpdateWinsOverAnOlderLoad() = runBlocking {
        val cache = RefreshCache<String>()
        val loadStarted = CompletableDeferred<Unit>()
        val releaseLoad = CompletableDeferred<Unit>()
        val result = async {
            cache.get(forceRefresh = false) {
                loadStarted.complete(Unit)
                withTimeout(2_000) { releaseLoad.await() }
                "stale"
            }
        }

        withTimeout(2_000) { loadStarted.await() }
        cache.update("installed")
        releaseLoad.complete(Unit)

        assertEquals("installed", withTimeout(2_000) { result.await() })
        assertEquals("installed", cache.get(forceRefresh = false) { error("cache miss") })
    }

    @Test
    fun explicitUpdateIsReturnedAndCached() = runBlocking {
        val cache = RefreshCache<String>()

        assertEquals("installed", cache.update("installed"))
        assertEquals("installed", cache.get(forceRefresh = false) { error("cache miss") })
    }

    @Test
    fun repeatedInvalidationFailsInsteadOfReturningASecondStaleValue() = runBlocking {
        val cache = RefreshCache<String>()
        val loads = AtomicInteger()

        val failure = runCatching {
            cache.get(forceRefresh = true) {
                val count = loads.incrementAndGet()
                cache.invalidate()
                "load-$count"
            }
        }.exceptionOrNull()

        assertEquals("Refresh invalidated during 2 consecutive loads", failure?.message)
        assertEquals(2, loads.get())
        assertEquals("recovered", cache.get(forceRefresh = false) { "recovered" })
    }

    @Test
    fun concurrentRefreshesShareOneFailedLoad() = runBlocking {
        val cache = RefreshCache<String>()
        val loadStarted = CompletableDeferred<Unit>()
        val releaseLoad = CompletableDeferred<Unit>()
        val failure = IllegalStateException("scan failed")
        val loads = AtomicInteger()
        val loader: suspend () -> String = {
            loads.incrementAndGet()
            loadStarted.complete(Unit)
            withTimeout(2_000) { releaseLoad.await() }
            throw failure
        }

        val first = async { runCatching { cache.get(forceRefresh = true, loader) }.exceptionOrNull() }
        withTimeout(2_000) { loadStarted.await() }
        val second = async(start = CoroutineStart.UNDISPATCHED) {
            runCatching { cache.get(forceRefresh = true, loader) }.exceptionOrNull()
        }
        releaseLoad.complete(Unit)

        val firstFailure = withTimeout(2_000) { first.await() }
        val secondFailure = withTimeout(2_000) { second.await() }
        assertEquals(failure::class, firstFailure?.let { it::class })
        assertEquals(failure.message, firstFailure?.message)
        assertEquals(failure::class, secondFailure?.let { it::class })
        assertEquals(failure.message, secondFailure?.message)
        assertEquals(1, loads.get())
        assertEquals("recovered", cache.get(forceRefresh = false) { loads.incrementAndGet(); "recovered" })
        assertEquals(2, loads.get())
    }

    @Test
    fun cancelledSharedLoadIsClearedForTheNextRead() = runBlocking {
        val cache = RefreshCache<String>()
        val loads = AtomicInteger()

        val failure = runCatching {
            cache.get(forceRefresh = true) {
                loads.incrementAndGet()
                throw CancellationException("loader cancelled")
            }
        }.exceptionOrNull()

        assertEquals("loader cancelled", failure?.message)
        assertEquals("recovered", cache.get(forceRefresh = false) { loads.incrementAndGet(); "recovered" })
        assertEquals(2, loads.get())
    }

    @Test
    fun cancellingTheFirstWaiterDoesNotCancelTheSharedLoad() = runBlocking {
        val cache = RefreshCache<String>()
        val loadStarted = CompletableDeferred<Unit>()
        val releaseLoad = CompletableDeferred<Unit>()
        val loads = AtomicInteger()
        val loader: suspend () -> String = {
            loads.incrementAndGet()
            loadStarted.complete(Unit)
            withTimeout(2_000) { releaseLoad.await() }
            "ready"
        }

        val first = async { cache.get(forceRefresh = true, loader) }
        withTimeout(2_000) { loadStarted.await() }
        val second = async(start = CoroutineStart.UNDISPATCHED) { cache.get(forceRefresh = true, loader) }
        first.cancelAndJoin()
        releaseLoad.complete(Unit)

        assertEquals("ready", withTimeout(2_000) { second.await() })
        assertEquals(1, loads.get())
    }

    @Test
    fun failedLoadIsClearedAfterItsOnlyWaiterCancels() = runBlocking {
        val cache = RefreshCache<String>()
        val loadStarted = CompletableDeferred<Unit>()
        val releaseLoad = CompletableDeferred<Unit>()
        val loadFinished = CompletableDeferred<Unit>()
        val loads = AtomicInteger()
        val waiter = async {
            cache.get(forceRefresh = true) {
                currentCoroutineContext()[Job]?.invokeOnCompletion { loadFinished.complete(Unit) }
                loads.incrementAndGet()
                loadStarted.complete(Unit)
                withTimeout(2_000) { releaseLoad.await() }
                error("background failure")
            }
        }

        withTimeout(2_000) { loadStarted.await() }
        waiter.cancelAndJoin()
        releaseLoad.complete(Unit)
        withTimeout(2_000) { loadFinished.await() }

        assertEquals("recovered", cache.get(forceRefresh = false) { loads.incrementAndGet(); "recovered" })
        assertEquals(2, loads.get())
    }

    @Test
    fun cancellingTheOnlyWaiterCancelsAndClearsTheDetachedLoad() = runBlocking {
        val cache = RefreshCache<String>()
        val loadStarted = CompletableDeferred<Unit>()
        val releaseLoad = CompletableDeferred<Unit>()
        val loadCancelled = CompletableDeferred<Unit>()
        val loads = AtomicInteger()
        val waiter = async {
            cache.get(forceRefresh = true) {
                loads.incrementAndGet()
                loadStarted.complete(Unit)
                try {
                    releaseLoad.await()
                    "stale"
                } finally {
                    loadCancelled.complete(Unit)
                }
            }
        }

        withTimeout(2_000) { loadStarted.await() }
        waiter.cancelAndJoin()
        withTimeout(2_000) { loadCancelled.await() }

        assertEquals("recovered", cache.get(forceRefresh = false) { loads.incrementAndGet(); "recovered" })
        assertEquals(2, loads.get())
    }

    @Test
    fun completedLoadRemainsCachedAfterItsWaiterFinishes() = runBlocking {
        val cache = RefreshCache<String>()
        val loads = AtomicInteger()

        assertEquals("ready", cache.get(forceRefresh = true) { loads.incrementAndGet(); "ready" })
        assertEquals("ready", cache.get(forceRefresh = false) { loads.incrementAndGet(); "other" })
        assertEquals(1, loads.get())
    }
}
