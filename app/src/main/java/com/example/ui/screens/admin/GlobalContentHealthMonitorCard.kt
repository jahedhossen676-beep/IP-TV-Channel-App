package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.GlobalContentAuditReport
import com.example.data.model.MediaCategoryAuditSummary
import com.example.data.network.TmdbMetadataService
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.SoftPurple
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatAuditTimestamp(ms: Long?): String {
    if (ms == null || ms <= 0L) return "Not run yet"
    val diffMin = ((System.currentTimeMillis() - ms) / 60_000L).coerceAtLeast(0L)
    val rel = if (diffMin == 0L) "just now" else "${diffMin}m ago"
    val formatted = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(ms))
    return "$formatted ($rel)"
}

@Composable
fun GlobalContentHealthMonitorCard(
    report: GlobalContentAuditReport?,
    missingReport: TmdbMetadataService.MissingContentReport?,
    isRunning: Boolean,
    onRunAudit: (probeTmdb: Boolean) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_global_health_monitor_card"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, ElectricBlueBright.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Analytics, contentDescription = null, tint = ElectricBlueBright)
                    Column {
                        Text(
                            text = "Global Content Health & Audit Monitor",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Last Audit: ${formatAuditTimestamp(report?.generatedAtMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (isRunning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = ElectricBlueBright
                    )
                }
            }

            if (report == null) {
                Text(
                    text = "Tap 'Run Full Audit' to inspect Live TV countries/channels, Movies, Series, Cartoons, Anime, missing sources/metadata, duplicates, and API health.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                // Live TV Global Section
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Live TV (${report.totalLiveChannels} channels • ${report.liveCountryCount} countries)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = ElectricBlueBright
                        )
                        Text(
                            text = "Playable URLs: ${report.livePlayableChannels} • Device Verified: ${report.liveVerifiedChannels} • Not Tested: ${report.liveNotTestedChannels}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "Auth Req: ${report.liveAuthRequiredChannels} • Broken/Offline: ${report.liveBrokenOrOfflineChannels} • Invalid URL: ${report.liveInvalidUrlChannels} • Duplicates: ${report.liveDuplicateGroups}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (report.liveBrokenOrOfflineChannels > 0 || report.liveDuplicateGroups > 0) AmberWarning else EmeraldOnline
                        )
                        Text(
                            text = "Bangladesh (${report.bdTotalChannels}): Playable ${report.bdLivePlayableChannels} • Auth Req ${report.bdAuthRequiredChannels} • Offline ${report.bdBrokenOrOfflineChannels}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // VOD Categories Breakdown
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "VOD Entertainment (${report.totalMediaItems} titles • ${report.totalPlayableMedia} playable)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = SoftPurple
                        )
                        AuditCategoryRow("Movies", report.moviesAudit)
                        AuditCategoryRow("TV Series", report.seriesAudit, includeSeasons = true)
                        AuditCategoryRow("Web Series", report.webSeriesAudit, includeSeasons = true)
                        AuditCategoryRow("Cartoons", report.cartoonsAudit, includeSeasons = report.cartoonsAudit.episodesCount > 0)
                        AuditCategoryRow("Anime", report.animeAudit, includeSeasons = report.animeAudit.episodesCount > 0)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        Text(
                            text = "Missing Metadata: ${report.totalMissingMetadata} • Missing Source: ${report.totalMissingSources} • Duplicates: ${report.totalMediaDuplicates} • Ep Missing Thumbnails: ${report.episodeThumbnailsMissing}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (report.totalMissingSources > 0 || report.totalMediaDuplicates > 0 || report.episodeThumbnailsMissing > 0) AmberWarning else EmeraldOnline
                        )
                    }
                }

                // API & Integration Health
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "API & Engine Status",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "• TMDB API: ${if (report.tmdbConfigured) "Configured (Key active)" else "API Key Not Set (configure TMDB_API_KEY in AI Studio Secrets)"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (report.tmdbConfigured) EmeraldOnline else AmberWarning
                        )
                        Text(
                            text = "• Firestore Cloud & Media3 / OkHttp: Active",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldOnline
                        )
                    }
                }
            }

            if (missingReport != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AmberWarning.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Missing Content & Metadata Report",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = AmberWarning
                        )
                        Text(
                            text = "Incomplete Metadata: ${missingReport.incompleteMetadataCount} • Missing Poster: ${missingReport.missingPosterCount} • Missing Rating: ${missingReport.missingRatingCount} • Missing Trailer: ${missingReport.missingTrailerCount} • Missing Source: ${missingReport.missingSourceCount}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (missingReport.apiStatusMessage.isNotBlank()) {
                            Text(
                                text = missingReport.apiStatusMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (missingReport.tmdbConfigured) ElectricBlueBright else LivePulseRed
                            )
                        }
                        if (missingReport.remoteTmdbMissingTitles.isNotEmpty()) {
                            Text(
                                text = "Top missing trending titles from TMDB (${missingReport.remoteTmdbMissingTitles.size}): ${missingReport.remoteTmdbMissingTitles.take(6).joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ElectricBlueBright
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    enabled = !isRunning,
                    onClick = { onRunAudit(false) },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_run_global_audit_btn")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Run Full Audit", maxLines = 1)
                }
                OutlinedButton(
                    enabled = !isRunning,
                    onClick = { onRunAudit(true) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_check_missing_tmdb_btn")
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("TMDB Missing", maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun AuditCategoryRow(
    label: String,
    summary: MediaCategoryAuditSummary,
    includeSeasons: Boolean = false
) {
    val detail = buildString {
        append("${summary.totalItems} items • ${summary.playableItems} playable")
        if (includeSeasons) {
            append(" • ${summary.seasonsCount}S/${summary.episodesCount}E")
        }
        if (summary.sourceMissingItems > 0) append(" • ${summary.sourceMissingItems} no-src")
        if (summary.missingMetadataItems > 0) append(" • ${summary.missingMetadataItems} meta-gap")
        if (summary.duplicateGroups > 0) append(" • ${summary.duplicateGroups} dup")
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.labelSmall,
            color = if (summary.sourceMissingItems > 0 || summary.duplicateGroups > 0) AmberWarning else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
