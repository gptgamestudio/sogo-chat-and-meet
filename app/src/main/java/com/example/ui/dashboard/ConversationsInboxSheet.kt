package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import com.example.data.dating.NotificationDeepLinkTarget
import com.example.data.dating.NotificationRouter
import com.example.data.model.Conversation
import com.example.data.model.NotificationRecord
import com.example.data.model.UserProfile
import com.example.ui.common.MemberPresenceFormatter
import com.example.ui.localization.LocalSogoStrings
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.OnlineGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationsInboxSheet(
    currentUid: String?,
    conversations: List<Conversation>,
    membersById: Map<String, UserProfile>,
    onDismiss: () -> Unit,
    onSelectPartner: (UserProfile) -> Unit,
    onHideConversation: ((String) -> Unit)? = null
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
        contentColor = palette.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("conversations_inbox_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Chat,
                        contentDescription = null,
                        tint = accentHeader,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Private Messages (${conversations.size})",
                        color = accentHeader,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = palette.textMuted)
                }
            }
            HorizontalDivider(color = palette.outline)
            Spacer(modifier = Modifier.height(8.dp))

            if (conversations.isEmpty()) {
                Text(
                    text = "No conversations yet. Tap Chat Now on any online member to start talking!",
                    color = palette.textMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items = conversations, key = { it.conversationId }) { conv ->
                        val partnerUid = conv.participantUids.firstOrNull { it != currentUid }
                        val partner = partnerUid?.let { membersById[it] } ?: return@items
                        val unreadCount = currentUid?.let { conv.unreadCountByUid[it] } ?: 0L
                        val typingTs = partnerUid.let { conv.typingByUid[it]?.toDate()?.time }
                        val isTyping = typingTs != null && (System.currentTimeMillis() - typingTs) <= 6000L
                        val isOnline = !partner.hideOnlineStatus && MemberPresenceFormatter.isEffectivelyOnline(partner)
                        val isRequest = conv.requestStatus == "PENDING" && conv.requestedByUid != currentUid

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = palette.card,
                            border = BorderStroke(
                                1.dp,
                                if (unreadCount > 0L || isRequest) palette.gold else palette.outline
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    onDismiss()
                                    onSelectPartner(partner)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.size(46.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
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
                                    if (!partner.hideOnlineStatus) {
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
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = partner.displayName,
                                            color = palette.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (isRequest) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(shape = RoundedCornerShape(8.dp), color = palette.goldContainer) {
                                                Text(
                                                    text = "Request",
                                                    color = accentHeader,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = if (isTyping) "Typing..." else (conv.lastMessage ?: "Tap to message"),
                                        color = if (isTyping) OnlineGreen else palette.textMuted,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = MemberPresenceFormatter.formatRelativeTimeShort(conv.lastMessageTimestamp),
                                        color = palette.textDim,
                                        fontSize = 10.sp
                                    )
                                    if (unreadCount > 0L) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Surface(shape = CircleShape, color = palette.burgundy) {
                                            Text(
                                                text = unreadCount.toString(),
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
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsInboxSheet(
    notifications: List<NotificationRecord>,
    membersById: Map<String, UserProfile>,
    onDismiss: () -> Unit,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onSelectPartner: (UserProfile) -> Unit,
    onRouteNotification: ((NotificationRecord, NotificationDeepLinkTarget) -> Unit)? = null
) {
    val palette = LocalSogoPalette.current
    val strings = LocalSogoStrings.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var categoryFilter by remember { mutableStateOf("ALL") }

    val filteredNotifications = remember(notifications, categoryFilter) {
        when (categoryFilter) {
            "MESSAGES" -> notifications.filter {
                it.type in setOf("CHAT_MESSAGE", "SAY_HI", "MESSAGE_REQUEST")
            }
            "FRIENDS" -> notifications.filter {
                it.type in setOf(
                    "FRIEND_REQUEST", "FRIEND_ACCEPTED", "NEW_FOLLOWER",
                    "DATING_LIKE", "SUPER_LIKE", "MUTUAL_MATCH",
                    "PROFILE_LIKE", "PROFILE_VISIT"
                )
            }
            "COMMUNITY" -> notifications.filter {
                it.type in setOf(
                    "ACTIVITY_REACTION", "ACTIVITY_COMMENT", "COMMENT_REPLY",
                    "STORY_REACTION", "STORY_REPLY", "COMMUNITY_ACTIVITY"
                )
            }
            "CALLS" -> notifications.filter {
                it.type in setOf("INCOMING_CALL", "MISSED_CALL")
            }
            else -> notifications
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
        contentColor = palette.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("notifications_inbox_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = accentHeader,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Notifications",
                        color = accentHeader,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (notifications.any { !it.isRead }) {
                    TextButton(onClick = onMarkAllRead) {
                        Icon(imageVector = Icons.Default.DoneAll, contentDescription = null, tint = accentHeader, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Mark All Read", color = accentHeader, fontSize = 11.sp)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "ALL" to "All (${notifications.size})",
                    "MESSAGES" to strings.navMessages,
                    "FRIENDS" to strings.navFriends,
                    "COMMUNITY" to "Community",
                    "CALLS" to "Calls"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = categoryFilter == key,
                        onClick = { categoryFilter = key },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.burgundy,
                            selectedLabelColor = GoldLight,
                            containerColor = palette.surfaceVariant,
                            labelColor = palette.textPrimary
                        ),
                        modifier = Modifier.testTag("notif_filter_${key.lowercase()}")
                    )
                }
            }

            HorizontalDivider(color = palette.outline)
            Spacer(modifier = Modifier.height(8.dp))

            if (filteredNotifications.isEmpty()) {
                Text(
                    text = if (notifications.isEmpty()) {
                        "You're all caught up! Likes, friend requests, followers, community activity, and call alerts appear here."
                    } else {
                        "No notifications in this category yet."
                    },
                    color = palette.textMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items = filteredNotifications, key = { it.notificationId }) { notif ->
                        val sender = notif.senderId?.let { membersById[it] }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.card,
                            border = BorderStroke(1.dp, if (!notif.isRead) palette.gold else palette.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    if (!notif.isRead) onMarkRead(notif.notificationId)
                                    val routeCallback = onRouteNotification
                                    if (routeCallback != null) {
                                        onDismiss()
                                        routeCallback(notif, NotificationRouter.resolveTarget(notif))
                                    } else if (sender != null) {
                                        onDismiss()
                                        onSelectPartner(sender)
                                    }
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = notif.title,
                                        color = if (!notif.isRead) accentHeader else palette.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = MemberPresenceFormatter.formatRelativeTimeShort(notif.createdAt),
                                        color = palette.textDim,
                                        fontSize = 10.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = notif.body,
                                    color = palette.textMuted,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
