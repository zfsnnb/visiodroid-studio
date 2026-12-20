package com.zfsn.visiodroidstudio.ui.editor.node

import java.io.File
import java.io.RandomAccessFile

data class NodeObservedOutput(
    val type: NodeEventType,
    val text: String,
    val observedAtMillis: Long
)

class NodeIncrementalOutputReader(
    private val file: File,
    private val type: NodeEventType,
    initialOffset: Long = 0L,
    private val maxLineChars: Int = DEFAULT_MAX_LINE_CHARS
) {
    var offset: Long = initialOffset.coerceAtLeast(0L)
        private set
    private var utf8Tail = ByteArray(0)
    private val partialLine = StringBuilder()

    fun readAppended(observedAtMillis: Long): List<NodeObservedOutput> {
        if (!file.isFile) return emptyList()
        val length = file.length()
        if (length < offset) reset()
        if (length == offset) return emptyList()
        val appended = RandomAccessFile(file, "r").use { input ->
            input.seek(offset)
            ByteArray((length - offset).coerceAtMost(MAX_READ_BYTES.toLong()).toInt()).also(input::readFully)
        }
        offset += appended.size
        val bytes = utf8Tail + appended
        val completeSize = bytes.completeUtf8PrefixSize()
        utf8Tail = bytes.copyOfRange(completeSize, bytes.size)
        return consume(String(bytes, 0, completeSize, Charsets.UTF_8), observedAtMillis)
    }

    fun flush(observedAtMillis: Long): List<NodeObservedOutput> {
        val events = readAppended(observedAtMillis).toMutableList()
        if (utf8Tail.isNotEmpty()) {
            events += consume(String(utf8Tail, Charsets.UTF_8), observedAtMillis)
            utf8Tail = ByteArray(0)
        }
        if (partialLine.isNotEmpty()) {
            events += NodeObservedOutput(type, partialLine.toString(), observedAtMillis)
            partialLine.setLength(0)
        }
        return events
    }

    private fun consume(text: String, observedAtMillis: Long): List<NodeObservedOutput> {
        val chunks = mutableListOf<NodeObservedOutput>()
        text.forEach { char ->
            if (char == '\r') return@forEach
            if (char == '\n') {
                chunks += NodeObservedOutput(type, partialLine.toString() + "\n", observedAtMillis)
                partialLine.setLength(0)
            } else {
                partialLine.append(char)
                if (partialLine.length >= maxLineChars.coerceAtLeast(1)) {
                    chunks += NodeObservedOutput(type, partialLine.toString(), observedAtMillis)
                    partialLine.setLength(0)
                }
            }
        }
        return chunks
    }

    private fun reset() {
        offset = 0L
        utf8Tail = ByteArray(0)
        partialLine.setLength(0)
    }

    companion object {
        const val DEFAULT_MAX_LINE_CHARS = 16 * 1024
        private const val MAX_READ_BYTES = 64 * 1024
    }
}

private fun ByteArray.completeUtf8PrefixSize(): Int {
    if (isEmpty()) return 0
    var lead = lastIndex
    while (lead >= 0 && (this[lead].toInt() and 0xC0) == 0x80) lead--
    if (lead < 0) return 0
    val first = this[lead].toInt() and 0xFF
    val expected = when {
        first and 0x80 == 0 -> 1
        first and 0xE0 == 0xC0 -> 2
        first and 0xF0 == 0xE0 -> 3
        first and 0xF8 == 0xF0 -> 4
        else -> 1
    }
    return if (size - lead < expected) lead else size
}
