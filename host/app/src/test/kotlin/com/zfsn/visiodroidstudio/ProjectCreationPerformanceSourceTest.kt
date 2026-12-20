package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectCreationPerformanceSourceTest {
    private fun source(relativePath: String): String {
        val direct = File("src/main/kotlin/$relativePath")
        return (if (direct.isFile) direct else File("app/$direct")).readText()
    }

    @Test
    fun successReturnsImmediatelyInsteadOfWaitingForTaskEventNetworkRequest() {
        val activity = source("com/zfsn/visiodroidstudio/CreateProjectActivity.kt")
        val finishIndex = activity.indexOf("finishWithProjectPath(projectPath)")
        val telemetryIndex = activity.indexOf("ProjectCreationTelemetry.record(applicationContext)")

        assertTrue(finishIndex >= 0)
        assertTrue(telemetryIndex >= 0)
        assertTrue(finishIndex < telemetryIndex)
        assertFalse(activity.contains("UserAuthManager.recordTaskEvent(this@CreateProjectActivity"))
    }

    @Test
    fun nameCollisionFallbackLoadsOneSharedIndexInsteadOfRescanningPerCandidate() {
        val config = source("com/zfsn/visiodroidstudio/ProjectConfigScreen.kt")

        assertTrue(config.contains("val creationNameIndex = if (nameIndex.ready) nameIndex else loadProjectNameIndex(homeDirectory)"))
        assertTrue(config.contains("if (creationNameIndex.ready)"))
        assertFalse(config.contains("generateUniquePackageName(homeDirectory, defaultPackageName)"))
        assertFalse(config.contains("generateUniqueProjectName(homeDirectory, defaultAppName)"))
    }
}
