package com.zfsn.visiodroidstudio.ui.editor.php

import com.zfsn.visiodroidstudio.ui.editor.database.PhpIdentity
import com.zfsn.visiodroidstudio.ui.editor.database.PhpOwner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhpProcessTargetStateTest {
    @Test
    fun lateOldGenerationCannotPublishOrClearNewTarget() {
        val state = PhpProcessTargetState()
        val oldTarget = PhpProcessTarget(1L, PhpIdentity("/project/a", 5510), PhpOwner("preview-a"))
        val newTarget = PhpProcessTarget(2L, PhpIdentity("/project/b", 5510), PhpOwner("preview-b"))

        assertTrue(state.accept(oldTarget))
        assertTrue(state.accept(newTarget))
        assertFalse(state.publish(oldTarget))
        assertFalse(state.finish(oldTarget))
        assertTrue(state.publish(newTarget))
        assertTrue(state.isCurrent(newTarget))
        assertTrue(state.current() == newTarget)
        assertTrue(state.finish(newTarget))
        assertNull(state.current())
    }

    @Test
    fun failedSuccessorCanRestorePredecessorWhileGenerationIsUnchanged() {
        val state = PhpProcessTargetState()
        val oldTarget = PhpProcessTarget(1L, PhpIdentity("/project/a", 5510), PhpOwner("preview-a"))
        val newTarget = PhpProcessTarget(2L, PhpIdentity("/project/b", 5510), PhpOwner("preview-b"))

        assertTrue(state.accept(oldTarget))
        assertTrue(state.accept(newTarget))
        assertTrue(state.fail(newTarget))
        assertTrue(state.restore(oldTarget, successorGeneration = newTarget.generation))
        assertTrue(state.current() == oldTarget)
    }

    @Test
    fun retiredPredecessorCanRestoreAfterItsExplicitSuccessorFails() {
        val state = PhpProcessTargetState()
        val predecessor = PhpProcessTarget(1L, PhpIdentity("/project/a", 5510), PhpOwner("preview-a"))
        val successor = PhpProcessTarget(2L, PhpIdentity("/project/b", 5510), PhpOwner("preview-b"))

        assertTrue(state.accept(predecessor))
        assertTrue(state.retire(predecessor))
        assertTrue(state.accept(successor))
        assertTrue(state.fail(successor))
        assertTrue(state.restore(predecessor, successorGeneration = successor.generation))
    }

    @Test
    fun normallyFinishedSuccessorRejectsLatePredecessorRestore() {
        val state = PhpProcessTargetState()
        val oldTarget = PhpProcessTarget(1L, PhpIdentity("/project/a", 5510), PhpOwner("preview-a"))
        val newTarget = PhpProcessTarget(2L, PhpIdentity("/project/b", 5510), PhpOwner("preview-b"))

        assertTrue(state.accept(oldTarget))
        assertTrue(state.accept(newTarget))
        assertTrue(state.finish(newTarget))
        assertFalse(state.restore(oldTarget, successorGeneration = newTarget.generation))
        assertNull(state.current())
    }

    @Test
    fun newerGenerationRejectsRestoreForEarlierFailedSuccessor() {
        val state = PhpProcessTargetState()
        val oldTarget = PhpProcessTarget(1L, PhpIdentity("/project/a", 5510), PhpOwner("preview-a"))
        val failedTarget = PhpProcessTarget(2L, PhpIdentity("/project/b", 5510), PhpOwner("preview-b"))
        val newestTarget = PhpProcessTarget(3L, PhpIdentity("/project/c", 5510), PhpOwner("preview-c"))

        assertTrue(state.accept(oldTarget))
        assertTrue(state.accept(failedTarget))
        assertTrue(state.fail(failedTarget))
        assertTrue(state.accept(newestTarget))
        assertFalse(state.restore(oldTarget, successorGeneration = failedTarget.generation))
        assertTrue(state.current() == newestTarget)
    }

    @Test
    fun failedSuccessorRejectsRestoreOfUnrelatedTarget() {
        val state = PhpProcessTargetState()
        val predecessor = PhpProcessTarget(1L, PhpIdentity("/project/a", 5510), PhpOwner("preview-a"))
        val successor = PhpProcessTarget(2L, PhpIdentity("/project/b", 5510), PhpOwner("preview-b"))
        val unrelated = PhpProcessTarget(1L, PhpIdentity("/project/c", 5510), PhpOwner("preview-c"))

        assertTrue(state.accept(predecessor))
        assertTrue(state.accept(successor))
        assertTrue(state.fail(successor))
        assertFalse(state.restore(unrelated, successorGeneration = successor.generation))
    }

    @Test
    fun healthyReuseCanRebindOwnerWithoutAdvancingSameGeneration() {
        val state = PhpProcessTargetState()
        val first = PhpProcessTarget(1L, PhpIdentity("/project/a", 5510), PhpOwner("preview-a"))
        val secondOwner = first.copy(owner = PhpOwner("preview-b"))

        assertTrue(state.accept(first))
        assertTrue(state.reuse(secondOwner))
        assertTrue(state.current()?.generation == first.generation)
        assertTrue(state.current()?.identity == first.identity)
    }

    @Test
    fun reusedProcessExitFailsCurrentGenerationForSameIdentity() {
        val state = PhpProcessTargetState()
        val original = PhpProcessTarget(1L, PhpIdentity("/project/a", 5510), PhpOwner("preview-a"))
        val reused = PhpProcessTarget(2L, original.identity, PhpOwner("preview-b"))

        assertTrue(state.accept(original))
        assertTrue(state.reuse(reused))
        assertTrue(state.processFailed(original))
        assertNull(state.current())
        assertTrue(state.restore(original, successorGeneration = reused.generation))
    }

    @Test
    fun replacedProcessExitCannotFailDifferentIdentity() {
        val state = PhpProcessTargetState()
        val original = PhpProcessTarget(1L, PhpIdentity("/project/a", 5510), PhpOwner("preview-a"))
        val replacement = PhpProcessTarget(2L, PhpIdentity("/project/b", 5510), PhpOwner("preview-b"))

        assertTrue(state.accept(original))
        assertTrue(state.accept(replacement))
        assertFalse(state.processFailed(original))
        assertTrue(state.current() == replacement)
    }

    @Test
    fun destroyInvalidationRejectsCurrentAndStillAcceptsNextGeneration() {
        val state = PhpProcessTargetState()
        val current = PhpProcessTarget(1L, PhpIdentity("/project/a", 5510), PhpOwner("preview-a"))
        val successor = PhpProcessTarget(2L, PhpIdentity("/project/b", 5510), PhpOwner("preview-b"))

        assertTrue(state.accept(current))
        state.invalidate()

        assertFalse(state.isCurrent(current))
        assertTrue(state.accept(successor))
    }

    @Test
    fun destroyAfterRetirePreservesPredecessorBindingForSuccessor() {
        val state = PhpProcessTargetState()
        val predecessor = PhpProcessTarget(1L, PhpIdentity("/project/a", 5510), PhpOwner("preview-a"))
        val successor = PhpProcessTarget(2L, PhpIdentity("/project/b", 5510), PhpOwner("preview-b"))

        assertTrue(state.accept(predecessor))
        assertTrue(state.retire(predecessor))
        state.invalidate()
        assertTrue(state.accept(successor))
        assertTrue(state.fail(successor))
        state.invalidate()
        assertTrue(state.restore(predecessor, successorGeneration = successor.generation))
    }

}
