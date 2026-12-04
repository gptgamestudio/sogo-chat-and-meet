package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.MessageTranslationService
import com.example.data.dating.NotificationDeepLinkTarget
import com.example.data.dating.NotificationRouter
import com.example.data.model.ActivityComment
import com.example.data.model.ActivityPost
import com.example.data.model.CallSession
import com.example.data.model.ChatMessage
import com.example.data.model.CommunityGroup
import com.example.data.model.Conversation
import com.example.data.model.FriendRequest
import com.example.data.model.IceCandidateRecord
import com.example.data.model.NotificationPreferences
import com.example.data.model.NotificationRecord
import com.example.data.model.StoryRecord
import com.example.data.model.UserProfile
import com.example.data.preferences.AppPreferencesStore
import com.example.data.repository.SogoDataSource
import com.example.ui.chat.ChatViewModel
import com.example.ui.dashboard.MainDashboardViewModel
import com.example.ui.localization.languageMatchTokens
import com.example.ui.localization.resolveSogoStrings
import com.example.ui.theme.ThemeMode
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
class GlobalPlatformUpgradeTest {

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

    private class FakeGlobalDataSource(
        var currentUid: String? = "uid_me"
    ) : SogoDataSource {
        val currentUserProfileFlow = MutableStateFlow<UserProfile?>(null)
        val membersFlow = MutableStateFlow<List<UserProfile>>(emptyList())
        val conversationsFlow = MutableStateFlow<List<Conversation>>(emptyList())
        val conversationsById = mutableMapOf<String, MutableStateFlow<Conversation?>>()
        val messagesByConversation = mutableMapOf<String, MutableStateFlow<List<ChatMessage>>>()
        val blockedIdsFlow = MutableStateFlow<Set<String>>(emptySet())
        val myBlockedIdsFlow = MutableStateFlow<Set<String>>(emptySet())
        val friendRequestsFlow = MutableStateFlow<List<FriendRequest>>(emptyList())
        val notificationsFlow = MutableStateFlow<List<NotificationRecord>>(emptyList())
        val activityPostsFlow = MutableStateFlow<List<ActivityPost>>(emptyList())
        val storiesFlow = MutableStateFlow<List<StoryRecord>>(emptyList())
        val groupsFlow = MutableStateFlow<List<CommunityGroup>>(emptyList())
        val myGroupIdsFlow = MutableStateFlow<Set<String>>(emptySet())
        val followerIdsFlow = MutableStateFlow<Set<String>>(emptySet())
        val followingIdsFlow = MutableStateFlow<Set<String>>(emptySet())
        val favoriteIdsFlow = MutableStateFlow<Set<String>>(emptySet())

        val sentReplyMessages = mutableListOf<ChatMessage>()
        val messageRequestResponses = mutableListOf<Pair<String, Boolean>>()
        val storyViewsRecorded = mutableListOf<String>()
        val storyReactionsRecorded = mutableListOf<Pair<String, String>>()
        val storyRepliesSent = mutableListOf<Pair<String, String>>()
        val commentRepliesRecorded = mutableListOf<Triple<String, String?, String>>()
        val languagePrivacyUpdates = mutableListOf<List<String>>()
        val activityStatusUpdates = mutableListOf<String?>()

        override fun getCurrentUserId(): String? = currentUid
        override fun requireUserId(): String = currentUid ?: throw IllegalStateException("No user")
        override fun observeCurrentUserProfile(userId: String): Flow<UserProfile?> = currentUserProfileFlow
        override fun observeMembers(): Flow<List<UserProfile>> = membersFlow
        override suspend fun saveUserProfile(profile: UserProfile) {
            currentUserProfileFlow.value = profile
        }
        override suspend fun updateProfilePhoto(photoUrl: String) = Unit
        override suspend fun updatePresence(isOnline: Boolean, force: Boolean) = Unit
        override fun getConversationIdForUsers(otherUid: String): String {
            val uid = requireUserId()
            val sorted = listOf(uid, otherUid).sorted()
            return "conv_${sorted[0]}_${sorted[1]}"
        }
        override fun observeConversations(): Flow<List<Conversation>> = conversationsFlow
        override fun observeConversation(conversationId: String): Flow<Conversation?> =
            conversationsById.getOrPut(conversationId) { MutableStateFlow(null) }
        override suspend fun ensureConversationExists(otherUid: String): String =
            getConversationIdForUsers(otherUid)
        override fun observeMessages(conversationId: String): Flow<List<ChatMessage>> =
            messagesByConversation.getOrPut(conversationId) { MutableStateFlow(emptyList()) }
        override suspend fun sendMessage(
            conversationId: String,
            receiverId: String,
            content: String,
            type: String,
            mediaUrl: String?
        ) {
            sentReplyMessages += ChatMessage(
                messageId = "msg_${sentReplyMessages.size + 1}",
                conversationId = conversationId,
                senderId = requireUserId(),
                receiverId = receiverId,
                content = content,
                type = type,
                mediaUrl = mediaUrl
            )
        }
        override suspend fun sendReplyMessage(
            conversationId: String,
            receiverId: String,
            content: String,
            type: String,
            mediaUrl: String?,
            replyToMessageId: String?,
            replyToSenderName: String?,
            replyToContent: String?
        ) {
            sentReplyMessages += ChatMessage(
                messageId = "msg_${sentReplyMessages.size + 1}",
                conversationId = conversationId,
                senderId = requireUserId(),
                receiverId = receiverId,
                content = content,
                type = type,
                mediaUrl = mediaUrl,
                replyToMessageId = replyToMessageId,
                replyToSenderName = replyToSenderName,
                replyToContent = replyToContent
            )
        }
        override suspend fun respondToMessageRequest(conversationId: String, accept: Boolean) {
            messageRequestResponses += conversationId to accept
            val status = if (accept) "ACCEPTED" else "DECLINED"
            conversationsFlow.value = conversationsFlow.value.map { conv ->
                if (conv.conversationId == conversationId) conv.copy(requestStatus = status) else conv
            }
            conversationsById[conversationId]?.value =
                conversationsById[conversationId]?.value?.copy(requestStatus = status)
        }
        override suspend fun markMessageAsRead(conversationId: String, messageId: String) = Unit
        override suspend fun blockUser(blockedId: String) {
            blockedIdsFlow.value = blockedIdsFlow.value + blockedId
            myBlockedIdsFlow.value = myBlockedIdsFlow.value + blockedId
        }
        override fun observeBlockedUserIds(): Flow<Set<String>> = blockedIdsFlow
        override fun observeMyBlockedUserIds(): Flow<Set<String>> = myBlockedIdsFlow
        override suspend fun reportUser(reportedId: String, reason: String, details: String?) = Unit
        override fun observeNotifications(): Flow<List<NotificationRecord>> = notificationsFlow
        override suspend fun markNotificationAsRead(notificationId: String) = Unit
        override fun getFriendRequestIdForUsers(otherUid: String): String = "fr_$otherUid"
        override fun observeFriendRequests(): Flow<List<FriendRequest>> = friendRequestsFlow
        override suspend fun sendFriendRequest(targetUid: String) = Unit
        override suspend fun acceptFriendRequest(requestId: String) = Unit
        override suspend fun removeFriendOrRequest(otherUid: String) = Unit
        override fun observeCallSessions(): Flow<List<CallSession>> = MutableStateFlow(emptyList())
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

        override fun observeFollowerIds(): Flow<Set<String>> = followerIdsFlow
        override fun observeFollowingIds(): Flow<Set<String>> = followingIdsFlow
        override fun observeFavoriteIds(): Flow<Set<String>> = favoriteIdsFlow
        override fun observeActivityPosts(): Flow<List<ActivityPost>> = activityPostsFlow
        override fun observeStories(): Flow<List<StoryRecord>> = storiesFlow
        override fun observeCommunityGroups(): Flow<List<CommunityGroup>> = groupsFlow
        override fun observeMyGroupIds(): Flow<Set<String>> = myGroupIdsFlow

        override suspend fun createActivityPostInGroup(
            authorProfile: UserProfile?,
            content: String,
            moodEmoji: String,
            activityTag: String,
            imageUrl: String?,
            groupId: String?,
            groupName: String?
        ): String {
            val postId = "post_${activityPostsFlow.value.size + 1}"
            activityPostsFlow.value = activityPostsFlow.value + ActivityPost(
                postId = postId,
                authorId = requireUserId(),
                authorName = authorProfile?.displayName ?: "Me",
                content = content,
                moodEmoji = moodEmoji,
                activityTag = activityTag,
                groupId = groupId,
                groupName = groupName
            )
            return postId
        }

        override suspend fun replyToActivityComment(
            postId: String,
            authorProfile: UserProfile?,
            content: String,
            parentCommentId: String?,
            replyToAuthorName: String?,
            parentCommentAuthorId: String?
        ) {
            commentRepliesRecorded += Triple(postId, parentCommentId, content)
        }

        override suspend fun createStory(
            authorProfile: UserProfile?,
            text: String,
            mediaUrl: String?,
            backgroundHex: String,
            privacy: String
        ): String {
            val id = "story_${storiesFlow.value.size + 1}"
            val future = Timestamp(Date(System.currentTimeMillis() + 86_400_000L))
            storiesFlow.value = storiesFlow.value + StoryRecord(
                storyId = id,
                authorId = requireUserId(),
                authorName = authorProfile?.displayName ?: "Me",
                text = text,
                mediaUrl = mediaUrl,
                backgroundHex = backgroundHex,
                privacy = privacy,
                createdAt = Timestamp.now(),
                expiresAt = future
            )
            return id
        }

        override suspend fun markStoryViewed(storyId: String) {
            storyViewsRecorded += storyId
        }

        override suspend fun reactToStory(storyId: String, emoji: String, authorId: String) {
            storyReactionsRecorded += storyId to emoji
        }

        override suspend fun deleteStory(storyId: String) {
            storiesFlow.value = storiesFlow.value.filterNot { it.storyId == storyId }
        }

        override suspend fun replyToStory(story: StoryRecord, myProfile: UserProfile?, messageText: String) {
            storyRepliesSent += story.storyId to messageText
        }

        override suspend fun createCommunityGroup(
            authorProfile: UserProfile?,
            name: String,
            description: String,
            category: String,
            language: String,
            countryScope: String,
            coverEmoji: String
        ): String {
            val id = "grp_${groupsFlow.value.size + 1}"
            groupsFlow.value = groupsFlow.value + CommunityGroup(
                groupId = id,
                name = name,
                description = description,
                category = category,
                language = language,
                countryScope = countryScope,
                coverEmoji = coverEmoji,
                creatorId = requireUserId()
            )
            myGroupIdsFlow.value = myGroupIdsFlow.value + id
            return id
        }

        override suspend fun toggleGroupMembership(groupId: String, currentlyJoined: Boolean) {
            myGroupIdsFlow.value = if (currentlyJoined) {
                myGroupIdsFlow.value - groupId
            } else {
                myGroupIdsFlow.value + groupId
            }
        }

        override suspend fun updateLanguageAndPrivacySettings(
            languages: List<String>,
            preferredLanguage: String,
            activityStatus: String?,
            profilePrivacy: String,
            storyPrivacy: String,
            messageRequestMode: String
        ) {
            languagePrivacyUpdates += languages
            currentUserProfileFlow.value = currentUserProfileFlow.value?.copy(
                languages = languages,
                preferredLanguage = preferredLanguage,
                activityStatus = activityStatus,
                profilePrivacy = profilePrivacy,
                storyPrivacy = storyPrivacy,
                messageRequestMode = messageRequestMode
            )
        }

        override suspend fun updateActivityStatus(status: String?) {
            activityStatusUpdates += status
            currentUserProfileFlow.value = currentUserProfileFlow.value?.copy(activityStatus = status)
        }
    }

