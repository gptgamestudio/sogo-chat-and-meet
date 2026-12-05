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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.size.Size
import com.example.data.model.StoryRecord
import com.example.data.model.UserProfile
import com.example.ui.common.AllEmojisPickerDialog
import com.example.ui.common.MemberPresenceFormatter
import com.example.ui.common.SogoEmojiTextHelper
import com.example.ui.localization.LocalSogoStrings
import com.example.ui.profile.ProfilePhotoSourceDialog
import com.example.ui.profile.rememberProfilePhotoPickerController
import com.example.ui.theme.AlertRed
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.OnlineGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class StoryMemberGroup(
    val authorId: String,
    val authorName: String,
    val authorPhotoUrl: String?,
    val stories: List<StoryRecord>,
    val hasUnviewed: Boolean,
    val initialStoryIndex: Int
)

fun resolveInitialStoryIndex(orderedStories: List<StoryRecord>, currentUid: String?): Int {
    if (orderedStories.isEmpty()) return 0
    if (currentUid.isNullOrBlank()) return 0
    val firstUnviewed = orderedStories.indexOfFirst { story ->
        story.authorId != currentUid && !story.viewerIds.contains(currentUid)
    }
    return if (firstUnviewed >= 0) firstUnviewed else 0
}

fun groupStoriesByMember(
    stories: List<StoryRecord>,
    currentUid: String?,
    nowMs: Long = System.currentTimeMillis()
): List<StoryMemberGroup> {
    val activeStories = stories.filter { story ->
        val exp = story.expiresAt?.toDate()?.time
        exp == null || exp > nowMs
    }
    if (activeStories.isEmpty()) return emptyList()

    return activeStories
        .groupBy { it.authorId.ifBlank { it.storyId } }
        .entries
        .map { (authorKey, rawMemberStories) ->
            val chronological = rawMemberStories
                .distinctBy { it.storyId.ifBlank { it.id } }
                .sortedWith(
                    compareBy<StoryRecord> { it.createdAt?.toDate()?.time ?: 0L }
                        .thenBy { it.storyId }
                )
            val representative = chronological.lastOrNull()
            val isOwn = currentUid != null && authorKey == currentUid
            val hasUnviewed = !isOwn && chronological.any { currentUid == null || !it.viewerIds.contains(currentUid) }
            StoryMemberGroup(
                authorId = authorKey,
                authorName = representative?.authorName?.ifBlank { "SOGO Member" } ?: "SOGO Member",
                authorPhotoUrl = chronological.lastOrNull { !it.authorPhotoUrl.isNullOrBlank() }?.authorPhotoUrl,
                stories = chronological,
                hasUnviewed = hasUnviewed,
                initialStoryIndex = resolveInitialStoryIndex(chronological, currentUid)
            )
        }
        .sortedWith(
            compareByDescending<StoryMemberGroup> { currentUid != null && it.authorId == currentUid }
                .thenByDescending { it.hasUnviewed }
                .thenByDescending { it.stories.lastOrNull()?.createdAt?.toDate()?.time ?: 0L }
        )
}

