package com.zfsn.visiodroidstudio.ui.editor.node

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

internal enum class NodeTargetActivity { STARTING, RUNNING }

internal data class NodeTargetActiveState(
    val status: NodeTargetActivity,
    val generation: Long,
    val snapshotGeneration: Long,
    val updatedAtMillis: Long,
)

internal data class NodeTargetSnapshot(
    val highestGeneration: Long,
    val recoverableTarget: NodeProcessTarget?,
    val activity: NodeTargetActiveState? = null,
) {
    fun activeTarget(
        nowMillis: Long = System.currentTimeMillis(),
        leaseMillis: Long = NodeTargetStore.DEFAULT_ACTIVE_LEASE_MILLIS,
        identityConfirmed: Boolean = false,
    ): NodeProcessTarget? {
        val target = recoverableTarget ?: return null
        val active = activity ?: return null
        if (active.generation != target.generation || active.snapshotGeneration != target.identity.snapshotGeneration) return null
        return target.takeIf { identityConfirmed || nowMillis - active.updatedAtMillis <= leaseMillis }
    }
}

internal class NodeTargetStore(directory: File) {
    private val stateFile = File(directory, STATE_FILE)
    private val lockFile = File(directory, LOCK_FILE)

    fun read(): NodeTargetSnapshot = withLockedProperties { properties -> properties.toSnapshot() }

    fun allocateGeneration(localGeneration: Long): Long = withLockedProperties(write = true) { properties ->
        val next = maxOf(localGeneration, properties.highestGeneration()) + 1L
        properties.setProperty(KEY_GENERATION, next.toString())
        next
    }

    fun reserveRecoverable(
        localGeneration: Long,
        identity: NodePreviewIdentity,
        owner: String,
        runMode: String,
        sessionId: String,
        entryFile: String,
    ): NodeProcessTarget = withLockedProperties(write = true) { properties ->
        val target = NodeProcessTarget(
            generation = maxOf(localGeneration, properties.highestGeneration()) + 1L,
            identity = identity,
            owner = owner,
            runMode = runMode,
            sessionId = sessionId,
            entryFile = entryFile,
        )
        properties.writeRecoverable(target, NodeTargetActivity.STARTING, System.currentTimeMillis())
        target
    }

    fun persistRecoverable(target: NodeProcessTarget) = withLockedProperties(write = true) { properties ->
        properties.setProperty(KEY_GENERATION, maxOf(properties.highestGeneration(), target.generation).toString())
        if (target.generation >= properties.targetGeneration()) {
            properties.writeRecoverable(target, NodeTargetActivity.STARTING, System.currentTimeMillis())
        }
    }

    fun markStarting(target: NodeProcessTarget, nowMillis: Long = System.currentTimeMillis()) =
        markActive(target, NodeTargetActivity.STARTING, nowMillis)

    fun markRunning(target: NodeProcessTarget, nowMillis: Long = System.currentTimeMillis()) =
        markActive(target, NodeTargetActivity.RUNNING, nowMillis)

    fun heartbeat(generation: Long, nowMillis: Long = System.currentTimeMillis()): Boolean =
        withLockedProperties(write = true) { properties ->
            if (properties.targetGeneration() != generation || properties.activeGeneration() != generation) return@withLockedProperties false
            properties.setProperty(KEY_ACTIVE_UPDATED_AT, nowMillis.toString())
            true
        }

    fun markInactive(generation: Long) = clearRecoverable(generation)

    fun reclaimExpired(
        nowMillis: Long = System.currentTimeMillis(),
        leaseMillis: Long = DEFAULT_ACTIVE_LEASE_MILLIS,
        expectedGeneration: Long? = null,
    ): Boolean = withLockedProperties(write = true) { properties ->
        val generation = properties.targetGeneration()
        if (generation <= 0L || properties.getProperty(KEY_RECOVERABLE) != true.toString()) return@withLockedProperties false
        if (expectedGeneration != null && generation != expectedGeneration) return@withLockedProperties false
        val updatedAt = properties.getProperty(KEY_ACTIVE_UPDATED_AT)?.toLongOrNull()
        if (properties.activeGeneration() == generation && updatedAt != null && nowMillis - updatedAt <= leaseMillis) {
            return@withLockedProperties false
        }
        properties.clearTarget()
        true
    }