    @Test
    fun appPreferencesStore_persistsThemeModeAndUiLanguageCode() = runTest {
        val store = AppPreferencesStore(app)
        store.setThemeMode(ThemeMode.LIGHT)
        store.setUiLanguageCode("ja")
        assertEquals(ThemeMode.LIGHT, store.themeMode.first())
        assertEquals("ja", store.uiLanguageCode.first())
    }

    @Test
    fun localization_resolvesAllSupportedLanguagesAndLanguageTokens() {
        val codes = listOf("en", "fil", "es", "ja", "ko", "zh", "fr", "ar")
        codes.forEach { code ->
            val strings = resolveSogoStrings(code)
            assertEquals(code, strings.code)
            assertTrue(strings.navHome.isNotBlank())
            assertTrue(strings.translateMessage.isNotBlank())
        }
        assertEquals("en", resolveSogoStrings("unknown_code").code)

        val filTokens = languageMatchTokens("fil")
        assertTrue(filTokens.contains("tagalog"))
        assertTrue(filTokens.contains("filipino"))
        assertTrue(filTokens.contains("tl"))
    }

    @Test
    fun dashboardViewModel_filtersByLanguageAndGlobalDiscoveryModes() = runTest {
        val fake = FakeGlobalDataSource("uid_me")
        val nowMs = System.currentTimeMillis()
        fake.currentUserProfileFlow.value = UserProfile(
            userId = "uid_me",
            displayName = "Alex",
            age = 26,
            country = "Philippines",
            interests = listOf("Music", "Travel"),
            languages = listOf("English", "Japanese")
        )
        fake.membersFlow.value = listOf(
            UserProfile(
                userId = "uid_jp",
                displayName = "Hana",
                age = 25,
                country = "Japan",
                isOnline = true,
                languages = listOf("Japanese", "English"),
                interests = listOf("Music"),
                lastActive = Timestamp(Date(nowMs - 10_000L)),
                createdAt = Timestamp(Date(nowMs - 2 * 86_400_000L))
            ),
            UserProfile(
                userId = "uid_es",
                displayName = "Mateo",
                age = 29,
                country = "Spain",
                isOnline = false,
                languages = listOf("Spanish"),
                interests = listOf("Cooking"),
                lastActive = Timestamp(Date(nowMs - 48L * 3_600_000L)),
                createdAt = Timestamp(Date(nowMs - 20 * 86_400_000L))
            )
        )

        val vm = MainDashboardViewModel(app, fake)
        val collectJob = launch { vm.uiState.collect() }
        advanceUntilIdle()

        // Language filter
        vm.setLanguageFilter("Japanese")
        advanceUntilIdle()
        assertEquals(listOf("uid_jp"), vm.uiState.value.filteredMembers.map { it.userId })

        // Reset and test NEW_MEMBERS discovery mode (newest createdAt first)
        vm.setLanguageFilter("ALL")
        vm.setDiscoveryMode("NEW_MEMBERS")
        advanceUntilIdle()
        assertEquals(listOf("uid_jp", "uid_es"), vm.uiState.value.filteredMembers.map { it.userId })

        // Test RECENTLY_ACTIVE discovery mode (within 24h)
        vm.setDiscoveryMode("RECENTLY_ACTIVE")
        advanceUntilIdle()
        assertEquals(listOf("uid_jp"), vm.uiState.value.filteredMembers.map { it.userId })

        // Test ONLINE discovery mode
        vm.setDiscoveryMode("ONLINE")
        advanceUntilIdle()
        assertEquals(listOf("uid_jp"), vm.uiState.value.filteredMembers.map { it.userId })

        collectJob.cancel()
    }

