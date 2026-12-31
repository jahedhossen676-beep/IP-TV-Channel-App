package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Channel
import com.example.data.network.OfficialDiscoveryReport
import com.example.playback.PlaybackCheckStatus
import com.example.playback.PlaybackVerificationChecklist
import com.example.ui.components.ChannelLogoAvatar
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.SoftPurple
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatCheckTimestamp(ms: Long?): String {
    if (ms == null) return "Not checked yet"
    val diffMin = ((System.currentTimeMillis() - ms) / 60_000L).coerceAtLeast(0L)
    val rel = if (diffMin == 0L) "just now" else "${diffMin}m ago"
    val formatted = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))
    return "$formatted ($rel)"
}

@Composable
fun BangladeshHealthSummaryCard(
    bdChannels: List<Channel>,
    lastCheckedMs: Long?,
    isBusy: Boolean,
    lastDiscoveryReport: OfficialDiscoveryReport? = null,
    deviceChecklists: Map<String, PlaybackVerificationChecklist> = emptyMap(),
    cooldownHostsCount: Int = 0,
    onClearCooldowns: () -> Unit = {},
    onDiscoverOfficialBd: () -> Unit = {},
    onRecheckBd: () -> Unit,
    onOpenReport: () -> Unit,
    onExportReport: (() -> Unit)? = null
) {
    val total = bdChannels.size
    val working = bdChannels.count { it.isLivePlayable }
    val workingDirect = bdChannels.count { it.isLivePlayable && !it.isYouTubeEmbed }
    val workingYoutube = bdChannels.count { it.isLivePlayable && it.isYouTubeEmbed }
    val deviceVerifiedCount = bdChannels.count { ch ->
        deviceChecklists[ch.id]?.status == PlaybackCheckStatus.PASSED
    }
    val unverified = bdChannels.count { it.isUnverified }
    val unverifiedWithYt = bdChannels.count { it.isUnverified && it.hasOfficialYouTubeChannel }
    val unverifiedNoYt = unverified - unverifiedWithYt
    val totalYtVodOffline = bdChannels.count { !it.isLivePlayable && it.hasOfficialYouTubeChannel }
    val http404 = bdChannels.count { it.isHttp404 }
    val http403 = bdChannels.count { it.isHttp403 }
    val authReq = bdChannels.count { it.isAuthRequired }
    val tempUnavailable = bdChannels.count { it.isTempUnavailable }
    val invalidUrl = bdChannels.count { it.isInvalidUrl }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_bd_health_card"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "🇧🇩 BD • বাংলাদেশ Channel Health",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Last: ${formatCheckTimestamp(lastCheckedMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BdMiniMetric("Total BD", total.toString(), ElectricBlueBright, Modifier.weight(1f))
                BdMiniMetric("Working", "$working (${workingDirect}D+${workingYoutube}YT)", EmeraldOnline, Modifier.weight(1f))
                BdMiniMetric("Unverified", unverified.toString(), SoftPurple, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BdMiniMetric("HTTP 404", http404.toString(), LivePulseRed, Modifier.weight(1f))
                BdMiniMetric("HTTP 403", http403.toString(), AmberWarning, Modifier.weight(1f))
                BdMiniMetric("Auth Req", authReq.toString(), AmberWarning, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BdMiniMetric("Temp Unavail", tempUnavailable.toString(), LivePulseRed, Modifier.weight(1f))
                BdMiniMetric("Invalid URL", invalidUrl.toString(), LivePulseRed, Modifier.weight(1f))
                BdMiniMetric("Device QA", "$deviceVerifiedCount/$working", ElectricBlueBright, Modifier.weight(1f))
            }
            if (unverified > 0 || totalYtVodOffline > 0) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = SoftPurple.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, SoftPurple.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "YouTube Breakdown: $workingYoutube Live • $totalYtVodOffline VOD/Offline ($unverifiedWithYt Unverified + ${totalYtVodOffline - unverifiedWithYt} 404/Auth) • $unverifiedNoYt No-YouTube",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (cooldownHostsCount > 0) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AmberWarning.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "HTTP 429 Cooldown active for $cooldownHostsCount host(s)",
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberWarning,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        TextButton(onClick = onClearCooldowns) {
                            Text("Clear", color = AmberWarning)
                        }
                    }
                }
            }

            lastDiscoveryReport?.let { report ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ElectricBlue.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = report.toSummaryString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Button(
                enabled = !isBusy,
                onClick = onDiscoverOfficialBd,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_discover_bd_button"),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
            ) {
                Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text("Discover Official BD Sources", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    enabled = !isBusy,
                    onClick = onRecheckBd,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_recheck_bd_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Recheck BD", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onOpenReport,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_bd_report_button")
                ) {
                    Icon(Icons.Filled.Assessment, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("BD Report", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (onExportReport != null) {
                OutlinedButton(
                    onClick = onExportReport,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_bd_export_report_button")
                ) {
                    Text("Export Full BD & Device QA Report", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun BdMiniMetric(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun BangladeshHealthReportDialog(
    bdChannels: List<Channel>,
    lastCheckedMs: Long?,
    isBusy: Boolean,
    deviceChecklists: Map<String, PlaybackVerificationChecklist> = emptyMap(),
    onDismiss: () -> Unit,
    onRecheckChannel: (Channel) -> Unit,
    onEditChannel: (Channel) -> Unit,
    onExportReport: (() -> Unit)? = null
) {
    var filterKey by rememberSaveable { mutableStateOf("All") }
    val sorted = remember(bdChannels, filterKey) {
        bdChannels.filter { ch ->
            when (filterKey) {
                "working" -> ch.isLivePlayable
                "youtube" -> ch.isLivePlayable && ch.isYouTubeEmbed
                "yt_vod" -> !ch.isLivePlayable && ch.hasOfficialYouTubeChannel
                "http_404" -> ch.isHttp404
                "http_403" -> ch.isHttp403
                "auth_required" -> ch.isAuthRequired
                "temp_unavailable" -> ch.isTempUnavailable
                "invalid_url" -> ch.isInvalidUrl
                "unverified" -> ch.isUnverified
                else -> true
            }
        }.sortedWith(
            compareBy<Channel> {
                when {
                    it.isLivePlayable -> 0
                    it.isAuthRequired -> 1
                    it.isHttp403 -> 2
                    it.isHttp404 -> 3
                    it.isTempUnavailable -> 4
                    it.isInvalidUrl -> 5
                    else -> 6
                }
            }.thenBy { it.name.lowercase() }
        )
    }

    val counts = remember(bdChannels) {
        mapOf(
            "All" to bdChannels.size,
            "working" to bdChannels.count { it.isLivePlayable },
            "youtube" to bdChannels.count { it.isLivePlayable && it.isYouTubeEmbed },
            "yt_vod" to bdChannels.count { !it.isLivePlayable && it.hasOfficialYouTubeChannel },
            "http_404" to bdChannels.count { it.isHttp404 },
            "http_403" to bdChannels.count { it.isHttp403 },
            "auth_required" to bdChannels.count { it.isAuthRequired },
            "temp_unavailable" to bdChannels.count { it.isTempUnavailable },
            "invalid_url" to bdChannels.count { it.isInvalidUrl },
            "unverified" to bdChannels.count { it.isUnverified }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("🇧🇩 Bangladesh Health Report", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "Total: ${bdChannels.size} • Last check: ${formatCheckTimestamp(lastCheckedMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "All" to "All",
                        "working" to "Working",
                        "youtube" to "YouTube Live",
                        "yt_vod" to "YT VOD/Offline",
                        "http_404" to "HTTP 404",
                        "http_403" to "HTTP 403",
                        "auth_required" to "Auth Req",
                        "temp_unavailable" to "Temp Unavail",
                        "unverified" to "Unverified",
                        "invalid_url" to "Invalid"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = filterKey == key,
                            onClick = { filterKey = key },
                            label = { Text("$label (${counts[key] ?: 0})", maxLines = 1) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sorted, key = { "bdr_${it.id}" }) { ch ->
                        val badgeText = ch.granularStatusLabel().uppercase()
                        val badgeColor = when {
                            ch.isLivePlayable -> EmeraldOnline
                            ch.isAuthRequired || ch.isHttp403 -> AmberWarning
                            ch.isHttp404 || ch.isInvalidUrl || ch.isTempUnavailable -> LivePulseRed
                            else -> SoftPurple
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ChannelLogoAvatar(logoUrl = ch.logoUrl, channelName = ch.name, size = 36.dp)
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = ch.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val qa = deviceChecklists[ch.id]
                                    val qaLabel = when (qa?.status) {
                                        PlaybackCheckStatus.PASSED -> "Device QA 6/6"
                                        PlaybackCheckStatus.FAILED -> "Device Issue (${qa.failedChecksCount})"
                                        else -> "Pending Device QA"
                                    }
                                    Text(
                                        text = "$badgeText • ${ch.effectivePlaybackMethod().displayLabel} • $qaLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = badgeColor
                                    )
                                    if (!ch.isLivePlayable && ch.healthError.isNotBlank()) {
                                        Text(
                                            text = ch.healthError,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (ch.officialWebsite.isNotBlank()) {
                                        Text(
                                            text = ch.officialWebsite,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricBlueBright,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (ch.streamUrl.isNotBlank() || (ch.isYouTubeEmbed && (ch.hasYouTubeLiveVideo || ch.hasOfficialYouTubeChannel))) {
                                    IconButton(
                                        enabled = !isBusy,
                                        onClick = { onRecheckChannel(ch) }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = "Re-test ${ch.name}",
                                            tint = ElectricBlueBright
                                        )
                                    }
                                }
                                IconButton(
                                    enabled = !isBusy,
                                    onClick = { onEditChannel(ch) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "Edit ${ch.name}",
                                        tint = SoftPurple
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onExportReport != null) {
                    OutlinedButton(
                        onClick = onExportReport,
                        modifier = Modifier.testTag("bd_report_dialog_export_button")
                    ) {
                        Text("Export")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    )
}
