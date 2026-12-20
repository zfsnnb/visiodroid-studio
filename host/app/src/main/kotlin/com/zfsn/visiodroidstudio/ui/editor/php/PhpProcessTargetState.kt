package com.zfsn.visiodroidstudio.ui.editor.php

import com.zfsn.visiodroidstudio.ui.editor.database.PhpIdentity
import com.zfsn.visiodroidstudio.ui.editor.database.PhpOwner

internal data class PhpProcessTarget(
    val generation: Long,
    val identity: PhpIdentity,
    val owner: PhpOwner,
)

internal class PhpProcessTargetState {
    private var highestGeneration = 0L
    private var current: PhpProcessTarget? = null
    private var failedSuccessorGeneration: Long? = null
    private var restorationCandidate: Pair<Long, PhpProcessTarget>? = null
    private var retiredPredecessor: PhpProcessTarget? = null

    @Synchronized
    fun accept(target: PhpProcessTarget): Boolean {
        if (target.generation <= highestGeneration) return false
        restorationCandidate = (current ?: retiredPredecessor)?.let { target.generation to it }
        retiredPredecessor = null
        highestGeneration = target.generation
        current = target
        failedSuccessorGeneration = null
        return true
    }

    @Synchronized
    fun reuse(target: PhpProcessTarget): Boolean {
        val active = current ?: return accept(target)
        if (active.identity != target.identity) return false
        if (active.generation == target.generation) return true
        return accept(target)
    }

    @Synchronized
    fun publish(target: PhpProcessTarget): Boolean = current == target

    @Synchronized
    fun finish(target: PhpProcessTarget): Boolean {
        if (current != target) return false
        current = null
        failedSuccessorGeneration = null
        restorationCandidate = null
        retiredPredecessor = null
        return true
    }

    @Synchronized
    fun retire(target: PhpProcessTarget): Boolean {
        val active = current ?: return false
        if (active.generation != target.generation || active.identity != target.identity) return false
        current = null
        retiredPredecessor = active
        failedSuccessorGeneration = null
        restorationCandidate = null
        return true
    }

    @Synchronized
    fun fail(target: PhpProcessTarget): Boolean {
        if (current != target) return false
        current = null
        failedSuccessorGeneration = target.generation
        retiredPredecessor = null
        return true
    }

    @Synchronized
    fun processFailed(processTarget: PhpProcessTarget): Boolean {
        val active = current ?: return false
        if (active.identity != processTarget.identity) return false
        current = null
        failedSuccessorGeneration = active.generation
        retiredPredecessor = null
        return true
    }

    @Synchronized
    fun isCurrent(target: PhpProcessTarget): Boolean = current == target

    @Synchronized
    fun current(): PhpProcessTarget? = current

    @Synchronized
    fun restore(target: PhpProcessTarget, successorGeneration: Long): Boolean {
        if (current != null) return false
        if (highestGeneration != successorGeneration) return false
        if (failedSuccessorGeneration != successorGeneration) return false
        if (restorationCandidate != (successorGeneration to target)) return false
        current = target
        failedSuccessorGeneration = null
        restorationCandidate = null
        retiredPredecessor = null
        return true
    }

    @Synchronized
    fun invalidate() {
        val hadCurrent = current != null
        current = null
        if (hadCurrent) {
            failedSuccessorGeneration = null
            restorationCandidate = null
            retiredPredecessor = null
        }
    }
}
