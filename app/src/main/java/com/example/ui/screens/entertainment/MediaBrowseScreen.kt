package com.example.ui.screens.entertainment

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AnimeSubCategories
import com.example.data.model.CartoonCategories
import com.example.data.model.ContentAvailabilityStatus
import com.example.data.model.EntertainmentContentType
import com.example.data.model.EntertainmentMediaItem
import com.example.data.model.MediaFilter
import com.example.data.model.MediaPlaybackProgress
import com.example.data.model.MediaWatchlistItem
import com.example.data.model.MovieCategories
import com.example.data.model.TvGenres
import com.example.data.model.TvSeriesCategories
import com.example.data.model.WebSeriesCategories
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.SoftPurple
import com.example.ui.viewmodel.HomeEntertainmentFeedsState
import com.example.ui.viewmodel.MediaPagedUiState

import com.example.data.network.TmdbMetadataService
import java.text.NumberFormat
import java.util.Locale

private val MOVIE_FEED_PRESETS = listOf(
    "ALL" to "All Movies",
    "Trending Movies" to "Trending Movies",
    "Popular Movies" to "Popular Movies",
    "Top Rated Movies" to "Top Rated Movies",
    "Now Playing Movies" to "Now Playing Movies",
    "Upcoming Movies" to "Upcoming Movies",
    "Latest Releases" to "Latest Releases"
)

private fun formatCatalogCount(count: Int): String =
    NumberFormat.getIntegerInstance(Locale.US).format(count)

@Composable
fun MoviesScreen(
    state: MediaPagedUiState,
    watchlist: List<MediaWatchlistItem>,
    continueWatching: List<MediaPlaybackProgress>,
    homeFeeds: HomeEntertainmentFeedsState = HomeEntertainmentFeedsState(),
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onEnsureSectionFeeds: () -> Unit = {},
    onUpdateFilter: (MediaFilter) -> Unit,
    onLoadNextPage: () -> Unit,
    onRefresh: () -> Unit,
    onOpenMediaDetail: (String) -> Unit,
    onResumeVod: (MediaPlaybackProgress) -> Unit,
    onOpenWatchlist: () -> Unit
) {
    MediaBrowseScreen(
        contentType = EntertainmentContentType.MOVIE,
        title = "Movies",
        accent = LivePulseRed,
        state = state,
        watchlist = watchlist,
        continueWatching = continueWatching,
        homeFeeds = homeFeeds,
        onBack = onBack,
        onEnsureLoaded = onEnsureLoaded,
        onEnsureSectionFeeds = onEnsureSectionFeeds,
        onUpdateFilter = onUpdateFilter,
        onLoadNextPage = onLoadNextPage,
        onRefresh = onRefresh,
        onOpenMediaDetail = onOpenMediaDetail,
        onResumeVod = onResumeVod,
        onOpenWatchlist = onOpenWatchlist
    )
}

@Composable
fun CartoonsScreen(
    state: MediaPagedUiState,
    watchlist: List<MediaWatchlistItem>,
    continueWatching: List<MediaPlaybackProgress>,
    homeFeeds: HomeEntertainmentFeedsState = HomeEntertainmentFeedsState(),
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onEnsureSectionFeeds: () -> Unit = {},
    onUpdateFilter: (MediaFilter) -> Unit,
    onLoadNextPage: () -> Unit,
    onRefresh: () -> Unit,
    onOpenMediaDetail: (String) -> Unit,
    onResumeVod: (MediaPlaybackProgress) -> Unit,
    onOpenWatchlist: () -> Unit
) {
    MediaBrowseScreen(
        contentType = EntertainmentContentType.CARTOON,
        title = "Cartoons",
        accent = ElectricBlueBright,
        state = state,
        watchlist = watchlist,
        continueWatching = continueWatching,
        homeFeeds = homeFeeds,
        onBack = onBack,
        onEnsureLoaded = onEnsureLoaded,
        onEnsureSectionFeeds = onEnsureSectionFeeds,
        onUpdateFilter = onUpdateFilter,
        onLoadNextPage = onLoadNextPage,
        onRefresh = onRefresh,
        onOpenMediaDetail = onOpenMediaDetail,
        onResumeVod = onResumeVod,
        onOpenWatchlist = onOpenWatchlist
    )
}

