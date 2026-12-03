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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.data.dating.CallDurationFormatter
import com.example.data.model.UserProfile
import com.example.ui.common.MemberPresenceFormatter
import com.example.ui.localization.LocalSogoStrings
import com.example.ui.theme.AlertRed
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.OnlineGreen

@Composable
fun ChatAndCallHistoryTab(
    uiState: DashboardUiState,
    initialSubTab: Int = 0,
    onSelectPartner: (UserProfile) -> Unit,
    onHideConversation: (String) -> Unit,
    onCallBack: (UserProfile, String) -> Unit,
    onRespondMessageRequest: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val palette = LocalSogoPalette.current
    val strings = LocalSogoStrings.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    val currentUid = uiState.currentUserProfile?.userId
    var subTab by remember(initialSubTab) { mutableIntStateOf(initialSubTab.coerceIn(0, 2)) }
    var searchQuery by remember { mutableStateOf("") }
    val membersById = remember(uiState.knownUsersById, uiState.members) {
        uiState.knownUsersById + uiState.members.associateBy { it.userId }
    }

    val incomingRequestIds = remember(uiState.pendingMessageRequestConversations) {
        uiState.pendingMessageRequestConversations.map { it.conversationId }.toSet()
    }

    val activeConversations = remember(uiState.conversations, incomingRequestIds, membersById, searchQuery, currentUid) {
        val q = searchQuery.trim().lowercase()
        uiState.conversations.filter { conv ->
            if (incomingRequestIds.contains(conv.conversationId)) return@filter false
            val partnerUid = conv.participantUids.firstOrNull { it != currentUid }
            val partner = partnerUid?.let { membersById[it] } ?: return@filter false
            q.isEmpty() || partner.displayName.lowercase().contains(q) ||
                (conv.lastMessage ?: "").lowercase().contains(q)
        }
    }

    val requestConversations = remember(uiState.pendingMessageRequestConversations, membersById, searchQuery, currentUid) {
        val q = searchQuery.trim().lowercase()
        uiState.pendingMessageRequestConversations.filter { conv ->
            val partnerUid = conv.participantUids.firstOrNull { it != currentUid }
            val partner = partnerUid?.let { membersById[it] } ?: return@filter false
            q.isEmpty() || partner.displayName.lowercase().contains(q) ||
                (conv.lastMessage ?: "").lowercase().contains(q)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("chat_and_call_history_tab")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = subTab == 0,
                onClick = { subTab = 0 },
                label = {
                    Text(
                        if (uiState.unreadMessagesCount > 0) "${strings.directInbox} (${uiState.unreadMessagesCount})"
                        else "${strings.directInbox} (${activeConversations.size})"
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.burgundy,
                    selectedLabelColor = GoldLight,
                    containerColor = palette.surfaceVariant,
                    labelColor = palette.textPrimary
                ),
                modifier = Modifier.testTag("chat_subtab_messages")
            )
            FilterChip(
                selected = subTab == 1,
                onClick = { subTab = 1 },
                label = {
                    Text("${strings.messageRequests} (${uiState.incomingMessageRequestsCount})")
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.burgundy,
                    selectedLabelColor = GoldLight,
                    containerColor = palette.surfaceVariant,
                    labelColor = palette.textPrimary
                ),
                modifier = Modifier.testTag("chat_subtab_requests")
            )
            FilterChip(
                selected = subTab == 2,
                onClick = { subTab = 2 },
                label = { Text("Calls (${uiState.callHistory.size})") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.burgundy,
                    selectedLabelColor = GoldLight,
                    containerColor = palette.surfaceVariant,
                    labelColor = palette.textPrimary
                ),
                modifier = Modifier.testTag("chat_subtab_calls")
            )
        }

        if (subTab == 0 || subTab == 1) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search conversations...", color = palette.textDim, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = accentHeader, modifier = Modifier.size(18.dp)) },
                trailingIcon = if (searchQuery.isNotBlank()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("conversation_search_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentHeader,
                    unfocusedBorderColor = palette.outline,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    focusedContainerColor = palette.surfaceVariant,
                    unfocusedContainerColor = palette.surfaceVariant
                )
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 148.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (subTab) {
                0 -> {
                    if (activeConversations.isEmpty()) {
                        item {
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
                                    Icon(imageVector = Icons.Default.Chat, contentDescription = null, tint = accentHeader, modifier = Modifier.size(36.dp))
                                    Text("No Conversations Yet", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "Say hi from Discover, Friends, or Matches to open a private chat.",
                                        color = palette.textMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    } else {
                        items(items = activeConversations, key = { it.conversationId }) { conv ->
                            val partnerUid = conv.participantUids.firstOrNull { it != currentUid }
                            val partner = partnerUid?.let { membersById[it] } ?: return@items
                            val unreadCount = currentUid?.let { conv.unreadCountByUid[it] } ?: 0L
                            val typingTs = partnerUid.let { conv.typingByUid[it]?.toDate()?.time }
                            val isTyping = typingTs != null && (System.currentTimeMillis() - typingTs) <= 6000L
                            val isOnline = !partner.hideOnlineStatus && MemberPresenceFormatter.isEffectivelyOnline(partner)
                            val isOutgoingPending = conv.requestStatus == "PENDING" && conv.requestedByUid == currentUid

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.card,
                                border = BorderStroke(1.dp, if (unreadCount > 0L) palette.gold else palette.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectPartner(partner) }
                                    .testTag("chat_inbox_row_${conv.conversationId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(modifier = Modifier.size(48.dp)) {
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
                                                Text(partner.displayName.take(1).uppercase(), color = GoldLight, fontWeight = FontWeight.Bold)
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
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isOutgoingPending) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = palette.goldContainer
                                                ) {
                                                    Text(
                                                        text = "Pending",
                                                        color = accentHeader,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = if (isTyping) "Typing..." else (conv.lastMessage ?: "Tap to start chatting"),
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
                                    IconButton(
                                        onClick = { onHideConversation(conv.conversationId) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("hide_conversation_button_${conv.conversationId}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Archive conversation",
                                            tint = palette.textDim
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (requestConversations.isEmpty()) {
                        item {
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
                                    Icon(imageVector = Icons.Default.MarkChatUnread, contentDescription = null, tint = accentHeader, modifier = Modifier.size(36.dp))
                                    Text("No Message Requests", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "When new members message you while Message Request controls are active, their requests appear here.",
                                        color = palette.textMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    } else {
                        items(items = requestConversations, key = { "req_${it.conversationId}" }) { conv ->
                            val partnerUid = conv.participantUids.firstOrNull { it != currentUid }
                            val partner = partnerUid?.let { membersById[it] } ?: return@items
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = palette.card),
                                border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectPartner(partner) }
                                    .testTag("message_request_row_${conv.conversationId}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(46.dp)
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
                                                Text(partner.displayName.take(1).uppercase(), color = GoldLight, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = partner.displayName,
                                                color = palette.textPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = conv.lastMessage ?: "Sent you a message request",
                                                color = palette.textMuted,
                                                fontSize = 12.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = MemberPresenceFormatter.formatRelativeTimeShort(conv.lastMessageTimestamp),
                                            color = palette.textDim,
                                            fontSize = 10.sp
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onRespondMessageRequest(conv.conversationId, false) },
                                            border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.75f)),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("decline_message_request_${conv.conversationId}")
                                        ) {
                                            Icon(imageVector = Icons.Default.Close, contentDescription = null, tint = AlertRed, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.declineRequest, color = AlertRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = { onRespondMessageRequest(conv.conversationId, true) },
                                            colors = ButtonDefaults.buttonColors(containerColor = palette.burgundy),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("accept_message_request_${conv.conversationId}")
                                        ) {
                                            Icon(imageVector = Icons.Default.Check, contentDescription = null, tint = GoldLight, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.acceptRequest, color = GoldLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    if (uiState.callHistory.isEmpty()) {
                        item {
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
                                    Icon(imageVector = Icons.Default.History, contentDescription = null, tint = accentHeader, modifier = Modifier.size(36.dp))
                                    Text("No Call History Yet", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "Recent audio and video calls with durations and missed-call details appear here.",
                                        color = palette.textMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    } else {
                        items(items = uiState.callHistory, key = { it.callId }) { call ->
                            val isOutgoing = call.callerId == currentUid
                            val partnerUid = if (isOutgoing) call.calleeId else call.callerId
                            val partner = membersById[partnerUid]
                            val partnerLabel = partner?.displayName ?: if (isOutgoing) call.calleeName else call.callerName
                            val isVideo = call.callType.equals("VIDEO", ignoreCase = true)
                            val isMissed = call.durationSeconds == 0L && (call.endedReason == "MISSED" || call.endedReason == "NO_ANSWER" || call.status == "DECLINED")
                            val durationText = if (call.durationSeconds > 0L) {
                                CallDurationFormatter.formatDuration(call.durationSeconds)
                            } else {
                                when (call.endedReason) {
                                    "DECLINED" -> "Declined"
                                    "CANCELLED" -> "Cancelled"
                                    "MISSED", "NO_ANSWER" -> "Missed"
                                    else -> call.status.lowercase().replaceFirstChar { it.uppercase() }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.card,
                                border = BorderStroke(1.dp, if (isMissed) AlertRed.copy(alpha = 0.45f) else palette.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(enabled = partner != null) { partner?.let(onSelectPartner) }
                                    .testTag("call_history_row_${call.callId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isMissed) AlertRed.copy(alpha = 0.16f) else palette.surfaceVariant,
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isOutgoing) Icons.AutoMirrored.Filled.CallMade else Icons.AutoMirrored.Filled.CallReceived,
                                                contentDescription = if (isOutgoing) "Outgoing call" else "Incoming call",
                                                tint = if (isMissed) AlertRed else OnlineGreen,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = partnerLabel.ifBlank { "Member" },
                                            color = palette.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${if (isOutgoing) "Outgoing" else "Incoming"} ${if (isVideo) "Video" else "Voice"} • $durationText • ${MemberPresenceFormatter.formatRelativeTimeShort(call.updatedAt ?: call.createdAt)}",
                                            color = if (isMissed) AlertRed else palette.textMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                    if (partner != null) {
                                        IconButton(
                                            onClick = { onCallBack(partner, call.callType) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("call_back_button_${call.callId}")
                                        ) {
                                            Icon(
                                                imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                                                contentDescription = "Call back",
                                                tint = accentHeader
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
