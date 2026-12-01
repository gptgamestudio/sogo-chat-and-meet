package com.example.dating

import com.example.data.model.CallSession
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.DatingLikeRecord
import com.example.data.model.DatingMatchRecord
import com.example.data.model.FriendRequest
import com.example.data.model.IceCandidateRecord
import com.example.data.model.NotificationPreferences
import com.example.data.model.NotificationRecord
import com.example.data.model.UserProfile
import com.example.data.repository.SogoDataSource
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Date

class DatingFakeDataSource(
    var currentUid: String? = "uid_me"
) : SogoDataSource {
    val currentUserFlow = MutableStateFlow<UserProfile?>(null)
    val membersFlow = MutableStateFlow<List<UserProfile>>(emptyList())
    val conversationsFlow = MutableStateFlow<List<Conversation>>(emptyList())
    val messagesFlow = MutableStateFlow<List<ChatMessage>>(emptyList())
    val blockedFlow = MutableStateFlow<Set<String>>(emptySet())
    val notificationsFlow = MutableStateFlow<List<NotificationRecord>>(emptyList())
    val friendRequestsFlow = MutableStateFlow<List<FriendRequest>>(emptyList())
    val callSessionsFlow = MutableStateFlow<List<CallSession>>(emptyList())
    val datingLikesGivenFlow = MutableStateFlow<List<DatingLikeRecord>>(emptyList())
    val datingLikesReceivedFlow = MutableStateFlow<List<DatingLikeRecord>>(emptyList())
    val datingPassIdsFlow = MutableStateFlow<Set<String>>(emptySet())
    val datingMatchesFlow = MutableStateFlow<List<DatingMatchRecord>>(emptyList())
    val notificationPrefsFlow = MutableStateFlow(NotificationPreferences(userId = "uid_me"))

    var olderMessagesPage: List<ChatMessage> = emptyList()
    val unsentMessageIds = mutableListOf<String>()
    val hiddenConversations = mutableListOf<Pair<String, Boolean>>()
    val finishedCalls = mutableListOf<Triple<String, Long, String?>>()
    val unmatchedIds = mutableListOf<String>()
    val passedIds = mutableListOf<String>()
    var savedNotifPrefs: NotificationPreferences? = null
    var savedCallPermission: Pair<String, Boolean>? = null
    var mutualMatchToReturn: DatingMatchRecord? = null
    var createdCallCounter = 0

    override fun getCurrentUserId(): String? = currentUid
    override fun requireUserId(): String = currentUid ?: throw IllegalStateException("Not signed in")
    override fun observeCurrentUserProfile(userId: String): Flow<UserProfile?> = currentUserFlow
    override fun observeMembers(): Flow<List<UserProfile>> = membersFlow
    override suspend fun saveUserProfile(profile: UserProfile) {
        currentUserFlow.value = profile
    }
    override suspend fun updateProfilePhoto(photoUrl: String) = Unit
    override suspend fun updatePresence(isOnline: Boolean, force: Boolean) = Unit
    override fun getConversationIdForUsers(otherUid: String): String = "conv_${currentUid}_$otherUid"
    override fun observeConversations(): Flow<List<Conversation>> = conversationsFlow
    override suspend fun ensureConversationExists(otherUid: String): String = getConversationIdForUsers(otherUid)
    override fun observeMessages(conversationId: String): Flow<List<ChatMessage>> = messagesFlow
    override suspend fun sendMessage(
        conversationId: String,
        receiverId: String,
        content: String,
        type: String,
        mediaUrl: String?
    ) = Unit
    override suspend fun markMessageAsRead(conversationId: String, messageId: String) = Unit
    override suspend fun blockUser(blockedId: String) {
        blockedFlow.value = blockedFlow.value + blockedId
    }
    override fun observeBlockedUserIds(): Flow<Set<String>> = blockedFlow
    override suspend fun reportUser(reportedId: String, reason: String, details: String?) = Unit
    override fun isOwnerCandidateSignedIn(): Boolean = false
    override fun observeNotifications(): Flow<List<NotificationRecord>> = notificationsFlow
    override suspend fun markNotificationAsRead(notificationId: String) = Unit
    override fun getFriendRequestIdForUsers(otherUid: String): String = "fr_${currentUid}_$otherUid"
    override fun observeFriendRequests(): Flow<List<FriendRequest>> = friendRequestsFlow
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
    ): String {
        createdCallCounter += 1
        return "call_$createdCallCounter"
    }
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

    override fun observeDatingLikesGiven(): Flow<List<DatingLikeRecord>> = datingLikesGivenFlow
    override fun observeDatingLikesReceived(): Flow<List<DatingLikeRecord>> = datingLikesReceivedFlow
    override fun observeDatingPassIds(): Flow<Set<String>> = datingPassIdsFlow
    override fun observeDatingMatches(): Flow<List<DatingMatchRecord>> = datingMatchesFlow

    override suspend fun swipeLikeUser(
        targetMember: UserProfile,
        myProfile: UserProfile?,
        isSuperLike: Boolean
    ): DatingMatchRecord? {
        val like = DatingLikeRecord(
            likeId = "dlike_${currentUid}_${targetMember.userId}",
            likerId = currentUid.orEmpty(),
            likedId = targetMember.userId,
            isSuperLike = isSuperLike,
            createdAt = Timestamp(Date())
        )
        datingLikesGivenFlow.value = datingLikesGivenFlow.value + like
        val match = mutualMatchToReturn
        if (match != null) {
            datingMatchesFlow.value = datingMatchesFlow.value + match
        }
        return match
    }

    override suspend fun passDatingUser(targetUid: String) {
        passedIds.add(targetUid)
        datingPassIdsFlow.value = datingPassIdsFlow.value + targetUid
    }

    override suspend fun unmatchDatingUser(matchId: String) {
        unmatchedIds.add(matchId)
        datingMatchesFlow.value = datingMatchesFlow.value.filterNot { it.matchId == matchId }
    }

    override suspend fun updateCallPermissionSettings(callPermission: String, directCallsEnabled: Boolean) {
        savedCallPermission = callPermission to directCallsEnabled
    }

    override fun observeNotificationPreferences(): Flow<NotificationPreferences> = notificationPrefsFlow

    override suspend fun saveNotificationPreferences(preferences: NotificationPreferences) {
        savedNotifPrefs = preferences
        notificationPrefsFlow.value = preferences
    }

    override suspend fun finishCallSession(
        callId: String,
        status: String,
        durationSeconds: Long,
        endedReason: String?
    ) {
        finishedCalls.add(Triple(status, durationSeconds, endedReason))
    }

    override suspend fun loadOlderMessages(
        conversationId: String,
        beforeCreatedAt: Timestamp?,
        pageSize: Long
    ): List<ChatMessage> {
        val cutoff = beforeCreatedAt?.toDate()?.time ?: Long.MAX_VALUE
        return olderMessagesPage.filter {
            val t = it.createdAt?.toDate()?.time ?: 0L
            t < cutoff
        }.take(pageSize.toInt())
    }

    override suspend fun unsendMessage(conversationId: String, messageId: String) {
        unsentMessageIds.add(messageId)
        messagesFlow.value = messagesFlow.value.map { msg ->
            if (msg.messageId == messageId) {
                msg.copy(content = "Message unsent", mediaUrl = null, isDeleted = true)
            } else {
                msg
            }
        }
    }

    override suspend fun hideConversationForMe(conversationId: String) {
        hiddenConversations.add(conversationId to true)
        conversationsFlow.value = conversationsFlow.value.map { conv ->
            if (conv.conversationId == conversationId) {
                conv.copy(hiddenByUid = conv.hiddenByUid + (currentUid.orEmpty() to true))
            } else {
                conv
            }
        }
    }
}
