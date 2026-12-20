package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileNameValidationTest {
    @Test
    fun acceptsRegularFileAndFolderNames() {
        assertNull(validateFileName("index.html"))
        assertNull(validateFileName("assets"))
        assertNull(validateFileName("项目 01"))
    }

    @Test
    fun rejectsBlankAndDotNames() {
        assertEquals("名称不能为空", validateFileName("   "))
        assertEquals("名称不能为 . 或 ..", validateFileName("."))
        assertEquals("名称不能为 . 或 ..", validateFileName(".."))
    }

    @Test
    fun rejectsPathSeparators() {
        assertEquals("名称不能包含路径分隔符", validateFileName("dir/file"))
        assertEquals("名称不能包含路径分隔符", validateFileName("dir\\file"))
    }
}
