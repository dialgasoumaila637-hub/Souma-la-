package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.MediaUtils
import com.example.model.Follow
import com.example.model.Friendship
import com.example.model.FriendshipStatus
import com.example.model.Post
import com.example.model.UserProfile
import com.example.ui.components.KikiAvatar
import com.example.ui.components.KikiMediaImage
import com.example.ui.components.KikiPostCard
import com.example.ui.components.ReportReasonDialog
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(
    profile: UserProfile,
    isOwnProfile: Boolean,
    currentUserId: String,
    allUsers: List<UserProfile>,
    posts: List<Post>,
    likedPostIds: Set<String>,
    friendships: List<Friendship>,
    follows: List<Follow>,
    blockedUserIds: Set<String>,
    onBackClick: (() -> Unit)? = null,
    onUpdateProfile: (String, String, String, String, Boolean, String?, String?) -> Unit,
    onSendFriendRequest: (String) -> Unit,
    onAcceptFriendRequest: (Friendship) -> Unit,
    onRemoveFriendship: (String) -> Unit,
    onToggleFollow: (String, Boolean) -> Unit,
    onMessageUser: (UserProfile) -> Unit,
    onToggleBlock: (String) -> Unit,
    onLikeClick: (Post) -> Unit,
    onCommentClick: (Post) -> Unit,
    onShareClick: (Post) -> Unit,
    onDeletePost: (Post) -> Unit,
    onReportPost: (Post, String) -> Unit,
    onPostViewed: (Post) -> Unit,
    onOpenOtherProfile: (String) -> Unit
) {
    if (onBackClick != null) {
        BackHandler { onBackClick() }
    }

    var showEditDialog by remember { mutableStateOf(false) }
    var showConnectionsDialog by remember { mutableStateOf(false) }
    var reportTargetPost by remember { mutableStateOf<Post?>(null) }

    val userFriends = remember(friendships, profile.userId) {
        friendships.filter {
            it.parsedStatus == FriendshipStatus.ACCEPTED && profile.userId in it.participants
        }.mapNotNull { f -> f.participants.firstOrNull { it != profile.userId } }
    }
    val followers = remember(follows, profile.userId) {
        follows.filter { it.followedId == profile.userId }.map { it.followerId }
    }
    val following = remember(follows, profile.userId) {
        follows.filter { it.followerId == profile.userId }.map { it.followedId }
    }
    val userPosts = remember(posts, profile.userId) {
        posts.filter { it.authorId == profile.userId }
    }

    val pairId = remember(currentUserId, profile.userId) {
        listOf(currentUserId, profile.userId).sorted().joinToString("_")
    }
    val relation = remember(friendships, pairId) {
        friendships.firstOrNull { it.id == pairId }
    }
    val isFollowing = remember(follows, currentUserId, profile.userId) {
        follows.any { it.followerId == currentUserId && it.followedId == profile.userId }
    }
    val isBlockedByMe = profile.userId in blockedUserIds

    if (showEditDialog && isOwnProfile) {
        EditProfileDialog(
            profile = profile,
            onSave = { first, last, username, bio, priv, avatar, cover ->
                onUpdateProfile(first, last, username, bio, priv, avatar, cover)
                showEditDialog = false
            },
            onDismiss = { showEditDialog = false }
        )
    }

    if (showConnectionsDialog) {
        ConnectionsDialog(
            friends = allUsers.filter { it.userId in userFriends },
            followers = allUsers.filter { it.userId in followers },
            following = allUsers.filter { it.userId in following },
            onSelectUser = {
                showConnectionsDialog = false
                onOpenOtherProfile(it.userId)
            },
            onDismiss = { showConnectionsDialog = false }
        )
    }

    reportTargetPost?.let { post ->
        ReportReasonDialog(
            title = "Signaler cette publication",
            onConfirm = { reason ->
                onReportPost(post, reason)
                reportTargetPost = null
            },
            onDismiss = { reportTargetPost = null }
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
            contentPadding = PaddingValues(bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column {
                        // Cover Photo
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(168.dp)
                        ) {
                            if (!profile.coverData.isNullOrBlank()) {
                                KikiMediaImage(
                                    mediaData = profile.coverData,
                                    contentDescription = "Photo de couverture",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Image(
                                    painter = painterResource(id = R.drawable.img_default_cover),
                                    contentDescription = "Photo de couverture par défaut",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            }

                            if (onBackClick != null) {
                                IconButton(
                                    onClick = onBackClick,
                                    modifier = Modifier
                                        .padding(12.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Retour"
                                    )
                                }
                            }
                        }

                        // Avatar overlapping cover
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Box(
                                modifier = Modifier
                                    .offset(y = (-36).dp)
                                    .border(4.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                    .clip(CircleShape)
                            ) {
                                KikiAvatar(
                                    avatarData = profile.avatarData,
                                    displayName = profile.displayName,
                                    size = 86.dp
                                )
                            }

                            if (isOwnProfile) {
                                OutlinedButton(
                                    onClick = { showEditDialog = true },
                                    modifier = Modifier
                                        .padding(top = 10.dp)
                                        .testTag("edit_profile_button"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Modifier le profil")
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .padding(horizontal = 20.dp)
                                .offset(y = (-16).dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = profile.displayName,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (profile.privateAccount) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = "Compte privé",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = "@${profile.username}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (profile.bio.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = profile.bio,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            // Stats bar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { showConnectionsDialog = true }
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                ProfileStat(count = userPosts.size, label = "Publications")
                                ProfileStat(count = userFriends.size, label = "Amis")
                                ProfileStat(count = followers.size, label = "Abonnés")
                                ProfileStat(count = following.size, label = "Suivis")
                            }

                            if (!isOwnProfile) {
                                Spacer(modifier = Modifier.height(14.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Add Friend / Accept / Friends
                                    when {
                                        relation == null -> {
                                            Button(
                                                onClick = { onSendFriendRequest(profile.userId) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("add_friend_button"),
                                                shape = RoundedCornerShape(14.dp)
                                            ) {
                                                Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Ajouter")
                                            }
                                        }
                                        relation.parsedStatus == FriendshipStatus.PENDING && relation.receiverId == currentUserId -> {
                                            Button(
                                                onClick = { onAcceptFriendRequest(relation) },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(14.dp)
                                            ) {
                                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Accepter")
                                            }
                                        }
                                        relation.parsedStatus == FriendshipStatus.PENDING -> {
                                            OutlinedButton(
                                                onClick = { onRemoveFriendship(relation.id) },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(14.dp)
                                            ) {
                                                Text("En attente")
                                            }
                                        }
                                        else -> {
                                            OutlinedButton(
                                                onClick = { onRemoveFriendship(relation.id) },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(14.dp)
                                            ) {
                                                Icon(Icons.Rounded.PersonRemove, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Amis")
                                            }
                                        }
                                    }

                                    // Follow button
                                    OutlinedButton(
                                        onClick = { onToggleFollow(profile.userId, isFollowing) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("follow_button"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(Icons.Rounded.RssFeed, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isFollowing) "Suivi(e)" else "Suivre")
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { onMessageUser(profile) },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(Icons.Rounded.ChatBubble, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Message")
                                    }
                                    OutlinedButton(
                                        onClick = { onToggleBlock(profile.userId) },
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        ),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isBlockedByMe) "Débloquer" else "Bloquer")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Publications personnelles",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            if (profile.privateAccount && !isOwnProfile && currentUserId !in userFriends) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Ce profil est privé", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Devenez amis pour consulter ses publications.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else if (userPosts.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            text = "Aucune publication pour le moment.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(userPosts, key = { it.id }) { post ->
                    KikiPostCard(
                        post = post,
                        currentUserId = currentUserId,
                        isLiked = post.id in likedPostIds,
                        onAuthorClick = {},
                        onLikeClick = { onLikeClick(post) },
                        onCommentClick = { onCommentClick(post) },
                        onShareClick = { onShareClick(post) },
                        onDeleteClick = { onDeletePost(post) },
                        onReportClick = { reportTargetPost = post },
                        onViewed = { onPostViewed(post) },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileStat(count: Int, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun EditProfileDialog(
    profile: UserProfile,
    onSave: (String, String, String, String, Boolean, String?, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var firstName by remember { mutableStateOf(profile.firstName) }
    var lastName by remember { mutableStateOf(profile.lastName) }
    var username by remember { mutableStateOf(profile.username) }
    var bio by remember { mutableStateOf(profile.bio) }
    var privateAccount by remember { mutableStateOf(profile.privateAccount) }
    var avatarData by remember { mutableStateOf(profile.avatarData) }
    var coverData by remember { mutableStateOf(profile.coverData) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                MediaUtils.processImageUri(context, uri)?.let { avatarData = it.mediaData }
            }
        }
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                MediaUtils.processImageUri(context, uri)?.let { coverData = it.mediaData }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Modifier mon profil") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Photo profil")
                    }
                    OutlinedButton(
                        onClick = {
                            coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Couverture")
                    }
                }
                OutlinedTextField(
                    value = firstName,
                    onValueChange = { if (it.length <= 60) firstName = it },
                    label = { Text("Prénom") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lastName,
                    onValueChange = { if (it.length <= 60) lastName = it },
                    label = { Text("Nom") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { if (it.length <= 40) username = it },
                    label = { Text("Pseudo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { if (it.length <= 300) bio = it },
                    label = { Text("Présentation") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Compte privé", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = privateAccount, onCheckedChange = { privateAccount = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(firstName, lastName, username, bio, privateAccount, avatarData, coverData)
                }
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

@Composable
private fun ConnectionsDialog(
    friends: List<UserProfile>,
    followers: List<UserProfile>,
    following: List<UserProfile>,
    onSelectUser: (UserProfile) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Réseau & Connexions") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Amis (${friends.size})", style = MaterialTheme.typography.titleSmall)
                if (friends.isEmpty()) Text("Aucun ami pour le moment.", style = MaterialTheme.typography.bodySmall)
                friends.take(5).forEach { u ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectUser(u) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        KikiAvatar(u.avatarData, u.displayName, size = 32.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(u.displayName, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text("Abonnés (${followers.size}) · Abonnements (${following.size})", style = MaterialTheme.typography.titleSmall)
                followers.take(4).forEach { u ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectUser(u) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        KikiAvatar(u.avatarData, u.displayName, size = 32.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("${u.displayName} (@${u.username})", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fermer") }
        }
    )
}
