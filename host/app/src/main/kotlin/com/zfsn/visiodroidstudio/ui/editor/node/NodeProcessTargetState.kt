package com.zfsn.visiodroidstudio.ui.editor.node

internal data class NodeProcessTarget(
    val generation: Long,
    val identity: NodePreviewIdentity,
    val owner: String,
    val runMode: String,
    val sessionId: String,
    val entryFile: String,
)

internal class NodeProcessTargetState(
    initialHighestGeneration: Long = 0L,
    private var recoverableTarget: NodeProcessTarget? = null,
) {
    private var highestGeneration = initialHighestGeneration
    private var current: NodeProcessTarget? = null

    @Synchronized
    fun accept(target: NodeProcessTarget): Boolean {
        if (target == current) return false
        if (target == recoverableTarget && current == null && target.generation == highestGeneration) {
            recoverableTarget = null
            current = target
            return true
        }
        if (target.generation <= highestGeneration) return false
        highestGeneration = target.generation
        recoverableTarget = null
        current = target
        return true
    }

    @Synchronized
    fun recover(): NodeProcessTarget? {
        if (current != null) return null
        val target = recoverableTarget ?: return null
        if (target.generation != highestGeneration) return null
        recoverableTarget = null
        current = target
        return target
    }

    @Synchronized
    fun retire(target: NodeProcessTarget): Boolean {
        val active = current ?: recoverableTarget ?: return false
        if (active.generation != target.generation || active.identity != target.identity) return false
        current = null
        recoverableTarget = null
        return true
    }

    @Synchronized
    fun publish(target: NodeProcessTarget): Boolean = current == target

    @Synchronized
    fun finish(target: NodeProcessTarget): Boolean {
        if (current != target) return false
        current = null
        recoverableTarget = null
        return true
    }

    @Synchronized
    fun current(): NodeProcessTarget? = current

    @Synchronized
    fun isIdle(): Boolean = current == null && recoverableTarget == null

    @Synchronized
    fun invalidate() {
        current = null
        recoverableTarget = null
    }
}
