package com.example.call

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.CallSession
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.FriendRequest
import com.example.data.model.IceCandidateRecord
import com.example.data.model.NotificationRecord
import com.example.data.model.UserProfile
import com.example.data.repository.SogoDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.webrtc.PeerConnection

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SmartConnectionMonitorTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        IncomingCallNotificationHelper.resetDeduplicationForTests()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeMonitorCallDataSource : SogoDataSource {
        val callSessionsFlow = MutableStateFlow<List<CallSession>>(emptyList())
        override fun getCurrentUserId(): String = "uid_me"
        override fun requireUserId(): String = "uid_me"
        override fun observeCurrentUserProfile(userId: String): Flow<UserProfile?> = MutableStateFlow(null)
        override fun observeMembers(): Flow<List<UserProfile>> = MutableStateFlow(emptyList())
        override suspend fun saveUserProfile(profile: UserProfile) = Unit
        override suspend fun updateProfilePhoto(photoUrl: String) = Unit
        override suspend fun updatePresence(isOnline: Boolean, force: Boolean) = Unit
        override fun getConversationIdForUsers(otherUid: String): String = "conv_1"
        override fun observeConversations(): Flow<List<Conversation>> = MutableStateFlow(emptyList())
        override suspend fun ensureConversationExists(otherUid: String): String = "conv_1"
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
        override fun observeBlockedUserIds(): Flow<Set<String>> = MutableStateFlow(emptySet())
        override suspend fun reportUser(reportedId: String, reason: String, details: String?) = Unit
        override fun observeNotifications(): Flow<List<NotificationRecord>> = MutableStateFlow(emptyList())
        override suspend fun markNotificationAsRead(notificationId: String) = Unit
        override fun getFriendRequestIdForUsers(otherUid: String): String = "fr_1"
        override fun observeFriendRequests(): Flow<List<FriendRequest>> = MutableStateFlow(emptyList())
        override suspend fun sendFriendRequest(targetUid: String) = Unit
        override suspend fun acceptFriendRequest(requestId: String) = Unit
        override suspend fun removeFriendOrRequest(otherUid: String) = Unit
        override fun observeCallSessions(): Flow<List<CallSession>> = callSessionsFlow
        override suspend fun createCallSession(
            callee: UserProfile,
            callerName: String,
            callerPhotoUrl: String?,
            callType: String,
            offerSdp: String
        ): String = "call_1"
        override suspend fun answerCallSession(callId: String, answerSdp: String) = Unit
        override suspend fun updateCallStatus(callId: String, status: String) = Unit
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
    fun classifyConnectionQuality_distinguishesDeviceInternetFromMediaQualityAcrossAllTiers() {
        val wifiOnline = DeviceNetworkSnapshot(
            isNetworkAvailable = true,
            hasValidatedInternet = true,
            transportType = NetworkTransportType.WIFI,
            activeNetworkHandle = 101L
        )
        val captiveWifi = wifiOnline.copy(hasValidatedInternet = false)

        val (noNetTier, noNetNote) = ConnectionQualityEvaluator.classifyConnectionQuality(
            deviceNetwork = captiveWifi,
            rttMs = 45,
            jitterMs = 5,
            packetLossPercent = 0.0,
            iceConnectionState = "CONNECTED",
            hasMeasuredMediaStats = true
        )
        assertEquals(ConnectionQualityTier.NO_INTERNET, noNetTier)
        assertTrue(noNetNote.contains("unreachable", ignoreCase = true))

        val (excellentTier, _) = ConnectionQualityEvaluator.classifyConnectionQuality(
            deviceNetwork = wifiOnline,
            rttMs = 42,
            jitterMs = 7,
            packetLossPercent = 0.1,
            iceConnectionState = "CONNECTED",
            hasMeasuredMediaStats = true
        )
        assertEquals(ConnectionQualityTier.EXCELLENT, excellentTier)

        val (goodTier, _) = ConnectionQualityEvaluator.classifyConnectionQuality(
            deviceNetwork = wifiOnline,
            rttMs = 115,
            jitterMs = 18,
            packetLossPercent = 0.7,
            iceConnectionState = "CONNECTED",
            hasMeasuredMediaStats = true
        )
        assertEquals(ConnectionQualityTier.GOOD, goodTier)

        val (fairTier, _) = ConnectionQualityEvaluator.classifyConnectionQuality(
            deviceNetwork = wifiOnline.copy(transportType = NetworkTransportType.MOBILE_DATA),
            rttMs = 210,
            jitterMs = 22,
            packetLossPercent = 1.5,
            iceConnectionState = "CONNECTED",
            hasMeasuredMediaStats = true
        )
        assertEquals(ConnectionQualityTier.FAIR, fairTier)

        // Device internet is validated Wi-Fi, yet high packet loss degrades media call quality to POOR
        val (poorTier, poorNote) = ConnectionQualityEvaluator.classifyConnectionQuality(
            deviceNetwork = wifiOnline,
            rttMs = 390,
            jitterMs = 68,
            packetLossPercent = 6.2,
            iceConnectionState = "CONNECTED",
            hasMeasuredMediaStats = true
        )
        assertEquals(ConnectionQualityTier.POOR, poorTier)
        assertTrue(poorNote.contains("Device internet online", ignoreCase = true))
    }

    @Test
    fun webRtcStatsTracker_computesRealDeltasAndRedactsPrivateAddresses() {
        val tracker = WebRtcStatsTracker()
        val mobileNet = DeviceNetworkSnapshot(
            isNetworkAvailable = true,
            hasValidatedInternet = true,
            transportType = NetworkTransportType.MOBILE_DATA,
            activeNetworkHandle = 202L
        )

        fun buildEntries(
            tsUs: Double,
            audioBytesRx: Long,
            audioBytesTx: Long,
            videoBytesRx: Long,
            videoBytesTx: Long
        ): List<RawRtcStatEntry> = listOf(
            RawRtcStatEntry(
                id = "transport_1",
                type = "transport",
                timestampUs = tsUs,
                members = mapOf("selectedCandidatePairId" to "pair_1")
            ),
            RawRtcStatEntry(
                id = "pair_1",
                type = "candidate-pair",
                timestampUs = tsUs,
                members = mapOf(
                    "nominated" to true,
                    "state" to "succeeded",
                    "currentRoundTripTime" to 0.068,
                    "localCandidateId" to "loc_1",
                    "remoteCandidateId" to "rem_1"
                )
            ),
            RawRtcStatEntry(
                id = "loc_1",
                type = "local-candidate",
                timestampUs = tsUs,
                members = mapOf(
                    "candidateType" to "srflx",
                    "protocol" to "udp",
                    "ip" to "192.168.1.44",
                    "address" to "112.201.44.9"
                )
            ),
            RawRtcStatEntry(
                id = "rem_1",
                type = "remote-candidate",
                timestampUs = tsUs,
                members = mapOf(
                    "candidateType" to "relay",
                    "protocol" to "udp",
                    "ip" to "203.0.113.55"
                )
            ),
            RawRtcStatEntry(
                id = "codec_opus",
                type = "codec",
                timestampUs = tsUs,
                members = mapOf("mimeType" to "audio/opus")
            ),
            RawRtcStatEntry(
                id = "in_audio",
                type = "inbound-rtp",
                timestampUs = tsUs,
                members = mapOf(
                    "kind" to "audio",
                    "codecId" to "codec_opus",
                    "bytesReceived" to audioBytesRx,
                    "packetsReceived" to 1000L,
                    "packetsLost" to 4L,
                    "jitter" to 0.012
                )
            ),
            RawRtcStatEntry(
                id = "out_audio",
                type = "outbound-rtp",
                timestampUs = tsUs,
                members = mapOf(
                    "kind" to "audio",
                    "codecId" to "codec_opus",
                    "bytesSent" to audioBytesTx
                )
            ),
            RawRtcStatEntry(
                id = "in_video",
                type = "inbound-rtp",
                timestampUs = tsUs,
                members = mapOf(
                    "kind" to "video",
                    "bytesReceived" to videoBytesRx,
                    "packetsReceived" to 2000L,
                    "packetsLost" to 11L,
                    "jitter" to 0.014,
                    "frameWidth" to 640,
                    "frameHeight" to 480,
                    "framesPerSecond" to 24.0
                )
            ),
            RawRtcStatEntry(
                id = "out_video",
                type = "outbound-rtp",
                timestampUs = tsUs,
                members = mapOf(
                    "kind" to "video",
                    "bytesSent" to videoBytesTx
                )
            )
        )

        val first = tracker.parseEntries(
            reportTimestampUs = 1_000_000.0,
            entries = buildEntries(1_000_000.0, 10_000L, 10_000L, 50_000L, 40_000L),
            deviceNetwork = mobileNet,
            iceConnectionState = "CONNECTED",
            adaptiveVideoProfile = AdaptiveVideoProfile.HIGH
        )
        assertEquals(68, first.rttMs)
        assertTrue(first.usingTurnRelay)
        assertFalse(first.selectedCandidatePairSummary.contains("192.168"))
        assertFalse(first.selectedCandidatePairSummary.contains("203.0.113"))
        assertTrue(first.selectedCandidatePairSummary.contains("TURN Relay"))

        // Advance 2 seconds: +100,000 bytes sent (~400 kbps), +125,000 bytes received (~500 kbps)
        val second = tracker.parseEntries(
            reportTimestampUs = 3_000_000.0,
            entries = buildEntries(3_000_000.0, 20_000L, 20_000L, 165_000L, 130_000L),
            deviceNetwork = mobileNet,
            iceConnectionState = "CONNECTED",
            adaptiveVideoProfile = AdaptiveVideoProfile.HIGH
        )
        assertEquals(400, second.uploadKbps)
        assertEquals(500, second.downloadKbps)
        assertEquals(640, second.videoWidth)
        assertEquals(480, second.videoHeight)
        assertEquals(24, second.videoFps)
        assertEquals("opus", second.audioCodec)
        assertEquals(ConnectionQualityTier.EXCELLENT, second.mediaQualityTier)
    }

    @Test
    fun adaptiveVideoEvaluator_appliesHysteresisWithoutOscillating() {
        var state = AdaptiveVideoDecisionState(currentProfile = AdaptiveVideoProfile.HIGH)

        // Single poor sample should NOT immediately drop resolution
        state = ConnectionQualityEvaluator.evaluateAdaptiveVideoStep(
            state = state,
            qualityTier = ConnectionQualityTier.POOR,
            rttMs = 380,
            packetLossPercent = 6.0,
            nowMs = 10_000L
        )
        assertEquals(AdaptiveVideoProfile.HIGH, state.currentProfile)

        // Second consecutive poor sample steps video down while preserving call audio
        state = ConnectionQualityEvaluator.evaluateAdaptiveVideoStep(
            state = state,
            qualityTier = ConnectionQualityTier.POOR,
            rttMs = 390,
            packetLossPercent = 6.5,
            nowMs = 12_500L
        )
        assertEquals(AdaptiveVideoProfile.LOW_BANDWIDTH, state.currentProfile)

        // During 8s cooldown, even excellent samples hold steady
        state = ConnectionQualityEvaluator.evaluateAdaptiveVideoStep(
            state = state,
            qualityTier = ConnectionQualityTier.EXCELLENT,
            rttMs = 40,
            packetLossPercent = 0.0,
            nowMs = 15_000L
        )
        assertEquals(AdaptiveVideoProfile.LOW_BANDWIDTH, state.currentProfile)

        // After 3 healthy samples beyond cooldown, upgrades step-by-step
        state = ConnectionQualityEvaluator.evaluateAdaptiveVideoStep(
            state = state,
            qualityTier = ConnectionQualityTier.EXCELLENT,
            rttMs = 42,
            packetLossPercent = 0.0,
            nowMs = 21_000L
        )
        state = ConnectionQualityEvaluator.evaluateAdaptiveVideoStep(
            state = state,
            qualityTier = ConnectionQualityTier.EXCELLENT,
            rttMs = 42,
            packetLossPercent = 0.0,
            nowMs = 23_500L
        )
        assertEquals(AdaptiveVideoProfile.BALANCED, state.currentProfile)
    }

    @Test
    fun smartConnectionMonitor_debouncesNetworkHandoffAndCallViewModelRespectsIceCooldown() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        val handoffs = mutableListOf<DeviceNetworkSnapshot>()
        val monitor = SmartConnectionMonitor(
            context = app,
            scope = backgroundScope,
            handoffDebounceMs = 1_500L,
            onValidatedNetworkHandoff = { handoffs += it }
        )

        monitor.applySnapshot(
            DeviceNetworkSnapshot(
                isNetworkAvailable = true,
                hasValidatedInternet = true,
                transportType = NetworkTransportType.WIFI,
                activeNetworkHandle = 10L
            )
        )
        monitor.applySnapshot(
            DeviceNetworkSnapshot(
                isNetworkAvailable = true,
                hasValidatedInternet = true,
                transportType = NetworkTransportType.MOBILE_DATA,
                activeNetworkHandle = 20L
            )
        )
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(0, handoffs.size)

        advanceTimeBy(600L)
        runCurrent()
        assertEquals(1, handoffs.size)
        assertEquals(NetworkTransportType.MOBILE_DATA, handoffs.first().transportType)

        // Verify CallViewModel ICE refresh cooldown & network recovery
        val fake = FakeMonitorCallDataSource()
        val vm = CallViewModel(
            application = app,
            repository = fake,
            iceReconnectTimeoutMs = 5_000L,
            ioDispatcher = dispatcher
        )
        fake.callSessionsFlow.value = listOf(
            CallSession(
                callId = "call_mon_1",
                callerId = "uid_alice",
                callerName = "Alice",
                calleeId = "uid_me",
                calleeName = "Me",
                participantUids = listOf("uid_alice", "uid_me"),
                callType = "VIDEO",
                status = "RINGING",
                offerSdp = "v=0\r\n"
            )
        )
        runCurrent()

        vm.handleIceConnectionStateChanged(PeerConnection.IceConnectionState.CONNECTED)
        runCurrent()

        vm.handleDeviceNetworkSnapshotChanged(
            DeviceNetworkSnapshot(
                isNetworkAvailable = true,
                hasValidatedInternet = true,
                transportType = NetworkTransportType.MOBILE_DATA,
                activeNetworkHandle = 20L
            )
        )
        assertTrue(vm.triggerSafeIceRefresh(reason = "handoff", nowElapsedMs = 10_000L))
        // Immediate duplicate within 8s cooldown is safely ignored
        assertFalse(vm.triggerSafeIceRefresh(reason = "rapid_retry", nowElapsedMs = 13_000L))
        // After 8s cooldown passes, next refresh is allowed
        assertTrue(vm.triggerSafeIceRefresh(reason = "post_cooldown", nowElapsedMs = 18_500L))

        // Losing internet sets NO_INTERNET, then recovering restores call tier
        vm.handleDeviceNetworkSnapshotChanged(
            DeviceNetworkSnapshot(
                isNetworkAvailable = false,
                hasValidatedInternet = false,
                transportType = NetworkTransportType.NONE
            )
        )
        assertEquals(ConnectionQualityTier.NO_INTERNET, vm.uiState.value.connectionTier)

        vm.handleDeviceNetworkSnapshotChanged(
            DeviceNetworkSnapshot(
                isNetworkAvailable = true,
                hasValidatedInternet = true,
                transportType = NetworkTransportType.WIFI,
                activeNetworkHandle = 30L
            )
        )
        assertEquals(ConnectionQualityTier.GOOD, vm.uiState.value.connectionTier)

        vm.endCurrentCall()
        vm.dismissEndedCall()
        runCurrent()
    }
}
