package com.zfsn.visiodroidstudio.ui.editor.node

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.RandomAccessFile
import java.util.zip.CRC32

data class NodeSpoolOperationResult(val success: Boolean, val error: String? = null)

data class NodeSpoolReadResult(
    val validEvents: List<NodeSessionEvent>,
    val validLength: Long,
    val corruption: Boolean,
    val error: String? = null
)

class NodePauseSpool(sessionDirectory: java.io.File) {
    val file = java.io.File(sessionDirectory, FILE_NAME)

    @Synchronized
    fun append(events: List<NodeSessionEvent>): NodeSpoolOperationResult {
        if (events.isEmpty()) return NodeSpoolOperationResult(true)
        return runCatching {
            file.parentFile?.mkdirs()
            RandomAccessFile(file, "rw").use { output ->
                val boundary = readAll().validLength
                if (output.length() != boundary) output.setLength(boundary)
                output.seek(boundary)
                events.forEach { event ->
                    val record = encode(event)
                    output.writeInt(record.size)
                    output.writeInt(CRC32().apply { update(record) }.value.toInt())
                    output.write(record)
                }
                output.fd.sync()
            }
        }.fold(
            onSuccess = { NodeSpoolOperationResult(true) },
            onFailure = { NodeSpoolOperationResult(false, it.message ?: it.javaClass.simpleName) }
        )
    }

    @Synchronized
    fun readAll(): NodeSpoolReadResult {
        if (!file.isFile) return NodeSpoolReadResult(emptyList(), 0L, false)
        return runCatching {
            RandomAccessFile(file, "r").use { input ->
                val events = mutableListOf<NodeSessionEvent>()
                var validLength = 0L
                var corruption = false
                while (input.filePointer < input.length()) {
                    if (input.filePointer + HEADER_BYTES > input.length()) {
                        corruption = true
                        break
                    }
                    val length = input.readInt()
                    val expectedCrc = input.readInt()
                    if (length !in 1..MAX_RECORD_BYTES || input.filePointer + length > input.length()) {
                        corruption = true
                        break
                    }
                    val record = ByteArray(length).also(input::readFully)
                    val actualCrc = CRC32().apply { update(record) }.value.toInt()
                    val event = runCatching { decode(record) }.getOrNull()
                    if (actualCrc != expectedCrc || event == null) {
                        corruption = true
                        break
                    }
                    events += event
                    validLength = input.filePointer
                }
                NodeSpoolReadResult(events, validLength, corruption)
            }
        }.getOrElse { NodeSpoolReadResult(emptyList(), 0L, true, it.message ?: it.javaClass.simpleName) }
    }

    @Synchronized
    fun clear(): NodeSpoolOperationResult = runCatching {
        file.parentFile?.mkdirs()
        RandomAccessFile(file, "rw").use { output ->
            output.setLength(0L)
            output.fd.sync()
        }
    }.fold(
        onSuccess = { NodeSpoolOperationResult(true) },
        onFailure = { NodeSpoolOperationResult(false, it.message ?: it.javaClass.simpleName) }
    )

    private fun encode(event: NodeSessionEvent): ByteArray = ByteArrayOutputStream().use { bytes ->
        DataOutputStream(bytes).use { output ->
            output.writeUTF(event.sessionId)
            output.writeLong(event.sequence)
            output.writeInt(event.type.ordinal)
            output.writeText(event.text)
            output.writeInt(event.status?.ordinal ?: -1)
            output.writeBoolean(event.exitCode != null)
            event.exitCode?.let(output::writeInt)
            output.writeLong(event.observedAtMillis)
        }
        bytes.toByteArray()
    }

    private fun decode(record: ByteArray): NodeSessionEvent = DataInputStream(ByteArrayInputStream(record)).use { input ->
        val sessionId = input.readUTF()
        val sequence = input.readLong()
        val type = NodeEventType.entries[input.readInt()]
        val text = input.readText()
        val statusOrdinal = input.readInt()
        val exitCode = if (input.readBoolean()) input.readInt() else null
        NodeSessionEvent(
            sessionId = sessionId,
            sequence = sequence,
            type = type,
            text = text,
            status = statusOrdinal.takeIf { it >= 0 }?.let { NodeSessionStatus.entries[it] },
            exitCode = exitCode,
            observedAtMillis = input.readLong()
        )
    }

    private fun DataOutputStream.writeText(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.readText(): String {
        val length = readInt()
        if (length !in 0..MAX_RECORD_BYTES) throw EOFException("Invalid text length")
        return ByteArray(length).also(::readFully).toString(Charsets.UTF_8)
    }

    companion object {
        private const val FILE_NAME = "pause.spool"
        private const val MAX_RECORD_BYTES = 4 * 1024 * 1024
        private const val HEADER_BYTES = 8L
    }
}
