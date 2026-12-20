package com.zfsn.visiodroidstudio.ui.editor.php

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PHPStartGenerationStateTest {
    @Test
    fun staleFinishDoesNotClearNewRequestedOrStartingGeneration() {
        val state = PHPStartGenerationState<String>()
        val oldGeneration = state.request("old", runningIdentity = null, runningAlive = false)!!
        assertTrue(state.begin(oldGeneration, "old"))
        val newGeneration = state.request("new", runningIdentity = null, runningAlive = false)!!
        assertTrue(state.begin(newGeneration, "new"))

        state.finish(oldGeneration, "old")

        assertEquals(newGeneration, state.requestedGeneration)
        assertEquals(newGeneration, state.startingGeneration)
        assertEquals("new", state.requestedIdentity)
    }

    @Test
    fun sameIdentityRequestBeforeServiceBeginReusesRequestedGeneration() {
        val state = PHPStartGenerationState<String>()
        val generation = state.request("same", runningIdentity = null, runningAlive = false)!!

        val duplicate = state.request("same", runningIdentity = null, runningAlive = false)

        assertNull(duplicate)
        assertEquals(generation, state.requestedGeneration)
        assertNull(state.startingGeneration)
    }
}
