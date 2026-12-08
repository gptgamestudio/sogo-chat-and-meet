package com.example

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.call.CallPhase
import com.example.call.CallViewModel
import com.example.call.IncomingCallNotificationHelper
import com.example.data.dating.NotificationDeepLinkTarget
import com.example.data.dating.NotificationRouter
import com.example.data.model.CallSession
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.FriendRequest
import com.example.data.model.IceCandidateRecord
import com.example.data.model.NotificationPreferences
import com.example.data.model.NotificationRecord
import com.example.data.model.UserProfile
import com.example.data.repository.SogoDataSource
import com.example.ui.chat.ChatViewModel
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SystemAuditRepairsTest {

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

    private class AuditFakeDataSource(
        private val currentUid: String? = "uid_me"
    ) : SogoDataSource {
        var shouldFailMessageSend: Boolean = false
        val callSessionsFlow = MutableStateFlow<List<CallSession>>(emptyList())
        val messagesFlow = MutableStateFlow<List<ChatMessage>>(emptyList())
        val blockedFlow = MutableStateFlow<Set<String>>(emptySet())
        val renegotiationOffersSent = mutableListOf<Triple<String, String, Long>>()
        val renegotiationAnswersSent = mutableListOf<Pair<String, String>>()

        override fun getCurrentUserId(): String? = currentUid
        override fun requireUserId(): String = currentUid ?: throw IllegalStateException("Not signed in")
        override fun observeCurrentUserProfile(userId: String): Flow<UserProfile?> = MutableStateFlow(null)
        override fun observeMembers(): Flow<List<UserProfile>> = MutableStateFlow(emptyList())
        override suspend fun saveUserProfile(profile: UserProfile) = Unit
        override suspend fun updateProfilePhoto(photoUrl: String) = Unit
        override suspend fun updatePresence(isOnline: Boolean, force: Boolean) = Unit
        override fun getConversationIdForUsers(otherUid: String): String {
            val sorted = listOf(requireUserId(), otherUid).sorted()
            return "conv_${sorted[0]}_${sorted[1]}"
        }
        override fun observeConversations(): Flow<List<Conversation>> = MutableStateFlow(emptyList())
        override suspend fun ensureConversationExists(otherUid: String): String = getConversationIdForUsers(otherUid)
        override fun observeMessages(conversationId: String): Flow<List<ChatMessage>> = messagesFlow
        override suspend fun sendMessage(
            conversationId: String,
            receiverId: String,
            content: String,
            type: String,
            mediaUrl: String?
        ) {
            if (shouldFailMessageSend) {
                throw IllegalStateException("Network send error")
            }
        }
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
        override suspend fun createCallSession(
            callee: UserProfile,
            callerName: String,
            callerPhotoUrl: String?,
            callType: String,
            offerSdp: String
        ): String = "call_123"
        override suspend fun answerCallSession(callId: String, answerSdp: String) = Unit
        override suspend fun updateCallStatus(callId: String, status: String) = Unit
        override suspend fun sendCallRenegotiationOffer(callId: String, offerSdp: String, seq: Long) {
            renegotiationOffersSent += Triple(callId, offerSdp, seq)
        }
        override suspend fun sendCallRenegotiationAnswer(callId: String, answerSdp: String) {
            renegotiationAnswersSent += callId to answerSdp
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
    fun `chat message send failure restores unsent draft and reply target`() = runTest {
        val fakeRepo = AuditFakeDataSource("uid_me").apply {
            shouldFailMessageSend = true
        }
        val chatViewModel = ChatViewModel(app, fakeRepo)
        val partner = UserProfile(userId = "uid_partner", displayName = "Maria", country = "Philippines")
        val replyMsg = ChatMessage(
            messageId = "msg_1",
            conversationId = "conv_uid_me_uid_partner",
            senderId = "uid_partner",
            receiverId = "uid_me",
            content = "Kumusta ka?",
            type = "TEXT"
        )

        chatViewModel.initializeChat(partner)
        advanceUntilIdle()

        chatViewModel.setReplyingToMessage(replyMsg)
        chatViewModel.onInputTextChanged("Still sending this draft")
        chatViewModel.sendTextMessage()
        advanceUntilIdle()

        val state = chatViewModel.uiState.value
        assertEquals("Still sending this draft", state.inputText)
        assertEquals(replyMsg.messageId, state.replyingToMessage?.messageId)
        assertFalse(state.isSending)
        assertEquals("Network send error", state.errorMessage)
    }

    @Test
    fun `notification router opens Private Chat for message alerts and Calls for missed calls`() {
        val msgNotif = NotificationRecord(
            notificationId = "n1",
            userId = "uid_me",
            senderId = "uid_partner",
            title = "Maria",
            body = "Hello!",
            type = "CHAT_MESSAGE",
            data = "conv_uid_me_uid_partner"
        )
        val followerNotif = NotificationRecord(
            notificationId = "n2",
            userId = "uid_me",
            senderId = "uid_partner",
            title = "New Follower",
            body = "Maria followed you",
            type = "NEW_FOLLOWER"
        )
        val missedCallNotif = NotificationRecord(
            notificationId = "n3",
            userId = "uid_me",
            senderId = "uid_partner",
            title = "Missed Call",
            body = "Missed video call",
            type = "MISSED_CALL",
            data = "call_99"
        )

        val msgTarget = NotificationRouter.resolveTarget(msgNotif)
        assertEquals(NotificationDeepLinkTarget.OpenChatPartner("uid_partner"), msgTarget)
        assertTrue(NotificationRouter.shouldOpenChatTab(msgNotif.type))

        val followerTarget = NotificationRouter.resolveTarget(followerNotif)
        assertEquals(NotificationDeepLinkTarget.OpenChatPartner("uid_partner"), followerTarget)
        assertFalse(NotificationRouter.shouldOpenChatTab(followerNotif.type))

        val callTarget = NotificationRouter.resolveTarget(missedCallNotif)
        assertEquals(NotificationDeepLinkTarget.OpenCall(partnerUid = "uid_partner", callId = "call_99"), callTarget)

        val disabledCallPrefs = NotificationPreferences(userId = "uid_me", callsEnabled = false)
        assertFalse(NotificationRouter.isTypeEnabled("MISSED_CALL", disabledCallPrefs))
        assertTrue(NotificationRouter.isTypeEnabled("CHAT_MESSAGE", disabledCallPrefs))
    }

    @Test
    fun `app notification deep link extras parse and clear cleanly`() {
        val intent = Intent(app, MainActivity::class.java).apply {
            putExtra(IncomingCallNotificationHelper.EXTRA_DEEP_LINK_PARTNER_UID, "uid_partner_1")
            putExtra(IncomingCallNotificationHelper.EXTRA_DEEP_LINK_OPEN_CHAT, true)
            putExtra(IncomingCallNotificationHelper.EXTRA_DEEP_LINK_OPEN_CALLS, false)
            putExtra(IncomingCallNotificationHelper.EXTRA_DEEP_LINK_NOTIFICATION_ID, "notif_77")
        }

        val parsed = IncomingCallNotificationHelper.parseAppNotificationTapIntent(intent)
        assertNotNull(parsed)
        assertEquals("uid_partner_1", parsed?.partnerUid)
        assertTrue(parsed?.openChatTab == true)
        assertFalse(parsed?.openCallsHistory == true)
        assertEquals("notif_77", parsed?.notificationId)

        IncomingCallNotificationHelper.clearAppNotificationExtras(intent)
        assertNull(IncomingCallNotificationHelper.parseAppNotificationTapIntent(intent))
    }

    @Test
    fun `caller cancelling ringing incoming call transitions callee to ended cleanly`() = runTest {
        val stdDispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(stdDispatcher)
        val fakeRepo = AuditFakeDataSource("uid_callee")
        val callViewModel = CallViewModel(
            application = app,
            repository = fakeRepo,
            ioDispatcher = stdDispatcher
        )

        val ringingSession = CallSession(
            callId = "call_missed_1",
            callerId = "uid_caller",
            callerName = "Alex",
            calleeId = "uid_callee",
            calleeName = "Me",
            participantUids = listOf("uid_caller", "uid_callee"),
            callType = "VIDEO",
            status = "RINGING",
            offerSdp = "v=0\r\no=- 1 2 IN IP4 127.0.0.1\r\n",
            createdAt = Timestamp(Date())
        )
        fakeRepo.callSessionsFlow.value = listOf(ringingSession)
        testScheduler.runCurrent()
        assertEquals(CallPhase.RINGING_INCOMING, callViewModel.uiState.value.phase)

        fakeRepo.callSessionsFlow.value = listOf(ringingSession.copy(status = "ENDED", endedReason = "CANCELLED"))
        testScheduler.runCurrent()
        assertEquals(CallPhase.ENDED, callViewModel.uiState.value.phase)
    }
}
