package com.example.ui.screens.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.data.model.CatalogMetrics
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.playback.PlaybackCheckStatus
import com.example.playback.PlaybackVerificationChecklist
import com.example.playback.YouTubeVerificationStatus
import com.example.playback.currentAndroidVersionLabel
import com.example.playback.currentDeviceModelLabel
import com.example.playback.formatQaTestDate
import com.example.playback.formatYouTubeStateLabel
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldOnline

data class CatalogAndQaReportSnapshot(
    val generatedAt: String,
    val globalTotal: Long,
    val globalWorking: Long,
    val globalDirectHls: Long,
    val globalYoutubeLive: Long,
    val globalYoutubeVodOffline: Long,
    val globalUnverified: Long,
    val globalAuthRequired: Long,
    val globalBroken: Long,
    val globalTempUnavailable: Long,
    val globalInvalidUrl: Long,
    val bdTotal: Int,
    val bdWorking: Int,
    val bdDirectHls: Int,
    val bdYoutubeLive: Int,
    val bdYoutubeVodOffline: Int,
    val bdUnverified: Int,
    val bdAuthRequired: Int,
    val bdHttp404: Int,
    val bdHttp403: Int,
    val bdTempUnavailable: Int,
    val bdInvalidUrl: Int,
    val qaPassed: Int,
    val qaFailed: Int,
    val qaPending: Int,
    val lastHealthCheckLabel: String
)

object AdminReportExporter {

    fun computeSnapshot(
        allChannels: List<Channel>,
        deviceChecklists: Map<String, PlaybackVerificationChecklist>,
        lastHealthCheckMs: Long?,
        serverMetrics: CatalogMetrics = CatalogMetrics(),
        nowMs: Long = System.currentTimeMillis()
    ): CatalogAndQaReportSnapshot {
        val bdChannels = allChannels.filter { it.countryCode.equals("BD", ignoreCase = true) }
        val playableIds = allChannels.filter { it.isLivePlayable }.map { it.id }.toSet()

        val qaPassed = playableIds.count { deviceChecklists[it]?.status == PlaybackCheckStatus.PASSED }
        val qaFailed = playableIds.count { deviceChecklists[it]?.status == PlaybackCheckStatus.FAILED }
        val qaPending = (playableIds.size - qaPassed - qaFailed).coerceAtLeast(0)

        val totalGlobal = if (serverMetrics.fromServerAggregation) serverMetrics.totalRecords else allChannels.size.toLong()
        val workingGlobal = if (serverMetrics.fromServerAggregation) serverMetrics.verifiedLiveStreams else allChannels.count { it.isLivePlayable }.toLong()
        val unverifiedGlobal = if (serverMetrics.fromServerAggregation) serverMetrics.unverifiedChannels else allChannels.count { it.isUnverified }.toLong()
        val brokenGlobal = if (serverMetrics.fromServerAggregation) serverMetrics.brokenChannels else allChannels.count { it.status == ChannelStatus.BROKEN.value }.toLong()
        val authGlobal = if (serverMetrics.fromServerAggregation) serverMetrics.authRequiredChannels else allChannels.count { it.isAuthRequired }.toLong()
        val invalidGlobal = if (serverMetrics.fromServerAggregation) serverMetrics.invalidUrlChannels else allChannels.count { it.isInvalidUrl }.toLong()

        val healthCheckStr = if (lastHealthCheckMs != null && lastHealthCheckMs > 0L) {
            formatQaTestDate(lastHealthCheckMs)
        } else {
            "Not run yet in this session"
        }

        return CatalogAndQaReportSnapshot(
            generatedAt = formatQaTestDate(nowMs),
            globalTotal = totalGlobal,
            globalWorking = workingGlobal,
            globalDirectHls = allChannels.count { it.isLivePlayable && !it.isYouTubeEmbed }.toLong(),
            globalYoutubeLive = allChannels.count { it.isLivePlayable && it.isYouTubeEmbed }.toLong(),
            globalYoutubeVodOffline = allChannels.count { !it.isLivePlayable && it.hasOfficialYouTubeChannel }.toLong(),
            globalUnverified = unverifiedGlobal,
            globalAuthRequired = authGlobal,
            globalBroken = brokenGlobal,
            globalTempUnavailable = allChannels.count { it.isTempUnavailable }.toLong(),
            globalInvalidUrl = invalidGlobal,
            bdTotal = bdChannels.size,
            bdWorking = bdChannels.count { it.isLivePlayable },
            bdDirectHls = bdChannels.count { it.isLivePlayable && !it.isYouTubeEmbed },
            bdYoutubeLive = bdChannels.count { it.isLivePlayable && it.isYouTubeEmbed },
            bdYoutubeVodOffline = bdChannels.count { !it.isLivePlayable && it.hasOfficialYouTubeChannel },
            bdUnverified = bdChannels.count { it.isUnverified },
            bdAuthRequired = bdChannels.count { it.isAuthRequired },
            bdHttp404 = bdChannels.count { it.isHttp404 },
            bdHttp403 = bdChannels.count { it.isHttp403 },
            bdTempUnavailable = bdChannels.count { it.isTempUnavailable },
            bdInvalidUrl = bdChannels.count { it.isInvalidUrl },
            qaPassed = qaPassed,
            qaFailed = qaFailed,
            qaPending = qaPending,
            lastHealthCheckLabel = healthCheckStr
        )
    }

