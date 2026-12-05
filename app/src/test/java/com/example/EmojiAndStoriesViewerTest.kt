package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.data.model.NotificationRecord
import com.example.data.model.StoryRecord
import com.example.data.model.UserProfile
import com.example.ui.common.SogoEmojiCatalog
import com.example.ui.common.SogoEmojiTextHelper
import com.example.ui.dashboard.NotificationsInboxSheet
import com.example.ui.dashboard.StoriesSection
import com.example.ui.dashboard.StoryViewerDialog
import com.example.ui.dashboard.groupStoriesByMember
import com.example.ui.dashboard.resolveInitialStoryIndex
import com.example.ui.theme.SogoChatTheme
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EmojiAndStoriesViewerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun safeTruncate_neverSplitsSurrogatesZwjOrRegionalFlags() {
        val text = "Hi 🇵🇭👨‍👩‍👧‍👦🩷🫠!"
        // Ensure no lone high surrogate or ZWJ joiner is left at the end at any cut length
        for (limit in 0..text.length + 2) {
            val cut = SogoEmojiTextHelper.safeTruncate(text, limit)
            assertTrue("Cut at $limit must be valid UTF-16: $cut", cut.length <= limit.coerceAtLeast(0))
            if (cut.isNotEmpty()) {
                val last = cut.last()
                assertFalse("Cut at $limit ended with high surrogate", Character.isHighSurrogate(last))
                assertFalse("Cut at $limit ended with ZWJ", last == '\u200D')
            }
        }
        assertEquals("🇵🇭", SogoEmojiTextHelper.safeTruncateEmoji("🇵🇭"))
        assertEquals("👨‍👩‍👧‍👦", SogoEmojiTextHelper.safeTruncateEmoji("👨‍👩‍👧‍👦"))
        assertEquals("🫠", SogoEmojiTextHelper.safeTruncateEmoji("🫠", maxChars = 4))
    }

    @Test
    fun insertAtCursor_snapsSurrogatePairsAndPreservesSurroundingText() {
        val flagAndText = "Go 🇵🇭!"
        // Index 4 sits inside the first regional indicator surrogate pair of 🇵🇭 (starts at index 3)
        val initial = TextFieldValue(text = flagAndText, selection = TextRange(4))
        val updated = SogoEmojiTextHelper.insertAtCursor(initial, "❤️‍🔥", maxChars = 64)
        assertTrue(updated.text.contains("❤️‍🔥"))
        assertTrue(updated.text.contains("Go "))
        assertTrue(updated.text.contains("!"))
        // Verify no replacement characters or broken surrogates
        assertFalse(updated.text.contains('\uFFFD'))
        val cpCount = updated.text.codePointCount(0, updated.text.length)
        assertTrue(cpCount >= 4)
    }

    @Test
    fun emojiCatalog_containsStandardModernAndFlagEmojis() {
        val all = SogoEmojiCatalog.categories.flatMap { it.emojis }
        assertTrue(all.contains("🩷"))
        assertTrue(all.contains("🫠"))
        assertTrue(all.contains("🫶"))
        assertTrue(all.contains("🇵🇭"))
        assertTrue(all.contains("🇺🇸"))
    }

    @Test
    fun groupStoriesByMember_excludesExpiredGroupsStrictlyByMemberAndStartsAtFirstUnviewed() {
        val now = 1_700_000_000_000L
        val future = Timestamp(Date(now + 3_600_000L))
        val past = Timestamp(Date(now - 1_000L))

        val stories = listOf(
            StoryRecord(
                storyId = "a2",
                authorId = "uid_alice",
                authorName = "Alice",
                text = "Second ☕",
                privacy = "PUBLIC",
                viewerIds = emptyList(),
                createdAt = Timestamp(Date(now - 20_000L)),
                expiresAt = future
            ),
            StoryRecord(
                storyId = "a1",
                authorId = "uid_alice",
                authorName = "Alice",
                text = "First 🌅",
                privacy = "PUBLIC",
                viewerIds = listOf("uid_me"),
                createdAt = Timestamp(Date(now - 40_000L)),
                expiresAt = future
            ),
            StoryRecord(
                storyId = "a_expired",
                authorId = "uid_alice",
                authorName = "Alice",
                text = "Expired",
                privacy = "PUBLIC",
                createdAt = Timestamp(Date(now - 90_000L)),
                expiresAt = past
            ),
            StoryRecord(
                storyId = "b1",
                authorId = "uid_bob",
                authorName = "Bob",
                text = "Bob Only 🎸",
                privacy = "FRIENDS",
                viewerIds = emptyList(),
                createdAt = Timestamp(Date(now - 10_000L)),
                expiresAt = future
            ),
            // Duplicate storyId should be deduplicated
            StoryRecord(
                storyId = "a2",
                authorId = "uid_alice",
                authorName = "Alice",
                text = "Second ☕",
                privacy = "PUBLIC",
                createdAt = Timestamp(Date(now - 20_000L)),
                expiresAt = future
            )
        )

        val groups = groupStoriesByMember(stories, currentUid = "uid_me", nowMs = now)
        assertEquals(2, groups.size)

        val aliceGroup = groups.first { it.authorId == "uid_alice" }
        assertEquals(listOf("a1", "a2"), aliceGroup.stories.map { it.storyId })
        assertTrue(aliceGroup.hasUnviewed)
        // a1 is already viewed by uid_me, so initial index starts at a2 (index 1)
        assertEquals(1, aliceGroup.initialStoryIndex)
        assertEquals(1, resolveInitialStoryIndex(aliceGroup.stories, "uid_me"))

        val bobGroup = groups.first { it.authorId == "uid_bob" }
        assertEquals(listOf("b1"), bobGroup.stories.map { it.storyId })
    }

    @Test
    fun storiesSection_displaysMemberCountBadgeAndOpensMemberGroup() {
        val now = System.currentTimeMillis()
        val future = Timestamp(Date(now + 86_400_000L))
        val stories = listOf(
            StoryRecord(
                storyId = "s1",
                authorId = "uid_alice",
                authorName = "Alice",
                text = "Morning ☀️",
                createdAt = Timestamp(Date(now - 30_000L)),
                expiresAt = future
            ),
            StoryRecord(
                storyId = "s2",
                authorId = "uid_alice",
                authorName = "Alice",
                text = "Lunch 🍜",
                createdAt = Timestamp(Date(now - 20_000L)),
                expiresAt = future
            ),
            StoryRecord(
                storyId = "s3",
                authorId = "uid_alice",
                authorName = "Alice",
                text = "Sunset 🌅",
                createdAt = Timestamp(Date(now - 10_000L)),
                expiresAt = future
            )
        )
        var openedGroupCount = 0
        composeTestRule.setContent {
            SogoChatTheme(darkTheme = true) {
                StoriesSection(
                    currentUserProfile = UserProfile(userId = "uid_me", displayName = "Me"),
                    stories = stories,
                    onAddStoryClick = {},
                    onOpenStory = {},
                    onOpenMemberStories = { group ->
                        openedGroupCount = group.stories.size
                    }
                )
            }
        }

        composeTestRule.onNodeWithTag("story_member_uid_alice").assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_count_badge_uid_alice", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("3", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("story_member_uid_alice").performClick()
        assertEquals(3, openedGroupCount)
    }

    @Test
    fun storyViewerDialog_swipesWithinSameMember_reactsAndRepliesWithEmojis_andClosesCleanly() {
        val now = System.currentTimeMillis()
        val aliceStories = listOf(
            StoryRecord(
                storyId = "a1",
                authorId = "uid_alice",
                authorName = "Alice",
                text = "Manila sunrise 🇵🇭🌅",
                privacy = "PUBLIC",
                createdAt = Timestamp(Date(now - 30_000L))
            ),
            StoryRecord(
                storyId = "a2",
                authorId = "uid_alice",
                authorName = "Alice",
                text = "Coffee break ☕🩷",
                privacy = "PUBLIC",
                createdAt = Timestamp(Date(now - 20_000L))
            ),
            StoryRecord(
                storyId = "a3",
                authorId = "uid_alice",
                authorName = "Alice",
                text = "Dinner night 🍽️🔥",
                privacy = "PUBLIC",
                createdAt = Timestamp(Date(now - 10_000L))
            )
        )

        val viewed = mutableListOf<String>()
        val reactions = mutableListOf<Triple<String, String, String>>()
        val replies = mutableListOf<Pair<String, String>>()
        var dismissed = false

        composeTestRule.setContent {
            SogoChatTheme(darkTheme = true) {
                StoryViewerDialog(
                    memberStories = aliceStories,
                    initialIndex = 0,
                    currentUid = "uid_me",
                    onDismiss = { dismissed = true },
                    onMarkViewed = { viewed += it },
                    onReact = { id, emoji, authorId -> reactions += Triple(id, emoji, authorId) },
                    onReply = { story, text -> replies += story.storyId to text },
                    onDeleteStory = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("story_position_indicator").assertIsDisplayed()
        composeTestRule.onNodeWithText("1/3").assertIsDisplayed()
        composeTestRule.onNodeWithText("Manila sunrise 🇵🇭🌅").assertIsDisplayed()

        // Swipe left to advance to Alice's second story
        composeTestRule.onNodeWithTag("story_viewer_pager").performTouchInput { swipeLeft() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("2/3").assertIsDisplayed()

        // Click next button to reach Alice's third story
        composeTestRule.onNodeWithTag("story_next_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("3/3").assertIsDisplayed()

        // Swipe right back to second story
        composeTestRule.onNodeWithTag("story_viewer_pager").performTouchInput { swipeRight() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("2/3").assertIsDisplayed()

        // Quick reaction passes current storyId + emoji
        composeTestRule.onNodeWithTag("story_quick_react_🔥").performClick()
        assertEquals(listOf(Triple("a2", "🔥", "uid_alice")), reactions)

        // Open reply emoji picker, insert emoji from quick strip & Global Flags tab, close picker, type text, and send
        composeTestRule.onNodeWithTag("story_reply_emoji_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("quick_picker_emoji_❤️").performClick()
        composeTestRule.onNodeWithTag("emoji_picker_category_4").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("emoji_picker_cell_4_0").performClick()
        composeTestRule.onNodeWithTag("close_emoji_dialog_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("story_reply_input").performTextInput("Nice ")
        composeTestRule.onNodeWithTag("story_reply_send_button").performClick()
        assertEquals(1, replies.size)
        assertEquals("a2", replies.first().first)
        assertTrue(replies.first().second.contains("❤️"))
        assertTrue(replies.first().second.contains("🇵🇭"))
        assertTrue(replies.first().second.contains("Nice"))

        assertTrue(viewed.containsAll(listOf("a1", "a2", "a3")))

        // Close viewer returns cleanly via onDismiss
        composeTestRule.onNodeWithTag("close_story_viewer_button").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun notificationsInbox_communityFilterIncludesStoryReplyWithEmojis() {
        val storyReplyNotif = NotificationRecord(
            notificationId = "notif_sr_1",
            userId = "uid_me",
            senderId = "uid_alice",
            title = "💬 Alice replied to your story",
            body = "Love this shot! 🇵🇭❤️‍🔥🫠",
            type = "STORY_REPLY",
            data = "conv_uid_me_uid_alice"
        )
        val chatNotif = NotificationRecord(
            notificationId = "notif_chat_1",
            userId = "uid_me",
            senderId = "uid_bob",
            title = "New message",
            body = "Hey!",
            type = "CHAT_MESSAGE"
        )

        composeTestRule.setContent {
            SogoChatTheme(darkTheme = true) {
                NotificationsInboxSheet(
                    notifications = listOf(storyReplyNotif, chatNotif),
                    membersById = emptyMap(),
                    onDismiss = {},
                    onMarkRead = {},
                    onMarkAllRead = {},
                    onSelectPartner = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("notif_filter_community").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Love this shot! 🇵🇭❤️‍🔥🫠").assertIsDisplayed()
    }
}
