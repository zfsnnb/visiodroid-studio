package com.zfsn.visiodroidstudio.ui.editor.database

internal class PhpOperationCoordinator(
    private val operationGate: Any,
    private val stateGate: Any,
) {
    fun <T> runIfCurrent(isCurrent: () -> Boolean, operation: () -> T): T? = synchronized(operationGate) {
        if (!synchronized(stateGate) { isCurrent() }) return@synchronized null
        operation()
    }
}
