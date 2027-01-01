package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AutoSyncTelemetry
import com.example.data.model.Category
import com.example.data.model.Channel
import com.example.data.model.Country
import com.example.data.model.FavoriteChannel
import com.example.data.model.UiState
import com.example.data.model.WatchHistoryEntry
import com.example.data.network.GlobalChannelSyncService
import com.example.data.network.XtreamCodesService
import com.example.data.local.LocalCatalogStats
import com.example.data.local.LocalChannelCatalogRepository
import com.example.data.preferences.AppPreferences
import com.example.data.seed.BundledCatalogAssetLoader
import com.example.data.seed.CatalogSeeder
import com.example.data.seed.WorldCountriesCatalog
import com.example.playback.DeviceMemoryProfile
import com.example.playback.DeviceMemoryTier
import com.example.playback.MemoryBudgetConfig
import com.example.playback.PlaybackRuntimeState
import com.example.playback.VideoQualityPreference
import com.example.settings.AppUserSettings
import com.example.ui.strings.AppLanguage
import com.example.update.AppUpdateNotifier
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Local/guest-mode ViewModel that performs ZERO Firestore reads or writes.
 * Displays bundled verified starter channels immediately, persists Favorites
 * & Watch History locally via DataStore, and enriches the directory with
 * public read-only HTTPS broadcasts bounded by device RAM tier.
 */
