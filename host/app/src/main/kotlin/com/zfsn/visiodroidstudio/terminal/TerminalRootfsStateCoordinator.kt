package com.zfsn.visiodroidstudio.terminal

import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Job

class TerminalRootfsStateCoordinator {
    private val stateLock = Any()
    private val generation = AtomicLong(0)

    fun nextGeneration(): Long = synchronized(stateLock) { generation.incrementAndGet() }

    fun nextGeneration(block: (Long) -> Unit): Long = synchronized(stateLock) {
        generation.incrementAndGet().also(block)
    }

    fun currentGeneration(): Long = generation.get()

    fun runIfCurrent(
        expectedGeneration: Long,
        publisherJob: Job? = null,
        allowCommittedCancellation: Boolean = false,
        block: () -> Unit,
    ): Boolean = synchronized(stateLock) {
        if (generation.get() != expectedGeneration) return@synchronized false
        if (publisherJob != null && !publisherJob.isActive && !allowCommittedCancellation) return@synchronized false
        block()
        true
    }
}
