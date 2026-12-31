package com.example.ui.screens.player

import kotlin.math.abs

/**
 * Pure-Kotlin clamping math for Live TV pinch-to-zoom and bounded panning.
 * Keeping this isolated makes gesture bounds deterministic and easy to unit test.
 */
object PlayerZoomHelper {
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 4f
    const val DOUBLE_TAP_ZOOM = 2f
    const val ZOOM_EPSILON = 1.01f

    fun clampScale(scale: Float): Float =
        scale.coerceIn(MIN_ZOOM, MAX_ZOOM)

    fun isZoomed(scale: Float): Boolean = scale > ZOOM_EPSILON

    fun maxOffsetForAxis(containerSizePx: Float, scale: Float): Float {
        if (containerSizePx <= 0f || scale <= MIN_ZOOM) return 0f
        return ((containerSizePx * (scale - 1f)) / 2f).coerceAtLeast(0f)
    }

    fun clampOffset(
        offsetX: Float,
        offsetY: Float,
        scale: Float,
        containerWidthPx: Float,
        containerHeightPx: Float
    ): Pair<Float, Float> {
        val maxX = maxOffsetForAxis(containerWidthPx, scale)
        val maxY = maxOffsetForAxis(containerHeightPx, scale)
        return offsetX.coerceIn(-maxX, maxX) to offsetY.coerceIn(-maxY, maxY)
    }

    fun nextDoubleTapScale(currentScale: Float): Float =
        if (isZoomed(currentScale)) MIN_ZOOM else DOUBLE_TAP_ZOOM

    fun nextQuickZoomStep(currentScale: Float): Float = when {
        currentScale < 1.4f -> 1.5f
        currentScale < 2.1f -> 2.25f
        currentScale < 3.1f -> 3.25f
        else -> MIN_ZOOM
    }

    fun formatZoomLabel(scale: Float): String {
        val rounded = (clampScale(scale) * 10f).toInt() / 10f
        return if (abs(rounded - rounded.toInt()) < 0.05f) {
            "${rounded.toInt()}.0x"
        } else {
            "${rounded}x"
        }
    }
}