class GuestViewModel(
    private val preferences: AppPreferences,
    private val syncService: GlobalChannelSyncService = GlobalChannelSyncService(),
    private val memoryBudget: MemoryBudgetConfig = DeviceMemoryProfile.budgetFor(DeviceMemoryTier.CONSTRAINED_4GB),
    private val bundledCatalogLoader: (suspend () -> List<Channel>)? = null,
    private val xtreamService: XtreamCodesService = XtreamCodesService(),
    private val localCatalogRepository: LocalChannelCatalogRepository? = null,
    private val localSeedRunner: (suspend () -> Unit)? = null,
    private val fullCatalogLoader: (suspend () -> List<Channel>)? = null
) : ViewModel() {

    private val initialDaoCachedStats: LocalCatalogStats? = localCatalogRepository?.cachedStatsSnapshot()

    private val _directCatalogStats = MutableStateFlow<LocalCatalogStats?>(initialDaoCachedStats)

    private val _isCatalogSeeding = MutableStateFlow(false)
    val isCatalogSeeding: StateFlow<Boolean> = _isCatalogSeeding.asStateFlow()

    private val _cachedCatalogCounts = MutableStateFlow(
        if (initialDaoCachedStats?.isSeeded == true) {
            initialDaoCachedStats.totalChannels to initialDaoCachedStats.availablePlayableChannels
        } else {
            0L to 0L
        }
    )
    val cachedCatalogCounts: StateFlow<Pair<Long, Long>> = _cachedCatalogCounts.asStateFlow()

    val localCatalogStats: StateFlow<LocalCatalogStats> =
        kotlinx.coroutines.flow.combine(
            localCatalogRepository?.statsFlow ?: MutableStateFlow(LocalCatalogStats()),
            _directCatalogStats
        ) { flowStats, directStats ->
            when {
                flowStats.isSeeded && directStats?.isSeeded == true ->
                    if (flowStats.totalChannels >= directStats.totalChannels) flowStats else directStats
                flowStats.isSeeded -> flowStats
                directStats?.isSeeded == true -> directStats
                else -> flowStats
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, initialDaoCachedStats ?: LocalCatalogStats())

    private val _rawChannelsState = MutableStateFlow<UiState<List<Channel>>>(
        UiState.Success(sortChannels(CatalogSeeder.starterAllDirectoryChannels))
    )

    private val _isImportingPlaylist = MutableStateFlow(false)
    val isImportingPlaylist: StateFlow<Boolean> = _isImportingPlaylist.asStateFlow()

    val customLiveChannels: StateFlow<List<Channel>> = preferences.customLiveChannelsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val savedXtreamConnection: StateFlow<Pair<String, String>> = preferences.savedXtreamConnectionFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "" to "")

    val channelsState: StateFlow<UiState<List<Channel>>> = kotlinx.coroutines.flow.combine(
        _rawChannelsState,
        preferences.customLiveChannelsFlow
    ) { baseState, customList ->
        if (customList.isEmpty() || baseState !is UiState.Success) {
            baseState
        } else {
            val customIds = customList.map { it.id }.toSet()
            UiState.Success(sortChannels(customList + baseState.data.filterNot { it.id in customIds }))
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        UiState.Success(sortChannels(CatalogSeeder.starterAllDirectoryChannels))
    )

    val explorerController: ChannelExplorerController = ChannelExplorerController(
        scope = viewModelScope,
        remoteSearch = null,
        remoteGlobalMetrics = null,
        remoteCountryStats = null,
        localBaselineProvider = {
            (channelsState.value as? UiState.Success)?.data ?: CatalogSeeder.starterAllDirectoryChannels
        },
        customChannelsProvider = { customLiveChannels.value },
        localPagedSearch = localCatalogRepository?.let { repo ->
            { filter, offset, pageSize, excludeIds ->
                repo.searchPaged(filter = filter, offset = offset, pageSize = pageSize, excludeIds = excludeIds)
            }
        },
        localTotalProvider = {
            maxOf(
                localCatalogStats.value.totalChannels,
                _cachedCatalogCounts.value.first,
                ((channelsState.value as? UiState.Success)?.data?.size ?: 0).toLong()
            )
        },
        localCountryStatsProvider = localCatalogRepository?.let { repo ->
            { cc -> repo.getCountryChannelStats(cc) }
        }
    )

    val countries: StateFlow<List<Country>> = MutableStateFlow(WorldCountriesCatalog.allCountries)
    val categories: StateFlow<List<Category>> = MutableStateFlow(CatalogSeeder.defaultCategories)

    private val _favorites = MutableStateFlow<List<FavoriteChannel>>(emptyList())
    val favorites: StateFlow<List<FavoriteChannel>> = _favorites.asStateFlow()

    private val _watchHistory = MutableStateFlow<List<WatchHistoryEntry>>(emptyList())
    val watchHistory: StateFlow<List<WatchHistoryEntry>> = _watchHistory.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isSyncingCatalog = MutableStateFlow(false)
    val isSyncingCatalog: StateFlow<Boolean> = _isSyncingCatalog.asStateFlow()

    val darkMode: StateFlow<Boolean> = preferences.darkModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val language: StateFlow<AppLanguage> = preferences.languageFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppLanguage.EN)

    val backgroundPlayEnabled: StateFlow<Boolean> = preferences.backgroundPlayFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val preferredQuality: StateFlow<VideoQualityPreference> = preferences.preferredQualityFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), VideoQualityPreference.AUTO)

    val userSettings: StateFlow<AppUserSettings> = preferences.userSettingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppUserSettings())

    val lastTopLevelRoute: StateFlow<String> = preferences.lastTopLevelRouteFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "home")

    val autoSyncTelemetry: StateFlow<AutoSyncTelemetry> = preferences.autoSyncTelemetryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AutoSyncTelemetry())

    init {
        viewModelScope.launch {
            _favorites.value = preferences.guestFavoritesFlow.first()
            _watchHistory.value = preferences.guestWatchHistoryFlow.first()
        }
        viewModelScope.launch {
            loadBundledGlobalAssetIfPresent()
            refreshPublicDirectory(isColdStart = true)
        }
    }

    private suspend fun loadBundledGlobalAssetIfPresent() {
        val localRepo = localCatalogRepository
        val seedRunner = localSeedRunner
        if (localRepo != null) {
            withContext(Dispatchers.IO) {
                val cachedPair = runCatching { preferences.cachedCatalogCountsFlow.first() }.getOrDefault(0L to 0L)
                if (cachedPair.first > 0L && _cachedCatalogCounts.value.first == 0L) {
                    _cachedCatalogCounts.value = cachedPair
                }
                val initialStats = runCatching { localRepo.readCurrentStatsDirectly() }.getOrNull()
                if (initialStats != null && initialStats.isSeeded) {
                    _directCatalogStats.value = initialStats
                    _cachedCatalogCounts.value = initialStats.totalChannels to initialStats.availablePlayableChannels
                }
                val quickSlice = runCatching { localRepo.getPrioritySlice(STARTUP_SLICE_LIMIT) }.getOrDefault(emptyList())
                if (quickSlice.isNotEmpty()) {
                    val current = (_rawChannelsState.value as? UiState.Success)?.data
                        ?: CatalogSeeder.starterAllDirectoryChannels
                    val merged = sortChannels(BundledCatalogAssetLoader.mergePreferringExisting(current, quickSlice))
                    _rawChannelsState.value = UiState.Success(merged)
                    explorerController.notifyBaselineUpdated()
                }
                val needsInitialSeed = initialStats == null ||
                    initialStats.totalChannels < FULL_CATALOG_SEED_THRESHOLD ||
                    initialStats.metadataOnlyChannels > 0L ||
                    initialStats.brokenUnavailableChannels > 0L ||
                    initialStats.authRequiredChannels > 0L ||
                    initialStats.invalidUrlChannels > 0L ||
                    (initialStats.totalChannels - initialStats.availablePlayableChannels) > 0L ||
                    initialStats.totalChannels > 15_000L
                if (fullCatalogLoader != null && (needsInitialSeed || quickSlice.size < 1_000)) {
                    val fullPreload = runCatching { fullCatalogLoader.invoke() }.getOrDefault(emptyList())
                    if (fullPreload.isNotEmpty()) {
                        val preStats = BundledCatalogAssetLoader.computeStatsFromList(fullPreload)
                        val startupSlice = BundledCatalogAssetLoader.buildPriorityStartupSlice(fullPreload, STARTUP_SLICE_LIMIT)
                        _directCatalogStats.value = preStats
                        _cachedCatalogCounts.value = preStats.totalChannels to preStats.availablePlayableChannels
                        val current = (_rawChannelsState.value as? UiState.Success)?.data
                            ?: CatalogSeeder.starterAllDirectoryChannels
                        _rawChannelsState.value = UiState.Success(
                            sortChannels(BundledCatalogAssetLoader.mergePreferringExisting(current, startupSlice))
                        )
                        explorerController.notifyBaselineUpdated()
                        runCatching {
                            preferences.saveCachedCatalogCounts(preStats.totalChannels, preStats.availablePlayableChannels)
                        }
                    }
                }
                var didSeedThisSession = false
                if (seedRunner != null && needsInitialSeed) {
                    _isCatalogSeeding.value = true
                    didSeedThisSession = true
                    try {
                        runCatching { seedRunner() }
                            .onFailure { Log.w("GuestViewModel", "Room seed warning", it) }
                    } finally {
                        _isCatalogSeeding.value = false
                    }
                    val sliceAfterSeed = runCatching { localRepo.getPrioritySlice(STARTUP_SLICE_LIMIT) }.getOrDefault(emptyList())
                    if (sliceAfterSeed.isNotEmpty()) {
                        val current = (_rawChannelsState.value as? UiState.Success)?.data
                            ?: CatalogSeeder.starterAllDirectoryChannels
                        val merged = sortChannels(BundledCatalogAssetLoader.mergePreferringExisting(current, sliceAfterSeed))
                        _rawChannelsState.value = UiState.Success(merged)
                    }
                }
                val finalStats = if (didSeedThisSession) {
                    runCatching { localRepo.readCurrentStatsDirectly() }.getOrNull()
                } else {
                    initialStats
                }
                if (finalStats != null && finalStats.isSeeded) {
                    _directCatalogStats.value = finalStats
                    _cachedCatalogCounts.value = finalStats.totalChannels to finalStats.availablePlayableChannels
                    if (finalStats.totalChannels != cachedPair.first || finalStats.availablePlayableChannels != cachedPair.second) {
                        runCatching {
                            preferences.saveCachedCatalogCounts(finalStats.totalChannels, finalStats.availablePlayableChannels)
                        }
                    }
                }
                explorerController.notifyBaselineUpdated()
                explorerController.refreshGlobalMetrics()
            }
            return
        }
        val loader = bundledCatalogLoader ?: return
        val cachedPair = runCatching { preferences.cachedCatalogCountsFlow.first() }.getOrDefault(0L to 0L)
        if (cachedPair.first > 0L) {
            _cachedCatalogCounts.value = cachedPair
        }
        _isCatalogSeeding.value = true
        val assetChannels = try {
            runCatching { loader() }.getOrDefault(emptyList())
        } finally {
            _isCatalogSeeding.value = false
        }
        if (assetChannels.isEmpty()) return
        val current = (_rawChannelsState.value as? UiState.Success)?.data
            ?: CatalogSeeder.starterAllDirectoryChannels
        val merged = withContext(Dispatchers.Default) {
            sortChannels(BundledCatalogAssetLoader.mergePreferringExisting(current, assetChannels))
        }
        _rawChannelsState.value = UiState.Success(merged)
        val playable = merged.count { it.isLivePlayable }.toLong()
        runCatching { preferences.saveCachedCatalogCounts(merged.size.toLong(), playable) }
        explorerController.notifyBaselineUpdated()
    }

    fun refreshPublicDirectory(isColdStart: Boolean = false) {
        viewModelScope.launch {
            // Let first frame & navigation settle smoothly before background network/JSON work
            if (isColdStart) {
                delay(2_800L)
            }
            val baseChannels = CatalogSeeder.starterAllDirectoryChannels
            // Skip aggressive HTTP probe burst during cold start so UI stays snappy & smooth;
            // bundled catalog already carries audited health status, and manual refresh still re-probes.
            val shouldRunHealthProbe = !isColdStart
            val starterHealth = if (shouldRunHealthProbe) {
                runCatching {
                    syncService.checkStreamsHealth(CatalogSeeder.starterVerifiedChannels)
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val sortedBaseAndHealth = withContext(Dispatchers.Default) {
                val healthById = starterHealth.associateBy { it.channelId }
                val updatedBase = baseChannels.map { ch ->
                    val res = healthById[ch.id]
                    if (res != null) {
                        val targetStatus = when {
                            res.isHealthy -> com.example.data.model.ChannelStatus.ACTIVE.value
                            res.statusCategory == "auth_required" -> com.example.data.model.ChannelStatus.AUTH_REQUIRED.value
                            res.statusCategory == "invalid_url" -> com.example.data.model.ChannelStatus.INVALID_URL.value
                            else -> com.example.data.model.ChannelStatus.BROKEN.value
                        }
                        ch.copy(
                            status = targetStatus,
                            healthStatus = res.statusCategory,
                            healthError = res.errorMessage,
                            streamVerified = res.isHealthy
                        )
                    } else ch
                }
                val currentRemote = ((_rawChannelsState.value as? UiState.Success)?.data ?: emptyList())
                    .filter { ch -> updatedBase.none { it.id == ch.id } }
                updatedBase to sortChannels(mergeUniqueChannels(updatedBase, currentRemote))
            }
            val updatedBase = sortedBaseAndHealth.first
            if (starterHealth.isNotEmpty()) {
                _rawChannelsState.value = UiState.Success(sortedBaseAndHealth.second)
            }

            // On ultra-low RAM phones during cold start, keep bundled 826 channels immediately without downloading huge JSON arrays
            if (isColdStart && memoryBudget.tier == DeviceMemoryTier.ULTRA_LOW_RAM) {
                return@launch
            }

            // Once the full 30K+ Room catalog is already seeded, skip heavy cold-start remote
            // fetches so counts never jump or re-load on every app open (manual sync stays available).
            if (isColdStart && localCatalogStats.value.totalChannels >= FULL_CATALOG_SEED_THRESHOLD) {
                return@launch
            }
            // Incremental cooldown: only skip cold-start remote fetch if we ALREADY hold remote channels in memory
            // (previously, saving lastAutoSyncTimeMs from Firestore prevented Guest mode from ever fetching more than ~728 live channels).
            val currentLoadedSize = (_rawChannelsState.value as? UiState.Success)?.data?.size ?: 0
            if (isColdStart && currentLoadedSize > baseChannels.size) {
                val lastSyncMs = preferences.lastAutoSyncTimeMsFlow.first()
                val ageMs = System.currentTimeMillis() - lastSyncMs
                if (lastSyncMs > 0L && ageMs in 0L until AUTO_SYNC_COOLDOWN_MS) {
                    return@launch
                }
            }

            if (_isSyncingCatalog.value) return@launch
            _isSyncingCatalog.value = true
            if (!isColdStart) {
                _statusMessage.value = "Syncing live channels from iptv-org..."
            }
            val result = try {
                syncService.fetchFromPublicDirectory(
                    countryCodeFilter = null,
                    includePendingDirectory = false,
                    maxPerCountry = 60,
                    maxTotalChannels = if (isColdStart) memoryBudget.guestMaxRemoteChannels else maxOf(memoryBudget.guestMaxRemoteChannels, 5000),
                    priorityCountries = GlobalChannelSyncService.PRIORITY_COUNTRIES,
                    maxPerPriorityCountry = maxOf(memoryBudget.guestMaxPerPriorityCountry, 160)
                )
            } finally {
                _isSyncingCatalog.value = false
            }
            if (result.isSuccess) {
                val remote = result.getOrDefault(emptyList()).filter { it.isLivePlayable }
                if (remote.isNotEmpty()) {
                    val localRepo = localCatalogRepository
                    if (localRepo != null) {
                        val report = localRepo.upsertChannelsLosslessly(
                            incoming = remote,
                            skipDuplicates = true,
                            preserveExistingRecords = true
                        )
                        val totalInDb = localRepo.countAll().toInt()
                        val slice = localRepo.getPrioritySlice(STARTUP_SLICE_LIMIT)
                        val refreshedStats = runCatching { localRepo.readCurrentStatsDirectly() }.getOrNull()
                        if (refreshedStats != null && refreshedStats.isSeeded) {
                            _directCatalogStats.value = refreshedStats
                            _cachedCatalogCounts.value = refreshedStats.totalChannels to refreshedStats.availablePlayableChannels
                            runCatching {
                                preferences.saveCachedCatalogCounts(
                                    refreshedStats.totalChannels,
                                    refreshedStats.availablePlayableChannels
                                )
                            }
                        }
                        val merged = withContext(Dispatchers.Default) {
                            sortChannels(mergeUniqueChannels(updatedBase, slice))
                        }
                        _rawChannelsState.value = UiState.Success(merged)
                        explorerController.notifyBaselineUpdated()
                        explorerController.refreshGlobalMetrics()
                        if (!isColdStart) {
                            _statusMessage.value = "Synced $totalInDb total channels (+${report.imported} new from iptv-org)"
                        }
                        preferences.saveAutoSyncTelemetry(
                            AutoSyncTelemetry(
                                source = "Room SQLite + iptv-org Public API",
                                lastSyncTimeMs = System.currentTimeMillis(),
                                newlyAdded = report.imported,
                                updated = starterHealth.size,
                                skippedDuplicates = report.skippedDuplicates + report.skippedExisting,
                                failedImports = 0,
                                currentDatabaseCount = totalInDb,
                                progressPercent = 100,
                                status = "Completed",
                                lastError = ""
                            )
                        )
                    } else {
                        val currentSnapshot = (_rawChannelsState.value as? UiState.Success)?.data ?: updatedBase
                        val existingPlusHealth = mergeUniqueChannels(updatedBase, currentSnapshot)
                        val prevCount = existingPlusHealth.size
                        val merged = withContext(Dispatchers.Default) {
                            sortChannels(mergeUniqueChannels(existingPlusHealth, remote))
                        }
                        val newlyAdded = (merged.size - prevCount).coerceAtLeast(0)
                        val skippedDup = (remote.size - newlyAdded).coerceAtLeast(0)
                        _rawChannelsState.value = UiState.Success(merged)
                        explorerController.notifyBaselineUpdated()
                        if (!isColdStart) {
                            _statusMessage.value = "Loaded ${merged.size} channels (+$newlyAdded new from iptv-org)"
                        }
                        preferences.saveAutoSyncTelemetry(
                            AutoSyncTelemetry(
                                source = "Bundled + iptv-org Public API",
                                lastSyncTimeMs = System.currentTimeMillis(),
                                newlyAdded = newlyAdded,
                                updated = starterHealth.size,
                                skippedDuplicates = skippedDup,
                                failedImports = 0,
                                currentDatabaseCount = merged.size,
                                progressPercent = 100,
                                status = "Completed",
                                lastError = ""
                            )
                        )
                    }
                }
            } else {
                val errMsg = result.exceptionOrNull()?.message.orEmpty()
                Log.w("GuestViewModel", "Public directory fetch skipped: $errMsg")
                if (!isColdStart) {
                    _statusMessage.value = "Could not sync live directory: ${errMsg.ifBlank { "check internet connection" }}"
                }
                preferences.saveAutoSyncTelemetry(
                    AutoSyncTelemetry(
                        source = "Bundled + iptv-org Public API",
                        lastSyncTimeMs = preferences.lastAutoSyncTimeMsFlow.first().takeIf { it > 0L },
                        newlyAdded = 0,
                        updated = starterHealth.size,
                        skippedDuplicates = 0,
                        failedImports = 1,
                        currentDatabaseCount = updatedBase.size,
                        progressPercent = 0,
                        status = "Skipped / Offline",
                        lastError = errMsg.take(280)
                    )
                )
            }
        }
    }

    fun toggleFavorite(channel: Channel) {
        val current = _favorites.value
        val existing = current.any { it.channelId == channel.id }
        if (existing) {
            val updated = current.filterNot { it.channelId == channel.id }
            _favorites.value = updated
            viewModelScope.launch { preferences.saveGuestFavorites(updated) }
            _statusMessage.value = "Removed from Favorites"
        } else if (!channel.isLivePlayable) {
            _statusMessage.value = "Only channels with verified live streams can be favorited"
        } else {
            val entry = FavoriteChannel(
                id = channel.id,
                channelId = channel.id,
                channelName = channel.name,
                logoUrl = channel.logoUrl,
                countryCode = channel.countryCode,
                countryName = channel.countryName,
                category = channel.category,
                language = channel.language,
                streamUrl = channel.streamUrl.ifBlank { channel.bestYouTubeWatchUrl() },
                streamFormat = channel.streamFormat,
                playbackMethod = channel.playbackMethod,
                youtubeChannelId = channel.youtubeChannelId,
                youtubeVideoId = channel.youtubeVideoId,
                createdAt = Timestamp.now()
            )
            val updated = listOf(entry) + current
            _favorites.value = updated
            viewModelScope.launch { preferences.saveGuestFavorites(updated) }
            _statusMessage.value = "Saved on this device • Sign in with Google to cloud sync"
        }
    }

    fun recordWatch(channel: Channel) {
        if (!channel.isLivePlayable) return
        val current = _watchHistory.value
        val prev = current.firstOrNull { it.channelId == channel.id }
        val entry = WatchHistoryEntry(
            id = channel.id,
            channelId = channel.id,
            channelName = channel.name,
            logoUrl = channel.logoUrl,
            countryCode = channel.countryCode,
            countryName = channel.countryName,
            category = channel.category,
            language = channel.language,
            streamUrl = channel.streamUrl.ifBlank { channel.bestYouTubeWatchUrl() },
            streamFormat = channel.streamFormat,
            playbackMethod = channel.playbackMethod,
            youtubeChannelId = channel.youtubeChannelId,
            youtubeVideoId = channel.youtubeVideoId,
            watchCount = (prev?.watchCount ?: 0L) + 1L,
            createdAt = prev?.createdAt ?: Timestamp.now(),
            updatedAt = Timestamp.now()
        )
        val updated = listOf(entry) + current.filterNot { it.channelId == channel.id }
        _watchHistory.value = updated
        viewModelScope.launch { preferences.saveGuestWatchHistory(updated) }
    }

    fun clearWatchHistory() {
        _watchHistory.value = emptyList()
        viewModelScope.launch { preferences.saveGuestWatchHistory(emptyList()) }
        _statusMessage.value = "Watch history cleared"
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch { preferences.setDarkMode(enabled) }
    }

    fun setLanguage(newLanguage: AppLanguage) {
        viewModelScope.launch { preferences.setLanguage(newLanguage) }
    }

    fun setBackgroundPlay(enabled: Boolean) {
        PlaybackRuntimeState.backgroundPlayEnabled = enabled
        PlaybackRuntimeState.notifyPipParamsChanged()
        viewModelScope.launch { preferences.setBackgroundPlay(enabled) }
    }

    fun setPreferredQuality(quality: VideoQualityPreference) {
        viewModelScope.launch { preferences.setPreferredQuality(quality) }
    }

    fun updateUserSettings(updated: AppUserSettings) {
        AppUpdateNotifier.updateNotificationPrefs(updated)
        viewModelScope.launch { preferences.saveUserSettings(updated) }
    }

    fun resetAppearanceSettings() {
        viewModelScope.launch {
            preferences.resetAppearanceOnly()
            _statusMessage.value = "Appearance theme reset to defaults"
        }
    }

    fun resetAllSafePreferences() {
        PlaybackRuntimeState.backgroundPlayEnabled = true
        PlaybackRuntimeState.notifyPipParamsChanged()
        AppUpdateNotifier.updateNotificationPrefs(AppUserSettings())
        viewModelScope.launch {
            preferences.resetAllSafePreferences()
            _statusMessage.value = "Settings reset to defaults (favorites, history & channels preserved)"
        }
    }

    fun setLastTopLevelRoute(route: String) {
        viewModelScope.launch { preferences.setLastTopLevelRoute(route) }
    }

    fun importM3uPlaylist(urlOrRawText: String) {
        if (_isImportingPlaylist.value) return
        viewModelScope.launch {
            _isImportingPlaylist.value = true
            try {
                val res = syncService.parseM3uSource(urlOrRawText)
                if (res.isSuccess) {
                    val parsed = res.getOrDefault(emptyList())
                    val existing = preferences.customLiveChannelsFlow.first().filterNot { it.source == "m3u" }
                    val merged = (parsed + existing).distinctBy { it.id }
                    preferences.saveCustomLiveChannels(merged)
                    explorerController.refreshGlobal()
                    _statusMessage.value = "Loaded ${parsed.size} live channels from M3U playlist."
                } else {
                    _statusMessage.value = res.exceptionOrNull()?.message ?: "Unable to parse M3U playlist."
                }
            } finally {
                _isImportingPlaylist.value = false
            }
        }
    }

    fun connectXtreamCodes(serverUrl: String, username: String, password: String) {
        if (_isImportingPlaylist.value) return
        viewModelScope.launch {
            _isImportingPlaylist.value = true
            try {
                val res = xtreamService.fetchLiveStreams(serverUrl, username, password)
                if (res.isSuccess) {
                    val imported = res.getOrThrow()
                    val existing = preferences.customLiveChannelsFlow.first().filterNot { it.source == "xtream" }
                    val merged = (imported.channels + existing).distinctBy { it.id }
                    preferences.saveCustomLiveChannels(merged)
                    preferences.saveXtreamConnectionInfo(imported.serverInfo.serverUrl, imported.serverInfo.username)
                    explorerController.refreshGlobal()
                    _statusMessage.value = "Xtream connected: ${imported.channels.size} live channels loaded."
                } else {
                    _statusMessage.value = res.exceptionOrNull()?.message ?: "Xtream Codes login failed."
                }
            } finally {
                _isImportingPlaylist.value = false
            }
        }
    }

    fun clearCustomPlaylists() {
        viewModelScope.launch {
            preferences.clearCustomLiveChannels()
            explorerController.refreshGlobal()
            _statusMessage.value = "Cleared imported M3U & Xtream playlists."
        }
    }

    suspend fun getCountryFilterChoices(countryCode: String): Pair<List<String>, List<String>> =
        localCatalogRepository?.getCountryFilterChoices(countryCode) ?: (emptyList<String>() to emptyList())

    suspend fun getCategoryFilterChoices(categoryName: String): Pair<List<String>, List<String>> =
        localCatalogRepository?.getCategoryFilterChoices(categoryName) ?: (emptyList<String>() to emptyList())

    suspend fun resolveChannelById(channelId: String): Channel? {
        val clean = channelId.trim()
        if (clean.isEmpty()) return null
        return (channelsState.value as? UiState.Success)?.data?.firstOrNull { it.id == clean }
            ?: explorerController.findLoadedChannel(clean)
            ?: localCatalogRepository?.findById(clean)
    }

    fun showMessage(message: String) {
        _statusMessage.value = message
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun sortChannels(list: List<Channel>): List<Channel> =
        list.sortedWith(
            compareByDescending<Channel> { it.isLivePlayable }
                .thenByDescending { it.healthStatus != "broken" }
                .thenByDescending { it.healthStatus == "healthy" }
                .thenByDescending { it.viewCount }
                .thenBy { it.name.lowercase() }
        )

    companion object {
        const val AUTO_SYNC_COOLDOWN_MS = 12L * 60L * 60L * 1000L
        const val STARTUP_SLICE_LIMIT = 2500
        const val FULL_CATALOG_SEED_THRESHOLD = 8_500L

        fun mergeUniqueChannels(base: List<Channel>, remote: List<Channel>): List<Channel> {
            val byId = LinkedHashMap<String, Channel>(base.size + remote.size)
            val seenUrls = HashSet<String>(base.size + remote.size)
            val seenNormNames = HashSet<String>(base.size + remote.size)
            base.forEach { ch ->
                byId[ch.id] = ch
                val normUrl = ch.streamUrl.trim().lowercase()
                if (normUrl.isNotEmpty()) seenUrls.add(normUrl)
                val normKey = CatalogSeeder.normalizedIdentityKey(ch)
                if (normKey.isNotEmpty()) seenNormNames.add(normKey)
            }
            remote.forEach { ch ->
                if (ch.id == "iptv_BTVChittagong_bd") return@forEach
                if (ch.id in byId) return@forEach
                val normUrl = ch.streamUrl.trim().lowercase()
                if (normUrl.isNotEmpty() && !seenUrls.add(normUrl)) return@forEach
                val normKey = CatalogSeeder.normalizedIdentityKey(ch)
                if (normKey.isNotEmpty() && !seenNormNames.add(normKey)) return@forEach
                byId[ch.id] = ch
            }
            return byId.values.toList()
        }
    }
}
