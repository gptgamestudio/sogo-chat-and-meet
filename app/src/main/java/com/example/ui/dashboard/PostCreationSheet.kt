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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Size
import com.example.data.model.CommunityGroup
import com.example.data.model.UserProfile
import com.example.ui.common.AllEmojisPickerDialog
import com.example.ui.common.SogoEmojiCatalog
import com.example.ui.common.SogoEmojiTextHelper
import com.example.ui.profile.PhotoCropAspect
import com.example.ui.profile.ProfilePhotoHelper
import com.example.ui.profile.ProfilePhotoSourceDialog
import com.example.ui.profile.rememberProfilePhotoPickerController
import com.example.ui.theme.AlertRed
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalSogoPalette

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PostCreationSheet(
    currentUserProfile: UserProfile?,
    isPosting: Boolean,
    onDismiss: () -> Unit,
    onSubmitPost: (
        content: String,
        moodEmoji: String,
        activityType: String,
        imageUrl: String?,
        onSuccess: () -> Unit
    ) -> Unit,
    communityGroups: List<CommunityGroup> = emptyList(),
    initialGroupId: String? = null,
    onSubmitPostWithGroup: ((
        content: String,
        moodEmoji: String,
        activityType: String,
        imageUrl: String?,
        groupId: String?,
        groupName: String?,
        onSuccess: () -> Unit
    ) -> Unit)? = null
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var content by remember { mutableStateOf(TextFieldValue("")) }
    var selectedCategory by remember { mutableStateOf(SogoEmojiCatalog.activityMoods.first()) }
    var selectedGroupId by remember(initialGroupId) { mutableStateOf(initialGroupId) }
    var attachedImageDataUri by remember { mutableStateOf<String?>(null) }
    var showAllEmojisDialog by remember { mutableStateOf(false) }

    val imagePicker = rememberProfilePhotoPickerController(
        cropAspect = PhotoCropAspect.ACTIVITY_POST
    ) { dataUri ->
        attachedImageDataUri = dataUri
    }

    if (imagePicker.showSourceChooser) {
        ProfilePhotoSourceDialog(
            title = "Add Activity Photo",
            onDismiss = { imagePicker.dismissChooser() },
            onChooseGallery = { imagePicker.launchGalleryPicker() },
            onTakePhoto = { imagePicker.launchCameraCapture() }
        )
    }

    if (showAllEmojisDialog) {
        AllEmojisPickerDialog(
            title = "Insert Emoji",
            selectedEmoji = null,
            dismissOnSelect = false,
            onDismiss = { showAllEmojisDialog = false },
            onEmojiSelected = { emoji ->
                content = SogoEmojiTextHelper.insertAtCursor(content, emoji, 500)
            }
        )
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp)
                .testTag("post_creation_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(palette.burgundy)
                            .border(1.5.dp, palette.gold, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!currentUserProfile?.photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(LocalContext.current)
                                    .data(currentUserProfile?.photoUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = "Your avatar",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = (currentUserProfile?.displayName ?: "S").take(1).uppercase(),
                                color = GoldLight,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Share New Activity",
                            color = accentHeader,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "@${currentUserProfile?.username?.takeIf { it.isNotBlank() } ?: currentUserProfile?.displayName ?: "member"}",
                            color = palette.textMuted,
                            fontSize = 12.sp
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close post creator",
                        tint = palette.textMuted
                    )
                }
            }

            if (communityGroups.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "POST TO GROUP (OPTIONAL)",
                    color = accentHeader,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedGroupId == null,
                        onClick = { selectedGroupId = null },
                        label = { Text("Global Feed", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = palette.burgundy,
                            selectedLabelColor = GoldLight
                        )
                    )
                    communityGroups.forEach { group ->
                        FilterChip(
                            selected = selectedGroupId == group.groupId,
                            onClick = { selectedGroupId = group.groupId },
                            label = { Text("${group.coverEmoji} ${group.name}", fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.burgundy,
                                selectedLabelColor = GoldLight
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "ACTIVITY CATEGORY",
                color = accentHeader,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SogoEmojiCatalog.activityMoods.forEach { category ->
                    val isSelected = selectedCategory == category
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) palette.burgundy else palette.surfaceVariant,
                        border = BorderStroke(1.dp, if (isSelected) palette.gold else palette.outline),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { selectedCategory = category }
                            .testTag("post_category_${category.second.lowercase().replace(" ", "_")}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = category.first, fontSize = 15.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = category.second,
                                color = if (isSelected) GoldLight else palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = content,
                onValueChange = { content = SogoEmojiTextHelper.clampTextFieldValue(it, 500) },
                label = { Text("What are you doing right now?", color = palette.textMuted) },
                placeholder = {
                    Text(
                        text = "Sharing ${selectedCategory.first} ${selectedCategory.second} with SOGO...",
                        color = palette.textDim,
                        fontSize = 13.sp
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 110.dp)
                    .testTag("post_creation_input"),
                maxLines = 5,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    focusedBorderColor = palette.gold,
                    unfocusedBorderColor = palette.outline,
                    focusedContainerColor = palette.card,
                    unfocusedContainerColor = palette.card
                )
            )

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { showAllEmojisDialog = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("post_creation_emoji_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEmotions,
                            contentDescription = "Add emoji",
                            tint = accentHeader
                        )
                    }
                    listOf("☕", "❤️", "✨", "🔥", "🎉", "🌴").forEach { quick ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = palette.surfaceVariant,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    content = SogoEmojiTextHelper.insertAtCursor(content, quick, 500)
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = quick, fontSize = 16.sp)
                            }
                        }
                    }
                }
                Text(
                    text = "${content.text.length}/500",
                    color = palette.textDim,
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (!imagePicker.errorMessage.isNullOrBlank()) {
                Text(
                    text = imagePicker.errorMessage!!,
                    color = AlertRed,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }

            if (!attachedImageDataUri.isNullOrBlank()) {
                val photoUri = attachedImageDataUri
                val dims = remember(photoUri) { ProfilePhotoHelper.inspectDataUriDimensions(photoUri) }
                var previewAspect by remember(photoUri) {
                    mutableFloatStateOf((dims?.aspectRatio ?: (4f / 3f)).coerceIn(0.65f, 2.2f))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.background)
                        .border(1.dp, palette.gold, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(photoUri)
                            .size(Size.ORIGINAL)
                            .crossfade(true)
                            .build(),
                        contentDescription = "Selected activity photo",
                        contentScale = ContentScale.Fit,
                        onSuccess = { state ->
                            val d = state.result.drawable
                            if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                                previewAspect = (d.intrinsicWidth.toFloat() / d.intrinsicHeight.toFloat())
                                    .coerceIn(0.65f, 2.2f)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .aspectRatio(previewAspect)
                    )
                    if (dims != null) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.64f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = "${dims.width}×${dims.height} px • Full Preview",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (imagePicker.canReopenEditor) {
                            Surface(
                                color = palette.burgundy.copy(alpha = 0.92f),
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, palette.gold),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { imagePicker.reopenEditor() }
                                    .testTag("post_creation_adjust_photo_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Crop,
                                        contentDescription = "Adjust photo position or zoom",
                                        tint = GoldLight,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Adjust",
                                        color = GoldLight,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Surface(
                            color = palette.surface.copy(alpha = 0.88f),
                            shape = CircleShape,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable {
                                    attachedImageDataUri = null
                                    imagePicker.clearSessionSource()
                                }
                                .testTag("post_creation_remove_photo")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove attached photo",
                                    tint = AlertRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { imagePicker.openChooser() },
                    enabled = !imagePicker.isProcessing && !isPosting,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("post_creation_add_photo_button"),
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, palette.gold)
                ) {
                    if (imagePicker.isProcessing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = accentHeader,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.AddPhotoAlternate,
                            contentDescription = "Attach Photo",
                            tint = accentHeader,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (attachedImageDataUri == null) "Add Photo" else "Change Photo",
                        color = accentHeader,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = {
                        val chosenGroup = communityGroups.firstOrNull { it.groupId == selectedGroupId }
                        if (onSubmitPostWithGroup != null) {
                            onSubmitPostWithGroup(
                                content.text,
                                selectedCategory.first,
                                selectedCategory.second,
                                attachedImageDataUri,
                                chosenGroup?.groupId,
                                chosenGroup?.name
                            ) {
                                onDismiss()
                            }
                        } else {
                            onSubmitPost(
                                content.text,
                                selectedCategory.first,
                                selectedCategory.second,
                                attachedImageDataUri
                            ) {
                                onDismiss()
                            }
                        }
                    },
                    enabled = content.text.isNotBlank() && !isPosting && !imagePicker.isProcessing,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("post_creation_submit_button"),
                    shape = RoundedCornerShape(22.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.burgundy,
                        contentColor = GoldLight,
                        disabledContainerColor = palette.surfaceVariant,
                        disabledContentColor = palette.textDim
                    )
                ) {
                    if (isPosting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = GoldLight,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Publish Activity",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
