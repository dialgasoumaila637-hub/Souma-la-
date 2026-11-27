package com.example.data

import android.content.Context
import com.example.R
import com.example.model.Follow
import com.example.model.Friendship
import com.example.model.FriendshipStatus
import com.example.model.MediaType
import com.example.model.NotificationType
import com.example.model.Post
import com.example.model.PostComment
import com.example.model.PostVisibility
import com.example.model.PrivateSettings
import com.example.model.Story
import com.example.model.UserProfile
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

class KikiSocialRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Connexion Google requise.")
    }

    private fun <T> Flow<T>.logFirestoreErrors(uid: String, op: OperationType, path: String): Flow<T> =
        catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val ex = fsErr ?: (error as? Exception)
            if (ex != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(ex, op, path)
            }
            throw error
        }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val userPath = "users/$uid"
        val privatePath = "users/$uid/private/account"
        return try {
            val userRef = db.document(userPath)
            val snap = userRef.get().await()
            if (!snap.exists()) {
                val rawName = user.displayName?.trim().orEmpty().ifBlank { "Utilisateur Kiki" }
                val parts = rawName.split(" ").filter { it.isNotBlank() }
                val first = parts.firstOrNull()?.take(60) ?: "Kiki"
                val last = parts.drop(1).joinToString(" ").take(60)
                val baseUsername = rawName.lowercase()
                    .replace(Regex("[^a-z0-9_]"), "")
                    .ifBlank { "kiki" }
                    .take(24) + "_" + uid.take(4).lowercase()
                val avatarUrl = user.photoUrl?.toString()?.take(350000)

                val profileMap = mapOf(
                    "userId" to uid,
                    "firstName" to first,
                    "lastName" to last,
                    "displayName" to rawName.take(80),
                    "username" to baseUsername.take(40),
                    "bio" to "Nouveau membre sur Kiki",
                    "avatarData" to avatarUrl,
                    "privateAccount" to false,
                    "blocked" to false,
                    "role" to "user",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                userRef.set(profileMap).await()
            }

            val privRef = db.document(privatePath)
            val privSnap = privRef.get().await()
            if (!privSnap.exists()) {
                val privMap = mapOf(
                    "userId" to uid,
                    "email" to user.email?.take(120),
                    "darkTheme" to false,
                    "notificationsEnabled" to true,
                    "blockedUserIds" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                privRef.set(privMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    fun observeMyProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("users").document(uid).snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.GET, "users/$uid")
        )
    }

    fun observePrivateSettings(uid: String): Flow<PrivateSettings?> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("users").document(uid).collection("private").document("account").snapshots()
                .map { it.toObject(PrivateSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.GET, "users/$uid/private/account")
        )
    }

    fun observeActiveUsers(uid: String): Flow<List<UserProfile>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("users")
                .whereEqualTo("blocked", false)
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
                }
                .logFirestoreErrors(uid, OperationType.LIST, "users")
        )
    }

    suspend fun updateUserProfile(
        firstName: String,
        lastName: String,
        username: String,
        bio: String,
        privateAccount: Boolean,
        avatarData: String?,
        coverData: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non authentifié"))
        val path = "users/$uid"
        return try {
            val cleanFirst = firstName.trim().take(60)
            val cleanLast = lastName.trim().take(60)
            val cleanDisplay = listOf(cleanFirst, cleanLast).filter { it.isNotBlank() }.joinToString(" ")
                .ifBlank { "Utilisateur Kiki" }.take(80)
            val cleanUsername = username.trim().lowercase().replace(Regex("[^a-z0-9_.]"), "").take(40)
            require(cleanUsername.length >= 2) { "Le pseudo doit contenir au moins 2 caractères." }

            val updates = mutableMapOf<String, Any>(
                "firstName" to cleanFirst,
                "lastName" to cleanLast,
                "displayName" to cleanDisplay,
                "username" to cleanUsername,
                "bio" to bio.trim().take(300),
                "privateAccount" to privateAccount,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!avatarData.isNullOrBlank()) updates["avatarData"] = avatarData.take(350000)
            if (!coverData.isNullOrBlank()) updates["coverData"] = coverData.take(350000)

            db.document(path).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePrivateSettings(
        darkTheme: Boolean? = null,
        notificationsEnabled: Boolean? = null,
        blockedUserIds: List<String>? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non authentifié"))
        val path = "users/$uid/private/account"
        return try {
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (darkTheme != null) updates["darkTheme"] = darkTheme
            if (notificationsEnabled != null) updates["notificationsEnabled"] = notificationsEnabled
            if (blockedUserIds != null) updates["blockedUserIds"] = blockedUserIds.distinct().take(200)
            db.document(path).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeFeedPosts(uid: String): Flow<List<Post>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("posts")
                .whereEqualTo("hiddenByAdmin", false)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, "posts")
        )
    }

    suspend fun createPost(
        author: UserProfile,
        content: String,
        mediaType: MediaType,
        mediaData: String?,
        videoThumbnailData: String?,
        videoDurationMs: Long,
        visibility: PostVisibility
    ): Result<Unit> {
        val path = "posts"
        return try {
            val uid = requireUserId()
            val trimmed = content.trim().take(2000)
            require(trimmed.isNotEmpty() || mediaType != MediaType.NONE) {
                "Ajoutez du texte ou un média pour publier."
            }
            val docRef = db.collection("posts").document()
            val payload = mapOf(
                "authorId" to uid,
                "authorName" to author.displayName.ifBlank { "Utilisateur Kiki" }.take(80),
                "authorAvatar" to author.avatarData?.take(350000),
                "content" to trimmed,
                "mediaType" to mediaType.name,
                "mediaData" to mediaData?.take(450000),
                "videoThumbnailData" to videoThumbnailData?.take(250000),
                "videoDurationMs" to videoDurationMs.coerceAtLeast(0L),
                "visibility" to visibility.name,
                "likesCount" to 0L,
                "commentsCount" to 0L,
                "sharesCount" to 0L,
                "viewsCount" to 0L,
                "hiddenByAdmin" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> {
        val path = "posts/$postId"
        return try {
            requireUserId()
            require(postId.isNotBlank())
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleLike(post: Post, actor: UserProfile, currentlyLiked: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non authentifié"))
        val likePath = "posts/${post.id}/likes/$uid"
        val postPath = "posts/${post.id}"
        return try {
            val likeRef = db.document(likePath)
            val postRef = db.document(postPath)
            val batch = db.batch()
            if (currentlyLiked) {
                batch.delete(likeRef)
                if (post.likesCount > 0) {
                    batch.update(
                        postRef,
                        mapOf("likesCount" to FieldValue.increment(-1L), "updatedAt" to FieldValue.serverTimestamp())
                    )
                }
            } else {
                batch.set(
                    likeRef,
                    mapOf(
                        "userId" to uid,
                        "postId" to post.id,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    postRef,
                    mapOf("likesCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().await()

            if (!currentlyLiked && post.authorId != uid) {
                sendNotificationInternal(
                    recipientId = post.authorId,
                    actor = actor,
                    type = NotificationType.LIKE,
                    title = "Nouveau J'aime",
                    body = "${actor.displayName} a aimé votre publication.",
                    targetId = post.id
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, likePath)
            Result.failure(e)
        }
    }

    suspend fun hasUserLikedPost(postId: String): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        return try {
            db.collection("posts").document(postId).collection("likes").document(uid).get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    fun observeComments(uid: String, postId: String): Flow<List<PostComment>> = flow {
        require(uid.isNotBlank() && postId.isNotBlank())
        emitAll(
            db.collection("posts").document(postId).collection("comments")
                .whereEqualTo("postId", postId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PostComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, "posts/$postId/comments")
        )
    }

    suspend fun addComment(post: Post, actor: UserProfile, text: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non authentifié"))
        val path = "posts/${post.id}/comments"
        return try {
            val cleanText = text.trim().take(500)
            require(cleanText.isNotEmpty()) { "Le commentaire ne peut pas être vide." }
            val commentRef = db.collection("posts").document(post.id).collection("comments").document()
            val postRef = db.collection("posts").document(post.id)
            val batch = db.batch()
            batch.set(
                commentRef,
                mapOf(
                    "postId" to post.id,
                    "authorId" to uid,
                    "authorName" to actor.displayName.ifBlank { "Utilisateur Kiki" }.take(80),
                    "authorAvatar" to actor.avatarData?.take(350000),
                    "text" to cleanText,
                    "createdAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
            )
            batch.update(
                postRef,
                mapOf("commentsCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
            )
            batch.commit().await()

            if (post.authorId != uid) {
                sendNotificationInternal(
                    recipientId = post.authorId,
                    actor = actor,
                    type = NotificationType.COMMENT,
                    title = "Nouveau commentaire",
                    body = "${actor.displayName} : \"$cleanText\"",
                    targetId = post.id
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementShare(postId: String): Result<Unit> {
        val path = "posts/$postId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf("sharesCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementView(postId: String): Result<Unit> {
        val path = "posts/$postId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf("viewsCount" to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeActiveStories(uid: String): Flow<List<Story>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("stories")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(Story::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.isCurrentlyLive(now) }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, "stories")
        )
    }

    suspend fun createStory(
        author: UserProfile,
        mediaType: MediaType,
        mediaData: String,
        videoThumbnailData: String?,
        caption: String?
    ): Result<Unit> {
        val path = "stories"
        return try {
            val uid = requireUserId()
            require(mediaType == MediaType.IMAGE || mediaType == MediaType.VIDEO)
            require(mediaData.isNotBlank())
            val docRef = db.collection("stories").document()
            val expiresAt = Timestamp(Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))
            val payload = mapOf(
                "authorId" to uid,
                "authorName" to author.displayName.ifBlank { "Utilisateur Kiki" }.take(80),
                "authorAvatar" to author.avatarData?.take(350000),
                "mediaType" to mediaType.name,
                "mediaData" to mediaData.take(450000),
                "videoThumbnailData" to videoThumbnailData?.take(250000),
                "caption" to caption?.trim()?.take(200)?.takeIf { it.isNotEmpty() },
                "active" to true,
                "expiresAt" to expiresAt,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeFriendships(uid: String): Flow<List<Friendship>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("friendships")
                .whereArrayContains("participants", uid)
                .snapshots()
                .map { it.toObjects(Friendship::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, "friendships")
        )
    }

    suspend fun sendFriendRequest(actor: UserProfile, targetUserId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non authentifié"))
        val pairId = listOf(uid, targetUserId).sorted().joinToString("_")
        val path = "friendships/$pairId"
        return try {
            require(uid != targetUserId)
            val payload = mapOf(
                "requesterId" to uid,
                "receiverId" to targetUserId,
                "participants" to listOf(uid, targetUserId).sorted(),
                "status" to FriendshipStatus.PENDING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.document(path).set(payload).await()
            sendNotificationInternal(
                recipientId = targetUserId,
                actor = actor,
                type = NotificationType.FRIEND_REQUEST,
                title = "Demande d'amitié",
                body = "${actor.displayName} souhaite devenir votre ami(e) sur Kiki.",
                targetId = uid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptFriendRequest(actor: UserProfile, friendship: Friendship): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non authentifié"))
        val path = "friendships/${friendship.id}"
        return try {
            require(friendship.receiverId == uid)
            db.document(path).update(
                mapOf("status" to FriendshipStatus.ACCEPTED.name, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            sendNotificationInternal(
                recipientId = friendship.requesterId,
                actor = actor,
                type = NotificationType.FRIEND_ACCEPT,
                title = "Amitié acceptée",
                body = "${actor.displayName} a accepté votre demande d'amitié.",
                targetId = uid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFriendship(pairId: String): Result<Unit> {
        val path = "friendships/$pairId"
        return try {
            requireUserId()
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeActiveFollows(uid: String): Flow<List<Follow>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("follows")
                .whereEqualTo("active", true)
                .snapshots()
                .map { it.toObjects(Follow::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .logFirestoreErrors(uid, OperationType.LIST, "follows")
        )
    }

    suspend fun followUser(actor: UserProfile, targetUserId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non authentifié"))
        val docId = "${uid}_$targetUserId"
        val path = "follows/$docId"
        return try {
            require(uid != targetUserId)
            db.document(path).set(
                mapOf(
                    "followerId" to uid,
                    "followedId" to targetUserId,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendNotificationInternal(
                recipientId = targetUserId,
                actor = actor,
                type = NotificationType.FOLLOW,
                title = "Nouvel abonné",
                body = "${actor.displayName} s'est abonné(e) à votre profil.",
                targetId = uid
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun unfollowUser(targetUserId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non authentifié"))
        val path = "follows/${uid}_$targetUserId"
        return try {
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteOwnAccountData(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non authentifié"))
        return try {
            // Delete private settings and public profile
            runCatching { db.document("users/$uid/private/account").delete().await() }
            db.document("users/$uid").delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }

    internal suspend fun sendNotificationInternal(
        recipientId: String,
        actor: UserProfile,
        type: NotificationType,
        title: String,
        body: String,
        targetId: String
    ) {
        val uid = auth.currentUser?.uid ?: return
        if (recipientId.isBlank() || recipientId == uid) return
        val docRef = db.collection("notifications").document()
        val payload = mapOf(
            "recipientId" to recipientId,
            "actorId" to uid,
            "actorName" to actor.displayName.ifBlank { "Utilisateur Kiki" }.take(80),
            "actorAvatar" to actor.avatarData?.take(350000),
            "type" to type.name,
            "title" to title.take(100),
            "body" to body.take(240),
            "targetId" to targetId.take(260),
            "read" to false,
            "createdAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
        runCatching { docRef.set(payload).await() }
    }
}