@Composable
fun WebSeriesScreen(
    state: MediaPagedUiState,
    watchlist: List<MediaWatchlistItem>,
    continueWatching: List<MediaPlaybackProgress>,
    homeFeeds: HomeEntertainmentFeedsState = HomeEntertainmentFeedsState(),
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onEnsureSectionFeeds: () -> Unit = {},
    onUpdateFilter: (MediaFilter) -> Unit,
    onLoadNextPage: () -> Unit,
    onRefresh: () -> Unit,
    onOpenMediaDetail: (String) -> Unit,
    onResumeVod: (MediaPlaybackProgress) -> Unit,
    onOpenWatchlist: () -> Unit
) {
    MediaBrowseScreen(
        contentType = EntertainmentContentType.WEB_SERIES,
        title = "Web Series",
        accent = SoftPurple,
        state = state,
        watchlist = watchlist,
        continueWatching = continueWatching,
        homeFeeds = homeFeeds,
        onBack = onBack,
        onEnsureLoaded = onEnsureLoaded,
        onEnsureSectionFeeds = onEnsureSectionFeeds,
        onUpdateFilter = onUpdateFilter,
        onLoadNextPage = onLoadNextPage,
        onRefresh = onRefresh,
        onOpenMediaDetail = onOpenMediaDetail,
        onResumeVod = onResumeVod,
        onOpenWatchlist = onOpenWatchlist
    )
}

@Composable
fun TvSeriesScreen(
    state: MediaPagedUiState,
    watchlist: List<MediaWatchlistItem>,
    continueWatching: List<MediaPlaybackProgress>,
    homeFeeds: HomeEntertainmentFeedsState = HomeEntertainmentFeedsState(),
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onEnsureSectionFeeds: () -> Unit = {},
    onUpdateFilter: (MediaFilter) -> Unit,
    onLoadNextPage: () -> Unit,
    onRefresh: () -> Unit,
    onOpenMediaDetail: (String) -> Unit,
    onResumeVod: (MediaPlaybackProgress) -> Unit,
    onOpenWatchlist: () -> Unit
) {
    MediaBrowseScreen(
        contentType = EntertainmentContentType.SERIES,
        title = "TV Series",
        accent = EmeraldOnline,
        state = state,
        watchlist = watchlist,
        continueWatching = continueWatching,
        homeFeeds = homeFeeds,
        onBack = onBack,
        onEnsureLoaded = onEnsureLoaded,
        onEnsureSectionFeeds = onEnsureSectionFeeds,
        onUpdateFilter = onUpdateFilter,
        onLoadNextPage = onLoadNextPage,
        onRefresh = onRefresh,
        onOpenMediaDetail = onOpenMediaDetail,
        onResumeVod = onResumeVod,
        onOpenWatchlist = onOpenWatchlist
    )
}

@Composable
fun SeriesScreen(
    state: MediaPagedUiState,
    watchlist: List<MediaWatchlistItem>,
    continueWatching: List<MediaPlaybackProgress>,
    homeFeeds: HomeEntertainmentFeedsState = HomeEntertainmentFeedsState(),
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onEnsureSectionFeeds: () -> Unit = {},
    onUpdateFilter: (MediaFilter) -> Unit,
    onLoadNextPage: () -> Unit,
    onRefresh: () -> Unit,
    onOpenMediaDetail: (String) -> Unit,
    onResumeVod: (MediaPlaybackProgress) -> Unit,
    onOpenWatchlist: () -> Unit
) {
    TvSeriesScreen(
        state = state,
        watchlist = watchlist,
        continueWatching = continueWatching,
        homeFeeds = homeFeeds,
        onBack = onBack,
        onEnsureLoaded = onEnsureLoaded,
        onEnsureSectionFeeds = onEnsureSectionFeeds,
        onUpdateFilter = onUpdateFilter,
        onLoadNextPage = onLoadNextPage,
        onRefresh = onRefresh,
        onOpenMediaDetail = onOpenMediaDetail,
        onResumeVod = onResumeVod,
        onOpenWatchlist = onOpenWatchlist
    )
}

