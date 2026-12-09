package com.example.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Reply
import androidx.compose.material.icons.filled.Report
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WavingHand
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.matching.MatchRecommender
import kotlinx.coroutines.launch
import com.example.data.model.ChatMessage
import com.example.data.model.FriendStatus
import com.example.data.model.GalleryPhoto
import com.example.data.model.UserProfile
import com.example.ui.common.AllEmojisPickerDialog
import com.example.ui.common.CountryFlagHelper
import com.example.ui.common.MemberPresenceFormatter
import com.example.ui.common.SogoEmojiTextHelper
import com.example.ui.common.MemberPresenceStatusRow
import com.example.ui.common.SogoEmojiCatalog
import androidx.compose.foundation.lazy.itemsIndexed
import com.example.ui.localization.LocalSogoStrings
import com.example.ui.localization.SOGO_SUPPORTED_LANGUAGES
import com.example.ui.profile.FullScreenGalleryViewerDialog
import com.example.ui.profile.GalleryThumbnailCard
import com.example.ui.profile.ProfilePhotoSourceDialog
import com.example.ui.profile.rememberProfilePhotoPickerController
import com.example.ui.safety.CommunitySafetyGuidelinesDialog
import com.example.ui.theme.AlertRed
import com.example.ui.theme.BurgundyDark
import com.example.ui.theme.BurgundyLight
import com.example.ui.theme.BurgundyPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.MatteBlackBackground
import com.example.ui.theme.MatteBlackCard
import com.example.ui.theme.MatteBlackSurface
import com.example.ui.theme.MatteBlackSurfaceVariant
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.OutlineGold
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextDim
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextWhite
import java.text.SimpleDateFormat
import java.util.Locale
import android.media.AudioAttributes
import android.media.MediaPlayer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileAndChatScreen(
    partner: UserProfile,
    viewModel: ChatViewModel,
    myProfile: UserProfile? = null,
    friendStatus: FriendStatus = FriendStatus.NONE,
    isFollowing: Boolean = false,
    isFavorited: Boolean = false,
    isLiked: Boolean = false,
    onFriendActionClick: () -> Unit = {},
    onDeclineFriendRequest: () -> Unit = {},
    onToggleFollow: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onToggleLike: () -> Unit = {},
    onSayHi: () -> Unit = {},
    onStartAudioCall: () -> Unit = {},
    onStartVideoCall: () -> Unit = {},
    targetLanguageCode: String = "en",
    messageAppearance: MessageAppearanceConfig = MessageAppearanceConfig(),
    onSaveMessageAppearance: (MessageAppearanceConfig) -> Unit = {},
    onResetMessageAppearance: () -> Unit = {},
    onBlockMember: (() -> Unit)? = null,
    initialTab: Int = 0,
    onBack: () -> Unit
) {
    // Hardware and gesture Back Handler returning to Main Dashboard
    BackHandler { onBack() }

    val palette = LocalSogoPalette.current
    val strings = LocalSogoStrings.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    val uiState by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val partnerIsOnline = MemberPresenceFormatter.isEffectivelyOnline(partner)
    val chatPhotoPicker = rememberProfilePhotoPickerController { dataUri ->
        viewModel.sendImageMessage(dataUri)
    }

    var selectedTab by remember(partner.userId, initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var showEmojiDrawer by remember { mutableStateOf(false) }
    var showIcebreakers by remember { mutableStateOf(false) }
    var showMessageSearch by remember { mutableStateOf(false) }
    var showMessageAppearanceDialog by remember { mutableStateOf(false) }
    var lightboxImageUrl by remember { mutableStateOf<String?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showBlockConfirmDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showSafetyGuidelinesDialog by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("Inappropriate content") }
    var reportDetails by remember { mutableStateOf("") }
    var pendingContentReportMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var contentReportReason by remember { mutableStateOf("Harassment or abusive language") }
    var contentReportDetails by remember { mutableStateOf("") }

    val displayedMessages = remember(uiState.messages, uiState.messageSearchQuery) {
        val q = uiState.messageSearchQuery.trim()
        if (q.isEmpty()) uiState.messages
        else uiState.messages.filter { msg ->
            msg.content.contains(q, ignoreCase = true) ||
                (msg.replyToContent ?: "").contains(q, ignoreCase = true)
        }
    }

    val showScrollToLatest by remember(displayedMessages.size) {
        derivedStateOf {
            val total = displayedMessages.size
            if (total <= 4) false
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: total
                lastVisible < total - 2
            }
        }
    }

    if (lightboxImageUrl != null) {
        Dialog(
            onDismissRequest = { lightboxImageUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { lightboxImageUrl = null }
                    .testTag("chat_photo_lightbox"),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = lightboxImageUrl,
                    contentDescription = "Full screen shared photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                )
                IconButton(
                    onClick = { lightboxImageUrl = null },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(20.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MatteBlackSurface.copy(alpha = 0.85f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close photo",
                        tint = GoldLight
                    )
                }
            }
        }
    }

    if (chatPhotoPicker.showSourceChooser) {
        ProfilePhotoSourceDialog(
            onDismiss = { chatPhotoPicker.dismissChooser() },
            onChooseGallery = { chatPhotoPicker.launchGalleryPicker() },
            onTakePhoto = { chatPhotoPicker.launchCameraCapture() }
        )
    }

    LaunchedEffect(partner.userId, myProfile?.userId) {
        viewModel.initializeChat(partner, myProfile)
    }

    // Scroll to newest message when messages change
    LaunchedEffect(uiState.messages.size) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.size - 1)
        }
    }

    if (showSafetyGuidelinesDialog) {
        CommunitySafetyGuidelinesDialog(
            onDismiss = { showSafetyGuidelinesDialog = false },
            onReportMemberInChat = {
                showSafetyGuidelinesDialog = false
                showReportDialog = true
            }
        )
    }

    if (showMessageAppearanceDialog) {
        MessageAppearanceDialog(
            currentConfig = messageAppearance,
            onDismiss = { showMessageAppearanceDialog = false },
            onResetDefault = onResetMessageAppearance,
            onSave = { updated ->
                onSaveMessageAppearance(updated)
                showMessageAppearanceDialog = false
            }
        )
    }

    // Block Confirmation Dialog
    if (showBlockConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showBlockConfirmDialog = false },
            title = { Text("Block ${partner.displayName}?", color = palette.textPrimary) },
            text = {
                Text(
                    "You will no longer receive messages or see each other's profile on SOGO CHAT. This member will be blocked immediately.",
                    color = palette.textMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBlockConfirmDialog = false
                        viewModel.blockCurrentMember {
                            onBlockMember?.invoke()
                            onBack()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed)
                ) {
                    Text("Block Member", color = TextWhite)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockConfirmDialog = false }) {
                    Text("Cancel", color = palette.textMuted)
                }
            },
            containerColor = palette.surface
        )
    }

    // Report Dialog
    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report Member", color = palette.textPrimary) },
            text = {
                Column {
                    Text("Why are you reporting this user?", color = palette.textMuted, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    listOf(
                        "Inappropriate messages or behavior",
                        "Scam or solicitation",
                        "Fake profile or impersonation",
                        "Under 18 years old",
                        "Harassment or hate speech"
                    ).forEach { r ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { reportReason = r }
                                .padding(vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = if (reportReason == r) Icons.Default.Check else Icons.Default.Report,
                                contentDescription = null,
                                tint = if (reportReason == r) palette.gold else palette.textDim,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(r, color = if (reportReason == r) accentHeader else palette.textPrimary, fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = reportDetails,
                        onValueChange = { reportDetails = it },
                        placeholder = { Text("Additional details...", color = palette.textDim, fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth().height(80.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            focusedBorderColor = GoldAccent,
                            unfocusedBorderColor = palette.outline
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showReportDialog = false
                        viewModel.reportCurrentMember(reportReason, reportDetails)
                        reportDetails = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurgundyPrimary)
                ) {
                    Text("Submit Report", color = TextWhite)
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text("Cancel", color = palette.textMuted)
                }
            },
            containerColor = palette.surface
        )
    }

    // Report Confirmation Dialog
    if (uiState.reportSubmitted) {
        AlertDialog(
            onDismissRequest = { viewModel.clearReportSubmitted() },
            title = { Text("Report Submitted", color = accentHeader) },
            text = {
                Text(
                    "Thank you for helping keep SOGO CHAT safe. Your report about ${partner.displayName} has been recorded for review. You can also block this member immediately.",
                    color = palette.textMuted,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearReportSubmitted()
                        showBlockConfirmDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed),
                    modifier = Modifier.testTag("report_submitted_block_button")
                ) {
                    Text("Block Member", color = TextWhite)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.clearReportSubmitted() },
                    modifier = Modifier.testTag("report_submitted_done_button")
                ) {
                    Text("Done", color = accentHeader)
                }
            },
            containerColor = palette.surface
        )
    }

    // Report Content (Message Moderation) Dialog
    pendingContentReportMessage?.let { flaggedMessage ->
        val partnerMessages = remember(uiState.messages, partner.userId) {
            uiState.messages.filter { it.senderId == partner.userId }.takeLast(5).reversed()
        }
        AlertDialog(
            onDismissRequest = {
                if (!uiState.isSubmittingContentReport) {
                    pendingContentReportMessage = null
                }
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Flag,
                        contentDescription = null,
                        tint = palette.gold,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Report Content for Moderation", color = palette.textPrimary, fontSize = 17.sp)
                }
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = "Flagged message (${flaggedMessage.type}):",
                        color = accentHeader,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.surfaceVariant,
                        border = BorderStroke(1.dp, palette.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = flaggedMessage.content.ifBlank { "[${flaggedMessage.type}]" },
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    if (partnerMessages.size > 1) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Switch flagged message:",
                            color = palette.textMuted,
                            fontSize = 11.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            partnerMessages.forEach { candidate ->
                                val isSelected = candidate.messageId == flaggedMessage.messageId
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) BurgundyPrimary else palette.surfaceVariant,
                                    border = BorderStroke(1.dp, if (isSelected) GoldAccent else palette.outline),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { pendingContentReportMessage = candidate }
                                ) {
                                    Text(
                                        text = candidate.content.take(18).ifBlank { candidate.type },
                                        color = if (isSelected) GoldLight else palette.textMuted,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Reason for moderation review:", color = palette.textMuted, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    listOf(
                        "Harassment or abusive language",
                        "Explicit or unwanted sexual content",
                        "Scam, phishing, or solicitation",
                        "Hate speech or threats",
                        "Spam or impersonation"
                    ).forEach { reasonOption ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { contentReportReason = reasonOption }
                                .padding(vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = if (contentReportReason == reasonOption) Icons.Default.Check else Icons.Default.Flag,
                                contentDescription = null,
                                tint = if (contentReportReason == reasonOption) palette.gold else palette.textDim,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = reasonOption,
                                color = if (contentReportReason == reasonOption) accentHeader else palette.textPrimary,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = contentReportDetails,
                        onValueChange = { contentReportDetails = it },
                        placeholder = { Text("Optional context for moderation team...", color = palette.textDim, fontSize = 12.sp) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(76.dp)
                            .testTag("content_report_details_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = palette.textPrimary,
                            unfocusedTextColor = palette.textPrimary,
                            focusedBorderColor = GoldAccent,
                            unfocusedBorderColor = palette.outline
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !uiState.isSubmittingContentReport,
                    onClick = {
                        val targetMsg = flaggedMessage
                        val r = contentReportReason
                        val d = contentReportDetails
                        pendingContentReportMessage = null
                        contentReportDetails = ""
                        viewModel.reportMessageContent(targetMsg, r, d)
                    },
                    modifier = Modifier.testTag("submit_content_report_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = BurgundyPrimary)
                ) {
                    Text("Submit Report", color = GoldLight, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !uiState.isSubmittingContentReport,
                    onClick = { pendingContentReportMessage = null }
                ) {
                    Text("Cancel", color = palette.textMuted)
                }
            },
            containerColor = palette.surface
        )
    }

    if (uiState.contentReportSubmitted) {
        AlertDialog(
            onDismissRequest = { viewModel.clearContentReportSubmitted() },
            title = { Text("Content Flagged for Review", color = accentHeader) },
            text = {
                Text(
                    text = "Thank you for reporting this message. It has been queued in the content_reports collection for review by the moderation team.",
                    color = palette.textMuted,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearContentReportSubmitted()
                        showBlockConfirmDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed),
                    modifier = Modifier.testTag("content_report_block_button")
                ) {
                    Text("Block Member", color = TextWhite)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.clearContentReportSubmitted() },
                    modifier = Modifier.testTag("content_report_done_button")
                ) {
                    Text("Done", color = accentHeader)
                }
            },
            containerColor = palette.surface
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("chat_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to Main Dashboard",
                            tint = GoldLight
                        )
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { selectedTab = if (selectedTab == 0) 1 else 0 }
                    ) {
                        // Partner Avatar
                        Box(modifier = Modifier.size(40.dp)) {
                            if (!partner.photoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(partner.photoUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = partner.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .background(BurgundyPrimary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        partner.displayName.take(1).uppercase(),
                                        color = GoldLight,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(if (partnerIsOnline) OnlineGreen else AlertRed)
                                    .border(1.5.dp, MatteBlackSurface, CircleShape)
                                    .align(Alignment.BottomEnd)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (partner.hideAge) partner.displayName else "${partner.displayName}, ${partner.age}",
                                    color = TextWhite,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = if (selectedTab == 0) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Toggle Profile",
                                    tint = GoldAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            MemberPresenceStatusRow(
                                member = partner,
                                dotSize = 7.dp,
                                fontSize = 11.sp,
                                showOnlineHalo = true
                            )
                        }
                    }
                },
                actions = {
                    // Free Audio Call button
                    IconButton(
                        onClick = onStartAudioCall,
                        enabled = !uiState.isBlocked,
                        modifier = Modifier.testTag("audio_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Call,
                            contentDescription = "Free Voice Call",
                            tint = if (uiState.isBlocked) TextDim else GoldLight
                        )
                    }

                    // Free Video Call button
                    IconButton(
                        onClick = onStartVideoCall,
                        enabled = !uiState.isBlocked,
                        modifier = Modifier.testTag("video_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = "Free Video Call",
                            tint = if (uiState.isBlocked) TextDim else OnlineGreen
                        )
                    }

                    // Overflow Menu
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.testTag("chat_options_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "More Options",
                            tint = TextMuted
                        )
                    }

                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        modifier = Modifier.background(palette.surface)
                    ) {
                        DropdownMenuItem(
                            text = { Text("View Full Profile", color = palette.textPrimary) },
                            onClick = {
                                showOverflowMenu = false
                                selectedTab = 0
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Open Private Chat", color = palette.textPrimary) },
                            onClick = {
                                showOverflowMenu = false
                                selectedTab = 1
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Chat Text & Color", color = accentHeader, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier.testTag("chat_menu_appearance"),
                            onClick = {
                                showOverflowMenu = false
                                showMessageAppearanceDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Community Safety Guidelines", color = accentHeader) },
                            modifier = Modifier.testTag("chat_menu_safety_guidelines"),
                            onClick = {
                                showOverflowMenu = false
                                showSafetyGuidelinesDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Report Member", color = palette.gold) },
                            onClick = {
                                showOverflowMenu = false
                                showReportDialog = true
                            }
                        )
                        val latestPartnerMsgForMenu = uiState.messages.lastOrNull { it.senderId == partner.userId }
                        if (latestPartnerMsgForMenu != null) {
                            DropdownMenuItem(
                                text = { Text("Report Content", color = AlertRed) },
                                modifier = Modifier.testTag("menu_report_content"),
                                onClick = {
                                    showOverflowMenu = false
                                    selectedTab = 1
                                    pendingContentReportMessage = latestPartnerMsgForMenu
                                }
                            )
                        }
                        if (uiState.isBlockedByMe) {
                            DropdownMenuItem(
                                text = { Text("Unblock Member", color = OnlineGreen) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.unblockCurrentMember()
                                }
                            )
                        } else if (!uiState.isBlocked) {
                            DropdownMenuItem(
                                text = { Text("Block Member", color = AlertRed) },
                                onClick = {
                                    showOverflowMenu = false
                                    showBlockConfirmDialog = true
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BurgundyDark,
                    titleContentColor = TextWhite
                )
            )
        },
        containerColor = palette.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            // Screen 2 Segmented Navigation: Full Profile vs Private Chat
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = palette.surface,
                contentColor = accentHeader,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = accentHeader
                    )
                }
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            text = "👤 Member Profile",
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == 0) accentHeader else palette.textMuted,
                            fontSize = 13.sp
                        )
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Text(
                            text = "💬 Private Chat",
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTab == 1) accentHeader else palette.textMuted,
                            fontSize = 13.sp
                        )
                    }
                )
            }

            if (selectedTab == 0) {
                MemberProfileDetailsView(
                    partner = partner,
                    myProfile = myProfile,
                    partnerGalleryPhotos = uiState.partnerGalleryPhotos,
                    friendStatus = friendStatus,
                    isFollowing = isFollowing,
                    isFavorited = isFavorited,
                    isLiked = isLiked,
                    isBlocked = uiState.isBlocked,
                    isBlockedByMe = uiState.isBlockedByMe,
                    onFriendActionClick = onFriendActionClick,
                    onDeclineFriendRequest = onDeclineFriendRequest,
                    onToggleFollow = onToggleFollow,
                    onToggleFavorite = onToggleFavorite,
                    onToggleLike = onToggleLike,
                    onSayHi = onSayHi,
                    onStartVideoCall = onStartVideoCall,
                    onStartChat = { selectedTab = 1 },
                    onBlock = { showBlockConfirmDialog = true },
                    onUnblock = { viewModel.unblockCurrentMember() },
                    onReport = { showReportDialog = true }
                )
            } else {

            AnimatedVisibility(visible = uiState.isBlocked) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("blocked_chat_banner"),
                    color = Color(0xFF3A1219),
                    border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Icon(
                            imageVector = Icons.Default.Block,
                            contentDescription = "Blocked",
                            tint = AlertRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Incoming messages from ${partner.displayName} are restricted while blocked.",
                            color = TextWhite,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (uiState.isBlockedByMe) {
                            TextButton(
                                onClick = { viewModel.unblockCurrentMember() },
                                modifier = Modifier.testTag("chat_unblock_button")
                            ) {
                                Text("Unblock", color = GoldLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = uiState.errorMessage != null && !uiState.isBlocked) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("chat_error_banner"),
                    color = Color(0xFF42121B),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = uiState.errorMessage ?: "",
                            color = TextWhite,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.clearError() }) {
                            Text("Dismiss", color = GoldLight, fontSize = 12.sp)
                        }
                    }
                }
            }

            val latestPartnerMsg = remember(uiState.messages, partner.userId) {
                uiState.messages.lastOrNull { it.senderId == partner.userId }
            }
            if (!uiState.isBlocked) {
                Surface(
                    color = palette.surfaceVariant,
                    border = BorderStroke(1.dp, palette.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clickable { showSafetyGuidelinesDialog = true }
                                .padding(end = 6.dp)
                                .testTag("chat_safety_tips_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = "View Community Safety Guidelines",
                                tint = palette.gold,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = "Moderation active",
                                    color = palette.textMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Safety Guidelines & Tips",
                                    color = accentHeader,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = { showMessageAppearanceDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_appearance_toggle_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Palette,
                                contentDescription = "Customize chat font size and color",
                                tint = accentHeader,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { showMessageSearch = !showMessageSearch },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("chat_search_toggle_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search messages",
                                tint = if (showMessageSearch || uiState.messageSearchQuery.isNotBlank()) accentHeader else palette.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                if (latestPartnerMsg != null) {
                                    pendingContentReportMessage = latestPartnerMsg
                                } else {
                                    showReportDialog = true
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("chat_report_content_button"),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.7f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Flag,
                                contentDescription = "Report Content",
                                tint = AlertRed,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Report",
                                color = accentHeader,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = !uiState.isBlocked && (showMessageSearch || uiState.messageSearchQuery.isNotBlank())) {
                OutlinedTextField(
                    value = uiState.messageSearchQuery,
                    onValueChange = { viewModel.updateMessageSearchQuery(it) },
                    placeholder = { Text("Search messages in this chat...", color = palette.textDim, fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(imageVector = Icons.Default.Search, contentDescription = null, tint = accentHeader, modifier = Modifier.size(16.dp))
                    },
                    trailingIcon = {
                        if (uiState.messageSearchQuery.isNotBlank()) {
                            IconButton(onClick = { viewModel.updateMessageSearchQuery("") }) {
                                Icon(imageVector = Icons.Default.Close, contentDescription = "Clear search", tint = palette.textMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("chat_message_search_input"),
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

            val currentUidForReq = viewModel.getCurrentUserId()
            val activeConv = uiState.activeConversation
            val isIncomingRequest = !uiState.isBlocked &&
                activeConv != null &&
                activeConv.requestStatus == "PENDING" &&
                activeConv.requestedByUid != currentUidForReq
            AnimatedVisibility(visible = isIncomingRequest) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.card,
                    border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("chat_message_request_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "${partner.displayName} sent a message request",
                            color = accentHeader,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Accept to move this chat to your primary inbox, or decline to ignore.",
                            color = palette.textMuted,
                            fontSize = 11.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.declineMessageRequest { onBack() } },
                                border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("chat_decline_request_button")
                            ) {
                                Text(strings.declineRequest, color = AlertRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { showBlockConfirmDialog = true },
                                border = BorderStroke(1.dp, palette.outline),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("chat_block_request_button")
                            ) {
                                Text("Block", color = palette.textMuted, fontSize = 12.sp)
                            }
                            Button(
                                onClick = { viewModel.acceptMessageRequest() },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.burgundy),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("chat_accept_request_button")
                            ) {
                                Text(strings.acceptRequest, color = GoldLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            val vibeMatch = remember(myProfile, partner) {
                MatchRecommender.scoreCandidate(myProfile, partner)
            }
            if (!uiState.isBlocked && myProfile != null) {
                val vibePercent = ((vibeMatch.matchScore.coerceAtLeast(15) * 100) / 100).coerceIn(55, 99)
                val mutualLabel = if (vibeMatch.mutualInterests.isNotEmpty()) {
                    "Shared: ${vibeMatch.mutualInterests.take(3).joinToString(", ")}"
                } else {
                    partner.lookingFor?.takeIf { it.isNotBlank() } ?: "Say hi to spark a conversation"
                }
                Surface(
                    color = BurgundyDark.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, OutlineGold.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                        .testTag("chat_compatibility_strip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "💘 $vibePercent% Match • $mutualLabel",
                            color = GoldLight,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (showIcebreakers) BurgundyPrimary else MatteBlackSurfaceVariant,
                            border = BorderStroke(1.dp, OutlineGold),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showIcebreakers = !showIcebreakers }
                                .testTag("chat_icebreakers_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "Dating Icebreakers",
                                    tint = GoldLight,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Icebreakers",
                                    color = GoldLight,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Real-Time Messages Feed with Scroll-to-Latest FAB
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.isBlocked) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 40.dp)
                                    .testTag("blocked_chat_empty_state"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFF3A1219),
                                        modifier = Modifier.size(60.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Block,
                                            contentDescription = null,
                                            tint = AlertRed,
                                            modifier = Modifier.padding(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "User Blocked",
                                        color = palette.textPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Incoming chat messages and profile discovery for ${partner.displayName} are blocked in Firestore.",
                                        color = palette.textMuted,
                                        fontSize = 12.sp,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        if (uiState.messages.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Surface(
                                            shape = CircleShape,
                                            color = palette.surfaceVariant,
                                            modifier = Modifier.size(56.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Security,
                                                contentDescription = null,
                                                tint = palette.gold,
                                                modifier = Modifier.padding(14.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = "Private Chat",
                                            color = palette.textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Say kumusta to ${partner.displayName}! Messages are private between you and ${partner.displayName}.",
                                            color = palette.textMuted,
                                            fontSize = 12.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }

                        if (uiState.hasMoreOlderMessages) {
                            item(key = "load_older_messages_header") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    OutlinedButton(
                                        onClick = { viewModel.loadOlderMessages() },
                                        enabled = !uiState.isLoadingOlderMessages,
                                        border = BorderStroke(1.dp, OutlineGold),
                                        shape = RoundedCornerShape(18.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("load_older_messages_button")
                                    ) {
                                        if (uiState.isLoadingOlderMessages) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                color = accentHeader,
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Loading earlier messages...", color = accentHeader, fontSize = 12.sp)
                                        } else {
                                            Text("Load earlier messages", color = accentHeader, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }

                        val currentUid = viewModel.getCurrentUserId()
                        items(items = displayedMessages, key = { it.messageId }) { msg ->
                            ChatMessageBubble(
                                message = msg,
                                isFromMe = msg.senderId != partner.userId,
                                currentUserId = currentUid,
                                partnerName = partner.displayName,
                                messageAppearance = messageAppearance,
                                translatedText = uiState.translatedMessagesById[msg.messageId],
                                isTranslating = uiState.translatingMessageIds.contains(msg.messageId),
                                translationError = uiState.translationErrorsById[msg.messageId],
                                onImageClick = { url -> lightboxImageUrl = url },
                                onToggleReaction = { emoji ->
                                    viewModel.toggleMessageReaction(msg.messageId, emoji)
                                },
                                onReply = {
                                    viewModel.setReplyingToMessage(msg)
                                },
                                onTranslate = {
                                    viewModel.translateMessage(
                                        messageId = msg.messageId,
                                        text = msg.content,
                                        targetLanguageCode = targetLanguageCode
                                    )
                                },
                                onHideTranslation = {
                                    viewModel.clearTranslatedMessage(msg.messageId)
                                },
                                onReportContent = { flagged ->
                                    pendingContentReportMessage = flagged
                                },
                                onUnsend = {
                                    viewModel.unsendMessage(msg.messageId)
                                }
                            )
                        }
                    }
                }

                if (showScrollToLatest && !uiState.isBlocked && displayedMessages.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = BurgundyPrimary,
                        border = BorderStroke(1.dp, GoldAccent),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 14.dp, bottom = 10.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                coroutineScope.launch {
                                    listState.animateScrollToItem((displayedMessages.size - 1).coerceAtLeast(0))
                                }
                            }
                            .testTag("chat_scroll_to_latest_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Scroll to latest messages",
                                tint = GoldLight,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Latest",
                                color = GoldLight,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (uiState.isBlocked) {
                Surface(
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("blocked_chat_footer")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = AlertRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Messaging is disabled while this user is blocked.",
                            color = palette.textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                AnimatedVisibility(visible = uiState.isPartnerTyping) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("chat_typing_indicator"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.surfaceVariant,
                            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(OnlineGreen)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${partner.displayName} is typing...",
                                    color = accentHeader,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = showIcebreakers) {
                    DatingIcebreakersBar(
                        partnerName = partner.displayName,
                        onSelectPrompt = { prompt ->
                            viewModel.onInputTextChanged(prompt)
                            showIcebreakers = false
                        }
                    )
                }

                // Quick Dating Stickers & Emojis Bar
                QuickStickersBar(
                    onStickerSelected = { sticker -> viewModel.sendSticker(sticker) }
                )

                val replyTarget = uiState.replyingToMessage
                AnimatedVisibility(visible = replyTarget != null) {
                    replyTarget?.let { target ->
                        val senderLabel = if (target.senderId != partner.userId) "yourself" else partner.displayName
                        Surface(
                            color = palette.surfaceVariant,
                            border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("chat_reply_preview_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Reply,
                                    contentDescription = null,
                                    tint = accentHeader,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Replying to $senderLabel",
                                        color = accentHeader,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = target.content.ifBlank { "[${target.type}]" },
                                        color = palette.textMuted,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.setReplyingToMessage(null) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Cancel reply",
                                        tint = palette.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                var messageFieldState by remember(partner.userId) {
                    mutableStateOf(
                        TextFieldValue(
                            text = uiState.inputText,
                            selection = TextRange(uiState.inputText.length)
                        )
                    )
                }
                var showAllChatEmojisDialog by remember { mutableStateOf(false) }

                LaunchedEffect(uiState.inputText) {
                    if (uiState.inputText != messageFieldState.text) {
                        val safeText = SogoEmojiTextHelper.safeTruncate(uiState.inputText, 2000)
                        messageFieldState = TextFieldValue(
                            text = safeText,
                            selection = TextRange(safeText.length)
                        )
                    }
                }

                if (showAllChatEmojisDialog) {
                    AllEmojisPickerDialog(
                        title = "Insert Emoji",
                        selectedEmoji = null,
                        dismissOnSelect = false,
                        onDismiss = { showAllChatEmojisDialog = false },
                        onEmojiSelected = { emoji ->
                            val updated = SogoEmojiTextHelper.insertAtCursor(messageFieldState, emoji, 2000)
                            messageFieldState = updated
                            viewModel.onInputTextChanged(updated.text)
                        }
                    )
                }

                // Chat Input Bar with Emoji Picker Toggle & Photo Attachment
                ChatInputBar(
                    inputText = uiState.inputText,
                    inputFieldValue = messageFieldState,
                    isEmojiDrawerOpen = showEmojiDrawer,
                    isSending = uiState.isSending,
                    onToggleEmojiDrawer = { showEmojiDrawer = !showEmojiDrawer },
                    onAttachPhoto = { chatPhotoPicker.openChooser() },
                    onTextChanged = { viewModel.onInputTextChanged(it) },
                    onFieldValueChanged = { updated ->
                        val clamped = SogoEmojiTextHelper.clampTextFieldValue(updated, 2000)
                        messageFieldState = clamped
                        viewModel.onInputTextChanged(clamped.text)
                    },
                    onSend = {
                        showEmojiDrawer = false
                        viewModel.sendTextMessage()
                    }
                )

                AnimatedVisibility(visible = showEmojiDrawer) {
                    ChatEmojiPickerDrawer(
                        onEmojiSelected = { emoji ->
                            val updated = SogoEmojiTextHelper.insertAtCursor(messageFieldState, emoji, 2000)
                            messageFieldState = updated
                            viewModel.onInputTextChanged(updated.text)
                        },
                        onOpenAllEmojis = { showAllChatEmojisDialog = true }
                    )
                }
            }

            val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            if (!imeOpen) {
                // Keep Chat Input Bar & Emoji Drawer clear above MovableBottomAdBanner
                Spacer(modifier = Modifier.height(92.dp))
            }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemberProfileDetailsView(
    partner: UserProfile,
    myProfile: UserProfile? = null,
    partnerGalleryPhotos: List<GalleryPhoto> = emptyList(),
    friendStatus: FriendStatus = FriendStatus.NONE,
    isFollowing: Boolean = false,
    isFavorited: Boolean = false,
    isLiked: Boolean = false,
    isBlocked: Boolean = false,
    isBlockedByMe: Boolean = false,
    onFriendActionClick: () -> Unit = {},
    onDeclineFriendRequest: () -> Unit = {},
    onToggleFollow: () -> Unit = {},
    onToggleFavorite: () -> Unit = {},
    onToggleLike: () -> Unit = {},
    onSayHi: () -> Unit = {},
    onStartVideoCall: () -> Unit = {},
    onStartChat: () -> Unit,
    onBlock: () -> Unit,
    onUnblock: () -> Unit = {},
    onReport: () -> Unit
) {
    val partnerIsOnline = MemberPresenceFormatter.isEffectivelyOnline(partner)
    val mutualInterests = remember(myProfile, partner) {
        MatchRecommender.computeMutualInterests(myProfile, partner)
    }
    val allTags = remember(partner) {
        (partner.interests + partner.hobbies).map { it.trim() }.filter { it.isNotBlank() }.distinct()
    }
    val resolvedUsername = remember(partner.username, partner.displayName) {
        partner.username?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }
            ?: partner.displayName.lowercase(Locale.ENGLISH).replace(Regex("[^a-z0-9._]"), "").ifBlank { "member" }
    }
    val resolvedRelationshipStatus = remember(partner.relationshipStatus) {
        partner.relationshipStatus?.trim()?.takeIf { it.isNotBlank() } ?: "Single"
    }
    val resolvedLookingFor = remember(partner.lookingFor) {
        partner.lookingFor?.trim()?.takeIf { it.isNotBlank() } ?: "Genuine connections"
    }
    val locationDisplay = remember(partner.hideLocation, partner.country, partner.city) {
        if (partner.hideLocation) {
            "Location hidden"
        } else {
            CountryFlagHelper.formatCountryWithFlag(partner.country, partner.city)
        }
    }

    var showCancelPendingDialog by remember { mutableStateOf(false) }
    var showUnfriendDialog by remember { mutableStateOf(false) }

    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    val isPrivacyRestricted = partner.profilePrivacy.equals("FRIENDS_ONLY", ignoreCase = true) &&
        friendStatus != FriendStatus.FRIENDS

    if (showCancelPendingDialog) {
        AlertDialog(
            onDismissRequest = { showCancelPendingDialog = false },
            title = { Text("Friend Request Pending", color = palette.textPrimary) },
            text = {
                Text(
                    "Your friend request to ${partner.displayName} is pending acceptance. Would you like to cancel it?",
                    color = palette.textMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCancelPendingDialog = false
                        onDeclineFriendRequest()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed)
                ) {
                    Text("Cancel Request", color = TextWhite)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelPendingDialog = false }) {
                    Text("Keep Pending", color = accentHeader)
                }
            },
            containerColor = palette.surface
        )
    }

    if (showUnfriendDialog) {
        AlertDialog(
            onDismissRequest = { showUnfriendDialog = false },
            title = { Text("Connected as Friends", color = palette.textPrimary) },
            text = {
                Text(
                    "You and ${partner.displayName} are friends. Remove from your friends list?",
                    color = palette.textMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnfriendDialog = false
                        onDeclineFriendRequest()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed)
                ) {
                    Text("Unfriend", color = TextWhite)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnfriendDialog = false }) {
                    Text("Keep Friend", color = accentHeader)
                }
            },
            containerColor = palette.surface
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Centered, Moderate-Size Social Profile Card
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(
                    1.2.dp,
                    Brush.horizontalGradient(listOf(OutlineGold, BurgundyPrimary, OutlineGold))
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("centered_social_profile_card")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!partner.coverPhotoUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(partner.coverPhotoUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = "${partner.displayName} cover photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                                .testTag("member_cover_photo_banner")
                        )
                    }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Top Community & Presence Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BurgundyDark.copy(alpha = 0.9f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = GoldLight,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "18+ COMMUNITY",
                                    color = GoldLight,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.surface,
                            border = BorderStroke(
                                1.dp,
                                if (!partner.hideOnlineStatus && partnerIsOnline) OnlineGreen else AlertRed
                            )
                        ) {
                            MemberPresenceStatusRow(
                                member = partner,
                                dotSize = 9.dp,
                                fontSize = 11.sp,
                                showOnlineHalo = true,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Centered Circular Profile Photo
                    Box(
                        contentAlignment = Alignment.BottomEnd,
                        modifier = Modifier.size(116.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .border(
                                    3.dp,
                                    Brush.linearGradient(listOf(GoldLight, BurgundyPrimary, GoldAccent)),
                                    CircleShape
                                )
                                .background(palette.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!partner.photoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(partner.photoUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "${partner.displayName}'s profile photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = partner.displayName.take(1).uppercase(),
                                    color = accentHeader,
                                    fontSize = 44.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(if (!partner.hideOnlineStatus && partnerIsOnline) OnlineGreen else AlertRed)
                                .border(3.dp, palette.card, CircleShape)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Name, Age & Username
                    Text(
                        text = if (partner.hideAge) {
                            partner.displayName
                        } else {
                            "${partner.displayName}, ${partner.age}"
                        },
                        color = palette.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = "@$resolvedUsername",
                        color = accentHeader,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("profile_username_text")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Country + Flag & Gender line
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = if (partner.hideLocation) Icons.Default.Lock else Icons.Default.Public,
                            contentDescription = null,
                            tint = accentHeader,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = locationDisplay,
                            color = palette.textMuted,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "  •  ${partner.gender}",
                            color = palette.textDim,
                            fontSize = 13.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Structured Profile Summary Pills (Age, Relationship Status, Looking For)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        ProfileInfoChip(
                            label = "Age",
                            value = if (partner.hideAge) "Private" else "${partner.age} yrs"
                        )
                        ProfileInfoChip(
                            label = "Status",
                            value = resolvedRelationshipStatus
                        )
                        ProfileInfoChip(
                            label = "Looking for",
                            value = resolvedLookingFor
                        )
                        partner.activityStatus?.takeIf { it.isNotBlank() }?.let { status ->
                            ProfileInfoChip(
                                label = "Mood",
                                value = status
                            )
                        }
                        if (partner.languages.isNotEmpty()) {
                            val langLabel = partner.languages.take(3).joinToString(", ") { codeOrName ->
                                SOGO_SUPPORTED_LANGUAGES.firstOrNull {
                                    it.code.equals(codeOrName, ignoreCase = true)
                                }?.displayName ?: codeOrName
                            }
                            ProfileInfoChip(
                                label = "Languages",
                                value = langLabel
                            )
                        }
                    }

                    if (allTags.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            allTags.take(6).forEach { tag ->
                                val isMutual = mutualInterests.any { it.equals(tag, ignoreCase = true) }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isMutual) OnlineGreen.copy(alpha = 0.14f) else palette.surfaceVariant,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isMutual) OnlineGreen.copy(alpha = 0.7f) else palette.outline
                                    )
                                ) {
                                    Text(
                                        text = if (isMutual) "★ $tag" else tag,
                                        color = if (isMutual) OnlineGreen else palette.textMuted,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Three Prominent Connection Buttons: 1. Add Friend, 2. Chat Now, 3. Video Call Now
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 1. Add Friend (supports Add Friend -> Pending -> Accept/Reject -> Friends)
                        if (isBlocked) {
                            OutlinedButton(
                                onClick = {},
                                enabled = false,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("profile_add_friend_button"),
                                shape = RoundedCornerShape(25.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    disabledContainerColor = MatteBlackSurfaceVariant,
                                    disabledContentColor = TextDim
                                ),
                                border = BorderStroke(1.dp, OutlineSubtle)
                            ) {
                                Icon(imageVector = Icons.Default.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Add Friend (Restricted)", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        } else if (friendStatus == FriendStatus.REQUEST_RECEIVED) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onFriendActionClick,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 50.dp)
                                        .testTag("profile_add_friend_button"),
                                    shape = RoundedCornerShape(25.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = OnlineGreen,
                                        contentColor = MatteBlackBackground
                                    )
                                ) {
                                    Icon(imageVector = Icons.Default.Check, contentDescription = "Accept Friend Request", modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Accept Request", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }

                                OutlinedButton(
                                    onClick = onDeclineFriendRequest,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 50.dp)
                                        .testTag("profile_reject_friend_button"),
                                    shape = RoundedCornerShape(25.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = MatteBlackSurface,
                                        contentColor = AlertRed
                                    ),
                                    border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.75f))
                                ) {
                                    Icon(imageVector = Icons.Default.Close, contentDescription = "Reject Friend Request", modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Reject", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            val friendLabel = when (friendStatus) {
                                FriendStatus.NONE -> "Add Friend"
                                FriendStatus.REQUEST_SENT -> "Pending"
                                FriendStatus.FRIENDS -> "Friends"
                                FriendStatus.REQUEST_RECEIVED -> "Accept"
                            }
                            val friendIcon = when (friendStatus) {
                                FriendStatus.NONE -> Icons.Default.PersonAdd
                                FriendStatus.REQUEST_SENT -> Icons.Default.HourglassTop
                                FriendStatus.FRIENDS -> Icons.Default.HowToReg
                                FriendStatus.REQUEST_RECEIVED -> Icons.Default.Check
                            }
                            val friendTint = when (friendStatus) {
                                FriendStatus.NONE -> accentHeader
                                FriendStatus.REQUEST_SENT -> palette.gold
                                FriendStatus.FRIENDS,
                                FriendStatus.REQUEST_RECEIVED -> OnlineGreen
                            }
                            val friendBorder = when (friendStatus) {
                                FriendStatus.NONE -> OutlineGold
                                FriendStatus.REQUEST_SENT -> GoldAccent
                                FriendStatus.FRIENDS,
                                FriendStatus.REQUEST_RECEIVED -> OnlineGreen
                            }
                            OutlinedButton(
                                onClick = {
                                    when (friendStatus) {
                                        FriendStatus.NONE -> onFriendActionClick()
                                        FriendStatus.REQUEST_SENT -> showCancelPendingDialog = true
                                        FriendStatus.FRIENDS -> showUnfriendDialog = true
                                        FriendStatus.REQUEST_RECEIVED -> onFriendActionClick()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("profile_add_friend_button"),
                                shape = RoundedCornerShape(25.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (friendStatus == FriendStatus.REQUEST_SENT) {
                                        palette.surfaceVariant
                                    } else {
                                        palette.surface
                                    },
                                    contentColor = friendTint
                                ),
                                border = BorderStroke(1.2.dp, friendBorder)
                            ) {
                                Icon(
                                    imageVector = friendIcon,
                                    contentDescription = friendLabel,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = friendLabel, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // 2 & 3: Chat Now & Video Call Now side by side on moderate card
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onStartChat,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("start_private_conversation_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isBlocked) Color(0xFF3A1219) else BurgundyPrimary,
                                    contentColor = TextWhite
                                ),
                                shape = RoundedCornerShape(25.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isBlocked) AlertRed else GoldAccent
                                )
                            ) {
                                Icon(
                                    imageVector = if (isBlocked) Icons.Default.Block else Icons.Default.Chat,
                                    contentDescription = "Chat Now",
                                    tint = if (isBlocked) AlertRed else GoldLight,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isBlocked) "Restricted" else "Chat Now",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }

                            Button(
                                onClick = onStartVideoCall,
                                enabled = !isBlocked,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("profile_video_call_button"),
                                shape = RoundedCornerShape(25.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = OnlineGreen.copy(alpha = 0.22f),
                                    contentColor = OnlineGreen,
                                    disabledContainerColor = palette.surfaceVariant,
                                    disabledContentColor = palette.textDim
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (isBlocked) palette.outline else OnlineGreen
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Videocam,
                                    contentDescription = "Video Call Now",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Video Call Now",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Social Engagement Row: Like, Follow, Favorite, Say Hi
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onToggleLike,
                    enabled = !isBlocked,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("profile_like_button"),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isLiked) BurgundyPrimary else palette.surface,
                        contentColor = if (isLiked) GoldLight else palette.textPrimary
                    ),
                    border = BorderStroke(1.dp, if (isLiked) GoldAccent else palette.outline)
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Like profile",
                        tint = if (isLiked) Color(0xFFFF4D6D) else palette.gold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isLiked) "Liked" else "Like", fontSize = 11.sp, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onToggleFollow,
                    enabled = !isBlocked,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("profile_follow_button"),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isFollowing) BurgundyDark else palette.surface,
                        contentColor = if (isFollowing) GoldLight else palette.textPrimary
                    ),
                    border = BorderStroke(1.dp, if (isFollowing) GoldAccent else palette.outline)
                ) {
                    Icon(
                        imageVector = if (isFollowing) Icons.Default.HowToReg else Icons.Default.PersonOutline,
                        contentDescription = "Follow member",
                        tint = palette.gold,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isFollowing) "Following" else "Follow", fontSize = 11.sp, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onToggleFavorite,
                    enabled = !isBlocked,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("profile_favorite_button"),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isFavorited) BurgundyDark else palette.surface,
                        contentColor = if (isFavorited) GoldLight else palette.textPrimary
                    ),
                    border = BorderStroke(1.dp, if (isFavorited) GoldAccent else palette.outline)
                ) {
                    Icon(
                        imageVector = if (isFavorited) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = "Favorite member",
                        tint = if (isFavorited) GoldLight else accentHeader,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isFavorited) "Saved" else "Fav", fontSize = 11.sp, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onSayHi,
                    enabled = !isBlocked,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("profile_say_hi_button"),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = palette.surface,
                        contentColor = OnlineGreen
                    ),
                    border = BorderStroke(1.dp, if (isBlocked) palette.outline else OnlineGreen.copy(alpha = 0.7f))
                ) {
                    Icon(
                        imageVector = Icons.Default.WavingHand,
                        contentDescription = "Say Hi",
                        tint = if (isBlocked) palette.textDim else OnlineGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Hi!", fontSize = 11.sp, maxLines = 1, fontWeight = FontWeight.Bold)
                }
            }

        if (isPrivacyRestricted) {
            Spacer(modifier = Modifier.height(14.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_privacy_locked_card"),
                colors = CardDefaults.cardColors(containerColor = palette.surface),
                border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Friends-only profile",
                        tint = accentHeader,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Friends-Only Profile Details",
                            color = accentHeader,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${partner.displayName} shares their bio, gallery, and interests with friends only. Connect as friends to view full details.",
                            color = palette.textMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        } else {
        if (partnerGalleryPhotos.isNotEmpty()) {
            var partnerGalleryViewerIndex by remember { mutableStateOf<Int?>(null) }
            val openPartnerIndex = partnerGalleryViewerIndex
            if (openPartnerIndex != null) {
                FullScreenGalleryViewerDialog(
                    photos = partnerGalleryPhotos,
                    initialIndex = openPartnerIndex,
                    canDelete = false,
                    viewerUserId = null,
                    onDismiss = { partnerGalleryViewerIndex = null }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = palette.surface),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "PHOTO GALLERY (${partnerGalleryPhotos.size})",
                        color = accentHeader,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(
                            items = partnerGalleryPhotos,
                            key = { idx, item -> item.photoId.ifBlank { "${item.id}_$idx" } }
                        ) { index, item ->
                            GalleryThumbnailCard(
                                photo = item,
                                index = index,
                                canDelete = false,
                                height = 112.dp,
                                onOpenViewer = { tappedIdx -> partnerGalleryViewerIndex = tappedIdx }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Personality Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = palette.surface),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "PERSONALITY",
                    color = accentHeader,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = BurgundyDark.copy(alpha = 0.8f),
                    border = CardDefaults.outlinedCardBorder().copy(
                        brush = Brush.horizontalGradient(listOf(OutlineGold, GoldAccent))
                    )
                ) {
                    Text(
                        text = "✨ ${partner.personality?.ifBlank { "Romantic & Friendly" } ?: "Romantic & Friendly"}",
                        color = GoldLight,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // About Me Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = palette.surface),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "ABOUT ME",
                    color = accentHeader,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (!partner.aboutMe.isNullOrBlank()) partner.aboutMe else "No bio provided yet.",
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Interests, Hobbies & Mutual Matches Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = palette.surface),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "INTERESTS, HOBBIES & PASSIONS",
                    color = accentHeader,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                if (mutualInterests.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "✨ ${mutualInterests.size} Mutual Interest(s): ${mutualInterests.joinToString(", ")}",
                        color = OnlineGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (allTags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        allTags.forEach { tag ->
                            val isMutual = mutualInterests.any { it.equals(tag, ignoreCase = true) }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isMutual) OnlineGreen.copy(alpha = 0.14f) else palette.surfaceVariant,
                                border = CardDefaults.outlinedCardBorder().copy(
                                    brush = Brush.horizontalGradient(
                                        if (isMutual) listOf(OnlineGreen, GoldAccent)
                                        else listOf(OutlineSubtle, OutlineGold)
                                    )
                                )
                            ) {
                                Text(
                                    text = tag,
                                    color = if (isMutual) OnlineGreen else palette.textPrimary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "No interests listed.",
                        color = palette.textMuted,
                        fontSize = 13.sp
                    )
                }
            }
        }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Safety note & Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onReport) {
                Text("Report Member", color = GoldAccent, fontSize = 12.sp)
            }
            if (isBlockedByMe) {
                TextButton(
                    onClick = onUnblock,
                    modifier = Modifier.testTag("profile_unblock_button")
                ) {
                    Text("Unblock Member", color = OnlineGreen, fontSize = 12.sp)
                }
            } else if (!isBlocked) {
                TextButton(
                    onClick = onBlock,
                    modifier = Modifier.testTag("profile_block_button")
                ) {
                    Text("Block Member", color = AlertRed, fontSize = 12.sp)
                }
            } else {
                Text("Blocked", color = AlertRed, fontSize = 12.sp)
            }
        }

        Spacer(modifier = Modifier.height(96.dp))
        }
    }
}

@Composable
private fun ProfileInfoChip(
    label: String,
    value: String
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$label: ",
                color = accentHeader,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = value,
                color = palette.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatMessageBubble(
    message: ChatMessage,
    isFromMe: Boolean,
    currentUserId: String? = null,
    partnerName: String = "",
    messageAppearance: MessageAppearanceConfig = MessageAppearanceConfig(),
    translatedText: String? = null,
    isTranslating: Boolean = false,
    translationError: String? = null,
    onImageClick: (String) -> Unit = {},
    onToggleReaction: (String) -> Unit = {},
    onReply: () -> Unit = {},
    onTranslate: () -> Unit = {},
    onHideTranslation: () -> Unit = {},
    onReportContent: (ChatMessage) -> Unit = {},
    onUnsend: () -> Unit = {}
) {
    val palette = LocalSogoPalette.current
    val strings = LocalSogoStrings.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    val defaultBubbleColor = if (message.isDeleted) {
        palette.surfaceVariant
    } else if (isFromMe) {
        BurgundyPrimary
    } else {
        palette.card
    }
    val defaultTextColor = if (isFromMe) TextWhite else palette.textPrimary
    val resolvedBubbleColors = if (message.isDeleted) {
        ReadableBubbleColors(defaultBubbleColor, palette.textMuted, contrastAdjusted = false)
    } else {
        MessageAppearanceContrast.resolveReadableColors(
            requestedTextColor = messageAppearance.resolveRequestedColor(),
            defaultBubbleColor = defaultBubbleColor,
            defaultTextColor = defaultTextColor
        )
    }
    val bubbleColor = resolvedBubbleColors.bubbleBackground
    val bubbleIsDark = bubbleColor.luminance() < 0.35f
    val shape = if (isFromMe) {
        RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp)
    } else {
        RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)
    }

    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val formattedTime = message.createdAt?.toDate()?.let { timeFormat.format(it) } ?: "Just now"
    var showReactionBar by remember { mutableStateOf(false) }
    var showAllReactionsDialog by remember { mutableStateOf(false) }
    var showUnsendConfirm by remember { mutableStateOf(false) }

    val myReaction = if (!currentUserId.isNullOrBlank()) message.reactions[currentUserId] else null

    if (showUnsendConfirm) {
        AlertDialog(
            onDismissRequest = { showUnsendConfirm = false },
            title = { Text("Unsend Message?", color = palette.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This replaces the message content with \"Message unsent\" for both participants.",
                    color = palette.textMuted,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnsendConfirm = false
                        showReactionBar = false
                        onUnsend()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed),
                    modifier = Modifier.testTag("confirm_unsend_message_button")
                ) {
                    Text("Unsend", color = TextWhite, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnsendConfirm = false }) {
                    Text("Cancel", color = accentHeader)
                }
            },
            containerColor = palette.surface
        )
    }

    if (showAllReactionsDialog) {
        AllEmojisPickerDialog(
            title = "React to Message",
            selectedEmoji = myReaction,
            onDismiss = { showAllReactionsDialog = false },
            onEmojiSelected = { emoji ->
                showReactionBar = false
                onToggleReaction(emoji)
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isFromMe) Alignment.End else Alignment.Start
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (isFromMe) Arrangement.End else Arrangement.Start
        ) {
            if (isFromMe && !message.isDeleted) {
                IconButton(
                    onClick = { showReactionBar = !showReactionBar },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("react_message_button_${message.messageId}")
                ) {
                    Icon(
                        imageVector = Icons.Default.AddReaction,
                        contentDescription = "React or unsend message",
                        tint = if (myReaction != null) GoldAccent else TextDim,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Surface(
                shape = shape,
                color = bubbleColor,
                border = if (isFromMe && !message.isDeleted) {
                    CardDefaults.outlinedCardBorder().copy(brush = Brush.horizontalGradient(listOf(BurgundyLight, GoldAccent)))
                } else {
                    CardDefaults.outlinedCardBorder()
                },
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .clickable(enabled = !message.isDeleted) { showReactionBar = !showReactionBar }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    if (!message.isDeleted && (!message.replyToMessageId.isNullOrBlank() || !message.replyToContent.isNullOrBlank())) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isFromMe) BurgundyDark.copy(alpha = 0.7f) else palette.surfaceVariant,
                            border = BorderStroke(1.dp, OutlineGold.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                Text(
                                    text = message.replyToSenderName?.ifBlank { partnerName.ifBlank { "Reply" } } ?: "Reply",
                                    color = if (isFromMe) GoldLight else accentHeader,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = message.replyToContent.orEmpty(),
                                    color = if (isFromMe) TextWhite.copy(alpha = 0.85f) else palette.textMuted,
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (message.isDeleted) {
                        Text(
                            text = "Message unsent",
                            color = palette.textMuted,
                            fontSize = 13.sp,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                        )
                    } else when (message.type) {
                        "IMAGE" -> {
                            val imageUrl = message.mediaUrl
                            if (!imageUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = imageUrl,
                                    contentDescription = "Shared image (tap to view full screen)",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onImageClick(imageUrl) },
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                            if (message.content.isNotBlank()) {
                                Text(
                                    text = message.content,
                                    color = resolvedBubbleColors.textColor,
                                    fontSize = messageAppearance.fontSize.fontSizeSp.sp,
                                    lineHeight = messageAppearance.fontSize.lineHeightSp.sp
                                )
                            }
                        }
                        "VOICE" -> {
                            val audioUrl = message.mediaUrl?.trim().takeIf { !it.isNullOrBlank() }
                            var isPlayingVoice by remember(message.messageId, audioUrl) { mutableStateOf(false) }
                            var voicePlaybackError by remember(message.messageId) { mutableStateOf(false) }
                            val activeVoicePlayer = remember(message.messageId) { mutableStateOf<MediaPlayer?>(null) }

                            DisposableEffect(message.messageId) {
                                onDispose {
                                    runCatching {
                                        activeVoicePlayer.value?.stop()
                                    }
                                    runCatching {
                                        activeVoicePlayer.value?.release()
                                    }
                                    activeVoicePlayer.value = null
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (audioUrl != null) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isFromMe) GoldAccent else BurgundyPrimary,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                val currentPlayer = activeVoicePlayer.value
                                                if (isPlayingVoice && currentPlayer != null) {
                                                    runCatching { currentPlayer.pause() }
                                                    isPlayingVoice = false
                                                } else if (currentPlayer != null) {
                                                    runCatching {
                                                        currentPlayer.start()
                                                        isPlayingVoice = true
                                                    }.onFailure {
                                                        voicePlaybackError = true
                                                        isPlayingVoice = false
                                                    }
                                                } else {
                                                    voicePlaybackError = false
                                                    val created = MediaPlayer()
                                                    activeVoicePlayer.value = created
                                                    runCatching {
                                                        created.setAudioAttributes(
                                                            AudioAttributes.Builder()
                                                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                                                .build()
                                                        )
                                                        created.setDataSource(audioUrl)
                                                        created.setOnPreparedListener { mp ->
                                                            mp.start()
                                                            isPlayingVoice = true
                                                        }
                                                        created.setOnCompletionListener { mp ->
                                                            isPlayingVoice = false
                                                            runCatching { mp.seekTo(0) }
                                                        }
                                                        created.setOnErrorListener { mp, _, _ ->
                                                            isPlayingVoice = false
                                                            voicePlaybackError = true
                                                            runCatching { mp.release() }
                                                            activeVoicePlayer.value = null
                                                            true
                                                        }
                                                        created.prepareAsync()
                                                    }.onFailure {
                                                        voicePlaybackError = true
                                                        isPlayingVoice = false
                                                        runCatching { created.release() }
                                                        activeVoicePlayer.value = null
                                                    }
                                                }
                                            }
                                            .testTag("voice_play_button_${message.messageId}")
                                    ) {
                                        Icon(
                                            imageVector = if (isPlayingVoice) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (isPlayingVoice) "Pause voice note" else "Play voice note",
                                            tint = MatteBlackBackground,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                } else {
                                    Surface(
                                        shape = CircleShape,
                                        color = palette.surfaceVariant,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Mic,
                                            contentDescription = "Audio note unavailable",
                                            tint = palette.textMuted,
                                            modifier = Modifier.padding(8.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        listOf(14, 22, 10, 28, 18, 24, 12, 20, 16).forEach { h ->
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(h.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(if (isFromMe) GoldLight else BurgundyLight)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = when {
                                            voicePlaybackError -> "Could not play audio note"
                                            audioUrl == null -> "Audio note unavailable"
                                            isPlayingVoice -> "Playing audio note..."
                                            else -> message.content.ifBlank { "Voice message" }
                                        },
                                        color = if (bubbleIsDark) GoldLight else palette.textMuted,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                        "STICKER" -> {
                            Text(
                                text = message.content,
                                fontSize = 24.sp,
                                modifier = Modifier.padding(4.dp)
                            )
                        }
                        else -> {
                            Text(
                                text = message.content,
                                color = resolvedBubbleColors.textColor,
                                fontSize = messageAppearance.fontSize.fontSizeSp.sp,
                                lineHeight = messageAppearance.fontSize.lineHeightSp.sp
                            )
                        }
                    }

                    if (!message.isDeleted && !translatedText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isFromMe) BurgundyDark.copy(alpha = 0.6f) else palette.surfaceVariant,
                            border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("translated_message_card_${message.messageId}")
                        ) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Translated",
                                        color = if (isFromMe) GoldLight else accentHeader,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = strings.hideTranslation,
                                        color = if (isFromMe) GoldLight.copy(alpha = 0.8f) else palette.textMuted,
                                        fontSize = 10.sp,
                                        modifier = Modifier
                                            .clickable { onHideTranslation() }
                                            .testTag("hide_translation_button_${message.messageId}")
                                    )
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = translatedText,
                                    color = if (isFromMe) TextWhite else palette.textPrimary,
                                    fontSize = (messageAppearance.fontSize.fontSizeSp - 1f).coerceAtLeast(11f).sp,
                                    lineHeight = (messageAppearance.fontSize.lineHeightSp - 2f).coerceAtLeast(16f).sp
                                )
                            }
                        }
                    }

                    if (!message.isDeleted && !translationError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = translationError,
                            color = AlertRed,
                            fontSize = 11.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Timestamp, Translate Trigger & Read Receipt Checkmarks
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!message.isDeleted && message.content.isNotBlank() && message.type in setOf("TEXT", "IMAGE") && translatedText.isNullOrBlank()) {
                            Text(
                                text = if (isTranslating) strings.translating else strings.translateMessage,
                                color = if (bubbleIsDark) GoldLight else BurgundyPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clickable(enabled = !isTranslating) { onTranslate() }
                                    .padding(end = 8.dp)
                                    .testTag("translate_message_button_${message.messageId}")
                            )
                        }
                        Text(
                            text = formattedTime,
                            color = if (bubbleIsDark) GoldLight.copy(alpha = 0.8f) else palette.textDim,
                            fontSize = 10.sp
                        )
                        if (isFromMe) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = if (message.isRead) Icons.Default.DoneAll else Icons.Default.Check,
                                contentDescription = if (message.isRead) "Read" else "Sent",
                                tint = when {
                                    message.isRead && bubbleIsDark -> GoldLight
                                    message.isRead -> BurgundyPrimary
                                    else -> palette.textDim
                                },
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }

            if (!isFromMe && !message.isDeleted) {
                IconButton(
                    onClick = { showReactionBar = !showReactionBar },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("react_message_button_${message.messageId}")
                ) {
                    Icon(
                        imageVector = Icons.Default.AddReaction,
                        contentDescription = "React with emoji",
                        tint = if (myReaction != null) GoldAccent else palette.textDim,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = { onReportContent(message) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("report_message_button_${message.messageId}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Flag,
                        contentDescription = "Report Content",
                        tint = AlertRed.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Displayed Message Reactions Row
        if (!message.isDeleted && message.reactions.isNotEmpty()) {
            val grouped = message.reactions.values.groupingBy { it }.eachCount()
            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                grouped.forEach { (emoji, count) ->
                    val isMine = myReaction == emoji
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isMine) BurgundyPrimary else palette.surfaceVariant,
                        border = BorderStroke(1.dp, if (isMine) GoldAccent else palette.outline),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onToggleReaction(emoji) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = emoji, fontSize = 13.sp)
                            if (count > 1) {
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "$count",
                                    color = if (isMine) GoldLight else accentHeader,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Expandable Quick Reaction Selector Bar
        AnimatedVisibility(visible = showReactionBar && !message.isDeleted) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.55f)),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("👍", "❤️", "😂", "😍", "🔥", "😢").forEach { emoji ->
                        val isMine = myReaction == emoji
                        Surface(
                            shape = CircleShape,
                            color = if (isMine) BurgundyPrimary else palette.surfaceVariant,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable {
                                    showReactionBar = false
                                    onToggleReaction(emoji)
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = emoji, fontSize = 18.sp)
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = palette.surfaceVariant,
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showAllReactionsDialog = true }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "+ All", color = accentHeader, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (!message.isDeleted) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.surfaceVariant,
                            border = BorderStroke(1.dp, OutlineGold.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    showReactionBar = false
                                    onReply()
                                }
                                .testTag("reply_message_chip_${message.messageId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Reply,
                                    contentDescription = strings.replyAction,
                                    tint = accentHeader,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.replyAction,
                                    color = accentHeader,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    if (isFromMe && !message.isDeleted) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF3A1219),
                            border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showUnsendConfirm = true }
                                .testTag("unsend_message_chip_${message.messageId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = null,
                                    tint = AlertRed,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Unsend",
                                    color = TextWhite,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else if (!isFromMe && !message.isDeleted) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF3A1219),
                            border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    showReactionBar = false
                                    onReportContent(message)
                                }
                                .testTag("report_content_chip_${message.messageId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Flag,
                                    contentDescription = null,
                                    tint = AlertRed,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Report Content",
                                    color = TextWhite,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DatingIcebreakersBar(
    partnerName: String,
    onSelectPrompt: (String) -> Unit
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    val firstName = partnerName.trim().substringBefore(" ").ifBlank { "there" }
    val prompts = listOf(
        "Kumusta $firstName! Coffee or milktea tayo soon? ☕",
        "What's your ideal weekend date? ✨",
        "Anong paborito mong pagkain or hangout spot? 🍽️",
        "May free time ka ba mamaya for a quick video call? 📹",
        "Favorite song or movie mo lately? 🎬"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (palette.isDark) BurgundyDark.copy(alpha = 0.55f) else palette.burgundyContainer)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("chat_icebreakers_bar"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        prompts.forEach { prompt ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surfaceVariant,
                border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.65f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectPrompt(prompt) }
            ) {
                Text(
                    text = prompt,
                    color = accentHeader,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
fun QuickStickersBar(
    onStickerSelected: (String) -> Unit
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    val datingStickers = listOf(
        "Kumusta! 👋",
        "Tara kape? ☕",
        "Ingat lagi ❤️",
        "Ganda mo ✨",
        "Kain tayo! 🍲",
        "Good night 🌙",
        "You make me smile 😊",
        "👍",
        "❤️",
        "😂",
        "😍",
        "🔥",
        "🎉"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        datingStickers.forEach { sticker ->
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onStickerSelected(sticker) },
                shape = RoundedCornerShape(16.dp),
                color = palette.surfaceVariant,
                border = CardDefaults.outlinedCardBorder().copy(brush = Brush.horizontalGradient(listOf(palette.outline, OutlineGold)))
            ) {
                Text(
                    text = sticker,
                    color = accentHeader,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
fun ChatInputBar(
    inputText: String,
    isEmojiDrawerOpen: Boolean = false,
    isSending: Boolean = false,
    onToggleEmojiDrawer: () -> Unit = {},
    onAttachPhoto: () -> Unit = {},
    onTextChanged: (String) -> Unit,
    onSend: () -> Unit,
    inputFieldValue: TextFieldValue? = null,
    onFieldValueChanged: ((TextFieldValue) -> Unit)? = null
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    val activeFieldValue = inputFieldValue ?: TextFieldValue(
        text = inputText,
        selection = TextRange(inputText.length)
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = palette.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleEmojiDrawer,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("chat_emoji_picker_button")
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEmotions,
                    contentDescription = if (isEmojiDrawerOpen) "Hide emojis" else "Open emoji picker",
                    tint = if (isEmojiDrawerOpen) accentHeader else palette.gold
                )
            }

            IconButton(
                onClick = onAttachPhoto,
                enabled = !isSending,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("chat_attach_photo_button")
            ) {
                Icon(
                    imageVector = Icons.Default.AddPhotoAlternate,
                    contentDescription = "Send Photo",
                    tint = if (isSending) palette.textDim else palette.gold
                )
            }

            // Text Input Field (multi-line up to 4 lines for comfortable composition)
            OutlinedTextField(
                value = activeFieldValue,
                onValueChange = { updated ->
                    if (onFieldValueChanged != null) {
                        onFieldValueChanged(updated)
                    } else {
                        onTextChanged(SogoEmojiTextHelper.safeTruncate(updated.text, 2000))
                    }
                },
                placeholder = { Text("Type a private message...", color = palette.textDim, fontSize = 13.sp) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("chat_message_input"),
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    focusedBorderColor = GoldAccent,
                    unfocusedBorderColor = palette.outline,
                    focusedContainerColor = palette.surfaceVariant,
                    unfocusedContainerColor = palette.surfaceVariant
                ),
                singleLine = false,
                maxLines = 4
            )

            Spacer(modifier = Modifier.width(8.dp))

            // Send Button
            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = activeFieldValue.text.isNotBlank() && !isSending, onClick = onSend)
                    .testTag("chat_send_button"),
                color = if (activeFieldValue.text.isNotBlank() && !isSending) BurgundyPrimary else palette.surfaceVariant,
                shape = CircleShape
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send Message",
                        tint = if (activeFieldValue.text.isNotBlank() && !isSending) GoldLight else palette.textDim,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatEmojiPickerDrawer(
    onEmojiSelected: (String) -> Unit,
    onOpenAllEmojis: (() -> Unit)? = null
) {
    val palette = LocalSogoPalette.current
    var selectedCategory by remember { mutableIntStateOf(0) }
    var showFallbackAllDialog by remember { mutableStateOf(false) }
    val categories = SogoEmojiCatalog.categories
    val activeCategory = categories.getOrElse(selectedCategory) { categories.first() }

    if (showFallbackAllDialog) {
        AllEmojisPickerDialog(
            title = "Insert Emoji",
            selectedEmoji = null,
            dismissOnSelect = false,
            onDismiss = { showFallbackAllDialog = false },
            onEmojiSelected = onEmojiSelected
        )
    }

    Surface(
        color = palette.surface,
        border = BorderStroke(1.dp, palette.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_emoji_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.surfaceVariant,
                    border = BorderStroke(1.dp, GoldAccent),
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            if (onOpenAllEmojis != null) onOpenAllEmojis() else showFallbackAllDialog = true
                        }
                        .testTag("chat_emoji_drawer_all_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "🔍+", fontSize = 13.sp)
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "+ All",
                            color = palette.goldSoft,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                categories.forEachIndexed { index, category ->
                    val isCurrent = index == selectedCategory
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isCurrent) BurgundyPrimary else palette.surfaceVariant,
                        border = BorderStroke(1.dp, if (isCurrent) GoldAccent else palette.outline),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { selectedCategory = index }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = category.icon, fontSize = 14.sp)
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = category.title,
                                color = if (isCurrent) GoldLight else palette.textMuted,
                                fontSize = 11.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    activeCategory.emojis.forEach { emoji ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.surfaceVariant,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onEmojiSelected(emoji) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = emoji, fontSize = 22.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
