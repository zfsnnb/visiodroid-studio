package com.zfsn.visiodroidstudio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsentGateStateTest {
    @Test
    fun policyWithoutScrollableDistanceCountsAsReachedBottom() {
        assertFalse(hasReachedPolicyBottom(scrollValue = 0, maxScrollValue = 0, layoutReady = false))
        assertTrue(hasReachedPolicyBottom(scrollValue = 0, maxScrollValue = 0, layoutReady = true))
        assertFalse(hasReachedPolicyBottom(scrollValue = 3, maxScrollValue = 10, layoutReady = true))
        assertTrue(hasReachedPolicyBottom(scrollValue = 10, maxScrollValue = 10, layoutReady = true))
    }

    @Test
    fun firstLaunchAndVersionUpgradeRequireConsent() {
        assertTrue(ConsentGateState.requiresConsent(acceptedVersion = 0, currentVersion = 2))
        assertTrue(ConsentGateState.requiresConsent(acceptedVersion = 1, currentVersion = 2))
        assertFalse(ConsentGateState.requiresConsent(acceptedVersion = 2, currentVersion = 2))
    }

    @Test
    fun agreementRequiresEightForegroundSecondsAndBottomReached() {
        var state = ConsentGateState()
        state = state.onForegroundElapsed(5_000)
        state = state.onScrollChanged(reachedBottom = true)
        assertFalse(state.canAgree)

        state = state.onForegroundElapsed(3_000)
        assertTrue(state.canAgree)
    }

    @Test
    fun backgroundTimeDoesNotAdvanceReadingAndPersistenceFailureStaysBlocked() {
        val reading = ConsentGateState()
            .onForegroundElapsed(8_000)
            .onScrollChanged(reachedBottom = true)
        val paused = reading.onForegroundChanged(isForeground = false)
            .onForegroundElapsed(20_000)
        assertEquals(8_000L, paused.foregroundReadMillis)

        val failed = paused.onPersistResult(success = false)
        assertFalse(failed.consentGranted)
        assertEquals("协议同意状态保存失败，请重试", failed.errorMessage)
    }

    @Test
    fun successfulPersistenceIsTheOnlyTransitionThatGrantsConsent() {
        val ready = ConsentGateState(foregroundReadMillis = 8_000, reachedBottom = true)
        assertFalse(ready.onPersistStarted().consentGranted)
        assertTrue(ready.onPersistResult(success = true).consentGranted)
    }
}