    fun buildTextReport(
        allChannels: List<Channel>,
        deviceChecklists: Map<String, PlaybackVerificationChecklist>,
        lastHealthCheckMs: Long?,
        serverMetrics: CatalogMetrics = CatalogMetrics(),
        context: Context? = null
    ): String {
        val snap = computeSnapshot(allChannels, deviceChecklists, lastHealthCheckMs, serverMetrics)
        return buildString {
            appendLine("=== IP TV CHANNEL — ADMIN & DEVICE QA REPORT ===")
            appendLine("Generated: ${snap.generatedAt}")
            appendLine("Device: ${currentDeviceModelLabel()} | ${currentAndroidVersionLabel()}")
            appendLine("Last Health Check: ${snap.lastHealthCheckLabel}")
            appendLine()
            appendLine("[1] GLOBAL CATALOG SUMMARY")
            appendLine("Total Channels: ${snap.globalTotal}")
            appendLine("Working Live: ${snap.globalWorking} (Direct/HLS: ${snap.globalDirectHls}, YouTube Live: ${snap.globalYoutubeLive})")
            appendLine("YouTube VOD/Offline: ${snap.globalYoutubeVodOffline}")
            appendLine("Unverified: ${snap.globalUnverified}")
            appendLine("Authorization Required: ${snap.globalAuthRequired}")
            appendLine("Broken/Unavailable: ${snap.globalBroken} (Temp Unavail: ${snap.globalTempUnavailable}, Invalid URL: ${snap.globalInvalidUrl})")
            appendLine()
            appendLine("[2] BANGLADESH (BD) CHANNEL REPORT")
            appendLine("Total BD Channels: ${snap.bdTotal}")
            appendLine("Working: ${snap.bdWorking} (Direct HLS: ${snap.bdDirectHls}, Official YouTube Live: ${snap.bdYoutubeLive})")
            appendLine("YouTube VOD/Offline: ${snap.bdYoutubeVodOffline}")
            appendLine("Unverified: ${snap.bdUnverified}")
            appendLine("HTTP 404: ${snap.bdHttp404} | HTTP 403: ${snap.bdHttp403} | Auth Required: ${snap.bdAuthRequired} | Temp Unavailable: ${snap.bdTempUnavailable} | Invalid URL: ${snap.bdInvalidUrl}")
            appendLine()
            appendLine("[3] REAL ANDROID DEVICE QA SUMMARY")
            appendLine("Passed (6/6): ${snap.qaPassed} | Failed: ${snap.qaFailed} | Pending Physical Test: ${snap.qaPending}")
            val recorded = deviceChecklists.values.sortedByDescending { it.updatedAtMs }
            if (recorded.isNotEmpty()) {
                appendLine("Recorded Checks (${recorded.size}):")
                recorded.take(50).forEach { qa ->
                    val err = qa.effectiveErrorSummary().ifBlank { "None" }
                    appendLine(
                        "- ${qa.channelName.ifBlank { qa.channelId }} [${qa.status.name} ${qa.passedChecksCount}/6] | " +
                            "Device: ${qa.deviceModel.ifBlank { "Unspecified" }} | " +
                            "OS: ${qa.androidVersion.ifBlank { "Unspecified" }} | " +
                            "Date: ${qa.testDate.ifBlank { "-" }} | " +
                            "Error: $err"
                    )
                }
            }
            val bdYtChannels = allChannels
                .filter { it.countryCode.equals("BD", ignoreCase = true) && it.isLivePlayable && it.isYouTubeEmbed }
                .sortedBy { it.name.lowercase() }
            if (bdYtChannels.isNotEmpty()) {
                appendLine()
                appendLine("[4] BD YOUTUBE LIVE VERIFICATION (${bdYtChannels.size} CHANNELS)")
                bdYtChannels.forEach { ch ->
                    val qa = deviceChecklists[ch.id]
                    val ytStatus = qa?.resolvedYouTubeStatus() ?: YouTubeVerificationStatus.DEVICE_TEST_PENDING
                    val onReadyLabel = if (qa?.ytOnReadyFired == true) "Fired" else "No"
                    val stateLabel = formatYouTubeStateLabel(qa?.ytLastStateCode)
                    val firstFrameLabel = if (qa?.autoFirstFrameObserved == true) "Yes" else "No"
                    val errCodeLabel = qa?.ytErrorCode?.toString() ?: "None"
                    val modelLabel = qa?.deviceModel?.ifBlank { "Not tested" } ?: "Not tested"
                    val dateLabel = qa?.testDate?.ifBlank { "Pending" } ?: "Pending"
                    appendLine(
                        "- ${ch.name} [${ytStatus.displayLabel}] | onReady: $onReadyLabel | State: $stateLabel | " +
                            "FirstFrame: $firstFrameLabel | ErrorCode: $errCodeLabel | Device: $modelLabel | Date: $dateLabel"
                    )
                }
            }
            val qaMatrix = com.example.playback.DeviceQaCompatibilityMatrix.evaluate(context, deviceChecklists, allChannels)
            appendLine()
            appendLine("[5] 16-POINT ANDROID DEVICE QA COMPATIBILITY AUDIT")
            appendLine("Passed: ${qaMatrix.passedCount} | Device Test Pending: ${qaMatrix.pendingCount} | Failed: ${qaMatrix.failedCount}")
            qaMatrix.results.forEach { res ->
                appendLine("- ${res.id.titleEn} [${res.status.displayLabel}] (${res.id.category}): ${res.detail}")
            }

            val workingCh = allChannels.count { it.isLivePlayable }
            val tempUnavail = allChannels.count { it.isTempUnavailable }
            val expiredCh = allChannels.count { it.isHttp404 || it.isHttp403 || it.isInvalidUrl }
            val noLive = allChannels.count { !it.isLivePlayable && !it.isTempUnavailable && !it.isHttp404 && !it.isHttp403 && !it.isInvalidUrl }
            val backupAvail = allChannels.count { it.hasOfficialYouTubeChannel || it.officialWebsite.isNotBlank() }
            val repairedCh = allChannels.count { it.streamVerified && it.isLivePlayable }
            val failedChList = allChannels.filter { it.isHttp404 || it.isHttp403 || it.isInvalidUrl || it.status == "broken" }
            appendLine()
            appendLine("[6] LIVE TV CHANNEL REPAIR & AUDIT REPORT")
            appendLine("Total Channels: ${allChannels.size}")
            appendLine("Working Channels: $workingCh | Repaired & Verified: $repairedCh")
            appendLine("Temporarily Unavailable: $tempUnavail | Expired Streams (404/403/Invalid): $expiredCh")
            appendLine("No Active Livestream: $noLive | Backup Sources Available: $backupAvail")
            appendLine("Failed Repairs (${failedChList.size}):")
            if (failedChList.isEmpty()) {
                appendLine("  None - all channels operational or gracefully handled.")
            } else {
                failedChList.take(30).forEach { ch ->
                    val reason = if (ch.isHttp404) "HTTP 404 Not Found" else if (ch.isHttp403) "HTTP 403 Forbidden" else if (ch.isInvalidUrl) "Invalid Stream URL" else "Unresolved Error"
                    appendLine("  - ${ch.name} (${ch.countryCode}) [${ch.id}]: $reason")
                }
            }
        }
    }

