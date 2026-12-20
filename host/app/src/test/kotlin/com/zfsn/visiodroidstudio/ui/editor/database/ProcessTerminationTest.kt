package com.zfsn.visiodroidstudio.ui.editor.database

import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcessTerminationTest {
    @Test
    fun alreadyExitedReturnsSuccessWithoutDestroying() {
        val process = FakeProcess(alive = false)

        assertTrue(ProcessTermination.terminate(process, 10L, 20L))
        assertEquals(emptyList<String>(), process.calls)
    }

    @Test
    fun destroyExitReturnsSuccessWithoutForcing() {
        val process = FakeProcess(alive = true, exitsAfterDestroyWait = true)

        assertTrue(ProcessTermination.terminate(process, 10L, 20L))
        assertEquals(listOf("destroy", "wait:10"), process.calls)
    }

    @Test
    fun aliveAfterDestroyIsForcedAndReturnsSuccessAfterConfirmedExit() {
        val process = FakeProcess(alive = true, exitsAfterForceWait = true)

        assertTrue(ProcessTermination.terminate(process, 10L, 20L))
        assertEquals(listOf("destroy", "wait:10", "destroyForcibly", "wait:20"), process.calls)
    }

    @Test
    fun aliveAfterForceReturnsFailure() {
        val process = FakeProcess(alive = true)

        assertFalse(ProcessTermination.terminate(process, 10L, 20L))
        assertTrue(process.isAlive)
        assertEquals(listOf("destroy", "wait:10", "destroyForcibly", "wait:20"), process.calls)
    }

    @Test
    fun waitFailureReturnsSuccessWhenProcessIsUltimatelyDead() {
        val process = FakeProcess(alive = true, diesWhileForceWaitThrows = true)

        assertTrue(ProcessTermination.terminate(process, 10L, 20L))
        assertFalse(process.isAlive)
        assertEquals(listOf("destroy", "wait:10", "destroyForcibly", "wait:20"), process.calls)
    }

    private class FakeProcess(
        alive: Boolean,
        private val exitsAfterDestroyWait: Boolean = false,
        private val exitsAfterForceWait: Boolean = false,
        private val diesWhileForceWaitThrows: Boolean = false,
    ) : TerminableProcess {
        override var isAlive: Boolean = alive
            private set
        val calls = mutableListOf<String>()
        private var forced = false

        override fun destroy() {
            calls += "destroy"
        }

        override fun destroyForcibly() {
            calls += "destroyForcibly"
            forced = true
        }

        override fun waitFor(timeout: Long, unit: TimeUnit): Boolean {
            calls += "wait:${unit.toMillis(timeout)}"
            if (forced && diesWhileForceWaitThrows) {
                isAlive = false
                throw IllegalStateException("wait failed after exit")
            }
            if (forced && exitsAfterForceWait) isAlive = false
            if (!forced && exitsAfterDestroyWait) isAlive = false
            return !isAlive
        }
    }
}
