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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.StoryRecord
import com.example.data.model.UserProfile
import com.example.ui.common.MemberPresenceFormatter
import com.example.ui.localization.LocalSogoStrings
import com.example.ui.profile.ProfilePhotoSourceDialog
import com.example.ui.profile.rememberProfilePhotoPickerController
import com.example.ui.theme.AlertRed
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.OnlineGreen

@Composable
fun StoriesSection(
    currentUserProfile: UserProfile?,
    stories: List<StoryRecord>,
    onAddStoryClick: () -> Unit,
    onOpenStory: (StoryRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSogoPalette.current
    val strings = LocalSogoStrings.current
    val myUid = currentUserProfile?.userId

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
                text = if (stories.isEmpty()) "24h moments" else "${stories.size} active",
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

            items(items = stories, key = { it.storyId }) { story ->
                val isSeen = myUid != null && story.viewerIds.contains(myUid)
                val ringBrush = if (isSeen) {
                    Brush.linearGradient(listOf(palette.outline, palette.textDim))
                } else {
                    Brush.linearGradient(listOf(palette.goldSoft, palette.burgundy, palette.gold))
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(72.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onOpenStory(story) }
                        .padding(vertical = 4.dp)
                        .testTag("story_avatar_${story.storyId}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(CircleShape)
                            .border(2.5.dp, ringBrush, CircleShape)
                            .padding(3.dp)
                            .clip(CircleShape)
                            .background(parseStoryBackground(story.backgroundHex, palette.burgundy)),
                        contentAlignment = Alignment.Center
                    ) {
                        val thumb = story.authorPhotoUrl ?: story.mediaUrl
                        if (!thumb.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(thumb)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "${story.authorName}'s story",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = story.authorName.take(1).uppercase().ifBlank { "S" },
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (story.authorId == myUid) "You" else story.authorName,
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
    var caption by remember { mutableStateOf("") }
    var mediaDataUri by remember { mutableStateOf<String?>(null) }
    var selectedHex by remember { mutableStateOf("#9E1B32") }
    var selectedPrivacy by remember { mutableStateOf(defaultPrivacy.ifBlank { "FRIENDS" }) }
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
                        text = caption.ifBlank { "Share a moment with the world..." },
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(14.dp)
                    )
                }

                OutlinedTextField(
                    value = caption,
                    onValueChange = { if (it.length <= 280) caption = it },
                    label = { Text("Story text or mood", color = palette.textMuted) },
                    maxLines = 3,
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
                onClick = { onCreateStory(caption, mediaDataUri, selectedHex, selectedPrivacy) },
                enabled = !isPosting && (caption.isNotBlank() || !mediaDataUri.isNullOrBlank()),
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
    val palette = LocalSogoPalette.current
    var replyText by remember(story.storyId) { mutableStateOf("") }
    val isOwnStory = currentUid != null && story.authorId == currentUid
    val myReaction = if (currentUid != null) story.reactions[currentUid] else null

    LaunchedEffect(story.storyId) {
        onMarkViewed(story.storyId)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(parseStoryBackground(story.backgroundHex, palette.burgundy))
                .testTag("story_viewer_dialog")
        ) {
            if (!story.mediaUrl.isNullOrBlank()) {
                AsyncImage(
                    model = story.mediaUrl,
                    contentDescription = "${story.authorName}'s story media",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.55f),
                                    Color.Black.copy(alpha = 0.25f),
                                    Color.Black.copy(alpha = 0.8f)
                                )
                            )
                        )
                )
            }

            // Top Author Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 22.dp),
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
                        if (!story.authorPhotoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = story.authorPhotoUrl,
                                contentDescription = story.authorName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = story.authorName.take(1).uppercase(),
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = story.authorName,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (story.privacy == "PUBLIC") Icons.Default.Public else Icons.Default.Lock,
                                contentDescription = story.privacy,
                                tint = Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${story.privacy.lowercase().replace('_', ' ')} • ${MemberPresenceFormatter.formatRelativeTimeShort(story.createdAt)}",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isOwnStory) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Visibility,
                                contentDescription = "Viewers",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "${story.viewerIds.size}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = {
                                onDeleteStory(story.storyId)
                                onDismiss()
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

            // Story Text Caption
            if (story.text.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.Black.copy(alpha = 0.42f),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp)
                ) {
                    Text(
                        text = story.text,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                    )
                }
            }

            // Bottom Reaction & Reply Bar
            if (!isOwnStory) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        listOf("❤️", "🔥", "😂", "😍", "👏").forEach { emoji ->
                            val selected = myReaction == emoji
                            Surface(
                                shape = CircleShape,
                                color = if (selected) palette.gold else Color.Black.copy(alpha = 0.5f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { onReact(story.storyId, emoji, story.authorId) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(text = emoji, fontSize = 20.sp)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { if (it.length <= 240) replyText = it },
                            placeholder = {
                                Text("Reply to ${story.authorName}...", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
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
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                val text = replyText
                                if (text.isNotBlank()) {
                                    onReply(story, text)
                                    replyText = ""
                                    onDismiss()
                                }
                            },
                            enabled = replyText.isNotBlank(),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(palette.burgundy)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Send,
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
