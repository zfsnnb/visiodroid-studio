package com.zfsn.visiodroidstudio.ui.editor.database

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcessLifecycleStateTest {
    @Test
    fun terminationResultUsesFinalLivenessAndDeadOrphansArePruned() {
        val deadAfterTermination = StubProcess(alive = false)
        val liveOrphan = StubProcess(alive = true)
        val deadOrphan = StubProcess(alive = false)
        val orphans = mutableSetOf<Process>(liveOrphan, deadOrphan)

        assertTrue(ProcessLifecycleState.terminationComplete(deadAfterTermination))
        assertTrue(ProcessLifecycleState.liveOrNull(liveOrphan) === liveOrphan)
        assertTrue(ProcessLifecycleState.liveOrNull(deadOrphan) == null)
        ProcessLifecycleState.pruneDead(orphans)

        assertTrue(liveOrphan in orphans)
        assertFalse(deadOrphan in orphans)
    }

    private class StubProcess(private var alive: Boolean) : Process() {
        override fun getOutputStream(): OutputStream = ByteArrayOutputStream()
        override fun getInputStream(): InputStream = ByteArrayInputStream(ByteArray(0))
        override fun getErrorStream(): InputStream = ByteArrayInputStream(ByteArray(0))
        override fun waitFor(): Int = 0
        override fun exitValue(): Int = if (alive) throw IllegalThreadStateException() else 0
        override fun destroy() { alive = false }
        override fun isAlive(): Boolean = alive
    }
}
