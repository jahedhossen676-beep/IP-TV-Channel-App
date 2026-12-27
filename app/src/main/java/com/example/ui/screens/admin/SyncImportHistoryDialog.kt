package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.SyncImportHistorySnapshot
import com.example.playback.formatQaTestDate
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed

enum class SyncHistoryBucket { NEW_IMPORTED, EXISTING_KEPT, FAILED_IMPORTS }

@Composable
fun SyncImportHistoryDialog(
    bucket: SyncHistoryBucket,
    snapshot: SyncImportHistorySnapshot,
    canRetryFailed: Boolean,
    onRetryFailed: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember(bucket) { mutableStateOf("") }
    val (title, accent, totalCount, rawItems, emptyNote) = when (bucket) {
        SyncHistoryBucket.NEW_IMPORTED -> SyncDialogPayload(
            title = "New Imported Records",
            accent = EmeraldOnline,
            totalCount = snapshot.newImportedCount,
            items = snapshot.newImportedItems,
            emptyNote = "No new imported records recorded yet. Run Full Metadata Sync from Overview to track exact newly added channels."
        )
        SyncHistoryBucket.EXISTING_KEPT -> SyncDialogPayload(
            title = "Existing Kept Records",
            accent = ElectricBlue,
            totalCount = snapshot.existingKeptCount,
            items = snapshot.existingKeptItems,
            emptyNote = "No existing preserved records recorded in the latest sync run yet."
        )
        SyncHistoryBucket.FAILED_IMPORTS -> SyncDialogPayload(
            title = "Failed Import Records",
            accent = LivePulseRed,
            totalCount = snapshot.failedImportsCount,
            items = snapshot.failedImportItems,
            emptyNote = "Zero failed import records in the latest sync run."
        )
    }

    val filtered = remember(rawItems, query) {
        val q = query.trim()
        if (q.isEmpty()) rawItems
        else rawItems.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.id.contains(q, ignoreCase = true) ||
                it.countryCode.contains(q, ignoreCase = true) ||
                it.reason.contains(q, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("$title ($totalCount)", color = accent, fontWeight = FontWeight.Bold)
                if (snapshot.timestampMs > 0L) {
                    Text(
                        text = "${snapshot.sourceLabel} • ${formatQaTestDate(snapshot.timestampMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sync_history_dialog_${bucket.name.lowercase()}"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (rawItems.isNotEmpty()) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Filter by name, ID, country, or reason...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (totalCount > rawItems.size && rawItems.isNotEmpty()) {
                    Text(
                        text = "Showing up to ${rawItems.size} sampled records out of $totalCount total from this sync run.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricBlueBright
                    )
                }
                if (filtered.isEmpty()) {
                    Text(
                        text = if (rawItems.isNotEmpty() && query.isNotBlank()) "No records match \"$query\"." else emptyNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { "${bucket.name}_${it.id}" }) { rec ->
                            Card(
                                shape = MaterialTheme.shapes.small,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = rec.name.ifBlank { rec.id },
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (rec.countryCode.isNotBlank()) {
                                            Text(
                                                text = rec.countryCode,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = accent
                                            )
                                        }
                                    }
                                    Text(
                                        text = "ID: ${rec.id}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (rec.reason.isNotBlank()) {
                                        Text(
                                            text = rec.reason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = accent
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (bucket == SyncHistoryBucket.FAILED_IMPORTS && canRetryFailed) {
                Button(
                    onClick = {
                        onRetryFailed()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed),
                    modifier = Modifier.testTag("sync_history_retry_failed")
                ) {
                    Text("Retry Failed")
                }
            } else {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
        dismissButton = {
            if (bucket == SyncHistoryBucket.FAILED_IMPORTS && canRetryFailed) {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

private data class SyncDialogPayload(
    val title: String,
    val accent: androidx.compose.ui.graphics.Color,
    val totalCount: Int,
    val items: List<com.example.data.model.SyncImportRecordItem>,
    val emptyNote: String
)
