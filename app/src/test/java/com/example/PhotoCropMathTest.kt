package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.ExifInterface
import com.example.ui.profile.PhotoCropAspect
import com.example.ui.profile.PhotoCropMath
import com.example.ui.profile.ProfilePhotoHelper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class PhotoCropMathTest {

    @Test
    fun aspects_defineExpectedRatiosAndOutputBounds() {
        assertEquals(1f, PhotoCropAspect.PROFILE_CIRCLE.aspectRatio, 0.001f)
        assertTrue(PhotoCropAspect.PROFILE_CIRCLE.isCircular)
        assertEquals(360, PhotoCropAspect.PROFILE_CIRCLE.outputMaxDimension)

        assertEquals(16f / 7f, PhotoCropAspect.COVER_BANNER.aspectRatio, 0.001f)
        assertFalse(PhotoCropAspect.COVER_BANNER.isCircular)
        assertEquals(560, PhotoCropAspect.COVER_BANNER.outputMaxDimension)
    }

    @Test
    fun clampZoom_boundsMinAndMax() {
        assertEquals(PhotoCropMath.MIN_ZOOM, PhotoCropMath.clampZoom(0.2f), 0.001f)
        assertEquals(2.25f, PhotoCropMath.clampZoom(2.25f), 0.001f)
        assertEquals(PhotoCropMath.MAX_ZOOM, PhotoCropMath.clampZoom(9.5f), 0.001f)
    }

    @Test
    fun computePlacement_andCropRect_neverExceedSourceBoundsOnExtremePans() {
        val scenarios = listOf(
            // Wide landscape photo in square profile viewport
            Triple(1600 to 900, 300f to 300f, 2.5f),
            // Tall portrait photo in wide cover banner viewport
            Triple(900 to 1600, 560f to 245f, 1.0f),
            // Square photo zoomed 4x in square viewport
            Triple(800 to 800, 300f to 300f, 4.0f)
        )

        scenarios.forEach { (src, view, zoom) ->
            val (srcW, srcH) = src
            val (viewW, viewH) = view
            listOf(-10_000f to -10_000f, 10_000f to 10_000f, 0f to 0f).forEach { (panX, panY) ->
                val placement = PhotoCropMath.computePlacement(
                    sourceWidth = srcW,
                    sourceHeight = srcH,
                    viewportWidth = viewW,
                    viewportHeight = viewH,
                    zoom = zoom,
                    panX = panX,
                    panY = panY
                )
                assertTrue(abs(placement.clampedPanX) <= placement.maxPanX + 0.01f)
                assertTrue(abs(placement.clampedPanY) <= placement.maxPanY + 0.01f)
                assertTrue(placement.widthPx >= viewW - 0.5f)
                assertTrue(placement.heightPx >= viewH - 0.5f)

                val rect = PhotoCropMath.computeCropRect(
                    sourceWidth = srcW,
                    sourceHeight = srcH,
                    viewportWidth = viewW,
                    viewportHeight = viewH,
                    zoom = zoom,
                    panX = panX,
                    panY = panY
                )
                assertTrue("left=${rect.left}", rect.left >= 0)
                assertTrue("top=${rect.top}", rect.top >= 0)
                assertTrue("width=${rect.width}", rect.width >= 1)
                assertTrue("height=${rect.height}", rect.height >= 1)
                assertTrue(
                    "right edge ${rect.left + rect.width} exceeded srcW=$srcW",
                    rect.left + rect.width <= srcW
                )
                assertTrue(
                    "bottom edge ${rect.top + rect.height} exceeded srcH=$srcH",
                    rect.top + rect.height <= srcH
                )

                val expectedAspect = viewW / viewH
                val actualAspect = rect.width.toFloat() / rect.height.toFloat()
                assertEquals(
                    "Aspect mismatch for $src in $view at zoom=$zoom",
                    expectedAspect,
                    actualAspect,
                    0.05f
                )
            }
        }
    }

    @Test
    fun applyZoomStep_scalesPanAndResetsToBoundedCenterAtMinZoom() {
        val (zoomedIn, panX1, panY1) = PhotoCropMath.applyZoomStep(
            currentZoom = 1f,
            zoomDelta = 1f,
            panX = 0f,
            panY = 0f,
            sourceWidth = 1000,
            sourceHeight = 1000,
            viewportWidth = 300f,
            viewportHeight = 300f
        )
        assertEquals(2f, zoomedIn, 0.001f)
        assertEquals(0f, panX1, 0.001f)
        assertEquals(0f, panY1, 0.001f)

        // Zooming back out to 1x clamps square photo pan back to 0,0
        val (zoomedOut, panX2, panY2) = PhotoCropMath.applyZoomStep(
            currentZoom = 2f,
            zoomDelta = -5f,
            panX = 120f,
            panY = -120f,
            sourceWidth = 1000,
            sourceHeight = 1000,
            viewportWidth = 300f,
            viewportHeight = 300f
        )
        assertEquals(PhotoCropMath.MIN_ZOOM, zoomedOut, 0.001f)
        assertEquals(0f, panX2, 0.001f)
        assertEquals(0f, panY2, 0.001f)
    }

    @Test
    fun createCroppedBitmap_preservesAspectAndCompressesUnderFirestoreLimit() = runTest {
        val source = Bitmap.createBitmap(800, 400, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(source)
        canvas.drawColor(Color.rgb(40, 20, 30))
        // Left half red, right half gold so left vs right pan produces distinct pixels
        val paint = android.graphics.Paint()
        paint.color = Color.RED
        canvas.drawRect(0f, 0f, 400f, 400f, paint)
        paint.color = Color.YELLOW
        canvas.drawRect(400f, 0f, 800f, 400f, paint)

        val placement = PhotoCropMath.computePlacement(
            sourceWidth = 800,
            sourceHeight = 400,
            viewportWidth = 300f,
            viewportHeight = 300f,
            zoom = 1f,
            panX = 10_000f, // pan image right -> shows left half (red)
            panY = 0f
        )
        val croppedLeft = ProfilePhotoHelper.createCroppedBitmap(
            source = source,
            viewportWidth = 300f,
            viewportHeight = 300f,
            zoom = 1f,
            panX = placement.clampedPanX,
            panY = 0f,
            maxOutputDimension = PhotoCropAspect.PROFILE_CIRCLE.outputMaxDimension
        )

        assertTrue(croppedLeft.width <= PhotoCropAspect.PROFILE_CIRCLE.outputMaxDimension)
        assertEquals(croppedLeft.width, croppedLeft.height)

        val encoded = ProfilePhotoHelper.encodeBitmapToCompactDataUri(
            bitmap = croppedLeft,
            maxDimension = PhotoCropAspect.PROFILE_CIRCLE.outputMaxDimension
        )
        assertNotNull(encoded)
        assertTrue(encoded!!.startsWith("data:image/jpeg;base64,"))
        assertTrue(encoded.length <= ProfilePhotoHelper.MAX_FIRESTORE_PHOTO_URI_LENGTH)

        croppedLeft.recycle()
        source.recycle()
    }

    @Test
    fun applyExifOrientation_rotates90DegreesCorrectly() {
        val landscape = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888)
        val rotated = ProfilePhotoHelper.applyExifOrientation(
            landscape,
            ExifInterface.ORIENTATION_ROTATE_90
        )
        assertEquals(60, rotated.width)
        assertEquals(120, rotated.height)
        if (rotated !== landscape) {
            rotated.recycle()
        }
        landscape.recycle()
    }
}
