package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.Follow
import com.example.model.Friendship
import com.example.model.FriendshipStatus
import com.example.model.UserProfile
import com.example.ui.components.KikiAvatar

@Composable
fun FriendsScreen(
    currentUserId: String,
    users: List<UserProfile>,
    friendships: List<Friendship>,
    follows: List<Follow>,
    blockedUserIds: Set<String>,
    onOpenProfile: (String) -> Unit,
    onSendFriendRequest: (String) -> Unit,
    onAcceptFriendRequest: (Friendship) -> Unit,
    onRemoveFriendship: (String) -> Unit,
    onToggleFollow: (String, Boolean) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val cleanQuery = query.trim().lowercase()

    val incomingRequests = remember(friendships, currentUserId) {
        friendships.filter {
            it.parsedStatus == FriendshipStatus.PENDING && it.receiverId == currentUserId
        }
    }
    val acceptedFriends = remember(friendships, currentUserId) {
        friendships.filter {
            it.parsedStatus == FriendshipStatus.ACCEPTED && currentUserId in it.participants
        }
    }
    val friendIds = remember(acceptedFriends, currentUserId) {
        acceptedFriends.mapNotNull { f -> f.participants.firstOrNull { it != currentUserId } }.toSet()
    }
    val pendingUserIds = remember(friendships, currentUserId) {
        friendships.filter { it.parsedStatus == FriendshipStatus.PENDING }
            .mapNotNull { f -> f.participants.firstOrNull { it != currentUserId } }
            .toSet()
    }

    val filteredUsers = remember(users, currentUserId, blockedUserIds, cleanQuery) {
        users.filter { u ->
            u.userId != currentUserId &&
                u.userId !in blockedUserIds &&
                (cleanQuery.isEmpty() ||
                    u.displayName.lowercase().contains(cleanQuery) ||
                    u.username.lowercase().contains(cleanQuery))
        }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Rechercher des amis ou abonnements...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("friends_search_input")
                )
            }

            if (incomingRequests.isNotEmpty()) {
                item {
                    Text(
                        text = "Demandes d'amis reçues (${incomingRequests.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(incomingRequests, key = { it.id }) { req ->
                    val requester = users.firstOrNull { it.userId == req.requesterId }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenProfile(req.requesterId) },
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            KikiAvatar(requester?.avatarData, requester?.displayName ?: "Membre", size = 46.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(requester?.displayName ?: "Membre Kiki", style = MaterialTheme.typography.titleSmall)
                                Text("@${requester?.username ?: "kiki"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Button(
                                onClick = { onAcceptFriendRequest(req) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Accepter")
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            OutlinedButton(
                                onClick = { onRemoveFriendship(req.id) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Refuser")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = if (cleanQuery.isEmpty()) "Découvrir & Gérer mes amis (${friendIds.size})" else "Résultats (${filteredUsers.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (filteredUsers.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            text = "Aucun autre utilisateur trouvé pour le moment.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(filteredUsers, key = { it.userId }) { user ->
                    val isFriend = user.userId in friendIds
                    val isPending = user.userId in pendingUserIds
                    val isFollowing = follows.any {
                        it.followerId == currentUserId && it.followedId == user.userId
                    }
                    val pairId = listOf(currentUserId, user.userId).sorted().joinToString("_")

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenProfile(user.userId) }
                            .testTag("friend_user_card_${user.userId}"),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                KikiAvatar(user.avatarData, user.displayName, size = 48.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(user.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "@${user.username}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (user.bio.isNotBlank()) {
                                        Text(
                                            text = user.bio,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                when {
                                    isFriend -> {
                                        OutlinedButton(
                                            onClick = { onRemoveFriendship(pairId) },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("Amis ✓")
                                        }
                                    }
                                    isPending -> {
                                        OutlinedButton(
                                            onClick = { onRemoveFriendship(pairId) },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("Demande envoyée")
                                        }
                                    }
                                    else -> {
                                        Button(
                                            onClick = { onSendFriendRequest(user.userId) },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Ajouter")
                                        }
                                    }
                                }

                                OutlinedButton(
                                    onClick = { onToggleFollow(user.userId, isFollowing) },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Rounded.RssFeed, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isFollowing) "Abonné" else "S'abonner")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
