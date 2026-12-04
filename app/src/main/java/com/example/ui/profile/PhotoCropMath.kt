package com.example.ui.profile

import kotlin.math.roundToInt

enum class PhotoCropAspect(
    val aspectRatio: Float,
    val isCircular: Boolean,
    val title: String,
    val subtitle: String,
    val outputMaxDimension: Int
) {
    PROFILE_CIRCLE(
        aspectRatio = 1f,
        isCircular = true,
        title = "Position Profile Photo",
        subtitle = "Drag & pinch to frame your face inside the circle",
        outputMaxDimension = 360
    ),
    COVER_BANNER(
        aspectRatio = 16f / 7f,
        isCircular = false,
        title = "Position Cover Photo",
        subtitle = "Drag & zoom to frame your profile banner",
        outputMaxDimension = 560
    )
}

data class CropRectPx(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
)

data class DrawnImagePlacement(
    val leftPx: Float,
    val topPx: Float,
    val widthPx: Float,
    val heightPx: Float,
    val clampedPanX: Float,
    val clampedPanY: Float,
    val maxPanX: Float,
    val maxPanY: Float,
    val clampedZoom: Float,
    val effectiveScale: Float
)

object PhotoCropMath {
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 4f
    const val ZOOM_STEP = 0.25f

    fun clampZoom(zoom: Float): Float = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)

    fun computePlacement(
        sourceWidth: Int,
        sourceHeight: Int,
        viewportWidth: Float,
        viewportHeight: Float,
        zoom: Float,
        panX: Float,
        panY: Float
    ): DrawnImagePlacement {
        val safeSrcW = sourceWidth.coerceAtLeast(1).toFloat()
        val safeSrcH = sourceHeight.coerceAtLeast(1).toFloat()
        val safeViewW = viewportWidth.coerceAtLeast(1f)
        val safeViewH = viewportHeight.coerceAtLeast(1f)
        val safeZoom = clampZoom(zoom)

        val baseScale = maxOf(safeViewW / safeSrcW, safeViewH / safeSrcH)
        val effectiveScale = baseScale * safeZoom
        val drawnW = safeSrcW * effectiveScale
        val drawnH = safeSrcH * effectiveScale

        val maxPanX = ((drawnW - safeViewW) / 2f).coerceAtLeast(0f)
        val maxPanY = ((drawnH - safeViewH) / 2f).coerceAtLeast(0f)
        val clampedPanX = panX.coerceIn(-maxPanX, maxPanX)
        val clampedPanY = panY.coerceIn(-maxPanY, maxPanY)

        val leftPx = (safeViewW - drawnW) / 2f + clampedPanX
        val topPx = (safeViewH - drawnH) / 2f + clampedPanY

        return DrawnImagePlacement(
            leftPx = leftPx,
            topPx = topPx,
            widthPx = drawnW,
            heightPx = drawnH,
            clampedPanX = clampedPanX,
            clampedPanY = clampedPanY,
            maxPanX = maxPanX,
            maxPanY = maxPanY,
            clampedZoom = safeZoom,
            effectiveScale = effectiveScale
        )
    }

    fun applyZoomStep(
        currentZoom: Float,
        zoomDelta: Float,
        panX: Float,
        panY: Float,
        sourceWidth: Int,
        sourceHeight: Int,
        viewportWidth: Float,
        viewportHeight: Float
    ): Triple<Float, Float, Float> {
        val prevZoom = clampZoom(currentZoom)
        val nextZoom = clampZoom(prevZoom + zoomDelta)
        val zoomRatio = if (prevZoom > 0f) nextZoom / prevZoom else 1f
        val placement = computePlacement(
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            zoom = nextZoom,
            panX = panX * zoomRatio,
            panY = panY * zoomRatio
        )
        return Triple(placement.clampedZoom, placement.clampedPanX, placement.clampedPanY)
    }

    fun computeCropRect(
        sourceWidth: Int,
        sourceHeight: Int,
        viewportWidth: Float,
        viewportHeight: Float,
        zoom: Float,
        panX: Float,
        panY: Float
    ): CropRectPx {
        val safeSrcW = sourceWidth.coerceAtLeast(1)
        val safeSrcH = sourceHeight.coerceAtLeast(1)
        val placement = computePlacement(
            sourceWidth = safeSrcW,
            sourceHeight = safeSrcH,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            zoom = zoom,
            panX = panX,
            panY = panY
        )

        val scale = placement.effectiveScale.coerceAtLeast(0.0001f)
        val rawLeft = ((0f - placement.leftPx) / scale).roundToInt()
        val rawTop = ((0f - placement.topPx) / scale).roundToInt()
        val rawWidth = (viewportWidth.coerceAtLeast(1f) / scale).roundToInt().coerceIn(1, safeSrcW)
        val rawHeight = (viewportHeight.coerceAtLeast(1f) / scale).roundToInt().coerceIn(1, safeSrcH)

        val clampedLeft = rawLeft.coerceIn(0, (safeSrcW - rawWidth).coerceAtLeast(0))
        val clampedTop = rawTop.coerceIn(0, (safeSrcH - rawHeight).coerceAtLeast(0))

        return CropRectPx(
            left = clampedLeft,
            top = clampedTop,
            width = rawWidth.coerceAtMost(safeSrcW - clampedLeft).coerceAtLeast(1),
            height = rawHeight.coerceAtMost(safeSrcH - clampedTop).coerceAtLeast(1)
        )
    }
}
