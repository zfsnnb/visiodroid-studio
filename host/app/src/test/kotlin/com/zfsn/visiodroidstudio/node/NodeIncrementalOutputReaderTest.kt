package com.zfsn.visiodroidstudio.node

import com.zfsn.visiodroidstudio.ui.editor.node.NodeEventType
import com.zfsn.visiodroidstudio.ui.editor.node.NodeIncrementalOutputReader
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeIncrementalOutputReaderTest {
    @Test
    fun readsOnlyAppendedBytesAndBuffersUtf8TailAndPartialLine() {
        val directory = Files.createTempDirectory("node-output-reader").toFile()
        val output = File(directory, "stdout").apply { writeBytes("first\n中".toByteArray().copyOfRange(0, 7)) }
        val reader = NodeIncrementalOutputReader(output, NodeEventType.STDOUT)

        assertEquals(listOf("first\n"), reader.readAppended(100L).map { it.text })
        output.appendBytes("中".toByteArray().copyOfRange(1, 3))
        output.appendText("文 partial")
        assertTrue(reader.readAppended(200L).isEmpty())
        output.appendText(" line\nnext\n")

        val chunks = reader.readAppended(300L)
        assertEquals(listOf("中文 partial line\n", "next\n"), chunks.map { it.text })
        assertEquals(listOf(300L, 300L), chunks.map { it.observedAtMillis })
        assertEquals(output.length(), reader.offset)
    }

    @Test
    fun flushEmitsFinalPartialLineOnExit() {
        val output = Files.createTempFile("node-output-reader", ".log").toFile().apply { writeText("partial") }
        val reader = NodeIncrementalOutputReader(output, NodeEventType.STDERR)

        assertTrue(reader.readAppended(100L).isEmpty())
        assertEquals(listOf("partial"), reader.flush(200L).map { it.text })
        assertTrue(reader.flush(300L).isEmpty())
    }

    @Test
    fun flushKeepsCompleteLinesAppendedAfterLastPoll() {
        val output = Files.createTempFile("node-output-reader", ".log").toFile()
        val reader = NodeIncrementalOutputReader(output, NodeEventType.STDOUT)
        assertTrue(reader.readAppended(100L).isEmpty())
        output.appendText("complete\ntail")

        assertEquals(listOf("complete\n", "tail"), reader.flush(200L).map { it.text })
    }

    @Test
    fun oversizedLineIsChunkedWithoutCrLfAndWithoutDataLoss() {
        val output = Files.createTempFile("node-output-reader", ".log").toFile()
        val reader = NodeIncrementalOutputReader(output, NodeEventType.STDOUT, maxLineChars = 8)
        output.writeText("abcdefghijklmnopq\r\n")

        val chunks = reader.readAppended(100L)

        assertEquals(listOf("abcdefgh", "ijklmnop", "q\n"), chunks.map { it.text })
        assertTrue(chunks.all { '\r' !in it.text })
    }

    @Test
    fun readerCanResumeFromSavedOffsetForDiskBackedPauseCatchUp() {
        val output = Files.createTempFile("node-output-reader", ".log").toFile().apply { writeText("before\n") }
        val first = NodeIncrementalOutputReader(output, NodeEventType.STDOUT)
        assertEquals(listOf("before\n"), first.readAppended(100L).map { it.text })
        output.appendText("paused one\npaused two\n")

        val resumed = NodeIncrementalOutputReader(
            output,
            NodeEventType.STDOUT,
            initialOffset = "before\n".toByteArray().size.toLong()
        )

        assertEquals(listOf("paused one\n", "paused two\n"), resumed.readAppended(200L).map { it.text })
    }

    @Test
    fun repeatedReadsDrainOutputLargerThanOneIoChunk() {
        val output = Files.createTempFile("node-output-reader", ".log").toFile()
        val expected = List(20_000) { "line-$it\n" }
        output.writeText(expected.joinToString(""))
        assertTrue(output.length() > 128L * 1024L)
        val reader = NodeIncrementalOutputReader(output, NodeEventType.STDOUT)
        val actual = mutableListOf<String>()

        while (reader.offset < output.length()) {
            actual += reader.readAppended(100L).map { it.text }
        }
        actual += reader.flush(101L).map { it.text }

        assertEquals(expected, actual)
    }
}
