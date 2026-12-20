package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorLanguageReadinessTest {
    private val editor = Any()

    @Test
    fun pendingLanguageKeepsLoadedTextHidden() {
        assertFalse(editorTextCanBeRevealed(true, editor, editor, EditorLanguageStatus.PENDING))
    }

    @Test
    fun appliedLanguageRevealsLoadedText() {
        assertTrue(editorTextCanBeRevealed(true, editor, editor, EditorLanguageStatus.HIGHLIGHTED))
    }

    @Test
    fun plainTextFallbackRevealsUsableEditor() {
        assertTrue(editorTextCanBeRevealed(true, editor, editor, EditorLanguageStatus.PLAIN_TEXT))
    }

    @Test
    fun incompleteSessionKeepsEditorHiddenAfterLanguageCallback() {
        assertFalse(editorTextCanBeRevealed(false, editor, editor, EditorLanguageStatus.HIGHLIGHTED))
    }

    @Test
    fun staleEditorCallbackCannotRevealReplacementEditor() {
        assertFalse(editorTextCanBeRevealed(true, Any(), editor, EditorLanguageStatus.HIGHLIGHTED))
    }

    @Test
    fun missingEditorBindingCannotRevealText() {
        assertFalse(editorTextCanBeRevealed(true, null, editor, EditorLanguageStatus.PLAIN_TEXT))
    }

    @Test
    fun languageStateMigratesForMovedFileAndDirectory() {
        assertEquals(
            "/project/new/file.kt",
            migrateEditorPath("/project/old/file.kt", "/project/old", "/project/new")
        )
        assertEquals(
            "/project/new.kt",
            migrateEditorPath("/project/old.kt", "/project/old.kt", "/project/new.kt")
        )
        assertEquals(
            "/project/older/file.kt",
            migrateEditorPath("/project/older/file.kt", "/project/old", "/project/new")
        )
    }

    @Test
    fun pendingLanguageCallbackPublishesAtEditorsCurrentPathAndClearsOldKey() {
        val states = mutableMapOf<String, Any>("/project/old.kt" to editor)
        val editorPaths = mutableMapOf(editor to "/project/new.kt")

        val publishedPath = publishCurrentEditorPathState(states, editorPaths, editor, editor) { it }

        assertEquals("/project/new.kt", publishedPath)
        assertNull(states["/project/old.kt"])
        assertEquals(editor, states["/project/new.kt"])
    }
}
