package com.example.ui.profile

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import com.example.ui.theme.SogoChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MovablePhotoEditorActivityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun activityPhotoEditor_supportsZoomResetAndSavesFullUnclippedBitmapAtDefaultZoom() {
        val portraitSource = Bitmap.createBitmap(800, 1200, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(65, 115, 190))
        }
        var savedBitmap: Bitmap? = null

        composeTestRule.setContent {
            SogoChatTheme {
                MovablePhotoEditorDialog(
                    sourceBitmap = portraitSource,
                    aspect = PhotoCropAspect.ACTIVITY_POST,
                    onCancel = {},
                    onSaveCropped = { savedBitmap = it }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("movable_photo_editor_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("photo_editor_viewport").assertIsDisplayed()
        composeTestRule.onNodeWithTag("photo_editor_live_preview_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Reset Position")
            .performScrollTo()
            .assertIsDisplayed()

        // Zoom in twice (+0.50x -> 1.50x), swipe inside viewport, then tap Reset Position
        composeTestRule.onNodeWithTag("photo_editor_zoom_in_button")
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithTag("photo_editor_zoom_in_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("photo_editor_live_preview_card").performScrollTo()
        composeTestRule.onNodeWithText("Zoom 1.50x", substring = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag("photo_editor_viewport")
            .performScrollTo()
            .performTouchInput { swipeRight() }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("photo_editor_reset_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("photo_editor_live_preview_card").performScrollTo()
        composeTestRule.onNodeWithText("Zoom 1.00x", substring = true).assertIsDisplayed()

        composeTestRule.onNodeWithTag("photo_editor_save_button")
            .performScrollTo()
            .performClick()

        composeTestRule.waitUntil(timeoutMillis = 10_000) { savedBitmap != null }

        val saved = savedBitmap
        assertNotNull(saved)
        // Full 800x1200 portrait clamped to 1080 max dim -> 720x1080, zero top/bottom cutoff
        assertEquals(PhotoCropAspect.ACTIVITY_POST.outputMaxDimension, saved!!.height)
        assertEquals(720, saved.width)
        assertTrue(saved.width < saved.height)

        if (!saved.isRecycled) saved.recycle()
        if (!portraitSource.isRecycled) portraitSource.recycle()
    }
}
