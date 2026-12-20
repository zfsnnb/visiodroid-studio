package com.zfsn.visiodroidstudio.node

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext

internal class RefreshCache<T : Any> {
    private class InFlight<T>(val generation: Long) {
        lateinit var result: Deferred<T>
        var completedValue: T? = null
        var waiters: Int = 0
    }

    private val stateLock = Any()
    private var generation = 0L
    private var cachedValue: T? = null
    private var inFlight: InFlight<T>? = null

    suspend fun get(forceRefresh: Boolean, loader: suspend () -> T): T {
        repeat(2) { attempt ->
            val callerContext = currentCoroutineContext()
            val flight = synchronized(stateLock) {
                if (!forceRefresh) cachedValue?.let { return it }
                val currentGeneration = generation
                val selected = inFlight?.takeIf {
                    it.generation == currentGeneration && !it.result.isCompleted
                }
                    ?: InFlight<T>(currentGeneration).also { created ->
                        created.result = CoroutineScope(callerContext.minusKey(Job)).async {
                            loader().also { value ->
                                synchronized(stateLock) { created.completedValue = value }
                            }
                        }
                        inFlight = created
                        created.result.invokeOnCompletion { error ->
                            synchronized(stateLock) {
                                if (inFlight === created) {
                                    if (error == null && created.generation == generation) {
                                        cachedValue = created.completedValue
                                        generation++
                                    }
                                    inFlight = null
                                }
                            }
                        }
                    }
                selected.waiters++
                selected
            }
            val loaded = try {
                flight.result.await()
            } catch (error: Throwable) {
                if (error is CancellationException && !flight.result.isCancelled) throw error
                synchronized(stateLock) {
                    if (inFlight === flight && flight.result.isCompleted) {
                        inFlight = null
                    }
                }
                throw error
            } finally {
                releaseWaiter(flight)
            }
            val result = synchronized(stateLock) {
                cachedValue?.takeIf { generation != flight.generation } ?: when {
                    flight.generation == generation -> {
                        cachedValue = loaded
                        generation++
                        if (inFlight === flight) inFlight = null
                        loaded
                    }
                    else -> null
                }
            }
            if (result != null) return result
            if (attempt == 1) {
                error("Refresh invalidated during 2 consecutive loads")
            }
        }
        error("unreachable")
    }

    private fun releaseWaiter(flight: InFlight<T>) {
        val shouldCancel = synchronized(stateLock) {
            flight.waiters--
            if (flight.waiters == 0 && !flight.result.isCompleted) {
                if (inFlight === flight) inFlight = null
                true
            } else {
                false
            }
        }
        if (shouldCancel) flight.result.cancel()
    }

    fun invalidate() {
        synchronized(stateLock) {
            generation++
            cachedValue = null
        }
    }

    fun update(value: T): T {
        synchronized(stateLock) {
            generation++
            cachedValue = value
        }
        return value
    }
}
