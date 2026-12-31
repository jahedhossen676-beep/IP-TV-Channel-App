package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CatalogBackupSummary
import com.example.data.local.DatabaseIntegrityAudit
import com.example.data.local.LocalCatalogStats
import com.example.data.model.FullMetadataSyncState
import com.example.data.model.SyncImportHistorySnapshot
import com.example.data.repository.FirestoreQuotaStatus
import com.example.playback.RealPlaybackVerificationResult
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.SoftPurple
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProductionHealthDashboardTab(
    localStats: LocalCatalogStats,
    audit: DatabaseIntegrityAudit?,
    isAuditing: Boolean,
    isBusy: Boolean,
    quotaStatus: FirestoreQuotaStatus,
    syncState: FullMetadataSyncState,
    importHistory: SyncImportHistorySnapshot,
    backups: List<CatalogBackupSummary>,
    runtimeHealthMap: Map<String, RealPlaybackVerificationResult>,
    probeCacheSize: Int,
    lastMonitorSummary: String,
    totalCountries: Long,
    totalCategories: Long,
    onRunAudit: () -> Unit,
    onSmartBatchVerify: () -> Unit,
    onCreateBackup: () -> Unit,
    onClearProbeCache: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        if (audit == null && !isAuditing) {
            onRunAudit()
        }
    }

    val totalUnique = audit?.totalUniqueChannels ?: localStats.totalChannels
    val verifiedWorking = audit?.verifiedWorkingStreams ?: localStats.verifiedWorkingChannels
    val youtubeLive = audit?.youtubeLiveStreams ?: localStats.youtubeLiveChannels
    val pendingVerification = audit?.pendingVerificationStreams ?: localStats.pendingVerificationChannels
    val tempUnavailable = audit?.temporarilyUnavailableStreams ?: localStats.temporarilyUnavailableChannels
    val expired404 = audit?.expiredOr404Streams ?: localStats.expiredOr404Channels
    val invalidUrls = audit?.invalidUrlStreams ?: localStats.invalidUrlChannels
    val metadataOnly = audit?.metadataOnlyChannels ?: localStats.metadataOnlyChannels
    val dupIdentity = audit?.duplicateIdentityGroups ?: 0L
    val dupUrls = audit?.duplicateStreamUrls ?: 0L
    val httpsLogos = audit?.httpsLogosCount ?: localStats.httpsLogoChannels
    val httpLogos = audit?.httpLogosCount ?: localStats.httpLogoChannels
    val missingLogos = audit?.missingLogosCount ?: localStats.missingLogoChannels

    val runtimePlayedOk = runtimeHealthMap.values.count { it.verifiedWorking }
    val runtimeFailed = runtimeHealthMap.values.count { !it.verifiedWorking }
    val latestBackup = backups.maxByOrNull { it.createdAtMs }
    val dbSizeFormatted = formatBytesReadable(audit?.databaseSizeBytes ?: 0L)
    val roomStatus = audit?.roomStatusLabel ?: if (localStats.totalChannels > 0L) "Ready (${localStats.totalChannels} Rows)" else "Pending Audit"

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_production_health_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = ElectricBlue.copy(alpha = 0.12f)),
                border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.HealthAndSafety,
                            contentDescription = "Production Health",
                            tint = ElectricBlueBright,
                            modifier = Modifier.size(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Production Health & Database Integrity",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (audit != null && audit.auditedAtMs > 0L) {
                                    "Real SQL audit • Updated ${formatTimestamp(audit.auditedAtMs)}"
                                } else {
                                    "Live Room SQLite, Firestore & Player telemetry"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isAuditing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = ElectricBlueBright
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onRunAudit,
                            enabled = !isAuditing,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = CrispWhite),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("prod_health_run_audit_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Run Audit", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onSmartBatchVerify,
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("prod_health_smart_verify_btn")
                        ) {
                            Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Verify 25 Due", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    if (lastMonitorSummary.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = lastMonitorSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Section 1: 30K Channel Catalog & Verification Breakdown
        item {
            SectionHeaderCard(title = "Catalog & Stream Verification (Real SQL)", icon = Icons.Filled.Storage, accent = EmeraldOnline) {
                MetricRow("Total Unique Channels", totalUnique.toString(), EmeraldOnline)
                MetricRow("Verified Working Streams", verifiedWorking.toString(), EmeraldOnline)
                MetricRow("Official YouTube Live", youtubeLive.toString(), ElectricBlueBright)
                MetricRow("Pending Verification", pendingVerification.toString(), AmberWarning)
                MetricRow("Temporarily Unavailable / Timeout", tempUnavailable.toString(), AmberWarning)
                MetricRow("Expired / HTTP 404 Streams", expired404.toString(), LivePulseRed)
                MetricRow("Invalid URL Streams", invalidUrls.toString(), LivePulseRed)
                MetricRow("Metadata Only (Never Marked Working)", metadataOnly.toString(), SoftPurple)
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                MetricRow(
                    "Duplicate Identity Groups",
                    if (audit != null) dupIdentity.toString() else "Pending audit",
                    if (dupIdentity > 0L) AmberWarning else EmeraldOnline
                )
                MetricRow(
                    "Duplicate Stream URLs",
                    if (audit != null) dupUrls.toString() else "Pending audit",
                    if (dupUrls > 0L) AmberWarning else EmeraldOnline
                )
                MetricRow("Total Countries", totalCountries.toString(), ElectricBlueBright)
                MetricRow("Total Categories", totalCategories.toString(), ElectricBlueBright)
            }
        }

        // Section 2: Room Database & Backup Status
        item {
            SectionHeaderCard(title = "Room SQLite & Backup Protection", icon = Icons.Filled.Backup, accent = SoftPurple) {
                MetricRow("Room Database Status", roomStatus, if (totalUnique > 0L) EmeraldOnline else AmberWarning)
                MetricRow("Database Size (DB + WAL + SHM)", dbSizeFormatted, ElectricBlueBright)
                MetricRow("Saved Backup Snapshots", backups.size.toString(), if (backups.isNotEmpty()) EmeraldOnline else AmberWarning)
                MetricRow(
                    "Latest Backup",
                    latestBackup?.let { "${formatTimestamp(it.createdAtMs)} (${it.channelCount} ch)" } ?: "No snapshot yet",
                    if (latestBackup != null) EmeraldOnline else AmberWarning
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onCreateBackup,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("prod_health_create_backup_btn")
                ) {
                    Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Create Pre-Change Backup Snapshot")
                }
            }
        }

        // Section 3: Firestore Sync & Quota Protection
        item {
            val fsIcon = if (quotaStatus.isPaused) Icons.Filled.CloudOff else Icons.Filled.CloudDone
            val fsColor = if (quotaStatus.isPaused) AmberWarning else EmeraldOnline
            val syncMs = maxOf(
                syncState.lastSyncTimeMs ?: 0L,
                quotaStatus.lastSyncCompletedAtMs,
                importHistory.timestampMs
            )
            val lastSyncText = if (syncMs > 0L) formatTimestamp(syncMs) else "No remote sync this session"
            SectionHeaderCard(title = "Firestore Connection, Reads & Sync", icon = fsIcon, accent = fsColor) {
                MetricRow(
                    "Firestore Status",
                    if (quotaStatus.isPaused) "বিরতিতে (কোটা শেষ)" else "Online & Protected",
                    fsColor
                )
                MetricRow("Session Firestore Reads", quotaStatus.sessionReadCount.toString(), ElectricBlueBright)
                MetricRow("Session Cache Hits", quotaStatus.sessionCacheHitCount.toString(), EmeraldOnline)
                if (quotaStatus.isPaused) {
                    MetricRow("Next Safe Resume (BD)", quotaStatus.nextRetryFormattedDhaka(), AmberWarning)
                    MetricRow("Next Safe Resume (UTC)", quotaStatus.nextRetryFormattedUtc(), AmberWarning)
                    Text(
                        text = quotaStatus.bengaliSummaryMessage(),
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberWarning,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                MetricRow("Last Successful Sync", lastSyncText, ElectricBlueBright)
                MetricRow(
                    "Failed Sync Records",
                    maxOf(syncState.failedImports, importHistory.failedImportsCount).toString(),
                    if (syncState.failedImports > 0 || importHistory.failedImportsCount > 0) LivePulseRed else EmeraldOnline
                )
                MetricRow(
                    "Sync Mode",
                    "${syncState.status.name} (Batch Chunked)",
                    SoftPurple
                )
            }
        }

        // Section 4: Player, YouTube Live & Probe Cache Health
        item {
            SectionHeaderCard(title = "Player, YouTube Live & Cache Health", icon = Icons.Filled.PlayCircle, accent = ElectricBlueBright) {
                MetricRow("Runtime Verified Playing", runtimePlayedOk.toString(), EmeraldOnline)
                MetricRow(
                    "Runtime Playback Failures",
                    runtimeFailed.toString(),
                    if (runtimeFailed > 0) LivePulseRed else EmeraldOnline
                )
                MetricRow("YouTube Live Catalog Entries", youtubeLive.toString(), ElectricBlueBright)
                MetricRow("Active Probe Cache Entries", probeCacheSize.toString(), SoftPurple)
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onClearProbeCache,
                    enabled = probeCacheSize > 0,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Clear Stream Probe Cache")
                }
            }
        }

        // Section 5: Channel Logo Loading Status
        item {
            val totalCheckedLogos = httpsLogos + httpLogos + missingLogos
            SectionHeaderCard(title = "Channel Logo Status", icon = Icons.Filled.Image, accent = EmeraldOnline) {
                MetricRow("HTTPS Secure Logos", httpsLogos.toString(), EmeraldOnline)
                MetricRow("HTTP Legacy Logos", httpLogos.toString(), if (httpLogos > 0L) AmberWarning else EmeraldOnline)
                MetricRow("Missing Logos (Fallback Initials)", missingLogos.toString(), if (missingLogos > 0L) AmberWarning else EmeraldOnline)
                val coveragePct = if (totalCheckedLogos > 0L) {
                    (((httpsLogos + httpLogos) * 100.0) / totalCheckedLogos).toInt()
                } else 0
                MetricRow("Logo URL Coverage", "$coveragePct%", if (coveragePct >= 75) EmeraldOnline else AmberWarning)
            }
        }

        item {
            val ctxHint = if (context.packageName.isNotBlank()) "Note: All counts reflect real Room SQLite, Firestore session telemetry, and runtime player observations." else ""
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Icon(
                    imageVector = if (quotaStatus.isPaused) Icons.Filled.Warning else Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = if (quotaStatus.isPaused) AmberWarning else EmeraldOnline,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = ctxHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionHeaderCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    content: @Composable () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            content()
        }
    }
}

@Composable
private fun MetricRow(
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1
        )
    }
}

private fun formatBytesReadable(bytes: Long): String {
    if (bytes <= 0L) return "Pending / In-Memory"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(Locale.US, "%.2f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.1f KB", kb)
        else -> "$bytes B"
    }
}

private fun formatTimestamp(ms: Long): String {
    if (ms <= 0L) return "—"
    return SimpleDateFormat("dd MMM HH:mm", Locale.US).format(Date(ms))
}
