package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ActivityComment
import com.example.data.model.ActivityPost
import com.example.data.model.CallSession
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.FriendRequest
import com.example.data.model.IceCandidateRecord
import com.example.data.model.NotificationRecord
import com.example.data.model.UserProfile
import com.example.data.repository.SogoDataSource
import com.example.ui.dashboard.MainDashboardViewModel
import com.example.ui.dashboard.PostCreationSheet
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.example.ui.profile.MovablePhotoEditorDialog
import com.example.ui.profile.PhotoCropAspect
import com.example.ui.profile.PhotoCropMath
import com.example.ui.profile.ProfilePhotoHelper
import com.example.ui.theme.SogoChatTheme
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class ActivityPhotoPipelineTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var app: Application

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        app = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createDetailedBitmap(width: Int, height: Int): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val rowOffset = y * width
            val g = (30 + (y * 195 / height.coerceAtLeast(1))) and 0xFF
            for (x in 0 until width) {
                val r = (40 + (x * 195 / width.coerceAtLeast(1))) and 0xFF
                val b = (80 + (((x / 16) + (y / 16)) * 17)) and 0xFF
                pixels[rowOffset + x] = Color.rgb(r, g, b)
            }
        }
        bmp.setPixels(pixels, 0, width, 0, 0, width, height)
        return bmp
    }

    @Test
    fun activityPostAspect_enablesFitWholeByDefaultAndHighClarityCeiling() {
        assertTrue(PhotoCropAspect.ACTIVITY_POST.fitWholeByDefault)
        assertFalse(PhotoCropAspect.ACTIVITY_POST.isCircular)
        assertEquals(1080, PhotoCropAspect.ACTIVITY_POST.outputMaxDimension)

        // Portrait, ultra-tall, square, landscape, ultra-wide viewport ratios
        assertEquals(0.75f, PhotoCropMath.computeActivityViewportAspectRatio(900, 1200), 0.001f)
        assertEquals(0.72f, PhotoCropMath.computeActivityViewportAspectRatio(900, 2200), 0.001f)
        assertEquals(1.0f, PhotoCropMath.computeActivityViewportAspectRatio(1000, 1000), 0.001f)
        assertEquals(16f / 9f, PhotoCropMath.computeActivityViewportAspectRatio(1600, 900), 0.001f)
        assertEquals(1.91f, PhotoCropMath.computeActivityViewportAspectRatio(2400, 800), 0.001f)
    }

    @Test
    fun activityFitWholeDefault_preservesFullPortraitSquareLandscapeAndUltraTallImagesWithoutCuttingOff() {
        val shapes = listOf(
            900 to 1200,   // portrait
            900 to 2100,   // ultra-tall portrait
            1080 to 1080,  // square
            1600 to 900,   // landscape
            2400 to 900    // ultra-wide landscape
        )

        shapes.forEach { (srcW, srcH) ->
            val viewRatio = PhotoCropMath.computeActivityViewportAspectRatio(srcW, srcH)
            val viewW = 600f
            val viewH = viewW / viewRatio

            val rect = PhotoCropMath.computeCropRect(
                sourceWidth = srcW,
                sourceHeight = srcH,
                viewportWidth = viewW,
                viewportHeight = viewH,
                zoom = 1f,
                panX = 0f,
                panY = 0f,
                fitWholeByDefault = true
            )

            assertEquals("left for ${srcW}x$srcH", 0, rect.left)
            assertEquals("top for ${srcW}x$srcH", 0, rect.top)
            assertEquals("width for ${srcW}x$srcH", srcW, rect.width)
            assertEquals("height for ${srcW}x$srcH", srcH, rect.height)
        }
    }

    @Test
    fun activityZoomAndExtremePans_stayBoundedInsideSourceAndRespectPanDirection() = runTest {
        // Upper half blue, lower half green portrait photo (800x1200) via setPixels (Robolectric-safe)
        val portrait = Bitmap.createBitmap(800, 1200, Bitmap.Config.ARGB_8888)
        val topPixels = IntArray(800 * 600) { Color.BLUE }
        val bottomPixels = IntArray(800 * 600) { Color.GREEN }
        portrait.setPixels(topPixels, 0, 800, 0, 0, 800, 600)
        portrait.setPixels(bottomPixels, 0, 800, 0, 600, 800, 600)

        val viewRatio = PhotoCropMath.computeActivityViewportAspectRatio(800, 1200)
        val viewW = 600f
        val viewH = viewW / viewRatio

        val topPlacement = PhotoCropMath.computePlacement(
            sourceWidth = 800,
            sourceHeight = 1200,
            viewportWidth = viewW,
            viewportHeight = viewH,
            zoom = 2.5f,
            panX = 0f,
            panY = 10_000f,
            fitWholeByDefault = true
        )
        val bottomPlacement = PhotoCropMath.computePlacement(
            sourceWidth = 800,
            sourceHeight = 1200,
            viewportWidth = viewW,
            viewportHeight = viewH,
            zoom = 2.5f,
            panX = 0f,
            panY = -10_000f,
            fitWholeByDefault = true
        )

        val topRect = PhotoCropMath.computeCropRect(
            sourceWidth = 800,
            sourceHeight = 1200,
            viewportWidth = viewW,
            viewportHeight = viewH,
            zoom = 2.5f,
            panX = topPlacement.clampedPanX,
            panY = topPlacement.clampedPanY,
            fitWholeByDefault = true
        )
        val bottomRect = PhotoCropMath.computeCropRect(
            sourceWidth = 800,
            sourceHeight = 1200,
            viewportWidth = viewW,
            viewportHeight = viewH,
            zoom = 2.5f,
            panX = bottomPlacement.clampedPanX,
            panY = bottomPlacement.clampedPanY,
            fitWholeByDefault = true
        )
        assertEquals(0, topRect.top)
        assertTrue(topRect.height < 600)
        assertEquals(1200, bottomRect.top + bottomRect.height)
        assertTrue(bottomRect.top >= 600)

        val topCrop = ProfilePhotoHelper.createCroppedBitmap(
            source = portrait,
            viewportWidth = viewW,
            viewportHeight = viewH,
            zoom = 2.5f,
            panX = topPlacement.clampedPanX,
            panY = topPlacement.clampedPanY,
            maxOutputDimension = PhotoCropAspect.ACTIVITY_POST.outputMaxDimension,
            fitWholeByDefault = true
        )
        val bottomCrop = ProfilePhotoHelper.createCroppedBitmap(
            source = portrait,
            viewportWidth = viewW,
            viewportHeight = viewH,
            zoom = 2.5f,
            panX = bottomPlacement.clampedPanX,
            panY = bottomPlacement.clampedPanY,
            maxOutputDimension = PhotoCropAspect.ACTIVITY_POST.outputMaxDimension,
            fitWholeByDefault = true
        )

        val topCenterPixel = topCrop.getPixel(topCrop.width / 2, topCrop.height / 2)
        val bottomCenterPixel = bottomCrop.getPixel(bottomCrop.width / 2, bottomCrop.height / 2)

        assertTrue("Expected blue dominance when panned to top, got $topCenterPixel", Color.blue(topCenterPixel) > Color.green(topCenterPixel))
        assertTrue("Expected green dominance when panned to bottom, got $bottomCenterPixel", Color.green(bottomCenterPixel) > Color.blue(bottomCenterPixel))
        assertNotEquals(topCenterPixel, bottomCenterPixel)

        topCrop.recycle()
        bottomCrop.recycle()
        portrait.recycle()
    }

    @Test
    fun highResolutionActivityEncoding_avoids320pxDownscaleCrushAndStaysUnderFirestoreLimit() = runTest {
        val highResPortrait = createDetailedBitmap(1200, 1600)
        val encodedPortrait = ProfilePhotoHelper.encodeBitmapToCompactDataUri(
            bitmap = highResPortrait,
            maxDimension = PhotoCropAspect.ACTIVITY_POST.outputMaxDimension
        )
        assertNotNull(encodedPortrait)
        assertTrue(encodedPortrait!!.startsWith("data:image/jpeg;base64,"))
        assertTrue(
            "Encoded length ${encodedPortrait.length} exceeded limit",
            encodedPortrait.length <= ProfilePhotoHelper.MAX_FIRESTORE_PHOTO_URI_LENGTH
        )

        val decodedDims = ProfilePhotoHelper.inspectDataUriDimensions(encodedPortrait)
        assertNotNull(decodedDims)
        // Regression check against the old 320px cap: must preserve high clarity (>= 720px max side)
        assertTrue(
            "Expected high clarity (>= 720px max side), got ${decodedDims!!.width}x${decodedDims.height}",
            maxOf(decodedDims.width, decodedDims.height) >= 720
        )
        assertEquals(0.75f, decodedDims.aspectRatio, 0.03f)
        highResPortrait.recycle()

        // Landscape high-res encoding check via raw bytes entrypoint
        val highResLandscape = createDetailedBitmap(1600, 900)
        val baos = ByteArrayOutputStream()
        highResLandscape.compress(Bitmap.CompressFormat.JPEG, 95, baos)
        highResLandscape.recycle()

        val encodedLandscape = ProfilePhotoHelper.encodeBytesToCompactDataUri(baos.toByteArray())
        assertNotNull(encodedLandscape)
        assertTrue(encodedLandscape!!.length <= ProfilePhotoHelper.MAX_FIRESTORE_PHOTO_URI_LENGTH)
        val landscapeDims = ProfilePhotoHelper.inspectDataUriDimensions(encodedLandscape)
        assertNotNull(landscapeDims)
        assertTrue(
            "Expected high clarity landscape (>= 720px), got ${landscapeDims!!.width}x${landscapeDims.height}",
            landscapeDims.width >= 720
        )
        assertEquals(16f / 9f, landscapeDims.aspectRatio, 0.04f)
    }

    @Test
    fun smallImageEncoding_neverUpscalesOriginalDimensions() = runTest {
        val smallBmp = createDetailedBitmap(420, 315)
        val encoded = ProfilePhotoHelper.encodeBitmapToCompactDataUri(
            bitmap = smallBmp,
            maxDimension = PhotoCropAspect.ACTIVITY_POST.outputMaxDimension
        )
        smallBmp.recycle()

        assertNotNull(encoded)
        val dims = ProfilePhotoHelper.inspectDataUriDimensions(encoded)
        assertNotNull(dims)
        assertEquals(420, dims!!.width)
        assertEquals(315, dims.height)
    }

    @Test
    fun exifRotatedActivityPhoto_preservesPortraitOrientationThroughEncodeAndInspect() {
        // Landscape sensor bytes tagged with EXIF ROTATE_90 -> true portrait 640x960
        val rawSensor = createDetailedBitmap(960, 640)
        val tempFile = File.createTempFile("exif_activity_", ".jpg", app.cacheDir)
        tempFile.outputStream().use { out ->
            rawSensor.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        rawSensor.recycle()

        ExifInterface(tempFile.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        val rawBytes = tempFile.readBytes()
        tempFile.delete()

        val encoded = ProfilePhotoHelper.encodeBytesToCompactDataUri(rawBytes)
        assertNotNull(encoded)
        val dims = ProfilePhotoHelper.inspectDataUriDimensions(encoded)
        assertNotNull(dims)
        assertTrue("Expected rotated portrait height > width, got ${dims!!.width}x${dims.height}", dims.height > dims.width)
        assertEquals(640f / 960f, dims.aspectRatio, 0.03f)
    }

    @Test
    fun publishingActivityPost_preservesHighClarityPhotoUriInFeedState() = runTest {
        val bmp = createDetailedBitmap(1080, 1080)
        val dataUri = ProfilePhotoHelper.encodeBitmapToCompactDataUri(
            bitmap = bmp,
            maxDimension = PhotoCropAspect.ACTIVITY_POST.outputMaxDimension
        )
        bmp.recycle()
        assertNotNull(dataUri)

        val postsFlow = MutableStateFlow<List<ActivityPost>>(emptyList())
        val fakeDataSource = object : MinimalActivityFakeDataSource(postsFlow) {}
        val vm = MainDashboardViewModel(app, fakeDataSource)
        val collectJob = backgroundScope.launch { vm.uiState.collect() }
        advanceUntilIdle()

        var callbackSucceeded = false
        vm.createActivityPost(
            content = "Golden hour skyline walk",
            moodEmoji = "🌆",
            activityTag = "Exploring",
            imageUrl = dataUri,
            onSuccess = { callbackSucceeded = true }
        )
        advanceUntilIdle()

        assertTrue(callbackSucceeded)
        val published = vm.uiState.value.activityPosts.firstOrNull()
        assertNotNull(published)
        assertEquals(dataUri, published!!.imageUrl)
        val savedDims = ProfilePhotoHelper.inspectDataUriDimensions(published.imageUrl)
        assertNotNull(savedDims)
        assertEquals(savedDims!!.width, savedDims.height)
        assertTrue(savedDims.width >= 720)

        collectJob.cancel()
    }

    @Test
    fun highEntropyNoisyPhoto_alwaysCompressesUnderFirestoreLimitAndLoadsFromUri() = runTest {
        val noisyBmp = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(1600 * 1200)
        var seed = 1337
        for (i in pixels.indices) {
            seed = seed * 1664525 + 1013904223
            pixels[i] = Color.rgb((seed ushr 16) and 0xFF, (seed ushr 8) and 0xFF, seed and 0xFF)
        }
        noisyBmp.setPixels(pixels, 0, 1600, 0, 0, 1600, 1200)

        val tempFile = File.createTempFile("noisy_uri_", ".jpg", app.cacheDir)
        tempFile.outputStream().use { out ->
            noisyBmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
        }
        noisyBmp.recycle()

        val uri = Uri.fromFile(tempFile)
        val loaded = ProfilePhotoHelper.loadEditableBitmap(app, uri)
        tempFile.delete()

        assertNotNull(loaded)
        assertFalse(loaded!!.isRecycled)
        val encoded = ProfilePhotoHelper.encodeBitmapToCompactDataUri(
            bitmap = loaded,
            maxDimension = PhotoCropAspect.ACTIVITY_POST.outputMaxDimension
        )
        assertNotNull(encoded)
        assertTrue(
            "Expected noisy photo to stay <= ${ProfilePhotoHelper.MAX_FIRESTORE_PHOTO_URI_LENGTH}, was ${encoded!!.length}",
            encoded.length <= ProfilePhotoHelper.MAX_FIRESTORE_PHOTO_URI_LENGTH
        )
    }

    @Test
    fun postCreationSheet_displaysInlineSubmissionErrorInsideSheet() {
        val me = UserProfile(userId = "uid_me", displayName = "Benjie", username = "benjie1977", age = 28)
        var clearedError = false

        composeTestRule.setContent {
            SogoChatTheme {
                PostCreationSheet(
                    currentUserProfile = me,
                    isPosting = false,
                    onDismiss = {},
                    onSubmitPost = { _, _, _, _, _ -> },
                    postErrorMessage = "Missing or insufficient permissions.",
                    onClearPostError = { clearedError = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("post_creation_error_banner")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Missing or insufficient permissions.")
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("post_creation_add_photo_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("photo_source_gallery_option").assertIsDisplayed()
        composeTestRule.onNodeWithTag("photo_source_camera_option").assertIsDisplayed()
        assertFalse(clearedError)
    }

    @Test
    fun movablePhotoEditor_savesWithoutRecyclingSourceAndKeepsValidCompressedDataUri() {
        val me = UserProfile(userId = "uid_me", displayName = "Benjie", username = "benjie1977", age = 28)
        val sourceBmp = createDetailedBitmap(900, 1200)
        var attachedUri: String? = null
        var editorSaved = false

        composeTestRule.setContent {
            val scope = rememberCoroutineScope()
            var showEditor by remember { mutableStateOf(true) }

            SogoChatTheme {
                if (showEditor) {
                    MovablePhotoEditorDialog(
                        sourceBitmap = sourceBmp,
                        aspect = PhotoCropAspect.ACTIVITY_POST,
                        onCancel = { showEditor = false },
                        onSaveCropped = { cropped ->
                            scope.launch {
                                attachedUri = ProfilePhotoHelper.encodeBitmapToCompactDataUri(
                                    bitmap = cropped,
                                    maxDimension = PhotoCropAspect.ACTIVITY_POST.outputMaxDimension
                                )
                                editorSaved = true
                                showEditor = false
                            }
                        }
                    )
                } else {
                    PostCreationSheet(
                        currentUserProfile = me,
                        isPosting = false,
                        onDismiss = {},
                        onSubmitPost = { _, _, _, _, _ -> }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        // Regression check: preview LaunchedEffect for ACTIVITY_POST (full 900x1200 crop) must NOT recycle sourceBmp
        assertFalse(sourceBmp.isRecycled)
        composeTestRule.onNodeWithTag("movable_photo_editor_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("photo_editor_save_button")
            .performScrollTo()
            .performClick()

        composeTestRule.waitUntil(timeoutMillis = 10_000) { editorSaved }
        assertFalse(sourceBmp.isRecycled)
        assertNotNull(attachedUri)
        assertTrue(attachedUri!!.startsWith("data:image/jpeg;base64,"))
        assertTrue(attachedUri!!.length <= ProfilePhotoHelper.MAX_FIRESTORE_PHOTO_URI_LENGTH)

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("post_creation_sheet").assertIsDisplayed()
        if (!sourceBmp.isRecycled) sourceBmp.recycle()
    }

    private open class MinimalActivityFakeDataSource(
        private val activityPostsFlow: MutableStateFlow<List<ActivityPost>>
    ) : SogoDataSource {
        private val me = UserProfile(userId = "uid_me", displayName = "Sogo Tester", age = 26)
        override fun getCurrentUserId(): String? = "uid_me"
        override fun requireUserId(): String = "uid_me"
        override fun observeCurrentUserProfile(userId: String): Flow<UserProfile?> = MutableStateFlow(me)
        override fun observeMembers(): Flow<List<UserProfile>> = MutableStateFlow(emptyList())
        override suspend fun saveUserProfile(profile: UserProfile) = Unit
        override suspend fun updateProfilePhoto(photoUrl: String) = Unit
        override suspend fun updatePresence(isOnline: Boolean, force: Boolean) = Unit
        override fun getConversationIdForUsers(otherUid: String): String = "conv_me_$otherUid"
        override fun observeConversations(): Flow<List<Conversation>> = MutableStateFlow(emptyList())
        override fun observeConversation(conversationId: String): Flow<Conversation?> = MutableStateFlow(null)
        override suspend fun ensureConversationExists(otherUid: String): String = "conv_me_$otherUid"
        override fun observeMessages(conversationId: String): Flow<List<ChatMessage>> = MutableStateFlow(emptyList())
        override suspend fun sendMessage(conversationId: String, receiverId: String, content: String, type: String, mediaUrl: String?) = Unit
        override suspend fun markMessageAsRead(conversationId: String, messageId: String) = Unit
        override suspend fun blockUser(blockedId: String) = Unit
        override suspend fun unblockUser(blockedId: String) = Unit
        override fun observeBlockedUserIds(): Flow<Set<String>> = MutableStateFlow(emptySet())
        override fun observeMyBlockedUserIds(): Flow<Set<String>> = MutableStateFlow(emptySet())
        override suspend fun reportUser(reportedId: String, reason: String, details: String?) = Unit
        override suspend fun reportChatContent(conversationId: String, message: ChatMessage, reason: String, details: String?) = Unit
        override fun observeNotifications(): Flow<List<NotificationRecord>> = MutableStateFlow(emptyList())
        override suspend fun markNotificationAsRead(notificationId: String) = Unit
        override fun getFriendRequestIdForUsers(otherUid: String): String = "fr_me_$otherUid"
        override fun observeFriendRequests(): Flow<List<FriendRequest>> = MutableStateFlow(emptyList())
        override suspend fun sendFriendRequest(targetUid: String) = Unit
        override suspend fun acceptFriendRequest(requestId: String) = Unit
        override suspend fun removeFriendOrRequest(otherUid: String) = Unit
        override fun observeCallSessions(): Flow<List<CallSession>> = MutableStateFlow(emptyList())
        override suspend fun createCallSession(callee: UserProfile, callerName: String, callerPhotoUrl: String?, callType: String, offerSdp: String): String = "call_1"
        override suspend fun answerCallSession(callId: String, answerSdp: String) = Unit
        override suspend fun updateCallStatus(callId: String, status: String) = Unit
        override suspend fun addIceCandidate(callId: String, participantUids: List<String>, sdpMid: String, sdpMLineIndex: Int, candidate: String) = Unit
        override fun observeIceCandidates(callId: String): Flow<List<IceCandidateRecord>> = MutableStateFlow(emptyList())
        override fun observeActivityPosts(): Flow<List<ActivityPost>> = activityPostsFlow
        override suspend fun createActivityPost(
            authorProfile: UserProfile?,
            content: String,
            moodEmoji: String,
            activityTag: String,
            imageUrl: String?
        ): String {
            val post = ActivityPost(
                id = "post_1",
                postId = "post_1",
                userId = "uid_me",
                authorId = "uid_me",
                authorName = authorProfile?.displayName ?: "Sogo Tester",
                activityType = activityTag,
                activityTag = activityTag,
                moodEmoji = moodEmoji,
                content = content,
                imageUrl = imageUrl,
                timestamp = Timestamp.now(),
                createdAt = Timestamp.now()
            )
            activityPostsFlow.value = listOf(post)
            return "post_1"
        }
        override suspend fun toggleActivityLike(postId: String) = Unit
        override fun observeActivityComments(postId: String): Flow<List<ActivityComment>> = MutableStateFlow(emptyList())
        override suspend fun addActivityComment(postId: String, authorProfile: UserProfile?, content: String) = Unit
        override suspend fun deleteActivityComment(postId: String, commentId: String) = Unit
        override suspend fun deleteUserAccount(googleIdToken: String?) = Unit
    }
}