    private fun jsonStr(value: String): String = buildString {
        append('"')
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
        append('"')
    }

    fun buildJsonReport(
        allChannels: List<Channel>,
        deviceChecklists: Map<String, PlaybackVerificationChecklist>,
        lastHealthCheckMs: Long?,
        serverMetrics: CatalogMetrics = CatalogMetrics(),
        context: Context? = null
    ): String {
        val snap = computeSnapshot(allChannels, deviceChecklists, lastHealthCheckMs, serverMetrics)
        val recorded = deviceChecklists.values.sortedByDescending { it.updatedAtMs }
        return buildString {
            appendLine("{")
            appendLine("  \"generatedAt\": ${jsonStr(snap.generatedAt)},")
            appendLine("  \"deviceModel\": ${jsonStr(currentDeviceModelLabel())},")
            appendLine("  \"androidVersion\": ${jsonStr(currentAndroidVersionLabel())},")
            appendLine("  \"lastHealthCheck\": ${jsonStr(snap.lastHealthCheckLabel)},")
            appendLine("  \"global\": {")
            appendLine("    \"total\": ${snap.globalTotal},")
            appendLine("    \"working\": ${snap.globalWorking},")
            appendLine("    \"directHls\": ${snap.globalDirectHls},")
            appendLine("    \"youtubeLive\": ${snap.globalYoutubeLive},")
            appendLine("    \"youtubeVodOffline\": ${snap.globalYoutubeVodOffline},")
            appendLine("    \"unverified\": ${snap.globalUnverified},")
            appendLine("    \"authRequired\": ${snap.globalAuthRequired},")
            appendLine("    \"broken\": ${snap.globalBroken},")
            appendLine("    \"tempUnavailable\": ${snap.globalTempUnavailable},")
            appendLine("    \"invalidUrl\": ${snap.globalInvalidUrl}")
            appendLine("  },")
            appendLine("  \"bangladesh\": {")
            appendLine("    \"total\": ${snap.bdTotal},")
            appendLine("    \"working\": ${snap.bdWorking},")
            appendLine("    \"directHls\": ${snap.bdDirectHls},")
            appendLine("    \"youtubeLive\": ${snap.bdYoutubeLive},")
            appendLine("    \"youtubeVodOffline\": ${snap.bdYoutubeVodOffline},")
            appendLine("    \"unverified\": ${snap.bdUnverified},")
            appendLine("    \"authRequired\": ${snap.bdAuthRequired},")
            appendLine("    \"http404\": ${snap.bdHttp404},")
            appendLine("    \"http403\": ${snap.bdHttp403},")
            appendLine("    \"tempUnavailable\": ${snap.bdTempUnavailable},")
            appendLine("    \"invalidUrl\": ${snap.bdInvalidUrl}")
            appendLine("  },")
            appendLine("  \"deviceQa\": {")
            appendLine("    \"passed\": ${snap.qaPassed},")
            appendLine("    \"failed\": ${snap.qaFailed},")
            appendLine("    \"pending\": ${snap.qaPending},")
            if (recorded.isEmpty()) {
                appendLine("    \"records\": []")
            } else {
                appendLine("    \"records\": [")
                recorded.forEachIndexed { idx, qa ->
                    val comma = if (idx < recorded.lastIndex) "," else ""
                    appendLine("      {")
                    appendLine("        \"channelId\": ${jsonStr(qa.channelId)},")
                    appendLine("        \"channelName\": ${jsonStr(qa.channelName)},")
                    appendLine("        \"playbackMethod\": ${jsonStr(qa.playbackMethod)},")
                    appendLine("        \"status\": ${jsonStr(qa.status.key)},")
                    appendLine("        \"passedChecks\": ${qa.passedChecksCount},")
                    appendLine("        \"failedChecks\": ${qa.failedChecksCount},")
                    appendLine("        \"deviceModel\": ${jsonStr(qa.deviceModel)},")
                    appendLine("        \"androidVersion\": ${jsonStr(qa.androidVersion)},")
                    appendLine("        \"testDate\": ${jsonStr(qa.testDate)},")
                    appendLine("        \"errorDetails\": ${jsonStr(qa.effectiveErrorSummary())},")
                    appendLine("        \"notes\": ${jsonStr(qa.notes)},")
                    appendLine("        \"ytVerificationStatus\": ${jsonStr(qa.resolvedYouTubeStatus().displayLabel)},")
                    appendLine("        \"ytOnReadyFired\": ${qa.ytOnReadyFired},")
                    appendLine("        \"ytLastStateCode\": ${qa.ytLastStateCode?.toString() ?: "null"},")
                    appendLine("        \"ytErrorCode\": ${qa.ytErrorCode?.toString() ?: "null"}")
                    appendLine("      }$comma")
                }
                appendLine("    ]")
            }
            appendLine("  },")
            val bdYtChannels = allChannels
                .filter { it.countryCode.equals("BD", ignoreCase = true) && it.isLivePlayable && it.isYouTubeEmbed }
                .sortedBy { it.name.lowercase() }
            if (bdYtChannels.isEmpty()) {
                appendLine("  \"bdYoutubeVerification\": [],")
            } else {
                appendLine("  \"bdYoutubeVerification\": [")
                bdYtChannels.forEachIndexed { idx, ch ->
                    val qa = deviceChecklists[ch.id]
                    val ytStatus = qa?.resolvedYouTubeStatus() ?: YouTubeVerificationStatus.DEVICE_TEST_PENDING
                    val comma = if (idx < bdYtChannels.lastIndex) "," else ""
                    appendLine("    {")
                    appendLine("      \"channelId\": ${jsonStr(ch.id)},")
                    appendLine("      \"channelName\": ${jsonStr(ch.name)},")
                    appendLine("      \"status\": ${jsonStr(ytStatus.displayLabel)},")
                    appendLine("      \"onReady\": ${qa?.ytOnReadyFired == true},")
                    appendLine("      \"state\": ${jsonStr(formatYouTubeStateLabel(qa?.ytLastStateCode))},")
                    appendLine("      \"firstFrame\": ${qa?.autoFirstFrameObserved == true},")
                    appendLine("      \"errorCode\": ${qa?.ytErrorCode?.toString() ?: "null"},")
                    appendLine("      \"deviceModel\": ${jsonStr(qa?.deviceModel.orEmpty())},")
                    appendLine("      \"testDate\": ${jsonStr(qa?.testDate.orEmpty())}")
                    appendLine("    }$comma")
                }
                appendLine("  ],")
            }
            val qaMatrix = com.example.playback.DeviceQaCompatibilityMatrix.evaluate(context, deviceChecklists, allChannels)
            appendLine("  \"compatibilityMatrix\":")
            appendLine(qaMatrix.exportAsJson().prependIndent("    "))
            append("}")
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun shareTextReport(context: Context, subject: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Export IP TV Report"))
        }
    }
}

@Composable
fun AdminExportReportDialog(
    allChannels: List<Channel>,
    deviceChecklists: Map<String, PlaybackVerificationChecklist>,
    lastHealthCheckMs: Long?,
    serverMetrics: CatalogMetrics = CatalogMetrics(),
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var formatJson by remember { mutableStateOf(false) }

    val reportText = remember(allChannels, deviceChecklists, lastHealthCheckMs, serverMetrics, formatJson, context) {
        if (formatJson) {
            AdminReportExporter.buildJsonReport(allChannels, deviceChecklists, lastHealthCheckMs, serverMetrics, context)
        } else {
            AdminReportExporter.buildTextReport(allChannels, deviceChecklists, lastHealthCheckMs, serverMetrics, context)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Export Catalog & QA Report", style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !formatJson,
                        onClick = { formatJson = false },
                        label = { Text("Summary Text") },
                        modifier = Modifier.testTag("export_format_text_chip")
                    )
                    FilterChip(
                        selected = formatJson,
                        onClick = { formatJson = true },
                        label = { Text("JSON") },
                        modifier = Modifier.testTag("export_format_json_chip")
                    )
                }
            }
        },
        text = {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
            ) {
                Text(
                    text = reportText,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        AdminReportExporter.copyToClipboard(context, "IP TV Channel Report", reportText)
                        onFeedback("Report copied to clipboard")
                    },
                    modifier = Modifier.testTag("export_copy_report_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Copy")
                }
                Button(
                    onClick = {
                        AdminReportExporter.shareTextReport(
                            context,
                            "IP TV Channel Audit & Device QA Report",
                            reportText
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    modifier = Modifier.testTag("export_share_report_button")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Share", color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
