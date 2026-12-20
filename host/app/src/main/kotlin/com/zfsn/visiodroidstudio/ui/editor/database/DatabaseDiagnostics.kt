package com.zfsn.visiodroidstudio.ui.editor.database

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

data class DatabaseDiagnosticSection(
    val title: String,
    val originalText: String,
    val focusedText: String,
)

data class DatabaseDiagnosticReport(
    val failureText: String,
    val sections: List<DatabaseDiagnosticSection>,
    val focusedText: String,
    val copyText: String,
)

data class PhpLogSnapshot(
    val errorText: String,
    val runtimeText: String,
)

internal object DatabaseDiagnostics {
    const val MAX_FOCUSED_LENGTH = 12_000
    private const val MAX_FAILURE_LENGTH = 2_000
    private const val MAX_SECTION_LENGTH = 2_200
    private const val MAX_SNAPSHOT_BYTES = 1024 * 1024

    fun report(
        failure: String,
        projectMariaDbLog: String,
        privateRuntimeLog: String,
        phpError: String,
        phpRuntimeLog: String,
    ): DatabaseDiagnosticReport {
        val failureText = limitedTail(failure, MAX_FAILURE_LENGTH, "暂无失败详情")
        val sections = listOf(
            section("项目 MariaDB", projectMariaDbLog),
            section("私有 MariaDB runtime", privateRuntimeLog),
            section("PHP Error", phpError, keepAll = true, stripEmbeddedRuntime = true, keepBeginning = true),
            section("PHP Runtime", phpRuntimeLog),
        )
        val focusedText = formatSections(failureText, sections) { section ->
            section.focusedText.ifBlank { "无重点异常" }
        }
        val copyText = formatSections(failureText, sections, DatabaseDiagnosticSection::originalText)
        return DatabaseDiagnosticReport(
            failureText = failureText,
            sections = sections,
            focusedText = limitedTail(focusedText, MAX_FOCUSED_LENGTH, "暂无诊断信息"),
            copyText = copyText,
        )
    }

    private fun section(
        title: String,
        value: String,
        keepAll: Boolean = false,
        stripEmbeddedRuntime: Boolean = false,
        keepBeginning: Boolean = false,
    ): DatabaseDiagnosticSection {
        val source = if (stripEmbeddedRuntime) {
            value.substringBefore(FULL_PHP_RUNTIME_LOG_MARKER)
        } else {
            value
        }
        val originalText = limitedSnapshotText(source)
        val focusSource = source
        val focusedText = if (keepAll) {
            if (keepBeginning) limitedHeadAndTail(focusSource, MAX_SECTION_LENGTH, "暂无日志")
            else limitedTail(focusSource, MAX_SECTION_LENGTH, "暂无日志")
        } else {
            val actionable = focusSource.lineSequence()
                .filter(::isActionableLine)
                .joinToString("\n")
            limitedTail(actionable, MAX_SECTION_LENGTH, "")
        }
        return DatabaseDiagnosticSection(title, originalText, focusedText)
    }

    private fun formatSections(
        failureText: String,
        sections: List<DatabaseDiagnosticSection>,
        content: (DatabaseDiagnosticSection) -> String,
    ): String = buildString {
        append("连接或启动失败：")
        append(failureText)
        sections.forEach { section ->
            appendLine().appendLine()
            appendLine("---- ${section.title} ----")
            append(content(section))
        }
    }

    private fun isActionableLine(line: String): Boolean {
        val normalized = line.lowercase()
        return ACTIONABLE_MARKERS.any(normalized::contains) ||
            ("exit" in normalized && ("code" in normalized || "unexpected" in normalized || "abnormal" in normalized))
    }

    private const val FULL_PHP_RUNTIME_LOG_MARKER = "---- Full PHP Runtime Log ----"
    private val ACTIONABLE_MARKERS = listOf(
        "warning",
        "error",
        "fatal",
        "exception",
        "failed",
        "failure",
        "crash",
        "process remains alive",
        "termination failed",
        "启动失败",
        "终止失败",
        "连接失败",
        "初始化失败",
        "等待就绪超时",
        "采集失败",
        "异常退出",
    )

