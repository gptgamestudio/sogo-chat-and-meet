package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CommunityGroup
import com.example.ui.common.AllEmojisPickerDialog
import com.example.ui.common.SogoEmojiTextHelper
import com.example.ui.localization.LocalSogoStrings
import com.example.ui.localization.SOGO_SUPPORTED_LANGUAGES
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.OnlineGreen

@Composable
fun CommunityGroupsSection(
    groups: List<CommunityGroup>,
    myGroupIds: Set<String>,
    selectedGroupId: String?,
    onSelectGroup: (String?) -> Unit,
    onToggleMembership: (String) -> Unit,
    onOpenCreateGroup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSogoPalette.current
    val strings = LocalSogoStrings.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("community_groups_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Group,
                    contentDescription = null,
                    tint = palette.gold,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "${strings.communityGroups.uppercase()} (${groups.size})",
                    color = palette.goldSoft,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp
                )
            }
            TextButton(
                onClick = onOpenCreateGroup,
                modifier = Modifier.testTag("open_create_group_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = strings.createGroup,
                    tint = palette.goldSoft,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(strings.createGroup, color = palette.goldSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item(key = "all_feed_group") {
                val isSelected = selectedGroupId == null
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) palette.burgundy else palette.surfaceVariant,
                    border = BorderStroke(1.dp, if (isSelected) palette.gold else palette.outline),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectGroup(null) }
                        .testTag("group_filter_all")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🌐", fontSize = 14.sp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "All Feed",
                            color = if (isSelected) Color.White else palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            items(items = groups, key = { it.groupId }) { group ->
                val isSelected = selectedGroupId == group.groupId
                val isJoined = myGroupIds.contains(group.groupId)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) palette.burgundyContainer else palette.card,
                    border = BorderStroke(1.dp, if (isSelected) palette.gold else palette.outline),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            onSelectGroup(if (isSelected) null else group.groupId)
                        }
                        .testTag("group_chip_${group.groupId}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = group.coverEmoji.ifBlank { "🌍" }, fontSize = 16.sp)
                        Column {
                            Text(
                                text = group.name,
                                color = if (isSelected) palette.goldSoft else palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${group.memberCount} • ${group.language}",
                                color = palette.textMuted,
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isJoined) OnlineGreen.copy(alpha = 0.16f) else palette.burgundy,
                            border = BorderStroke(1.dp, if (isJoined) OnlineGreen else palette.gold.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onToggleMembership(group.groupId) }
                                .testTag("group_join_button_${group.groupId}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isJoined) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = OnlineGreen,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                }
                                Text(
                                    text = if (isJoined) strings.joined else strings.joinGroup,
                                    color = if (isJoined) OnlineGreen else Color.White,
                                    fontSize = 10.sp,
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

@Composable
fun CreateCommunityGroupDialog(
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onCreateGroup: (
        name: String,
        description: String,
        category: String,
        language: String,
        countryScope: String,
        coverEmoji: String
    ) -> Unit
) {
    val palette = LocalSogoPalette.current
    var name by remember { mutableStateOf(TextFieldValue("")) }
    var description by remember { mutableStateOf(TextFieldValue("")) }
    var category by remember { mutableStateOf("Global Culture") }
    var language by remember { mutableStateOf("English") }
    var countryScope by remember { mutableStateOf("Global") }
    var emoji by remember { mutableStateOf("🌍") }
    var activeEmojiTarget by remember { mutableStateOf<String?>(null) }

    val emojiChoices = listOf("🌍", "☕", "🎶", "✈️", "🎮", "📚", "🍜", "💬")
    val displayedCoverChoices = remember(emoji) {
        (listOf(emoji) + emojiChoices).distinct()
    }
    val categories = listOf("Global Culture", "Language Exchange", "Travel & Meetups", "Music & Arts", "Tech & Creators", "Food & Lifestyle")

    activeEmojiTarget?.let { target ->
        AllEmojisPickerDialog(
            title = when (target) {
                "COVER" -> "Select Group Cover Emoji"
                "NAME" -> "Insert Emoji in Group Name"
                else -> "Insert Emoji in Description"
            },
            selectedEmoji = if (target == "COVER") emoji else null,
            dismissOnSelect = target == "COVER",
            onDismiss = { activeEmojiTarget = null },
            onEmojiSelected = { picked ->
                when (target) {
                    "COVER" -> emoji = picked
                    "NAME" -> name = SogoEmojiTextHelper.insertAtCursor(name, picked, 50)
                    else -> description = SogoEmojiTextHelper.insertAtCursor(description, picked, 200)
                }
            }
        )
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = palette.surface,
        title = {
            Text("Create Community Group", color = palette.goldSoft, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    displayedCoverChoices.forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (emoji == item) palette.burgundy else palette.surfaceVariant,
                            border = BorderStroke(1.dp, if (emoji == item) palette.gold else palette.outline),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { emoji = item }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(text = item, fontSize = 18.sp)
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.surfaceVariant,
                        border = BorderStroke(1.dp, palette.gold),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { activeEmojiTarget = "COVER" }
                            .testTag("create_group_all_cover_emojis_button")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(text = "+ All", color = palette.goldSoft, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = SogoEmojiTextHelper.clampTextFieldValue(it, 50) },
                    label = { Text("Group Name", color = palette.textMuted) },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = { activeEmojiTarget = "NAME" },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("create_group_name_emoji_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.EmojiEmotions,
                                contentDescription = "Insert emoji in group name",
                                tint = palette.goldSoft
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_name_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = palette.gold,
                        unfocusedBorderColor = palette.outline
                    )
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = SogoEmojiTextHelper.clampTextFieldValue(it, 200) },
                    label = { Text("Description", color = palette.textMuted) },
                    maxLines = 3,
                    trailingIcon = {
                        IconButton(
                            onClick = { activeEmojiTarget = "DESC" },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("create_group_desc_emoji_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.EmojiEmotions,
                                contentDescription = "Insert emoji in group description",
                                tint = palette.goldSoft
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_desc_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = palette.gold,
                        unfocusedBorderColor = palette.outline
                    )
                )

                Text("Category", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.burgundy,
                                selectedLabelColor = palette.goldSoft
                            )
                        )
                    }
                }

                Text("Primary Language", color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SOGO_SUPPORTED_LANGUAGES.forEach { lang ->
                        FilterChip(
                            selected = language == lang.displayName,
                            onClick = { language = lang.displayName },
                            label = { Text(lang.displayName, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.burgundy,
                                selectedLabelColor = palette.goldSoft
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = countryScope,
                    onValueChange = { if (it.length <= 40) countryScope = it },
                    label = { Text("Region / Country Scope", color = palette.textMuted) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        focusedBorderColor = palette.gold,
                        unfocusedBorderColor = palette.outline
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreateGroup(name.text, description.text, category, language, countryScope.ifBlank { "Global" }, emoji) },
                enabled = !isSaving && name.text.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = palette.burgundy),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("submit_create_group_button")
            ) {
                Text("Create Group", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text("Cancel", color = palette.textMuted)
            }
        }
    )
}
