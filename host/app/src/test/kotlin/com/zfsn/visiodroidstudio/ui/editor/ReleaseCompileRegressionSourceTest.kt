package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseCompileRegressionSourceTest {
    private val root = File(System.getProperty("user.dir"))
    private fun source(name: String) = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/$name").readText()

    @Test
    fun releaseSourcesAvoidKnownCompilerFailures() {
        val debugData = source("DebugData.kt")
        val fileTree = source("EditorFileTree.kt")
        val editor = source("EditorScreen.kt")
        val fileTypeDetector = source("EditorFileTypeDetector.kt")
        val languageManager = source("EditorLanguageManager.kt")
        val previewSecurity = source("PreviewSecurity.kt")
        val permissionsAction = editor
            .substringAfter("text = { Text(\"项目权限\") }")
            .substringBefore("text = { Text(\"构建 APK\") }")

        assertTrue(debugData.contains("simpleName.lowercase()"))
        assertFalse(debugData.contains("simpleName.toLowerCase()"))
        assertTrue(fileTree.contains("internal fun FileTreeItem("))
        assertTrue(fileTree.contains("val availableTreeWidth = maxWidth"))
        assertTrue(fileTree.contains("maxOf(availableTreeWidth, treeContentWidthDp.dp)"))
        assertFalse(editor.contains("nextEntry.also { entry = it }"))
        assertTrue(languageManager.contains("initializationScope.async<Unit>"))
        assertTrue(languageManager.substringAfter("private fun init(context: Context)").substringBefore("fun prewarm").contains("\n        Unit\n"))
        assertTrue(editor.contains("var previewRequestId by remember { mutableIntStateOf(0) }"))
        assertTrue(permissionsAction.contains("scope.launch"))
        assertFalse(fileTypeDetector.contains("toLowerCase(Locale.ROOT)"))
        assertTrue(fileTypeDetector.contains("lowercase(Locale.ROOT)"))
        assertFalse(previewSecurity.contains("toLowerCase(Locale.ROOT)"))
        assertTrue(previewSecurity.contains("lowercase(Locale.ROOT)"))
    }
}
