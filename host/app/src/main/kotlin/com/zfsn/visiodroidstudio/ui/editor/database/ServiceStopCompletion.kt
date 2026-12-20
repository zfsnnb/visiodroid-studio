package com.zfsn.visiodroidstudio.ui.editor.database

internal object ServiceStopCompletion {
    fun isComplete(
        pendingStarts: Int,
        starting: Boolean,
        processAlive: Boolean,
        workerAlive: Boolean,
    ): Boolean = pendingStarts == 0 && !starting && !processAlive && !workerAlive
}
