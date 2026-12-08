package com.example.data.dating

import com.example.data.matching.MatchRecommender
import com.example.data.model.FriendStatus
import com.example.data.model.NotificationPreferences
import com.example.data.model.NotificationRecord
import com.example.data.model.UserProfile
import com.example.ui.common.MemberPresenceFormatter
import java.util.concurrent.ConcurrentHashMap

data class ProfileCompletionSummary(
    val percent: Int,
    val completedItems: List<String>,
    val missingItems: List<String>
) {
    val isComplete: Boolean get() = percent >= 100
}

object ProfileCompletionCalculator {
    fun calculate(profile: UserProfile?, galleryCount: Int = 0): ProfileCompletionSummary {
        if (profile == null) {
            return ProfileCompletionSummary(
                percent = 0,
                completedItems = emptyList(),
                missingItems = listOf(
                    "Display name & username",
                    "Profile photo",
                    "About me bio",
                    "Interests & hobbies",
                    "Dating goal & relationship status",
                    "City & country",
                    "Gallery photo"
                )
            )
        }

        val checks = listOf(
            ("Display name" to 15) to profile.displayName.isNotBlank(),
            ("Username" to 10) to !profile.username.isNullOrBlank(),
            ("Profile photo" to 20) to !profile.photoUrl.isNullOrBlank(),
            ("About me bio" to 15) to (!profile.aboutMe.isNullOrBlank() && profile.aboutMe.trim().length >= 12),
            ("Interests & hobbies" to 15) to (profile.interests.isNotEmpty() || profile.hobbies.isNotEmpty()),
            ("Dating goal & status" to 10) to (!profile.lookingFor.isNullOrBlank() && !profile.relationshipStatus.isNullOrBlank()),
            ("City & country" to 5) to (profile.country.isNotBlank() && !profile.city.isNullOrBlank()),
            ("Gallery photo" to 10) to (galleryCount > 0 || !profile.coverPhotoUrl.isNullOrBlank())
        )

        var score = 0
        val completed = mutableListOf<String>()
        val missing = mutableListOf<String>()
        checks.forEach { (item, passed) ->
            if (passed) {
                score += item.second
                completed += item.first
            } else {
                missing += item.first
            }
        }
        return ProfileCompletionSummary(
            percent = score.coerceIn(0, 100),
            completedItems = completed,
            missingItems = missing
        )
    }
}

enum class CallPermissionMode(val wireValue: String, val label: String) {
    EVERYONE("EVERYONE", "Everyone"),
    FRIENDS_AND_MATCHES("FRIENDS_AND_MATCHES", "Friends & Matches Only"),
    NONE("NONE", "No One (Disable Calls)");

    companion object {
        fun fromWire(value: String?): CallPermissionMode = when (value?.trim()?.uppercase()) {
            "FRIENDS_AND_MATCHES" -> FRIENDS_AND_MATCHES
            "NONE" -> NONE
            else -> EVERYONE
        }
    }
}

sealed interface CallEligibilityResult {
    data object Allowed : CallEligibilityResult
    data class Denied(val reason: String) : CallEligibilityResult
}

object CallPermissionEvaluator {
    fun evaluate(
        callerUid: String?,
        callee: UserProfile,
        isBlocked: Boolean,
        friendStatus: FriendStatus,
        isMatched: Boolean
    ): CallEligibilityResult {
        if (callerUid.isNullOrBlank()) {
            return CallEligibilityResult.Denied("Sign in with Google to place a call.")
        }
        if (callee.userId == callerUid) {
            return CallEligibilityResult.Denied("You cannot call your own account.")
        }
        if (isBlocked) {
            return CallEligibilityResult.Denied("Calls are restricted because one of you blocked the other.")
        }
        if (callee.accountStatus.equals("SUSPENDED", ignoreCase = true)) {
            return CallEligibilityResult.Denied("This member account is currently unavailable.")
        }
        if (!callee.directCallsEnabled) {
            return CallEligibilityResult.Denied("${callee.displayName} has disabled direct audio & video calls.")
        }
        return when (CallPermissionMode.fromWire(callee.callPermission)) {
            CallPermissionMode.EVERYONE -> CallEligibilityResult.Allowed
            CallPermissionMode.NONE -> CallEligibilityResult.Denied(
                "${callee.displayName} does not accept incoming calls right now."
            )
            CallPermissionMode.FRIENDS_AND_MATCHES -> {
                if (friendStatus == FriendStatus.FRIENDS || isMatched) {
                    CallEligibilityResult.Allowed
                } else {
                    CallEligibilityResult.Denied(
                        "${callee.displayName} only accepts calls from Friends or Mutual Matches."
                    )
                }
            }
        }
    }
}

sealed interface RateLimitDecision {
    data object Allowed : RateLimitDecision
    data class Blocked(val remainingSeconds: Long) : RateLimitDecision
}

