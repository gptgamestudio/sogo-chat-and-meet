package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.UserProfile
import com.example.ui.common.CountryFlagHelper
import com.example.ui.common.MemberPresenceFormatter
import com.example.ui.theme.AlertRed
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.OnlineGreen

@Composable
fun LikesTabContent(
    uiState: DashboardUiState,
    onLikeBack: (UserProfile) -> Unit,
    onPassLike: (String) -> Unit,
    onAcceptFriendRequest: (String) -> Unit,
    onDeclineFriendRequest: (String) -> Unit,
    onSelectMember: (UserProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    var selectedSubTab by remember { mutableIntStateOf(0) }
    val membersById = remember(uiState.knownUsersById, uiState.members) {
        uiState.knownUsersById + uiState.members.associateBy { it.userId }
    }
    val pendingIncomingLikes = remember(uiState.datingLikesReceived, uiState.datingLikesGivenIds) {
        uiState.datingLikesReceived.filter { !uiState.datingLikesGivenIds.contains(it.likerId) }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("likes_tab_content")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedSubTab == 0,
                onClick = { selectedSubTab = 0 },
                label = { Text("Dating Likes (${pendingIncomingLikes.size})") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.burgundy,
                    selectedLabelColor = GoldLight,
                    containerColor = palette.surfaceVariant,
                    labelColor = palette.textPrimary
                ),
                modifier = Modifier.testTag("likes_subtab_dating")
            )
            FilterChip(
                selected = selectedSubTab == 1,
                onClick = { selectedSubTab = 1 },
                label = { Text("Friend Requests (${uiState.incomingFriendRequests.size})") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.burgundy,
                    selectedLabelColor = GoldLight,
                    containerColor = palette.surfaceVariant,
                    labelColor = palette.textPrimary
                ),
                modifier = Modifier.testTag("likes_subtab_requests")
            )
            FilterChip(
                selected = selectedSubTab == 2,
                onClick = { selectedSubTab = 2 },
                label = { Text("Profile Likes & Visits") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.burgundy,
                    selectedLabelColor = GoldLight,
                    containerColor = palette.surfaceVariant,
                    labelColor = palette.textPrimary
                ),
                modifier = Modifier.testTag("likes_subtab_activity")
            )
            FilterChip(
                selected = selectedSubTab == 3,
                onClick = { selectedSubTab = 3 },
                label = { Text("Sent (${uiState.datingLikesGivenIds.size})") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.burgundy,
                    selectedLabelColor = GoldLight,
                    containerColor = palette.surfaceVariant,
                    labelColor = palette.textPrimary
                ),
                modifier = Modifier.testTag("likes_subtab_sent")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 148.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (selectedSubTab) {
                0 -> {
                    if (pendingIncomingLikes.isEmpty()) {
                        item {
                            EmptyLikesCard(
                                icon = Icons.Default.Favorite,
                                title = "No Pending Dating Likes",
                                subtitle = "When someone likes or super-likes you from Discover, they appear here so you can match instantly."
                            )
                        }
                    } else {
                        items(items = pendingIncomingLikes, key = { it.likeId }) { like ->
                            val sender = membersById[like.likerId]
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = palette.card),
                                border = BorderStroke(1.dp, if (like.isSuperLike) accentHeader else palette.gold.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = sender != null) { sender?.let(onSelectMember) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val displayName = sender?.displayName
                                        ?: like.likerName?.takeIf { it.isNotBlank() }
                                        ?: "Member"
                                    LikesAvatar(
                                        name = displayName,
                                        photoUrl = sender?.photoUrl ?: like.likerPhotoUrl
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = sender?.let { "${it.displayName}, ${it.age}" } ?: displayName,
                                                color = palette.textPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (like.isSuperLike) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Icon(imageVector = Icons.Default.Star, contentDescription = "Super Like", tint = accentHeader, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                        Text(
                                            text = if (sender != null && !sender.hideLocation) {
                                                CountryFlagHelper.formatCountryWithFlag(sender.country, sender.city)
                                            } else {
                                                MemberPresenceFormatter.formatRelativeTimeShort(like.createdAt)
                                            },
                                            color = palette.textMuted,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = { onPassLike(like.likerId) },
                                        border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.7f)),
                                        contentPadding = PaddingValues(horizontal = 10.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.Close, contentDescription = "Pass", tint = AlertRed, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Button(
                                        onClick = { if (sender != null) onLikeBack(sender) },
                                        enabled = sender != null,
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.burgundy),
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("like_back_${like.likerId}")
                                    ) {
                                        Icon(imageVector = Icons.Default.Favorite, contentDescription = null, tint = OnlineGreen, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Match", color = GoldLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (uiState.incomingFriendRequests.isEmpty()) {
                        item {
                            EmptyLikesCard(
                                icon = Icons.Default.PersonAdd,
                                title = "No Incoming Friend Requests",
                                subtitle = "Incoming friend invitations from community members appear here."
                            )
                        }
                    } else {
                        items(items = uiState.incomingFriendRequests, key = { it.request.requestId }) { item ->
                            val sender = item.senderProfile
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = palette.card),
                                border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectMember(sender) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LikesAvatar(name = sender.displayName, photoUrl = sender.photoUrl)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${sender.displayName}, ${sender.age}",
                                            color = palette.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Sent you a friend request",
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
                                        Icon(imageVector = Icons.Default.Close, contentDescription = "Decline", tint = AlertRed, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Button(
                                        onClick = { onAcceptFriendRequest(sender.userId) },
                                        colors = ButtonDefaults.buttonColors(containerColor = OnlineGreen),
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.Check, contentDescription = "Accept", tint = palette.background, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Accept", color = palette.background, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    if (uiState.profileLikesReceived.isEmpty() && uiState.profileVisitors.isEmpty()) {
                        item {
                            EmptyLikesCard(
                                icon = Icons.Default.Visibility,
                                title = "No Recent Profile Activity",
                                subtitle = "Profile likes and recent visitors appear here as members check out your profile."
                            )
                        }
                    } else {
                        if (uiState.profileLikesReceived.isNotEmpty()) {
                            item {
                                Text("PROFILE LIKES (${uiState.profileLikesReceived.size})", color = accentHeader, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            items(items = uiState.profileLikesReceived, key = { it.likeId }) { like ->
                                val member = membersById[like.likerId]
                                SimpleMemberActivityRow(
                                    name = member?.displayName ?: like.likerName?.takeIf { it.isNotBlank() } ?: "Member",
                                    photoUrl = member?.photoUrl ?: like.likerPhotoUrl,
                                    subtitle = "Liked your profile • ${MemberPresenceFormatter.formatRelativeTimeShort(like.createdAt)}",
                                    onClick = { if (member != null) onSelectMember(member) }
                                )
                            }
                        }
                        if (uiState.profileVisitors.isNotEmpty()) {
                            item {
                                Text("RECENT VISITORS (${uiState.profileVisitors.size})", color = accentHeader, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            items(items = uiState.profileVisitors, key = { it.visitId }) { visit ->
                                val member = membersById[visit.visitorId]
                                SimpleMemberActivityRow(
                                    name = member?.displayName ?: visit.visitorName,
                                    photoUrl = member?.photoUrl ?: visit.visitorPhotoUrl,
                                    subtitle = "Visited your profile • ${MemberPresenceFormatter.formatRelativeTimeShort(visit.visitedAt)}",
                                    onClick = { if (member != null) onSelectMember(member) }
                                )
                            }
                        }
                    }
                }

                else -> {
                    val sentUsers = uiState.datingLikesGivenIds.mapNotNull { membersById[it] }
                    if (sentUsers.isEmpty()) {
                        item {
                            EmptyLikesCard(
                                icon = Icons.Default.Favorite,
                                title = "No Outgoing Likes Yet",
                                subtitle = "Swipe right or tap Like in Discover to start matching with people worldwide."
                            )
                        }
                    } else {
                        items(items = sentUsers, key = { it.userId }) { member ->
                            SimpleMemberActivityRow(
                                name = "${member.displayName}, ${member.age}",
                                photoUrl = member.photoUrl,
                                subtitle = if (member.hideLocation) member.gender else CountryFlagHelper.formatCountryWithFlag(member.country, member.city),
                                onClick = { onSelectMember(member) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleMemberActivityRow(
    name: String,
    photoUrl: String?,
    subtitle: String,
    onClick: () -> Unit
) {
    val palette = LocalSogoPalette.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.card,
        border = BorderStroke(1.dp, palette.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LikesAvatar(name = name, photoUrl = photoUrl)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = name, color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(text = subtitle, color = palette.textMuted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun LikesAvatar(name: String, photoUrl: String?) {
    val palette = LocalSogoPalette.current
    Box(
        modifier = Modifier
            .size(48.dp)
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
                text = name.take(1).uppercase(),
                color = GoldLight,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun EmptyLikesCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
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
            Icon(imageVector = icon, contentDescription = null, tint = accentHeader, modifier = Modifier.size(36.dp))
            Text(text = title, color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(text = subtitle, color = palette.textMuted, fontSize = 12.sp)
        }
    }
}
