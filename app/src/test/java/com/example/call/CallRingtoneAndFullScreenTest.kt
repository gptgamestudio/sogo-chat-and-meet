package com.example.call

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.CallSession
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.FriendRequest
import com.example.data.model.IceCandidateRecord
import com.example.data.model.NotificationRecord
import com.example.data.model.UserProfile
import com.example.data.preferences.AppPreferencesStore
import com.example.data.repository.SogoDataSource
import com.example.ui.theme.SogoChatTheme
import com.google.firebase.Timestamp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CallRingtoneAndFullScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        IncomingCallNotificationHelper.resetDeduplicationForTests()
        CallRingtonePlayer.shared(app).stopAll()
        val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.ringerMode = AudioManager.RINGER_MODE_NORMAL
        shadowOf(am).setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
    }

    @After
    fun tearDown() {
        CallRingtonePlayer.shared(app).stopAll()
        Dispatchers.resetMain()
    }

    private class FakeRingtoneBackend(
        private val failOnCustomUri: Boolean = false
    ) : RingtoneAudioBackend {
        val startedUris = mutableListOf<Uri>()
        var audioStartCount = 0
        var audioStopCount = 0
        var vibrationStartCount = 0
        var vibrationStopCount = 0
        var isAudioPlaying = false
        var isVibrating = false
        var lastVolume = 0f
        var lastIsPreview = false

        override fun startAudio(
            uri: Uri,
            volume: Float,
            looping: Boolean,
            onCompletion: () -> Unit
        ): Boolean = startAudio(uri, volume, looping, isPreview = false, onCompletion = onCompletion)

        override fun startAudio(
            uri: Uri,
            volume: Float,
            looping: Boolean,
            isPreview: Boolean,
            onCompletion: () -> Unit
        ): Boolean {
            if (failOnCustomUri && uri.scheme == "content") {
                return false
            }
            audioStartCount++
            isAudioPlaying = true
            lastVolume = volume
            lastIsPreview = isPreview
            startedUris += uri
            return true
        }

        override fun stopAudio() {
            if (isAudioPlaying) {
                audioStopCount++
            }
            isAudioPlaying = false
        }

        override fun startVibration() {
            vibrationStartCount++
            isVibrating = true
        }

        override fun stopVibration() {
            if (isVibrating) {
                vibrationStopCount++
            }
            isVibrating = false
        }
    }

    private class FakeScenarioDataSource(
        var currentUid: String? = "uid_bob"
    ) : SogoDataSource {
        val blockedFlow = MutableStateFlow<Set<String>>(emptySet())
        val callSessionsFlow = MutableStateFlow<List<CallSession>>(emptyList())
        val fetchedSessionsById = mutableMapOf<String, CallSession>()
        val statusUpdates = mutableListOf<Pair<String, String>>()

        override fun getCurrentUserId(): String? = currentUid
        override fun requireUserId(): String = currentUid ?: throw IllegalStateException("Not signed in")
        override fun observeCurrentUserProfile(userId: String): Flow<UserProfile?> = MutableStateFlow(null)
        override fun observeMembers(): Flow<List<UserProfile>> = MutableStateFlow(emptyList())
        override suspend fun saveUserProfile(profile: UserProfile) = Unit
        override suspend fun updateProfilePhoto(photoUrl: String) = Unit
        override suspend fun updatePresence(isOnline: Boolean, force: Boolean) = Unit
        override fun getConversationIdForUsers(otherUid: String): String = "conv_${currentUid}_$otherUid"
        override fun observeConversations(): Flow<List<Conversation>> = MutableStateFlow(emptyList())
        override suspend fun ensureConversationExists(otherUid: String): String = getConversationIdForUsers(otherUid)
        override fun observeMessages(conversationId: String): Flow<List<ChatMessage>> = MutableStateFlow(emptyList())
        override suspend fun sendMessage(
            conversationId: String,
            receiverId: String,
            content: String,
            type: String,
            mediaUrl: String?
        ) = Unit
        override suspend fun markMessageAsRead(conversationId: String, messageId: String) = Unit
        override suspend fun blockUser(blockedId: String) = Unit
        override fun observeBlockedUserIds(): Flow<Set<String>> = blockedFlow
        override suspend fun reportUser(reportedId: String, reason: String, details: String?) = Unit
        override fun observeNotifications(): Flow<List<NotificationRecord>> = MutableStateFlow(emptyList())
        override suspend fun markNotificationAsRead(notificationId: String) = Unit
        override fun getFriendRequestIdForUsers(otherUid: String): String = "fr_${currentUid}_$otherUid"
        override fun observeFriendRequests(): Flow<List<FriendRequest>> = MutableStateFlow(emptyList())
        override suspend fun sendFriendRequest(targetUid: String) = Unit
        override suspend fun acceptFriendRequest(requestId: String) = Unit
        override suspend fun removeFriendOrRequest(otherUid: String) = Unit
        override fun observeCallSessions(): Flow<List<CallSession>> = callSessionsFlow
        override suspend fun fetchCallSessionById(callId: String): CallSession? = fetchedSessionsById[callId]
        override suspend fun createCallSession(
            callee: UserProfile,
            callerName: String,
            callerPhotoUrl: String?,
            callType: String,
            offerSdp: String
        ): String = "call_new"
        override suspend fun answerCallSession(callId: String, answerSdp: String) = Unit
        override suspend fun updateCallStatus(callId: String, status: String) {
            statusUpdates += callId to status
            callSessionsFlow.value = callSessionsFlow.value.map {
                if (it.callId == callId) it.copy(status = status) else it
            }
        }
        override suspend fun addIceCandidate(
            callId: String,
            participantUids: List<String>,
            sdpMid: String,
            sdpMLineIndex: Int,
            candidate: String
        ) = Unit
        override fun observeIceCandidates(callId: String): Flow<List<IceCandidateRecord>> = MutableStateFlow(emptyList())
        override suspend fun deleteUserAccount(googleIdToken: String?) = Unit
    }

    @Test
    fun scenarios1And2_audioVsVideoIncomingCalls_routeDistinctRingtonesAndSpeakerDefaults() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val backend = FakeRingtoneBackend()
        val player = CallRingtonePlayer(app, backend, initialCachedConfig = CallRingtoneConfig())
        val repo = FakeScenarioDataSource("uid_bob")
        val vm = CallViewModel(app, repo, ioDispatcher = dispatcher, ringtonePlayer = player)

        // Scenario 1: Audio Call
        val audioCall = CallSession(
            callId = "call_audio_1",
            callerId = "uid_alice",
            callerName = "Alice",
            calleeId = "uid_bob",
            calleeName = "Bob",
            participantUids = listOf("uid_alice", "uid_bob"),
            callType = "AUDIO",
            status = "RINGING",
            offerSdp = "v=0\r\n"
        )
        repo.callSessionsFlow.value = listOf(audioCall)
        runCurrent()

        assertEquals(CallPhase.RINGING_INCOMING, vm.uiState.value.phase)
        assertFalse(vm.uiState.value.isSpeakerOn)
        assertFalse(vm.uiState.value.isVideoEnabled)
        assertTrue(player.playbackState.value.isRinging)
        assertEquals(CallRingtonePreset.SOGO_AUDIO_VELVET, player.playbackState.value.activePreset)

        // Caller ends audio call -> Scenario 7 stop ringtone immediately
        repo.callSessionsFlow.value = listOf(audioCall.copy(status = "ENDED"))
        runCurrent()
        assertFalse(player.playbackState.value.isRinging)
        assertFalse(backend.isAudioPlaying)
        assertFalse(backend.isVibrating)
        vm.dismissEndedCall()

        // Scenario 2: Video Call
        val videoCall = audioCall.copy(
            callId = "call_video_2",
            callType = "VIDEO",
            status = "RINGING"
        )
        repo.callSessionsFlow.value = listOf(videoCall)
        runCurrent()

        assertEquals(CallPhase.RINGING_INCOMING, vm.uiState.value.phase)
        assertTrue(vm.uiState.value.isSpeakerOn)
        assertTrue(vm.uiState.value.isVideoEnabled)
        assertTrue(player.playbackState.value.isRinging)
        assertEquals(CallRingtonePreset.SOGO_VIDEO_CRYSTAL, player.playbackState.value.activePreset)
    }

    @Test
    fun scenarios3And4And6_backgroundAndLockScreenNotification_includesCallStyleAndFullScreenIntent() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val payload = IncomingCallPushPayload(
            type = CallPushType.CALL_INCOMING,
            callId = "call_lock_404",
            callerId = "uid_alice",
            recipientId = "uid_bob",
            callerName = "Alice Santos",
            callerPhotoUrl = null,
            callType = "VIDEO",
            sentAtMillis = System.currentTimeMillis()
        )

        val notification = IncomingCallNotificationHelper.buildIncomingCallNotification(app, payload)
        assertEquals(NotificationCompat.CATEGORY_CALL, notification.category)
        // On Android 14+ without explicit grant, heads-up CallStyle fallback leaves fullScreenIntent null without crashing
        if (IncomingCallNotificationHelper.canUseFullScreenIntent(app)) {
            assertNotNull("Expected fullScreenIntent when permitted", notification.fullScreenIntent)
        } else {
            assertNull("Expected graceful fallback when fullScreenIntent is restricted", notification.fullScreenIntent)
        }
        assertTrue((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0)
        assertEquals(2, notification.actions?.size)

        // Verify background notification posting works
        val shown = IncomingCallNotificationHelper.showIncomingCallNotification(app, payload)
        assertTrue(shown)
        assertTrue(shadowOf(nm).allNotifications.isNotEmpty())

        // Verify Decline receiver intent routes cleanly to BroadcastReceiver
        val declineIntent = CallNotificationActionReceiver.buildDeclineIntent(app, payload)
        assertEquals(CallNotificationActionReceiver.ACTION_DECLINE_CALL, declineIntent.action)
        assertEquals("call_lock_404", declineIntent.getStringExtra(IncomingCallNotificationHelper.EXTRA_CALL_ID))

        IncomingCallNotificationHelper.cancelCallNotification(app, payload.callId)
        assertTrue(shadowOf(nm).allNotifications.isEmpty())
    }

    @Test
    @Config(sdk = [33])
    fun scenario4_api33AndLower_attachesFullScreenIntentAutomatically() {
        val payload = IncomingCallPushPayload(
            type = CallPushType.CALL_INCOMING,
            callId = "call_lock_api33",
            callerId = "uid_alice",
            recipientId = "uid_bob",
            callerName = "Alice Santos",
            callerPhotoUrl = null,
            callType = "VIDEO",
            sentAtMillis = System.currentTimeMillis()
        )
        assertTrue(IncomingCallNotificationHelper.canUseFullScreenIntent(app))
        val notification = IncomingCallNotificationHelper.buildIncomingCallNotification(app, payload)
        assertNotNull("API 33 and lower must always attach fullScreenIntent", notification.fullScreenIntent)
    }

    @Test
    fun scenario4_incomingCallFullScreenUi_displaysCallerAndTriggersAcceptDecline() {
        var accepted = false
        var declined = false

        composeRule.setContent {
            SogoChatTheme {
                IncomingCallFullScreenContent(
                    callerName = "Elena Cruz",
                    callerPhotoUrl = null,
                    callType = "VIDEO",
                    ringtoneStatus = RingtonePlaybackStatus(
                        isRinging = true,
                        activeCallId = "call_ui_1",
                        activePreset = CallRingtonePreset.SOGO_VIDEO_CRYSTAL
                    ),
                    onAccept = { accepted = true },
                    onDecline = { declined = true }
                )
            }
        }

        composeRule.onNodeWithTag("incoming_call_fullscreen").assertIsDisplayed()
        composeRule.onNodeWithText("INCOMING VIDEO CALL").assertIsDisplayed()
        composeRule.onNodeWithText("Elena Cruz").assertIsDisplayed()
        composeRule.onNodeWithTag("incoming_call_accept_button").performClick()
        composeRule.onNodeWithTag("incoming_call_decline_button").performClick()

        assertTrue(accepted)
        assertTrue(declined)
    }

    @Test
    fun scenarios5And7And8And9_ringtoneLifecycleStopsOnAcceptDeclineTimeoutAndDedupesDuplicates() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val backend = FakeRingtoneBackend()
        val player = CallRingtonePlayer(app, backend, initialCachedConfig = CallRingtoneConfig())
        val config = CallRingtoneConfig()

        // Scenario 9: Duplicate starts for same callId do not layer a second player
        player.startIncomingCallRingtone("call_dup_1", "VIDEO", configOverride = config)
        player.startIncomingCallRingtone("call_dup_1", "VIDEO", configOverride = config)
        assertEquals(1, backend.audioStartCount)
        assertEquals(1, backend.vibrationStartCount)
        assertTrue(player.playbackState.value.isRinging)

        // Scenario 5 / 6: Accepting or declining stops ringtone + vibration immediately
        player.stopIfCallMatches("call_dup_1")
        assertFalse(player.playbackState.value.isRinging)
        assertFalse(backend.isAudioPlaying)
        assertFalse(backend.isVibrating)

        // Scenario 8: CallViewModel incoming ring timeout stops ringtone cleanly
        val repo = FakeScenarioDataSource("uid_bob")
        val vm = CallViewModel(
            application = app,
            repository = repo,
            outgoingRingTimeoutMs = 200L,
            incomingRingTimeoutMs = 200L,
            connectingTimeoutMs = 200L,
            iceReconnectTimeoutMs = 200L,
            ioDispatcher = dispatcher,
            ringtonePlayer = player
        )
        repo.callSessionsFlow.value = listOf(
            CallSession(
                callId = "call_timeout_ring",
                callerId = "uid_alice",
                callerName = "Alice",
                calleeId = "uid_bob",
                calleeName = "Bob",
                participantUids = listOf("uid_alice", "uid_bob"),
                callType = "AUDIO",
                status = "RINGING",
                offerSdp = "v=0\r\n"
            )
        )
        runCurrent()
        assertTrue(player.playbackState.value.isRinging)

        advanceTimeBy(250L)
        runCurrent()
        assertEquals(CallPhase.ENDED, vm.uiState.value.phase)
        assertFalse(player.playbackState.value.isRinging)
        assertFalse(backend.isAudioPlaying)
    }

    @Test
    fun scenarios11And12_customRingtonePersistenceAndFallbackToDefault() = runTest {
        val storeA = AppPreferencesStore(app)
        val customConfig = CallRingtoneConfig(
            ringtoneEnabled = true,
            vibrationEnabled = false,
            ringtoneVolume = 0.65f,
            defaultPreset = CallRingtonePreset.SOGO_GENTLE_BREEZE,
            audioCallPreset = CallRingtonePreset.CUSTOM_DEVICE_AUDIO,
            videoCallPreset = CallRingtonePreset.SOGO_VIDEO_CRYSTAL,
            useSeparateCallTypeRingtones = true,
            customAudioUri = "content://media/external/audio/media/999",
            customAudioDisplayName = "favorite_song.mp3"
        )
        storeA.saveCallRingtoneConfig(customConfig)

        // Scenario 12 persistence check across store instances
        val loaded = AppPreferencesStore(app).callRingtoneConfig.first()
        assertEquals(0.65f, loaded.ringtoneVolume, 0.01f)
        assertFalse(loaded.vibrationEnabled)
        assertEquals(CallRingtonePreset.CUSTOM_DEVICE_AUDIO, loaded.audioCallPreset)
        assertEquals("favorite_song.mp3", loaded.customAudioDisplayName)

        // Scenario 12 fallback when custom content URI fails to prepare
        val backend = FakeRingtoneBackend(failOnCustomUri = true)
        val player = CallRingtonePlayer(app, backend)
        player.startIncomingCallRingtone("call_custom_fallback", "AUDIO", configOverride = loaded)

        assertTrue(player.playbackState.value.isRinging)
        assertTrue(player.playbackState.value.usedFallbackDefault)
        assertEquals(CallRingtonePreset.SOGO_DEFAULT, player.playbackState.value.activePreset)

        // Scenario 11 restore default
        storeA.resetCallRingtoneConfig()
        val reset = AppPreferencesStore(app).callRingtoneConfig.first()
        assertEquals(CallRingtonePreset.SOGO_DEFAULT, reset.defaultPreset)
        assertEquals(CallRingtonePreset.SOGO_AUDIO_VELVET, reset.audioCallPreset)
        assertEquals(CallRingtonePreset.SOGO_VIDEO_CRYSTAL, reset.videoCallPreset)
        assertTrue(reset.ringtoneEnabled)
        assertTrue(reset.vibrationEnabled)
        assertNull(reset.customAudioUri)
    }

    @Test
    fun scenarios13And14And15_disableToggleVibrationSilentModeAndAudioFocusLoss() {
        val backend = FakeRingtoneBackend()
        val player = CallRingtonePlayer(app, backend)
        val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        // Scenario 13: Ringtone disabled (vibration still enabled)
        player.startIncomingCallRingtone(
            "call_disabled_audio",
            "VIDEO",
            configOverride = CallRingtoneConfig(ringtoneEnabled = false, vibrationEnabled = true)
        )
        assertEquals(0, backend.audioStartCount)
        assertEquals(1, backend.vibrationStartCount)
        player.stopAll()

        // Scenario 14: Vibration disabled + RINGER_MODE_SILENT
        player.startIncomingCallRingtone(
            "call_disabled_vib",
            "VIDEO",
            configOverride = CallRingtoneConfig(ringtoneEnabled = true, vibrationEnabled = false)
        )
        assertEquals(1, backend.audioStartCount)
        assertEquals(1, backend.vibrationStartCount) // unchanged
        player.stopAll()

        am.ringerMode = AudioManager.RINGER_MODE_SILENT
        player.startIncomingCallRingtone(
            "call_silent_mode",
            "VIDEO",
            configOverride = CallRingtoneConfig(ringtoneEnabled = true, vibrationEnabled = true)
        )
        assertFalse(backend.isAudioPlaying)
        assertFalse(backend.isVibrating)
        player.stopAll()

        // Vibrate mode allows vibration without audio
        am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        player.startIncomingCallRingtone(
            "call_vibrate_mode",
            "VIDEO",
            configOverride = CallRingtoneConfig(ringtoneEnabled = true, vibrationEnabled = true)
        )
        assertFalse(backend.isAudioPlaying)
        assertTrue(backend.isVibrating)
        player.stopAll()

        // Scenario 15: Audio focus interruption stops playback cleanly
        am.ringerMode = AudioManager.RINGER_MODE_NORMAL
        player.startIncomingCallRingtone(
            "call_focus_loss",
            "AUDIO",
            configOverride = CallRingtoneConfig(ringtoneEnabled = true, vibrationEnabled = true)
        )
        assertTrue(backend.isAudioPlaying)
        player.simulateAudioFocusChangeForTests(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse(backend.isAudioPlaying)
    }

    @Test
    fun scenarios17And18_sessionVerificationRejectsBlockedNullMismatchAndExpiredSessions() {
        val nowMs = 1_700_000_000_000L
        val validSession = CallSession(
            callId = "call_verify_1",
            callerId = "uid_alice",
            callerName = "Alice",
            calleeId = "uid_bob",
            calleeName = "Bob",
            participantUids = listOf("uid_alice", "uid_bob"),
            callType = "VIDEO",
            status = "RINGING",
            offerSdp = "v=0\r\n",
            createdAt = Timestamp(Date(nowMs - 3_000L))
        )

        assertTrue(
            SogoCallMessagingService.validateIncomingCallSession(
                session = validSession,
                expectedCallerId = "uid_alice",
                expectedRecipientId = "uid_bob",
                blockedUserIds = emptySet(),
                sentAtMillis = nowMs - 3_000L,
                nowMillis = nowMs
            )
        )

        // Null session rejected (never trust push blindly)
        assertFalse(
            SogoCallMessagingService.validateIncomingCallSession(
                session = null,
                expectedCallerId = "uid_alice",
                expectedRecipientId = "uid_bob",
                blockedUserIds = emptySet(),
                sentAtMillis = nowMs,
                nowMillis = nowMs
            )
        )

        // Blocked caller rejected
        assertFalse(
            SogoCallMessagingService.validateIncomingCallSession(
                session = validSession,
                expectedCallerId = "uid_alice",
                expectedRecipientId = "uid_bob",
                blockedUserIds = setOf("uid_alice"),
                sentAtMillis = nowMs,
                nowMillis = nowMs
            )
        )

        // Wrong recipient rejected
        assertFalse(
            SogoCallMessagingService.validateIncomingCallSession(
                session = validSession.copy(calleeId = "uid_other"),
                expectedCallerId = "uid_alice",
                expectedRecipientId = "uid_bob",
                blockedUserIds = emptySet(),
                sentAtMillis = nowMs,
                nowMillis = nowMs
            )
        )

        // Expired session rejected
        assertFalse(
            SogoCallMessagingService.validateIncomingCallSession(
                session = validSession.copy(createdAt = Timestamp(Date(nowMs - 150_000L))),
                expectedCallerId = "uid_alice",
                expectedRecipientId = "uid_bob",
                blockedUserIds = emptySet(),
                sentAtMillis = nowMs - 150_000L,
                nowMillis = nowMs
            )
        )
    }

    @Test
    fun scenario19AndRingtoneSettingsDialog_settingsControlsRenderAndSave() {
        var savedConfig: CallRingtoneConfig? = null
        var resetCalled = false

        composeRule.setContent {
            SogoChatTheme {
                CallRingtoneSettingsDialog(
                    currentConfig = CallRingtoneConfig(),
                    onDismiss = {},
                    onResetDefault = { resetCalled = true },
                    onSave = { savedConfig = it }
                )
            }
        }

        composeRule.onNodeWithTag("ringtone_enabled_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("ringtone_vibration_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("ringtone_volume_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ringtone_choose_audio_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ringtone_preview_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("ringtone_restore_default_button").performScrollTo().performClick()
        assertTrue(resetCalled)

        composeRule.onNodeWithTag("ringtone_preset_sogo_gentle_breeze").performScrollTo().performClick()
        composeRule.onNodeWithTag("ringtone_save_button").performClick()
        assertEquals(CallRingtonePreset.SOGO_GENTLE_BREEZE, savedConfig?.defaultPreset)
    }

    @Test
    fun coldStartDuplicateIncomingRingtone_doesNotCancelPendingConfigLoadAndPreviewUsesMediaStream() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val backend = FakeRingtoneBackend()
        val pendingConfig = CompletableDeferred<CallRingtoneConfig>()
        var loaderCalls = 0
        val player = CallRingtonePlayer(
            context = app,
            audioBackend = backend,
            initialCachedConfig = null,
            loadConfig = {
                loaderCalls++
                pendingConfig.await()
            }
        )

        // Rapid duplicate calls while DataStore config load is still pending (cachedConfig == null)
        player.startIncomingCallRingtone("call_cold_1", "AUDIO")
        runCurrent()
        player.startIncomingCallRingtone("call_cold_1", "AUDIO")
        runCurrent()
        assertEquals(1, loaderCalls)
        assertEquals(0, backend.audioStartCount)

        pendingConfig.complete(CallRingtoneConfig())
        runCurrent()

        assertEquals(1, loaderCalls)
        assertEquals(1, backend.audioStartCount)
        assertFalse(backend.lastIsPreview)
        assertTrue(player.playbackState.value.isRinging)
        player.stopAll()

        // Settings preview should route via media mode even if ringer mode is silent
        val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.ringerMode = AudioManager.RINGER_MODE_SILENT
        val previewStarted = player.startPreview(
            preset = CallRingtonePreset.SOGO_DEFAULT,
            volume = 0.8f
        )
        assertTrue(previewStarted)
        assertTrue(backend.lastIsPreview)
        assertTrue(player.playbackState.value.isPreviewing)
        player.stopAll()
        assertFalse(player.playbackState.value.isPreviewing)
    }
}