class CallRateLimiter(
    private val cooldownMs: Long = 30_000L,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val lastAttemptByCallee = ConcurrentHashMap<String, Long>()

    fun checkAndRecordAttempt(calleeUid: String): RateLimitDecision {
        val cleanId = calleeUid.trim()
        if (cleanId.isBlank()) return RateLimitDecision.Allowed
        val now = nowProvider()
        val prev = lastAttemptByCallee[cleanId]
        if (prev != null) {
            val elapsed = now - prev
            if (elapsed in 0 until cooldownMs) {
                val remainingSec = ((cooldownMs - elapsed) + 999L) / 1000L
                return RateLimitDecision.Blocked(remainingSec.coerceAtLeast(1L))
            }
        }
        lastAttemptByCallee[cleanId] = now
        return RateLimitDecision.Allowed
    }

    fun clearCallee(calleeUid: String) {
        lastAttemptByCallee.remove(calleeUid.trim())
    }
}

data class DatingDeckFilter(
    val gender: String = "ALL", // "ALL", "Female", "Male", "Non-Binary"
    val minAge: Int = 18,
    val maxAge: Int = 80,
    val country: String = "ALL", // "ALL", "Philippines", "Overseas", or specific country name
    val sameCityOnly: Boolean = false,
    val onlineOnly: Boolean = false,
    val relationshipGoal: String = "ALL",
    val mutualInterestsOnly: Boolean = false
)

enum class ProximityTier(val label: String, val priorityBoost: Int) {
    SAME_CITY("Same City", 30),
    SAME_COUNTRY("Same Country", 15),
    GLOBAL("Global Community", 0)
}

data class DatingDeckCandidate(
    val profile: UserProfile,
    val compatibilityScore: Int,
    val mutualInterests: List<String>,
    val proximityTier: ProximityTier,
    val isOnline: Boolean
)

object DatingDiscoveryEngine {
    fun buildDeck(
        currentUser: UserProfile?,
        allMembers: List<UserProfile>,
        blockedUserIds: Set<String>,
        alreadyLikedIds: Set<String>,
        alreadyPassedIds: Set<String>,
        filter: DatingDeckFilter,
        nowMs: Long = System.currentTimeMillis()
    ): List<DatingDeckCandidate> {
        val currentUid = currentUser?.userId
        val swipedIds = alreadyLikedIds + alreadyPassedIds
        val safeMinAge = filter.minAge.coerceIn(18, 120)
        val safeMaxAge = filter.maxAge.coerceIn(safeMinAge, 120)

        return allMembers
            .asSequence()
            .filter { member ->
                MatchRecommender.isDiscoverableMember(member, currentUid, blockedUserIds) &&
                    !swipedIds.contains(member.userId)
            }
            .mapNotNull { member ->
                val isOnline = MemberPresenceFormatter.isEffectivelyOnline(member, nowMs)
                if (filter.onlineOnly && !isOnline) return@mapNotNull null

                if (filter.gender != "ALL" && !member.gender.equals(filter.gender, ignoreCase = true)) {
                    return@mapNotNull null
                }

                if (member.age < safeMinAge || member.age > safeMaxAge) {
                    return@mapNotNull null
                }

                when (filter.country) {
                    "ALL" -> Unit
                    "Philippines" -> if (!member.country.equals("Philippines", ignoreCase = true)) return@mapNotNull null
                    "Overseas" -> if (member.country.equals("Philippines", ignoreCase = true)) return@mapNotNull null
                    else -> if (!member.country.equals(filter.country, ignoreCase = true)) return@mapNotNull null
                }

                val myCity = currentUser?.city?.trim()?.takeIf { it.isNotBlank() }
                val memberCity = member.city?.trim()?.takeIf { it.isNotBlank() }
                val sameCity = !member.hideLocation &&
                    currentUser?.hideLocation != true &&
                    myCity != null &&
                    memberCity != null &&
                    myCity.equals(memberCity, ignoreCase = true)

                if (filter.sameCityOnly && !sameCity) return@mapNotNull null

                if (filter.relationshipGoal != "ALL") {
                    val targetGoal = member.lookingFor.orEmpty()
                    if (!targetGoal.contains(filter.relationshipGoal, ignoreCase = true)) {
                        return@mapNotNull null
                    }
                }

                val mutual = MatchRecommender.computeMutualInterests(currentUser, member)
                if (filter.mutualInterestsOnly && mutual.isEmpty()) return@mapNotNull null

                val sameCountry = !member.hideLocation &&
                    currentUser?.hideLocation != true &&
                    currentUser != null &&
                    currentUser.country.isNotBlank() &&
                    member.country.equals(currentUser.country, ignoreCase = true)

                val proximityTier = when {
                    sameCity -> ProximityTier.SAME_CITY
                    sameCountry -> ProximityTier.SAME_COUNTRY
                    else -> ProximityTier.GLOBAL
                }

                val rec = MatchRecommender.scoreCandidate(currentUser, member, nowMs)
                val normalizedPercent = (rec.matchScore + proximityTier.priorityBoost)
                    .coerceIn(50, 99)

                DatingDeckCandidate(
                    profile = member,
                    compatibilityScore = normalizedPercent,
                    mutualInterests = mutual,
                    proximityTier = proximityTier,
                    isOnline = isOnline
                )
            }
            .sortedWith(
                compareByDescending<DatingDeckCandidate> { it.proximityTier.priorityBoost }
                    .thenByDescending { it.isOnline }
                    .thenByDescending { it.compatibilityScore }
                    .thenByDescending { it.profile.updatedAt?.toDate()?.time ?: 0L }
            )
            .toList()
    }
}

