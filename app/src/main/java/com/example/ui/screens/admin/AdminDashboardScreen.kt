package com.example.ui.screens.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.example.data.model.Category
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.model.Country
import com.example.data.model.FullMetadataSyncStatus
import com.example.data.model.SyncImportHistorySnapshot
import com.example.data.preferences.AppPreferences
import com.example.data.repository.FirestoreQuotaGuard
import com.example.data.repository.IptvRepository
import com.example.data.seed.WorldCountriesCatalog
import kotlinx.coroutines.delay
import com.example.ui.components.ChannelLogoAvatar
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.SoftPurple
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.FastForward
import com.example.playback.DetailedPlaybackErrorCode
import com.example.playback.PlaybackVerificationMethod
import com.example.playback.PlaybackVerificationQueueState
import com.example.playback.RealPlaybackVerificationResult
import com.example.BuildConfig
import com.example.playback.formatQaTestDate
import com.example.ui.screens.qa.DeviceQaContent
import com.example.ui.viewmodel.AdminViewModel
import com.example.update.AdminPublishUpdateDialog
import com.example.update.AppUpdateInfo
import com.example.update.AppUpdatePolicy
import com.example.update.AppUpdateRepository
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    adminViewModel: AdminViewModel,
    connectedAdminEmail: String = IptvRepository.BOOTSTRAP_ADMIN_EMAIL,
    onBack: () -> Unit
) {
    val stats by adminViewModel.stats.collectAsStateWithLifecycle()
    val serverMetrics by adminViewModel.serverMetrics.collectAsStateWithLifecycle()
    val lastImportReport by adminViewModel.lastImportReport.collectAsStateWithLifecycle()
    val lastDiscoveryReport by adminViewModel.lastDiscoveryReport.collectAsStateWithLifecycle()
    val duplicateGroups by adminViewModel.duplicateGroups.collectAsStateWithLifecycle()
    val channels by adminViewModel.channels.collectAsStateWithLifecycle()
    val cloudExtraChannels by adminViewModel.cloudExtraChannels.collectAsStateWithLifecycle()
    val hasMoreCloudPages by adminViewModel.hasMoreCloudPages.collectAsStateWithLifecycle()
    val isLoadingMoreCloud by adminViewModel.isLoadingMoreCloud.collectAsStateWithLifecycle()
    val countries by adminViewModel.countries.collectAsStateWithLifecycle()
    val categories by adminViewModel.categories.collectAsStateWithLifecycle()
    val users by adminViewModel.users.collectAsStateWithLifecycle()
    val admins by adminViewModel.admins.collectAsStateWithLifecycle()
    val activityLogs by adminViewModel.activityLogs.collectAsStateWithLifecycle()
    val blockedEmails by adminViewModel.blockedEmails.collectAsStateWithLifecycle()
    val isBusy by adminViewModel.isBusy.collectAsStateWithLifecycle()
    val syncProgress by adminViewModel.syncProgress.collectAsStateWithLifecycle()
    val fullSyncState by adminViewModel.fullMetadataSyncState.collectAsStateWithLifecycle()
    val quotaStatus by adminViewModel.quotaStatus.collectAsStateWithLifecycle()
    val feedback by adminViewModel.feedback.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val preferences = remember(context) { AppPreferences(context.applicationContext) }
    val savedApkUrl by preferences.savedUpdateApkUrlFlow.collectAsStateWithLifecycle(initialValue = "")
    val savedApkSha by preferences.savedUpdateSha256Flow.collectAsStateWithLifecycle(initialValue = "")
    val deviceChecklists by preferences.playbackChecklistsFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
    val savedMonitorInterval by preferences.monitorIntervalMinutesFlow.collectAsStateWithLifecycle(initialValue = 30L)
    val autoSyncTelemetry by preferences.autoSyncTelemetryFlow.collectAsStateWithLifecycle(initialValue = com.example.data.model.AutoSyncTelemetry())
    val liveImportHistory by adminViewModel.syncImportHistory.collectAsStateWithLifecycle()
    val savedImportHistory by preferences.syncImportHistoryFlow.collectAsStateWithLifecycle(initialValue = SyncImportHistorySnapshot())
    val effectiveImportHistory = remember(liveImportHistory, savedImportHistory) {
        if (liveImportHistory.timestampMs > 0L) liveImportHistory else savedImportHistory
    }
    LaunchedEffect(liveImportHistory.timestampMs, liveImportHistory.newImportedCount, liveImportHistory.existingKeptCount, liveImportHistory.failedImportsCount) {
        if (liveImportHistory.timestampMs > 0L) {
            preferences.saveSyncImportHistory(liveImportHistory)
        }
    }

    val playbackQueueState by adminViewModel.playbackVerificationQueue.collectAsStateWithLifecycle()
    val channelPlaybackHealthMap by adminViewModel.channelPlaybackHealthMap.collectAsStateWithLifecycle()
    LaunchedEffect(context) {
        adminViewModel.initVerifierWithContext(context.applicationContext)
    }

    val autoHealthCheckEnabled by adminViewModel.autoHealthCheckEnabled.collectAsStateWithLifecycle()
    val monitorIntervalMinutes by adminViewModel.monitorIntervalMinutes.collectAsStateWithLifecycle()
    val cooldownHosts by adminViewModel.cooldownHosts.collectAsStateWithLifecycle()
    val lastMonitorSummary by adminViewModel.lastMonitorSummary.collectAsStateWithLifecycle()
    val lastAutoCheckTimeMs by adminViewModel.lastAutoCheckTimeMs.collectAsStateWithLifecycle()
    val lastBdCheckTimeMs by adminViewModel.lastBdCheckTimeMs.collectAsStateWithLifecycle()

    LaunchedEffect(savedMonitorInterval) {
        if (savedMonitorInterval != monitorIntervalMinutes) {
            adminViewModel.setMonitorIntervalMinutes(savedMonitorInterval)
        }
    }

    val allLoadedChannels = remember(channels, cloudExtraChannels) {
        if (cloudExtraChannels.isEmpty()) channels
        else {
            val baseIds = channels.map { it.id }.toSet()
            channels + cloudExtraChannels.filter { it.id !in baseIds }
        }
    }

    val localStats by adminViewModel.localCatalogStats.collectAsStateWithLifecycle()
    val localBackups by adminViewModel.localBackups.collectAsStateWithLifecycle()
    val adminPagedChannels by adminViewModel.adminPagedChannels.collectAsStateWithLifecycle()
    val adminStatusCounts by adminViewModel.adminStatusCounts.collectAsStateWithLifecycle()
    val databaseIntegrityAudit by adminViewModel.databaseIntegrityAudit.collectAsStateWithLifecycle()
    val isRunningIntegrityAudit by adminViewModel.isRunningIntegrityAudit.collectAsStateWithLifecycle()

    val useMergedTotal = allLoadedChannels.size.toLong() > serverMetrics.totalRecords
    val totalRecordsDisplay = maxOf(
        localStats.totalChannels,
        if (serverMetrics.fromServerAggregation && !useMergedTotal) serverMetrics.totalRecords else stats.totalChannels.toLong()
    )
    val liveActiveDisplay = maxOf(
        localStats.availablePlayableChannels,
        if (serverMetrics.fromServerAggregation && !useMergedTotal) serverMetrics.verifiedLiveStreams else stats.activeChannels.toLong()
    )
    val unverifiedDisplay = maxOf(
        localStats.pendingVerificationChannels,
        if (serverMetrics.fromServerAggregation && !useMergedTotal) serverMetrics.unverifiedChannels else stats.pendingChannels.toLong()
    )
    val brokenDisplay = maxOf(
        localStats.brokenUnavailableChannels,
        if (serverMetrics.fromServerAggregation && !useMergedTotal) serverMetrics.brokenChannels else stats.brokenChannels.toLong()
    )
    val authReqDisplay = maxOf(
        localStats.authRequiredChannels,
        if (serverMetrics.fromServerAggregation && !useMergedTotal) serverMetrics.authRequiredChannels else stats.authRequiredChannels.toLong()
    )
    val invalidUrlDisplay = maxOf(
        localStats.invalidUrlChannels,
        if (serverMetrics.fromServerAggregation && !useMergedTotal) serverMetrics.invalidUrlChannels else stats.invalidUrlChannels.toLong()
    )
    val countriesDisplay = maxOf(
        if (serverMetrics.fromServerAggregation) serverMetrics.totalCountries else 0L,
        stats.totalCountries.toLong(),
        localStats.countriesWithChannelsCount.toLong()
    )
    val categoriesDisplay = maxOf(
        if (serverMetrics.fromServerAggregation) serverMetrics.totalCategories else 0L,
        stats.totalCategories.toLong(),
        localStats.categoriesWithChannelsCount.toLong()
    )

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedback) {
        feedback?.let {
            snackbarHostState.showSnackbar(it)
            adminViewModel.clearFeedback()
        }
    }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var activityUserFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var userSearch by rememberSaveable { mutableStateOf("") }

    val brokenAlertsCount = (brokenDisplay + authReqDisplay + invalidUrlDisplay).toInt()
    val tabs = listOf(
        "Overview",
        if (activityLogs.isNotEmpty()) "Activity (${activityLogs.size})" else "Activity",
        if (brokenAlertsCount > 0) "Health ($brokenAlertsCount)" else "Health",
        "Device QA",
        "Diagnostics",
        "Channels ($totalRecordsDisplay)",
        "Categories ($categoriesDisplay)",
        "Countries ($countriesDisplay)",
        "Users (${users.size})",
        "Production Health"
    )

    var showChannelDialog by remember { mutableStateOf(false) }
    var editingChannel by remember { mutableStateOf<Channel?>(null) }

    var showCategoryDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }

    var showCountryDialog by remember { mutableStateOf(false) }
    var editingCountry by remember { mutableStateOf<Country?>(null) }

    var showM3uDialog by remember { mutableStateOf(false) }
    var showBulkImportDialog by remember { mutableStateOf(false) }
    var showBackupRestoreDialog by remember { mutableStateOf(false) }
    var showDuplicateDialog by remember { mutableStateOf(false) }
    var showBdHealthReportDialog by remember { mutableStateOf(false) }
    var showExportReportDialog by remember { mutableStateOf(false) }
    var activeHistoryBucket by remember { mutableStateOf<SyncHistoryBucket?>(null) }
    var showPublishUpdateDialog by remember { mutableStateOf(false) }
    var currentUpdateConfig by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var isPublishingUpdate by remember { mutableStateOf(false) }
    var publishUpdateError by remember { mutableStateOf<String?>(null) }
    var isPushingOneTapUpdate by remember { mutableStateOf(false) }
    var oneTapUpdateNote by rememberSaveable { mutableStateOf("Live TV & Channels updated") }
    var blockGmailInput by rememberSaveable { mutableStateOf("") }
    var blockReasonInput by rememberSaveable { mutableStateOf("") }
    val appUpdateRepository = remember(context) {
        val dbId = context.applicationContext.getString(R.string.firestore_database_id)
        AppUpdateRepository(FirebaseFirestore.getInstance(dbId))
    }
    val liveSyncSignal by appUpdateRepository.observeLiveSync().collectAsStateWithLifecycle(initialValue = null)
    LaunchedEffect(appUpdateRepository) {
        appUpdateRepository.fetchLatestUpdate().onSuccess { currentUpdateConfig = it }
    }
    var pendingDelete by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }

    LaunchedEffect(duplicateGroups) {
        if (duplicateGroups.isNotEmpty()) {
            showDuplicateDialog = true
        }
    }

    // Country sync picker state
    val syncCountriesList = remember(countries) {
        countries.ifEmpty { WorldCountriesCatalog.allCountries }
    }
    var selectedSyncCountry by remember {
        mutableStateOf(
            syncCountriesList.firstOrNull { it.code == "BD" } ?: syncCountriesList.first()
        )
    }
    var syncCountryExpanded by remember { mutableStateOf(false) }
    var includePendingOnSync by rememberSaveable { mutableStateOf(true) }

    // Channels, Categories & Countries search state
    var channelSearch by rememberSaveable { mutableStateOf("") }
    var channelStatusFilter by rememberSaveable { mutableStateOf("All") }
    var visibleAdminChannelsCount by rememberSaveable(channelSearch, channelStatusFilter) { mutableIntStateOf(80) }
    var categorySearch by rememberSaveable { mutableStateOf("") }
    var countrySearch by rememberSaveable { mutableStateOf("") }

    val adminUids = remember(admins) { admins.map { it.uid }.toSet() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Global Admin Console",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            if (selectedTab in 5..7) {
                FloatingActionButton(
                    onClick = {
                        when (selectedTab) {
                            5 -> {
                                editingChannel = null
                                showChannelDialog = true
                            }
                            6 -> {
                                editingCategory = null
                                showCategoryDialog = true
                            }
                            7 -> {
                                editingCountry = null
                                showCountryDialog = true
                            }
                        }
                    },
                    containerColor = ElectricBlue,
                    contentColor = CrispWhite,
                    modifier = Modifier.testTag("admin_fab_add")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add item")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .testTag("admin_dashboard_screen")
        ) {
            if (isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = ElectricBlue)
            }
            syncProgress?.let { prog ->
                Surface(
                    color = ElectricBlue.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = prog.stage,
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricBlueBright,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
            if (quotaStatus.isPaused) {
                var nowTickMs by remember(quotaStatus.isPaused, quotaStatus.lastManualRetryAttemptMs) {
                    mutableLongStateOf(System.currentTimeMillis())
                }
                val cooldownSec = quotaStatus.manualRetryCooldownRemainingSec(nowTickMs)
                LaunchedEffect(quotaStatus.isPaused, quotaStatus.lastManualRetryAttemptMs, cooldownSec > 0L) {
                    while (quotaStatus.isPaused) {
                        val curNow = System.currentTimeMillis()
                        nowTickMs = curNow
                        if (quotaStatus.manualRetryCooldownRemainingSec(curNow) <= 0L) break
                        delay(1_000L)
                    }
                }
                val retryLabel = if (cooldownSec > 0L) {
                    val mm = cooldownSec / 60L
                    val ss = cooldownSec % 60L
                    "অপেক্ষা (${mm}:${ss.toString().padStart(2, '0')})"
                } else {
                    "পুনরায় চেষ্টা"
                }
                Surface(
                    color = AmberWarning.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_quota_paused_banner")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = quotaStatus.bengaliStatusTitle(),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = AmberWarning
                        )
                        Text(
                            text = quotaStatus.bengaliSummaryMessage(nowTickMs),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "সেশন রিড: ${quotaStatus.sessionReadCount} • ক্যাশ হিট: ${quotaStatus.sessionCacheHitCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { adminViewModel.retryCloudSyncAfterQuota() },
                                enabled = !isBusy && cooldownSec <= 0L,
                                modifier = Modifier.testTag("admin_quota_retry_btn")
                            ) {
                                Text(
                                    text = retryLabel,
                                    color = if (!isBusy && cooldownSec <= 0L) ElectricBlueBright
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title) }
                    )
                }
            }

            when (selectedTab) {
                // 0: OVERVIEW & AUTO-SYNC CENTER
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = SoftPurple.copy(alpha = 0.14f)),
                                border = BorderStroke(1.dp, SoftPurple.copy(alpha = 0.6f)),
                                modifier = Modifier.testTag("admin_connected_gmail_card")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AdminPanelSettings,
                                        contentDescription = "Connected Admin",
                                        tint = SoftPurple,
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Connected Admin Gmail",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = connectedAdminEmail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ElectricBlueBright,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Auto-opens on sign-in • Monitoring ${stats.totalActivityEvents} live events",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = EmeraldOnline.copy(alpha = 0.18f),
                                        border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.5f))
                                    ) {
                                        Text(
                                            text = "ACTIVE",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldOnline,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // 1-Tap Auto Update Push to All Installed Devices
                        item {
                            val configuredApkUrl = currentUpdateConfig?.updateUrl?.takeIf { AppUpdatePolicy.isSafeUpdateUrl(it) }
                                ?: savedApkUrl.takeIf { AppUpdatePolicy.isSafeUpdateUrl(it) }
                                ?: ""
                            val syncCounter = liveSyncSignal?.syncVersion ?: 0L
                            Card(
                                shape = MaterialTheme.shapes.large,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_one_tap_push_update_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.RocketLaunch,
                                                contentDescription = "Instant Update Push",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Column {
                                                Text(
                                                    text = "1-Tap Auto Update All Devices",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "Broadcast #${syncCounter} • Current APK v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.primary
                                        ) {
                                            Text(
                                                text = "LIVE SYNC",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = if (configuredApkUrl.isNotBlank()) {
                                            "One tap pushes Live TV & Catalog updates instantly to every installed device AND triggers APK v${(currentUpdateConfig?.latestVersionCode ?: BuildConfig.VERSION_CODE) + 1} prompt."
                                        } else {
                                            "One tap pushes Live TV & Channel updates automatically to every installed phone without reinstalling. Add an HTTPS APK link below to also push new APK versions."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                    OutlinedTextField(
                                        value = oneTapUpdateNote,
                                        onValueChange = { oneTapUpdateNote = it },
                                        label = { Text("Update Note shown on devices") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_one_tap_note_input"),
                                        shape = RoundedCornerShape(12.dp)
                                    )

                                    Button(
                                        enabled = !isPushingOneTapUpdate && !isPublishingUpdate,
                                        onClick = {
                                            isPushingOneTapUpdate = true
                                            coroutineScope.launch {
                                                try {
                                                    val note = oneTapUpdateNote.trim()
                                                        .ifBlank { "Live TV & Channels updated" }
                                                    val syncRes = appUpdateRepository.pushLiveSyncUpdate(
                                                        versionLabel = BuildConfig.VERSION_NAME,
                                                        message = note,
                                                        updatedBy = connectedAdminEmail
                                                    )
                                                    var apkMsg = ""
                                                    if (configuredApkUrl.isNotBlank()) {
                                                        val nextCode = maxOf(
                                                            BuildConfig.VERSION_CODE + 1,
                                                            (currentUpdateConfig?.latestVersionCode ?: BuildConfig.VERSION_CODE) + 1
                                                        )
                                                        val nextName = "${BuildConfig.VERSION_NAME}.$nextCode"
                                                        val safeSha = AppUpdatePolicy.resolveOneTapApkSha256(
                                                            previousInfo = currentUpdateConfig,
                                                            savedSha256 = savedApkSha,
                                                            nextVersionCode = nextCode,
                                                            targetUrl = configuredApkUrl
                                                        )
                                                        val apkInfo = AppUpdateInfo(
                                                            latestVersionCode = nextCode,
                                                            latestVersionName = nextName,
                                                            updateTitle = "IP TV Channel Update v$nextName",
                                                            releaseNotes = note,
                                                            updateUrl = configuredApkUrl,
                                                            forceUpdate = false,
                                                            sha256 = safeSha
                                                        )
                                                        appUpdateRepository.publishUpdate(apkInfo).onSuccess {
                                                            currentUpdateConfig = apkInfo
                                                            preferences.saveUpdateReleaseDefaults(apkInfo.updateUrl, apkInfo.sha256)
                                                            apkMsg = if (safeSha.isEmpty()) {
                                                                " + APK v$nextName pushed (old SHA-256 cleared)"
                                                            } else {
                                                                " + APK v$nextName pushed"
                                                            }
                                                        }.onFailure { apkErr ->
                                                            apkMsg = " (APK publish failed: ${apkErr.localizedMessage ?: "check link/SHA-256"})"
                                                        }
                                                    }
                                                    adminViewModel.refreshServerMetrics()
                                                    syncRes.onSuccess { ver ->
                                                        adminViewModel.recordLivePushActivity(
                                                            versionLabel = "#$ver",
                                                            details = "$note$apkMsg"
                                                        )
                                                        snackbarHostState.showSnackbar(
                                                            "Update #$ver pushed to all installed devices!$apkMsg"
                                                        )
                                                    }.onFailure { err ->
                                                        snackbarHostState.showSnackbar(
                                                            err.localizedMessage ?: "Failed to push update"
                                                        )
                                                    }
                                                } finally {
                                                    isPushingOneTapUpdate = false
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary,
                                            contentColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("admin_one_tap_update_button")
                                    ) {
                                        Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text(
                                            text = if (isPushingOneTapUpdate) "Pushing Update..." else "Push Update to All Devices Now",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            publishUpdateError = null
                                            showPublishUpdateDialog = true
                                            coroutineScope.launch {
                                                 appUpdateRepository.fetchLatestUpdate().onSuccess {
                                                     currentUpdateConfig = it
                                                 }
                                            }
                                        },
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text(
                                            if (configuredApkUrl.isNotBlank()) "Edit APK Download Link" else "Set APK Download Link (Optional)",
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        quotaStatus.isPaused ->
                                            "Offline Cache + Bundled Catalog (${allLoadedChannels.size} channels)"
                                        serverMetrics.fromServerAggregation && !useMergedTotal ->
                                            "Server Metrics (Loaded ${allLoadedChannels.size} / ${serverMetrics.totalRecords})"
                                        serverMetrics.fromServerAggregation && useMergedTotal ->
                                            "Merged Catalog (${allLoadedChannels.size} local+cloud • ${serverMetrics.totalRecords} in cloud)"
                                        else ->
                                            "Loaded Catalog Metrics (${allLoadedChannels.size} loaded)"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (serverMetrics.fromServerAggregation && !quotaStatus.isPaused) EmeraldOnline else AmberWarning
                                )
                                TextButton(
                                    enabled = !isBusy,
                                    onClick = { adminViewModel.refreshServerMetrics(forceRefresh = true) }
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh metrics", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Refresh")
                                }
                            }
                        }
                        item {
                            val overviewSnapshot = remember(
                                allLoadedChannels,
                                deviceChecklists,
                                lastBdCheckTimeMs,
                                lastAutoCheckTimeMs,
                                serverMetrics
                            ) {
                                AdminReportExporter.computeSnapshot(
                                    allChannels = allLoadedChannels,
                                    deviceChecklists = deviceChecklists,
                                    lastHealthCheckMs = lastBdCheckTimeMs ?: lastAutoCheckTimeMs,
                                    serverMetrics = serverMetrics
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    StatCard("Total Records", "$totalRecordsDisplay", ElectricBlue, Modifier.weight(1f), onClick = { selectedTab = 5; channelStatusFilter = "All"; channelSearch = "" })
                                    StatCard("Working / Live", "$liveActiveDisplay", EmeraldOnline, Modifier.weight(1f), onClick = { selectedTab = 5; channelStatusFilter = "working"; channelSearch = "" })
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val freeCount = remember(allLoadedChannels) { allLoadedChannels.count { it.isLivePlayable && !it.isPaid } }
                                    val paidCount = remember(allLoadedChannels, localStats) {
                                        if (localStats.isSeeded) localStats.authRequiredChannels
                                        else allLoadedChannels.count { it.isPaid || it.isAuthRequired || it.isHttp403 }.toLong()
                                    }
                                    StatCard("Free Playable", "$freeCount", EmeraldOnline, Modifier.weight(1f), onClick = { selectedTab = 5; channelStatusFilter = "free"; channelSearch = "" })
                                    StatCard("Paid / Auth Req", "$paidCount", if (paidCount > 0L) AmberWarning else SoftPurple, Modifier.weight(1f), onClick = { selectedTab = 5; channelStatusFilter = "paid"; channelSearch = "" })
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val dirOnlyCount = remember(allLoadedChannels) { allLoadedChannels.count { it.isDirectoryOnly } }
                                    val offlineTotal = (brokenDisplay + invalidUrlDisplay).toString()
                                    StatCard("Directory Only", "$dirOnlyCount", SoftPurple, Modifier.weight(1f), onClick = { selectedTab = 5; channelStatusFilter = "directory_only"; channelSearch = "" })
                                    StatCard("Broken + Invalid", offlineTotal, if (brokenDisplay + invalidUrlDisplay > 0L) LivePulseRed else EmeraldOnline, Modifier.weight(1f), onClick = { selectedTab = 5; channelStatusFilter = "offline"; channelSearch = "" })
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    StatCard("Direct HLS", "${overviewSnapshot.globalDirectHls}", EmeraldOnline, Modifier.weight(1f), onClick = { selectedTab = 5; channelStatusFilter = "direct_hls"; channelSearch = "" })
                                    StatCard("YouTube Live", "${overviewSnapshot.globalYoutubeLive}", ElectricBlueBright, Modifier.weight(1f), onClick = { selectedTab = 5; channelStatusFilter = "youtube"; channelSearch = "" })
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    StatCard("YT VOD / Offline", "${overviewSnapshot.globalYoutubeVodOffline}", AmberWarning, Modifier.weight(1f), onClick = { selectedTab = 5; channelStatusFilter = "vod_offline"; channelSearch = "" })
                                    StatCard("Unverified", "$unverifiedDisplay", SoftPurple, Modifier.weight(1f), onClick = { selectedTab = 5; channelStatusFilter = "unverified"; channelSearch = "" })
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val metadataOnlyCount = remember(allLoadedChannels, serverMetrics) {
                                        if (serverMetrics.fromServerAggregation) {
                                            serverMetrics.metadataOnlyCount
                                        } else {
                                            allLoadedChannels.count { it.isMetadataOnly }.toLong()
                                        }
                                    }
                                    val pendingVerificationCount = remember(allLoadedChannels, serverMetrics, metadataOnlyCount, unverifiedDisplay) {
                                        if (serverMetrics.fromServerAggregation) {
                                            (unverifiedDisplay - metadataOnlyCount).coerceAtLeast(0L)
                                        } else {
                                            allLoadedChannels.count { it.isPendingVerification }.toLong()
                                        }
                                    }
                                    StatCard(
                                        "Pending Verification",
                                        "$pendingVerificationCount",
                                        SoftPurple,
                                        Modifier.weight(1f).testTag("admin_stat_pending_verification"),
                                        onClick = { selectedTab = 5; channelStatusFilter = "pending_verification"; channelSearch = "" }
                                    )
                                    StatCard(
                                        "Metadata Only",
                                        "$metadataOnlyCount",
                                        ElectricBlueBright,
                                        Modifier.weight(1f).testTag("admin_stat_metadata_only"),
                                        onClick = { selectedTab = 5; channelStatusFilter = "metadata_only"; channelSearch = "" }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val newImportedDisplay = maxOf(fullSyncState.newChannelsAdded, effectiveImportHistory.newImportedCount)
                                    val existingKeptDisplay = maxOf(fullSyncState.existingChannelsSkipped, effectiveImportHistory.existingKeptCount)
                                    StatCard(
                                        "New Imported",
                                        "$newImportedDisplay",
                                        EmeraldOnline,
                                        Modifier.weight(1f).testTag("admin_stat_new_imported"),
                                        onClick = { activeHistoryBucket = SyncHistoryBucket.NEW_IMPORTED }
                                    )
                                    StatCard(
                                        "Existing Kept",
                                        "$existingKeptDisplay",
                                        ElectricBlue,
                                        Modifier.weight(1f).testTag("admin_stat_existing_kept"),
                                        onClick = { activeHistoryBucket = SyncHistoryBucket.EXISTING_KEPT }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val geoRestrictedCount = remember(allLoadedChannels, localStats) {
                                        if (localStats.isSeeded) localStats.geoRestrictedChannels
                                        else allLoadedChannels.count { it.isRegionRestricted }.toLong()
                                    }
                                    val failedImportsDisplay = maxOf(fullSyncState.failedImports, effectiveImportHistory.failedImportsCount)
                                    StatCard(
                                        "Failed Imports",
                                        "$failedImportsDisplay",
                                        if (failedImportsDisplay > 0) LivePulseRed else EmeraldOnline,
                                        Modifier.weight(1f).testTag("admin_stat_failed_imports"),
                                        onClick = { activeHistoryBucket = SyncHistoryBucket.FAILED_IMPORTS }
                                    )
                                    StatCard(
                                        "Geo Restricted",
                                        "$geoRestrictedCount",
                                        if (geoRestrictedCount > 0) AmberWarning else EmeraldOnline,
                                        Modifier.weight(1f).testTag("admin_stat_geo_restricted"),
                                        onClick = { selectedTab = 5; channelStatusFilter = "geo_restricted"; channelSearch = "" }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    StatCard(
                                        "Auth Required",
                                        "$authReqDisplay",
                                        if (authReqDisplay > 0L) AmberWarning else EmeraldOnline,
                                        Modifier.weight(1f),
                                        onClick = { selectedTab = 5; channelStatusFilter = "auth_required"; channelSearch = "" }
                                    )
                                    StatCard(
                                        "Temp Unavailable",
                                        "${overviewSnapshot.globalTempUnavailable}",
                                        if (overviewSnapshot.globalTempUnavailable > 0L) LivePulseRed else EmeraldOnline,
                                        Modifier.weight(1f),
                                        onClick = { selectedTab = 5; channelStatusFilter = "temp_unavailable"; channelSearch = "" }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    StatCard(
                                        "Broken Streams",
                                        "$brokenDisplay",
                                        if (brokenDisplay > 0L) LivePulseRed else EmeraldOnline,
                                        Modifier.weight(1f),
                                        onClick = { selectedTab = 5; channelStatusFilter = "broken"; channelSearch = "" }
                                    )
                                    StatCard(
                                        "Invalid URL",
                                        "$invalidUrlDisplay",
                                        if (invalidUrlDisplay > 0L) LivePulseRed else EmeraldOnline,
                                        Modifier.weight(1f),
                                        onClick = { selectedTab = 5; channelStatusFilter = "invalid_url"; channelSearch = "" }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val lastCheckMs = lastBdCheckTimeMs ?: lastAutoCheckTimeMs
                                    StatCard(
                                        "Last Health Check",
                                        if (lastCheckMs != null) formatQaTestDate(lastCheckMs) else "Not run",
                                        ElectricBlueBright,
                                        Modifier.weight(1f),
                                        onClick = { selectedTab = 2 }
                                    )
                                    StatCard(
                                        "Device QA (P/F/Pend)",
                                        "${overviewSnapshot.qaPassed}/${overviewSnapshot.qaFailed}/${overviewSnapshot.qaPending}",
                                        if (overviewSnapshot.qaFailed > 0) LivePulseRed else AmberWarning,
                                        Modifier.weight(1f),
                                        onClick = { selectedTab = 3 }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    StatCard("Countries", "$countriesDisplay", SoftPurple, Modifier.weight(1f), onClick = { selectedTab = 7 })
                                    StatCard("Categories", "$categoriesDisplay", ElectricBlueBright, Modifier.weight(1f), onClick = { selectedTab = 6 })
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    StatCard("Registered Users", "${stats.totalUsers}", SoftPurple, Modifier.weight(1f), onClick = { selectedTab = 8 })
                                    StatCard("Total Views", "${stats.totalViews}", EmeraldOnline, Modifier.weight(1f), onClick = { selectedTab = 5 })
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { selectedTab = 3 },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_open_device_qa_tab")
                                    ) {
                                        Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text("Device QA", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Button(
                                        onClick = { showExportReportDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_export_report_button")
                                    ) {
                                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text("Export Report", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        publishUpdateError = null
                                        showPublishUpdateDialog = true
                                        coroutineScope.launch {
                                            appUpdateRepository.fetchLatestUpdate().onSuccess {
                                                currentUpdateConfig = it
                                            }
                                        }
                                    },
                                    border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_publish_update_button")
                                ) {
                                    Icon(
                                        Icons.Filled.SystemUpdate,
                                        contentDescription = null,
                                        tint = EmeraldOnline,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text(
                                        "Publish App Update (No Uninstall)",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        lastImportReport?.let { report ->
                            item {
                                Card(
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(containerColor = EmeraldOnline.copy(alpha = 0.12f)),
                                    border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.55f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Last Import Report", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            IconButton(onClick = { adminViewModel.clearImportReport() }) {
                                                Icon(Icons.Filled.Close, contentDescription = "Dismiss report", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        Text(
                                            text = report.summaryMessage,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (report.sampleDuplicates.isNotEmpty()) {
                                            Text(
                                                text = "Duplicates: ${report.sampleDuplicates.take(4).joinToString(", ")}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        lastDiscoveryReport?.let { disc ->
                            item {
                                Card(
                                    shape = MaterialTheme.shapes.medium,
                                    colors = CardDefaults.cardColors(containerColor = ElectricBlue.copy(alpha = 0.12f)),
                                    border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.55f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Official BD Source Discovery Report", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            IconButton(onClick = { adminViewModel.clearDiscoveryReport() }) {
                                                Icon(Icons.Filled.Close, contentDescription = "Dismiss discovery report", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        Text(
                                            text = disc.toSummaryString(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        // Automatic Sync Telemetry Card (Incremental Launch & Last Sync Diagnostics)
                        item {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_auto_sync_telemetry_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Automatic Sync Telemetry",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            autoSyncTelemetry.status,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (autoSyncTelemetry.failedImports > 0) LivePulseRed else EmeraldOnline,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = "Source: ${autoSyncTelemetry.source}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = autoSyncTelemetry.lastSyncTimeMs?.let {
                                            "Last Sync: ${formatQaTestDate(it)}"
                                        } ?: "Last Sync: Waiting for next sync",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    LinearProgressIndicator(
                                        progress = { (autoSyncTelemetry.progressPercent / 100f).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("Newly Added: ${autoSyncTelemetry.newlyAdded}", style = MaterialTheme.typography.labelSmall)
                                            Text("Updated: ${autoSyncTelemetry.updated}", style = MaterialTheme.typography.labelSmall)
                                            Text("Skipped Duplicates: ${autoSyncTelemetry.skippedDuplicates}", style = MaterialTheme.typography.labelSmall)
                                        }
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("Failed Imports: ${autoSyncTelemetry.failedImports}", style = MaterialTheme.typography.labelSmall, color = if (autoSyncTelemetry.failedImports > 0) LivePulseRed else MaterialTheme.colorScheme.onSurface)
                                            Text("Current DB Count: ${totalRecordsDisplay}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            Text("Progress: ${autoSyncTelemetry.progressPercent}%", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    if (autoSyncTelemetry.lastError.isNotBlank()) {
                                        Text(
                                            text = "Sync Error Log: ${autoSyncTelemetry.lastError}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LivePulseRed
                                        )
                                    }
                                }
                            }
                        }

                        // Global Directory & Auto-Sync Card
                        item {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.55f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text("Scalable Global Catalog Management", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Sync 197+ nations & 22 TV categories (incl. Drama TV), fetch real free-to-air broadcasts, import bulk CSV/JSON/M3U metadata, or scan duplicates.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Button(
                                        enabled = !isBusy,
                                        onClick = { adminViewModel.syncGlobalCountriesAndCategories() },
                                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text("Sync 197+ Countries & 22 Categories")
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            enabled = !isBusy,
                                            onClick = { showBulkImportDialog = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("admin_bulk_csv_json_btn")
                                        ) {
                                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Text("CSV / JSON")
                                        }
                                        OutlinedButton(
                                            enabled = !isBusy,
                                            onClick = { adminViewModel.scanDuplicates() },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("admin_scan_duplicates_btn")
                                        ) {
                                            Icon(Icons.Filled.FilterNone, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Text("Duplicates")
                                        }
                                    }

                                    Button(
                                        enabled = !isBusy,
                                        onClick = { adminViewModel.syncGlobalAllCountries(maxPerCountry = 1000, maxTotalChannels = 30_000) },
                                        colors = ButtonDefaults.buttonColors(containerColor = SoftPurple),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text("Auto-Sync Worldwide Streams (Up to 30,000)")
                                    }

                                    // Full Metadata Sync Dashboard Card (30,000+ iptv-org metadata, non-destructive)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        border = BorderStroke(
                                            1.dp,
                                            when (fullSyncState.status) {
                                                FullMetadataSyncStatus.COMPLETED -> EmeraldOnline.copy(alpha = 0.65f)
                                                FullMetadataSyncStatus.PAUSED -> AmberWarning.copy(alpha = 0.7f)
                                                FullMetadataSyncStatus.ERROR,
                                                FullMetadataSyncStatus.PARTIAL_ERROR -> LivePulseRed.copy(alpha = 0.65f)
                                                else -> SoftPurple.copy(alpha = 0.55f)
                                            }
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("full_metadata_sync_dashboard")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        "Full Metadata Sync Dashboard",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = fullSyncState.lastSyncTimeMs?.let {
                                                            "Last Sync: ${formatQaTestDate(it)}"
                                                        } ?: "Last Sync: Not run yet",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = when (fullSyncState.status) {
                                                        FullMetadataSyncStatus.COMPLETED -> EmeraldOnline.copy(alpha = 0.18f)
                                                        FullMetadataSyncStatus.SYNCING,
                                                        FullMetadataSyncStatus.DISCOVERING -> ElectricBlue.copy(alpha = 0.2f)
                                                        FullMetadataSyncStatus.PAUSED -> AmberWarning.copy(alpha = 0.2f)
                                                        FullMetadataSyncStatus.ERROR,
                                                        FullMetadataSyncStatus.PARTIAL_ERROR -> LivePulseRed.copy(alpha = 0.2f)
                                                        FullMetadataSyncStatus.IDLE -> MaterialTheme.colorScheme.surfaceContainerHighest
                                                    }
                                                ) {
                                                    Text(
                                                        text = fullSyncState.status.label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }

                                            if (fullSyncState.status == FullMetadataSyncStatus.DISCOVERING) {
                                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                            } else if (fullSyncState.totalDiscovered > 0) {
                                                LinearProgressIndicator(
                                                    progress = { (fullSyncState.progressPercent / 100f).coerceIn(0f, 1f) },
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }

                                            Text(
                                                text = fullSyncState.statusMessage,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )

                                            // 11-metric compact grid
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text("Discovered: ${fullSyncState.totalDiscovered}", style = MaterialTheme.typography.labelSmall)
                                                    Text("Imported: ${fullSyncState.totalImported}", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                                                    Text("New Added: ${fullSyncState.newChannelsAdded}", style = MaterialTheme.typography.labelSmall)
                                                    Text("Existing Kept: ${fullSyncState.existingChannelsSkipped}", style = MaterialTheme.typography.labelSmall)
                                                    Text("Duplicates: ${fullSyncState.duplicateRecords}", style = MaterialTheme.typography.labelSmall)
                                                }
                                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text("Invalid/Closed: ${fullSyncState.invalidRecords}", style = MaterialTheme.typography.labelSmall)
                                                    Text("Failed Imports: ${fullSyncState.failedImports}", style = MaterialTheme.typography.labelSmall, color = if (fullSyncState.failedImports > 0) LivePulseRed else MaterialTheme.colorScheme.onSurface)
                                                    Text("Remaining: ${fullSyncState.remainingRecords}", style = MaterialTheme.typography.labelSmall)
                                                    Text("Progress: ${fullSyncState.progressPercent}%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                    Text("Countries: ${fullSyncState.countriesCovered} (BD ${fullSyncState.bangladeshDiscovered} • IN ${fullSyncState.indiaDiscovered})", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }

                                            if (fullSyncState.metadataOnlyCount > 0 || fullSyncState.pendingStreamCount > 0) {
                                                Text(
                                                    text = "Metadata Only: ${fullSyncState.metadataOnlyCount} • Pending Verification: ${fullSyncState.pendingStreamCount} • Preserves existing records",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }

                                            val isFullSyncActive = fullSyncState.status == FullMetadataSyncStatus.DISCOVERING ||
                                                fullSyncState.status == FullMetadataSyncStatus.SYNCING

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Button(
                                                    enabled = !isBusy && !isFullSyncActive,
                                                    onClick = { adminViewModel.syncFullMetadataCatalog() },
                                                    colors = ButtonDefaults.buttonColors(containerColor = SoftPurple),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("admin_sync_full_global")
                                                ) {
                                                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.size(6.dp))
                                                    Text("Start Full Sync", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                OutlinedButton(
                                                    enabled = fullSyncState.status == FullMetadataSyncStatus.SYNCING,
                                                    onClick = { adminViewModel.pauseFullMetadataSync() },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("admin_pause_full_sync")
                                                ) {
                                                    Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.size(6.dp))
                                                    Text("Pause")
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    enabled = !isBusy && fullSyncState.hasPendingResume,
                                                    onClick = { adminViewModel.resumeFullMetadataSync() },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("admin_resume_full_sync")
                                                ) {
                                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.size(4.dp))
                                                    Text("Resume")
                                                }
                                                OutlinedButton(
                                                    enabled = !isBusy && fullSyncState.hasPendingRetry,
                                                    onClick = { adminViewModel.retryFailedMetadataSync() },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("admin_retry_full_sync")
                                                ) {
                                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.size(4.dp))
                                                    Text("Retry Failed")
                                                }
                                            }

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = {
                                                        val json = adminViewModel.exportBackupSummaryJson()
                                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                        clipboard.setPrimaryClip(ClipData.newPlainText("IPTV Backup JSON", json))
                                                        coroutineScope.launch {
                                                            snackbarHostState.showSnackbar("Copied backup snapshot JSON (${json.length} bytes) to clipboard.")
                                                        }
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("admin_copy_backup_json")
                                                ) {
                                                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.size(6.dp))
                                                    Text("Copy Backup JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                OutlinedButton(
                                                    enabled = !isBusy,
                                                    onClick = { showBackupRestoreDialog = true },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("admin_restore_backup_json")
                                                ) {
                                                    Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.size(6.dp))
                                                    Text("Restore Backup JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    enabled = !isBusy,
                                                    onClick = { adminViewModel.createManualBackup("Manual Admin Snapshot") },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("admin_create_room_backup_btn")
                                                ) {
                                                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.size(6.dp))
                                                    Text("Save DB Snapshot (${localBackups.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                val latestBackup = localBackups.firstOrNull()
                                                OutlinedButton(
                                                    enabled = !isBusy && latestBackup != null,
                                                    onClick = { latestBackup?.let { adminViewModel.restoreLocalBackup(it.backupId) } },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("admin_restore_room_backup_btn")
                                                ) {
                                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.size(6.dp))
                                                    Text(
                                                        latestBackup?.let { "Restore (${it.channelCount})" } ?: "No Snapshot",
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            enabled = !isBusy,
                                            onClick = {
                                                adminViewModel.syncCountryFromPublicDirectory("BD", includePending = true)
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("admin_quick_sync_bd")
                                        ) {
                                            Text("🇧🇩 Sync BD")
                                        }
                                        OutlinedButton(
                                            enabled = !isBusy,
                                            onClick = {
                                                adminViewModel.syncCountryFromPublicDirectory("IN", includePending = true)
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("admin_quick_sync_in")
                                        ) {
                                            Text("🇮🇳 Sync IN")
                                        }
                                    }

                                    // Country-Specific Sync Selector
                                    ExposedDropdownMenuBox(
                                        expanded = syncCountryExpanded,
                                        onExpandedChange = { syncCountryExpanded = !syncCountryExpanded }
                                    ) {
                                        OutlinedTextField(
                                            value = "${selectedSyncCountry.flagEmoji} ${selectedSyncCountry.code} • ${selectedSyncCountry.bilingualDisplayName()}",
                                            onValueChange = {},
                                            readOnly = true,
                                            singleLine = true,
                                            label = { Text("Select Country to Sync") },
                                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = syncCountryExpanded) },
                                            modifier = Modifier
                                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                                .fillMaxWidth()
                                        )
                                        ExposedDropdownMenu(
                                            expanded = syncCountryExpanded,
                                            onDismissRequest = { syncCountryExpanded = false },
                                            modifier = Modifier.heightIn(max = 260.dp)
                                        ) {
                                            syncCountriesList.forEach { country ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            "${country.flagEmoji} ${country.code} • ${country.bilingualDisplayName()}",
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    },
                                                    onClick = {
                                                        selectedSyncCountry = country
                                                        syncCountryExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Include directory channels awaiting stream",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Switch(
                                            checked = includePendingOnSync,
                                            onCheckedChange = { includePendingOnSync = it }
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            enabled = !isBusy,
                                            onClick = {
                                                adminViewModel.syncCountryFromPublicDirectory(
                                                    selectedSyncCountry.code,
                                                    includePending = includePendingOnSync
                                                )
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Sync ${selectedSyncCountry.code}")
                                        }
                                        OutlinedButton(
                                            enabled = !isBusy,
                                            onClick = { showM3uDialog = true },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Text("Import M3U")
                                        }
                                    }

                                    OutlinedButton(
                                        enabled = !isBusy,
                                        onClick = { adminViewModel.runStreamHealthCheck() },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Filled.HealthAndSafety, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text("Scan Active Streams for Broken Links")
                                    }

                                    Button(
                                        enabled = !isBusy,
                                        onClick = { adminViewModel.discoverOfficialBdSources() },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_overview_discover_bd")
                                    ) {
                                        Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text("🇧🇩 Discover Official BD Websites & Streams")
                                    }
                                }
                            }
                        }
                        // Recent Activity Preview Card
                        item {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Filled.History, contentDescription = null, tint = EmeraldOnline)
                                            Text("Recent Activity Monitor", style = MaterialTheme.typography.titleMedium)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                activityUserFilter = null
                                                selectedTab = 1
                                            }
                                        ) {
                                            Text("View All")
                                        }
                                    }
                                    if (activityLogs.isEmpty()) {
                                        Text(
                                            text = "No activity recorded yet. User logins, live watches, favorites, and admin actions appear here live.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        activityLogs.take(5).forEach { log ->
                                            ActivityLogCard(log = log)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 1: LIVE ACTIVITY MONITOR
                1 -> {
                    AdminActivityTab(
                        activityLogs = activityLogs,
                        userFilterEmail = activityUserFilter,
                        onClearUserFilter = { activityUserFilter = null },
                        isBusy = isBusy,
                        onClearAllLogs = { adminViewModel.clearActivityLogs() }
                    )
                }

                // 2: HEALTH, REAL PLAYBACK VERIFICATION & STREAM ALERTS
                2 -> {
                    var healthSearchQuery by rememberSaveable { mutableStateOf("") }
                    var healthFilterChip by rememberSaveable { mutableStateOf("flagged") }
                    var visibleHealthChannelsCount by rememberSaveable(healthSearchQuery, healthFilterChip) { mutableIntStateOf(60) }

                    val flaggedIssues = remember(allLoadedChannels) {
                        allLoadedChannels.filter {
                            it.status == ChannelStatus.BROKEN.value ||
                                it.status == ChannelStatus.AUTH_REQUIRED.value ||
                                it.status == ChannelStatus.INVALID_URL.value ||
                                it.healthStatus == "broken" ||
                                it.healthStatus == "auth_required" ||
                                it.healthStatus == "invalid_url" ||
                                it.healthStatus == "embed_disabled" ||
                                it.healthStatus == "vod_offline"
                        }.sortedBy {
                            when {
                                it.isInvalidUrl -> 0
                                it.isTempUnavailable -> 1
                                else -> 2
                            }
                        }
                    }
                    val bdChannels = remember(allLoadedChannels) {
                        allLoadedChannels.filter { it.countryCode.equals("BD", ignoreCase = true) }
                    }

                    val filteredHealthChannels = remember(allLoadedChannels, flaggedIssues, healthFilterChip, healthSearchQuery, channelPlaybackHealthMap) {
                        val q = healthSearchQuery.trim()
                        val base = when (healthFilterChip) {
                            "flagged" -> flaggedIssues
                            "verified" -> allLoadedChannels.filter { it.streamVerified || it.advancedStatusLabel() == "VERIFIED WORKING" }
                            "pending" -> allLoadedChannels.filter { it.isPendingVerification || it.isUnverified }
                            "youtube" -> allLoadedChannels.filter { it.isYouTubeEmbed }
                            "hls_dash" -> allLoadedChannels.filter { !it.isYouTubeEmbed && it.streamUrl.isNotBlank() }
                            else -> allLoadedChannels.filter { it.streamUrl.isNotBlank() || it.isYouTubeEmbed }
                        }
                        if (q.isEmpty()) base
                        else base.filter {
                            it.name.contains(q, ignoreCase = true) ||
                                it.countryCode.contains(q, ignoreCase = true) ||
                                it.category.contains(q, ignoreCase = true)
                        }
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 1. Bangladesh Specific Health Summary
                        item {
                            BangladeshHealthSummaryCard(
                                bdChannels = bdChannels,
                                lastCheckedMs = lastBdCheckTimeMs ?: lastAutoCheckTimeMs,
                                isBusy = isBusy,
                                lastDiscoveryReport = lastDiscoveryReport,
                                deviceChecklists = deviceChecklists,
                                cooldownHostsCount = cooldownHosts.size,
                                onClearCooldowns = { adminViewModel.clearStreamCooldowns() },
                                onDiscoverOfficialBd = { adminViewModel.discoverOfficialBdSources() },
                                onRecheckBd = { adminViewModel.recheckBangladeshChannels() },
                                onOpenReport = { showBdHealthReportDialog = true },
                                onExportReport = { showExportReportDialog = true }
                            )
                        }

                        // 2. Real Playback Verification Queue Control Panel
                        item {
                            AdminPlaybackQueueCard(
                                playbackQueueState = playbackQueueState,
                                isBusy = isBusy,
                                onVerifyPending = { adminViewModel.verifyPendingChannels() },
                                onVerifyFailed = { adminViewModel.verifyFailedChannels() },
                                onVerifyAll = { adminViewModel.verifyAllPlayableChannels() },
                                onPause = { adminViewModel.pausePlaybackVerification() },
                                onResume = { adminViewModel.resumePlaybackVerification() },
                                onCancel = { adminViewModel.cancelPlaybackVerification() },
                                onRetryFailed = { adminViewModel.retryFailedPlaybackTests() }
                            )
                        }

                        // 3. Periodic HTTP Probe Configuration Card
                        item {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(
                                    1.dp,
                                    if (flaggedIssues.isEmpty()) EmeraldOnline.copy(alpha = 0.5f) else LivePulseRed.copy(alpha = 0.6f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (flaggedIssues.isEmpty()) Icons.Filled.HealthAndSafety else Icons.Filled.Warning,
                                            contentDescription = null,
                                            tint = if (flaggedIssues.isEmpty()) EmeraldOnline else LivePulseRed
                                        )
                                        Text(
                                            text = if (flaggedIssues.isEmpty()) {
                                                "All Checked Streams Healthy"
                                            } else {
                                                "${flaggedIssues.size} Stream Alert(s) Flagged"
                                            },
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                    Text(
                                        text = "HTTP Probes verify HTTP status codes, manifests, and headers without decoding. Real Playback Verification decodes video frames.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Automated Periodic Health Check",
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                            Text(
                                                text = if (autoHealthCheckEnabled) {
                                                    val tsText = lastAutoCheckTimeMs?.let {
                                                        val minsAgo = ((System.currentTimeMillis() - it) / 60_000L).coerceAtLeast(0L)
                                                        " • Last run ${minsAgo}m ago"
                                                    }.orEmpty()
                                                    "Active: probes 60 streams every ${monitorIntervalMinutes}m$tsText"
                                                } else {
                                                    "Paused: enable to auto-check rolling batches (${monitorIntervalMinutes}m)"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (autoHealthCheckEnabled) EmeraldOnline else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = autoHealthCheckEnabled,
                                            onCheckedChange = { adminViewModel.toggleAutoHealthCheck(it, monitorIntervalMinutes) },
                                            modifier = Modifier.testTag("admin_auto_health_switch")
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Interval:",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        listOf(15L, 30L, 60L).forEach { mins ->
                                            FilterChip(
                                                selected = monitorIntervalMinutes == mins,
                                                onClick = {
                                                    adminViewModel.setMonitorIntervalMinutes(mins)
                                                    coroutineScope.launch {
                                                        preferences.setMonitorIntervalMinutes(mins)
                                                    }
                                                },
                                                label = { Text("${mins}m") }
                                            )
                                        }
                                    }
                                    Button(
                                        enabled = !isBusy,
                                        onClick = { adminViewModel.runStreamHealthCheck() },
                                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                        modifier = Modifier.fillMaxWidth().testTag("admin_probe_streams_now")
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text("Probe Live Stream Headers Now (HTTP)")
                                    }
                                }
                            }
                        }

                        // 4. Channel Health Monitor & Playback Inspector Header & Filters
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Channel Health & Playback Monitor (${filteredHealthChannels.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                OutlinedTextField(
                                    value = healthSearchQuery,
                                    onValueChange = { healthSearchQuery = it },
                                    placeholder = { Text("Search by name, country, or category...") },
                                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_health_search_input"),
                                    singleLine = true
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val filterTabs = listOf(
                                        "flagged" to "Flagged Issues (${flaggedIssues.size})",
                                        "pending" to "Pending Verification",
                                        "verified" to "Verified Working",
                                        "youtube" to "YouTube Live",
                                        "hls_dash" to "Direct Streams",
                                        "all" to "All Channels"
                                    )
                                    items(filterTabs) { (key, label) ->
                                        FilterChip(
                                            selected = healthFilterChip == key,
                                            onClick = { healthFilterChip = key },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag("health_chip_$key")
                                        )
                                    }
                                }
                            }
                        }

                        // 5. Channel Health List
                        val visibleChannels = filteredHealthChannels.take(visibleHealthChannelsCount)
                        items(visibleChannels, key = { "health_${it.id}" }) { ch ->
                            val healthResult = channelPlaybackHealthMap[ch.id]
                            AdminChannelHealthCard(
                                channel = ch,
                                healthResult = healthResult,
                                isBusy = isBusy,
                                onVerifySingle = { adminViewModel.verifySelectedChannel(ch) },
                                onProbeHttp = { adminViewModel.recheckSingleChannel(ch) }
                            )
                        }

                        if (visibleHealthChannelsCount < filteredHealthChannels.size) {
                            item {
                                OutlinedButton(
                                    onClick = { visibleHealthChannelsCount += 60 },
                                    modifier = Modifier.fillMaxWidth().testTag("admin_health_load_more")
                                ) {
                                    Text("Load More Channels (+60)")
                                }
                            }
                        }
                    }
                }

                // 3: DEVICE QA
                3 -> {
                    DeviceQaContent(
                        channels = allLoadedChannels,
                        deviceChecklists = deviceChecklists,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("admin_device_qa_tab"),
                        onSaveChecklist = { updated ->
                            coroutineScope.launch {
                                preferences.savePlaybackChecklist(updated)
                                snackbarHostState.showSnackbar("Saved Device QA for ${updated.channelName.ifBlank { updated.channelId }}")
                            }
                        },
                        onOpenExportReport = { showExportReportDialog = true }
                    )
                }

                // 4: SYSTEM DIAGNOSTICS
                4 -> {
                    AdminDiagnosticsTab(
                        adminViewModel = adminViewModel,
                        onExportReport = { showExportReportDialog = true }
                    )
                }

                // 5: CHANNELS
                5 -> {
                    LaunchedEffect(channelSearch, channelStatusFilter, localStats.totalChannels) {
                        adminViewModel.searchAdminChannels(channelSearch, channelStatusFilter)
                    }
                    val statusFilters = listOf(
                        "All",
                        "working",
                        "verified_working",
                        "pending_verification",
                        "metadata_only",
                        "geo_restricted",
                        "direct_hls",
                        "youtube",
                        "vod_offline",
                        "free",
                        "paid",
                        "directory_only",
                        "unverified",
                        "http_404",
                        "http_403",
                        "auth_required",
                        "temp_unavailable",
                        "broken",
                        "offline",
                        "invalid_url",
                        "disabled"
                    )
                    val useRoomPaged = localStats.isSeeded
                    val filteredChannels = remember(allLoadedChannels, channelSearch, channelStatusFilter, useRoomPaged) {
                        if (useRoomPaged) emptyList()
                        else {
                            val q = channelSearch.trim()
                            val matchingCodes = if (q.isEmpty()) emptySet() else WorldCountriesCatalog.findCountryCodesMatchingQuery(q)
                            allLoadedChannels.filter { ch ->
                                val matchStatus = when (channelStatusFilter) {
                                    "All" -> true
                                    "working" -> ch.isLivePlayable
                                    "verified_working" -> ch.advancedStatusLabel() == "VERIFIED WORKING"
                                    "pending_verification" -> ch.isPendingVerification
                                    "metadata_only" -> ch.isMetadataOnly
                                    "geo_restricted" -> ch.isRegionRestricted
                                    "direct_hls" -> ch.isLivePlayable && !ch.isYouTubeEmbed
                                    "youtube" -> ch.isLivePlayable && ch.isYouTubeEmbed
                                    "vod_offline" -> !ch.isLivePlayable && ch.hasOfficialYouTubeChannel
                                    "free" -> ch.isLivePlayable && !ch.isPaid
                                    "paid" -> ch.isPaid || ch.isAuthRequired || ch.isHttp403
                                    "directory_only" -> ch.isDirectoryOnly
                                    "unverified" -> ch.isUnverified
                                    "http_404" -> ch.isHttp404
                                    "http_403" -> ch.isHttp403
                                    "auth_required" -> ch.isAuthRequired
                                    "temp_unavailable" -> ch.isTempUnavailable
                                    "broken" -> ch.status.equals("broken", ignoreCase = true)
                                    "offline" -> ch.status.equals("broken", ignoreCase = true) || ch.isInvalidUrl
                                    "invalid_url" -> ch.isInvalidUrl
                                    "disabled" -> ch.status.equals("disabled", ignoreCase = true)
                                    else -> ch.status.equals(channelStatusFilter, ignoreCase = true)
                                }
                                val matchQuery = q.isEmpty() ||
                                    ch.name.contains(q, ignoreCase = true) ||
                                    ch.countryCode.contains(q, ignoreCase = true) ||
                                    ch.countryName.contains(q, ignoreCase = true) ||
                                    ch.language.contains(q, ignoreCase = true) ||
                                    ch.category.contains(q, ignoreCase = true) ||
                                    ch.streamFormat.contains(q, ignoreCase = true) ||
                                    ch.accessType.contains(q, ignoreCase = true) ||
                                    ch.playbackType.contains(q, ignoreCase = true) ||
                                    ch.description.contains(q, ignoreCase = true) ||
                                    ch.networkType.contains(q, ignoreCase = true) ||
                                    ch.source.contains(q, ignoreCase = true) ||
                                    (matchingCodes.isNotEmpty() && ch.countryCode.uppercase() in matchingCodes)
                                matchStatus && matchQuery
                            }
                        }
                    }

                    val displayedChannels = if (useRoomPaged) {
                        adminPagedChannels.items
                    } else {
                        filteredChannels.take(visibleAdminChannelsCount)
                    }
                    val adminListState = androidx.compose.foundation.lazy.rememberLazyListState()
                    val shouldLoadMoreAdminRoom by remember(
                        useRoomPaged,
                        adminPagedChannels.items.size,
                        adminPagedChannels.hasMore,
                        adminPagedChannels.isLoading
                    ) {
                        derivedStateOf {
                            if (!useRoomPaged || !adminPagedChannels.hasMore || adminPagedChannels.isLoading || adminPagedChannels.items.isEmpty()) {
                                false
                            } else {
                                val layoutInfo = adminListState.layoutInfo
                                val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                                val totalItems = layoutInfo.totalItemsCount
                                totalItems > 0 && lastVisible >= (totalItems - 6).coerceAtLeast(0)
                            }
                        }
                    }
                    LaunchedEffect(shouldLoadMoreAdminRoom) {
                        if (shouldLoadMoreAdminRoom) {
                            adminViewModel.loadMoreAdminChannels()
                        }
                    }

                    LazyColumn(
                        state = adminListState,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            OutlinedTextField(
                                value = channelSearch,
                                onValueChange = { channelSearch = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Search all $totalRecordsDisplay channels (EN / বাংলা)...") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (channelSearch.isNotEmpty()) {
                                        IconButton(onClick = { channelSearch = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                        if (useRoomPaged) {
                            item {
                                Text(
                                    text = "Showing ${displayedChannels.size} of ${adminPagedChannels.totalMatching} matching channels in Room SQLite",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ElectricBlueBright
                                )
                            }
                        }
                        item {
                            val statusCounts = remember(allLoadedChannels, adminStatusCounts, useRoomPaged) {
                                if (useRoomPaged && adminStatusCounts.isNotEmpty()) {
                                    adminStatusCounts
                                } else {
                                    mapOf(
                                        "All" to allLoadedChannels.size,
                                        "working" to allLoadedChannels.count { it.isLivePlayable },
                                        "verified_working" to allLoadedChannels.count { it.advancedStatusLabel() == "VERIFIED WORKING" },
                                        "pending_verification" to allLoadedChannels.count { it.isPendingVerification },
                                        "metadata_only" to allLoadedChannels.count { it.isMetadataOnly },
                                        "geo_restricted" to allLoadedChannels.count { it.isRegionRestricted },
                                        "direct_hls" to allLoadedChannels.count { it.isLivePlayable && !it.isYouTubeEmbed },
                                        "youtube" to allLoadedChannels.count { it.isLivePlayable && it.isYouTubeEmbed },
                                        "vod_offline" to allLoadedChannels.count { !it.isLivePlayable && it.hasOfficialYouTubeChannel },
                                        "free" to allLoadedChannels.count { it.isLivePlayable && !it.isPaid },
                                        "paid" to allLoadedChannels.count { it.isPaid || it.isAuthRequired || it.isHttp403 },
                                        "directory_only" to allLoadedChannels.count { it.isDirectoryOnly },
                                        "unverified" to allLoadedChannels.count { it.isUnverified },
                                        "http_404" to allLoadedChannels.count { it.isHttp404 },
                                        "http_403" to allLoadedChannels.count { it.isHttp403 },
                                        "auth_required" to allLoadedChannels.count { it.isAuthRequired },
                                        "temp_unavailable" to allLoadedChannels.count { it.isTempUnavailable },
                                        "broken" to allLoadedChannels.count { it.status.equals("broken", ignoreCase = true) },
                                        "offline" to allLoadedChannels.count { it.status.equals("broken", ignoreCase = true) || it.isInvalidUrl },
                                        "invalid_url" to allLoadedChannels.count { it.isInvalidUrl },
                                        "disabled" to allLoadedChannels.count { it.status.equals("disabled", ignoreCase = true) }
                                    )
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(statusFilters) { st ->
                                    val selected = st == channelStatusFilter
                                    val count = statusCounts[st] ?: 0
                                    val label = when (st) {
                                        "working" -> "Working"
                                        "verified_working" -> "Verified Working"
                                        "pending_verification" -> "Pending Verification"
                                        "metadata_only" -> "Metadata Only"
                                        "geo_restricted" -> "Geo Restricted"
                                        "direct_hls" -> "Direct HLS"
                                        "youtube" -> "YouTube Live"
                                        "vod_offline" -> "YT VOD/Offline"
                                        "free" -> "Free Playable"
                                        "paid" -> "Paid/Auth Req"
                                        "directory_only" -> "Directory Only"
                                        "unverified" -> "Unverified"
                                        "http_404" -> "HTTP 404"
                                        "http_403" -> "HTTP 403"
                                        "auth_required" -> "Authorization Required"
                                        "temp_unavailable" -> "Temporarily Unavailable"
                                        "broken" -> "Broken"
                                        "offline" -> "Broken + Invalid"
                                        "invalid_url" -> "Invalid URL"
                                        "disabled" -> "Disabled"
                                        else -> "All"
                                    }
                                    Surface(
                                        onClick = { channelStatusFilter = st },
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) ElectricBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                        ),
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text(
                                            text = "$label ($count)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) CrispWhite else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        items(displayedChannels, key = { it.id }) { channel ->
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        ChannelLogoAvatar(logoUrl = channel.logoUrl, channelName = channel.name, size = 48.dp)
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = channel.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = buildString {
                                                    if (channel.countryFlag.isNotBlank()) append("${channel.countryFlag} ")
                                                    if (channel.countryCode.isNotBlank()) append("${channel.countryCode} • ")
                                                    append(channel.bilingualCountryName())
                                                    if (channel.language.isNotBlank()) append(" • ${channel.language}")
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val runtimeSt = com.example.playback.PlaybackRuntimeState.runtimeStatusFor(channel.id)
                                            val diagLabel = channel.diagnosticStatusLabel(runtimeSt?.name)
                                            val diagReason = channel.diagnosticStatusReason()
                                            Text(
                                                text = buildString {
                                                    append(diagLabel)
                                                    if (diagReason.isNotBlank() && diagReason != diagLabel) {
                                                        append(" • $diagReason")
                                                    }
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = when (diagLabel) {
                                                    "Working" -> EmeraldOnline
                                                    "Buffering" -> ElectricBlueBright
                                                    "Broken Stream" -> LivePulseRed
                                                    "Unsupported Format", "Unavailable" -> AmberWarning
                                                    "Not Tested" -> SoftPurple
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        Text(
                                            text = if (channel.status == ChannelStatus.ACTIVE.value) "Active" else "Disabled",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (channel.status == ChannelStatus.ACTIVE.value) EmeraldOnline
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (channel.streamUrl.isNotBlank() ||
                                            (channel.isYouTubeEmbed && (channel.hasYouTubeLiveVideo || channel.hasOfficialYouTubeChannel))
                                        ) {
                                            IconButton(
                                                enabled = !isBusy,
                                                onClick = { adminViewModel.recheckSingleChannel(channel) },
                                                modifier = Modifier.testTag("admin_retest_${channel.id}")
                                            ) {
                                                Icon(Icons.Filled.Refresh, contentDescription = "Re-test stream", tint = EmeraldOnline)
                                            }
                                        }
                                        Switch(
                                            checked = channel.status == ChannelStatus.ACTIVE.value,
                                            enabled = !isBusy,
                                            onCheckedChange = { adminViewModel.toggleChannelStatus(channel, it) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        )
                                        IconButton(
                                            enabled = !isBusy,
                                            onClick = {
                                                editingChannel = channel
                                                showChannelDialog = true
                                            }
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit channel", tint = ElectricBlueBright)
                                        }
                                        IconButton(
                                            enabled = !isBusy,
                                            onClick = {
                                                pendingDelete = Triple(
                                                    "Delete Channel?",
                                                    "Permanently remove \"${channel.name}\" from the global catalog?",
                                                    { adminViewModel.deleteChannel(channel.id) }
                                                )
                                            }
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete channel", tint = LivePulseRed)
                                        }
                                    }
                                }
                            }
                        }
                        if (useRoomPaged && adminPagedChannels.hasMore) {
                            val remaining = (adminPagedChannels.totalMatching - displayedChannels.size).coerceAtLeast(0)
                            item {
                                OutlinedButton(
                                    enabled = !adminPagedChannels.isLoading,
                                    onClick = { adminViewModel.loadMoreAdminChannels() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_channels_load_more")
                                ) {
                                    Text(
                                        if (adminPagedChannels.isLoading) "Loading next channels from Room DB..."
                                        else "Load More (+${minOf(80, remaining)} / $remaining remaining)"
                                    )
                                }
                            }
                        } else if (!useRoomPaged && visibleAdminChannelsCount < filteredChannels.size) {
                            item {
                                val remaining = filteredChannels.size - visibleAdminChannelsCount
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            visibleAdminChannelsCount = (visibleAdminChannelsCount + 80).coerceAtMost(filteredChannels.size)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("admin_channels_load_more")
                                    ) {
                                        Text("Load More (+${minOf(80, remaining)})")
                                    }
                                    OutlinedButton(
                                        onClick = { visibleAdminChannelsCount = filteredChannels.size },
                                        modifier = Modifier.testTag("admin_channels_show_all")
                                    ) {
                                        Text("Show All (${filteredChannels.size})")
                                    }
                                }
                            }
                        }
                        if (!quotaStatus.isPaused && hasMoreCloudPages && totalRecordsDisplay > allLoadedChannels.size) {
                            item {
                                Button(
                                    enabled = !isLoadingMoreCloud && !isBusy,
                                    onClick = { adminViewModel.loadNextCloudPage(100L) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_load_next_cloud_page")
                                ) {
                                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.size(8.dp))
                                    Text(if (isLoadingMoreCloud) "Loading cloud page..." else "Load Next Page from Cloud (+100)")
                                }
                            }
                        }
                        item { Spacer(modifier = Modifier.height(72.dp)) }
                    }
                }

                // 6: CATEGORIES
                6 -> {
                    val filteredCats = remember(categories, categorySearch) {
                        val q = categorySearch.trim()
                        if (q.isEmpty()) categories
                        else categories.filter {
                            it.name.contains(q, ignoreCase = true) ||
                                it.bengaliName.contains(q, ignoreCase = true)
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            OutlinedTextField(
                                value = categorySearch,
                                onValueChange = { categorySearch = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Search ${categories.size} categories...") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (categorySearch.isNotEmpty()) {
                                        IconButton(onClick = { categorySearch = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                        items(filteredCats, key = { it.id }) { cat ->
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            cat.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${cat.bengaliName} • ${cat.status}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        enabled = !isBusy,
                                        onClick = {
                                            editingCategory = cat
                                            showCategoryDialog = true
                                        }
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = "Edit category", tint = ElectricBlueBright)
                                    }
                                    IconButton(
                                        enabled = !isBusy,
                                        onClick = {
                                            pendingDelete = Triple(
                                                "Delete Category?",
                                                "Permanently remove category \"${cat.name}\"?",
                                                { adminViewModel.deleteCategory(cat.id) }
                                            )
                                        }
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Delete category", tint = LivePulseRed)
                                    }
                                }
                            }
                        }
                        item { Spacer(modifier = Modifier.height(72.dp)) }
                    }
                }

                // 7: COUNTRIES
                7 -> {
                    val filteredCountries = remember(countries, countrySearch) {
                        val q = countrySearch.trim()
                        if (q.isEmpty()) countries
                        else countries.filter {
                            it.name.contains(q, ignoreCase = true) ||
                                it.effectiveBengaliName().contains(q, ignoreCase = true) ||
                                it.nativeName.contains(q, ignoreCase = true) ||
                                it.code.contains(q, ignoreCase = true) ||
                                it.region.contains(q, ignoreCase = true)
                        }
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            OutlinedTextField(
                                value = countrySearch,
                                onValueChange = { countrySearch = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Search ${countries.size} countries (EN / বাংলা / ISO)...") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (countrySearch.isNotEmpty()) {
                                        IconButton(onClick = { countrySearch = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                        items(filteredCountries, key = { it.id }) { country ->
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(country.flagEmoji, style = MaterialTheme.typography.headlineSmall)
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = country.bilingualDisplayName(),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${country.code} • ${country.region} • ${country.status}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        OutlinedButton(
                                            enabled = !isBusy,
                                            onClick = {
                                                adminViewModel.syncCountryFromPublicDirectory(country.code, includePending = true)
                                            },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Text("Sync ${country.code}", maxLines = 1)
                                        }
                                        Spacer(modifier = Modifier.weight(1f))
                                        IconButton(
                                            enabled = !isBusy,
                                            onClick = {
                                                editingCountry = country
                                                showCountryDialog = true
                                            }
                                        ) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit country", tint = ElectricBlueBright)
                                        }
                                        IconButton(
                                            enabled = !isBusy,
                                            onClick = {
                                                pendingDelete = Triple(
                                                    "Delete Country?",
                                                    "Permanently remove \"${country.name} (${country.code})\" from the country directory?",
                                                    { adminViewModel.deleteCountry(country.id) }
                                                )
                                            }
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete country", tint = LivePulseRed)
                                        }
                                    }
                                }
                            }
                        }
                        item { Spacer(modifier = Modifier.height(72.dp)) }
                    }
                }

                // 8: USERS & PERSISTENT GMAIL BLOCK LIST
                8 -> {
                    val filteredUsers = remember(users, userSearch) {
                        val q = userSearch.trim()
                        if (q.isEmpty()) users
                        else users.filter {
                            it.displayName.contains(q, ignoreCase = true) ||
                                it.email.contains(q, ignoreCase = true)
                        }
                    }
                    val blockedEmailSet = remember(blockedEmails) {
                        blockedEmails.map { it.emailLower.lowercase() }.toSet()
                    }
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = LivePulseRed.copy(alpha = 0.08f)),
                                border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.55f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_gmail_block_list_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Filled.Block, contentDescription = null, tint = LivePulseRed)
                                        Column {
                                            Text(
                                                text = "Gmail Block List (${blockedEmails.size})",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = LivePulseRed
                                            )
                                            Text(
                                                text = "Blocked Gmails stay in this list automatically and cannot use the app until you tap Unblock.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = blockGmailInput,
                                        onValueChange = { blockGmailInput = it },
                                        label = { Text("Gmail address to block") },
                                        placeholder = { Text("example@gmail.com") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_block_gmail_input"),
                                        shape = RoundedCornerShape(12.dp)
                                    )

                                    OutlinedTextField(
                                        value = blockReasonInput,
                                        onValueChange = { blockReasonInput = it },
                                        label = { Text("Reason (optional)") },
                                        placeholder = { Text("Blocked by Admin") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_block_reason_input"),
                                        shape = RoundedCornerShape(12.dp)
                                    )

                                    Button(
                                        enabled = !isBusy && IptvRepository.isValidEmailFormat(blockGmailInput),
                                        onClick = {
                                            val target = blockGmailInput
                                            val why = blockReasonInput.ifBlank { "Blocked by Admin" }
                                            adminViewModel.blockGmail(target, why)
                                            blockGmailInput = ""
                                            blockReasonInput = ""
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("admin_block_gmail_button")
                                    ) {
                                        Icon(Icons.Filled.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.size(8.dp))
                                        Text("Block Gmail Permanently", color = CrispWhite, fontWeight = FontWeight.Bold)
                                    }

                                    if (blockedEmails.isNotEmpty()) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.testTag("admin_blocked_gmail_list")
                                        ) {
                                            Text(
                                                text = "Blocked Gmails (Persistent until Unblocked):",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            blockedEmails.forEach { record ->
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                                    border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.4f)),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = record.emailLower,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = "Reason: ${record.reason.ifBlank { "Blocked by Admin" }} • ${formatActivityTimestamp(record.createdAt)}",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        OutlinedButton(
                                                            enabled = !isBusy,
                                                            onClick = { adminViewModel.unblockGmail(record.emailLower) },
                                                            border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.7f)),
                                                            modifier = Modifier
                                                                .heightIn(min = 48.dp)
                                                                .testTag("admin_unblock_gmail_${record.id}")
                                                        ) {
                                                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(16.dp))
                                                            Spacer(modifier = Modifier.size(4.dp))
                                                            Text("Unblock", color = EmeraldOnline)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            OutlinedTextField(
                                value = userSearch,
                                onValueChange = { userSearch = it },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("Search ${users.size} users or Gmail...") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (userSearch.isNotEmpty()) {
                                        IconButton(onClick = { userSearch = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                        }
                        items(filteredUsers, key = { it.userId }) { user ->
                            val isOwnerAccount = user.email.equals(IptvRepository.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)
                            val isSelfAccount = user.email.isNotBlank() &&
                                user.email.equals(connectedAdminEmail, ignoreCase = true)
                            val isProtectedAdmin = isOwnerAccount || isSelfAccount
                            val isUserAdmin = isOwnerAccount || user.role == "admin" || user.userId in adminUids
                            val isGmailBlocked = user.email.isNotBlank() &&
                                user.email.lowercase() in blockedEmailSet
                            val isUserBlocked = user.status != "active" || isGmailBlocked
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                border = when {
                                    isUserBlocked -> BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.65f))
                                    isOwnerAccount -> BorderStroke(1.dp, SoftPurple.copy(alpha = 0.6f))
                                    else -> null
                                }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(user.displayName, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                user.email,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                "Last active: ${formatActivityTimestamp(user.updatedAt)} • Lang: ${user.preferredLanguage.uppercase()}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ElectricBlueBright
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = when {
                                                isUserBlocked -> LivePulseRed.copy(alpha = 0.2f)
                                                isUserAdmin -> SoftPurple.copy(alpha = 0.2f)
                                                else -> ElectricBlue.copy(alpha = 0.16f)
                                            }
                                        ) {
                                            Text(
                                                text = when {
                                                    isUserBlocked -> "BLOCKED"
                                                    isOwnerAccount -> "OWNER"
                                                    isSelfAccount -> "ADMIN (YOU)"
                                                    isUserAdmin -> "ADMIN"
                                                    else -> "USER"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = when {
                                                    isUserBlocked -> LivePulseRed
                                                    isUserAdmin -> SoftPurple
                                                    else -> ElectricBlueBright
                                                },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text("Admin", style = MaterialTheme.typography.bodySmall)
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Switch(
                                                checked = isUserAdmin,
                                                enabled = !isBusy && !isProtectedAdmin,
                                                onCheckedChange = { adminViewModel.toggleUserAdmin(user, it) }
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text("Active", style = MaterialTheme.typography.bodySmall)
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Switch(
                                                checked = !isUserBlocked,
                                                enabled = !isBusy && !isProtectedAdmin,
                                                onCheckedChange = { adminViewModel.toggleUserStatus(user.userId, it, user.email) }
                                            )
                                        }
                                    }
                                    if (!isProtectedAdmin && user.email.isNotBlank()) {
                                        OutlinedButton(
                                            enabled = !isBusy,
                                            onClick = {
                                                if (isUserBlocked) {
                                                    adminViewModel.toggleUserStatus(user.userId, true, user.email)
                                                } else {
                                                    adminViewModel.toggleUserStatus(user.userId, false, user.email)
                                                }
                                            },
                                            border = BorderStroke(
                                                1.dp,
                                                if (isUserBlocked) EmeraldOnline.copy(alpha = 0.7f) else LivePulseRed.copy(alpha = 0.7f)
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_user_block_btn_${user.userId}")
                                        ) {
                                            Icon(
                                                imageVector = if (isUserBlocked) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                                contentDescription = null,
                                                tint = if (isUserBlocked) EmeraldOnline else LivePulseRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.size(6.dp))
                                            Text(
                                                text = if (isUserBlocked) "Unblock Gmail" else "Block Gmail",
                                                color = if (isUserBlocked) EmeraldOnline else LivePulseRed
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            activityUserFilter = user.email.ifBlank { user.userId }
                                            selectedTab = 1
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text("Monitor User Activity")
                                    }
                                }
                            }
                        }
                    }
                }

                // 9: PRODUCTION HEALTH & DATABASE INTEGRITY DASHBOARD
                9 -> {
                    ProductionHealthDashboardTab(
                        localStats = localStats,
                        audit = databaseIntegrityAudit,
                        isAuditing = isRunningIntegrityAudit,
                        isBusy = isBusy,
                        quotaStatus = quotaStatus,
                        syncState = fullSyncState,
                        importHistory = effectiveImportHistory,
                        backups = localBackups,
                        runtimeHealthMap = channelPlaybackHealthMap,
                        probeCacheSize = adminViewModel.healthProbeCacheSize(),
                        lastMonitorSummary = lastMonitorSummary,
                        totalCountries = countriesDisplay,
                        totalCategories = categoriesDisplay,
                        onRunAudit = { adminViewModel.runDatabaseIntegrityAudit(context.applicationContext) },
                        onSmartBatchVerify = { adminViewModel.runSmartDueBatchVerification(limit = 25, minAgeHours = 6L) },
                        onCreateBackup = { adminViewModel.createManualBackup("Production Health Dashboard Backup") },
                        onClearProbeCache = { adminViewModel.clearHealthProbeCache() }
                    )
                }
            }
        }
    }

    if (showChannelDialog) {
        ChannelEditorDialog(
            initialChannel = editingChannel,
            countries = countries,
            categories = categories,
            onDismiss = { showChannelDialog = false },
            onTestStreamUrl = { id, name, url, format, ytCid, ytVid ->
                adminViewModel.probeCandidateUrl(id, name, url, format, ytCid, ytVid)
            },
            onSave = { model, isEdit -> adminViewModel.saveChannel(model, isEdit) }
        )
    }
    if (showCategoryDialog) {
        CategoryEditorDialog(
            initialCategory = editingCategory,
            onDismiss = { showCategoryDialog = false },
            onSave = { model, isEdit -> adminViewModel.saveCategory(model, isEdit) }
        )
    }
    if (showCountryDialog) {
        CountryEditorDialog(
            initialCountry = editingCountry,
            onDismiss = { showCountryDialog = false },
            onSave = { model, isEdit -> adminViewModel.saveCountry(model, isEdit) }
        )
    }
    if (showM3uDialog) {
        M3uImportDialog(
            onDismiss = { showM3uDialog = false },
            onImport = { input -> adminViewModel.importM3uPlaylist(input) }
        )
    }
    if (showBulkImportDialog) {
        BulkCsvJsonImportDialog(
            onDismiss = { showBulkImportDialog = false },
            onImport = { rawText, skipDups -> adminViewModel.importBulkCsvOrJson(rawText, skipDups) }
        )
    }
    if (showBackupRestoreDialog) {
        BackupRestoreDialog(
            onDismiss = { showBackupRestoreDialog = false },
            onRestore = { rawJson -> adminViewModel.restoreBackupJson(rawJson) }
        )
    }
    if (showDuplicateDialog) {
        DuplicateScannerDialog(
            groups = duplicateGroups,
            onDismiss = {
                showDuplicateDialog = false
                adminViewModel.clearDuplicateGroups()
            },
            onRemoveExtras = { ids -> adminViewModel.removeDuplicateChannels(ids) }
        )
    }
    if (showBdHealthReportDialog) {
        val bdChannelsForReport = remember(allLoadedChannels) {
            allLoadedChannels.filter { it.countryCode.equals("BD", ignoreCase = true) }
        }
        BangladeshHealthReportDialog(
            bdChannels = bdChannelsForReport,
            lastCheckedMs = lastBdCheckTimeMs ?: lastAutoCheckTimeMs,
            isBusy = isBusy,
            deviceChecklists = deviceChecklists,
            onDismiss = { showBdHealthReportDialog = false },
            onRecheckChannel = { ch -> adminViewModel.recheckSingleChannel(ch) },
            onEditChannel = { ch ->
                showBdHealthReportDialog = false
                editingChannel = ch
                showChannelDialog = true
            },
            onExportReport = {
                showBdHealthReportDialog = false
                showExportReportDialog = true
            }
        )
    }
    if (showExportReportDialog) {
        AdminExportReportDialog(
            allChannels = allLoadedChannels,
            deviceChecklists = deviceChecklists,
            lastHealthCheckMs = lastBdCheckTimeMs ?: lastAutoCheckTimeMs,
            serverMetrics = serverMetrics,
            onDismiss = { showExportReportDialog = false },
            onFeedback = { msg ->
                coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
            }
        )
    }
    activeHistoryBucket?.let { bucket ->
        SyncImportHistoryDialog(
            bucket = bucket,
            snapshot = effectiveImportHistory,
            canRetryFailed = fullSyncState.hasPendingRetry,
            onRetryFailed = {
                activeHistoryBucket = null
                adminViewModel.retryFailedMetadataSync()
            },
            onDismiss = { activeHistoryBucket = null }
        )
    }
    if (showPublishUpdateDialog) {
        AdminPublishUpdateDialog(
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME,
            initialInfo = currentUpdateConfig,
            isPublishing = isPublishingUpdate,
            serverErrorMessage = publishUpdateError,
            onDismiss = {
                publishUpdateError = null
                showPublishUpdateDialog = false
            },
            onPublish = { info ->
                publishUpdateError = null
                isPublishingUpdate = true
                coroutineScope.launch {
                    try {
                        val result = appUpdateRepository.publishUpdate(info)
                        result.onSuccess {
                            currentUpdateConfig = info
                            preferences.saveUpdateReleaseDefaults(info.updateUrl, info.sha256)
                            appUpdateRepository.pushLiveSyncUpdate(
                                versionLabel = info.latestVersionName,
                                message = info.updateTitle,
                                updatedBy = connectedAdminEmail
                            )
                            publishUpdateError = null
                            showPublishUpdateDialog = false
                            snackbarHostState.showSnackbar(
                                "Update v${info.latestVersionName} (${info.latestVersionCode}) published to all devices!"
                            )
                        }.onFailure { err ->
                            publishUpdateError = err.localizedMessage ?: "Failed to publish update. Check HTTPS link, SHA-256, and admin login."
                        }
                    } finally {
                        isPublishingUpdate = false
                    }
                }
            }
        )
    }
    pendingDelete?.let { (title, message, onConfirm) ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(title) },
            text = { Text(message) },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDelete = null
                        onConfirm()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = if (onClick != null) modifier.clickable { onClick() } else modifier,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AdminPlaybackQueueCard(
    playbackQueueState: PlaybackVerificationQueueState,
    isBusy: Boolean,
    onVerifyPending: () -> Unit,
    onVerifyFailed: () -> Unit,
    onVerifyAll: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRetryFailed: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_playback_queue_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = EmeraldOnline)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Media3 Real Playback Verification Queue",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (playbackQueueState.isRunning) {
                            if (playbackQueueState.isPaused) "Paused • ${playbackQueueState.processedCount}/${playbackQueueState.totalInQueue}"
                            else "Verifying: ${playbackQueueState.currentChannelName.ifBlank { "Stream" }} (${playbackQueueState.progressPercent}%)"
                        } else {
                            "Safe sequential testing (10s timeout, First-Frame verification, decoder safe)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (playbackQueueState.isRunning) EmeraldOnline else ElectricBlueBright
                    )
                }
            }

            if (playbackQueueState.isRunning) {
                LinearProgressIndicator(
                    progress = { (playbackQueueState.progressPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = EmeraldOnline,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatCard("In Queue", "${playbackQueueState.totalInQueue}", ElectricBlueBright, Modifier.weight(1f))
                StatCard("Tested", "${playbackQueueState.processedCount}", SoftPurple, Modifier.weight(1f))
                StatCard("Passed", "${playbackQueueState.passedCount}", EmeraldOnline, Modifier.weight(1f))
                StatCard("Failed", "${playbackQueueState.failedCount}", if (playbackQueueState.failedCount > 0) LivePulseRed else EmeraldOnline, Modifier.weight(1f))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    enabled = !isBusy && !playbackQueueState.isRunning,
                    onClick = onVerifyPending,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    modifier = Modifier.weight(1f).testTag("admin_verify_pending_button")
                ) {
                    Text("Verify Pending", maxLines = 1)
                }
                Button(
                    enabled = !isBusy && !playbackQueueState.isRunning,
                    onClick = onVerifyFailed,
                    colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed),
                    modifier = Modifier.weight(1f).testTag("admin_verify_failed_button")
                ) {
                    Text("Verify Failed", maxLines = 1)
                }
                Button(
                    enabled = !isBusy && !playbackQueueState.isRunning,
                    onClick = onVerifyAll,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline),
                    modifier = Modifier.weight(1f).testTag("admin_verify_all_button")
                ) {
                    Text("Verify All", maxLines = 1)
                }
            }

            if (playbackQueueState.isRunning) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (playbackQueueState.isPaused) {
                        Button(
                            onClick = onResume,
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline),
                            modifier = Modifier.weight(1f).testTag("admin_queue_resume_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Resume")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onPause,
                            modifier = Modifier.weight(1f).testTag("admin_queue_pause_button")
                        ) {
                            Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pause")
                        }
                    }
                    OutlinedButton(
                        onClick = onCancel,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = LivePulseRed),
                        modifier = Modifier.weight(1f).testTag("admin_queue_cancel_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Stop")
                    }
                }
            } else if (playbackQueueState.failedCount > 0) {
                OutlinedButton(
                    onClick = onRetryFailed,
                    modifier = Modifier.fillMaxWidth().testTag("admin_queue_retry_failed_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Retry Failed Queue Streams (${playbackQueueState.failedCount})")
                }
            }
        }
    }
}

@Composable
fun AdminChannelHealthCard(
    channel: Channel,
    healthResult: RealPlaybackVerificationResult?,
    isBusy: Boolean,
    onVerifySingle: () -> Unit,
    onProbeHttp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = when {
        healthResult?.verifiedWorking == true || channel.streamVerified -> EmeraldOnline
        channel.isAuthRequired || channel.isHttp403 -> AmberWarning
        channel.isTempUnavailable || channel.isInvalidUrl || channel.isHttp404 -> LivePulseRed
        else -> SoftPurple
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_health_card_${channel.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ChannelLogoAvatar(logoUrl = channel.logoUrl, channelName = channel.name, size = 44.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(channel.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${channel.countryCode} • ${channel.language} • ${channel.effectivePlaybackMethod().displayLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricBlueBright
                    )
                }
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = accent.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = channel.advancedStatusLabel(),
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }

            // Detailed 10-point Health Telemetry
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val firstFrameText = when {
                        healthResult?.firstFrameRendered == true -> "Rendered (Yes)"
                        channel.streamVerified -> "Rendered (Yes)"
                        else -> "Not Rendered (Pending/No)"
                    }
                    val verifyMethodText = when {
                        healthResult != null -> healthResult.verificationMethod.displayLabel
                        channel.isYouTubeEmbed -> "YouTube IFrame API"
                        channel.streamVerified -> "Media3 ExoPlayer First-Frame"
                        else -> "HTTP Head Probe (Unverified)"
                    }
                    val httpCodeText = when {
                        healthResult?.httpResponseCode != null -> "HTTP ${healthResult.httpResponseCode}"
                        channel.isHttp404 -> "HTTP 404"
                        channel.isHttp403 -> "HTTP 403"
                        channel.isInvalidUrl -> "Invalid URL"
                        channel.streamVerified -> "HTTP 200"
                        else -> "Awaiting Test"
                    }
                    val errorText = when {
                        healthResult != null && healthResult.errorCode != DetailedPlaybackErrorCode.NONE -> healthResult.errorCode.labelEn
                        channel.healthError.isNotBlank() -> channel.healthError
                        channel.streamVerified -> "None"
                        else -> "Pending Real Playback Test"
                    }

                    Text("• Method: $verifyMethodText", style = MaterialTheme.typography.bodySmall)
                    Text("• First Frame: $firstFrameText", style = MaterialTheme.typography.bodySmall, color = if (firstFrameText.contains("Yes")) EmeraldOnline else AmberWarning)
                    Text("• HTTP Response: $httpCodeText • Error: $errorText", style = MaterialTheme.typography.bodySmall, color = if (errorText == "None") EmeraldOnline else LivePulseRed)
                    Text("• Last Checked: ${if (channel.lastCheckedMs > 0L) formatQaTestDate(channel.lastCheckedMs) else "Not checked"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (channel.lastSuccessfulPlaybackMs != null && channel.lastSuccessfulPlaybackMs > 0L) {
                        Text("• Last Playback: ${formatQaTestDate(channel.lastSuccessfulPlaybackMs)}", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
                    }
                }
            }

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    enabled = !isBusy,
                    onClick = onVerifySingle,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline),
                    modifier = Modifier.weight(1f).testTag("admin_verify_single_${channel.id}")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Test Real Playback", maxLines = 1)
                }
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = onProbeHttp,
                    modifier = Modifier.weight(1f).testTag("admin_probe_http_${channel.id}")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("HTTP Probe", maxLines = 1)
                }
            }
        }
    }
}

