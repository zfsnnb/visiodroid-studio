package com.zfsn.visiodroidstudio.ui.tools

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDebugToolsSourceTest {
    @Test
    fun webDebugToolTransformsCoverLocalUtilities() {
        val source = File("src/main/kotlin/com/zfsn/visiodroidstudio/ui/tools/DeveloperToolTransforms.kt").readText()
        assertTrue(source.contains("fun queryJsonPath("))
        assertTrue(source.contains("fun parseQueryString("))
        assertTrue(source.contains("fun buildQueryString("))
        assertTrue(source.contains("fun lookupHttpStatus("))
        assertTrue(source.contains("fun lookupMimeType("))
    }

    @Test
    fun toolboxCatalogExposesWebDebugTools() {
        val source = File("src/main/kotlin/com/zfsn/visiodroidstudio/ui/tools/DeveloperToolboxScreen.kt").readText()
        listOf("JSONPath", "Query String", "HTTP 状态码", "MIME 类型").forEach { assertTrue(source.contains(it)) }
    }
}
