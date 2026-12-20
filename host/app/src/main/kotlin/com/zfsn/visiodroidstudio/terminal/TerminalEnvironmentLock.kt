package com.zfsn.visiodroidstudio.terminal

import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

class TerminalEnvironmentLock(private val paths: TerminalPaths) {
    fun <T> withLock(block: () -> T): T = PROCESS_MUTEX.withLock {
        val depth = LOCK_DEPTH.get() ?: 0
        if (depth > 0) {
            LOCK_DEPTH.set(depth + 1)
            try { return@withLock block() } finally { LOCK_DEPTH.set(depth) }
        }
        paths.terminalRoot.mkdirs()
        require(paths.terminalRoot.isDirectory && !Files.isSymbolicLink(paths.terminalRoot.toPath())) { "Terminal root is unsafe" }
        if (Files.isSymbolicLink(paths.environmentLock.toPath())) throw SecurityException("Terminal environment lock is unsafe")
        FileChannel.open(paths.environmentLock.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
            channel.lock().use {
                LOCK_DEPTH.set(1)
                try { block() } finally { LOCK_DEPTH.set(0) }
            }
        }
    }

    companion object {
        private val PROCESS_MUTEX = ReentrantLock(true)
        private val LOCK_DEPTH = ThreadLocal.withInitial { 0 }
    }
}
