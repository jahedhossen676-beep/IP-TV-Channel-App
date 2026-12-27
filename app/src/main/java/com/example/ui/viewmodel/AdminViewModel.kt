package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ActivityAction
import com.example.data.model.ActivityLog
import com.example.data.model.AdminRecord
import com.example.data.model.BlockedEmailRecord
import com.example.data.model.BulkImportReport
import com.example.data.model.CatalogMetrics
import com.example.data.model.Category
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.model.Country
import com.example.data.model.DuplicateGroup
import com.example.data.model.FullMetadataSyncState
import com.example.data.model.FullMetadataSyncStatus
import com.example.data.model.PlaybackMethod
import com.example.data.model.SyncImportHistorySnapshot
import com.example.data.model.SyncImportRecordItem
import com.example.data.local.CatalogBackupSummary
import com.example.data.local.DatabaseIntegrityAudit
import com.example.data.local.LocalCatalogStats
import com.example.data.local.LocalChannelCatalogRepository
import com.example.data.model.UserProfile
import com.example.data.network.BulkCatalogParser
import com.example.data.network.GlobalChannelSyncService
import com.example.data.network.OfficialDiscoveryReport
import com.example.data.network.OfficialSourceDiscoveryService
import com.example.data.network.StreamHealthCheckResult
import com.example.data.network.SyncProgress
import com.example.data.repository.FirestoreQuotaGuard
import com.example.data.repository.FirestoreQuotaStatus
import com.example.data.repository.IptvRepository
import com.example.data.seed.BundledCatalogAssetLoader
import com.example.data.seed.CatalogSeeder
import com.example.data.seed.WorldCountriesCatalog
import com.example.playback.DetailedPlaybackErrorCode
import com.example.playback.PlaybackVerificationMethod
import com.example.playback.PlaybackVerificationQueueState
import com.example.playback.RealPlaybackVerificationResult
import com.example.playback.RealPlaybackVerifier
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class AdminStats(
    val totalChannels: Int = 0,
    val activeChannels: Int = 0,
    val pendingChannels: Int = 0,
    val brokenChannels: Int = 0,
    val authRequiredChannels: Int = 0,
    val invalidUrlChannels: Int = 0,
    val disabledChannels: Int = 0,
    val freeChannels: Int = 0,
    val paidChannels: Int = 0,
    val directoryOnlyChannels: Int = 0,
    val offlineChannels: Int = 0,
    val totalCountries: Int = 0,
    val totalCategories: Int = 0,
    val totalUsers: Int = 0,
    val totalViews: Long = 0L,
    val totalActivityEvents: Int = 0
)

