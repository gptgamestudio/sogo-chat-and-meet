package com.example.dating

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.UserProfile
import com.example.ui.chat.ChatViewModel
import com.example.ui.dashboard.MainDashboardViewModel
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class ChatPaginationAndUnsendTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun chatViewModel_loadsOlderMessagesAndUnsendsOwnMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        val repo = DatingFakeDataSource("uid_me")
        val partner = UserProfile(userId = "uid_bea", displayName = "Bea", age = 25)
        val liveMessages = (1..100).map { i ->
            ChatMessage(
                messageId = "m_live_$i",
                senderId = if (i % 2 == 0) "uid_me" else "uid_bea",
                receiverId = if (i % 2 == 0) "uid_bea" else "uid_me",
                content = "Live message $i",
                createdAt = Timestamp(Date(1_000_000L + i * 1000L))
            )
        }
        val olderMessages = listOf(
            ChatMessage(
                messageId = "m_old_1",
                senderId = "uid_bea",
                receiverId = "uid_me",
                content = "Earlier hello",
                createdAt = Timestamp(Date(500_000L))
            ),
            ChatMessage(
                messageId = "m_live_1", // duplicate across boundary must be deduped
                senderId = "uid_bea",
                receiverId = "uid_me",
                content = "Live message 1",
                createdAt = Timestamp(Date(1_001_000L))
            )
        )
        repo.messagesFlow.value = liveMessages
        repo.olderMessagesPage = olderMessages

        val vm = ChatViewModel(app, repo)
        val job = launch { vm.uiState.collect() }
        vm.initializeChat(partner)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.hasMoreOlderMessages)
        assertEquals(100, vm.uiState.value.messages.size)

        vm.loadOlderMessages()
        advanceUntilIdle()

        assertEquals(101, vm.uiState.value.messages.size)
        assertEquals("m_old_1", vm.uiState.value.messages.first().messageId)
        assertFalse(vm.uiState.value.hasMoreOlderMessages)

        vm.unsendMessage("m_live_2")
        advanceUntilIdle()

        assertEquals(listOf("m_live_2"), repo.unsentMessageIds)
        val unsent = vm.uiState.value.messages.first { it.messageId == "m_live_2" }
        assertTrue(unsent.isDeleted)
        assertEquals("Message unsent", unsent.content)
        assertNull(unsent.mediaUrl)

        job.cancel()
    }

    @Test
    fun dashboardViewModel_hidesArchivedConversationsUntilNewUnreadArrives() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        val repo = DatingFakeDataSource("uid_me")
        val me = UserProfile(userId = "uid_me", displayName = "Alex", age = 27)
        val partner = UserProfile(userId = "uid_bea", displayName = "Bea", age = 25)
        repo.currentUserFlow.value = me
        repo.membersFlow.value = listOf(me, partner)
        repo.conversationsFlow.value = listOf(
            Conversation(
                conversationId = "conv_uid_bea_uid_me",
                participantUids = listOf("uid_bea", "uid_me"),
                lastMessage = "See you soon",
                unreadCountByUid = mapOf("uid_me" to 0L)
            )
        )

        val vm = MainDashboardViewModel(app, repo)
        val job = launch { vm.uiState.collect() }
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.conversations.size)

        vm.hideConversation("conv_uid_bea_uid_me")
        advanceUntilIdle()
        assertEquals(0, vm.uiState.value.conversations.size)

        // New unread message from partner should unhide conversation cleanly
        repo.conversationsFlow.value = listOf(
            Conversation(
                conversationId = "conv_uid_bea_uid_me",
                participantUids = listOf("uid_bea", "uid_me"),
                lastMessage = "Hey again!",
                unreadCountByUid = mapOf("uid_me" to 1L),
                hiddenByUid = mapOf("uid_me" to true)
            )
        )
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.conversations.size)

        job.cancel()
    }
}
