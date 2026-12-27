package com.example.ui.navigation

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.model.Channel
import com.example.data.model.EntertainmentContentType
import com.example.data.model.UiState
import com.example.data.model.VodPlaybackMode
import com.example.data.model.toChannel
import com.example.data.repository.VodProgressLocalStore
import com.example.ui.components.ChannelCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.screens.categories.CategoriesScreen
import com.example.ui.screens.categories.CategoryDetailScreen
import com.example.ui.screens.countries.CountriesScreen
import com.example.ui.screens.countries.CountryDetailScreen
import androidx.compose.material3.CircularProgressIndicator
import com.example.ui.screens.download.OfflineLibraryScreen
import com.example.ui.screens.entertainment.AnimeScreen
import com.example.ui.screens.entertainment.CartoonsScreen
import com.example.ui.screens.entertainment.MediaDetailsScreen
import com.example.ui.screens.entertainment.MoviesScreen
import com.example.ui.screens.entertainment.TvSeriesScreen
import com.example.ui.screens.entertainment.VodPlayerScreen
import com.example.ui.screens.entertainment.WatchlistScreen
import com.example.ui.screens.entertainment.WebSeriesScreen
import com.example.ui.screens.explorer.GlobalExplorerScreen
import com.example.ui.screens.favorites.FavoritesScreen
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.media.MediaHubScreen
import com.example.ui.screens.player.LivePlayerScreen
import com.example.ui.screens.profile.SettingsScreen
import com.example.ui.screens.qa.DeveloperDiagnosticsScreen
import com.example.ui.screens.qa.DeviceQaScreen
import com.example.ui.screens.search.SearchScreen
import com.example.ui.strings.AppLanguage
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.viewmodel.EntertainmentViewModel
import com.example.ui.viewmodel.GuestViewModel