    fun readTail(file: File): String {
        val snapshot = openSnapshot(file)
        return snapshot.use { readTail(it) }
    }

    fun readSnapshot(file: File): String {
        val snapshot = openSnapshot(file)
        return snapshot.use { readSnapshot(it) }
    }

    fun readPhpSnapshot(errorFile: File, runtimeFile: File): PhpLogSnapshot {
        val errorSnapshot = openSnapshot(errorFile)
        val runtimeSnapshot = openSnapshot(runtimeFile)
        return try {
            PhpLogSnapshot(
                errorText = readPhpError(errorSnapshot),
                runtimeText = readSnapshot(runtimeSnapshot),
            )
        } finally {
            errorSnapshot.close()
            runtimeSnapshot.close()
        }
    }

    private data class FileSnapshot(
        val file: File,
        val input: RandomAccessFile?,
        val length: Long,
        val failure: String?,
    ) : AutoCloseable {
        override fun close() {
            runCatching { input?.close() }
        }
    }

    private fun openSnapshot(file: File): FileSnapshot = try {
        if (!file.isFile) {
            FileSnapshot(file, null, 0L, "日志缺失：${file.absolutePath}")
        } else {
            val input = RandomAccessFile(file, "r")
            FileSnapshot(file, input, input.length(), null)
        }
    } catch (error: Exception) {
        FileSnapshot(file, null, 0L, "日志采集失败：${error.message ?: error.javaClass.simpleName}")
    }

    private fun readTail(snapshot: FileSnapshot): String {
        snapshot.failure?.let { return it }
        if (snapshot.length == 0L) return "日志为空"
        return runCatching {
            val input = checkNotNull(snapshot.input)
            val byteCount = minOf(snapshot.length, MAX_SECTION_LENGTH.toLong()).toInt()
            input.seek(snapshot.length - byteCount)
            val bytes = ByteArray(byteCount)
            val read = input.read(bytes)
            if (read <= 0) "日志为空" else decodeUtf8(bytes.copyOf(read)).ifBlank { "日志为空" }
        }.getOrElse { "日志采集失败：${it.message ?: it.javaClass.simpleName}" }
    }

    private fun readSnapshot(snapshot: FileSnapshot): String {
        snapshot.failure?.let { return it }
        if (snapshot.length == 0L) return "日志为空"
        return runCatching {
            val input = checkNotNull(snapshot.input)
            val capped = snapshot.length > MAX_SNAPSHOT_BYTES
            val byteCount = minOf(snapshot.length, MAX_SNAPSHOT_BYTES.toLong()).toInt()
            input.seek(snapshot.length - byteCount)
            val bytes = ByteArray(byteCount)
            val read = input.read(bytes)
            if (read <= 0) return@runCatching "日志为空"
            val text = decodeUtf8(bytes.copyOf(read)).ifBlank { "日志为空" }
            if (capped) "[日志超过 1 MiB，仅保留最后 1 MiB]\n$text" else text
        }.getOrElse { "日志采集失败：${it.message ?: it.javaClass.simpleName}" }
    }

    private fun readPhpError(snapshot: FileSnapshot): String {
        snapshot.failure?.let { return it }
        if (snapshot.length == 0L) return "日志为空"
        return runCatching {
            val markerOffset = findMarkerOffset(checkNotNull(snapshot.input), snapshot.length)
            val errorLength = markerOffset ?: snapshot.length
            readSnapshotRange(snapshot.input, errorLength)
        }.getOrElse { "日志采集失败：${it.message ?: it.javaClass.simpleName}" }
    }

