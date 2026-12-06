package com.example.call

import android.app.Application
import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.CallSession
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.FriendRequest
import com.example.data.model.IceCandidateRecord
import com.example.data.model.NotificationRecord
import com.example.data.model.UserProfile
import com.example.data.repository.SogoDataSource
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.webrtc.PeerConnection
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CallReliabilityTest {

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

    private class FakeCallDataSource(
        var currentUid: String? = "uid_me"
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
    fun declineIncomingCall_withPermissionErrorNotice_preservesErrorMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val fake = FakeCallDataSource(currentUid = "uid_me")
        val vm = CallViewModel(
            application = app,
            repository = fake,
            ioDispatcher = dispatcher
        )

        val incoming = CallSession(
            callId = "call_perm_1",
            callerId = "uid_alice",
            callerName = "Alice",
            calleeId = "uid_me",
            calleeName = "Me",
            participantUids = listOf("uid_alice", "uid_me"),
            callType = "VIDEO",
            status = "RINGING",
            offerSdp = "v=0\r\n"
        )
        fake.callSessionsFlow.value = listOf(incoming)
        runCurrent()
        assertEquals(CallPhase.RINGING_INCOMING, vm.uiState.value.phase)

        val denialMsg = "Camera and microphone permissions are needed to answer a video call."
        vm.declineIncomingCall(errorNotice = denialMsg)
        runCurrent()

        assertEquals(CallPhase.IDLE, vm.uiState.value.phase)
        assertEquals(denialMsg, vm.uiState.value.errorMessage)
        assertTrue(fake.statusUpdates.contains("call_perm_1" to "DECLINED"))
    }

    @Test
    fun incomingCallTimeout_marksMissedCallEndedAndReleasesSession() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val fake = FakeCallDataSource(currentUid = "uid_me")
        val vm = CallViewModel(
            application = app,
            repository = fake,
            outgoingRingTimeoutMs = 200L,
            incomingRingTimeoutMs = 200L,
            connectingTimeoutMs = 200L,
            iceReconnectTimeoutMs = 200L,
            ioDispatcher = dispatcher
        )

        val incoming = CallSession(
            callId = "call_timeout_1",
            callerId = "uid_alice",
            callerName = "Alice",
            calleeId = "uid_me",
            calleeName = "Me",
            participantUids = listOf("uid_alice", "uid_me"),
            callType = "VIDEO",
            status = "RINGING",
            offerSdp = "v=0\r\n"
        )
        fake.callSessionsFlow.value = listOf(incoming)
        runCurrent()
        assertEquals(CallPhase.RINGING_INCOMING, vm.uiState.value.phase)

        advanceTimeBy(250L)
        runCurrent()

        assertEquals(CallPhase.ENDED, vm.uiState.value.phase)
        assertEquals("Missed Call", vm.uiState.value.statusLabel)
        assertTrue(fake.statusUpdates.contains("call_timeout_1" to "ENDED"))
    }

    @Test
    fun iceDisconnectAndNetworkLoss_recoversOnConnectOrEndsOnTimeout() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val fake = FakeCallDataSource(currentUid = "uid_me")
        val vm = CallViewModel(
            application = app,
            repository = fake,
            outgoingRingTimeoutMs = 500L,
            incomingRingTimeoutMs = 500L,
            connectingTimeoutMs = 500L,
            iceReconnectTimeoutMs = 300L,
            ioDispatcher = dispatcher
        )

        val session = CallSession(
            callId = "call_net_1",
            callerId = "uid_alice",
            callerName = "Alice",
            calleeId = "uid_me",
            calleeName = "Me",
            participantUids = listOf("uid_alice", "uid_me"),
            callType = "VIDEO",
            status = "RINGING",
            offerSdp = "v=0\r\n"
        )
        fake.callSessionsFlow.value = listOf(session)
        runCurrent()
        assertEquals(CallPhase.RINGING_INCOMING, vm.uiState.value.phase)

        // Simulate temporary network disconnect -> ICE recovers before timeout
        vm.handleIceConnectionStateChanged(PeerConnection.IceConnectionState.DISCONNECTED)
        runCurrent()
        assertEquals("Reconnecting network...", vm.uiState.value.statusLabel)

        advanceTimeBy(150L)
        vm.handleIceConnectionStateChanged(PeerConnection.IceConnectionState.CONNECTED)
        runCurrent()
        assertEquals(CallPhase.CONNECTED, vm.uiState.value.phase)

        // Advance past original timeout window: call must remain CONNECTED
        advanceTimeBy(300L)
        runCurrent()
        assertEquals(CallPhase.CONNECTED, vm.uiState.value.phase)

        // Now lose connectivity completely until reconnect timeout expires
        vm.handleNetworkAvailabilityChanged(isAvailable = false)
        runCurrent()
        assertTrue(vm.uiState.value.statusLabel.contains("Network lost"))

        advanceTimeBy(350L)
        runCurrent()
        assertEquals(CallPhase.ENDED, vm.uiState.value.phase)
        assertNotNull(vm.uiState.value.errorMessage)
        assertTrue(fake.statusUpdates.contains("call_net_1" to "ENDED"))
    }

    @Test
    fun focusIncomingCallFromNotification_validatesActiveSessionAndRejectsEnded() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val fake = FakeCallDataSource(currentUid = "uid_me")
        val vm = CallViewModel(
            application = app,
            repository = fake,
            ioDispatcher = dispatcher
        )

        val validSession = CallSession(
            callId = "call_notif_ok",
            callerId = "uid_alice",
            callerName = "Alice",
            calleeId = "uid_me",
            calleeName = "Me",
            participantUids = listOf("uid_alice", "uid_me"),
            callType = "VIDEO",
            status = "RINGING",
            offerSdp = "v=0\r\n",
            createdAt = Timestamp(Date())
        )
        fake.fetchedSessionsById["call_notif_ok"] = validSession

        vm.focusIncomingCallFromNotification("call_notif_ok", "uid_alice")
        runCurrent()

        assertEquals(CallPhase.RINGING_INCOMING, vm.uiState.value.phase)
        assertEquals("call_notif_ok", vm.uiState.value.callSession?.callId)

        // Focusing a different call while one is active must warn rather than overwrite
        vm.focusIncomingCallFromNotification("call_other_2", "uid_bob")
        runCurrent()
        assertEquals("call_notif_ok", vm.uiState.value.callSession?.callId)
        assertTrue(vm.uiState.value.errorMessage?.contains("already active") == true)
        vm.clearError()

        // End current call & verify expired/ended notification focus shows clear error
        vm.endCurrentCall()
        vm.dismissEndedCall()
        fake.fetchedSessionsById["call_expired_3"] = validSession.copy(
            callId = "call_expired_3",
            status = "ENDED"
        )
        vm.focusIncomingCallFromNotification("call_expired_3", "uid_alice")
        runCurrent()
        assertEquals(CallPhase.IDLE, vm.uiState.value.phase)
        assertTrue(vm.uiState.value.errorMessage?.contains("ended or expired") == true)
        assertNull(vm.uiState.value.callSession)
    }

    @Test
    fun toggleSpeaker_updatesStateAndRoutesAudioSafelyOnApi35() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val fake = FakeCallDataSource(currentUid = "uid_me")
        val vm = CallViewModel(
            application = app,
            repository = fake,
            ioDispatcher = dispatcher
        )

        val initialSpeaker = vm.uiState.value.isSpeakerOn
        vm.toggleSpeaker()
        assertEquals(!initialSpeaker, vm.uiState.value.isSpeakerOn)

        vm.toggleSpeaker()
        assertEquals(initialSpeaker, vm.uiState.value.isSpeakerOn)
    }

    @Test
    fun requestCallAudioFocus_andRestoreAudioState_acquiresAndReleasesSafely() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val fake = FakeCallDataSource(currentUid = "uid_me")
        val vm = CallViewModel(
            application = app,
            repository = fake,
            ioDispatcher = dispatcher
        )
        val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        vm.requestCallAudioFocus(am)
        assertTrue(vm.hasCallAudioFocus)

        vm.restoreAudioState()
        assertEquals(false, vm.hasCallAudioFocus)
    }
}
