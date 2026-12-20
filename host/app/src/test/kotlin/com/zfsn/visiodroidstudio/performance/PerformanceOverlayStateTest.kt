package com.zfsn.visiodroidstudio.performance

import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceOverlayStateTest {
    private val appRoot = File(System.getProperty("user.dir")).let { root ->
        if (File(root, "src/main/kotlin").isDirectory) root else File(root, "app")
    }

    @Test
    fun chartTransitionStateSupportsInterruptibleCollapseAndExpansion() {
        assertEquals(
            PerformanceOverlayTransitionState.Collapsing,
            PerformanceOverlayTransitionState.Expanded.requestCollapse()
        )
        assertEquals(
            PerformanceOverlayTransitionState.Expanding,
            PerformanceOverlayTransitionState.Collapsing.requestExpand()
        )
        assertEquals(
            PerformanceOverlayTransitionState.Collapsing,
            PerformanceOverlayTransitionState.Expanding.requestCollapse()
        )
        assertEquals(
            PerformanceOverlayTransitionState.Expanding,
            PerformanceOverlayTransitionState.Minimized.requestExpand()
        )
    }

    @Test
    fun chartTransitionCompletionOnlyAdvancesMatchingAnimation() {
        assertEquals(
            PerformanceOverlayTransitionState.Minimized,
            PerformanceOverlayTransitionState.Collapsing.completeAnimation()
        )
        assertEquals(
            PerformanceOverlayTransitionState.Expanded,
            PerformanceOverlayTransitionState.Expanding.completeAnimation()
        )
        assertEquals(
            PerformanceOverlayTransitionState.Expanded,
            PerformanceOverlayTransitionState.Expanded.completeAnimation()
        )
    }

    @Test
    fun chartOverlayUsesCenteredCollapseIconAndBoundedContentAnimation() {
        val source = File(
            appRoot,
            "src/main/kotlin/com/zfsn/visiodroidstudio/performance/PerformanceOverlayWindowManager.kt"
        ).readText()

        assertTrue(source.contains("Icons.Default.CloseFullscreen"))
        assertTrue(source.contains("Modifier.size(48.dp)"))
        assertTrue(source.contains("CONTENT_TRANSITION_DURATION_MS = 220"))
        assertTrue(source.contains("graphicsLayer"))
        assertFalse(source.contains("Icons.Default.Minimize"))
    }

    @Test
    fun cancelledDispatchTokenRejectsLateTaskBeforeSideEffects() {
        val token = MainDispatchCancellationToken()
        var invoked = false

        token.cancel()
        val result = token.runIfActive {
            invoked = true
            1
        }

        assertTrue(result.isFailure)
        assertFalse(invoked)
    }

    @Test
    fun dispatchTokenExposesCancellationThatWinsDuringSideEffect() {
        val token = MainDispatchCancellationToken()

        val result = token.runIfActive {
            token.cancel()
            token.ensureActive()
        }

        assertTrue(result.isFailure)
    }

    @Test
    fun windowOwnershipReleasesFailedReplacementAndTracksOtherWindow() {
        val ownership = PerformanceWindowOwnershipState()

        assertTrue(ownership.opened(PerformanceWindowMode.CAPSULE))
        assertFalse(ownership.opened(PerformanceWindowMode.CHART))
        assertFalse(ownership.closed(PerformanceWindowMode.CAPSULE))
        assertTrue(ownership.isChartOpen)
        assertTrue(ownership.closed(PerformanceWindowMode.CHART))
        assertFalse(ownership.hasLease)
    }

    @Test
    fun mainDispatchFailsWhenPostingIsRejected() {
        val result = awaitMainDispatch(
            post = { false },
            await = { _, _ -> true },
            block = { 1 }
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("提交"))
    }

    @Test
    fun mainDispatchFailsAfterBoundedTimeout() {
        var cancelled = false
        val token = MainDispatchCancellationToken()
        val result = awaitMainDispatch(
            post = { true },
            await = { timeout, unit ->
                assertEquals(5_000L, timeout)
                assertEquals(TimeUnit.MILLISECONDS, unit)
                false
            },
            token = token,
            cancel = { cancelled = true },
            block = { 1 }
        )

        assertTrue(result.isFailure)
        assertTrue(token.isCancelled)
        assertTrue(cancelled)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("超时"))
    }

    @Test
    fun mainDispatchRestoresInterruptAndReturnsFailure() {
        Thread.interrupted()
        var cancelled = false
        val token = MainDispatchCancellationToken()
        val result = awaitMainDispatch(
            post = { true },
            await = { _, _ -> throw InterruptedException("test") },
            token = token,
            cancel = { cancelled = true },
            block = { 1 }
        )

        assertTrue(result.isFailure)
        assertTrue(token.isCancelled)
        assertTrue(cancelled)
        assertTrue(Thread.interrupted())
    }

    @Test
    fun chartSeriesPreserveTimestampWhenFrameTimeIsMissing() {
        val series = buildPerformanceChartSeries(
            listOf(
                PerformanceSample(1_000L, 60f, 16f),
                PerformanceSample(2_000L, 58f, null),
                PerformanceSample(3_000L, 55f, 18f)
            )
        )

        assertEquals(listOf(0.0, 1.0, 2.0), series.fpsX)
        assertEquals(listOf(60f, 58f, 55f), series.fpsY)
        assertEquals(listOf(0.0, 2.0), series.frameTimeX)
        assertEquals(listOf(16f, 18f), series.frameTimeY)
    }

    @Test
    fun measuredWindowWidthConstrainsWrapContentPosition() {
        assertEquals(180, constrainOverlayPosition(position = 260, screenSize = 300, measuredWindowSize = 120))
        assertEquals(0, constrainOverlayPosition(position = -20, screenSize = 300, measuredWindowSize = 120))
    }

    @Test
    fun keepAliveOwnershipStartsFirstLeaseAndStopsLastLease() {
        val ownership = PerformanceKeepAliveOwnership()

        assertTrue(ownership.acquire())
        assertFalse(ownership.acquire())
        assertFalse(ownership.canStopForGlobalDisable())
        assertFalse(ownership.release(globalEnabled = false))
        assertTrue(ownership.release(globalEnabled = false))
        assertTrue(ownership.canStopForGlobalDisable())
        assertFalse(ownership.release(globalEnabled = false))
    }

    @Test
    fun globalKeepAlivePreventsStopAfterLastPerformanceLease() {
        val ownership = PerformanceKeepAliveOwnership()
        ownership.acquire()

        assertFalse(ownership.release(globalEnabled = true))
    }

    @Test
    fun sampleRepositoryBoundsConcurrentCompositeAdds() {
        val repository = PerformanceSampleRepository(maxSamples = 20)
        val executor = Executors.newFixedThreadPool(4)
        val ready = CountDownLatch(4)
        repeat(4) { worker ->
            executor.execute {
                repeat(100) { index -> repository.add(PerformanceSample((worker * 100 + index).toLong(), 60f, 16f)) }
                ready.countDown()
            }
        }

        ready.await()
        executor.shutdown()
        assertEquals(20, repository.snapshot().size)
    }
}
