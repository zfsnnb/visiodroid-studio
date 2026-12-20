package com.zfsn.visiodroidstudio.ui.editor.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExitStopPolicyTest {
    @Test
    fun firstFailureAndSecondSuccessAllowsFinish() {
        val results = ArrayDeque(listOf(stopResult(stopped = false, detail = "首次失败"), stopResult(stopped = true)))
        val delays = mutableListOf<Long>()

        val outcome = ExitStopPolicy.run(
            stop = { results.removeFirst() },
            pause = delays::add,
        )

        assertTrue(outcome.shouldFinish)
        assertEquals(2, outcome.attempts)
        assertEquals(listOf(ExitStopPolicy.RETRY_DELAY_MS), delays)
    }

    @Test
    fun persistentFailureKeepsApplicationOpenWithLastDetail() {
        var attempts = 0

        val outcome = ExitStopPolicy.run(
            stop = {
                attempts += 1
                stopResult(stopped = false, detail = "关闭失败-$attempts")
            },
            pause = {},
        )

        assertFalse(outcome.shouldFinish)
        assertEquals(ExitStopPolicy.MAX_ATTEMPTS, outcome.attempts)
        assertEquals("关闭失败-2", outcome.detail)
    }

    private fun stopResult(stopped: Boolean, detail: String = "已停止") = ExitStopPolicy.StopResult(stopped, detail)
}