class AdminViewModel(
    private val repository: IptvRepository,
    @Suppress("unused") private val adminUserId: String,
    private val syncService: GlobalChannelSyncService = GlobalChannelSyncService(),
    private val discoveryService: OfficialSourceDiscoveryService = OfficialSourceDiscoveryService(),
    customPlaybackVerifier: RealPlaybackVerifier? = null,
    private val bundledCatalogLoader: (suspend () -> List<Channel>)? = null,
    private val localCatalogRepository: LocalChannelCatalogRepository? = null
) : ViewModel() {

    val quotaStatus: StateFlow<FirestoreQuotaStatus> = FirestoreQuotaGuard.status
    val localCatalogStats: StateFlow<LocalCatalogStats> =
        (localCatalogRepository?.statsFlow ?: MutableStateFlow(LocalCatalogStats()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LocalCatalogStats())
    val localBackups: StateFlow<List<CatalogBackupSummary>> =
        (localCatalogRepository?.backupsFlow ?: MutableStateFlow(emptyList()))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
    private val _bundledChannels = MutableStateFlow<List<Channel>>(emptyList())

    var realPlaybackVerifier: RealPlaybackVerifier? = customPlaybackVerifier
        private set

    fun initVerifierWithContext(context: android.content.Context) {
        if (realPlaybackVerifier == null) {
            realPlaybackVerifier = RealPlaybackVerifier(context.applicationContext)
        }
    }

    private val _playbackVerificationQueue = MutableStateFlow(PlaybackVerificationQueueState())
    val playbackVerificationQueue: StateFlow<PlaybackVerificationQueueState> = _playbackVerificationQueue.asStateFlow()

    private val _channelPlaybackHealthMap = MutableStateFlow<Map<String, RealPlaybackVerificationResult>>(emptyMap())
    val channelPlaybackHealthMap: StateFlow<Map<String, RealPlaybackVerificationResult>> = _channelPlaybackHealthMap.asStateFlow()

    private var playbackQueueJob: Job? = null
    private var verificationQueueList: List<Channel> = emptyList()
    private var verificationQueueIndex: Int = 0
    @Volatile
    private var verificationPaused: Boolean = false

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _syncProgress = MutableStateFlow<SyncProgress?>(null)
    val syncProgress: StateFlow<SyncProgress?> = _syncProgress.asStateFlow()

    private val _lastHealthResults = MutableStateFlow<List<StreamHealthCheckResult>>(emptyList())
    val lastHealthResults: StateFlow<List<StreamHealthCheckResult>> = _lastHealthResults.asStateFlow()

    private val _serverMetrics = MutableStateFlow(CatalogMetrics())
    val serverMetrics: StateFlow<CatalogMetrics> = _serverMetrics.asStateFlow()

    private val _lastImportReport = MutableStateFlow<BulkImportReport?>(null)
    val lastImportReport: StateFlow<BulkImportReport?> = _lastImportReport.asStateFlow()

    private val _fullMetadataSyncState = MutableStateFlow(FullMetadataSyncState())
    val fullMetadataSyncState: StateFlow<FullMetadataSyncState> = _fullMetadataSyncState.asStateFlow()

    private val _syncImportHistory = MutableStateFlow(SyncImportHistorySnapshot())
    val syncImportHistory: StateFlow<SyncImportHistorySnapshot> = _syncImportHistory.asStateFlow()

    private var pendingSyncQueue: List<Channel> = emptyList()
    private var pendingSyncOffset: Int = 0
    private val failedSyncQueue: MutableList<Channel> = mutableListOf()
    private val sessionNewImportedItems: MutableList<SyncImportRecordItem> = mutableListOf()
    private val sessionExistingKeptItems: MutableList<SyncImportRecordItem> = mutableListOf()
    private val sessionFailedItems: MutableList<SyncImportRecordItem> = mutableListOf()
    @Volatile
    private var pauseRequested: Boolean = false
    private var fullMetadataSyncJob: Job? = null

    private val _lastDiscoveryReport = MutableStateFlow<OfficialDiscoveryReport?>(null)
    val lastDiscoveryReport: StateFlow<OfficialDiscoveryReport?> = _lastDiscoveryReport.asStateFlow()

    private val _duplicateGroups = MutableStateFlow<List<DuplicateGroup>>(emptyList())
    val duplicateGroups: StateFlow<List<DuplicateGroup>> = _duplicateGroups.asStateFlow()

    private val _cloudExtraChannels = MutableStateFlow<List<Channel>>(emptyList())
    val cloudExtraChannels: StateFlow<List<Channel>> = _cloudExtraChannels.asStateFlow()

    private val _hasMoreCloudPages = MutableStateFlow(true)
    val hasMoreCloudPages: StateFlow<Boolean> = _hasMoreCloudPages.asStateFlow()

    private val _isLoadingMoreCloud = MutableStateFlow(false)
    val isLoadingMoreCloud: StateFlow<Boolean> = _isLoadingMoreCloud.asStateFlow()

    private var lastCloudCursor: DocumentSnapshot? = null

    private val _autoHealthCheckEnabled = MutableStateFlow(false)
    val autoHealthCheckEnabled: StateFlow<Boolean> = _autoHealthCheckEnabled.asStateFlow()

    private val _monitorIntervalMinutes = MutableStateFlow(30L)
    val monitorIntervalMinutes: StateFlow<Long> = _monitorIntervalMinutes.asStateFlow()

    private val _cooldownHosts = MutableStateFlow<Map<String, Long>>(emptyMap())
    val cooldownHosts: StateFlow<Map<String, Long>> = _cooldownHosts.asStateFlow()

    private val _lastMonitorSummary = MutableStateFlow("")
    val lastMonitorSummary: StateFlow<String> = _lastMonitorSummary.asStateFlow()

    private val _lastAutoCheckTimeMs = MutableStateFlow<Long?>(null)
    val lastAutoCheckTimeMs: StateFlow<Long?> = _lastAutoCheckTimeMs.asStateFlow()

    private val _lastBdCheckTimeMs = MutableStateFlow<Long?>(null)
    val lastBdCheckTimeMs: StateFlow<Long?> = _lastBdCheckTimeMs.asStateFlow()

    private var autoHealthCheckJob: Job? = null
    private var autoHealthOffset: Int = 0

    private val cloudChannels: StateFlow<List<Channel>> = repository.observeAllChannelsAdmin()
        .catch { e -> handleStreamError("channels", e); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val channels: StateFlow<List<Channel>> = combine(
        cloudChannels,
        _bundledChannels
    ) { cloud, bundled ->
        when {
            bundled.isEmpty() -> cloud
            cloud.isEmpty() -> bundled
            else -> BundledCatalogAssetLoader.mergePreferringExisting(cloud, bundled)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        val localRepo = localCatalogRepository
        if (localRepo != null) {
            viewModelScope.launch {
                val slice = runCatching { localRepo.getPrioritySlice(1500) }.getOrDefault(emptyList())
                if (slice.isNotEmpty()) {
                    _bundledChannels.value = slice
                } else if (bundledCatalogLoader != null) {
                    runCatching { bundledCatalogLoader.invoke() }
                        .onSuccess { list -> if (list.isNotEmpty()) _bundledChannels.value = list }
                }
            }
        } else if (bundledCatalogLoader != null) {
            viewModelScope.launch {
                runCatching { bundledCatalogLoader.invoke() }
                    .onSuccess { list ->
                        if (list.isNotEmpty()) {
                            _bundledChannels.value = list
                        }
                    }
            }
        }
        refreshServerMetrics()
    }

    val countries: StateFlow<List<Country>> = repository.observeAllCountriesAdmin()
        .catch { e -> handleStreamError("countries", e); emit(emptyList()) }
        .combine(MutableStateFlow(WorldCountriesCatalog.allCountries)) { cloud, bundled ->
            if (cloud.isEmpty()) {
                bundled
            } else {
                val existingCodes = cloud.map { it.code.uppercase() }.toSet()
                (cloud + bundled.filter { it.code.uppercase() !in existingCodes })
                    .sortedBy { it.displayOrder }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), WorldCountriesCatalog.allCountries)

    val categories: StateFlow<List<Category>> = repository.observeAllCategoriesAdmin()
        .catch { e -> handleStreamError("categories", e); emit(emptyList()) }
        .combine(MutableStateFlow(CatalogSeeder.defaultCategories)) { cloud, bundled ->
            if (cloud.isEmpty()) {
                bundled
            } else {
                val existingIds = cloud.map { it.id.lowercase() }.toSet()
                (cloud + bundled.filter { it.id.lowercase() !in existingIds })
                    .sortedBy { it.displayOrder }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), CatalogSeeder.defaultCategories)

    val users: StateFlow<List<UserProfile>> = repository.observeAllUsersAdmin()
        .catch { e -> handleStreamError("users", e); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val admins: StateFlow<List<AdminRecord>> = repository.observeAdmins()
        .catch { e -> handleStreamError("admins", e); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activityLogs: StateFlow<List<ActivityLog>> = repository.observeActivityLogs(100L)
        .catch { e -> handleStreamError("activityLogs", e); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val blockedEmails: StateFlow<List<BlockedEmailRecord>> = repository.observeBlockedEmailsAdmin()
        .catch { e -> handleStreamError("blockedEmails", e); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val baseStats: StateFlow<AdminStats> = combine(
        channels,
        countries,
        categories,
        users,
        activityLogs
    ) { ch, co, ca, us, logs ->
        val activeCount = ch.count { it.status == ChannelStatus.ACTIVE.value }
        val pendingCount = ch.count { it.status == ChannelStatus.PENDING_STREAM.value }
        val brokenCount = ch.count { it.status == ChannelStatus.BROKEN.value }
        val authReqCount = ch.count { it.status == ChannelStatus.AUTH_REQUIRED.value || it.healthStatus == "auth_required" }
        val invalidCount = ch.count { it.status == ChannelStatus.INVALID_URL.value || it.healthStatus == "invalid_url" }
        val disabledCount = ch.count { it.status == ChannelStatus.DISABLED.value }
        val paidCount = ch.count { it.isPaid || it.status == ChannelStatus.AUTH_REQUIRED.value }
        val dirOnlyCount = ch.count { it.isDirectoryOnly || it.status == ChannelStatus.PENDING_STREAM.value }
        val offlineCount = ch.count { it.isOffline || it.status == ChannelStatus.BROKEN.value || it.isHttp404 }

        AdminStats(
            totalChannels = ch.size,
            activeChannels = activeCount,
            pendingChannels = pendingCount,
            brokenChannels = brokenCount,
            authRequiredChannels = authReqCount,
            invalidUrlChannels = invalidCount,
            disabledChannels = disabledCount,
            freeChannels = activeCount,
            paidChannels = paidCount,
            directoryOnlyChannels = dirOnlyCount,
            offlineChannels = offlineCount,
            totalCountries = co.size,
            totalCategories = ca.size,
            totalUsers = us.size,
            totalViews = ch.sumOf { it.viewCount },
            totalActivityEvents = logs.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AdminStats())

    val stats: StateFlow<AdminStats> = combine(baseStats, localCatalogStats) { base, local ->
        if (!local.isSeeded || local.totalChannels <= base.totalChannels.toLong()) {
            base
        } else {
            base.copy(
                totalChannels = local.totalChannels.toInt(),
                activeChannels = local.availablePlayableChannels.toInt(),
                pendingChannels = local.pendingVerificationChannels.toInt(),
                brokenChannels = local.brokenUnavailableChannels.toInt(),
                authRequiredChannels = local.authRequiredChannels.toInt(),
                disabledChannels = local.disabledChannels.toInt(),
                freeChannels = local.availablePlayableChannels.toInt(),
                paidChannels = local.authRequiredChannels.toInt(),
                directoryOnlyChannels = local.metadataOnlyChannels.toInt(),
                offlineChannels = local.totalUnavailableAndOffline.toInt()
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AdminStats())

    fun saveChannel(channel: Channel, isEdit: Boolean) {
        runAction("Channel saved successfully") {
            repository.saveChannel(channel, isEdit)
        }
    }

    fun toggleChannelStatus(channel: Channel, active: Boolean) {
        runAction(if (active) "Channel activated" else "Channel disabled") {
            repository.toggleChannelStatus(channel, active)
        }
    }

    fun deleteChannel(channelId: String) {
        runAction("Channel deleted") {
            repository.deleteChannel(channelId)
        }
    }

    fun saveCategory(category: Category, isEdit: Boolean) {
        runAction("Category saved") {
            repository.saveCategory(category, isEdit)
        }
    }

    fun deleteCategory(categoryId: String) {
        runAction("Category deleted") {
            repository.deleteCategory(categoryId)
        }
    }

    fun saveCountry(country: Country, isEdit: Boolean) {
        runAction("Country saved") {
            repository.saveCountry(country, isEdit)
        }
    }

    fun deleteCountry(countryId: String) {
        runAction("Country deleted") {
            repository.deleteCountry(countryId)
        }
    }

    fun toggleUserAdmin(user: UserProfile, makeAdmin: Boolean) {
        runAction(if (makeAdmin) "Admin access granted" else "Admin access revoked") {
            repository.setUserAdminRole(user, makeAdmin)
        }
    }

    fun toggleUserStatus(userId: String, active: Boolean, userEmail: String = "") {
        runAction(if (active) "User activated & unblocked" else "User & Gmail blocked") {
            repository.setUserStatus(userId, active, userEmail)
        }
    }

    fun blockGmail(email: String, reason: String) {
        val clean = IptvRepository.normalizeEmailLower(email)
        runAction("Blocked Gmail $clean (stays in Block List until unblocked)") {
            repository.blockGmail(clean, reason)
        }
    }

    fun unblockGmail(email: String) {
        val clean = IptvRepository.normalizeEmailLower(email)
        runAction("Unblocked Gmail $clean") {
            repository.unblockGmail(clean)
        }
    }

    fun recordLivePushActivity(versionLabel: String, details: String) {
        viewModelScope.launch {
            runCatching {
                repository.recordActivity(
                    action = ActivityAction.ADMIN_SYNC,
                    targetName = "1-Tap Live Update $versionLabel",
                    details = details.take(280),
                    actorIsAdmin = true
                )
            }
        }
    }

    fun syncGlobalCountriesAndCategories() {
        runAction(
            "Synced ${WorldCountriesCatalog.allCountries.size} verified countries & ${CatalogSeeder.defaultCategories.size} TV categories (existing records preserved)."
        ) {
            repository.seedCatalogIfEmpty(forceSyncBaseline = true)
        }
    }

    fun refreshServerMetrics(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            val remote = repository.fetchCatalogMetrics(forceRefresh = forceRefresh)
            val localRepo = localCatalogRepository
            if (localRepo != null) {
                val localStats = runCatching { localRepo.readCurrentStatsDirectly() }.getOrNull()
                if (localStats != null && localStats.totalChannels > remote.totalRecords) {
                    val localMetrics = localRepo.toCatalogMetrics(localStats)
                    _serverMetrics.value = localMetrics.copy(
                        fromServerAggregation = true
                    )
                } else {
                    _serverMetrics.value = remote
                }
            } else {
                _serverMetrics.value = remote
            }
            if (FirestoreQuotaGuard.isPaused()) {
                _feedback.value = FirestoreQuotaGuard.currentMessage()
            }
        }
    }

    fun createManualBackup(reason: String = "Manual Admin Backup") {
        val localRepo = localCatalogRepository
        if (localRepo == null) {
            _feedback.value = "Local SQLite backup unavailable."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            runCatching { localRepo.createBackupSnapshot(reason) }
                .onSuccess { snap ->
                    _feedback.value = "Saved Room backup snapshot #${snap.backupId} (${snap.channelCount} channels)."
                }
                .onFailure { e ->
                    _feedback.value = e.localizedMessage ?: "Backup failed."
                }
            _isBusy.value = false
        }
    }

    fun restoreLocalBackup(backupId: Long, overwriteExisting: Boolean = false) {
        val localRepo = localCatalogRepository ?: return
        viewModelScope.launch {
            _isBusy.value = true
            _syncProgress.value = SyncProgress("Restoring Room snapshot #$backupId...")
            runCatching { localRepo.restoreBackupSnapshot(backupId, overwriteExisting) }
                .onSuccess { report ->
                    _lastImportReport.value = report
                    _feedback.value = report.summaryMessage
                    refreshServerMetrics()
                }
                .onFailure { e ->
                    _feedback.value = e.localizedMessage ?: "Restore failed."
                }
            _syncProgress.value = null
            _isBusy.value = false
        }
    }

    fun retryCloudSyncAfterQuota() {
        FirestoreQuotaGuard.allowManualRetry()
        IptvRepository.invalidateMetricsCache()
        _feedback.value = "Re-checking Firestore availability…"
        refreshServerMetrics(forceRefresh = true)
    }

    fun clearImportReport() {
        _lastImportReport.value = null
    }

    fun clearDiscoveryReport() {
        _lastDiscoveryReport.value = null
    }

    fun clearDuplicateGroups() {
        _duplicateGroups.value = emptyList()
    }

    fun loadNextCloudPage(pageSize: Long = 100L) {
        if (_isLoadingMoreCloud.value) return
        viewModelScope.launch {
            _isLoadingMoreCloud.value = true
            val res = repository.fetchChannelsPage(pageSize = pageSize, lastCursor = lastCloudCursor)
            res.onSuccess { page ->
                lastCloudCursor = page.lastCursor
                _hasMoreCloudPages.value = page.hasMore
                val existingIds = (_cloudExtraChannels.value.map { it.id } + channels.value.map { it.id }).toSet()
                val newOnes = page.items.filter { it.id !in existingIds }
                if (newOnes.isNotEmpty()) {
                    _cloudExtraChannels.value = _cloudExtraChannels.value + newOnes
                }
                _feedback.value = if (newOnes.isNotEmpty()) {
                    "Loaded ${newOnes.size} additional channels from cloud."
                } else if (!page.hasMore) {
                    "All cloud records in this page are already visible."
                } else {
                    "Fetched next page from cloud."
                }
            }.onFailure { e ->
                _feedback.value = e.localizedMessage ?: "Failed to load next cloud page."
            }
            _isLoadingMoreCloud.value = false
        }
    }

    fun importBulkCsvOrJson(rawText: String, skipDuplicates: Boolean = true) {
        viewModelScope.launch {
            _isBusy.value = true
            _syncProgress.value = SyncProgress("Parsing CSV/JSON catalog data...")
            val parsedResult = BulkCatalogParser.parseAuto(rawText, maxRows = 10_000)
            if (parsedResult.isFailure) {
                _feedback.value = parsedResult.exceptionOrNull()?.localizedMessage ?: "Invalid CSV or JSON format."
                _syncProgress.value = null
                _isBusy.value = false
                return@launch
            }
            val parsed = parsedResult.getOrThrow()
            if (parsed.channels.isEmpty()) {
                val report = BulkImportReport(
                    totalParsed = parsed.totalRows,
                    skippedDuplicates = parsed.skippedDuplicatesInInput,
                    invalidRows = parsed.invalidRows,
                    sampleDuplicates = parsed.sampleDuplicates,
                    summaryMessage = "No valid ${parsed.detectedFormat} rows to import."
                )
                _lastImportReport.value = report
                _feedback.value = report.summaryMessage
                _syncProgress.value = null
                _isBusy.value = false
                return@launch
            }

            _syncProgress.value = SyncProgress(
                "Importing ${parsed.channels.size} ${parsed.detectedFormat} records...",
                parsed.channels.size
            )
            localCatalogRepository?.let { localRepo ->
                runCatching { localRepo.createBackupSnapshot("Before bulk ${parsed.detectedFormat} import") }
                runCatching {
                    localRepo.upsertChannelsLosslessly(
                        incoming = parsed.channels,
                        skipDuplicates = skipDuplicates,
                        preserveExistingRecords = true
                    )
                }
            }
            val importResult = repository.batchImportChannels(
                channels = parsed.channels,
                skipDuplicates = skipDuplicates
            ) { saved, total ->
                _syncProgress.value = SyncProgress("Saved $saved / $total records...", saved)
            }
            importResult.onSuccess { dbReport ->
                val merged = dbReport.copy(
                    totalParsed = parsed.totalRows,
                    skippedDuplicates = dbReport.skippedDuplicates + parsed.skippedDuplicatesInInput,
                    invalidRows = dbReport.invalidRows + parsed.invalidRows,
                    sampleDuplicates = (parsed.sampleDuplicates + dbReport.sampleDuplicates).distinct().take(10),
                    summaryMessage = "${parsed.detectedFormat} Import: ${dbReport.imported} added, ${dbReport.updated} updated, " +
                        "${dbReport.skippedDuplicates + parsed.skippedDuplicatesInInput} duplicates skipped, " +
                        "${dbReport.invalidRows + parsed.invalidRows} invalid (${dbReport.verifiedLiveCount} live, ${dbReport.unverifiedCount} unverified)."
                )
                _lastImportReport.value = merged
                _feedback.value = merged.summaryMessage
                repository.recordActivity(
                    action = ActivityAction.ADMIN_SYNC,
                    targetName = "Bulk ${parsed.detectedFormat} Import",
                    details = merged.summaryMessage.take(280),
                    actorIsAdmin = true
                )
                refreshServerMetrics()
            }.onFailure { e ->
                _feedback.value = e.localizedMessage ?: "Bulk import failed."
            }
            _syncProgress.value = null
            _isBusy.value = false
        }
    }

    fun scanDuplicates() {
        viewModelScope.launch {
            _isBusy.value = true
            _syncProgress.value = SyncProgress("Scanning catalog for duplicate records...")
            val sqlDupGroups = localCatalogRepository?.let {
                runCatching { it.findDuplicateGroups(limitGroups = 120) }.getOrDefault(emptyList())
            }.orEmpty()
            if (FirestoreQuotaGuard.isPaused() || localCatalogRepository != null) {
                val localList = (channels.value + _cloudExtraChannels.value).distinctBy { it.id }
                val memGroups = BulkCatalogParser.findDuplicateGroups(localList)
                val groups = (sqlDupGroups + memGroups).distinctBy { it.duplicateKey }
                _duplicateGroups.value = groups
                val totalScanned = maxOf(localCatalogStats.value.totalChannels.toInt(), localList.size)
                _feedback.value = if (groups.isEmpty()) {
                    "Full database scan complete ($totalScanned channels): zero duplicate identities detected."
                } else {
                    "Database scan found ${groups.size} duplicate group(s) affecting ${groups.sumOf { it.channels.size }} records."
                }
                _syncProgress.value = null
                _isBusy.value = false
                return@launch
            }
            val res = repository.findDuplicateChannels(sampleLimit = 500L)
            res.onSuccess { groups ->
                _duplicateGroups.value = groups
                _feedback.value = if (groups.isEmpty()) {
                    "No duplicate channel records detected."
                } else {
                    "Found ${groups.size} duplicate group(s) affecting ${groups.sumOf { it.channels.size }} records."
                }
            }.onFailure { e ->
                _feedback.value = e.localizedMessage ?: "Duplicate scan failed."
            }
            _syncProgress.value = null
            _isBusy.value = false
        }
    }

    fun removeDuplicateChannels(ids: List<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            localCatalogRepository?.let { localRepo ->
                runCatching { localRepo.createBackupSnapshot("Before removing ${ids.size} duplicates") }
                runCatching { localRepo.deleteByIds(ids) }
            }
            val res = repository.deleteChannelsByIds(ids)
            res.onSuccess { deleted ->
                _feedback.value = "Removed $deleted duplicate record(s)."
                _duplicateGroups.value = emptyList()
                refreshServerMetrics()
            }.onFailure { e ->
                _feedback.value = e.localizedMessage ?: "Failed to remove duplicates."
            }
            _isBusy.value = false
        }
    }

    fun syncCountryFromPublicDirectory(countryCode: String, includePending: Boolean = true) {
        viewModelScope.launch {
            _isBusy.value = true
            val normalizedCode = GlobalChannelSyncService.normalizeCountryCode(countryCode)
            _syncProgress.value = SyncProgress("Connecting to public IPTV directory for $normalizedCode...")
            val fetchResult = syncService.fetchFromPublicDirectory(
                countryCodeFilter = normalizedCode,
                includePendingDirectory = includePending,
                maxTotalChannels = 5000
            ) { progress ->
                _syncProgress.value = progress
            }

            if (fetchResult.isSuccess) {
                val discovered = fetchResult.getOrDefault(emptyList())
                if (discovered.isEmpty()) {
                    _feedback.value = "No public directory entries found for $normalizedCode."
                } else {
                    val localReport = localCatalogRepository?.let { localRepo ->
                        runCatching { localRepo.createBackupSnapshot("Before $normalizedCode sync") }
                        runCatching {
                            localRepo.upsertChannelsLosslessly(
                                incoming = discovered,
                                skipDuplicates = true,
                                preserveExistingRecords = true
                            )
                        }.getOrNull()
                    }
                    _syncProgress.value = SyncProgress("Saving ${discovered.size} channels...", discovered.size)
                    val importResult = repository.batchImportChannels(discovered, skipDuplicates = true) { saved, total ->
                        _syncProgress.value = SyncProgress("Saved $saved / $total channels to cloud...", saved)
                    }
                    importResult.onSuccess { report ->
                        _lastImportReport.value = report
                        repository.recordActivity(
                            action = ActivityAction.ADMIN_SYNC,
                            targetName = normalizedCode,
                            details = report.summaryMessage.take(280),
                            actorIsAdmin = true
                        )
                        _feedback.value = "Synced $normalizedCode: ${report.summaryMessage}"
                        refreshServerMetrics()
                    }.onFailure { e ->
                        if (localReport != null) {
                            _lastImportReport.value = localReport
                            _feedback.value = "Saved $normalizedCode to Room SQLite (${localReport.summaryMessage}); cloud deferred."
                            refreshServerMetrics()
                        } else {
                            _feedback.value = e.localizedMessage ?: "Import failed"
                        }
                    }
                }
            } else {
                _feedback.value = fetchResult.exceptionOrNull()?.localizedMessage ?: "Directory sync failed"
            }
            _syncProgress.value = null
            _isBusy.value = false
        }
    }

    fun syncGlobalAllCountries(maxPerCountry: Int = 250, maxTotalChannels: Int = 30_000) {
        viewModelScope.launch {
            _isBusy.value = true
            _syncProgress.value = SyncProgress("Scanning full global TV directory (up to $maxTotalChannels)...")
            val fetchResult = syncService.fetchFromPublicDirectory(
                countryCodeFilter = null,
                includePendingDirectory = true,
                maxPerCountry = maxPerCountry,
                maxTotalChannels = maxTotalChannels,
                priorityCountries = GlobalChannelSyncService.PRIORITY_COUNTRIES,
                maxPerPriorityCountry = maxOf(250, maxPerCountry)
            ) { progress ->
                _syncProgress.value = progress
            }

            if (fetchResult.isSuccess) {
                val discovered = fetchResult.getOrDefault(emptyList())
                val countriesCovered = discovered.map { it.countryCode }.distinct().size
                val localReport = localCatalogRepository?.let { localRepo ->
                    _syncProgress.value = SyncProgress("Backing up & saving ${discovered.size} channels to Room SQLite...", discovered.size)
                    runCatching { localRepo.createBackupSnapshot("Before global sync (${discovered.size})") }
                    runCatching {
                        localRepo.upsertChannelsLosslessly(
                            incoming = discovered,
                            skipDuplicates = true,
                            preserveExistingRecords = true
                        ) { saved, total ->
                            _syncProgress.value = SyncProgress("Room DB saved $saved / $total channels...", saved)
                        }
                    }.getOrNull()
                }

                _syncProgress.value = SyncProgress("Syncing ${discovered.size} global channels to cloud...", discovered.size)
                val importResult = repository.batchImportChannels(discovered, skipDuplicates = true) { saved, total ->
                    _syncProgress.value = SyncProgress("Cloud saved $saved / $total global channels...", saved)
                }
                importResult.onSuccess { report ->
                    _lastImportReport.value = report
                    repository.recordActivity(
                        action = ActivityAction.ADMIN_SYNC,
                        targetName = "Global Catalog",
                        details = "${report.summaryMessage} Across $countriesCovered countries".take(280),
                        actorIsAdmin = true
                    )
                    _feedback.value = "Synced across $countriesCovered countries: ${report.summaryMessage}"
                    refreshServerMetrics()
                }.onFailure { e ->
                    if (localReport != null) {
                        _lastImportReport.value = localReport
                        _feedback.value = "Room SQLite synced across $countriesCovered countries (${localReport.summaryMessage}); cloud paused/deferred."
                        refreshServerMetrics()
                    } else {
                        _feedback.value = e.localizedMessage ?: "Global import failed"
                    }
                }
            } else {
                _feedback.value = fetchResult.exceptionOrNull()?.localizedMessage ?: "Global sync failed"
            }
            _syncProgress.value = null
            _isBusy.value = false
        }
    }

    fun syncFullMetadataCatalog() {
        if (fullMetadataSyncJob?.isActive == true) {
            _feedback.value = "Full metadata sync is already running."
            return
        }
        pauseRequested = false
        fullMetadataSyncJob = viewModelScope.launch {
            _isBusy.value = true
            pendingSyncQueue = emptyList()
            pendingSyncOffset = 0
            failedSyncQueue.clear()
            sessionNewImportedItems.clear()
            sessionExistingKeptItems.clear()
            sessionFailedItems.clear()
            _fullMetadataSyncState.value = FullMetadataSyncState(
                status = FullMetadataSyncStatus.DISCOVERING,
                statusMessage = "Connecting to live iptv-org public metadata API..."
            )
            _syncProgress.value = SyncProgress("Fetching worldwide metadata from iptv-org...")

            val fetchResult = syncService.discoverFullMetadataCatalog { progress ->
                _syncProgress.value = progress
                _fullMetadataSyncState.value = _fullMetadataSyncState.value.copy(
                    status = FullMetadataSyncStatus.DISCOVERING,
                    totalDiscovered = progress.discoveredCount,
                    statusMessage = progress.stage
                )
            }

            if (fetchResult.isFailure) {
                val err = fetchResult.exceptionOrNull()?.localizedMessage ?: "Metadata discovery failed."
                _fullMetadataSyncState.value = _fullMetadataSyncState.value.copy(
                    status = FullMetadataSyncStatus.ERROR,
                    statusMessage = "Discovery failed: $err",
                    lastError = err
                )
                _feedback.value = "Metadata sync failed: $err"
                _syncProgress.value = null
                _isBusy.value = false
                return@launch
            }

            val result = fetchResult.getOrThrow()
            localCatalogRepository?.let { localRepo ->
                runCatching { localRepo.createBackupSnapshot("Before Full Metadata Sync (${result.channels.size})") }
                runCatching {
                    localRepo.upsertChannelsLosslessly(
                        incoming = result.channels,
                        skipDuplicates = true,
                        preserveExistingRecords = true
                    )
                }
            }
            pendingSyncQueue = result.channels
            pendingSyncOffset = 0
            _fullMetadataSyncState.value = FullMetadataSyncState(
                status = FullMetadataSyncStatus.SYNCING,
                totalDiscovered = result.channels.size,
                duplicateRecords = result.duplicateSkipped,
                invalidRecords = result.invalidOrClosedSkipped,
                remainingRecords = result.channels.size,
                progressPercent = 0,
                countriesCovered = result.countriesCovered,
                bangladeshDiscovered = result.bangladeshCount,
                indiaDiscovered = result.indiaCount,
                metadataOnlyCount = result.metadataOnlyCount,
                pendingStreamCount = result.pendingStreamCount,
                statusMessage = "Discovered ${result.channels.size} active records across ${result.countriesCovered} countries. Starting safe batch import..."
            )
            runPendingMetadataSyncBatches(isRetryPass = false)
        }
    }

    fun pauseFullMetadataSync() {
        val current = _fullMetadataSyncState.value.status
        if (current == FullMetadataSyncStatus.SYNCING) {
            pauseRequested = true
            _fullMetadataSyncState.value = _fullMetadataSyncState.value.copy(
                statusMessage = "Pausing safely after current batch..."
            )
        }
    }

    fun resumeFullMetadataSync() {
        if (fullMetadataSyncJob?.isActive == true) return
        if (pendingSyncOffset >= pendingSyncQueue.size) {
            _feedback.value = "No paused records remaining to resume."
            return
        }
        pauseRequested = false
        fullMetadataSyncJob = viewModelScope.launch {
            _isBusy.value = true
            _fullMetadataSyncState.value = _fullMetadataSyncState.value.copy(
                status = FullMetadataSyncStatus.SYNCING,
                hasPendingResume = false,
                statusMessage = "Resuming safe batch import from record ${pendingSyncOffset + 1}..."
            )
            runPendingMetadataSyncBatches(isRetryPass = false)
        }
    }

    fun retryFailedMetadataSync() {
        if (fullMetadataSyncJob?.isActive == true) return
        if (failedSyncQueue.isEmpty()) {
            _feedback.value = "No failed metadata records to retry."
            return
        }
        pauseRequested = false
        val toRetry = failedSyncQueue.distinctBy { it.id }
        failedSyncQueue.clear()
        pendingSyncQueue = toRetry
        pendingSyncOffset = 0
        fullMetadataSyncJob = viewModelScope.launch {
            _isBusy.value = true
            _fullMetadataSyncState.value = _fullMetadataSyncState.value.copy(
                status = FullMetadataSyncStatus.SYNCING,
                failedImports = 0,
                hasPendingRetry = false,
                remainingRecords = toRetry.size,
                statusMessage = "Retrying ${toRetry.size} failed records..."
            )
            runPendingMetadataSyncBatches(isRetryPass = true)
        }
    }

    private suspend fun runPendingMetadataSyncBatches(isRetryPass: Boolean) {
        val chunkSize = 250
        val total = pendingSyncQueue.size
        var addedSoFar = _fullMetadataSyncState.value.newChannelsAdded
        var skippedExistingSoFar = _fullMetadataSyncState.value.existingChannelsSkipped
        var skippedDupSoFar = _fullMetadataSyncState.value.duplicateRecords
        var invalidSoFar = _fullMetadataSyncState.value.invalidRecords
        val channelById = pendingSyncQueue.associateBy { it.id }

        while (pendingSyncOffset < total) {
            if (pauseRequested) {
                val remaining = (total - pendingSyncOffset).coerceAtLeast(0)
                val pct = if (total > 0) ((pendingSyncOffset * 100) / total).coerceIn(0, 100) else 0
                _fullMetadataSyncState.value = _fullMetadataSyncState.value.copy(
                    status = FullMetadataSyncStatus.PAUSED,
                    totalImported = addedSoFar,
                    newChannelsAdded = addedSoFar,
                    existingChannelsSkipped = skippedExistingSoFar,
                    duplicateRecords = skippedDupSoFar,
                    invalidRecords = invalidSoFar,
                    failedImports = failedSyncQueue.size,
                    remainingRecords = remaining,
                    progressPercent = pct,
                    hasPendingResume = remaining > 0,
                    hasPendingRetry = failedSyncQueue.isNotEmpty(),
                    statusMessage = "Paused at $pendingSyncOffset / $total ($remaining remaining)."
                )
                _syncProgress.value = null
                _isBusy.value = false
                _feedback.value = "Full metadata sync paused at $pendingSyncOffset / $total records."
                return
            }

            val end = (pendingSyncOffset + chunkSize).coerceAtMost(total)
            val page = pendingSyncQueue.subList(pendingSyncOffset, end)
            val importResult = repository.batchImportChannels(
                channels = page,
                skipDuplicates = true,
                preserveExistingRecords = true,
                shouldPause = { false }
            ) { saved, _ ->
                val done = pendingSyncOffset + saved
                val pct = if (total > 0) ((done * 100) / total).coerceIn(0, 100) else 0
                _syncProgress.value = SyncProgress("Syncing $done / $total records ($pct%)...", done)
            }

            var quotaExceeded = false
            importResult.onSuccess { report ->
                addedSoFar += report.imported
                skippedExistingSoFar += report.skippedExisting
                skippedDupSoFar += report.skippedDuplicates
                invalidSoFar += report.invalidRows
                report.importedIds.forEach { id ->
                    if (sessionNewImportedItems.size < 300) {
                        val ch = channelById[id]
                        sessionNewImportedItems.add(
                            SyncImportRecordItem(
                                id = id,
                                name = ch?.name ?: id,
                                countryCode = ch?.countryCode.orEmpty(),
                                reason = "Added as ${ch?.advancedStatusLabel() ?: "PENDING VERIFICATION"}"
                            )
                        )
                    }
                }
                report.existingKeptIds.forEach { id ->
                    if (sessionExistingKeptItems.size < 300) {
                        val ch = channelById[id]
                        sessionExistingKeptItems.add(
                            SyncImportRecordItem(
                                id = id,
                                name = ch?.name ?: id,
                                countryCode = ch?.countryCode.orEmpty(),
                                reason = "Existing record preserved safely"
                            )
                        )
                    }
                }
                if (report.failedIds.isNotEmpty()) {
                    report.failedIds.forEach { fid ->
                        channelById[fid]?.let { ch ->
                            if (failedSyncQueue.none { it.id == ch.id }) {
                                failedSyncQueue.add(ch)
                            }
                            if (sessionFailedItems.size < 300 && sessionFailedItems.none { it.id == ch.id }) {
                                sessionFailedItems.add(
                                    SyncImportRecordItem(
                                        id = ch.id,
                                        name = ch.name,
                                        countryCode = ch.countryCode,
                                        reason = "Batch commit failed (retry available)"
                                    )
                                )
                            }
                        }
                    }
                }
                pendingSyncOffset = end
            }.onFailure { e ->
                val isQuota = e.message?.contains("RESOURCE_EXHAUSTED", ignoreCase = true) == true ||
                    (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED
                val errReason = e.localizedMessage?.take(140) ?: "Batch write error"
                if (isQuota) {
                    quotaExceeded = true
                } else {
                    page.forEach { ch ->
                        if (failedSyncQueue.none { it.id == ch.id }) {
                            failedSyncQueue.add(ch)
                        }
                        if (sessionFailedItems.size < 300 && sessionFailedItems.none { it.id == ch.id }) {
                            sessionFailedItems.add(
                                SyncImportRecordItem(
                                    id = ch.id,
                                    name = ch.name,
                                    countryCode = ch.countryCode,
                                    reason = errReason
                                )
                            )
                        }
                    }
                    pendingSyncOffset = end
                }
                _fullMetadataSyncState.value = _fullMetadataSyncState.value.copy(
                    lastError = errReason
                )
            }

            if (quotaExceeded) {
                val remaining = (total - pendingSyncOffset).coerceAtLeast(0)
                val pct = if (total > 0) ((pendingSyncOffset * 100) / total).coerceIn(0, 100) else 0
                _fullMetadataSyncState.value = _fullMetadataSyncState.value.copy(
                    status = FullMetadataSyncStatus.PAUSED,
                    totalImported = addedSoFar,
                    newChannelsAdded = addedSoFar,
                    existingChannelsSkipped = skippedExistingSoFar,
                    duplicateRecords = skippedDupSoFar,
                    invalidRecords = invalidSoFar,
                    failedImports = failedSyncQueue.size,
                    remainingRecords = remaining,
                    progressPercent = pct,
                    hasPendingResume = remaining > 0,
                    hasPendingRetry = failedSyncQueue.isNotEmpty(),
                    statusMessage = "Paused safely: Firestore write quota reached (RESOURCE_EXHAUSTED) at $pendingSyncOffset / $total. Resume after quota resets."
                )
                _syncProgress.value = null
                _isBusy.value = false
                _feedback.value = "Firestore quota reached — paused safely at $pendingSyncOffset / $total. Tap Resume later."
                return
            }

            val remaining = (total - pendingSyncOffset).coerceAtLeast(0)
            val pct = if (total > 0) ((pendingSyncOffset * 100) / total).coerceIn(0, 100) else 100
            _fullMetadataSyncState.value = _fullMetadataSyncState.value.copy(
                status = FullMetadataSyncStatus.SYNCING,
                totalImported = addedSoFar,
                newChannelsAdded = addedSoFar,
                existingChannelsSkipped = skippedExistingSoFar,
                duplicateRecords = skippedDupSoFar,
                invalidRecords = invalidSoFar,
                failedImports = failedSyncQueue.size,
                remainingRecords = remaining,
                progressPercent = pct,
                statusMessage = if (isRetryPass) {
                    "Retrying: $pendingSyncOffset / $total processed (${addedSoFar} added, ${failedSyncQueue.size} failed)"
                } else {
                    "Syncing: $pendingSyncOffset / $total ($addedSoFar new, $skippedExistingSoFar existing kept, ${failedSyncQueue.size} failed)"
                }
            )
            if (pendingSyncOffset < total) {
                delay(120L)
            }
        }

        val now = System.currentTimeMillis()
        val failedCount = failedSyncQueue.size
        val finalStatus = if (failedCount > 0) FullMetadataSyncStatus.PARTIAL_ERROR else FullMetadataSyncStatus.COMPLETED
        val summary = buildString {
            append(if (isRetryPass) "Retry finished: " else "Full Metadata Sync finished: ")
            append("$addedSoFar new added, $skippedExistingSoFar existing preserved, ")
            append("$skippedDupSoFar duplicates, $invalidSoFar invalid/closed")
            if (failedCount > 0) append(", $failedCount failed (ready to retry)")
            append(".")
        }

        _fullMetadataSyncState.value = _fullMetadataSyncState.value.copy(
            status = finalStatus,
            totalImported = addedSoFar,
            newChannelsAdded = addedSoFar,
            existingChannelsSkipped = skippedExistingSoFar,
            duplicateRecords = skippedDupSoFar,
            invalidRecords = invalidSoFar,
            failedImports = failedCount,
            remainingRecords = 0,
            progressPercent = 100,
            lastSyncTimeMs = now,
            hasPendingResume = false,
            hasPendingRetry = failedCount > 0,
            statusMessage = summary
        )
        _syncImportHistory.value = SyncImportHistorySnapshot(
            runId = "sync_$now",
            timestampMs = now,
            sourceLabel = if (isRetryPass) "Full Metadata Retry" else "iptv-org Full Metadata Sync",
            newImportedCount = addedSoFar,
            existingKeptCount = skippedExistingSoFar,
            failedImportsCount = failedCount,
            newImportedItems = sessionNewImportedItems.toList(),
            existingKeptItems = sessionExistingKeptItems.toList(),
            failedImportItems = sessionFailedItems.toList(),
            summaryMessage = summary
        )
        _lastImportReport.value = BulkImportReport(
            totalParsed = _fullMetadataSyncState.value.totalDiscovered,
            imported = addedSoFar,
            skippedDuplicates = skippedDupSoFar,
            skippedExisting = skippedExistingSoFar,
            invalidRows = invalidSoFar,
            failedImports = failedCount,
            importedIds = sessionNewImportedItems.map { it.id }.take(200),
            existingKeptIds = sessionExistingKeptItems.map { it.id }.take(200),
            failedIds = failedSyncQueue.map { it.id }.take(200),
            summaryMessage = summary
        )
        repository.recordActivity(
            action = ActivityAction.ADMIN_SYNC,
            targetName = if (isRetryPass) "Full Metadata Retry" else "Full Metadata Sync",
            details = summary.take(280),
            actorIsAdmin = true
        )
        _feedback.value = summary
        refreshServerMetrics()
        _syncProgress.value = null
        _isBusy.value = false
    }

    fun exportBackupSummaryJson(): String {
        val loaded = (channels.value + _cloudExtraChannels.value).distinctBy { it.id }
        val root = JSONObject()
        root.put("exportedAtMs", System.currentTimeMillis())
        root.put("totalLoadedRecords", loaded.size)
        root.put("serverTotalRecords", _serverMetrics.value.totalRecords)
        val arr = JSONArray()
        loaded.take(5000).forEach { ch ->
            val obj = JSONObject()
            obj.put("id", ch.id)
            obj.put("name", ch.name)
            obj.put("countryCode", ch.countryCode)
            obj.put("countryName", ch.countryName)
            obj.put("countryFlag", ch.countryFlag)
            obj.put("category", ch.category)
            obj.put("language", ch.language)
            obj.put("networkType", ch.networkType)
            obj.put("description", ch.description)
            obj.put("status", ch.status)
            obj.put("healthStatus", ch.healthStatus)
            obj.put("streamFormat", ch.streamFormat)
            obj.put("playbackMethod", ch.playbackMethod)
            obj.put("streamUrl", ch.streamUrl)
            obj.put("logoUrl", ch.logoUrl)
            obj.put("officialWebsite", ch.officialWebsite)
            obj.put("youtubeChannelId", ch.youtubeChannelId)
            obj.put("youtubeVideoId", ch.youtubeVideoId)
            obj.put("accessType", ch.accessType)
            obj.put("playbackType", ch.playbackType)
            obj.put("streamVerified", ch.streamVerified)
            obj.put("source", ch.source)
            arr.put(obj)
        }
        root.put("truncated", loaded.size > 5000)
        root.put("channels", arr)
        return root.toString(2)
    }

    fun restoreBackupJson(rawJson: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _syncProgress.value = SyncProgress("Parsing backup JSON and checking duplicates & conflicts...")
            val parsedResult = BulkCatalogParser.parseAuto(rawJson, maxRows = 35_000)
            if (parsedResult.isFailure) {
                _feedback.value = parsedResult.exceptionOrNull()?.localizedMessage ?: "Invalid backup JSON format."
                _syncProgress.value = null
                _isBusy.value = false
                return@launch
            }
            val parsed = parsedResult.getOrThrow()
            if (parsed.channels.isEmpty()) {
                val report = BulkImportReport(
                    totalParsed = parsed.totalRows,
                    skippedDuplicates = parsed.skippedDuplicatesInInput,
                    invalidRows = parsed.invalidRows,
                    sampleDuplicates = parsed.sampleDuplicates,
                    summaryMessage = "Backup Restore: no valid channel rows found (${parsed.invalidRows} invalid)."
                )
                _lastImportReport.value = report
                _feedback.value = report.summaryMessage
                _syncProgress.value = null
                _isBusy.value = false
                return@launch
            }

            _syncProgress.value = SyncProgress(
                "Conflict-safe restore (${parsed.channels.size} backup entries; existing preserved)...",
                parsed.channels.size
            )
            val restoreResult = repository.batchImportChannels(
                channels = parsed.channels,
                skipDuplicates = true,
                overwriteExistingStreams = false,
                preserveExistingRecords = true
            ) { saved, total ->
                _syncProgress.value = SyncProgress("Restoring $saved / $total missing records...", saved)
            }
            restoreResult.onSuccess { dbReport ->
                val merged = dbReport.copy(
                    totalParsed = parsed.totalRows,
                    skippedDuplicates = dbReport.skippedDuplicates + parsed.skippedDuplicatesInInput,
                    invalidRows = dbReport.invalidRows + parsed.invalidRows,
                    sampleDuplicates = (parsed.sampleDuplicates + dbReport.sampleDuplicates).distinct().take(10),
                    summaryMessage = "Backup Restore Complete: ${dbReport.imported} restored, " +
                        "${dbReport.skippedExisting} existing kept (conflicts preserved), " +
                        "${dbReport.skippedDuplicates + parsed.skippedDuplicatesInInput} duplicates skipped, " +
                        "${dbReport.invalidRows + parsed.invalidRows} invalid."
                )
                _lastImportReport.value = merged
                _feedback.value = merged.summaryMessage
                repository.recordActivity(
                    action = ActivityAction.ADMIN_SYNC,
                    targetName = "Backup Restore",
                    details = merged.summaryMessage.take(280),
                    actorIsAdmin = true
                )
                refreshServerMetrics()
            }.onFailure { e ->
                _feedback.value = e.localizedMessage ?: "Backup restore failed."
            }
            _syncProgress.value = null
            _isBusy.value = false
        }
    }

    fun importM3uPlaylist(urlOrContent: String) {
        viewModelScope.launch {
            _isBusy.value = true
            _syncProgress.value = SyncProgress("Parsing M3U playlist...")
            val parsed = syncService.parseM3uSource(urlOrContent)
            if (parsed.isSuccess) {
                val list = parsed.getOrDefault(emptyList())
                _syncProgress.value = SyncProgress("Importing ${list.size} streams...", list.size)
                val saveRes = repository.batchImportChannels(list, skipDuplicates = true) { saved, total ->
                    _syncProgress.value = SyncProgress("Imported $saved / $total streams...", saved)
                }
                saveRes.onSuccess { report ->
                    _lastImportReport.value = report
                    repository.recordActivity(
                        action = ActivityAction.ADMIN_SYNC,
                        targetName = "M3U Playlist",
                        details = report.summaryMessage.take(280),
                        actorIsAdmin = true
                    )
                    _feedback.value = "M3U Import: ${report.summaryMessage}"
                    refreshServerMetrics()
                }.onFailure { e ->
                    _feedback.value = e.localizedMessage ?: "Playlist import failed"
                }
            } else {
                _feedback.value = parsed.exceptionOrNull()?.localizedMessage ?: "Invalid M3U playlist"
            }
            _syncProgress.value = null
            _isBusy.value = false
        }
    }

    fun setMonitorIntervalMinutes(minutes: Long) {
        val clamped = minutes.coerceIn(5L, 240L)
        _monitorIntervalMinutes.value = clamped
        if (_autoHealthCheckEnabled.value) {
            toggleAutoHealthCheck(enabled = true, intervalMinutes = clamped)
        }
    }

    fun clearStreamCooldowns() {
        syncService.clearAllCooldowns()
        _cooldownHosts.value = emptyMap()
        _feedback.value = "Cleared all HTTP 429 rate-limit cooldowns."
    }

    fun runStreamHealthCheck(
        countryCode: String? = null,
        maxBatch: Int = 150,
        skipPermanentErrors: Boolean = false
    ) {
        viewModelScope.launch {
            val candidates = channels.value.filter { ch ->
                val hasTarget = ch.streamUrl.startsWith("http://") ||
                    ch.streamUrl.startsWith("https://") ||
                    (ch.isYouTubeEmbed && (ch.hasYouTubeLiveVideo || ch.hasOfficialYouTubeChannel))
                val matchesCountry = countryCode == null || ch.countryCode.equals(countryCode, ignoreCase = true)
                val skipPerm = skipPermanentErrors && ch.isPermanentError && ch.isHttp404
                hasTarget && matchesCountry && !skipPerm && ch.status != ChannelStatus.DISABLED.value
            }.take(maxBatch)

            if (candidates.isEmpty()) {
                _feedback.value = "No active stream URLs or YouTube Live feeds available to check."
                return@launch
            }

            _isBusy.value = true
            _syncProgress.value = SyncProgress("Probing ${candidates.size} live streams...")
            val results = syncService.checkStreamsHealth(candidates, skipCooldownHosts = true)
            _lastHealthResults.value = results
            _cooldownHosts.value = syncService.activeCooldownHosts()
            localCatalogRepository?.let { localRepo ->
                runCatching { localRepo.applyHealthCheckResults(results, autoFlagBroken = true) }
            }
            val applyResult = repository.applyHealthCheckResults(results, autoFlagBroken = true)
            val healthyCount = results.count { it.isHealthy }
            val http404Count = results.count { !it.isHealthy && it.statusCategory == "http_404" }
            val http403Count = results.count { !it.isHealthy && it.statusCategory == "http_403" }
            val authReqCount = results.count { !it.isHealthy && it.statusCategory == "auth_required" }
            val invalidCount = results.count { !it.isHealthy && it.statusCategory == "invalid_url" }
            val permCount = results.count { !it.isHealthy && it.isPermanent }
            val cooldownHits = results.count { it.httpCode == 429 }
            val brokenCount = results.size - healthyCount - http404Count - http403Count - authReqCount - invalidCount
            val summary = buildString {
                append("Health check: $healthyCount Working, $http404Count HTTP 404 ($permCount perm), ")
                append("$http403Count HTTP 403, $authReqCount Auth Req, $brokenCount Temp Unavail, $invalidCount Invalid")
                if (cooldownHits > 0) append(", $cooldownHits HTTP 429 cooldown")
                append(".")
            }
            _lastMonitorSummary.value = summary
            _feedback.value = if (applyResult.isSuccess) {
                if (countryCode.equals("BD", ignoreCase = true)) {
                    _lastBdCheckTimeMs.value = System.currentTimeMillis()
                }
                refreshServerMetrics()
                summary
            } else {
                applyResult.exceptionOrNull()?.localizedMessage ?: "Failed to record health results"
            }
            _syncProgress.value = null
            _isBusy.value = false
        }
    }

    fun recheckBangladeshChannels() {
        runStreamHealthCheck(countryCode = "BD", maxBatch = 200, skipPermanentErrors = false)
    }

    fun discoverOfficialBdSources() {
        viewModelScope.launch {
            val combined = (channels.value + _cloudExtraChannels.value).distinctBy { it.id }
            val bdChannels = combined.filter {
                it.countryCode.equals("BD", ignoreCase = true) && it.status != ChannelStatus.DISABLED.value
            }
            if (bdChannels.isEmpty()) {
                _feedback.value = "No Bangladesh channels loaded to scan."
                return@launch
            }
            _isBusy.value = true
            _syncProgress.value = SyncProgress("Scanning official BD broadcaster sites, YouTube Live & playlists...")
            val report = discoveryService.discoverOfficialStreams(bdChannels, "BD") { prog ->
                _syncProgress.value = prog
            }
            _lastDiscoveryReport.value = report
            _cooldownHosts.value = syncService.activeCooldownHosts()
            _syncProgress.value = SyncProgress("Saving ${report.totalScanned} verified BD discovery results...")
            val saveRes = repository.applyOfficialDiscoveryOutcomes(report.outcomes, report.toSummaryString())
            _lastBdCheckTimeMs.value = System.currentTimeMillis()
            refreshServerMetrics()
            _feedback.value = if (saveRes.isSuccess) {
                report.toSummaryString()
            } else {
                "${report.toSummaryString()} (Cloud save warning: ${saveRes.exceptionOrNull()?.localizedMessage ?: "offline"})"
            }
            _syncProgress.value = null
            _isBusy.value = false
        }
    }

    fun toggleAutoHealthCheck(
        enabled: Boolean,
        intervalMinutes: Long = _monitorIntervalMinutes.value,
        batchSize: Int = 60
    ) {
        val cleanInterval = intervalMinutes.coerceIn(5L, 240L)
        _monitorIntervalMinutes.value = cleanInterval
        _autoHealthCheckEnabled.value = enabled
        autoHealthCheckJob?.cancel()
        autoHealthCheckJob = null
        if (!enabled) {
            _feedback.value = "Automated periodic health check paused."
            return
        }
        _feedback.value = "Automated monitor active (every $cleanInterval min; skips HTTP 429 cooldowns & permanent 404s)."
        autoHealthCheckJob = viewModelScope.launch {
            while (isActive) {
                // Prioritize Bangladesh channels and transient failures; skip permanent 404s in routine background polls
                val eligible = channels.value.filter { ch ->
                    val hasTarget = ch.streamUrl.startsWith("http://") ||
                        ch.streamUrl.startsWith("https://") ||
                        (ch.isYouTubeEmbed && (ch.hasYouTubeLiveVideo || ch.hasOfficialYouTubeChannel))
                    val skipPerm = ch.isPermanentError && ch.isHttp404
                    hasTarget && !skipPerm && ch.status != ChannelStatus.DISABLED.value
                }.sortedBy { ch ->
                    when {
                        ch.countryCode.equals("BD", ignoreCase = true) -> 0
                        ch.status == ChannelStatus.BROKEN.value -> 1
                        ch.status == ChannelStatus.AUTH_REQUIRED.value -> 2
                        ch.status == ChannelStatus.INVALID_URL.value -> 3
                        else -> 4
                    }
                }
                if (eligible.isNotEmpty()) {
                    val start = autoHealthOffset % eligible.size
                    val batch = (0 until minOf(batchSize, eligible.size)).map { idx ->
                        eligible[(start + idx) % eligible.size]
                    }
                    autoHealthOffset = (start + batch.size) % eligible.size
                    val results = syncService.checkStreamsHealth(batch, skipCooldownHosts = true)
                    _cooldownHosts.value = syncService.activeCooldownHosts()
                    if (results.isNotEmpty()) {
                        _lastHealthResults.value = results
                        repository.applyHealthCheckResults(results, autoFlagBroken = true)
                        val now = System.currentTimeMillis()
                        _lastAutoCheckTimeMs.value = now
                        val ok = results.count { it.isHealthy }
                        val cooldowns = results.count { it.httpCode == 429 }
                        _lastMonitorSummary.value = "Auto-monitor: $ok/${results.size} working" +
                            if (cooldowns > 0) " • $cooldowns in 429 cooldown" else ""
                        if (batch.any { it.countryCode.equals("BD", ignoreCase = true) }) {
                            _lastBdCheckTimeMs.value = now
                        }
                        refreshServerMetrics()
                    }
                }
                delay(_monitorIntervalMinutes.value * 60_000L)
            }
        }
    }

    suspend fun probeCandidateUrl(
        channelId: String,
        channelName: String,
        url: String,
        format: String,
        youtubeChannelId: String = "",
        youtubeVideoId: String = ""
    ): StreamHealthCheckResult {
        val isYt = format.equals("YOUTUBE", ignoreCase = true) ||
            GlobalChannelSyncService.isYouTubeUrl(url) ||
            youtubeVideoId.isNotBlank() ||
            youtubeChannelId.isNotBlank()
        val effectiveUrl = url.trim().ifBlank {
            when {
                youtubeVideoId.isNotBlank() -> "https://www.youtube.com/watch?v=${youtubeVideoId.trim()}"
                youtubeChannelId.isNotBlank() -> "https://www.youtube.com/channel/${youtubeChannelId.trim()}/live"
                else -> ""
            }
        }
        val candidate = Channel(
            id = channelId.ifBlank { "probe_tmp" },
            name = channelName.ifBlank { "Channel" },
            streamUrl = effectiveUrl,
            streamFormat = if (isYt) "YOUTUBE" else format.ifBlank { "HLS" },
            playbackMethod = if (isYt) PlaybackMethod.YOUTUBE_EMBED.value else PlaybackMethod.DIRECT_HLS.value,
            youtubeChannelId = youtubeChannelId.trim(),
            youtubeVideoId = youtubeVideoId.trim()
        )
        return syncService.checkSingleStream(candidate, respectCooldown = false).also {
            _cooldownHosts.value = syncService.activeCooldownHosts()
        }
    }

    fun recheckSingleChannel(channel: Channel) {
        viewModelScope.launch {
            _isBusy.value = true
            val r = syncService.checkSingleStream(channel, respectCooldown = false)
            _cooldownHosts.value = syncService.activeCooldownHosts()
            val proto = if (r.isHttps) "HTTPS" else "HTTP"
            val corsTag = if (r.hasCorsHeader) "CORS" else "No CORS"
            val fmtTag = r.detectedFormat.ifBlank { channel.streamFormat }
            if (channel.streamUrl.isBlank() && !(channel.isYouTubeEmbed && (channel.hasYouTubeLiveVideo || channel.hasOfficialYouTubeChannel))) {
                _feedback.value = "${channel.name}: Unverified (no stream URL or YouTube Live ID configured)."
                _isBusy.value = false
                return@launch
            }
            repository.applyHealthCheckResults(listOf(r), autoFlagBroken = true)
            _feedback.value = when {
                r.isHealthy ->
                    "${channel.name} → WORKING ($fmtTag • $proto • $corsTag • ${r.responseTimeMs}ms)."
                r.statusCategory == "http_404" ->
                    "${channel.name} → HTTP 404 (${r.errorMessage})."
                r.statusCategory == "http_403" ->
                    "${channel.name} → HTTP 403 (${r.errorMessage})."
                r.statusCategory == "auth_required" ->
                    "${channel.name} → AUTHORIZATION REQUIRED (${r.errorMessage})."
                r.statusCategory == "invalid_url" ->
                    "${channel.name} → INVALID URL (${r.errorMessage})."
                else ->
                    "${channel.name} → TEMPORARILY UNAVAILABLE (${r.errorMessage})."
            }
            refreshServerMetrics()
            _isBusy.value = false
        }
    }

    fun verifySelectedChannel(channel: Channel) {
        viewModelScope.launch {
            _isBusy.value = true
            val verifier = realPlaybackVerifier ?: return@launch run {
                _isBusy.value = false
                _feedback.value = "Playback verifier not initialized yet."
            }
            val result = verifier.verifySingleChannel(channel)
            _channelPlaybackHealthMap.value = _channelPlaybackHealthMap.value + (channel.id to result)
            applyVerificationResult(channel, result)
            _isBusy.value = false
            _feedback.value = "Tested ${channel.name}: ${result.streamStatus}"
        }
    }

    private suspend fun applyVerificationResult(channel: Channel, result: RealPlaybackVerificationResult) {
        if (result.verifiedWorking) {
            repository.applyRealPlaybackVerificationResult(
                channel = channel,
                newStatus = ChannelStatus.ACTIVE.value,
                newHealthStatus = "healthy",
                newHealthError = "",
                verifiedWorking = true,
                checkedAtMs = result.verifiedAtMs,
                lastSuccessfulPlaybackMs = result.lastSuccessfulPlaybackMs ?: result.verifiedAtMs,
                isPermanentError = false,
                logDetails = "Admin real playback verified (First-Frame Rendered) for '${channel.name}'"
            )
        } else {
            val isTransient = result.errorCode == DetailedPlaybackErrorCode.NETWORK_TIMEOUT ||
                result.errorCode == DetailedPlaybackErrorCode.HTTP_429_RATE_LIMITED
            if (!channel.streamVerified || !isTransient) {
                val newStatus = when (result.errorCode) {
                    DetailedPlaybackErrorCode.HTTP_404_NOT_FOUND,
                    DetailedPlaybackErrorCode.INVALID_STREAM_URL,
                    DetailedPlaybackErrorCode.UNSUPPORTED_FORMAT,
                    DetailedPlaybackErrorCode.DECODER_ERROR -> ChannelStatus.BROKEN.value
                    DetailedPlaybackErrorCode.HTTP_403_FORBIDDEN,
                    DetailedPlaybackErrorCode.AUTHORIZATION_REQUIRED,
                    DetailedPlaybackErrorCode.YOUTUBE_EMBED_RESTRICTED -> ChannelStatus.AUTH_REQUIRED.value
                    DetailedPlaybackErrorCode.STREAM_OFFLINE -> ChannelStatus.BROKEN.value
                    else -> channel.status
                }
                val newHealthStatus = when (result.errorCode) {
                    DetailedPlaybackErrorCode.HTTP_404_NOT_FOUND -> "http_404"
                    DetailedPlaybackErrorCode.HTTP_403_FORBIDDEN -> "http_403"
                    DetailedPlaybackErrorCode.AUTHORIZATION_REQUIRED -> "auth_required"
                    DetailedPlaybackErrorCode.YOUTUBE_EMBED_RESTRICTED -> "embed_disabled"
                    DetailedPlaybackErrorCode.GEO_RESTRICTED -> "region_restricted"
                    DetailedPlaybackErrorCode.STREAM_OFFLINE -> "vod_offline"
                    DetailedPlaybackErrorCode.UNSUPPORTED_FORMAT -> "unsupported_format"
                    DetailedPlaybackErrorCode.DECODER_ERROR -> "decoder_error"
                    DetailedPlaybackErrorCode.INVALID_STREAM_URL -> "invalid_url"
                    else -> channel.healthStatus
                }
                val permanent = result.errorCode in setOf(
                    DetailedPlaybackErrorCode.HTTP_404_NOT_FOUND,
                    DetailedPlaybackErrorCode.HTTP_403_FORBIDDEN,
                    DetailedPlaybackErrorCode.AUTHORIZATION_REQUIRED,
                    DetailedPlaybackErrorCode.YOUTUBE_EMBED_RESTRICTED,
                    DetailedPlaybackErrorCode.UNSUPPORTED_FORMAT,
                    DetailedPlaybackErrorCode.DECODER_ERROR,
                    DetailedPlaybackErrorCode.INVALID_STREAM_URL,
                    DetailedPlaybackErrorCode.STREAM_OFFLINE
                )
                repository.applyRealPlaybackVerificationResult(
                    channel = channel,
                    newStatus = newStatus,
                    newHealthStatus = newHealthStatus,
                    newHealthError = result.rawError.ifBlank { result.errorCode.labelEn },
                    verifiedWorking = false,
                    checkedAtMs = result.verifiedAtMs,
                    lastSuccessfulPlaybackMs = null,
                    isPermanentError = permanent,
                    logDetails = "Real playback check failed for '${channel.name}': ${result.errorCode.labelEn}"
                )
            }
        }
        refreshServerMetrics()
    }

    fun startPlaybackVerificationQueue(channelsToTest: List<Channel>) {
        if (channelsToTest.isEmpty()) {
            _feedback.value = "No channels match verification criteria."
            return
        }
        playbackQueueJob?.cancel()
        verificationQueueList = channelsToTest
        verificationQueueIndex = 0
        verificationPaused = false

        _playbackVerificationQueue.value = PlaybackVerificationQueueState(
            isRunning = true,
            isPaused = false,
            totalInQueue = channelsToTest.size,
            processedCount = 0,
            passedCount = 0,
            failedCount = 0,
            currentChannelName = channelsToTest.first().name,
            currentChannelId = channelsToTest.first().id,
            progressPercent = 0,
            failedChannelIds = emptyList()
        )

        playbackQueueJob = viewModelScope.launch {
            val verifier = realPlaybackVerifier ?: return@launch run {
                _feedback.value = "Playback verifier not initialized yet."
                _playbackVerificationQueue.value = _playbackVerificationQueue.value.copy(isRunning = false)
            }

            var passed = 0
            var failed = 0
            val failedIds = mutableListOf<String>()

            while (verificationQueueIndex < verificationQueueList.size && isActive) {
                if (verificationPaused) {
                    _playbackVerificationQueue.value = _playbackVerificationQueue.value.copy(isPaused = true)
                    delay(500)
                    continue
                }

                val currentCh = verificationQueueList[verificationQueueIndex]
                _playbackVerificationQueue.value = _playbackVerificationQueue.value.copy(
                    currentChannelName = currentCh.name,
                    currentChannelId = currentCh.id
                )

                val result = verifier.verifySingleChannel(currentCh)
                _channelPlaybackHealthMap.value = _channelPlaybackHealthMap.value + (currentCh.id to result)
                applyVerificationResult(currentCh, result)

                if (result.verifiedWorking) {
                    passed++
                } else {
                    failed++
                    failedIds.add(currentCh.id)
                }

                verificationQueueIndex++
                val processed = verificationQueueIndex
                val percent = ((processed.toDouble() / verificationQueueList.size) * 100).toInt()

                _playbackVerificationQueue.value = _playbackVerificationQueue.value.copy(
                    processedCount = processed,
                    passedCount = passed,
                    failedCount = failed,
                    progressPercent = percent,
                    failedChannelIds = failedIds.toList(),
                    lastVerificationTimeMs = System.currentTimeMillis()
                )

                delay(400)
            }

            _playbackVerificationQueue.value = _playbackVerificationQueue.value.copy(
                isRunning = false,
                isPaused = false,
                currentChannelName = "",
                currentChannelId = "",
                lastVerificationTimeMs = System.currentTimeMillis()
            )
            _feedback.value = "Playback verification queue completed: $passed passed, $failed failed."
        }
    }

    fun verifyPendingChannels() {
        val allCh = (channels.value + cloudExtraChannels.value).distinctBy { it.id }
        val pending = allCh.filter { it.isPendingVerification || it.isUnverified || it.status == ChannelStatus.PENDING_STREAM.value }
        startPlaybackVerificationQueue(pending)
    }

    fun verifyFailedChannels() {
        val allCh = (channels.value + cloudExtraChannels.value).distinctBy { it.id }
        val failed = allCh.filter {
            it.status == ChannelStatus.BROKEN.value ||
                it.status == ChannelStatus.AUTH_REQUIRED.value ||
                it.isInvalidUrl ||
                it.isTempUnavailable ||
                it.healthStatus == "broken"
        }
        startPlaybackVerificationQueue(failed)
    }

    fun verifyAllPlayableChannels() {
        val allCh = (channels.value + cloudExtraChannels.value).distinctBy { it.id }
        val playable = allCh.filter { it.isLivePlayable }
        startPlaybackVerificationQueue(playable)
    }

    fun pausePlaybackVerification() {
        verificationPaused = true
        _playbackVerificationQueue.value = _playbackVerificationQueue.value.copy(isPaused = true)
        _feedback.value = "Playback verification queue paused."
    }

    fun resumePlaybackVerification() {
        verificationPaused = false
        _playbackVerificationQueue.value = _playbackVerificationQueue.value.copy(isPaused = false)
        _feedback.value = "Playback verification queue resumed."
    }

    fun cancelPlaybackVerification() {
        playbackQueueJob?.cancel()
        verificationPaused = false
        _playbackVerificationQueue.value = _playbackVerificationQueue.value.copy(
            isRunning = false,
            isPaused = false,
            currentChannelName = "",
            currentChannelId = ""
        )
        _feedback.value = "Playback verification queue stopped."
    }

    fun retryFailedPlaybackTests() {
        val failedIds = _playbackVerificationQueue.value.failedChannelIds.toSet()
        if (failedIds.isEmpty()) {
            _feedback.value = "No failed channels to retry."
            return
        }
        val allCh = (channels.value + cloudExtraChannels.value).distinctBy { it.id }
        val toRetry = allCh.filter { it.id in failedIds }
        startPlaybackVerificationQueue(toRetry)
    }

    private val _databaseIntegrityAudit = MutableStateFlow<DatabaseIntegrityAudit?>(null)
    val databaseIntegrityAudit: StateFlow<DatabaseIntegrityAudit?> = _databaseIntegrityAudit.asStateFlow()

    private val _isRunningIntegrityAudit = MutableStateFlow(false)
    val isRunningIntegrityAudit: StateFlow<Boolean> = _isRunningIntegrityAudit.asStateFlow()

    fun healthProbeCacheSize(): Int = syncService.healthProbeCacheSize()

    fun clearHealthProbeCache() {
        syncService.clearHealthProbeCache()
        _feedback.value = "Stream health probe cache cleared."
    }

    fun runDatabaseIntegrityAudit(context: android.content.Context? = null) {
        val localRepo = localCatalogRepository ?: run {
            _feedback.value = "Local Room database is not initialized."
            return
        }
        if (_isRunningIntegrityAudit.value) return
        viewModelScope.launch {
            _isRunningIntegrityAudit.value = true
            try {
                val audit = localRepo.runIntegrityAudit(context)
                _databaseIntegrityAudit.value = audit
                _feedback.value = "Audit complete: ${audit.totalUniqueChannels} unique, " +
                    "${audit.duplicateIdentityGroups} dup IDs, ${audit.duplicateStreamUrls} dup URLs."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _feedback.value = "Integrity audit failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
            } finally {
                _isRunningIntegrityAudit.value = false
            }
        }
    }

    fun runSmartDueBatchVerification(limit: Int = 25, minAgeHours: Long = 6L) {
        val localRepo = localCatalogRepository ?: run {
            _feedback.value = "Local Room database is not initialized."
            return
        }
        if (_isBusy.value) return
        viewModelScope.launch {
            _isBusy.value = true
            _syncProgress.value = SyncProgress("Selecting channels due for verification...")
            try {
                val due = localRepo.getChannelsDueForHealthCheck(
                    minAgeMs = minAgeHours.coerceAtLeast(1L) * 60L * 60L * 1000L,
                    limit = limit.coerceIn(1, 50)
                )
                if (due.isEmpty()) {
                    _feedback.value = "All eligible channels were verified recently."
                    return@launch
                }
                _syncProgress.value = SyncProgress("Verifying ${due.size} streams (cached, rate-limited)...", due.size)
                val results = syncService.checkStreamsHealth(due, skipCooldownHosts = true, useCache = true)
                _lastHealthResults.value = results
                localRepo.applyHealthCheckResults(results, autoFlagBroken = true)
                val healthy = results.count { it.isHealthy }
                val expired = results.count { it.statusCategory == "http_404" }
                val temp = results.count { it.statusCategory == "temporarily_unavailable" || it.statusCategory == "timeout" }
                val invalid = results.count { it.statusCategory == "invalid_url" }
                _lastMonitorSummary.value = "Smart batch: $healthy working, $temp temp/timeout, $expired expired, $invalid invalid (${due.size} checked)"
                _feedback.value = _lastMonitorSummary.value
                _databaseIntegrityAudit.value = localRepo.runIntegrityAudit(null).copy(
                    databaseSizeBytes = _databaseIntegrityAudit.value?.databaseSizeBytes ?: 0L
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _feedback.value = "Smart verification failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
            } finally {
                _syncProgress.value = null
                _isBusy.value = false
            }
        }
    }

    override fun onCleared() {
        autoHealthCheckJob?.cancel()
        fullMetadataSyncJob?.cancel()
        playbackQueueJob?.cancel()
        super.onCleared()
    }

    fun clearActivityLogs() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.clearActivityLogs()
            _isBusy.value = false
            _feedback.value = if (res.isSuccess) {
                "Cleared ${res.getOrDefault(0)} activity logs"
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Failed to clear activity logs"
            }
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    private fun runAction(successMessage: String, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = block()
            _isBusy.value = false
            _feedback.value = if (result.isSuccess) {
                refreshServerMetrics()
                successMessage
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Operation failed"
            }
        }
    }

    private fun handleStreamError(name: String, error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        if (FirestoreQuotaGuard.isQuotaExceededError(firestoreError ?: error)) {
            val status = FirestoreQuotaGuard.tripQuotaPause(
                reason = (firestoreError ?: error).message.orEmpty(),
                operation = "listen:$name"
            )
            _feedback.value = status.userFriendlyMessage()
        }
        Log.w("AdminViewModel", "Error observing $name", firestoreError ?: error)
    }
}
