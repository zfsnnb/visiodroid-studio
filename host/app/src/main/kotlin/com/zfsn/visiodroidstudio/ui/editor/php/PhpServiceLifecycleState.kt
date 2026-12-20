package com.zfsn.visiodroidstudio.ui.editor.php

internal class PhpServiceLifecycleState {
    private val lock = Object()
    private var pendingStarts = 0
    private var serviceActive = false
    private var workers = 0
    private var processes = 0

    fun startRequested() {
        synchronized(lock) { pendingStarts++ }
    }

    fun startRequestFailed() {
        synchronized(lock) {
            if (pendingStarts > 0) pendingStarts--
            lock.notifyAll()
        }
    }

    fun serviceStarted() {
        synchronized(lock) {
            if (pendingStarts > 0) pendingStarts--
            serviceActive = true
            lock.notifyAll()
        }
    }

    fun serviceStopped() {
        synchronized(lock) {
            serviceActive = false
            pendingStarts = 0
            lock.notifyAll()
        }
    }

    fun workerStarted() {
        synchronized(lock) { workers++ }
    }

    fun workerStopped() {
        synchronized(lock) {
            if (workers > 0) workers--
            lock.notifyAll()
        }
    }

    fun processStarted() {
        synchronized(lock) { processes++ }
    }

    fun processStopped() {
        synchronized(lock) {
            if (processes > 0) processes--
            lock.notifyAll()
        }
    }

    fun awaitStopped(timeoutMs: Long): Boolean = synchronized(lock) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!isStopped()) {
            val remaining = deadline - System.currentTimeMillis()
            if (remaining <= 0L) return@synchronized false
            lock.wait(remaining)
        }
        true
    }

    private fun isStopped(): Boolean =
        pendingStarts == 0 && !serviceActive && workers == 0 && processes == 0
}