    fun persistHighWatermark(generation: Long) = withLockedProperties(write = true) { properties ->
        properties.setProperty(KEY_GENERATION, maxOf(properties.highestGeneration(), generation).toString())
    }

    fun clearRecoverable(generation: Long) = withLockedProperties(write = true) { properties ->
        properties.setProperty(KEY_GENERATION, maxOf(properties.highestGeneration(), generation).toString())
        if (properties.targetGeneration() == generation) {
            properties.clearTarget()
        }
    }

    private fun markActive(target: NodeProcessTarget, status: NodeTargetActivity, nowMillis: Long) =
        withLockedProperties(write = true) { properties ->
            if (target.generation >= properties.targetGeneration()) {
                properties.writeRecoverable(target, status, nowMillis)
            }
        }

    private fun <T> withLockedProperties(write: Boolean = false, block: (Properties) -> T): T = synchronized(processLock) {
        stateFile.parentFile?.mkdirs()
        RandomAccessFile(lockFile, "rw").use { file ->
            file.channel.lock().use {
                val properties = Properties()
                val bytes = if (stateFile.isFile) stateFile.readBytes() else byteArrayOf()
                if (bytes.isNotEmpty()) {
                    ByteArrayInputStream(bytes).use(properties::load)
                }
                val result = block(properties)
                if (write) {
                    val output = ByteArrayOutputStream()
                    properties.store(output, null)
                    val pending = File(stateFile.parentFile, "$STATE_FILE.pending")
                    RandomAccessFile(pending, "rw").use { pendingFile ->
                        pendingFile.setLength(0L)
                        pendingFile.write(output.toByteArray())
                        pendingFile.channel.force(true)
                    }
                    Files.move(
                        pending.toPath(),
                        stateFile.toPath(),
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING,
                    )
                }
                result
            }
        }
    }

    private fun Properties.highestGeneration(): Long = getProperty(KEY_GENERATION)?.toLongOrNull() ?: 0L

    private fun Properties.targetGeneration(): Long =
        getProperty(KEY_TARGET_GENERATION)?.toLongOrNull() ?: highestGeneration()

    private fun Properties.activeGeneration(): Long = getProperty(KEY_ACTIVE_GENERATION)?.toLongOrNull() ?: 0L

    private fun Properties.writeRecoverable(
        target: NodeProcessTarget,
        status: NodeTargetActivity,
        nowMillis: Long,
    ) {
        setProperty(KEY_GENERATION, maxOf(highestGeneration(), target.generation).toString())
        setProperty(KEY_RECOVERABLE, true.toString())
        setProperty(KEY_TARGET_GENERATION, target.generation.toString())
        setProperty(KEY_PORT, target.identity.port.toString())
        setProperty(KEY_PATH, target.identity.canonicalProjectPath)
        setProperty(KEY_RUNTIME_PATH, target.identity.runtimeProjectPath)
        setProperty(KEY_SNAPSHOT_GENERATION, target.identity.snapshotGeneration.toString())
        setProperty(KEY_OWNER, target.owner)
        setProperty(KEY_RUN_MODE, target.runMode)
        setProperty(KEY_SESSION_ID, target.sessionId)
        setProperty(KEY_ENTRY_FILE, target.entryFile)
        setProperty(KEY_ACTIVE_STATUS, status.name)
        setProperty(KEY_ACTIVE_GENERATION, target.generation.toString())
        setProperty(KEY_ACTIVE_SNAPSHOT_GENERATION, target.identity.snapshotGeneration.toString())
        setProperty(KEY_ACTIVE_UPDATED_AT, nowMillis.toString())
    }

