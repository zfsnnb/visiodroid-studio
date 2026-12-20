package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class EditorUiStateTest {
    @Test
    fun editorTopBarStatusShowsTextFileType() {
        val status = editorTopBarStatusLabel(
            isEditableTextFile = true,
            fileExtension = "ts"
        )

        assertEquals("TS", status)
    }

    @Test
    fun editorTopBarStatusShowsDirtyState() {
        val status = editorTopBarStatusLabel(
            isEditableTextFile = true,
            fileExtension = "kt",
            dirty = true
        )

        assertEquals("KT · 未保存", status)
    }

    @Test
    fun editorTopBarStatusKeepsProblemsCompact() {
        val status = editorTopBarStatusLabel(
            isEditableTextFile = true,
            fileExtension = "js",
            diagnosticCount = 2
        )

        assertEquals("JS · 2 问题", status)
    }

    @Test
    fun editorTopBarStatusFallsBackForNonTextFiles() {
        val status = editorTopBarStatusLabel(
            isEditableTextFile = false,
            fileExtension = "png"
        )

        assertEquals("PNG 预览", status)
    }

    @Test
    fun topRightMenuGroupLabelsStayConcise() {
        assertEquals("编辑", EditorMenuGroup.EDIT.label)
        assertEquals("智能", EditorMenuGroup.INTELLIGENCE.label)
        assertEquals("项目", EditorMenuGroup.PROJECT.label)
        assertEquals("工具", EditorMenuGroup.TOOLS.label)
    }
}
