package com.example

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.model.MediaType
import com.example.model.Post
import com.example.model.PostVisibility
import com.example.model.Story
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.safeEnumValue
import com.example.ui.components.KikiBottomBar
import com.example.ui.components.KikiMainTab
import com.example.ui.components.KikiPostCard
import com.example.ui.components.KikiTopBar
import com.example.ui.components.formatDuration
import com.example.ui.screens.FriendsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.VideosScreen
import com.example.ui.theme.KikiBlackPitch
import com.example.ui.theme.KikiBluePrimary
import com.example.ui.theme.KikiBlueVibrant
import com.example.ui.theme.KikiSnowBg
import com.example.ui.theme.KikiTheme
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
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app_name and firestore_database_id are configured`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Kiki Social", context.getString(R.string.app_name))
        assertTrue(context.getString(R.string.firestore_database_id).isNotBlank())
    }

    @Test
    fun `KikiTheme applies Blue White Black light and dark palettes and toggles`() {
        var isDark by mutableStateOf(false)
        var capturedBg = KikiSnowBg
        var capturedPrimary = KikiBluePrimary

        composeRule.setContent {
            KikiTheme(darkTheme = isDark) {
                capturedBg = MaterialTheme.colorScheme.background
                capturedPrimary = MaterialTheme.colorScheme.primary
                KikiTopBar(
                    title = "Kiki Social",
                    darkTheme = isDark,
                    isAdmin = false,
                    unreadNotifications = 2,
                    onToggleDarkTheme = { isDark = it },
                    onOpenSettings = {},
                    onOpenAdmin = {}
                )
            }
        }

        composeRule.waitForIdle()
        assertEquals(KikiSnowBg, capturedBg)
        assertEquals(KikiBluePrimary, capturedPrimary)

        composeRule.onNodeWithTag("topbar_dark_mode_switch").performClick()
        composeRule.waitForIdle()
        assertTrue(isDark)
        assertEquals(KikiBlackPitch, capturedBg)
        assertEquals(KikiBlueVibrant, capturedPrimary)
    }

    @Test
    fun `KikiBottomBar switches all 5 tabs cleanly`() {
        var currentTab by mutableStateOf(KikiMainTab.FEED)
        composeRule.setContent {
            KikiTheme(darkTheme = false) {
                KikiBottomBar(
                    selectedTab = currentTab,
                    unreadMessages = 3,
                    onSelectTab = { currentTab = it }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_tab_friends").performClick()
        composeRule.waitForIdle()
        assertEquals(KikiMainTab.FRIENDS, currentTab)

        composeRule.onNodeWithTag("nav_tab_videos").performClick()
        composeRule.waitForIdle()
        assertEquals(KikiMainTab.VIDEOS, currentTab)

        composeRule.onNodeWithTag("nav_tab_messages").performClick()
        composeRule.waitForIdle()
        assertEquals(KikiMainTab.MESSAGES, currentTab)

        composeRule.onNodeWithTag("nav_tab_profile").performClick()
        composeRule.waitForIdle()
        assertEquals(KikiMainTab.PROFILE, currentTab)

        composeRule.onNodeWithTag("nav_tab_feed").performClick()
        composeRule.waitForIdle()
        assertEquals(KikiMainTab.FEED, currentTab)
    }

    @Test
    fun `KikiPostCard displays content metrics and invokes like and comment callbacks`() {
        var liked = false
        var commentClicked = false
        val post = Post(
            id = "p1",
            authorId = "u1",
            authorName = "Awa Diallo",
            content = "Bienvenue sur Kiki Social !",
            mediaType = MediaType.NONE.name,
            visibility = PostVisibility.PUBLIC.name,
            likesCount = 12,
            commentsCount = 4,
            sharesCount = 2,
            viewsCount = 48
        )

        composeRule.setContent {
            KikiTheme(darkTheme = false) {
                KikiPostCard(
                    post = post,
                    currentUserId = "u2",
                    isLiked = liked,
                    onAuthorClick = {},
                    onLikeClick = { liked = !liked },
                    onCommentClick = { commentClicked = true },
                    onShareClick = {},
                    onDeleteClick = {},
                    onReportClick = {},
                    onViewed = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Awa Diallo").assertIsDisplayed()
        composeRule.onNodeWithText("Bienvenue sur Kiki Social !").assertIsDisplayed()
        composeRule.onNodeWithText("48 vues").assertIsDisplayed()

        composeRule.onNodeWithTag("like_button_p1").performClick()
        composeRule.onNodeWithTag("comment_button_p1").performClick()
        composeRule.waitForIdle()

        assertTrue(liked)
        assertTrue(commentClicked)
    }

    @Test
    fun `ProfileScreen renders user info and edit profile button for owner`() {
        val profile = UserProfile(
            userId = "u1",
            firstName = "Soumaila",
            lastName = "Dialga",
            displayName = "Soumaila Dialga",
            username = "soumaila",
            bio = "Créateur Kiki"
        )
        composeRule.setContent {
            KikiTheme(darkTheme = false) {
                ProfileScreen(
                    profile = profile,
                    isOwnProfile = true,
                    currentUserId = "u1",
                    allUsers = listOf(profile),
                    posts = emptyList(),
                    likedPostIds = emptySet(),
                    friendships = emptyList(),
                    follows = emptyList(),
                    blockedUserIds = emptySet(),
                    onUpdateProfile = { _, _, _, _, _, _, _ -> },
                    onSendFriendRequest = {},
                    onAcceptFriendRequest = {},
                    onRemoveFriendship = {},
                    onToggleFollow = { _, _ -> },
                    onMessageUser = {},
                    onToggleBlock = {},
                    onLikeClick = {},
                    onCommentClick = {},
                    onShareClick = {},
                    onDeletePost = {},
                    onReportPost = { _, _ -> },
                    onPostViewed = {},
                    onOpenOtherProfile = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Soumaila Dialga").assertIsDisplayed()
        composeRule.onNodeWithText("@soumaila").assertIsDisplayed()
        composeRule.onNodeWithTag("edit_profile_button").assertIsDisplayed()
    }

    @Test
    fun `FriendsScreen renders discoverable members and supports friend and follow actions`() {
        var requestedUserId: String? = null
        var followedPair: Pair<String, Boolean>? = null
        val otherUser = UserProfile(
            userId = "u2",
            firstName = "Awa",
            lastName = "Diallo",
            displayName = "Awa Diallo",
            username = "awa.diallo",
            bio = "Design & Tech"
        )

        composeRule.setContent {
            KikiTheme(darkTheme = false) {
                FriendsScreen(
                    currentUserId = "u1",
                    users = listOf(otherUser),
                    friendships = emptyList(),
                    follows = emptyList(),
                    blockedUserIds = emptySet(),
                    onOpenProfile = {},
                    onSendFriendRequest = { requestedUserId = it },
                    onAcceptFriendRequest = {},
                    onRemoveFriendship = {},
                    onToggleFollow = { id, cur -> followedPair = id to cur }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Awa Diallo").assertIsDisplayed()
        composeRule.onNodeWithText("Ajouter").performClick()
        composeRule.onNodeWithText("S'abonner").performClick()
        composeRule.waitForIdle()

        assertEquals("u2", requestedUserId)
        assertEquals("u2" to false, followedPair)
    }

    @Test
    fun `VideosScreen filters video posts and triggers publish callback`() {
        var publishClicked = false
        val videoPost = Post(
            id = "v1",
            authorId = "u2",
            authorName = "Moussa Traore",
            content = "Clip du jour",
            mediaType = MediaType.VIDEO.name,
            videoDurationMs = 15_000L,
            visibility = PostVisibility.PUBLIC.name
        )
        val textPost = Post(
            id = "t1",
            authorId = "u2",
            authorName = "Moussa Traore",
            content = "Texte seulement",
            mediaType = MediaType.NONE.name,
            visibility = PostVisibility.PUBLIC.name
        )

        composeRule.setContent {
            KikiTheme(darkTheme = false) {
                VideosScreen(
                    currentUserId = "u1",
                    postsState = UiState.Success(listOf(videoPost, textPost)),
                    likedPostIds = emptySet(),
                    blockedUserIds = emptySet(),
                    onSyncLikeState = {},
                    onOpenPublishVideo = { publishClicked = true },
                    onAuthorClick = {},
                    onLikeClick = {},
                    onCommentClick = {},
                    onShareClick = {},
                    onDeletePost = {},
                    onReportPost = { _, _ -> },
                    onPostViewed = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Clip du jour").assertIsDisplayed()
        composeRule.onNodeWithTag("publish_short_video_button").performClick()
        composeRule.waitForIdle()
        assertTrue(publishClicked)
    }

    @Test
    fun `Story 24h expiry, safeEnumValue, and formatDuration work accurately`() {
        val now = System.currentTimeMillis()
        val liveStory = Story(
            id = "s1",
            active = true,
            expiresAt = Timestamp(Date(now + 3600_000L))
        )
        val expiredStory = Story(
            id = "s2",
            active = true,
            expiresAt = Timestamp(Date(now - 1000L))
        )
        assertTrue(liveStory.isCurrentlyLive(now))
        assertFalse(expiredStory.isCurrentlyLive(now))
        assertEquals(MediaType.NONE, safeEnumValue("UNKNOWN_TYPE", MediaType.NONE))
        assertEquals("1:05", formatDuration(65_000L))
    }
}
