package com.zfsn.visiodroidstudio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectCreationVisualContractTest {
    private val root = File(requireNotNull(System.getProperty("user.dir"))).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }

    @Test
    fun creationPageUsesHistoricalDensityAndKeepsPublicationGuards() {
        val source = File(root, "src/main/kotlin/com/zfsn/visiodroidstudio/ProjectConfigScreen.kt").readText()
        val banner = source.substringAfter("private fun ConfigScreenBanner(")
            .substringBefore("private fun BasicInfoSection(")

        assertTrue(source.contains("Modifier.padding(horizontal = 18.dp)"))
        assertTrue(banner.contains("verticalArrangement = Arrangement.spacedBy(18.dp)"))
        assertFalse(banner.contains("verticalArrangement = Arrangement.spacedBy(16.dp)"))
        assertTrue(source.contains(".padding(horizontal = 22.dp)"))
        assertTrue(source.contains(".padding(top = 28.dp, bottom = 32.dp)"))
        assertTrue(source.contains(".padding(18.dp)"))
        assertTrue(banner.contains("modifier = Modifier.offset(y = (-4).dp)"))
        assertFalse(banner.contains("点击上传自定义图标（可选）"))
        assertTrue(source.contains("state.isCreating"))
        assertTrue(source.contains("ProjectPublicationCoordinator.createWorkspace"))
        assertTrue(source.contains("workspace.stagingDirectory"))
        assertTrue(source.contains("ProjectPublicationCoordinator.publish"))
        assertTrue(source.contains("projectIconSnapshot"))
    }
}
