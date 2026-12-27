package com.example.ui.screens.qa

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.Channel
import com.example.data.preferences.AppPreferences
import com.example.playback.DeviceQaCheckId
import com.example.playback.DeviceQaCompatibilityMatrix
import com.example.playback.DeviceQaItemStatus
import com.example.playback.PlaybackCheckStatus
import com.example.playback.PlaybackVerificationChecklist
import com.example.playback.YouTubeVerificationStatus
import com.example.playback.currentAndroidVersionLabel
import com.example.playback.currentDeviceModelLabel
import com.example.playback.formatYouTubeStateLabel
import com.example.ui.components.ChannelLogoAvatar
import com.example.ui.screens.admin.AdminExportReportDialog
import com.example.ui.screens.player.PlaybackChecklistDialog
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.SoftPurple
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceQaScreen(
    channels: List<Channel>,
    onBack: () -> Unit,
    onPlayChannel: (Channel) -> Unit
) {
    val context = LocalContext.current
    val preferences = remember(context) { AppPreferences(context.applicationContext) }
    val checklists by preferences.playbackChecklistsFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showExportDialog by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Real Device Playback QA", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("device_qa_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showExportDialog = true },
                        modifier = Modifier.testTag("device_qa_export_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Export Device QA Report"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        DeviceQaContent(
            channels = channels,
            deviceChecklists = checklists,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .testTag("device_qa_screen"),
            onPlayChannel = onPlayChannel,
            onSaveChecklist = { updated ->
                coroutineScope.launch {
                    preferences.savePlaybackChecklist(updated)
                    snackbarHostState.showSnackbar("Saved Device QA for ${updated.channelName.ifBlank { updated.channelId }}")
                }
            },
            onOpenExportReport = { showExportDialog = true }
        )
    }

    if (showExportDialog) {
        AdminExportReportDialog(
            allChannels = channels,
            deviceChecklists = checklists,
            lastHealthCheckMs = null,
            onDismiss = { showExportDialog = false },
            onFeedback = { msg ->
                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceQaContent(
    channels: List<Channel>,
    deviceChecklists: Map<String, PlaybackVerificationChecklist>,
    modifier: Modifier = Modifier,
    onPlayChannel: ((Channel) -> Unit)? = null,
    onSaveChecklist: (PlaybackVerificationChecklist) -> Unit,
    onOpenExportReport: () -> Unit
) {
    val priorityYtOrder = remember {
        listOf("iptv_Channel24_bd", "iptv_ATNNews_bd", "iptv_SomoyNewsTV_bd", "iptv_JamunaTV_bd")
    }

    val playableChannels = remember(channels) {
        channels.filter { it.isLivePlayable }
            .sortedWith(compareBy<Channel> { !it.countryCode.equals("BD", ignoreCase = true) }.thenBy { it.name.lowercase() })
    }
    val bdYtChannels = remember(playableChannels, priorityYtOrder) {
        playableChannels.filter {
            it.countryCode.equals("BD", ignoreCase = true) && it.isYouTubeEmbed
        }.sortedWith(
            compareBy<Channel> { ch ->
                val idx = priorityYtOrder.indexOf(ch.id)
                if (idx >= 0) idx else priorityYtOrder.size
            }.thenBy { it.name.lowercase() }
        )
    }
    val bdYtStatusCounts = remember(bdYtChannels, deviceChecklists) {
        val counts = YouTubeVerificationStatus.entries.associateWith { 0 }.toMutableMap()
        bdYtChannels.forEach { ch ->
            val st = deviceChecklists[ch.id]?.resolvedYouTubeStatus() ?: YouTubeVerificationStatus.DEVICE_TEST_PENDING
            counts[st] = (counts[st] ?: 0) + 1
        }
        counts
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filterKey by rememberSaveable { mutableStateOf("all") }
    var editingChannel by remember { mutableStateOf<Channel?>(null) }

    val passedCount = remember(playableChannels, deviceChecklists) {
        playableChannels.count { deviceChecklists[it.id]?.status == PlaybackCheckStatus.PASSED }
    }
    val failedCount = remember(playableChannels, deviceChecklists) {
        playableChannels.count { deviceChecklists[it.id]?.status == PlaybackCheckStatus.FAILED }
    }
    val pendingCount = (playableChannels.size - passedCount - failedCount).coerceAtLeast(0)
    val bdPlayableCount = remember(playableChannels) {
        playableChannels.count { it.countryCode.equals("BD", ignoreCase = true) }
    }

    val filtered = remember(playableChannels, bdYtChannels, deviceChecklists, searchQuery, filterKey) {
        val q = searchQuery.trim()
        val baseList = if (filterKey == "bd_yt") bdYtChannels else playableChannels
        baseList.filter { ch ->
            val qaStatus = deviceChecklists[ch.id]?.status ?: PlaybackCheckStatus.PENDING
            val matchFilter = when (filterKey) {
                "passed" -> qaStatus == PlaybackCheckStatus.PASSED
                "failed" -> qaStatus == PlaybackCheckStatus.FAILED
                "pending" -> qaStatus == PlaybackCheckStatus.PENDING
                "bd" -> ch.countryCode.equals("BD", ignoreCase = true)
                "bd_yt" -> true
                else -> true
            }
            val matchQuery = q.isEmpty() ||
                ch.name.contains(q, ignoreCase = true) ||
                ch.countryCode.contains(q, ignoreCase = true) ||
                ch.category.contains(q, ignoreCase = true)
            matchFilter && matchQuery
        }
    }

    val currentDeviceModel = remember { currentDeviceModelLabel() }
    val currentAndroidVersion = remember { currentAndroidVersionLabel() }
    val context = LocalContext.current
    val qaMatrix = remember(playableChannels, deviceChecklists) {
        DeviceQaCompatibilityMatrix.evaluate(context, deviceChecklists, playableChannels)
    }

    LazyColumn(
        modifier = modifier.testTag("device_qa_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.PhoneAndroid, contentDescription = null, tint = ElectricBlueBright)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("6-Point Real Android Device QA", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "$currentDeviceModel • $currentAndroidVersion",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlueBright
                            )
                        }
                    }
                    Text(
                        text = "প্রতিটি চ্যানেল Pending থাকে যতক্ষণ না বাস্তব Android ফোনে Video Rendering, Audio Output, Buffering & Reconnect, Fullscreen & Rotation, Live Playback ও Channel Switching যাচাই করে সেভ করা হয়।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QaStatTile("Playable", playableChannels.size.toString(), ElectricBlueBright, Modifier.weight(1f))
                        QaStatTile("Passed", passedCount.toString(), EmeraldOnline, Modifier.weight(1f))
                        QaStatTile("Failed", failedCount.toString(), LivePulseRed, Modifier.weight(1f))
                        QaStatTile("Pending", pendingCount.toString(), AmberWarning, Modifier.weight(1f))
                    }
                    OutlinedButton(
                        onClick = onOpenExportReport,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("device_qa_export_report_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export Device QA Report (Text / JSON)")
                    }
                }
            }
        }

        item {
            var showAll16Checks by rememberSaveable { mutableStateOf(false) }
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, SoftPurple.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("device_qa_16_point_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("16-Point Device Compatibility Matrix", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Android Version, ExoPlayer, HLS, DASH, YouTube, PiP, Audio Focus, Network & Recovery",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftPurple
                            )
                        }
                        TextButton(
                            onClick = { showAll16Checks = !showAll16Checks },
                            modifier = Modifier.testTag("device_qa_toggle_16_checks")
                        ) {
                            Text(if (showAll16Checks) "Collapse" else "View All (${qaMatrix.totalCount})")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QaStatTile("Passed", "${qaMatrix.passedCount}", EmeraldOnline, Modifier.weight(1f))
                        QaStatTile("Pending Req", "${qaMatrix.pendingCount}", AmberWarning, Modifier.weight(1f))
                        QaStatTile("Failed", "${qaMatrix.failedCount}", if (qaMatrix.failedCount > 0) LivePulseRed else EmeraldOnline, Modifier.weight(1f))
                    }
                    if (showAll16Checks) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            qaMatrix.results.forEach { res ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(
                                        1.dp,
                                        when (res.status) {
                                            DeviceQaItemStatus.PASSED -> EmeraldOnline.copy(alpha = 0.4f)
                                            DeviceQaItemStatus.DEVICE_TEST_PENDING -> AmberWarning.copy(alpha = 0.4f)
                                            DeviceQaItemStatus.FAILED -> LivePulseRed.copy(alpha = 0.5f)
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("qa_matrix_item_${res.id.name.lowercase()}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${res.id.titleEn} (${res.id.category})",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = when (res.status) {
                                                    DeviceQaItemStatus.PASSED -> EmeraldOnline.copy(alpha = 0.15f)
                                                    DeviceQaItemStatus.DEVICE_TEST_PENDING -> AmberWarning.copy(alpha = 0.15f)
                                                    DeviceQaItemStatus.FAILED -> LivePulseRed.copy(alpha = 0.15f)
                                                }
                                            ) {
                                                Text(
                                                    text = res.status.displayLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = when (res.status) {
                                                        DeviceQaItemStatus.PASSED -> EmeraldOnline
                                                        DeviceQaItemStatus.DEVICE_TEST_PENDING -> AmberWarning
                                                        DeviceQaItemStatus.FAILED -> LivePulseRed
                                                    },
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = res.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (bdYtChannels.isNotEmpty()) {
            item {
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("device_qa_bd_yt_summary_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "BD YouTube Live Verification (${bdYtChannels.size} Channels)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Channel 24, ATN News, Somoy News TV, Jamuna TV সবার আগে। প্রকৃত playback/onStateChange(1) ছাড়া IN-APP PLAYBACK WORKING হবে না।",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            YouTubeVerificationStatus.entries.forEach { st ->
                                val tint = youtubeStatusColor(st)
                                val count = bdYtStatusCounts[st] ?: 0
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = tint.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, tint.copy(alpha = 0.45f)),
                                    modifier = Modifier.testTag("bd_yt_summary_${st.key}")
                                ) {
                                    Text(
                                        text = "${st.displayLabel}: $count",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tint,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search playable channels for QA...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("device_qa_search_input")
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "bd_yt" to "BD YouTube (${bdYtChannels.size})",
                    "all" to "All (${playableChannels.size})",
                    "pending" to "Pending ($pendingCount)",
                    "passed" to "Pass ($passedCount)",
                    "failed" to "Fail ($failedCount)",
                    "bd" to "BD ($bdPlayableCount)"
                ).forEach { (key, label) ->
                    FilterChip(
                        selected = filterKey == key,
                        onClick = { filterKey = key },
                        label = { Text(label) },
                        modifier = Modifier.testTag("device_qa_filter_$key")
                    )
                }
            }
        }

        items(filtered, key = { "qa_${it.id}" }) { ch ->
            val qa = deviceChecklists[ch.id]
            val status = qa?.status ?: PlaybackCheckStatus.PENDING
            val statusColor = when (status) {
                PlaybackCheckStatus.PASSED -> EmeraldOnline
                PlaybackCheckStatus.FAILED -> LivePulseRed
                PlaybackCheckStatus.PENDING -> AmberWarning
            }
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("device_qa_card_${ch.id}")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ChannelLogoAvatar(logoUrl = ch.logoUrl, channelName = ch.name, size = 42.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ch.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${ch.countryCode} • ${ch.effectivePlaybackMethod().displayLabel} • ${qa?.passedChecksCount ?: 0}/6 Passed",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = statusColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = when (status) {
                                        PlaybackCheckStatus.PASSED -> Icons.Filled.CheckCircle
                                        PlaybackCheckStatus.FAILED -> Icons.Filled.ErrorOutline
                                        PlaybackCheckStatus.PENDING -> Icons.Filled.HourglassEmpty
                                    },
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = status.labelBn,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // YouTube Real IFrame Telemetry Status Badge (all 7 exact statuses)
                    if (ch.isYouTubeEmbed) {
                        val ytStatus = qa?.resolvedYouTubeStatus() ?: YouTubeVerificationStatus.DEVICE_TEST_PENDING
                        val ytTint = youtubeStatusColor(ytStatus)
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ytTint.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, ytTint.copy(alpha = 0.55f)),
                            modifier = Modifier.testTag("device_qa_yt_status_${ch.id}")
                        ) {
                            Text(
                                text = ytStatus.displayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = ytTint,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Device Model / Android Version / Test Date / Error Details / YT Telemetry
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            val modelText = qa?.deviceModel?.ifBlank { "Not tested on phone yet" } ?: "Not tested on phone yet"
                            val osText = qa?.androidVersion?.ifBlank { "-" } ?: "-"
                            val dateText = qa?.testDate?.ifBlank { "Pending" } ?: "Pending"
                            val errText = qa?.effectiveErrorSummary()?.ifBlank { "None" } ?: "None"
                            if (ch.isYouTubeEmbed) {
                                val readyText = if (qa?.ytOnReadyFired == true) "Fired" else "Not fired"
                                val stateText = formatYouTubeStateLabel(qa?.ytLastStateCode)
                                val firstFrameText = if (qa?.autoFirstFrameObserved == true) "Yes" else "No"
                                val codeText = qa?.ytErrorCode?.toString() ?: "None"
                                Text(
                                    text = "onReady: $readyText • State: $stateText",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "First Frame: $firstFrameText • Error Code: $codeText",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (qa?.ytErrorCode == null) ElectricBlueBright else LivePulseRed,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "Device Model: $modelText • OS: $osText",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Test Date: $dateText",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftPurple
                            )
                            Text(
                                text = "Error Details: $errText",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (errText == "None") EmeraldOnline else LivePulseRed,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onPlayChannel != null) {
                            OutlinedButton(
                                onClick = { onPlayChannel(ch) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("device_qa_play_${ch.id}")
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Test Live")
                            }
                        }
                        Button(
                            onClick = { editingChannel = ch },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("device_qa_edit_${ch.id}")
                        ) {
                            Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Update QA", color = CrispWhite)
                        }
                    }
                }
            }
        }
    }

    editingChannel?.let { target ->
        val existing = deviceChecklists[target.id]
        PlaybackChecklistDialog(
            channel = target,
            existing = existing,
            observedFirstFrame = existing?.autoFirstFrameObserved == true,
            observedBufferingCount = existing?.autoBufferingEvents ?: 0,
            observedLastError = existing?.autoLastError?.ifBlank { null },
            observedYtOnReady = existing?.ytOnReadyFired == true,
            observedYtStateCode = existing?.ytLastStateCode,
            observedYtErrorCode = existing?.ytErrorCode,
            onDismiss = { editingChannel = null },
            onSave = { updated -> onSaveChecklist(updated) }
        )
    }
}

private fun youtubeStatusColor(status: YouTubeVerificationStatus): Color = when (status) {
    YouTubeVerificationStatus.IN_APP_PLAYBACK_WORKING -> EmeraldOnline
    YouTubeVerificationStatus.EXTERNAL_YOUTUBE_ONLY -> AmberWarning
    YouTubeVerificationStatus.EMBED_DISABLED -> LivePulseRed
    YouTubeVerificationStatus.VIDEO_OFFLINE -> SoftPurple
    YouTubeVerificationStatus.LOADING_TIMEOUT -> AmberWarning
    YouTubeVerificationStatus.NETWORK_ERROR -> LivePulseRed
    YouTubeVerificationStatus.DEVICE_TEST_PENDING -> ElectricBlueBright
}

@Composable
private fun QaStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
