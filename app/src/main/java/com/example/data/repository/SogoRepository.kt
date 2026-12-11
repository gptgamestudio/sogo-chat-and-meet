package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.dating.CallEligibilityResult
import com.example.data.dating.CallPermissionEvaluator
import com.example.data.dating.CallPermissionMode
import com.example.data.model.ActivityComment
import com.example.data.model.ActivityPost
import com.example.data.model.BlockRecord
import com.example.data.model.CallSession
import com.example.data.model.ChatMessage
import com.example.data.model.CommunityGroup
import com.example.data.model.Conversation
import com.example.data.model.DatingLikeRecord
import com.example.data.model.DatingMatchRecord
import com.example.data.model.FavoriteRecord
import com.example.data.model.FollowRecord
import com.example.data.model.FriendRequest
import com.example.data.model.FriendStatus
import com.example.data.model.GalleryPhoto
import com.example.data.model.GroupMembership
import com.example.data.model.IceCandidateRecord
import com.example.data.model.NotificationPreferences
import com.example.data.model.NotificationRecord
import com.example.data.model.ProfileLikeRecord
import com.example.data.model.ProfileVisitorRecord
import com.example.data.model.StoryRecord
import com.example.data.model.UserProfile
import com.example.data.util.OperationType
import com.example.data.util.handleFirestoreError
import com.example.ui.auth.isGoogleAuthenticatedUser
import com.example.ui.common.SogoEmojiTextHelper
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class RecentLoginRequiredException(
    message: String = "Please reauthenticate with Google to confirm account deletion."
) : Exception(message)

interface SogoDataSource {
    fun getCurrentUserId(): String?
    fun requireUserId(): String
    fun observeCurrentUserProfile(userId: String): Flow<UserProfile?>
    fun observeMembers(): Flow<List<UserProfile>>
    suspend fun refreshMembers(force: Boolean = false) {}
    suspend fun loadMoreMembers(): Boolean = false
    suspend fun fetchUsersByIds(userIds: List<String>): List<UserProfile> = emptyList()
    suspend fun boostMyProfile() {}
    suspend fun saveUserProfile(profile: UserProfile)
    suspend fun updateProfilePhoto(photoUrl: String)
    suspend fun updateCoverPhoto(photoUrl: String) {}
    suspend fun updateDatingPreferencesAndPrivacy(
        username: String?,
        hobbies: List<String>,
        lookingFor: String?,
        preferredGender: String,
        preferredMinAge: Int,
        preferredMaxAge: Int,
        preferredCountry: String,
        hideFromDiscovery: Boolean,
        hideOnlineStatus: Boolean,
        hideAge: Boolean,
        hideLocation: Boolean,
        relationshipStatus: String? = null
    ) {}
    suspend fun updatePresence(isOnline: Boolean, force: Boolean = false)
    fun getConversationIdForUsers(otherUid: String): String
    fun observeConversations(): Flow<List<Conversation>>
    fun observeConversation(conversationId: String): Flow<Conversation?> = emptyFlow()
    suspend fun ensureConversationExists(otherUid: String): String
    fun observeMessages(conversationId: String): Flow<List<ChatMessage>>
    suspend fun sendMessage(
        conversationId: String,
        receiverId: String,
        content: String,
        type: String = "TEXT",
        mediaUrl: String? = null
    )
    suspend fun sendReplyMessage(
        conversationId: String,
        receiverId: String,
        content: String,
        type: String = "TEXT",
        mediaUrl: String? = null,
        replyToMessageId: String? = null,
        replyToSenderName: String? = null,
        replyToContent: String? = null
    ) {
        sendMessage(conversationId, receiverId, content, type, mediaUrl)
    }
    suspend fun respondToMessageRequest(conversationId: String, accept: Boolean) {}
    suspend fun markMessageAsRead(conversationId: String, messageId: String)
    suspend fun markConversationRead(conversationId: String) {}
    suspend fun setTypingStatus(conversationId: String, isTyping: Boolean) {}
    suspend fun blockUser(blockedId: String)
    suspend fun unblockUser(blockedId: String) {}
    fun observeBlockedUserIds(): Flow<Set<String>>
    fun observeMyBlockedUserIds(): Flow<Set<String>> = emptyFlow()
    suspend fun reportUser(reportedId: String, reason: String, details: String?)
    suspend fun reportChatContent(
        conversationId: String,
        message: ChatMessage,
        reason: String,
        details: String?
    ) {}
    fun isOwnerCandidateSignedIn(): Boolean = false
    fun observeNotifications(): Flow<List<NotificationRecord>>
    suspend fun markNotificationAsRead(notificationId: String)
    suspend fun markAllNotificationsAsRead() {}

    // --- Gallery Photos & Social Connections ---
    fun observeGalleryPhotos(userId: String): Flow<List<GalleryPhoto>> = emptyFlow()
    suspend fun addGalleryPhoto(photoUrl: String, caption: String? = null): String = ""
    suspend fun deleteGalleryPhoto(photoId: String) {}
    fun observeFollowingIds(): Flow<Set<String>> = emptyFlow()
    fun observeFollowerIds(): Flow<Set<String>> = emptyFlow()
    suspend fun toggleFollow(targetUid: String, currentlyFollowing: Boolean) {}
    suspend fun updateLanguageAndPrivacySettings(
        languages: List<String>,
        preferredLanguage: String,
        activityStatus: String?,
        profilePrivacy: String,
        storyPrivacy: String,
        messageRequestMode: String
    ) {}
    suspend fun updateActivityStatus(status: String?) {}
    fun observeFavoriteIds(): Flow<Set<String>> = emptyFlow()
    suspend fun toggleFavorite(targetUid: String, currentlyFavorited: Boolean) {}
    fun observeProfileLikesReceived(): Flow<List<ProfileLikeRecord>> = emptyFlow()
    fun observeProfileLikesGiven(): Flow<Set<String>> = emptyFlow()
    suspend fun toggleProfileLike(targetMember: UserProfile, myProfile: UserProfile?, currentlyLiked: Boolean) {}
    fun observeProfileVisitors(): Flow<List<ProfileVisitorRecord>> = emptyFlow()
    suspend fun recordProfileVisit(targetUid: String, myProfile: UserProfile?) {}
    suspend fun sendSayHi(targetMember: UserProfile, myProfile: UserProfile?) {}

    // --- Friend Requests & Friends ---
    fun getFriendRequestIdForUsers(otherUid: String): String
    fun observeFriendRequests(): Flow<List<FriendRequest>>
    suspend fun sendFriendRequest(targetUid: String)
    suspend fun acceptFriendRequest(requestId: String)
    suspend fun removeFriendOrRequest(otherUid: String)

    // --- Free Audio & Video Call Signaling ---
    fun observeCallSessions(): Flow<List<CallSession>>
    suspend fun fetchCallSessionById(callId: String): CallSession? = null
    suspend fun createCallSession(
        callee: UserProfile,
        callerName: String,
        callerPhotoUrl: String?,
        callType: String,
        offerSdp: String
    ): String
    suspend fun answerCallSession(callId: String, answerSdp: String)
    suspend fun updateCallStatus(callId: String, status: String)
    suspend fun addIceCandidate(
        callId: String,
        participantUids: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    )
    fun observeIceCandidates(callId: String): Flow<List<IceCandidateRecord>>

    // --- FCM Device Token Sync (Owner-only private subcollection) ---
    suspend fun saveFcmToken(token: String) {}
    suspend fun removeFcmToken(token: String) {}

    // --- Everyday Activities Community Feed, Photo Upload, Comments, Shares & Emoji Reactions ---
    fun observeActivityPosts(): Flow<List<ActivityPost>> = emptyFlow()
    suspend fun refreshActivityPosts(force: Boolean = false) {}
    fun observeMyActivityReactions(): Flow<Map<String, String>> = emptyFlow()
    suspend fun createActivityPost(
        authorProfile: UserProfile?,
        content: String,
        moodEmoji: String,
        activityTag: String,
        imageUrl: String? = null
    ): String = ""
    suspend fun createActivityPostInGroup(
        authorProfile: UserProfile?,
        content: String,
        moodEmoji: String,
        activityTag: String,
        imageUrl: String? = null,
        groupId: String? = null,
        groupName: String? = null
    ): String = createActivityPost(authorProfile, content, moodEmoji, activityTag, imageUrl)
    suspend fun toggleActivityLike(postId: String) {}
    suspend fun toggleActivityReaction(postId: String, emoji: String) {}
    suspend fun deleteActivityPost(postId: String) {}
    fun observeActivityComments(postId: String): Flow<List<ActivityComment>> = emptyFlow()
    suspend fun addActivityComment(postId: String, authorProfile: UserProfile?, content: String) {}
    suspend fun replyToActivityComment(
        postId: String,
        authorProfile: UserProfile?,
        content: String,
        parentCommentId: String? = null,
        replyToAuthorName: String? = null,
        parentCommentAuthorId: String? = null
    ) {
        addActivityComment(postId, authorProfile, content)
    }
    suspend fun deleteActivityComment(postId: String, commentId: String) {}
    suspend fun shareActivityPost(postId: String) {}
    suspend fun reportActivityPost(post: ActivityPost, reason: String, details: String?) {}
    suspend fun toggleChatMessageReaction(conversationId: String, messageId: String, emoji: String) {}

    // --- 24h Ephemeral Stories & Community Groups ---
    fun observeStories(): Flow<List<StoryRecord>> = emptyFlow()
    suspend fun refreshStories() {}
    suspend fun createStory(
        authorProfile: UserProfile?,
        text: String,
        mediaUrl: String? = null,
        backgroundHex: String = "#9E1B32",
        privacy: String = "FRIENDS"
    ): String = ""
    suspend fun markStoryViewed(storyId: String) {}
    suspend fun reactToStory(storyId: String, emoji: String, authorId: String) {}
    suspend fun deleteStory(storyId: String) {}
    suspend fun replyToStory(story: StoryRecord, myProfile: UserProfile?, messageText: String) {}
    fun observeCommunityGroups(): Flow<List<CommunityGroup>> = emptyFlow()
    fun observeMyGroupIds(): Flow<Set<String>> = emptyFlow()
    suspend fun refreshCommunityGroups() {}
    suspend fun createCommunityGroup(
        authorProfile: UserProfile?,
        name: String,
        description: String,
        category: String,
        language: String,
        countryScope: String,
        coverEmoji: String
    ): String = ""
    suspend fun toggleGroupMembership(groupId: String, currentlyJoined: Boolean) {}

    // --- Global Dating Swipes, Matches, Call Permissions & Preferences ---
    fun observeDatingLikesGiven(): Flow<List<DatingLikeRecord>> = emptyFlow()
    fun observeDatingLikesReceived(): Flow<List<DatingLikeRecord>> = emptyFlow()
    fun observeDatingPassIds(): Flow<Set<String>> = emptyFlow()
    fun observeDatingMatches(): Flow<List<DatingMatchRecord>> = emptyFlow()
    suspend fun swipeLikeUser(
        targetMember: UserProfile,
        myProfile: UserProfile?,
        isSuperLike: Boolean = false
    ): DatingMatchRecord? = null
    suspend fun passDatingUser(targetUid: String) {}
    suspend fun unmatchDatingUser(matchId: String) {}
    suspend fun updateCallPermissionSettings(callPermission: String, directCallsEnabled: Boolean) {}
    fun observeNotificationPreferences(): Flow<NotificationPreferences> = emptyFlow()
    suspend fun saveNotificationPreferences(preferences: NotificationPreferences) {}
    suspend fun finishCallSession(
        callId: String,
        status: String,
        durationSeconds: Long = 0L,
        endedReason: String? = null
    ) {
        updateCallStatus(callId, status)
    }
    suspend fun sendCallRenegotiationOffer(callId: String, offerSdp: String, seq: Long) {}
    suspend fun sendCallRenegotiationAnswer(callId: String, answerSdp: String) {}
    suspend fun loadOlderMessages(
        conversationId: String,
        beforeCreatedAt: Timestamp?,
        pageSize: Long = 50L
    ): List<ChatMessage> = emptyList()
    suspend fun unsendMessage(conversationId: String, messageId: String) {}
    suspend fun hideConversationForMe(conversationId: String) {}

    suspend fun deleteUserAccount(googleIdToken: String? = null)
}

class SogoRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : SogoDataSource {
    constructor(context: Context) : this(
        getFirestoreInstance(context),
        Firebase.auth
    )

    private val presenceMutex = Mutex()
    private val membersMutex = Mutex()
    private val lastCommittedPresenceByUid = ConcurrentHashMap<String, Boolean>()
    private val lastPresenceAttemptMsByUid = ConcurrentHashMap<String, Long>()

    private val membersRefreshSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val activitiesRefreshSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val activityReactionsRefreshSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val galleryRefreshSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val followingRefreshSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val favoritesRefreshSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val profileLikesRefreshSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val profileVisitorsRefreshSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val datingPassesRefreshSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val storiesRefreshSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val groupsRefreshSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private val cachedMemberProfiles = LinkedHashMap<String, UserProfile>()
    private val trackedOnlineMemberIds = HashSet<String>()
    private var lastMemberSnapshot: DocumentSnapshot? = null
    private var hasMoreMemberPages = true
    private var lastMembersFetchMs = 0L
    private var lastActivitiesFetchMs = 0L
    private var cachedActivityPosts: List<ActivityPost> = emptyList()

    @Volatile
    private var cachedOwnDisplayName: String? = null

    override fun getCurrentUserId(): String? = auth.currentUser?.uid

    override fun isOwnerCandidateSignedIn(): Boolean {
        val user = auth.currentUser ?: return false
        val hasGoogleProvider = user.providerData.any {
            it.providerId == GoogleAuthProvider.PROVIDER_ID
        }
        return user.isEmailVerified &&
            hasGoogleProvider &&
            user.email.equals("gptgamestudioph@gmail.com", ignoreCase = true)
    }

    override fun requireUserId(): String {
        val user = auth.currentUser
            ?: throw IllegalStateException("User must be signed in with Google before accessing SOGO CHAT AND MEET.")
        if (!isGoogleAuthenticatedUser(user)) {
            throw IllegalStateException("Unsupported non-Google session. Please sign out and sign in with Google.")
        }
        return user.uid
    }

    // --- User Profile Operations ---

