package com.zfsn.visiodroidstudio.terminal

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object TerminalEnvironmentOperationCoordinator {
    private val mutex = Mutex()
    suspend fun <T> withOperation(block: suspend () -> T): T = mutex.withLock { block() }
}
