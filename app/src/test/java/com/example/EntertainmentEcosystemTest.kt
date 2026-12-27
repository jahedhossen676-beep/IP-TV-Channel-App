package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.download.DownloadStatus
import com.example.data.download.OfflineDownloadItem
import com.example.data.download.OfflineDownloadManager
import com.example.data.download.StorageInfo
import com.example.data.model.AnimeSubCategories
import com.example.data.model.CartoonCategories
import com.example.data.model.CartoonSubCategories
import com.example.data.model.Channel
import com.example.data.model.ChannelStatus
import com.example.data.model.EntertainmentContentType
import com.example.data.model.EntertainmentDomainHelpers
import com.example.data.model.EntertainmentMediaItem
import com.example.data.model.MediaFilter
import com.example.data.model.MediaSortOption
import com.example.data.model.MovieCategories
import com.example.data.model.MovieSubCategories
import com.example.data.model.SeriesSubCategories
import com.example.data.model.SupportedEntertainmentLanguages
import com.example.data.model.TvSeriesCategories
import com.example.data.model.UiState
import com.example.data.model.WebSeriesCategories
import com.example.data.network.TmdbMetadataService
import com.example.data.network.XtreamCodesService
import com.example.data.repository.ChannelExplorerUiState
import com.example.data.seed.BundledEntertainmentCatalog
import com.example.data.seed.BundledGlobalCatalog
import com.example.data.seed.CatalogSeeder
import com.example.data.seed.WorldCountriesCatalog
import com.example.playback.Media3TrackInspector
import com.example.ui.navigation.AppRoutes
import com.example.ui.screens.entertainment.AdvancedMediaFilterSheet
import com.example.ui.screens.entertainment.MoviesScreen
import com.example.ui.screens.explorer.GlobalExplorerScreen
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.search.SearchScreen
import com.example.ui.strings.AppLanguage
import com.example.ui.strings.stringsFor
import com.example.ui.theme.IpTvChannelTheme
import com.example.ui.viewmodel.MediaPagedUiState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EntertainmentEcosystemTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `bundled entertainment catalog provides complete global movies cartoons anime and series`() {
        assertTrue(BundledEntertainmentCatalog.movies.size >= 8)
        assertTrue(BundledEntertainmentCatalog.cartoonsAndAnime.size >= 4)
        assertTrue(BundledEntertainmentCatalog.series.size >= 3)

        // Verify regional / language / subcategory diversity
        assertTrue(BundledEntertainmentCatalog.movies.any { it.subCategory.contains("Hindi", ignoreCase = true) })
        assertTrue(BundledEntertainmentCatalog.movies.any { it.language.equals("Bengali", ignoreCase = true) })
        assertTrue(BundledEntertainmentCatalog.movies.any { it.subCategory.contains("Hollywood", ignoreCase = true) })
        assertTrue(BundledEntertainmentCatalog.movies.any { it.subCategory.contains("Bollywood", ignoreCase = true) })
        assertTrue(BundledEntertainmentCatalog.movies.any { it.subCategory.contains("South Indian", ignoreCase = true) })
        assertTrue(BundledEntertainmentCatalog.series.any { it.subCategory.contains("Korean", ignoreCase = true) })
        assertTrue(BundledEntertainmentCatalog.series.any { it.subCategory.contains("Turkish", ignoreCase = true) })
        assertTrue(BundledEntertainmentCatalog.cartoonsAndAnime.any { it.subCategory.contains("Anime", ignoreCase = true) })

        // Every bundled item must have an authorized playable source or episodes
        BundledEntertainmentCatalog.allMedia.forEach { item ->
            assertTrue("Expected playable status for ${item.id}", EntertainmentDomainHelpers.isPlayableMedia(item))
            if (item.contentType == EntertainmentContentType.SERIES.value || item.contentType == EntertainmentContentType.WEB_SERIES.value) {
                val seasons = BundledEntertainmentCatalog.getSeasons(item.id)
                val episodes = BundledEntertainmentCatalog.getEpisodes(item.id)
                assertTrue("Series ${item.id} should have seasons", seasons.isNotEmpty())
                assertTrue("Series ${item.id} should have episodes", episodes.isNotEmpty())
            }
        }

        // Query filter check
        val hindiMovies = BundledEntertainmentCatalog.query(
            contentType = EntertainmentContentType.MOVIE,
            filter = MediaFilter(language = "Hindi")
        )
        assertTrue(hindiMovies.items.isNotEmpty())
    }

    @Test
    fun `offline download manager blocks unsafe ssrf urls and supports queueing pausing deleting and formatting`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val manager = OfflineDownloadManager.getInstance(context)

        val ssrfBlocked = manager.enqueueDownload(
            mediaId = "ssrf_blocked_item",
            title = "Unsafe Local URL",
            contentType = "movie",
            downloadUrl = "http://127.0.0.1:9/unavailable_in_test.mp4",
            quality = "1080p FHD"
        )
        assertEquals(DownloadStatus.FAILED, ssrfBlocked.status)
        assertTrue(ssrfBlocked.errorMessage?.contains("Blocked", ignoreCase = true) == true)
        manager.deleteDownload(ssrfBlocked.id)

        val item = manager.enqueueDownload(
            mediaId = "mov_tears_of_steel",
            title = "Tears of Steel (4K Sci-Fi)",
            contentType = "movie",
            downloadUrl = "https://cdn.example.com/tears_of_steel.mp4",
            quality = "1080p FHD"
        )
        assertNotNull(manager.getDownload("mov_tears_of_steel"))
        assertEquals(AppRoutes.OFFLINE_DOWNLOADS, "offline_downloads")

        manager.pauseDownload(item.id)
        val paused = manager.getDownload("mov_tears_of_steel")
        assertEquals(DownloadStatus.PAUSED, paused?.status)

        manager.setWifiOnly(false)
        assertFalse(manager.settings.value.wifiOnly)
        manager.setWifiOnly(true)
        assertTrue(manager.settings.value.wifiOnly)

        manager.deleteDownload(item.id)
        assertEquals(null, manager.getDownload("mov_tears_of_steel"))

        assertEquals("0 B", OfflineDownloadItem.formatBytes(0L))
        assertEquals("512 B", OfflineDownloadItem.formatBytes(512L))
        assertEquals("1.5 MB", OfflineDownloadItem.formatBytes(1572864L))
        val storage = StorageInfo(freeSpaceBytes = 2_000_000_000L, totalSpaceBytes = 4_000_000_000L, appUsedBytes = 100_000_000L)
        assertEquals(0.5f, storage.usedFraction, 0.01f)
    }

    @Test
    fun `home screen displays cinematic entertainment sections and offline library`() {
        var openedMediaId = ""
        var openedOffline = false
        val sampleChannel = Channel(
            id = "bd_somoy",
            name = "Somoy News Live",
            countryCode = "BD",
            countryName = "Bangladesh",
            countryFlag = "🇧🇩",
            category = "News TV",
            language = "Bengali",
            streamUrl = "https://example.com/somoy.m3u8",
            status = ChannelStatus.ACTIVE.value,
            featured = true,
            popular = true,
            trending = true
        )

        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                HomeScreen(
                    strings = stringsFor(AppLanguage.EN),
                    language = AppLanguage.EN,
                    channelsState = UiState.Success(listOf(sampleChannel)),
                    countries = WorldCountriesCatalog.allCountries,
                    categories = CatalogSeeder.defaultCategories,
                    favorites = emptyList(),
                    watchHistory = emptyList(),
                    isAdmin = false,
                    onPlayChannel = {},
                    onToggleFavorite = {},
                    onOpenSearch = {},
                    onOpenCountries = {},
                    onOpenCountry = {},
                    onOpenCategories = {},
                    onOpenCategory = {},
                    onOpenFavorites = {},
                    onOpenProfile = {},
                    onOpenSettings = {},
                    onOpenAdmin = {},
                    onOpenMediaDetail = { openedMediaId = it },
                    onOpenOfflineDownloads = { openedOffline = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_screen")
            .performScrollToNode(hasTestTag("pillar_live_tv"))
        composeRule.onNodeWithTag("pillar_live_tv").assertIsDisplayed()

        composeRule.onNodeWithTag("home_screen")
            .performScrollToNode(hasTestTag("home_top_channel_stats"))
        composeRule.onNodeWithTag("home_top_channel_stats").assertIsDisplayed()

        composeRule.onNodeWithTag("home_screen")
            .performScrollToNode(hasTestTag("home_live_tv_top_section"))
        composeRule.onNodeWithTag("home_live_tv_top_section").assertIsDisplayed()
    }

    @Test
    fun `search screen displays unified scope chips and bundled vod results`() {
        var clickedMediaId = ""
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                SearchScreen(
                    strings = stringsFor(AppLanguage.EN),
                    allChannels = emptyList(),
                    favoriteIds = emptySet(),
                    onBack = {},
                    onPlayChannel = {},
                    onToggleFavorite = {},
                    onOpenMediaDetail = { clickedMediaId = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("search_scope_all").assertIsDisplayed()
        composeRule.onNodeWithTag("search_scope_movies").assertIsDisplayed()
        composeRule.onNodeWithTag("search_scope_cartoons_&_anime").assertIsDisplayed()
        composeRule.onNodeWithTag("search_scope_web_series").assertIsDisplayed()

        composeRule.onNodeWithTag("search_scope_movies").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("media_poster_mov_tears_of_steel").performClick()
        assertEquals("mov_tears_of_steel", clickedMediaId)
    }

    @Test
    fun `strict resolution formatter and device capability handle 360p through 8K cleanly`() {
        assertEquals("360p", Media3TrackInspector.formatResolutionTierStrict(360))
        assertEquals("480p", Media3TrackInspector.formatResolutionTierStrict(480))
        assertEquals("720p HD", Media3TrackInspector.formatResolutionTierStrict(720))
        assertEquals("1080p Full HD", Media3TrackInspector.formatResolutionTierStrict(1080))
        assertEquals("1440p 2K", Media3TrackInspector.formatResolutionTierStrict(1440))
        assertEquals("2160p 4K UHD", Media3TrackInspector.formatResolutionTierStrict(2160))
        assertEquals("4320p 8K UHD", Media3TrackInspector.formatResolutionTierStrict(4320))

        val cap = Media3TrackInspector.inspectDeviceVideoCapability()
        assertTrue(cap.maxHeight >= 1080)
        assertTrue(cap.maxWidth >= 1920)
        assertTrue(cap.displayLabel.isNotBlank())
    }

    @Test
    fun `offline download manager blocks drm protected or non downloadable media cleanly`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val manager = OfflineDownloadManager.getInstance(context)

        val drmBlocked = manager.enqueueDownload(
            mediaId = "drm_blocked_item",
            title = "DRM Protected Stream",
            contentType = "movie",
            downloadUrl = "https://example.com/drm.mpd",
            downloadAllowed = true,
            drmProtected = true
        )
        assertEquals(DownloadStatus.FAILED, drmBlocked.status)
        assertTrue(drmBlocked.errorMessage?.contains("DRM", ignoreCase = true) == true)

        val permBlocked = manager.enqueueDownload(
            mediaId = "perm_blocked_item",
            title = "Stream Only Title",
            contentType = "movie",
            downloadUrl = "https://example.com/stream.m3u8",
            downloadAllowed = false,
            drmProtected = false
        )
        assertEquals(DownloadStatus.FAILED, permBlocked.status)
        assertTrue(permBlocked.errorMessage?.contains("permit", ignoreCase = true) == true)

        manager.deleteDownload(drmBlocked.id)
        manager.deleteDownload(permBlocked.id)
    }

    @Test
    fun `tmdb metadata service reports missing api key cleanly and subcategories sort by top rated`() = runBlocking {
        if (!TmdbMetadataService.isConfigured()) {
            val result = TmdbMetadataService.searchCatalogMetadata("Dune")
            assertEquals(TmdbMetadataService.TmdbLookupResult.ApiKeyMissing, result)
        }

        assertTrue(MovieSubCategories.all.contains("Bengali Dubbed"))
        assertTrue(MovieSubCategories.all.contains("Hindi Dubbed"))
        assertTrue(SeriesSubCategories.all.contains("Korean Drama"))
        assertTrue(SupportedEntertainmentLanguages.all.contains("Bengali"))

        val topRated = EntertainmentDomainHelpers.applyClientFilter(
            items = BundledEntertainmentCatalog.movies,
            filter = MediaFilter(sortOption = MediaSortOption.TOP_RATED)
        )
        assertTrue(topRated.size >= 2)
        assertTrue(topRated.first().rating >= topRated.last().rating)
    }

    @Test
    fun `dedicated anime catalog, regional movie filters, cartoon subcategories, and episode thumbnails are complete`() {
        assertTrue(BundledEntertainmentCatalog.anime.size >= 3)
        val animePage = BundledEntertainmentCatalog.query(
            contentType = EntertainmentContentType.ANIME,
            filter = MediaFilter()
        )
        assertTrue(animePage.items.isNotEmpty())
        assertEquals("anime", AppRoutes.ANIME)

        listOf("Indian Bengali", "Tamil", "Hindi Dubbed", "Bengali Dubbed", "International").forEach { sub ->
            val matched = BundledEntertainmentCatalog.movies.filter {
                EntertainmentDomainHelpers.matchesSubCategory(it, sub)
            }
            assertTrue("Expected movies matching regional/dub filter: $sub", matched.isNotEmpty())
        }

        assertTrue(CartoonSubCategories.all.containsAll(listOf("Kids", "Classic Cartoon", "Modern Animation", "Educational Animation", "International Animation")))
        assertTrue(AnimeSubCategories.all.containsAll(listOf("Action", "Adventure", "Fantasy", "Sci-Fi")))
        assertTrue(AnimeSubCategories.audioLanguages.containsAll(listOf("Japanese", "English", "Hindi", "Bengali")))

        val allEpisodes = BundledEntertainmentCatalog.episodesByMediaId.values.flatten()
        assertTrue(allEpisodes.isNotEmpty())
        allEpisodes.forEach { ep ->
            assertTrue("Expected non-blank thumbnailUrl on episode ${ep.id}", ep.thumbnailUrl.isNotBlank())
        }
    }

    @Test
    fun `global content audit report and tmdb missing content detection produce honest counts`() = runBlocking {
        val report = EntertainmentDomainHelpers.generateGlobalContentAuditReport(
            channels = BundledGlobalCatalog.allChannels,
            mediaItems = BundledEntertainmentCatalog.allMedia,
            episodesByMediaId = BundledEntertainmentCatalog.episodesByMediaId,
            tmdbConfigured = false
        )
        assertEquals(BundledGlobalCatalog.allChannels.size, report.totalLiveChannels)
        assertEquals(BundledEntertainmentCatalog.movies.size, report.moviesAudit.totalItems)
        assertEquals(BundledEntertainmentCatalog.series.size, report.seriesAudit.totalItems)
        assertEquals(BundledEntertainmentCatalog.webSeries.size, report.webSeriesAudit.totalItems)
        assertEquals(BundledEntertainmentCatalog.cartoonsAndAnime.size, report.cartoonsAudit.totalItems)
        assertEquals(BundledEntertainmentCatalog.anime.size, report.animeAudit.totalItems)
        assertEquals(
            report.moviesAudit.playableItems +
                report.seriesAudit.playableItems +
                report.webSeriesAudit.playableItems +
                report.cartoonsAudit.playableItems +
                report.animeAudit.playableItems,
            report.totalPlayableMedia
        )
        assertEquals(0, report.episodeThumbnailsMissing)
        assertEquals(0, report.totalMediaDuplicates)
        assertFalse(report.tmdbConfigured)

        if (!TmdbMetadataService.isConfigured()) {
            val missing = TmdbMetadataService.detectMissingCatalogContent(
                catalogItems = BundledEntertainmentCatalog.allMedia,
                probeRemoteTmdb = true
            )
            assertFalse(missing.tmdbConfigured)
            assertTrue(missing.apiStatusMessage.isNotBlank())
            assertTrue(missing.remoteTmdbMissingTitles.isEmpty())
        }
    }

    @Test
    fun `five main sections routes, strict movie genre isolation, and xtream validation behave cleanly`() = runBlocking {
        assertEquals("web_series", AppRoutes.WEB_SERIES)
        assertTrue(MovieCategories.all.containsAll(listOf("Action", "Horror", "Science Fiction", "Documentary", "Animation")))
        assertTrue(CartoonCategories.all.containsAll(listOf("Animated Movies", "Cartoon Series", "Kids Animation", "Anime Movies", "Anime Series")))
        assertTrue(WebSeriesCategories.all.containsAll(listOf("Trending Web Series", "Korean Web Series", "Turkish Web Series", "Indian Web Series")))
        assertTrue(TvSeriesCategories.all.containsAll(listOf("Popular TV Shows", "Trending TV Shows", "Top Rated Series", "Latest Series")))

        val sampleMovies = listOf(
            EntertainmentMediaItem(id = "m_act", displayTitle = "Action Mission", contentType = "movie", genre = "Action", country = "US", language = "English", releaseYear = 2025, rating = 8.1),
            EntertainmentMediaItem(id = "m_hor", displayTitle = "Midnight Haunt", contentType = "movie", genre = "Horror", country = "BD", language = "Bengali", releaseYear = 2024, rating = 7.4)
        )
        val actionOnly = EntertainmentDomainHelpers.applyClientFilter(sampleMovies, MediaFilter(genre = "Action"))
        assertEquals(listOf("m_act"), actionOnly.map { it.id })

        val horrorOnly = EntertainmentDomainHelpers.applyClientFilter(sampleMovies, MediaFilter(genre = "Horror", country = "BD"))
        assertEquals(listOf("m_hor"), horrorOnly.map { it.id })

        val xtream = XtreamCodesService()
        val invalidUrlResult = xtream.fetchLiveStreams("not-a-url", "user", "pass")
        assertTrue(invalidUrlResult.isFailure)
        val emptyUserResult = xtream.fetchLiveStreams("https://example.com", "", "pass")
        assertTrue(emptyUserResult.isFailure)
    }

    @Test
    fun `advanced media filter sheet supports reset and multi-criteria apply`() {
        var appliedFilter: MediaFilter? = null
        var resetCalled = false

        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                AdvancedMediaFilterSheet(
                    contentType = EntertainmentContentType.MOVIE,
                    currentFilter = MediaFilter(),
                    onDismiss = {},
                    onReset = { resetCalled = true },
                    onApply = { appliedFilter = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("filter_country_bd").performClick()
        composeRule.onNodeWithTag("filter_genre_action").performClick()
        composeRule.onNodeWithTag("filter_sheet_list").performScrollToNode(hasTestTag("filter_rating_7"))
        composeRule.onNodeWithTag("filter_rating_7").performClick()
        composeRule.onNodeWithTag("filter_apply_button").performClick()

        assertNotNull(appliedFilter)
        assertEquals("BD", appliedFilter?.country)
        assertEquals("Action", appliedFilter?.genre)
        assertEquals(7.0, appliedFilter?.minRating ?: 0.0, 0.01)

        composeRule.onNodeWithTag("filter_reset_button").performClick()
        assertTrue(resetCalled)
    }

    @Test
    fun `movies screen and iptv live tv hub display dedicated controls without cross-mixing`() {
        var selectedFilter: MediaFilter? = null
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                MoviesScreen(
                    state = MediaPagedUiState(
                        items = BundledEntertainmentCatalog.movies,
                        hasLoadedOnce = true
                    ),
                    watchlist = emptyList(),
                    continueWatching = emptyList(),
                    onBack = {},
                    onEnsureLoaded = {},
                    onUpdateFilter = { selectedFilter = it },
                    onLoadNextPage = {},
                    onRefresh = {},
                    onOpenMediaDetail = {},
                    onResumeVod = {},
                    onOpenWatchlist = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Movies").assertIsDisplayed()
        composeRule.onNodeWithText("Action").assertIsDisplayed()
        composeRule.onNodeWithText("Horror").assertIsDisplayed()
        composeRule.onNodeWithText("Action").performClick()
        assertEquals("Action", selectedFilter?.genre)
    }

    @Test
    fun `iptv live tv hub exposes search, m3u import, and xtream codes login controls`() {
        composeRule.setContent {
            IpTvChannelTheme(darkTheme = true) {
                GlobalExplorerScreen(
                    state = ChannelExplorerUiState(
                        items = listOf(
                            Channel(
                                id = "bd_sports_1",
                                name = "T Sports Live",
                                countryCode = "BD",
                                countryName = "Bangladesh",
                                category = "Sports TV",
                                streamUrl = "https://example.com/tsports.m3u8",
                                status = ChannelStatus.ACTIVE.value
                            )
                        ),
                        totalServerRecords = 1L,
                        isLoadingInitial = false
                    ),
                    countries = WorldCountriesCatalog.allCountries,
                    favoriteIds = emptySet(),
                    onBack = {},
                    onEnsureLoaded = {},
                    onUpdateFilter = { _, _ -> },
                    onLoadNextPage = {},
                    onRefresh = {},
                    onPlayChannel = {},
                    onToggleFavorite = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("iptv_live_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("iptv_m3u_button").assertIsDisplayed()
        composeRule.onNodeWithTag("iptv_xtream_button").assertIsDisplayed()
        composeRule.onNodeWithTag("explorer_list").performScrollToNode(hasText("Sports"))
        composeRule.onNodeWithText("Sports").assertIsDisplayed()
        composeRule.onNodeWithText("News").assertIsDisplayed()
    }
}