private data class GuestNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun GuestAppShell(
    viewModel: GuestViewModel,
    widthSizeClass: WindowWidthSizeClass,
    onRequestSignIn: () -> Unit,
    onCheckForUpdates: (() -> Unit)? = null
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val channelsState by viewModel.channelsState.collectAsStateWithLifecycle()
    val countries by viewModel.countries.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val watchHistory by viewModel.watchHistory.collectAsStateWithLifecycle()
    val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val backgroundPlayEnabled by viewModel.backgroundPlayEnabled.collectAsStateWithLifecycle()
    val preferredQuality by viewModel.preferredQuality.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isSyncingCatalog by viewModel.isSyncingCatalog.collectAsStateWithLifecycle()
    val localCatalogStats by viewModel.localCatalogStats.collectAsStateWithLifecycle()
    val isCatalogSeeding by viewModel.isCatalogSeeding.collectAsStateWithLifecycle()
    val cachedCatalogCounts by viewModel.cachedCatalogCounts.collectAsStateWithLifecycle()
    val globalMetrics by viewModel.explorerController.globalMetrics.collectAsStateWithLifecycle()
    val countryStatsMap by viewModel.explorerController.countryStats.collectAsStateWithLifecycle()
    val countryExplorerState by viewModel.explorerController.countryExplorerState.collectAsStateWithLifecycle()
    val categoryExplorerState by viewModel.explorerController.categoryExplorerState.collectAsStateWithLifecycle()
    val searchExplorerState by viewModel.explorerController.searchExplorerState.collectAsStateWithLifecycle()

    val strings = remember(language) { com.example.ui.strings.stringsFor(language) }
    val snackbarHostState = remember { SnackbarHostState() }
    val appContext = LocalContext.current.applicationContext
    val entertainmentViewModel: EntertainmentViewModel = viewModel(
        key = "ent_guest",
        factory = viewModelFactory {
            initializer {
                EntertainmentViewModel(
                    repository = null,
                    localProgressStore = VodProgressLocalStore(appContext)
                )
            }
        }
    )
    val moviesState by entertainmentViewModel.moviesState.collectAsStateWithLifecycle()
    val seriesState by entertainmentViewModel.seriesState.collectAsStateWithLifecycle()
    val webSeriesState by entertainmentViewModel.webSeriesState.collectAsStateWithLifecycle()
    val cartoonsState by entertainmentViewModel.cartoonsState.collectAsStateWithLifecycle()
    val animeState by entertainmentViewModel.animeState.collectAsStateWithLifecycle()
    val homeFeedsState by entertainmentViewModel.homeFeedsState.collectAsStateWithLifecycle()
    val vodWatchlist by entertainmentViewModel.watchlist.collectAsStateWithLifecycle()
    val vodProgress by entertainmentViewModel.playbackProgress.collectAsStateWithLifecycle()
    val vodRecentlyViewed by entertainmentViewModel.recentlyViewed.collectAsStateWithLifecycle()
    val detailState by entertainmentViewModel.detailState.collectAsStateWithLifecycle()
    val liveCatalogMedia by entertainmentViewModel.liveCatalogMedia.collectAsStateWithLifecycle()
    val globalExplorerState by viewModel.explorerController.globalExplorerState.collectAsStateWithLifecycle()
    val customLiveChannels by viewModel.customLiveChannels.collectAsStateWithLifecycle()
    val savedXtreamConnection by viewModel.savedXtreamConnection.collectAsStateWithLifecycle()
    val isImportingPlaylist by viewModel.isImportingPlaylist.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        entertainmentViewModel.ensureHomeFeedsLoaded()
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    val allChannels = (channelsState as? UiState.Success)?.data ?: emptyList()
    val favoriteIds = remember(favorites) { favorites.map { it.channelId }.toSet() }

    val topLevelTabs = remember {
        listOf(
            GuestNavTab(AppRoutes.EXPLORER, "Live TV", Icons.Filled.LiveTv, Icons.Outlined.LiveTv, "nav_live_tv"),
            GuestNavTab(AppRoutes.HOME, "Home", Icons.Filled.Tv, Icons.Outlined.Tv, "nav_home")
        )
    }

    val lastTopLevelRoute by viewModel.lastTopLevelRoute.collectAsStateWithLifecycle()
    var hasRestoredLastTab by rememberSaveable { mutableStateOf(false) }

    val showTopLevelNav = currentRoute == AppRoutes.HOME || currentRoute in topLevelTabs.map { it.route }
    val useNavRail = showTopLevelNav && widthSizeClass != WindowWidthSizeClass.Compact

    fun navigateTopLevel(route: String) {
        viewModel.setLastTopLevelRoute(route)
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(lastTopLevelRoute) {
        if (!hasRestoredLastTab &&
            lastTopLevelRoute != AppRoutes.HOME &&
            lastTopLevelRoute in topLevelTabs.map { it.route } &&
            currentRoute == AppRoutes.HOME
        ) {
            hasRestoredLastTab = true
            navController.navigate(lastTopLevelRoute) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        } else if (lastTopLevelRoute == AppRoutes.HOME) {
            hasRestoredLastTab = true
        }
    }

    fun playChannel(channel: Channel) {
        val latest = allChannels.firstOrNull { it.id == channel.id }
            ?: viewModel.explorerController.findLoadedChannel(channel.id)
            ?: channel
        if (latest.isLivePlayable) {
            navController.navigate(AppRoutes.player(latest.id))
        } else {
            viewModel.showMessage("${latest.name} is awaiting a verified live stream URL.")
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = if (currentRoute == AppRoutes.PLAYER || currentRoute == AppRoutes.VOD_PLAYER) {
            WindowInsets(0, 0, 0, 0)
        } else {
            WindowInsets.safeDrawing
        },
        bottomBar = {
            if (showTopLevelNav && !useNavRail) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    topLevelTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTopLevel(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ElectricBlueBright,
                                selectedTextColor = ElectricBlueBright,
                                indicatorColor = ElectricBlue.copy(alpha = 0.18f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (useNavRail) {
                NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                    topLevelTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopLevel(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = AppRoutes.HOME
                ) {
                    composable(AppRoutes.HOME) {
                        HomeScreen(
                            strings = strings,
                            language = language,
                            channelsState = channelsState,
                            countries = countries,
                            categories = categories,
                            favorites = favorites,
                            watchHistory = watchHistory,
                            isAdmin = false,
                            onPlayChannel = ::playChannel,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onOpenSearch = { navController.navigate(AppRoutes.SEARCH) },
                            onOpenCountries = { navigateTopLevel(AppRoutes.COUNTRIES) },
                            onOpenCountry = { code -> navController.navigate(AppRoutes.countryDetail(code)) },
                            onOpenCategories = { navigateTopLevel(AppRoutes.CATEGORIES) },
                            onOpenCategory = { name -> navController.navigate(AppRoutes.categoryDetail(name)) },
                            onOpenFavorites = { navigateTopLevel(AppRoutes.FAVORITES) },
                            onOpenProfile = { navigateTopLevel(AppRoutes.PROFILE) },
                            onOpenSettings = { navController.navigate(AppRoutes.SETTINGS) },
                            onOpenAdmin = onRequestSignIn,
                            onOpenExplorer = { navigateTopLevel(AppRoutes.EXPLORER) },
                            onOpenMediaHub = { type ->
                                when (type.lowercase()) {
                                    "live_tv" -> navigateTopLevel(AppRoutes.EXPLORER)
                                    "movie" -> navigateTopLevel(AppRoutes.MOVIES)
                                    "cartoon" -> navigateTopLevel(AppRoutes.CARTOONS)
                                    "web_series" -> navigateTopLevel(AppRoutes.WEB_SERIES)
                                    "series" -> navigateTopLevel(AppRoutes.SERIES)
                                    "anime" -> navController.navigate(AppRoutes.ANIME)
                                    else -> navController.navigate(AppRoutes.mediaHub(type))
                                }
                            },
                            isSyncingCatalog = isSyncingCatalog,
                            onSyncCatalog = { viewModel.refreshPublicDirectory(isColdStart = false) },
                            onRetry = { viewModel.refreshPublicDirectory(isColdStart = false) },
                            onOpenMediaDetail = { id -> navController.navigate(AppRoutes.mediaDetail(id)) },
                            onOpenVodPlayer = { mediaId, epId, pos -> navController.navigate(AppRoutes.vodPlayer(mediaId, epId, pos)) },
                            onOpenWatchlist = { navController.navigate(AppRoutes.WATCHLIST) },
                            onOpenOfflineDownloads = { navController.navigate(AppRoutes.OFFLINE_DOWNLOADS) },
                            vodWatchlist = vodWatchlist,
                            vodProgress = vodProgress,
                            vodMedia = liveCatalogMedia,
                            vodHomeFeeds = homeFeedsState,
                            globalServerTotal = maxOf(globalMetrics.totalRecords, localCatalogStats.totalChannels),
                            localCatalogStats = localCatalogStats,
                            isCatalogSeeding = isCatalogSeeding,
                            cachedCatalogCounts = cachedCatalogCounts
                        )
                    }

                    composable(AppRoutes.EXPLORER) {
                        val favChannelModels = remember(favorites) { favorites.map { it.toChannel() } }
                        val recChannelModels = remember(watchHistory) { watchHistory.map { it.toChannel() } }
                        GlobalExplorerScreen(
                            state = globalExplorerState,
                            countries = countries,
                            favoriteIds = favoriteIds,
                            onBack = { navigateTopLevel(AppRoutes.HOME) },
                            onEnsureLoaded = { viewModel.explorerController.ensureGlobalLoaded() },
                            onUpdateFilter = { filter, sz -> viewModel.explorerController.updateGlobalFilter(filter, sz) },
                            onLoadNextPage = { viewModel.explorerController.loadNextGlobalPage() },
                            onRefresh = { viewModel.explorerController.refreshGlobal() },
                            onPlayChannel = ::playChannel,
                            onToggleFavorite = viewModel::toggleFavorite,
                            favoriteChannels = favChannelModels,
                            recentChannels = recChannelModels,
                            customChannelsCount = customLiveChannels.size,
                            savedXtreamInfo = savedXtreamConnection,
                            isImportingPlaylist = isImportingPlaylist,
                            onImportM3u = viewModel::importM3uPlaylist,
                            onConnectXtream = viewModel::connectXtreamCodes,
                            onClearCustomPlaylists = viewModel::clearCustomPlaylists
                        )
                    }

                    composable(AppRoutes.MOVIES) {
                        MoviesScreen(
                            state = moviesState,
                            watchlist = vodWatchlist,
                            continueWatching = vodProgress,
                            homeFeeds = homeFeedsState,
                            onBack = { navigateTopLevel(AppRoutes.HOME) },
                            onEnsureLoaded = { entertainmentViewModel.ensureLoaded(EntertainmentContentType.MOVIE) },
                            onUpdateFilter = { f -> entertainmentViewModel.updateFilter(EntertainmentContentType.MOVIE, f) },
                            onLoadNextPage = { entertainmentViewModel.loadNextPage(EntertainmentContentType.MOVIE) },
                            onRefresh = { entertainmentViewModel.refresh(EntertainmentContentType.MOVIE) },
                            onOpenMediaDetail = { id -> navController.navigate(AppRoutes.mediaDetail(id)) },
                            onResumeVod = { p -> navController.navigate(AppRoutes.vodPlayer(p.mediaId, p.episodeId, p.positionMs)) },
                            onOpenWatchlist = { navController.navigate(AppRoutes.WATCHLIST) }
                        )
                    }

                    composable(AppRoutes.WEB_SERIES) {
                        WebSeriesScreen(
                            state = webSeriesState,
                            watchlist = vodWatchlist,
                            continueWatching = vodProgress,
                            homeFeeds = homeFeedsState,
                            onBack = { navigateTopLevel(AppRoutes.HOME) },
                            onEnsureLoaded = { entertainmentViewModel.ensureLoaded(EntertainmentContentType.WEB_SERIES) },
                            onEnsureSectionFeeds = { entertainmentViewModel.ensureSectionFeedsLoaded(EntertainmentContentType.WEB_SERIES) },
                            onUpdateFilter = { f -> entertainmentViewModel.updateFilter(EntertainmentContentType.WEB_SERIES, f) },
                            onLoadNextPage = { entertainmentViewModel.loadNextPage(EntertainmentContentType.WEB_SERIES) },
                            onRefresh = { entertainmentViewModel.refresh(EntertainmentContentType.WEB_SERIES) },
                            onOpenMediaDetail = { id -> navController.navigate(AppRoutes.mediaDetail(id)) },
                            onResumeVod = { p -> navController.navigate(AppRoutes.vodPlayer(p.mediaId, p.episodeId, p.positionMs)) },
                            onOpenWatchlist = { navController.navigate(AppRoutes.WATCHLIST) }
                        )
                    }

                    composable(AppRoutes.SERIES) {
                        TvSeriesScreen(
                            state = seriesState,
                            watchlist = vodWatchlist,
                            continueWatching = vodProgress,
                            homeFeeds = homeFeedsState,
                            onBack = { navigateTopLevel(AppRoutes.HOME) },
                            onEnsureLoaded = { entertainmentViewModel.ensureLoaded(EntertainmentContentType.SERIES) },
                            onUpdateFilter = { f -> entertainmentViewModel.updateFilter(EntertainmentContentType.SERIES, f) },
                            onLoadNextPage = { entertainmentViewModel.loadNextPage(EntertainmentContentType.SERIES) },
                            onRefresh = { entertainmentViewModel.refresh(EntertainmentContentType.SERIES) },
                            onOpenMediaDetail = { id -> navController.navigate(AppRoutes.mediaDetail(id)) },
                            onResumeVod = { p -> navController.navigate(AppRoutes.vodPlayer(p.mediaId, p.episodeId, p.positionMs)) },
                            onOpenWatchlist = { navController.navigate(AppRoutes.WATCHLIST) }
                        )
                    }

                    composable(AppRoutes.CARTOONS) {
                        CartoonsScreen(
                            state = cartoonsState,
                            watchlist = vodWatchlist,
                            continueWatching = vodProgress,
                            homeFeeds = homeFeedsState,
                            onBack = { navigateTopLevel(AppRoutes.HOME) },
                            onEnsureLoaded = { entertainmentViewModel.ensureLoaded(EntertainmentContentType.CARTOON) },
                            onEnsureSectionFeeds = { entertainmentViewModel.ensureSectionFeedsLoaded(EntertainmentContentType.CARTOON) },
                            onUpdateFilter = { f -> entertainmentViewModel.updateFilter(EntertainmentContentType.CARTOON, f) },
                            onLoadNextPage = { entertainmentViewModel.loadNextPage(EntertainmentContentType.CARTOON) },
                            onRefresh = { entertainmentViewModel.refresh(EntertainmentContentType.CARTOON) },
                            onOpenMediaDetail = { id -> navController.navigate(AppRoutes.mediaDetail(id)) },
                            onResumeVod = { p -> navController.navigate(AppRoutes.vodPlayer(p.mediaId, p.episodeId, p.positionMs)) },
                            onOpenWatchlist = { navController.navigate(AppRoutes.WATCHLIST) }
                        )
                    }

                    composable(AppRoutes.ANIME) {
                        AnimeScreen(
                            state = animeState,
                            watchlist = vodWatchlist,
                            continueWatching = vodProgress,
                            homeFeeds = homeFeedsState,
                            onBack = { navController.popBackStack() },
                            onEnsureLoaded = { entertainmentViewModel.ensureLoaded(EntertainmentContentType.ANIME) },
                            onUpdateFilter = { f -> entertainmentViewModel.updateFilter(EntertainmentContentType.ANIME, f) },
                            onLoadNextPage = { entertainmentViewModel.loadNextPage(EntertainmentContentType.ANIME) },
                            onRefresh = { entertainmentViewModel.refresh(EntertainmentContentType.ANIME) },
                            onOpenMediaDetail = { id -> navController.navigate(AppRoutes.mediaDetail(id)) },
                            onResumeVod = { p -> navController.navigate(AppRoutes.vodPlayer(p.mediaId, p.episodeId, p.positionMs)) },
                            onOpenWatchlist = { navController.navigate(AppRoutes.WATCHLIST) }
                        )
                    }

                    composable(AppRoutes.WATCHLIST) {
                        WatchlistScreen(
                            watchlist = vodWatchlist,
                            continueWatching = vodProgress,
                            recentlyViewed = vodRecentlyViewed,
                            onBack = { navController.popBackStack() },
                            onOpenMediaDetail = { id -> navController.navigate(AppRoutes.mediaDetail(id)) },
                            onResumeVod = { p -> navController.navigate(AppRoutes.vodPlayer(p.mediaId, p.episodeId, p.positionMs)) },
                            onClearRecentlyViewed = entertainmentViewModel::clearRecentlyViewed
                        )
                    }

                    composable(AppRoutes.OFFLINE_DOWNLOADS) {
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        val dlMgr = remember(ctx) { com.example.data.download.OfflineDownloadManager.getInstance(ctx) }
                        OfflineLibraryScreen(
                            downloadManager = dlMgr,
                            onBack = { navController.popBackStack() },
                            onPlayOfflineItem = { item ->
                                navController.navigate(AppRoutes.vodPlayer(item.mediaId, item.episodeId, 0L))
                            }
                        )
                    }

                    composable(
                        route = AppRoutes.MEDIA_DETAIL,
                        arguments = listOf(navArgument("mediaId") { type = NavType.StringType })
                    ) { entry ->
                        val mediaId = Uri.decode(entry.arguments?.getString("mediaId") ?: "")
                        val inWatchlist = remember(vodWatchlist, mediaId) {
                            vodWatchlist.any { it.mediaId == mediaId }
                        }
                        MediaDetailsScreen(
                            mediaId = mediaId,
                            state = detailState,
                            isInWatchlist = inWatchlist,
                            progressList = vodProgress,
                            onBack = { navController.popBackStack() },
                            onLoadDetail = entertainmentViewModel::openMediaDetail,
                            onToggleWatchlist = entertainmentViewModel::toggleWatchlist,
                            onPlayMovie = { item, pos, mode, sourceUrl ->
                                navController.navigate(
                                    AppRoutes.vodPlayerWithMode(item.id, "", pos, mode, sourceUrl)
                                )
                            },
                            onPlayEpisode = { item, ep, pos, sourceUrl ->
                                navController.navigate(
                                    AppRoutes.vodPlayerWithMode(item.id, ep.id, pos, VodPlaybackMode.FULL, sourceUrl)
                                )
                            },
                            onOpenRelated = { relatedId -> navController.navigate(AppRoutes.mediaDetail(relatedId)) },
                            onSelectSeason = entertainmentViewModel::selectTmdbSeason,
                            onFindFreeVideos = { media ->
                                val targetType = EntertainmentContentType.fromRaw(media.contentType)
                                    .takeIf { it != EntertainmentContentType.LIVE_TV }
                                    ?: EntertainmentContentType.MOVIE
                                entertainmentViewModel.updateFilter(
                                    targetType,
                                    com.example.data.model.MediaFilter(
                                        playableOnly = true,
                                        sortOption = com.example.data.model.MediaSortOption.POPULAR
                                    ),
                                    debounceMs = 0L
                                )
                                when (targetType) {
                                    EntertainmentContentType.CARTOON -> navigateTopLevel(AppRoutes.CARTOONS)
                                    EntertainmentContentType.WEB_SERIES -> navigateTopLevel(AppRoutes.WEB_SERIES)
                                    EntertainmentContentType.SERIES -> navigateTopLevel(AppRoutes.SERIES)
                                    EntertainmentContentType.ANIME -> navController.navigate(AppRoutes.ANIME)
                                    else -> navigateTopLevel(AppRoutes.MOVIES)
                                }
                            }
                        )
                    }

                    composable(
                        route = AppRoutes.VOD_PLAYER,
                        arguments = listOf(
                            navArgument("mediaId") { type = NavType.StringType },
                            navArgument("episodeId") { type = NavType.StringType; defaultValue = "" },
                            navArgument("pos") { type = NavType.LongType; defaultValue = 0L },
                            navArgument("mode") { type = NavType.StringType; defaultValue = VodPlaybackMode.FULL.value },
                            navArgument("sourceUrl") { type = NavType.StringType; defaultValue = "" }
                        )
                    ) { entry ->
                        val mediaId = Uri.decode(entry.arguments?.getString("mediaId") ?: "")
                        val episodeId = Uri.decode(entry.arguments?.getString("episodeId") ?: "")
                        val initialPos = entry.arguments?.getLong("pos") ?: 0L
                        val playbackMode = VodPlaybackMode.fromRaw(entry.arguments?.getString("mode"))
                        val initialSourceUrl = Uri.decode(entry.arguments?.getString("sourceUrl") ?: "")

                        LaunchedEffect(mediaId) {
                            if (detailState.mediaId != mediaId || (detailState.item == null && !detailState.isLoading)) {
                                entertainmentViewModel.openMediaDetail(mediaId)
                            }
                        }

                        val mediaItem = detailState.item?.takeIf { it.id == mediaId }
                        val episode = if (episodeId.isNotBlank()) {
                            detailState.episodes.firstOrNull { it.id == episodeId }
                        } else null
                        val savedPos = remember(mediaId, episodeId, vodProgress, initialPos, playbackMode) {
                            if (playbackMode == VodPlaybackMode.TRAILER) 0L
                            else if (initialPos > 0L) initialPos
                            else entertainmentViewModel.progressFor(mediaId, episodeId)?.positionMs ?: 0L
                        }

                        when {
                            detailState.isLoading && mediaItem == null -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = ElectricBlue)
                                }
                            }
                            mediaItem != null -> {
                                VodPlayerScreen(
                                    mediaItem = mediaItem,
                                    episode = episode,
                                    allEpisodes = detailState.episodes,
                                    initialPositionMs = savedPos,
                                    playbackMode = playbackMode,
                                    initialSourceUrl = initialSourceUrl,
                                    onSwitchToTrailer = {
                                        navController.navigate(
                                            AppRoutes.vodPlayerWithMode(mediaItem.id, episode?.id.orEmpty(), 0L, VodPlaybackMode.TRAILER, "")
                                        ) {
                                            popUpTo(AppRoutes.VOD_PLAYER) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    },
                                    onBack = { navController.popBackStack() },
                                    onSelectEpisode = { nextEp ->
                                        val nextPos = entertainmentViewModel.progressFor(mediaItem.id, nextEp.id)?.positionMs ?: 0L
                                        navController.navigate(
                                            AppRoutes.vodPlayerWithMode(mediaItem.id, nextEp.id, nextPos, VodPlaybackMode.FULL, "")
                                        ) {
                                            popUpTo(AppRoutes.VOD_PLAYER) { inclusive = true }
                                            launchSingleTop = true
                                        }
                                    },
                                    onSaveProgress = { posMs, durMs, activeUrl ->
                                        entertainmentViewModel.saveProgress(
                                            mediaId = mediaItem.id,
                                            contentType = mediaItem.contentType,
                                            title = mediaItem.displayTitle,
                                            posterUrl = mediaItem.posterUrl,
                                            playbackUrl = activeUrl,
                                            episode = episode,
                                            positionMs = posMs,
                                            durationMs = durMs,
                                            playbackMode = playbackMode
                                        )
                                    }
                                )
                            }
                            else -> {
                                EmptyStateView(
                                    title = "Playback Unavailable",
                                    subtitle = detailState.errorMessage ?: "This title could not be loaded.",
                                    actionLabel = "Go Back",
                                    onAction = { navController.popBackStack() }
                                )
                            }
                        }
                    }

                    composable(
                        route = AppRoutes.MEDIA_HUB,
                        arguments = listOf(navArgument("type") { type = NavType.StringType })
                    ) { entry ->
                        val type = Uri.decode(entry.arguments?.getString("type") ?: "movie")
                        MediaHubScreen(
                            initialType = type,
                            allChannels = allChannels,
                            countries = countries,
                            favoriteIds = favoriteIds,
                            globalServerTotal = maxOf(globalMetrics.totalRecords, localCatalogStats.totalChannels),
                            isSyncingCatalog = isSyncingCatalog,
                            onSyncCatalog = { viewModel.refreshPublicDirectory(isColdStart = false) },
                            onBack = { navController.popBackStack() },
                            onPlayChannel = ::playChannel,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onOpenGlobalExplorer = { navigateTopLevel(AppRoutes.EXPLORER) }
                        )
                    }

                    composable(AppRoutes.COUNTRIES) {
                        CountriesScreen(
                            strings = strings,
                            countries = countries,
                            channels = allChannels,
                            onSelectCountry = { code -> navController.navigate(AppRoutes.countryDetail(code)) },
                            countryStatsMap = countryStatsMap,
                            globalServerTotal = maxOf(globalMetrics.totalRecords, localCatalogStats.totalChannels),
                            onCountryVisible = { code -> viewModel.explorerController.requestCountryStats(code) },
                            onOpenExplorer = { navigateTopLevel(AppRoutes.EXPLORER) },
                            localCatalogStats = localCatalogStats
                        )
                    }

                    composable(AppRoutes.CATEGORIES) {
                        CategoriesScreen(
                            strings = strings,
                            language = language,
                            categories = categories,
                            channels = allChannels,
                            onSelectCategory = { name -> navController.navigate(AppRoutes.categoryDetail(name)) },
                            globalServerTotal = maxOf(globalMetrics.totalRecords, localCatalogStats.totalChannels),
                            onOpenExplorer = { navigateTopLevel(AppRoutes.EXPLORER) },
                            localCatalogStats = localCatalogStats
                        )
                    }

                    composable(AppRoutes.FAVORITES) {
                        FavoritesScreen(
                            strings = strings,
                            favorites = favorites,
                            watchHistory = watchHistory,
                            onPlayChannel = ::playChannel,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onBrowseHome = { navigateTopLevel(AppRoutes.HOME) },
                            subtitle = "${favorites.size} saved on this device • Sign in to cloud sync"
                        )
                    }

                    composable(AppRoutes.PROFILE) {
                        GuestProfileTab(
                            strings = strings,
                            darkMode = darkMode,
                            language = language,
                            favoritesCount = favorites.size,
                            watchHistory = watchHistory,
                            favoriteIds = favoriteIds,
                            onToggleDarkMode = viewModel::setDarkMode,
                            onSelectLanguage = viewModel::setLanguage,
                            onOpenSettings = { navController.navigate(AppRoutes.SETTINGS) },
                            onRequestSignIn = onRequestSignIn,
                            onPlayChannel = ::playChannel,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onClearHistory = viewModel::clearWatchHistory
                        )
                    }

                    composable(AppRoutes.SEARCH) {
                        SearchScreen(
                            strings = strings,
                            allChannels = allChannels,
                            favoriteIds = favoriteIds,
                            isLoading = channelsState is UiState.Loading,
                            onBack = { navController.popBackStack() },
                            onPlayChannel = ::playChannel,
                            onToggleFavorite = viewModel::toggleFavorite,
                            countriesList = countries,
                            explorerState = searchExplorerState,
                            onUpdateFilter = { filter -> viewModel.explorerController.updateSearchFilter(filter) },
                            onLoadNextPage = { viewModel.explorerController.loadNextSearchPage() },
                            onRefresh = { viewModel.explorerController.refreshSearch() },
                            onOpenMediaDetail = { id -> navController.navigate(AppRoutes.mediaDetail(id)) }
                        )
                    }

                    composable(
                        route = AppRoutes.COUNTRY_DETAIL,
                        arguments = listOf(navArgument("code") { type = NavType.StringType })
                    ) { entry ->
                        val code = Uri.decode(entry.arguments?.getString("code") ?: "BD")
                        var fullCats by remember(code) { mutableStateOf<List<String>>(emptyList()) }
                        var fullLangs by remember(code) { mutableStateOf<List<String>>(emptyList()) }
                        LaunchedEffect(code, localCatalogStats.totalChannels) {
                            val (cats, langs) = viewModel.getCountryFilterChoices(code)
                            fullCats = cats
                            fullLangs = langs
                        }
                        CountryDetailScreen(
                            countryCode = code,
                            strings = strings,
                            countries = countries,
                            allChannels = allChannels,
                            favoriteIds = favoriteIds,
                            isAdmin = false,
                            onBack = { navController.popBackStack() },
                            onPlayChannel = ::playChannel,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onOpenAdmin = onRequestSignIn,
                            explorerState = countryExplorerState,
                            countryServerStats = countryStatsMap[code.uppercase()],
                            onLoadCountry = { cc, filter -> viewModel.explorerController.openCountry(cc, filter) },
                            onLoadNextPage = { viewModel.explorerController.loadNextCountryPage() },
                            onRefresh = { viewModel.explorerController.refreshCountry() },
                            fullCategoriesChoice = fullCats,
                            fullLanguagesChoice = fullLangs
                        )
                    }

                    composable(
                        route = AppRoutes.CATEGORY_DETAIL,
                        arguments = listOf(navArgument("name") { type = NavType.StringType })
                    ) { entry ->
                        val name = Uri.decode(entry.arguments?.getString("name") ?: "Live News")
                        var fullCountries by remember(name) { mutableStateOf<List<String>>(emptyList()) }
                        var fullLangs by remember(name) { mutableStateOf<List<String>>(emptyList()) }
                        LaunchedEffect(name, localCatalogStats.totalChannels) {
                            val (cnts, langs) = viewModel.getCategoryFilterChoices(name)
                            fullCountries = cnts
                            fullLangs = langs
                        }
                        CategoryDetailScreen(
                            categoryName = name,
                            strings = strings,
                            allChannels = allChannels,
                            favoriteIds = favoriteIds,
                            isAdmin = false,
                            onBack = { navController.popBackStack() },
                            onPlayChannel = ::playChannel,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onOpenAdmin = onRequestSignIn,
                            explorerState = categoryExplorerState,
                            onLoadCategory = { cat, filter -> viewModel.explorerController.openCategory(cat, filter) },
                            onLoadNextPage = { viewModel.explorerController.loadNextCategoryPage() },
                            onRefresh = { viewModel.explorerController.refreshCategory() },
                            fullCountriesChoice = fullCountries,
                            fullLanguagesChoice = fullLangs
                        )
                    }

                    composable(
                        route = AppRoutes.PLAYER,
                        arguments = listOf(navArgument("channelId") { type = NavType.StringType })
                    ) { entry ->
                        val channelId = Uri.decode(entry.arguments?.getString("channelId") ?: "")
                        val inlineResolved = remember(
                            channelId,
                            allChannels,
                            globalExplorerState.items,
                            countryExplorerState.items,
                            categoryExplorerState.items,
                            searchExplorerState.items,
                            favorites,
                            watchHistory
                        ) {
                            allChannels.firstOrNull { it.id == channelId }
                                ?: viewModel.explorerController.findLoadedChannel(channelId)
                                ?: favorites.firstOrNull { it.channelId == channelId }?.toChannel()
                                ?: watchHistory.firstOrNull { it.channelId == channelId }?.toChannel()
                        }
                        var fetchedChannel by remember(channelId) { mutableStateOf<Channel?>(null) }
                        var isResolvingChannel by remember(channelId) { mutableStateOf(inlineResolved == null && channelId.isNotBlank()) }

                        LaunchedEffect(channelId, inlineResolved) {
                            if (inlineResolved == null && channelId.isNotBlank()) {
                                isResolvingChannel = true
                                fetchedChannel = viewModel.resolveChannelById(channelId)
                                isResolvingChannel = false
                            } else {
                                isResolvingChannel = false
                            }
                        }

                        val channel = inlineResolved ?: fetchedChannel
                        val explorerLoaded = viewModel.explorerController.allLoadedExplorerChannels()
                        val playablePlaylist = remember(allChannels, explorerLoaded, channel) {
                            (allChannels + explorerLoaded + listOfNotNull(channel)).filter { it.isLivePlayable }.distinctBy { it.id }
                        }

                        if (isResolvingChannel && channel == null) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = ElectricBlue)
                            }
                        } else if (channel != null && channel.isLivePlayable) {
                            LivePlayerScreen(
                                initialChannel = channel,
                                playlist = playablePlaylist,
                                favoriteIds = favoriteIds,
                                onBack = { navController.popBackStack() },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onRecordWatch = viewModel::recordWatch
                            )
                        } else {
                            EmptyStateView(
                                title = if (channel != null) "Stream Pending" else "Channel Not Found",
                                subtitle = if (channel != null) {
                                    "This channel is listed in the global directory and awaiting a verified live broadcast URL."
                                } else {
                                    "Return home to pick a live channel."
                                },
                                actionLabel = "Go Back",
                                onAction = { navController.popBackStack() }
                            )
                        }
                    }

                    composable(AppRoutes.SETTINGS) {
                        SettingsScreen(
                            strings = strings,
                            darkMode = darkMode,
                            language = language,
                            backgroundPlayEnabled = backgroundPlayEnabled,
                            preferredQuality = preferredQuality,
                            onToggleDarkMode = viewModel::setDarkMode,
                            onSelectLanguage = viewModel::setLanguage,
                            onToggleBackgroundPlay = viewModel::setBackgroundPlay,
                            onSelectPreferredQuality = viewModel::setPreferredQuality,
                            onBack = { navController.popBackStack() },
                            onOpenDeviceQa = { navController.navigate(AppRoutes.DEVICE_QA) },
                            onOpenDeveloperDiagnostics = { navController.navigate(AppRoutes.DEV_DIAGNOSTICS) },
                            onCheckForUpdates = onCheckForUpdates
                        )
                    }

                    composable(AppRoutes.DEVICE_QA) {
                        DeviceQaScreen(
                            channels = allChannels,
                            onBack = { navController.popBackStack() },
                            onPlayChannel = ::playChannel
                        )
                    }

                    composable(AppRoutes.DEV_DIAGNOSTICS) {
                        DeveloperDiagnosticsScreen(
                            allChannels = allChannels,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun GuestProfileTab(
    strings: com.example.ui.strings.LocalizedText,
    darkMode: Boolean,
    language: AppLanguage,
    favoritesCount: Int,
    watchHistory: List<com.example.data.model.WatchHistoryEntry>,
    favoriteIds: Set<String>,
    onToggleDarkMode: (Boolean) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onOpenSettings: () -> Unit,
    onRequestSignIn: () -> Unit,
    onPlayChannel: (Channel) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    onClearHistory: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("guest_profile_screen"),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = "Guest viewer",
                            tint = ElectricBlueBright,
                            modifier = Modifier.size(48.dp)
                        )
                        Column {
                            Text(
                                text = if (language == AppLanguage.BN) "গেস্ট ভিউয়ার মোড" else "Guest Viewer Mode",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (language == AppLanguage.BN) {
                                    "$favoritesCount টি স্থানীয়ভাবে সংরক্ষিত • ${watchHistory.size} টি দেখা হয়েছে"
                                } else {
                                    "$favoritesCount saved locally • ${watchHistory.size} watched"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = if (language == AppLanguage.BN) {
                            "আপনি এখন Gmail ছাড়াই লাইভ টিভি দেখছেন। ক্লাউড ফেভারিট সিঙ্ক করতে Google অথবা Email দিয়ে সাইন ইন করুন।"
                        } else {
                            "You are watching live TV without signing in. Sign in with Google or Email to sync favorites across devices."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = onRequestSignIn,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("guest_sign_in_button")
                    ) {
                        Icon(Icons.Filled.AccountCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Sign in with Google", color = CrispWhite)
                    }
                    OutlinedButton(
                        onClick = onRequestSignIn,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("guest_email_auth_button")
                    ) {
                        Icon(Icons.Filled.AccountCircle, contentDescription = null, tint = ElectricBlueBright, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Email Login / Create Account", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.darkModeLabel, style = MaterialTheme.typography.titleSmall)
                        Switch(checked = darkMode, onCheckedChange = onToggleDarkMode)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.languageLabel, style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppLanguage.entries.forEach { lang ->
                                val selected = lang == language
                                Surface(
                                    onClick = { onSelectLanguage(lang) },
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) ElectricBlue else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text(
                                        text = lang.displayName,
                                        color = if (selected) CrispWhite else MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("${strings.settingsTitle} • Privacy & About")
                    }
                }
            }
        }

        if (watchHistory.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader(title = strings.recentlyWatchedTitle, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = onClearHistory) {
                        Text(if (language == AppLanguage.BN) "মুছুন" else "Clear")
                    }
                }
            }
            items(watchHistory.take(8), key = { "gwh_${it.channelId}" }) { entry ->
                val ch = entry.toChannel()
                ChannelCard(
                    channel = ch,
                    isFavorite = ch.id in favoriteIds,
                    onPlay = onPlayChannel,
                    onToggleFavorite = onToggleFavorite
                )
            }
        }
    }
}
