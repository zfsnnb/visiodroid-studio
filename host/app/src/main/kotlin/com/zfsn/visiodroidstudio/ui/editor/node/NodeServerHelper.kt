package com.zfsn.visiodroidstudio.ui.editor.node

import android.content.Context
import android.content.Intent
import com.zfsn.visiodroidstudio.ui.editor.PreviewSnapshotCoordinator
import com.zfsn.visiodroidstudio.ui.editor.PreviewSnapshotLease
import com.zfsn.visiodroidstudio.ui.editor.PreviewSnapshotProcessToken
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import java.security.MessageDigest

data class NodeScriptSession(val sessionId: String, val directory: File)

data class NodeScriptOutput(val events: List<NodeObservedOutput>, val exitCode: Int?)

internal object NodeHttpReadinessProbe {
    fun expectedBody(identity: NodePreviewIdentity, generation: Long): String {
        val value = "${identity.canonicalProjectPath}:${identity.port}:${identity.snapshotGeneration}:$generation"
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return "vds-node:" + digest.take(16).joinToString("") { "%02x".format(it) }
    }

    fun isReady(host: String, port: Int, expectedBody: String, timeoutMs: Int = 500): Boolean = runCatching {
        val connection = URL("http", host, port, "/.vds/health/node").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.instanceFollowRedirects = false
            connection.responseCode == 200 && connection.inputStream.bufferedReader().use { it.readText() } == expectedBody
        } finally {
            connection.disconnect()
        }
    }.getOrDefault(false)
}

class NodeScriptOutputCursor internal constructor(
    session: NodeScriptSession,
    stdoutOffset: Long = 0L,
    stderrOffset: Long = 0L
) {
    internal val stdout = NodeIncrementalOutputReader(
        File(session.directory, "stdout"),
        NodeEventType.STDOUT,
        initialOffset = stdoutOffset
    )
    internal val stderr = NodeIncrementalOutputReader(
        File(session.directory, "stderr"),
        NodeEventType.STDERR,
        initialOffset = stderrOffset
    )
    internal var preferStdout = true
    internal var lastObservedAtMillis = 0L
    val stdoutOffset: Long get() = stdout.offset
    val stderrOffset: Long get() = stderr.offset
}

