package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorExperienceSourceTest {
    private val root = File(System.getProperty("user.dir"))

    @Test
    fun previewUsesCompactTitleAndVerticalSafeDrawingInset() {
        val source = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/PreviewScreen.kt").readText()
        assertTrue(source.contains("expandedHeight = 64.dp"))
        assertTrue(source.contains("pageHtmlTitle"))
        assertTrue(source.contains("WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical)"))
        assertFalse(source.contains("title = {}"))
    }

    @Test
    fun svgFilesUseImageIconInFileTree() {
        val source = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/EditorUtils.kt").readText()
        assertTrue(source.contains("\"svg\" -> Icons.Default.Image"))
    }

    @Test
    fun pluginManagerHasRefreshIconAndStatusFiltersWithoutSearch() {
        val source = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/plugin/PluginUi.kt").readText()
        assertTrue(source.contains("Icons.Filled.Refresh"))
        assertFalse(source.contains("pluginSearchQuery"))
        assertFalse(source.contains("matchesSearch"))
        assertFalse(source.contains("搜索插件"))
        assertTrue(source.contains("PluginStatusFilter"))
        assertFalse(source.contains("Icons.Filled.Storage, contentDescription = \"刷新\""))
    }

    @Test
    fun acknowledgementsIncludeAllDependencyGroups() {
        val source = root.resolve("src/main/kotlin/com/zfsn/visiodroidstudio/ui/screens/OpenSourceLicensesScreen.kt").readText()
        assertTrue(source.contains("Libs.Builder()"))
        assertTrue(source.contains("withJson"))
        assertTrue(source.contains("ManualLicenseEntry"))
        assertTrue(source.contains("MariaDB Server"))
        val json = root.resolve("src/main/res/raw/aboutlibraries.json").readText()
        // 由自动数据源覆盖的依赖组（AboutLibraries 构建生成）
        listOf(
            "io.ktor:ktor-client" to "Ktor",
            "hilt" to "Hilt",
            "androidx.datastore:datastore" to "DataStore",
            "kotlinx-serialization" to "Kotlinx Serialization",
            "aboutlibraries" to "AboutLibraries"
        ).forEach { (uniqueId, label) ->
            assertTrue("自动数据源缺少 $label ($uniqueId)", json.contains(uniqueId))
        }
        // 由手工补充覆盖的依赖组（AboutLibraries 受 GitHub rate limit 限制未纳入自动数据）
        listOf("Thymeleaf", "FreeMarker", "Sora Editor", "Sora TextMate Language", "Compose Code Editor").forEach {
            assertTrue("手工补充缺少 $it", source.contains(it))
        }
        listOf(
            "io.github.rosemoe:editor" to "0.24.5",
            "io.github.rosemoe:language-textmate" to "0.24.5",
            "com.github.qawaz:compose-code-editor" to "2.0.3"
        ).forEach { (uniqueId, version) ->
            assertTrue("手工补充缺少 $uniqueId", source.contains(uniqueId))
            assertTrue("手工补充版本不一致：$uniqueId:$version", source.contains(version))
        }
    }
}
