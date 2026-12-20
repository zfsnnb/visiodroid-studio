package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorFileIconSourceTest {
    private val source = File(
        System.getProperty("user.dir"),
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/EditorUtils.kt"
    ).readText()

    @Test
    fun headerFilesHaveDedicatedIconBranch() {
        val body = source.substringAfter("fun getFileIcon(file: File)").substringBefore("fun collectAllDirPathsSet")

        assertTrue(body.contains("\"c\", \"cpp\", \"h\", \"hpp\", \"hh\", \"hxx\""))
        assertTrue(body.contains("Icons.Default.Memory"))
    }
}