@Composable
fun AnimeScreen(
    state: MediaPagedUiState,
    watchlist: List<MediaWatchlistItem>,
    continueWatching: List<MediaPlaybackProgress>,
    homeFeeds: HomeEntertainmentFeedsState = HomeEntertainmentFeedsState(),
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onEnsureSectionFeeds: () -> Unit = {},
    onUpdateFilter: (MediaFilter) -> Unit,
    onLoadNextPage: () -> Unit,
    onRefresh: () -> Unit,
    onOpenMediaDetail: (String) -> Unit,
    onResumeVod: (MediaPlaybackProgress) -> Unit,
    onOpenWatchlist: () -> Unit
) {
    MediaBrowseScreen(
        contentType = EntertainmentContentType.ANIME,
        title = "Anime",
        accent = SoftPurple,
        state = state,
        watchlist = watchlist,
        continueWatching = continueWatching,
        homeFeeds = homeFeeds,
        onBack = onBack,
        onEnsureLoaded = onEnsureLoaded,
        onEnsureSectionFeeds = onEnsureSectionFeeds,
        onUpdateFilter = onUpdateFilter,
        onLoadNextPage = onLoadNextPage,
        onRefresh = onRefresh,
        onOpenMediaDetail = onOpenMediaDetail,
        onResumeVod = onResumeVod,
        onOpenWatchlist = onOpenWatchlist
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaBrowseScreen(
    contentType: EntertainmentContentType,
    title: String,
    accent: Color,
    state: MediaPagedUiState,
    watchlist: List<MediaWatchlistItem>,
    continueWatching: List<MediaPlaybackProgress>,
    homeFeeds: HomeEntertainmentFeedsState,
    onBack: () -> Unit,
    onEnsureLoaded: () -> Unit,
    onEnsureSectionFeeds: () -> Unit,
    onUpdateFilter: (MediaFilter) -> Unit,
    onLoadNextPage: () -> Unit,
    onRefresh: () -> Unit,
    onOpenMediaDetail: (String) -> Unit,
    onResumeVod: (MediaPlaybackProgress) -> Unit,
    onOpenWatchlist: () -> Unit
) {
    LaunchedEffect(contentType) {
        onEnsureLoaded()
        onEnsureSectionFeeds()
    }

    val typeWatchlist = remember(watchlist, contentType) {
        watchlist.filter {
            it.contentType.equals(contentType.value, ignoreCase = true) ||
                (contentType == EntertainmentContentType.WEB_SERIES && it.contentType.equals("series", ignoreCase = true))
        }
    }
    val typeContinue = remember(continueWatching, contentType) {
        continueWatching.filter {
            !it.completed && (
                it.contentType.equals(contentType.value, ignoreCase = true) ||
                    (contentType == EntertainmentContentType.WEB_SERIES && it.contentType.equals("series", ignoreCase = true))
                )
        }
    }

    var showFilterSheet by remember { mutableStateOf(false) }

    val activeFilterCount = remember(state.filter) {
        listOf(
            state.filter.country != "ALL",
            state.filter.language != "ALL",
            state.filter.genre != "ALL",
            state.filter.subCategory != "ALL",
            state.filter.releaseYear > 0,
            state.filter.minRating > 0.0,
            state.filter.availability != "ALL",
            state.filter.playableOnly
        ).count { it }
    }

    val isDefaultView = remember(state.filter) {
        state.filter.searchQuery.isBlank() &&
            state.filter.country == "ALL" &&
            state.filter.language == "ALL" &&
            state.filter.genre == "ALL" &&
            state.filter.subCategory == "ALL" &&
            state.filter.releaseYear <= 0 &&
            state.filter.minRating <= 0.0 &&
            !state.filter.playableOnly
    }

    val genreChips = remember(contentType) {
        when (contentType) {
            EntertainmentContentType.MOVIE -> listOf("ALL") + MovieCategories.all
            EntertainmentContentType.CARTOON -> listOf("ALL", "Animation", "Kids", "Action", "Adventure", "Comedy", "Fantasy", "Family", "Sci-Fi")
            EntertainmentContentType.WEB_SERIES, EntertainmentContentType.SERIES -> listOf("ALL") + TvGenres.all
            EntertainmentContentType.ANIME -> listOf("ALL") + AnimeSubCategories.all
            else -> listOf("ALL") + MovieCategories.all
        }
    }

    val categoryChips: List<Pair<String, String>> = remember(contentType) {
        when (contentType) {
            EntertainmentContentType.MOVIE -> MOVIE_FEED_PRESETS
            EntertainmentContentType.CARTOON -> listOf("ALL" to "All Cartoons") + CartoonCategories.all.map { it to it }
            EntertainmentContentType.WEB_SERIES -> listOf("ALL" to "All Web Series") + WebSeriesCategories.all.map { it to it }
            EntertainmentContentType.SERIES -> listOf("ALL" to "All TV Series") + TvSeriesCategories.all.map { it to it }
            EntertainmentContentType.ANIME -> listOf("ALL" to "All Anime") + AnimeSubCategories.all.map { it to it }
            else -> emptyList()
        }
    }

    val listState = rememberLazyListState()
    var lastFilterSnapshot by remember(contentType) { mutableStateOf(state.filter) }
    LaunchedEffect(state.filter) {
        if (state.filter != lastFilterSnapshot) {
            lastFilterSnapshot = state.filter
            listState.scrollToItem(0)
        }
    }
    val shouldAutoLoadMore by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            totalItems > 0 && lastVisibleIndex >= totalItems - 5
        }
    }
    LaunchedEffect(shouldAutoLoadMore, state.hasMore, state.isLoading, state.isLoadingMore, state.loadMoreError) {
        if (shouldAutoLoadMore && state.hasMore && !state.isLoading && !state.isLoadingMore && state.loadMoreError == null) {
            onLoadNextPage()
        }
    }

    val effectiveMaxPages = state.totalTmdbPages.coerceAtMost(TmdbMetadataService.TMDB_MAX_PAGE)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = buildString {
                            if (state.filter.playableOnly) {
                                if (state.totalArchiveResults > 0) {
                                    append("${formatCatalogCount(state.items.size)} playable of ${formatCatalogCount(state.totalArchiveResults)}+")
                                } else {
                                    append("${state.items.size} Free Playable $title")
                                }
                            } else if (state.totalTmdbResults > 0 && effectiveMaxPages > 0) {
                                val combinedTotal = state.totalTmdbResults + state.totalArchiveResults
                                append("${formatCatalogCount(state.items.size)} of ${formatCatalogCount(combinedTotal)}")
                                if (state.totalArchiveResults > 0) append(" • ${formatCatalogCount(state.totalArchiveResults)} free")
                                else append(" • Page ${state.tmdbPage}/$effectiveMaxPages")
                            } else {
                                append("${state.items.size}${if (state.hasMore) "+" else ""} $title")
                                if (state.hasMore) append(" • Scroll for more")
                            }
                            if (state.filter.genre != "ALL") append(" • ${state.filter.genre}")
                            else if (state.filter.subCategory != "ALL") append(" • ${state.filter.subCategory}")
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("${contentType.value}_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenWatchlist, modifier = Modifier.testTag("${contentType.value}_watchlist_button")) {
                        Icon(Icons.Filled.Bookmark, contentDescription = "Watchlist", tint = accent)
                    }
                    IconButton(onClick = { showFilterSheet = true }, modifier = Modifier.testTag("${contentType.value}_filter_button")) {
                        BadgedBox(
                            badge = {
                                if (activeFilterCount > 0) {
                                    Badge(containerColor = LivePulseRed) {
                                        Text("$activeFilterCount")
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Filled.Tune, contentDescription = "Advanced Filters")
                        }
                    }
                    IconButton(onClick = onRefresh, modifier = Modifier.testTag("${contentType.value}_refresh_button")) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .testTag("${contentType.value}_browse_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Search Bar + Quick Filter Button
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = state.filter.searchQuery,
                        onValueChange = { onUpdateFilter(state.filter.copy(searchQuery = it)) },
                        placeholder = { Text("Search $title by title, genre, country...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = accent) },
                        trailingIcon = {
                            if (state.filter.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onUpdateFilter(state.filter.copy(searchQuery = "")) }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("${contentType.value}_search_input")
                    )
                    Surface(
                        onClick = { showFilterSheet = true },
                        shape = RoundedCornerShape(14.dp),
                        color = if (activeFilterCount > 0) accent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, if (activeFilterCount > 0) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("${contentType.value}_open_filter_chip")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Tune, contentDescription = "Open Filters", tint = accent)
                        }
                    }
                }
            }

            // 1-tap Playable Only vs All toggle
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = state.filter.playableOnly,
                        onClick = { onUpdateFilter(state.filter.copy(playableOnly = true)) },
                        label = {
                            val badge = if (state.totalArchiveResults > 0) {
                                "Playable Full Videos (${formatCatalogCount(state.totalArchiveResults)}+)"
                            } else {
                                "Playable Full Videos"
                            }
                            Text(badge)
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldOnline.copy(alpha = 0.22f),
                            selectedLabelColor = EmeraldOnline
                        ),
                        modifier = Modifier.testTag("${contentType.value}_playable_only_chip")
                    )
                    FilterChip(
                        selected = !state.filter.playableOnly,
                        onClick = { onUpdateFilter(state.filter.copy(playableOnly = false)) },
                        label = { Text("All (incl. TMDB Trailers)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.22f),
                            selectedLabelColor = accent
                        ),
                        modifier = Modifier.testTag("${contentType.value}_all_mode_chip")
                    )
                }
            }

            item {
                val infoMessage = if (!TmdbMetadataService.isConfigured()) {
                    "Free Full Videos load from public-domain / open-license archives (zero API key needed). Add TMDB_API_KEY in Secrets for extra posters, ratings & trailers."
                } else {
                    "TMDB provides posters, ratings & trailers only (no full movies/episodes). Tap any 'Free Full Video' card to stream immediately from public-domain / open-license archives."
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (!TmdbMetadataService.isConfigured()) AmberWarning.copy(alpha = 0.12f) else EmeraldOnline.copy(alpha = 0.10f),
                    border = BorderStroke(
                        1.dp,
                        if (!TmdbMetadataService.isConfigured()) AmberWarning.copy(alpha = 0.35f) else EmeraldOnline.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("${contentType.value}_source_info_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Info,
                            contentDescription = null,
                            tint = if (!TmdbMetadataService.isConfigured()) AmberWarning else EmeraldOnline,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = infoMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Curated Category Tabs (Strict Per-Section Categories)
            if (categoryChips.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categoryChips, key = { "${contentType.value}_cat_${it.first}" }) { (key, label) ->
                            val selected = state.filter.subCategory.equals(key, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onUpdateFilter(
                                        state.filter.copy(
                                            subCategory = key,
                                            genre = if (key == "ALL") state.filter.genre else "ALL"
                                        )
                                    )
                                },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent.copy(alpha = 0.22f),
                                    selectedLabelColor = accent
                                ),
                                modifier = Modifier.testTag("${contentType.value}_cat_${key.lowercase().replace(' ', '_')}")
                            )
                        }
                    }
                }
            }

            // Strict Genre Row (e.g., Action shows Action-only, Horror shows Horror-only)
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(genreChips, key = { "${contentType.value}_genre_$it" }) { genre ->
                        val selected = state.filter.genre.equals(genre, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onUpdateFilter(
                                    state.filter.copy(
                                        genre = genre,
                                        subCategory = if (genre != "ALL") "ALL" else state.filter.subCategory
                                    )
                                )
                            },
                            label = { Text(if (genre == "ALL") "All Genres" else genre) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LivePulseRed.copy(alpha = 0.22f),
                                selectedLabelColor = LivePulseRed
                            ),
                            modifier = Modifier.testTag("${contentType.value}_genre_${genre.lowercase().replace(' ', '_')}")
                        )
                    }
                }
            }

            // Active Filter Banner with Reset Action
            if (activeFilterCount > 0) {
                item {
                    val activeSummary = listOfNotNull(
                        if (state.filter.playableOnly) "Playable Only" else null,
                        state.filter.country.takeIf { it != "ALL" }?.let { "Country: $it" },
                        state.filter.language.takeIf { it != "ALL" }?.let { "Language: $it" },
                        state.filter.genre.takeIf { it != "ALL" }?.let { "Genre: $it" },
                        state.filter.subCategory.takeIf { it != "ALL" }?.let { it },
                        state.filter.releaseYear.takeIf { it > 0 }?.let { "Year: $it" },
                        state.filter.minRating.takeIf { it > 0.0 }?.let { "★ ${it}+" }
                    ).joinToString(" • ")

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = activeSummary,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { onUpdateFilter(MediaFilter()) },
                                modifier = Modifier.testTag("${contentType.value}_clear_filters_inline")
                            ) {
                                Text("Reset", color = LivePulseRed, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Section Continue Watching
            if (typeContinue.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(title = "Continue Watching $title")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(typeContinue, key = { it.progressId }) { prog ->
                                ContinueWatchingVodCard(progress = prog, onClick = { onResumeVod(prog) })
                            }
                        }
                    }
                }
            }

            // Section Watchlist
            if (typeWatchlist.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader(
                            title = "Saved $title (${typeWatchlist.size})",
                            actionLabel = "See All",
                            onAction = onOpenWatchlist
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(typeWatchlist, key = { it.mediaId }) { w ->
                                MediaPosterCard(
                                    item = EntertainmentMediaItem(
                                        id = w.mediaId,
                                        displayTitle = w.title,
                                        contentType = w.contentType,
                                        posterUrl = w.posterUrl,
                                        country = w.country,
                                        language = w.language,
                                        genre = w.genre,
                                        releaseYear = w.releaseYear,
                                        availabilityStatus = w.availabilityStatus
                                    ),
                                    onClick = { onOpenMediaDetail(w.mediaId) }
                                )
                            }
                        }
                    }
                }
            }

            // Curated Horizontal Sliders when viewing default Movies / Cartoons / Web Series / TV Series view
            if (isDefaultView && contentType == EntertainmentContentType.MOVIE) {
                if (homeFeeds.playableMovies.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Free Full Movies (Watch Now)", homeFeeds.playableMovies, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.trendingMovies.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Trending Movies", homeFeeds.trendingMovies, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.popularMovies.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Popular Movies", homeFeeds.popularMovies, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.topRatedMovies.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Top Rated Movies", homeFeeds.topRatedMovies, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.upcomingMovies.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Upcoming Movies", homeFeeds.upcomingMovies, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.latestMovies.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Latest Releases", homeFeeds.latestMovies, onOpenMediaDetail)
                    }
                }
            } else if (isDefaultView && contentType == EntertainmentContentType.CARTOON) {
                if (homeFeeds.playableCartoons.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Free Full Cartoons (Watch Now)", homeFeeds.playableCartoons, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.cartoonMovies.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Animated Movies", homeFeeds.cartoonMovies, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.cartoonSeries.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Cartoon Series", homeFeeds.cartoonSeries, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.animeSeries.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Anime Series", homeFeeds.animeSeries, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.animeMovies.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Anime Movies", homeFeeds.animeMovies, onOpenMediaDetail)
                    }
                }
            } else if (isDefaultView && contentType == EntertainmentContentType.WEB_SERIES) {
                if (homeFeeds.playableWebSeries.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Free Full Web Series (Watch Now)", homeFeeds.playableWebSeries, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.popularWebSeries.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Trending Web Series", homeFeeds.popularWebSeries, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.koreanWebSeries.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Korean Web Series", homeFeeds.koreanWebSeries, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.turkishWebSeries.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Turkish Web Series", homeFeeds.turkishWebSeries, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.indianWebSeries.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Indian Web Series", homeFeeds.indianWebSeries, onOpenMediaDetail)
                    }
                }
            } else if (isDefaultView && contentType == EntertainmentContentType.SERIES) {
                if (homeFeeds.playableSeries.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Free Classic TV Series (Watch Now)", homeFeeds.playableSeries, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.popularTvSeries.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Popular TV Shows", homeFeeds.popularTvSeries, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.trendingTvSeries.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Trending TV Shows", homeFeeds.trendingTvSeries, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.topRatedTvSeries.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Top Rated Series", homeFeeds.topRatedTvSeries, onOpenMediaDetail)
                    }
                }
                if (homeFeeds.latestTvSeries.isNotEmpty()) {
                    item {
                        MediaHorizontalSection("Latest Series", homeFeeds.latestTvSeries, onOpenMediaDetail)
                    }
                }
            }

            // Main Catalog Grid (Strictly Pure Section Content)
            when {
                state.isLoading && state.items.isEmpty() -> {
                    item { MediaSkeletonRow(count = 3) }
                }
                state.errorMessage != null && state.items.isEmpty() -> {
                    item {
                        EmptyStateView(
                            title = "Unable to load $title",
                            subtitle = state.errorMessage,
                            actionLabel = "Retry",
                            onAction = onRefresh
                        )
                    }
                }
                state.items.isEmpty() -> {
                    item {
                        EmptyStateView(
                            title = "No matching $title found",
                            subtitle = "Try clearing or relaxing one of your active filters to see more titles.",
                            actionLabel = "Reset Filter",
                            onAction = { onUpdateFilter(MediaFilter()) }
                        )
                    }
                }
                else -> {
                    item {
                        val countSummary = when {
                            state.filter.playableOnly && state.totalArchiveResults > 0 ->
                                "${formatCatalogCount(state.items.size)} of ${formatCatalogCount(state.totalArchiveResults)}+"
                            state.totalTmdbResults > 0 ->
                                "${formatCatalogCount(state.items.size)} of ${formatCatalogCount(state.totalTmdbResults + state.totalArchiveResults)}"
                            state.totalArchiveResults > 0 ->
                                "${formatCatalogCount(state.items.size)} of ${formatCatalogCount(state.totalArchiveResults)}+"
                            else -> "${state.items.size}${if (state.hasMore) "+" else ""}"
                        }
                        val gridTitle = when {
                            state.filter.playableOnly -> "Playable $title ($countSummary)"
                            state.filter.genre != "ALL" -> "${state.filter.genre} $title ($countSummary)"
                            state.filter.subCategory != "ALL" -> "${state.filter.subCategory} ($countSummary)"
                            else -> "Browse All $title ($countSummary)"
                        }
                        SectionHeader(title = gridTitle)
                    }
                    items(state.items.chunked(2), key = { row -> "${contentType.value}_row_${row.joinToString("_") { it.id }}" }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { item ->
                                MediaPosterCard(
                                    item = item,
                                    onClick = { onOpenMediaDetail(item.id) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    if (state.loadMoreError != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = LivePulseRed.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, LivePulseRed.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("${contentType.value}_load_more_error")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = state.loadMoreError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = onLoadNextPage,
                                        modifier = Modifier.testTag("${contentType.value}_load_more_retry")
                                    ) {
                                        Text("Retry", color = LivePulseRed, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                    if (state.hasMore) {
                        item {
                            val loadMoreLabel = when {
                                state.isLoadingMore -> "Loading more $title..."
                                state.filter.playableOnly && state.totalArchivePages > 0 ->
                                    "Load More Playable $title (Page ${state.archivePage + 1} of ${state.totalArchivePages})"
                                effectiveMaxPages > 0 -> "Load More $title (Page ${state.tmdbPage + 1} of $effectiveMaxPages)"
                                else -> "Load More $title"
                            }
                            OutlinedButton(
                                onClick = onLoadNextPage,
                                enabled = !state.isLoadingMore,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("${contentType.value}_load_more")
                            ) {
                                if (state.isLoadingMore) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(loadMoreLabel)
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(18.dp)) }
        }
    }

    if (showFilterSheet) {
        AdvancedMediaFilterSheet(
            contentType = contentType,
            currentFilter = state.filter,
            onDismiss = { showFilterSheet = false },
            onReset = {
                showFilterSheet = false
                onUpdateFilter(MediaFilter())
            },
            onApply = { newFilter ->
                showFilterSheet = false
                onUpdateFilter(newFilter)
            }
        )
    }
}

@Composable
private fun MediaHorizontalSection(
    title: String,
    items: List<EntertainmentMediaItem>,
    onOpenDetail: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(title = title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { "${title}_${it.id}" }) { item ->
                MediaPosterCard(item = item, onClick = { onOpenDetail(item.id) })
            }
        }
    }
}
