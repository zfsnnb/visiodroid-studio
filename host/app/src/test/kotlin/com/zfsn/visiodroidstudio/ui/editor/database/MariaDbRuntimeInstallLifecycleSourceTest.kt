package com.zfsn.visiodroidstudio.ui.editor.database

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MariaDbRuntimeInstallLifecycleSourceTest {
    private val root = File(System.getProperty("user.dir"), "src/main/kotlin/com/zfsn/visiodroidstudio")

    @Test
    fun repositoryAndCoordinatorUseApplicationScopedOwnership() {
        val repository = source("ui/editor/database/MariaDbRuntimeRepository.kt")
        val coordinator = source("ui/editor/database/MariaDbRuntimeInstallCoordinator.kt")

        assertTrue(repository.contains("context.applicationContext"))
        assertTrue(repository.contains("private var applicationInstance"))
        assertTrue(coordinator.contains("CoroutineScope(SupervisorJob() + Dispatchers.IO)"))
        assertTrue(coordinator.contains("var installJob: Job?"))
        assertTrue(coordinator.contains("MariaDbRuntimeRepository.forContext(context.applicationContext)"))
        assertTrue(coordinator.contains("previousJob?.join()"))
        assertTrue(coordinator.contains("private val installMutex = Mutex()"))
        assertTrue(coordinator.contains("installMutex.withLock"))
        assertTrue(coordinator.contains("suspendCancellableCoroutine"))
        assertTrue(coordinator.contains("continuation.invokeOnCancellation"))
        assertTrue(coordinator.contains("runtimeRepository.cancel()"))
        assertTrue(coordinator.contains("worker.cancel()"))
        assertTrue(repository.contains("AtomicLong"))
        assertTrue(repository.contains("generation.incrementAndGet()"))
        assertFalse(coordinator.contains("android.app.Activity"))
    }

    @Test
    fun databasePageStartsAndObservesSharedInstallWithoutOwningItsJob() {
        val screen = source("ui/editor/database/ProjectDatabaseScreen.kt")

        assertTrue(screen.contains("MariaDbRuntimeInstallCoordinator.state(context)"))
        assertTrue(screen.contains("MariaDbRuntimeInstallCoordinator.start(context)"))
        assertTrue(screen.contains("LaunchedEffect"))
        assertFalse(screen.contains("var installJob"))
        assertFalse(screen.contains("runtimeRepository.requireInstalled"))
        assertTrue(screen.contains("MariaDbRuntimeInstallCoordinator.cancel()"))
    }

    @Test
    fun databasePageOwnsMariaDbInstallNoticeWithoutMainActivitySubscription() {
        val main = source("MainActivity.kt")
        val screen = source("ui/editor/database/ProjectDatabaseScreen.kt")
        val coordinator = source("ui/editor/database/MariaDbRuntimeInstallCoordinator.kt")

        assertFalse(main.contains("import com.zfsn.visiodroidstudio.ui.editor.database.MariaDbRuntimeInstallCoordinator"))
        assertFalse(main.contains("import com.zfsn.visiodroidstudio.ui.editor.database.MariaDbRuntimeRepository"))
        assertFalse(main.contains("MariaDbRuntimeInstallCoordinator.state(context)"))
        assertFalse(main.contains("MariaDbRuntimeInstallCoordinator.eventKey()"))
        assertFalse(main.contains("MariaDbGlobalInstallNotice("))

        assertTrue(screen.contains("MariaDbRuntimeInstallCoordinator.state(context)"))
        assertTrue(screen.contains("ExpressiveWavyProgressIndicator"))
        assertTrue(screen.contains("MariaDbRuntimeInstallCoordinator.progress(state)"))
        assertTrue(screen.contains("MariaDbRuntimeInstallCoordinator.message(state)"))
        assertTrue(screen.contains("MariaDbRuntimeRepository.State.Failed"))
        assertTrue(screen.contains("MariaDbRuntimeRepository.State.Cancelled"))
        assertTrue(screen.contains("MariaDbRuntimeInstallCoordinator.cancel()"))
        assertTrue(screen.contains("MariaDbRuntimeInstallCoordinator.start(context)"))
        assertTrue(coordinator.contains("正在完成安装"))
        assertTrue(coordinator.contains("MariaDB 安装完成"))
        assertTrue(coordinator.contains("MariaDB 安装已取消"))
        assertTrue(coordinator.contains("State.Verifying -> 90"))
        assertTrue(coordinator.contains("State.Extracting -> 94"))
        assertTrue(coordinator.contains("State.Installing -> 98"))
    }

    private fun source(relative: String): String = File(root, relative).readText()
}
