package com.zfsn.visiodroidstudio.mcp

import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class McpServerControllerTest {
    @get:Rule
    val temp = TemporaryFolder()

    @After
    fun clearState() {
        McpServerController.resetForTest()
    }

    @Test
    fun readySessionForSameProjectReusesWithoutRedispatch() {
        var dispatches = 0
        val projects = temp.newFolder("projects")
        val project = visibleProject(projects, "project-a")

        val first = McpServerController.start(project.path, 8766, projects) { dispatches++ }
        McpServerController.markRunning(first.sessionId, 8766)
        val second = McpServerController.start(project.path, 8766, projects) { dispatches++ }

        assertEquals(first.sessionId, second.sessionId)
        assertEquals(1, dispatches)
        assertEquals(McpServiceState.READY, McpServerController.state.value?.state)
    }

    @Test
    fun dispatchingSessionIsNotReusedAndRedispatches() {
        var dispatches = 0
        val projects = temp.newFolder("projects")
        val project = visibleProject(projects, "project-a")

        McpServerController.start(project.path, 8766, projects) { dispatches++ }
        assertEquals(McpServiceState.DISPATCHING, McpServerController.state.value?.state)
        McpServerController.start(project.path, 8766, projects) { dispatches++ }

        assertEquals(2, dispatches)
    }

    @Test
    fun failedSessionForSameProjectAndPortCreatesAndDispatchesReplacement() {
        val dispatched = mutableListOf<McpConnectionState>()
        val projects = temp.newFolder("projects")
        val project = visibleProject(projects, "project-a")
        val failed = McpServerController.start(project.path, 8766, projects, dispatched::add)
        McpServerController.markFailed(failed.sessionId, 0, "binding", "engine_bind_failed", "failed")

        val replacement = McpServerController.start(project.path, 8766, projects, dispatched::add)

        assertEquals(2, dispatched.size)
        assertFalse(failed.sessionId == replacement.sessionId)
        assertEquals(replacement, McpServerController.state.value)
    }

    @Test
    fun failedSessionAllowsRestartOnSamePort() {
        val dispatched = mutableListOf<McpConnectionState>()
        val projects = temp.newFolder("projects")
        val project = visibleProject(projects, "project-a")
        val first = McpServerController.start(project.path, 8766, projects, dispatched::add)
        McpServerController.markFailed(first.sessionId, 1, "binding", "engine_bind_failed", "bind")
        assertEquals(McpServiceState.FAILED, McpServerController.state.value?.state)

        val second = McpServerController.start(project.path, 8766, projects, dispatched::add)

        assertEquals(McpServiceState.DISPATCHING, McpServerController.state.value?.state)
        assertEquals(2, dispatched.size)
        assertFalse(first.sessionId == second.sessionId)
    }

    @Test
    fun markStageAdvancesStartupState() {
        val projects = temp.newFolder("projects")
        val project = visibleProject(projects, "project-a")
        val connection = McpServerController.start(project.path, 8766, projects) {}

        McpServerController.markStage(connection.sessionId, "engine_creating")
        assertEquals(McpServiceState.ENGINE_CREATING, McpServerController.state.value?.state)
        assertEquals("engine_creating", McpServerController.state.value?.stage)

        McpServerController.markStage(connection.sessionId, "binding")
        assertEquals(McpServiceState.BINDING, McpServerController.state.value?.state)
        assertEquals("binding", McpServerController.state.value?.stage)
    }

    @Test
    fun markFailedRecordsStageAndDiagnosticCode() {
        val projects = temp.newFolder("projects")
        val project = visibleProject(projects, "project-a")
        val connection = McpServerController.start(project.path, 8766, projects) {}

        McpServerController.markFailed(connection.sessionId, 2, "engine_creating", "runtime_linkage_failed", "linkage")

        val state = McpServerController.state.value
        assertEquals(McpServiceState.FAILED, state?.state)
        assertEquals("runtime_linkage_failed", state?.diagnosticCode)
        assertEquals("engine_creating", state?.stage)
        assertEquals("linkage", state?.error)
        assertFalse(state?.running == true)
    }

    @Test
    fun switchingProjectPublishesNewSessionAndExplicitlyDispatchesRestart() {
        val dispatched = mutableListOf<McpConnectionState>()
        val projects = temp.newFolder("projects")
        val projectA = visibleProject(projects, "project-a")
        val projectB = visibleProject(projects, "project-b")

        val first = McpServerController.start(projectA.path, 8766, projects, dispatched::add)
        val second = McpServerController.start(projectB.path, 8766, projects, dispatched::add)

        assertEquals(listOf(first.sessionId, second.sessionId), dispatched.map { it.sessionId })
        assertEquals(projectB.canonicalPath, McpServerController.state.value?.projectPath)
    }

    @Test
    fun foregroundServiceDispatchFailureRollsBackPublishedState() {
        val projects = temp.newFolder("projects")
        val projectA = visibleProject(projects, "project-a")
        val projectB = visibleProject(projects, "project-b")
        assertThrows(IllegalStateException::class.java) {
            McpServerController.start(projectA.path, 8766, projects) { throw IllegalStateException("dispatch failed") }
        }
        assertNull(McpServerController.state.value)

        val running = McpServerController.start(projectA.path, 8766, projects) {}
        assertThrows(IllegalStateException::class.java) {
            McpServerController.start(projectB.path, 8766, projects) { throw IllegalStateException("dispatch failed") }
        }
        assertSame(running, McpServerController.state.value)
    }

    @Test
    fun controllerAndServiceRejectPathsOutsideInjectedProjectsRoot() {
        val projects = temp.newFolder("projects")
        val external = temp.newFolder("external")
        File(external, "build.gradle.kts").writeText("plugins {}")

        assertThrows(McpWorkspaceException::class.java) {
            McpServerController.start(external.path, 8766, projects) {}
        }
        assertThrows(McpWorkspaceException::class.java) {
            McpServerService.authorizeProjectRoot(external.path, projects)
        }
        assertNull(McpServerController.state.value)
    }

    @Test
    fun controllerAndServiceUseCanonicalAuthorizedRoot() {
        val projects = temp.newFolder("projects")
        val project = visibleProject(projects, "project-a")

        val connection = McpServerController.start(File(project, ".").path, 8766, projects) {}

        assertEquals(project.canonicalPath, connection.projectPath)
        assertEquals(project.canonicalFile, McpServerService.authorizeProjectRoot(connection.projectPath, projects))
    }

    private fun visibleProject(projects: File, name: String): File = File(projects, name).apply {
        mkdir()
        File(this, "build.gradle.kts").writeText("plugins {}")
    }
}
