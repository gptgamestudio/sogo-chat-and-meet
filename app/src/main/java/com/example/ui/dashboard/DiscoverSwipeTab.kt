package com.example.ui.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.dating.DatingDeckCandidate
import com.example.data.dating.DatingDeckFilter
import com.example.data.model.UserProfile
import com.example.ui.common.CountryFlagHelper
import com.example.ui.theme.AlertRed
import com.example.ui.theme.BurgundyDark
import com.example.ui.theme.BurgundyPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight
import com.example.ui.theme.LocalSogoPalette
import com.example.ui.theme.MatteBlackBackground
import com.example.ui.theme.MatteBlackSurface
import com.example.ui.theme.MatteBlackSurfaceVariant
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextWhite
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class DiscoverSubMode(val label: String, val tag: String) {
    SWIPE("Swipe", "discover_mode_swipe"),
    MEMBERS("Members", "discover_mode_members"),
    ACTIVITIES("Activities", "discover_mode_activities")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiscoverSwipeTab(
    uiState: DashboardUiState,
    activeMode: DiscoverSubMode,
    onSelectMode: (DiscoverSubMode) -> Unit,
    onOpenPostSheet: () -> Unit,
    onSwipeLike: (UserProfile) -> Unit,
    onSwipeSuperLike: (UserProfile) -> Unit,
    onSwipePass: (UserProfile) -> Unit,
    onUpdateDeckFilter: (DatingDeckFilter) -> Unit,
    onResetDeckFilter: () -> Unit,
    onEditProfile: () -> Unit,
    onOpenProfileTab: () -> Unit,
    onOpenChatTab: () -> Unit,
    onUpdateSearchQuery: (String) -> Unit,
    onSetGenderFilter: (String) -> Unit,
    onSetCountryFilter: (String) -> Unit,
    onSetAgeRange: (String) -> Unit,
    onToggleOnlineOnly: () -> Unit,
    onToggleOfflineOnly: () -> Unit,
    onToggleFriendsOnly: () -> Unit,
    onToggleSuggestedOnly: () -> Unit,
    onTogglePreferredMatchOnly: () -> Unit,
    onToggleMutualInterestsOnly: () -> Unit,
    onToggleFollowingOnly: () -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onResetMemberFilters: () -> Unit,
    onLoadMoreMembers: () -> Unit,
    onSelectMember: (UserProfile) -> Unit,
    onVideoCallMember: (UserProfile) -> Unit,
    onSayHiMember: (UserProfile) -> Unit,
    onFriendAction: (UserProfile) -> Unit,
    onAcceptFriendRequest: (String) -> Unit,
    onDeclineFriendRequest: (String) -> Unit,
    onToggleFollow: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleProfileLike: (UserProfile) -> Unit,
    onBlockMember: (UserProfile) -> Unit,
    onSelectActivityCategory: (String) -> Unit,
    onQuickCreatePost: (String, String, String, () -> Unit) -> Unit,
    onToggleActivityLike: (String) -> Unit,
    onReactActivity: (String, String) -> Unit,
    onOpenComments: (String) -> Unit,
    onCloseComments: () -> Unit,
    onAddComment: (String, String, () -> Unit) -> Unit,
    onDeleteComment: (String, String) -> Unit,
    onSharePost: (String) -> Unit,
    onDeletePost: (String) -> Unit,
    onReportPost: (com.example.data.model.ActivityPost, String, String?) -> Unit,
    onOpenSafetyGuidelines: () -> Unit,
    rewardCredits: Int,
    onRefreshFeed: () -> Unit,
    onBoostProfile: () -> Unit,
    onWatchRewardedAd: () -> Unit,
    onSetLanguageFilter: (String) -> Unit = {},
    onSetDiscoveryMode: (String) -> Unit = {},
    onSelectActivitySortMode: (String) -> Unit = {},
    onSelectGroup: (String?) -> Unit = {},
    onToggleGroupMembership: (String) -> Unit = {},
    onOpenCreateGroup: () -> Unit = {},
    onReplyToComment: (String, String, String, String, () -> Unit) -> Unit = { _, _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val palette = LocalSogoPalette.current
    var showFilterSheet by remember { mutableStateOf(false) }

    if (showFilterSheet) {
        DiscoverFilterBottomSheet(
            currentFilter = uiState.datingDeckFilter,
            onDismiss = { showFilterSheet = false },
            onApply = { updated ->
                onUpdateDeckFilter(updated)
                showFilterSheet = false
            },
            onReset = {
                onResetDeckFilter()
                showFilterSheet = false
            }
        )
    }

    val membersById = remember(uiState.knownUsersById, uiState.members) {
        uiState.knownUsersById + uiState.members.associateBy { it.userId }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("discover_tab_root")
    ) {
        // Top Segmented Bar: Swipe | Members | Activities | + Post
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DiscoverModePill(
                label = DiscoverSubMode.SWIPE.label,
                icon = Icons.Default.Explore,
                selected = activeMode == DiscoverSubMode.SWIPE,
                testTag = DiscoverSubMode.SWIPE.tag,
                onClick = { onSelectMode(DiscoverSubMode.SWIPE) }
            )
            DiscoverModePill(
                label = DiscoverSubMode.MEMBERS.label,
                icon = Icons.Default.Group,
                selected = activeMode == DiscoverSubMode.MEMBERS,
                testTag = DiscoverSubMode.MEMBERS.tag,
                onClick = { onSelectMode(DiscoverSubMode.MEMBERS) }
            )
            DiscoverModePill(
                label = DiscoverSubMode.ACTIVITIES.label,
                icon = Icons.Default.Star,
                selected = activeMode == DiscoverSubMode.ACTIVITIES,
                testTag = DiscoverSubMode.ACTIVITIES.tag,
                onClick = { onSelectMode(DiscoverSubMode.ACTIVITIES) }
            )

            // Preserved "+ Post" creation trigger
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.burgundy,
                border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.7f)),
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onOpenPostSheet() }
                    .testTag("bottom_nav_post")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Create Activity Post",
                        tint = GoldLight,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Post",
                        color = GoldLight,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        HorizontalDivider(color = palette.outline.copy(alpha = 0.55f))

        when (activeMode) {
            DiscoverSubMode.SWIPE -> {
                SwipeDeckContent(
                    deck = uiState.datingDeck,
                    filter = uiState.datingDeckFilter,
                    onOpenFilters = { showFilterSheet = true },
                    onResetFilter = onResetDeckFilter,
                    onRefreshFeed = onRefreshFeed,
                    onSwipeLike = onSwipeLike,
                    onSwipeSuperLike = onSwipeSuperLike,
                    onSwipePass = onSwipePass,
                    onOpenProfile = onSelectMember,
                    onChatNow = onSelectMember,
                    modifier = Modifier.weight(1f)
                )
            }

            DiscoverSubMode.MEMBERS -> {
                MembersDiscoveryTab(
                    uiState = uiState,
                    onUpdateSearchQuery = onUpdateSearchQuery,
                    onSetGenderFilter = onSetGenderFilter,
                    onSetCountryFilter = onSetCountryFilter,
                    onSetAgeRange = onSetAgeRange,
                    onToggleOnlineOnly = onToggleOnlineOnly,
                    onToggleOfflineOnly = onToggleOfflineOnly,
                    onToggleFriendsOnly = onToggleFriendsOnly,
                    onToggleSuggestedOnly = onToggleSuggestedOnly,
                    onTogglePreferredMatchOnly = onTogglePreferredMatchOnly,
                    onToggleMutualInterestsOnly = onToggleMutualInterestsOnly,
                    onToggleFollowingOnly = onToggleFollowingOnly,
                    onToggleFavoritesOnly = onToggleFavoritesOnly,
                    onResetFilters = onResetMemberFilters,
                    onLoadMore = onLoadMoreMembers,
                    onSelectMember = onSelectMember,
                    onVideoCallMember = onVideoCallMember,
                    onFriendAction = onFriendAction,
                    onToggleFollow = onToggleFollow,
                    onToggleFavorite = onToggleFavorite,
                    onToggleProfileLike = onToggleProfileLike,
                    onSayHi = onSayHiMember,
                    onBlockMember = onBlockMember,
                    onRefreshFeed = onRefreshFeed,
                    onSetLanguageFilter = onSetLanguageFilter,
                    onSetDiscoveryMode = onSetDiscoveryMode,
                    modifier = Modifier.weight(1f)
                )
            }

            DiscoverSubMode.ACTIVITIES -> {
                val activePost = uiState.activeCommentsPostId?.let { targetId ->
                    uiState.activityPosts.firstOrNull { it.resolvedPostId == targetId }
                }
                ActivityFeed(
                    currentUserProfile = uiState.currentUserProfile,
                    posts = uiState.filteredActivityPosts,
                    selectedCategory = uiState.activityCategoryFilter,
                    myReactions = uiState.myActivityReactions,
                    membersById = membersById,
                    isPosting = uiState.isPostingActivity,
                    activeCommentsPost = activePost,
                    activeComments = uiState.activePostComments,
                    onSelectCategory = onSelectActivityCategory,
                    onOpenPostSheet = onOpenPostSheet,
                    onQuickCreatePost = onQuickCreatePost,
                    onToggleLike = onToggleActivityLike,
                    onToggleReaction = onReactActivity,
                    onOpenComments = onOpenComments,
                    onCloseComments = onCloseComments,
                    onAddComment = onAddComment,
                    onDeleteComment = onDeleteComment,
                    onSharePost = onSharePost,
                    onDeletePost = onDeletePost,
                    onReportPost = onReportPost,
                    onChatMember = onSelectMember,
                    onVideoCallMember = onVideoCallMember,
                    activitySortMode = uiState.activitySortMode,
                    onSelectSortMode = onSelectActivitySortMode,
                    communityGroups = uiState.communityGroups,
                    myGroupIds = uiState.myGroupIds,
                    selectedGroupId = uiState.selectedGroupId,
                    onSelectGroup = onSelectGroup,
                    onToggleGroupMembership = onToggleGroupMembership,
                    onOpenCreateGroup = onOpenCreateGroup,
                    onReplyToComment = onReplyToComment,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DiscoverModePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalSogoPalette.current
    val selectedTextColor = if (palette.isDark) palette.goldSoft else Color.White
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) palette.burgundy else palette.surfaceVariant,
        border = BorderStroke(1.dp, if (selected) palette.gold else palette.outline),
        modifier = Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) selectedTextColor else palette.textMuted,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = if (selected) selectedTextColor else palette.textPrimary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwipeDeckContent(
    deck: List<DatingDeckCandidate>,
    filter: DatingDeckFilter,
    onOpenFilters: () -> Unit,
    onResetFilter: () -> Unit,
    onRefreshFeed: () -> Unit,
    onSwipeLike: (UserProfile) -> Unit,
    onSwipeSuperLike: (UserProfile) -> Unit,
    onSwipePass: (UserProfile) -> Unit,
    onOpenProfile: (UserProfile) -> Unit,
    onChatNow: (UserProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeFilterCount = remember(filter) {
        var count = 0
        if (filter.gender != "ALL") count++
        if (filter.country != "ALL") count++
        if (filter.minAge != 18 || filter.maxAge != 80) count++
        if (filter.sameCityOnly) count++
        if (filter.onlineOnly) count++
        if (filter.mutualInterestsOnly) count++
        if (filter.relationshipGoal != "ALL") count++
        count
    }

    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .padding(bottom = 132.dp)
            .testTag("swipe_deck_container"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header Row: Deck Count + Filter Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 540.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Global Discover",
                    color = accentHeader,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (deck.isEmpty()) "No cards remaining right now" else "${deck.size} member${if (deck.size == 1) "" else "s"} ready to connect",
                    color = palette.textMuted,
                    fontSize = 12.sp
                )
            }
            OutlinedButton(
                onClick = onOpenFilters,
                border = BorderStroke(1.dp, if (activeFilterCount > 0) accentHeader else palette.gold.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("discover_filters_button")
            ) {
                Icon(imageVector = Icons.Default.Tune, contentDescription = "Dating Filters", tint = accentHeader, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (activeFilterCount > 0) "Filters ($activeFilterCount)" else "Filters",
                    color = accentHeader,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (deck.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .widthIn(max = 500.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = palette.card),
                    border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Explore,
                            contentDescription = null,
                            tint = accentHeader,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "You've Seen Everyone Nearby",
                            color = palette.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = if (activeFilterCount > 0) {
                                "Try relaxing your active filters or refresh the global community to discover more members."
                            } else {
                                "Refresh members or browse the Members Directory and Activities feed while new singles come online."
                            },
                            color = palette.textMuted,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (activeFilterCount > 0) {
                                OutlinedButton(
                                    onClick = onResetFilter,
                                    border = BorderStroke(1.dp, palette.gold),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Reset Filters", color = accentHeader, fontWeight = FontWeight.Bold)
                                }
                            }
                            Button(
                                onClick = onRefreshFeed,
                                colors = ButtonDefaults.buttonColors(containerColor = palette.burgundy),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Refresh, contentDescription = null, tint = GoldLight, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Refresh", color = GoldLight, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        } else {
            val topCandidate = deck.first()
            val nextCandidate = deck.getOrNull(1)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .widthIn(max = 520.dp),
                contentAlignment = Alignment.Center
            ) {
                if (nextCandidate != null) {
                    Card(
                        shape = RoundedCornerShape(26.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.surface),
                        border = BorderStroke(1.dp, palette.outline),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .graphicsLayer {
                                scaleX = 0.96f
                                scaleY = 0.96f
                            }
                    ) {}
                }

                key(topCandidate.profile.userId) {
                    val coroutineScope = rememberCoroutineScope()
                    val offsetX = remember { Animatable(0f) }
                    val offsetY = remember { Animatable(0f) }

                    LaunchedEffect(topCandidate.profile.userId) {
                        offsetX.snapTo(0f)
                        offsetY.snapTo(0f)
                    }

                    val swipeProgress = (offsetX.value / 280f).coerceIn(-1f, 1f)
                    val superLikeProgress = ((-offsetY.value) / 220f).coerceIn(0f, 1f)

                    Card(
                        shape = RoundedCornerShape(26.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.card),
                        border = BorderStroke(
                            1.5.dp,
                            when {
                                swipeProgress > 0.25f -> OnlineGreen
                                swipeProgress < -0.25f -> AlertRed
                                superLikeProgress > 0.35f -> GoldLight
                                else -> palette.gold.copy(alpha = 0.65f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxSize()
                            .offset { IntOffset(offsetX.value.roundToInt(), offsetY.value.roundToInt()) }
                            .graphicsLayer {
                                rotationZ = (offsetX.value / 28f).coerceIn(-14f, 14f)
                            }
                            .pointerInput(topCandidate.profile.userId) {
                                detectDragGestures(
                                    onDragEnd = {
                                        coroutineScope.launch {
                                            when {
                                                offsetX.value > 210f -> {
                                                    offsetX.animateTo(950f, tween(180))
                                                    onSwipeLike(topCandidate.profile)
                                                }
                                                offsetX.value < -210f -> {
                                                    offsetX.animateTo(-950f, tween(180))
                                                    onSwipePass(topCandidate.profile)
                                                }
                                                offsetY.value < -190f -> {
                                                    offsetY.animateTo(-950f, tween(180))
                                                    onSwipeSuperLike(topCandidate.profile)
                                                }
                                                else -> {
                                                    launch { offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                                    launch { offsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                                }
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        coroutineScope.launch {
                                            launch { offsetX.animateTo(0f, spring()) }
                                            launch { offsetY.animateTo(0f, spring()) }
                                        }
                                    }
                                ) { change, dragAmount ->
                                    change.consume()
                                    coroutineScope.launch {
                                        offsetX.snapTo(offsetX.value + dragAmount.x)
                                        offsetY.snapTo(offsetY.value + dragAmount.y)
                                    }
                                }
                            }
                            .testTag("discover_swipe_card_${topCandidate.profile.userId}")
                    ) {
                        SwipeCandidateCardBody(
                            candidate = topCandidate,
                            likeStampAlpha = swipeProgress.coerceAtLeast(0f),
                            passStampAlpha = (-swipeProgress).coerceAtLeast(0f),
                            superLikeStampAlpha = superLikeProgress,
                            onOpenProfile = { onOpenProfile(topCandidate.profile) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Prominent Swipe Action Buttons Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = palette.card,
                    border = BorderStroke(1.5.dp, AlertRed.copy(alpha = 0.8f)),
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .clickable { onSwipePass(topCandidate.profile) }
                        .testTag("swipe_pass_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Pass",
                            tint = AlertRed,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = palette.card,
                    border = BorderStroke(1.5.dp, palette.gold),
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .clickable { onSwipeSuperLike(topCandidate.profile) }
                        .testTag("swipe_superlike_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Super Like",
                            tint = accentHeader,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = palette.burgundy,
                    border = BorderStroke(1.5.dp, OnlineGreen),
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .clickable { onSwipeLike(topCandidate.profile) }
                        .testTag("swipe_like_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Like",
                            tint = OnlineGreen,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = palette.card,
                    border = BorderStroke(1.5.dp, palette.gold),
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .clickable { onChatNow(topCandidate.profile) }
                        .testTag("swipe_chat_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Chat,
                            contentDescription = "Chat Now",
                            tint = accentHeader,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwipeCandidateCardBody(
    candidate: DatingDeckCandidate,
    likeStampAlpha: Float,
    passStampAlpha: Float,
    superLikeStampAlpha: Float,
    onOpenProfile: () -> Unit
) {
    val member = candidate.profile
    val tags = remember(member.interests, member.hobbies) {
        (member.interests + member.hobbies).map { it.trim() }.filter { it.isNotBlank() }.distinct()
    }
    val locationLabel = remember(member.hideLocation, member.country, member.city) {
        if (member.hideLocation) {
            "Location private"
        } else {
            CountryFlagHelper.formatCountryWithFlag(member.country, member.city)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Photo Hero Background
        val heroImage = member.photoUrl?.takeIf { it.isNotBlank() } ?: member.coverPhotoUrl?.takeIf { it.isNotBlank() }
        if (heroImage != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(heroImage)
                    .crossfade(true)
                    .build(),
                contentDescription = "${member.displayName}'s photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(listOf(BurgundyPrimary, BurgundyDark, MatteBlackBackground))
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = member.displayName.take(1).uppercase(),
                    color = GoldLight,
                    fontSize = 84.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // Bottom readability scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.25f),
                        0.45f to Color.Transparent,
                        0.72f to MatteBlackBackground.copy(alpha = 0.78f),
                        1.0f to MatteBlackBackground.copy(alpha = 0.96f)
                    )
                )
        )

        // Top badges row: Proximity + Online + Compatibility
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MatteBlackSurface.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = GoldLight,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = candidate.proximityTier.label,
                            color = GoldLight,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                if (candidate.isOnline && !member.hideOnlineStatus) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = OnlineGreen.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, OnlineGreen)
                    ) {
                        Text(
                            text = "Online",
                            color = OnlineGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = BurgundyPrimary.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, GoldLight)
            ) {
                Text(
                    text = "${candidate.compatibilityScore}% Match",
                    color = GoldLight,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        // Drag overlay stamps
        if (likeStampAlpha > 0.08f) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = OnlineGreen.copy(alpha = 0.22f),
                border = BorderStroke(2.dp, OnlineGreen),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 64.dp, start = 24.dp)
                    .alpha(likeStampAlpha)
            ) {
                Text(
                    text = "LIKE",
                    color = OnlineGreen,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
        if (passStampAlpha > 0.08f) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AlertRed.copy(alpha = 0.22f),
                border = BorderStroke(2.dp, AlertRed),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 64.dp, end = 24.dp)
                    .alpha(passStampAlpha)
            ) {
                Text(
                    text = "PASS",
                    color = AlertRed,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
        if (superLikeStampAlpha > 0.15f) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = GoldAccent.copy(alpha = 0.25f),
                border = BorderStroke(2.dp, GoldLight),
                modifier = Modifier
                    .align(Alignment.Center)
                    .alpha(superLikeStampAlpha)
            ) {
                Text(
                    text = "⭐ SUPER LIKE",
                    color = GoldLight,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        // Bottom Member Metadata + Details CTA
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (member.hideAge) member.displayName else "${member.displayName}, ${member.age}",
                        color = TextWhite,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$locationLabel • ${member.gender}",
                        color = TextMuted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onOpenProfile,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MatteBlackSurface.copy(alpha = 0.78f))
                        .border(1.dp, GoldAccent, CircleShape)
                        .testTag("swipe_open_profile_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "View full profile",
                        tint = GoldLight
                    )
                }
            }

            member.lookingFor?.takeIf { it.isNotBlank() }?.let { goal ->
                Text(
                    text = "Looking for: $goal",
                    color = GoldLight,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            member.aboutMe?.takeIf { it.isNotBlank() }?.let { bio ->
                Text(
                    text = bio,
                    color = TextWhite.copy(alpha = 0.9f),
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (tags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tags.take(4).forEach { tag ->
                        val isMutual = candidate.mutualInterests.any { it.equals(tag, ignoreCase = true) }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isMutual) OnlineGreen.copy(alpha = 0.18f) else MatteBlackSurfaceVariant.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, if (isMutual) OnlineGreen else OutlineSubtle)
                        ) {
                            Text(
                                text = if (isMutual) "★ $tag" else tag,
                                color = if (isMutual) OnlineGreen else TextWhite,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DiscoverFilterBottomSheet(
    currentFilter: DatingDeckFilter,
    onDismiss: () -> Unit,
    onApply: (DatingDeckFilter) -> Unit,
    onReset: () -> Unit
) {
    val palette = LocalSogoPalette.current
    val accentHeader = if (palette.isDark) palette.goldSoft else palette.burgundy
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var gender by remember(currentFilter) { mutableStateOf(currentFilter.gender) }
    var country by remember(currentFilter) { mutableStateOf(currentFilter.country) }
    var minAgeText by remember(currentFilter) { mutableStateOf(currentFilter.minAge.toString()) }
    var maxAgeText by remember(currentFilter) { mutableStateOf(currentFilter.maxAge.toString()) }
    var sameCityOnly by remember(currentFilter) { mutableStateOf(currentFilter.sameCityOnly) }
    var onlineOnly by remember(currentFilter) { mutableStateOf(currentFilter.onlineOnly) }
    var mutualInterestsOnly by remember(currentFilter) { mutableStateOf(currentFilter.mutualInterestsOnly) }
    var goal by remember(currentFilter) { mutableStateOf(currentFilter.relationshipGoal) }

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
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Discover Filters", color = accentHeader, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                TextButton(onClick = onReset) {
                    Text("Reset All", color = accentHeader, fontWeight = FontWeight.Bold)
                }
            }

            Text("Gender", color = palette.textMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL", "Female", "Male", "Non-Binary").forEach { item ->
                    FilterChip(
                        selected = gender == item,
                        onClick = { gender = item },
                        label = { Text(item) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.burgundy, selectedLabelColor = GoldLight)
                    )
                }
            }

            Text("Region / Country", color = palette.textMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL", "Philippines", "Overseas").forEach { item ->
                    FilterChip(
                        selected = country == item,
                        onClick = { country = item },
                        label = { Text(item) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.burgundy, selectedLabelColor = GoldLight)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = minAgeText,
                    onValueChange = { minAgeText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Min Age (18+)", color = palette.textMuted, fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary, focusedBorderColor = palette.gold, unfocusedBorderColor = palette.outline)
                )
                OutlinedTextField(
                    value = maxAgeText,
                    onValueChange = { maxAgeText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Max Age", color = palette.textMuted, fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = palette.textPrimary, unfocusedTextColor = palette.textPrimary, focusedBorderColor = palette.gold, unfocusedBorderColor = palette.outline)
                )
            }

            Text("Relationship Goal", color = palette.textMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL", "Serious", "Dating", "Friendship", "Chat").forEach { item ->
                    FilterChip(
                        selected = goal == item,
                        onClick = { goal = item },
                        label = { Text(item) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.burgundy, selectedLabelColor = GoldLight)
                    )
                }
            }

            FilterToggleLine("Same city only", sameCityOnly) { sameCityOnly = it }
            FilterToggleLine("Online now only", onlineOnly) { onlineOnly = it }
            FilterToggleLine("Shared interests only", mutualInterestsOnly) { mutualInterestsOnly = it }

            Button(
                onClick = {
                    val minAge = (minAgeText.toIntOrNull() ?: 18).coerceIn(18, 120)
                    val maxAge = (maxAgeText.toIntOrNull() ?: 80).coerceIn(minAge, 120)
                    onApply(
                        DatingDeckFilter(
                            gender = gender,
                            minAge = minAge,
                            maxAge = maxAge,
                            country = country,
                            sameCityOnly = sameCityOnly,
                            onlineOnly = onlineOnly,
                            relationshipGoal = goal,
                            mutualInterestsOnly = mutualInterestsOnly
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("apply_discover_filters_button"),
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.burgundy)
            ) {
                Text("Apply Filters", color = GoldLight, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FilterToggleLine(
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
        Text(text = label, color = palette.textPrimary, fontSize = 13.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = GoldLight, checkedTrackColor = palette.burgundy)
        )
    }
}
