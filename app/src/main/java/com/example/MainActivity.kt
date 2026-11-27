package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthScreen
import com.example.auth.signOut
import com.example.data.KikiMessagingAndAdminRepository
import com.example.data.KikiSocialRepository
import com.example.data.ThemePreferences
import com.example.model.FriendshipStatus
import com.example.model.NotificationType
import com.example.model.Post
import com.example.model.ReportTargetType
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.CommentsBottomSheet
import com.example.ui.components.CreatePostDialog
import com.example.ui.components.CreateStoryDialog
import com.example.ui.components.KikiBottomBar
import com.example.ui.components.KikiMainTab
import com.example.ui.components.KikiNavRail
import com.example.ui.components.KikiTopBar
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.FriendsScreen
import com.example.ui.screens.HomeFeedScreen
import com.example.ui.screens.MessagingScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VideosScreen
import com.example.ui.theme.KikiTheme
import com.example.viewmodel.KikiViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val themePrefs = remember(context) { ThemePreferences(context.applicationContext) }
            val darkTheme by themePrefs.darkModeFlow.collectAsStateWithLifecycle(initialValue = false)
            val scope = rememberCoroutineScope()

            KikiTheme(darkTheme = darkTheme) {
                KikiRootApp(
                    darkTheme = darkTheme,
                    onToggleDarkTheme = { enabled ->
                        scope.launch { themePrefs.setDarkMode(enabled) }
                    }
                )
            }
        }
    }
}

private enum class OverlayRoute { NONE, SEARCH, NOTIFICATIONS, SETTINGS, ADMIN }

@Composable
fun KikiRootApp(
    darkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            darkTheme = darkTheme,
            onToggleDarkTheme = onToggleDarkTheme,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        key(user.uid) {
            KikiAuthenticatedShell(
                currentUser = user,
                darkTheme = darkTheme
            )
        }
    }
}

