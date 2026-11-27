package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.Post
import com.example.model.Report
import com.example.model.ReportStatus
import com.example.model.ReportTargetType
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.ui.components.KikiAvatar

private enum class AdminSection { REPORTS, USERS, POSTS }

@Composable
fun AdminDashboardScreen(
    reportsState: UiState<List<Report>>,
    usersState: UiState<List<UserProfile>>,
    postsState: UiState<List<Post>>,
    onToggleUserBlocked: (String, Boolean) -> Unit,
    onTogglePostHidden: (String, Boolean) -> Unit,
    onDeletePost: (String) -> Unit,
    onResolveReport: (String, ReportStatus) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    var section by remember { mutableStateOf(AdminSection.REPORTS) }
    val reports = (reportsState as? UiState.Success)?.data.orEmpty()
    val users = (usersState as? UiState.Success)?.data.orEmpty()
    val posts = (postsState as? UiState.Success)?.data.orEmpty()

    val openReportsCount = reports.count { it.parsedStatus == ReportStatus.OPEN }
    val blockedUsersCount = users.count { it.blocked }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tableau de bord Administrateur", style = MaterialTheme.typography.headlineSmall)
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdminMetricCard("Utilisateurs", users.size.toString(), Modifier.weight(1f))
                    AdminMetricCard("Publications", posts.size.toString(), Modifier.weight(1f))
                    AdminMetricCard("Signalements", openReportsCount.toString(), Modifier.weight(1f))
                    AdminMetricCard("Bloqués", blockedUsersCount.toString(), Modifier.weight(1f))
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = section == AdminSection.REPORTS,
                        onClick = { section = AdminSection.REPORTS },
                        label = { Text("Signalements ($openReportsCount)") }
                    )
                    FilterChip(
                        selected = section == AdminSection.USERS,
                        onClick = { section = AdminSection.USERS },
                        label = { Text("Utilisateurs (${users.size})") }
                    )
                    FilterChip(
                        selected = section == AdminSection.POSTS,
                        onClick = { section = AdminSection.POSTS },
                        label = { Text("Contenus (${posts.size})") }
                    )
                }
            }

            when (section) {
                AdminSection.REPORTS -> {
                    if (reports.isEmpty()) {
                        item { Text("Aucun signalement.", style = MaterialTheme.typography.bodyMedium) }
                    } else {
                        items(reports, key = { it.id }) { report ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("${report.targetType} · ${report.targetId.take(10)}", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = report.status,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (report.parsedStatus == ReportStatus.OPEN) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text("Motif : ${report.reason}", style = MaterialTheme.typography.bodyMedium)
                                    if (report.parsedStatus == ReportStatus.OPEN) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            if (report.parsedTargetType == ReportTargetType.POST) {
                                                Button(
                                                    onClick = {
                                                        onDeletePost(report.targetId)
                                                        onResolveReport(report.id, ReportStatus.RESOLVED)
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                                ) {
                                                    Text("Supprimer post")
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = { onResolveReport(report.id, ReportStatus.DISMISSED) }
                                            ) {
                                                Text("Ignorer")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                AdminSection.USERS -> {
                    items(users, key = { it.userId }) { user ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                KikiAvatar(user.avatarData, user.displayName, size = 42.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(user.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text("@${user.username} · ${if (user.blocked) "BLOQUÉ" else "Actif"}", style = MaterialTheme.typography.bodySmall)
                                }
                                OutlinedButton(
                                    onClick = { onToggleUserBlocked(user.userId, !user.blocked) }
                                ) {
                                    Icon(Icons.Rounded.Block, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (user.blocked) "Débloquer" else "Bloquer")
                                }
                            }
                        }
                    }
                }
                AdminSection.POSTS -> {
                    items(posts, key = { it.id }) { post ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(post.authorName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = if (post.hiddenByAdmin) "MASQUÉ" else "Visible",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (post.hiddenByAdmin) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                }
                                Text(post.content.ifBlank { "[Média ${post.mediaType}]" }, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onTogglePostHidden(post.id, !post.hiddenByAdmin) }) {
                                        Icon(
                                            if (post.hiddenByAdmin) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                            contentDescription = null
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (post.hiddenByAdmin) "Restaurer" else "Masquer")
                                    }
                                    Button(
                                        onClick = { onDeletePost(post.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Supprimer")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminMetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
