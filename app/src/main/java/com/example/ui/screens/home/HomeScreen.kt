package com.example.ui.screens.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.download.OfflineDownloadManager
import com.example.data.local.LocalCatalogStats
import com.example.data.model.Category
import com.example.data.model.Channel
import com.example.data.model.Country
import com.example.data.model.EntertainmentContentType
import com.example.data.model.EntertainmentMediaItem
import com.example.data.model.FavoriteChannel
import com.example.data.model.MediaPlaybackProgress
import com.example.data.model.MediaWatchlistItem
import com.example.data.model.UiState
import com.example.data.model.WatchHistoryEntry
import com.example.data.seed.BundledEntertainmentCatalog
import com.example.ui.components.CategoryTile
import com.example.ui.components.ChannelCard
import com.example.ui.components.CompactChannelTile
import com.example.ui.components.CountryCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FeaturedHeroCard
import com.example.ui.components.IpTvBrandLogo
import com.example.ui.components.SectionHeader
import com.example.ui.screens.entertainment.MediaPosterCard
import com.example.ui.screens.media.MediaHubFilter
import com.example.ui.strings.AppLanguage
import com.example.ui.strings.LocalizedText
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.LivePulseRed
import com.example.ui.theme.SoftPurple
import com.example.ui.viewmodel.HomeEntertainmentFeedsState
import com.google.firebase.Timestamp
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    strings: LocalizedText,
    language: AppLanguage,
    channelsState: UiState<List<Channel>>,
    countries: List<Country>,
    categories: List<Category>,
    favorites: List<FavoriteChannel>,
    watchHistory: List<WatchHistoryEntry>,
    isAdmin: Boolean,
    onPlayChannel: (Channel) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenCountries: () -> Unit,
    onOpenCountry: (String) -> Unit,
    onOpenCategories: () -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onOpenAdmin: () -> Unit,
    globalServerTotal: Long = 0L,
    onOpenExplorer: (() -> Unit)? = null,
    onOpenMediaHub: ((String) -> Unit)? = null,
    isSyncingCatalog: Boolean = false,
    onSyncCatalog: (() -> Unit)? = null,
    onRetry: () -> Unit = {},
    onOpenMediaDetail: (String) -> Unit = {},
    onOpenVodPlayer: (mediaId: String, episodeId: String, pos: Long) -> Unit = { _, _, _ -> },
    onOpenWatchlist: () -> Unit = {},
    onOpenOfflineDownloads: () -> Unit = {},
    vodWatchlist: List<MediaWatchlistItem> = emptyList(),
    vodProgress: List<MediaPlaybackProgress> = emptyList(),
    vodMedia: List<EntertainmentMediaItem> = BundledEntertainmentCatalog.allMedia,
    vodHomeFeeds: HomeEntertainmentFeedsState = HomeEntertainmentFeedsState(),
    localCatalogStats: LocalCatalogStats? = null,
    isCatalogSeeding: Boolean = false,
    cachedCatalogCounts: Pair<Long, Long> = 0L to 0L
) {
    val favoriteIds = remember(favorites) { favorites.map { it.channelId }.toSet() }
    val allChannels = (channelsState as? UiState.Success)?.data ?: emptyList()
    val catalogStats = remember(allChannels) {
        val live = ArrayList<Channel>(allChannels.size)
        val liveCountry = HashMap<String, Int>(64)
        val pendingCountry = HashMap<String, Int>(64)
        val catCounts = HashMap<String, Int>(32)
        val countriesSeen = HashSet<String>(64)
        var bdTotal = 0
        var bdLive = 0
        val feat = ArrayList<Channel>(8)
        val pop = ArrayList<Channel>(10)
        val trend = ArrayList<Channel>(8)
        val movies = ArrayList<Channel>(64)
        val strictSeries = ArrayList<Channel>(64)
        val cartoons = ArrayList<Channel>(64)

        for (ch in allChannels) {
            val code = ch.countryCode.uppercase()
            if (code.isNotBlank()) countriesSeen.add(code)
            val catKey = ch.category.lowercase()
            if (catKey.isNotBlank()) catCounts[catKey] = (catCounts[catKey] ?: 0) + 1
            if (MediaHubFilter.matchesMovieChannel(ch)) movies.add(ch)
            if (MediaHubFilter.matchesSeriesChannel(ch, includeEntertainment = false)) strictSeries.add(ch)
            if (MediaHubFilter.matchesCartoonChannel(ch)) cartoons.add(ch)
            if (code == "BD") bdTotal++
            if (ch.isLivePlayable) {
                live.add(ch)
                if (code == "BD") bdLive++
                liveCountry[code] = (liveCountry[code] ?: 0) + 1
                if (ch.featured && feat.size < 8) feat.add(ch)
                if (ch.popular && pop.size < 10) pop.add(ch)
                if (ch.trending && trend.size < 8) trend.add(ch)
            } else {
                pendingCountry[code] = (pendingCountry[code] ?: 0) + 1
            }
        }
        val effectiveFeat = if (feat.isNotEmpty()) feat else live.take(8)
        val effectivePop = if (pop.isNotEmpty()) pop else live.take(10)
        val effectiveTrend = if (trend.isNotEmpty()) trend else live.sortedByDescending { it.viewCount }.take(8)
        val recent = live.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }.take(10)
        val liveOrder = compareByDescending<Channel> { it.isLivePlayable }
            .thenByDescending { it.healthStatus == "healthy" }
            .thenBy { it.name.lowercase() }
        HomeCatalogStats(
            liveChannels = live,
            featuredChannels = effectiveFeat,
            popularChannels = effectivePop,
            trendingChannels = effectiveTrend,
            recentlyAdded = recent,
            movieChannels = movies.sortedWith(liveOrder),
            strictSeriesChannels = strictSeries.sortedWith(liveOrder),
            cartoonChannels = cartoons.sortedWith(liveOrder),
            liveCountryCounts = liveCountry,
            pendingCountryCounts = pendingCountry,
            countriesWithChannelsCount = countriesSeen.size,
            categoryCounts = catCounts,
            bdAllCount = bdTotal,
            bdLiveCount = bdLive
        )
    }

    val liveChannels = catalogStats.liveChannels
    val featuredChannels = catalogStats.featuredChannels
    val popularCountries = remember(countries) { countries.filter { it.popular } }
    val popularChannels = catalogStats.popularChannels
    val trendingChannels = catalogStats.trendingChannels
    val recentlyAddedLive = catalogStats.recentlyAdded
    val liveCountryCounts = remember(catalogStats.liveCountryCounts, localCatalogStats) {
        val dbStats = localCatalogStats?.takeIf { it.isSeeded }?.countryStats
        if (dbStats.isNullOrEmpty()) catalogStats.liveCountryCounts
        else catalogStats.liveCountryCounts.toMutableMap().apply {
            dbStats.forEach { (cc, row) ->
                put(cc, maxOf(get(cc) ?: 0, row.livePlayableCount.toInt()))
            }
        }
    }
    val pendingCountryCounts = remember(catalogStats.pendingCountryCounts, localCatalogStats) {
        val dbStats = localCatalogStats?.takeIf { it.isSeeded }?.countryStats
        if (dbStats.isNullOrEmpty()) catalogStats.pendingCountryCounts
        else catalogStats.pendingCountryCounts.toMutableMap().apply {
            dbStats.forEach { (cc, row) ->
                val nonLive = (row.totalCount - row.livePlayableCount).coerceAtLeast(0L).toInt()
                put(cc, maxOf(get(cc) ?: 0, nonLive))
            }
        }
    }
    val countriesWithChannelsCount = maxOf(
        catalogStats.countriesWithChannelsCount,
        localCatalogStats?.takeIf { it.isSeeded }?.countriesWithChannelsCount ?: 0
    )
    val categoryCounts = remember(catalogStats.categoryCounts, localCatalogStats) {
        val dbCats = localCatalogStats?.takeIf { it.isSeeded }?.categoryCounts
        if (dbCats.isNullOrEmpty()) catalogStats.categoryCounts
        else catalogStats.categoryCounts.toMutableMap().apply {
            dbCats.forEach { (k, v) -> put(k, maxOf(get(k) ?: 0, v)) }
        }
    }
    var visibleAllCount by rememberSaveable { mutableIntStateOf(15) }
    val shownLiveChannels = remember(liveChannels, visibleAllCount) {
        liveChannels.take(visibleAllCount)
    }
    val bdAllCount = maxOf(catalogStats.bdAllCount, localCatalogStats?.takeIf { it.isSeeded }?.bdTotalCount ?: 0)
    val bdLiveCount = maxOf(catalogStats.bdLiveCount, localCatalogStats?.takeIf { it.isSeeded }?.bdLiveCount ?: 0)
    val isLoadingChannels = channelsState is UiState.Loading
    val dbSeededStats = localCatalogStats?.takeIf { it.isSeeded }
    val cachedTotal = cachedCatalogCounts.first.coerceAtLeast(0L)
    val cachedPlayable = cachedCatalogCounts.second.coerceAtLeast(0L)
    val effectiveTotalChannels = maxOf(
        allChannels.size.toLong(),
        globalServerTotal,
        dbSeededStats?.totalChannels ?: cachedTotal
    )
    val effectivePlayableCount = maxOf(
        liveChannels.size.toLong(),
        dbSeededStats?.availablePlayableChannels ?: cachedPlayable
    )
    val pendingTotal = if (dbSeededStats != null) {
        (dbSeededStats.totalChannels - dbSeededStats.availablePlayableChannels).coerceAtLeast(0L).toInt()
    } else if (effectiveTotalChannels > effectivePlayableCount) {
        (effectiveTotalChannels - effectivePlayableCount).coerceAtLeast(0L).toInt()
    } else {
        (allChannels.size - liveChannels.size).coerceAtLeast(0)
    }

    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val downloadManager = remember(context) { OfflineDownloadManager.getInstance(context) }
    val offlineDownloads by downloadManager.downloads.collectAsState()

    val allVods = remember(vodMedia) {
        if (vodMedia.isNotEmpty()) vodMedia else BundledEntertainmentCatalog.allMedia
    }
    val moviesPool = remember(allVods) { allVods.filter { it.contentType.equals("movie", ignoreCase = true) } }
    val seriesPool = remember(allVods) { allVods.filter { it.contentType.equals("series", ignoreCase = true) } }
    val cartoonsPool = remember(allVods) {
        allVods.filter { it.contentType.equals("cartoon", ignoreCase = true) || it.contentType.equals("anime", ignoreCase = true) }
    }

    val featuredVodBanner = remember(vodHomeFeeds.featuredBanner, allVods) {
        vodHomeFeeds.featuredBanner.ifEmpty { allVods.filter { it.featured }.ifEmpty { allVods.take(5) } }
    }
    val trendingMovies = remember(vodHomeFeeds.trendingMovies, moviesPool) {
        vodHomeFeeds.trendingMovies.ifEmpty { moviesPool.filter { it.trending }.ifEmpty { moviesPool } }
    }
    val popularMovies = remember(vodHomeFeeds.popularMovies, moviesPool) {
        vodHomeFeeds.popularMovies.ifEmpty { moviesPool.filter { it.popular }.ifEmpty { moviesPool } }
    }
    val trendingCartoons = remember(vodHomeFeeds.trendingCartoons, cartoonsPool) {
        vodHomeFeeds.trendingCartoons.ifEmpty { cartoonsPool }
    }
    val popularWebSeries = remember(vodHomeFeeds.popularWebSeries, seriesPool) {
        vodHomeFeeds.popularWebSeries.ifEmpty { seriesPool.filter { it.popular }.ifEmpty { seriesPool } }
    }
    val popularTvSeries = remember(vodHomeFeeds.popularTvSeries, seriesPool) {
        vodHomeFeeds.popularTvSeries.ifEmpty { seriesPool }
    }
    val recentlyAddedVods = remember(vodHomeFeeds.recentlyAdded, allVods) {
        vodHomeFeeds.recentlyAdded.ifEmpty { allVods.sortedByDescending { it.releaseYear } }
    }
    val recommendedVods = remember(vodHomeFeeds.recommendedContent, allVods) {
        vodHomeFeeds.recommendedContent.ifEmpty { allVods.sortedByDescending { it.rating } }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("home_screen"),
        contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 1. Header (Brand Logo, Watchlist, Admin if allowed, Settings, Profile)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    IpTvBrandLogo(badgeSize = 38.dp, showWordmark = true)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenWatchlist,
                        modifier = Modifier.testTag("home_watchlist_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bookmark,
                            contentDescription = "Watchlist",
                            tint = LivePulseRed
                        )
                    }
                    if (isAdmin) {
                        IconButton(
                            onClick = onOpenAdmin,
                            modifier = Modifier.testTag("home_admin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AdminPanelSettings,
                                contentDescription = strings.adminDashboard,
                                tint = ElectricBlueBright
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = strings.settingsTitle,
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    IconButton(
                        onClick = onOpenProfile,
                        modifier = Modifier.testTag("home_profile_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = strings.navProfile,
                            tint = ElectricBlueBright,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }

        // 2. Global Search Bar
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_search_bar")
                    .clickable { onOpenSearch() },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.cd_search),
                        tint = LivePulseRed
                    )
                    Text(
                        text = strings.searchPlaceholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 3. Featured Content Cinematic Hero Banner (TMDB + VOD showcase)
        if (featuredVodBanner.isNotEmpty()) {
            item {
                val heroPagerState = rememberPagerState(pageCount = { featuredVodBanner.size })
                Column(
                    modifier = Modifier.testTag("home_featured_vod_banner"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionHeader(title = "Featured Content")
                    HorizontalPager(
                        state = heroPagerState,
                        pageSpacing = 12.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) { page ->
                        val item = featuredVodBanner[page]
                        FeaturedVodHeroBanner(
                            item = item,
                            onClick = { onOpenMediaDetail(item.id) }
                        )
                    }
                    if (featuredVodBanner.size > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            repeat(featuredVodBanner.size) { index ->
                                val selected = heroPagerState.currentPage == index
                                val dotColor by animateColorAsState(
                                    targetValue = if (selected) LivePulseRed else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                    label = "vod_hero_dot"
                                )
                                Box(
                                    modifier = Modifier
                                        .padding(horizontal = 3.dp)
                                        .height(6.dp)
                                        .width(if (selected) 20.dp else 6.dp)
                                        .clip(CircleShape)
                                        .background(dotColor)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Explore Live Channels
        item {
            Column(
                modifier = Modifier.testTag("home_global_entertainment_hub"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SectionHeader(title = "Explore Live Channels")
                EntertainmentPillarCard(
                    title = "IPTV LIVE TV DIRECTORY",
                    subtitle = when {
                        isCatalogSeeding -> "$effectivePlayableCount Playable • Syncing..."
                        effectiveTotalChannels > effectivePlayableCount ->
                            "$effectivePlayableCount Playable • $effectiveTotalChannels Channels"
                        else -> "$effectivePlayableCount Live TV Channels"
                    },
                    icon = Icons.Filled.LiveTv,
                    accent = ElectricBlueBright,
                    modifier = Modifier.fillMaxWidth().testTag("pillar_live_tv"),
                    onClick = { onOpenExplorer?.invoke() ?: onOpenSearch() }
                )
            }
        }

        // 5. Continue Watching (strictly shown only if playback history exists)
        if (vodProgress.isNotEmpty() || watchHistory.isNotEmpty()) {
            item {
                UnifiedContinueWatchingSection(
                    liveHistory = watchHistory,
                    vodProgress = vodProgress,
                    onPlayChannel = onPlayChannel,
                    onResumeVod = onOpenVodPlayer,
                    onOpenMediaDetail = onOpenMediaDetail
                )
            }
        }

        // 5a. Live Channel Statistics Cards (Total 30K+, Playable, BD Live/Total, Countries)
        item {
            val verifiedLiveCount = remember(liveChannels, dbSeededStats) {
                maxOf(
                    liveChannels.count { it.streamVerified || it.healthStatus == "healthy" }.toLong(),
                    dbSeededStats?.verifiedWorkingChannels ?: 0L
                )
            }
            val unverifiedLiveCount = (effectivePlayableCount - verifiedLiveCount).coerceAtLeast(0L)
            val totalCardValue = when {
                isLoadingChannels && effectiveTotalChannels == 0L -> "..."
                else -> "$effectiveTotalChannels"
            }
            val totalCardSub = when {
                isLoadingChannels && effectiveTotalChannels == 0L -> "Syncing..."
                isCatalogSeeding && effectiveTotalChannels > 0L -> "$effectivePlayableCount Playable • Indexing DB..."
                isCatalogSeeding -> "Syncing full catalog..."
                dbSeededStats != null -> "${dbSeededStats.availablePlayableChannels} Playable • ${dbSeededStats.metadataOnlyChannels} Dir • ${dbSeededStats.totalUnavailableAndOffline} Off"
                globalServerTotal > allChannels.size -> "${allChannels.size} loaded • $pendingTotal dir"
                else -> "$pendingTotal Directory (loaded)"
            }
            val liveCardValue = if (isLoadingChannels && effectivePlayableCount == 0L) "..." else "$effectivePlayableCount"
            val liveCardSub = when {
                isLoadingChannels && effectivePlayableCount == 0L -> "Checking..."
                isCatalogSeeding && effectivePlayableCount > 0L -> "$verifiedLiveCount Verified • Indexing DB..."
                isCatalogSeeding -> "Indexing full DB..."
                unverifiedLiveCount > 0L -> "$verifiedLiveCount Verified • $unverifiedLiveCount Untested"
                else -> "$verifiedLiveCount Verified"
            }
            val bdCardValue = if (isLoadingChannels && bdAllCount == 0) "..." else "$bdLiveCount / $bdAllCount"
            val bdCardSub = if (isLoadingChannels && bdAllCount == 0) "Loading..." else "Live / Total"
            val countriesCardValue = "${countries.size}"
            val countriesCardSub = "$countriesWithChannelsCount with channels"

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_top_channel_stats")
            ) {
                val useFourColumns = maxWidth >= 560.dp
                if (useFourColumns) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DashboardStatCard(Icons.Filled.Tv, totalCardValue, strings.totalChannelsLabel, totalCardSub, ElectricBlueBright, onOpenSearch, Modifier.weight(1f).testTag("home_stat_total_channels"))
                        DashboardStatCard(Icons.Filled.LiveTv, liveCardValue, strings.workingLiveLabel, liveCardSub, EmeraldOnline, onOpenSearch, Modifier.weight(1f).testTag("home_stat_live_channels"))
                        DashboardStatCard(Icons.Filled.Flag, bdCardValue, strings.bdChannelsShortLabel, bdCardSub, SoftPurple, { onOpenCountry("BD") }, Modifier.weight(1f).testTag("home_stat_bd_channels"))
                        DashboardStatCard(Icons.Filled.Public, countriesCardValue, strings.countriesCountShortLabel, countriesCardSub, ElectricBlue, onOpenCountries, Modifier.weight(1f).testTag("home_stat_countries"))
                    }
                } else {
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            DashboardStatCard(Icons.Filled.Tv, totalCardValue, strings.totalChannelsLabel, totalCardSub, ElectricBlueBright, onOpenSearch, Modifier.weight(1f).testTag("home_stat_total_channels"))
                            DashboardStatCard(Icons.Filled.LiveTv, liveCardValue, strings.workingLiveLabel, liveCardSub, EmeraldOnline, onOpenSearch, Modifier.weight(1f).testTag("home_stat_live_channels"))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            DashboardStatCard(Icons.Filled.Flag, bdCardValue, strings.bdChannelsShortLabel, bdCardSub, SoftPurple, { onOpenCountry("BD") }, Modifier.weight(1f).testTag("home_stat_bd_channels"))
                            DashboardStatCard(Icons.Filled.Public, countriesCardValue, strings.countriesCountShortLabel, countriesCardSub, ElectricBlue, onOpenCountries, Modifier.weight(1f).testTag("home_stat_countries"))
                        }
                    }
                }
            }
        }

        // 5b. Top Live TV Showcase (Pure Live TV broadcast channels)
        item {
            val topUpdatedLive = remember(recentlyAddedLive, liveChannels) {
                recentlyAddedLive.ifEmpty { liveChannels.take(10) }
            }
            val bdPlayableRow = remember(liveChannels) {
                liveChannels
                    .filter { it.countryCode.equals("BD", ignoreCase = true) }
                    .sortedWith(
                        compareByDescending<Channel> { it.streamVerified || it.healthStatus == "healthy" }
                            .thenBy { it.name.lowercase() }
                    )
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_live_tv_top_section"),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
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
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = LivePulseRed.copy(alpha = 0.18f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.LiveTv,
                                        contentDescription = "Live TV",
                                        tint = LivePulseRed,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Live TV",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = LivePulseRed
                                    ) {
                                        Text(
                                            text = "UPDATED",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Instant Live TV • $effectivePlayableCount playable / $effectiveTotalChannels total",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            onClick = { onOpenExplorer?.invoke() ?: onOpenSearch() },
                            shape = RoundedCornerShape(50),
                            color = LivePulseRed,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("home_live_tv_top_open_all")
                        ) {
                            Text(
                                text = "Watch All",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }

                    if (bdPlayableRow.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Bangladesh Live TV (${bdPlayableRow.size} playable / $bdAllCount)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldOnline
                            )
                            Surface(
                                onClick = { onOpenCountry("BD") },
                                shape = RoundedCornerShape(50),
                                color = EmeraldOnline.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("home_bd_live_open_all")
                            ) {
                                Text(
                                    text = "All BD",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldOnline,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        LazyRow(
                            modifier = Modifier.testTag("home_bd_live_tv_row"),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(bdPlayableRow, key = { "bd_live_${it.id}" }) { ch ->
                                Surface(
                                    onClick = { onPlayChannel(ch) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .width(142.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("bd_live_card_${ch.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = EmeraldOnline.copy(alpha = 0.2f)
                                            ) {
                                                Text(
                                                    text = if (ch.isYouTubeEmbed) "YT LIVE" else "LIVE HLS",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = EmeraldOnline,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                            Text(
                                                text = "BD",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = ch.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = ch.category.ifBlank { "Bangladesh TV" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (topUpdatedLive.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier.testTag("home_live_tv_top_row"),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(topUpdatedLive, key = { "top_live_${it.id}" }) { ch ->
                                Surface(
                                    onClick = { onPlayChannel(ch) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                    modifier = Modifier
                                        .width(142.dp)
                                        .minimumInteractiveComponentSize()
                                        .testTag("live_tv_card_${ch.id}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = LivePulseRed.copy(alpha = 0.2f)
                                            ) {
                                                Text(
                                                    text = "LIVE TV",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = LivePulseRed,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                            Text(
                                                text = ch.countryCode.uppercase().ifBlank { "GLOBAL" },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = ch.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = ch.category.ifBlank { "Live Stream" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = if (isLoadingChannels) "Syncing latest Live TV channels..." else "Tap Watch All to browse live channels.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 5c. Free Full Playable Movies, Cartoons, Web Series & Classic TV Series (Public Archive + Local)
        // Live TV sections continue directly below

        // 15. Featured Live TV Swipeable Carousel
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(title = strings.featuredLiveTv, modifier = Modifier.weight(1f))
                    if (liveChannels.isNotEmpty()) {
                        Text(
                            text = if (isCatalogSeeding) {
                                "$effectivePlayableCount Live (Syncing...)"
                            } else {
                                "$effectivePlayableCount Live"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldOnline
                        )
                    }
                }
                when (channelsState) {
                    is UiState.Loading -> {
                        Box(modifier = Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = ElectricBlue)
                        }
                    }
                    is UiState.Error -> {
                        EmptyStateView(
                            title = "Unable to sync live directory",
                            subtitle = channelsState.message,
                            actionLabel = "Retry Sync",
                            onAction = onRetry
                        )
                    }
                    is UiState.Success -> {
                        if (featuredChannels.isEmpty()) {
                            EmptyStateView(
                                title = strings.emptyChannelsTitle,
                                subtitle = strings.emptyChannelsSubtitle,
                                actionLabel = if (isAdmin) "Open Admin Auto-Sync" else null,
                                onAction = if (isAdmin) onOpenAdmin else null
                            )
                        } else {
                            val pagerState = rememberPagerState(pageCount = { featuredChannels.size })
                            HorizontalPager(
                                state = pagerState,
                                pageSpacing = 12.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("featured_live_carousel")
                            ) { page ->
                                FeaturedHeroCard(
                                    channel = featuredChannels[page],
                                    watchLabel = strings.watchNow,
                                    onWatch = onPlayChannel
                                )
                            }
                            if (featuredChannels.size > 1) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(count = featuredChannels.size, key = { idx -> featuredChannels[idx].id }) { index ->
                                        val ch = featuredChannels[index]
                                        val selected = index == pagerState.currentPage
                                        Surface(
                                            onClick = { coroutineScope.launch { pagerState.animateScrollToPage(index) } },
                                            shape = RoundedCornerShape(50),
                                            color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainer,
                                            border = BorderStroke(1.dp, if (selected) ElectricBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Text(
                                                text = ch.name,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 16. Offline Downloads & Watchlist
        item {
            HomeOfflineDownloadsRow(
                downloads = offlineDownloads,
                onOpenDownloads = onOpenOfflineDownloads,
                onPlayOfflineItem = { item -> onOpenVodPlayer(item.mediaId, item.episodeId, 0L) }
            )
        }
        item {
            HomeWatchlistRow(
                watchlist = vodWatchlist,
                onOpenWatchlist = onOpenWatchlist,
                onOpenDetail = onOpenMediaDetail
            )
        }

        // 17. Regional Hubs (Bangladesh & India)
        item {
            val bdLive = liveCountryCounts["BD"] ?: 0
            val bdPending = pendingCountryCounts["BD"] ?: 0
            val bdTotal = bdLive + bdPending
            val inLive = liveCountryCounts["IN"] ?: 0
            val inPending = pendingCountryCounts["IN"] ?: 0
            val inTotal = inLive + inPending

            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stackVertically = maxWidth < 330.dp
                if (stackVertically) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SpecialRegionBanner("🇧🇩", strings.bangladeshSpecial, "$bdLive Live • $bdPending Directory • $bdTotal Total", EmeraldOnline, Modifier.fillMaxWidth().testTag("home_bd_special")) { onOpenCountry("BD") }
                        SpecialRegionBanner("🇮🇳", strings.indiaSpecial, "$inLive Live • $inPending Directory • $inTotal Total", SoftPurple, Modifier.fillMaxWidth().testTag("home_in_special")) { onOpenCountry("IN") }
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SpecialRegionBanner("🇧🇩", strings.bangladeshSpecial, "$bdLive Live • $bdPending Dir • $bdTotal Total", EmeraldOnline, Modifier.weight(1f).testTag("home_bd_special")) { onOpenCountry("BD") }
                        SpecialRegionBanner("🇮🇳", strings.indiaSpecial, "$inLive Live • $inPending Dir • $inTotal Total", SoftPurple, Modifier.weight(1f).testTag("home_in_special")) { onOpenCountry("IN") }
                    }
                }
            }
        }

        // 18. Popular Countries
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "${strings.popularCountries} (${countries.size} Global)", actionLabel = strings.seeAll, onAction = onOpenCountries)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(popularCountries, key = { it.code }) { country ->
                        val code = country.code.uppercase()
                        val liveCount = liveCountryCounts[code] ?: 0
                        val dirCount = pendingCountryCounts[code] ?: 0
                        val totalCount = liveCount + dirCount
                        Surface(
                            modifier = Modifier.width(164.dp).clickable { onOpenCountry(country.code) },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(text = country.flagEmoji, style = MaterialTheme.typography.headlineSmall)
                                Text(text = country.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(text = "$liveCount Live • $dirCount Dir", style = MaterialTheme.typography.labelSmall, color = EmeraldOnline, maxLines = 1)
                                Text(text = "Total $totalCount ${strings.channelsCountLabel}", style = MaterialTheme.typography.bodySmall, color = ElectricBlueBright, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // 19. Popular & Trending Live TV Channels
        if (popularChannels.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = strings.popularChannels)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(popularChannels, key = { "pop_${it.id}" }, contentType = { "compact_tile" }) { ch ->
                            CompactChannelTile(channel = ch, onPlay = onPlayChannel)
                        }
                    }
                }
            }
        }

        if (trendingChannels.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = strings.trendingChannels)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        trendingChannels.take(4).forEach { ch ->
                            ChannelCard(channel = ch, isFavorite = ch.id in favoriteIds, onPlay = onPlayChannel, onToggleFavorite = onToggleFavorite)
                        }
                    }
                }
            }
        }

        // 20. Categories Preview & Country Explorer
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "${strings.allCategories} (${categories.size})", actionLabel = strings.seeAll, onAction = onOpenCategories)
                val previewCategories = categories.take(6)
                for (rowIndex in previewCategories.indices step 2) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val first = previewCategories[rowIndex]
                        CategoryTile(first, categoryCounts[first.name.lowercase()] ?: 0, language == AppLanguage.BN, { onOpenCategory(first.name) }, Modifier.weight(1f))
                        val second = previewCategories.getOrNull(rowIndex + 1)
                        if (second != null) {
                            CategoryTile(second, categoryCounts[second.name.lowercase()] ?: 0, language == AppLanguage.BN, { onOpenCategory(second.name) }, Modifier.weight(1f))
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = strings.countryExplorer, actionLabel = strings.seeAll, onAction = onOpenCountries)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    countries.take(6).forEach { country ->
                        val code = country.code.uppercase()
                        CountryCard(
                            country = country,
                            channelCount = liveCountryCounts[code] ?: 0,
                            channelsLabel = strings.channelsCountLabel,
                            onClick = { onOpenCountry(country.code) },
                            pendingCount = pendingCountryCounts[code] ?: 0
                        )
                    }
                }
            }
        }

        if (liveChannels.isNotEmpty()) {
            item {
                SectionHeader(title = "All Live Channels Loaded (${liveChannels.size})")
            }
            items(shownLiveChannels, key = { "all_live_${it.id}" }, contentType = { "channel_card" }) { ch ->
                ChannelCard(channel = ch, isFavorite = ch.id in favoriteIds, onPlay = onPlayChannel, onToggleFavorite = onToggleFavorite)
            }
            if (visibleAllCount < liveChannels.size) {
                item {
                    val remaining = liveChannels.size - visibleAllCount
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { visibleAllCount = (visibleAllCount + 30).coerceAtMost(liveChannels.size) }, modifier = Modifier.weight(1f).testTag("home_load_more_channels")) {
                            Text("Load More (+${minOf(30, remaining)})")
                        }
                        OutlinedButton(onClick = { visibleAllCount = liveChannels.size }, modifier = Modifier.testTag("home_show_all_channels")) {
                            Text("Show All")
                        }
                    }
                }
            }
        }

        if (onSyncCatalog != null && globalServerTotal == 0L && dbSeededStats == null) {
            item {
                OutlinedButton(
                    onClick = onSyncCatalog,
                    enabled = !isSyncingCatalog,
                    modifier = Modifier.fillMaxWidth().testTag("home_sync_catalog_button")
                ) {
                    Text(if (isSyncingCatalog) "Syncing live channels..." else "Sync More Live Channels from iptv-org")
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun FeaturedVodHeroBanner(
    item: EntertainmentMediaItem,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .testTag("vod_hero_${item.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val heroUrl = item.backdropUrl.ifBlank { item.posterUrl }
            if (heroUrl.isNotBlank()) {
                AsyncImage(
                    model = heroUrl,
                    contentDescription = item.displayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.15f),
                                Color.Black.copy(alpha = 0.65f),
                                Color.Black.copy(alpha = 0.94f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(shape = RoundedCornerShape(6.dp), color = LivePulseRed) {
                        Text(
                            text = item.contentType.replace('_', ' ').uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (item.rating > 0.0) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = LivePulseRed, modifier = Modifier.size(14.dp))
                            Text("%.1f".format(item.rating), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                    if (item.releaseYear > 0) {
                        Text("${item.releaseYear}", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                    }
                }
                Text(
                    text = item.displayTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.genre.isNotBlank()) {
                    Text(
                        text = item.genre,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Button(
                    onClick = onClick,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LivePulseRed),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text("View Details", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

private data class HomeCatalogStats(
    val liveChannels: List<Channel>,
    val featuredChannels: List<Channel>,
    val popularChannels: List<Channel>,
    val trendingChannels: List<Channel>,
    val recentlyAdded: List<Channel>,
    val movieChannels: List<Channel>,
    val strictSeriesChannels: List<Channel>,
    val cartoonChannels: List<Channel>,
    val liveCountryCounts: Map<String, Int>,
    val pendingCountryCounts: Map<String, Int>,
    val countriesWithChannelsCount: Int,
    val categoryCounts: Map<String, Int>,
    val bdAllCount: Int,
    val bdLiveCount: Int
)

@Composable
private fun DashboardStatCard(
    icon: ImageVector,
    value: String,
    label: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.14f), MaterialTheme.colorScheme.surfaceContainer)))
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = accent, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                    Surface(shape = RoundedCornerShape(8.dp), color = accent.copy(alpha = 0.18f), modifier = Modifier.size(28.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SpecialRegionBanner(
    flag: String,
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.16f), MaterialTheme.colorScheme.surfaceContainer)))
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(text = flag, style = MaterialTheme.typography.headlineMedium)
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = accent, maxLines = 2)
            }
        }
    }
}

@Composable
private fun EntertainmentPillarCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        modifier = modifier.minimumInteractiveComponentSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.18f), MaterialTheme.colorScheme.surfaceContainer)))
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = accent, maxLines = 1)
                    Surface(shape = RoundedCornerShape(8.dp), color = accent.copy(alpha = 0.2f), modifier = Modifier.size(28.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