    override fun observeCurrentUserProfile(userId: String): Flow<UserProfile?> = callbackFlow {
        if (userId.isBlank()) {
            close(IllegalArgumentException("User ID cannot be blank."))
            return@callbackFlow
        }
        val currentUser = auth.currentUser
        if (currentUser != null && !isGoogleAuthenticatedUser(currentUser)) {
            close(IllegalStateException("Unsupported non-Google session. Please sign out and sign in with Google."))
            return@callbackFlow
        }
        val path = "users/$userId"
        val isOwnProfile = auth.currentUser?.uid == userId
        var latestPublicProfile: UserProfile? = null
        var hasLoadedPublic = false
        var latestPrivateBirthday: String? = null
        var hasLoadedPrivate = !isOwnProfile

        fun emitCombined() {
            if (!hasLoadedPublic) return
            val currentPublic = latestPublicProfile
            if (currentPublic == null) {
                trySend(null)
                return
            }
            if (!hasLoadedPrivate) return
            val resolvedBirthday = latestPrivateBirthday ?: currentPublic.birthday
            val merged = if (resolvedBirthday != currentPublic.birthday) {
                currentPublic.copy(birthday = resolvedBirthday)
            } else {
                currentPublic
            }
            if (isOwnProfile && merged.displayName.isNotBlank()) {
                cachedOwnDisplayName = merged.displayName
            }
            trySend(merged)
        }

        val publicRegistration = db.collection("users").document(userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(error, OperationType.GET, path)
                    }
                    close(error)
                    return@addSnapshotListener
                }
                latestPublicProfile = snapshot?.toObject(UserProfile::class.java)
                hasLoadedPublic = true
                emitCombined()
            }

        val privateRegistration = if (isOwnProfile) {
            db.collection("users").document(userId)
                .collection("private_profile").document("settings")
                .addSnapshotListener { snapshot, error ->
                    if (error == null) {
                        latestPrivateBirthday = snapshot?.getString("birthday")?.takeIf { it.isNotBlank() }
                    }
                    hasLoadedPrivate = true
                    emitCombined()
                }
        } else {
            null
        }

        awaitClose {
            publicRegistration.remove()
            privateRegistration?.remove()
        }
    }

    override fun observeMembers(): Flow<List<UserProfile>> = callbackFlow {
        val uid = requireUserId()
        val path = "users"
        var hasRecentInitial = false
        var hasOnlineInitial = false

        val recentListener = db.collection("users")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(MEMBERS_PAGE_SIZE)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser != null) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    launch {
                        val mergedList = membersMutex.withLock {
                            snapshot.toObjects(UserProfile::class.java).forEach { member ->
                                if (member.userId.isNotBlank()) {
                                    cachedMemberProfiles[member.userId] = member
                                    if (member.isOnline) {
                                        trackedOnlineMemberIds.add(member.userId)
                                    } else {
                                        trackedOnlineMemberIds.remove(member.userId)
                                    }
                                }
                            }
                            lastMemberSnapshot = snapshot.documents.lastOrNull()
                            hasMoreMemberPages = snapshot.documents.size >= MEMBERS_PAGE_SIZE
                            lastMembersFetchMs = System.currentTimeMillis()
                            hasRecentInitial = true
                            snapshotCachedMembersLocked(uid)
                        }
                        trySend(mergedList)
                    }
                }
            }

        val onlineListener = db.collection("users")
            .whereEqualTo("isOnline", true)
            .limit(ONLINE_MEMBERS_LIST_LIMIT)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    // Online listener failure should not tear down primary discovery if transient
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    launch {
                        val mergedList = membersMutex.withLock {
                            val currentOnline = snapshot.toObjects(UserProfile::class.java)
                                .filter { it.userId.isNotBlank() }
                            val currentOnlineIds = currentOnline.mapTo(HashSet()) { it.userId }
                            val wentOfflineIds = trackedOnlineMemberIds.filter { it !in currentOnlineIds }
                            wentOfflineIds.forEach { offlineUid ->
                                cachedMemberProfiles[offlineUid]?.let { existing ->
                                    if (existing.isOnline) {
                                        cachedMemberProfiles[offlineUid] = existing.copy(isOnline = false)
                                    }
                                }
                            }
                            trackedOnlineMemberIds.clear()
                            currentOnline.forEach { member ->
                                cachedMemberProfiles[member.userId] = member
                                trackedOnlineMemberIds.add(member.userId)
                            }
                            hasOnlineInitial = true
                            if (hasRecentInitial || currentOnline.isNotEmpty()) {
                                snapshotCachedMembersLocked(uid)
                            } else {
                                null
                            }
                        }
                        if (mergedList != null) {
                            trySend(mergedList)
                        }
                    }
                }
            }

        val activeTodayListener = db.collection("users")
            .orderBy("lastActive", Query.Direction.DESCENDING)
            .limit(MEMBERS_PAGE_SIZE)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    // Active-today listener failure should not tear down primary discovery if transient
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    launch {
                        val mergedList = membersMutex.withLock {
                            val activeMembers = snapshot.toObjects(UserProfile::class.java)
                                .filter { it.userId.isNotBlank() }
                            activeMembers.forEach { member ->
                                cachedMemberProfiles[member.userId] = member
                                if (member.isOnline) {
                                    trackedOnlineMemberIds.add(member.userId)
                                } else {
                                    trackedOnlineMemberIds.remove(member.userId)
                                }
                            }
                            if (hasRecentInitial || activeMembers.isNotEmpty()) {
                                snapshotCachedMembersLocked(uid)
                            } else {
                                null
                            }
                        }
                        if (mergedList != null) {
                            trySend(mergedList)
                        }
                    }
                }
            }

        val refreshJob = launch {
            membersRefreshSignal.collect {
                val activeUid = auth.currentUser?.uid ?: uid
                if (hasRecentInitial || hasOnlineInitial) {
                    trySend(snapshotCachedMembers(activeUid))
                }
            }
        }

        awaitClose {
            refreshJob.cancel()
            recentListener.remove()
            onlineListener.remove()
            activeTodayListener.remove()
        }
    }

    private suspend fun fetchInitialMembersPage(uid: String): List<UserProfile> {
        val path = "users"
        return membersMutex.withLock {
            try {
                val recentSnap = db.collection("users")
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .limit(MEMBERS_PAGE_SIZE)
                    .get()
                    .await()
                val onlineSnap = runCatching {
                    db.collection("users")
                        .whereEqualTo("isOnline", true)
                        .limit(ONLINE_MEMBERS_LIST_LIMIT)
                        .get()
                        .await()
                }.getOrNull()
                val activeTodaySnap = runCatching {
                    db.collection("users")
                        .orderBy("lastActive", Query.Direction.DESCENDING)
                        .limit(MEMBERS_PAGE_SIZE)
                        .get()
                        .await()
                }.getOrNull()

                val recentMembers = recentSnap.toObjects(UserProfile::class.java)
                    .filter { it.userId.isNotBlank() }
                val activeTodayMembers = activeTodaySnap?.toObjects(UserProfile::class.java)
                    ?.filter { it.userId.isNotBlank() }
                    .orEmpty()
                val onlineMembers = onlineSnap?.toObjects(UserProfile::class.java)
                    ?.filter { it.userId.isNotBlank() }
                    .orEmpty()

                cachedMemberProfiles.clear()
                trackedOnlineMemberIds.clear()
                recentMembers.forEach { member ->
                    cachedMemberProfiles[member.userId] = member
                    if (member.isOnline) trackedOnlineMemberIds.add(member.userId)
                }
                activeTodayMembers.forEach { member ->
                    cachedMemberProfiles[member.userId] = member
                    if (member.isOnline) {
                        trackedOnlineMemberIds.add(member.userId)
                    } else {
                        trackedOnlineMemberIds.remove(member.userId)
                    }
                }
                onlineMembers.forEach { member ->
                    cachedMemberProfiles[member.userId] = member
                    trackedOnlineMemberIds.add(member.userId)
                }
                lastMemberSnapshot = recentSnap.documents.lastOrNull()
                hasMoreMemberPages = recentSnap.documents.size >= MEMBERS_PAGE_SIZE
                lastMembersFetchMs = System.currentTimeMillis()
                snapshotCachedMembersLocked(uid)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (auth.currentUser != null) {
                    handleFirestoreError(e, OperationType.LIST, path)
                }
                throw e
            }
        }
    }

    private suspend fun snapshotCachedMembers(uid: String): List<UserProfile> =
        membersMutex.withLock { snapshotCachedMembersLocked(uid) }

    private fun snapshotCachedMembersLocked(uid: String): List<UserProfile> =
        cachedMemberProfiles.values
            .filter { it.userId != uid }
            .sortedWith(
                compareByDescending<UserProfile> { it.isOnline }
                    .thenByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                    .thenBy { it.displayName.lowercase() }
            )

    override suspend fun refreshMembers(force: Boolean) {
        val uid = requireUserId()
        val now = System.currentTimeMillis()
        if (!force && (now - lastMembersFetchMs) < FEED_REFRESH_COOLDOWN_MS && cachedMemberProfiles.isNotEmpty()) {
            return
        }
        fetchInitialMembersPage(uid)
        membersRefreshSignal.tryEmit(Unit)
    }

    override suspend fun loadMoreMembers(): Boolean {
        val uid = requireUserId()
        val cursor = membersMutex.withLock {
            if (!hasMoreMemberPages || cachedMemberProfiles.size >= MAX_CACHED_MEMBERS) {
                null
            } else {
                lastMemberSnapshot
            }
        } ?: return false

        return try {
            val snap = db.collection("users")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .startAfter(cursor)
                .limit(MEMBERS_PAGE_SIZE)
                .get()
                .await()
            val added = membersMutex.withLock {
                var count = 0
                snap.toObjects(UserProfile::class.java).forEach { member ->
                    if (member.userId.isNotBlank() &&
                        member.userId != uid &&
                        cachedMemberProfiles.size < MAX_CACHED_MEMBERS &&
                        !cachedMemberProfiles.containsKey(member.userId)
                    ) {
                        cachedMemberProfiles[member.userId] = member
                        count++
                    }
                }
                lastMemberSnapshot = snap.documents.lastOrNull() ?: lastMemberSnapshot
                hasMoreMemberPages = snap.documents.size >= MEMBERS_PAGE_SIZE &&
                    cachedMemberProfiles.size < MAX_CACHED_MEMBERS
                count > 0
            }
            if (added) {
                membersRefreshSignal.tryEmit(Unit)
            }
            added
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser != null) {
                handleFirestoreError(e, OperationType.LIST, "users")
            }
            false
        }
    }

    override suspend fun fetchUsersByIds(userIds: List<String>): List<UserProfile> {
        requireUserId()
        val cleanIds = userIds
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(30)
        if (cleanIds.isEmpty()) return emptyList()
        val results = mutableListOf<UserProfile>()
        for (chunk in cleanIds.chunked(10)) {
            try {
                val snap = db.collection("users")
                    .whereIn(FieldPath.documentId(), chunk)
                    .get()
                    .await()
                results += snap.toObjects(UserProfile::class.java)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
        return results
    }

    override suspend fun boostMyProfile() {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid)
        try {
            docRef.update(
                mapOf("updatedAt" to FieldValue.serverTimestamp())
            ).await()
            refreshMembers(force = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    override suspend fun saveUserProfile(profile: UserProfile) {
        val uid = requireUserId()
        val safeDisplayName = SogoEmojiTextHelper.safeTruncate(profile.displayName.trim().ifBlank { "Member" }, 50)
        val safeUsername = profile.username?.trim()?.replace(Regex("[^a-zA-Z0-9_.]"), "")?.takeIf { it.isNotBlank() }?.take(32)
        val safeGender = profile.gender.trim().ifBlank { "Female" }.take(30)
        val safeCountry = SogoEmojiTextHelper.safeTruncate(profile.country.trim().ifBlank { "Philippines" }, 60)
        val safeCity = profile.city?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 60) } ?: "Manila"
        val safeAboutMe = SogoEmojiTextHelper.safeTruncate((profile.aboutMe ?: "").trim(), 1000)
        val safeBirthday = profile.birthday?.trim()?.takeIf { it.isNotBlank() }?.take(30)
        val safePersonality = profile.personality?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 100) }
        val safePhotoUrl = profile.photoUrl?.trim()?.takeIf { it.isNotBlank() && it.length <= 65000 }
        val safeCoverPhotoUrl = profile.coverPhotoUrl?.trim()?.takeIf { it.isNotBlank() && it.length <= 65000 }
        val safeLookingFor = profile.lookingFor?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 60) }
        val safeRelationshipStatus = profile.relationshipStatus?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 40) }
        val safePreferredGender = profile.preferredGender.trim().takeIf {
            it in setOf("ALL", "Female", "Male", "Non-Binary")
        } ?: "ALL"
        val safeMinAge = profile.preferredMinAge.coerceIn(18, 100)
        val safeMaxAge = profile.preferredMaxAge.coerceIn(safeMinAge, 120)
        val safePreferredCountry = SogoEmojiTextHelper.safeTruncate(profile.preferredCountry.trim().ifBlank { "ALL" }, 60)
        val safeInterests = profile.interests
            .map { SogoEmojiTextHelper.safeTruncate(it.trim(), 50) }
            .filter { it.isNotBlank() }
            .distinct()
            .take(25)
        val safeHobbies = profile.hobbies
            .map { SogoEmojiTextHelper.safeTruncate(it.trim(), 50) }
            .filter { it.isNotBlank() }
            .distinct()
            .take(25)
        val safeLanguages = profile.languages
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .take(15)
        val safePreferredLanguage = profile.preferredLanguage.trim().lowercase().takeIf { it.length in 2..16 } ?: "en"
        val safeActivityStatus = profile.activityStatus?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 80) }
        val safeProfilePrivacy = profile.profilePrivacy.takeIf { it in setOf("PUBLIC", "FRIENDS_ONLY") } ?: "PUBLIC"
        val safeStoryPrivacy = profile.storyPrivacy.takeIf { it in setOf("PUBLIC", "FRIENDS", "ONLY_ME") } ?: "FRIENDS"
        val safeMessageRequestMode = profile.messageRequestMode.takeIf {
            it in setOf("EVERYONE", "FRIENDS_AND_MATCHES_DIRECT")
        } ?: "EVERYONE"

        val docRef = db.collection("users").document(uid)
        val privateProfileRef = docRef.collection("private_profile").document("settings")
        val effectiveOnline = !profile.hideOnlineStatus
        val updatePayload = mutableMapOf<String, Any?>(
            "username" to safeUsername,
            "displayName" to safeDisplayName,
            "age" to profile.age,
            "gender" to safeGender,
            "country" to safeCountry,
            "city" to safeCity,
            "aboutMe" to safeAboutMe,
            "personality" to safePersonality,
            "photoUrl" to safePhotoUrl,
            "coverPhotoUrl" to safeCoverPhotoUrl,
            "hobbies" to safeHobbies,
            "interests" to safeInterests,
            "lookingFor" to safeLookingFor,
            "relationshipStatus" to safeRelationshipStatus,
            "preferredGender" to safePreferredGender,
            "preferredMinAge" to safeMinAge,
            "preferredMaxAge" to safeMaxAge,
            "preferredCountry" to safePreferredCountry,
            "hideFromDiscovery" to profile.hideFromDiscovery,
            "hideOnlineStatus" to profile.hideOnlineStatus,
            "hideAge" to profile.hideAge,
            "hideLocation" to profile.hideLocation,
            "languages" to safeLanguages,
            "preferredLanguage" to safePreferredLanguage,
            "activityStatus" to safeActivityStatus,
            "profilePrivacy" to safeProfilePrivacy,
            "storyPrivacy" to safeStoryPrivacy,
            "messageRequestMode" to safeMessageRequestMode,
            "isOnline" to effectiveOnline,
            "role" to "member",
            "lastActive" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        try {
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val createPayload = HashMap(updatePayload).apply {
                    put("userId", uid)
                    put("accountStatus", "ACTIVE")
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(createPayload).await()
            } else {
                // Scrub any legacy public birthday field while keeping owner-managed fields intact
                if (existing.contains("birthday")) {
                    updatePayload["birthday"] = FieldValue.delete()
                }
                docRef.update(updatePayload).await()
            }
            val privatePayload = mutableMapOf<String, Any>(
                "userId" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safeBirthday != null) {
                privatePayload["birthday"] = safeBirthday
            }
            privateProfileRef.set(privatePayload).await()
            lastCommittedPresenceByUid[uid] = effectiveOnline
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    override suspend fun updateProfilePhoto(photoUrl: String) {
        val uid = requireUserId()
        val safePhotoUrl = photoUrl.trim().takeIf { it.isNotBlank() && it.length <= 65000 }
            ?: throw IllegalArgumentException("Selected photo is too large or invalid. Please try another photo.")
        val docRef = db.collection("users").document(uid)
        try {
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                throw IllegalStateException("Please complete your profile setup before updating your profile picture.")
            }
            docRef.update(
                mapOf(
                    "photoUrl" to safePhotoUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    override suspend fun updateCoverPhoto(photoUrl: String) {
        val uid = requireUserId()
        val safeCoverUrl = photoUrl.trim().takeIf { it.isNotBlank() && it.length <= 65000 }
            ?: throw IllegalArgumentException("Selected cover photo is too large or invalid. Please try another photo.")
        val docRef = db.collection("users").document(uid)
        try {
            docRef.update(
                mapOf(
                    "coverPhotoUrl" to safeCoverUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    override suspend fun updateDatingPreferencesAndPrivacy(
        username: String?,
        hobbies: List<String>,
        lookingFor: String?,
        preferredGender: String,
        preferredMinAge: Int,
        preferredMaxAge: Int,
        preferredCountry: String,
        hideFromDiscovery: Boolean,
        hideOnlineStatus: Boolean,
        hideAge: Boolean,
        hideLocation: Boolean,
        relationshipStatus: String?
    ) {
        val uid = requireUserId()
        val safeUsername = username?.trim()?.replace(Regex("[^a-zA-Z0-9_.]"), "")?.takeIf { it.isNotBlank() }?.take(32)
        val safeMinAge = preferredMinAge.coerceIn(18, 100)
        val safeMaxAge = preferredMaxAge.coerceIn(safeMinAge, 120)
        val safeGender = preferredGender.takeIf { it in setOf("ALL", "Female", "Male", "Non-Binary") } ?: "ALL"
        val docRef = db.collection("users").document(uid)
        val updateMap = mutableMapOf<String, Any?>(
            "username" to safeUsername,
            "hobbies" to hobbies.map { SogoEmojiTextHelper.safeTruncate(it.trim(), 50) }.filter { it.isNotBlank() }.distinct().take(25),
            "lookingFor" to lookingFor?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 60) },
            "preferredGender" to safeGender,
            "preferredMinAge" to safeMinAge,
            "preferredMaxAge" to safeMaxAge,
            "preferredCountry" to SogoEmojiTextHelper.safeTruncate(preferredCountry.trim().ifBlank { "ALL" }, 60),
            "hideFromDiscovery" to hideFromDiscovery,
            "hideOnlineStatus" to hideOnlineStatus,
            "hideAge" to hideAge,
            "hideLocation" to hideLocation,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (hideOnlineStatus) {
            updateMap["isOnline"] = false
        }
        if (relationshipStatus != null) {
            updateMap["relationshipStatus"] = relationshipStatus.trim().takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 40) }
        }
        try {
            docRef.update(updateMap).await()
            if (hideOnlineStatus) {
                updatePresence(isOnline = false, force = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    override suspend fun updatePresence(isOnline: Boolean, force: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        presenceMutex.withLock {
            val nowMs = System.currentTimeMillis()
            val lastAttemptMs = lastPresenceAttemptMsByUid[uid] ?: 0L
            val userDoc = db.collection("users").document(uid)
            val presenceDoc = db.collection("user_presence").document(uid)
            try {
                val userSnapshot = userDoc.get().await()
                if (!userSnapshot.exists()) {
                    return
                }
                val isOnlineHidden = userSnapshot.getBoolean("hideOnlineStatus") == true
                val effectiveOnline = if (isOnlineHidden) false else isOnline
                val lastCommitted = lastCommittedPresenceByUid[uid]
                if (!force && lastCommitted == effectiveOnline) {
                    return
                }
                if (force && lastCommitted == effectiveOnline && (nowMs - lastAttemptMs) < PRESENCE_THROTTLE_MS) {
                    return
                }
                // Do NOT mutate users/{uid}.updatedAt on presence toggles so 50k users do not shuffle the discovery index
                userDoc.update(
                    mapOf(
                        "isOnline" to effectiveOnline,
                        "lastActive" to FieldValue.serverTimestamp()
                    )
                ).await()

                presenceDoc.set(
                    mapOf(
                        "userId" to uid,
                        "isOnline" to effectiveOnline,
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                lastCommittedPresenceByUid[uid] = effectiveOnline
                lastPresenceAttemptMsByUid[uid] = nowMs
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (auth.currentUser != null) {
                    handleFirestoreError(e, OperationType.UPDATE, presenceDoc.path)
                }
            }
        }
    }

    // --- Conversation & Messaging Operations ---

    override fun getConversationIdForUsers(otherUid: String): String {
        val uid = requireUserId()
        val pair = listOf(uid, otherUid).sorted()
        return "conv_${pair[0]}_${pair[1]}"
    }

    override fun observeConversations(): Flow<List<Conversation>> = flow {
        val uid = requireUserId()
        val path = "conversations"
        db.collection("conversations")
            .whereArrayContains("participantUids", uid)
            .limit(CONVERSATIONS_LIMIT)
            .snapshots()
            .map { snapshot -> snapshot.toObjects(Conversation::class.java) }
            .catch { error ->
                if (error !is CancellationException && auth.currentUser != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    override fun observeConversation(conversationId: String): Flow<Conversation?> = flow {
        requireUserId()
        if (conversationId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "conversations/$conversationId"
        db.collection("conversations").document(conversationId)
            .snapshots()
            .map { snapshot -> snapshot.toObject(Conversation::class.java) }
            .catch { error ->
                if (error !is CancellationException && auth.currentUser != null) {
                    handleFirestoreError(error, OperationType.GET, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    override suspend fun ensureConversationExists(otherUid: String): String {
        val uid = requireUserId()
        if (otherUid.isBlank() || otherUid == uid) {
            throw IllegalArgumentException("Invalid conversation partner.")
        }
        val myBlockSnap = runCatching {
            db.collection("user_blocks").document("block_${uid}_${otherUid}").get().await()
        }.getOrNull()
        val theirBlockSnap = runCatching {
            db.collection("user_blocks").document("block_${otherUid}_${uid}").get().await()
        }.getOrNull()
        if (myBlockSnap?.exists() == true || theirBlockSnap?.exists() == true) {
            throw IllegalStateException("Chat is restricted because one of you has blocked the other.")
        }

        val convId = getConversationIdForUsers(otherUid)
        val docRef = db.collection("conversations").document(convId)
        try {
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val participants = listOf(uid, otherUid).sorted()
                val recipientProfile = runCatching {
                    db.collection("users").document(otherUid).get().await().toObject(UserProfile::class.java)
                }.getOrNull()
                val requiresApproval = recipientProfile?.messageRequestMode == "FRIENDS_AND_MATCHES_DIRECT"
                val isDirectConnected = if (requiresApproval) {
                    val frSnap = runCatching {
                        db.collection("friend_requests").document("fr_${participants[0]}_${participants[1]}").get().await()
                    }.getOrNull()
                    val matchSnap = runCatching {
                        db.collection("dating_matches").document("match_${participants[0]}_${participants[1]}").get().await()
                    }.getOrNull()
                    (frSnap?.exists() == true && frSnap.getString("status") == "ACCEPTED") ||
                        (matchSnap?.exists() == true && matchSnap.getString("status") == "MATCHED")
                } else {
                    true
                }
                val initialRequestStatus = if (isDirectConnected) "ACCEPTED" else "PENDING"
                val payload = mutableMapOf<String, Any?>(
                    "conversationId" to convId,
                    "participantUids" to participants,
                    "lastMessage" to "Started a conversation",
                    "lastMessageSenderId" to uid,
                    "unreadCountByUid" to mapOf(uid to 0L, otherUid to 0L),
                    "typingByUid" to emptyMap<String, Any?>(),
                    "requestStatus" to initialRequestStatus,
                    "requestedByUid" to uid,
                    "lastMessageTimestamp" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            return convId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    override suspend fun respondToMessageRequest(conversationId: String, accept: Boolean) {
        val uid = requireUserId()
        if (conversationId.isBlank()) return
        val convRef = db.collection("conversations").document(conversationId)
        val payload = mutableMapOf<String, Any?>(
            "requestStatus" to if (accept) "ACCEPTED" else "DECLINED",
            "requestAcceptedByUid" to if (accept) uid else null,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            convRef.update(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            throw e
        }
    }

    override fun observeMessages(conversationId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        val path = "conversations/$conversationId/messages"
        db.collection("conversations").document(conversationId).collection("messages")
            .whereArrayContains("participantUids", uid)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(MESSAGES_LIMIT)
            .snapshots()
            .map { snapshot -> snapshot.toObjects(ChatMessage::class.java) }
            .catch { error ->
                if (error !is CancellationException && auth.currentUser != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    override suspend fun sendMessage(
        conversationId: String,
        receiverId: String,
        content: String,
        type: String,
        mediaUrl: String?
    ) {
        sendMessageInternal(
            conversationId = conversationId,
            receiverId = receiverId,
            content = content,
            type = type,
            mediaUrl = mediaUrl,
            notifyRecipient = true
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
        sendMessageInternal(
            conversationId = conversationId,
            receiverId = receiverId,
            content = content,
            type = type,
            mediaUrl = mediaUrl,
            replyToMessageId = replyToMessageId,
            replyToSenderName = replyToSenderName,
            replyToContent = replyToContent,
            notifyRecipient = true
        )
    }

    private suspend fun sendMessageInternal(
        conversationId: String,
        receiverId: String,
        content: String,
        type: String,
        mediaUrl: String?,
        replyToMessageId: String? = null,
        replyToSenderName: String? = null,
        replyToContent: String? = null,
        notifyRecipient: Boolean = true
    ) {
        val uid = requireUserId()
        val messageId = "msg_${UUID.randomUUID()}"
        val participants = listOf(uid, receiverId).sorted()
        val messageRef = db.collection("conversations").document(conversationId)
            .collection("messages").document(messageId)

        val safeContent = SogoEmojiTextHelper.safeTruncate(content.trim(), 2000)
        val safeMediaUrl = mediaUrl?.trim()?.takeIf { it.isNotBlank() && it.length <= 65000 }

        val messagePayload = mutableMapOf<String, Any?>(
            "messageId" to messageId,
            "conversationId" to conversationId,
            "senderId" to uid,
            "receiverId" to receiverId,
            "participantUids" to participants,
            "content" to safeContent,
            "type" to type,
            "isRead" to false,
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (safeMediaUrl != null) {
            messagePayload["mediaUrl"] = safeMediaUrl
        }
        replyToMessageId?.trim()?.takeIf { it.isNotBlank() }?.take(128)?.let {
            messagePayload["replyToMessageId"] = it
        }
        replyToSenderName?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 60) }?.let {
            messagePayload["replyToSenderName"] = it
        }
        replyToContent?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 300) }?.let {
            messagePayload["replyToContent"] = it
        }

        val convRef = db.collection("conversations").document(conversationId)

        val snippet = when (type) {
            "IMAGE" -> "📷 Photo"
            "VOICE" -> "🎤 Voice message"
            "STICKER" -> "✨ Sticker"
            else -> safeContent
        }

        try {
            db.batch().apply {
                set(messageRef, messagePayload)
                update(
                    convRef,
                    mapOf(
                        "lastMessage" to snippet,
                        "lastMessageSenderId" to uid,
                        "lastMessageTimestamp" to FieldValue.serverTimestamp(),
                        "unreadCountByUid.$receiverId" to FieldValue.increment(1L),
                        "typingByUid.$uid" to FieldValue.delete(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.commit().await()
            if (notifyRecipient && receiverId.isNotBlank() && receiverId != uid) {
                val senderLabel = cachedOwnDisplayName
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { SogoEmojiTextHelper.safeTruncate(it, 50) }
                    ?: "New Message"
                val previewText = snippet.ifBlank { "Sent you a message" }
                createCrossUserNotification(
                    targetUid = receiverId,
                    type = "CHAT_MESSAGE",
                    title = "💬 $senderLabel",
                    body = previewText,
                    data = convIdOrUid(conversationId = conversationId, senderUid = uid)
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, messageRef.path)
            throw e
        }
    }

    private fun convIdOrUid(conversationId: String, senderUid: String): String =
        conversationId.takeIf { it.isNotBlank() } ?: senderUid

    override suspend fun markMessageAsRead(conversationId: String, messageId: String) {
        val uid = requireUserId()
        val docRef = db.collection("conversations").document(conversationId)
            .collection("messages").document(messageId)
        try {
            val snapshot = docRef.get().await()
            val message = snapshot.toObject(ChatMessage::class.java) ?: return
            if (message.receiverId != uid || message.isRead) {
                return
            }
            docRef.update("isRead", true).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val root = generateSequence(e as Throwable) { it.cause }
                .firstOrNull { it is FirebaseFirestoreException } as? FirebaseFirestoreException
            if (root?.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            }
        }
    }

    override suspend fun markConversationRead(conversationId: String) {
        val uid = auth.currentUser?.uid ?: return
        if (conversationId.isBlank()) return
        val convRef = db.collection("conversations").document(conversationId)
        try {
            convRef.update(
                mapOf(
                    "unreadCountByUid.$uid" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    override suspend fun setTypingStatus(conversationId: String, isTyping: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        if (conversationId.isBlank()) return
        val convRef = db.collection("conversations").document(conversationId)
        try {
            convRef.update(
                mapOf(
                    "typingByUid.$uid" to if (isTyping) FieldValue.serverTimestamp() else FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    override suspend fun loadOlderMessages(
        conversationId: String,
        beforeCreatedAt: Timestamp?,
        pageSize: Long
    ): List<ChatMessage> {
        val uid = requireUserId()
        if (conversationId.isBlank() || beforeCreatedAt == null) return emptyList()
        return try {
            val snap = db.collection("conversations").document(conversationId).collection("messages")
                .whereArrayContains("participantUids", uid)
                .whereLessThan("createdAt", beforeCreatedAt)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(pageSize.coerceIn(10L, 100L))
                .get()
                .await()
            snap.toObjects(ChatMessage::class.java).reversed()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    override suspend fun unsendMessage(conversationId: String, messageId: String) {
        requireUserId()
        if (conversationId.isBlank() || messageId.isBlank()) return
        val docRef = db.collection("conversations").document(conversationId)
            .collection("messages").document(messageId)
        try {
            docRef.update(
                mapOf(
                    "content" to "Message unsent",
                    "mediaUrl" to null,
                    "isDeleted" to true,
                    "deletedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    override suspend fun hideConversationForMe(conversationId: String) {
        val uid = requireUserId()
        if (conversationId.isBlank()) return
        val convRef = db.collection("conversations").document(conversationId)
        try {
            convRef.update(
                mapOf(
                    "hiddenByUid.$uid" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            throw e
        }
    }

    // --- Safety: Blocking & Reporting ---

    override suspend fun blockUser(blockedId: String) {
        val uid = requireUserId()
        if (blockedId.isBlank() || blockedId == uid) return
        val blockId = "block_${uid}_${blockedId}"
        val primaryDoc = db.collection("user_blocks").document(blockId)
        val aliasDoc = db.collection("blocks").document(blockId)
        val payload = mapOf(
            "blockId" to blockId,
            "blockerId" to uid,
            "blockedId" to blockedId,
            "createdAt" to FieldValue.serverTimestamp()
        )
        try {
            primaryDoc.set(payload).await()
            try { aliasDoc.set(payload).await() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            // Remove any existing friend request or friendship between the two users
            try {
                val friendReqId = getFriendRequestIdForUsers(blockedId)
                db.collection("friend_requests").document(friendReqId).delete().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {}
            // Unmatch if previously matched
            try {
                val pair = listOf(uid, blockedId).sorted()
                val matchDoc = db.collection("dating_matches").document("match_${pair[0]}_${pair[1]}")
                if (matchDoc.get().await().exists()) {
                    matchDoc.delete().await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {}
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, primaryDoc.path)
            throw e
        }
    }

    override suspend fun unblockUser(blockedId: String) {
        val uid = requireUserId()
        if (blockedId.isBlank() || blockedId == uid) return
        val blockId = "block_${uid}_${blockedId}"
        val primaryDoc = db.collection("user_blocks").document(blockId)
        val aliasDoc = db.collection("blocks").document(blockId)
        try {
            primaryDoc.delete().await()
            try { aliasDoc.delete().await() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, primaryDoc.path)
            throw e
        }
    }

    override fun observeBlockedUserIds(): Flow<Set<String>> = callbackFlow {
        val uid = requireUserId()
        var myBlocks = emptySet<String>()
        var blockedBy = emptySet<String>()

        val sub1 = db.collection("user_blocks")
            .whereEqualTo("blockerId", uid)
            .limit(BLOCKS_LIMIT)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser != null) {
                        handleFirestoreError(error, OperationType.LIST, "user_blocks")
                        close(error)
                    } else {
                        close()
                    }
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    myBlocks = snapshot.toObjects(BlockRecord::class.java).map { it.blockedId }.toSet()
                    trySend(myBlocks + blockedBy)
                }
            }

        val sub2 = db.collection("user_blocks")
            .whereEqualTo("blockedId", uid)
            .limit(BLOCKS_LIMIT)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser != null) {
                        handleFirestoreError(error, OperationType.LIST, "user_blocks")
                        close(error)
                    } else {
                        close()
                    }
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    blockedBy = snapshot.toObjects(BlockRecord::class.java).map { it.blockerId }.toSet()
                    trySend(myBlocks + blockedBy)
                }
            }

        awaitClose {
            sub1.remove()
            sub2.remove()
        }
    }

    override fun observeMyBlockedUserIds(): Flow<Set<String>> = callbackFlow {
        val uid = requireUserId()
        val registration = db.collection("user_blocks")
            .whereEqualTo("blockerId", uid)
            .limit(BLOCKS_LIMIT)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser != null) {
                        handleFirestoreError(error, OperationType.LIST, "user_blocks")
                        close(error)
                    } else {
                        close()
                    }
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val myBlocks = snapshot.toObjects(BlockRecord::class.java)
                        .mapNotNull { it.blockedId.takeIf(String::isNotBlank) }
                        .toSet()
                    trySend(myBlocks)
                }
            }
        awaitClose { registration.remove() }
    }

    override suspend fun reportUser(reportedId: String, reason: String, details: String?) {
        val uid = requireUserId()
        val reportId = "report_${UUID.randomUUID()}"
        val primaryDoc = db.collection("user_reports").document(reportId)
        val aliasDoc = db.collection("reports").document(reportId)
        val payload = mutableMapOf<String, Any?>(
            "reportId" to reportId,
            "reporterId" to uid,
            "reportedId" to reportedId,
            "reason" to SogoEmojiTextHelper.safeTruncate(reason.trim().ifBlank { "Inappropriate behavior" }, 100),
            "status" to "PENDING",
            "createdAt" to FieldValue.serverTimestamp()
        )
        val safeDetails = details?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 1000) }
        if (safeDetails != null) {
            payload["details"] = safeDetails
        }
        try {
            primaryDoc.set(payload).await()
            try {
                aliasDoc.set(payload).await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {}
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, primaryDoc.path)
            throw e
        }
    }

    override suspend fun reportChatContent(
        conversationId: String,
        message: ChatMessage,
        reason: String,
        details: String?
    ) {
        val uid = requireUserId()
        val reportedUid = message.senderId.ifBlank {
            message.participantUids.firstOrNull { it != uid }.orEmpty()
        }
        if (reportedUid.isBlank() || reportedUid == uid) {
            throw IllegalArgumentException("You can only report content sent by another member.")
        }
        if (conversationId.isBlank() || message.messageId.isBlank()) {
            throw IllegalArgumentException("Missing conversation or message identifier.")
        }

        val reportId = "creport_${UUID.randomUUID()}"
        val docRef = db.collection("content_reports").document(reportId)
        val safeExcerpt = SogoEmojiTextHelper.safeTruncate(message.content.trim().ifBlank { "[${message.type} attachment]" }, 500)
        val safeType = message.type.trim().uppercase().takeIf {
            it in setOf("TEXT", "IMAGE", "VOICE", "STICKER")
        } ?: "TEXT"
        val payload = mutableMapOf<String, Any?>(
            "reportId" to reportId,
            "reporterId" to uid,
            "reportedUserId" to reportedUid,
            "conversationId" to conversationId.trim().take(128),
            "messageId" to message.messageId.trim().take(128),
            "messageType" to safeType,
            "messageExcerpt" to safeExcerpt,
            "reason" to SogoEmojiTextHelper.safeTruncate(reason.trim().ifBlank { "Inappropriate content" }, 100),
            "status" to "PENDING",
            "createdAt" to FieldValue.serverTimestamp()
        )
        val safeDetails = details?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 1000) }
        if (safeDetails != null) {
            payload["details"] = safeDetails
        }
        try {
            docRef.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    // --- Private Notifications ---

    override fun observeNotifications(): Flow<List<NotificationRecord>> = flow {
        val uid = requireUserId()
        val path = "notifications"
        db.collection("notifications")
            .whereEqualTo("userId", uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(NOTIFICATIONS_LIMIT)
            .snapshots()
            .map { snapshot -> snapshot.toObjects(NotificationRecord::class.java) }
            .catch { error ->
                if (error !is CancellationException && auth.currentUser != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    override suspend fun markNotificationAsRead(notificationId: String) {
        requireUserId()
        val docRef = db.collection("notifications").document(notificationId)
        try {
            docRef.update("isRead", true).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
        }
    }

    override suspend fun markAllNotificationsAsRead() {
        val uid = requireUserId()
        try {
            val snap = db.collection("notifications")
                .whereEqualTo("userId", uid)
                .limit(NOTIFICATIONS_LIMIT)
                .get()
                .await()
            snap.documents.forEach { doc ->
                if (doc.getBoolean("isRead") == false) {
                    try {
                        doc.reference.update("isRead", true).await()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {}
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {}
    }

    private suspend fun createCrossUserNotification(
        targetUid: String,
        type: String,
        title: String,
        body: String,
        data: String? = null
    ) {
        val uid = auth.currentUser?.uid ?: return
        if (targetUid.isBlank() || targetUid == uid) return
        val notifId = "notif_${UUID.randomUUID().toString().replace("-", "")}"
        val payload = mutableMapOf<String, Any?>(
            "notificationId" to notifId,
            "userId" to targetUid,
            "senderId" to uid,
            "title" to SogoEmojiTextHelper.safeTruncate(title.trim().ifBlank { "SOGO Activity" }, 100),
            "body" to SogoEmojiTextHelper.safeTruncate(body.trim().ifBlank { "Tap to view" }, 500),
            "type" to type,
            "isRead" to false,
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (!data.isNullOrBlank()) {
            payload["data"] = SogoEmojiTextHelper.safeTruncate(data, 500)
        }
        try {
            db.collection("notifications").document(notifId).set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {}
    }

    // --- Gallery Photos & Social Connections ---

    override fun observeGalleryPhotos(userId: String): Flow<List<GalleryPhoto>> = flow {
        requireUserId()
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$userId/gallery_photos"
        suspend fun fetchGallery(): List<GalleryPhoto> = try {
            db.collection("users").document(userId).collection("gallery_photos")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30L)
                .get()
                .await()
                .toObjects(GalleryPhoto::class.java)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser != null) handleFirestoreError(e, OperationType.LIST, path)
            throw e
        }
        emit(fetchGallery())
        galleryRefreshSignal.collect {
            emit(fetchGallery())
        }
    }

    override suspend fun addGalleryPhoto(photoUrl: String, caption: String?): String {
        val uid = requireUserId()
        val safeUrl = photoUrl.trim().takeIf { it.isNotBlank() && it.length <= 65000 }
            ?: throw IllegalArgumentException("Selected gallery photo is too large or invalid.")
        val photoId = "gphoto_${UUID.randomUUID().toString().replace("-", "")}"
        val docRef = db.collection("users").document(uid).collection("gallery_photos").document(photoId)
        val payload = mutableMapOf<String, Any?>(
            "photoId" to photoId,
            "userId" to uid,
            "photoUrl" to safeUrl,
            "createdAt" to FieldValue.serverTimestamp()
        )
        caption?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 200) }?.let {
            payload["caption"] = it
        }
        try {
            docRef.set(payload).await()
            galleryRefreshSignal.tryEmit(Unit)
            return photoId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    override suspend fun deleteGalleryPhoto(photoId: String) {
        val uid = requireUserId()
        if (photoId.isBlank()) return
        val docRef = db.collection("users").document(uid).collection("gallery_photos").document(photoId)
        try {
            docRef.delete().await()
            galleryRefreshSignal.tryEmit(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    override fun observeFollowingIds(): Flow<Set<String>> = flow {
        val uid = requireUserId()
        suspend fun fetchFollowing(): Set<String> = try {
            db.collection("user_follows")
                .whereEqualTo("followerId", uid)
                .limit(150L)
                .get()
                .await()
                .toObjects(FollowRecord::class.java)
                .mapNotNull { it.followingId.takeIf(String::isNotBlank) }
                .toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser != null) handleFirestoreError(e, OperationType.LIST, "user_follows")
            throw e
        }
        emit(fetchFollowing())
        followingRefreshSignal.collect { emit(fetchFollowing()) }
    }

    override fun observeFollowerIds(): Flow<Set<String>> = flow {
        val uid = requireUserId()
        suspend fun fetchFollowers(): Set<String> = try {
            db.collection("user_follows")
                .whereEqualTo("followingId", uid)
                .limit(150L)
                .get()
                .await()
                .toObjects(FollowRecord::class.java)
                .mapNotNull { it.followerId.takeIf(String::isNotBlank) }
                .toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser != null) handleFirestoreError(e, OperationType.LIST, "user_follows")
            throw e
        }
        emit(fetchFollowers())
        followingRefreshSignal.collect { emit(fetchFollowers()) }
    }

    override suspend fun toggleFollow(targetUid: String, currentlyFollowing: Boolean) {
        val uid = requireUserId()
        if (targetUid.isBlank() || targetUid == uid) return
        val followId = "follow_${uid}_${targetUid}"
        val docRef = db.collection("user_follows").document(followId)
        try {
            if (currentlyFollowing) {
                docRef.delete().await()
            } else {
                docRef.set(
                    mapOf(
                        "followId" to followId,
                        "followerId" to uid,
                        "followingId" to targetUid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                createCrossUserNotification(
                    targetUid = targetUid,
                    type = "NEW_FOLLOWER",
                    title = "👤 New Follower",
                    body = "Someone started following you on SOGO!",
                    data = uid
                )
            }
            followingRefreshSignal.tryEmit(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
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
        val uid = requireUserId()
        val safeLanguages = languages.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(15)
        val safeLangCode = preferredLanguage.trim().lowercase().takeIf { it.length in 2..16 } ?: "en"
        val safeStatus = activityStatus?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 80) }
        val safeProfilePrivacy = profilePrivacy.takeIf { it in setOf("PUBLIC", "FRIENDS_ONLY") } ?: "PUBLIC"
        val safeStoryPrivacy = storyPrivacy.takeIf { it in setOf("PUBLIC", "FRIENDS", "ONLY_ME") } ?: "FRIENDS"
        val safeReqMode = messageRequestMode.takeIf { it in setOf("EVERYONE", "FRIENDS_AND_MATCHES_DIRECT") } ?: "EVERYONE"
        val docRef = db.collection("users").document(uid)
        try {
            docRef.update(
                mapOf(
                    "languages" to safeLanguages,
                    "preferredLanguage" to safeLangCode,
                    "activityStatus" to safeStatus,
                    "profilePrivacy" to safeProfilePrivacy,
                    "storyPrivacy" to safeStoryPrivacy,
                    "messageRequestMode" to safeReqMode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    override suspend fun updateActivityStatus(status: String?) {
        val uid = requireUserId()
        val safeStatus = status?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 80) }
        val docRef = db.collection("users").document(uid)
        try {
            docRef.update(
                mapOf(
                    "activityStatus" to safeStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    override fun observeFavoriteIds(): Flow<Set<String>> = flow {
        val uid = requireUserId()
        suspend fun fetchFavorites(): Set<String> = try {
            db.collection("user_favorites")
                .whereEqualTo("userId", uid)
                .limit(150L)
                .get()
                .await()
                .toObjects(FavoriteRecord::class.java)
                .mapNotNull { it.targetUserId.takeIf(String::isNotBlank) }
                .toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser != null) handleFirestoreError(e, OperationType.LIST, "user_favorites")
            throw e
        }
        emit(fetchFavorites())
        favoritesRefreshSignal.collect { emit(fetchFavorites()) }
    }

    override suspend fun toggleFavorite(targetUid: String, currentlyFavorited: Boolean) {
        val uid = requireUserId()
        if (targetUid.isBlank() || targetUid == uid) return
        val favId = "fav_${uid}_${targetUid}"
        val docRef = db.collection("user_favorites").document(favId)
        try {
            if (currentlyFavorited) {
                docRef.delete().await()
            } else {
                docRef.set(
                    mapOf(
                        "favoriteId" to favId,
                        "userId" to uid,
                        "targetUserId" to targetUid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            favoritesRefreshSignal.tryEmit(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    override fun observeProfileLikesReceived(): Flow<List<ProfileLikeRecord>> = flow {
        val uid = requireUserId()
        suspend fun fetchReceived(): List<ProfileLikeRecord> = try {
            db.collection("profile_likes")
                .whereEqualTo("likedUserId", uid)
                .limit(150L)
                .get()
                .await()
                .toObjects(ProfileLikeRecord::class.java)
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser != null) handleFirestoreError(e, OperationType.LIST, "profile_likes")
            throw e
        }
        emit(fetchReceived())
        profileLikesRefreshSignal.collect { emit(fetchReceived()) }
    }

    override fun observeProfileLikesGiven(): Flow<Set<String>> = flow {
        val uid = requireUserId()
        suspend fun fetchGiven(): Set<String> = try {
            db.collection("profile_likes")
                .whereEqualTo("likerId", uid)
                .limit(150L)
                .get()
                .await()
                .toObjects(ProfileLikeRecord::class.java)
                .mapNotNull { it.likedUserId.takeIf(String::isNotBlank) }
                .toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser != null) handleFirestoreError(e, OperationType.LIST, "profile_likes")
            throw e
        }
        emit(fetchGiven())
        profileLikesRefreshSignal.collect { emit(fetchGiven()) }
    }

    override suspend fun toggleProfileLike(
        targetMember: UserProfile,
        myProfile: UserProfile?,
        currentlyLiked: Boolean
    ) {
        val uid = requireUserId()
        val targetUid = targetMember.userId
        if (targetUid.isBlank() || targetUid == uid) return
        val likeId = "like_${uid}_${targetUid}"
        val docRef = db.collection("profile_likes").document(likeId)
        try {
            if (currentlyLiked) {
                docRef.delete().await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "likeId" to likeId,
                    "likerId" to uid,
                    "likedUserId" to targetUid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                myProfile?.displayName?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 60) }?.let {
                    payload["likerName"] = it
                }
                myProfile?.photoUrl?.trim()?.takeIf { it.isNotBlank() && it.length <= 65000 }?.let {
                    payload["likerPhotoUrl"] = it
                }
                docRef.set(payload).await()
                val senderLabel = myProfile?.displayName?.trim()?.ifBlank { "A member" } ?: "A member"
                createCrossUserNotification(
                    targetUid = targetUid,
                    type = "PROFILE_LIKE",
                    title = "❤️ $senderLabel liked your profile!",
                    body = "$senderLabel gave your SOGO profile a like.",
                    data = uid
                )
            }
            profileLikesRefreshSignal.tryEmit(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    override fun observeProfileVisitors(): Flow<List<ProfileVisitorRecord>> = flow {
        val uid = requireUserId()
        suspend fun fetchVisitors(): List<ProfileVisitorRecord> = try {
            db.collection("profile_visits")
                .whereEqualTo("visitedUserId", uid)
                .limit(100L)
                .get()
                .await()
                .toObjects(ProfileVisitorRecord::class.java)
                .sortedByDescending { it.visitedAt?.toDate()?.time ?: 0L }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser != null) handleFirestoreError(e, OperationType.LIST, "profile_visits")
            throw e
        }
        emit(fetchVisitors())
        profileVisitorsRefreshSignal.collect { emit(fetchVisitors()) }
    }

    override suspend fun recordProfileVisit(targetUid: String, myProfile: UserProfile?) {
        val uid = auth.currentUser?.takeIf { isGoogleAuthenticatedUser(it) }?.uid ?: return
        if (targetUid.isBlank() || targetUid == uid) return
        val visitId = "visit_${uid}_${targetUid}"
        val docRef = db.collection("profile_visits").document(visitId)
        val visitorName = myProfile?.displayName?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 60) } ?: "Member"
        val payload = mutableMapOf<String, Any?>(
            "visitId" to visitId,
            "visitorId" to uid,
            "visitedUserId" to targetUid,
            "visitorName" to visitorName,
            "visitedAt" to FieldValue.serverTimestamp()
        )
        myProfile?.photoUrl?.trim()?.takeIf { it.isNotBlank() && it.length <= 65000 }?.let {
            payload["visitorPhotoUrl"] = it
        }
        try {
            docRef.set(payload).await()
            createCrossUserNotification(
                targetUid = targetUid,
                type = "PROFILE_VISIT",
                title = "👀 $visitorName visited your profile",
                body = "$visitorName checked out your profile on SOGO CHAT & MEET.",
                data = uid
            )
            profileVisitorsRefreshSignal.tryEmit(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    override suspend fun sendSayHi(targetMember: UserProfile, myProfile: UserProfile?) {
        val uid = requireUserId()
        val targetUid = targetMember.userId
        if (targetUid.isBlank() || targetUid == uid) return
        val convId = ensureConversationExists(targetUid)
        sendMessageInternal(
            conversationId = convId,
            receiverId = targetUid,
            content = "👋 Hi ${targetMember.displayName}! Let's chat and be friends!",
            type = "TEXT",
            mediaUrl = null,
            notifyRecipient = false
        )
        val senderLabel = myProfile?.displayName?.trim()?.ifBlank { "Someone" } ?: "Someone"
        createCrossUserNotification(
            targetUid = targetUid,
            type = "SAY_HI",
            title = "👋 $senderLabel said Hi!",
            body = "$senderLabel sent you a friendly wave. Open chat to reply!",
            data = convId
        )
    }

    // --- Friend Requests & Friends ---

    override fun getFriendRequestIdForUsers(otherUid: String): String {
        val uid = requireUserId()
        val pair = listOf(uid, otherUid).sorted()
        return "fr_${pair[0]}_${pair[1]}"
    }

    override fun observeFriendRequests(): Flow<List<FriendRequest>> = flow {
        val uid = requireUserId()
        val path = "friend_requests"
        db.collection("friend_requests")
            .whereArrayContains("participantUids", uid)
            .limit(FRIEND_REQUESTS_LIMIT)
            .snapshots()
            .map { snapshot -> snapshot.toObjects(FriendRequest::class.java) }
            .catch { error ->
                if (error !is CancellationException && auth.currentUser != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    override suspend fun sendFriendRequest(targetUid: String) {
        val uid = requireUserId()
        val cleanTarget = targetUid.trim()
        if (cleanTarget.isBlank() || cleanTarget == uid) return
        val reqId = getFriendRequestIdForUsers(cleanTarget)
        val docRef = db.collection("friend_requests").document(reqId)
        val participants = listOf(uid, cleanTarget).sorted()

        try {
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val existing = existingSnap.toObject(FriendRequest::class.java)
                if (existing != null && existing.status == "PENDING" && existing.recipientId == uid) {
                    docRef.update(
                        mapOf(
                            "status" to "ACCEPTED",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                // Request already PENDING or ACCEPTED; prevent duplicate friend requests
                return
            }

            val payload = mapOf(
                "requestId" to reqId,
                "requesterId" to uid,
                "recipientId" to targetUid,
                "participantUids" to participants,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            createCrossUserNotification(
                targetUid = targetUid,
                type = "FRIEND_REQUEST",
                title = "🤝 New Friend Request",
                body = "A SOGO member wants to connect with you as a friend!",
                data = uid
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    override suspend fun acceptFriendRequest(requestId: String) {
        val uid = requireUserId()
        val docRef = db.collection("friend_requests").document(requestId)
        try {
            val snap = docRef.get().await()
            val req = snap.toObject(FriendRequest::class.java)
            docRef.update(
                mapOf(
                    "status" to "ACCEPTED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (req != null && req.requesterId.isNotBlank() && req.requesterId != uid) {
                createCrossUserNotification(
                    targetUid = req.requesterId,
                    type = "FRIEND_ACCEPTED",
                    title = "🤝 Friend Request Accepted",
                    body = "You are now connected as friends on SOGO CHAT & MEET!",
                    data = uid
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    override suspend fun removeFriendOrRequest(otherUid: String) {
        val uid = requireUserId()
        val cleanOther = otherUid.trim()
        if (cleanOther.isBlank() || cleanOther == uid) return
        val reqId = getFriendRequestIdForUsers(cleanOther)
        val docRef = db.collection("friend_requests").document(reqId)
        try {
            val existingSnap = docRef.get().await()
            if (!existingSnap.exists()) return
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    // --- Free Live Audio & Video Call Signaling (Open to all non-blocked members) ---

    override fun observeCallSessions(): Flow<List<CallSession>> = flow {
        val uid = requireUserId()
        val path = "call_sessions"
        db.collection("call_sessions")
            .whereArrayContains("participantUids", uid)
            .limit(CALL_SESSIONS_LIMIT)
            .snapshots()
            .map { snapshot -> snapshot.toObjects(CallSession::class.java) }
            .catch { error ->
                if (error !is CancellationException && auth.currentUser != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    override suspend fun fetchCallSessionById(callId: String): CallSession? {
        val uid = requireUserId()
        val cleanId = callId.trim()
        if (cleanId.isBlank()) return null
        val docRef = db.collection("call_sessions").document(cleanId)
        return try {
            val snap = docRef.get().await()
            val session = snap.toObject(CallSession::class.java) ?: return null
            if (uid !in session.participantUids) null else session
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun createCallSession(
        callee: UserProfile,
        callerName: String,
        callerPhotoUrl: String?,
        callType: String,
        offerSdp: String
    ): String {
        val uid = requireUserId()
        val nowMs = System.currentTimeMillis()
        val existingSessions = runCatching {
            db.collection("call_sessions")
                .whereArrayContains("participantUids", uid)
                .limit(CALL_SESSIONS_LIMIT)
                .get()
                .await()
                .toObjects(CallSession::class.java)
        }.getOrDefault(emptyList())

        val activeAnswered = existingSessions.firstOrNull { it.status == "ANSWERED" }
        if (activeAnswered != null) {
            throw IllegalStateException("You already have an active call in progress.")
        }

        val activeRecentRinging = existingSessions.firstOrNull { session ->
            val createdMs = session.createdAt?.toDate()?.time
            session.status == "RINGING" &&
                createdMs != null &&
                (nowMs - createdMs) <= 45_000L
        }
        if (activeRecentRinging != null) {
            throw IllegalStateException("Another call is currently ringing. End it before starting a new call.")
        }

        // End any stale unclosed ringing sessions involving this caller before placing a new call
        existingSessions
            .filter { it.status == "RINGING" && it.callerId == uid }
            .forEach { stale ->
                runCatching {
                    db.collection("call_sessions").document(stale.callId).update(
                        mapOf(
                            "status" to "ENDED",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

        // Enforce callee call permission settings cleanly before writing signaling doc
        val latestCallee = runCatching {
            db.collection("users").document(callee.userId).get().await().toObject(UserProfile::class.java)
        }.getOrNull() ?: callee
        val myBlockSnap = runCatching {
            db.collection("user_blocks").document("block_${uid}_${callee.userId}").get().await()
        }.getOrNull()
        val theirBlockSnap = runCatching {
            db.collection("user_blocks").document("block_${callee.userId}_${uid}").get().await()
        }.getOrNull()
        val isBlockedPair = myBlockSnap?.exists() == true || theirBlockSnap?.exists() == true
        val pairSorted = listOf(uid, callee.userId).sorted()
        val friendReqSnap = runCatching {
            db.collection("friend_requests").document("fr_${pairSorted[0]}_${pairSorted[1]}").get().await()
        }.getOrNull()
        val friendStatus = when {
            friendReqSnap?.exists() != true -> FriendStatus.NONE
            friendReqSnap.getString("status") == "ACCEPTED" -> FriendStatus.FRIENDS
            friendReqSnap.getString("requesterId") == uid -> FriendStatus.REQUEST_SENT
            else -> FriendStatus.REQUEST_RECEIVED
        }
        val matchSnap = runCatching {
            db.collection("dating_matches").document("match_${pairSorted[0]}_${pairSorted[1]}").get().await()
        }.getOrNull()
        val isMatched = matchSnap?.exists() == true && matchSnap.getString("status") == "MATCHED"
        val eligibility = CallPermissionEvaluator.evaluate(
            callerUid = uid,
            callee = latestCallee,
            isBlocked = isBlockedPair,
            friendStatus = friendStatus,
            isMatched = isMatched
        )
        if (eligibility is CallEligibilityResult.Denied) {
            throw IllegalStateException(eligibility.reason)
        }

        val callId = "call_${UUID.randomUUID().toString().replace("-", "")}"
        val participants = listOf(uid, callee.userId).sorted()
        val docRef = db.collection("call_sessions").document(callId)
        val payload = mutableMapOf<String, Any?>(
            "callId" to callId,
            "callerId" to uid,
            "callerName" to SogoEmojiTextHelper.safeTruncate(callerName.trim().ifBlank { "Member" }, 60),
            "calleeId" to callee.userId,
            "calleeName" to SogoEmojiTextHelper.safeTruncate(callee.displayName.trim().ifBlank { "Member" }, 60),
            "participantUids" to participants,
            "callType" to if (callType == "AUDIO") "AUDIO" else "VIDEO",
            "status" to "RINGING",
            "offerSdp" to offerSdp,
            "durationSeconds" to 0L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        callerPhotoUrl?.takeIf { it.isNotBlank() && it.length <= 65000 }?.let {
            payload["callerPhotoUrl"] = it
        }
        callee.photoUrl?.takeIf { it.isNotBlank() && it.length <= 65000 }?.let {
            payload["calleePhotoUrl"] = it
        }
        try {
            docRef.set(payload).await()
            createCrossUserNotification(
                targetUid = callee.userId,
                type = "INCOMING_CALL",
                title = if (callType == "AUDIO") "📞 Incoming Audio Call" else "📹 Incoming Video Call",
                body = "${callerName.trim().ifBlank { "Someone" }} is calling you on SOGO.",
                data = callId
            )
            return callId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    override suspend fun answerCallSession(callId: String, answerSdp: String) {
        requireUserId()
        val docRef = db.collection("call_sessions").document(callId)
        try {
            docRef.update(
                mapOf(
                    "status" to "ANSWERED",
                    "answerSdp" to answerSdp,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    override suspend fun sendCallRenegotiationOffer(callId: String, offerSdp: String, seq: Long) {
        val uid = requireUserId()
        val cleanCallId = callId.trim()
        val cleanSdp = offerSdp.trim()
        if (cleanCallId.isBlank() || cleanSdp.isBlank() || cleanSdp.length > 50000) return
        val docRef = db.collection("call_sessions").document(cleanCallId)
        try {
            docRef.update(
                mapOf(
                    "renegotiationOfferSdp" to cleanSdp,
                    "renegotiationAnswerSdp" to null,
                    "renegotiationByUid" to uid,
                    "renegotiationSeq" to seq.coerceIn(1L, 100L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            }
        } catch (_: Exception) {
        }
    }

    override suspend fun sendCallRenegotiationAnswer(callId: String, answerSdp: String) {
        requireUserId()
        val cleanCallId = callId.trim()
        val cleanSdp = answerSdp.trim()
        if (cleanCallId.isBlank() || cleanSdp.isBlank() || cleanSdp.length > 50000) return
        val docRef = db.collection("call_sessions").document(cleanCallId)
        try {
            docRef.update(
                mapOf(
                    "renegotiationAnswerSdp" to cleanSdp,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            }
        } catch (_: Exception) {
        }
    }

    override suspend fun updateCallStatus(callId: String, status: String) {
        finishCallSession(callId = callId, status = status, durationSeconds = 0L, endedReason = null)
    }

    override suspend fun finishCallSession(
        callId: String,
        status: String,
        durationSeconds: Long,
        endedReason: String?
    ) {
        requireUserId()
        val docRef = db.collection("call_sessions").document(callId)
        val payload = mutableMapOf<String, Any?>(
            "status" to status,
            "durationSeconds" to durationSeconds.coerceIn(0L, 86_400L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        endedReason?.trim()?.takeIf { it.isNotBlank() }?.let {
            payload["endedReason"] = it.take(80)
        }
        try {
            docRef.update(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    override suspend fun addIceCandidate(
        callId: String,
        participantUids: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ) {
        val uid = requireUserId()
        val candId = "cand_${UUID.randomUUID().toString().replace("-", "")}"
        val docRef = db.collection("call_sessions").document(callId)
            .collection("candidates").document(candId)
        val payload = mapOf(
            "candidateId" to candId,
            "senderId" to uid,
            "participantUids" to participantUids,
            "sdpMid" to sdpMid.take(64),
            "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32),
            "candidate" to candidate,
            "createdAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
        }
    }

    override fun observeIceCandidates(callId: String): Flow<List<IceCandidateRecord>> = flow {
        val uid = requireUserId()
        val path = "call_sessions/$callId/candidates"
        db.collection("call_sessions").document(callId).collection("candidates")
            .whereArrayContains("participantUids", uid)
            .limit(ICE_CANDIDATES_LIMIT)
            .snapshots()
            .map { snapshot -> snapshot.toObjects(IceCandidateRecord::class.java) }
            .catch { error ->
                if (error !is CancellationException && auth.currentUser != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    override suspend fun saveFcmToken(token: String) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank() || cleanToken.length > 4096) return
        val uid = auth.currentUser?.takeIf { isGoogleAuthenticatedUser(it) }?.uid ?: return
        val tokenId = computeFcmTokenId(cleanToken)
        val docRef = db.collection("users").document(uid)
            .collection("fcm_tokens").document(tokenId)
        val payload = mapOf(
            "tokenId" to tokenId,
            "userId" to uid,
            "token" to cleanToken,
            "platform" to "ANDROID",
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            // Do not crash sign-in/app if updated fcm_tokens Firestore rules have not been deployed yet
            if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                handleFirestoreError(e, OperationType.WRITE, docRef.path)
            }
        } catch (_: Exception) {
        }
    }

    override suspend fun removeFcmToken(token: String) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return
        val uid = auth.currentUser?.uid ?: return
        val tokenId = computeFcmTokenId(cleanToken)
        try {
            db.collection("users").document(uid)
                .collection("fcm_tokens").document(tokenId)
                .delete()
                .await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private fun computeFcmTokenId(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(32)
        return "tok_$hex"
    }

    // --- Everyday Activities Community Feed, Likes, Comments, Photo Upload & Emoji Reactions ---

    override fun observeActivityPosts(): Flow<List<ActivityPost>> = flow {
        requireUserId()
        emit(fetchActivityPostsSnapshot())
        activitiesRefreshSignal.collect {
            emit(fetchActivityPostsSnapshot())
        }
    }

    private suspend fun fetchActivityPostsSnapshot(): List<ActivityPost> {
        val path = ACTIVITIES_COLLECTION
        return try {
            val snap = db.collection(ACTIVITIES_COLLECTION)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(ACTIVITY_POSTS_LIMIT)
                .get()
                .await()
            cachedActivityPosts = snap.toObjects(ActivityPost::class.java)
            lastActivitiesFetchMs = System.currentTimeMillis()
            cachedActivityPosts
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser != null) {
                handleFirestoreError(e, OperationType.LIST, path)
            }
            throw e
        }
    }

    override suspend fun refreshActivityPosts(force: Boolean) {
        requireUserId()
        val now = System.currentTimeMillis()
        if (!force && (now - lastActivitiesFetchMs) < FEED_REFRESH_COOLDOWN_MS && cachedActivityPosts.isNotEmpty()) {
            return
        }
        fetchActivityPostsSnapshot()
        activitiesRefreshSignal.tryEmit(Unit)
    }

    override fun observeMyActivityReactions(): Flow<Map<String, String>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/activity_reactions"
        suspend fun fetchReactions(): Map<String, String> = try {
            db.collection("users").document(uid).collection("activity_reactions")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(ACTIVITY_REACTIONS_LIMIT)
                .get()
                .await()
                .documents
                .mapNotNull { doc ->
                    val postId = doc.getString("postId") ?: doc.id
                    val emoji = doc.getString("emoji")
                    if (!emoji.isNullOrBlank()) postId to emoji else null
                }.toMap()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser != null) handleFirestoreError(e, OperationType.LIST, path)
            throw e
        }
        emit(fetchReactions())
        activityReactionsRefreshSignal.collect { emit(fetchReactions()) }
    }

    override suspend fun createActivityPost(
        authorProfile: UserProfile?,
        content: String,
        moodEmoji: String,
        activityTag: String,
        imageUrl: String?
    ): String = createActivityPostInGroup(
        authorProfile = authorProfile,
        content = content,
        moodEmoji = moodEmoji,
        activityTag = activityTag,
        imageUrl = imageUrl,
        groupId = null,
        groupName = null
    )

    override suspend fun createActivityPostInGroup(
        authorProfile: UserProfile?,
        content: String,
        moodEmoji: String,
        activityTag: String,
        imageUrl: String?,
        groupId: String?,
        groupName: String?
    ): String {
        val uid = requireUserId()
        val trimmedContent = SogoEmojiTextHelper.safeTruncate(content.trim(), 500)
        require(trimmedContent.isNotEmpty()) { "Activity post cannot be empty." }

        val postId = "post_${UUID.randomUUID().toString().replace("-", "")}"
        val docRef = db.collection(ACTIVITIES_COLLECTION).document(postId)
        val cleanAuthorName = SogoEmojiTextHelper.safeTruncate(authorProfile?.displayName?.trim()?.ifBlank { "SOGO Member" } ?: "SOGO Member", 60)
        val cleanUsername = SogoEmojiTextHelper.safeTruncate(authorProfile?.username?.trim()?.takeIf { it.isNotBlank() } ?: cleanAuthorName, 60)
        val cleanActivityType = SogoEmojiTextHelper.safeTruncate(activityTag.trim().ifBlank { "General Activities" }, 40)
        val cleanMoodEmoji = SogoEmojiTextHelper.safeTruncateEmoji(moodEmoji, 16).ifBlank { "✨" }
        val payload = mutableMapOf<String, Any?>(
            "postId" to postId,
            "userId" to uid,
            "authorId" to uid,
            "username" to cleanUsername,
            "authorName" to cleanAuthorName,
            "activityType" to cleanActivityType,
            "activityTag" to cleanActivityType,
            "moodEmoji" to cleanMoodEmoji,
            "content" to trimmedContent,
            "likes" to emptyList<String>(),
            "commentIds" to emptyList<String>(),
            "reactionCounts" to emptyMap<String, Long>(),
            "totalReactions" to 0L,
            "commentCount" to 0L,
            "shareCount" to 0L,
            "timestamp" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        authorProfile?.username?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 32) }?.let {
            payload["authorUsername"] = it
        }
        authorProfile?.photoUrl?.takeIf { it.isNotBlank() && it.length <= 65000 }?.let {
            payload["authorPhotoUrl"] = it
        }
        authorProfile?.city?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 60) }?.let {
            payload["authorCity"] = it
        }
        authorProfile?.country?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 60) }?.let {
            payload["authorCountry"] = it
        }
        val normalizedImageUrl = imageUrl?.trim()?.takeIf { it.isNotBlank() }
        if (normalizedImageUrl != null) {
            require(normalizedImageUrl.length <= 65000) {
                "Attached photo exceeds upload size limit. Please choose or crop a smaller photo."
            }
            payload["imageUrl"] = normalizedImageUrl
        }
        groupId?.trim()?.takeIf { it.isNotBlank() }?.take(128)?.let { gid ->
            payload["groupId"] = gid
            groupName?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 80) }?.let { gname ->
                payload["groupName"] = gname
            }
        }

        try {
            docRef.set(payload).await()
            activitiesRefreshSignal.tryEmit(Unit)
            return postId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    override suspend fun toggleActivityLike(postId: String) {
        val uid = requireUserId()
        if (postId.isBlank()) return
        val postRef = db.collection(ACTIVITIES_COLLECTION).document(postId)
        try {
            db.runTransaction { transaction ->
                val postSnap = transaction.get(postRef)
                if (!postSnap.exists()) return@runTransaction null
                val currentLikes = (postSnap.get("likes") as? List<*>)
                    ?.filterIsInstance<String>()
                    ?.distinct()
                    ?.toMutableList()
                    ?: mutableListOf()
                if (currentLikes.contains(uid)) {
                    currentLikes.remove(uid)
                } else {
                    currentLikes.add(uid)
                }
                transaction.update(
                    postRef,
                    mapOf(
                        "likes" to currentLikes,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
            activitiesRefreshSignal.tryEmit(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, postRef.path)
            throw e
        }
    }

    override suspend fun toggleActivityReaction(postId: String, emoji: String) {
        val uid = requireUserId()
        val cleanEmoji = SogoEmojiTextHelper.safeTruncateEmoji(emoji, 16)
        if (cleanEmoji.isEmpty()) return

        val postRef = db.collection(ACTIVITIES_COLLECTION).document(postId)
        val reactionRef = db.collection("users").document(uid)
            .collection("activity_reactions").document(postId)

        try {
            db.runTransaction { transaction ->
                val postSnap = transaction.get(postRef)
                if (!postSnap.exists()) return@runTransaction null

                val reactionSnap = transaction.get(reactionRef)
                val existingEmoji = reactionSnap.getString("emoji")

                val currentCountsRaw = postSnap.get("reactionCounts") as? Map<*, *>
                val updatedCounts = mutableMapOf<String, Long>()
                currentCountsRaw?.forEach { (key, value) ->
                    val k = key as? String
                    val v = (value as? Number)?.toLong() ?: 0L
                    if (!k.isNullOrBlank() && v > 0L) {
                        updatedCounts[k] = v
                    }
                }

                if (existingEmoji == cleanEmoji) {
                    // Remove reaction
                    val nextCount = (updatedCounts[cleanEmoji] ?: 1L) - 1L
                    if (nextCount > 0L) {
                        updatedCounts[cleanEmoji] = nextCount
                    } else {
                        updatedCounts.remove(cleanEmoji)
                    }
                    transaction.delete(reactionRef)
                } else {
                    // Decrement previous emoji if switching reactions
                    if (!existingEmoji.isNullOrBlank()) {
                        val prevNext = (updatedCounts[existingEmoji] ?: 1L) - 1L
                        if (prevNext > 0L) {
                            updatedCounts[existingEmoji] = prevNext
                        } else {
                            updatedCounts.remove(existingEmoji)
                        }
                    }
                    // Increment new emoji (preserve up to 40 distinct emoji buckets)
                    if (updatedCounts.containsKey(cleanEmoji) || updatedCounts.size < 40) {
                        updatedCounts[cleanEmoji] = (updatedCounts[cleanEmoji] ?: 0L) + 1L
                    }
                    transaction.set(
                        reactionRef,
                        mapOf(
                            "userId" to uid,
                            "postId" to postId,
                            "emoji" to cleanEmoji,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val newTotal = updatedCounts.values.sum().coerceAtLeast(0L)
                transaction.update(
                    postRef,
                    mapOf(
                        "reactionCounts" to updatedCounts,
                        "totalReactions" to newTotal,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
            activitiesRefreshSignal.tryEmit(Unit)
            activityReactionsRefreshSignal.tryEmit(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, postRef.path)
            throw e
        }
    }

    override suspend fun deleteActivityPost(postId: String) {
        val uid = requireUserId()
        val postRef = db.collection(ACTIVITIES_COLLECTION).document(postId)
        val ownReactionRef = db.collection("users").document(uid)
            .collection("activity_reactions").document(postId)
        try {
            try {
                ownReactionRef.delete().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {}
            postRef.delete().await()
            activitiesRefreshSignal.tryEmit(Unit)
            activityReactionsRefreshSignal.tryEmit(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, postRef.path)
            throw e
        }
    }

    override fun observeActivityComments(postId: String): Flow<List<ActivityComment>> = flow {
        requireUserId()
        if (postId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "$ACTIVITIES_COLLECTION/$postId/comments"
        db.collection(ACTIVITIES_COLLECTION).document(postId).collection("comments")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limit(100L)
            .snapshots()
            .map { snap -> snap.toObjects(ActivityComment::class.java) }
            .catch { error ->
                if (error !is CancellationException && auth.currentUser != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    override suspend fun addActivityComment(
        postId: String,
        authorProfile: UserProfile?,
        content: String
    ) {
        replyToActivityComment(
            postId = postId,
            authorProfile = authorProfile,
            content = content,
            parentCommentId = null,
            replyToAuthorName = null,
            parentCommentAuthorId = null
        )
    }

    override suspend fun replyToActivityComment(
        postId: String,
        authorProfile: UserProfile?,
        content: String,
        parentCommentId: String?,
        replyToAuthorName: String?,
        parentCommentAuthorId: String?
    ) {
        val uid = requireUserId()
        val trimmed = SogoEmojiTextHelper.safeTruncate(content.trim(), 500)
        require(trimmed.isNotEmpty()) { "Comment cannot be empty." }
        val commentId = "cmt_${UUID.randomUUID().toString().replace("-", "")}"
        val postRef = db.collection(ACTIVITIES_COLLECTION).document(postId)
        val commentRef = postRef.collection("comments").document(commentId)
        val authorLabel = SogoEmojiTextHelper.safeTruncate(authorProfile?.displayName?.trim()?.ifBlank { "Member" } ?: "Member", 60)
        val payload = mutableMapOf<String, Any?>(
            "commentId" to commentId,
            "postId" to postId,
            "authorId" to uid,
            "authorName" to authorLabel,
            "content" to trimmed,
            "createdAt" to FieldValue.serverTimestamp()
        )
        authorProfile?.photoUrl?.trim()?.takeIf { it.isNotBlank() && it.length <= 65000 }?.let {
            payload["authorPhotoUrl"] = it
        }
        parentCommentId?.trim()?.takeIf { it.isNotBlank() }?.take(128)?.let {
            payload["parentCommentId"] = it
        }
        replyToAuthorName?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 60) }?.let {
            payload["replyToAuthorName"] = it
        }
        try {
            val postSnap = runCatching { postRef.get().await() }.getOrNull()
            val postAuthorId = postSnap?.getString("authorId") ?: postSnap?.getString("userId")
            commentRef.set(payload).await()
            postRef.update(
                mapOf(
                    "commentIds" to FieldValue.arrayUnion(commentId),
                    "commentCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            activitiesRefreshSignal.tryEmit(Unit)
            if (!postAuthorId.isNullOrBlank() && postAuthorId != uid) {
                createCrossUserNotification(
                    targetUid = postAuthorId,
                    type = "ACTIVITY_COMMENT",
                    title = "💬 $authorLabel commented on your post",
                    body = SogoEmojiTextHelper.safeTruncate(trimmed, 120),
                    data = postId
                )
            }
            if (!parentCommentAuthorId.isNullOrBlank() && parentCommentAuthorId != uid && parentCommentAuthorId != postAuthorId) {
                createCrossUserNotification(
                    targetUid = parentCommentAuthorId,
                    type = "COMMENT_REPLY",
                    title = "↩️ $authorLabel replied to your comment",
                    body = SogoEmojiTextHelper.safeTruncate(trimmed, 120),
                    data = postId
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, commentRef.path)
            throw e
        }
    }

    override suspend fun deleteActivityComment(postId: String, commentId: String) {
        requireUserId()
        val postRef = db.collection(ACTIVITIES_COLLECTION).document(postId)
        val commentRef = postRef.collection("comments").document(commentId)
        try {
            commentRef.delete().await()
            db.runTransaction { tx ->
                val postSnap = tx.get(postRef)
                val current = postSnap.getLong("commentCount") ?: 0L
                val existingIds = (postSnap.get("commentIds") as? List<*>)
                    ?.filterIsInstance<String>()
                    ?.filterNot { it == commentId }
                    ?: emptyList()
                tx.update(
                    postRef,
                    mapOf(
                        "commentIds" to existingIds,
                        "commentCount" to (current - 1L).coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
            activitiesRefreshSignal.tryEmit(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, commentRef.path)
            throw e
        }
    }

    override suspend fun shareActivityPost(postId: String) {
        requireUserId()
        if (postId.isBlank()) return
        val postRef = db.collection(ACTIVITIES_COLLECTION).document(postId)
        try {
            postRef.update(
                mapOf(
                    "shareCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            activitiesRefreshSignal.tryEmit(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, postRef.path)
        }
    }

    override suspend fun reportActivityPost(
        post: ActivityPost,
        reason: String,
        details: String?
    ) {
        val uid = requireUserId()
        val postOwnerId = post.resolvedUserId
        if (postOwnerId == uid || postOwnerId.isBlank()) {
            throw IllegalArgumentException("You cannot report your own post.")
        }
        val reportId = "areport_${UUID.randomUUID().toString().replace("-", "")}"
        val docRef = db.collection("activity_reports").document(reportId)
        val payload = mutableMapOf<String, Any?>(
            "reportId" to reportId,
            "reporterId" to uid,
            "postId" to post.resolvedPostId,
            "authorId" to postOwnerId,
            "postExcerpt" to SogoEmojiTextHelper.safeTruncate(post.content.trim().ifBlank { "[Activity photo]" }, 500),
            "reason" to SogoEmojiTextHelper.safeTruncate(reason.trim().ifBlank { "Inappropriate content" }, 100),
            "status" to "PENDING",
            "createdAt" to FieldValue.serverTimestamp()
        )
        details?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 1000) }?.let {
            payload["details"] = it
        }
        try {
            docRef.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    override suspend fun toggleChatMessageReaction(conversationId: String, messageId: String, emoji: String) {
        val uid = requireUserId()
        val cleanEmoji = SogoEmojiTextHelper.safeTruncateEmoji(emoji, 16)
        if (cleanEmoji.isEmpty()) return

        val msgRef = db.collection("conversations").document(conversationId)
            .collection("messages").document(messageId)
        try {
            db.runTransaction { transaction ->
                val snap = transaction.get(msgRef)
                if (!snap.exists()) return@runTransaction null
                val rawReactions = snap.get("reactions") as? Map<*, *>
                val nextReactions = mutableMapOf<String, String>()
                rawReactions?.forEach { (k, v) ->
                    val key = k as? String
                    val value = v as? String
                    if (!key.isNullOrBlank() && !value.isNullOrBlank()) {
                        nextReactions[key] = value
                    }
                }
                if (nextReactions[uid] == cleanEmoji) {
                    nextReactions.remove(uid)
                } else {
                    nextReactions[uid] = cleanEmoji
                }
                transaction.update(msgRef, mapOf("reactions" to nextReactions))
                null
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            throw e
        }
    }

    /**
     * Deletes the signed-in user's owner-scoped records and Firebase Auth account.
     *
     * Safety sequence:
     * 1. Validate active Auth session and reauthenticate first (or enforce recent sign-in window)
     *    before mutating Firestore so failed/cancelled Auth verification preserves existing data.
     * 2. Remove owner-deletable Firestore documents: user_presence/{uid}, owner notifications,
     *    owner blocks, and users/{uid}. Note: Shared conversations (delete=false in rules) and
     *    immutable safety reports require a server-side Cloud Function for cross-user cleanup.
     * 3. Delete Firebase Auth account.
     */
    override suspend fun deleteUserAccount(googleIdToken: String?) {
        val currentUser = auth.currentUser
            ?: throw IllegalStateException("User must be signed in before deleting their account.")
        val uid = currentUser.uid

        // Step 1: Confirm Auth credential freshness BEFORE deleting any Firestore records
        if (!googleIdToken.isNullOrBlank()) {
            val credential = GoogleAuthProvider.getCredential(googleIdToken, null)
            currentUser.reauthenticate(credential).await()
            currentUser.reload().await()
        } else {
            currentUser.reload().await()
            val lastSignInMs = currentUser.metadata?.lastSignInTimestamp ?: 0L
            val sessionAgeMs = if (lastSignInMs > 0L) System.currentTimeMillis() - lastSignInMs else Long.MAX_VALUE
            if (sessionAgeMs > RECENT_LOGIN_THRESHOLD_MS) {
                throw RecentLoginRequiredException()
            }
        }

        val docRef = db.collection("users").document(uid)
        val presenceRef = db.collection("user_presence").document(uid)
        var userBackupData: Map<String, Any>? = null
        try {
            userBackupData = docRef.get().await().data

            // Step 2: Delete owner-deletable Firestore documents while Auth token is still valid
            try {
                presenceRef.delete().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {}

            val ownNotifications = try {
                db.collection("notifications").whereEqualTo("userId", uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownNotifications?.documents?.forEach { doc ->
                try {
                    doc.reference.delete().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }

            val ownBlocks = try {
                db.collection("user_blocks").whereEqualTo("blockerId", uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownBlocks?.documents?.forEach { doc ->
                try {
                    doc.reference.delete().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }

            val ownFriendRequests = try {
                db.collection("friend_requests").whereArrayContains("participantUids", uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownFriendRequests?.documents?.forEach { doc ->
                try {
                    doc.reference.delete().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }

            val ownCallSessions = try {
                db.collection("call_sessions").whereArrayContains("participantUids", uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownCallSessions?.documents?.forEach { doc ->
                try {
                    doc.reference.delete().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }

            val ownActivities = try {
                db.collection(ACTIVITIES_COLLECTION).whereEqualTo("userId", uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownActivities?.documents?.forEach { doc ->
                try {
                    doc.reference.delete().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }

            val ownActivityPosts = try {
                db.collection("activity_posts").whereEqualTo("authorId", uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownActivityPosts?.documents?.forEach { doc ->
                try {
                    doc.reference.delete().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }

            val ownActivityReactions = try {
                db.collection("users").document(uid).collection("activity_reactions").get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownActivityReactions?.documents?.forEach { doc ->
                try {
                    doc.reference.delete().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }

            val ownGalleryPhotos = try {
                db.collection("users").document(uid).collection("gallery_photos").get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownGalleryPhotos?.documents?.forEach { doc ->
                try { doc.reference.delete().await() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }

            val ownFollows = try {
                db.collection("user_follows").whereEqualTo("followerId", uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownFollows?.documents?.forEach { doc ->
                try { doc.reference.delete().await() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }

            val ownFavorites = try {
                db.collection("user_favorites").whereEqualTo("userId", uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownFavorites?.documents?.forEach { doc ->
                try { doc.reference.delete().await() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }

            val ownProfileLikes = try {
                db.collection("profile_likes").whereEqualTo("likerId", uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownProfileLikes?.documents?.forEach { doc ->
                try { doc.reference.delete().await() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }

            val ownFcmTokens = try {
                db.collection("users").document(uid).collection("fcm_tokens").get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownFcmTokens?.documents?.forEach { doc ->
                try { doc.reference.delete().await() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }

            val ownPrefs = try {
                db.collection("users").document(uid).collection("preferences").get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownPrefs?.documents?.forEach { doc ->
                try { doc.reference.delete().await() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }

            val ownDatingLikes = try {
                db.collection("dating_likes").whereEqualTo("likerId", uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownDatingLikes?.documents?.forEach { doc ->
                try { doc.reference.delete().await() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }

            val ownDatingPasses = try {
                db.collection("dating_passes").whereEqualTo("userId", uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownDatingPasses?.documents?.forEach { doc ->
                try { doc.reference.delete().await() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }

            val ownStories = try {
                db.collection("stories").whereEqualTo("authorId", uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownStories?.documents?.forEach { doc ->
                try { doc.reference.delete().await() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }

            val ownGroupMemberships = try {
                db.collection("community_group_members").whereEqualTo("userId", uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownGroupMemberships?.documents?.forEach { doc ->
                try { doc.reference.delete().await() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }

            val ownProfileVisits = try {
                db.collection("profile_visits").whereEqualTo("visitorId", uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownProfileVisits?.documents?.forEach { doc ->
                try { doc.reference.delete().await() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }

            val ownDatingMatches = try {
                db.collection("dating_matches").whereArrayContains("participantUids", uid).get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { null }
            ownDatingMatches?.documents?.forEach { doc ->
                try { doc.reference.delete().await() } catch (e: CancellationException) { throw e } catch (_: Exception) {}
            }

            try {
                db.collection("users").document(uid)
                    .collection("private_profile").document("settings")
                    .delete().await()
            } catch (e: CancellationException) { throw e } catch (_: Exception) {}

            docRef.delete().await()
            lastCommittedPresenceByUid.remove(uid)

            // Step 3: Delete Firebase Authentication account
            currentUser.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            if (userBackupData != null) {
                try {
                    docRef.set(sanitizeUserDocForCreateRollback(userBackupData, uid)).await()
                } catch (_: Exception) {}
            }
            throw RecentLoginRequiredException("Recent sign-in verification required before deleting account.")
        } catch (e: Exception) {
            if (userBackupData != null && auth.currentUser != null) {
                try {
                    docRef.set(sanitizeUserDocForCreateRollback(userBackupData, uid)).await()
                } catch (_: Exception) {}
            }
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    // --- Global Dating Swipes, Mutual Matches, Call Permissions & Notification Preferences ---

    override fun observeDatingLikesGiven(): Flow<List<DatingLikeRecord>> = flow {
        val uid = requireUserId()
        db.collection("dating_likes")
            .whereEqualTo("likerId", uid)
            .limit(200L)
            .snapshots()
            .map { snap -> snap.toObjects(DatingLikeRecord::class.java) }
            .catch { error ->
                if (error !is CancellationException && auth.currentUser != null) {
                    handleFirestoreError(error, OperationType.LIST, "dating_likes")
                }
                throw error
            }
            .collect { emit(it) }
    }

    override fun observeDatingLikesReceived(): Flow<List<DatingLikeRecord>> = flow {
        val uid = requireUserId()
        db.collection("dating_likes")
            .whereEqualTo("likedId", uid)
            .limit(200L)
            .snapshots()
            .map { snap ->
                snap.toObjects(DatingLikeRecord::class.java)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                if (error !is CancellationException && auth.currentUser != null) {
                    handleFirestoreError(error, OperationType.LIST, "dating_likes")
                }
                throw error
            }
            .collect { emit(it) }
    }

    override fun observeDatingPassIds(): Flow<Set<String>> = flow {
        val uid = requireUserId()
        suspend fun fetchPasses(): Set<String> = try {
            db.collection("dating_passes")
                .whereEqualTo("userId", uid)
                .limit(200L)
                .get()
                .await()
                .documents
                .mapNotNull { it.getString("passedId") }
                .toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptySet()
        }
        emit(fetchPasses())
        datingPassesRefreshSignal.collect { emit(fetchPasses()) }
    }

    override fun observeDatingMatches(): Flow<List<DatingMatchRecord>> = flow {
        val uid = requireUserId()
        db.collection("dating_matches")
            .whereArrayContains("participantUids", uid)
            .limit(150L)
            .snapshots()
            .map { snap ->
                snap.toObjects(DatingMatchRecord::class.java)
                    .filter { it.status == "MATCHED" }
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                if (error !is CancellationException && auth.currentUser != null) {
                    handleFirestoreError(error, OperationType.LIST, "dating_matches")
                }
                throw error
            }
            .collect { emit(it) }
    }

    override suspend fun swipeLikeUser(
        targetMember: UserProfile,
        myProfile: UserProfile?,
        isSuperLike: Boolean
    ): DatingMatchRecord? {
        val uid = requireUserId()
        val targetUid = targetMember.userId.trim()
        if (targetUid.isBlank() || targetUid == uid) return null

        val likeId = "dlike_${uid}_${targetUid}"
        val likeRef = db.collection("dating_likes").document(likeId)
        val myName = myProfile?.displayName?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 60) } ?: "SOGO Member"

        try {
            val existingLike = likeRef.get().await()
            if (!existingLike.exists()) {
                val payload = mutableMapOf<String, Any?>(
                    "likeId" to likeId,
                    "likerId" to uid,
                    "likedId" to targetUid,
                    "isSuperLike" to isSuperLike,
                    "likerName" to myName,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                myProfile?.photoUrl?.trim()?.takeIf { it.isNotBlank() && it.length <= 65000 }?.let {
                    payload["likerPhotoUrl"] = it
                }
                likeRef.set(payload).await()
            }

            runCatching {
                db.collection("dating_passes").document("dpass_${uid}_${targetUid}").delete().await()
                datingPassesRefreshSignal.tryEmit(Unit)
            }

            val reverseLikeId = "dlike_${targetUid}_${uid}"
            val reverseSnap = db.collection("dating_likes").document(reverseLikeId).get().await()
            if (reverseSnap.exists()) {
                val pair = listOf(uid, targetUid).sorted()
                val matchId = "match_${pair[0]}_${pair[1]}"
                val matchRef = db.collection("dating_matches").document(matchId)
                val existingMatch = matchRef.get().await()
                val isSuperMatch = isSuperLike || (reverseSnap.getBoolean("isSuperLike") == true)
                if (!existingMatch.exists()) {
                    val matchPayload = mapOf(
                        "matchId" to matchId,
                        "participantUids" to pair,
                        "status" to "MATCHED",
                        "initiatorId" to uid,
                        "isSuperMatch" to isSuperMatch,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    matchRef.set(matchPayload).await()
                    createCrossUserNotification(
                        targetUid = targetUid,
                        type = "MUTUAL_MATCH",
                        title = "💘 It's a Mutual Match!",
                        body = "$myName liked you back! Say hi or start a call.",
                        data = uid
                    )
                }
                return DatingMatchRecord(
                    id = matchId,
                    matchId = matchId,
                    participantUids = pair,
                    status = "MATCHED",
                    initiatorId = uid,
                    isSuperMatch = isSuperMatch
                )
            } else {
                createCrossUserNotification(
                    targetUid = targetUid,
                    type = if (isSuperLike) "SUPER_LIKE" else "DATING_LIKE",
                    title = if (isSuperLike) "⭐ $myName Super Liked you!" else "💖 $myName liked your profile",
                    body = "Open Likes to see who liked you and match back!",
                    data = uid
                )
                return null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, likeRef.path)
            throw e
        }
    }

    override suspend fun passDatingUser(targetUid: String) {
        val uid = requireUserId()
        val cleanTarget = targetUid.trim()
        if (cleanTarget.isBlank() || cleanTarget == uid) return
        val passId = "dpass_${uid}_${cleanTarget}"
        val docRef = db.collection("dating_passes").document(passId)
        try {
            docRef.set(
                mapOf(
                    "passId" to passId,
                    "userId" to uid,
                    "passedId" to cleanTarget,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            datingPassesRefreshSignal.tryEmit(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
        }
    }

    override suspend fun unmatchDatingUser(matchId: String) {
        requireUserId()
        if (matchId.isBlank()) return
        val docRef = db.collection("dating_matches").document(matchId)
        try {
            docRef.update(
                mapOf(
                    "status" to "UNMATCHED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    override suspend fun updateCallPermissionSettings(callPermission: String, directCallsEnabled: Boolean) {
        val uid = requireUserId()
        val safePermission = CallPermissionMode.fromWire(callPermission).wireValue
        val docRef = db.collection("users").document(uid)
        try {
            docRef.update(
                mapOf(
                    "callPermission" to safePermission,
                    "directCallsEnabled" to directCallsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    override fun observeNotificationPreferences(): Flow<NotificationPreferences> = flow {
        val uid = requireUserId()
        db.collection("users").document(uid)
            .collection("preferences").document("notifications")
            .snapshots()
            .map { snap -> snap.toObject(NotificationPreferences::class.java) ?: NotificationPreferences(userId = uid) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(NotificationPreferences(userId = uid))
            }
            .collect { emit(it) }
    }

    override suspend fun saveNotificationPreferences(preferences: NotificationPreferences) {
        val uid = requireUserId()
        val docRef = db.collection("users").document(uid)
            .collection("preferences").document("notifications")
        try {
            docRef.set(
                mapOf(
                    "prefId" to "notifications",
                    "userId" to uid,
                    "chatMessagesEnabled" to preferences.chatMessagesEnabled,
                    "likesEnabled" to preferences.likesEnabled,
                    "matchesEnabled" to preferences.matchesEnabled,
                    "callsEnabled" to preferences.callsEnabled,
                    "friendRequestsEnabled" to preferences.friendRequestsEnabled,
                    "activityAlertsEnabled" to preferences.activityAlertsEnabled,
                    "followersEnabled" to preferences.followersEnabled,
                    "communityActivityEnabled" to preferences.communityActivityEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    // --- 24h Ephemeral Stories & Community Groups ---

    override fun observeStories(): Flow<List<StoryRecord>> = flow {
        val uid = requireUserId()
        suspend fun fetchStories(): List<StoryRecord> {
            val now = Timestamp.now()
            val publicOrFriends = runCatching {
                db.collection("stories")
                    .whereIn("privacy", listOf("PUBLIC", "FRIENDS"))
                    .whereGreaterThan("expiresAt", now)
                    .limit(80L)
                    .get()
                    .await()
                    .toObjects(StoryRecord::class.java)
            }.getOrDefault(emptyList())
            val ownStories = runCatching {
                db.collection("stories")
                    .whereEqualTo("authorId", uid)
                    .whereGreaterThan("expiresAt", now)
                    .limit(20L)
                    .get()
                    .await()
                    .toObjects(StoryRecord::class.java)
            }.getOrDefault(emptyList())
            return (publicOrFriends + ownStories)
                .distinctBy { it.storyId.ifBlank { it.id } }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
        emit(fetchStories())
        storiesRefreshSignal.collect { emit(fetchStories()) }
    }

    override suspend fun refreshStories() {
        storiesRefreshSignal.tryEmit(Unit)
    }

    override suspend fun createStory(
        authorProfile: UserProfile?,
        text: String,
        mediaUrl: String?,
        backgroundHex: String,
        privacy: String
    ): String {
        val uid = requireUserId()
        val safeText = SogoEmojiTextHelper.safeTruncate(text.trim(), 300)
        val safeMedia = mediaUrl?.trim()?.takeIf { it.isNotBlank() && it.length <= 65000 }
        require(safeText.isNotEmpty() || safeMedia != null) { "Add story text or a photo first." }

        val storyId = "st_${UUID.randomUUID().toString().replace("-", "")}"
        val expiresAt = Timestamp(java.util.Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))
        val safePrivacy = privacy.takeIf { it in setOf("PUBLIC", "FRIENDS", "ONLY_ME") } ?: "FRIENDS"
        val safeBg = backgroundHex.trim().takeIf { it.length in 4..16 } ?: "#9E1B32"
        val payload = mutableMapOf<String, Any?>(
            "storyId" to storyId,
            "authorId" to uid,
            "authorName" to SogoEmojiTextHelper.safeTruncate(authorProfile?.displayName?.trim()?.ifBlank { "SOGO Member" } ?: "SOGO Member", 60),
            "text" to safeText,
            "backgroundHex" to safeBg,
            "privacy" to safePrivacy,
            "viewerIds" to emptyList<String>(),
            "reactions" to emptyMap<String, String>(),
            "createdAt" to FieldValue.serverTimestamp(),
            "expiresAt" to expiresAt
        )
        authorProfile?.photoUrl?.trim()?.takeIf { it.isNotBlank() && it.length <= 65000 }?.let {
            payload["authorPhotoUrl"] = it
        }
        authorProfile?.country?.trim()?.takeIf { it.isNotBlank() }?.let { SogoEmojiTextHelper.safeTruncate(it, 60) }?.let {
            payload["authorCountry"] = it
        }
        if (safeMedia != null) {
            payload["mediaUrl"] = safeMedia
        }

        val docRef = db.collection("stories").document(storyId)
        try {
            docRef.set(payload).await()
            storiesRefreshSignal.tryEmit(Unit)
            return storyId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    override suspend fun markStoryViewed(storyId: String) {
        val uid = requireUserId()
        if (storyId.isBlank()) return
        val storyRef = db.collection("stories").document(storyId)
        runCatching {
            db.runTransaction { tx ->
                val snap = tx.get(storyRef)
                if (!snap.exists() || snap.getString("authorId") == uid) return@runTransaction null
                val viewers = (snap.get("viewerIds") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                if (uid in viewers) return@runTransaction null
                tx.update(storyRef, mapOf("viewerIds" to viewers + uid))
                null
            }.await()
            storiesRefreshSignal.tryEmit(Unit)
        }
    }

    override suspend fun reactToStory(storyId: String, emoji: String, authorId: String) {
        val uid = requireUserId()
        val cleanEmoji = SogoEmojiTextHelper.safeTruncateEmoji(emoji, 16)
        if (storyId.isBlank() || cleanEmoji.isEmpty()) return
        val storyRef = db.collection("stories").document(storyId)
        try {
            db.runTransaction { tx ->
                val snap = tx.get(storyRef)
                if (!snap.exists()) return@runTransaction null
                if (snap.getString("privacy") == "ONLY_ME" && snap.getString("authorId") != uid) {
                    return@runTransaction null
                }
                val viewers = (snap.get("viewerIds") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                val nextViewers = if (uid in viewers || snap.getString("authorId") == uid) viewers else viewers + uid
                val rawReactions = snap.get("reactions") as? Map<*, *>
                val nextReactions = mutableMapOf<String, String>()
                rawReactions?.forEach { (k, v) ->
                    val key = k as? String
                    val value = v as? String
                    if (!key.isNullOrBlank() && !value.isNullOrBlank()) nextReactions[key] = value
                }
                if (nextReactions[uid] == cleanEmoji) {
                    nextReactions.remove(uid)
                } else {
                    nextReactions[uid] = cleanEmoji
                }
                tx.update(
                    storyRef,
                    mapOf(
                        "viewerIds" to nextViewers,
                        "reactions" to nextReactions
                    )
                )
                null
            }.await()
            storiesRefreshSignal.tryEmit(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, storyRef.path)
        }
    }

    override suspend fun deleteStory(storyId: String) {
        requireUserId()
        if (storyId.isBlank()) return
        val docRef = db.collection("stories").document(storyId)
        try {
            docRef.delete().await()
            storiesRefreshSignal.tryEmit(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    override suspend fun replyToStory(story: StoryRecord, myProfile: UserProfile?, messageText: String) {
        val uid = requireUserId()
        val trimmed = SogoEmojiTextHelper.safeTruncate(messageText.trim(), 1000)
        if (trimmed.isEmpty() || story.authorId.isBlank() || story.authorId == uid) return
        val convId = ensureConversationExists(story.authorId)
        val preview = SogoEmojiTextHelper.safeTruncate(story.text.ifBlank { "Photo story" }, 80)
        sendMessageInternal(
            conversationId = convId,
            receiverId = story.authorId,
            content = trimmed,
            type = "TEXT",
            mediaUrl = null,
            replyToMessageId = story.storyId,
            replyToSenderName = "${story.authorName}'s Story",
            replyToContent = preview,
            notifyRecipient = false
        )
        val senderLabel = myProfile?.displayName?.trim()?.ifBlank { "Someone" } ?: "Someone"
        createCrossUserNotification(
            targetUid = story.authorId,
            type = "STORY_REPLY",
            title = "💬 $senderLabel replied to your story",
            body = SogoEmojiTextHelper.safeTruncate(trimmed, 120),
            data = story.storyId
        )
    }

    override fun observeCommunityGroups(): Flow<List<CommunityGroup>> = flow {
        requireUserId()
        suspend fun fetchGroups(): List<CommunityGroup> = try {
            db.collection("community_groups")
                .orderBy("memberCount", Query.Direction.DESCENDING)
                .limit(60L)
                .get()
                .await()
                .toObjects(CommunityGroup::class.java)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        emit(fetchGroups())
        groupsRefreshSignal.collect { emit(fetchGroups()) }
    }

    override fun observeMyGroupIds(): Flow<Set<String>> = flow {
        val uid = requireUserId()
        suspend fun fetchMembershipIds(): Set<String> = try {
            db.collection("community_group_members")
                .whereEqualTo("userId", uid)
                .limit(100L)
                .get()
                .await()
                .toObjects(GroupMembership::class.java)
                .mapNotNull { it.groupId.takeIf(String::isNotBlank) }
                .toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptySet()
        }
        emit(fetchMembershipIds())
        groupsRefreshSignal.collect { emit(fetchMembershipIds()) }
    }

    override suspend fun refreshCommunityGroups() {
        groupsRefreshSignal.tryEmit(Unit)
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
        val uid = requireUserId()
        val cleanName = SogoEmojiTextHelper.safeTruncate(name.trim(), 60)
        val cleanDesc = SogoEmojiTextHelper.safeTruncate(description.trim(), 300)
        require(cleanName.length >= 2 && cleanDesc.length >= 4) {
            "Enter a group name (2+ chars) and description (4+ chars)."
        }
        val groupId = "grp_${UUID.randomUUID().toString().replace("-", "")}"
        val groupRef = db.collection("community_groups").document(groupId)
        val memberId = "cgm_${groupId}_${uid}"
        val memberRef = db.collection("community_group_members").document(memberId)

        val groupPayload = mapOf(
            "groupId" to groupId,
            "name" to cleanName,
            "description" to cleanDesc,
            "category" to SogoEmojiTextHelper.safeTruncate(category.trim().ifBlank { "Global Culture" }, 40),
            "language" to SogoEmojiTextHelper.safeTruncate(language.trim().ifBlank { "English" }, 40),
            "countryScope" to SogoEmojiTextHelper.safeTruncate(countryScope.trim().ifBlank { "Global" }, 60),
            "coverEmoji" to SogoEmojiTextHelper.safeTruncateEmoji(coverEmoji, 16).ifBlank { "🌍" },
            "creatorId" to uid,
            "creatorName" to SogoEmojiTextHelper.safeTruncate(authorProfile?.displayName?.trim()?.ifBlank { "SOGO Member" } ?: "SOGO Member", 60),
            "memberCount" to 1L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val memberPayload = mapOf(
            "membershipId" to memberId,
            "groupId" to groupId,
            "userId" to uid,
            "role" to "CREATOR",
            "joinedAt" to FieldValue.serverTimestamp()
        )
        try {
            db.batch().apply {
                set(groupRef, groupPayload)
                set(memberRef, memberPayload)
            }.commit().await()
            groupsRefreshSignal.tryEmit(Unit)
            return groupId
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, groupRef.path)
            throw e
        }
    }

    override suspend fun toggleGroupMembership(groupId: String, currentlyJoined: Boolean) {
        val uid = requireUserId()
        if (groupId.isBlank()) return
        val groupRef = db.collection("community_groups").document(groupId)
        val memberId = "cgm_${groupId}_${uid}"
        val memberRef = db.collection("community_group_members").document(memberId)
        try {
            db.batch().apply {
                if (currentlyJoined) {
                    delete(memberRef)
                    update(
                        groupRef,
                        mapOf(
                            "memberCount" to FieldValue.increment(-1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    set(
                        memberRef,
                        mapOf(
                            "membershipId" to memberId,
                            "groupId" to groupId,
                            "userId" to uid,
                            "role" to "MEMBER",
                            "joinedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    update(
                        groupRef,
                        mapOf(
                            "memberCount" to FieldValue.increment(1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.commit().await()
            groupsRefreshSignal.tryEmit(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, groupRef.path)
            throw e
        }
    }

    companion object {
        private const val RECENT_LOGIN_THRESHOLD_MS = 4 * 60 * 1000L
        private const val MEMBERS_PAGE_SIZE = 60L
        private const val ONLINE_MEMBERS_LIST_LIMIT = 100L
        private const val MAX_CACHED_MEMBERS = 300
        private const val FEED_REFRESH_COOLDOWN_MS = 10_000L
        private const val PRESENCE_THROTTLE_MS = 15_000L
        private const val BLOCKS_LIMIT = 250L
        private const val CONVERSATIONS_LIMIT = 40L
        private const val MESSAGES_LIMIT = 100L
        private const val NOTIFICATIONS_LIMIT = 30L
        private const val FRIEND_REQUESTS_LIMIT = 150L
        private const val CALL_SESSIONS_LIMIT = 20L
        private const val ICE_CANDIDATES_LIMIT = 50L
        private const val ACTIVITIES_COLLECTION = "activities"
        private const val ACTIVITY_POSTS_LIMIT = 50L
        private const val ACTIVITY_REACTIONS_LIMIT = 100L

        private val USER_CREATE_ALLOWED_FIELDS = setOf(
            "userId", "username", "displayName", "photoUrl", "coverPhotoUrl",
            "age", "gender", "country", "city", "aboutMe", "personality", "hobbies",
            "interests", "lookingFor", "relationshipStatus", "preferredGender", "preferredMinAge",
            "preferredMaxAge", "preferredCountry", "isOnline",
            "accountStatus", "hideFromDiscovery",
            "hideOnlineStatus", "hideAge", "hideLocation",
            "callPermission", "directCallsEnabled", "datingBioPrompt",
            "languages", "preferredLanguage", "activityStatus",
            "profilePrivacy", "storyPrivacy", "messageRequestMode",
            "role", "lastActive", "createdAt", "updatedAt"
        )

        internal fun sanitizeUserDocForCreateRollback(
            raw: Map<String, Any>,
            uid: String
        ): Map<String, Any> {
            val sanitized = LinkedHashMap<String, Any>(raw.size + 3)
            for ((key, value) in raw) {
                if (key in USER_CREATE_ALLOWED_FIELDS) {
                    sanitized[key] = value
                }
            }
            sanitized["userId"] = uid
            if (sanitized.containsKey("accountStatus")) {
                sanitized["accountStatus"] = "ACTIVE"
            }
            val roleValue = sanitized["role"] as? String
            if (roleValue != null && roleValue != "member") {
                sanitized.remove("role")
            }
            if (sanitized["hideOnlineStatus"] == true && sanitized["isOnline"] == true) {
                sanitized["isOnline"] = false
            }
            if (!sanitized.containsKey("createdAt")) {
                sanitized["createdAt"] = FieldValue.serverTimestamp()
            }
            if (!sanitized.containsKey("updatedAt")) {
                sanitized["updatedAt"] = FieldValue.serverTimestamp()
            }
            return sanitized
        }

        fun getFirestoreInstance(context: Context): FirebaseFirestore {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            return if (dbId.isBlank() || dbId == "(default)") {
                FirebaseFirestore.getInstance()
            } else {
                FirebaseFirestore.getInstance(dbId)
            }
        }
    }
}
