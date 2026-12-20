package com.zfsn.visiodroidstudio.ui.editor.php

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadinessWaiterTest {
    @Test
    fun cooperativeCancellationTerminatesReadinessWaitPromptly() {
        val cancelled = AtomicBoolean(false)
        val probeStarted = CountDownLatch(1)
        val completed = CountDownLatch(1)
        var result = true
        val worker = thread {
            result = ReadinessWaiter.waitUntil(
                timeoutMs = 5_000,
                intervalMs = 20,
                shouldContinue = { !cancelled.get() },
                probe = {
                    probeStarted.countDown()
                    false
                },
            )
            completed.countDown()
        }

        assertTrue(probeStarted.await(1, TimeUnit.SECONDS))
        cancelled.set(true)
        assertTrue(completed.await(500, TimeUnit.MILLISECONDS))
        assertFalse(result)
        worker.join(500)
    }
}
