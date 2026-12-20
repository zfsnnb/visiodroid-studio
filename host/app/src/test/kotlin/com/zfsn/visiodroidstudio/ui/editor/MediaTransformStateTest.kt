package com.zfsn.visiodroidstudio.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaTransformStateTest {
    @Test
    fun defaultTransformKeepsImageAndSvgScaleRange() {
        val state = MediaTransformState()

        state.applyTransform(zoomChange = 20f, panX = 0f, panY = 0f)
        assertEquals(5f, state.scale, 0.001f)

        state.applyTransform(zoomChange = 0.01f, panX = 0f, panY = 0f)
        assertEquals(0.5f, state.scale, 0.001f)
    }

    @Test
    fun videoTransformClampsScaleAndPanToVisibleBounds() {
        val state = MediaTransformState(minScale = 1f, maxScale = 4f)

        state.applyTransform(
            zoomChange = 20f,
            panX = 1_000f,
            panY = -1_000f,
            viewportWidth = 100f,
            viewportHeight = 80f
        )
        assertEquals(4f, state.scale, 0.001f)
        assertEquals(150f, state.offsetX, 0.001f)
        assertEquals(-120f, state.offsetY, 0.001f)

        state.applyTransform(zoomChange = 0.01f, panX = 10f, panY = 10f)
        assertEquals(1f, state.scale, 0.001f)
        assertEquals(0f, state.offsetX, 0.001f)
        assertEquals(0f, state.offsetY, 0.001f)
    }

    @Test
    fun doubleTapTogglesVideoBetweenOneAndTwoTimes() {
        val state = MediaTransformState(minScale = 1f, maxScale = 4f)

        state.toggleZoom()
        assertEquals(2f, state.scale, 0.001f)

        state.applyTransform(zoomChange = 1f, panX = 10f, panY = -5f)
        state.toggleZoom()
        assertEquals(1f, state.scale, 0.001f)
        assertEquals(0f, state.offsetX, 0.001f)
        assertEquals(0f, state.offsetY, 0.001f)
    }

    @Test
    fun resetRestoresOneTimesScaleAndClearsPan() {
        val state = MediaTransformState(minScale = 1f, maxScale = 4f)
        state.applyTransform(zoomChange = 3f, panX = 24f, panY = -12f)

        state.reset()

        assertEquals(1f, state.scale, 0.001f)
        assertEquals(0f, state.offsetX, 0.001f)
        assertEquals(0f, state.offsetY, 0.001f)
    }

    @Test
    fun purePanDoesNotDependOnAZoomChange() {
        val state = MediaTransformState(minScale = 1f, maxScale = 4f)
        state.applyTransform(zoomChange = 2f, panX = 0f, panY = 0f)

        state.applyPan(panX = 25f, panY = -15f, viewportWidth = 200f, viewportHeight = 100f)

        assertEquals(2f, state.scale, 0.001f)
        assertEquals(25f, state.offsetX, 0.001f)
        assertEquals(-15f, state.offsetY, 0.001f)
    }

    @Test
    fun smallerViewportReclampsExistingOffsets() {
        val state = MediaTransformState(minScale = 1f, maxScale = 4f)
        state.applyTransform(
            zoomChange = 3f,
            panX = 1_000f,
            panY = -1_000f,
            viewportWidth = 200f,
            viewportHeight = 100f
        )

        state.constrainToViewport(viewportWidth = 80f, viewportHeight = 40f)

        assertEquals(80f, state.offsetX, 0.001f)
        assertEquals(-40f, state.offsetY, 0.001f)
    }

    @Test
    fun consecutiveZoomChangesAccumulateAndRemainClamped() {
        val state = MediaTransformState(minScale = 1f, maxScale = 4f)

        state.applyTransform(zoomChange = 1.5f, panX = 0f, panY = 0f)
        state.applyTransform(zoomChange = 2f, panX = 0f, panY = 0f)
        assertEquals(3f, state.scale, 0.001f)

        state.applyTransform(zoomChange = 2f, panX = 0f, panY = 0f)
        assertEquals(4f, state.scale, 0.001f)
    }
}
