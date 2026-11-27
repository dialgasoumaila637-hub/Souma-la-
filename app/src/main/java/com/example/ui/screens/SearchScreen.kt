package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.model.Post
import com.example.model.UserProfile
import com.example.ui.components.KikiAvatar
import com.example.ui.components.KikiPostCard

private enum class SearchScope { ALL, PEOPLE, POSTS }

@Composable
fun SearchScreen(
    currentUserId: String,
    users: List<UserProfile>,
    posts: List<Post>,
    follows: List<Follow>,
    likedPostIds: Set<String>,
    blockedUserIds: Set<String>,
    onBack: (() -> Unit)? = null,
    onOpenProfile: (String) -> Unit,
    onToggleFollow: (String, Boolean) -> Unit,
    onSendFriendRequest: (String) -> Unit,
    onLikeClick: (Post) -> Unit,
    onCommentClick: (Post) -> Unit,
    onShareClick: (Post) -> Unit,
    onDeletePost: (Post) -> Unit,
    onReportPost: (Post, String) -> Unit,
    onPostViewed: (Post) -> Unit
) {
    if (onBack != null) {
        BackHandler { onBack() }
    }

    var query by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(SearchScope.ALL) }

    val cleanQuery = query.trim().lowercase()
    val discoverUsers = remember(users, currentUserId, blockedUserIds, cleanQuery) {
        users.filter { u ->
            u.userId != currentUserId &&
                u.userId !in blockedUserIds &&
                (cleanQuery.isEmpty() ||
                    u.displayName.lowercase().contains(cleanQuery) ||
                    u.username.lowercase().contains(cleanQuery) ||
                    u.bio.lowercase().contains(cleanQuery))
        }
    }

    val matchingPosts = remember(posts, blockedUserIds, cleanQuery) {
        posts.filter { p ->
            p.authorId !in blockedUserIds &&
                (cleanQuery.isEmpty() ||
                    p.content.lowercase().contains(cleanQuery) ||
                    p.authorName.lowercase().contains(cleanQuery))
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
            if (onBack != null) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour")
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Rechercher sur Kiki Social", style = MaterialTheme.typography.headlineSmall)
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Rechercher des personnes ou publications...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_input")
                )
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = scope == SearchScope.ALL,
                        onClick = { scope = SearchScope.ALL },
                        label = { Text("Tout") }
                    )
                    FilterChip(
                        selected = scope == SearchScope.PEOPLE,
                        onClick = { scope = SearchScope.PEOPLE },
                        label = { Text("Personnes (${discoverUsers.size})") }
                    )
                    FilterChip(
                        selected = scope == SearchScope.POSTS,
                        onClick = { scope = SearchScope.POSTS },
                        label = { Text("Publications (${matchingPosts.size})") }
                    )
                }
            }

            if (scope == SearchScope.ALL || scope == SearchScope.PEOPLE) {
                item {
                    Text(
                        text = if (cleanQuery.isEmpty()) "Découvrir de nouveaux membres" else "Personnes",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                if (discoverUsers.isEmpty()) {
                    item {
                        Text(
                            text = "Aucun utilisateur trouvé.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(discoverUsers, key = { it.userId }) { user ->
                        val isFollowing = follows.any {
                            it.followerId == currentUserId && it.followedId == user.userId
                        }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenProfile(user.userId) },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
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
                                Spacer(modifier = Modifier.width(8.dp))
                                if (isFollowing) {
                                    OutlinedButton(
                                        onClick = { onToggleFollow(user.userId, true) },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Suivi")
                                    }
                                } else {
                                    Button(
                                        onClick = { onToggleFollow(user.userId, false) },
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Suivre")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (scope == SearchScope.ALL || scope == SearchScope.POSTS) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Publications",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                if (matchingPosts.isEmpty()) {
                    item {
                        Text(
                            text = "Aucune publication correspondante.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(matchingPosts, key = { it.id }) { post ->
                        KikiPostCard(
                            post = post,
                            currentUserId = currentUserId,
                            isLiked = post.id in likedPostIds,
                            onAuthorClick = onOpenProfile,
                            onLikeClick = { onLikeClick(post) },
                            onCommentClick = { onCommentClick(post) },
                            onShareClick = { onShareClick(post) },
                            onDeleteClick = { onDeletePost(post) },
                            onReportClick = { onReportPost(post, "Signalement recherche") },
                            onViewed = { onPostViewed(post) }
                        )
                    }
                }
            }
        }
    }
}
