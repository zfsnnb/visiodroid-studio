package com.zfsn.visiodroidstudio.node

import com.zfsn.visiodroidstudio.ui.editor.node.NodeEventType
import com.zfsn.visiodroidstudio.ui.editor.node.NodeIncrementalOutputReader
import com.zfsn.visiodroidstudio.ui.editor.node.NodePauseSpool
import com.zfsn.visiodroidstudio.ui.editor.node.NodeSessionEvent
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NodePauseSpoolTest {
    @Test
    fun spoolRoundTripsArbitraryEventsAndTruncatesWithoutDeletingFile() {
        val directory = Files.createTempDirectory("node-pause-session").toFile()
        val spool = NodePauseSpool(directory)
        val events = listOf(
            NodeSessionEvent("session-a", 7, NodeEventType.STDOUT, "line\nwith tabs\tand unicode 中文", observedAtMillis = 101),
            NodeSessionEvent("session-a", 8, NodeEventType.STDERR, "{\"json\":true}\n", observedAtMillis = 102)
        )

        assertTrue(spool.append(events).success)
        assertEquals(events, spool.readAll().validEvents)
        assertTrue(spool.clear().success)

        assertTrue(spool.file.isFile)
        assertEquals(0L, spool.file.length())
        assertTrue(spool.readAll().validEvents.isEmpty())
    }

    @Test
    fun sessionsUseDifferentSpoolFilesAndNeverCrossRead() {
        val root = Files.createTempDirectory("node-pause-root").toFile()
        val first = NodePauseSpool(File(root, "session-a"))
        val second = NodePauseSpool(File(root, "session-b"))
        first.append(listOf(NodeSessionEvent("session-a", 1, NodeEventType.STDOUT, "a")))
        second.append(listOf(NodeSessionEvent("session-b", 2, NodeEventType.STDOUT, "b")))

        assertEquals(listOf("a"), first.readAll().validEvents.map { it.text })
        assertEquals(listOf("b"), second.readAll().validEvents.map { it.text })
        assertFalse(first.file.canonicalPath == second.file.canonicalPath)
    }

    @Test
    fun incompleteTrailingRecordIsIgnoredUntilFullyCommitted() {
        val directory = Files.createTempDirectory("node-pause-partial").toFile()
        val spool = NodePauseSpool(directory)
        spool.file.parentFile?.mkdirs()
        spool.file.writeBytes(byteArrayOf(0, 0, 0, 20, 1, 2, 3))

        val result = spool.readAll()
        assertTrue(result.validEvents.isEmpty())
        assertTrue(result.corruption)
        assertEquals(0L, result.validLength)
    }

    @Test
    fun partialLineAndUtf8TailSurvivePauseBecauseReaderRemainsUnique() {
        val directory = Files.createTempDirectory("node-pause-reader").toFile()
        val output = File(directory, "stdout")
        val spool = NodePauseSpool(directory)
        val reader = NodeIncrementalOutputReader(output, NodeEventType.STDOUT)
        val chinese = "中".toByteArray()
        output.writeBytes("partial ".toByteArray() + chinese.copyOfRange(0, 1))
        assertTrue(reader.readAppended(100).isEmpty())

        output.appendBytes(chinese.copyOfRange(1, chinese.size) + "line\n".toByteArray())
        val observed = reader.readAppended(101)
        val events = observed.mapIndexed { index, item ->
            NodeSessionEvent("session-a", index + 1L, item.type, item.text, observedAtMillis = item.observedAtMillis)
        }
        spool.append(events)

        assertEquals(listOf("partial 中line\n"), spool.readAll().validEvents.map { it.text })
    }

    @Test
    fun spoolHasNoCapacityDropForLongPause() {
        val spool = NodePauseSpool(Files.createTempDirectory("node-pause-long").toFile())
        val events = List(12_000) { index ->
            NodeSessionEvent("session-a", index.toLong(), NodeEventType.STDOUT, "line-$index")
        }

        spool.append(events)

        assertEquals(12_000, spool.readAll().validEvents.size)
        assertEquals("line-11999", spool.readAll().validEvents.last().text)
    }

    @Test
    fun crcCorruptionIsReportedAndNextAppendRepairsTail() {
        val spool = NodePauseSpool(Files.createTempDirectory("node-pause-crc").toFile())
        val first = NodeSessionEvent("session-a", 1, NodeEventType.STDOUT, "first")
        val second = NodeSessionEvent("session-a", 2, NodeEventType.STDOUT, "second")
        assertTrue(spool.append(listOf(first)).success)
        RandomAccessFile(spool.file, "rw").use { file ->
            file.seek(file.length())
            file.writeInt(4)
            file.writeInt(1234)
            file.writeInt(5678)
        }

        val corrupted = spool.readAll()
        assertEquals(listOf(first), corrupted.validEvents)
        assertTrue(corrupted.corruption)
        assertTrue(corrupted.validLength < spool.file.length())
        assertTrue(spool.append(listOf(second)).success)

        val repaired = spool.readAll()
        assertFalse(repaired.corruption)
        assertEquals(listOf(first, second), repaired.validEvents)
    }

    @Test
    fun appendFailureReturnsStructuredError() {
        val parentFile = Files.createTempFile("node-pause-unwritable", ".tmp").toFile()
        val failing = NodePauseSpool(parentFile)

        val result = failing.append(listOf(NodeSessionEvent("session-a", 1, NodeEventType.STDOUT, "batch")))

        assertFalse(result.success)
        assertTrue(result.error?.isNotBlank() == true)
    }

    @Test
    fun checksumDetectsPayloadMutation() {
        val spool = NodePauseSpool(Files.createTempDirectory("node-pause-mutation").toFile())
        assertTrue(spool.append(listOf(NodeSessionEvent("session-a", 1, NodeEventType.STDOUT, "payload"))).success)
        RandomAccessFile(spool.file, "rw").use { file ->
            file.seek(10L)
            val original = file.readByte().toInt()
            file.seek(10L)
            file.writeByte(original xor 0x01)
        }

        assertTrue(spool.readAll().corruption)
    }
}