    @Test
    fun dashboardViewModel_storiesGroupsTrendingAndMessageRequestsWork() = runTest {
        val fake = FakeGlobalDataSource("uid_me")
        fake.currentUserProfileFlow.value = UserProfile(
            userId = "uid_me",
            displayName = "Alex",
            age = 26,
            storyPrivacy = "FRIENDS"
        )
        val nowMs = System.currentTimeMillis()
        fake.storiesFlow.value = listOf(
            StoryRecord(
                storyId = "s_expired",
                authorId = "uid_other",
                text = "Expired",
                privacy = "PUBLIC",
                expiresAt = Timestamp(Date(nowMs - 1_000L))
            ),
            StoryRecord(
                storyId = "s_only_me",
                authorId = "uid_other",
                text = "Private",
                privacy = "ONLY_ME",
                expiresAt = Timestamp(Date(nowMs + 50_000L))
            ),
            StoryRecord(
                storyId = "s_public",
                authorId = "uid_other",
                text = "Hello World",
                privacy = "PUBLIC",
                expiresAt = Timestamp(Date(nowMs + 50_000L))
            )
        )
        fake.activityPostsFlow.value = listOf(
            ActivityPost(
                postId = "p_low",
                authorId = "uid_other",
                content = "Quiet post",
                totalReactions = 1L,
                commentCount = 0L,
                shareCount = 0L,
                groupId = "grp_1",
                createdAt = Timestamp(Date(nowMs - 1_000L))
            ),
            ActivityPost(
                postId = "p_hot",
                authorId = "uid_other",
                content = "Trending post",
                totalReactions = 25L,
                commentCount = 10L,
                shareCount = 4L,
                groupId = "grp_1",
                createdAt = Timestamp(Date(nowMs - 5_000L))
            )
        )
        fake.conversationsFlow.value = listOf(
            Conversation(
                conversationId = "conv_req_1",
                participantUids = listOf("uid_me", "uid_stranger"),
                requestStatus = "PENDING",
                requestedByUid = "uid_stranger",
                lastMessage = "Hi from Tokyo!"
            )
        )
        fake.followerIdsFlow.value = setOf("uid_f1", "uid_f2")

        val vm = MainDashboardViewModel(app, fake)
        val collectJob = launch { vm.uiState.collect() }
        advanceUntilIdle()

        // Active story privacy + expiry filter
        assertEquals(listOf("s_public"), vm.uiState.value.stories.map { it.storyId })
        assertEquals(setOf("uid_f1", "uid_f2"), vm.uiState.value.followerIds)
        assertEquals(1, vm.uiState.value.incomingMessageRequestsCount)

        // Trending sort puts p_hot first
        vm.setSelectedGroupId("grp_1")
        vm.setActivitySortMode("TRENDING")
        advanceUntilIdle()
        assertEquals(listOf("p_hot", "p_low"), vm.uiState.value.filteredActivityPosts.map { it.postId })

        // Create & join community group + story + comment reply
        vm.createCommunityGroup("Language Club", "Practice daily", "Language Exchange", "Japanese", "Global", "🌏")
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.communityGroups.size)

