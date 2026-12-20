package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SvgModeStoreTest {
    @Test
    fun keyUsesStableProjectAndRelativePathText() {
        val key = SvgModeStore.key("/projects/A", "res/drawable/logo.svg")

        assertEquals("svg_preview_mode::11:/projects/A::21:res/drawable/logo.svg", key)
        assertFalse(key.contains("hashCode"))
    }

    @Test
    fun keyKeepsEmptyAbsoluteAndSeparatorPathsStable() {
        assertEquals("svg_preview_mode::0:::0:", SvgModeStore.key("", ""))
        assertEquals(
            "svg_preview_mode::13:/projects/app::18:/absolute/logo.svg",
            SvgModeStore.key("/projects/app", "/absolute/logo.svg")
        )
        assertEquals(
            "svg_preview_mode::13:/projects/app::28:res/drawable/logo::debug.svg",
            SvgModeStore.key("/projects/app", "res/drawable/logo::debug.svg")
        )
    }

    @Test
    fun keyIsIsolatedByProjectPathAndSeparatorCollisions() {
        val relativePath = "assets/icon.svg"

        assertFalse(
            SvgModeStore.key("/projects/app-a", relativePath) ==
                SvgModeStore.key("/projects/app-b", relativePath)
        )
        assertFalse(
            SvgModeStore.key("/projects/app::assets", "icon.svg") ==
                SvgModeStore.key("/projects/app", "assets::icon.svg")
        )
    }

    @Test
    fun relativePathNormalizesOnlyFilesInsideProjectRoot() {
        assertEquals(
            "assets/icon.svg",
            SvgModeStore.relativePath("/projects/app/assets/icon.svg", "/projects/app")
        )
        assertEquals(
            "/projects/app2/assets/icon.svg",
            SvgModeStore.relativePath("/projects/app2/assets/icon.svg", "/projects/app")
        )
        assertEquals("", SvgModeStore.relativePath("", ""))
        assertEquals(
            "assets/icon.svg",
            SvgModeStore.relativePath("C:\\projects\\app\\assets\\icon.svg", "C:\\projects\\app")
        )
    }

    @Test
    fun defaultModeIsPreview() {
        assertTrue(SvgModeStore.DEFAULT_PREVIEW_MODE)
    }

    @Test
    fun projectPathMigrationKeepsRelativePath() {
        val oldKey = SvgModeStore.key("/projects/old", "assets/icon.svg")

        assertEquals(
            SvgModeStore.key("/projects/new", "assets/icon.svg"),
            SvgModeStore.migratedKey(oldKey, "/projects/old", "/projects/new")
        )
        assertEquals(null, SvgModeStore.migratedKey("unrelated", "/projects/old", "/projects/new"))
    }
}
