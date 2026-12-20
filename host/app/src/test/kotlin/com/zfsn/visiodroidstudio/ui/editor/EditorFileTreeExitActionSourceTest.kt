package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EditorFileTreeExitActionSourceTest {
    private val appRoot = File(System.getProperty("user.dir")).let { dir ->
        if (File(dir, "src/main/kotlin").exists()) dir else File(dir, "app")
    }
    private val source = File(
        appRoot,
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/EditorFileTree.kt"
    ).readText()

    @Test
    fun exitActionMatchesReferenceSidebarListItem() {
        assertTrue(source.contains("ListItem("))
        assertTrue(source.contains("text = \"退出项目\""))
        assertTrue(source.contains("modifier = Modifier.fillMaxWidth().clickable { onExitProject?.invoke() }"))
        assertTrue(source.contains("color = MaterialTheme.colorScheme.error"))
    }
}
