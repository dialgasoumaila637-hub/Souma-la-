package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MediaUtils
import com.example.model.ChatMessage
import com.example.model.Conversation
import com.example.model.MediaType
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.KikiAvatar
import com.example.ui.components.KikiMediaImage
import com.example.ui.components.KikiVideoPlayerDialog
import com.example.ui.components.KikiVideoThumbnailBox
import com.example.ui.components.formatRelativeTime
import kotlinx.coroutines.launch

@Composable
fun MessagingScreen(
    currentUserId: String,
    conversationsState: UiState<List<Conversation>>,
    activeConversationId: String?,
    messagesState: UiState<List<ChatMessage>>,
    allUsers: List<UserProfile>,
    blockedUserIds: Set<String>,
    onSelectConversation: (String?) -> Unit,
    onStartConversationWith: (UserProfile) -> Unit,
    onSendMessage: (conversationId: String, participantIds: List<String>, text: String, mediaType: MediaType, mediaData: String?, videoThumb: String?) -> Unit
) {
    val conversations = (conversationsState as? UiState.Success)?.data.orEmpty()
    val activeConversation = conversations.firstOrNull { it.id == activeConversationId }

    if (activeConversation != null) {
        ChatDetailScreen(
            currentUserId = currentUserId,
            conversation = activeConversation,
            messagesState = messagesState,
            onBack = { onSelectConversation(null) },
            onSendMessage = { text, mediaType, mediaData, thumb ->
                onSendMessage(activeConversation.id, activeConversation.participantIds, text, mediaType, mediaData, thumb)
            }
        )
        return
    }

    var showNewChatDialog by remember { mutableStateOf(false) }

    if (showNewChatDialog) {
        val availableUsers = allUsers.filter { it.userId != currentUserId && it.userId !in blockedUserIds }
        AlertDialog(
            onDismissRequest = { showNewChatDialog = false },
            title = { Text("Nouvelle conversation") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (availableUsers.isEmpty()) {
                        Text("Aucun autre utilisateur disponible pour le moment.")
                    } else {
                        availableUsers.take(12).forEach { user ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        showNewChatDialog = false
                                        onStartConversationWith(user)
                                    }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                KikiAvatar(user.avatarData, user.displayName, size = 38.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(user.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNewChatDialog = false }) { Text("Fermer") }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Messagerie temps réel",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    IconButton(
                        onClick = { showNewChatDialog = true },
                        modifier = Modifier.testTag("new_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddComment,
                            contentDescription = "Nouveau message",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (conversations.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Aucune conversation", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Appuyez sur l'icône en haut à droite pour démarrer une discussion privée en temps réel.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(conversations, key = { it.id }) { conv ->
                    val otherId = conv.participantIds.firstOrNull { it != currentUserId } ?: ""
                    val otherName = conv.participantNames[otherId] ?: "Membre Kiki"
                    val otherAvatar = conv.participantAvatars[otherId]
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectConversation(conv.id) },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            KikiAvatar(otherAvatar, otherName, size = 48.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(otherName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = formatRelativeTime(conv.updatedAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = conv.lastMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
private fun ChatDetailScreen(
    currentUserId: String,
    conversation: Conversation,
    messagesState: UiState<List<ChatMessage>>,
    onBack: () -> Unit,
    onSendMessage: (String, MediaType, String?, String?) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf("") }
    var videoPlayerData by remember { mutableStateOf<Pair<String, String?>?>(null) }

    val otherId = conversation.participantIds.firstOrNull { it != currentUserId } ?: ""
    val otherName = conversation.participantNames[otherId] ?: "Membre Kiki"
    val otherAvatar = conversation.participantAvatars[otherId]

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                MediaUtils.processImageUri(context, uri)?.let {
                    onSendMessage("", MediaType.IMAGE, it.mediaData, null)
                }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                MediaUtils.processVideoUri(context, uri)?.let {
                    onSendMessage("", MediaType.VIDEO, it.mediaData, it.thumbnailData)
                }
            }
        }
    }

    videoPlayerData?.let { (media, thumb) ->
        KikiVideoPlayerDialog(
            mediaData = media,
            thumbnailData = thumb,
            onDismiss = { videoPlayerData = null }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour")
                }
                KikiAvatar(otherAvatar, otherName, size = 38.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(otherName, style = MaterialTheme.typography.titleMedium)
                    Text("En ligne sur Kiki", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        val messages = (messagesState as? UiState.Success)?.data.orEmpty()
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderId == currentUserId
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        modifier = Modifier.widthIn(max = 290.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            if (msg.parsedMediaType == MediaType.IMAGE && !msg.mediaData.isNullOrBlank()) {
                                KikiMediaImage(
                                    mediaData = msg.mediaData,
                                    contentDescription = "Photo partagée",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                if (msg.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                            } else if (msg.parsedMediaType == MediaType.VIDEO && !msg.mediaData.isNullOrBlank()) {
                                KikiVideoThumbnailBox(
                                    thumbnailData = msg.videoThumbnailData,
                                    durationMs = 0L,
                                    onPlayClick = { videoPlayerData = msg.mediaData to msg.videoThumbnailData },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                )
                                if (msg.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                            }

                            if (msg.text.isNotBlank()) {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = formatRelativeTime(msg.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isMine) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = "Envoyer une photo", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(
                    onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    }
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = "Envoyer une vidéo", tint = MaterialTheme.colorScheme.primary)
                }
                OutlinedTextField(
                    value = draft,
                    onValueChange = { if (it.length <= 1000) draft = it },
                    placeholder = { Text("Message...") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input"),
                    shape = RoundedCornerShape(18.dp),
                    maxLines = 3
                )
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onSendMessage(draft, MediaType.NONE, null, null)
                            draft = ""
                        }
                    },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("send_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Send,
                        contentDescription = "Envoyer",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}