@Composable
private fun KikiAuthenticatedShell(
    currentUser: FirebaseUser,
    darkTheme: Boolean
) {
    val uid = currentUser.uid
    val viewModel: KikiViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val dbId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val socialRepo = KikiSocialRepository(db)
                val msgAdminRepo = KikiMessagingAndAdminRepository(db, socialRepo)
                val themePrefs = ThemePreferences(app)
                KikiViewModel(socialRepo, msgAdminRepo, themePrefs, uid, currentUser)
            }
        }
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val myProfileState by viewModel.myProfile.collectAsStateWithLifecycle()
    val privateSettingsState by viewModel.privateSettings.collectAsStateWithLifecycle()
    val usersState by viewModel.activeUsers.collectAsStateWithLifecycle()
    val postsState by viewModel.feedPosts.collectAsStateWithLifecycle()
    val storiesState by viewModel.stories.collectAsStateWithLifecycle()
    val friendshipsState by viewModel.friendships.collectAsStateWithLifecycle()
    val followsState by viewModel.follows.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversations.collectAsStateWithLifecycle()
    val messagesState by viewModel.activeMessages.collectAsStateWithLifecycle()
    val notificationsState by viewModel.notifications.collectAsStateWithLifecycle()
    val commentsState by viewModel.activeComments.collectAsStateWithLifecycle()
    val likedPostIds by viewModel.likedPostIds.collectAsStateWithLifecycle()
    val activeConvId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val adminReportsState by viewModel.adminReports.collectAsStateWithLifecycle()
    val adminUsersState by viewModel.adminAllUsers.collectAsStateWithLifecycle()
    val adminPostsState by viewModel.adminAllPosts.collectAsStateWithLifecycle()

    val myProfile = (myProfileState as? UiState.Success)?.data
    val privateSettings = (privateSettingsState as? UiState.Success)?.data
    val allUsers = (usersState as? UiState.Success)?.data.orEmpty()
    val allPosts = (postsState as? UiState.Success)?.data.orEmpty()
    val friendships = (friendshipsState as? UiState.Success)?.data.orEmpty()
    val follows = (followsState as? UiState.Success)?.data.orEmpty()
    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()

    val blockedUserIds = remember(privateSettings) { privateSettings?.blockedUserIds.orEmpty().toSet() }
    val friendIds = remember(friendships, uid) {
        friendships.filter { it.parsedStatus == FriendshipStatus.ACCEPTED }
            .mapNotNull { f -> f.participants.firstOrNull { it != uid } }
            .toSet()
    }
    val unreadNotifications = remember(notifications) { notifications.count { !it.read } }
    val unreadMessageNotifs = remember(notifications) {
        notifications.count { !it.read && it.parsedType == NotificationType.MESSAGE }
    }

    var selectedTab by remember { mutableStateOf(KikiMainTab.FEED) }
    var overlayRoute by remember { mutableStateOf(OverlayRoute.NONE) }
    var inspectedUserId by remember { mutableStateOf<String?>(null) }
    var showCreatePost by remember { mutableStateOf(false) }
    var createPostVideoOnly by remember { mutableStateOf(false) }
    var showCreateStory by remember { mutableStateOf(false) }
    var activeCommentPost by remember { mutableStateOf<Post?>(null) }

    if (showCreatePost) {
        CreatePostDialog(
            initialVideoOnly = createPostVideoOnly,
            onPublish = { content, mediaType, mediaData, thumb, duration, visibility ->
                viewModel.createPost(content, mediaType, mediaData, thumb, duration, visibility)
                showCreatePost = false
            },
            onDismiss = { showCreatePost = false }
        )
    }

    if (showCreateStory) {
        CreateStoryDialog(
            onPublishStory = { mediaType, mediaData, thumb, caption ->
                viewModel.createStory(mediaType, mediaData, thumb, caption)
                showCreateStory = false
            },
            onDismiss = { showCreateStory = false }
        )
    }

    activeCommentPost?.let { post ->
        CommentsBottomSheet(
            post = post,
            commentsState = commentsState,
            onSendComment = { text -> viewModel.addComment(post, text) },
            onDismiss = {
                viewModel.openComments(null)
                activeCommentPost = null
            }
        )
    }

    val openUserProfile: (String) -> Unit = { targetUid ->
        overlayRoute = OverlayRoute.NONE
        if (targetUid == uid) {
            inspectedUserId = null
            selectedTab = KikiMainTab.PROFILE
        } else {
            inspectedUserId = targetUid
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (overlayRoute == OverlayRoute.NONE && inspectedUserId == null) {
                    val title = when (selectedTab) {
                        KikiMainTab.FEED -> "Kiki Social"
                        KikiMainTab.FRIENDS -> "Amis"
                        KikiMainTab.VIDEOS -> "Vidéos"
                        KikiMainTab.MESSAGES -> "Messages"
                        KikiMainTab.PROFILE -> "Profil"
                    }
                    KikiTopBar(
                        title = title,
                        darkTheme = darkTheme,
                        isAdmin = isAdmin,
                        unreadNotifications = unreadNotifications,
                        onToggleDarkTheme = { viewModel.toggleDarkTheme(it) },
                        onOpenSearch = { overlayRoute = OverlayRoute.SEARCH },
                        onOpenNotifications = { overlayRoute = OverlayRoute.NOTIFICATIONS },
                        onOpenSettings = { overlayRoute = OverlayRoute.SETTINGS },
                        onOpenAdmin = { overlayRoute = OverlayRoute.ADMIN }
                    )
                }
            },
            bottomBar = {
                if (!isExpanded && overlayRoute == OverlayRoute.NONE && inspectedUserId == null) {
                    KikiBottomBar(
                        selectedTab = selectedTab,
                        unreadMessages = unreadMessageNotifs,
                        onSelectTab = {
                            inspectedUserId = null
                            selectedTab = it
                        }
                    )
                }
            },
            floatingActionButton = {
                if (overlayRoute == OverlayRoute.NONE && inspectedUserId == null && selectedTab == KikiMainTab.FEED) {
                    FloatingActionButton(
                        onClick = {
                            createPostVideoOnly = false
                            showCreatePost = true
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("create_post_fab")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Nouvelle publication")
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpanded && overlayRoute == OverlayRoute.NONE && inspectedUserId == null) {
                    KikiNavRail(
                        selectedTab = selectedTab,
                        unreadMessages = unreadMessageNotifs,
                        onSelectTab = {
                            inspectedUserId = null
                            selectedTab = it
                        }
                    )
                }

                Box(modifier = Modifier.weight(1f)) {
                    when {
                        overlayRoute == OverlayRoute.SEARCH -> {
                            SearchScreen(
                                currentUserId = uid,
                                users = allUsers,
                                posts = allPosts,
                                follows = follows,
                                likedPostIds = likedPostIds,
                                blockedUserIds = blockedUserIds,
                                onBack = { overlayRoute = OverlayRoute.NONE },
                                onOpenProfile = openUserProfile,
                                onToggleFollow = { targetId, following -> viewModel.toggleFollow(targetId, following) },
                                onSendFriendRequest = { viewModel.sendFriendRequest(it) },
                                onLikeClick = { viewModel.toggleLike(it) },
                                onCommentClick = {
                                    activeCommentPost = it
                                    viewModel.openComments(it.id)
                                },
                                onShareClick = { viewModel.sharePost(it.id) },
                                onDeletePost = { viewModel.deletePost(it.id) },
                                onReportPost = { post, reason ->
                                    viewModel.reportContent(ReportTargetType.POST, post.id, post.authorId, reason)
                                },
                                onPostViewed = { viewModel.registerPostView(it.id) }
                            )
                        }
                        overlayRoute == OverlayRoute.NOTIFICATIONS -> {
                            NotificationsScreen(
                                currentUserId = uid,
                                notificationsState = notificationsState,
                                friendships = friendships,
                                users = allUsers,
                                onBack = { overlayRoute = OverlayRoute.NONE },
                                onAcceptFriendRequest = { viewModel.acceptFriendRequest(it) },
                                onDeclineFriendRequest = { viewModel.removeFriendship(it) },
                                onNotificationClick = { notif ->
                                    viewModel.markNotificationRead(notif.id)
                                    overlayRoute = OverlayRoute.NONE
                                    when (notif.parsedType) {
                                        NotificationType.MESSAGE -> {
                                            viewModel.setActiveConversation(notif.targetId)
                                            selectedTab = KikiMainTab.MESSAGES
                                        }
                                        NotificationType.FRIEND_REQUEST,
                                        NotificationType.FRIEND_ACCEPT,
                                        NotificationType.FOLLOW -> openUserProfile(notif.actorId)
                                        else -> selectedTab = KikiMainTab.FEED
                                    }
                                }
                            )
                        }
                        overlayRoute == OverlayRoute.SETTINGS -> {
                            SettingsScreen(
                                profile = myProfile,
                                privateSettings = privateSettings,
                                allUsers = allUsers,
                                darkTheme = darkTheme,
                                onToggleDarkTheme = { viewModel.toggleDarkTheme(it) },
                                onToggleNotifications = { viewModel.toggleNotificationsEnabled(it) },
                                onEditProfile = { f, l, u, b, p, av, cov ->
                                    viewModel.updateProfile(f, l, u, b, p, av, cov)
                                },
                                onUnblockUser = { viewModel.toggleBlockUser(it) },
                                onDeleteAccount = {
                                    viewModel.deleteAccountAndSignOut {
                                        signOut(credentialManager, scope)
                                    }
                                },
                                onSignOut = { signOut(credentialManager, scope) },
                                onBack = { overlayRoute = OverlayRoute.NONE }
                            )
                        }
                        overlayRoute == OverlayRoute.ADMIN -> {
                            AdminDashboardScreen(
                                reportsState = adminReportsState,
                                usersState = adminUsersState,
                                postsState = adminPostsState,
                                onToggleUserBlocked = { targetId, blocked ->
                                    viewModel.adminToggleUserBlock(targetId, blocked)
                                },
                                onTogglePostHidden = { postId, hidden ->
                                    viewModel.adminTogglePostHidden(postId, hidden)
                                },
                                onDeletePost = { viewModel.adminDeletePost(it) },
                                onResolveReport = { id, status -> viewModel.adminResolveReport(id, status) },
                                onBack = { overlayRoute = OverlayRoute.NONE }
                            )
                        }
                        inspectedUserId != null -> {
                            val targetUser = allUsers.firstOrNull { it.userId == inspectedUserId }
                                ?: UserProfile(userId = inspectedUserId!!, displayName = "Membre Kiki", username = "kiki")
                            ProfileScreen(
                                profile = targetUser,
                                isOwnProfile = targetUser.userId == uid,
                                currentUserId = uid,
                                allUsers = allUsers,
                                posts = allPosts,
                                likedPostIds = likedPostIds,
                                friendships = friendships,
                                follows = follows,
                                blockedUserIds = blockedUserIds,
                                onBackClick = { inspectedUserId = null },
                                onUpdateProfile = { f, l, u, b, p, av, cov ->
                                    viewModel.updateProfile(f, l, u, b, p, av, cov)
                                },
                                onSendFriendRequest = { viewModel.sendFriendRequest(it) },
                                onAcceptFriendRequest = { viewModel.acceptFriendRequest(it) },
                                onRemoveFriendship = { viewModel.removeFriendship(it) },
                                onToggleFollow = { targetId, following -> viewModel.toggleFollow(targetId, following) },
                                onMessageUser = { user ->
                                    viewModel.openConversationWith(user) {
                                        inspectedUserId = null
                                        selectedTab = KikiMainTab.MESSAGES
                                    }
                                },
                                onToggleBlock = { viewModel.toggleBlockUser(it) },
                                onLikeClick = { viewModel.toggleLike(it) },
                                onCommentClick = {
                                    activeCommentPost = it
                                    viewModel.openComments(it.id)
                                },
                                onShareClick = { viewModel.sharePost(it.id) },
                                onDeletePost = { viewModel.deletePost(it.id) },
                                onReportPost = { post, reason ->
                                    viewModel.reportContent(ReportTargetType.POST, post.id, post.authorId, reason)
                                },
                                onPostViewed = { viewModel.registerPostView(it.id) },
                                onOpenOtherProfile = openUserProfile
                            )
                        }
                        selectedTab == KikiMainTab.FEED -> {
                            HomeFeedScreen(
                                currentUserId = uid,
                                myProfile = myProfile,
                                storiesState = storiesState,
                                postsState = postsState,
                                likedPostIds = likedPostIds,
                                blockedUserIds = blockedUserIds,
                                friendIds = friendIds,
                                onSyncLikeState = { viewModel.syncLikeState(it) },
                                onOpenCreatePost = {
                                    createPostVideoOnly = false
                                    showCreatePost = true
                                },
                                onOpenCreateStory = { showCreateStory = true },
                                onAuthorClick = openUserProfile,
                                onLikeClick = { viewModel.toggleLike(it) },
                                onCommentClick = {
                                    activeCommentPost = it
                                    viewModel.openComments(it.id)
                                },
                                onShareClick = { viewModel.sharePost(it.id) },
                                onDeletePost = { viewModel.deletePost(it.id) },
                                onReportPost = { post, reason ->
                                    viewModel.reportContent(ReportTargetType.POST, post.id, post.authorId, reason)
                                },
                                onPostViewed = { viewModel.registerPostView(it.id) }
                            )
                        }
                        selectedTab == KikiMainTab.FRIENDS -> {
                            FriendsScreen(
                                currentUserId = uid,
                                users = allUsers,
                                friendships = friendships,
                                follows = follows,
                                blockedUserIds = blockedUserIds,
                                onOpenProfile = openUserProfile,
                                onSendFriendRequest = { viewModel.sendFriendRequest(it) },
                                onAcceptFriendRequest = { viewModel.acceptFriendRequest(it) },
                                onRemoveFriendship = { viewModel.removeFriendship(it) },
                                onToggleFollow = { targetId, following -> viewModel.toggleFollow(targetId, following) }
                            )
                        }
                        selectedTab == KikiMainTab.VIDEOS -> {
                            VideosScreen(
                                currentUserId = uid,
                                postsState = postsState,
                                likedPostIds = likedPostIds,
                                blockedUserIds = blockedUserIds,
                                onSyncLikeState = { viewModel.syncLikeState(it) },
                                onOpenPublishVideo = {
                                    createPostVideoOnly = true
                                    showCreatePost = true
                                },
                                onAuthorClick = openUserProfile,
                                onLikeClick = { viewModel.toggleLike(it) },
                                onCommentClick = {
                                    activeCommentPost = it
                                    viewModel.openComments(it.id)
                                },
                                onShareClick = { viewModel.sharePost(it.id) },
                                onDeletePost = { viewModel.deletePost(it.id) },
                                onReportPost = { post, reason ->
                                    viewModel.reportContent(ReportTargetType.POST, post.id, post.authorId, reason)
                                },
                                onPostViewed = { viewModel.registerPostView(it.id) }
                            )
                        }
                        selectedTab == KikiMainTab.MESSAGES -> {
                            MessagingScreen(
                                currentUserId = uid,
                                conversationsState = conversationsState,
                                activeConversationId = activeConvId,
                                messagesState = messagesState,
                                allUsers = allUsers,
                                blockedUserIds = blockedUserIds,
                                onSelectConversation = { viewModel.setActiveConversation(it) },
                                onStartConversationWith = { user ->
                                    viewModel.openConversationWith(user) {}
                                },
                                onSendMessage = { convId, participants, text, mediaType, mediaData, thumb ->
                                    viewModel.sendMessage(convId, participants, text, mediaType, mediaData, thumb)
                                }
                            )
                        }
                        selectedTab == KikiMainTab.PROFILE -> {
                            val profile = myProfile ?: UserProfile(
                                userId = uid,
                                displayName = currentUser.displayName ?: "Utilisateur Kiki",
                                username = "kiki_${uid.take(4).lowercase()}"
                            )
                            ProfileScreen(
                                profile = profile,
                                isOwnProfile = true,
                                currentUserId = uid,
                                allUsers = allUsers,
                                posts = allPosts,
                                likedPostIds = likedPostIds,
                                friendships = friendships,
                                follows = follows,
                                blockedUserIds = blockedUserIds,
                                onUpdateProfile = { f, l, u, b, p, av, cov ->
                                    viewModel.updateProfile(f, l, u, b, p, av, cov)
                                },
                                onSendFriendRequest = {},
                                onAcceptFriendRequest = {},
                                onRemoveFriendship = {},
                                onToggleFollow = { _, _ -> },
                                onMessageUser = {},
                                onToggleBlock = {},
                                onLikeClick = { viewModel.toggleLike(it) },
                                onCommentClick = {
                                    activeCommentPost = it
                                    viewModel.openComments(it.id)
                                },
                                onShareClick = { viewModel.sharePost(it.id) },
                                onDeletePost = { viewModel.deletePost(it.id) },
                                onReportPost = { _, _ -> },
                                onPostViewed = { viewModel.registerPostView(it.id) },
                                onOpenOtherProfile = openUserProfile
                            )
                        }
                    }
                }
            }
        }
    }
}