@Composable
fun StoriesSection(
    currentUserProfile: UserProfile?,
    stories: List<StoryRecord>,
    onAddStoryClick: () -> Unit,
    onOpenStory: (StoryRecord) -> Unit,
    modifier: Modifier = Modifier,
    onOpenMemberStories: ((StoryMemberGroup) -> Unit)? = null
) {
    val palette = LocalSogoPalette.current
    val strings = LocalSogoStrings.current
    val myUid = currentUserProfile?.userId
    val memberGroups = remember(stories, myUid) {
        groupStoriesByMember(stories, myUid)
    }
    val totalActiveStories = remember(memberGroups) {
        memberGroups.sumOf { it.stories.size }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("stories_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.storiesTitle.uppercase(),
                color = palette.gold,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp
            )
            Text(
                text = if (totalActiveStories == 0) {
                    "24h moments"
                } else {
                    "${memberGroups.size} members • $totalActiveStories active"
                },
                color = palette.textMuted,
                fontSize = 11.sp
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
            modifier = Modifier.testTag("stories_row")
        ) {
            item(key = "add_story_item") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(72.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onAddStoryClick() }
                        .padding(vertical = 4.dp)
                        .testTag("add_story_button")
                ) {
                    Box(modifier = Modifier.size(60.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(palette.burgundyContainer)
                                .border(1.5.dp, palette.gold.copy(alpha = 0.65f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            val myPhoto = currentUserProfile?.photoUrl
                            if (!myPhoto.isNullOrBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(myPhoto)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = strings.addStory,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = (currentUserProfile?.displayName ?: "S").take(1).uppercase(),
                                    color = palette.goldSoft,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(palette.gold)
                                .border(2.dp, palette.background, CircleShape)
                                .align(Alignment.BottomEnd),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = strings.addStory,
                                tint = Color.Black,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = strings.addStory,
                        color = palette.textPrimary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }

            items(items = memberGroups, key = { it.authorId }) { group ->
                val leadStory = group.stories.getOrElse(group.initialStoryIndex) { group.stories.first() }
                val latestStory = group.stories.lastOrNull() ?: leadStory
                val isSeen = !group.hasUnviewed && group.authorId != myUid
                val ringBrush = if (isSeen) {
                    Brush.linearGradient(listOf(palette.outline, palette.textDim))
                } else {
                    Brush.linearGradient(listOf(palette.goldSoft, palette.burgundy, palette.gold))
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(74.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            if (onOpenMemberStories != null) {
                                onOpenMemberStories(group)
                            } else {
                                onOpenStory(leadStory)
                            }
                        }
                        .padding(vertical = 4.dp)
                        .testTag("story_member_${group.authorId}")
                ) {
                    Box(modifier = Modifier.size(62.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .border(2.5.dp, ringBrush, CircleShape)
                                .padding(3.dp)
                                .clip(CircleShape)
                                .background(parseStoryBackground(latestStory.backgroundHex, palette.burgundy)),
                            contentAlignment = Alignment.Center
                        ) {
                            val thumb = group.authorPhotoUrl ?: latestStory.mediaUrl
                            if (!thumb.isNullOrBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(thumb)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = "${group.authorName}'s story (${group.stories.size})",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = group.authorName.take(1).uppercase().ifBlank { "S" },
                                    color = Color.White,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (group.stories.size > 1) {
                            Surface(
                                shape = CircleShape,
                                color = palette.burgundy,
                                border = BorderStroke(1.5.dp, palette.background),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .testTag("story_count_badge_${group.authorId}")
                            ) {
                                Text(
                                    text = "${group.stories.size}",
                                    color = palette.goldSoft,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (group.authorId == myUid) "You" else group.authorName,
                        color = if (isSeen) palette.textMuted else palette.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = if (isSeen) FontWeight.Normal else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun CreateStoryDialog(
    defaultPrivacy: String,
    isPosting: Boolean,
    onDismiss: () -> Unit,
    onCreateStory: (text: String, mediaUrl: String?, backgroundHex: String, privacy: String) -> Unit
) {
    val palette = LocalSogoPalette.current
    var caption by remember { mutableStateOf(TextFieldValue("")) }
    var mediaDataUri by remember { mutableStateOf<String?>(null) }
    var selectedHex by remember { mutableStateOf("#9E1B32") }
    var selectedPrivacy by remember { mutableStateOf(defaultPrivacy.ifBlank { "FRIENDS" }) }
    var showStoryEmojiDialog by remember { mutableStateOf(false) }
    val swatches = listOf("#9E1B32", "#1F4E5F", "#4A2545", "#1B4332", "#7C2D12", "#262335")

    val picker = rememberProfilePhotoPickerController { uri ->
        mediaDataUri = uri
    }

    if (picker.showSourceChooser) {
        ProfilePhotoSourceDialog(
            onDismiss = { picker.dismissChooser() },
            onChooseGallery = { picker.launchGalleryPicker() },
            onTakePhoto = { picker.launchCameraCapture() }
        )
    }

    if (showStoryEmojiDialog) {
        AllEmojisPickerDialog(
            title = "Add Emoji to Story",
            selectedEmoji = null,
            dismissOnSelect = false,
            onDismiss = { showStoryEmojiDialog = false },
            onEmojiSelected = { emoji ->
                caption = SogoEmojiTextHelper.insertAtCursor(caption, emoji, 280)
            }
        )
    }

    AlertDialog(
        onDismissRequest = { if (!isPosting) onDismiss() },
        containerColor = palette.surface,
        title = {
            Text(
                text = "Create 24h Story",
                color = palette.goldSoft,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(parseStoryBackground(selectedHex, palette.burgundy))
                        .border(1.dp, palette.gold.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!mediaDataUri.isNullOrBlank()) {
                        AsyncImage(
                            model = mediaDataUri,
                            contentDescription = "Story photo preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.35f))
                        )
                    }
                    Text(
                        text = caption.text.ifBlank { "Share a moment with the world..." },
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(14.dp)
                    )
                }

                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = SogoEmojiTextHelper.clampTextFieldValue(it, 280) },
                    label = { Text("Story text or mood", color = palette.textMuted) },
                    maxLines = 3,
                    trailingIcon = {
                        IconButton(
                            onClick = { showStoryEmojiDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("create_story_emoji_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.EmojiEmotions,
                                contentDescription = "Add emoji to story caption",
                                tint = palette.goldSoft
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_story_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = palette.gold,
                        unfocusedBorderColor = palette.outline
                    )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("❤️", "🔥", "😂", "✨", "🎉", "☕", "🌴").forEach { quick ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.surfaceVariant,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    caption = SogoEmojiTextHelper.insertAtCursor(caption, quick, 280)
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = quick, fontSize = 17.sp)
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    swatches.forEach { hex ->
                        val color = parseStoryBackground(hex, palette.burgundy)
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (selectedHex == hex) 2.5.dp else 1.dp,
                                    color = if (selectedHex == hex) palette.goldSoft else palette.outline,
                                    shape = CircleShape
                                )
                                .clickable { selectedHex = hex }
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { picker.openChooser() },
                        border = BorderStroke(1.dp, palette.gold),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = "Attach story photo",
                            tint = palette.goldSoft,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (mediaDataUri == null) "Add Photo" else "Change Photo",
                            color = palette.goldSoft,
                            fontSize = 12.sp
                        )
                    }
                    if (mediaDataUri != null) {
                        TextButton(onClick = { mediaDataUri = null }) {
                            Text("Remove", color = AlertRed, fontSize = 12.sp)
                        }
                    }
                }

                Text(
                    text = "Story Privacy",
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "PUBLIC" to "Public",
                        "FRIENDS" to "Friends Only",
                        "ONLY_ME" to "Only Me"
                    ).forEach { (value, label) ->
                        FilterChip(
                            selected = selectedPrivacy == value,
                            onClick = { selectedPrivacy = value },
                            label = { Text(label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.burgundy,
                                selectedLabelColor = palette.goldSoft
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreateStory(caption.text, mediaDataUri, selectedHex, selectedPrivacy) },
                enabled = !isPosting && (caption.text.isNotBlank() || !mediaDataUri.isNullOrBlank()),
                colors = ButtonDefaults.buttonColors(containerColor = palette.burgundy),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("submit_story_button")
            ) {
                Text("Share Story", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isPosting) {
                Text("Cancel", color = palette.textMuted)
            }
        }
    )
}

@Composable
fun StoryViewerDialog(
    story: StoryRecord,
    currentUid: String?,
    onDismiss: () -> Unit,
    onMarkViewed: (String) -> Unit,
    onReact: (storyId: String, emoji: String, authorId: String) -> Unit,
    onReply: (story: StoryRecord, messageText: String) -> Unit,
    onDeleteStory: (String) -> Unit
) {
    StoryViewerDialog(
        memberStories = listOf(story),
        initialIndex = 0,
        currentUid = currentUid,
        onDismiss = onDismiss,
        onMarkViewed = onMarkViewed,
        onReact = onReact,
        onReply = onReply,
        onDeleteStory = onDeleteStory
    )
}

@Composable
fun StoryViewerDialog(
    memberStories: List<StoryRecord>,
    initialIndex: Int = 0,
    currentUid: String?,
    onDismiss: () -> Unit,
    onMarkViewed: (String) -> Unit,
    onReact: (storyId: String, emoji: String, authorId: String) -> Unit,
    onReply: (story: StoryRecord, messageText: String) -> Unit,
    onDeleteStory: (String) -> Unit
) {
    val palette = LocalSogoPalette.current
    val coroutineScope = rememberCoroutineScope()

    if (memberStories.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val safeInitial = initialIndex.coerceIn(0, memberStories.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeInitial,
        pageCount = { memberStories.size }
    )

    LaunchedEffect(memberStories.size) {
        if (pagerState.currentPage >= memberStories.size && memberStories.isNotEmpty()) {
            pagerState.scrollToPage(memberStories.lastIndex)
        }
    }

    val currentIndex = pagerState.currentPage.coerceIn(0, memberStories.lastIndex)
    val currentStory = memberStories[currentIndex]
    val isOwnStory = currentUid != null && currentStory.authorId == currentUid
    val myReaction = if (currentUid != null) currentStory.reactions[currentUid] else null

    var replyText by remember(currentStory.storyId) { mutableStateOf(TextFieldValue("")) }
    var activeEmojiPickerMode by remember { mutableStateOf<String?>(null) }
    var replySentFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(currentStory.storyId) {
        onMarkViewed(currentStory.storyId)
        replySentFeedback = false
    }

    LaunchedEffect(replySentFeedback) {
        if (replySentFeedback) {
            delay(1800)
            replySentFeedback = false
        }
    }

    activeEmojiPickerMode?.let { mode ->
        AllEmojisPickerDialog(
            title = if (mode == "REACT") {
                "React to ${currentStory.authorName}'s Story"
            } else {
                "Reply with Emoji"
            },
            selectedEmoji = if (mode == "REACT") myReaction else null,
            dismissOnSelect = mode == "REACT",
            onDismiss = { activeEmojiPickerMode = null },
            onEmojiSelected = { emoji ->
                if (mode == "REACT") {
                    onReact(currentStory.storyId, emoji, currentStory.authorId)
                } else {
                    replyText = SogoEmojiTextHelper.insertAtCursor(replyText, emoji, 240)
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .testTag("story_viewer_dialog")
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = true,
                beyondViewportPageCount = 1,
                key = { page -> memberStories[page].storyId.ifBlank { "story_$page" } },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("story_viewer_pager")
            ) { pageIndex ->
                val pageStory = memberStories[pageIndex]
                val hasMedia = !pageStory.mediaUrl.isNullOrBlank()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (hasMedia) Color.Black
                            else parseStoryBackground(pageStory.backgroundHex, palette.burgundy)
                        )
                ) {
                    if (hasMedia) {
                        SubcomposeAsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(pageStory.mediaUrl)
                                .size(Size.ORIGINAL)
                                .crossfade(true)
                                .build(),
                            contentDescription = "${pageStory.authorName}'s story photo ${pageIndex + 1} of ${memberStories.size}",
                            contentScale = ContentScale.Fit,
                            loading = {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = palette.goldSoft)
                                }
                            },
                            error = {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.BrokenImage,
                                            contentDescription = "Photo unavailable",
                                            tint = Color.White.copy(alpha = 0.7f),
                                            modifier = Modifier.size(40.dp)
                                        )
                                        Text(
                                            text = "Could not load story photo",
                                            color = Color.White.copy(alpha = 0.75f),
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Top & Bottom gradient scrims for legible controls over bright photos
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 0.65f),
                                    0.22f to Color.Transparent,
                                    0.72f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.82f)
                                )
                            )
                    )

                    // Story Text Caption (centered on text-only story, lower pill above controls on photo story)
                    if (pageStory.text.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.Black.copy(alpha = if (hasMedia) 0.58f else 0.36f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier
                                .align(if (hasMedia) Alignment.BottomCenter else Alignment.Center)
                                .padding(
                                    start = 24.dp,
                                    end = 24.dp,
                                    bottom = if (hasMedia) {
                                        if (isOwnStory) 42.dp else 168.dp
                                    } else 0.dp
                                )
                                .testTag("story_caption_${pageStory.storyId}")
                        ) {
                            Text(
                                text = pageStory.text,
                                color = Color.White,
                                fontSize = if (hasMedia) 15.sp else 20.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }

            // Desktop / Accessibility Previous & Next Navigation Arrows (within same member's stories)
            if (memberStories.size > 1) {
                if (currentIndex > 0) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 10.dp)
                    ) {
                        IconButton(
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage((currentIndex - 1).coerceAtLeast(0))
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("story_prev_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Previous photo from ${currentStory.authorName}",
                                tint = Color.White
                            )
                        }
                    }
                }

                if (currentIndex < memberStories.lastIndex) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 10.dp)
                    ) {
                        IconButton(
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage((currentIndex + 1).coerceAtMost(memberStories.lastIndex))
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("story_next_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next photo from ${currentStory.authorName}",
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            // Top Segmented Progress + Author Bar + Position Indicator (1/N) + Close Button
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("story_progress_segments"),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    memberStories.indices.forEach { idx ->
                        val activeOrPast = idx <= currentIndex
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (activeOrPast) palette.goldSoft else Color.White.copy(alpha = 0.32f)
                                )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .border(1.5.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!currentStory.authorPhotoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = currentStory.authorPhotoUrl,
                                    contentDescription = currentStory.authorName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = currentStory.authorName.take(1).uppercase(),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = currentStory.authorName,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("story_viewer_author_name")
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (currentStory.privacy == "PUBLIC") Icons.Default.Public else Icons.Default.Lock,
                                    contentDescription = currentStory.privacy,
                                    tint = Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${currentStory.privacy.lowercase().replace('_', ' ')} • ${MemberPresenceFormatter.formatRelativeTimeShort(currentStory.createdAt)}",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("story_position_indicator")
                        ) {
                            Text(
                                text = "${currentIndex + 1}/${memberStories.size}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        if (isOwnStory) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Visibility,
                                    contentDescription = "Viewers",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${currentStory.viewerIds.size}",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            IconButton(
                                onClick = {
                                    val deletingLast = memberStories.size <= 1
                                    onDeleteStory(currentStory.storyId)
                                    if (deletingLast) {
                                        onDismiss()
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("delete_story_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete story",
                                    tint = Color.White
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("close_story_viewer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close story",
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            // Bottom Reaction Summary + Quick Reactions + Emoji-enabled Reply Bar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (currentStory.reactions.isNotEmpty()) {
                    val reactionSummary = currentStory.reactions.values
                        .groupingBy { it }
                        .eachCount()
                        .entries
                        .sortedByDescending { it.value }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .testTag("story_reactions_summary_row"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        reactionSummary.forEach { (emoji, count) ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (myReaction == emoji) palette.gold else Color.Black.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))
                            ) {
                                Text(
                                    text = "$emoji $count",
                                    color = if (myReaction == emoji) Color.Black else Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                if (!isOwnStory) {
                    if (replySentFeedback) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = OnlineGreen.copy(alpha = 0.85f),
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .testTag("story_reply_sent_pill")
                        ) {
                            Text(
                                text = "Reply sent to ${currentStory.authorName}!",
                                color = Color.Black,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("❤️", "🔥", "😂", "😍", "👏").forEach { emoji ->
                            val selected = myReaction == emoji
                            Surface(
                                shape = CircleShape,
                                color = if (selected) palette.gold else Color.Black.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { onReact(currentStory.storyId, emoji, currentStory.authorId) }
                                    .testTag("story_quick_react_$emoji")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(text = emoji, fontSize = 20.sp)
                                }
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, palette.goldSoft),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { activeEmojiPickerMode = "REACT" }
                                .testTag("story_reaction_all_emojis_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "+ All",
                                    color = palette.goldSoft,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { activeEmojiPickerMode = "REPLY" },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.48f))
                                .testTag("story_reply_emoji_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.EmojiEmotions,
                                contentDescription = "Insert emoji in story reply",
                                tint = palette.goldSoft
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { replyText = SogoEmojiTextHelper.clampTextFieldValue(it, 240) },
                            placeholder = {
                                Text(
                                    text = "Reply to ${currentStory.authorName}...",
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 13.sp
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = palette.goldSoft,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.5f),
                                focusedContainerColor = Color.Black.copy(alpha = 0.48f),
                                unfocusedContainerColor = Color.Black.copy(alpha = 0.42f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("story_reply_input")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                val text = replyText.text
                                if (text.isNotBlank()) {
                                    onReply(currentStory, text)
                                    replyText = TextFieldValue("")
                                    replySentFeedback = true
                                }
                            },
                            enabled = replyText.text.isNotBlank(),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(palette.burgundy)
                                .testTag("story_reply_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send story reply",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun parseStoryBackground(hex: String, fallback: Color): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex))
    }.getOrElse { fallback }
}
