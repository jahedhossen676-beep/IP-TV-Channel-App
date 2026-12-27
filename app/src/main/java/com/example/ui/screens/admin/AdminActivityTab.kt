package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ActivityAction
import com.example.data.model.ActivityLog
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.SoftPurple
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val ACTIVITY_FILTER_GROUPS = listOf("All", "Logins", "Watching", "Favorites", "Profile", "Admin")

@Composable
fun AdminActivityTab(
    activityLogs: List<ActivityLog>,
    userFilterEmail: String?,
    onClearUserFilter: () -> Unit,
    isBusy: Boolean,
    onClearAllLogs: () -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedGroup by rememberSaveable { mutableStateOf("All") }
    var showClearConfirm by remember { mutableStateOf(false) }

    val filteredLogs = remember(activityLogs, searchQuery, selectedGroup, userFilterEmail) {
        val q = searchQuery.trim()
        activityLogs.filter { log ->
            val action = ActivityAction.fromRaw(log.actionType)
            val matchGroup = selectedGroup == "All" || action.group == selectedGroup
            val matchUser = userFilterEmail.isNullOrBlank() ||
                log.userEmail.equals(userFilterEmail, ignoreCase = true) ||
                log.userId == userFilterEmail
            val matchQuery = q.isEmpty() ||
                log.userName.contains(q, ignoreCase = true) ||
                log.userEmail.contains(q, ignoreCase = true) ||
                log.targetName.contains(q, ignoreCase = true) ||
                log.details.contains(q, ignoreCase = true) ||
                action.label.contains(q, ignoreCase = true)
            matchGroup && matchUser && matchQuery
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_activity_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Live User & Admin Monitor",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Showing ${filteredLogs.size} of ${activityLogs.size} recent events in real time",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (activityLogs.isNotEmpty()) {
                        IconButton(
                            enabled = !isBusy,
                            onClick = { showClearConfirm = true },
                            modifier = Modifier.testTag("admin_clear_logs_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = "Clear activity logs",
                                tint = LivePulseRed
                            )
                        }
                    }
                }
            }
        }

        if (!userFilterEmail.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SoftPurple.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, SoftPurple.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Filtered user: $userFilterEmail",
                            style = MaterialTheme.typography.labelLarge,
                            color = SoftPurple,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearUserFilter) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear user filter",
                                tint = SoftPurple
                            )
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_activity_search"),
                placeholder = { Text("Search user, Gmail, channel or action...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ACTIVITY_FILTER_GROUPS) { group ->
                    val selected = group == selectedGroup
                    Surface(
                        onClick = { selectedGroup = group },
                        shape = RoundedCornerShape(50),
                        color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (selected) ElectricBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(
                            text = group,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) CrispWhite else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        if (filteredLogs.isEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        Text("No activity events match", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "User sign-ins, live channel watches, favorites, profile updates, and admin edits appear here automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredLogs, key = { it.id.ifBlank { "${it.userId}_${it.actionType}_${it.createdAt?.seconds}" } }) { log ->
                ActivityLogCard(log = log)
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear Activity Logs?") },
            text = {
                Text("This permanently removes all ${activityLogs.size} recorded activity monitoring events from Firestore.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearAllLogs()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed)
                ) {
                    Text("Clear All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun ActivityLogCard(log: ActivityLog) {
    val action = ActivityAction.fromRaw(log.actionType)
    val (icon, accent) = activityStyle(action)
    val isAdminActor = log.userRole.equals("admin", ignoreCase = true)

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = action.label,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = action.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isAdminActor) SoftPurple.copy(alpha = 0.2f) else ElectricBlue.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (isAdminActor) "ADMIN" else "USER",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isAdminActor) SoftPurple else ElectricBlueBright,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = formatActivityTimestamp(log.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "${log.userName.ifBlank { "Viewer" }}${if (log.userEmail.isNotBlank()) " • ${log.userEmail}" else ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val summary = buildString {
                    if (log.targetName.isNotBlank()) append(log.targetName)
                    if (log.details.isNotBlank()) {
                        if (isNotEmpty()) append(" — ")
                        append(log.details)
                    }
                }
                if (summary.isNotBlank()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun activityStyle(action: ActivityAction): Pair<ImageVector, Color> = when (action.group) {
    "Logins" -> Icons.AutoMirrored.Filled.Login to ElectricBlueBright
    "Watching" -> Icons.Filled.LiveTv to EmeraldOnline
    "Favorites" -> Icons.Filled.Favorite to LivePulseRed
    "Profile" -> Icons.Filled.Person to SoftPurple
    else -> Icons.Filled.AdminPanelSettings to SoftPurple
}

fun formatActivityTimestamp(timestamp: Timestamp?): String {
    if (timestamp == null) return "Just now"
    val millis = timestamp.toDate().time
    val diffMs = System.currentTimeMillis() - millis
    return when {
        diffMs < 60_000L -> "Just now"
        diffMs < 3_600_000L -> "${diffMs / 60_000L}m ago"
        diffMs < 86_400_000L -> "${diffMs / 3_600_000L}h ago"
        else -> SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(millis))
    }
}