    private fun readSnapshotRange(input: RandomAccessFile, length: Long): String {
        if (length <= 0L) return "日志为空"
        val capped = length > MAX_SNAPSHOT_BYTES
        val byteCount = minOf(length, MAX_SNAPSHOT_BYTES.toLong()).toInt()
        input.seek(length - byteCount)
        val bytes = ByteArray(byteCount)
        val read = input.read(bytes)
        if (read <= 0) return "日志为空"
        val text = decodeUtf8(bytes.copyOf(read)).ifBlank { "日志为空" }
        return if (capped) "[日志超过 1 MiB，仅保留最后 1 MiB]\n$text" else text
    }

    private fun findMarkerOffset(input: RandomAccessFile, length: Long): Long? {
        val marker = FULL_PHP_RUNTIME_LOG_MARKER.toByteArray(Charsets.UTF_8)
        val chunk = ByteArray(4_096)
        var offset = 0L
        var carry = ByteArray(0)
        while (offset < length) {
            input.seek(offset)
            val read = input.read(chunk, 0, minOf(chunk.size.toLong(), length - offset).toInt())
            if (read <= 0) break
            val combined = carry + chunk.copyOf(read)
            val index = combined.indexOfSubArray(marker)
            if (index >= 0) return offset - carry.size + index
            carry = combined.takeLast(marker.size - 1).toByteArray()
            offset += read
        }
        return null
    }

    private fun readBoundedHeadAndTail(input: RandomAccessFile, length: Long): String {
        if (length <= 0L) return "日志为空"
        if (length <= MAX_SECTION_LENGTH) {
            input.seek(0L)
            val bytes = ByteArray(length.toInt())
            val read = input.read(bytes)
            return if (read <= 0) "日志为空" else decodeUtf8(bytes.copyOf(read)).trim()
        }
        val separator = "\n[中间内容已截断]\n"
        val headSize = (MAX_SECTION_LENGTH - separator.length) / 2
        val tailSize = MAX_SECTION_LENGTH - separator.length - headSize
        input.seek(0L)
        val head = ByteArray(headSize)
        val headRead = input.read(head).coerceAtLeast(0)
        input.seek((length - tailSize).coerceAtLeast(0L))
        val tail = ByteArray(tailSize)
        val tailRead = input.read(tail).coerceAtLeast(0)
        return decodeUtf8(head.copyOf(headRead)).trimEnd() + separator + decodeUtf8(tail.copyOf(tailRead)).trimStart()
    }

    private fun ByteArray.indexOfSubArray(target: ByteArray): Int {
        if (target.isEmpty()) return 0
        for (index in 0..size - target.size) {
            if (target.indices.all { this[index + it] == target[it] }) return index
        }
        return -1
    }

    private fun decodeUtf8(bytes: ByteArray): String = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.IGNORE)
        .onUnmappableCharacter(CodingErrorAction.IGNORE)
        .decode(ByteBuffer.wrap(bytes))
        .toString()

    private fun limitedSnapshotText(value: String): String {
        if (value.isBlank()) return "暂无日志"
        val bytes = value.toByteArray(Charsets.UTF_8)
        if (bytes.size <= MAX_SNAPSHOT_BYTES) return value
        return "[日志超过 1 MiB，仅保留最后 1 MiB]\n" + decodeUtf8(bytes.takeLast(MAX_SNAPSHOT_BYTES).toByteArray())
    }

    private fun limitedTail(value: String, limit: Int, emptyText: String): String {
        val normalized = value.trim().ifBlank { emptyText }
        if (normalized.length <= limit) return normalized
        val prefix = "[前部内容已截断]\n"
        return prefix + normalized.takeLast(limit - prefix.length)
    }

    private fun limitedHeadAndTail(value: String, limit: Int, emptyText: String): String {
        val normalized = value.trim().ifBlank { emptyText }
        if (normalized.length <= limit) return normalized
        val separator = "\n[中间内容已截断]\n"
        val headLength = (limit - separator.length) / 2
        return normalized.take(headLength) + separator + normalized.takeLast(limit - separator.length - headLength)
    }
}
