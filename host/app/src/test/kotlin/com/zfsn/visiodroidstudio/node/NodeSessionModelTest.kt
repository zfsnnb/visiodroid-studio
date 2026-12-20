package com.zfsn.visiodroidstudio.node

import com.zfsn.visiodroidstudio.ui.editor.node.NodeEventType
import com.zfsn.visiodroidstudio.ui.editor.node.NodeSessionController
import com.zfsn.visiodroidstudio.ui.editor.node.NodeOutputPresentationState
import com.zfsn.visiodroidstudio.ui.editor.node.NodeSessionStatus
import com.zfsn.visiodroidstudio.ui.editor.node.decodeCompleteUtf8
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeSessionModelTest {
    @Test
    fun sequencesStayMonotonicAndBufferKeepsNewestEvents() {
        val controller = NodeSessionController(capacity = 3)
        val session = controller.start()

        controller.started(session)
        controller.stdout(session, "一\n二\n")
        controller.stderr(session, "partial")
        controller.exited(session, 7)

        assertEquals(3, controller.snapshot.events.size)
        assertEquals(listOf(NodeEventType.STDOUT, NodeEventType.STDERR, NodeEventType.EXIT), controller.snapshot.events.map { it.type })
        assertEquals(controller.snapshot.events.map { it.sequence }.sorted(), controller.snapshot.events.map { it.sequence })
        assertEquals(7, controller.snapshot.events.last().exitCode)
        assertEquals(NodeSessionStatus.EXITED, controller.snapshot.status)
    }

    @Test
    fun staleSessionEventsAreIgnoredAfterRestart() {
        val controller = NodeSessionController()
        val oldSession = controller.start()
        val newSession = controller.restart()

        controller.stdout(oldSession, "stale")
        controller.stderr(newSession, "current")

        assertEquals(newSession, controller.snapshot.sessionId)
        assertTrue(controller.snapshot.events.none { it.text == "stale" })
        assertTrue(controller.snapshot.events.any { it.text == "current" })
    }

    @Test
    fun clearOnlyClearsDisplayAndStopTransitionsOnce() {
        val controller = NodeSessionController()
        val session = controller.start()
        controller.started(session)
        controller.stdout(session, "visible")
        val sequenceBeforeClear = controller.snapshot.events.last().sequence

        controller.clear()
        assertTrue(controller.snapshot.events.isEmpty())
        assertEquals(NodeSessionStatus.RUNNING, controller.snapshot.status)
        assertTrue(controller.stop())
        assertFalse(controller.stop())
        assertEquals(NodeSessionStatus.STOPPING, controller.snapshot.status)
        assertTrue(controller.snapshot.events.last().sequence > sequenceBeforeClear)
        controller.stopped(session)
        assertEquals(NodeSessionStatus.EXITED, controller.snapshot.status)
        assertEquals(null, controller.snapshot.events.last().exitCode)
    }

    @Test
    fun incompleteUtf8TailIsHeldUntilTheCharacterIsComplete() {
        val full = "line\n中文without-newline".toByteArray()
        assertEquals("line\n中", full.copyOfRange(0, 8).decodeCompleteUtf8())
        assertEquals("line\n中文without-newline", full.decodeCompleteUtf8())
    }

    @Test
    fun pausingFreezesVisibleEventsWhileUnreadOutputAccumulates() {
        val controller = NodeSessionController()
        val session = controller.start("session-a")
        controller.started(session)
        controller.stdout(session, "before")
        var outputState = NodeOutputPresentationState().sync(controller.snapshot)

        outputState = outputState.pause(controller.snapshot)
        controller.stdout(session, "during stdout")
        controller.stderr(session, "during stderr")
        outputState = outputState.sync(controller.snapshot)

        assertTrue(outputState.isPaused)
        assertEquals(2, outputState.unreadCount)
        assertEquals(listOf("", "", "before"), outputState.visibleEvents(controller.snapshot).map { it.text })
        assertTrue(controller.snapshot.events.any { it.text == "during stdout" })
        assertTrue(controller.snapshot.events.any { it.text == "during stderr" })
    }

    @Test
    fun resumingRevealsAllBufferedOutputAndClearsUnreadOnce() {
        val controller = NodeSessionController()
        val session = controller.start("session-a")
        controller.stdout(session, "before")
        var outputState = NodeOutputPresentationState().sync(controller.snapshot).pause(controller.snapshot)
        outputState = outputState.observePaused(2)

        outputState = outputState.resume()
        controller.stdout(session, "one")
        controller.stderr(session, "two")
        outputState = outputState.sync(controller.snapshot)

        assertFalse(outputState.isPaused)
        assertEquals(0, outputState.unreadCount)
        assertEquals(listOf("", "before", "one", "two"), outputState.visibleEvents(controller.snapshot).map { it.text })
        assertEquals(outputState, outputState.sync(controller.snapshot))
    }

    @Test
    fun aNewSessionResetsPauseAndCannotExposeOldSessionOutput() {
        val controller = NodeSessionController()
        val oldSession = controller.start("session-a")
        controller.stdout(oldSession, "old")
        var outputState = NodeOutputPresentationState().sync(controller.snapshot).pause(controller.snapshot)
        controller.stdout(oldSession, "unread old")
        outputState = outputState.sync(controller.snapshot)
        assertEquals(1, outputState.unreadCount)

        val newSession = controller.restart("session-b")
        controller.stdout(oldSession, "stale")
        controller.stdout(newSession, "new")
        outputState = outputState.sync(controller.snapshot)

        assertFalse(outputState.isPaused)
        assertEquals(0, outputState.unreadCount)
        assertTrue(outputState.visibleEvents(controller.snapshot).all { it.sessionId == newSession })
        assertTrue(outputState.visibleEvents(controller.snapshot).none { it.text == "old" || it.text == "stale" })
    }

    @Test
    fun visibleEventsStayBoundedDuringLongSessions() {
        val controller = NodeSessionController(capacity = 3_000)
        val session = controller.start("session-a")
        var outputState = NodeOutputPresentationState().sync(controller.snapshot)

        repeat(2_100) { index ->
            controller.stdout(session, "line-$index")
            outputState = outputState.sync(controller.snapshot)
        }

        val visible = outputState.visibleEvents(controller.snapshot).filter { it.type == NodeEventType.STDOUT }
        assertTrue(visible.size <= NodeOutputPresentationState.VISIBLE_EVENT_LIMIT)
        assertEquals("line-2099", visible.last().text)
    }

    @Test
    fun stopFailureTransitionsFromStoppingToFailed() {
        val controller = NodeSessionController()
        val session = controller.start("session-a")
        controller.started(session)

        assertTrue(controller.stop())
        assertEquals(NodeSessionStatus.STOPPING, controller.snapshot.status)
        controller.stopFailed(session, "无法停止 Node 进程")

        assertEquals(NodeSessionStatus.FAILED, controller.snapshot.status)
        assertEquals(NodeEventType.ERROR, controller.snapshot.events.last().type)
    }

    @Test
    fun clearFailureRetryCannotDuplicateAlreadyVisibleSequences() {
        val event = com.zfsn.visiodroidstudio.ui.editor.node.NodeSessionEvent(
            sessionId = "session-a",
            sequence = 42,
            type = NodeEventType.STDOUT,
            text = "spooled"
        )
        var state = NodeOutputPresentationState(sessionId = "session-a")

        state = state.appendVisible(listOf(event))
        state = state.appendVisible(listOf(event))

        assertEquals(listOf(event), state.visibleEvents(com.zfsn.visiodroidstudio.ui.editor.node.NodeSessionSnapshot("session-a")))
    }

    @Test
    fun visibleDedupUsesSessionAndSequenceWhilePreservingOrderAndWindow() {
        val firstSession = com.zfsn.visiodroidstudio.ui.editor.node.NodeSessionEvent(
            sessionId = "session-a",
            sequence = 7,
            type = NodeEventType.STDOUT,
            text = "a"
        )
        val secondSession = firstSession.copy(sessionId = "session-b", text = "b")
        var state = NodeOutputPresentationState(sessionId = "session-b", visibleEvents = listOf(firstSession))

        state = state.appendVisible(listOf(secondSession, firstSession, secondSession))

        assertEquals(listOf(firstSession, secondSession), state.visibleEvents)

        val additional = List(NodeOutputPresentationState.VISIBLE_EVENT_LIMIT + 5) { index ->
            com.zfsn.visiodroidstudio.ui.editor.node.NodeSessionEvent(
                sessionId = "session-b",
                sequence = 100L + index,
                type = NodeEventType.STDOUT,
                text = "line-$index"
            )
        }
        state = state.appendVisible(additional + additional.takeLast(3))

        assertEquals(NodeOutputPresentationState.VISIBLE_EVENT_LIMIT, state.visibleEvents.size)
        assertEquals(additional.takeLast(NodeOutputPresentationState.VISIBLE_EVENT_LIMIT), state.visibleEvents)
    }

    @Test
    fun previewWiringSyncMakesFirstNewSessionOutputVisible() {
        val controller = NodeSessionController()
        var presentation = NodeOutputPresentationState(sessionId = "old-session", isPaused = true)
        val session = controller.restart("new-session")
        presentation = presentation.sync(controller.snapshot)
        controller.started(session)
        presentation = presentation.sync(controller.snapshot)
        controller.stdout(session, "first visible line")
        presentation = presentation.sync(controller.snapshot)

        assertEquals("new-session", presentation.sessionId)
        assertFalse(presentation.isPaused)
        assertTrue(presentation.visibleEvents(controller.snapshot).any { it.text == "first visible line" })
    }
}
