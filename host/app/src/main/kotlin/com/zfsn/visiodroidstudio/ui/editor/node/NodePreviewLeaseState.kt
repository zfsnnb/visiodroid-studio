package com.zfsn.visiodroidstudio.ui.editor.node

import java.util.concurrent.atomic.AtomicLong

data class NodePreviewIdentity(
    val canonicalProjectPath: String,
    val port: Int,
    val runtimeProjectPath: String = canonicalProjectPath,
    val snapshotGeneration: Long = 0L,
)

data class NodePreviewTarget(val identity: NodePreviewIdentity, val generation: Long)

data class NodePreviewLease internal constructor(
    val target: NodePreviewTarget,
    val owner: String,
    internal val token: Long
)

data class NodePreviewLeaseResult(val released: Boolean, val shouldStop: Boolean)

class NodePreviewLeaseState(
    private val generationAllocator: () -> Long = ::nextGeneration,
) {
    private data class Entry(
        val target: NodePreviewTarget,
        val leases: MutableMap<Long, NodePreviewLease>
    )

    private val lock = Any()
    private var nextToken = 0L
    private var active: Entry? = null

    fun acquire(
        identity: NodePreviewIdentity,
        owner: String,
        adoptedTarget: NodePreviewTarget? = null,
    ): NodePreviewLease = synchronized(lock) {
        val current = active
        val entry = if (current?.target?.identity == identity) {
            current
        } else {
            val target = adoptedTarget?.takeIf { it.identity == identity }
                ?: NodePreviewTarget(identity, generationAllocator())
            Entry(target, linkedMapOf()).also { active = it }
        }
        entry.leases.values.firstOrNull { it.owner == owner }?.let { return it }
        NodePreviewLease(entry.target, owner, ++nextToken).also { entry.leases[it.token] = it }
    }

    fun publish(lease: NodePreviewLease, shouldContinue: () -> Boolean): Boolean = synchronized(lock) {
        val current = active ?: return false
        current.target == lease.target && current.leases[lease.token] == lease && shouldContinue()
    }

    fun release(lease: NodePreviewLease): NodePreviewLeaseResult = synchronized(lock) {
        val current = active
        val activeLease = current?.leases?.get(lease.token)
        if (activeLease != lease) {
            return NodePreviewLeaseResult(released = false, shouldStop = false)
        }
        current.leases.remove(lease.token)
        val shouldStop = current.leases.isEmpty()
        if (shouldStop) active = null
        NodePreviewLeaseResult(released = true, shouldStop = shouldStop)
    }

    fun cancel(lease: NodePreviewLease): NodePreviewLeaseResult = release(lease)

    fun renew(lease: NodePreviewLease, generation: Long = generationAllocator()): NodePreviewLease? = synchronized(lock) {
        val current = active ?: return null
        if (current.target != lease.target || current.leases[lease.token] != lease) return null
        val successorTarget = NodePreviewTarget(current.target.identity, generation)
        val successorLeases = current.leases.mapValuesTo(linkedMapOf()) { (token, currentLease) ->
            NodePreviewLease(successorTarget, currentLease.owner, token)
        }
        active = Entry(successorTarget, successorLeases)
        successorLeases.getValue(lease.token)
    }

    fun adoptSuccessor(lease: NodePreviewLease): NodePreviewLease? = synchronized(lock) {
        val current = active ?: return null
        val successor = current.leases[lease.token] ?: return null
        successor.takeIf { it.owner == lease.owner && it.target.identity == lease.target.identity }
    }

    fun activeTarget(): NodePreviewTarget? = synchronized(lock) { active?.target }

    companion object {
        private val generations = AtomicLong(System.currentTimeMillis())

        internal fun nextGeneration(): Long = generations.incrementAndGet()

        internal fun localHighWatermark(): Long = generations.get()

        internal fun observeGeneration(generation: Long) {
            generations.accumulateAndGet(generation, ::maxOf)
        }
    }
}
