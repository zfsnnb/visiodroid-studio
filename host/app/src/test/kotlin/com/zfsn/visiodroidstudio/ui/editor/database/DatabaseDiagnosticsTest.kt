package com.zfsn.visiodroidstudio.ui.editor.database

import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabaseDiagnosticsTest {
    private val oneMiB = 1024 * 1024

    @Test
    fun missingLogIsClassifiedSeparatelyFromCollectionFailure() {
        val missing = Files.createTempDirectory("missing-log").resolve("absent.log").toFile()

        val snapshot = DatabaseDiagnostics.readSnapshot(missing)

        assertTrue(snapshot.startsWith("日志缺失："))
        assertFalse(snapshot.contains("日志采集失败"))
    }

    @Test
    fun reportKeepsFailureAndFourSourcesInFixedOrder() {
        val report = DatabaseDiagnostics.report(
            failure = "HTTP 500 PDO failed",
            projectMariaDbLog = "project-log",
            privateRuntimeLog = "runtime-log",
            phpError = "php-error",
            phpRuntimeLog = "php-log",
        )

        assertEquals("HTTP 500 PDO failed", report.failureText)
        assertEquals(
            listOf("项目 MariaDB", "私有 MariaDB runtime", "PHP Error", "PHP Runtime"),
            report.sections.map { it.title },
        )
        assertEquals(listOf("project-log", "runtime-log", "php-error", "php-log"), report.sections.map { it.originalText })
        assertTrue(report.copyText.indexOf("项目 MariaDB") < report.copyText.indexOf("私有 MariaDB runtime"))
        assertTrue(report.copyText.indexOf("私有 MariaDB runtime") < report.copyText.indexOf("PHP Error"))
        assertTrue(report.copyText.indexOf("PHP Error") < report.copyText.indexOf("PHP Runtime"))
    }

    @Test
    fun focusedTextFoldsNormalLifecycleNoiseAndKeepsActionableLines() {
        val report = DatabaseDiagnostics.report(
            failure = "PDO failed",
            projectMariaDbLog = "started normally\n[Warning] retrying\n[ERROR] table crashed\nshutdown complete",
            privateRuntimeLog = "generation=4 requested\nProcess remains alive after bounded termination\nstop requested",
            phpError = "PHP Warning: bad include\nPHP Fatal error: boom",
            phpRuntimeLog = "server started\nProcess termination failed; process remains alive\nProcess exited unexpectedly with code 1",
        )

        assertFalse(report.focusedText.contains("started normally"))
        assertFalse(report.focusedText.contains("shutdown complete"))
        assertFalse(report.focusedText.contains("generation=4 requested"))
        assertTrue(report.focusedText.contains("[Warning] retrying"))
        assertTrue(report.focusedText.contains("[ERROR] table crashed"))
        assertTrue(report.focusedText.contains("Process remains alive"))
        assertTrue(report.focusedText.contains("termination failed"))
        assertTrue(report.focusedText.contains("PHP Fatal error"))
        assertTrue(report.focusedText.contains("exited unexpectedly"))
    }

    @Test
    fun focusedTextKeepsChineseStartupAndTerminationFailures() {
        val report = DatabaseDiagnostics.report(
            failure = "连接失败",
            projectMariaDbLog = "服务启动失败：端口占用\n普通状态行",
            privateRuntimeLog = "进程终止失败：仍然存活",
            phpError = "",
            phpRuntimeLog = "",
        )

        assertTrue(report.focusedText.contains("启动失败"))
        assertTrue(report.focusedText.contains("终止失败"))
        assertFalse(report.focusedText.contains("普通状态行"))
    }

    @Test
    fun focusedAndCopyTextSeparatePhpRuntimeEmbeddedInPhpError() {
        val embeddedRuntime = "runtime-start\nProcess remains alive after bounded termination"
        val phpError = "PHP Fatal error: boom\n\n---- Full PHP Runtime Log ----\n$embeddedRuntime"

        val report = DatabaseDiagnostics.report(
            failure = "HTTP 500",
            projectMariaDbLog = "",
            privateRuntimeLog = "",
            phpError = phpError,
            phpRuntimeLog = embeddedRuntime,
        )

        assertEquals(1, "Process remains alive".toRegex().findAll(report.focusedText).count())
        assertTrue(report.focusedText.contains("PHP Fatal error: boom"))
        assertFalse(report.copyText.contains("Full PHP Runtime Log"))
        assertEquals(1, "Process remains alive".toRegex().findAll(report.copyText).count())
    }

    @Test
    fun focusedTextSuppressesEmbeddedRuntimeBeforeLongPhpErrorTailIsLimited() {
        val embeddedRuntime = "Process remains alive after bounded termination\n" + "runtime-noise\n".repeat(300)
        val report = DatabaseDiagnostics.report(
            failure = "HTTP 500",
            projectMariaDbLog = "",
            privateRuntimeLog = "",
            phpError = "PHP Fatal error: boom\n\n---- Full PHP Runtime Log ----\n$embeddedRuntime",
            phpRuntimeLog = embeddedRuntime,
        )

        assertEquals(1, "Process remains alive".toRegex().findAll(report.focusedText).count())
        assertTrue(report.focusedText.contains("PHP Fatal error: boom"))
    }

    @Test
    fun phpErrorCopyKeepsCompleteTextWhileSeparatingEmbeddedRuntime() {
        val phpError = "PHP Fatal error: original failure\n" +
            "context\n".repeat(400) +
            "PHP Startup: terminal detail\n\n---- Full PHP Runtime Log ----\nembedded-runtime"

        val report = DatabaseDiagnostics.report(
            failure = "startup failed",
            projectMariaDbLog = "",
            privateRuntimeLog = "",
            phpError = phpError,
            phpRuntimeLog = "standalone-runtime",
        )

        val copiedPhpError = report.sections.single { it.title == "PHP Error" }.originalText
        assertTrue(copiedPhpError.startsWith("PHP Fatal error: original failure"))
        assertTrue(copiedPhpError.contains("PHP Startup: terminal detail"))
        assertFalse(copiedPhpError.contains("Full PHP Runtime Log"))
        assertFalse(copiedPhpError.contains("embedded-runtime"))
        assertTrue(copiedPhpError.contains("context\n".repeat(400)))
    }

    @Test
    fun focusedViewIsBoundedWhileCopyKeepsCompleteRegularLogs() {
        val marker = "start-marker-"
        val oversized = marker + "x".repeat(10_000) + "-tail-marker"

        val report = DatabaseDiagnostics.report(
            failure = oversized,
            projectMariaDbLog = oversized,
            privateRuntimeLog = oversized,
            phpError = oversized,
            phpRuntimeLog = oversized,
        )

        assertTrue(report.focusedText.length <= DatabaseDiagnostics.MAX_FOCUSED_LENGTH)
        assertTrue(report.sections.all { it.focusedText.length <= 2_200 })
        assertTrue(report.copyText.contains("tail-marker"))
        assertTrue(report.sections.first().originalText.contains(marker))
        assertTrue(report.sections.single { it.title == "PHP Error" }.originalText.contains(marker))
        assertFalse(report.sections.any { it.originalText.contains("内容已截断") })
        assertNotNull(report.sections.firstOrNull())
    }

    @Test
    fun readSnapshotKeepsRegularLogBeyondLegacySectionLimit() {
        val content = "begin\n" + "x".repeat(20_000) + "\nend"
        val file = Files.createTempFile("database-diagnostics-full", ".log").toFile().apply {
            writeText(content)
            deleteOnExit()
        }

        assertEquals(content, DatabaseDiagnostics.readSnapshot(file))
    }

    @Test
    fun exactlyOneMiBSnapshotIsCompleteWithoutTruncationMarker() {
        val content = "x".repeat(oneMiB)
        val file = Files.createTempFile("database-diagnostics-exact-limit", ".log").toFile().apply {
            writeText(content)
            deleteOnExit()
        }

        val snapshot = DatabaseDiagnostics.readSnapshot(file)

        assertEquals(content, snapshot)
        assertFalse(snapshot.contains("日志超过 1 MiB"))
    }

    @Test
    fun oversizedSnapshotKeepsLastOneMiBWithChineseTruncationMarker() {
        val discarded = "discarded-prefix"
        val retained = "tail-marker-" + "x".repeat(oneMiB - "tail-marker-".length)
        val file = Files.createTempFile("database-diagnostics-over-limit", ".log").toFile().apply {
            writeText(discarded + retained)
            deleteOnExit()
        }

        val snapshot = DatabaseDiagnostics.readSnapshot(file)

        assertTrue(snapshot.startsWith("[日志超过 1 MiB，仅保留最后 1 MiB]\n"))
        assertTrue(snapshot.endsWith(retained))
        assertFalse(snapshot.contains(discarded))
    }

    @Test
    fun oversizedSnapshotDropsPartialUtf8CodePointAtOneMiBBoundary() {
        val chinese = "中".toByteArray(Charsets.UTF_8)
        val retainedAscii = "a".repeat(oneMiB - 2)
        val file = Files.createTempFile("database-diagnostics-utf8-limit", ".log").toFile().apply {
            writeBytes(chinese + retainedAscii.toByteArray(Charsets.UTF_8))
            deleteOnExit()
        }

        val snapshot = DatabaseDiagnostics.readSnapshot(file)

        assertTrue(snapshot.endsWith(retainedAscii))
        assertFalse(snapshot.contains('\uFFFD'))
    }

    @Test
    fun reportCapsEachOfFourSourcesIndependently() {
        fun oversizedSource(name: String): String = "$name-discarded-" +
            "$name-tail-" + "x".repeat(oneMiB)

        val report = DatabaseDiagnostics.report(
            failure = "connection failed",
            projectMariaDbLog = oversizedSource("project"),
            privateRuntimeLog = oversizedSource("private"),
            phpError = oversizedSource("php-error"),
            phpRuntimeLog = oversizedSource("php-runtime"),
        )

        assertEquals(4, report.sections.size)
        report.sections.forEach { section ->
            assertTrue(section.originalText.startsWith("[日志超过 1 MiB，仅保留最后 1 MiB]\n"))
            assertTrue(section.originalText.toByteArray(Charsets.UTF_8).size <= oneMiB + 64)
            assertFalse(section.originalText.contains("discarded"))
        }
        assertTrue(report.focusedText.length <= DatabaseDiagnostics.MAX_FOCUSED_LENGTH)
    }

    @Test
    fun readTailStartsAtAValidUtf8Boundary() {
        val file = Files.createTempFile("database-diagnostics", ".log").toFile().apply {
            writeText("中" + "a".repeat(2_198))
            deleteOnExit()
        }

        val tail = DatabaseDiagnostics.readTail(file)

        assertEquals("a".repeat(2_198), tail)
        assertFalse(tail.contains('\uFFFD'))
    }

    @Test
    fun readTailEndsAtAValidUtf8Boundary() {
        val file = Files.createTempFile("database-diagnostics", ".log").toFile().apply {
            writeBytes("valid中文".toByteArray() + byteArrayOf(0xE4.toByte(), 0xB8.toByte()))
            deleteOnExit()
        }

        val tail = DatabaseDiagnostics.readTail(file)

        assertEquals("valid中文", tail)
        assertFalse(tail.contains('\uFFFD'))
    }

    @Test
    fun readTailDistinguishesEmptyLogFromCollectionFailure() {
        val empty = Files.createTempFile("database-diagnostics-empty", ".log").toFile().apply { deleteOnExit() }
        val missing = File(empty.parentFile, "missing-database-diagnostics.log")

        assertEquals("日志为空", DatabaseDiagnostics.readTail(empty))
        assertTrue(DatabaseDiagnostics.readTail(missing).startsWith("日志采集失败："))
    }

    @Test
    fun readTailToleratesConcurrentClearAndGrowthWithoutBrokenUtf8() {
        val file = Files.createTempFile("database-diagnostics-concurrent", ".log").toFile().apply { deleteOnExit() }
        val running = AtomicBoolean(true)
        val writer = Thread {
            repeat(200) { index ->
                if (index % 3 == 0) file.writeBytes(byteArrayOf())
                else file.writeText("轮次$index\n" + "日志内容\n".repeat(400))
            }
            running.set(false)
        }.apply { start() }

        do {
            val snapshot = DatabaseDiagnostics.readTail(file)
            assertFalse(snapshot.contains('\uFFFD'))
        } while (running.get())
        writer.join()
    }
}