    private fun Properties.clearTarget() {
        setProperty(KEY_RECOVERABLE, false.toString())
        listOf(
            KEY_TARGET_GENERATION,
            KEY_PORT,
            KEY_PATH,
            KEY_RUNTIME_PATH,
            KEY_SNAPSHOT_GENERATION,
            KEY_OWNER,
            KEY_RUN_MODE,
            KEY_SESSION_ID,
            KEY_ENTRY_FILE,
            KEY_ACTIVE_STATUS,
            KEY_ACTIVE_GENERATION,
            KEY_ACTIVE_SNAPSHOT_GENERATION,
            KEY_ACTIVE_UPDATED_AT,
        ).forEach { remove(it) }
    }

    private fun Properties.toSnapshot(): NodeTargetSnapshot {
        val highestGeneration = highestGeneration()
        val targetGeneration = targetGeneration()
        val target = if (getProperty(KEY_RECOVERABLE) == true.toString()) {
            val port = getProperty(KEY_PORT)?.toIntOrNull()
            val path = getProperty(KEY_PATH).orEmpty()
            if (targetGeneration > 0L && port != null && path.isNotBlank()) {
                NodeProcessTarget(
                    generation = targetGeneration,
                    identity = NodePreviewIdentity(
                        path,
                        port,
                        getProperty(KEY_RUNTIME_PATH).orEmpty().ifBlank { path },
                        getProperty(KEY_SNAPSHOT_GENERATION)?.toLongOrNull() ?: 0L,
                    ),
                    owner = getProperty(KEY_OWNER).orEmpty(),
                    runMode = getProperty(KEY_RUN_MODE).orEmpty().ifBlank { NodeProcess.MODE_SERVER },
                    sessionId = getProperty(KEY_SESSION_ID).orEmpty().ifBlank { "legacy" },
                    entryFile = getProperty(KEY_ENTRY_FILE).orEmpty().ifBlank { "server.js" },
                )
            } else {
                null
            }
        } else {
            null
        }
        val activity = target?.let {
            val status = getProperty(KEY_ACTIVE_STATUS)?.let { value ->
                runCatching { NodeTargetActivity.valueOf(value) }.getOrNull()
            }
            val generation = activeGeneration()
            val activeSnapshotGeneration = getProperty(KEY_ACTIVE_SNAPSHOT_GENERATION)?.toLongOrNull()
            val updatedAt = getProperty(KEY_ACTIVE_UPDATED_AT)?.toLongOrNull()
            if (status != null && generation > 0L && activeSnapshotGeneration != null && updatedAt != null) {
                NodeTargetActiveState(status, generation, activeSnapshotGeneration, updatedAt)
            } else {
                null
            }
        }
        return NodeTargetSnapshot(highestGeneration, target, activity)
    }

    companion object {
        private const val STATE_FILE = "node_target.properties"
        private const val LOCK_FILE = "node_target.lock"
        private const val KEY_GENERATION = "generation"
        private const val KEY_TARGET_GENERATION = "targetGeneration"
        private const val KEY_RECOVERABLE = "recoverable"
        private const val KEY_PORT = "port"
        private const val KEY_PATH = "path"
        private const val KEY_RUNTIME_PATH = "runtimePath"
        private const val KEY_SNAPSHOT_GENERATION = "snapshotGeneration"
        private const val KEY_OWNER = "owner"
        private const val KEY_RUN_MODE = "runMode"
        private const val KEY_SESSION_ID = "sessionId"
        private const val KEY_ENTRY_FILE = "entryFile"
        private const val KEY_ACTIVE_STATUS = "activeStatus"
        private const val KEY_ACTIVE_GENERATION = "activeGeneration"
        private const val KEY_ACTIVE_SNAPSHOT_GENERATION = "activeSnapshotGeneration"
        private const val KEY_ACTIVE_UPDATED_AT = "activeUpdatedAt"
        const val DEFAULT_ACTIVE_LEASE_MILLIS = 30_000L
        private val processLock = Any()
    }
}

internal fun NodeProcessTarget.toPreviewTarget() = NodePreviewTarget(identity, generation)
