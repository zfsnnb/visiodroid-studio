package com.zfsn.visiodroidstudio.ui.editor.database

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceStopCompletionTest {
    @Test
    fun completionRequiresNoPendingStartAndNoStartingProcessOrWorker() {
        assertFalse(ServiceStopCompletion.isComplete(pendingStarts = 1, starting = false, processAlive = false, workerAlive = false))
        assertFalse(ServiceStopCompletion.isComplete(pendingStarts = 0, starting = true, processAlive = false, workerAlive = false))
        assertFalse(ServiceStopCompletion.isComplete(pendingStarts = 0, starting = false, processAlive = true, workerAlive = false))
        assertFalse(ServiceStopCompletion.isComplete(pendingStarts = 0, starting = false, processAlive = false, workerAlive = true))
        assertTrue(ServiceStopCompletion.isComplete(pendingStarts = 0, starting = false, processAlive = false, workerAlive = false))
    }
}
