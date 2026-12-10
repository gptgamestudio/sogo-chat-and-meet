package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WavingHand
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.matching.RecommendedMember
import com.example.data.model.FriendStatus
import com.example.data.model.StoryRecord
import com.example.data.model.UserProfile
import com.example.ui.common.MemberPresenceFormatter
import com.example.ui.common.PresenceDot
import com.example.ui.localization.LocalSogoStrings
import com.example.ui.theme.AlertRed
import com.example.ui.theme.BurgundyDark
import com.example.ui.theme.BurgundyLight
import com.example.ui.theme.BurgundyPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.MatteBlackCard
import com.example.ui.theme.MatteBlackSurface
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.OutlineGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextWhite

@Composable
fun HomeTabContent(
    uiState: DashboardUiState,
    onEditProfile: () -> Unit,
    onOpenMembersTab: () -> Unit,
    onOpenActivitiesTab: () -> Unit,
    onOpenProfileTab: () -> Unit,
    onOpenConversationsInbox: () -> Unit,
    onUpdateSearchQuery: (String) -> Unit,
    onToggleOnlineOnly: () -> Unit,
    onToggleOfflineOnly: () -> Unit,
    onToggleFriendsOnly: () -> Unit,
    onSelectMember: (UserProfile) -> Unit,
    onVideoCallMember: (UserProfile) -> Unit,
    onSayHiMember: (UserProfile) -> Unit,
    onFriendAction: (UserProfile) -> Unit,
    onAcceptFriendRequest: (String) -> Unit,
    onDeclineFriendRequest: (String) -> Unit,
    onReactActivity: (String, String) -> Unit,
    onOpenSafetyGuidelines: () -> Unit = {},
    rewardCredits: Int = 0,
    onRefreshFeed: () -> Unit = {},
    onBoostProfile: () -> Unit = {},
    onWatchRewardedAd: () -> Unit = {},
    onOpenCreateStory: () -> Unit = {},
    onOpenStory: (StoryRecord) -> Unit = {},
    onOpenMemberStories: ((StoryMemberGroup) -> Unit)? = null,
    onOpenEditStatus: () -> Unit = {},
    onOpenFriendsTab: () -> Unit = onOpenMembersTab,
    onToggleActiveToday: () -> Unit = {},
    onOpenActiveToday: () -> Unit = onOpenMembersTab,
    modifier: Modifier = Modifier
) {
    val palette = LocalSogoPalette.current
    val strings = LocalSogoStrings.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    val myUid = uiState.currentUserProfile?.userId

    val onlineFriends = remember(uiState.onlineMembers, uiState.friendStatusByUserId) {
        uiState.onlineMembers.filter { uiState.friendStatusByUserId[it.userId] == FriendStatus.FRIENDS }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_tab_content"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Premium Member Profile Hero Card + 4 Live Counters
        item(key = "pro_hero_profile_card") {
            HeroProfileHeaderCard(
                profile = uiState.currentUserProfile,
                friendsCount = uiState.friendsCount,
                onlineNowCount = uiState.actualOnlineCount,
                activeTodayCount = uiState.activeTodayCount,
                messagesCount = uiState.unreadMessagesCount,
                likesCount = uiState.receivedLikesCount,
                rewardCredits = rewardCredits,
                isBoostingProfile = uiState.isBoostingProfile,
                onEditProfile = onEditProfile,
                onOpenEditStatus = onOpenEditStatus,
                onBoostProfile = onBoostProfile,
                onWatchRewardedAd = onWatchRewardedAd,
                onOpenFriends = onOpenFriendsTab,
                onOpenOnline = {
                    if (uiState.actualOnlineCount > 0) {
                        if (!uiState.filter.onlineOnly) onToggleOnlineOnly()
                        onOpenMembersTab()
                    } else if (uiState.activeTodayCount > 0) {
                        onOpenActiveToday()
                    } else {
                        onOpenMembersTab()
                    }
                },
                onOpenMessages = onOpenConversationsInbox,
                onOpenLikes = onOpenProfileTab
            )
        }

        // 2. Classic Segmented Pill Switcher preserving existing testTags
        item(key = "home_segment_switcher") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = palette.burgundy,
                    border = BorderStroke(1.dp, palette.gold),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onOpenMembersTab() }
                        .testTag("dashboard_tab_members")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(
                            text = "👥 Members (${uiState.members.size})",
                            color = GoldLight,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = palette.surfaceVariant,
                    border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onOpenActivitiesTab() }
                        .testTag("dashboard_tab_activities")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                        Text(
                            text = "✨ Activities (${uiState.activityPosts.size})",
                            color = accentHeader,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 3. 24h Stories Row
        item(key = "home_stories_row") {
            StoriesSection(
                currentUserProfile = uiState.currentUserProfile,
                stories = uiState.stories,
                onAddStoryClick = onOpenCreateStory,
                onOpenStory = onOpenStory,
                onOpenMemberStories = onOpenMemberStories
            )
        }

        // 4. Online Friends Quick Strip
        if (onlineFriends.isNotEmpty()) {
            item(key = "home_online_friends_strip") {
                Column(
                    modifier = Modifier.testTag("home_online_friends_strip"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${strings.onlineFriendsTitle.uppercase()} (${onlineFriends.size})",
                            color = OnlineGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        )
                        TextButton(onClick = onOpenFriendsTab) {
                            Text(strings.viewAll, color = accentHeader, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(items = onlineFriends, key = { "online_fr_${it.userId}" }) { friend ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(66.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onSelectMember(friend) }
                                    .padding(vertical = 4.dp)
                            ) {
                                Box(modifier = Modifier.size(50.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .background(palette.burgundy)
                                            .border(1.5.dp, OnlineGreen, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!friend.photoUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = friend.photoUrl,
                                                contentDescription = friend.displayName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Text(
                                                text = friend.displayName.take(1).uppercase(),
                                                color = GoldLight,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(OnlineGreen)
                                            .border(2.dp, palette.background, CircleShape)
                                            .align(Alignment.BottomEnd)
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = friend.displayName,
                                    color = palette.textPrimary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Search & Quick Presence Chips
        item(key = "home_search_and_chips") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = uiState.filter.searchQuery,
                    onValueChange = onUpdateSearchQuery,
                    placeholder = {
                        Text(strings.searchMembersPlaceholder, color = palette.textDim, fontSize = 12.sp)
                    },
                    leadingIcon = {
                        Icon(imageVector = Icons.Default.Search, contentDescription = "Search members", tint = palette.gold)
                    },
                    trailingIcon = {
                        if (uiState.filter.searchQuery.isNotBlank()) {
                            IconButton(onClick = { onUpdateSearchQuery("") }) {
                                Icon(imageVector = Icons.Default.Clear, contentDescription = "Clear search", tint = palette.textMuted)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = palette.gold,
                        unfocusedBorderColor = palette.outline,
                        focusedContainerColor = palette.surface,
                        unfocusedContainerColor = palette.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("member_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val hasOnlineMembers = uiState.actualOnlineCount > 0
                    val onlineChipAccent = if (hasOnlineMembers) OnlineGreen else AlertRed
                    FilterChip(
                        selected = uiState.filter.onlineOnly,
                        onClick = onToggleOnlineOnly,
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PresenceDot(isOnline = hasOnlineMembers, dotSize = 8.dp, showOnlineHalo = false)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Online Now (${uiState.actualOnlineCount})", fontSize = 11.sp)
                            }
                        },
                        modifier = Modifier.testTag("online_only_chip"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = onlineChipAccent.copy(alpha = 0.2f),
                            selectedLabelColor = onlineChipAccent,
                            containerColor = palette.surfaceVariant,
                            labelColor = onlineChipAccent
                        )
                    )
                    val isActiveTodaySelected = uiState.filter.discoveryMode == "RECENTLY_ACTIVE"
                    val hasActiveTodayMembers = uiState.activeTodayCount > 0
                    val activeTodayAccent = if (hasActiveTodayMembers) OnlineGreen else palette.textMuted
                    FilterChip(
                        selected = isActiveTodaySelected,
                        onClick = {
                            onToggleActiveToday()
                            if (!isActiveTodaySelected && hasActiveTodayMembers) {
                                onOpenActiveToday()
                            }
                        },
                        label = {
                            Text("⏱ Active Today (${uiState.activeTodayCount})", fontSize = 11.sp)
                        },
                        modifier = Modifier.testTag("active_today_chip"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = activeTodayAccent.copy(alpha = 0.2f),
                            selectedLabelColor = activeTodayAccent,
                            containerColor = palette.surfaceVariant,
                            labelColor = if (hasActiveTodayMembers) GoldLight else palette.textMuted
                        )
                    )
                    FilterChip(
                        selected = uiState.filter.offlineOnly,
                        onClick = onToggleOfflineOnly,
                        label = { Text("🌙 Offline", fontSize = 11.sp) },
                        modifier = Modifier.testTag("offline_only_chip"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.burgundy,
                            selectedLabelColor = GoldLight,
                            containerColor = palette.surfaceVariant,
                            labelColor = palette.textMuted
                        )
                    )
                    FilterChip(
                        selected = uiState.filter.friendsOnly,
                        onClick = onToggleFriendsOnly,
                        label = { Text("💛 Friends (${uiState.friendsCount})", fontSize = 11.sp) },
                        modifier = Modifier.testTag("friends_only_chip"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.burgundy,
                            selectedLabelColor = GoldLight,
                            containerColor = palette.surfaceVariant,
                            labelColor = palette.textMuted
                        )
                    )
                }
            }
        }

        // 6. Global Discovery / Online Users You May Like Carousel
        item(key = "online_users_you_may_like") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(text = "💚 ", fontSize = 15.sp)
                        Text(
                            text = "ONLINE USERS YOU MAY LIKE",
                            color = OnlineGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onRefreshFeed,
                            enabled = !uiState.isRefreshingFeed,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("home_refresh_feed_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh online feed",
                                tint = if (uiState.isRefreshingFeed) palette.textDim else palette.gold,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        TextButton(onClick = onOpenMembersTab) {
                            Text("Discover All", color = accentHeader, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (uiState.onlineMembersYouMayLike.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = palette.card,
                        border = BorderStroke(1.dp, palette.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = if (uiState.activeTodayCount > 0) {
                                    "${uiState.activeTodayCount} real ${if (uiState.activeTodayCount == 1) "member was" else "members were"} active today"
                                } else {
                                    "No online recommended members match right now"
                                },
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Check Active Today or Discover All to start a chat anytime.",
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )
                            if (uiState.activeTodayCount > 0) {
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = onOpenActiveToday,
                                    border = BorderStroke(1.dp, OnlineGreen.copy(alpha = 0.65f)),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .heightIn(min = 42.dp)
                                        .testTag("view_active_today_button")
                                ) {
                                    Text(
                                        text = "View Active Today (${uiState.activeTodayCount})",
                                        color = OnlineGreen,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.testTag("online_recommendations_carousel")
                    ) {
                        items(
                            items = uiState.onlineMembersYouMayLike,
                            key = { "rec_${it.profile.userId}" }
                        ) { rec ->
                            OnlineRecommendationCard(
                                recommended = rec,
                                friendStatus = uiState.friendStatusByUserId[rec.profile.userId] ?: FriendStatus.NONE,
                                onViewProfile = { onSelectMember(rec.profile) },
                                onChatNow = { onSelectMember(rec.profile) },
                                onSayHi = { onSayHiMember(rec.profile) },
                                onAddFriend = { onFriendAction(rec.profile) },
                                onVideoCall = { onVideoCallMember(rec.profile) }
                            )
                        }
                    }
                }
            }
        }

        // 7. Recommended Friends Strip (Non-friends matched across global community)
        val recommendedNonFriends = uiState.suggestedMatches
            .filter { (uiState.friendStatusByUserId[it.profile.userId] ?: FriendStatus.NONE) == FriendStatus.NONE }
            .take(8)
        if (recommendedNonFriends.isNotEmpty()) {
            item(key = "home_recommended_friends") {
                Column(
                    modifier = Modifier.testTag("home_recommended_friends_strip"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.recommendedFriendsTitle.uppercase(),
                            color = accentHeader,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        )
                        TextButton(onClick = onOpenFriendsTab) {
                            Text(strings.viewAll, color = accentHeader, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(items = recommendedNonFriends, key = { "sug_${it.profile.userId}" }) { rec ->
                            val member = rec.profile
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.card,
                                border = BorderStroke(1.dp, palette.outline),
                                modifier = Modifier
                                    .width(154.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectMember(member) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(palette.burgundy),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (!member.photoUrl.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = member.photoUrl,
                                                    contentDescription = member.displayName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Text(
                                                    text = member.displayName.take(1).uppercase(),
                                                    color = GoldLight,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = member.displayName,
                                                color = palette.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = member.country,
                                                color = palette.textMuted,
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { onFriendAction(member) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 38.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.65f))
                                    ) {
                                        Text(
                                            text = "+ Add Friend",
                                            color = accentHeader,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 8. Recent Conversations Preview
        val recentConversations = uiState.conversations.take(3)
        if (recentConversations.isNotEmpty() && myUid != null) {
            item(key = "home_recent_conversations") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = palette.card),
                    border = BorderStroke(1.dp, palette.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_recent_conversations_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.recentConversationsTitle.uppercase(),
                                color = accentHeader,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp
                            )
                            TextButton(onClick = onOpenConversationsInbox) {
                                Text(strings.viewAll, color = accentHeader, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        recentConversations.forEach { conv ->
                            val otherUid = conv.participantUids.firstOrNull { it != myUid }
                            val partner = otherUid?.let { uiState.knownUsersById[it] }
                            if (partner != null) {
                                val unread = myUid?.let { conv.unreadCountByUid[it] } ?: 0L
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onSelectMember(partner) }
                                        .padding(vertical = 6.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(palette.burgundy),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!partner.photoUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = partner.photoUrl,
                                                contentDescription = partner.displayName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Text(
                                                text = partner.displayName.take(1).uppercase(),
                                                color = GoldLight,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = partner.displayName,
                                            color = palette.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = conv.lastMessage?.takeIf { it.isNotBlank() } ?: "Open conversation",
                                            color = palette.textMuted,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (unread > 0) {
                                        Surface(shape = CircleShape, color = palette.burgundy) {
                                            Text(
                                                text = unread.toString(),
                                                color = GoldLight,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 9. Everyday Activities Highlight Preview
        if (uiState.dashboardPreferences.showDailyActivitiesPreview) {
            item(key = "home_activities_preview") {
                EverydayActivitiesHighlightCard(
                    posts = uiState.activityPosts,
                    myReactions = uiState.myActivityReactions,
                    onOpenActivitiesTab = onOpenActivitiesTab,
                    onReact = onReactActivity
                )
            }
        }

        // 10. Incoming Friend Requests
        if (uiState.incomingFriendRequests.isNotEmpty()) {
            item(key = "incoming_friend_requests") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = palette.card),
                    border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "FRIEND REQUESTS (${uiState.incomingFriendRequests.size})",
                            color = accentHeader,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        )
                        uiState.incomingFriendRequests.take(5).forEach { reqItem ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${reqItem.senderProfile.displayName}, ${reqItem.senderProfile.age}",
                                        color = palette.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${reqItem.senderProfile.city ?: ""}, ${reqItem.senderProfile.country}",
                                        color = palette.textMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onDeclineFriendRequest(reqItem.senderProfile.userId) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Decline", color = palette.textMuted, fontSize = 11.sp)
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Button(
                                    onClick = { onAcceptFriendRequest(reqItem.senderProfile.userId) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.burgundy)
                                ) {
                                    Text("Accept", color = GoldLight, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 11. Community Safety Card
        item(key = "home_community_safety") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSafetyGuidelines)
                    .testTag("home_safety_guidelines_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(BurgundyDark),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = "Community Safety Guidelines",
                            tint = GoldLight,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "COMMUNITY SAFETY GUIDELINES",
                            color = accentHeader,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.7.sp
                        )
                        Text(
                            text = "Private interaction tips, blocking & reporting tools",
                            color = palette.textMuted,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenSafetyGuidelines,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("home_safety_guidelines_button"),
                        border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.65f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text("Read", color = accentHeader, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroProfileHeaderCard(
    profile: UserProfile?,
    friendsCount: Int,
    onlineNowCount: Int,
    activeTodayCount: Int = 0,
    messagesCount: Int,
    likesCount: Int,
    rewardCredits: Int = 0,
    isBoostingProfile: Boolean = false,
    onEditProfile: () -> Unit,
    onOpenEditStatus: () -> Unit = {},
    onBoostProfile: () -> Unit = {},
    onWatchRewardedAd: () -> Unit = {},
    onOpenFriends: () -> Unit,
    onOpenOnline: () -> Unit,
    onOpenMessages: () -> Unit,
    onOpenLikes: () -> Unit
) {
    val displayName = profile?.displayName?.takeIf { it.isNotBlank() } ?: "SOGO Member"
    val username = profile?.username?.takeIf { it.isNotBlank() }
    val bio = profile?.aboutMe?.takeIf { it.isNotBlank() } ?: "Say hi and share your everyday vibe on SOGO!"
    val statusText = profile?.activityStatus?.takeIf { it.isNotBlank() } ?: "Set status"
    val isSelfOnline = profile?.isOnline == true && !profile.hideOnlineStatus
    val selfStatusColor = if (isSelfOnline) OnlineGreen else AlertRed
    val selfStatusLabel = when {
        profile?.hideOnlineStatus == true -> "● Hidden"
        isSelfOnline -> "● Online"
        else -> "● Offline"
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.2.dp, OutlineGold),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hero_profile_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(BurgundyDark.copy(alpha = 0.94f), MatteBlackCard, MatteBlackSurface)
                    )
                )
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(72.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(BurgundyPrimary)
                            .border(2.dp, GoldLight, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!profile?.photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(profile?.photoUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "Your profile picture",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = displayName.take(1).uppercase(),
                                color = GoldLight,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(selfStatusColor)
                            .border(2.dp, MatteBlackCard, CircleShape)
                            .align(Alignment.BottomEnd)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        color = TextWhite,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!username.isNullOrBlank()) {
                        Text(
                            text = "@$username",
                            color = GoldLight,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    val location = listOfNotNull(profile?.city, profile?.country).joinToString(", ")
                    Text(
                        text = "${profile?.gender ?: "Member"} • ${profile?.age ?: 18} yrs • $location",
                        color = TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "\"$bio\"",
                        color = TextWhite.copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        fontStyle = FontStyle.Italic,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = selfStatusColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, selfStatusColor.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = selfStatusLabel,
                        color = selfStatusColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MatteBlackSurface.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenEditStatus() }
                        .testTag("hero_activity_status_chip")
                ) {
                    Text(
                        text = statusText,
                        color = GoldLight,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f, fill = false))

                Button(
                    onClick = if (rewardCredits > 0) onBoostProfile else onWatchRewardedAd,
                    enabled = !isBoostingProfile,
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .testTag("hero_boost_profile_button"),
                    shape = RoundedCornerShape(20.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BurgundyPrimary),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.RocketLaunch,
                        contentDescription = "Boost Profile",
                        tint = GoldLight,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (rewardCredits > 0) "Boost ($rewardCredits ⭐)" else "+1 ⭐ Ad",
                        color = GoldLight,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onEditProfile,
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .testTag("hero_edit_profile_button"),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, GoldAccent),
                    contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit Profile",
                        tint = GoldLight,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit", color = GoldLight, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatCounterBox(
                    value = friendsCount.toString(),
                    label = "Friends",
                    accentColor = GoldLight,
                    onClick = onOpenFriends,
                    testTag = "stat_friends",
                    modifier = Modifier.weight(1f)
                )
                StatCounterBox(
                    value = onlineNowCount.toString(),
                    label = "Online Now",
                    sublabel = if (activeTodayCount > 0) "$activeTodayCount active today" else null,
                    sublabelColor = if (onlineNowCount > 0) OnlineGreen else GoldLight,
                    accentColor = if (onlineNowCount > 0) OnlineGreen else if (activeTodayCount > 0) GoldLight else AlertRed,
                    onClick = onOpenOnline,
                    testTag = "stat_online",
                    modifier = Modifier.weight(1f)
                )
                StatCounterBox(
                    value = messagesCount.toString(),
                    label = "Unread Msg",
                    accentColor = GoldLight,
                    onClick = onOpenMessages,
                    testTag = "stat_messages",
                    modifier = Modifier.weight(1f)
                )
                StatCounterBox(
                    value = likesCount.toString(),
                    label = "Likes",
                    accentColor = BurgundyLight,
                    onClick = onOpenLikes,
                    testTag = "stat_likes",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun StatCounterBox(
    value: String,
    label: String,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    sublabel: String? = null,
    sublabelColor: Color = TextMuted
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MatteBlackSurface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, OutlineGold.copy(alpha = 0.3f)),
        modifier = modifier
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = value,
                color = accentColor,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = label,
                color = TextMuted,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!sublabel.isNullOrBlank()) {
                Text(
                    text = sublabel,
                    color = sublabelColor,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun OnlineRecommendationCard(
    recommended: RecommendedMember,
    friendStatus: FriendStatus,
    onViewProfile: () -> Unit,
    onChatNow: () -> Unit,
    onSayHi: () -> Unit,
    onAddFriend: () -> Unit,
    onVideoCall: () -> Unit
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    val member = recommended.profile
    val showAge = !member.hideAge
    val showLocation = !member.hideLocation
    val showOnline = !member.hideOnlineStatus && MemberPresenceFormatter.isEffectivelyOnline(member)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.5f)),
        modifier = Modifier
            .width(236.dp)
            .clickable { onViewProfile() }
            .testTag("online_recommended_card_${member.userId}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
            ) {
                if (!member.photoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(member.photoUrl)
                            .crossfade(true)
                            .build(),
                        contentDescription = "${member.displayName}'s portrait",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.linearGradient(listOf(BurgundyPrimary, BurgundyDark))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = member.displayName.take(1).uppercase(),
                            color = GoldLight,
                            fontSize = 48.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, MatteBlackCard.copy(alpha = 0.92f))
                            )
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showOnline) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MatteBlackSurface.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, OnlineGreen.copy(alpha = 0.7f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(OnlineGreen)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ONLINE", color = OnlineGreen, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }

                    if (recommended.mutualInterests.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BurgundyPrimary.copy(alpha = 0.92f)
                        ) {
                            Text(
                                text = "${recommended.mutualInterests.size} mutual",
                                color = GoldLight,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp)
                ) {
                    Text(
                        text = if (showAge) "${member.displayName}, ${member.age}" else member.displayName,
                        color = TextWhite,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!member.username.isNullOrBlank()) {
                        Text(text = "@${member.username}", color = GoldLight, fontSize = 10.sp)
                    }
                    if (showLocation) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = GoldAccent,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "${member.city ?: ""}, ${member.country}".trim(',', ' '),
                                color = TextMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = member.aboutMe?.takeIf { it.isNotBlank() } ?: "Ready to chat & meet on SOGO!",
                    color = palette.textMuted,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val interestTags = (recommended.mutualInterests + member.interests).distinct().take(3)
                if (interestTags.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        interestTags.forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = palette.surfaceVariant
                            ) {
                                Text(
                                    text = tag,
                                    color = accentHeader,
                                    fontSize = 9.sp,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onSayHi,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.65f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.WavingHand,
                            contentDescription = "Say Hi",
                            tint = accentHeader,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Say Hi", color = accentHeader, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }

                    val (friendLabel, friendIcon) = when (friendStatus) {
                        FriendStatus.NONE -> "Add" to Icons.Default.PersonAdd
                        FriendStatus.REQUEST_SENT -> "Sent" to Icons.Default.HourglassTop
                        FriendStatus.REQUEST_RECEIVED -> "Accept" to Icons.Default.Check
                        FriendStatus.FRIENDS -> "Friend" to Icons.Default.HowToReg
                    }
                    OutlinedButton(
                        onClick = onAddFriend,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 42.dp),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, palette.outline)
                    ) {
                        Icon(
                            imageVector = friendIcon,
                            contentDescription = friendLabel,
                            tint = accentHeader,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(friendLabel, color = palette.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = onChatNow,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp),
                        shape = RoundedCornerShape(18.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.burgundy)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Chat,
                            contentDescription = "Chat Now",
                            tint = GoldLight,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Chat Now", color = GoldLight, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    IconButton(
                        onClick = onVideoCall,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(OnlineGreen.copy(alpha = 0.16f))
                            .border(1.dp, OnlineGreen.copy(alpha = 0.6f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = "Free Video Call ${member.displayName}",
                            tint = OnlineGreen,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
