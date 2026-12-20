package com.zfsn.visiodroidstudio.ui.editor.database

internal object ExitStopPolicy {
    const val MAX_ATTEMPTS = 2
    const val RETRY_DELAY_MS = 150L

    data class StopResult(val stopped: Boolean, val detail: String)

    data class Outcome(
        val shouldFinish: Boolean,
        val attempts: Int,
        val detail: String,
    )

    fun run(
        stop: () -> StopResult,
        pause: (Long) -> Unit = Thread::sleep,
    ): Outcome {
        var lastResult = StopResult(stopped = false, detail = "数据库服务停止结果未知")
        repeat(MAX_ATTEMPTS) { attempt ->
            lastResult = stop()
            if (lastResult.stopped) {
                return Outcome(shouldFinish = true, attempts = attempt + 1, detail = lastResult.detail)
            }
            if (attempt + 1 < MAX_ATTEMPTS) pause(RETRY_DELAY_MS)
        }
        return Outcome(shouldFinish = false, attempts = MAX_ATTEMPTS, detail = lastResult.detail)
    }
}
