package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskEventClientSourceTest {
    private val root = File("src/main/kotlin/com/zfsn/visiodroidstudio")
    private val auth = File(root, "UserAuthManager.kt").readText()
    private val createProject = File(root, "CreateProjectActivity.kt").readText()
    private val editor = File(root, "ui/editor/EditorScreen.kt").readText()
    private val main = File(root, "MainActivity.kt").readText()

    @Test
    fun taskEventClientAndSuccessPathsAreWired() {
        assertTrue(auth.contains("suspend fun recordTaskEvent"))
        assertTrue(auth.contains("\"recordTaskEvent\""))
        assertTrue(createProject.contains("recordTaskEvent(this@CreateProjectActivity, \"project_created\""))
        assertTrue(editor.contains("recordTaskEvent(context, \"file_created\""))
        assertTrue(editor.contains("recordTaskEvent(context, \"file_saved\""))
        assertTrue(editor.contains("recordTaskEvent(context, \"preview_started\""))
        assertTrue(editor.contains("recordTaskEvent(context, \"build_run\""))
        assertTrue(main.contains("recordTaskEvent(context, \"app_launches\""))
        assertTrue(main.contains("recordTaskEvent(context, \"editor_opened\""))
    }
}