sealed interface NotificationDeepLinkTarget {
    data object OpenLikes : NotificationDeepLinkTarget
    data object OpenMatches : NotificationDeepLinkTarget
    data class OpenChatPartner(val partnerUid: String, val openChatTab: Boolean = false) : NotificationDeepLinkTarget
    data class OpenCall(val partnerUid: String?, val callId: String?) : NotificationDeepLinkTarget
    data object DismissOnly : NotificationDeepLinkTarget
}

object NotificationRouter {
    fun shouldOpenChatTab(type: String): Boolean =
        type.trim().uppercase() in setOf("CHAT_MESSAGE", "SAY_HI", "STORY_REPLY")

    fun resolveTarget(notification: NotificationRecord): NotificationDeepLinkTarget {
        val senderUid = notification.senderId?.takeIf { it.isNotBlank() }
            ?: notification.data?.takeIf { it.isNotBlank() && !it.startsWith("conv_") && !it.startsWith("call_") }
        return when (notification.type.trim().uppercase()) {
            "DATING_LIKE", "SUPER_LIKE", "PROFILE_LIKE", "FRIEND_REQUEST" -> NotificationDeepLinkTarget.OpenLikes
            "MUTUAL_MATCH", "FRIEND_ACCEPTED" -> {
                NotificationDeepLinkTarget.OpenMatches
            }
            "CHAT_MESSAGE", "SAY_HI", "STORY_REPLY",
            "PROFILE_VISIT", "ACTIVITY_REACTION", "ACTIVITY_COMMENT",
            "NEW_FOLLOWER", "COMMENT_REPLY", "COMMUNITY_ACTIVITY" -> {
                if (senderUid != null) {
                    NotificationDeepLinkTarget.OpenChatPartner(senderUid)
                } else {
                    NotificationDeepLinkTarget.DismissOnly
                }
            }
            "INCOMING_CALL", "MISSED_CALL" -> NotificationDeepLinkTarget.OpenCall(
                partnerUid = senderUid,
                callId = notification.data?.takeIf { it.startsWith("call_") }
            )
            "SYSTEM" -> {
                val callId = notification.data?.takeIf { it.startsWith("call_") }
                if (callId != null) {
                    NotificationDeepLinkTarget.OpenCall(partnerUid = senderUid, callId = callId)
                } else if (senderUid != null) {
                    NotificationDeepLinkTarget.OpenChatPartner(senderUid)
                } else {
                    NotificationDeepLinkTarget.DismissOnly
                }
            }
            else -> {
                if (senderUid != null) NotificationDeepLinkTarget.OpenChatPartner(senderUid)
                else NotificationDeepLinkTarget.DismissOnly
            }
        }
    }

    fun isTypeEnabled(type: String, prefs: NotificationPreferences): Boolean = when (type.trim().uppercase()) {
        "CHAT_MESSAGE", "SAY_HI" -> prefs.chatMessagesEnabled
        "DATING_LIKE", "SUPER_LIKE", "PROFILE_LIKE" -> prefs.likesEnabled
        "MUTUAL_MATCH" -> prefs.matchesEnabled
        "INCOMING_CALL", "MISSED_CALL" -> prefs.callsEnabled
        "FRIEND_REQUEST", "FRIEND_ACCEPTED" -> prefs.friendRequestsEnabled
        "NEW_FOLLOWER" -> prefs.followersEnabled
        "ACTIVITY_REACTION", "ACTIVITY_COMMENT" -> prefs.activityAlertsEnabled
        "COMMENT_REPLY", "STORY_REPLY", "COMMUNITY_ACTIVITY" ->
            prefs.activityAlertsEnabled && prefs.communityActivityEnabled
        else -> true
    }
}

object CallDurationFormatter {
    fun formatDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        if (safe == 0L) return "No answer"
        val mins = safe / 60L
        val secs = safe % 60L
        return if (mins > 0L) {
            String.format("%dm %02ds", mins, secs)
        } else {
            "${secs}s"
        }
    }
}
