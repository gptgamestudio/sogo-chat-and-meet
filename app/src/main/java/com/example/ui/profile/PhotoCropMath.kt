package com.example.ui.profile

import kotlin.math.roundToInt

enum class PhotoCropAspect(
    val aspectRatio: Float,
    val isCircular: Boolean,
    val title: String,
    val subtitle: String,
    val outputMaxDimension: Int,
    val fitWholeByDefault: Boolean = false
) {
    PROFILE_CIRCLE(
        aspectRatio = 1f,
        isCircular = true,
        title = "Position Profile Photo",
        subtitle = "Drag & pinch to frame your face inside the circle",
        outputMaxDimension = 360,
        fitWholeByDefault = false
    ),
    COVER_BANNER(
        aspectRatio = 16f / 7f,
        isCircular = false,
        title = "Position Cover Photo",
        subtitle = "Drag & zoom to frame your profile banner",
        outputMaxDimension = 560,
        fitWholeByDefault = false
    ),
    ACTIVITY_POST(
        aspectRatio = 4f / 3f,
        isCircular = false,
        title = "Position Activity Photo",
        subtitle = "Full photo visible • Drag & pinch to zoom or Reset",
        outputMaxDimension = 1080,
        fitWholeByDefault = true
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

    fun computeActivityViewportAspectRatio(sourceWidth: Int, sourceHeight: Int): Float {
        val raw = sourceWidth.coerceAtLeast(1).toFloat() / sourceHeight.coerceAtLeast(1).toFloat()
        return raw.coerceIn(0.72f, 1.91f)
    }

    fun computePlacement(
        sourceWidth: Int,
        sourceHeight: Int,
        viewportWidth: Float,
        viewportHeight: Float,
        zoom: Float,
        panX: Float,
        panY: Float,
        fitWholeByDefault: Boolean = false
    ): DrawnImagePlacement {
        val safeSrcW = sourceWidth.coerceAtLeast(1).toFloat()
        val safeSrcH = sourceHeight.coerceAtLeast(1).toFloat()
        val safeViewW = viewportWidth.coerceAtLeast(1f)
        val safeViewH = viewportHeight.coerceAtLeast(1f)
        val safeZoom = clampZoom(zoom)

        val baseScale = if (fitWholeByDefault) {
            minOf(safeViewW / safeSrcW, safeViewH / safeSrcH)
        } else {
            maxOf(safeViewW / safeSrcW, safeViewH / safeSrcH)
        }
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
        viewportHeight: Float,
        fitWholeByDefault: Boolean = false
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
            panY = panY * zoomRatio,
            fitWholeByDefault = fitWholeByDefault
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
        panY: Float,
        fitWholeByDefault: Boolean = false
    ): CropRectPx {
        val safeSrcW = sourceWidth.coerceAtLeast(1)
        val safeSrcH = sourceHeight.coerceAtLeast(1)
        val safeViewW = viewportWidth.coerceAtLeast(1f)
        val safeViewH = viewportHeight.coerceAtLeast(1f)
        val placement = computePlacement(
            sourceWidth = safeSrcW,
            sourceHeight = safeSrcH,
            viewportWidth = safeViewW,
            viewportHeight = safeViewH,
            zoom = zoom,
            panX = panX,
            panY = panY,
            fitWholeByDefault = fitWholeByDefault
        )

        val scale = placement.effectiveScale.coerceAtLeast(0.0001f)
        val visibleLeft = maxOf(0f, placement.leftPx)
        val visibleTop = maxOf(0f, placement.topPx)
        val visibleRight = minOf(safeViewW, placement.leftPx + placement.widthPx)
        val visibleBottom = minOf(safeViewH, placement.topPx + placement.heightPx)

        val rawLeft = ((visibleLeft - placement.leftPx) / scale).roundToInt()
        val rawTop = ((visibleTop - placement.topPx) / scale).roundToInt()
        val rawWidth = ((visibleRight - visibleLeft).coerceAtLeast(1f) / scale)
            .roundToInt()
            .coerceIn(1, safeSrcW)
        val rawHeight = ((visibleBottom - visibleTop).coerceAtLeast(1f) / scale)
            .roundToInt()
            .coerceIn(1, safeSrcH)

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
