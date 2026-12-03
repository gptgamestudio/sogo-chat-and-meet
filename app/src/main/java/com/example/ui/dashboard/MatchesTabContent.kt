package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HeartBroken
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import com.example.data.model.DatingMatchRecord
import com.example.data.model.FriendStatus
import com.example.data.model.UserProfile
import com.example.ui.common.CountryFlagHelper
import com.example.ui.common.MemberPresenceFormatter
import com.example.ui.theme.AlertRed
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.OnlineGreen

@Composable
fun MatchesTabContent(
    uiState: DashboardUiState,
    onSelectMember: (UserProfile) -> Unit,
    onStartAudioCall: (UserProfile) -> Unit,
    onStartVideoCall: (UserProfile) -> Unit,
    onUnmatch: (matchId: String, partnerName: String?) -> Unit,
    onUnfriend: (String) -> Unit,
    onBlockMember: (UserProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    val currentUid = uiState.currentUserProfile?.userId
    var subTab by remember { mutableIntStateOf(0) }
    var pendingUnmatch by remember { mutableStateOf<Pair<DatingMatchRecord, UserProfile?>?>(null) }
    val membersById = remember(uiState.knownUsersById, uiState.members) {
        uiState.knownUsersById + uiState.members.associateBy { it.userId }
    }
    val friendMembers = remember(uiState.members, uiState.friendStatusByUserId) {
        uiState.members.filter { uiState.friendStatusByUserId[it.userId] == FriendStatus.FRIENDS }
    }

    pendingUnmatch?.let { (match, partner) ->
        AlertDialog(
            onDismissRequest = { pendingUnmatch = null },
            title = { Text("Unmatch ${partner?.displayName ?: "Member"}?", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Removing this mutual match updates your Matches list and restricts Calls if their privacy is set to Friends & Matches Only.",
                    color = palette.textMuted,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingUnmatch = null
                        onUnmatch(match.matchId, partner?.displayName)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed)
                ) {
                    Text("Unmatch", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingUnmatch = null }) {
                    Text("Cancel", color = accentHeader)
                }
            },
            containerColor = palette.surface
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("matches_tab_content")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilterChip(
                selected = subTab == 0,
                onClick = { subTab = 0 },
                label = { Text("Mutual Matches (${uiState.datingMatches.size})") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.burgundy,
                    selectedLabelColor = GoldLight,
                    containerColor = palette.surfaceVariant,
                    labelColor = palette.textPrimary
                ),
                modifier = Modifier.testTag("matches_subtab_mutual")
            )
            FilterChip(
                selected = subTab == 1,
                onClick = { subTab = 1 },
                label = { Text("Friends (${friendMembers.size})") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.burgundy,
                    selectedLabelColor = GoldLight,
                    containerColor = palette.surfaceVariant,
                    labelColor = palette.textPrimary
                ),
                modifier = Modifier.testTag("matches_subtab_friends")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 148.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (subTab == 0) {
                if (uiState.datingMatches.isEmpty()) {
                    item {
                        EmptyConnectionsCard(
                            icon = Icons.Default.AutoAwesome,
                            title = "No Mutual Matches Yet",
                            subtitle = "When both you and someone in Discover tap Like, your match appears here for instant chat and calls."
                        )
                    }
                } else {
                    items(items = uiState.datingMatches, key = { it.matchId }) { match ->
                        val partnerUid = match.participantUids.firstOrNull { it != currentUid }
                        val partner = partnerUid?.let { membersById[it] }
                        val isOnline = partner != null && !partner.hideOnlineStatus && MemberPresenceFormatter.isEffectivelyOnline(partner)

                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = palette.card),
                            border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = partner != null) { partner?.let(onSelectMember) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ConnectionAvatar(
                                        name = partner?.displayName ?: "Match",
                                        photoUrl = partner?.photoUrl,
                                        isOnline = isOnline
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = partner?.let {
                                                    if (it.hideAge) it.displayName else "${it.displayName}, ${it.age}"
                                                } ?: "Matched Member",
                                                color = palette.textPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (match.isSuperMatch) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("⭐", fontSize = 13.sp)
                                            }
                                        }
                                        Text(
                                            text = if (partner != null && !partner.hideLocation) {
                                                CountryFlagHelper.formatCountryWithFlag(partner.country, partner.city)
                                            } else {
                                                "Matched ${MemberPresenceFormatter.formatRelativeTimeShort(match.createdAt)}"
                                            },
                                            color = palette.textMuted,
                                            fontSize = 12.sp
                                        )
                                    }
                                    IconButton(
                                        onClick = { pendingUnmatch = match to partner },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.HeartBroken,
                                            contentDescription = "Unmatch",
                                            tint = palette.textMuted
                                        )
                                    }
                                    if (partner != null) {
                                        IconButton(
                                            onClick = { onBlockMember(partner) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Block,
                                                contentDescription = "Block user",
                                                tint = AlertRed.copy(alpha = 0.8f)
                                            )
                                        }
                                    }
                                }

                                if (partner != null) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onSelectMember(partner) },
                                            colors = ButtonDefaults.buttonColors(containerColor = palette.burgundy),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Icon(imageVector = Icons.Default.Chat, contentDescription = null, tint = GoldLight, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Chat", color = GoldLight, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                        OutlinedButton(
                                            onClick = { onStartAudioCall(partner) },
                                            border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.7f)),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(imageVector = Icons.Default.Call, contentDescription = "Voice Call", tint = accentHeader, modifier = Modifier.size(16.dp))
                                        }
                                        OutlinedButton(
                                            onClick = { onStartVideoCall(partner) },
                                            border = BorderStroke(1.dp, OnlineGreen.copy(alpha = 0.7f)),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(imageVector = Icons.Default.Videocam, contentDescription = "Video Call", tint = OnlineGreen, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (friendMembers.isEmpty()) {
                    item {
                        EmptyConnectionsCard(
                            icon = Icons.Default.Group,
                            title = "No Friends Added Yet",
                            subtitle = "Send or accept friend requests on member profiles to grow your trusted friends circle."
                        )
                    }
                } else {
                    items(items = friendMembers, key = { it.userId }) { friend ->
                        val isOnline = !friend.hideOnlineStatus && MemberPresenceFormatter.isEffectivelyOnline(friend)
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = palette.card),
                            border = BorderStroke(1.dp, palette.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectMember(friend) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ConnectionAvatar(name = friend.displayName, photoUrl = friend.photoUrl, isOnline = isOnline)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (friend.hideAge) friend.displayName else "${friend.displayName}, ${friend.age}",
                                            color = palette.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = if (friend.hideLocation) friend.gender else CountryFlagHelper.formatCountryWithFlag(friend.country, friend.city),
                                            color = palette.textMuted,
                                            fontSize = 12.sp
                                        )
                                    }
                                    TextButton(
                                        onClick = { onUnfriend(friend.userId) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Unfriend", color = palette.textMuted, fontSize = 11.sp)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onSelectMember(friend) },
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.burgundy),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.Chat, contentDescription = null, tint = GoldLight, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Message", color = GoldLight, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { onStartAudioCall(friend) },
                                        border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.7f)),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.Call, contentDescription = "Voice Call", tint = accentHeader, modifier = Modifier.size(16.dp))
                                    }
                                    OutlinedButton(
                                        onClick = { onStartVideoCall(friend) },
                                        border = BorderStroke(1.dp, OnlineGreen.copy(alpha = 0.7f)),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.Videocam, contentDescription = "Video Call", tint = OnlineGreen, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionAvatar(name: String, photoUrl: String?, isOnline: Boolean) {
    val palette = LocalSogoPalette.current
    Box(modifier = Modifier.size(50.dp)) {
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
                Text(text = name.take(1).uppercase(), color = GoldLight, fontWeight = FontWeight.Bold)
            }
        }
        Box(
            modifier = Modifier
                .size(13.dp)
                .clip(CircleShape)
                .background(if (isOnline) OnlineGreen else palette.textDim)
                .border(2.dp, palette.card, CircleShape)
                .align(Alignment.BottomEnd)
        )
    }
}

@Composable
private fun EmptyConnectionsCard(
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
