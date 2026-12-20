package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorCompactTopBarTest {
    @Test
    fun compactTopBarIncludesCommonNarrowPhoneWidths() {
        assertTrue(isCompactEditorTopBar(320))
        assertTrue(isCompactEditorTopBar(360))
        assertTrue(isCompactEditorTopBar(400))
        assertFalse(isCompactEditorTopBar(401))
    }
}
