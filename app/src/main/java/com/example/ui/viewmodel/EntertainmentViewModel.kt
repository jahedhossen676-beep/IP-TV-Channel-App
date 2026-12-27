package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.Channel
import com.example.data.model.ContentAvailabilityStatus
import com.example.data.model.ContentQualitySummary
import com.example.data.model.EntertainmentContentType
import com.example.data.model.EntertainmentDomainHelpers
import com.example.data.model.EntertainmentMediaItem
import com.example.data.model.GlobalContentAuditReport
import com.example.data.model.MediaDeleteDependencyReport
import com.example.data.model.MediaEpisode
import com.example.data.model.MediaFilter
import com.example.data.model.MediaPlaybackProgress
import com.example.data.model.MediaReviewStatus
import com.example.data.model.MediaSeason
import com.example.data.model.MediaWatchlistItem
import com.example.data.model.PlaybackSourceVerificationResult
import com.example.data.model.RecentlyViewedMedia
import com.example.data.model.VodPlaybackMode
import com.example.data.model.isEpisodic
import com.example.data.network.InternetArchiveVodService
import com.example.data.network.TmdbMetadataService
import com.example.data.network.VodSourceVerifier
import com.example.data.model.MediaSortOption
import java.util.concurrent.ConcurrentHashMap
import com.example.data.repository.EntertainmentRepositoryContract
import com.example.data.repository.VodProgressLocalStore
import com.example.data.seed.BundledEntertainmentCatalog
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MediaPagedUiState(
    val items: List<EntertainmentMediaItem> = emptyList(),
    val filter: MediaFilter = MediaFilter(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val tmdbPage: Int = 1,
    val totalTmdbPages: Int = 0,
    val totalTmdbResults: Int = 0,
    val hasMoreTmdb: Boolean = false,
    val archivePage: Int = 1,
    val totalArchivePages: Int = 0,
    val totalArchiveResults: Int = 0,
    val hasMoreArchive: Boolean = false,
    val errorMessage: String? = null,
    val loadMoreError: String? = null,
    val hasLoadedOnce: Boolean = false,
    internal val lastCursor: DocumentSnapshot? = null
)

data class MediaDetailUiState(
    val mediaId: String = "",
    val item: EntertainmentMediaItem? = null,
    val releaseDate: String = "",
    val crewMembers: List<String> = emptyList(),
    val seasons: List<MediaSeason> = emptyList(),
    val episodes: List<MediaEpisode> = emptyList(),
    val relatedItems: List<EntertainmentMediaItem> = emptyList(),
    val recommendedItems: List<EntertainmentMediaItem> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingSeasonEpisodes: Boolean = false,
    val errorMessage: String? = null
)

data class HomeEntertainmentFeedsState(
    val tmdbConfigured: Boolean = TmdbMetadataService.isConfigured(),
    val isLoading: Boolean = false,
    val hasLoaded: Boolean = false,
    val loadedSectionFeeds: Set<String> = emptySet(),
    val featuredBanner: List<EntertainmentMediaItem> = emptyList(),
    val trendingMovies: List<EntertainmentMediaItem> = emptyList(),
    val popularMovies: List<EntertainmentMediaItem> = emptyList(),
    val topRatedMovies: List<EntertainmentMediaItem> = emptyList(),
    val upcomingMovies: List<EntertainmentMediaItem> = emptyList(),
    val latestMovies: List<EntertainmentMediaItem> = emptyList(),
    val trendingCartoons: List<EntertainmentMediaItem> = emptyList(),
    val cartoonMovies: List<EntertainmentMediaItem> = emptyList(),
    val cartoonSeries: List<EntertainmentMediaItem> = emptyList(),
    val animeMovies: List<EntertainmentMediaItem> = emptyList(),
    val animeSeries: List<EntertainmentMediaItem> = emptyList(),
    val popularWebSeries: List<EntertainmentMediaItem> = emptyList(),
    val koreanWebSeries: List<EntertainmentMediaItem> = emptyList(),
    val turkishWebSeries: List<EntertainmentMediaItem> = emptyList(),
    val indianWebSeries: List<EntertainmentMediaItem> = emptyList(),
    val popularTvSeries: List<EntertainmentMediaItem> = emptyList(),
    val trendingTvSeries: List<EntertainmentMediaItem> = emptyList(),
    val topRatedTvSeries: List<EntertainmentMediaItem> = emptyList(),
    val latestTvSeries: List<EntertainmentMediaItem> = emptyList(),
    val recentlyAdded: List<EntertainmentMediaItem> = emptyList(),
    val recommendedContent: List<EntertainmentMediaItem> = emptyList(),
    val playableMovies: List<EntertainmentMediaItem> = emptyList(),
    val playableCartoons: List<EntertainmentMediaItem> = emptyList(),
    val playableWebSeries: List<EntertainmentMediaItem> = emptyList(),
    val playableSeries: List<EntertainmentMediaItem> = emptyList(),
    val errorMessage: String? = null
)

class EntertainmentViewModel(
    private val repository: EntertainmentRepositoryContract? = null,
    private val currentUserId: String = "",
    private val localProgressStore: VodProgressLocalStore = VodProgressLocalStore(),
    private val archiveSearchProvider: suspend (
        EntertainmentContentType,
        MediaFilter,
        Int,
        Int
    ) -> InternetArchiveVodService.ArchiveLookupResult = InternetArchiveVodService::searchPlayableMedia
) : ViewModel() {

    private val _moviesState = MutableStateFlow(MediaPagedUiState())
    val moviesState: StateFlow<MediaPagedUiState> = _moviesState.asStateFlow()

    private val _seriesState = MutableStateFlow(MediaPagedUiState())
    val seriesState: StateFlow<MediaPagedUiState> = _seriesState.asStateFlow()

    private val _webSeriesState = MutableStateFlow(MediaPagedUiState())
    val webSeriesState: StateFlow<MediaPagedUiState> = _webSeriesState.asStateFlow()

    private val _cartoonsState = MutableStateFlow(MediaPagedUiState())
    val cartoonsState: StateFlow<MediaPagedUiState> = _cartoonsState.asStateFlow()

    private val _animeState = MutableStateFlow(MediaPagedUiState())
    val animeState: StateFlow<MediaPagedUiState> = _animeState.asStateFlow()

    private val _homeFeedsState = MutableStateFlow(HomeEntertainmentFeedsState())
    val homeFeedsState: StateFlow<HomeEntertainmentFeedsState> = _homeFeedsState.asStateFlow()

    private val _detailState = MutableStateFlow(MediaDetailUiState())
    val detailState: StateFlow<MediaDetailUiState> = _detailState.asStateFlow()

    private val _adminItems = MutableStateFlow<List<EntertainmentMediaItem>>(emptyList())
    val adminItems: StateFlow<List<EntertainmentMediaItem>> = _adminItems.asStateFlow()

    private val _adminQuality = MutableStateFlow(ContentQualitySummary())
    val adminQuality: StateFlow<ContentQualitySummary> = _adminQuality.asStateFlow()

    private val _adminDuplicates = MutableStateFlow<Map<String, List<EntertainmentMediaItem>>>(emptyMap())
    val adminDuplicates: StateFlow<Map<String, List<EntertainmentMediaItem>>> = _adminDuplicates.asStateFlow()

    private val _adminBusy = MutableStateFlow(false)
    val adminBusy: StateFlow<Boolean> = _adminBusy.asStateFlow()

    private val _globalAuditReport = MutableStateFlow<GlobalContentAuditReport?>(null)
    val globalAuditReport: StateFlow<GlobalContentAuditReport?> = _globalAuditReport.asStateFlow()

    private val _tmdbMissingReport = MutableStateFlow<TmdbMetadataService.MissingContentReport?>(null)
    val tmdbMissingReport: StateFlow<TmdbMetadataService.MissingContentReport?> = _tmdbMissingReport.asStateFlow()

    private val _isRunningAudit = MutableStateFlow(false)
    val isRunningAudit: StateFlow<Boolean> = _isRunningAudit.asStateFlow()

    private val _verifyingUrl = MutableStateFlow(false)
    val verifyingUrl: StateFlow<Boolean> = _verifyingUrl.asStateFlow()

    private val _urlVerificationResult = MutableStateFlow<PlaybackSourceVerificationResult?>(null)
    val urlVerificationResult: StateFlow<PlaybackSourceVerificationResult?> = _urlVerificationResult.asStateFlow()

    private val _adminSeriesEpisodes = MutableStateFlow<List<MediaEpisode>>(emptyList())
    val adminSeriesEpisodes: StateFlow<List<MediaEpisode>> = _adminSeriesEpisodes.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    val watchlist: StateFlow<List<MediaWatchlistItem>> =
        (if (repository != null && currentUserId.isNotBlank()) {
            repository.observeWatchlist(currentUserId).catch { emit(emptyList()) }
        } else {
            flowOf(emptyList())
        }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val playbackProgress: StateFlow<List<MediaPlaybackProgress>> =
        (if (repository != null && currentUserId.isNotBlank()) {
            repository.observePlaybackProgress(currentUserId).catch { emit(emptyList()) }
        } else {
            localProgressStore.progress
        }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val recentlyViewed: StateFlow<List<RecentlyViewedMedia>> =
        (if (repository != null && currentUserId.isNotBlank()) {
            repository.observeRecentlyViewed(currentUserId).catch { emit(emptyList()) }
        } else {
            flowOf(emptyList())
        }).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val liveCatalogMedia: StateFlow<List<EntertainmentMediaItem>> =
        (repository?.observeNonArchivedMediaFlow(50)
            ?.catch { emit(BundledEntertainmentCatalog.allMedia) }
            ?: flowOf(BundledEntertainmentCatalog.allMedia))
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000L),
                BundledEntertainmentCatalog.allMedia
            )

    private val debounceJobs = mutableMapOf<EntertainmentContentType, Job>()
    private val loadJobs = mutableMapOf<EntertainmentContentType, Job>()
    private val loadMoreJobs = mutableMapOf<EntertainmentContentType, Job>()
    private var detailJob: Job? = null
    private val archiveItemCache = ConcurrentHashMap<String, EntertainmentMediaItem>()

    private fun cacheArchiveItems(items: List<EntertainmentMediaItem>) {
        items.forEach { item ->
            if (item.id.startsWith("ia_")) {
                archiveItemCache[item.id] = item
            }
        }
    }

    private fun isEffectivelyPlayable(item: EntertainmentMediaItem): Boolean =
        EntertainmentDomainHelpers.isPlayableMedia(item) ||
            EntertainmentDomainHelpers.isResolvablePublicArchiveItem(item) ||
            (item.isEpisodic() && item.episodesCount > 0 && EntertainmentDomainHelpers.computeAvailability(item).isPlayable)

    private fun stateFor(type: EntertainmentContentType): MutableStateFlow<MediaPagedUiState> = when (type) {
        EntertainmentContentType.SERIES -> _seriesState
        EntertainmentContentType.WEB_SERIES -> _webSeriesState
        EntertainmentContentType.CARTOON -> _cartoonsState
        EntertainmentContentType.ANIME -> _animeState
        else -> _moviesState
    }

    fun ensureHomeFeedsLoaded(force: Boolean = false) {
        val current = _homeFeedsState.value
        if (!force && (current.hasLoaded || current.isLoading)) return

        val bundledPlayableMovies = BundledEntertainmentCatalog.movies.filter { isEffectivelyPlayable(it) }
        val bundledPlayableCartoons = BundledEntertainmentCatalog.cartoonsAndAnime.filter { isEffectivelyPlayable(it) }
        val bundledPlayableWeb = BundledEntertainmentCatalog.webSeries.filter { isEffectivelyPlayable(it) }
        val bundledPlayableSeries = BundledEntertainmentCatalog.series.filter { isEffectivelyPlayable(it) }

        if (!TmdbMetadataService.isConfigured()) {
            _homeFeedsState.update {
                it.copy(
                    tmdbConfigured = false,
                    isLoading = false,
                    hasLoaded = true,
                    featuredBanner = BundledEntertainmentCatalog.allMedia.filter { m -> m.featured },
                    trendingMovies = BundledEntertainmentCatalog.movies.filter { m -> m.trending },
                    popularMovies = BundledEntertainmentCatalog.movies.filter { m -> m.popular },
                    topRatedMovies = BundledEntertainmentCatalog.movies.sortedByDescending { m -> m.rating },
                    latestMovies = BundledEntertainmentCatalog.movies.sortedByDescending { m -> m.releaseYear },
                    trendingCartoons = BundledEntertainmentCatalog.cartoonsAndAnime.filter { m -> m.trending },
                    popularWebSeries = BundledEntertainmentCatalog.webSeries.ifEmpty { BundledEntertainmentCatalog.series.filter { m -> m.popular } },
                    popularTvSeries = BundledEntertainmentCatalog.series,
                    trendingTvSeries = BundledEntertainmentCatalog.series.filter { m -> m.trending },
                    topRatedTvSeries = BundledEntertainmentCatalog.series.sortedByDescending { m -> m.rating },
                    latestTvSeries = BundledEntertainmentCatalog.series.sortedByDescending { m -> m.releaseYear },
                    recentlyAdded = BundledEntertainmentCatalog.allMedia.sortedByDescending { m -> m.releaseYear },
                    recommendedContent = BundledEntertainmentCatalog.allMedia.sortedByDescending { m -> m.rating },
                    playableMovies = bundledPlayableMovies,
                    playableCartoons = bundledPlayableCartoons,
                    playableWebSeries = bundledPlayableWeb.ifEmpty { bundledPlayableSeries },
                    playableSeries = bundledPlayableSeries
                )
            }
            // Still fetch real public-domain playable videos even when TMDB key is missing
            viewModelScope.launch {
                try {
                    coroutineScope {
                        val popFilter = MediaFilter(sortOption = MediaSortOption.POPULAR)
                        val iaMovDef = async { archiveSearchProvider(EntertainmentContentType.MOVIE, popFilter, 1, 14) }
                        val iaCartDef = async { archiveSearchProvider(EntertainmentContentType.CARTOON, popFilter, 1, 14) }
                        val iaWebDef = async { archiveSearchProvider(EntertainmentContentType.WEB_SERIES, popFilter, 1, 14) }
                        val iaSerDef = async { archiveSearchProvider(EntertainmentContentType.SERIES, popFilter, 1, 14) }
                        val iaMov = (iaMovDef.await() as? InternetArchiveVodService.ArchiveLookupResult.Success)?.items.orEmpty()
                        val iaCart = (iaCartDef.await() as? InternetArchiveVodService.ArchiveLookupResult.Success)?.items.orEmpty()
                        val iaWeb = (iaWebDef.await() as? InternetArchiveVodService.ArchiveLookupResult.Success)?.items.orEmpty()
                        val iaSer = (iaSerDef.await() as? InternetArchiveVodService.ArchiveLookupResult.Success)?.items.orEmpty()
                        cacheArchiveItems(iaMov + iaCart + iaWeb + iaSer)
                        _homeFeedsState.update { state ->
                            val mergedMovies = (bundledPlayableMovies + iaMov).distinctBy { it.id }
                            val mergedCartoons = (bundledPlayableCartoons + iaCart).distinctBy { it.id }
                            val mergedWeb = (bundledPlayableWeb + iaWeb).distinctBy { it.id }
                            val mergedSeries = (bundledPlayableSeries + iaSer).distinctBy { it.id }
                            val playableFeatured = (
                                iaMov.take(3) + bundledPlayableMovies.take(2) + iaCart.take(1)
                                ).distinctBy { it.id }
                            state.copy(
                                featuredBanner = (playableFeatured + state.featuredBanner).distinctBy { it.id }.take(8),
                                playableMovies = mergedMovies,
                                playableCartoons = mergedCartoons,
                                playableWebSeries = mergedWeb,
                                playableSeries = mergedSeries
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
            return
        }

        viewModelScope.launch {
            _homeFeedsState.update { it.copy(tmdbConfigured = true, isLoading = true, errorMessage = null) }
            try {
                coroutineScope {
                    val popFilter = MediaFilter(sortOption = MediaSortOption.POPULAR)
                    val iaMovDef = async { archiveSearchProvider(EntertainmentContentType.MOVIE, popFilter, 1, 14) }
                    val iaCartDef = async { archiveSearchProvider(EntertainmentContentType.CARTOON, popFilter, 1, 14) }
                    val iaWebDef = async { archiveSearchProvider(EntertainmentContentType.WEB_SERIES, popFilter, 1, 14) }
                    val iaSerDef = async { archiveSearchProvider(EntertainmentContentType.SERIES, popFilter, 1, 14) }

                    val trendMovDef = async { TmdbMetadataService.fetchTrendingMovies() }
                    val popMovDef = async { TmdbMetadataService.discoverPopularByType(EntertainmentContentType.MOVIE) }
                    val topMovDef = async { TmdbMetadataService.fetchTopRatedMovies() }
                    val upcMovDef = async { TmdbMetadataService.fetchUpcomingMovies() }
                    val nowMovDef = async { TmdbMetadataService.fetchNowPlayingMovies() }
                    val trendCartDef = async { TmdbMetadataService.fetchTrendingCartoons() }
                    val popWebDef = async { TmdbMetadataService.discoverPopularByType(EntertainmentContentType.WEB_SERIES) }
                    val popTvDef = async { TmdbMetadataService.discoverPopularByType(EntertainmentContentType.SERIES) }
                    val trendTvDef = async { TmdbMetadataService.fetchTrendingTv() }
                    val topTvDef = async { TmdbMetadataService.fetchTopRatedTv() }
                    val latestTvDef = async { TmdbMetadataService.fetchOnTheAirTv() }

                    fun itemsOf(res: TmdbMetadataService.TmdbLookupResult): List<EntertainmentMediaItem> =
                        (res as? TmdbMetadataService.TmdbLookupResult.Success)?.items.orEmpty()
                    fun archiveItemsOf(res: InternetArchiveVodService.ArchiveLookupResult): List<EntertainmentMediaItem> =
                        (res as? InternetArchiveVodService.ArchiveLookupResult.Success)?.items.orEmpty()

                    val iaMov = archiveItemsOf(iaMovDef.await())
                    val iaCart = archiveItemsOf(iaCartDef.await())
                    val iaWeb = archiveItemsOf(iaWebDef.await())
                    val iaSer = archiveItemsOf(iaSerDef.await())
                    cacheArchiveItems(iaMov + iaCart + iaWeb + iaSer)

                    val trendMov = itemsOf(trendMovDef.await())
                    val popMov = itemsOf(popMovDef.await())
                    val topMov = itemsOf(topMovDef.await())
                    val upcMov = itemsOf(upcMovDef.await())
                    val nowMov = itemsOf(nowMovDef.await())
                    val trendCart = itemsOf(trendCartDef.await())
                    val popWeb = itemsOf(popWebDef.await())
                    val popTv = itemsOf(popTvDef.await())
                    val trendTv = itemsOf(trendTvDef.await())
                    val topTv = itemsOf(topTvDef.await())
                    val latestTv = itemsOf(latestTvDef.await())

                    val catalogSnapshot = _adminItems.value.ifEmpty { liveCatalogMedia.value }
                    val playableFeatured = (
                        iaMov.take(3) + bundledPlayableMovies.take(2) + iaCart.take(1)
                        ).distinctBy { it.id }
                    val tmdbFeatured = overlayCatalogSources(
                        (trendMov.take(3) + trendTv.take(2) + trendCart.take(1)).distinctBy { it.id },
                        catalogSnapshot
                    ).ifEmpty { BundledEntertainmentCatalog.allMedia.filter { it.featured } }
                    val featured = (playableFeatured + tmdbFeatured).distinctBy { it.id }.take(8)
                    val recentlyAdded = overlayCatalogSources((nowMov.take(8) + latestTv.take(8)).distinctBy { it.id }, catalogSnapshot)
                    val recommended = overlayCatalogSources((topMov.take(8) + topTv.take(8)).sortedByDescending { it.rating }.distinctBy { it.id }, catalogSnapshot)

                    _homeFeedsState.update {
                        it.copy(
                            tmdbConfigured = true,
                            isLoading = false,
                            hasLoaded = true,
                            featuredBanner = featured,
                            trendingMovies = overlayCatalogSources(trendMov, catalogSnapshot).ifEmpty { BundledEntertainmentCatalog.movies.filter { m -> m.trending } },
                            popularMovies = overlayCatalogSources(popMov, catalogSnapshot).ifEmpty { BundledEntertainmentCatalog.movies.filter { m -> m.popular } },
                            topRatedMovies = overlayCatalogSources(topMov, catalogSnapshot).ifEmpty { BundledEntertainmentCatalog.movies.sortedByDescending { m -> m.rating } },
                            upcomingMovies = overlayCatalogSources(upcMov, catalogSnapshot),
                            latestMovies = overlayCatalogSources(nowMov, catalogSnapshot).ifEmpty { BundledEntertainmentCatalog.movies.sortedByDescending { m -> m.releaseYear } },
                            trendingCartoons = overlayCatalogSources(trendCart, catalogSnapshot).ifEmpty { BundledEntertainmentCatalog.cartoonsAndAnime.filter { m -> m.trending } },
                            popularWebSeries = overlayCatalogSources(popWeb, catalogSnapshot).ifEmpty { BundledEntertainmentCatalog.webSeries.ifEmpty { BundledEntertainmentCatalog.series.filter { m -> m.popular } } },
                            popularTvSeries = overlayCatalogSources(popTv, catalogSnapshot).ifEmpty { BundledEntertainmentCatalog.series },
                            trendingTvSeries = overlayCatalogSources(trendTv, catalogSnapshot).ifEmpty { BundledEntertainmentCatalog.series.filter { m -> m.trending } },
                            topRatedTvSeries = overlayCatalogSources(topTv, catalogSnapshot).ifEmpty { BundledEntertainmentCatalog.series.sortedByDescending { m -> m.rating } },
                            latestTvSeries = overlayCatalogSources(latestTv, catalogSnapshot).ifEmpty { BundledEntertainmentCatalog.series.sortedByDescending { m -> m.releaseYear } },
                            recentlyAdded = recentlyAdded.ifEmpty { BundledEntertainmentCatalog.allMedia.take(10) },
                            recommendedContent = recommended.ifEmpty { BundledEntertainmentCatalog.allMedia.sortedByDescending { m -> m.rating } },
                            playableMovies = (bundledPlayableMovies + iaMov).distinctBy { m -> m.id },
                            playableCartoons = (bundledPlayableCartoons + iaCart).distinctBy { m -> m.id },
                            playableWebSeries = (bundledPlayableWeb + iaWeb).distinctBy { m -> m.id },
                            playableSeries = (bundledPlayableSeries + iaSer).distinctBy { m -> m.id }
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _homeFeedsState.update {
                    it.copy(
                        isLoading = false,
                        hasLoaded = true,
                        playableMovies = bundledPlayableMovies,
                        playableCartoons = bundledPlayableCartoons,
                        playableWebSeries = bundledPlayableWeb,
                        playableSeries = bundledPlayableSeries,
                        errorMessage = e.message ?: "Unable to sync TMDB home feeds"
                    )
                }
            }
        }
    }

    fun ensureSectionFeedsLoaded(type: EntertainmentContentType, force: Boolean = false) {
        val key = type.value
        val current = _homeFeedsState.value
        if (!force && key in current.loadedSectionFeeds) return
        if (!TmdbMetadataService.isConfigured()) {
            _homeFeedsState.update { state ->
                when (type) {
                    EntertainmentContentType.CARTOON -> state.copy(
                        loadedSectionFeeds = state.loadedSectionFeeds + key,
                        cartoonMovies = BundledEntertainmentCatalog.cartoonsAndAnime.filter { it.mediaForm.equals("standalone", ignoreCase = true) },
                        cartoonSeries = BundledEntertainmentCatalog.cartoonsAndAnime.filter { it.mediaForm.equals("episodic", ignoreCase = true) },
                        animeMovies = BundledEntertainmentCatalog.anime.filter { it.mediaForm.equals("standalone", ignoreCase = true) },
                        animeSeries = BundledEntertainmentCatalog.anime.filter { it.mediaForm.equals("episodic", ignoreCase = true) }
                    )
                    EntertainmentContentType.WEB_SERIES -> {
                        val onlyWebSeries = BundledEntertainmentCatalog.webSeries
                        state.copy(
                            loadedSectionFeeds = state.loadedSectionFeeds + key,
                            koreanWebSeries = onlyWebSeries.filter { it.country.contains("Korea", true) || it.country.equals("KR", true) },
                            turkishWebSeries = onlyWebSeries.filter { it.country.contains("Turk", true) || it.country.equals("TR", true) },
                            indianWebSeries = onlyWebSeries.filter { it.country.contains("India", true) || it.country.equals("IN", true) }
                        )
                    }
                    else -> state.copy(loadedSectionFeeds = state.loadedSectionFeeds + key)
                }
            }
            return
        }

        if (type != EntertainmentContentType.CARTOON && type != EntertainmentContentType.WEB_SERIES) {
            return
        }

        _homeFeedsState.update { it.copy(loadedSectionFeeds = it.loadedSectionFeeds + key) }
        viewModelScope.launch {
            fun itemsOf(res: TmdbMetadataService.TmdbLookupResult): List<EntertainmentMediaItem> =
                (res as? TmdbMetadataService.TmdbLookupResult.Success)?.items.orEmpty()

            try {
                when (type) {
                    EntertainmentContentType.CARTOON -> {
                        coroutineScope {
                            val moviesDef = async { TmdbMetadataService.discoverFilteredMedia(type, MediaFilter(subCategory = "Animated Movies"), page = 1) }
                            val seriesDef = async { TmdbMetadataService.fetchPopularAnimationTv(page = 1) }
                            val animeMoviesDef = async { TmdbMetadataService.discoverFilteredMedia(type, MediaFilter(subCategory = "Anime Movies"), page = 1) }
                            val animeSeriesDef = async { TmdbMetadataService.discoverFilteredMedia(type, MediaFilter(subCategory = "Anime Series"), page = 1) }
                            val cMovies = itemsOf(moviesDef.await())
                            val cSeries = itemsOf(seriesDef.await())
                            val aMovies = itemsOf(animeMoviesDef.await())
                            val aSeries = itemsOf(animeSeriesDef.await())
                            val anyLoaded = cMovies.isNotEmpty() || cSeries.isNotEmpty() || aMovies.isNotEmpty() || aSeries.isNotEmpty()
                            _homeFeedsState.update { state ->
                                state.copy(
                                    cartoonMovies = cMovies.ifEmpty { state.cartoonMovies },
                                    cartoonSeries = cSeries.ifEmpty { state.cartoonSeries },
                                    animeMovies = aMovies.ifEmpty { state.animeMovies },
                                    animeSeries = aSeries.ifEmpty { state.animeSeries },
                                    loadedSectionFeeds = if (anyLoaded) state.loadedSectionFeeds else state.loadedSectionFeeds - key
                                )
                            }
                        }
                    }
                    EntertainmentContentType.WEB_SERIES -> {
                        coroutineScope {
                            val krDef = async { TmdbMetadataService.discoverFilteredMedia(type, MediaFilter(subCategory = "Korean Web Series"), page = 1) }
                            val trDef = async { TmdbMetadataService.discoverFilteredMedia(type, MediaFilter(subCategory = "Turkish Web Series"), page = 1) }
                            val inDef = async { TmdbMetadataService.discoverFilteredMedia(type, MediaFilter(subCategory = "Indian Web Series"), page = 1) }
                            val kr = itemsOf(krDef.await())
                            val tr = itemsOf(trDef.await())
                            val ind = itemsOf(inDef.await())
                            val anyLoaded = kr.isNotEmpty() || tr.isNotEmpty() || ind.isNotEmpty()
                            _homeFeedsState.update { state ->
                                state.copy(
                                    koreanWebSeries = kr.ifEmpty { state.koreanWebSeries },
                                    turkishWebSeries = tr.ifEmpty { state.turkishWebSeries },
                                    indianWebSeries = ind.ifEmpty { state.indianWebSeries },
                                    loadedSectionFeeds = if (anyLoaded) state.loadedSectionFeeds else state.loadedSectionFeeds - key
                                )
                            }
                        }
                    }
                    EntertainmentContentType.LIVE_TV,
                    EntertainmentContentType.MOVIE,
                    EntertainmentContentType.SERIES,
                    EntertainmentContentType.ANIME -> Unit
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _homeFeedsState.update { state -> state.copy(loadedSectionFeeds = state.loadedSectionFeeds - key) }
            }
        }
    }

    fun ensureLoaded(type: EntertainmentContentType) {
        val state = stateFor(type)
        if (!state.value.hasLoadedOnce && !state.value.isLoading) {
            loadFirstPage(type, state.value.filter)
        }
    }

    fun updateFilter(type: EntertainmentContentType, newFilter: MediaFilter, debounceMs: Long = 350L) {
        val state = stateFor(type)
        val queryChanged = state.value.filter.searchQuery != newFilter.searchQuery
        state.update { it.copy(filter = newFilter) }
        debounceJobs[type]?.cancel()
        if (queryChanged && debounceMs > 0L) {
            debounceJobs[type] = viewModelScope.launch {
                delay(debounceMs)
                loadFirstPage(type, newFilter)
            }
        } else {
            loadFirstPage(type, newFilter)
        }
    }

    fun refresh(type: EntertainmentContentType) {
        loadFirstPage(type, stateFor(type).value.filter)
    }

    fun refreshAll() {
        loadFirstPage(EntertainmentContentType.MOVIE, _moviesState.value.filter)
        loadFirstPage(EntertainmentContentType.SERIES, _seriesState.value.filter)
        loadFirstPage(EntertainmentContentType.WEB_SERIES, _webSeriesState.value.filter)
        loadFirstPage(EntertainmentContentType.CARTOON, _cartoonsState.value.filter)
        loadFirstPage(EntertainmentContentType.ANIME, _animeState.value.filter)
        ensureHomeFeedsLoaded(force = true)
    }

    fun runGlobalContentAudit(
        channels: List<Channel>,
        probeTmdb: Boolean = false
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            _isRunningAudit.value = true
            try {
                val activeCatalog = (_adminItems.value.ifEmpty { liveCatalogMedia.value.ifEmpty { BundledEntertainmentCatalog.allMedia } })
                    .distinctBy { it.id }
                val report = EntertainmentDomainHelpers.generateGlobalContentAuditReport(
                    channels = channels,
                    mediaItems = activeCatalog,
                    episodesByMediaId = BundledEntertainmentCatalog.episodesByMediaId,
                    tmdbConfigured = TmdbMetadataService.isConfigured()
                )
                _globalAuditReport.value = report

                val missing = TmdbMetadataService.detectMissingCatalogContent(
                    catalogItems = activeCatalog,
                    probeRemoteTmdb = probeTmdb
                )
                _tmdbMissingReport.value = missing
                if (probeTmdb && !missing.tmdbConfigured) {
                    _feedback.value = missing.apiStatusMessage
                } else {
                    _feedback.value = "Global audit complete: ${report.totalLiveChannels} live channels, ${report.totalMediaItems} VOD titles."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _feedback.value = e.message ?: "Audit failed"
            } finally {
                _isRunningAudit.value = false
            }
        }
    }

    fun loadFirstPage(type: EntertainmentContentType, filter: MediaFilter = stateFor(type).value.filter) {
        val state = stateFor(type)
        val repo = repository
        loadJobs[type]?.cancel()
        loadMoreJobs[type]?.cancel()
        loadJobs[type] = viewModelScope.launch {
            state.update {
                it.copy(
                    isLoading = true,
                    isLoadingMore = false,
                    errorMessage = null,
                    loadMoreError = null,
                    filter = filter
                )
            }

            val archiveFilter = if (filter.sortOption == MediaSortOption.TITLE_ASC && filter.searchQuery.isBlank()) {
                filter.copy(sortOption = MediaSortOption.POPULAR)
            } else {
                filter
            }

            val (localOrDbResult, archiveResult, tmdbResult) = coroutineScope {
                val localDef = async {
                    if (repo == null) {
                        Result.success(BundledEntertainmentCatalog.query(type, filter, PAGE_SIZE))
                    } else {
                        repo.queryMediaPage(
                            contentType = type,
                            filter = filter,
                            pageSize = PAGE_SIZE,
                            lastCursor = null
                        )
                    }
                }
                val archiveDef = async {
                    archiveSearchProvider(type, archiveFilter, 1, PAGE_SIZE)
                }
                val tmdbDef = async {
                    if (TmdbMetadataService.isConfigured() && !filter.playableOnly) {
                        TmdbMetadataService.discoverFilteredMedia(type, filter, page = 1)
                    } else {
                        TmdbMetadataService.TmdbLookupResult.ApiKeyMissing
                    }
                }
                Triple(localDef.await(), archiveDef.await(), tmdbDef.await())
            }

            val localItems = localOrDbResult.getOrNull()?.items.orEmpty()
            val archivePage1 = archiveResult as? InternetArchiveVodService.ArchiveLookupResult.Success
            val archiveItems = archivePage1?.items.orEmpty()
            cacheArchiveItems(archiveItems)
            val totalArchivePages = archivePage1?.totalPages ?: 0
            val totalArchiveResults = archivePage1?.totalResults ?: 0
            val canLoadMoreArchive = archivePage1?.hasMorePages == true

            val tmdbPage1 = tmdbResult as? TmdbMetadataService.TmdbLookupResult.Success
            var tmdbItems = tmdbPage1?.items.orEmpty()
            var loadedTmdbPage = 1
            var totalTmdbPages = tmdbPage1?.effectiveMaxPage ?: 0
            var totalTmdbResults = tmdbPage1?.totalResults ?: 0

            // Pre-fetch TMDB page 2 when browsing All (not Playable Only)
            if (!filter.playableOnly && TmdbMetadataService.isConfigured() && tmdbPage1 != null && totalTmdbPages >= 2) {
                val p2Res = TmdbMetadataService.discoverFilteredMedia(type, filter, page = 2)
                val p2Success = p2Res as? TmdbMetadataService.TmdbLookupResult.Success
                if (p2Success != null && p2Success.items.isNotEmpty()) {
                    tmdbItems = (tmdbItems + p2Success.items).distinctBy { it.id }
                    loadedTmdbPage = 2
                    totalTmdbPages = maxOf(totalTmdbPages, p2Success.effectiveMaxPage)
                    totalTmdbResults = maxOf(totalTmdbResults, p2Success.totalResults)
                }
            }

            val catalogOverlayPool = (_adminItems.value + liveCatalogMedia.value + localItems).distinctBy { it.id }
            val overlaidTmdb = overlayCatalogSources(tmdbItems, catalogOverlayPool)

            val strictLocal = EntertainmentDomainHelpers.applyClientFilter(localItems, filter)
            val strictTmdb = if (filter.minRating > 0.0) {
                overlaidTmdb.filter { it.rating >= filter.minRating }
            } else {
                overlaidTmdb
            }

            val localPlayable = strictLocal.filter { isEffectivelyPlayable(it) }
            val localOther = strictLocal.filterNot { isEffectivelyPlayable(it) }
            val tmdbPlayable = strictTmdb.filter { isEffectivelyPlayable(it) }
            val tmdbOther = strictTmdb.filterNot { isEffectivelyPlayable(it) }

            val finalItems = if (filter.playableOnly) {
                (localPlayable + archiveItems + tmdbPlayable).distinctBy { it.id }
            } else {
                (localPlayable + archiveItems + tmdbPlayable + tmdbOther + localOther).distinctBy { it.id }
            }

            val tmdbError = (tmdbResult as? TmdbMetadataService.TmdbLookupResult.Error)?.message
            val archiveError = (archiveResult as? InternetArchiveVodService.ArchiveLookupResult.Error)?.message
            val repoError = localOrDbResult.exceptionOrNull()?.message
            val canLoadMoreTmdb = !filter.playableOnly && tmdbPage1 != null && loadedTmdbPage < totalTmdbPages

            state.update {
                it.copy(
                    items = finalItems,
                    isLoading = false,
                    hasMore = (localOrDbResult.getOrNull()?.hasMore == true) || canLoadMoreTmdb || canLoadMoreArchive,
                    tmdbPage = loadedTmdbPage,
                    totalTmdbPages = totalTmdbPages,
                    totalTmdbResults = totalTmdbResults,
                    hasMoreTmdb = canLoadMoreTmdb,
                    archivePage = if (archivePage1 != null) 1 else 0,
                    totalArchivePages = totalArchivePages,
                    totalArchiveResults = totalArchiveResults,
                    hasMoreArchive = canLoadMoreArchive,
                    errorMessage = if (finalItems.isEmpty()) (archiveError ?: tmdbError ?: repoError) else null,
                    loadMoreError = null,
                    hasLoadedOnce = true,
                    lastCursor = localOrDbResult.getOrNull()?.lastCursor
                )
            }
        }
    }

    fun loadNextPage(type: EntertainmentContentType) {
        val state = stateFor(type)
        val current = state.value
        val repo = repository
        if (current.isLoading || current.isLoadingMore || (!current.hasMore && !current.hasMoreTmdb && !current.hasMoreArchive)) return

        loadMoreJobs[type]?.cancel()
        loadMoreJobs[type] = viewModelScope.launch {
            state.update { it.copy(isLoadingMore = true, loadMoreError = null) }
            val nextTmdbPage = current.tmdbPage + 1
            val canRequestTmdb = !current.filter.playableOnly &&
                current.hasMoreTmdb &&
                TmdbMetadataService.isConfigured() &&
                nextTmdbPage <= TmdbMetadataService.TMDB_MAX_PAGE

            val nextArchivePage = (current.archivePage.coerceAtLeast(1)) + 1
            val canRequestArchive = current.hasMoreArchive && nextArchivePage <= 250
            val archiveFilter = if (current.filter.sortOption == MediaSortOption.TITLE_ASC && current.filter.searchQuery.isBlank()) {
                current.filter.copy(sortOption = MediaSortOption.POPULAR)
            } else {
                current.filter
            }

            val (tmdbNext, archiveNext, dbPage) = coroutineScope {
                val tmdbDef = async {
                    if (canRequestTmdb) {
                        TmdbMetadataService.discoverFilteredMedia(type, current.filter, page = nextTmdbPage)
                    } else null
                }
                val archiveDef = async {
                    if (canRequestArchive) {
                        archiveSearchProvider(type, archiveFilter, nextArchivePage, PAGE_SIZE)
                    } else null
                }
                val dbDef = async {
                    if (repo != null && current.lastCursor != null) {
                        repo.queryMediaPage(
                            contentType = type,
                            filter = current.filter,
                            pageSize = PAGE_SIZE,
                            lastCursor = current.lastCursor
                        ).getOrNull()
                    } else null
                }
                Triple(tmdbDef.await(), archiveDef.await(), dbDef.await())
            }

            val archiveSuccess = archiveNext as? InternetArchiveVodService.ArchiveLookupResult.Success
            val archiveMoreItems = archiveSuccess?.items.orEmpty()
            cacheArchiveItems(archiveMoreItems)

            val tmdbSuccess = tmdbNext as? TmdbMetadataService.TmdbLookupResult.Success
            val rawTmdbMore = tmdbSuccess?.items.orEmpty()
            val tmdbMoreItems = if (current.filter.minRating > 0.0) {
                rawTmdbMore.filter { it.rating >= current.filter.minRating }
            } else {
                rawTmdbMore
            }

            if (tmdbMoreItems.isEmpty() && archiveMoreItems.isEmpty() && dbPage?.items.isNullOrEmpty()) {
                val errMsg = (archiveNext as? InternetArchiveVodService.ArchiveLookupResult.Error)?.message
                    ?: (tmdbNext as? TmdbMetadataService.TmdbLookupResult.Error)?.message
                if (errMsg != null) {
                    state.update {
                        it.copy(
                            isLoadingMore = false,
                            hasMore = true,
                            loadMoreError = errMsg
                        )
                    }
                    return@launch
                }
            }

            val combinedNew = if (current.filter.playableOnly) {
                archiveMoreItems + dbPage?.items.orEmpty().filter { isEffectivelyPlayable(it) }
            } else {
                archiveMoreItems + tmdbMoreItems + dbPage?.items.orEmpty()
            }
            val hasMoreDb = dbPage?.hasMore == true
            val hasMoreTmdb = when {
                current.filter.playableOnly -> false
                tmdbSuccess != null -> tmdbSuccess.hasMorePages && rawTmdbMore.isNotEmpty()
                tmdbNext is TmdbMetadataService.TmdbLookupResult.Error -> current.hasMoreTmdb
                nextTmdbPage > TmdbMetadataService.TMDB_MAX_PAGE -> false
                else -> current.hasMoreTmdb && TmdbMetadataService.isConfigured()
            }
            val hasMoreArchive = when {
                archiveSuccess != null -> archiveSuccess.hasMorePages && archiveMoreItems.isNotEmpty()
                archiveNext is InternetArchiveVodService.ArchiveLookupResult.Error -> current.hasMoreArchive
                nextArchivePage > 250 -> false
                else -> current.hasMoreArchive
            }

            state.update {
                it.copy(
                    items = (it.items + combinedNew).distinctBy { item -> item.id },
                    isLoadingMore = false,
                    tmdbPage = if (tmdbSuccess != null) nextTmdbPage else it.tmdbPage,
                    totalTmdbPages = tmdbSuccess?.effectiveMaxPage ?: it.totalTmdbPages,
                    totalTmdbResults = tmdbSuccess?.totalResults?.takeIf { count -> count > 0 } ?: it.totalTmdbResults,
                    hasMoreTmdb = hasMoreTmdb,
                    archivePage = if (archiveSuccess != null) nextArchivePage else it.archivePage,
                    totalArchivePages = archiveSuccess?.totalPages ?: it.totalArchivePages,
                    totalArchiveResults = archiveSuccess?.totalResults?.takeIf { count -> count > 0 } ?: it.totalArchiveResults,
                    hasMoreArchive = hasMoreArchive,
                    hasMore = hasMoreDb || hasMoreTmdb || hasMoreArchive,
                    loadMoreError = if (combinedNew.isEmpty()) {
                        (archiveNext as? InternetArchiveVodService.ArchiveLookupResult.Error)?.message
                            ?: (tmdbNext as? TmdbMetadataService.TmdbLookupResult.Error)?.message
                    } else null,
                    lastCursor = dbPage?.lastCursor ?: it.lastCursor
                )
            }
        }
    }

    fun openMediaDetail(mediaId: String) {
        val repo = repository
        if (mediaId.isBlank()) return

        if (mediaId.startsWith("ia_")) {
            detailJob?.cancel()
            detailJob = viewModelScope.launch {
                val cachedItem = archiveItemCache[mediaId]
                    ?: _homeFeedsState.value.let { feeds ->
                        (feeds.playableMovies + feeds.playableCartoons + feeds.playableWebSeries + feeds.playableSeries)
                            .firstOrNull { it.id == mediaId }
                    }
                    ?: (_moviesState.value.items + _cartoonsState.value.items + _webSeriesState.value.items + _seriesState.value.items + _animeState.value.items)
                        .firstOrNull { it.id == mediaId }

                val contentType = cachedItem?.let {
                    EntertainmentContentType.fromRaw(it.contentType).takeIf { t -> t != EntertainmentContentType.LIVE_TV }
                } ?: EntertainmentContentType.MOVIE

                _detailState.value = MediaDetailUiState(
                    mediaId = mediaId,
                    item = cachedItem,
                    isLoading = cachedItem == null
                )

                val res = InternetArchiveVodService.fetchPlayableDetails(
                    identifier = mediaId,
                    contentType = contentType,
                    fallbackItem = cachedItem
                )
                val resolvedItem = res.item
                if (resolvedItem == null) {
                    _detailState.value = MediaDetailUiState(
                        mediaId = mediaId,
                        isLoading = false,
                        errorMessage = res.errorMessage ?: "Unable to load video stream details."
                    )
                    return@launch
                }
                archiveItemCache[mediaId] = resolvedItem
                if (repo != null && currentUserId.isNotBlank()) {
                    runCatching { repo.recordRecentlyViewed(currentUserId, resolvedItem) }
                }
                val relatedPool = when (contentType) {
                    EntertainmentContentType.CARTOON, EntertainmentContentType.ANIME -> _homeFeedsState.value.playableCartoons
                    EntertainmentContentType.WEB_SERIES -> _homeFeedsState.value.playableWebSeries
                    EntertainmentContentType.SERIES -> _homeFeedsState.value.playableSeries
                    else -> _homeFeedsState.value.playableMovies
                }.filter { it.id != mediaId }.take(10)

                _detailState.value = MediaDetailUiState(
                    mediaId = mediaId,
                    item = resolvedItem,
                    releaseDate = res.releaseDate.ifBlank { if (resolvedItem.releaseYear > 0) "${resolvedItem.releaseYear}" else "" },
                    crewMembers = listOfNotNull(resolvedItem.director.takeIf { it.isNotBlank() }?.let { "$it • Creator" }),
                    seasons = res.seasons,
                    episodes = res.episodes,
                    relatedItems = relatedPool,
                    recommendedItems = emptyList(),
                    isLoading = false,
                    errorMessage = if (res.item.authorizedPlaybackSource.isBlank() && res.episodes.isEmpty()) res.errorMessage else null
                )
            }
            return
        }

        if (mediaId.startsWith("tmdb_")) {
            val parsed = parseTmdbCompositeId(mediaId)
            if (parsed != null) {
                detailJob?.cancel()
                detailJob = viewModelScope.launch {
                    _detailState.value = MediaDetailUiState(mediaId = mediaId, isLoading = true)
                    coroutineScope {
                        val tmdbDef = async {
                            TmdbMetadataService.fetchTitleDetails(
                                tmdbId = parsed.tmdbId,
                                contentType = parsed.contentType,
                                isTvOverride = parsed.isTvOverride
                            )
                        }
                        val cloudItemDef = async {
                            if (repo != null) runCatching { repo.getMediaById(mediaId).getOrNull() }.getOrNull()
                            else null
                        }
                        val cloudSeasonsDef = async {
                            if (repo != null) runCatching { repo.fetchSeasons(mediaId).getOrDefault(emptyList()) }.getOrDefault(emptyList())
                            else emptyList()
                        }
                        val cloudEpisodesDef = async {
                            if (repo != null) runCatching { repo.fetchEpisodes(mediaId).getOrDefault(emptyList()) }.getOrDefault(emptyList())
                            else emptyList()
                        }
                        val res = tmdbDef.await()
                        val cloudOverride = cloudItemDef.await()
                            ?: (_adminItems.value + liveCatalogMedia.value).firstOrNull { it.id == mediaId || (parsed.tmdbId > 0L && it.tmdbId == parsed.tmdbId) }
                        val cloudSeasons = cloudSeasonsDef.await()
                        val cloudEpisodes = cloudEpisodesDef.await()

                        if (res.item == null) {
                            if (cloudOverride != null) {
                                _detailState.value = MediaDetailUiState(
                                    mediaId = mediaId,
                                    item = cloudOverride,
                                    releaseDate = if (cloudOverride.releaseYear > 0) "${cloudOverride.releaseYear}" else "",
                                    seasons = cloudSeasons,
                                    episodes = cloudEpisodes,
                                    isLoading = false
                                )
                            } else {
                                _detailState.value = MediaDetailUiState(
                                    mediaId = mediaId,
                                    isLoading = false,
                                    errorMessage = res.errorMessage ?: "Unable to load TMDB title details."
                                )
                            }
                        } else {
                            val mergedItem = mergeTmdbWithCloudOverride(res.item, cloudOverride)
                            val mergedSeasons = (res.seasons + cloudSeasons).distinctBy { it.seasonNumber }
                            val mergedEpisodes = mergeTmdbEpisodesWithCloudOverrides(res.episodes, cloudEpisodes)
                            if (repo != null && currentUserId.isNotBlank()) {
                                runCatching { repo.recordRecentlyViewed(currentUserId, mergedItem) }
                            }
                            _detailState.value = MediaDetailUiState(
                                mediaId = mediaId,
                                item = mergedItem,
                                releaseDate = res.releaseDate,
                                crewMembers = res.crewMembers,
                                seasons = mergedSeasons,
                                episodes = mergedEpisodes,
                                relatedItems = res.similarItems,
                                recommendedItems = res.recommendedItems,
                                isLoading = false
                            )
                        }
                    }
                }
                return
            }
        }

        if (repo == null) {
            detailJob?.cancel()
            val item = BundledEntertainmentCatalog.getMediaById(mediaId)
            if (item == null) {
                _detailState.value = MediaDetailUiState(mediaId = mediaId, errorMessage = "Content not found or archived.")
                return
            }
            val seasons = BundledEntertainmentCatalog.getSeasons(mediaId)
            val episodes = BundledEntertainmentCatalog.getEpisodes(mediaId)
            val related = EntertainmentDomainHelpers.computeRelatedMedia(item, BundledEntertainmentCatalog.allMedia, 10)
            _detailState.value = MediaDetailUiState(
                mediaId = mediaId,
                item = item,
                releaseDate = if (item.releaseYear > 0) "${item.releaseYear}" else "",
                crewMembers = listOfNotNull(item.director.takeIf { it.isNotBlank() }?.let { "$it • Director" }),
                seasons = seasons,
                episodes = episodes,
                relatedItems = related,
                recommendedItems = related.reversed(),
                isLoading = false
            )
            return
        }
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            _detailState.value = MediaDetailUiState(mediaId = mediaId, isLoading = true)
            val itemResult = repo.getMediaById(mediaId)
            itemResult.onSuccess { item ->
                if (item == null) {
                    _detailState.value = MediaDetailUiState(mediaId = mediaId, errorMessage = "Content not found or archived.")
                    return@onSuccess
                }
                if (currentUserId.isNotBlank()) {
                    repo.recordRecentlyViewed(currentUserId, item)
                }
                val seasons = repo.fetchSeasons(mediaId).getOrDefault(emptyList())
                val episodes = repo.fetchEpisodes(mediaId).getOrDefault(emptyList())
                val related = repo.fetchRelatedMedia(item).getOrDefault(emptyList())
                _detailState.value = MediaDetailUiState(
                    mediaId = mediaId,
                    item = item,
                    releaseDate = if (item.releaseYear > 0) "${item.releaseYear}" else "",
                    crewMembers = listOfNotNull(item.director.takeIf { it.isNotBlank() }?.let { "$it • Director" }),
                    seasons = seasons,
                    episodes = episodes,
                    relatedItems = related,
                    recommendedItems = related.reversed(),
                    isLoading = false
                )
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _detailState.value = MediaDetailUiState(
                    mediaId = mediaId,
                    isLoading = false,
                    errorMessage = err.message ?: "Unable to load content details"
                )
            }
        }
    }

    fun selectTmdbSeason(mediaId: String, seasonNumber: Int) {
        if (!mediaId.startsWith("tmdb_")) return
        val parsed = parseTmdbCompositeId(mediaId) ?: return
        val tmdbId = parsed.tmdbId
        val alreadyLoaded = _detailState.value.episodes.any { it.seasonNumber == seasonNumber }
        if (alreadyLoaded) return

        val repo = repository
        viewModelScope.launch {
            _detailState.update { it.copy(isLoadingSeasonEpisodes = true) }
            val fetched = TmdbMetadataService.fetchTvSeasonEpisodes(
                tmdbId = tmdbId,
                seasonNumber = seasonNumber,
                seriesContentId = mediaId
            )
            val cloudEps = if (repo != null) {
                runCatching { repo.fetchEpisodes(mediaId, "tmdb_s$seasonNumber").getOrDefault(emptyList()) }
                    .getOrDefault(emptyList()) +
                    runCatching { repo.fetchEpisodes(mediaId, "s$seasonNumber").getOrDefault(emptyList()) }
                        .getOrDefault(emptyList())
            } else emptyList()
            val merged = mergeTmdbEpisodesWithCloudOverrides(fetched, cloudEps.distinctBy { it.id })
            _detailState.update { state ->
                state.copy(
                    episodes = (state.episodes + merged).distinctBy { it.id },
                    isLoadingSeasonEpisodes = false
                )
            }
        }
    }

    internal data class ParsedTmdbId(
        val contentType: EntertainmentContentType,
        val tmdbId: Long,
        val isTvOverride: Boolean? = null
    )

    internal fun parseTmdbCompositeId(mediaId: String): ParsedTmdbId? {
        val raw = mediaId.removePrefix("tmdb_")
        val lastUnderscore = raw.lastIndexOf('_')
        if (lastUnderscore <= 0) return null
        val typePart = raw.substring(0, lastUnderscore)
        val idNum = raw.substring(lastUnderscore + 1).toLongOrNull() ?: return null
        return when {
            typePart.equals("cartoon_tv", ignoreCase = true) ->
                ParsedTmdbId(EntertainmentContentType.CARTOON, idNum, isTvOverride = true)
            typePart.equals("anime_movie", ignoreCase = true) ->
                ParsedTmdbId(EntertainmentContentType.ANIME, idNum, isTvOverride = false)
            else ->
                ParsedTmdbId(EntertainmentContentType.fromRaw(typePart), idNum, isTvOverride = null)
        }
    }

    fun toggleWatchlist(item: EntertainmentMediaItem) {
        val repo = repository ?: run {
            _feedback.value = "Sign in with Google to save items to your Watchlist."
            return
        }
        if (currentUserId.isBlank()) {
            _feedback.value = "Sign in with Google to save items to your Watchlist."
            return
        }
        val exists = watchlist.value.any { it.mediaId == item.id }
        viewModelScope.launch {
            val res = if (exists) repo.removeFromWatchlist(currentUserId, item.id) else repo.addToWatchlist(currentUserId, item)
            res.onSuccess {
                _feedback.value = if (exists) "Removed from Watchlist" else "Added to Watchlist"
            }.onFailure {
                _feedback.value = it.message ?: "Watchlist update failed"
            }
        }
    }

    fun saveProgress(
        mediaId: String,
        contentType: String,
        title: String,
        posterUrl: String,
        playbackUrl: String,
        episode: MediaEpisode?,
        positionMs: Long,
        durationMs: Long,
        playbackMode: VodPlaybackMode = VodPlaybackMode.FULL
    ) {
        if (playbackMode == VodPlaybackMode.TRAILER) return
        if (mediaId.isBlank()) return
        val progressId = if (episode != null) "${mediaId}__${episode.id}".take(128) else mediaId
        val completed = durationMs > 0L && positionMs >= (durationMs * 92L / 100L)
        val entry = MediaPlaybackProgress(
            id = progressId,
            progressId = progressId,
            mediaId = mediaId,
            contentType = contentType,
            episodeId = episode?.id.orEmpty(),
            seasonNumber = episode?.seasonNumber ?: 0,
            episodeNumber = episode?.episodeNumber ?: 0,
            title = title,
            episodeTitle = episode?.episodeTitle.orEmpty(),
            posterUrl = posterUrl,
            playbackUrl = playbackUrl,
            positionMs = positionMs.coerceAtLeast(0L),
            durationMs = durationMs.coerceAtLeast(0L),
            completed = completed
        )
        val repo = repository
        if (repo != null && currentUserId.isNotBlank()) {
            viewModelScope.launch {
                repo.savePlaybackProgress(currentUserId, entry)
            }
        } else {
            localProgressStore.upsert(entry)
        }
    }

    fun progressFor(mediaId: String, episodeId: String = ""): MediaPlaybackProgress? {
        val targetId = if (episodeId.isNotBlank()) "${mediaId}__$episodeId".take(128) else mediaId
        return playbackProgress.value.firstOrNull { it.progressId == targetId || it.id == targetId }
    }

    fun clearRecentlyViewed() {
        val repo = repository ?: return
        if (currentUserId.isBlank()) return
        viewModelScope.launch {
            repo.clearRecentlyViewed(currentUserId)
                .onSuccess { _feedback.value = "Recently viewed cleared" }
                .onFailure { _feedback.value = it.message ?: "Unable to clear recently viewed" }
        }
    }

    // ---- Admin Media Management ----

    fun loadAdminCatalog() {
        val repo = repository ?: return
        viewModelScope.launch {
            _adminBusy.value = true
            repo.fetchAllMediaForAdmin(limit = 200)
                .onSuccess { list ->
                    _adminItems.value = list
                    _adminQuality.value = EntertainmentDomainHelpers.computeQualitySummary(list)
                    _adminDuplicates.value = EntertainmentDomainHelpers.detectDuplicates(list)
                }
                .onFailure { err ->
                    if (err is CancellationException) throw err
                    _feedback.value = err.message ?: "Unable to load media catalog"
                }
            _adminBusy.value = false
        }
    }

    fun saveAdminMedia(item: EntertainmentMediaItem, allowDuplicate: Boolean = false, onDone: (Boolean) -> Unit = {}) {
        val repo = repository ?: return
        viewModelScope.launch {
            _adminBusy.value = true
            repo.saveMediaItem(item, allowDuplicate = allowDuplicate)
                .onSuccess {
                    _feedback.value = "Saved ${item.displayTitle}"
                    loadAdminCatalog()
                    EntertainmentContentType.fromRaw(item.contentType).let { t ->
                        if (t != EntertainmentContentType.LIVE_TV) refresh(t)
                    }
                    onDone(true)
                }
                .onFailure { err ->
                    _feedback.value = err.message ?: "Save failed"
                    onDone(false)
                }
            _adminBusy.value = false
        }
    }

    fun updateAdminReviewStatus(mediaId: String, status: MediaReviewStatus, archived: Boolean) {
        val repo = repository ?: return
        viewModelScope.launch {
            _adminBusy.value = true
            repo.updateReviewStatus(mediaId, status, archived)
                .onSuccess {
                    _feedback.value = "Updated status to ${status.label}"
                    loadAdminCatalog()
                }
                .onFailure { _feedback.value = it.message ?: "Status update failed" }
            _adminBusy.value = false
        }
    }

    fun checkDeleteDependencies(mediaId: String, onResult: (MediaDeleteDependencyReport?) -> Unit) {
        val repo = repository ?: return
        viewModelScope.launch {
            repo.checkDeleteDependencies(mediaId, currentUserId.takeIf { it.isNotBlank() })
                .onSuccess(onResult)
                .onFailure {
                    _feedback.value = it.message ?: "Unable to inspect dependencies"
                    onResult(null)
                }
        }
    }

    fun deleteAdminMedia(mediaId: String) {
        val repo = repository ?: return
        viewModelScope.launch {
            _adminBusy.value = true
            repo.deleteMediaItem(mediaId)
                .onSuccess {
                    _feedback.value = "Deleted media item"
                    loadAdminCatalog()
                }
                .onFailure { _feedback.value = it.message ?: "Delete failed" }
            _adminBusy.value = false
        }
    }

    fun saveAdminSeason(season: MediaSeason, onDone: (Boolean) -> Unit = {}) {
        val repo = repository ?: return
        viewModelScope.launch {
            _adminBusy.value = true
            repo.saveSeason(season)
                .onSuccess {
                    _feedback.value = "Saved Season ${season.seasonNumber}"
                    if (_detailState.value.mediaId == season.seriesContentId) {
                        openMediaDetail(season.seriesContentId)
                    }
                    loadAdminCatalog()
                    onDone(true)
                }
                .onFailure {
                    _feedback.value = it.message ?: "Season save failed"
                    onDone(false)
                }
            _adminBusy.value = false
        }
    }

    fun saveAdminEpisode(episode: MediaEpisode, onDone: (Boolean) -> Unit = {}) {
        saveAdminEpisodeWithParent(episode, parentSeries = null, onDone = onDone)
    }

    fun saveAdminEpisodeWithParent(
        episode: MediaEpisode,
        parentSeries: EntertainmentMediaItem?,
        onDone: (Boolean) -> Unit = {}
    ) {
        val repo = repository ?: return
        viewModelScope.launch {
            _adminBusy.value = true
            if (parentSeries != null && parentSeries.id.startsWith("tmdb_")) {
                val existingParent = runCatching { repo.getMediaById(parentSeries.id).getOrNull() }.getOrNull()
                if (existingParent == null) {
                    repo.saveMediaItem(
                        parentSeries.copy(
                            mediaForm = "episodic",
                            reviewStatus = MediaReviewStatus.APPROVED.value
                        ),
                        allowDuplicate = true
                    )
                }
            }
            repo.saveEpisode(episode)
                .onSuccess {
                    _feedback.value = "Saved S${episode.seasonNumber}E${episode.episodeNumber}"
                    loadAdminSeriesEpisodes(episode.seriesContentId)
                    if (_detailState.value.mediaId == episode.seriesContentId) {
                        openMediaDetail(episode.seriesContentId)
                    }
                    loadAdminCatalog()
                    onDone(true)
                }
                .onFailure {
                    _feedback.value = it.message ?: "Episode save failed"
                    onDone(false)
                }
            _adminBusy.value = false
        }
    }

    fun loadAdminSeriesEpisodes(seriesId: String) {
        val repo = repository ?: return
        if (seriesId.isBlank()) return
        viewModelScope.launch {
            val dbEps = repo.fetchEpisodes(seriesId).getOrDefault(emptyList())
            val merged = if (seriesId.startsWith("tmdb_")) {
                val parsed = parseTmdbCompositeId(seriesId)
                val tmdbS1 = if (parsed != null) {
                    TmdbMetadataService.fetchTvSeasonEpisodes(parsed.tmdbId, 1, seriesId)
                } else emptyList()
                mergeTmdbEpisodesWithCloudOverrides(tmdbS1, dbEps)
            } else {
                dbEps
            }
            _adminSeriesEpisodes.value = merged
        }
    }

    fun verifyAdminPlaybackUrl(rawUrl: String) {
        viewModelScope.launch {
            _verifyingUrl.value = true
            val result = repository?.verifyPlaybackSource(rawUrl) ?: VodSourceVerifier.verifyUrl(rawUrl)
            _urlVerificationResult.value = result
            _verifyingUrl.value = false
        }
    }

    fun clearUrlVerification() {
        _urlVerificationResult.value = null
    }

    fun bindPlaybackSourceToMedia(
        item: EntertainmentMediaItem,
        primaryUrl: String,
        backupUrls: List<String>,
        downloadAllowed: Boolean = item.downloadAllowed,
        onDone: (Boolean) -> Unit = {}
    ) {
        val repo = repository ?: return
        val cleanPrimary = primaryUrl.trim()
        val cleanBackups = backupUrls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val updated = item.copy(
            authorizedPlaybackSource = cleanPrimary,
            backupPlaybackSources = cleanBackups,
            downloadAllowed = downloadAllowed,
            reviewStatus = if (cleanPrimary.isNotBlank() || cleanBackups.isNotEmpty()) MediaReviewStatus.APPROVED.value else item.reviewStatus,
            availabilityStatus = EntertainmentDomainHelpers.computeAvailability(
                item.copy(
                    authorizedPlaybackSource = cleanPrimary,
                    backupPlaybackSources = cleanBackups,
                    availabilityStatus = ContentAvailabilityStatus.AVAILABLE.value
                )
            ).value
        )
        viewModelScope.launch {
            _adminBusy.value = true
            repo.saveMediaItem(updated, allowDuplicate = true)
                .onSuccess {
                    _feedback.value = "Updated playback source(s) for ${item.displayTitle}"
                    loadAdminCatalog()
                    if (_detailState.value.mediaId == item.id) {
                        openMediaDetail(item.id)
                    }
                    EntertainmentContentType.fromRaw(item.contentType).let { t ->
                        if (t != EntertainmentContentType.LIVE_TV) refresh(t)
                    }
                    onDone(true)
                }
                .onFailure { err ->
                    _feedback.value = err.message ?: "Failed to save playback source"
                    onDone(false)
                }
            _adminBusy.value = false
        }
    }

    fun removeInvalidMediaSource(item: EntertainmentMediaItem, onDone: (Boolean) -> Unit = {}) {
        val repo = repository ?: return
        viewModelScope.launch {
            _adminBusy.value = true
            repo.removeInvalidMediaSource(item.id)
                .onSuccess {
                    _feedback.value = "Removed invalid playback source from ${item.displayTitle}"
                    loadAdminCatalog()
                    if (_detailState.value.mediaId == item.id) {
                        openMediaDetail(item.id)
                    }
                    onDone(true)
                }
                .onFailure { err ->
                    _feedback.value = err.message ?: "Unable to remove invalid source"
                    onDone(false)
                }
            _adminBusy.value = false
        }
    }

    fun removeInvalidEpisodeSource(mediaId: String, episodeId: String, onDone: (Boolean) -> Unit = {}) {
        val repo = repository ?: return
        viewModelScope.launch {
            _adminBusy.value = true
            repo.removeInvalidEpisodeSource(mediaId, episodeId)
                .onSuccess {
                    _feedback.value = "Removed invalid episode playback source"
                    loadAdminSeriesEpisodes(mediaId)
                    if (_detailState.value.mediaId == mediaId) {
                        openMediaDetail(mediaId)
                    }
                    loadAdminCatalog()
                    onDone(true)
                }
                .onFailure { err ->
                    _feedback.value = err.message ?: "Unable to remove episode source"
                    onDone(false)
                }
            _adminBusy.value = false
        }
    }

    internal fun overlayCatalogSources(
        tmdbItems: List<EntertainmentMediaItem>,
        catalogPool: List<EntertainmentMediaItem>
    ): List<EntertainmentMediaItem> {
        if (catalogPool.isEmpty() || tmdbItems.isEmpty()) return tmdbItems
        val byId = catalogPool.associateBy { it.id }
        val byTmdbId = catalogPool.filter { it.tmdbId > 0L }.associateBy { "${it.contentType}_${it.tmdbId}" }
        return tmdbItems.map { item ->
            val match = byId[item.id] ?: item.tmdbId.takeIf { it > 0L }?.let { byTmdbId["${item.contentType}_$it"] }
            mergeTmdbWithCloudOverride(item, match)
        }
    }

    internal fun mergeTmdbWithCloudOverride(
        tmdbItem: EntertainmentMediaItem,
        cloudOverride: EntertainmentMediaItem?
    ): EntertainmentMediaItem {
        if (cloudOverride == null || cloudOverride.archived) return tmdbItem
        val mergedPrimary = cloudOverride.authorizedPlaybackSource.ifBlank { tmdbItem.authorizedPlaybackSource }
        val mergedBackups = (cloudOverride.backupPlaybackSources + tmdbItem.backupPlaybackSources)
            .map { it.trim() }
            .filter { EntertainmentDomainHelpers.isSafePlaybackUrl(it) }
            .distinct()
        val candidate = tmdbItem.copy(
            authorizedPlaybackSource = mergedPrimary,
            backupPlaybackSources = mergedBackups,
            downloadAllowed = cloudOverride.downloadAllowed,
            drmProtected = cloudOverride.drmProtected,
            drmScheme = cloudOverride.drmScheme,
            providerId = cloudOverride.providerId.ifBlank { tmdbItem.providerId },
            availableAudioTracks = cloudOverride.availableAudioTracks.ifEmpty { tmdbItem.availableAudioTracks },
            availableSubtitles = cloudOverride.availableSubtitles.ifEmpty { tmdbItem.availableSubtitles },
            availableResolutions = cloudOverride.availableResolutions.ifEmpty { tmdbItem.availableResolutions },
            trailerUrl = cloudOverride.trailerUrl.ifBlank { tmdbItem.trailerUrl },
            episodesCount = maxOf(tmdbItem.episodesCount, cloudOverride.episodesCount),
            seasonsCount = maxOf(tmdbItem.seasonsCount, cloudOverride.seasonsCount),
            availabilityStatus = cloudOverride.availabilityStatus,
            reviewStatus = cloudOverride.reviewStatus
        )
        val recomputed = EntertainmentDomainHelpers.computeAvailability(candidate).value
        return candidate.copy(availabilityStatus = recomputed)
    }

    internal fun mergeTmdbEpisodesWithCloudOverrides(
        tmdbEpisodes: List<MediaEpisode>,
        cloudEpisodes: List<MediaEpisode>
    ): List<MediaEpisode> {
        if (cloudEpisodes.isEmpty()) return tmdbEpisodes
        val byId = cloudEpisodes.associateBy { it.id }
        val bySeasonEp = cloudEpisodes.associateBy { it.seasonNumber to it.episodeNumber }
        val matchedCloudIds = mutableSetOf<String>()

        val mergedTmdb = tmdbEpisodes.map { ep ->
            val cloud = byId[ep.id] ?: bySeasonEp[ep.seasonNumber to ep.episodeNumber]
            if (cloud != null) {
                matchedCloudIds += cloud.id
                val primary = cloud.playbackUrl.ifBlank { ep.playbackUrl }
                val backups = (cloud.backupPlaybackSources + ep.backupPlaybackSources)
                    .map { it.trim() }
                    .filter { EntertainmentDomainHelpers.isSafePlaybackUrl(it) }
                    .distinct()
                val updated = ep.copy(
                    episodeTitle = cloud.episodeTitle.ifBlank { ep.episodeTitle },
                    playbackUrl = primary,
                    backupPlaybackSources = backups,
                    thumbnailUrl = cloud.thumbnailUrl.ifBlank { ep.thumbnailUrl },
                    description = cloud.description.ifBlank { ep.description },
                    durationMinutes = if (cloud.durationMinutes > 0) cloud.durationMinutes else ep.durationMinutes,
                    availabilityStatus = cloud.availabilityStatus
                )
                updated.copy(availabilityStatus = EntertainmentDomainHelpers.computeEpisodeAvailability(updated).value)
            } else ep
        }
        val extraCloud = cloudEpisodes.filterNot { it.id in matchedCloudIds }
        return (mergedTmdb + extraCloud)
            .distinctBy { it.seasonNumber to it.episodeNumber }
            .sortedWith(compareBy<MediaEpisode> { it.seasonNumber }.thenBy { it.episodeNumber })
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    companion object {
        const val PAGE_SIZE = 20
    }
}
