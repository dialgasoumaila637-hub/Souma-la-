package com.example.data

import android.content.Context
import com.example.R
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.MediaType
import com.example.model.NotificationItem
import com.example.model.NotificationType
import com.example.model.Post
import com.example.model.Report
import com.example.model.ReportStatus
import com.example.model.ReportTargetType
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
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

class KikiMessagingAndAdminRepository(
    private val db: FirebaseFirestore,
    private val socialRepo: KikiSocialRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        KikiSocialRepository(context)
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

    // --- MESSAGING ---

    fun observeConversations(uid: String): Flow<List<Conversation>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("conversations")
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, "conversations")
        )
    }

    fun observeMessages(uid: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        require(uid.isNotBlank() && conversationId.isNotBlank())
        emitAll(
            db.collection("conversations").document(conversationId).collection("messages")
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, "conversations/$conversationId/messages")
        )
    }

    suspend fun getOrCreateConversation(me: UserProfile, other: UserProfile): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non authentifié"))
        val participants = listOf(uid, other.userId).sorted()
        val conversationId = participants.joinToString("_")
        val path = "conversations/$conversationId"
        return try {
            val docRef = db.document(path)
            val snap = docRef.get().await()
            val names = mapOf(
                uid to me.displayName.ifBlank { "Utilisateur Kiki" }.take(80),
                other.userId to other.displayName.ifBlank { "Utilisateur Kiki" }.take(80)
            )
            val avatars = buildMap {
                me.avatarData?.takeIf { it.isNotBlank() }?.let { put(uid, it.take(350000)) }
                other.avatarData?.takeIf { it.isNotBlank() }?.let { put(other.userId, it.take(350000)) }
            }
            if (!snap.exists()) {
                val payload = mapOf(
                    "participantIds" to participants,
                    "participantNames" to names,
                    "participantAvatars" to avatars,
                    "lastMessage" to "Nouvelle conversation",
                    "lastSenderId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(conversationId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        conversationId: String,
        participantIds: List<String>,
        sender: UserProfile,
        text: String,
        mediaType: MediaType,
        mediaData: String?,
        videoThumbnailData: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non authentifié"))
        val path = "conversations/$conversationId/messages"
        return try {
            val cleanText = text.trim().take(1000)
            require(cleanText.isNotEmpty() || mediaType != MediaType.NONE) {
                "Message vide."
            }
            val msgRef = db.collection("conversations").document(conversationId)
                .collection("messages").document()
            val convRef = db.collection("conversations").document(conversationId)
            val preview = when {
                cleanText.isNotBlank() -> cleanText
                mediaType == MediaType.IMAGE -> "Photo envoyée"
                mediaType == MediaType.VIDEO -> "Vidéo envoyée"
                else -> "Message"
            }.take(500)

            val batch = db.batch()
            val msgPayload = mapOf(
                "conversationId" to conversationId,
                "participantIds" to participantIds,
                "senderId" to uid,
                "senderName" to sender.displayName.ifBlank { "Utilisateur Kiki" }.take(80),
                "text" to cleanText,
                "mediaType" to mediaType.name,
                "mediaData" to mediaData?.take(450000),
                "videoThumbnailData" to videoThumbnailData?.take(250000),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            batch.set(msgRef, msgPayload)
            batch.update(
                convRef,
                mapOf(
                    "lastMessage" to preview,
                    "lastSenderId" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            val recipientId = participantIds.firstOrNull { it != uid }
            if (!recipientId.isNullOrBlank()) {
                socialRepo.sendNotificationInternal(
                    recipientId = recipientId,
                    actor = sender,
                    type = NotificationType.MESSAGE,
                    title = "Nouveau message de ${sender.displayName}",
                    body = preview,
                    targetId = conversationId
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

    // --- NOTIFICATIONS ---

    fun observeNotifications(uid: String): Flow<List<NotificationItem>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("notifications")
                .whereEqualTo("recipientId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, "notifications")
        )
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val path = "notifications/$notificationId"
        return try {
            requireUserId()
            db.document(path).update("read", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- REPORTS & ADMIN ---

    suspend fun createReport(
        targetType: ReportTargetType,
        targetId: String,
        targetAuthorId: String?,
        reason: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Non authentifié"))
        val path = "reports"
        return try {
            val cleanReason = reason.trim().take(300)
            require(cleanReason.isNotEmpty()) { "Veuillez indiquer une raison." }
            val docRef = db.collection("reports").document()
            val payload = mapOf(
                "reporterId" to uid,
                "targetType" to targetType.name,
                "targetId" to targetId.take(128),
                "targetAuthorId" to targetAuthorId?.take(128),
                "reason" to cleanReason,
                "status" to ReportStatus.OPEN.name,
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

    suspend fun checkIsAdmin(uid: String, email: String?, emailVerified: Boolean): Boolean {
        if (emailVerified && email == "dialgasoumaila637@gmail.com") return true
        return try {
            db.collection("admins").document(uid).get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    fun observeAdminReports(uid: String): Flow<List<Report>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("reports")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Report::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, "reports")
        )
    }

    fun observeAdminAllUsers(uid: String): Flow<List<UserProfile>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
                }
                .logFirestoreErrors(uid, OperationType.LIST, "users")
        )
    }

    fun observeAdminAllPosts(uid: String): Flow<List<Post>> = flow {
        require(uid.isNotBlank())
        emitAll(
            db.collection("posts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Post::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(uid, OperationType.LIST, "posts")
        )
    }

    suspend fun adminSetUserBlocked(targetUserId: String, blocked: Boolean): Result<Unit> {
        val path = "users/$targetUserId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf("blocked" to blocked, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSetPostHidden(postId: String, hidden: Boolean): Result<Unit> {
        val path = "posts/$postId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf("hiddenByAdmin" to hidden, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminDeletePost(postId: String): Result<Unit> {
        val path = "posts/$postId"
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

    suspend fun adminResolveReport(reportId: String, status: ReportStatus): Result<Unit> {
        val path = "reports/$reportId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf("status" to status.name, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
