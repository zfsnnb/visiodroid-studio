package com.zfsn.visiodroidstudio.ui.editor

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EditorSnapshotCoordinatorTest {
    @Test
    fun onlyNewestSnapshotForPathIsPublishedAfterDebounce() = runTest {
        val published = mutableListOf<String>()
        var snapshotCount = 0
        val coordinator = EditorSnapshotCoordinator(this)

        coordinator.submit(
            path = "/project/index.html",
            snapshot = {
                snapshotCount++
                "old"
            },
            publish = { text: String -> published.add(text) }
        )
        runCurrent()
        advanceTimeBy(100)
        coordinator.submit(
            path = "/project/index.html",
            snapshot = {
                snapshotCount++
                "new"
            },
            publish = { text: String -> published.add(text) }
        )

        runCurrent()
        advanceTimeBy(199)
        runCurrent()
        assertTrue(published.isEmpty())
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf("new"), published)
        assertEquals(1, snapshotCount)
    }

    @Test
    fun cancelDiscardsPendingSnapshot() = runTest {
        val published = mutableListOf<String>()
        val coordinator = EditorSnapshotCoordinator(this)

        coordinator.submit("/project/index.html", { "pending" }, { text: String -> published.add(text) })
        coordinator.cancel("/project/index.html")
        advanceUntilIdle()

        assertTrue(published.isEmpty())
    }

    @Test
    fun cancelAllDiscardsEveryPendingSnapshot() = runTest {
        val published = mutableListOf<String>()
        val coordinator = EditorSnapshotCoordinator(this)

        coordinator.submit("/project/index.html", { "html" }, { published.add(it) })
        coordinator.submit("/project/app.js", { "js" }, { published.add(it) })
        coordinator.cancelAll()
        advanceUntilIdle()

        assertTrue(published.isEmpty())
    }

    @Test
    fun cancellationDuringSnapshotPreventsStalePublish() = runTest {
        val published = mutableListOf<String>()
        lateinit var coordinator: EditorSnapshotCoordinator
        coordinator = EditorSnapshotCoordinator(this)

        coordinator.submit(
            "/project/index.html",
            snapshot = {
                coordinator.cancel("/project/index.html")
                "old"
            },
            publish = { published.add(it) }
        )
        runCurrent()
        advanceTimeBy(200)
        runCurrent()

        assertTrue(published.isEmpty())
    }

    @Test
    fun snapshotExceptionCleansPendingEntryForNextSubmission() = runTest {
        val failures = mutableListOf<Throwable>()
        val testScope = CoroutineScope(
            StandardTestDispatcher(testScheduler) + SupervisorJob() +
                CoroutineExceptionHandler { _, throwable -> failures.add(throwable) }
        )
        val published = mutableListOf<String>()
        val coordinator = EditorSnapshotCoordinator(testScope)

        coordinator.submit("/project/index.html", { error("snapshot failed") }, { published.add(it) })
        testScheduler.runCurrent()
        testScheduler.advanceTimeBy(200)
        testScheduler.runCurrent()
        coordinator.submit("/project/index.html", { "recovered" }, { published.add(it) })
        testScheduler.runCurrent()
        testScheduler.advanceTimeBy(200)
        testScheduler.runCurrent()

        assertEquals(1, failures.size)
        assertEquals(listOf("recovered"), published)
        testScope.cancel()
    }

    @Test
    fun publishExceptionCleansPendingEntryForNextSubmission() = runTest {
        val failures = mutableListOf<Throwable>()
        val testScope = CoroutineScope(
            StandardTestDispatcher(testScheduler) + SupervisorJob() +
                CoroutineExceptionHandler { _, throwable -> failures.add(throwable) }
        )
        val published = mutableListOf<String>()
        val coordinator = EditorSnapshotCoordinator(testScope)

        coordinator.submit("/project/index.html", { "first" }, { error("publish failed") })
        testScheduler.runCurrent()
        testScheduler.advanceTimeBy(200)
        testScheduler.runCurrent()
        coordinator.submit("/project/index.html", { "recovered" }, { published.add(it) })
        testScheduler.runCurrent()
        testScheduler.advanceTimeBy(200)
        testScheduler.runCurrent()

        assertEquals(1, failures.size)
        assertEquals(listOf("recovered"), published)
        testScope.cancel()
    }

    @Test
    fun flushPublishesLatestPendingSnapshotImmediatelyAndOnlyOnce() = runTest {
        var currentText = "old"
        val published = mutableListOf<String>()
        val coordinator = EditorSnapshotCoordinator(this)
        coordinator.submit("/project/index.html", { currentText }, { published.add(it) })
        currentText = "latest"

        coordinator.flush("/project/index.html")
        advanceUntilIdle()

        assertEquals(listOf("latest"), published)
    }

    @Test
    fun flushAllPublishesEveryLatestPendingSnapshot() = runTest {
        val published = mutableListOf<String>()
        val coordinator = EditorSnapshotCoordinator(this)
        coordinator.submit("/project/index.html", { "html" }, { published.add(it) })
        coordinator.submit("/project/app.js", { "js" }, { published.add(it) })

        coordinator.flushAll()
        advanceUntilIdle()

        assertEquals(listOf("html", "js"), published)
    }

    @Test
    fun flushAllIsolatesSnapshotAndPublishFailures() = runTest {
        val published = mutableListOf<String>()
        val coordinator = EditorSnapshotCoordinator(this)
        coordinator.submit("/project/bad-snapshot", { error("snapshot failed") }, { published.add(it) })
        coordinator.submit("/project/bad-publish", { "bad" }, { error("publish failed") })
        coordinator.submit("/project/good", { "good" }, { published.add(it) })

        coordinator.flushAll()
        advanceUntilIdle()

        assertEquals(listOf("good"), published)
    }
}