class NodeServerHelper(
    private val context: Context,
    private val logicalProjectDir: File,
    private val runtimeProjectDir: File = logicalProjectDir,
    private val snapshotGeneration: Long = 0L,
) {
    private val ownerId = UUID.randomUUID().toString()
    private val serverIdentity: NodePreviewIdentity
        get() = NodePreviewIdentity(
            logicalProjectDir.canonicalPath,
            port,
            runtimeProjectDir.canonicalPath,
            snapshotGeneration,
        )
    @Volatile
    private var acquireCancelled = false
    private var previewLease: NodePreviewLease? = null
    private var snapshotLease: PreviewSnapshotLease? = null
    private var snapshotProcessToken: PreviewSnapshotProcessToken? = null
    private var scriptTarget: NodePreviewTarget? = null
    private val targetStore = NodeTargetStore(context.filesDir)
    var port: Int = NodeProcess.DEFAULT_PORT
        private set
    val baseUrl: String
        get() = "http://127.0.0.1:$port/"

    fun isServerHealthy(): Boolean = previewLease?.target?.let { target ->
        activeServerTarget == target && isHttpReady(target, target.identity.port)
    } == true

    fun ensureServerReady(
        entryFile: String = "server.js",
        preferredPort: Int = NodeProcess.DEFAULT_PORT,
        shouldContinue: () -> Boolean = { true }
    ): Boolean {
        val targetPort = preferredPort.coerceIn(1024, 65535)
        port = targetPort
        acquireCancelled = false
        val existingLease = previewLease?.takeIf { it.target.identity == serverIdentity }
        val persistedTarget = if (existingLease == null && leaseState.activeTarget() == null) {
            val snapshot = targetStore.read()
            val target = snapshot.recoverableTarget
                ?.takeIf { it.runMode == NodeProcess.MODE_SERVER && it.identity == serverIdentity }
            val leaseActiveTarget = snapshot.activeTarget()?.takeIf { it == target }
            val identityConfirmed = leaseActiveTarget == null && target?.let { isHttpReady(it.toPreviewTarget(), targetPort) } == true
            (leaseActiveTarget ?: snapshot.activeTarget(identityConfirmed = identityConfirmed).takeIf { it == target })?.toPreviewTarget()
                .also {
                    if (it == null && target != null) {
                        targetStore.reclaimExpired(expectedGeneration = target.generation)
                    }
                }
        } else {
            null
        }
        previewLease = existingLease ?: acquirePreviewLease(
            identity = serverIdentity,
            owner = ownerId,
            adoptedTarget = leaseState.activeTarget()?.takeIf { it.identity == serverIdentity }
                ?: persistedTarget
                ?: reserveTarget(
                    identity = serverIdentity,
                    runMode = NodeProcess.MODE_SERVER,
                    sessionId = "legacy",
                    entryFile = entryFile,
                ).toPreviewTarget(),
        )
        var lease = previewLease ?: return false
        if (persistedTarget != null && snapshotGeneration > 0L) {
            PreviewSnapshotCoordinator.recover(context.cacheDir, setOf(snapshotGeneration))
        }
        if (snapshotGeneration > 0L && snapshotLease == null) {
            snapshotLease = PreviewSnapshotCoordinator.acquire(snapshotGeneration, "node:$ownerId")
                ?: run {
                    targetStore.markInactive(lease.target.generation)
                    previewLease?.let(leaseState::cancel)
                    previewLease = null
                    return false
                }
        }
        if (persistedTarget != null && lease.target == persistedTarget) {
            synchronized(serverLock) { activeServerTarget = persistedTarget }
        }
        fun ownsLease(): Boolean {
            if (acquireCancelled) return false
            if (leaseState.publish(lease, shouldContinue)) return true
            val successor = leaseState.adoptSuccessor(lease) ?: return false
            lease = successor
            previewLease = successor
            return leaseState.publish(successor, shouldContinue)
        }
        var locked = false
        var ready = false
        var preservePersistedTarget = false
        try {
            while (ownsLease() && !locked) {
                locked = serverOperationLock.tryLock(100L, TimeUnit.MILLISECONDS)
            }
            if (!locked || !ownsLease()) return false
            if (activeServerTarget == lease.target && isHttpReady(lease.target, targetPort)) {
                trackSnapshotProcess()
                ready = true
                return true
            }
            if (persistedTarget == lease.target && waitForRecoveredServer(lease.target, ::ownsLease)) {
                trackSnapshotProcess()
                ready = true
                return true
            }
            if (persistedTarget == lease.target && targetStore.read().activeTarget()?.toPreviewTarget() == lease.target) {
                preservePersistedTarget = true
                return false
            }
            stopServerAndWait(lease.target, targetPort, ::ownsLease)
            if (!ownsLease()) return false
            val successorGeneration = reserveTarget(
                identity = lease.target.identity,
                runMode = NodeProcess.MODE_SERVER,
                sessionId = "legacy",
                entryFile = entryFile,
            ).generation
            lease = leaseState.renew(lease, successorGeneration)?.also { previewLease = it } ?: return false
            clearPreviousError()
            if (!canBindPort(targetPort)) {
                writeStartupError("Node.js 预览端口 $targetPort 被占用。请关闭占用该端口的服务，或把代码里的监听端口和预览端口改成同一个可用端口。")
                targetStore.markInactive(lease.target.generation)
                return false
            }
            try {
                context.startService(Intent(context, NodeProcess::class.java).apply {
                    putExtra(NodeProcess.EXTRA_PORT, port)
                    putExtra(NodeProcess.EXTRA_PROJECT_PATH, logicalProjectDir.canonicalPath)
                    putExtra(NodeProcess.EXTRA_RUNTIME_PROJECT_PATH, runtimeProjectDir.canonicalPath)
                    putExtra(NodeProcess.EXTRA_SNAPSHOT_GENERATION, snapshotGeneration)
                    putExtra(NodeProcess.EXTRA_ENTRY_FILE, entryFile)
                    putExtra(NodeProcess.EXTRA_RUN_MODE, NodeProcess.MODE_SERVER)
                    putExtra(NodeProcess.EXTRA_GENERATION, lease.target.generation)
                    putExtra(NodeProcess.EXTRA_OWNER, lease.owner)
                })
            } catch (error: Exception) {
                targetStore.markInactive(lease.target.generation)
                throw error
            }
            trackSnapshotProcess()
            ready = waitUntilReady(shouldContinue = ::ownsLease) && leaseState.publish(lease, shouldContinue)
            if (ready) {
                synchronized(serverLock) { activeServerTarget = lease.target }
            }
            return ready
        } finally {
            if (locked) serverOperationLock.unlock()
            if (preservePersistedTarget) releaseLeaseWithoutStopping(lease)
            else if (!ready) cancelLease(lease)
        }
    }

    fun prepareScriptSession(): NodeScriptSession {
        val sessionId = UUID.randomUUID().toString()
        return NodeScriptSession(sessionId, File(context.filesDir, "node_sessions/$sessionId"))
    }

    fun restoreScriptSession(sessionId: String): NodeScriptSession =
        NodeScriptSession(sessionId, File(context.filesDir, "node_sessions/$sessionId"))

    fun startScript(
        session: NodeScriptSession,
        entryFile: String = "app/server.js",
        preferredPort: Int = NodeProcess.DEFAULT_PORT
    ) {
        val targetPort = preferredPort.coerceIn(1024, 65535)
        stopServer()
        clearPreviousError()
        port = targetPort
        val target = reserveTarget(
            identity = serverIdentity,
            runMode = NodeProcess.MODE_SCRIPT,
            sessionId = session.sessionId,
            entryFile = entryFile,
        ).toPreviewTarget()
        scriptTarget = target
        try {
            if (snapshotGeneration > 0L && snapshotLease == null) {
                snapshotLease = PreviewSnapshotCoordinator.acquire(snapshotGeneration, "node-script:$ownerId")
                    ?: error("Preview snapshot is no longer owned by this request")
            }
            context.startService(Intent(context, NodeProcess::class.java).apply {
                putExtra(NodeProcess.EXTRA_PORT, port)
                putExtra(NodeProcess.EXTRA_PROJECT_PATH, logicalProjectDir.canonicalPath)
                putExtra(NodeProcess.EXTRA_RUNTIME_PROJECT_PATH, runtimeProjectDir.canonicalPath)
                putExtra(NodeProcess.EXTRA_SNAPSHOT_GENERATION, snapshotGeneration)
                putExtra(NodeProcess.EXTRA_ENTRY_FILE, entryFile)
                putExtra(NodeProcess.EXTRA_RUN_MODE, NodeProcess.MODE_SCRIPT)
                putExtra(NodeProcess.EXTRA_SESSION_ID, session.sessionId)
                putExtra(NodeProcess.EXTRA_GENERATION, target.generation)
                putExtra(NodeProcess.EXTRA_OWNER, ownerId)
            })
            trackSnapshotProcess()
        } catch (error: Exception) {
            targetStore.markInactive(target.generation)
            completeScript(target)
            throw error
        }
    }

    fun isScriptReady(session: NodeScriptSession): Boolean =
        File(session.directory, "stdout").isFile && File(session.directory, "stderr").isFile

    fun stopScript(session: NodeScriptSession, shouldContinue: () -> Boolean = { true }): Boolean {
        val exitFile = File(session.directory, "exit")
        if (readNodeExitMarker(exitFile) != null) {
            completeScript()
            return true
        }
        val target = scriptTarget
        val requested = stopServer()
        if (!requested) return readNodeExitMarker(exitFile) != null
        val deadline = System.currentTimeMillis() + SCRIPT_STOP_TIMEOUT_MILLIS
        while (shouldContinue() && System.currentTimeMillis() < deadline) {
            if (readNodeExitMarker(exitFile) != null) {
                return waitForStableOutput(session, deadline).also { stable ->
                    if (stable) completeScript(target)
                }
            }
            Thread.sleep(SCRIPT_STOP_POLL_MILLIS)
        }
        return false
    }

    fun completeScript(target: NodePreviewTarget? = scriptTarget) {
        snapshotLease?.let(PreviewSnapshotCoordinator::release)
        snapshotLease = null
        target?.let(::awaitStoppedAndReleaseProcess)
        if (scriptTarget == target) scriptTarget = null
    }

    fun stopServer(): Boolean {
        return stopServer(expectedTarget = null)
    }

    private fun stopServer(expectedTarget: NodePreviewTarget?): Boolean {
        val target = expectedTarget ?: scriptTarget ?: synchronized(serverLock) {
            activeServerTarget ?: leaseState.activeTarget()
        } ?: return false
        synchronized(serverLock) {
            if (expectedTarget != null && activeServerTarget != null && activeServerTarget != expectedTarget) return false
            if (activeServerTarget == target) activeServerTarget = null
            pendingStop?.cancel(false)
            pendingStop = null
        }
        if (scriptTarget == target) scriptTarget = null
        return runCatching {
            context.startService(Intent(context, NodeProcess::class.java).apply {
                setAction(NodeProcess.ACTION_STOP_GENERATION)
                putExtra(NodeProcess.EXTRA_PORT, target.identity.port)
                putExtra(NodeProcess.EXTRA_PROJECT_PATH, target.identity.canonicalProjectPath)
                putExtra(NodeProcess.EXTRA_RUNTIME_PROJECT_PATH, target.identity.runtimeProjectPath)
                putExtra(NodeProcess.EXTRA_SNAPSHOT_GENERATION, target.identity.snapshotGeneration)
                putExtra(NodeProcess.EXTRA_GENERATION, target.generation)
                putExtra(NodeProcess.EXTRA_OWNER, ownerId)
            })
            true
        }.getOrDefault(false)
    }

    fun releasePreviewLease() {
        val lease = previewLease ?: return
        previewLease = null
        val result = leaseState.release(lease)
        snapshotLease?.let(PreviewSnapshotCoordinator::release)
        snapshotLease = null
        synchronized(serverLock) {
            if (!result.shouldStop || activeServerTarget != lease.target) return
            pendingStop?.cancel(false)
            pendingStop = cleanupExecutor.schedule({
                synchronized(serverLock) {
                    if (leaseState.activeTarget() == null && activeServerTarget == lease.target) {
                        stopServer(lease.target)
                        awaitStoppedAndReleaseProcess(lease.target)
                    }
                }
            }, SERVER_REUSE_MILLIS, TimeUnit.MILLISECONDS)
        }
    }

    fun cancelAcquire() {
        acquireCancelled = true
        val lease = previewLease
        previewLease = null
        val result = lease?.let(leaseState::cancel)
        snapshotLease?.let(PreviewSnapshotCoordinator::release)
        snapshotLease = null
        if (result?.shouldStop == true) stopServer(lease.target)
        if (result?.shouldStop == true) awaitStoppedAndReleaseProcess(lease.target)
    }

    private fun cancelLease(lease: NodePreviewLease) {
        if (previewLease == lease) previewLease = null
        val result = leaseState.cancel(lease)
        snapshotLease?.let(PreviewSnapshotCoordinator::release)
        snapshotLease = null
        if (result.shouldStop && activeServerTarget == lease.target) stopServer(lease.target)
        if (result.shouldStop) awaitStoppedAndReleaseProcess(lease.target)
    }

    private fun releaseLeaseWithoutStopping(lease: NodePreviewLease) {
        if (previewLease == lease) previewLease = null
        leaseState.cancel(lease)
        snapshotLease?.let(PreviewSnapshotCoordinator::release)
        snapshotLease = null
        synchronized(serverLock) {
            if (activeServerTarget == lease.target) activeServerTarget = null
        }
    }

    private fun awaitStoppedAndReleaseProcess(target: NodePreviewTarget) {
        val processToken = snapshotProcessToken ?: return
        if (target.identity.snapshotGeneration <= 0L) return
        val deadline = System.currentTimeMillis() + PORT_RELEASE_TIMEOUT_MILLIS
        while (System.currentTimeMillis() < deadline && isHttpReady(target, target.identity.port, 100)) {
            Thread.sleep(50L)
        }
        if (!isHttpReady(target, target.identity.port, 100)) {
            snapshotProcessToken = null
            PreviewSnapshotCoordinator.processEnded(processToken)
        } else {
            coordinateProcessEnd(target, processToken)
        }
    }

    private fun trackSnapshotProcess() {
        if (snapshotProcessToken == null && snapshotGeneration > 0L) {
            snapshotProcessToken = PreviewSnapshotCoordinator.processStarted(snapshotGeneration)
        }
    }

    private fun markTargetProcessStopped(target: NodePreviewTarget?) {
        val generation = target?.identity?.snapshotGeneration ?: return
        val processToken = snapshotProcessToken ?: return
        if (generation <= 0L || processToken.generation != generation) return
        snapshotProcessToken = null
        PreviewSnapshotCoordinator.processEnded(processToken)
    }

    private fun coordinateProcessEnd(target: NodePreviewTarget, processToken: PreviewSnapshotProcessToken) {
        cleanupExecutor.schedule({
            if (isHttpReady(target, target.identity.port, 100)) {
                coordinateProcessEnd(target, processToken)
            } else {
                if (snapshotProcessToken == processToken) snapshotProcessToken = null
                PreviewSnapshotCoordinator.processEnded(processToken)
            }
        }, 250L, TimeUnit.MILLISECONDS)
    }

    private fun waitForStableOutput(session: NodeScriptSession, deadline: Long, shouldContinue: () -> Boolean = { true }): Boolean {
        var stableSamples = 0
        var previousLengths = -1L to -1L
        while (shouldContinue() && System.currentTimeMillis() < deadline) {
            val lengths = File(session.directory, "stdout").length() to File(session.directory, "stderr").length()
            stableSamples = if (lengths == previousLengths) stableSamples + 1 else 0
            if (stableSamples >= SCRIPT_STOP_STABLE_SAMPLES) return true
            previousLengths = lengths
            Thread.sleep(SCRIPT_STOP_POLL_MILLIS)
        }
        return false
    }

    private fun stopServerAndWait(
        target: NodePreviewTarget,
        targetPort: Int,
        shouldContinue: () -> Boolean = { true }
    ) {
        val activeTarget = activeServerTarget
        when {
            activeTarget == target -> stopServer(target)
            activeTarget != null -> stopServer(activeTarget)
            else -> stopServer(target)
        }
        val deadline = System.currentTimeMillis() + 2_500L
        while (shouldContinue() && System.currentTimeMillis() < deadline) {
            if (canBindPort(targetPort)) {
                markTargetProcessStopped(activeTarget)
                return
            }
            Thread.sleep(100L)
        }
    }

    fun errorText(): String? = runCatching {
        File(context.filesDir, NodeProcess.NODE_ERROR_FILE).takeIf { it.isFile && it.length() > 0L }?.readText()
    }.getOrNull()

    fun runtimeLogText(): String = runCatching {
        File(context.filesDir, NodeProcess.NODE_LOG_FILE).takeIf { it.isFile }?.readText().orEmpty()
    }.getOrDefault("")

    fun buildStartupErrorHtml(): String {
        val detail = buildString {
            appendLine(errorText().orEmpty().ifBlank { "Node.js server did not become ready on $baseUrl." })
            val log = runtimeLogText()
            if (log.isNotBlank()) {
                appendLine()
                appendLine("---- Runtime Log ----")
                append(log)
            }
        }
        return """<!DOCTYPE html><html lang="zh-CN"><head><meta charset="UTF-8"/><meta name="viewport" content="width=device-width,initial-scale=1.0"/><title>Node.js 预览启动失败</title><style>body{margin:0;padding:24px;background:#101218;color:#f1f3f7;font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",sans-serif;line-height:1.6}.card{max-width:720px;margin:32px auto;padding:24px;border:1px solid rgba(255,255,255,.1);border-radius:16px;background:#171a22}h1{font-size:20px;margin:0 0 12px;color:#ffb4ab}p{color:#c8cbd6;margin:0 0 16px}pre{white-space:pre-wrap;word-break:break-word;background:#0b0d12;border-radius:12px;padding:16px;color:#d8dee9;font-size:12px;overflow:auto}</style></head><body><div class="card"><h1>Node.js 预览启动失败</h1><p>请进入编译环境安装当前 ABI 的 Node.js runtime，然后重新预览。</p><pre>${escapeHtml(detail)}</pre></div></body></html>"""
    }

    fun createScriptOutputCursor(
        session: NodeScriptSession,
        stdoutOffset: Long = 0L,
        stderrOffset: Long = 0L
    ) = NodeScriptOutputCursor(session, stdoutOffset, stderrOffset)

    fun hasUnreadScriptOutput(session: NodeScriptSession, cursor: NodeScriptOutputCursor): Boolean =
        File(session.directory, "stdout").length() > cursor.stdout.offset ||
            File(session.directory, "stderr").length() > cursor.stderr.offset

    fun readScriptOutput(session: NodeScriptSession, cursor: NodeScriptOutputCursor): NodeScriptOutput {
        val observedAtMillis = maxOf(System.currentTimeMillis(), cursor.lastObservedAtMillis + 1L)
        val streams = listOf(
            Triple(File(session.directory, "stdout").lastModified(), cursor.stdout, true),
            Triple(File(session.directory, "stderr").lastModified(), cursor.stderr, false)
        ).sortedWith(compareBy<Triple<Long, NodeIncrementalOutputReader, Boolean>> { it.first }
            .thenBy { if (it.third == cursor.preferStdout) 0 else 1 })
        val events = streams.flatMap { it.second.readAppended(observedAtMillis) }
        cursor.preferStdout = !cursor.preferStdout
        val exitCode = readNodeExitMarker(File(session.directory, "exit"))
        val finalEvents = if (exitCode == null || hasUnreadScriptOutput(session, cursor)) {
            events
        } else {
            events + cursor.stdout.flush(observedAtMillis) + cursor.stderr.flush(observedAtMillis)
        }
        val sequencedEvents = finalEvents.mapIndexed { index, event ->
            event.copy(observedAtMillis = observedAtMillis + index)
        }
        cursor.lastObservedAtMillis = sequencedEvents.lastOrNull()?.observedAtMillis ?: observedAtMillis
        return NodeScriptOutput(sequencedEvents, exitCode)
    }

    fun readFinalScriptOutput(session: NodeScriptSession, cursor: NodeScriptOutputCursor): NodeScriptOutput {
        val events = mutableListOf<NodeObservedOutput>()
        while (hasUnreadScriptOutput(session, cursor)) {
            events += readScriptOutput(session, cursor).events
        }
        events += cursor.stdout.flush(System.currentTimeMillis())
        events += cursor.stderr.flush(System.currentTimeMillis())
        return NodeScriptOutput(events, readNodeExitMarker(File(session.directory, "exit")))
    }

    private fun clearPreviousError() {
        runCatching { File(context.filesDir, NodeProcess.NODE_ERROR_FILE).delete() }
        runCatching { File(context.filesDir, NodeProcess.NODE_LOG_FILE).writeText("") }
        runCatching { File(context.filesDir, NodeProcess.NODE_EXIT_FILE).delete() }
    }

    private fun waitUntilReady(timeoutMs: Long = 8_000L, intervalMs: Long = 250L, shouldContinue: () -> Boolean = { true }): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!acquireCancelled && shouldContinue() && System.currentTimeMillis() < deadline) {
            if (isHttpReady(previewLease?.target ?: return false, port)) return true
            if (errorText() != null) return false
            Thread.sleep(intervalMs)
        }
        return !acquireCancelled && shouldContinue() && previewLease?.target?.let { isHttpReady(it, port) } == true
    }

    private fun waitForRecoveredServer(
        target: NodePreviewTarget,
        shouldContinue: () -> Boolean,
        timeoutMs: Long = RECOVERED_SERVER_GRACE_MILLIS,
    ): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!acquireCancelled && shouldContinue() && System.currentTimeMillis() < deadline) {
            if (isHttpReady(target, target.identity.port)) return true
            Thread.sleep(RECOVERED_SERVER_POLL_MILLIS)
        }
        return !acquireCancelled && shouldContinue() && isHttpReady(target, target.identity.port)
    }

    private fun canBindPort(candidate: Int): Boolean = runCatching {
        ServerSocket(candidate).use { socket ->
            socket.reuseAddress = true
            true
        }
    }.getOrDefault(false)

    private fun writeStartupError(message: String) {
        File(context.filesDir, NodeProcess.NODE_ERROR_FILE).writeText(message)
        File(context.filesDir, NodeProcess.NODE_LOG_FILE).appendText("ERROR: $message\n")
    }

    fun isReachable(): Boolean = runCatching {
        Socket().use { socket -> socket.connect(InetSocketAddress("127.0.0.1", port), 500) }
        true
    }.getOrDefault(false)

    private fun isHttpReady(target: NodePreviewTarget, port: Int = this.port, timeoutMs: Int = 500): Boolean =
        NodeHttpReadinessProbe.isReady("127.0.0.1", port, NodeHttpReadinessProbe.expectedBody(target.identity, target.generation), timeoutMs)

    private fun reserveTarget(
        identity: NodePreviewIdentity,
        runMode: String,
        sessionId: String,
        entryFile: String,
    ): NodeProcessTarget = targetStore.reserveRecoverable(
        localGeneration = NodePreviewLeaseState.localHighWatermark(),
        identity = identity,
        owner = ownerId,
        runMode = runMode,
        sessionId = sessionId,
        entryFile = entryFile,
    ).also { NodePreviewLeaseState.observeGeneration(it.generation) }

    private fun acquirePreviewLease(
        identity: NodePreviewIdentity,
        owner: String,
        adoptedTarget: NodePreviewTarget,
    ): NodePreviewLease = leaseState.acquire(
        identity = identity,
        owner = owner,
        adoptedTarget = adoptedTarget,
    ).also {
        synchronized(serverLock) {
            pendingStop?.cancel(false)
            pendingStop = null
        }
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
        private val serverLock = Any()
        private val cleanupExecutor = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "NodePreviewCleanup").apply { isDaemon = true }
        }
        private val serverOperationLock = ReentrantLock()
        private var pendingStop: ScheduledFuture<*>? = null
        private val leaseState = NodePreviewLeaseState()
        @Volatile
        private var activeServerTarget: NodePreviewTarget? = null
        private const val SERVER_REUSE_MILLIS = 30_000L
        private const val PORT_RELEASE_TIMEOUT_MILLIS = 2_500L
        private const val RECOVERED_SERVER_GRACE_MILLIS = 8_000L
        private const val RECOVERED_SERVER_POLL_MILLIS = 250L
        private const val SCRIPT_STOP_TIMEOUT_MILLIS = 2_500L
        private const val SCRIPT_STOP_POLL_MILLIS = 25L
        private const val SCRIPT_STOP_STABLE_SAMPLES = 3

    }
}

internal fun ByteArray.decodeCompleteUtf8(): String {
    if (isEmpty()) return ""
    var lead = lastIndex
    while (lead >= 0 && (this[lead].toInt() and 0xC0) == 0x80) lead--
    if (lead < 0) return toString(Charsets.UTF_8)
    val first = this[lead].toInt() and 0xFF
    val expected = when {
        first and 0x80 == 0 -> 1
        first and 0xE0 == 0xC0 -> 2
        first and 0xF0 == 0xE0 -> 3
        first and 0xF8 == 0xF0 -> 4
        else -> 1
    }
    val completeLength = if (size - lead < expected) lead else size
    return String(this, 0, completeLength, Charsets.UTF_8)
}
