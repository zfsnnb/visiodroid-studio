package com.zfsn.visiodroidstudio.ui.editor

import androidx.compose.foundation.gestures.TransformableState
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

class MediaTransformState(
    private val minScale: Float = 0.5f,
    private val maxScale: Float = 5f
) {
    var scale by mutableFloatStateOf(1f)
        private set
    var offsetX by mutableFloatStateOf(0f)
        private set
    var offsetY by mutableFloatStateOf(0f)
        private set

    fun applyTransform(
        zoomChange: Float,
        panX: Float,
        panY: Float,
        viewportWidth: Float = Float.POSITIVE_INFINITY,
        viewportHeight: Float = Float.POSITIVE_INFINITY
    ) {
        scale = (scale * zoomChange).coerceIn(minScale, maxScale)
        applyPan(panX, panY, viewportWidth, viewportHeight)
    }

    fun applyPan(
        panX: Float,
        panY: Float,
        viewportWidth: Float = Float.POSITIVE_INFINITY,
        viewportHeight: Float = Float.POSITIVE_INFINITY
    ) {
        if (scale <= 1f) {
            offsetX = 0f
            offsetY = 0f
            return
        }

        val maxOffsetX = viewportWidth * (scale - 1f) / 2f
        val maxOffsetY = viewportHeight * (scale - 1f) / 2f
        offsetX = (offsetX + panX).coerceIn(-maxOffsetX, maxOffsetX)
        offsetY = (offsetY + panY).coerceIn(-maxOffsetY, maxOffsetY)
    }

    fun constrainToViewport(viewportWidth: Float, viewportHeight: Float) {
        applyPan(panX = 0f, panY = 0f, viewportWidth, viewportHeight)
    }

    fun toggleZoom() {
        if (scale > 1f) {
            reset()
        } else {
            scale = 2f.coerceIn(minScale, maxScale)
        }
    }

    fun reset() {
        scale = 1f.coerceIn(minScale, maxScale)
        offsetX = 0f
        offsetY = 0f
    }
}

@Composable
fun rememberMediaTransformState(
    key: String,
    minScale: Float = 0.5f,
    maxScale: Float = 5f
): MediaTransformState = remember(key, minScale, maxScale) { MediaTransformState(minScale, maxScale) }

@Composable
fun rememberMediaTransformableState(mediaTransformState: MediaTransformState): TransformableState =
    rememberTransformableState { zoomChange, panChange, _ ->
        mediaTransformState.applyTransform(zoomChange, panChange.x, panChange.y)
    }
