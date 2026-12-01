package com.example.dating

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.dating.NotificationDeepLinkTarget
import com.example.data.dating.NotificationRouter
import com.example.data.model.NotificationPreferences
import com.example.data.model.NotificationRecord
import com.example.data.model.UserProfile
import com.example.ui.dashboard.MainDashboardViewModel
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationPreferencesTest {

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
    fun notificationRouter_resolvesExpectedDeepLinkTargets() {
        assertEquals(
            NotificationDeepLinkTarget.OpenLikes,
            NotificationRouter.resolveTarget(NotificationRecord(type = "DATING_LIKE", senderId = "u1"))
        )
        assertEquals(
            NotificationDeepLinkTarget.OpenMatches,
            NotificationRouter.resolveTarget(NotificationRecord(type = "MUTUAL_MATCH", senderId = "u1"))
        )
        assertEquals(
            NotificationDeepLinkTarget.OpenChatPartner("u2"),
            NotificationRouter.resolveTarget(NotificationRecord(type = "CHAT_MESSAGE", senderId = "u2"))
        )
        val callTarget = NotificationRouter.resolveTarget(
            NotificationRecord(type = "INCOMING_CALL", senderId = "u3", data = "call_123")
        )
        assertTrue(callTarget is NotificationDeepLinkTarget.OpenCall)
        assertEquals("call_123", (callTarget as NotificationDeepLinkTarget.OpenCall).callId)
    }

    @Test
    fun dashboardViewModel_filtersNotificationsUsingSavedPreferences() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        val repo = DatingFakeDataSource("uid_me")
        repo.currentUserFlow.value = UserProfile(userId = "uid_me", displayName = "Alex", age = 27)
        repo.notificationsFlow.value = listOf(
            NotificationRecord(notificationId = "n1", type = "CHAT_MESSAGE", senderId = "u2", title = "Msg", body = "Hi"),
            NotificationRecord(notificationId = "n2", type = "DATING_LIKE", senderId = "u3", title = "Like", body = "Liked you"),
            NotificationRecord(notificationId = "n3", type = "MUTUAL_MATCH", senderId = "u4", title = "Match", body = "Matched!")
        )

        val vm = MainDashboardViewModel(app, repo)
        val job = launch { vm.uiState.collect() }
        advanceUntilIdle()
        assertEquals(3, vm.uiState.value.notifications.size)

        vm.saveNotificationPreferences(
            NotificationPreferences(
                userId = "uid_me",
                likesEnabled = false,
                chatMessagesEnabled = true,
                matchesEnabled = true
            )
        )
        advanceUntilIdle()

        assertEquals(listOf("n1", "n3"), vm.uiState.value.notifications.map { it.notificationId })
        assertEquals(false, repo.savedNotifPrefs?.likesEnabled)

        job.cancel()
    }
}
