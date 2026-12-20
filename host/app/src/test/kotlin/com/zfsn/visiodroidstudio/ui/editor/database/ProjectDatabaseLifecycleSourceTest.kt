package com.zfsn.visiodroidstudio.ui.editor.database

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectDatabaseLifecycleSourceTest {
    private val root = File(System.getProperty("user.dir"), "src/main/kotlin/com/zfsn/visiodroidstudio")

    @Test
    fun phpPreviewStartsWithoutRequiringDatabase() {
        val helper = source("ui/editor/php/PHPServerHelper.kt")
        val startServer = helper.substringAfter("fun startServer(").substringBefore("fun ensureServerReady(")

        assertFalse(startServer.contains("ProjectDatabaseManager"))
        assertFalse(startServer.contains("ProjectDatabaseRuntime"))
    }

    @Test
    fun phpStopOnlyStopsPhpService() {
        val helper = source("ui/editor/php/PHPServerHelper.kt")
        val stop = helper.substringAfter("fun stopServer()").substringBefore("private fun stopServerAndWait")

        assertTrue(stop.contains("stopService(Intent(context, PHPProcess::class.java))"))
        assertFalse(stop.contains("ProjectDatabaseRuntime"))
    }

    @Test
    fun phpProcessUsesGenerationTargetInsteadOfDroppingSecondIntent() {
        val process = source("ui/editor/php/PHPProcess.kt")

        assertFalse(process.contains("if (started) return START_STICKY"))
        assertTrue(process.contains("PhpProcessTargetState"))
        assertTrue(process.contains("processTargets.accept(target)"))
        assertTrue(process.contains("EXTRA_GENERATION"))
    }

    @Test
    fun phpProcessInvalidatesTargetBeforeStoppingAllProcessesOnDestroy() {
        val process = source("ui/editor/php/PHPProcess.kt")
        val destroy = process.substringAfter("override fun onDestroy()")
            .substringBefore("private fun stopCurrentProcess")

        assertTrue(destroy.contains("processTargets.invalidate()"))
        assertTrue(destroy.indexOf("processTargets.invalidate()") < destroy.indexOf("stopCurrentProcess()"))
        assertTrue(process.contains("workerProcesses"))
    }

    @Test
    fun rejectedIntentsStopIdleServiceByStartId() {
        val process = source("ui/editor/php/PHPProcess.kt")

        assertTrue(process.contains("stopSelfResult(startId)"))
        assertTrue(process.contains("stopIfIdle(startId)"))
    }

    @Test
    fun restoreIntentCarriesExplicitSuccessorGeneration() {
        val helper = source("ui/editor/php/PHPServerHelper.kt")
        val process = source("ui/editor/php/PHPProcess.kt")

        assertTrue(helper.contains("EXTRA_SUCCESSOR_GENERATION"))
        assertTrue(process.contains("successorGeneration"))
        assertTrue(process.contains("processTargets.restore(target, successorGeneration)"))
    }

    @Test
    fun databaseRuntimeStartShortCircuitsWhenAlreadyRunning() {
        val runtime = source("ui/editor/database/ProjectDatabaseRuntime.kt")
        val start = runtime.substringAfter("fun start(): ProjectDatabaseRuntimeStatus")
            .substringBefore("fun startAndWait")

        assertTrue(start.contains("if (status().running) return status()"))
        assertTrue(start.contains("startService(Intent(context, ProjectDatabaseService::class.java)"))
        assertFalse(start.contains("preparePhpDependencies"))
        assertTrue(start.contains("dispatchIfAbsent(ProjectDatabaseService.lifecycle, lifecycleTarget)"))
    }

    @Test
    fun databaseServiceRequiresIntentPortConfigAndLifecycleTargetToMatch() {
        val service = source("ui/editor/database/ProjectDatabaseService.kt")

        assertTrue(service.contains("port != config.port"))
        assertTrue(service.contains("lifecycleTarget != expectedTarget"))
    }

    @Test
    fun staleDatabaseOwnershipMarkerIsRecoveredBeforeConflictCheck() {
        val marker = DatabaseActiveMarker("/project/a", DatabaseActiveMarkerState.lifecycleTarget("/project/a", 55306))

        assertTrue(DatabaseActiveMarkerState.isValid(marker, "/project/a", marker.lifecycleTarget))
        assertFalse(DatabaseActiveMarkerState.isValid(marker, "/project/a", null))
        assertFalse(DatabaseActiveMarkerState.isValid(marker, "/project/b", marker.lifecycleTarget))
    }

    @Test
    fun stopWaitsForPhpAndDatabaseFinalLifecycleResults() {
        val coordinator = source("ui/editor/database/DatabaseSessionCoordinator.kt")
        val runtime = source("ui/editor/database/ProjectDatabaseRuntime.kt")
        val service = source("ui/editor/database/ProjectDatabaseService.kt")
        val stop = coordinator.substringAfter("fun stopActiveSession(").substringBefore("fun setKeepConnected(")

        assertTrue(stop.contains("PHPProcess.lifecycle.awaitStopped"))
        assertTrue(stop.contains("ProjectDatabaseService.lifecycle.awaitStopped"))
        assertFalse(stop.contains("StopResult(phpStopped = true, databaseStopped = true)"))
        assertTrue(runtime.contains("fun stopAndWait("))
        assertTrue(service.contains("DatabaseServiceLifecycleState"))
        assertTrue(coordinator.contains("fun stopPhp("))
        assertTrue(coordinator.contains("fun stopDatabase("))
    }

    @Test
    fun databaseDiagnosticsStillCollectLogs() {
        val runtime = source("ui/editor/database/ProjectDatabaseRuntime.kt")
        val service = source("ui/editor/database/ProjectDatabaseService.kt")

        assertTrue(runtime.contains("latestDiagnosticReport = connectionDiagnostic"))
        assertTrue(runtime.contains("projectMariaDbLog = DatabaseDiagnostics.readSnapshot(manager.logFile)"))
        assertTrue(runtime.contains("privateRuntimeLog = DatabaseDiagnostics.readSnapshot(ProjectDatabaseService.runtimeLogFile"))
        assertTrue(service.contains("fun runtimeLogFile("))
    }

    @Test
    fun connectionTestInitializesThenStartsAndReadinessRetries() {
        val runtime = source("ui/editor/database/ProjectDatabaseRuntime.kt")
        val testConnection = runtime.substringAfter("fun testConnection(config: ProjectDatabaseConfig)")
            .substringBefore("private fun installedRuntime")

        assertTrue(testConnection.contains("manager.initialize(config)"))
        assertTrue(testConnection.contains("DATABASE_TEST_MAX_ATTEMPTS"))
        assertTrue(testConnection.contains("DatabaseSessionCoordinator.beginPhpOnlyAcquire"))
        assertTrue(testConnection.contains("DatabaseSessionCoordinator.acquirePhpOnly"))
        assertTrue(testConnection.contains("finally"))
        assertTrue(testConnection.contains("DatabaseSessionCoordinator.releasePhpOnly"))
        assertTrue(testConnection.contains("PDO 与 MySQLi 建表、写入、查询、删除测试通过"))
    }

    @Test
    fun coordinatorPhpOnlyAcquisitionDoesNotLaunchDatabase() {
        val coordinator = source("ui/editor/database/DatabaseSessionCoordinator.kt")
        val acquire = coordinator.substringAfter("fun acquirePhpOnly(")
            .substringBefore("fun cancelPhpOnlyAcquire(")

        assertTrue(acquire.contains("val php = PHPServerHelper("))
        assertTrue(acquire.contains("File(request.identity.runtimeProjectPath)"))
        assertTrue(acquire.contains("php.ensureServerReady(target)"))
        assertFalse(acquire.contains("startDatabaseForProject"))
        assertFalse(acquire.contains("ProjectDatabaseManager(projectDir).readConfig()"))
    }

    @Test
    fun mainActivityStopsSessionWithoutRestoringOnProjectOpen() {
        val main = source("MainActivity.kt")

        assertTrue(main.contains("DatabaseSessionCoordinator.stopActiveSession(applicationContext)"))
        assertFalse(main.contains("DatabaseSessionCoordinator.restoreForProject(context.applicationContext"))
    }

    @Test
    fun restoreForProjectStartsDatabaseWithoutStartingPhp() {
        val coordinator = source("ui/editor/database/DatabaseSessionCoordinator.kt")
        val restore = coordinator.substringAfter("fun restoreForProject(")

        assertTrue(restore.contains("startDatabaseForProject(context, projectDir)"))
        assertFalse(restore.contains("startForProject(context, projectDir)"))
        assertFalse(restore.contains("PHPServerHelper"))
    }

    @Test
    fun legacyCombinedDatabaseAndPhpStartEntryIsRemoved() {
        val coordinator = source("ui/editor/database/DatabaseSessionCoordinator.kt")

        assertFalse(coordinator.contains("fun startForProject("))
    }

    private fun source(relative: String): String = File(root, relative).readText()
}
