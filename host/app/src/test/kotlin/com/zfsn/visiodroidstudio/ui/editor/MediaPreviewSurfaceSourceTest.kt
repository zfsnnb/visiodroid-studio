package com.zfsn.visiodroidstudio.ui.editor

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaPreviewSurfaceSourceTest {
    private val editor = File(
        System.getProperty("user.dir"),
        "src/main/kotlin/com/zfsn/visiodroidstudio/ui/editor/EditorScreen.kt"
    ).readText()
    private val mediaPreview = editor.substringAfter("private fun MediaPreviewSurface(")
        .substringBefore("fun EditorScreen(")

    @Test
    fun videoPreviewObservesNativeMultiTouchWithoutReplacingPlayerControls() {
        assertTrue(mediaPreview.contains("rememberMediaTransformState(file.absolutePath, minScale = 1f, maxScale = 4f)"))
        assertTrue(mediaPreview.contains("ScaleGestureDetector"))
        assertTrue(mediaPreview.contains("GestureDetector"))
        assertTrue(mediaPreview.contains("override fun dispatchTouchEvent(event: MotionEvent): Boolean"))
        assertTrue(mediaPreview.contains("return super.dispatchTouchEvent(event)"))
        assertTrue(mediaPreview.contains("mediaTransformState.toggleZoom()"))
        assertTrue(mediaPreview.contains("useController = true"))
    }

    @Test
    fun twoPointerCentroidPanIsIndependentFromScaleDetectorSpanChanges() {
        assertTrue(mediaPreview.contains("event.pointerCount >= 2"))
        assertTrue(mediaPreview.contains("event.getX(0) + event.getX(1)"))
        assertTrue(mediaPreview.contains("event.getY(0) + event.getY(1)"))
        assertTrue(mediaPreview.contains("mediaTransformState.applyPan("))
        val scaleCallback = mediaPreview.substringAfter("override fun onScale(detector: ScaleGestureDetector): Boolean")
            .substringBefore("private val gestureDetector")
        assertTrue(scaleCallback.contains("panX = 0f"))
        assertTrue(scaleCallback.contains("panY = 0f"))
    }

    @Test
    fun controllerChildTouchStreamIsExcludedFromVideoDoubleTap() {
        assertTrue(mediaPreview.contains("gestureStartedOnController"))
        assertTrue(mediaPreview.contains("isInteractiveControllerHit(event)"))
        assertTrue(mediaPreview.contains("if (!gestureStartedOnController && isVideo)"))
        assertTrue(mediaPreview.contains("isClickable || isLongClickable"))
        assertTrue(mediaPreview.contains("contains(\"TimeBar\")"))
    }

    @Test
    fun playerViewportChangesReclampStoredPan() {
        assertTrue(mediaPreview.contains("override fun onSizeChanged"))
        assertTrue(mediaPreview.contains("mediaTransformState.constrainToViewport(w.toFloat(), h.toFloat())"))
    }

    @Test
    fun androidViewUpdateTransformsOnlyTheVideoSurface() {
        val update = mediaPreview.substringAfter("update = { playerView ->")
            .substringBefore("onRelease =")
        assertTrue(update.contains("playerView.videoSurfaceView"))
        assertTrue(update.contains("scaleX = mediaTransformState.scale"))
        assertTrue(update.contains("scaleY = mediaTransformState.scale"))
        assertTrue(update.contains("translationX = mediaTransformState.offsetX"))
        assertTrue(update.contains("translationY = mediaTransformState.offsetY"))
        assertFalse(update.contains("playerView.scaleX"))
        assertFalse(update.contains("playerView.translationX"))
    }
}
