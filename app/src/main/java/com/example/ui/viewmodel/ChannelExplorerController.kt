package com.example.ui.viewmodel

import com.example.data.model.CatalogMetrics
import com.example.data.model.Channel
import com.example.data.repository.ChannelExplorerFilter
import com.example.data.repository.ChannelExplorerUiState
import com.example.data.repository.ChannelPageCache
import com.example.data.repository.ChannelPageResult
import com.example.data.repository.CountryChannelStats
import com.example.data.repository.ExplorerCatalogSpecs
import com.example.data.repository.LocalCatalogPaginator
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Coordinates cursor-based pagination, LRU query caching, debounced search,
 * and duplicate-request prevention across Global Explorer, Country Detail,
 * Category Detail, and Advanced Search screens.
 */
class ChannelExplorerController(
    private val scope: CoroutineScope,
    private val remoteSearch: (suspend (ChannelExplorerFilter, Long, DocumentSnapshot?) -> Result<ChannelPageResult>)?,
    private val remoteGlobalMetrics: (suspend () -> CatalogMetrics)?,
    private val remoteCountryStats: (suspend (String) -> CountryChannelStats)?,
    private val localBaselineProvider: () -> List<Channel>,
    private val pageCache: ChannelPageCache = ChannelPageCache(maxEntries = 24, ttlMs = 60_000L),
    private val customChannelsProvider: () -> List<Channel> = { emptyList() },
    private val localPagedSearch: (suspend (ChannelExplorerFilter, Int, Int, Set<String>) -> ChannelPageResult)? = null,
    private val localTotalProvider: (() -> Long)? = null,
    private val localCountryStatsProvider: (suspend (String) -> CountryChannelStats)? = null
) {
    private val _globalMetrics = MutableStateFlow(CatalogMetrics())
    val globalMetrics: StateFlow<CatalogMetrics> = _globalMetrics.asStateFlow()

    private val _countryStats = MutableStateFlow<Map<String, CountryChannelStats>>(emptyMap())
    val countryStats: StateFlow<Map<String, CountryChannelStats>> = _countryStats.asStateFlow()

    private val _globalExplorerState = MutableStateFlow(ChannelExplorerUiState())
    val globalExplorerState: StateFlow<ChannelExplorerUiState> = _globalExplorerState.asStateFlow()

    private val _countryExplorerState = MutableStateFlow(ChannelExplorerUiState())
    val countryExplorerState: StateFlow<ChannelExplorerUiState> = _countryExplorerState.asStateFlow()

    private val _categoryExplorerState = MutableStateFlow(ChannelExplorerUiState())
    val categoryExplorerState: StateFlow<ChannelExplorerUiState> = _categoryExplorerState.asStateFlow()

    private val _searchExplorerState = MutableStateFlow(ChannelExplorerUiState())
    val searchExplorerState: StateFlow<ChannelExplorerUiState> = _searchExplorerState.asStateFlow()

    private val inFlightKeys = HashSet<String>()
    private val countryStatsInFlight = HashSet<String>()
    private var searchDebounceJob: Job? = null

    private fun effectiveLocalTotal(): Long =
        maxOf(localTotalProvider?.invoke() ?: 0L, localBaselineProvider().size.toLong())

    fun refreshGlobalMetrics() {
        val fetcher = remoteGlobalMetrics
        val localTot = effectiveLocalTotal()
        if (fetcher == null) {
            if (localTot > _globalMetrics.value.totalRecords) {
                _globalMetrics.value = _globalMetrics.value.copy(totalRecords = localTot)
                _globalExplorerState.value = _globalExplorerState.value.copy(
                    totalServerRecords = maxOf(_globalExplorerState.value.totalServerRecords, localTot)
                )
            }
            return
        }
        scope.launch {
            val metrics = fetcher()
            val combinedTotal = maxOf(metrics.totalRecords, effectiveLocalTotal())
            if (metrics.fromServerAggregation || combinedTotal > _globalMetrics.value.totalRecords) {
                _globalMetrics.value = metrics.copy(totalRecords = combinedTotal)
                _globalExplorerState.value = _globalExplorerState.value.copy(
                    totalServerRecords = maxOf(_globalExplorerState.value.totalServerRecords, combinedTotal)
                )
            }
        }
    }

    fun requestCountryStats(countryCode: String) {
        val cc = countryCode.trim().uppercase()
        if (cc.isEmpty()) return
        if (_countryStats.value.containsKey(cc)) {
            com.example.data.repository.FirestoreQuotaGuard.recordCacheHit("country_stats:$cc")
            return
        }
        val remoteFetcher = remoteCountryStats
        val localFetcher = localCountryStatsProvider
        if (remoteFetcher == null && localFetcher == null) return
        synchronized(countryStatsInFlight) {
            if (!countryStatsInFlight.add(cc)) return
        }
        scope.launch {
            try {
                // Check Room SQLite first: if seeded (30K+ catalog), zero Firestore count reads needed!
                val localStats = localFetcher?.invoke(cc)
                if (localStats != null && localStats.totalCount > 0L) {
                    _countryStats.value = _countryStats.value + (cc to localStats)
                    if (_countryExplorerState.value.filter.cleanCountryCode == cc) {
                        _countryExplorerState.value = _countryExplorerState.value.copy(
                            totalServerRecords = maxOf(_countryExplorerState.value.totalServerRecords, localStats.totalCount)
                        )
                    }
                    com.example.data.repository.FirestoreQuotaGuard.recordCacheHit("room_country_stats:$cc")
                    return@launch
                }
                if (com.example.data.repository.FirestoreQuotaGuard.isPaused()) {
                    return@launch
                }
                val remoteStats = remoteFetcher?.invoke(cc)
                val best = when {
                    remoteStats != null && (remoteStats.fromServerAggregation || remoteStats.totalCount > 0L) -> remoteStats
                    else -> localStats
                }
                if (best != null && (best.fromServerAggregation || best.totalCount > 0L)) {
                    _countryStats.value = _countryStats.value + (cc to best)
                    if (_countryExplorerState.value.filter.cleanCountryCode == cc) {
                        _countryExplorerState.value = _countryExplorerState.value.copy(
                            totalServerRecords = maxOf(_countryExplorerState.value.totalServerRecords, best.totalCount)
                        )
                    }
                }
            } finally {
                synchronized(countryStatsInFlight) {
                    countryStatsInFlight.remove(cc)
                }
            }
        }
    }

    // --- Global Explorer ---

    fun ensureGlobalLoaded(pageSize: Long = _globalExplorerState.value.pageSize) {
        val cur = _globalExplorerState.value
        if (cur.items.isNotEmpty() || cur.isLoadingInitial) return
        loadFirstPage(_globalExplorerState, cur.filter, pageSize, forceRefresh = false, slot = "global")
        refreshGlobalMetrics()
    }

    fun updateGlobalFilter(filter: ChannelExplorerFilter, pageSize: Long = _globalExplorerState.value.pageSize) {
        loadFirstPage(_globalExplorerState, filter, pageSize, forceRefresh = false, slot = "global")
    }

    fun refreshGlobal() {
        val cur = _globalExplorerState.value
        pageCache.invalidate(cur.filter.cacheKey(cur.pageSize))
        loadFirstPage(_globalExplorerState, cur.filter, cur.pageSize, forceRefresh = true, slot = "global")
        refreshGlobalMetrics()
    }

    fun loadNextGlobalPage() = loadNextPage(_globalExplorerState, slot = "global")

    // --- Country Detail ---

    fun openCountry(
        countryCode: String,
        filter: ChannelExplorerFilter = ChannelExplorerFilter(countryCode = countryCode),
        pageSize: Long = ExplorerCatalogSpecs.DEFAULT_PAGE_SIZE,
        forceRefresh: Boolean = false
    ) {
        val normalized = filter.copy(countryCode = countryCode.trim().uppercase())
        val cur = _countryExplorerState.value
        if (!forceRefresh && cur.filter == normalized && cur.items.isNotEmpty()) {
            requestCountryStats(normalized.cleanCountryCode)
            return
        }
        loadFirstPage(_countryExplorerState, normalized, pageSize, forceRefresh, slot = "country")
        requestCountryStats(normalized.cleanCountryCode)
    }

    fun refreshCountry() {
        val cur = _countryExplorerState.value
        pageCache.invalidate(cur.filter.cacheKey(cur.pageSize))
        _countryStats.value = _countryStats.value - cur.filter.cleanCountryCode
        loadFirstPage(_countryExplorerState, cur.filter, cur.pageSize, forceRefresh = true, slot = "country")
        requestCountryStats(cur.filter.cleanCountryCode)
    }

    fun loadNextCountryPage() = loadNextPage(_countryExplorerState, slot = "country")

    // --- Category Detail ---

    fun openCategory(
        categoryName: String,
        filter: ChannelExplorerFilter = ChannelExplorerFilter(category = categoryName),
        pageSize: Long = ExplorerCatalogSpecs.DEFAULT_PAGE_SIZE,
        forceRefresh: Boolean = false
    ) {
        val normalized = filter.copy(category = categoryName.trim())
        val cur = _categoryExplorerState.value
        if (!forceRefresh && cur.filter == normalized && cur.items.isNotEmpty()) return
        loadFirstPage(_categoryExplorerState, normalized, pageSize, forceRefresh, slot = "category")
    }

    fun refreshCategory() {
        val cur = _categoryExplorerState.value
        pageCache.invalidate(cur.filter.cacheKey(cur.pageSize))
        loadFirstPage(_categoryExplorerState, cur.filter, cur.pageSize, forceRefresh = true, slot = "category")
    }

    fun loadNextCategoryPage() = loadNextPage(_categoryExplorerState, slot = "category")

    // --- Advanced Server-Side Search ---

    fun updateSearchFilter(
        filter: ChannelExplorerFilter,
        debounceMs: Long = 250L,
        forceRefresh: Boolean = false
    ) {
        searchDebounceJob?.cancel()
        if (filter.cleanQuery.isEmpty() || debounceMs <= 0L) {
            loadFirstPage(_searchExplorerState, filter, ExplorerCatalogSpecs.DEFAULT_PAGE_SIZE, forceRefresh, slot = "search")
        } else {
            _searchExplorerState.value = _searchExplorerState.value.copy(filter = filter)
            searchDebounceJob = scope.launch {
                delay(debounceMs)
                loadFirstPage(_searchExplorerState, filter, ExplorerCatalogSpecs.DEFAULT_PAGE_SIZE, forceRefresh, slot = "search")
            }
        }
    }

    fun refreshSearch() {
        val cur = _searchExplorerState.value
        pageCache.invalidate(cur.filter.cacheKey(cur.pageSize))
        loadFirstPage(_searchExplorerState, cur.filter, cur.pageSize, forceRefresh = true, slot = "search")
    }

    fun loadNextSearchPage() = loadNextPage(_searchExplorerState, slot = "search")

    fun retrySlot(slot: String) {
        when (slot) {
            "global" -> refreshGlobal()
            "country" -> refreshCountry()
            "category" -> refreshCategory()
            "search" -> refreshSearch()
        }
    }

    fun notifyBaselineUpdated() {
        pageCache.clear()
        _countryStats.value = emptyMap()
        val baselineSize = effectiveLocalTotal()
        if (baselineSize > _globalMetrics.value.totalRecords) {
            _globalMetrics.value = _globalMetrics.value.copy(totalRecords = baselineSize)
        }
        listOf(
            "global" to _globalExplorerState,
            "country" to _countryExplorerState,
            "category" to _categoryExplorerState,
            "search" to _searchExplorerState
        ).forEach { (slot, flow) ->
            val cur = flow.value
            val loadedOrActive = cur.items.isNotEmpty() || cur.isLoadingInitial
            if (loadedOrActive && (!cur.fromServer || cur.totalServerRecords < baselineSize)) {
                loadFirstPage(flow, cur.filter, cur.pageSize, forceRefresh = true, slot = slot)
            }
        }
    }

    fun findLoadedChannel(channelId: String): Channel? {
        if (channelId.isBlank()) return null
        return customChannelsProvider().firstOrNull { it.id == channelId }
            ?: _globalExplorerState.value.items.firstOrNull { it.id == channelId }
            ?: _countryExplorerState.value.items.firstOrNull { it.id == channelId }
            ?: _categoryExplorerState.value.items.firstOrNull { it.id == channelId }
            ?: _searchExplorerState.value.items.firstOrNull { it.id == channelId }
            ?: pageCache.findChannel(channelId)
    }

    fun allLoadedExplorerChannels(): List<Channel> {
        val merged = LinkedHashMap<String, Channel>()
        listOf(
            _globalExplorerState.value.items,
            _countryExplorerState.value.items,
            _categoryExplorerState.value.items,
            _searchExplorerState.value.items
        ).forEach { list ->
            list.forEach { ch -> merged.putIfAbsent(ch.id, ch) }
        }
        return merged.values.toList()
    }

    private fun loadFirstPage(
        target: MutableStateFlow<ChannelExplorerUiState>,
        filter: ChannelExplorerFilter,
        pageSize: Long,
        forceRefresh: Boolean,
        slot: String
    ) {
        val cacheKey = filter.cacheKey(pageSize)
        val reqKey = "$slot|first|$cacheKey"

        if (!forceRefresh) {
            pageCache.get(cacheKey)?.let { cached ->
                val knownTotal = resolveTotalForFilter(filter, cached)
                target.value = ChannelExplorerUiState(
                    filter = filter,
                    items = cached.items,
                    lastCursor = cached.lastCursor,
                    localOffsetCursor = cached.localOffsetCursor,
                    remoteExhausted = cached.remoteExhausted,
                    hasMore = cached.hasMore,
                    isLoadingInitial = false,
                    isLoadingMore = false,
                    isRefreshing = false,
                    totalServerRecords = knownTotal,
                    loadedCount = cached.items.size,
                    fromServer = cached.fromServer,
                    clientRefinementNote = cached.clientRefinementNote,
                    errorMessage = null,
                    pageSize = pageSize
                )
                return
            }
        }

        synchronized(inFlightKeys) {
            if (!inFlightKeys.add(reqKey)) return
        }

        val current = target.value
        target.value = current.copy(
            filter = filter,
            isLoadingInitial = !forceRefresh || current.items.isEmpty(),
            isRefreshing = forceRefresh && current.items.isNotEmpty(),
            isLoadingMore = false,
            errorMessage = null,
            pageSize = pageSize
        )

        scope.launch {
            try {
                val result = fetchRemoteOrLocal(
                    filter = filter,
                    pageSize = pageSize,
                    lastCursor = null,
                    localOffset = 0,
                    remoteExhausted = false,
                    loadedIds = emptySet()
                )
                result.fold(
                    onSuccess = { page ->
                        pageCache.put(cacheKey, page)
                        val knownTotal = resolveTotalForFilter(filter, page)
                        val deduped = page.items.distinctBy { it.id }
                        target.value = ChannelExplorerUiState(
                            filter = filter,
                            items = deduped,
                            lastCursor = page.lastCursor,
                            localOffsetCursor = page.localOffsetCursor,
                            remoteExhausted = page.remoteExhausted,
                            hasMore = page.hasMore,
                            isLoadingInitial = false,
                            isLoadingMore = false,
                            isRefreshing = false,
                            totalServerRecords = knownTotal,
                            loadedCount = deduped.size,
                            fromServer = page.fromServer,
                            clientRefinementNote = page.clientRefinementNote,
                            errorMessage = null,
                            pageSize = pageSize
                        )
                    },
                    onFailure = { err ->
                        target.value = target.value.copy(
                            isLoadingInitial = false,
                            isRefreshing = false,
                            errorMessage = err.localizedMessage ?: "Failed to load channels from server."
                        )
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                synchronized(inFlightKeys) {
                    inFlightKeys.remove(reqKey)
                }
            }
        }
    }

    private fun loadNextPage(target: MutableStateFlow<ChannelExplorerUiState>, slot: String) {
        val state = target.value
        if (state.isLoadingInitial || state.isLoadingMore || state.isRefreshing || !state.hasMore) return
        val cursorId = if (state.remoteExhausted) "local_${state.localOffsetCursor}" else (state.lastCursor?.id ?: "local_${state.localOffsetCursor}")
        val reqKey = "$slot|next|${state.filter.cacheKey(state.pageSize)}|$cursorId"

        synchronized(inFlightKeys) {
            if (!inFlightKeys.add(reqKey)) return
        }

        target.value = state.copy(isLoadingMore = true, errorMessage = null)

        scope.launch {
            try {
                val existingIds = state.items.map { it.id }.toHashSet()
                val result = fetchRemoteOrLocal(
                    filter = state.filter,
                    pageSize = state.pageSize,
                    lastCursor = if (state.remoteExhausted) null else state.lastCursor,
                    localOffset = state.localOffsetCursor,
                    remoteExhausted = state.remoteExhausted,
                    loadedIds = existingIds
                )
                result.fold(
                    onSuccess = { page ->
                        val uniqueNew = page.items.filter { it.id.isNotBlank() && existingIds.add(it.id) }
                        val merged = target.value.items + uniqueNew
                        val updatedTotal = maxOf(
                            target.value.totalServerRecords,
                            (page.totalMatchingLocal ?: 0).toLong(),
                            merged.size.toLong()
                        )
                        target.value = target.value.copy(
                            items = merged,
                            lastCursor = if (page.remoteExhausted) null else (page.lastCursor ?: target.value.lastCursor),
                            localOffsetCursor = page.localOffsetCursor,
                            remoteExhausted = page.remoteExhausted || target.value.remoteExhausted,
                            hasMore = page.hasMore,
                            totalServerRecords = updatedTotal,
                            isLoadingMore = false,
                            loadedCount = merged.size,
                            fromServer = page.fromServer,
                            clientRefinementNote = page.clientRefinementNote,
                            errorMessage = null
                        )
                    },
                    onFailure = { err ->
                        target.value = target.value.copy(
                            isLoadingMore = false,
                            errorMessage = err.localizedMessage ?: "Failed to load next page."
                        )
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                synchronized(inFlightKeys) {
                    inFlightKeys.remove(reqKey)
                }
            }
        }
    }

    private suspend fun queryLocalPage(
        filter: ChannelExplorerFilter,
        offset: Int,
        pageSize: Int,
        excludeIds: Set<String>
    ): ChannelPageResult {
        val pagedProvider = localPagedSearch
        if (pagedProvider != null) {
            return pagedProvider(filter, offset, pageSize, excludeIds).copy(remoteExhausted = true)
        }
        val baseline = localBaselineProvider()
        val page = LocalCatalogPaginator.fetchPage(
            source = baseline,
            filter = filter,
            offset = offset,
            pageSize = pageSize
        )
        return if (excludeIds.isEmpty()) {
            page.copy(remoteExhausted = true)
        } else {
            page.copy(
                items = page.items.filterNot { it.id in excludeIds },
                remoteExhausted = true
            )
        }
    }

    private suspend fun fetchRemoteOrLocal(
        filter: ChannelExplorerFilter,
        pageSize: Long,
        lastCursor: DocumentSnapshot?,
        localOffset: Int,
        remoteExhausted: Boolean,
        loadedIds: Set<String>
    ): Result<ChannelPageResult> {
        val search = remoteSearch
        if (search == null || remoteExhausted) {
            val page = queryLocalPage(filter, localOffset, pageSize.toInt(), loadedIds)
            val customMatches = if (localOffset == 0) {
                customChannelsProvider().filter { LocalCatalogPaginator.matchesClientFilter(it, filter) }
            } else {
                emptyList()
            }
            val mergedItems = if (customMatches.isEmpty()) page.items else (customMatches + page.items).distinctBy { it.id }
            return Result.success(
                page.copy(
                    items = mergedItems,
                    totalMatchingLocal = maxOf(page.totalMatchingLocal ?: 0, mergedItems.size)
                )
            )
        }

        val remoteResult = search(filter, pageSize, lastCursor)
        val localCount = effectiveLocalTotal()
        if (remoteResult.isSuccess) {
            val remotePage = remoteResult.getOrThrow()
            val customMatches = if (lastCursor == null) {
                customChannelsProvider().filter { LocalCatalogPaginator.matchesClientFilter(it, filter) }
            } else {
                emptyList()
            }
            // If Firestore cursor has reached the end of its synced subset (e.g. 1,703 docs),
            // seamlessly continue paging from Room SQLite's full 30,000+ catalog without duplicates!
            if (!remotePage.hasMore && localCount > 0L) {
                val combinedRemoteIds = HashSet<String>(loadedIds.size + remotePage.items.size + customMatches.size).apply {
                    addAll(loadedIds)
                    remotePage.items.forEach { add(it.id) }
                    customMatches.forEach { add(it.id) }
                }
                val needCount = (pageSize.toInt() - remotePage.items.size).coerceAtLeast(10)
                val localSupplement = queryLocalPage(
                    filter = filter,
                    offset = localOffset,
                    pageSize = needCount,
                    excludeIds = combinedRemoteIds
                )
                val mergedItems = (customMatches + remotePage.items + localSupplement.items).distinctBy { it.id }
                val totalMatching = maxOf(
                    localSupplement.totalMatchingLocal ?: 0,
                    loadedIds.size + mergedItems.size
                )
                return Result.success(
                    ChannelPageResult(
                        items = mergedItems,
                        lastCursor = null,
                        localOffsetCursor = localSupplement.localOffsetCursor,
                        hasMore = localSupplement.hasMore,
                        fromServer = false,
                        remoteExhausted = true,
                        totalMatchingLocal = totalMatching,
                        clientRefinementNote = remotePage.clientRefinementNote
                    )
                )
            }
            val itemsWithCustom = if (customMatches.isEmpty()) {
                remotePage.items
            } else {
                (customMatches + remotePage.items).distinctBy { it.id }
            }
            return Result.success(
                remotePage.copy(
                    items = itemsWithCustom,
                    remoteExhausted = false
                )
            )
        } else {
            val fallback = queryLocalPage(filter, localOffset, pageSize.toInt(), loadedIds)
            if (fallback.items.isNotEmpty() || (fallback.totalMatchingLocal ?: 0) > 0 || localCount > 0L) {
                return Result.success(fallback)
            }
            return remoteResult
        }
    }

    private fun resolveTotalForFilter(filter: ChannelExplorerFilter, page: ChannelPageResult): Long {
        val localMatching = (page.totalMatchingLocal ?: page.items.size).toLong()
        val cc = filter.cleanCountryCode
        if (cc.isNotEmpty()) {
            val ccTotal = _countryStats.value[cc]?.totalCount ?: 0L
            return maxOf(ccTotal, localMatching)
        }
        val globalKnown = maxOf(_globalMetrics.value.totalRecords, effectiveLocalTotal())
        if (filter.isUnfiltered) {
            return maxOf(globalKnown, localMatching)
        }
        return if (!page.fromServer) localMatching else maxOf(localMatching, globalKnown.takeIf { it > 0L } ?: 0L)
    }
}
