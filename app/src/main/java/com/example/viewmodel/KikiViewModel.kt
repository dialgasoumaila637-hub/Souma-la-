package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.KikiMessagingAndAdminRepository
import com.example.data.KikiSocialRepository
import com.example.data.ThemePreferences
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.Follow
import com.example.model.Friendship
import com.example.model.MediaType
import com.example.model.NotificationItem
import com.example.model.Post
import com.example.model.PostComment
import com.example.model.PostVisibility
import com.example.model.PrivateSettings
import com.example.model.Report
import com.example.model.ReportStatus
import com.example.model.ReportTargetType
import com.example.model.Story
import com.example.model.UiState
import com.example.model.UserProfile
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class KikiViewModel(
    private val socialRepo: KikiSocialRepository,
    private val msgAdminRepo: KikiMessagingAndAdminRepository,
    private val themePrefs: ThemePreferences,
    val currentUserId: String,
    private val currentUser: FirebaseUser?
) : ViewModel() {

    private fun <T> Flow<T>.toUiState(tag: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w(TAG, "Stream error [$tag]", root)
                emit(UiState.Error(root.message ?: "Erreur Cloud Firestore"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _likedPostIds = MutableStateFlow<Set<String>>(emptySet())
    val likedPostIds: StateFlow<Set<String>> = _likedPostIds.asStateFlow()

    private val _activeCommentPostId = MutableStateFlow<String?>(null)
    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    val darkTheme: StateFlow<Boolean> = themePrefs.darkModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    val myProfile: StateFlow<UiState<UserProfile?>> =
        socialRepo.observeMyProfile(currentUserId).toUiState("myProfile")

    val privateSettings: StateFlow<UiState<PrivateSettings?>> =
        socialRepo.observePrivateSettings(currentUserId).toUiState("privateSettings")

    val activeUsers: StateFlow<UiState<List<UserProfile>>> =
        socialRepo.observeActiveUsers(currentUserId).toUiState("activeUsers")

    val feedPosts: StateFlow<UiState<List<Post>>> =
        socialRepo.observeFeedPosts(currentUserId).toUiState("feedPosts")

    val stories: StateFlow<UiState<List<Story>>> =
        socialRepo.observeActiveStories(currentUserId).toUiState("stories")

    val friendships: StateFlow<UiState<List<Friendship>>> =
        socialRepo.observeFriendships(currentUserId).toUiState("friendships")

    val follows: StateFlow<UiState<List<Follow>>> =
        socialRepo.observeActiveFollows(currentUserId).toUiState("follows")

    val conversations: StateFlow<UiState<List<Conversation>>> =
        msgAdminRepo.observeConversations(currentUserId).toUiState("conversations")

    val notifications: StateFlow<UiState<List<NotificationItem>>> =
        msgAdminRepo.observeNotifications(currentUserId).toUiState("notifications")

    val activeComments: StateFlow<UiState<List<PostComment>>> =
        _activeCommentPostId.flatMapLatest { postId ->
            if (postId.isNullOrBlank()) flowOf(emptyList())
            else socialRepo.observeComments(currentUserId, postId)
        }.toUiState("comments")

    val activeMessages: StateFlow<UiState<List<ChatMessage>>> =
        _activeConversationId.flatMapLatest { convId ->
            if (convId.isNullOrBlank()) flowOf(emptyList())
            else msgAdminRepo.observeMessages(currentUserId, convId)
        }.toUiState("messages")

    val adminReports: StateFlow<UiState<List<Report>>> =
        _isAdmin.flatMapLatest { admin ->
            if (!admin) flowOf(emptyList())
            else msgAdminRepo.observeAdminReports(currentUserId)
        }.toUiState("adminReports")

    val adminAllUsers: StateFlow<UiState<List<UserProfile>>> =
        _isAdmin.flatMapLatest { admin ->
            if (!admin) flowOf(emptyList())
            else msgAdminRepo.observeAdminAllUsers(currentUserId)
        }.toUiState("adminAllUsers")

    val adminAllPosts: StateFlow<UiState<List<Post>>> =
        _isAdmin.flatMapLatest { admin ->
            if (!admin) flowOf(emptyList())
            else msgAdminRepo.observeAdminAllPosts(currentUserId)
        }.toUiState("adminAllPosts")

    init {
        viewModelScope.launch {
            currentUser?.let { user ->
                socialRepo.ensureUserProfile(user)
                _isAdmin.value = msgAdminRepo.checkIsAdmin(
                    uid = user.uid,
                    email = user.email,
                    emailVerified = user.isEmailVerified
                )
            }
        }
    }

    fun toggleDarkTheme(enabled: Boolean) {
        viewModelScope.launch {
            themePrefs.setDarkMode(enabled)
            socialRepo.updatePrivateSettings(darkTheme = enabled)
        }
    }

    fun toggleNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            socialRepo.updatePrivateSettings(notificationsEnabled = enabled)
                .onFailure { _snackbarEvents.tryEmit(it.localizedMessage ?: "Erreur de mise à jour") }
        }
    }

    fun updateProfile(
        firstName: String,
        lastName: String,
        username: String,
        bio: String,
        privateAccount: Boolean,
        avatarData: String?,
        coverData: String?
    ) {
        viewModelScope.launch {
            socialRepo.updateUserProfile(
                firstName, lastName, username, bio, privateAccount, avatarData, coverData
            ).onSuccess {
                _snackbarEvents.tryEmit("Profil mis à jour.")
            }.onFailure {
                _snackbarEvents.tryEmit(it.localizedMessage ?: "Échec de la mise à jour")
            }
        }
    }

    fun createPost(
        content: String,
        mediaType: MediaType,
        mediaData: String?,
        videoThumbnailData: String?,
        videoDurationMs: Long,
        visibility: PostVisibility
    ) {
        val actor = (myProfile.value as? UiState.Success)?.data ?: UserProfile(
            userId = currentUserId,
            displayName = currentUser?.displayName ?: "Utilisateur Kiki"
        )
        viewModelScope.launch {
            socialRepo.createPost(actor, content, mediaType, mediaData, videoThumbnailData, videoDurationMs, visibility)
                .onSuccess { _snackbarEvents.tryEmit("Publication partagée !") }
                .onFailure { _snackbarEvents.tryEmit(it.localizedMessage ?: "Impossible de publier") }
        }
    }

    fun deletePost(postId: String) {
        viewModelScope.launch {
            socialRepo.deletePost(postId)
                .onSuccess { _snackbarEvents.tryEmit("Publication supprimée.") }
                .onFailure { _snackbarEvents.tryEmit(it.localizedMessage ?: "Suppression impossible") }
        }
    }

    fun syncLikeState(postId: String) {
        viewModelScope.launch {
            if (socialRepo.hasUserLikedPost(postId)) {
                _likedPostIds.value = _likedPostIds.value + postId
            }
        }
    }

    fun toggleLike(post: Post) {
        val actor = (myProfile.value as? UiState.Success)?.data ?: UserProfile(
            userId = currentUserId,
            displayName = currentUser?.displayName ?: "Utilisateur Kiki"
        )
        viewModelScope.launch {
            val currentlyLiked = _likedPostIds.value.contains(post.id) || socialRepo.hasUserLikedPost(post.id)
            if (currentlyLiked) {
                _likedPostIds.value = _likedPostIds.value - post.id
            } else {
                _likedPostIds.value = _likedPostIds.value + post.id
            }
            socialRepo.toggleLike(post, actor, currentlyLiked).onFailure {
                // Revert optimistic state on error
                _likedPostIds.value = if (currentlyLiked) _likedPostIds.value + post.id else _likedPostIds.value - post.id
                _snackbarEvents.tryEmit(it.localizedMessage ?: "Action impossible")
            }
        }
    }

    fun openComments(postId: String?) {
        _activeCommentPostId.value = postId
    }

    fun addComment(post: Post, text: String) {
        val actor = (myProfile.value as? UiState.Success)?.data ?: UserProfile(
            userId = currentUserId,
            displayName = currentUser?.displayName ?: "Utilisateur Kiki"
        )
        viewModelScope.launch {
            socialRepo.addComment(post, actor, text)
                .onFailure { _snackbarEvents.tryEmit(it.localizedMessage ?: "Commentaire impossible") }
        }
    }

    fun sharePost(postId: String) {
        viewModelScope.launch {
            socialRepo.incrementShare(postId)
                .onSuccess { _snackbarEvents.tryEmit("Publication partagée !") }
        }
    }

    fun registerPostView(postId: String) {
        viewModelScope.launch {
            socialRepo.incrementView(postId)
        }
    }

    fun createStory(
        mediaType: MediaType,
        mediaData: String,
        videoThumbnailData: String?,
        caption: String?
    ) {
        val actor = (myProfile.value as? UiState.Success)?.data ?: UserProfile(
            userId = currentUserId,
            displayName = currentUser?.displayName ?: "Utilisateur Kiki"
        )
        viewModelScope.launch {
            socialRepo.createStory(actor, mediaType, mediaData, videoThumbnailData, caption)
                .onSuccess { _snackbarEvents.tryEmit("Story publiée pour 24h !") }
                .onFailure { _snackbarEvents.tryEmit(it.localizedMessage ?: "Impossible de publier la story") }
        }
    }

    fun sendFriendRequest(targetUserId: String) {
        val actor = (myProfile.value as? UiState.Success)?.data ?: UserProfile(
            userId = currentUserId,
            displayName = currentUser?.displayName ?: "Utilisateur Kiki"
        )
        viewModelScope.launch {
            socialRepo.sendFriendRequest(actor, targetUserId)
                .onSuccess { _snackbarEvents.tryEmit("Demande d'amitié envoyée.") }
                .onFailure { _snackbarEvents.tryEmit(it.localizedMessage ?: "Action impossible") }
        }
    }

    fun acceptFriendRequest(friendship: Friendship) {
        val actor = (myProfile.value as? UiState.Success)?.data ?: UserProfile(
            userId = currentUserId,
            displayName = currentUser?.displayName ?: "Utilisateur Kiki"
        )
        viewModelScope.launch {
            socialRepo.acceptFriendRequest(actor, friendship)
                .onSuccess { _snackbarEvents.tryEmit("Demande acceptée !") }
                .onFailure { _snackbarEvents.tryEmit(it.localizedMessage ?: "Action impossible") }
        }
    }

    fun removeFriendship(pairId: String) {
        viewModelScope.launch {
            socialRepo.removeFriendship(pairId)
                .onSuccess { _snackbarEvents.tryEmit("Relation supprimée.") }
        }
    }

    fun toggleFollow(targetUserId: String, currentlyFollowing: Boolean) {
        val actor = (myProfile.value as? UiState.Success)?.data ?: UserProfile(
            userId = currentUserId,
            displayName = currentUser?.displayName ?: "Utilisateur Kiki"
        )
        viewModelScope.launch {
            if (currentlyFollowing) {
                socialRepo.unfollowUser(targetUserId)
            } else {
                socialRepo.followUser(actor, targetUserId)
            }.onFailure {
                _snackbarEvents.tryEmit(it.localizedMessage ?: "Action impossible")
            }
        }
    }

    fun toggleBlockUser(targetUserId: String) {
        val currentBlocked = (privateSettings.value as? UiState.Success)?.data?.blockedUserIds.orEmpty()
        val updated = if (targetUserId in currentBlocked) {
            currentBlocked - targetUserId
        } else {
            currentBlocked + targetUserId
        }
        viewModelScope.launch {
            socialRepo.updatePrivateSettings(blockedUserIds = updated)
                .onSuccess {
                    val msg = if (targetUserId in updated) "Utilisateur bloqué." else "Utilisateur débloqué."
                    _snackbarEvents.tryEmit(msg)
                }
        }
    }

    fun openConversationWith(otherUser: UserProfile, onReady: (String) -> Unit) {
        val me = (myProfile.value as? UiState.Success)?.data ?: UserProfile(
            userId = currentUserId,
            displayName = currentUser?.displayName ?: "Utilisateur Kiki"
        )
        viewModelScope.launch {
            msgAdminRepo.getOrCreateConversation(me, otherUser)
                .onSuccess { convId ->
                    _activeConversationId.value = convId
                    onReady(convId)
                }
                .onFailure { _snackbarEvents.tryEmit(it.localizedMessage ?: "Conversation impossible") }
        }
    }

    fun setActiveConversation(conversationId: String?) {
        _activeConversationId.value = conversationId
    }

    fun sendMessage(
        conversationId: String,
        participantIds: List<String>,
        text: String,
        mediaType: MediaType,
        mediaData: String?,
        videoThumbnailData: String?
    ) {
        val sender = (myProfile.value as? UiState.Success)?.data ?: UserProfile(
            userId = currentUserId,
            displayName = currentUser?.displayName ?: "Utilisateur Kiki"
        )
        viewModelScope.launch {
            msgAdminRepo.sendMessage(conversationId, participantIds, sender, text, mediaType, mediaData, videoThumbnailData)
                .onFailure { _snackbarEvents.tryEmit(it.localizedMessage ?: "Envoi impossible") }
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            msgAdminRepo.markNotificationRead(notificationId)
        }
    }

    fun reportContent(targetType: ReportTargetType, targetId: String, targetAuthorId: String?, reason: String) {
        viewModelScope.launch {
            msgAdminRepo.createReport(targetType, targetId, targetAuthorId, reason)
                .onSuccess { _snackbarEvents.tryEmit("Signalement envoyé à la modération.") }
                .onFailure { _snackbarEvents.tryEmit(it.localizedMessage ?: "Signalement impossible") }
        }
    }

    fun adminToggleUserBlock(targetUserId: String, blocked: Boolean) {
        viewModelScope.launch {
            msgAdminRepo.adminSetUserBlocked(targetUserId, blocked)
                .onSuccess {
                    _snackbarEvents.tryEmit(if (blocked) "Compte bloqué." else "Compte débloqué.")
                }
        }
    }

    fun adminTogglePostHidden(postId: String, hidden: Boolean) {
        viewModelScope.launch {
            msgAdminRepo.adminSetPostHidden(postId, hidden)
                .onSuccess {
                    _snackbarEvents.tryEmit(if (hidden) "Publication masquée." else "Publication restaurée.")
                }
        }
    }

    fun adminDeletePost(postId: String) {
        viewModelScope.launch {
            msgAdminRepo.adminDeletePost(postId)
                .onSuccess { _snackbarEvents.tryEmit("Publication supprimée définitivement.") }
        }
    }

    fun adminResolveReport(reportId: String, status: ReportStatus) {
        viewModelScope.launch {
            msgAdminRepo.adminResolveReport(reportId, status)
                .onSuccess { _snackbarEvents.tryEmit("Signalement traité.") }
        }
    }

    fun deleteAccountAndSignOut(onDeleted: () -> Unit) {
        viewModelScope.launch {
            socialRepo.deleteOwnAccountData()
                .onSuccess { onDeleted() }
                .onFailure { _snackbarEvents.tryEmit(it.localizedMessage ?: "Suppression impossible") }
        }
    }

    private companion object {
        const val TAG = "KikiViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
