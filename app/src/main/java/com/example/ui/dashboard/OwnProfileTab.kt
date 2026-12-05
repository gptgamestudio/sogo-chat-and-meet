package com.example.ui.dashboard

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsBrightness
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.BuildConfig
import com.example.R
import com.example.call.CallRingtoneConfig
import com.example.call.CallRingtoneSettingsDialog
import com.example.data.dating.CallPermissionMode
import com.example.data.dating.ProfileCompletionCalculator
import com.example.data.model.GalleryPhoto
import com.example.data.model.NotificationPreferences
import com.example.data.model.UserProfile
import com.example.ui.chat.MessageAppearanceConfig
import com.example.ui.chat.MessageAppearanceDialog
import com.example.ui.common.AllEmojisPickerDialog
import com.example.ui.common.SogoEmojiTextHelper
import com.example.ui.localization.LocalSogoStrings
import com.example.ui.localization.SOGO_COMMON_COUNTRIES
import com.example.ui.localization.SOGO_SUPPORTED_LANGUAGES
import com.example.ui.profile.FullScreenGalleryViewerDialog
import com.example.ui.profile.GalleryDeleteConfirmDialog
import com.example.ui.profile.GalleryThumbnailCard
import com.example.ui.profile.GalleryZoomMath
import com.example.ui.profile.PhotoCropAspect
import com.example.ui.profile.ProfilePhotoSourceDialog
import com.example.ui.profile.rememberProfilePhotoPickerController
import com.example.update.AppUpdateCheckState
import com.example.update.AppUpdateParser
import com.example.ui.theme.AlertRed
import com.example.ui.theme.BurgundyDark
import com.example.ui.theme.BurgundyPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.MatteBlackBackground
import com.example.ui.theme.MatteBlackSurface
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.OutlineGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextWhite
import com.example.ui.theme.ThemeMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnProfileTab(
    uiState: DashboardUiState,
    rewardCredits: Int,
    onEditProfile: () -> Unit,
    onUpdateAvatarPhoto: () -> Unit,
    onUpdateCoverPhoto: (String) -> Unit,
    onAddGalleryPhoto: (String) -> Unit,
    onDeleteGalleryPhoto: (String) -> Unit,
    onSaveDatingPreferences: (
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
        hideLocation: Boolean
    ) -> Unit,
    onSelectMember: (UserProfile) -> Unit,
    onOpenBlockedUsers: () -> Unit,
    onOpenSafetyGuidelines: () -> Unit = {},
    onWatchRewardedAd: () -> Unit,
    onBoostProfile: () -> Unit = {},
    onOpenOwnerAdmin: () -> Unit,
    onDeleteAccount: () -> Unit,
    onSignOut: () -> Unit,
    onSavePreferencesWithRelationship: ((
        username: String?,
        hobbies: List<String>,
        lookingFor: String?,
        relationshipStatus: String?,
        preferredGender: String,
        preferredMinAge: Int,
        preferredMaxAge: Int,
        preferredCountry: String,
        hideFromDiscovery: Boolean,
        hideOnlineStatus: Boolean,
        hideAge: Boolean,
        hideLocation: Boolean
    ) -> Unit)? = null,
    onUpdateCallPermissions: (String, Boolean) -> Unit = { _, _ -> },
    onSaveNotificationPreferences: (NotificationPreferences) -> Unit = {},
    appUpdateState: AppUpdateCheckState = AppUpdateCheckState.Idle,
    onCheckForUpdate: () -> Unit = {},
    onDownloadAppUpdate: (String) -> Unit = {},
    themeMode: ThemeMode = ThemeMode.DARK,
    uiLanguageCode: String = "en",
    messageAppearance: MessageAppearanceConfig = MessageAppearanceConfig(),
    callRingtoneConfig: CallRingtoneConfig = CallRingtoneConfig(),
    onChangeThemeMode: (ThemeMode) -> Unit = {},
    onChangeUiLanguage: (String) -> Unit = {},
    onSaveMessageAppearance: (MessageAppearanceConfig) -> Unit = {},
    onResetMessageAppearance: () -> Unit = {},
    onSaveCallRingtoneConfig: (CallRingtoneConfig) -> Unit = {},
    onResetCallRingtoneConfig: () -> Unit = {},
    onUpdateLanguageAndPrivacySettings: (
        languages: List<String>,
        preferredLanguage: String,
        activityStatus: String?,
        profilePrivacy: String,
        storyPrivacy: String,
        messageRequestMode: String
    ) -> Unit = { _, _, _, _, _, _ -> },
    onUpdateActivityStatus: (String?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalSogoPalette.current
    val strings = LocalSogoStrings.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    val profile = uiState.currentUserProfile
    val coverPicker = rememberProfilePhotoPickerController(
        cropAspect = PhotoCropAspect.COVER_BANNER
    ) { dataUri ->
        onUpdateCoverPhoto(dataUri)
    }
    val galleryPicker = rememberProfilePhotoPickerController { dataUri ->
        onAddGalleryPhoto(dataUri)
    }
    var showMessageAppearanceDialog by remember { mutableStateOf(false) }
    var showCallRingtoneDialog by remember { mutableStateOf(false) }
    var galleryViewerIndex by remember { mutableStateOf<Int?>(null) }
    var pendingThumbnailDelete by remember { mutableStateOf<GalleryPhoto?>(null) }

    val openViewerIndex = galleryViewerIndex
    if (openViewerIndex != null && uiState.myGalleryPhotos.isNotEmpty()) {
        FullScreenGalleryViewerDialog(
            photos = uiState.myGalleryPhotos,
            initialIndex = openViewerIndex,
            canDelete = true,
            viewerUserId = profile?.userId,
            onDismiss = { galleryViewerIndex = null },
            onDeletePhoto = { target ->
                if (GalleryZoomMath.isPhotoOwnedByViewer(target, profile?.userId)) {
                    onDeleteGalleryPhoto(target.photoId)
                }
            }
        )
    }

    val thumbnailDeleteTarget = pendingThumbnailDelete
    if (thumbnailDeleteTarget != null &&
        GalleryZoomMath.isPhotoOwnedByViewer(thumbnailDeleteTarget, profile?.userId)
    ) {
        GalleryDeleteConfirmDialog(
            onConfirm = {
                pendingThumbnailDelete = null
                onDeleteGalleryPhoto(thumbnailDeleteTarget.photoId)
            },
            onDismiss = { pendingThumbnailDelete = null }
        )
    }

    if (showCallRingtoneDialog) {
        CallRingtoneSettingsDialog(
            currentConfig = callRingtoneConfig,
            onDismiss = { showCallRingtoneDialog = false },
            onResetDefault = onResetCallRingtoneConfig,
            onSave = { updated ->
                onSaveCallRingtoneConfig(updated)
                showCallRingtoneDialog = false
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

    if (coverPicker.showSourceChooser) {
        ProfilePhotoSourceDialog(
            onDismiss = { coverPicker.dismissChooser() },
            onChooseGallery = { coverPicker.launchGalleryPicker() },
            onTakePhoto = { coverPicker.launchCameraCapture() },
            title = "Update Cover Photo"
        )
    }
    if (galleryPicker.showSourceChooser) {
        ProfilePhotoSourceDialog(
            onDismiss = { galleryPicker.dismissChooser() },
            onChooseGallery = { galleryPicker.launchGalleryPicker() },
            onTakePhoto = { galleryPicker.launchCameraCapture() },
            title = "Add Gallery Photo"
        )
    }

    var usernameInput by remember(profile?.username) { mutableStateOf(profile?.username ?: "") }
    var lookingForInput by remember(profile?.lookingFor) {
        val initialLookingFor = profile?.lookingFor ?: "Serious Dating & Friendship"
        mutableStateOf(TextFieldValue(initialLookingFor, TextRange(initialLookingFor.length)))
    }
    var relationshipStatusInput by remember(profile?.relationshipStatus) { mutableStateOf(profile?.relationshipStatus ?: "Single") }
    var preferredGender by remember(profile?.preferredGender) { mutableStateOf(profile?.preferredGender ?: "ALL") }
    var preferredCountry by remember(profile?.preferredCountry) { mutableStateOf(profile?.preferredCountry ?: "ALL") }
    var preferredMinAgeText by remember(profile?.preferredMinAge) { mutableStateOf((profile?.preferredMinAge ?: 18).toString()) }
    var preferredMaxAgeText by remember(profile?.preferredMaxAge) { mutableStateOf((profile?.preferredMaxAge ?: 80).toString()) }
    var hideFromDiscovery by remember(profile?.hideFromDiscovery) { mutableStateOf(profile?.hideFromDiscovery ?: false) }
    var hideOnlineStatus by remember(profile?.hideOnlineStatus) { mutableStateOf(profile?.hideOnlineStatus ?: false) }
    var hideAge by remember(profile?.hideAge) { mutableStateOf(profile?.hideAge ?: false) }
    var hideLocation by remember(profile?.hideLocation) { mutableStateOf(profile?.hideLocation ?: false) }
    var callPermissionMode by remember(profile?.callPermission) { mutableStateOf(CallPermissionMode.fromWire(profile?.callPermission)) }
    var directCallsEnabled by remember(profile?.directCallsEnabled) { mutableStateOf(profile?.directCallsEnabled ?: true) }
    var notifPrefs by remember(uiState.notificationPreferences) { mutableStateOf(uiState.notificationPreferences) }
    var activityStatusInput by remember(profile?.activityStatus) {
        val initialStatus = profile?.activityStatus.orEmpty()
        mutableStateOf(TextFieldValue(initialStatus, TextRange(initialStatus.length)))
    }
    var activeEmojiFieldTarget by remember { mutableStateOf<String?>(null) }

    activeEmojiFieldTarget?.let { target ->
        AllEmojisPickerDialog(
            title = if (target == "STATUS") "Add Emoji to Activity Status" else "Add Emoji to Looking For",
            selectedEmoji = null,
            dismissOnSelect = false,
            onDismiss = { activeEmojiFieldTarget = null },
            onEmojiSelected = { emoji ->
                if (target == "STATUS") {
                    activityStatusInput = SogoEmojiTextHelper.insertAtCursor(activityStatusInput, emoji, 80)
                } else {
                    lookingForInput = SogoEmojiTextHelper.insertAtCursor(lookingForInput, emoji, 60)
                }
            }
        )
    }
    var spokenLanguages by remember(profile?.languages) {
        mutableStateOf(profile?.languages?.takeIf { it.isNotEmpty() } ?: listOf("English"))
    }
    var preferredTranslationLanguage by remember(profile?.preferredLanguage, uiLanguageCode) {
        mutableStateOf(profile?.preferredLanguage?.ifBlank { uiLanguageCode } ?: uiLanguageCode)
    }
    var profilePrivacy by remember(profile?.profilePrivacy) { mutableStateOf(profile?.profilePrivacy?.ifBlank { "PUBLIC" } ?: "PUBLIC") }
    var storyPrivacy by remember(profile?.storyPrivacy) { mutableStateOf(profile?.storyPrivacy?.ifBlank { "FRIENDS" } ?: "FRIENDS") }
    var messageRequestMode by remember(profile?.messageRequestMode) {
        mutableStateOf(profile?.messageRequestMode?.ifBlank { "EVERYONE" } ?: "EVERYONE")
    }

    val completionSummary = remember(profile, uiState.myGalleryPhotos.size) {
        ProfileCompletionCalculator.calculate(profile, uiState.myGalleryPhotos.size)
    }

    val membersById = remember(uiState.knownUsersById, uiState.members) {
        uiState.knownUsersById + uiState.members.associateBy { it.userId }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("own_profile_tab"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Cover & Avatar Card
        item(key = "own_cover_avatar") {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, OutlineGold),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(145.dp)
                    ) {
                        if (!profile?.coverPhotoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(profile?.coverPhotoUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "Cover photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(listOf(BurgundyPrimary, BurgundyDark, palette.card))
                                    )
                            )
                        }
                        OutlinedButton(
                            onClick = { coverPicker.openChooser() },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .heightIn(min = 40.dp),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, GoldAccent),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = MatteBlackSurface.copy(alpha = 0.8f))
                        ) {
                            Icon(imageVector = Icons.Default.CameraAlt, contentDescription = "Edit Cover", tint = GoldLight, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Edit Cover", color = GoldLight, fontSize = 11.sp)
                        }
                    }

                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(66.dp)
                                    .clip(CircleShape)
                                    .background(BurgundyPrimary)
                                    .border(2.dp, GoldLight, CircleShape)
                                    .clickable { onUpdateAvatarPhoto() },
                                contentAlignment = Alignment.Center
                            ) {
                                if (!profile?.photoUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = profile?.photoUrl,
                                        contentDescription = "Your photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Text(
                                        text = (profile?.displayName ?: "S").take(1).uppercase(),
                                        color = GoldLight,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = profile?.displayName ?: "Member",
                                        color = palette.textPrimary,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Text(
                                    text = "${profile?.age ?: 18} • ${profile?.gender ?: ""} • ${profile?.city ?: ""}, ${profile?.country ?: ""}",
                                    color = palette.textMuted,
                                    fontSize = 12.sp
                                )
                                if (!profile?.activityStatus.isNullOrBlank()) {
                                    Text(
                                        text = profile?.activityStatus.orEmpty(),
                                        color = accentHeader,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onEditProfile,
                                border = BorderStroke(1.dp, GoldAccent),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Edit, contentDescription = null, tint = accentHeader, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit", color = accentHeader, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        // 1b. Profile Completion & Honest Account Trust Status
        item(key = "own_profile_completion_and_trust") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, OutlineGold),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("own_account_trust_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "PROFILE COMPLETION",
                            color = accentHeader,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${completionSummary.percent}%",
                            color = if (completionSummary.isComplete) OnlineGreen else accentHeader,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { completionSummary.percent / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (completionSummary.isComplete) OnlineGreen else GoldAccent,
                        trackColor = palette.surfaceVariant
                    )
                    if (completionSummary.missingItems.isNotEmpty()) {
                        Text(
                            text = "Complete next: ${completionSummary.missingItems.take(3).joinToString(", ")}",
                            color = palette.textMuted,
                            fontSize = 11.sp
                        )
                    } else {
                        Text(
                            text = "Your profile looks great and is ready for global discovery.",
                            color = OnlineGreen,
                            fontSize = 11.sp
                        )
                    }
                    HorizontalDivider(color = palette.outline.copy(alpha = 0.5f))
                    Text(
                        text = "GOOGLE ACCOUNT TRUST STATUS",
                        color = accentHeader,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Google Sign-In active for account security. Photo or government ID checks are not implemented.",
                        color = palette.textMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // 1c. Activity Status & Theme Appearance Card
        item(key = "own_appearance_theme_and_status") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("own_theme_settings_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.themeTitle.uppercase(),
                        color = accentHeader,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple(ThemeMode.SYSTEM, "System", Icons.Default.SettingsBrightness),
                            Triple(ThemeMode.DARK, "Dark", Icons.Default.DarkMode),
                            Triple(ThemeMode.LIGHT, "Light", Icons.Default.LightMode)
                        ).forEach { (mode, label, icon) ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { onChangeThemeMode(mode) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BurgundyPrimary,
                                    selectedLabelColor = GoldLight,
                                    selectedLeadingIconColor = GoldLight
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_mode_chip_${mode.name.lowercase()}")
                            )
                        }
                    }

                    HorizontalDivider(color = palette.outline.copy(alpha = 0.4f))

                    OutlinedButton(
                        onClick = { showMessageAppearanceDialog = true },
                        border = BorderStroke(1.dp, OutlineGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("profile_message_appearance_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = null,
                            tint = accentHeader,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Chat Font Size & Color (${messageAppearance.fontSize.label})",
                            color = accentHeader,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    HorizontalDivider(color = palette.outline.copy(alpha = 0.4f))

                    Text(
                        text = "ACTIVITY STATUS",
                        color = accentHeader,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "☕ Grabbing coffee",
                            "✈️ Traveling abroad",
                            "💬 Open to chat",
                            "🎶 Listening to music",
                            "🌍 Exploring culture"
                        ).forEach { preset ->
                            FilterChip(
                                selected = activityStatusInput.text == preset,
                                onClick = {
                                    activityStatusInput = TextFieldValue(preset, TextRange(preset.length))
                                    onUpdateActivityStatus(preset)
                                },
                                label = { Text(preset, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BurgundyPrimary,
                                    selectedLabelColor = GoldLight
                                )
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = activityStatusInput,
                            onValueChange = { activityStatusInput = SogoEmojiTextHelper.clampTextFieldValue(it, 80) },
                            placeholder = { Text("Share what you're up to right now...", color = palette.textMuted, fontSize = 12.sp) },
                            singleLine = true,
                            trailingIcon = {
                                IconButton(
                                    onClick = { activeEmojiFieldTarget = "STATUS" },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("own_status_emoji_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.EmojiEmotions,
                                        contentDescription = "Add emoji to status",
                                        tint = accentHeader
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("own_activity_status_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = palette.textPrimary,
                                unfocusedTextColor = palette.textPrimary,
                                focusedBorderColor = GoldAccent,
                                unfocusedBorderColor = palette.outline
                            )
                        )
                        Button(
                            onClick = { onUpdateActivityStatus(activityStatusInput.text.trim().ifBlank { null }) },
                            colors = ButtonDefaults.buttonColors(containerColor = BurgundyPrimary),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("save_activity_status_button")
                        ) {
                            Text("Set", color = GoldLight, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 2. Photo Gallery Card (PickVisualMedia + Full-Screen Interactive Viewer)
        item(key = "own_gallery_card") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("own_gallery_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "MY GALLERY (${uiState.myGalleryPhotos.size})",
                                color = accentHeader,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.testTag("own_gallery_title")
                            )
                            if (uiState.myGalleryPhotos.isNotEmpty()) {
                                Text(
                                    text = "Tap any photo to zoom & swipe all photos",
                                    color = palette.textMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { galleryPicker.openChooser() },
                            enabled = !galleryPicker.isProcessing,
                            border = BorderStroke(1.dp, GoldAccent),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("own_gallery_add_photo_button")
                        ) {
                            Icon(imageVector = Icons.Default.AddPhotoAlternate, contentDescription = null, tint = accentHeader, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Photo", color = accentHeader, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (galleryPicker.isProcessing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("own_gallery_upload_progress")
                        ) {
                            CircularProgressIndicator(
                                color = GoldAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Preparing your photo…",
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )
                        }
                    }

                    galleryPicker.errorMessage?.let { pickerError ->
                        Text(
                            text = pickerError,
                            color = AlertRed,
                            fontSize = 11.sp
                        )
                    }

                    if (uiState.myGalleryPhotos.isEmpty()) {
                        Text("Upload photos to showcase your lifestyle on your profile.", color = palette.textMuted, fontSize = 12.sp)
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("own_gallery_row")
                        ) {
                            itemsIndexed(
                                items = uiState.myGalleryPhotos,
                                key = { idx, item -> item.photoId.ifBlank { "${item.id}_$idx" } }
                            ) { index, photo ->
                                GalleryThumbnailCard(
                                    photo = photo,
                                    index = index,
                                    canDelete = GalleryZoomMath.isPhotoOwnedByViewer(photo, profile?.userId),
                                    onOpenViewer = { tappedIndex -> galleryViewerIndex = tappedIndex },
                                    onRequestDelete = { target -> pendingThumbnailDelete = target }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Visitors, Followers & Likes Received Summary
        item(key = "own_social_insights") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("VISITORS & PROFILE INSIGHTS", color = accentHeader, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        text = "Followers: ${uiState.followerIds.size} • Following: ${uiState.followingIds.size} • Likes: ${uiState.profileLikesReceived.size} • Favorites: ${uiState.favoriteIds.size}",
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                    if (uiState.profileVisitors.isNotEmpty()) {
                        Text("Recent Profile Visitors:", color = accentHeader, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(items = uiState.profileVisitors.take(10), key = { it.visitId }) { visit ->
                                val visitorProfile = membersById[visit.visitorId]
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = palette.surfaceVariant,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable(enabled = visitorProfile != null) {
                                            visitorProfile?.let(onSelectMember)
                                        }
                                ) {
                                    Text(
                                        text = visit.visitorName.ifBlank { "Member" },
                                        color = palette.textPrimary,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3b. Global Language, Translation & Extended Privacy Controls
        item(key = "own_language_and_global_privacy") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("own_language_settings_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(imageVector = Icons.Default.Translate, contentDescription = null, tint = accentHeader, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "GLOBAL LANGUAGE & PRIVACY CONTROLS",
                            color = accentHeader,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Text("App Interface Language:", color = palette.textMuted, fontSize = 11.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SOGO_SUPPORTED_LANGUAGES.forEach { lang ->
                            FilterChip(
                                selected = uiLanguageCode.equals(lang.code, ignoreCase = true),
                                onClick = {
                                    onChangeUiLanguage(lang.code)
                                    preferredTranslationLanguage = lang.code
                                },
                                label = { Text("${lang.nativeName} (${lang.displayName})", fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurgundyPrimary, selectedLabelColor = GoldLight),
                                modifier = Modifier.testTag("ui_language_chip_${lang.code}")
                            )
                        }
                    }

                    Text("Languages I Speak:", color = palette.textMuted, fontSize = 11.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SOGO_SUPPORTED_LANGUAGES.forEach { lang ->
                            val selected = spokenLanguages.any { it.equals(lang.displayName, ignoreCase = true) }
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    spokenLanguages = if (selected) {
                                        spokenLanguages.filterNot { it.equals(lang.displayName, ignoreCase = true) }
                                            .ifEmpty { listOf(lang.displayName) }
                                    } else {
                                        (spokenLanguages + lang.displayName).distinct()
                                    }
                                },
                                label = { Text(lang.displayName, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurgundyPrimary, selectedLabelColor = GoldLight)
                            )
                        }
                    }

                    Text("Profile Visibility:", color = palette.textMuted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("PUBLIC" to "Public", "FRIENDS_ONLY" to "Friends Only").forEach { (value, label) ->
                            FilterChip(
                                selected = profilePrivacy == value,
                                onClick = { profilePrivacy = value },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurgundyPrimary, selectedLabelColor = GoldLight)
                            )
                        }
                    }

                    Text("Default Story Audience:", color = palette.textMuted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("PUBLIC" to "Public", "FRIENDS" to "Friends", "ONLY_ME" to "Only Me").forEach { (value, label) ->
                            FilterChip(
                                selected = storyPrivacy == value,
                                onClick = { storyPrivacy = value },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurgundyPrimary, selectedLabelColor = GoldLight)
                            )
                        }
                    }

                    Text("Message Request Controls:", color = palette.textMuted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "EVERYONE" to "Filter Strangers",
                            "FRIENDS_AND_MATCHES_DIRECT" to "Friends & Matches Direct"
                        ).forEach { (value, label) ->
                            FilterChip(
                                selected = messageRequestMode == value,
                                onClick = { messageRequestMode = value },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurgundyPrimary, selectedLabelColor = GoldLight)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            onUpdateLanguageAndPrivacySettings(
                                spokenLanguages,
                                preferredTranslationLanguage,
                                activityStatusInput.text.trim().ifBlank { null },
                                profilePrivacy,
                                storyPrivacy,
                                messageRequestMode
                            )
                        },
                        enabled = !uiState.isSavingProfile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("save_global_privacy_settings_button"),
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BurgundyPrimary)
                    ) {
                        Text("Save Language & Privacy Controls", color = GoldLight, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 4. Dating Preferences & Privacy Controls
        item(key = "own_preferences_privacy") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("DATING PREFERENCES & PRIVACY", color = accentHeader, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = { if (it.length <= 32) usernameInput = it },
                        label = { Text("Username", color = palette.textMuted, fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary, focusedBorderColor = GoldAccent, unfocusedBorderColor = palette.outline)
                    )
                    OutlinedTextField(
                        value = lookingForInput,
                        onValueChange = { lookingForInput = SogoEmojiTextHelper.clampTextFieldValue(it, 60) },
                        label = { Text("Looking For", color = palette.textMuted, fontSize = 11.sp) },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(
                                onClick = { activeEmojiFieldTarget = "LOOKING_FOR" },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("own_looking_for_emoji_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EmojiEmotions,
                                    contentDescription = "Add emoji to Looking For",
                                    tint = accentHeader
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("own_looking_for_input"),
                        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary, focusedBorderColor = GoldAccent, unfocusedBorderColor = palette.outline)
                    )

                    Text("Relationship Status:", color = palette.textMuted, fontSize = 11.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "Single",
                            "Open to Dating",
                            "It's Complicated",
                            "Divorced",
                            "Widowed",
                            "Prefer not to say"
                        ).forEach { status ->
                            FilterChip(
                                selected = relationshipStatusInput == status,
                                onClick = { relationshipStatusInput = status },
                                label = { Text(status, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurgundyPrimary, selectedLabelColor = GoldLight)
                            )
                        }
                    }

                    Text("Preferred Match Gender:", color = palette.textMuted, fontSize = 11.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ALL", "Female", "Male", "Non-Binary").forEach { g ->
                            FilterChip(
                                selected = preferredGender == g,
                                onClick = { preferredGender = g },
                                label = { Text(g, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurgundyPrimary, selectedLabelColor = GoldLight)
                            )
                        }
                    }

                    Text("Preferred Country:", color = palette.textMuted, fontSize = 11.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (listOf("ALL") + SOGO_COMMON_COUNTRIES + listOf("Overseas")).distinct().forEach { c ->
                            FilterChip(
                                selected = preferredCountry == c,
                                onClick = { preferredCountry = c },
                                label = { Text(c, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurgundyPrimary, selectedLabelColor = GoldLight)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = preferredMinAgeText,
                            onValueChange = { preferredMinAgeText = it.filter(Char::isDigit).take(3) },
                            label = { Text("Min Age (18+)", color = palette.textMuted, fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary, focusedBorderColor = GoldAccent, unfocusedBorderColor = palette.outline)
                        )
                        OutlinedTextField(
                            value = preferredMaxAgeText,
                            onValueChange = { preferredMaxAgeText = it.filter(Char::isDigit).take(3) },
                            label = { Text("Max Age", color = palette.textMuted, fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary, focusedBorderColor = GoldAccent, unfocusedBorderColor = palette.outline)
                        )
                    }

                    HorizontalDivider(color = palette.outline.copy(alpha = 0.4f))
                    PrivacyToggleRow("Hide me from member discovery", hideFromDiscovery) { hideFromDiscovery = it }
                    PrivacyToggleRow("Hide my online status dot", hideOnlineStatus) { hideOnlineStatus = it }
                    PrivacyToggleRow("Hide my age on cards", hideAge) { hideAge = it }
                    PrivacyToggleRow("Hide my city & country", hideLocation) { hideLocation = it }

                    Button(
                        onClick = {
                            val minA = (preferredMinAgeText.toIntOrNull() ?: 18).coerceIn(18, 100)
                            val maxA = (preferredMaxAgeText.toIntOrNull() ?: 80).coerceIn(minA, 120)
                            val cleanRelStatus = relationshipStatusInput.trim().takeIf { it.isNotBlank() }?.let {
                                SogoEmojiTextHelper.safeTruncate(it, 40)
                            }
                            val cleanLookingFor = lookingForInput.text.trim().takeIf { it.isNotBlank() }?.let {
                                SogoEmojiTextHelper.safeTruncate(it, 60)
                            }
                            val prefWithRel = onSavePreferencesWithRelationship
                            if (prefWithRel != null) {
                                prefWithRel(
                                    usernameInput.trim().takeIf { it.isNotBlank() },
                                    profile?.hobbies ?: emptyList(),
                                    cleanLookingFor,
                                    cleanRelStatus,
                                    preferredGender,
                                    minA,
                                    maxA,
                                    preferredCountry,
                                    hideFromDiscovery,
                                    hideOnlineStatus,
                                    hideAge,
                                    hideLocation
                                )
                            } else {
                                onSaveDatingPreferences(
                                    usernameInput.trim().takeIf { it.isNotBlank() },
                                    profile?.hobbies ?: emptyList(),
                                    cleanLookingFor,
                                    preferredGender,
                                    minA,
                                    maxA,
                                    preferredCountry,
                                    hideFromDiscovery,
                                    hideOnlineStatus,
                                    hideAge,
                                    hideLocation
                                )
                            }
                        },
                        enabled = !uiState.isSavingProfile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("save_preferences_privacy_button"),
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BurgundyPrimary)
                    ) {
                        Text("Save Preferences & Privacy", color = GoldLight, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 4b. Call Privacy & Notification Preferences
        item(key = "own_call_and_notification_settings") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("own_call_notification_settings_card")
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("CALL PRIVACY & NOTIFICATIONS", color = accentHeader, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    PrivacyToggleRow("Allow direct audio & video calls", directCallsEnabled) {
                        directCallsEnabled = it
                    }
                    Text("Who can call me:", color = palette.textMuted, fontSize = 11.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CallPermissionMode.entries.forEach { mode ->
                            FilterChip(
                                selected = callPermissionMode == mode,
                                onClick = { callPermissionMode = mode },
                                label = { Text(mode.label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BurgundyPrimary, selectedLabelColor = GoldLight)
                            )
                        }
                    }
                    Button(
                        onClick = { onUpdateCallPermissions(callPermissionMode.wireValue, directCallsEnabled) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("save_call_permissions_button"),
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BurgundyPrimary)
                    ) {
                        Text("Save Call Privacy", color = GoldLight, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = { showCallRingtoneDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("open_call_ringtone_settings_button"),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, OutlineGold)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = accentHeader,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val activeRingtoneSummary = if (!callRingtoneConfig.ringtoneEnabled) {
                            "Ringtone Off"
                        } else if (callRingtoneConfig.useSeparateCallTypeRingtones) {
                            "Voice & Video Custom Tones"
                        } else {
                            callRingtoneConfig.defaultPreset.label
                        }
                        Text(
                            text = "Call Ringtones & Sound ($activeRingtoneSummary)",
                            color = accentHeader,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    HorizontalDivider(color = palette.outline.copy(alpha = 0.4f))
                    Text("IN-APP NOTIFICATION ALERTS", color = accentHeader, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    PrivacyToggleRow("New private chat messages & waves", notifPrefs.chatMessagesEnabled) {
                        notifPrefs = notifPrefs.copy(chatMessagesEnabled = it)
                    }
                    PrivacyToggleRow("Dating likes & profile likes", notifPrefs.likesEnabled) {
                        notifPrefs = notifPrefs.copy(likesEnabled = it)
                    }
                    PrivacyToggleRow("Mutual match alerts", notifPrefs.matchesEnabled) {
                        notifPrefs = notifPrefs.copy(matchesEnabled = it)
                    }
                    PrivacyToggleRow("Incoming call alerts", notifPrefs.callsEnabled) {
                        notifPrefs = notifPrefs.copy(callsEnabled = it)
                    }
                    PrivacyToggleRow("Friend requests & acceptances", notifPrefs.friendRequestsEnabled) {
                        notifPrefs = notifPrefs.copy(friendRequestsEnabled = it)
                    }
                    PrivacyToggleRow("Activity reactions & comments", notifPrefs.activityAlertsEnabled) {
                        notifPrefs = notifPrefs.copy(activityAlertsEnabled = it)
                    }
                    PrivacyToggleRow("New followers", notifPrefs.followersEnabled) {
                        notifPrefs = notifPrefs.copy(followersEnabled = it)
                    }
                    PrivacyToggleRow("Community groups & story replies", notifPrefs.communityActivityEnabled) {
                        notifPrefs = notifPrefs.copy(communityActivityEnabled = it)
                    }
                    OutlinedButton(
                        onClick = { onSaveNotificationPreferences(notifPrefs) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("save_notification_preferences_button"),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, OutlineGold)
                    ) {
                        Text("Save Notification Settings", color = accentHeader, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 5. Account, Safety & Admin Shortcuts
        item(key = "own_account_actions") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = palette.card),
                border = BorderStroke(1.dp, palette.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uiState.isOwnerCandidate) {
                        Button(
                            onClick = onOpenOwnerAdmin,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BurgundyDark)
                        ) {
                            Icon(imageVector = Icons.Default.AdminPanelSettings, contentDescription = null, tint = GoldLight)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Owner Admin Dashboard", color = GoldLight, fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenSafetyGuidelines,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("profile_safety_guidelines_button"),
                        border = BorderStroke(1.dp, OutlineGold)
                    ) {
                        Icon(imageVector = Icons.Default.Security, contentDescription = null, tint = accentHeader)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Community Safety Guidelines", color = accentHeader, fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = onOpenBlockedUsers,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, palette.outline)
                    ) {
                        Icon(imageVector = Icons.Default.Block, contentDescription = null, tint = palette.textMuted)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Blocked Users (${uiState.myBlockedUserIds.size})", color = palette.textPrimary)
                    }

                    Button(
                        onClick = onBoostProfile,
                        enabled = !uiState.isBoostingProfile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("profile_boost_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = BurgundyPrimary)
                    ) {
                        Icon(imageVector = Icons.Default.RocketLaunch, contentDescription = null, tint = GoldLight)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (rewardCredits > 0) {
                                "Boost My Profile (1 ⭐ • $rewardCredits Available)"
                            } else {
                                "Boost My Profile (Watch Ad for 1 ⭐)"
                            },
                            color = GoldLight,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = onWatchRewardedAd,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("profile_watch_rewarded_ad_button"),
                        border = BorderStroke(1.dp, OutlineGold)
                    ) {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null, tint = accentHeader)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Watch Ad (+1 ⭐) • Credits: $rewardCredits", color = accentHeader)
                    }

                    val isCheckingUpdate = appUpdateState is AppUpdateCheckState.Checking
                    val updateStatusText = when (appUpdateState) {
                        is AppUpdateCheckState.Checking -> stringResource(R.string.app_update_checking)
                        is AppUpdateCheckState.UpdateAvailable -> {
                            val sz = AppUpdateParser.formatApkSize(appUpdateState.info.apkSizeBytes)
                            if (sz.isNotBlank()) {
                                "Update v${appUpdateState.info.versionName} ($sz) ready"
                            } else {
                                "Update v${appUpdateState.info.versionName} ready"
                            }
                        }
                        is AppUpdateCheckState.UpToDate ->
                            "${stringResource(R.string.app_update_up_to_date)} (v${appUpdateState.currentVersionName})"
                        is AppUpdateCheckState.Error -> appUpdateState.message
                        AppUpdateCheckState.Idle ->
                            "Installed: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})"
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = palette.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, palette.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = updateStatusText,
                                color = if (appUpdateState is AppUpdateCheckState.UpdateAvailable) accentHeader else palette.textMuted,
                                fontSize = 11.sp
                            )
                            if (appUpdateState is AppUpdateCheckState.UpdateAvailable) {
                                Button(
                                    onClick = { onDownloadAppUpdate(appUpdateState.info.apkUrl) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("profile_download_update_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = GoldAccent,
                                        contentColor = MatteBlackBackground
                                    )
                                ) {
                                    Icon(imageVector = Icons.Default.SystemUpdate, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${stringResource(R.string.app_update_download_cta)} (v${appUpdateState.info.versionName})",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onCheckForUpdate,
                                    enabled = !isCheckingUpdate,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("profile_check_update_button"),
                                    border = BorderStroke(1.dp, OutlineGold)
                                ) {
                                    Icon(imageVector = Icons.Default.SystemUpdate, contentDescription = null, tint = accentHeader)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isCheckingUpdate) {
                                            stringResource(R.string.app_update_checking)
                                        } else {
                                            stringResource(R.string.app_update_check_cta)
                                        },
                                        color = accentHeader
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = onSignOut) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sign Out", color = palette.textPrimary)
                        }
                        TextButton(onClick = onDeleteAccount) {
                            Icon(imageVector = Icons.Default.DeleteForever, contentDescription = null, tint = AlertRed, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Delete Account", color = AlertRed)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalSogoPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = palette.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = GoldLight, checkedTrackColor = BurgundyPrimary)
        )
    }
}