        vm.createStory("Live from Manila", privacy = "PUBLIC")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.stories.any { it.text == "Live from Manila" })

        vm.replyToActivityComment("p_hot", "Awesome!", "c1", "Hana", "uid_other")
        advanceUntilIdle()
        assertEquals(1, fake.commentRepliesRecorded.size)

        vm.respondToMessageRequest("conv_req_1", accept = true)
        advanceUntilIdle()
        assertEquals(listOf("conv_req_1" to true), fake.messageRequestResponses)
        assertEquals(0, vm.uiState.value.incomingMessageRequestsCount)

        vm.updateLanguageAndPrivacySettings(
            languages = listOf("English", "Korean"),
            preferredLanguage = "ko",
            activityStatus = "☕ Studying Korean",
            profilePrivacy = "FRIENDS_ONLY",
            storyPrivacy = "PUBLIC",
            messageRequestMode = "FRIENDS_AND_MATCHES_DIRECT"
        )
        advanceUntilIdle()
        assertEquals("FRIENDS_ONLY", vm.uiState.value.currentUserProfile?.profilePrivacy)
        assertEquals("☕ Studying Korean", vm.uiState.value.currentUserProfile?.activityStatus)

        collectJob.cancel()
    }

    @Test
    fun notificationRouter_handlesFollowerAndCommunityTypes() {
        val followerNotif = NotificationRecord(
            notificationId = "n1",
            userId = "uid_me",
            senderId = "uid_follower",
            type = "NEW_FOLLOWER"
        )
        val replyNotif = NotificationRecord(
            notificationId = "n2",
            userId = "uid_me",
            senderId = "uid_replier",
            type = "COMMENT_REPLY"
        )
        assertEquals(
            NotificationDeepLinkTarget.OpenChatPartner("uid_follower"),
            NotificationRouter.resolveTarget(followerNotif)
        )
        assertEquals(
            NotificationDeepLinkTarget.OpenChatPartner("uid_replier"),
            NotificationRouter.resolveTarget(replyNotif)
        )

        val prefsDisabled = NotificationPreferences(followersEnabled = false, communityActivityEnabled = false)
        assertFalse(NotificationRouter.isTypeEnabled("NEW_FOLLOWER", prefsDisabled))
        assertFalse(NotificationRouter.isTypeEnabled("COMMUNITY_ACTIVITY", prefsDisabled))
        assertFalse(NotificationRouter.isTypeEnabled("STORY_REPLY", prefsDisabled))
    }

    @Test
    fun chatViewModel_supportsTranslationReplySearchAndMessageRequests() = runTest {
        val fakeRepo = FakeGlobalDataSource("uid_me")
        val convId = fakeRepo.getConversationIdForUsers("uid_partner")
        fakeRepo.conversationsById[convId] = MutableStateFlow(
            Conversation(
                conversationId = convId,
                participantUids = listOf("uid_me", "uid_partner"),
                requestStatus = "PENDING",
                requestedByUid = "uid_partner"
            )
        )
        val partnerMsg = ChatMessage(
            messageId = "m_partner_1",
            conversationId = convId,
            senderId = "uid_partner",
            receiverId = "uid_me",
            content = "Ohayou gozaimasu!"
        )
        fakeRepo.messagesByConversation[convId] = MutableStateFlow(listOf(partnerMsg))

        var shouldFailTranslation = false
        val fakeTranslator = object : MessageTranslationService {
            override suspend fun translateMessage(text: String, targetLanguageCode: String): Result<String> {
                return if (shouldFailTranslation) {
                    Result.failure(Exception("Simulated network timeout"))
                } else {
                    Result.success("Good morning! ($targetLanguageCode)")
                }
            }
        }

        val chatVm = ChatViewModel(app, fakeRepo, fakeTranslator)
        chatVm.initializeChat(UserProfile(userId = "uid_partner", displayName = "Kenji"))
        advanceUntilIdle()

        // Accept incoming message request
        chatVm.acceptMessageRequest()
        advanceUntilIdle()
        assertEquals(listOf(convId to true), fakeRepo.messageRequestResponses)

        // Quoted reply
        chatVm.setReplyingToMessage(partnerMsg)
        chatVm.onInputTextChanged("Good morning Kenji!")
        chatVm.sendTextMessage()
        advanceUntilIdle()
        assertNotNull(fakeRepo.sentReplyMessages.firstOrNull())
        assertEquals("m_partner_1", fakeRepo.sentReplyMessages.first().replyToMessageId)
        assertNull(chatVm.uiState.value.replyingToMessage)

        // Search filter state
        chatVm.updateMessageSearchQuery("Ohayou")
        assertEquals("Ohayou", chatVm.uiState.value.messageSearchQuery)

        // Translation success + hide
        chatVm.translateMessage("m_partner_1", partnerMsg.content, "en")
        advanceUntilIdle()
        assertEquals("Good morning! (en)", chatVm.uiState.value.translatedMessagesById["m_partner_1"])
        chatVm.clearTranslatedMessage("m_partner_1")
        assertFalse(chatVm.uiState.value.translatedMessagesById.containsKey("m_partner_1"))

        // Translation failure
        shouldFailTranslation = true
        chatVm.translateMessage("m_partner_1", partnerMsg.content, "es")
        advanceUntilIdle()
        assertEquals("Simulated network timeout", chatVm.uiState.value.translationErrorsById["m_partner_1"])
    }
}
