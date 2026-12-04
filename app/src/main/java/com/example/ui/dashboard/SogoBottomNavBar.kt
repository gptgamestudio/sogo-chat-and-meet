package com.example.ui.dashboard

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.localization.LocalSogoStrings
import com.example.ui.theme.LocalSogoPalette

enum class SogoBottomTab(val label: String, val tag: String) {
    HOME("HOME", "bottom_nav_home"),
    DISCOVER("DISCOVER", "bottom_nav_discover"),
    FRIENDS("FRIENDS", "bottom_nav_friends"),
    MESSAGES("MESSAGES", "bottom_nav_messages"),
    PROFILE("PROFILE", "bottom_nav_profile")
}

@Composable
fun SogoBottomNavBar(
    selectedTab: SogoBottomTab,
    onSelectTab: (SogoBottomTab) -> Unit,
    friendsBadgeCount: Int = 0,
    unreadChatCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val palette = LocalSogoPalette.current
    val strings = LocalSogoStrings.current

    Surface(
        color = palette.navBarBackground.copy(alpha = 0.98f),
        border = BorderStroke(1.dp, palette.gold.copy(alpha = 0.38f)),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        shadowElevation = 10.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomTabItem(
                label = strings.navHome,
                selectedIcon = Icons.Filled.Home,
                unselectedIcon = Icons.Outlined.Home,
                selected = selectedTab == SogoBottomTab.HOME,
                badgeCount = 0,
                testTag = SogoBottomTab.HOME.tag,
                onClick = { onSelectTab(SogoBottomTab.HOME) },
                modifier = Modifier.weight(1f)
            )
            BottomTabItem(
                label = strings.navDiscover,
                selectedIcon = Icons.Filled.Explore,
                unselectedIcon = Icons.Outlined.Explore,
                selected = selectedTab == SogoBottomTab.DISCOVER,
                badgeCount = 0,
                testTag = SogoBottomTab.DISCOVER.tag,
                onClick = { onSelectTab(SogoBottomTab.DISCOVER) },
                modifier = Modifier.weight(1f)
            )
            BottomTabItem(
                label = strings.navFriends,
                selectedIcon = Icons.Filled.Group,
                unselectedIcon = Icons.Outlined.Group,
                selected = selectedTab == SogoBottomTab.FRIENDS,
                badgeCount = friendsBadgeCount,
                testTag = SogoBottomTab.FRIENDS.tag,
                onClick = { onSelectTab(SogoBottomTab.FRIENDS) },
                modifier = Modifier.weight(1f)
            )
            BottomTabItem(
                label = strings.navMessages,
                selectedIcon = Icons.Filled.ChatBubble,
                unselectedIcon = Icons.Outlined.ChatBubbleOutline,
                selected = selectedTab == SogoBottomTab.MESSAGES,
                badgeCount = unreadChatCount,
                testTag = SogoBottomTab.MESSAGES.tag,
                onClick = { onSelectTab(SogoBottomTab.MESSAGES) },
                modifier = Modifier.weight(1f)
            )
            BottomTabItem(
                label = strings.navProfile,
                selectedIcon = Icons.Filled.Person,
                unselectedIcon = Icons.Outlined.Person,
                selected = selectedTab == SogoBottomTab.PROFILE,
                badgeCount = 0,
                testTag = SogoBottomTab.PROFILE.tag,
                onClick = { onSelectTab(SogoBottomTab.PROFILE) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun BottomTabItem(
    label: String,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    selected: Boolean,
    badgeCount: Int,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSogoPalette.current
    val activeAccent = if (palette.isDark) palette.goldSoft else palette.burgundy
    val iconColor by animateColorAsState(
        targetValue = if (selected) activeAccent else palette.textMuted,
        label = "navIconColor"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) activeAccent else palette.textMuted,
        label = "navTextColor"
    )

    Column(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) palette.burgundyContainer.copy(alpha = 0.65f) else Color.Transparent
            )
            .clickable { onClick() }
            .padding(vertical = 6.dp, horizontal = 4.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = if (selected) selectedIcon else unselectedIcon,
                contentDescription = label,
                tint = iconColor,
                modifier = Modifier.size(22.dp)
            )
            if (badgeCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = palette.burgundy,
                    modifier = Modifier.offset(x = 8.dp, y = (-4).dp)
                ) {
                    Text(
                        text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        color = if (palette.isDark) palette.goldSoft else Color.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (selected) {
            Spacer(modifier = Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .size(width = 16.dp, height = 2.dp)
                    .clip(CircleShape)
                    .background(activeAccent)
            )
        }
    }
}
