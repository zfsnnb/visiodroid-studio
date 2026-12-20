package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class V8ScriptEngineCompatibilitySourceTest {
    private val source = File(
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/V8ScriptEngine.kt"
    ).let { file ->
        if (file.isFile) file else File("app/$file")
    }.readText()

    @Test
    fun sandboxCapabilityCheckExcludesUnsupportedAndroidVersionsAndCatchesLinkageFailures() {
        assertTrue(source.contains("Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU"))
        assertTrue(source.contains("catch (_: Throwable)"))
    }

    @Test
    fun sandboxCreationTreatsServiceCapabilityFailureAsPermanentUnavailable() {
        assertTrue(source.contains("sandboxPermanentlyUnavailable"))
        assertTrue(source.contains("catch (error: Throwable)"))
        assertTrue(source.contains("sandboxRef.set(null)"))
    }
}
