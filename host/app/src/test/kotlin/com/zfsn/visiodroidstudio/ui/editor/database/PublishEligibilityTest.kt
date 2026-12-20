package com.zfsn.visiodroidstudio.ui.editor.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PublishEligibilityTest {
    @Test
    fun olderGenerationCannotObserveOrReplaceNewerRunningProcess() {
        val identityA = "A"
        val identityB = "B"
        val oldProcess = "old-process"
        val newProcess = "new-process"
        var runningProcess = oldProcess
        val observedProcesses = mutableListOf<String>()

        val newClaim = PublishEligibility.claim(
            requestGeneration = 2L,
            requestIdentity = identityB,
            currentGeneration = 2L,
            requestedIdentity = identityB,
        ) {
            runningProcess.also(observedProcesses::add)
        }
        runningProcess = newProcess
        val oldClaim = PublishEligibility.claim(
            requestGeneration = 1L,
            requestIdentity = identityA,
            currentGeneration = 2L,
            requestedIdentity = identityB,
        ) {
            runningProcess.also(observedProcesses::add)
        }

        assertEquals(oldProcess, newClaim?.existingProcess)
        assertNull(oldClaim)
        assertEquals(listOf(oldProcess), observedProcesses)
    }
}
