package com.zfsn.visiodroidstudio.ui.editor.php

import android.content.Context
import android.content.Intent
import com.zfsn.visiodroidstudio.PhpRuntimeRepository
import com.zfsn.visiodroidstudio.PhpRuntimeInstaller
import com.zfsn.visiodroidstudio.ui.editor.PreviewSnapshotCoordinator
import com.zfsn.visiodroidstudio.ui.editor.PreviewSnapshotProcessToken
import com.zfsn.visiodroidstudio.ui.editor.database.PhpGeneration
import com.zfsn.visiodroidstudio.ui.editor.database.PhpIdentity
import com.zfsn.visiodroidstudio.ui.editor.database.PhpOwner
import java.io.File
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

class PHPServerHelper(
    private val context: Context,
    private val logicalProjectDir: File,
    private val runtimeProjectDir: File = logicalProjectDir,
    private val snapshotGeneration: Long = 0L,
    private val pseudoStaticEnabled: Boolean = true,
    private val routerEntryFile: String = "index.php",
) {
    var port: Int = DEFAULT_PORT
        private set
    val baseUrl: String
        get() = "http://127.0.0.1:$port/"

    fun startServer(preferredPort: Int = DEFAULT_PORT) {
        val targetPort = preferredPort.coerceIn(1024, 65535)
        startServer(legacyTarget(targetPort), shouldContinue = { true })
    }

    fun ensureServerReady(
        preferredPort: Int = DEFAULT_PORT,
        shouldContinue: () -> Boolean = { true },
    ): Boolean {
        val targetPort = preferredPort.coerceIn(1024, 65535)
        port = targetPort
        val current = PHPProcess.currentTarget()
        if (shouldContinue() && current?.identity == identity(targetPort) && isHttpReady(current)) return true
        val target = legacyTarget(targetPort)
        return ensureServerReady(target, shouldContinue)
    }

    internal fun ensureServerReady(target: PhpProcessTarget, shouldContinue: () -> Boolean): Boolean =
        synchronized(startupGate) {
            port = target.identity.port
            if (!shouldContinue()) return@synchronized false
            if (target.identity == identity(target.identity.port) &&
                isHttpReady(target) &&
                PHPProcess.reuseTarget(target)
            ) return@synchronized true
            startServer(target, shouldContinue)
        }

    fun isServerHealthy(): Boolean {
        val current = PHPProcess.currentTarget() ?: return false
        return current.identity == identity(port) && isHttpReady(current)
    }

    internal fun adoptPort(adoptedPort: Int) {
        port = adoptedPort
    }

    fun ensureServerReady(entryPath: String, port: Int): Boolean {
        require(entryPath.isNotBlank()) { "PHP entry path must not be blank" }
        val entry = File(runtimeProjectDir, entryPath).canonicalFile
        val root = runtimeProjectDir.canonicalFile
        require(entry.toPath().startsWith(root.toPath()) && entry.isFile) { "PHP entry path must be a project file" }
        return ensureServerReady(port)
    }

    fun waitUntilReady(
        timeoutMs: Long = 6_000L,
        intervalMs: Long = 200L,
        shouldContinue: () -> Boolean = { true },
    ): Boolean = waitUntilReady(legacyTarget(port), timeoutMs, intervalMs, shouldContinue)

    private fun waitUntilReady(
        target: PhpProcessTarget,
        timeoutMs: Long = 6_000L,
        intervalMs: Long = 200L,
        shouldContinue: () -> Boolean = { true },
    ): Boolean = ReadinessWaiter.waitUntil(
        timeoutMs = timeoutMs,
        intervalMs = intervalMs,
        shouldContinue = shouldContinue,
        probe = { isHttpReady(target) },
        failed = { errorText() != null },
    )

    fun stopServer() {
        runCatching { context.stopService(Intent(context, PHPProcess::class.java)) }
    }

    internal fun stopServer(target: PhpProcessTarget) {
        runCatching {
            context.startService(
                targetIntent(target)
                    .setAction(PHPProcess.ACTION_CANCEL_GENERATION),
            )
        }
        if (PHPProcess.lifecycle.awaitStopped(PORT_RELEASE_TIMEOUT_MILLIS)) {
            waitForPortRelease(target.identity.port)
        }
    }

    private fun failServer(target: PhpProcessTarget) {
        runCatching {
            context.startService(targetIntent(target).setAction(PHPProcess.ACTION_FAIL_GENERATION))
        }
    }

    private fun restoreServer(target: PhpProcessTarget, successorGeneration: Long) {
        runCatching {
            context.startService(
                targetIntent(target)
                    .setAction(PHPProcess.ACTION_RESTORE_GENERATION)
                    .putExtra(PHPProcess.EXTRA_SUCCESSOR_GENERATION, successorGeneration),
            )
        }
    }

    private fun stopServerAndWait(): Boolean {
        stopServer()
        return PHPProcess.lifecycle.awaitStopped(2_500L)
    }

    private fun startServer(target: PhpProcessTarget, shouldContinue: () -> Boolean): Boolean =
        PHPProcess.currentTarget().let { previous ->
            PhpStartupTransaction.run(
                shouldContinue = shouldContinue,
                prepareRuntime = {},
                prepareRuntimeCancellable = ::prepareRuntimeLibraries,
                prepareIni = ::preparePhpIni,
                stopPrevious = {
                    if (previous == null) {
                        true
                    } else {
                        stopServer(previous)
                        (PHPProcess.lifecycle.awaitStopped(PORT_RELEASE_TIMEOUT_MILLIS) &&
                            waitForPortRelease(previous.identity.port)).also { stopped ->
                            if (stopped && previous.identity.snapshotGeneration > 0L) {
                                finishSnapshotProcess(previous.identity.snapshotGeneration)
                            } else if (previous.identity.snapshotGeneration > 0L) {
                                coordinateProcessEnd(previous.identity.snapshotGeneration)
                            }
                            if (!stopped) writeStartupError("旧 PHP 服务未能在超时时间内完成停止，请稍后重试。")
                        }
                    }
                },
                dispatch = {
                    clearPreviousError()
                    port = target.identity.port
                    PHPProcess.lifecycle.startRequested()
                    runCatching { context.startService(targetIntent(target)) }.onFailure {
                        PHPProcess.lifecycle.startRequestFailed()
                        throw it
                    }
                    if (target.identity.snapshotGeneration > 0L) {
                        trackSnapshotProcess(target.identity.snapshotGeneration)
                    }
                },
                awaitReady = { waitUntilReady(target, shouldContinue = shouldContinue) },
                cancelDispatched = { failServer(target) },
                rollbackPrevious = {
                    if (previous != null) {
                        restoreServer(previous, target.generation)
                        if (previous.identity.snapshotGeneration > 0L) {
                            trackSnapshotProcess(previous.identity.snapshotGeneration)
                        }
                    }
                },
            ).also { ready ->
                if (!ready && target.identity.snapshotGeneration > 0L && PHPProcess.lifecycle.awaitStopped(2_500L)) {
                    finishSnapshotProcess(target.identity.snapshotGeneration)
                } else if (!ready && target.identity.snapshotGeneration > 0L) {
                    coordinateProcessEnd(target.identity.snapshotGeneration)
                }
            }
        }

    private fun waitForPortRelease(
        targetPort: Int,
        timeoutMs: Long = PORT_RELEASE_TIMEOUT_MILLIS,
    ): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (canBindPort(targetPort)) return true
            Thread.sleep(PORT_RELEASE_POLL_MILLIS)
        }
        return canBindPort(targetPort)
    }

    private fun targetIntent(target: PhpProcessTarget): Intent = Intent(context, PHPProcess::class.java).apply {
        putExtra(PHPProcess.EXTRA_PORT, target.identity.port)
        putExtra(PHPProcess.EXTRA_PROJECT_PATH, target.identity.projectPath)
        putExtra(PHPProcess.EXTRA_RUNTIME_PROJECT_PATH, target.identity.runtimeProjectPath)
        putExtra(PHPProcess.EXTRA_SNAPSHOT_GENERATION, target.identity.snapshotGeneration)
        putExtra(PHPProcess.EXTRA_GENERATION, target.generation)
        putExtra(PHPProcess.EXTRA_OWNER_ID, target.owner.id)
        putExtra(PHPProcess.EXTRA_OWNER_PERSISTENT, target.owner.persistent)
        putExtra(PHPProcess.EXTRA_PSEUDO_STATIC_ENABLED, pseudoStaticEnabled)
        putExtra(PHPProcess.EXTRA_ROUTER_ENTRY_FILE, routerEntryFile)
    }

    private fun legacyTarget(targetPort: Int): PhpProcessTarget = PhpProcessTarget(
        PhpGeneration.next(),
        identity(targetPort),
        PhpOwner("legacy:${logicalProjectDir.canonicalPath}:$targetPort"),
    )

    fun errorText(): String? {
        val errorFile = File(context.filesDir, PHPProcess.PHP_ERROR_FILE)
        return runCatching { errorFile.takeIf { it.isFile && it.length() > 0L }?.readText() }.getOrNull()
    }

    fun runtimeLogText(): String {
        val logFile = File(context.filesDir, PHPProcess.PHP_LOG_FILE)
        return runCatching { logFile.takeIf { it.isFile }?.readText().orEmpty() }.getOrDefault("")
    }

    private fun clearPreviousError() {
        runCatching { File(context.filesDir, PHPProcess.PHP_ERROR_FILE).delete() }
        runCatching { File(context.filesDir, PHPProcess.PHP_LOG_FILE).writeText("") }
    }

    private fun canBindPort(candidate: Int): Boolean {
        return runCatching {
            ServerSocket(candidate).use { socket ->
                socket.reuseAddress = true
                true
            }
        }.getOrDefault(false)
    }

    private fun writeStartupError(message: String) {
        File(context.filesDir, PHPProcess.PHP_ERROR_FILE).writeText(message)
        File(context.filesDir, PHPProcess.PHP_LOG_FILE).appendText("ERROR: $message\n")
    }

    private fun prepareRuntimeLibraries(shouldContinue: () -> Boolean) {
        check(shouldContinue()) { "PHP Runtime 准备已取消" }
        val repository = PhpRuntimeRepository.forContext(context)
        val archive = repository.requirePrepared()
        check(shouldContinue()) { "PHP Runtime 准备已取消" }
        val metadata = repository.metadataFile.takeIf { it.isFile }?.readText().orEmpty()
        val runtimeSha = Regex("\\\"sha256\\\":\\\"([^\\\"]+)\\\"").find(metadata)?.groupValues?.get(1)
            ?: PhpRuntimeRepository.RUNTIME_SHA256
        val root = File(context.filesDir, "php")
        val identity = PhpRuntimeInstaller.Identity(0L, runtimeSha, archive.length(), 0L)
        PhpRuntimeInstaller.install(archive, root, identity)
        if (File(root, "lib/libandroid-support.so").isFile) return
        val staging = File(context.filesDir, "php.preview.staging-${System.nanoTime()}")
        try {
            val canonicalRoot = staging.canonicalFile
            val prefix = canonicalRoot.absolutePath + File.separator
            staging.mkdirs()
            ZipInputStream(archive.inputStream().buffered()).use { zip ->
                while (true) {
                    check(shouldContinue()) { "PHP Runtime 准备已取消" }
                    val entry = zip.nextEntry ?: break
                    val output = File(canonicalRoot, entry.name).canonicalFile
                    require(output.absolutePath == canonicalRoot.absolutePath || output.absolutePath.startsWith(prefix))
                    if (entry.isDirectory) output.mkdirs() else {
                        output.parentFile?.mkdirs()
                        output.outputStream().use { sink ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                check(shouldContinue()) { "PHP Runtime 准备已取消" }
                                val count = zip.read(buffer)
                                if (count < 0) break
                                sink.write(buffer, 0, count)
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
            require(File(staging, "lib/libandroid-support.so").isFile) { "PHP Runtime 缺少必要库" }
            val previous = File(context.filesDir, "php.preview.previous-${System.nanoTime()}")
            if (root.isDirectory) check(root.renameTo(previous))
            check(staging.renameTo(root))
            previous.deleteRecursively()
        } catch (error: Exception) {
            runCatching { staging.deleteRecursively() }
            throw error
        }
    }

    private fun preparePhpIni() {
        val phpIni = File(context.filesDir, "php/${PHPProcess.PHP_INI_FILE}")
        phpIni.parentFile?.mkdirs()
        val rawText = DEFAULT_PHP_INI
        val text = rawText
            .replace("\$MEMORY\$", "128")
            .replace("\$PRIVATE_FILES_PATH\$", context.filesDir.absolutePath)
        phpIni.writeText(text)
        File(context.filesDir, "php/tmp").mkdirs()
    }

    private fun identity(candidatePort: Int) = PhpIdentity(
        logicalProjectDir.canonicalPath,
        candidatePort,
        runtimeProjectDir.canonicalPath,
        snapshotGeneration,
    )

    private fun isHttpReady(target: PhpProcessTarget): Boolean = PhpHttpReadinessProbe.isReady(
        host = "127.0.0.1",
        port = target.identity.port,
        expectedBody = PhpHealthProtocol.responseFor(
            target.identity.projectPath,
            target.identity.port,
            target.identity.snapshotGeneration,
            target.generation,
        ),
    )

    fun isReachable(): Boolean = isHttpReady(PHPProcess.currentTarget() ?: legacyTarget(port))

    fun buildStartupErrorHtml(): String {
        val detail = buildString {
            appendLine(errorText().orEmpty().ifBlank { "PHP server did not become ready on ${baseUrl}." })
            val log = runtimeLogText()
            if (log.isNotBlank()) {
                appendLine()
                appendLine("---- Runtime Log ----")
                append(log)
            }
        }
        val escapedError = escapeHtml(detail)
        return """<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0" />
<title>PHP 预览启动失败</title>
<style>
body{margin:0;padding:24px;background:#101218;color:#f1f3f7;font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",sans-serif;line-height:1.6}
.card{max-width:720px;margin:32px auto;padding:24px;border:1px solid rgba(255,255,255,.1);border-radius:16px;background:#171a22}
h1{font-size:20px;margin:0 0 12px;color:#ffb4ab}
p{color:#c8cbd6;margin:0 0 16px}
pre{white-space:pre-wrap;word-break:break-word;background:#0b0d12;border-radius:12px;padding:16px;color:#d8dee9;font-size:12px;overflow:auto}
</style>
</head>
<body><div class="card"><h1>PHP 预览启动失败</h1><p>请确认设备 ABI 支持 hopweb 的 PHP 运行库，并重新进入预览。</p><pre>$escapedError</pre></div></body>
</html>"""
    }

    private fun escapeHtml(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            when (ch) {
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '&' -> append("&amp;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    companion object {
        private const val PORT_RELEASE_TIMEOUT_MILLIS = 2_500L
        private const val PORT_RELEASE_POLL_MILLIS = 50L
        private val cleanupExecutor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "PhpPreviewCleanup").apply { isDaemon = true }
        }
        private val startupGate = Any()
        private val snapshotProcesses = linkedMapOf<Long, PreviewSnapshotProcessToken>()
        const val DEFAULT_PORT = 5510
        private const val PHP_LIB_ZIP = "lib.zip"
        private const val DEFAULT_PHP_INI = """
memory_limit = 128M;
post_max_size = 64M;
max_execution_time = 0;
max_input_time = 0;
session.save_path = "${'$'}PRIVATE_FILES_PATH${'$'}/php/tmp";
        """

        @Synchronized
        internal fun trackSnapshotProcess(snapshotGeneration: Long) {
            if (snapshotGeneration <= 0L || snapshotProcesses.containsKey(snapshotGeneration)) return
            PreviewSnapshotCoordinator.processStarted(snapshotGeneration)?.let {
                snapshotProcesses[snapshotGeneration] = it
            }
        }

        @Synchronized
        internal fun finishSnapshotProcess(snapshotGeneration: Long) {
            snapshotProcesses.remove(snapshotGeneration)?.let(PreviewSnapshotCoordinator::processEnded)
        }

        private fun coordinateProcessEnd(snapshotGeneration: Long) {
            cleanupExecutor.schedule({
                if (PHPProcess.lifecycle.awaitStopped(5_000L)) {
                    finishSnapshotProcess(snapshotGeneration)
                } else {
                    coordinateProcessEnd(snapshotGeneration)
                }
            }, 250L, TimeUnit.MILLISECONDS)
        }

        fun relativeUrl(projectDir: File, targetFile: File, port: Int = DEFAULT_PORT): String {
            val root = projectDir.canonicalFile
            val target = targetFile.canonicalFile
            val relative = target.relativeTo(root).invariantSeparatorsPath
                .split('/')
                .joinToString("/") { java.net.URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
            return "http://127.0.0.1:$port/$relative"
        }

        fun canBindPort(port: Int): Boolean {
            return runCatching { ServerSocket(port.coerceIn(1024, 65535)).use { true } }.getOrDefault(false)
        }

        fun canBindDefaultPort(): Boolean {
            return canBindPort(DEFAULT_PORT)
        }
    }
}
