package com.example.ui.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.drawable.toDrawable
import androidx.test.core.app.ApplicationProvider
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.Fetcher
import coil.request.Options
import com.example.data.model.GalleryPhoto
import com.example.data.model.UserProfile
import com.example.ui.dashboard.DashboardUiState
import com.example.ui.dashboard.OwnProfileTab
import com.example.ui.theme.SogoChatTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PhotoGalleryViewerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun createTestDataUri(width: Int, height: Int, rgb: Int): String {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            eraseColor(rgb)
        }
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
        bmp.recycle()
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun buildGalleryPhotos(count: Int, ownerId: String = "owner_1"): List<GalleryPhoto> {
        val palette = listOf(
            Color.rgb(180, 40, 60),
            Color.rgb(40, 120, 180),
            Color.rgb(50, 150, 90),
            Color.rgb(200, 140, 30),
            Color.rgb(120, 70, 170),
            Color.rgb(30, 150, 150)
        )
        return List(count) { idx ->
            val uri = when (idx % 3) {
                0 -> createTestDataUri(320, 480, palette[idx % palette.size]) // portrait
                1 -> createTestDataUri(480, 320, palette[idx % palette.size]) // landscape
                else -> createTestDataUri(360, 360, palette[idx % palette.size]) // square
            }
            GalleryPhoto(
                id = "photo_$idx",
                photoId = "photo_$idx",
                userId = ownerId,
                photoUrl = uri,
                caption = "Photo #${idx + 1}"
            )
        }
    }

    private fun ownProfileState(photos: List<GalleryPhoto>, ownerId: String = "owner_1"): DashboardUiState {
        return DashboardUiState(
            currentUserProfile = UserProfile(
                userId = ownerId,
                username = "sogo_owner",
                displayName = "Alex",
                age = 27,
                gender = "Male",
                country = "Philippines",
                city = "Manila"
            ),
            myGalleryPhotos = photos,
            isLoading = false,
            hasResolvedProfile = true
        )
    }

    @Test
    fun galleryThumbnails_openEveryPhotoAcrossScrollableListAndCloseReopenAtNewIndex() {
        val photos = buildGalleryPhotos(6)
        composeTestRule.setContent {
            SogoChatTheme {
                OwnProfileTab(
                    uiState = ownProfileState(photos),
                    rewardCredits = 0,
                    onEditProfile = {},
                    onUpdateAvatarPhoto = {},
                    onUpdateCoverPhoto = {},
                    onAddGalleryPhoto = {},
                    onDeleteGalleryPhoto = {},
                    onSaveDatingPreferences = { _, _, _, _, _, _, _, _, _, _, _ -> },
                    onSelectMember = {},
                    onOpenBlockedUsers = {},
                    onWatchRewardedAd = {},
                    onOpenOwnerAdmin = {},
                    onDeleteAccount = {},
                    onSignOut = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("own_profile_tab")
            .performScrollToNode(hasTestTag("own_gallery_card"))
        composeTestRule.waitForIdle()

        for (index in photos.indices) {
            composeTestRule.onNodeWithTag("own_gallery_row").performScrollToIndex(index)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("gallery_thumbnail_$index")
                .assertIsDisplayed()
                .performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("full_screen_gallery_viewer").assertIsDisplayed()
            composeTestRule.onNodeWithTag("gallery_viewer_counter")
                .assertTextEquals("${index + 1}/${photos.size}")

            composeTestRule.onNodeWithTag("gallery_viewer_close_button").performClick()
            composeTestRule.waitForIdle()
            assertEquals(
                0,
                composeTestRule.onAllNodesWithTag("full_screen_gallery_viewer").fetchSemanticsNodes().size
            )
        }
    }

    @Test
    fun viewerNavigation_prevNextButtonsAndSwipeNavigateAllPhotosWithBoundaryState() {
        val photos = buildGalleryPhotos(5)
        composeTestRule.setContent {
            SogoChatTheme {
                FullScreenGalleryViewerDialog(
                    photos = photos,
                    initialIndex = 0,
                    canDelete = true,
                    viewerUserId = "owner_1",
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gallery_viewer_counter").assertTextEquals("1/5")
        composeTestRule.onNodeWithTag("gallery_viewer_prev_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("gallery_viewer_next_button").assertIsEnabled()

        // Next button
        composeTestRule.onNodeWithTag("gallery_viewer_next_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gallery_viewer_counter").assertTextEquals("2/5")
        composeTestRule.onNodeWithTag("gallery_viewer_prev_button").assertIsEnabled()

        // Swipe left to next (index 2 -> 3/5), swipe left to index 3 -> 4/5, swipe left to index 4 -> 5/5
        composeTestRule.onNodeWithTag("gallery_viewer_pager").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gallery_viewer_counter").assertTextEquals("3/5")

        composeTestRule.onNodeWithTag("gallery_viewer_pager").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gallery_viewer_pager").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gallery_viewer_counter").assertTextEquals("5/5")
        composeTestRule.onNodeWithTag("gallery_viewer_next_button").assertIsNotEnabled()

        // Swipe right back & Prev button
        composeTestRule.onNodeWithTag("gallery_viewer_pager").performTouchInput { swipeRight() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gallery_viewer_counter").assertTextEquals("4/5")

        composeTestRule.onNodeWithTag("gallery_viewer_prev_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gallery_viewer_counter").assertTextEquals("3/5")
    }

    @Test
    fun viewerZoom_doubleTapAndPinchZoomAndPanClampMathWorkProperly() {
        val photos = buildGalleryPhotos(3)
        composeTestRule.setContent {
            SogoChatTheme {
                FullScreenGalleryViewerDialog(
                    photos = photos,
                    initialIndex = 0,
                    canDelete = true,
                    viewerUserId = "owner_1",
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(
            0,
            composeTestRule.onAllNodesWithTag("gallery_viewer_zoom_badge").fetchSemanticsNodes().size
        )

        // Double-tap zoom in -> shows 2.5x zoom badge
        composeTestRule.onNodeWithTag("gallery_viewer_page_0").performTouchInput { doubleClick() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gallery_viewer_zoom_badge").assertIsDisplayed()
        composeTestRule.onNodeWithText("2.5x", substring = true).assertIsDisplayed()

        // Pan while zoomed does not trigger pager swipe away from page 0
        composeTestRule.onNodeWithTag("gallery_viewer_page_0").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gallery_viewer_counter").assertTextEquals("1/3")

        // Double-tap again -> resets zoom to 1.0x and hides badge
        composeTestRule.onNodeWithTag("gallery_viewer_page_0").performTouchInput { doubleClick() }
        composeTestRule.waitForIdle()
        assertEquals(
            0,
            composeTestRule.onAllNodesWithTag("gallery_viewer_zoom_badge").fetchSemanticsNodes().size
        )

        // Pinch gesture zooms in
        composeTestRule.onNodeWithTag("gallery_viewer_page_0").performTouchInput {
            val cx = center.x
            val cy = center.y
            pinch(
                start0 = Offset(cx - 40f, cy),
                end0 = Offset(cx - 180f, cy),
                start1 = Offset(cx + 40f, cy),
                end1 = Offset(cx + 180f, cy)
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gallery_viewer_zoom_badge").assertIsDisplayed()

        // Verify pure GalleryZoomMath clamping & double-tap math
        val viewport = IntSize(1080, 1920)
        val content = Size(1600f, 1200f)
        val (zoomedScale, zoomedPan) = GalleryZoomMath.computeDoubleTapTransform(
            currentZoom = 1f,
            tapOffset = Offset(900f, 960f),
            viewportSize = viewport,
            contentSize = content
        )
        assertEquals(2.5f, zoomedScale, 0.01f)
        val clamped = GalleryZoomMath.clampPan(
            pan = Offset(5000f, -5000f),
            zoom = zoomedScale,
            viewportSize = viewport,
            contentSize = content
        )
        assertTrue(clamped.x <= 810f)
        assertTrue(clamped.y >= -650f)
        assertEquals(1f to Offset.Zero, GalleryZoomMath.computeDoubleTapTransform(zoomedScale, zoomedPan, viewport, content))
    }

    @Test
    fun galleryManagement_addPhotoOpensChooserAndDeleteRequiresConfirmationAndOwnerAuth() {
        val initialPhotos = buildGalleryPhotos(3, ownerId = "owner_1")
        val deletedIds = mutableListOf<String>()

        composeTestRule.setContent {
            var photos by remember { mutableStateOf(initialPhotos) }
            SogoChatTheme {
                OwnProfileTab(
                    uiState = ownProfileState(photos, ownerId = "owner_1"),
                    rewardCredits = 0,
                    onEditProfile = {},
                    onUpdateAvatarPhoto = {},
                    onUpdateCoverPhoto = {},
                    onAddGalleryPhoto = {},
                    onDeleteGalleryPhoto = { id ->
                        deletedIds.add(id)
                        photos = photos.filterNot { it.photoId == id }
                    },
                    onSaveDatingPreferences = { _, _, _, _, _, _, _, _, _, _, _ -> },
                    onSelectMember = {},
                    onOpenBlockedUsers = {},
                    onWatchRewardedAd = {},
                    onOpenOwnerAdmin = {},
                    onDeleteAccount = {},
                    onSignOut = {}
                )
            }
        }

        // Add Photo chooser opens cleanly
        composeTestRule.onNodeWithTag("own_profile_tab")
            .performScrollToNode(hasTestTag("own_gallery_card"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("own_gallery_add_photo_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Add Gallery Photo").assertIsDisplayed()
        composeTestRule.onNodeWithTag("photo_source_gallery_option").assertIsDisplayed()
        composeTestRule.onNodeWithTag("photo_source_camera_option").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.waitForIdle()

        // Thumbnail delete requires confirmation (Cancel keeps photo)
        composeTestRule.onNodeWithTag("gallery_thumbnail_delete_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gallery_delete_confirm_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gallery_delete_cancel_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(deletedIds.isEmpty())
        composeTestRule.onNodeWithTag("own_gallery_title").assertTextEquals("MY GALLERY (3)")

        // Open full-screen viewer, navigate, confirm deletion removes current photo & updates count
        composeTestRule.onNodeWithTag("gallery_thumbnail_0").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gallery_viewer_next_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gallery_viewer_counter").assertTextEquals("2/3")

        composeTestRule.onNodeWithTag("gallery_viewer_delete_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gallery_delete_confirm_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf("photo_1"), deletedIds)
        composeTestRule.onNodeWithTag("gallery_viewer_counter").assertTextEquals("2/2")
    }

    @Test
    fun securityOwnership_nonOwnerCannotSeeOrTriggerDeleteControls() {
        val photos = buildGalleryPhotos(2, ownerId = "owner_1")
        assertFalse(GalleryZoomMath.isPhotoOwnedByViewer(photos.first(), viewerUserId = "other_user"))
        assertFalse(GalleryZoomMath.isPhotoOwnedByViewer(photos.first(), viewerUserId = null))
        assertTrue(GalleryZoomMath.isPhotoOwnedByViewer(photos.first(), viewerUserId = "owner_1"))

        composeTestRule.setContent {
            SogoChatTheme {
                FullScreenGalleryViewerDialog(
                    photos = photos,
                    initialIndex = 0,
                    canDelete = true,
                    viewerUserId = "other_user",
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(
            0,
            composeTestRule.onAllNodesWithTag("gallery_viewer_delete_button").fetchSemanticsNodes().size
        )
    }

    @Test
    fun largeImageSlowInternetAndBrokenUrlRetry_renderCleanStates() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val slowGate = CompletableDeferred<Unit>()
        val brokenAttempts = AtomicInteger(0)

        val customLoader = ImageLoader.Builder(context)
            .components {
                add(Fetcher.Factory<Uri> { data, options, _ ->
                    val raw = data.toString()
                    when {
                        raw.startsWith("data:") -> Fetcher {
                            val b64 = raw.substringAfter(",")
                            val bytes = Base64.decode(b64, Base64.DEFAULT)
                            val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                ?: error("Invalid test data URI")
                            DrawableResult(
                                drawable = bmp.toDrawable(options.context.resources),
                                isSampled = false,
                                dataSource = DataSource.MEMORY
                            )
                        }
                        raw == "https://example.com/slow.jpg" -> Fetcher {
                            slowGate.await()
                            val bmp = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
                            DrawableResult(
                                drawable = bmp.toDrawable(options.context.resources),
                                isSampled = false,
                                dataSource = DataSource.NETWORK
                            )
                        }
                        raw == "https://example.com/broken.jpg" -> Fetcher {
                            val attempt = brokenAttempts.incrementAndGet()
                            if (attempt == 1) {
                                throw IOException("Simulated network timeout")
                            }
                            val bmp = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
                            DrawableResult(
                                drawable = bmp.toDrawable(options.context.resources),
                                isSampled = false,
                                dataSource = DataSource.NETWORK
                            )
                        }
                        else -> null
                    }
                })
            }
            .build()

        val largePhotoDataUri = createTestDataUri(2400, 1600, Color.rgb(120, 80, 190))
        val photos = listOf(
            GalleryPhoto(id = "large", photoId = "large", userId = "owner_1", photoUrl = largePhotoDataUri),
            GalleryPhoto(id = "slow", photoId = "slow", userId = "owner_1", photoUrl = "https://example.com/slow.jpg"),
            GalleryPhoto(id = "broken", photoId = "broken", userId = "owner_1", photoUrl = "https://example.com/broken.jpg")
        )

        composeTestRule.setContent {
            SogoChatTheme {
                FullScreenGalleryViewerDialog(
                    photos = photos,
                    initialIndex = 0,
                    canDelete = false,
                    viewerUserId = null,
                    onDismiss = {},
                    imageLoader = customLoader
                )
            }
        }

        // Large 2400x1600 photo loads & renders cleanly
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule.onAllNodesWithTag("gallery_viewer_image_0").fetchSemanticsNodes().isNotEmpty()
        }

        // Navigate to slow photo -> shows loading indicator while slowGate is incomplete
        composeTestRule.onNodeWithTag("gallery_viewer_next_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gallery_viewer_loading").assertIsDisplayed()

        // Complete slow fetch -> loading disappears, image appears
        slowGate.complete(Unit)
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule.onAllNodesWithTag("gallery_viewer_image_1").fetchSemanticsNodes().isNotEmpty()
        }

        // Navigate to broken URL -> shows error UI & Retry button; tapping Retry reloads cleanly
        composeTestRule.onNodeWithTag("gallery_viewer_next_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule.onAllNodesWithTag("gallery_viewer_error").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("gallery_viewer_retry_button").assertIsDisplayed().performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000) {
            composeTestRule.onAllNodesWithTag("gallery_viewer_image_2").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(brokenAttempts.get() >= 2)
    }
}
