package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ActivityAction
import com.example.data.model.AutoSyncTelemetry
import com.example.data.model.BlockedAccountState
import com.example.data.model.Category
import com.example.data.model.Channel
import com.example.data.model.Country
import com.example.data.model.FavoriteChannel
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WatchHistoryEntry
import com.example.data.network.GlobalChannelSyncService
import com.example.data.network.XtreamCodesService
import com.example.data.local.LocalCatalogStats
import com.example.data.local.LocalChannelCatalogRepository
import com.example.data.preferences.AppPreferences
import com.example.data.repository.FirestoreQuotaGuard
import com.example.data.repository.IptvRepository
import com.example.data.repository.resolveEmailAddress
import com.example.data.seed.BundledCatalogAssetLoader
import com.example.data.seed.CatalogSeeder
import com.example.data.seed.WorldCountriesCatalog
import com.example.playback.PlaybackRuntimeState
import com.example.playback.VideoQualityPreference
import com.example.settings.AppThemeMode
import com.example.settings.AppUserSettings
import com.example.settings.isArgbDark
import com.example.ui.strings.AppLanguage
import com.example.update.AppUpdateNotifier
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class IptvViewModel(
    private val repository: IptvRepository,
    private val preferences: AppPreferences,
    private val currentUser: FirebaseUser,
    private val bundledCatalogLoader: (suspend () -> List<Channel>)? = null,
    private val syncService: GlobalChannelSyncService = GlobalChannelSyncService(),
    private val xtreamService: XtreamCodesService = XtreamCodesService(),
    localCatalogRepository: LocalChannelCatalogRepository? = null,
    localSeedRunner: (suspend () -> Unit)? = null,
    private val adminVerifier: suspend (FirebaseUser) -> Boolean? = {
        repository.verifyAdminStatusFromServer(it)
    },
    private val fullCatalogLoader: (suspend () -> List<Channel>)? = null
) : ViewModel() {

    private val currentUserId: String = currentUser.uid

    private val _isAdmin = MutableStateFlow(IptvRepository.isVerifiedBootstrapAdmin(currentUser))
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _isCatalogSeeding = MutableStateFlow(false)
    val isCatalogSeeding: StateFlow<Boolean> = _isCatalogSeeding.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isImportingPlaylist = MutableStateFlow(false)
    val isImportingPlaylist: StateFlow<Boolean> = _isImportingPlaylist.asStateFlow()

    val customLiveChannels: StateFlow<List<Channel>> = preferences.customLiveChannelsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val savedXtreamConnection: StateFlow<Pair<String, String>> = preferences.savedXtreamConnectionFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), "" to "")

    val darkMode: StateFlow<Boolean> = preferences.darkModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), true)

    val language: StateFlow<AppLanguage> = preferences.languageFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), AppLanguage.EN)

    val backgroundPlayEnabled: StateFlow<Boolean> = preferences.backgroundPlayFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), true)

    val preferredQuality: StateFlow<VideoQualityPreference> = preferences.preferredQualityFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), VideoQualityPreference.AUTO)

    val userSettings: StateFlow<AppUserSettings> = preferences.userSettingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), AppUserSettings())

    val lastTopLevelRoute: StateFlow<String> = preferences.lastTopLevelRouteFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), "home")

    private val localCatalogRepo: LocalChannelCatalogRepository? = localCatalogRepository

    private val initialDaoCachedStats: LocalCatalogStats? = localCatalogRepo?.cachedStatsSnapshot()

    private val _cachedCatalogCounts = MutableStateFlow(
        if (initialDaoCachedStats?.isSeeded == true) {
            initialDaoCachedStats.totalChannels to initialDaoCachedStats.availablePlayableChannels
        } else {
            0L to 0L
        }
    )
    val cachedCatalogCounts: StateFlow<Pair<Long, Long>> = _cachedCatalogCounts.asStateFlow()

    private val _directCatalogStats = MutableStateFlow<LocalCatalogStats?>(initialDaoCachedStats)

    val localCatalogStats: StateFlow<LocalCatalogStats> =
        combine(
            localCatalogRepo?.statsFlow ?: MutableStateFlow(LocalCatalogStats()),
            _directCatalogStats
        ) { flowStats, directStats ->
            when {
                flowStats.isSeeded && directStats?.isSeeded == true ->
                    if (flowStats.totalChannels >= directStats.totalChannels) flowStats else directStats
                flowStats.isSeeded -> flowStats
                directStats?.isSeeded == true -> directStats
                else -> flowStats
            }
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            initialDaoCachedStats ?: LocalCatalogStats()
        )

    private val defaultSortedChannels: List<Channel> =
        sortChannels(CatalogSeeder.starterAllDirectoryChannels)

    val explorerController: ChannelExplorerController = ChannelExplorerController(
        scope = viewModelScope,
        remoteSearch = { filter, pageSize, cursor ->
            repository.searchChannelsServerSide(filter = filter, pageSize = pageSize, lastCursor = cursor)
        },
        remoteGlobalMetrics = { repository.fetchCatalogMetrics() },
        remoteCountryStats = { cc -> repository.fetchCountryChannelStats(cc) },
        localBaselineProvider = {
            (channelsState.value as? UiState.Success)?.data ?: defaultSortedChannels
        },
        customChannelsProvider = { customLiveChannels.value },
        localPagedSearch = localCatalogRepo?.let { repo ->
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
        localCountryStatsProvider = localCatalogRepo?.let { repo ->
            { cc -> repo.getCountryChannelStats(cc) }
        }
    )

    private val channelsRefreshTrigger = MutableStateFlow(0)
    private val bundledCatalogState = MutableStateFlow<List<Channel>>(emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val channelsState: StateFlow<UiState<List<Channel>>> = combine(
        channelsRefreshTrigger.flatMapLatest {
            repository.observePublicChannels()
                .map<List<Channel>, UiState<List<Channel>>> { list ->
                    UiState.Success(CatalogSeeder.mergeWithBaselineIfStale(list))
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    Log.w(TAG, "Failed to observe channels; using bundled global baseline", root)
                    emit(UiState.Success(defaultSortedChannels))
                }
                .flowOn(Dispatchers.Default)
        },
        bundledCatalogState,
        preferences.customLiveChannelsFlow
    ) { baseState, bundledList, customList ->
        if (baseState !is UiState.Success) {
            baseState
        } else {
            val withBundled = if (bundledList.isEmpty()) {
                baseState.data
            } else {
                BundledCatalogAssetLoader.mergePreferringExisting(baseState.data, bundledList)
            }
            val withCustom = if (customList.isEmpty()) {
                withBundled
            } else {
                val customIds = customList.map { it.id }.toSet()
                customList + withBundled.filterNot { it.id in customIds }
            }
            val sorted = sortChannels(withCustom)
            UiState.Success(sorted)
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            UiState.Success(defaultSortedChannels)
        )

    private fun sortChannels(list: List<Channel>): List<Channel> =
        list.sortedWith(
            compareByDescending<Channel> { it.isLivePlayable }
                .thenByDescending { it.healthStatus != "broken" }
                .thenByDescending { it.healthStatus == "healthy" }
                .thenByDescending { it.viewCount }
                .thenBy { it.name.lowercase() }
        )

    val countries: StateFlow<List<Country>> = MutableStateFlow(WorldCountriesCatalog.allCountries)
        .asStateFlow()

    val categories: StateFlow<List<Category>> = MutableStateFlow(CatalogSeeder.defaultCategories)
        .asStateFlow()

    val favorites: StateFlow<List<FavoriteChannel>> = repository.observeFavorites(currentUserId)
        .map { list -> list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) } }
        .flowOn(Dispatchers.Default)
        .catch { error ->
            val firestoreError = unwrapFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Failed to observe favorites", firestoreError ?: error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val watchHistory: StateFlow<List<WatchHistoryEntry>> = repository.observeWatchHistory(currentUserId)
        .map { list -> list.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) } }
        .flowOn(Dispatchers.Default)
        .catch { error ->
            val firestoreError = unwrapFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Failed to observe watchHistory", firestoreError ?: error)
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
        .catch { error ->
            val firestoreError = unwrapFirestoreError(error)
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Failed to observe user profile", firestoreError ?: error)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private val currentUserEmailResolved: String =
        currentUser.providerData.firstOrNull { !it.email.isNullOrBlank() }?.email
            ?: currentUser.email.orEmpty()

    val blockedAccountState: StateFlow<BlockedAccountState> = combine(
        userProfile,
        repository.observeBlockedEmailStatus(currentUserEmailResolved)
    ) { profile, blockedEmail ->
        val email = IptvRepository.normalizeEmailLower(
            profile?.email?.takeIf { it.isNotBlank() } ?: currentUserEmailResolved
        )
        if (IptvRepository.isVerifiedBootstrapAdmin(currentUser)) {
            BlockedAccountState(isBlocked = false, email = email)
        } else if (blockedEmail != null) {
            BlockedAccountState(
                isBlocked = true,
                email = blockedEmail.emailLower.ifBlank { email },
                reason = blockedEmail.reason.ifBlank { "Blocked by Admin" },
                source = "gmail_block_list"
            )
        } else if (profile?.status == "suspended") {
            BlockedAccountState(
                isBlocked = true,
                email = email,
                reason = "Your account has been suspended by an Administrator.",
                source = "account_suspended"
            )
        } else {
            BlockedAccountState(isBlocked = false, email = email)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), BlockedAccountState())

    init {
        val localRepo = localCatalogRepo
        val seedRunner = localSeedRunner
        val loader = bundledCatalogLoader

        // 1. Instant parallel Admin role verification (NEVER blocked by profile writes or seeding)
        val adminJob = viewModelScope.launch(Dispatchers.IO) {
            if (IptvRepository.isVerifiedBootstrapAdmin(currentUser)) {
                _isAdmin.value = true
                runCatching { preferences.setCachedAdminUid(currentUser.uid) }
                return@launch
            }
            val cachedUid = runCatching { preferences.cachedAdminUidFlow.first() }.getOrDefault("")
            val cachedVerifiedAt = runCatching { preferences.cachedAdminVerifiedAtMsFlow.first() }.getOrDefault(0L)
            val matchesCachedUid = cachedUid.isNotBlank() && cachedUid == currentUser.uid
            val isCacheFresh = matchesCachedUid && IptvRepository.isAdminCacheFresh(cachedVerifiedAt)
            if (isCacheFresh) {
                _isAdmin.value = true
            }
            val verified = runCatching { adminVerifier(currentUser) }.getOrNull()
            val (resolvedAdmin, shouldClearCache) = IptvRepository.resolveAdminDecision(
                isBootstrapAdmin = false,
                matchesCachedUid = matchesCachedUid,
                serverResult = verified,
                isCacheFresh = isCacheFresh
            )
            _isAdmin.value = resolvedAdmin
            if (resolvedAdmin && verified == true) {
                runCatching { preferences.setCachedAdminUid(currentUser.uid, System.currentTimeMillis()) }
            } else if (shouldClearCache) {
                runCatching { preferences.clearCachedAdminUid() }
            }
        }

        // 2. Instant cached catalog counts + fast Room slice + one-time atomic seeding
        if (localRepo != null) {
            viewModelScope.launch(Dispatchers.IO) {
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
                    bundledCatalogState.value = quickSlice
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
                        bundledCatalogState.value = startupSlice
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
                            .onFailure { Log.w(TAG, "Local catalog seed warning", it) }
                    } finally {
                        _isCatalogSeeding.value = false
                    }
                    val sliceAfterSeed = runCatching { localRepo.getPrioritySlice(STARTUP_SLICE_LIMIT) }.getOrDefault(emptyList())
                    if (sliceAfterSeed.isNotEmpty()) {
                        bundledCatalogState.value = sliceAfterSeed
                    }
                }
                val stats = if (didSeedThisSession) {
                    runCatching { localRepo.readCurrentStatsDirectly() }.getOrNull()
                } else {
                    initialStats
                }
                if (stats != null && stats.isSeeded) {
                    _directCatalogStats.value = stats
                    _cachedCatalogCounts.value = stats.totalChannels to stats.availablePlayableChannels
                    if (stats.totalChannels != cachedPair.first || stats.availablePlayableChannels != cachedPair.second) {
                        runCatching {
                            preferences.saveCachedCatalogCounts(stats.totalChannels, stats.availablePlayableChannels)
                        }
                    }
                }
                explorerController.notifyBaselineUpdated()
                explorerController.refreshGlobalMetrics()
                if (didSeedThisSession && stats != null && stats.totalChannels > 0L) {
                    runCatching {
                        preferences.saveAutoSyncTelemetry(
                            AutoSyncTelemetry(
                                source = "Room SQLite Local Catalog + Firestore",
                                lastSyncTimeMs = System.currentTimeMillis(),
                                newlyAdded = stats.totalChannels.toInt(),
                                updated = 0,
                                skippedDuplicates = 0,
                                failedImports = 0,
                                currentDatabaseCount = stats.totalChannels.toInt(),
                                progressPercent = 100,
                                status = "Ready (${stats.totalChannels} channels)",
                                lastError = ""
                            )
                        )
                    }
                }
            }
        } else if (loader != null) {
            viewModelScope.launch(Dispatchers.IO) {
                val cachedPair = runCatching { preferences.cachedCatalogCountsFlow.first() }.getOrDefault(0L to 0L)
                if (cachedPair.first > 0L) {
                    _cachedCatalogCounts.value = cachedPair
                }
                _isCatalogSeeding.value = true
                val bundled = try {
                    runCatching { loader() }.getOrDefault(emptyList())
                } finally {
                    _isCatalogSeeding.value = false
                }
                if (bundled.isNotEmpty()) {
                    bundledCatalogState.value = bundled
                    explorerController.notifyBaselineUpdated()
                    val combinedTotal = (bundled.size + defaultSortedChannels.size).toLong()
                    val playableTotal = bundled.count { it.isLivePlayable }.toLong()
                    runCatching {
                        preferences.saveCachedCatalogCounts(combinedTotal, playableTotal)
                        preferences.saveAutoSyncTelemetry(
                            AutoSyncTelemetry(
                                source = "Firestore + Bundled Global Catalog",
                                lastSyncTimeMs = System.currentTimeMillis(),
                                newlyAdded = bundled.size,
                                updated = 0,
                                skippedDuplicates = 0,
                                failedImports = 0,
                                currentDatabaseCount = combinedTotal.toInt(),
                                progressPercent = 100,
                                status = "Synced",
                                lastError = ""
                            )
                        )
                    }
                }
            }
        }

        // 3. Parallel user profile sync & activity log (bounded timeout; never blocks Admin or Channels)
        viewModelScope.launch(Dispatchers.IO) {
            val langCode = runCatching { preferences.languageFlow.first().code }.getOrDefault(AppLanguage.EN.code)
            val isDark = runCatching { preferences.darkModeFlow.first() }.getOrDefault(true)
            kotlinx.coroutines.withTimeoutOrNull(PROFILE_SYNC_TIMEOUT_MS) {
                repository.ensureUserProfile(currentUser, langCode, isDark)
            }
            adminJob.join()
            val admin = _isAdmin.value
            kotlinx.coroutines.withTimeoutOrNull(PROFILE_SYNC_TIMEOUT_MS) {
                repository.recordActivity(
                    action = ActivityAction.LOGIN,
                    targetName = currentUserEmailResolved.ifBlank { currentUser.uid },
                    details = if (admin) "Admin session opened" else "Viewer session opened",
                    actorIsAdmin = admin
                )
            }
            if (admin) {
                val localTotal = runCatching {
                    localCatalogRepo?.readCurrentStatsDirectly()?.totalChannels ?: 0L
                }.getOrDefault(0L)
                if (localTotal < FULL_CATALOG_SEED_THRESHOLD &&
                    !FirestoreQuotaGuard.isPaused() &&
                    !FirestoreQuotaGuard.shouldSkipAutoSeedCheck()
                ) {
                    repository.seedCatalogIfEmpty()
                }
            }
            if (localRepo == null) {
                explorerController.refreshGlobalMetrics()
            }
        }
    }

    fun clearAdminCacheOnSignOut() {
        _isAdmin.value = false
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { preferences.clearCachedAdminUid() }
        }
    }

    suspend fun clearAdminCacheNow() {
        _isAdmin.value = false
        runCatching { preferences.clearCachedAdminUid() }
    }

    fun toggleFavorite(channel: Channel) {
        if (!channel.isLivePlayable && favorites.value.none { it.channelId == channel.id }) {
            _statusMessage.value = "Only channels with verified live streams can be added to Favorites"
            return
        }
        viewModelScope.launch {
            val isFav = favorites.value.any { it.channelId == channel.id }
            val result = repository.toggleFavorite(channel, isFav)
            if (result.isFailure) {
                _statusMessage.value = result.exceptionOrNull()?.localizedMessage
                    ?: "Could not update favorites"
            }
        }
    }

    fun recordWatch(channel: Channel) {
        if (!channel.isLivePlayable) return
        viewModelScope.launch {
            repository.recordWatchHistory(channel)
        }
    }

    fun clearWatchHistory() {
        viewModelScope.launch {
            val result = repository.clearWatchHistory()
            _statusMessage.value = if (result.isSuccess) {
                "Watch history cleared"
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to clear history"
            }
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setDarkMode(enabled)
            val name = userProfile.value?.displayName ?: currentUser.displayName ?: "Viewer"
            repository.updateUserProfilePreferences(name, language.value.code, enabled)
        }
    }

    fun setLanguage(newLanguage: AppLanguage) {
        viewModelScope.launch {
            preferences.setLanguage(newLanguage)
            val name = userProfile.value?.displayName ?: currentUser.displayName ?: "Viewer"
            repository.updateUserProfilePreferences(name, newLanguage.code, darkMode.value)
        }
    }

    fun setBackgroundPlay(enabled: Boolean) {
        PlaybackRuntimeState.backgroundPlayEnabled = enabled
        PlaybackRuntimeState.notifyPipParamsChanged()
        viewModelScope.launch {
            preferences.setBackgroundPlay(enabled)
        }
    }

    fun setPreferredQuality(quality: VideoQualityPreference) {
        viewModelScope.launch {
            preferences.setPreferredQuality(quality)
        }
    }

    fun updateUserSettings(updated: AppUserSettings) {
        AppUpdateNotifier.updateNotificationPrefs(updated)
        viewModelScope.launch {
            preferences.saveUserSettings(updated)
            val resolvedDark = when (updated.themeMode) {
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK, AppThemeMode.AMOLED -> true
                AppThemeMode.CUSTOM -> isArgbDark(updated.customBackgroundArgb)
                AppThemeMode.SYSTEM, AppThemeMode.DYNAMIC -> darkMode.value
            }
            if (resolvedDark != darkMode.value) {
                val name = userProfile.value?.displayName ?: currentUser.displayName ?: "Viewer"
                repository.updateUserProfilePreferences(name, language.value.code, resolvedDark)
            }
        }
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
            val name = userProfile.value?.displayName ?: currentUser.displayName ?: "Viewer"
            repository.updateUserProfilePreferences(name, AppLanguage.EN.code, true)
            _statusMessage.value = "Settings reset to defaults (account & channels preserved)"
        }
    }

    fun setLastTopLevelRoute(route: String) {
        viewModelScope.launch {
            preferences.setLastTopLevelRoute(route)
        }
    }

    fun updateDisplayName(newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            _statusMessage.value = "Name cannot be empty"
            return
        }
        viewModelScope.launch {
            val result = repository.updateUserProfilePreferences(
                trimmed,
                language.value.code,
                darkMode.value
            )
            _statusMessage.value = if (result.isSuccess) {
                "Profile updated"
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to update profile"
            }
        }
    }

    fun retryChannels() {
        if (FirestoreQuotaGuard.isPaused()) {
            _statusMessage.value = FirestoreQuotaGuard.currentBengaliMessage()
            return
        }
        channelsRefreshTrigger.value += 1
        explorerController.refreshGlobalMetrics()
    }

    fun claimBootstrapAdmin() {
        viewModelScope.launch {
            val userEmail = currentUser.resolveEmailAddress()
            val isBootstrap = IptvRepository.isVerifiedBootstrapAdmin(currentUser)
            if (isBootstrap || userEmail.equals(IptvRepository.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)) {
                _isAdmin.value = true
                runCatching {
                    preferences.setCachedAdminUid(currentUser.uid, System.currentTimeMillis())
                    repository.setUserAdminRole(
                        UserProfile(userId = currentUser.uid, email = userEmail, role = "admin"),
                        true
                    )
                }
                _statusMessage.value = "Admin access claimed successfully! You are now an administrator."
            } else {
                _statusMessage.value = "Current email ($userEmail) is not authorized as bootstrap admin (${IptvRepository.BOOTSTRAP_ADMIN_EMAIL})."
            }
        }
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
                    _statusMessage.value = "Xtream connected: ${imported.channels.size} live channels loaded (${imported.categoryCount} categories)."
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
        localCatalogRepo?.getCountryFilterChoices(countryCode) ?: (emptyList<String>() to emptyList())

    suspend fun getCategoryFilterChoices(categoryName: String): Pair<List<String>, List<String>> =
        localCatalogRepo?.getCategoryFilterChoices(categoryName) ?: (emptyList<String>() to emptyList())

    suspend fun resolveChannelById(channelId: String): Channel? {
        val clean = channelId.trim()
        if (clean.isEmpty()) return null
        val localHit = (channelsState.value as? UiState.Success)?.data?.firstOrNull { it.id == clean }
            ?: explorerController.findLoadedChannel(clean)
            ?: localCatalogRepo?.findById(clean)
        return localHit ?: repository.fetchChannelById(clean)
    }

    fun showMessage(message: String) {
        _statusMessage.value = message
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    private companion object {
        const val TAG = "IptvViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val STARTUP_SLICE_LIMIT = 2500
        const val FULL_CATALOG_SEED_THRESHOLD = 8_500L
        const val PROFILE_SYNC_TIMEOUT_MS = 8_000L
    }
}
