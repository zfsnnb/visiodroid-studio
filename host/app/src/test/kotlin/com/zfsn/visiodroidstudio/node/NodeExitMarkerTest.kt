package com.zfsn.visiodroidstudio.node

import com.zfsn.visiodroidstudio.ui.editor.node.readNodeExitMarker
import com.zfsn.visiodroidstudio.ui.editor.node.writeNodeExitMarkerIfAbsent
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeExitMarkerTest {
    @Test
    fun destroyMarkerCannotOverwriteNaturalOrStartupExit() {
        val marker = Files.createTempFile("node-exit", ".txt").toFile().apply { writeText("0") }

        assertFalse(writeNodeExitMarkerIfAbsent(marker, -1))
        assertEquals("0", marker.readText())
    }

    @Test
    fun firstFinalExitStateWins() {
        val marker = Files.createTempDirectory("node-exit").resolve("exit").toFile()

        assertTrue(writeNodeExitMarkerIfAbsent(marker, 7))
        assertFalse(writeNodeExitMarkerIfAbsent(marker, -1))
        assertEquals("7", marker.readText())
    }

    @Test
    fun emptyOrPartialMarkerIsNotAStopAcknowledgement() {
        val marker = Files.createTempFile("node-exit", ".txt").toFile()
        assertEquals(null, readNodeExitMarker(marker))
        marker.writeText("-")
        assertEquals(null, readNodeExitMarker(marker))
        marker.writeText("-1")
        assertEquals(-1, readNodeExitMarker(marker))
    }

    @Test
    fun pendingMarkerIsInvisibleUntilAtomicCommit() {
        val directory = Files.createTempDirectory("node-exit-atomic").toFile()
        val marker = directory.resolve("exit")
        directory.resolve("exit.pending-test").writeText("-")

        assertEquals(null, readNodeExitMarker(marker))
        assertTrue(writeNodeExitMarkerIfAbsent(marker, 0))
        assertEquals(0, readNodeExitMarker(marker))
    }
}
