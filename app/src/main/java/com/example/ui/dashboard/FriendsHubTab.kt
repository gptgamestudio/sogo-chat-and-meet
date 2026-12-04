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
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.FriendStatus
import com.example.data.model.UserProfile
import com.example.ui.common.CountryFlagHelper
import com.example.ui.common.MemberPresenceFormatter
import com.example.ui.localization.LocalSogoStrings
import com.example.ui.theme.AlertRed
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.OnlineGreen

@Composable
fun FriendsHubTab(
    uiState: DashboardUiState,
    initialSubTab: Int = 0,
    onSelectMember: (UserProfile) -> Unit,
    onFriendAction: (UserProfile) -> Unit,
    onAcceptFriendRequest: (String) -> Unit,
    onDeclineFriendRequest: (String) -> Unit,
    onToggleFollow: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onStartAudioCall: (UserProfile) -> Unit,
    onStartVideoCall: (UserProfile) -> Unit,
    onLikeBack: (UserProfile) -> Unit,
    onPassLike: (String) -> Unit,
    onUnmatch: (matchId: String, partnerName: String?) -> Unit,
    onBlockMember: (UserProfile) -> Unit,
    onOpenActivitiesFeed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSogoPalette.current
    val strings = LocalSogoStrings.current
    var subTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab.coerceIn(0, 4)) }
    var followersSubMode by remember { mutableIntStateOf(0) } // 0 = Followers, 1 = Following
    var likesMatchesMode by remember { mutableIntStateOf(0) } // 0 = Likes, 1 = Matches

    val membersById = remember(uiState.knownUsersById, uiState.members) {
        uiState.knownUsersById + uiState.members.associateBy { it.userId }
    }
    val friendMembers = remember(membersById, uiState.friendStatusByUserId, uiState.favoriteIds) {
        uiState.friendStatusByUserId
            .filterValues { it == FriendStatus.FRIENDS }
            .keys
            .mapNotNull { membersById[it] }
            .sortedWith(
                compareByDescending<UserProfile> { uiState.favoriteIds.contains(it.userId) }
                    .thenByDescending { MemberPresenceFormatter.isEffectivelyOnline(it) }
                    .thenBy { it.displayName.lowercase() }
            )
    }
    val sentRequestMembers = remember(membersById, uiState.friendStatusByUserId) {
        uiState.friendStatusByUserId
            .filterValues { it == FriendStatus.REQUEST_SENT }
            .keys
            .mapNotNull { membersById[it] }
    }
    val friendIds = remember(friendMembers) { friendMembers.map { it.userId }.toSet() }
    val friendPosts = remember(uiState.activityPosts, friendIds) {
        uiState.activityPosts.filter { friendIds.contains(it.resolvedUserId) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("friends_hub_tab")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FriendsHubChip("Friends (${friendMembers.size})", subTab == 0, "friends_subtab_list") { subTab = 0 }
            FriendsHubChip("Requests (${uiState.incomingFriendRequests.size})", subTab == 1, "friends_subtab_requests") { subTab = 1 }
            FriendsHubChip("${strings.followers} (${uiState.followerIds.size})", subTab == 2, "friends_subtab_followers") { subTab = 2 }
            FriendsHubChip(strings.friendActivity, subTab == 3, "friends_subtab_activity") { subTab = 3 }
            val likesMatchesCount = uiState.datingLikesReceived.count { !uiState.datingLikesGivenIds.contains(it.likerId) } + uiState.datingMatches.size
            FriendsHubChip("Likes & Matches ($likesMatchesCount)", subTab == 4, "friends_subtab_likes_matches") { subTab = 4 }
        }

        when (subTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 148.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (friendMembers.isEmpty()) {
                        item(key = "friends_empty") {
                            FriendsEmptyCard(
                                title = "Grow Your Global Friends Circle",
                                subtitle = "Add friends from Discover or accept incoming requests to chat, call, and favorite connections."
                            )
                        }
                    } else {
                        items(items = friendMembers, key = { "friend_${it.userId}" }) { friend ->
                            val isFav = uiState.favoriteIds.contains(friend.userId)
                            val isOnline = !friend.hideOnlineStatus && MemberPresenceFormatter.isEffectivelyOnline(friend)
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = palette.card),
                                border = BorderStroke(1.dp, if (isFav) palette.gold else palette.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectMember(friend) }
                                    .testTag("friend_row_${friend.userId}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        FriendsAvatar(friend.displayName, friend.photoUrl, isOnline)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (friend.hideAge) friend.displayName else "${friend.displayName}, ${friend.age}",
                                                color = palette.textPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = friend.activityStatus?.takeIf { it.isNotBlank() }
                                                    ?: if (friend.hideLocation) friend.gender else CountryFlagHelper.formatCountryWithFlag(friend.country, friend.city),
                                                color = palette.textMuted,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { onToggleFavorite(friend.userId) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("favorite_friend_button_${friend.userId}")
                                        ) {
                                            Icon(
                                                imageVector = if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                                                contentDescription = if (isFav) "Remove favorite" else "Favorite friend",
                                                tint = if (isFav) palette.gold else palette.textMuted
                                            )
                                        }
                                        TextButton(
                                            onClick = { onDeclineFriendRequest(friend.userId) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Unfriend", color = palette.textMuted, fontSize = 11.sp)
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onSelectMember(friend) },
                                            colors = ButtonDefaults.buttonColors(containerColor = palette.burgundy),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Chat, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Message", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                        OutlinedButton(
                                            onClick = { onStartAudioCall(friend) },
                                            border = BorderStroke(1.dp, palette.gold),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Call, contentDescription = "Voice Call", tint = palette.goldSoft, modifier = Modifier.size(16.dp))
                                        }
                                        OutlinedButton(
                                            onClick = { onStartVideoCall(friend) },
                                            border = BorderStroke(1.dp, OnlineGreen.copy(alpha = 0.7f)),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = OnlineGreen, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.suggestedMatches.isNotEmpty()) {
                        item(key = "suggested_friends_header") {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = strings.recommendedFriendsTitle.uppercase(),
                                color = palette.goldSoft,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp
                            )
                        }
                        item(key = "suggested_friends_carousel") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(items = uiState.suggestedMatches.take(10), key = { "sug_${it.profile.userId}" }) { rec ->
                                    val member = rec.profile
                                    val status = uiState.friendStatusByUserId[member.userId] ?: FriendStatus.NONE
                                    Card(
                                        shape = RoundedCornerShape(18.dp),
                                        colors = CardDefaults.cardColors(containerColor = palette.card),
                                        border = BorderStroke(1.dp, palette.outline),
                                        modifier = Modifier
                                            .width(172.dp)
                                            .clickable { onSelectMember(member) }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            FriendsAvatar(
                                                name = member.displayName,
                                                photoUrl = member.photoUrl,
                                                isOnline = !member.hideOnlineStatus && MemberPresenceFormatter.isEffectivelyOnline(member)
                                            )
                                            Text(
                                                text = member.displayName,
                                                color = palette.textPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (member.hideLocation) member.gender else member.country,
                                                color = palette.textMuted,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            OutlinedButton(
                                                onClick = { onFriendAction(member) },
                                                border = BorderStroke(1.dp, palette.gold),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 42.dp)
                                            ) {
                                                Icon(Icons.Default.PersonAdd, contentDescription = null, tint = palette.goldSoft, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = when (status) {
                                                        FriendStatus.NONE -> "Add"
                                                        FriendStatus.REQUEST_SENT -> "Pending"
                                                        FriendStatus.REQUEST_RECEIVED -> "Accept"
                                                        FriendStatus.FRIENDS -> "Friends"
                                                    },
                                                    color = palette.goldSoft,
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
            }

            1 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 148.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (uiState.incomingFriendRequests.isEmpty() && sentRequestMembers.isEmpty()) {
                        item {
                            FriendsEmptyCard(
                                title = "No Pending Friend Requests",
                                subtitle = "Incoming and outgoing friend invitations will show up here."
                            )
                        }
                    }
                    if (uiState.incomingFriendRequests.isNotEmpty()) {
                        item {
                            Text(
                                text = "INCOMING (${uiState.incomingFriendRequests.size})",
                                color = palette.goldSoft,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        items(items = uiState.incomingFriendRequests, key = { it.request.requestId }) { req ->
                            val sender = req.senderProfile
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = palette.card),
                                border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectMember(sender) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FriendsAvatar(sender.displayName, sender.photoUrl, MemberPresenceFormatter.isEffectivelyOnline(sender))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (sender.hideAge) sender.displayName else "${sender.displayName}, ${sender.age}",
                                            color = palette.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (sender.hideLocation) "Sent friend request" else CountryFlagHelper.formatCountryWithFlag(sender.country, sender.city),
                                            color = palette.textMuted,
                                            fontSize = 12.sp
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { onDeclineFriendRequest(sender.userId) },
                                        border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.7f)),
                                        contentPadding = PaddingValues(horizontal = 10.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Decline", tint = AlertRed, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Button(
                                        onClick = { onAcceptFriendRequest(sender.userId) },
                                        colors = ButtonDefaults.buttonColors(containerColor = OnlineGreen),
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = "Accept", tint = Color.Black, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Accept", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    if (sentRequestMembers.isNotEmpty()) {
                        item {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "SENT (${sentRequestMembers.size})",
                                color = palette.textMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        items(items = sentRequestMembers, key = { "sent_req_${it.userId}" }) { member ->
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = palette.card),
                                border = BorderStroke(1.dp, palette.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectMember(member) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FriendsAvatar(member.displayName, member.photoUrl, MemberPresenceFormatter.isEffectivelyOnline(member))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(member.displayName, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        Text("Request pending", color = palette.textMuted, fontSize = 12.sp)
                                    }
                                    TextButton(
                                        onClick = { onDeclineFriendRequest(member.userId) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Cancel", color = AlertRed, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                val targetIds = if (followersSubMode == 0) uiState.followerIds else uiState.followingIds
                val profiles = targetIds.mapNotNull { membersById[it] }
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FriendsHubChip("${strings.followers} (${uiState.followerIds.size})", followersSubMode == 0, "followers_mode_chip") {
                            followersSubMode = 0
                        }
                        FriendsHubChip("${strings.following} (${uiState.followingIds.size})", followersSubMode == 1, "following_mode_chip") {
                            followersSubMode = 1
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 148.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (profiles.isEmpty()) {
                            item {
                                FriendsEmptyCard(
                                    title = if (followersSubMode == 0) "No Followers Yet" else "Not Following Anyone Yet",
                                    subtitle = "Connect with members worldwide to build followers and stay updated with their posts."
                                )
                            }
                        } else {
                            items(items = profiles, key = { "follow_${followersSubMode}_${it.userId}" }) { member ->
                                val isFollowing = uiState.followingIds.contains(member.userId)
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = palette.card),
                                    border = BorderStroke(1.dp, palette.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSelectMember(member) }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FriendsAvatar(member.displayName, member.photoUrl, MemberPresenceFormatter.isEffectivelyOnline(member))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(member.displayName, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = if (member.hideLocation) member.gender else CountryFlagHelper.formatCountryWithFlag(member.country, member.city),
                                                color = palette.textMuted,
                                                fontSize = 12.sp
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { onToggleFollow(member.userId) },
                                            border = BorderStroke(1.dp, palette.gold),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text(
                                                text = if (isFollowing) "Following" else "Follow Back",
                                                color = palette.goldSoft,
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

            3 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 148.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val activeStatuses = friendMembers.filter { !it.activityStatus.isNullOrBlank() }
                    if (activeStatuses.isNotEmpty()) {
                        item {
                            Text(
                                text = "FRIEND STATUS UPDATES",
                                color = palette.goldSoft,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        items(items = activeStatuses, key = { "status_${it.userId}" }) { friend ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.card,
                                border = BorderStroke(1.dp, palette.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectMember(friend) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FriendsAvatar(friend.displayName, friend.photoUrl, MemberPresenceFormatter.isEffectivelyOnline(friend))
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(friend.displayName, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                        Text(friend.activityStatus.orEmpty(), color = palette.goldSoft, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "RECENT POSTS BY FRIENDS (${friendPosts.size})",
                                color = palette.goldSoft,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            TextButton(onClick = onOpenActivitiesFeed) {
                                Text("Full Feed", color = palette.gold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (friendPosts.isEmpty()) {
                        item {
                            FriendsEmptyCard(
                                title = "No Friend Posts Yet",
                                subtitle = "When your friends share moments or photos in the Community Feed, they appear here."
                            )
                        }
                    } else {
                        items(items = friendPosts.take(20), key = { "friend_post_${it.resolvedPostId}" }) { post ->
                            val author = membersById[post.resolvedUserId]
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = palette.card),
                                border = BorderStroke(1.dp, palette.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = author != null) { author?.let(onSelectMember) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${post.moodEmoji} ${post.resolvedAuthorName}",
                                            color = palette.goldSoft,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = MemberPresenceFormatter.formatRelativeTimeShort(post.resolvedTimestamp),
                                            color = palette.textDim,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Text(
                                        text = post.content,
                                        color = palette.textPrimary,
                                        fontSize = 13.sp,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FriendsHubChip("Likes", likesMatchesMode == 0, "friends_likes_chip") {
                            likesMatchesMode = 0
                        }
                        FriendsHubChip("Matches (${uiState.datingMatches.size})", likesMatchesMode == 1, "friends_matches_chip") {
                            likesMatchesMode = 1
                        }
                    }
                    if (likesMatchesMode == 0) {
                        LikesTabContent(
                            uiState = uiState,
                            onLikeBack = onLikeBack,
                            onPassLike = onPassLike,
                            onAcceptFriendRequest = onAcceptFriendRequest,
                            onDeclineFriendRequest = onDeclineFriendRequest,
                            onSelectMember = onSelectMember,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        MatchesTabContent(
                            uiState = uiState,
                            onSelectMember = onSelectMember,
                            onStartAudioCall = onStartAudioCall,
                            onStartVideoCall = onStartVideoCall,
                            onUnmatch = onUnmatch,
                            onUnfriend = onDeclineFriendRequest,
                            onBlockMember = onBlockMember,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FriendsHubChip(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    val palette = LocalSogoPalette.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontSize = 12.sp) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = palette.burgundy,
            selectedLabelColor = Color.White,
            containerColor = palette.surfaceVariant,
            labelColor = palette.textMuted
        ),
        modifier = Modifier.testTag(tag)
    )
}

@Composable
private fun FriendsAvatar(name: String, photoUrl: String?, isOnline: Boolean) {
    val palette = LocalSogoPalette.current
    Box(modifier = Modifier.size(48.dp)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(palette.burgundy),
            contentAlignment = Alignment.Center
        ) {
            if (!photoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = photoUrl,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = name.take(1).uppercase().ifBlank { "S" },
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(if (isOnline) OnlineGreen else palette.textDim)
                .border(2.dp, palette.card, CircleShape)
                .align(Alignment.BottomEnd)
        )
    }
}

@Composable
private fun FriendsEmptyCard(title: String, subtitle: String) {
    val palette = LocalSogoPalette.current
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = palette.card),
        border = BorderStroke(1.dp, palette.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.Group, contentDescription = null, tint = palette.gold, modifier = Modifier.size(34.dp))
            Text(title, color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = palette.textMuted, fontSize = 12.sp)
        }
    }
}
