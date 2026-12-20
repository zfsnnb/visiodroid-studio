package com.zfsn.visiodroidstudio.ui.editor.database

import java.util.concurrent.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CancellableReadinessWaitTest {
    @Test
    fun mariaDbWaitChecksCancellationBeforeEveryProbe() {
        var cancellationChecks = 0
        var probes = 0

        assertThrows(CancellationException::class.java) {
            CancellableReadinessWait.await(
                timeoutMs = 1_000,
                intervalMs = 0,
                ensureCurrent = {
                    cancellationChecks += 1
                    if (cancellationChecks == 3) throw CancellationException()
                },
                isReady = { probes += 1; false },
            )
        }

        assertEquals(3, cancellationChecks)
        assertEquals(2, probes)
    }

    @Test
    fun phpWaitChecksCancellationWhileHttpIsStillUnavailable() {
        var cancellationChecks = 0

        assertThrows(SessionStartCancelledException::class.java) {
            CancellableReadinessWait.await(
                timeoutMs = 1_000,
                intervalMs = 0,
                ensureCurrent = {
                    cancellationChecks += 1
                    if (cancellationChecks == 2) throw SessionStartCancelledException()
                },
                isReady = { false },
            )
        }

        assertTrue(cancellationChecks >= 2)
    }
}
