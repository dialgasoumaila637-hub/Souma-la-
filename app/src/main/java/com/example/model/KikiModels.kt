package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class MediaType { NONE, IMAGE, VIDEO }
enum class PostVisibility { PUBLIC, FRIENDS }
enum class FriendshipStatus { PENDING, ACCEPTED }
enum class NotificationType { LIKE, COMMENT, FRIEND_REQUEST, FRIEND_ACCEPT, FOLLOW, MESSAGE }
enum class ReportTargetType { POST, USER }
enum class ReportStatus { OPEN, RESOLVED, DISMISSED }

inline fun <reified T : Enum<T>> safeEnumValue(raw: String?, default: T): T {
    if (raw.isNullOrBlank()) return default
    return enumValues<T>().firstOrNull { it.name == raw } ?: default
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val displayName: String = "",
    val username: String = "",
    val bio: String = "",
    val avatarData: String? = null,
    val coverData: String? = null,
    val privateAccount: Boolean = false,
    val blocked: Boolean = false,
    val role: String = "user",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PrivateSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String? = null,
    val darkTheme: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val blockedUserIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Post(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatar: String? = null,
    val content: String = "",
    val mediaType: String = MediaType.NONE.name,
    val mediaData: String? = null,
    val videoThumbnailData: String? = null,
    val videoDurationMs: Long = 0L,
    val visibility: String = PostVisibility.PUBLIC.name,
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val sharesCount: Long = 0L,
    val viewsCount: Long = 0L,
    val hiddenByAdmin: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedMediaType: MediaType get() = safeEnumValue(mediaType, MediaType.NONE)
    val parsedVisibility: PostVisibility get() = safeEnumValue(visibility, PostVisibility.PUBLIC)
}

@Keep
@IgnoreExtraProperties
data class PostComment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatar: String? = null,
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Story(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatar: String? = null,
    val mediaType: String = MediaType.IMAGE.name,
    val mediaData: String = "",
    val videoThumbnailData: String? = null,
    val caption: String? = null,
    val active: Boolean = true,
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedMediaType: MediaType get() = safeEnumValue(mediaType, MediaType.IMAGE)
    fun isCurrentlyLive(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!active) return false
        val exp = expiresAt?.toDate()?.time ?: return true
        return exp > nowMillis
    }
}

@Keep
@IgnoreExtraProperties
data class Friendship(
    @DocumentId val id: String = "",
    val requesterId: String = "",
    val receiverId: String = "",
    val participants: List<String> = emptyList(),
    val status: String = FriendshipStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: FriendshipStatus get() = safeEnumValue(status, FriendshipStatus.PENDING)
}

@Keep
@IgnoreExtraProperties
data class Follow(
    @DocumentId val id: String = "",
    val followerId: String = "",
    val followedId: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val participantAvatars: Map<String, String> = emptyMap(),
    val lastMessage: String = "",
    val lastSenderId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val participantIds: List<String> = emptyList(),
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val mediaType: String = MediaType.NONE.name,
    val mediaData: String? = null,
    val videoThumbnailData: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedMediaType: MediaType get() = safeEnumValue(mediaType, MediaType.NONE)
}

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val recipientId: String = "",
    val actorId: String = "",
    val actorName: String = "",
    val actorAvatar: String? = null,
    val type: String = NotificationType.LIKE.name,
    val title: String = "",
    val body: String = "",
    val targetId: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedType: NotificationType get() = safeEnumValue(type, NotificationType.LIKE)
}

@Keep
@IgnoreExtraProperties
data class Report(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetType: String = ReportTargetType.POST.name,
    val targetId: String = "",
    val targetAuthorId: String? = null,
    val reason: String = "",
    val status: String = ReportStatus.OPEN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedTargetType: ReportTargetType get() = safeEnumValue(targetType, ReportTargetType.POST)
    val parsedStatus: ReportStatus get() = safeEnumValue(status, ReportStatus.OPEN)
}
