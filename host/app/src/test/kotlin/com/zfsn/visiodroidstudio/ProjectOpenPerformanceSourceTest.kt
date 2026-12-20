package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectOpenPerformanceSourceTest {
    private val root = File(requireNotNull(System.getProperty("user.dir"))).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    private fun source(relativePath: String) = File(root, "src/main/kotlin/$relativePath").readText()

    @Test
    fun projectOpenAvoidsDatabaseRestoreAndOuterEditorAnimation() {
        val main = source("com/zfsn/visiodroidstudio/MainActivity.kt")

        assertFalse(main.contains("DatabaseSessionCoordinator.restoreForProject(context.applicationContext"))
        assertTrue(main.contains("if (showEditor && editingFilePath != null && currentProjectPath != null)"))
        assertTrue(main.contains("EditorScreen("))
        assertFalse(main.contains("label = \"editor_transition\""))
        assertTrue(main.contains("projectManager.findFirstEditableFile(item.path)"))
        assertFalse(main.contains("projectDir.walkTopDown().firstOrNull { it.isFile }"))
    }

    @Test
    fun projectManagerUsesIoCacheAndBoundedFileScanning() {
        val manager = source("com/zfsn/visiodroidstudio/ProjectManager.kt")

        assertTrue(manager.contains("withContext(Dispatchers.IO)"))
        assertTrue(manager.contains("metadataCache"))
        assertTrue(manager.contains("ProjectFileScanner"))
        assertTrue(manager.contains("MAX_PROJECT_SCAN_NODES"))
        assertTrue(manager.contains("fun publishProjectInBackground(projectPath: String)"))
    }

    @Test
    fun leaderboardShowsCacheBeforeEightSecondRefreshTimeout() {
        val screen = source("com/zfsn/visiodroidstudio/LeaderboardScreen.kt")
        val page = screen.substringAfter("private fun LeaderboardPage()")

        assertTrue(page.indexOf("loadCachedLeaderboard(context)") < page.indexOf("fetchLeaderboardWithTimeout(context)"))
        assertTrue(screen.contains("withTimeoutOrNull(LEADERBOARD_TIMEOUT_MILLIS)"))
        assertTrue(screen.contains("private const val LEADERBOARD_TIMEOUT_MILLIS = 8_000L"))
    }

    @Test
    fun creationReturnsBeforeBackgroundListPublication() {
        val activity = source("com/zfsn/visiodroidstudio/CreateProjectActivity.kt")
        val main = source("com/zfsn/visiodroidstudio/MainActivity.kt")
        val success = activity.substringAfter("if (result.success && !projectPath.isNullOrBlank())")
            .substringBefore("} else")

        assertTrue(success.indexOf("finishWithProjectPath(projectPath)") < success.indexOf("Toast.makeText"))
        assertTrue(main.contains("projectManager.publishProjectInBackground(createdProjectPath)"))
    }
}
